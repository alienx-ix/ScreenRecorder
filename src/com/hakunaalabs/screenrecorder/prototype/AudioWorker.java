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
    volatile boolean signal;
    final Policy.AudioClock clock=new Policy.AudioClock();
    final byte[] mixed=new byte[N*4];
    final ShortBuffer pcm=ByteBuffer.wrap(mixed).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer();
    int inputWaits;
    AudioRecord mic,system;
    MediaCodec aac;
    long outputPts=-1;
    final MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    AudioWorker(RecorderService s,MediaProjection p,Writer w,int m){
        super("AAC input");service=s;projection=p;writer=w;mode=m;
    }

    static int bytes(int mask) {
        return Math.max(16384,AudioRecord.getMinBufferSize(HZ,mask,AudioFormat.ENCODING_PCM_16BIT)*2);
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
                    outputPts=Policy.audioPts(outputPts,info.presentationTimeUs);
                    writer.put(true,aac.getOutputBuffer(i),info,outputPts);
                }
                if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)return true;
            }finally{aac.releaseOutputBuffer(i,false);}
        }
        return false;
    }
    private void encode(short[] mono,int m,short[] stereo,int d,int frames) throws IOException {
        long pts=clock.next(service.activeUs(),frames);
        int index=aac.dequeueInputBuffer(6000);
        // A full output queue can keep the next input buffer from becoming free.
        // Drain and retry within one PCM block instead of losing the whole block.
        if(index<0){
            drain(4000);
            index=aac.dequeueInputBuffer(10000);
            if(index<0){missed++;return;}
        }
        ByteBuffer b=aac.getInputBuffer(index);
        b.clear();
        if(m==0&&d==2*frames){
            // Stereo playback already has the AAC channel layout.
            pcm.clear();pcm.put(stereo,0,d);
            if(!signal)for(int i=0;i<d;i++)if(stereo[i]!=0){signal=true;break;}
        }else if(d==0&&m==frames){
            for(int i=0;i<m;i++){
                int v=mono[i],k=i*4;
                mixed[k]=mixed[k+2]=(byte)v;mixed[k+1]=mixed[k+3]=(byte)(v>>8);
                if(v!=0)signal=true;
            }
        }else{
            int peaks=0;
            for(int i=0;i<2*frames;i++){
                int voice=i/2<m?mono[i/2]:0;
                int sound=i<d?stereo[i]:0;
                // 5/9 + 4/9 provides headroom without clipping two loud inputs.
                int sample=(m>0 && d>0)?(voice*5+sound*4)/9:voice+sound;
                mixed[2*i]=(byte)sample;
                mixed[2*i+1]=(byte)(sample>>8);
                peaks|=sample;
            }
            if(peaks!=0)signal=true;
        }
        b.put(mixed,0,4*frames);
        aac.queueInputBuffer(index,0,frames*4,pts,0);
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
            f.setInteger(MediaFormat.KEY_BIT_RATE,192000);
            f.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,4*N);
            aac=MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            aac.configure(f,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);aac.start();
            short[] mono=new short[N],stereo=new short[N*2];
            long lastRead=SystemClock.elapsedRealtime();
            int seen=service.segment;
            int gotMic=0,gotDevice=0;
            int micLate=0,deviceLate=0;
            while(!done && !writer.videoOnly && writer.error.isEmpty()){
                if(service.paused || seen!=service.segment){
                    // Do not retain samples in the platform FIFO across a pause.
                    release(mic);mic=null;release(system);system=null;
                    gotMic=gotDevice=micLate=deviceLate=0;clock.reset();
                    drain(0);
                    synchronized(service){
                        while(service.paused&&!service.stopping&&!done&&!writer.videoOnly&&writer.error.isEmpty())
                            service.wait(1000);
                        if(service.stopping||done||writer.videoOnly||!writer.error.isEmpty())break;
                        seen=service.segment;
                    }
                    if((mode&1)!=0)mic=create(false);
                    if((mode&2)!=0)system=create(true);
                    if(mic==null&&system==null)throw new IOException("Audio restart failed");
                    if(mode==3)warning=mic==null?"Microphone unavailable. Device audio only.":
                        system==null?"Device audio unavailable. Microphone only.":"";
                    lastRead=SystemClock.elapsedRealtime();
                    continue;
                }
                drain(0);
                // Some sources release several blocks at once. Keep PCM on the same
                // active clock as video instead of encoding a future pause boundary.
                if(!service.paused && seen==service.segment && clock.last>service.activeUs()) {
                    SystemClock.sleep(4);continue;
                }
                if(mic!=null && gotMic<N) {
                    int n=mic.read(mono,gotMic,N-gotMic,AudioRecord.READ_NON_BLOCKING);
                    if(n<0){
                        if(system==null)throw new IOException("Mic read");
                        release(mic);mic=null;warning="Microphone lost. Device audio only.";n=0;
                    }
                    gotMic+=n;
                }
                if(system!=null && gotDevice<2*N) {
                    int n=system.read(stereo,gotDevice,2*N-gotDevice,AudioRecord.READ_NON_BLOCKING);
                    if(n<0){
                        if(mic==null)throw new IOException("Playback read");
                        release(system);system=null;warning="Device audio lost. Microphone only.";n=0;
                    }
                    gotDevice+=n;
                }
                long now=SystemClock.elapsedRealtime();
                if((mic!=null && gotMic<N)||(system!=null && gotDevice<2*N)) {
                    if(now-lastRead<28 || (gotMic<N && gotDevice<2*N)){
                        if(service.paused||seen!=service.segment)continue;
                        if(now-lastRead>1200)throw new IOException("Audio timeout");
                        inputWaits++;
                        SystemClock.sleep(Policy.pcmWait(gotMic,gotDevice,mic!=null,system!=null,now-lastRead));continue;
                    }
                }
                // Bound the time one stalled input can hold back a healthy
                // source. Never insert extra video frames or stretch PCM.
                if(mic!=null&&system!=null&&!service.paused){
                    micLate=gotMic==0?micLate+1:0;
                    deviceLate=gotDevice==0?deviceLate+1:0;
                    if(micLate>=8){
                        release(mic);mic=null;warning="Microphone stalled. Device audio only.";
                    }else if(deviceLate>=8){
                        release(system);system=null;warning="Device audio stalled. Microphone only.";
                    }
                    if(gotMic==0||gotDevice==0)missed++;
                }
                lastRead=now;
                int m=gotMic,d=gotDevice;gotMic=0;gotDevice=0;
                // Reopened sources belong to this active segment. A paused
                // video surface can remain unchanged while audio continues.
                if(service.paused || seen!=service.segment) {
                    micLate=deviceLate=0;clock.reset();continue;
                }
                if((m>0 && m<N) || (d>0 && d<2*N))missed++;
                encode(mono,m,stereo,d,N);
            }
            if(!writer.videoOnly && writer.error.isEmpty()){
                int remaining=Math.max(gotMic,gotDevice/2);
                if(remaining>0 && !service.paused && seen==service.segment)
                    encode(mono,gotMic,stereo,gotDevice,remaining);
                long deadline=SystemClock.elapsedRealtime()+800;
                int index=-1;
                while(index<0 && SystemClock.elapsedRealtime()<deadline){
                    drain(0);
                    index=aac.dequeueInputBuffer(10000);
                }
                if(index>=0){
                    aac.queueInputBuffer(index,0,0,Policy.audioPts(clock.last,service.activeUs()),
                            MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    while(SystemClock.elapsedRealtime()<deadline)if(drain(15000))return;
                }
                warning="Audio drain timed out. Check the end of the clip.";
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
