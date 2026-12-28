package com.hakunaalabs.screenrecorder.prototype;

import android.media.*;
import android.media.projection.MediaProjection;
import android.os.*;
import java.nio.*;
import java.io.IOException;

final class AudioWorker extends Thread {
    static final int HZ=48000, N=1024;
    final RecorderService service;
    final MediaProjection projection;
    final Writer writer;
    final int mode;
    volatile boolean done;
    volatile String warning="";
    int missed;
    AudioRecord mic,system;
    MediaCodec aac;
    long outputPts=-1;
    final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    AudioWorker(RecorderService s,MediaProjection p,Writer w,int m){
        super("AAC input");service=s;projection=p;writer=w;mode=m;
    }

    static int bytes(int mask) {
        return Math.max(32768,AudioRecord.getMinBufferSize(HZ,mask,AudioFormat.ENCODING_PCM_16BIT)*2);
    }
    private AudioRecord create(boolean playback){
        if(service.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED)return null;
        AudioRecord r=null;
        try{
            if(playback){
                if(Build.VERSION.SDK_INT<29)return null;
                AudioPlaybackCaptureConfiguration cap=new AudioPlaybackCaptureConfiguration.Builder(projection)
                    .addMatchingUsage(AudioAttributes.USAGE_GAME)
                    .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                    .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
                AudioFormat format=new AudioFormat.Builder().setSampleRate(HZ)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT).build();
                r=new AudioRecord.Builder().setAudioFormat(format)
                    .setBufferSizeInBytes(bytes(AudioFormat.CHANNEL_IN_STEREO))
                    .setAudioPlaybackCaptureConfig(cap).build();
            }else {
                r=new AudioRecord(MediaRecorder.AudioSource.MIC,HZ,AudioFormat.CHANNEL_IN_MONO,
                        AudioFormat.ENCODING_PCM_16BIT,bytes(AudioFormat.CHANNEL_IN_MONO));
            }
            if(r.getState()==AudioRecord.STATE_INITIALIZED) {
                r.startRecording();
                if(r.getRecordingState()==AudioRecord.RECORDSTATE_RECORDING)return r;
            }
        }catch(SecurityException denied){
            warning="Audio permission was revoked.";
        }catch(RuntimeException ignored){}
        release(r);return null;
    }
    static void release(AudioRecord r) {
        if(r==null)return;
        try{r.stop();}catch(Exception ignored){}
        try{r.release();}catch(Exception ignored){}
    }
    boolean drain(long waitUs) throws IOException {
        for(int attempt=0;attempt<16;attempt++){
            int i=aac.dequeueOutputBuffer(info,attempt==0?waitUs:0);
            if(i==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){ writer.audioFormat=aac.getOutputFormat();continue; }
            if(i<0)return false;
            try{
                if(info.size>0 && (info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0) {
                    outputPts=Math.max(outputPts+1,info.presentationTimeUs);
                    writer.put(true,aac.getOutputBuffer(i),info,outputPts);
                }
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)return true;
            }finally{aac.releaseOutputBuffer(i,false);}
        }
        return false;
    }
    @Override public void run() {
        try {
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO);
            if((mode&1)!=0)mic=create(false);
            if((mode&2)!=0)system=create(true);
            if(mic==null && system==null)throw new IOException("No audio source");
            if(mode==3 && mic==null)warning="Microphone unavailable. Device audio only.";
            if(mode==3 && system==null)warning="Device audio unavailable. Microphone only.";
            if(done||writer.videoOnly)return;
            MediaFormat f=MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC,HZ,2);
            f.setInteger(MediaFormat.KEY_AAC_PROFILE,MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            f.setInteger(MediaFormat.KEY_BIT_RATE,160000);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,4*N);
            aac=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            aac.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);aac.start();
            short[] mono=new short[N],stereo=new short[N*2];
            long base=-1,frames=0,lastRead=SystemClock.elapsedRealtime();
            int seen=service.segment;
            int gotMic=0,gotDevice=0;
            while(!done && !writer.videoOnly && writer.error.isEmpty()){
                drain(0);
                if(mic!=null && gotMic<N) {
                    int n=mic.read(mono,gotMic,N-gotMic,AudioRecord.READ_NON_BLOCKING);
                    if(n<0)throw new IOException("Mic read");
                    gotMic+=n;
                }
                if(system!=null && gotDevice<2*N) {
                    int n=system.read(stereo,gotDevice,2*N-gotDevice,AudioRecord.READ_NON_BLOCKING);
                    if(n<0)throw new IOException("Playback read");
                    gotDevice+=n;
                }
                long now=SystemClock.elapsedRealtime();
                if((mic!=null && gotMic<N)||(system!=null && gotDevice<2*N)) {
                    if(now-lastRead<45 || (gotMic<N && gotDevice<2*N)){
                        if(now-lastRead>1200)throw new IOException("Audio timeout");
                        SystemClock.sleep(3);continue;
                    }
                }
                lastRead=now;
                int m=gotMic,d=gotDevice;gotMic=0;gotDevice=0;
                if(service.paused || seen!=service.segment) {
                    base=-1;seen=service.segment;frames=0;continue;
                }
                long clock=Math.max(0,service.activeUs()-N*1000000L/HZ);
                if(base<0){base=clock; frames=0;}
                long pts=base+frames*1000000L/HZ;
                if(clock-pts>100000){base+=clock-pts;pts=clock;}
                frames+=N;
                int index=aac.dequeueInputBuffer(10000);
                if(index<0){missed++;continue;}
                ByteBuffer b=aac.getInputBuffer(index);
                b.clear();b.order(ByteOrder.LITTLE_ENDIAN);
                for(int i=0;i<2*N;i++){
                    int voice=i/2<m?mono[i/2]:0;
                    int sound=i<d?stereo[i]:0;
                    int sample=(mic!=null && system!=null)?(voice*5+sound*4)/8:voice+sound;
                    b.putShort((short)Math.max(-32768,Math.min(32767,sample)));
                }
                aac.queueInputBuffer(index,0,N*4,pts,0);
            }
            if(!writer.videoOnly && writer.error.isEmpty()){
                drain(0);
                int index=aac.dequeueInputBuffer(50000);
                if(index>=0){
                    aac.queueInputBuffer(index,0,0,Math.max(0,base)+frames*1000000L/HZ,
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    long deadline=SystemClock.elapsedRealtime()+700;
                    while(SystemClock.elapsedRealtime()<deadline && !drain(15000)) {}
                }
            }
        } catch(Exception ex) {
            warning=outputPts>=0?"Audio ended early.":"Audio unavailable. Video only.";
            if(outputPts<0)writer.wantAudio=false;
            android.util.Log.w("Studio","Audio",ex);
        } finally {
            if(writer.audioFormat==null)writer.wantAudio=false;
            release(mic);release(system);
            if(aac!=null){
                try{aac.stop();}catch(RuntimeException ignored){}
                try{aac.release();}catch(RuntimeException ignored){}
            }
        }
    }
}
