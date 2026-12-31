package com.hakunaalabs.screenrecorder.studio;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
public class LateSave241Test {
 static int n;
 static void check(boolean pass,String why){if(!pass)throw new AssertionError(why);n++;}
 public static void main(String[] args)throws Exception{
  LateSave241 g=new LateSave241();
  check(!g.active(),"initial idle");
  check(LateSave241.FOREGROUND_GRACE_MS>8000&&LateSave241.FOREGROUND_GRACE_MS<180000,"bounded short foreground budget");
  Object a=new Object(),b=new Object();
  check(!g.hold(null)&&!g.release(null),"null rejected");
  check(g.hold(a)&&g.active(),"timeout reserves ownership");
  check(!g.hold(b)&&!g.release(b)&&g.active(),"another writer cannot replace ownership");
  check(g.release(a)&&!g.active(),"actual completion releases");
  check(!g.release(a),"duplicate completion harmless");
  for(int i=0;i<250;i++){
   CountDownLatch start=new CountDownLatch(1),done=new CountDownLatch(2);
   AtomicInteger held=new AtomicInteger();
   Thread x=new Thread(()->{try{start.await();if(g.hold(a))held.incrementAndGet();}catch(Exception ex){throw new RuntimeException(ex);}finally{done.countDown();}});
   Thread y=new Thread(()->{try{start.await();if(g.hold(b))held.incrementAndGet();}catch(Exception ex){throw new RuntimeException(ex);}finally{done.countDown();}});
   x.start();y.start();start.countDown();done.await();
   check(held.get()==1&&g.active(),"one owner under race");
   check(g.release(a)||g.release(b),"release only winning owner");
   check(!g.active(),"idle again");
  }
  System.out.println("PASS "+n+" late-writer ownership and completion assertions");
 }
}
