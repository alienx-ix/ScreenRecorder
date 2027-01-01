"""Exercise the production idle gate and Writer against a strict Android muxer double."""
from pathlib import Path
import tempfile,subprocess as sp
base=Path(__file__).resolve().parent
src=next((base.parent/'app/src/main').rglob('Writer.java')).parent
code="""package com.hakunaalabs.screenrecorder.studio;
import java.nio.*;import android.media.*;
class Idle265Test {
 static int checks;
 static void ck(boolean b){checks++;if(!b)throw new AssertionError("failed "+checks);}
 static void send(Writer w,int kind,long pts)throws Exception{
    ByteBuffer data=ByteBuffer.allocate(128);data.putInt(1).put((byte)(kind==0?101:65));data.clear();
    MediaCodec.BufferInfo i=new MediaCodec.BufferInfo();i.set(0,128,pts,kind==1?0:1);
    w.put(kind==2,data,i,pts);
    for(int j=0;j<200&&w.active!=0;j++)Thread.sleep(5);
    ck(w.active==0);
 }
 public static void main(String[]args)throws Exception{
   Policy.Idle265 gate=new Policy.Idle265();
   for(int t=0;t<60000;t+=8){ck(!gate.due(t,true));gate.reset();}
   ck(!gate.due(60000,true));ck(!gate.due(61799,true));ck(gate.due(61800,true));
   gate.reset();ck(!gate.due(62000,true));ck(!gate.due(64000,true));ck(gate.due(66800,true));
   ck(!gate.due(68300,true)&&gate.disabled);gate.reset();ck(!gate.due(75000,true));
   gate=new Policy.Idle265();
   for(int t=0;t<5000;t+=60)ck(!gate.due(t,false));
   for(int k=0;k<8;k++){
     Writer w=new Writer(null,k==2);w.videoFormat=new MediaFormat();if(k==2)w.audioFormat=new MediaFormat();
     int[] calls={0};final int kind=k;
     if(k!=5)w.idleTail264=(orig,m,last,end,samples)->{
       calls[0]++;ck(w.mux.finished&&w.mux.previous[0]==end);
       if(kind==0)throw new java.io.IOException("candidate write failed");
       if(kind==2)throw new IllegalStateException("candidate stop failed");
       if(kind==4)throw new OutOfMemoryError("candidate allocation failed");
       return null;};
     if(k==0)w.store.mux.failAfter=1;
     w.start();
     if(k==2){Check.put(w,false,0,128);Check.put(w,true,0,128);
       for(int j=0;j<300&&w.active!=0;j++)Thread.sleep(5);}
     send(w,k==6?3:0,100000);
     if(k==1||k==2)send(w,k,200000);
     if(k==7)send(w,0,50000);
     long stop=k==3?1599999:1600000;
     ck(w.finishWithin(stop,5000)&&w.saved&&w.error.isEmpty());
     ck(!w.idleAnchor264);ck(w.mux.frames[0]==w.videoCount);ck(!w.store.discarded&&w.store.published);
     ck(w.mux.previous[0]==stop&&w.active==0);
     if(k==2)ck(w.mux.frames[1]==2);
     ck(calls[0]==((k==0||k==2||k==4||k==6||k==7)?1:0));
   }
   System.out.println("PASS "+checks+" cadence, backoff, empty polls, reuse, mode OFF, gap, key, EOS and count assertions");
 }
}"""
with tempfile.TemporaryDirectory() as temp:
 d=Path(temp);f=d/'Idle265Test.java';f.write_text(code)
 files=list((base/'writer-tests').rglob('*.java'));m=next(a for a in files if a.name=='MediaMuxer.java')
 files.remove(m);mock=d/'MediaMuxer.java'
 mock.write_text(m.read_text().replace('b.get(0)!=(byte)55','(b.get(0)!=(byte)55 && b.getInt(0)!=1)').replace('public boolean failStop,allowVideoReorder;', 'public boolean failStop,allowVideoReorder=true;'))
 sp.run(['javac','-d',d,src/'Policy.java',src/'Writer.java',src/'ReplayLog.java',f,mock,*files],check=True)
 sp.run(['java','-cp',d,'com.hakunaalabs.screenrecorder.studio.Idle265Test'],check=True,timeout=20)
