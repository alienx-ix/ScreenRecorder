package com.hakunaalabs.screenrecorder.prototype;

import android.graphics.SurfaceTexture;
import android.opengl.*;
import android.os.Handler;
import android.os.Looper;
import android.view.Surface;
import java.io.IOException;
import java.nio.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * GPU-only orientation adapter. Projection produces a portrait SurfaceTexture.
 * Draw one external-OES quad, rotated CCW, directly to the landscape codec
 * input surface. The MP4 orientation hint rotates it clockwise for playback.
 * No bitmap, pixel readback, CPU frame copies, or synthetic frame repetition.
 */
final class RotateBridge extends Thread {
    private final Surface encoder;
    private final RecorderService service;
    private final int w,h;
    private Policy.FrameClock clock;
    private Policy.SourceAdmission admission;
    private final boolean lowContention;
    private volatile Looper glLooper;
    private Handler glHandler;
    private int clockRate,segment;
    private long lastCallback;
    final Policy.Times callbackGaps=new Policy.Times(),swaps=new Policy.Times();
    private boolean sourcePaced(){return clockRate>=service.screenForRate.maxHz;}
    private boolean queued;
    private long lastStamp=-1;
    private final Runnable acquire=this::acquireFrame;
    volatile int rateLimit;
    private final CountDownLatch ready=new CountDownLatch(1);
    private volatile boolean stop;
    volatile String error="";
    volatile Surface capture;
    volatile long arrivals,acquired,drawn,skipped,coalesced,slowSwap,maxSwapUs,admissionSkipped,deadlineMisses;
    private SurfaceTexture texture;
    private EGLDisplay display=EGL14.EGL_NO_DISPLAY;
    private EGLContext context=EGL14.EGL_NO_CONTEXT;
    private EGLSurface window=EGL14.EGL_NO_SURFACE;
    private int program,texId,position,uv,matrix,sampler;
    private FloatBuffer vertices,coords;
    private final float[] transform=new float[16];

