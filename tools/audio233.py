"""Exercise actual AudioWorker with instrumented Android test doubles."""
import subprocess as sp,tempfile
from pathlib import Path
root=Path(__file__).resolve().parent
src=next((root.parent/'app/src/main').rglob('AudioWorker.java')).parent
with tempfile.TemporaryDirectory() as tmp:
 d=Path(tmp)
 def add(package,name,body):
  (d/(name+'.java')).write_text('package '+package+'; public class '+name+'{'+body+'}')
 def media(name,body):add('android.media',name,body)
 add("android","Manifest",'public static class permission{public static String RECORD_AUDIO="record";}')
 add("android.content.pm","PackageManager","public static int PERMISSION_GRANTED=0;")
 add("android.os","Build","public static class VERSION{public static int SDK_INT=36;}")
 add("android.os","Process","public static int THREAD_PRIORITY_AUDIO=1;public static void setThreadPriority(int x){}")
 add("android.os","SystemClock","public static long elapsedRealtime(){return System.nanoTime()/1000000;}public static void sleep(long t){try{Thread.sleep(t);}catch(Exception e){}}")
 add("android.util","Log","public static int w(String a,String b,Throwable e){e.printStackTrace();return 0;}")
 add("android.media.projection","MediaProjection","")
 media("AudioAttributes","public static int USAGE_GAME=1,USAGE_MEDIA=2,USAGE_UNKNOWN=3;")
 media("AudioFormat","""public static int CHANNEL_IN_STEREO=1,CHANNEL_IN_MONO=2,ENCODING_PCM_16BIT=3;
 public static class Builder{public Builder setSampleRate(int x){return this;}public Builder setChannelMask(int x){return this;}
 public Builder setEncoding(int x){return this;}public AudioFormat build(){return new AudioFormat();}}""")
 media("MediaRecorder","public static class AudioSource{public static int MIC=1;}")
 media("AudioPlaybackCaptureConfiguration","""public static class Builder{public Builder(Object x){}
 public Builder addMatchingUsage(int x){return this;} public AudioPlaybackCaptureConfiguration build(){return null;}}""")
 media("AudioRecord","""public static volatile int reads,live; public static int RECORDSTATE_RECORDING=1,STATE_INITIALIZED=1,READ_NON_BLOCKING=0;
 public static int getMinBufferSize(int a,int b,int c){return 4096;}
 public AudioRecord(int...a){} public int getState(){return 1;} public void startRecording(){live++;}
 public int getRecordingState(){return 1;}public void stop(){live--;}public void release(){}
 public int read(short[] data,int start,int size,int mode){reads++;java.util.Arrays.fill(data,(short)333);return size;}
 public static class Builder{public Builder setAudioFormat(AudioFormat x){return this;}public Builder setBufferSizeInBytes(int x){return this;}
 public Builder setAudioPlaybackCaptureConfig(Object a){return this;}public AudioRecord build(){return new AudioRecord();}}""")
 media("MediaFormat","""public static String KEY_AAC_PROFILE="",KEY_BIT_RATE="",KEY_MAX_INPUT_SIZE="",MIMETYPE_AUDIO_AAC="";
 public static MediaFormat createAudioFormat(String s,int a,int b){return new MediaFormat();}public void setInteger(String s,int v){}""")
 media("MediaCodecInfo","public static class CodecProfileLevel{public static int AACObjectLC=2;}")
 media("MediaCodec","""public static final int INFO_OUTPUT_FORMAT_CHANGED=-2,BUFFER_FLAG_CODEC_CONFIG=2,BUFFER_FLAG_END_OF_STREAM=4,CONFIGURE_FLAG_ENCODE=1;
 public static class BufferInfo{public int flags,size;public long presentationTimeUs;}
 public static MediaCodec createEncoderByType(String n){return new MediaCodec();}public void configure(Object...o){}
 public void start(){}public void stop(){}public void release(){}
 public int dequeueInputBuffer(int i){return 0;}public static volatile int packets;boolean end;long last=-1;
 public int dequeueOutputBuffer(BufferInfo b,long n){if(!end)return -1;b.flags=4;return 0;}
 public java.nio.ByteBuffer getInputBuffer(int i){return java.nio.ByteBuffer.allocate(4096);}
 public void queueInputBuffer(int i,int o,int n,long pts,int flags){
 if(flags==4)end=true;else{if(pts<=last)throw new AssertionError();last=pts;packets++;}}
 public MediaFormat getOutputFormat(){return null;}public void releaseOutputBuffer(int i,boolean b){} public java.nio.ByteBuffer getOutputBuffer(int i){return null;}""")
 (d/'Test.java').write_text('''package com.hakunaalabs.screenrecorder.prototype;
 import android.media.*;
 class Writer{volatile boolean videoOnly,wantAudio=true;String error="";MediaFormat audioFormat;void put(Object...o){}}
 class RecorderService{
 volatile boolean paused,stopping;volatile int segment,videoSegment;
 int checkSelfPermission(String name){return 0;}long activeUs(){return System.nanoTime()/1000;}
 synchronized void pause(boolean p){if(!p)videoSegment=++segment;paused=p;notifyAll();}
 synchronized void stop(){stopping=true;notifyAll();}
 }
 class Test{
 static void check(boolean b){if(!b)throw new AssertionError();}
 static void await(java.util.function.BooleanSupplier ok)throws Exception{
 for(int i=0;i<1000&&!ok.getAsBoolean();i++)Thread.sleep(2);check(ok.getAsBoolean());}
 public static void main(String[]args)throws Exception{
 AudioWorker pcmTest=new AudioWorker(new RecorderService(),null,new Writer(),3);
 pcmTest.aac=new MediaCodec();
 java.lang.reflect.Method encode=AudioWorker.class.getDeclaredMethod("encode",short[].class,int.class,short[].class,int.class,int.class);
 encode.setAccessible(true);
 java.util.Random rng=new java.util.Random(235);
 short[] mono=new short[1024],stereo=new short[2048];
 for(int call=0;call<600;call++){
   for(int j=0;j<2048;j++){stereo[j]=(short)rng.nextInt();if(j<1024)mono[j]=(short)rng.nextInt();}
   int frames=1+rng.nextInt(1024);
   int m=call%4==0?0:call%4==3?frames/2:frames;
   int dev=call%4==1?0:2*frames;
   encode.invoke(pcmTest,mono,m,stereo,dev,frames);
   for(int i=0;i<frames*2;i++){
     int mic=i/2<m?mono[i/2]:0,sys=i<dev?stereo[i]:0;
     int expected=m>0&&dev>0?(mic*5+sys*4)/9:mic+sys;
     check(pcmTest.mixed[2*i]==(byte)expected&&pcmTest.mixed[2*i+1]==(byte)(expected>>8));
   }
 }
 System.out.println("PASS 600 PCM blocks byte-identical to previous mixer, including partial and negative samples");
 for(int mode=1;mode<=3;mode++){
 RecorderService s=new RecorderService();AudioWorker w=new AudioWorker(s,null,new Writer(),mode);w.setDaemon(true);w.start();
 for(int i=0;i<50;i++){
 int n=MediaCodec.packets;await(()->MediaCodec.packets>n);
 s.pause(true);await(()->AudioRecord.live==0);
 int r=AudioRecord.reads;Thread.sleep(i==0?1300:2);
 check(AudioRecord.reads==r&&w.isAlive());
 if(i<49)s.pause(false);
 }
 s.stop();w.join(700);check(!w.isAlive()&&w.warning.isEmpty()&&AudioRecord.live==0);
 System.out.println("PASS audio mode "+mode+" 50 pauses, 49 restarts, no paused reads, monotonic PCM input timestamps and stop while paused");
 }
 }
 }''')
 sp.run(['javac','-d',d,src/'AudioWorker.java',src/'Policy.java',*d.glob('*.java')],check=True)
 sp.run(['java','-cp',d,'com.hakunaalabs.screenrecorder.prototype.Test'],timeout=35,check=True)
