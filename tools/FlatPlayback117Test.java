package com.onemb.screenrecorder;
import java.io.*;
public class FlatPlayback117Test {
    public static void main(String[] a)throws Exception{
        try(RandomAccessFile in=new RandomAccessFile(a[0],"r");RandomAccessFile out=new RandomAccessFile(a[1],"rw")){
            FlatPlayback117.Result r=FlatPlayback117.convert(in.getChannel(),out.getChannel(),()->{},-1,-1);
            r.verify(out.getChannel(),()->{});
            System.out.println("PASS "+r.video+" video "+r.audio+" audio samples "+r.durationUs+" us; exact readback");
            long at=r.payloadAt+10;out.seek(at);int old=out.readUnsignedByte();out.seek(at);out.write(old^1);
            try{r.verify(out.getChannel(),()->{});throw new AssertionError("corruption accepted");}catch(IOException expected){}
            out.seek(at);out.write(old);r.verify(out.getChannel(),()->{});
            out.getFD().sync();
        }
    }
}
