package com.hakunaalabs.screenrecorder.prototype;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/** A playback-only HEVC IDR must never signal suppression of earlier pictures.
 * For copied vendor IDRs, change only the applicable RBSP bit and re-escape.
 * Original recording data is not modified.
 */
final class AnchorNal268 {
    static byte[] hevcIdr(byte[] data,int start,int end)throws IOException{
        if(start<0||end>data.length||end-start<3)throw new IOException("Short HEVC IDR");
        int type=(data[start]>>>1)&63;
        if(type!=19&&type!=20)throw new IOException("Not HEVC IDR");
        if((data[start+2]&64)==0)return Arrays.copyOfRange(data,start,end);
        ByteArrayOutputStream out=new ByteArrayOutputStream(end-start+4);
        out.write(data[start]);out.write(data[start+1]);int inZeros=0,outZeros=0;boolean first=true;
        for(int i=start+2;i<end;i++){
            int v=data[i]&255;
            if(inZeros>=2&&v==3){
                if(i+1>=end||(data[i+1]&255)>3)throw new IOException("Malformed HEVC NAL");
                inZeros=0;continue;
            }
            inZeros=v==0?inZeros+1:0;
            if(first){v&=~64;first=false;}
            if(outZeros>=2&&v<=3){out.write(3);outZeros=0;}
            out.write(v);outZeros=v==0?outZeros+1:0;
        }
        return out.toByteArray();
    }
}
