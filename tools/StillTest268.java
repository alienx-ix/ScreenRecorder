package com.hakunaalabs.screenrecorder.studio;
import java.nio.*;
import java.nio.file.*;
/** Host adapter for the exact production source VUI parser and PCM writer. */
class StillTest268 {
 public static void main(String[] args)throws Exception{
  int w=Integer.parseInt(args[0]),h=Integer.parseInt(args[1]);boolean hevc=args[2].equals("hevc");
  byte[] config=Fragments.config(hevc,Files.readAllBytes(Paths.get("input.annex")));
  ColorSps268 c=ColorSps268.read(config,hevc);
  System.out.println("SPS VUI "+c.range+"/"+c.primaries+"/"+c.transfer+"/"+c.matrix+" chroma "+c.chromaTop+"/"+c.chromaBottom+" SAR "+c.sar);
  byte[][] yuv={new byte[w*h],new byte[w*h/4],new byte[w*h/4]};ByteBuffer b=ByteBuffer.wrap(Files.readAllBytes(Paths.get("last.yuv")));for(byte[] p:yuv)b.get(p);
  int iso=Integer.parseInt(args[4]);byte[] out=Still266.encode(w,h,yuv,hevc,Integer.parseInt(args[3]),iso,1,iso,c);
  Files.write(Paths.get(args[2]+".packet"),out);
 }
}