    RotateBridge(RecorderService service,Surface encoder,int w,int h,int rate){
        super("GPU portrait adapter");this.service=service;this.encoder=encoder;
        this.w=w;this.h=h;rateLimit=rate;clockRate=rate;clock=new Policy.FrameClock(rate);
        lowContention=service.settings.mode==Profiles.AUTO||service.settings.mode==Profiles.MAX;admission=new Policy.SourceAdmission(rate);
    }
    Surface open() throws IOException {
        start();
        try {
            if(!ready.await(3000,TimeUnit.MILLISECONDS))throw new IOException("GPU adapter startup timed out");
        }catch(InterruptedException e){Thread.currentThread().interrupt();throw new IOException("GPU adapter interrupted",e);}
        if(capture==null||!error.isEmpty())throw new IOException(error.isEmpty()?"GPU adapter unavailable":error);
        return capture;
    }
    void setTargetRate(int rate){rateLimit=Math.max(Policy.MIN_CAPTURE,rate);}
    void requestFinish(){
        stop=true;
        Looper l=glLooper;if(l!=null)l.quit();
    }
    private static void require(boolean ok,String operation)throws IOException{
        if(!ok)throw new IOException(operation+" (EGL 0x"+Integer.toHexString(EGL14.eglGetError())+")");
    }
    private static FloatBuffer floats(float[] values){
        FloatBuffer b=ByteBuffer.allocateDirect(values.length*4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        b.put(values).position(0);return b;
    }
    private static int shader(int type,String code)throws IOException{
        int s=GLES20.glCreateShader(type);GLES20.glShaderSource(s,code);GLES20.glCompileShader(s);
        int[] ok=new int[1];GLES20.glGetShaderiv(s,GLES20.GL_COMPILE_STATUS,ok,0);
        if(ok[0]==0){String reason=GLES20.glGetShaderInfoLog(s);GLES20.glDeleteShader(s);throw new IOException("GPU shader: "+reason);}
        return s;
    }
    private void setup()throws IOException{
        display=EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        require(display!=EGL14.EGL_NO_DISPLAY,"EGL display");
        require(EGL14.eglInitialize(display,new int[2],0,new int[2],0),"EGL initialize");
        int[] attrs={EGL14.EGL_RED_SIZE,8,EGL14.EGL_GREEN_SIZE,8,EGL14.EGL_BLUE_SIZE,8,
            EGL14.EGL_ALPHA_SIZE,8,EGL14.EGL_RENDERABLE_TYPE,EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE,EGL14.EGL_WINDOW_BIT,EGLExt.EGL_RECORDABLE_ANDROID,1,EGL14.EGL_NONE};
        EGLConfig[] configs=new EGLConfig[1];int[] count=new int[1];
        require(EGL14.eglChooseConfig(display,attrs,0,configs,0,1,count,0)&&count[0]>0,"EGL recordable config");
        context=EGL14.eglCreateContext(display,configs[0],EGL14.EGL_NO_CONTEXT,
            new int[]{EGL14.EGL_CONTEXT_CLIENT_VERSION,2,EGL14.EGL_NONE},0);
        require(context!=EGL14.EGL_NO_CONTEXT,"EGL context");
        window=EGL14.eglCreateWindowSurface(display,configs[0],encoder,new int[]{EGL14.EGL_NONE},0);
        require(window!=EGL14.EGL_NO_SURFACE,"EGL codec surface");
        require(EGL14.eglMakeCurrent(display,window,window,context),"EGL make current");
        EGL14.eglSwapInterval(display,0);
        int[] range=new int[2],precision=new int[1];
        GLES20.glGetShaderPrecisionFormat(GLES20.GL_FRAGMENT_SHADER,GLES20.GL_HIGH_FLOAT,range,0,precision,0);
        String qualifier=precision[0]>0?"highp":"mediump";
        int vs=shader(GLES20.GL_VERTEX_SHADER,
            "attribute vec2 aPosition; attribute vec2 aUv; uniform mat4 uTransform; varying "+qualifier+" vec2 vUv;"+
            "void main(){ gl_Position=vec4(aPosition,0.,1.); vUv=(uTransform*vec4(aUv,0.,1.)).xy; }");
        int fs=shader(GLES20.GL_FRAGMENT_SHADER,
            "#extension GL_OES_EGL_image_external : require\n"+
            "precision "+qualifier+" float;\n"+
            "uniform samplerExternalOES uTexture; varying "+qualifier+" vec2 vUv; void main(){gl_FragColor=texture2D(uTexture,vUv);}");
        program=GLES20.glCreateProgram();GLES20.glAttachShader(program,vs);GLES20.glAttachShader(program,fs);
        GLES20.glLinkProgram(program);GLES20.glDeleteShader(vs);GLES20.glDeleteShader(fs);
        int[] ok=new int[1];GLES20.glGetProgramiv(program,GLES20.GL_LINK_STATUS,ok,0);
        if(ok[0]==0)throw new IOException("GPU program failed: "+GLES20.glGetProgramInfoLog(program));
        position=GLES20.glGetAttribLocation(program,"aPosition");uv=GLES20.glGetAttribLocation(program,"aUv");
        matrix=GLES20.glGetUniformLocation(program,"uTransform");sampler=GLES20.glGetUniformLocation(program,"uTexture");
        if(position<0||uv<0||matrix<0||sampler<0)throw new IOException("GPU shader interface");
        int[] ids=new int[1];GLES20.glGenTextures(1,ids,0);texId=ids[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,texId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MIN_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_MAG_FILTER,GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_WRAP_S,GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES,GLES20.GL_TEXTURE_WRAP_T,GLES20.GL_CLAMP_TO_EDGE);
        texture=new SurfaceTexture(texId);
        texture.setDefaultBufferSize(w,h);
        texture.setOnFrameAvailableListener(s->onFrame(),glHandler);
        vertices=floats(new float[]{-1,-1,1,-1,-1,1,1,1});
        coords=floats(Policy.ROTATED_UV);
        GLES20.glViewport(0,0,h,w);
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);GLES20.glUniform1i(sampler,0);
        GLES20.glEnableVertexAttribArray(position);GLES20.glEnableVertexAttribArray(uv);
        GLES20.glVertexAttribPointer(position,2,GLES20.GL_FLOAT,false,0,vertices);
        GLES20.glVertexAttribPointer(uv,2,GLES20.GL_FLOAT,false,0,coords);
        if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)throw new IOException("GPU initialization failed");
        capture=new Surface(texture);
    }
    private void updateClock(){
        int rate=rateLimit;
        if(rate!=clockRate){clockRate=rate;clock=new Policy.FrameClock(rate);admission.setRate(rate);}
        if(segment!=service.segment){segment=service.segment;clock.reset();admission.reset();lastStamp=-1;lastCallback=0;}
    }
    private void onFrame(){
        if(stop)return;
        updateClock();
        long now=System.nanoTime();
        if(lastCallback!=0)callbackGaps.add((now-lastCallback)/1000);
        lastCallback=now;arrivals++;
        if(lowContention){acquireFrame();return;}
        if(queued){coalesced++;return;}
        // Callback and EGL share this looper. At panel peak the producer
        // already supplies the clock. A second timer adds jitter and latency.
        long delay=sourcePaced()?0:clock.delay(now);
        queued=true;
        if(delay==0)acquireFrame();
        else glHandler.postDelayed(acquire,(delay+999999)/1000000);
    }
    private void acquireFrame(){
        queued=false;
        if(stop)return;
        try{
            updateClock();
            long acquiredAt=System.nanoTime();
            texture.updateTexImage();acquired++;
            long stamp=texture.getTimestamp();
            if(service.paused||service.stopping){skipped++;clock.reset();admission.reset();return;}
            if(!Policy.FrameClock.unique(stamp,lastStamp)){skipped++;return;}
            lastStamp=stamp;
            if(lowContention&&!sourcePaced()&&!admission.accept(stamp)){admissionSkipped++;skipped++;return;}
            if(!lowContention&&!sourcePaced())clock.acquired(acquiredAt);
            texture.getTransformMatrix(transform);
            GLES20.glUniformMatrix4fv(matrix,1,false,transform,0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP,0,4);
            if(GLES20.glGetError()!=GLES20.GL_NO_ERROR)throw new IOException("GPU draw failed");
            require(EGLExt.eglPresentationTimeANDROID(display,window,stamp),"GPU presentation time");
            long before=System.nanoTime();
            require(EGL14.eglSwapBuffers(display,window),"GPU codec swap");
            long us=(System.nanoTime()-before)/1000;
            swaps.add(us);maxSwapUs=Math.max(maxSwapUs,us);if(us>20000)slowSwap++;if(lowContention&&Policy.missedSwapDeadline(us,clockRate))deadlineMisses++;
            drawn++;
        }catch(Exception ex){
            if(!stop)error="GPU orientation path failed: "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage());
            android.util.Log.w("Studio","GPU orientation bridge",ex);
            Looper l=glLooper;if(l!=null)l.quit();
        }
    }
    @Override public void run(){
        try{
            Looper.prepare();glLooper=Looper.myLooper();glHandler=new Handler(glLooper);
            segment=service.segment;
            if(!stop){setup();ready.countDown();if(!stop)Looper.loop();}
        }catch(Exception ex){
            if(!stop)error="GPU orientation path failed: "+(ex.getMessage()==null?ex.getClass().getSimpleName():ex.getMessage());
            android.util.Log.w("Studio","GPU orientation bridge",ex);
        }finally{
            ready.countDown();
            if(texture!=null)try{texture.setOnFrameAvailableListener(null);}catch(RuntimeException ignored){}
            if(glHandler!=null)glHandler.removeCallbacksAndMessages(null);
            if(capture!=null){capture.release();capture=null;}
            if(texture!=null)texture.release();
            if(context!=EGL14.EGL_NO_CONTEXT){
                if(program!=0)GLES20.glDeleteProgram(program);
                if(texId!=0)GLES20.glDeleteTextures(1,new int[]{texId},0);
            }
            if(display!=EGL14.EGL_NO_DISPLAY){
                EGL14.eglMakeCurrent(display,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_SURFACE,EGL14.EGL_NO_CONTEXT);
                if(window!=EGL14.EGL_NO_SURFACE)EGL14.eglDestroySurface(display,window);
                if(context!=EGL14.EGL_NO_CONTEXT)EGL14.eglDestroyContext(display,context);
                EGL14.eglReleaseThread();EGL14.eglTerminate(display);
            }
        }
    }
}
