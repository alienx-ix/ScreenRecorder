package com.hakunaalabs.screenrecorder.studio;
import java.nio.*;import java.nio.file.*;
public class StillTest266{
 public static void main(String[] a)throws Exception{
  int w=Integer.parseInt(a[0]),h=Integer.parseInt(a[1]);
  byte[][] yuv={new byte[w*h],new byte[w*h/4],new byte[w*h/4]};
  ByteBuffer b=ByteBuffer.wrap(Files.readAllBytes(Paths.get("last.yuv")));for(byte[] p:yuv)b.get(p);
  for(String c:new String[]{"h264","hevc"}){
   byte[] out=a.length==6?Still266.encode(w,h,yuv,c.equals("hevc"),Integer.parseInt(a[2]),Integer.parseInt(a[3]),Integer.parseInt(a[4]),Integer.parseInt(a[5])):Still266.encode(w,h,yuv,c.equals("hevc"));
   Files.write(Paths.get(c+".packet"),out);
   ByteBuffer z=ByteBuffer.wrap(out);while(z.hasRemaining()){int len=z.getInt();z.putInt(z.position()-4,1);z.position(z.position()+len);}
   Files.write(Paths.get(c+".annex"),out);
  }
 }
}
