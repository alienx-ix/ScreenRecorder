package com.hakunaalabs.screenrecorder.prototype;

import java.io.IOException;
import java.util.Arrays;

/** One closed 8-bit 4:2:0 IDR in a separate post-stop candidate.
 * PCM blocks avoid a second generation of quantization. No live encoder use.
 * Input and output use the same Y, U and V samples and display crop. */
final class Still266 {
    private final byte[] data;
    private int n,acc,count,zeroes,header;
    private final int cols,rows,w,h;
    private final byte[][] planes;
    private final boolean hevc;
    // ISO/IEC VUI values, with Android range 1=full, 2=limited, 0=unspecified.
    private final int range,primaries,transfer,matrix;
    private final int sar,sarW,sarH,chromaTop,chromaBottom,videoFormat;
    private final boolean signal,description;
    private boolean vuiPresent(){return signal||sar>=0||chromaTop>=0;}
    private int unspecified(int v){return v==0?2:v;}
    private void vui(){
        bits(sar>=0?1:0,1);
        if(sar>=0){bits(sar,8);if(sar==255){bits(sarW,16);bits(sarH,16);}}
        bits(0,1); // overscan
        bits(signal?1:0,1);
        if(signal){
            bits(videoFormat,3);bits(range==1?1:0,1);
            bits(description?1:0,1);
            if(description){bits(unspecified(primaries),8);bits(unspecified(transfer),8);bits(unspecified(matrix),8);}
        }
        bits(chromaTop>=0?1:0,1);
        if(chromaTop>=0){ue(chromaTop);ue(chromaBottom);}
        bits(0,hevc?6:5); // remaining optional VUI fields absent
    }
    private Still266(int w,int h,byte[][] yuv,boolean hevc,int range,int primaries,int transfer,int matrix,ColorSps268 source)throws IOException{
        if(w<16||h<16||w>4096||h>4096||((w|h)&1)!=0||(long)w*h>9000000L||
           yuv.length!=3||yuv[0].length!=w*h||yuv[1].length!=w*h/4||yuv[2].length!=w*h/4)
            throw new IOException("Unsupported still geometry");
        if(range<0||range>2||primaries<0||primaries>255||transfer<0||transfer>255||matrix<0||matrix>255)throw new IOException("Unsupported color metadata");
        // Do not manufacture a full-range flag when the source has none.
        this.range=source!=null&&source.signal?source.range:range;
        this.primaries=source!=null&&source.description?source.primaries:primaries;
        this.transfer=source!=null&&source.description?source.transfer:transfer;
        this.matrix=source!=null&&source.description?source.matrix:matrix;
        this.sar=source==null?-1:source.sar;this.sarW=source==null?0:source.sarW;this.sarH=source==null?0:source.sarH;
        this.chromaTop=source==null?-1:source.chromaTop;this.chromaBottom=source==null?-1:source.chromaBottom;
        this.videoFormat=source!=null&&source.signal?source.videoFormat:5;
        this.signal=(source!=null&&source.signal)||this.range!=0||this.primaries!=0||this.transfer!=0||this.matrix!=0;
        this.description=(source!=null&&source.description)||this.primaries!=0||this.transfer!=0||this.matrix!=0;
        if(this.transfer==16||this.transfer==18)throw new IOException("HDR PCM not supported");
        this.w=w;this.h=h;planes=yuv;this.hevc=hevc;cols=(w+15)/16;rows=(h+15)/16;
        data=new byte[Math.min(16<<20,cols*rows*600+1024)];
    }
    private void put(int x){
        x&=255;
        if(zeroes>=2&&x<=3){data[n++]=3;zeroes=0;}
        data[n++]=(byte)x;zeroes=x==0?zeroes+1:0;
    }
    private void bits(int value,int len){
        for(int i=len-1;i>=0;i--){
            acc=(acc<<1)|((value>>>i)&1);
            if(++count==8){put(acc);count=acc=0;}
        }
    }
    private void ue(int x){int len=32-Integer.numberOfLeadingZeros(x+1);bits(0,len-1);bits(x+1,len);}
    private void align(){if(count!=0)bits(0,8-count);}
    private void begin(int type){
        header=n;n+=4;zeroes=0;
        if(hevc){put(type<<1);put(1);}else put(type);
    }
    private void end(){
        bits(1,1);align();
        int len=n-header-4;
        for(int i=0;i<4;i++)data[header+i]=(byte)(len>>>(24-i*8));
    }
    private void pixels(int bx,int by){
        for(int p=0;p<3;p++){
            int size=p==0?16:8,width=p==0?w:w/2,height=p==0?h:h/2;
            byte[] plane=planes[p];
            for(int y=0;y<size;y++){
                int start=Math.min(by*size+y,height-1)*width;
                for(int x=0;x<size;x++)put(plane[start+Math.min(bx*size+x,width-1)]);
            }
        }
    }
    private void crop(){
        if(cols*16==w&&rows*16==h){bits(0,1);return;}
        bits(1,1);ue(0);ue((cols*16-w)/2);ue(0);ue((rows*16-h)/2);
    }
    private void avc(){
        begin(0x67);bits(66,8);bits(0xc0,8);bits(cols*rows<=8192?41:51,8);
        ue(0);ue(0);ue(2);ue(1);bits(0,1);ue(cols-1);ue(rows-1);
        bits(3,2);crop();bits(vuiPresent()?1:0,1);if(vuiPresent())vui();end();
        begin(0x68);ue(0);ue(0);bits(0,2);ue(0);ue(0);ue(0);bits(0,3);
        ue(0);ue(0);ue(0);bits(4,3);end();
        begin(0x65);ue(0);ue(7);ue(0);bits(0,4);ue(1);bits(0,2);ue(0);ue(1);
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){ue(25);align();pixels(x,y);}
        end();
    }
    private void profile(){
        bits(1,8);bits(0x60000000,32);bits(0x90,8);bits(0,32);bits(0,8);
        bits(cols*rows<=8704?123:153,8);
    }
    // rangeTabLPS column 3. Only one context (split_cu_flag) is coded.
    private static final int[] LPS={240,227,216,205,195,185,175,166,158,150,142,135,128,122,116,110,
        104,99,94,89,85,80,76,72,69,65,62,59,56,53,50,48,45,43,41,39,37,35,33,31,30,28,27,25,24,23,22,21,20,19,18,17,16,15,14,14,13,12,12,11,11,10,9};
    private void hevc(){
        begin(32);bits(0x0c01,16);bits(65535,16);profile();bits(0,1);ue(0);ue(0);ue(0);
        bits(0,6);ue(0);bits(0,2);end();
        begin(33);bits(1,8);profile();ue(0);ue(1);ue(cols*16);ue(rows*16);crop();
        ue(0);ue(0);ue(4);bits(0,1);ue(0);ue(0);ue(0);
        ue(0);ue(1);ue(0);ue(2);ue(0);ue(0);
        bits(1,4);bits(0x77,8);ue(1);ue(0);bits(1,1);
        ue(0);bits(0,3);bits(vuiPresent()?1:0,1);if(vuiPresent())vui();bits(0,1);end();
        begin(34);ue(0);ue(0);bits(0,7);ue(0);ue(0);ue(0);bits(0,3);ue(0);ue(0);
        bits(0,10);ue(0);bits(0,2);end();
        begin(19);bits(2,2); // first_slice=1, no_output_of_prior_pics=0
        ue(0);ue(2);ue(0);bits(1,1);align();
        for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){
            int i=y*cols+x;
            // QP 26, unsplit 16x16 CTU, PCM termination and byte alignment.
            int range=(i==0?510:508)-LPS[Math.min(i,62)];
            bits(range-1,9);align();pixels(x,y);
        }
        bits(254,8);end();
    }
    static byte[] encode(int w,int h,byte[][] yuv,boolean hevc)throws IOException{
        return encode(w,h,yuv,hevc,0,0,0,0);
    }
    static byte[] encode(int w,int h,byte[][] yuv,boolean hevc,int range,int primaries,int transfer,int matrix)throws IOException{
        return encode(w,h,yuv,hevc,range,primaries,transfer,matrix,null);
    }
    static byte[] encode(int w,int h,byte[][] yuv,boolean hevc,int range,int primaries,int transfer,int matrix,ColorSps268 source)throws IOException{
        Still266 s=new Still266(w,h,yuv,hevc,range,primaries,transfer,matrix,source);
        try{if(hevc)s.hevc();else s.avc();}
        catch(IndexOutOfBoundsException invalid){throw new IOException("Still exceeds size budget",invalid);}
        return Arrays.copyOf(s.data,s.n);
    }
}
