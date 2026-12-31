"""Separate JVM halt while the real Writer is idle, then fresh-process repair."""
from pathlib import Path
root=Path(__file__).resolve().parent
text=(root/'stop246.py').read_text()
i=text.index(' for(String reason:')
j=text.index(' }}""")',i)
text=text[:i]+''' if(args[0].equals("recover")){
   try(RandomAccessFile f=new RandomAccessFile("sample.mp4","rw")){
    f.seek(48);long token=f.readLong();
    test(Fragments.repair(f.getChannel(),f.getChannel(),token)==1);
    f.seek(112);test(f.readLong()==57500000L);
    System.out.println("PASS fresh process recovered 57500000 us after abrupt Writer halt");
   }
   return;
 }
 Writer w=new Writer(new Context(),false);w.frameRate=120;w.videoFormat=new MediaFormat();
 w.clock=()->57500000L;w.start();
 MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();info.set(0,8,0,1);
 w.put(false,ByteBuffer.wrap(new byte[]{0,0,0,1,101,34,54,55}),info,0);
 while(!new File("sample.mp4").exists())Thread.sleep(10);try(RandomAccessFile f=new RandomAccessFile("sample.mp4","r")){
  for(int n=0;n<300;n++){
   Thread.sleep(20);
   if(f.length()<66000)continue;
   f.seek(56);int start=f.readInt();
   if(start<65536)continue;
   f.seek(start-65536+32+24);
   if(f.readLong()==57500000L)Runtime.getRuntime().halt(46);
  }
 }
 throw new AssertionError("checkpoint not written");
''' +text[j:]
text=text[:text.rindex(" sp.run(['java'")]+''' cmd=['java','com.hakunaalabs.screenrecorder.studio.Integration']
 assert sp.run(cmd+['halt'],cwd=wd,timeout=15).returncode==46
 sp.run(cmd+['recover'],cwd=wd,check=True)
'''
exec(compile(text,'writer-kill','exec'))
