package com.hakunaalabs.screenrecorder.studio;
import android.media.*;
import java.nio.ByteBuffer;
import java.io.IOException;
class TailTransaction264 {
 public static void main(String[] args)throws Exception {
  for(int kind=0;kind<10;kind++){
   final int mode=kind;Writer w=new Writer(null,false);w.videoFormat=new MediaFormat();ClipStore old=w.store,candidate=new ClipStore(null);int[] calls={0};
   if(kind==7)old.journalOK=false;
   if(kind!=5)w.idleTail264=(a,m,last,end,samples)->{
     calls[0]++;if(!old.journaled||a!=old||old.published||old.discarded)throw new AssertionError("original changed too early");
     if(mode==0){candidate.publish();return candidate;}
     if(mode==1)return null;
     if(mode==2)throw new IOException("unsupported");
     if(mode==3)throw new IllegalStateException("provider stopped");
     if(mode==6)return old;
     if(mode==8){old.replacementPending269=true;throw new IOException("uncertain publication");}
     if(mode==9){old.replacementPending269=true;candidate.publish();return candidate;}
     throw new AssertionError("unexpected callback");
   };
   Check.put(w,false,0,128);
   w.start();long end=kind==4?1000000:57650000;
   if(!w.finishWithin(end,5000))throw new AssertionError("writer timeout");
   if(kind==8){
     if(w.saved||w.error.isEmpty()||old.published||old.discarded||!old.closed)throw new AssertionError("uncertain publication must preserve both");
   }else if(!w.saved||!w.error.isEmpty())throw new AssertionError("did not preserve recording");
   if(kind==0){
     if(!candidate.published||!old.discarded||old.published||w.store!=candidate||!w.idleAnchor264)throw new AssertionError("replacement order");
   }else if(kind==9){if(!candidate.published||old.discarded||old.published||!old.closed||w.store!=candidate||!w.idleAnchor264)throw new AssertionError("journal owns cleanup");}
   else if(kind!=8&&(!old.published||old.discarded||candidate.published||w.store!=old||w.idleAnchor264!=(kind==6)))throw new AssertionError("original fallback");
   if(calls[0]!=(kind<=3||kind==6||kind>=8?1:0)||w.videoCount!=1)throw new AssertionError("scope/counter");
  }
  System.out.println("PASS 10 isolated finalization transaction cases: publish replacement, null, IO failure, runtime failure, short gap, disabled, same-path legacy replacement, journal failed, ambiguous publication deferred, journal owns cleanup");
 }
}
