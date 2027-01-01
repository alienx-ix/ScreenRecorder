package com.hakunaalabs.screenrecorder.prototype;
import java.util.*;
final class GalleryFilter284Test {
 static int assertions;
 static void check(boolean ok,String msg){assertions++;if(!ok)throw new AssertionError(msg);}
 static final Locale L=Locale.US;
 static final TimeZone UTC=TimeZone.getTimeZone("UTC");
 static final long NOW=1798794000000L;
 static String uri(int i){return "content://media/external/video/media/"+i;}
 static String file(int i){return String.format(L,"Studio_20270101_140000_%03d.mp4",i);}
 static long date(int i){return NOW-i*1000L;}
 static String key(int i){return GalleryFilter284.key(uri(i),file(i),date(i));}
 static ClipPage960 run(GalleryFilter284 f,int n,int page){
   ClipPage960 p=new ClipPage960(true,page);
   for(int i=0;i<n;i++)if(f.matches(uri(i),file(i),date(i)))p.match(i);
   return p;
 }
 public static void main(String[] args){
   for(int n:new int[]{0,1,11,12,13,24,25,100,1000,10000}){
     Map<String,Object> prefs=new HashMap<>();
     if(n>0){prefs.put("fav275."+key(n-1),true);prefs.put("clipTitle272."+key(n-1),"Unique Needle");}
     for(int mode=0;mode<3;mode++){
       String q=mode==0?"NEEDLE":"";
       if(mode==1)continue;
       GalleryFilter284 f=new GalleryFilter284(mode,q,prefs,NOW,L,UTC);
       ClipPage960 p=run(f,n,0);
       check(p.total==(n==0?0:1),"global match count "+n);
       check(p.count==(n==0?0:1),"global page size");
       if(n>0)check(p.positions[0]==n-1,"oldest actual file returned");
       check(run(f,n,999).start==0,"clamp stale pages");
     }
   }
   Random r=new Random(284);
   for(int trial=0;trial<2000;trial++){
     int n=r.nextInt(400),page=r.nextInt(45);Map<String,Object> prefs=new HashMap<>();
     ArrayList<Integer> expected=new ArrayList<>();
     for(int i=0;i<n;i++){if(r.nextBoolean()){prefs.put("fav275."+key(i),true);if(i%3==0){prefs.put("clipTitle272."+key(i),"Alpha");expected.add(i);}}}
     GalleryFilter284 f=new GalleryFilter284(2,"alpha",prefs,NOW,L,UTC);
     ClipPage960 p=run(f,n,page);
     int start=expected.isEmpty()?0:Math.min(page,(expected.size()-1)/12)*12;
     check(p.total==expected.size(),"count");check(p.start==start,"clamped start");
     check(p.count==Math.min(12,expected.size()-start),"bounded page count");
     for(int i=0;i<p.count;i++)check(p.positions[i]==expected.get(start+i),"URI identity/order");
   }
   TimeZone ny=TimeZone.getTimeZone("America/New_York");
   Calendar c=Calendar.getInstance(ny,L);c.clear();c.set(2026,Calendar.MARCH,8,12,0);
   long spring=c.getTimeInMillis();c.set(Calendar.HOUR_OF_DAY,0);long begin=c.getTimeInMillis();c.add(Calendar.DATE,1);long end=c.getTimeInMillis();
   GalleryFilter284 today=new GalleryFilter284(1,"",Collections.emptyMap(),spring,L,ny);
   check(end-begin==23*3600000L,"DST fixture");
   check(!today.matches("a","a",begin-1),"yesterday");check(today.matches("a","a",begin),"day boundary");
   check(today.matches("a","a",end-1),"last millisecond");check(!today.matches("a","a",end),"tomorrow");
   Map<String,Object> prefs=new HashMap<>();prefs.put("clipTitle272."+key(1),"Same");prefs.put("clipTitle272."+key(2),"Same");prefs.put("fav275."+key(2),true);
   GalleryFilter284 dup=new GalleryFilter284(2,"same",prefs,NOW,L,UTC);
   check(!dup.matches(uri(1),file(1),date(1)),"unfavorited identical title excluded");
   check(dup.matches(uri(2),file(2),date(2)),"favorite identity preserved");
   GalleryFilter284 original=new GalleryFilter284(0,file(2),prefs,NOW,L,UTC);
   check(original.matches(uri(2),file(2),date(2)),"original-name search remains possible");
   GalleryFilter284 empty=new GalleryFilter284(0,"  ",prefs,NOW,L,UTC);
   check(!empty.active(),"blank query");check(empty.matches(uri(3),file(3),date(3)),"all mode");
   System.out.println(assertions+" checks passed (standalone metadata predicate + reference page selector; not an APK runtime test)");
 }
}
