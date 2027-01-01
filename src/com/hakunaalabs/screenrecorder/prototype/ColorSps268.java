package com.hakunaalabs.screenrecorder.prototype;

import java.io.IOException;

/** Read the exact 8-bit 4:2:0 SPS VUI on the post-stop path only.
 * Android's SDR transfer enum merges multiple ISO transfer values. Preserve
 * explicitly signaled source values rather than inventing an alias.
 */
final class ColorSps268 {
    int range,primaries,transfer,matrix,sar=-1,sarW,sarH,chromaTop=-1,chromaBottom=-1,videoFormat=5;
    boolean signal,description;
    private boolean same(ColorSps268 c){
        return range==c.range&&primaries==c.primaries&&transfer==c.transfer&&matrix==c.matrix&&
            sar==c.sar&&sarW==c.sarW&&sarH==c.sarH&&chromaTop==c.chromaTop&&chromaBottom==c.chromaBottom&&
            videoFormat==c.videoFormat&&signal==c.signal&&description==c.description;
    }
    private static final class Bits {
        final byte[] rbsp;int at,limit;
        Bits(byte[] raw,int p,int n,int header){
            if(p<0||n<=header||n>65535||n>raw.length-p)throw new IllegalArgumentException();
            rbsp=new byte[n-header];int k=0,zeroes=0;
            for(int i=p+header;i<p+n;i++){
                int v=raw[i]&255;
                if(zeroes>=2&&v==3){if(i+1>=p+n||(raw[i+1]&255)>3)throw new IllegalArgumentException();zeroes=0;continue;}
                rbsp[k++]=raw[i];zeroes=v==0?zeroes+1:0;
            }
            limit=k*8;
        }
        int bits(int n){if(n<0||n>30||n>limit-at)throw new IllegalArgumentException();int v=0;while(n-->0){v=(v<<1)|((rbsp[at>>>3]>>>(7-(at&7)))&1);at++;}return v;}
        void skip(int n){if(n<0||n>limit-at)throw new IllegalArgumentException();at+=n;}
        boolean flag(){return bits(1)!=0;}
        int ue(){int z=0;while(!flag())if(++z>29)throw new IllegalArgumentException();return (1<<z)-1+bits(z);}
        int bounded(int max){int n=ue();if(n>max)throw new IllegalArgumentException();return n;}
        int se(){int n=ue();return (n&1)==0?-(n/2):(n+1)/2;}
    }
    private static ColorSps268 vui(Bits b){
        ColorSps268 c=new ColorSps268();
        if(!b.flag())return c;
        if(b.flag()){
            c.sar=b.bits(8);
            if(c.sar==255){c.sarW=b.bits(16);c.sarH=b.bits(16);if(c.sarW==0||c.sarH==0)throw new IllegalArgumentException();}
        }
        if(b.flag())b.skip(1);
        if(b.flag()){
            c.signal=true;c.videoFormat=b.bits(3);c.range=b.flag()?1:2;
            if(b.flag()){c.description=true;c.primaries=b.bits(8);c.transfer=b.bits(8);c.matrix=b.bits(8);}
        }
        if(b.flag()){c.chromaTop=b.bounded(5);c.chromaBottom=b.bounded(5);}
        return c;
    }
    private static ColorSps268 avc(byte[] a,int p,int n){
        if((a[p]&31)!=7)throw new IllegalArgumentException();Bits b=new Bits(a,p,n,1);
        int profile=b.bits(8);b.skip(16);b.bounded(31);
        switch(profile){
            case 100:case 110:case 122:case 244:case 44:case 83:case 86:case 118:case 128:case 134:case 135:case 138:case 139:case 144:
                if(b.bounded(3)!=1||b.bounded(6)!=0||b.bounded(6)!=0)throw new IllegalArgumentException();
                b.skip(1);
                if(b.flag())for(int j=0;j<8;j++)if(b.flag()){
                    int last=8,next=8;
                    for(int k=0;k<(j<6?16:64);k++){if(next!=0)next=(last+b.se())&255;if(next!=0)last=next;}
                }
                break;
            case 66:case 77:case 88:break;
            default:throw new IllegalArgumentException();
        }
        b.bounded(12);int poc=b.bounded(2);
        if(poc==0)b.bounded(12);
        else if(poc==1){b.skip(1);b.se();b.se();int cycle=b.bounded(255);while(cycle-->0)b.se();}
        b.bounded(32);b.skip(1);b.ue();b.ue();
        if(!b.flag())throw new IllegalArgumentException(); // only progressive 4:2:0
        b.skip(1);if(b.flag())for(int i=0;i<4;i++)b.ue();
        return vui(b);
    }
    private static void scaling(Bits b){
        for(int size=0;size<4;size++)for(int matrix=0;matrix<6;matrix+=size==3?3:1){
            if(!b.flag())b.bounded(64);
            else{if(size>1)b.se();int count=Math.min(64,1<<(4+(size<<1)));while(count-->0)b.se();}
        }
    }
    private static ColorSps268 hevc(byte[] a,int p,int n){
        if(((a[p]>>>1)&63)!=33)throw new IllegalArgumentException();Bits b=new Bits(a,p,n,2);
        b.skip(4);int layers=b.bits(3);if(layers>6)throw new IllegalArgumentException();b.skip(1);b.skip(96);
        int profiles=0,levels=0;
        for(int i=0;i<layers;i++){if(b.flag())profiles|=1<<i;if(b.flag())levels|=1<<i;}
        if(layers>0)b.skip((8-layers)*2);
        for(int i=0;i<layers;i++){if((profiles&(1<<i))!=0)b.skip(88);if((levels&(1<<i))!=0)b.skip(8);}
        b.bounded(15);if(b.bounded(3)!=1)throw new IllegalArgumentException();
        b.ue();b.ue();if(b.flag())for(int i=0;i<4;i++)b.ue();
        if(b.bounded(8)!=0||b.bounded(8)!=0)throw new IllegalArgumentException();
        int pocBits=b.bounded(12)+4;
        int first=b.flag()?0:layers;
        for(int i=first;i<=layers;i++){b.bounded(15);b.bounded(15);b.ue();}
        for(int i=0;i<6;i++)b.ue();
        if(b.flag()&&b.flag())scaling(b);
        b.skip(2);
        if(b.flag()){b.skip(8);b.ue();b.ue();b.skip(1);}
        int sets=b.bounded(64);int[] counts=new int[sets];
        for(int i=0;i<sets;i++){
            if(i>0&&b.flag()){
                b.skip(1);b.ue();int count=0;
                for(int j=0;j<=counts[i-1];j++){boolean used=b.flag();if(used||b.flag())count++;}
                if(count>64)throw new IllegalArgumentException();counts[i]=count;
            }else{
                int neg=b.bounded(64),pos=b.bounded(64);if(neg+pos>64)throw new IllegalArgumentException();
                counts[i]=neg+pos;for(int j=0;j<counts[i];j++){b.ue();b.skip(1);}
            }
        }
        if(b.flag()){int count=b.bounded(32);for(int i=0;i<count;i++)b.skip(pocBits+1);}
        b.skip(2);return vui(b);
    }
    private static int u16(byte[] a,int p){return (a[p]&255)<<8|a[p+1]&255;}
    static ColorSps268 read(byte[] config,boolean hevc)throws IOException{
        try{
            if(config==null||config.length<(hevc?23:7)||config.length>262144||config[0]!=1)throw new IllegalArgumentException();
            int p=hevc?23:6,groups=hevc?config[22]&255:1;ColorSps268 found=null;
            for(int g=0;g<groups;g++){
                boolean sps=hevc?(config[p++]&63)==33:true;
                int count=hevc?u16(config,p):(config[5]&31);if(hevc)p+=2;
                if(count>256)throw new IllegalArgumentException();
                for(int i=0;i<count;i++){
                    int n=u16(config,p);p+=2;if(n<=0||n>config.length-p)throw new IllegalArgumentException();
                    if(sps){
                        ColorSps268 c=hevc?hevc(config,p,n):avc(config,p,n);
                        if(found!=null&&!found.same(c))throw new IllegalArgumentException("Ambiguous SPS VUI");
                        found=c;
                    }
                    p+=n;
                }
            }
            if(found==null)throw new IllegalArgumentException();
            return found;
        }catch(RuntimeException malformed){throw new IOException("Cannot verify source SPS color",malformed);}
    }
}
