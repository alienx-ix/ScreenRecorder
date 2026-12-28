package com.hakunaalabs.screenrecorder.prototype;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;
import android.media.MediaRecorder;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.Process;
import android.os.SystemClock;
import android.util.Range;
import android.provider.MediaStore;
import android.view.Surface;
import android.view.WindowManager;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 1MB Recorder v0.2.22: ChatGPT merge writer/pacing/learning. Direct MediaCodec
 * Surface engine (full screen smooth); System/Both = Direct MediaCodec.
 * MediaProjection -> VirtualDisplay -> MediaCodec input Surface ->
 * MediaMuxer, with optional AAC audio (internal playback capture,
 * microphone, or both mixed) muxed into the same MP4.
 *
 * Frames never touch the CPU and there is no extra GPU pass, no
 * software encode and no frame copying. No repeat-previous-frame:
 * the encoded FPS is the real FPS. Clean display-refresh divisor FPS
 * only, hardware encoder verified, quality bitrate, countdown inside
 * the service, thermal guard and a direct muxer write.
 *
 * Pause: encoded video/audio samples are discarded while paused and
 * timestamps are rebased on resume (video resumes on a requested sync
 * frame), so the output has no gap and stays monotonic. Stop while
 * paused discards until EOS, so paused frames never enter the file.
 *
 * Muxer gating: MediaMuxer is started only after every enabled track's
 * output format is known; samples arriving earlier are buffered.
 */
public class RecorderService extends Service {
    public static final String ACTION_START = "action.START";
    public static final String ACTION_STOP = "action.STOP";
    public static final String ACTION_PAUSE = "action.PAUSE";
    public static final String ACTION_RESUME = "action.RESUME";
    public static final String ACTION_CANCEL_COUNTDOWN = "action.CANCEL_COUNTDOWN";
    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";
    public static final String EXTRA_WIDTH = "width";
    public static final String EXTRA_HEIGHT = "height";
    public static final String EXTRA_FPS = "fps";
    public static final String EXTRA_BITRATE = "bitrate";
    public static final String EXTRA_DENSITY_DPI = "densityDpi";
    public static final String EXTRA_AUDIO_MODE = "audioMode";
    public static final String EXTRA_CODEC = "codec";
    public static final String EXTRA_BITRATE_FACTOR = "bitrateFactor";
    public static final String EXTRA_WANTED_FPS = "wantedFps";
    public static final String EXTRA_GAME_MODE = "gameMode";
    public static final String EXTRA_START_ROTATION = "startRotation";
    public static final String EXTRA_DEVICE_MAX_NOTE = "deviceMaxNote";
    public static final String EXTRA_ENCODER_MAX = "encoderMax";
    public static final String EXTRA_GUARD_NOTE = "guardNote";

    public static final int CODEC_H264 = 0;
    public static final int CODEC_HEVC = 1;

    public static final int AUDIO_INTERNAL = 0;
    public static final int AUDIO_MIC = 1;
    public static final int AUDIO_BOTH = 2;
    public static final int AUDIO_NONE = 3;

    private static final String CHANNEL_ID = "screen_recorder";
    private static final int NOTIFICATION_ID = 4711;
    private static final int AUDIO_SAMPLE_RATE = 48000;
    private static final int AUDIO_CHANNELS = 2;
    private static final int AUDIO_BITRATE = 160_000;
    private static final int AUDIO_CHUNK_FRAMES = 2048; // v0.2.11: half the audio wakeups/mix passes

    // State read by MainActivity (same process).
    private static volatile boolean recording = false;
    private static volatile boolean paused = false;
    private static volatile long accumulatedActiveMs = 0;
    private static volatile long activeSinceElapsed = 0;
    private static volatile String config = "";
    private static volatile String lastResult = "";
    private static volatile String lastError = "";
    private static volatile double liveFpsValue = 0;
    private static volatile boolean countingDown = false;
    private static volatile int countdownSecondsLeft = 0;

    public static boolean isCountingDown() { return countingDown; }
    public static int countdownSecondsLeft() { return countdownSecondsLeft; }

    /** Rolling real FPS over the last ~2 s of output frames. */
    public static double liveFps() { return paused ? 0 : liveFpsValue; }

    public static boolean isRecording() { return recording; }
    public static boolean isPaused() { return paused; }
    public static String currentConfig() { return config; }
    public static String lastResult() { return lastResult; }
    public static String lastError() { return lastError; }

    /** Elapsed recording time excluding paused time. */
    public static long elapsedActiveMs() {
        if (!recording) return accumulatedActiveMs;
        long total = accumulatedActiveMs;
        if (!paused) total += SystemClock.elapsedRealtime() - activeSinceElapsed;
        return Math.max(0, total);
    }

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private MediaCodec encoder;        // video
    private MediaCodec audioEncoder;   // AAC, null when audio off/failed
    private AudioRecord micRecord;
    private AudioRecord internalRecord;
    private MediaMuxer muxer;
    private MediaRecorder mediaRecorder;
    private boolean useMediaRecorder = false;
    private int requestedBitrate = 0;
    private Surface inputSurface;
    private HandlerThread encoderThread;
    private Thread videoDrainThread;
    private Thread audioInputThread;
    private Thread audioDrainThread;
    private File tempFile;
    private String displayName;
    private int width, height, fps;
    private int requestedWidth, requestedHeight, wantedFps;
    private int codecRequested = CODEC_H264;
    private String codecEffectiveLabel = "H.264";
    private String codecNote = "";
    private double bitrateFactor = 1.0;
    private int actualBitrate = 0;
    private int audioModeRequested = AUDIO_NONE;
    private int audioModeEffective = AUDIO_NONE;
    private String audioWarning = "";
    private boolean gameMode = false;
    private String deviceMaxNote = "";
    private double encoderMaxFps = -1;
    private String guardNote = "";
    private String thermalNote = "";
    private int thermalStep = 0; // 0 none, 1=85%, 2=75%, 3=60% bitrate
    private PowerManager.OnThermalStatusChangedListener thermalListener;
    private volatile boolean discardUntilEos = false;
    private int startRotation = 0;
    private int densityDpi = 320;
    private volatile boolean rotatedMidRecord = false;
    private String encoderNameEffective = "unknown";
    private long lastNotificationMs = 0;
    private double lastNotificationFps = -1;
    private PendingIntent cachedOpenPi;
    private PendingIntent cachedStopPi;
    private PendingIntent cachedPausePi;
    private PendingIntent cachedResumePi;
    private PendingIntent cachedCancelPi;
    // Live FPS ring (O(1)): elapsedRealtime ms of recent output frames.
    private final long[] frameTimesMs = new long[512];
    private int frameTimesHead = 0; // oldest entry
    private int frameTimesCount = 0;

    private volatile String stage = "init";
    private final AtomicBoolean stopping = new AtomicBoolean(false);
    private final AtomicBoolean finished = new AtomicBoolean(false);
    private volatile long stopSignalElapsed = 0;
    private final AtomicInteger drainsRemaining = new AtomicInteger(0);

    // v0.2.12 ALGORITHM REWORK: no writer thread, no sample queue,
    // no per-frame copy. Drain threads write straight to the muxer
    // under one lock (MediaMuxer is not thread-safe); only samples
    // arriving before both track formats are known are copied into
    // a small pending list, then flushed once at muxer start.
    private final Object muxerLock = new Object();
    // v0.2.22 writer thread + packet pool (ChatGPT merge): drain
    // threads only copy compressed samples into a bounded queue;
    // one writer thread owns every muxer call, so slow storage
    // never stalls the encoder. Queue full drops non-key frames,
    // recording never stops (ChatGPT original stopped: rejected).
    private static final int WRITER_QUEUE = 192;
    private static final long WRITER_MAX_BYTES = 8L * 1024 * 1024;
    private final ArrayBlockingQueue<WriteItem> writerQueue =
            new ArrayBlockingQueue<>(WRITER_QUEUE);
    private final ArrayDeque<byte[]> sampleBufferPool = new ArrayDeque<>();
    private Thread writerThread;
    private volatile boolean writerEnding = false;
    private volatile boolean writerForceVideoOnly = false;
    private volatile long writerQueuedBytes = 0;
    private volatile long writerPeakDelayMs = 0;
    private Policy.Pacing pacing;
    private volatile boolean loadStepped = false;
    private MediaFormat videoTrackFormat;
    private MediaFormat audioTrackFormat;
    private int videoTrackIndex = -1;
    private int audioTrackIndex = -1;
    private volatile boolean muxerStarted = false;
    private volatile boolean videoFormatKnown = false;
    private volatile boolean audioFormatKnown = false;
    private final AtomicBoolean videoOnlyStartQueued = new AtomicBoolean(false);
    private volatile long samplesWritten = 0;
    private volatile long samplesDropped = 0;

    private static class WriteItem {
        boolean audio; byte[] data; int size; long queuedAtMs;
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
    }

    // Video PTS transform: output = raw - videoPtsOffsetUs.
    private long videoPtsOffsetUs = Long.MIN_VALUE;
    private long lastVideoOutPtsUs = -1;
    private volatile boolean waitingForKeyFrame = false;
    private long frameCount = 0;
    // Frame-timing diagnostics from output PTS intervals.
    private long prevOutPtsUs = -1;
    private long intervalCount = 0;
    private long stableIntervalCount = 0;
    private long worstGapUs = 0;
    private long uniqueFrameCount = 0;
    private long lastUniquePtsUs = -1;
    private volatile boolean waitingKeyFrameNoRebase = false;
    private int baseDensityDpi = 320;

    // Audio PTS: generated from samples actually fed, so paused audio
    // (discarded, never fed) leaves no gap.
    private long audioPtsUs = 0;
    private long lastAudioOutPtsUs = -1;

    private final MediaProjection.Callback projectionCallback =
            new MediaProjection.Callback() {
                @Override public void onStop() {
                    // System stopped the capture (e.g. user tapped the
                    // system stop chip). Finish the file gracefully.
                    if (recording && !stopping.get()) stopRecording();
                }
            };

    @Override public IBinder onBind(Intent intent) { return null; }

    static String describe(Throwable e) {
        String msg = e.getMessage();
        return e.getClass().getSimpleName()
                + (msg == null || msg.isEmpty() ? " (no message)" : ": " + msg);
    }

    static String audioModeLabel(int mode) {
        switch (mode) {
            case AUDIO_INTERNAL: return "System audio";
            case AUDIO_MIC: return "Mic";
            case AUDIO_BOTH: return "System + Mic";
            default: return "No audio";
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_STOP.equals(action) || ACTION_CANCEL_COUNTDOWN.equals(action)) {
            if (recording) stopRecording();
            else if (countingDown) cancelCountdown();
            else stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_PAUSE.equals(action)) {
            pauseRecording();
            return START_NOT_STICKY;
        }
        if (ACTION_RESUME.equals(action)) {
            resumeRecording();
            return START_NOT_STICKY;
        }
        if (ACTION_START.equals(action)) {
            if (recording || countingDown) return START_NOT_STICKY; // double-tap guard
            try {
                startRecording(intent);
            } catch (Exception e) {
                fail("Start failed at stage '" + stage + "' — " + describe(e));
            }
            return START_NOT_STICKY;
        }
        return START_NOT_STICKY;
    }

    private boolean audioPermissionGranted() {
        return checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                == PackageManager.PERMISSION_GRANTED;
    }

    private Intent pendingStartIntent;
    private volatile boolean countdownCancelled = false;

    private void startRecording(Intent intent) throws IOException {
        lastError = "";
        stopping.set(false);
        finished.set(false);
        paused = false;
        frameCount = 0;
        videoPtsOffsetUs = Long.MIN_VALUE;
        lastVideoOutPtsUs = -1;
        waitingForKeyFrame = false;
        audioPtsUs = 0;
        lastAudioOutPtsUs = -1;
        audioWarning = "";
        codecNote = "";
        prevOutPtsUs = -1;
        intervalCount = 0;
        stableIntervalCount = 0;
        worstGapUs = 0;
        uniqueFrameCount = 0;
        lastUniquePtsUs = -1;
        waitingKeyFrameNoRebase = false;
        actualBitrate = 0;
        videoTrackFormat = null;
        audioTrackFormat = null;
        videoTrackIndex = -1;
        audioTrackIndex = -1;
        muxerStarted = false;
        videoFormatKnown = false;
        audioFormatKnown = false;
        videoOnlyStartQueued.set(false);
        samplesWritten = 0;
        samplesDropped = 0;
        thermalNote = "";
        thermalStep = 0;
        liveFpsValue = 0;
        frameTimesHead = 0;
        frameTimesCount = 0;
        discardUntilEos = false;
        rotatedMidRecord = false;
        lastNotificationMs = 0;
        lastNotificationFps = -1;
        writerQueue.clear(); writerEnding = false;
        writerForceVideoOnly = false; writerQueuedBytes = 0;
        writerPeakDelayMs = 0; pacing = null; loadStepped = false;

        width = intent.getIntExtra(EXTRA_WIDTH, 720);
        height = intent.getIntExtra(EXTRA_HEIGHT, 1280);
        requestedWidth = width;
        requestedHeight = height;
        fps = intent.getIntExtra(EXTRA_FPS, 60);
        requestedBitrate = intent.getIntExtra(EXTRA_BITRATE, 0);
        useMediaRecorder = false; mediaRecorder = null;
        wantedFps = intent.getIntExtra(EXTRA_WANTED_FPS, fps);
        codecRequested = intent.getIntExtra(EXTRA_CODEC, CODEC_H264);
        gameMode = intent.getBooleanExtra(EXTRA_GAME_MODE, false);
        deviceMaxNote = intent.getStringExtra(EXTRA_DEVICE_MAX_NOTE);
        if (deviceMaxNote == null) deviceMaxNote = "";
        encoderMaxFps = intent.getDoubleExtra(EXTRA_ENCODER_MAX, -1);
        guardNote = intent.getStringExtra(EXTRA_GUARD_NOTE);
        if (guardNote == null) guardNote = "";
        startRotation = intent.getIntExtra(EXTRA_START_ROTATION, 0);
        bitrateFactor = intent.getDoubleExtra(EXTRA_BITRATE_FACTOR, 1.0);
        if (bitrateFactor <= 0) bitrateFactor = 1.0;
        densityDpi = intent.getIntExtra(EXTRA_DENSITY_DPI, 320);
        baseDensityDpi = densityDpi;
        audioModeRequested = intent.getIntExtra(EXTRA_AUDIO_MODE, AUDIO_NONE);
        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);

        // Decide the effective audio mode up front. Any problem here
        // degrades to video-only with a note, never a failed start.
        audioModeEffective = audioModeRequested;
        if (audioModeEffective != AUDIO_NONE && !audioPermissionGranted()) {
            audioWarning = "Audio off: microphone permission not granted.";
            audioModeEffective = AUDIO_NONE;
        }
        if ((audioModeEffective == AUDIO_INTERNAL || audioModeEffective == AUDIO_BOTH)
                && Build.VERSION.SDK_INT < 29) {
            // AudioPlaybackCapture needs Android 10+.
            if (audioModeEffective == AUDIO_BOTH) {
                audioWarning = "Internal audio needs Android 10+; microphone only.";
                audioModeEffective = AUDIO_MIC;
            } else {
                audioWarning = "Internal audio needs Android 10+; recording without audio.";
                audioModeEffective = AUDIO_NONE;
            }
        }
        boolean audioEnabled = audioModeEffective != AUDIO_NONE;

        stage = "foreground service";
        // 1) Foreground FIRST, with the mediaProjection type (plus
        //    microphone when audio is on and permitted). Android 14+
        //    refuses getMediaProjection/createVirtualDisplay otherwise.
        createChannel();
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            int types = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION;
            if (audioEnabled && Build.VERSION.SDK_INT >= 30) {
                types |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
            }
            startForeground(NOTIFICATION_ID, notification, types);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }

        // Countdown INSIDE the service: FGS is already
        // running, so the user can switch to a game immediately;
        // Android 12+ background FGS start can no longer fail us.
        pendingStartIntent = intent;
        countingDown = true;
        countdownCancelled = false;
        countdownSecondsLeft = 3;
        updateNotification();
        new Thread(() -> {
            for (int i = 3; i >= 1; i--) {
                if (countdownCancelled) return;
                countdownSecondsLeft = i;
                updateNotification();
                try { Thread.sleep(1000); }
                catch (InterruptedException e) { return; }
            }
            if (countdownCancelled) return;
            countingDown = false;
            countdownSecondsLeft = 0;
            try {
                beginRecording(pendingStartIntent);
            } catch (Exception e) {
                fail("Start failed at stage '" + stage + "' \u2014 " + describe(e));
            }
        }, "recorder-countdown").start();
    }

    private void cancelCountdown() {
        countdownCancelled = true;
        countingDown = false;
        countdownSecondsLeft = 0;
        lastResult = "Recording cancelled.";
        try { stopForeground(true); } catch (Exception ignored) { }
        stopSelf();
    }

    private void beginRecording(Intent intent) throws IOException {
        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);
        boolean audioEnabled = audioModeEffective != AUDIO_NONE;
        stage = "get MediaProjection";
        // 2) Projection + callback BEFORE createVirtualDisplay
        //    (Android 14+ throws if the callback is not registered first).
        MediaProjectionManager mpm = (MediaProjectionManager)
                getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        projection = mpm.getMediaProjection(resultCode, resultData);
        if (projection == null) throw new IOException("MediaProjection is null");
        encoderThread = new HandlerThread("recorder-encoder");
        encoderThread.start();
        Handler handler = new Handler(encoderThread.getLooper());
        stage = "register projection callback";
        projection.registerCallback(projectionCallback, handler);
        // v0.2.21: Direct MediaCodec Surface zero-copy main engine.

        // 3) Hardware video encoder with a Surface input, with fallback
        //    chain if the encoder rejects the requested size/keys.
        stage = "encoder configure";
        createEncoderWithFallback();

        // 4) Audio (optional). Failure degrades to video-only.
        if (audioEnabled) {
            stage = "audio setup";
            try {
                setupAudio();
            } catch (Exception e) {
                audioWarning = "Audio off: setup failed (" + describe(e) + ").";
                releaseAudioQuietly();
                audioModeEffective = AUDIO_NONE;
                audioEnabled = false;
            }
        }

        stage = "create muxer";
        // 5) Muxer to a temp file in app storage; published to
        //    Movies/ScreenRecorder after a clean stop.
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(new Date());
        displayName = "ScreenRecord_" + stamp + ".mp4";
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) dir = getFilesDir();
        if (!dir.exists()) dir.mkdirs();
        tempFile = new File(dir, displayName);
        muxer = new MediaMuxer(tempFile.getAbsolutePath(),
                MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);

        pacing = new Policy.Pacing(Math.max(1, fps));
        writerThread = new Thread(this::writerLoop, "recorder-writer");
        writerThread.start();
        config = ""
                + codecEffectiveLabel + " " + width + "x" + height
                + (width > height ? " (landscape)" : " (portrait)")
                + ", encoder " + encoderNameEffective
                + " @ " + fps + " FPS, ~"
                + String.format(Locale.US, "%.1f", actualBitrate / 1_000_000.0)
                + " Mbps VBR (~"
                + String.format(Locale.US, "%.0f",
                        actualBitrate / 8.0 * 60 / 1_000_000.0)
                + " MB/min max), " + audioModeLabel(audioModeEffective);
        accumulatedActiveMs = 0;
        activeSinceElapsed = SystemClock.elapsedRealtime();
        recording = true;

        registerThermalGuard();

        // 6) Drain threads. Audio starts before the VirtualDisplay so
        //    audio PTS 0 roughly matches the first video frame.
        stage = "start drain threads";
        drainsRemaining.set(audioEnabled ? 2 : 1);
        videoDrainThread = new Thread(this::videoDrainLoop, "recorder-video-drain");
        videoDrainThread.start();
        if (audioEnabled) {
            audioDrainThread = new Thread(this::audioDrainLoop, "recorder-audio-drain");
            audioDrainThread.start();
        }

        stage = "create virtual display";
        // 7) VirtualDisplay renders the screen straight into the
        //    encoder Surface at the final encoder size (after any
        //    fallback shrink). Direct only: zero CPU frame copies and
        //    no extra GPU pass.
        virtualDisplay = projection.createVirtualDisplay(
                "ScreenRecorder", width, height,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                inputSurface, null, handler);
        if (virtualDisplay == null) throw new IOException("VirtualDisplay is null");
        if (audioEnabled) startAudioCapture();

        // Refresh the notification with the final config (fallback size).
        updateNotification();
    }


    // ---- v0.2.19 NEW ENGINE: MediaRecorder Surface (HBRecorder style).
    // Android owns frame timing/encode/mux; app load is minimal.
    // Mic/None only: playback capture cannot feed MediaRecorder, so
    // System/Both keep the Direct MediaCodec engine below.
    private void beginMediaRecorder(Handler handler) throws IOException {
        useMediaRecorder = true;
        stage = "MediaRecorder prepare";
        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
                .format(new Date());
        displayName = "ScreenRecord_" + stamp + ".mp4";
        File dir = getExternalFilesDir(Environment.DIRECTORY_MOVIES);
        if (dir == null) dir = getFilesDir();
        if (!dir.exists()) dir.mkdirs();
        tempFile = new File(dir, displayName);
        int reqW = width, reqH = height, reqFps = fps;
        java.util.List<int[]> attempts = new java.util.ArrayList<>();
        // v0.2.19 FPS-first ladder. Old ladder dropped FPS first
        // (720@90 -> 720@60 -> 720@30) before trying a smaller
        // size at the same FPS, defeating Smooth. Now:
        // exact -> smaller size same FPS -> exact lower FPS ->
        // smaller lower FPS -> 720/30 safe.
        java.util.List<int[]> sizes = new java.util.ArrayList<>();
        sizes.add(new int[]{reqW, reqH});
        for (int shortSide : new int[]{960, 720, 640, 480}) {
            int curShort = Math.min(reqW, reqH);
            if (shortSide >= curShort) continue;
            double scale = (double) shortSide / curShort;
            sizes.add(new int[]{(int) Math.round(reqW * scale) & ~1,
                    (int) Math.round(reqH * scale) & ~1});
        }
        int[] fpsSteps = reqFps > 60 ? new int[]{reqFps, 60, 30}
                : reqFps > 30 ? new int[]{reqFps, 30} : new int[]{reqFps};
        for (int f : fpsSteps) {
            for (int[] sz : sizes) attempts.add(new int[]{sz[0], sz[1], f});
        }
        Exception last = null;
        for (int[] a : attempts) {
            try {
                width = a[0]; height = a[1]; fps = a[2];
                actualBitrate = Math.min(20_000_000, (a == attempts.get(0) && requestedBitrate > 0)
                        ? requestedBitrate
                        : MainActivity.guardedBitrate(width, height, fps,
                                false, bitrateFactor, audioModeEffective,
                                false, -1));
                // MediaRecorder bitrate cannot change mid-record, so
                // heat guard must step BEFORE prepare (old code never
                // registered thermal guard on this engine at all).
                actualBitrate = (int) (actualBitrate * thermalStartFactor());
                mediaRecorder = Build.VERSION.SDK_INT >= 31
                        ? new MediaRecorder(this) : new MediaRecorder();
                if (audioModeEffective == AUDIO_MIC) {
                    mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC);
                }
                mediaRecorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
                mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
                if (audioModeEffective == AUDIO_MIC) {
                    mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
                    // Mono voice: less load than stereo mic, same clarity.
                    mediaRecorder.setAudioChannels(1);
                    mediaRecorder.setAudioSamplingRate(48000);
                    mediaRecorder.setAudioEncodingBitRate(96000);
                }
                mediaRecorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
                mediaRecorder.setVideoSize(width, height);
                // Correct normal-recording rate: setVideoFrameRate.
                // setCaptureRate() is NOT called: Android defines it
                // as time-lapse/slow-motion (audio ignored, playback
                // timescale changed), so calling it would break
                // sound and real-time FPS. Audit fix, not omission.
                mediaRecorder.setVideoFrameRate(fps);
                mediaRecorder.setVideoEncodingBitRate(actualBitrate);
                int hint = startRotation == 1 ? 90 : startRotation == 2 ? 180
                        : startRotation == 3 ? 270 : 0;
                mediaRecorder.setOrientationHint(hint);
                mediaRecorder.setOutputFile(tempFile.getAbsolutePath());
                mediaRecorder.prepare();
                inputSurface = mediaRecorder.getSurface();
                int dens = reqW > 0 ? Math.max(120, baseDensityDpi * width / reqW)
                        : baseDensityDpi;
                stage = "create virtual display";
                virtualDisplay = projection.createVirtualDisplay(
                        "ScreenRecorder", width, height, dens,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        inputSurface, null, handler);
                if (virtualDisplay == null) throw new IOException("VirtualDisplay is null");
                stage = "MediaRecorder start";
                mediaRecorder.start();
                if (width != reqW || height != reqH || fps != reqFps) {
                    guardNote = "Auto-adjusted to " + width + "x" + height
                            + " @ " + fps + " FPS for smooth recording.";
                }
                config = width + "x" + height + " \u2022 " + fps + " FPS \u2022 "
                        + audioModeLabel(audioModeEffective) + " \u2022 Direct engine";
                accumulatedActiveMs = 0;
                activeSinceElapsed = SystemClock.elapsedRealtime();
                recording = true;
                registerThermalGuard();
                updateNotification();
                return;
            } catch (Exception e) {
                last = e;
                try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Exception ignored) { }
                virtualDisplay = null;
                try { if (mediaRecorder != null) { mediaRecorder.reset(); mediaRecorder.release(); } } catch (Exception ignored) { }
                mediaRecorder = null;
            }
        }
        throw new IOException("MediaRecorder failed: " + describe(last));
    }

    private void finishMediaRecorder() {
        if (!finished.compareAndSet(false, true)) return;
        long sizeBytes = (tempFile != null && tempFile.exists()) ? tempFile.length() : 0;
        double durationSec = accumulatedActiveMs / 1000.0;
        double fpsOut = 0; int outW = width, outH = height;
        if (sizeBytes > 0) {
            MediaMetadataRetriever mmr = new MediaMetadataRetriever();
            try {
                mmr.setDataSource(tempFile.getAbsolutePath());
                String d = mmr.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_DURATION);
                if (d != null) durationSec = Long.parseLong(d) / 1000.0;
                String w = mmr.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
                String h = mmr.extractMetadata(
                        MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
                if (w != null) outW = Integer.parseInt(w);
                if (h != null) outH = Integer.parseInt(h);
                if (Build.VERSION.SDK_INT >= 28) {
                    String fc = mmr.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT);
                    if (fc != null && durationSec > 0) {
                        fpsOut = Long.parseLong(fc) / durationSec;
                    }
                }
                if (fpsOut <= 0) {
                    String cf = mmr.extractMetadata(
                            MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE);
                    if (cf != null) fpsOut = Double.parseDouble(cf);
                }
            } catch (Exception ignored) { }
            try { mmr.release(); } catch (Exception ignored) { }
        }
        boolean published = sizeBytes > 0 && publishToMovies();
        if (published) {
            String result = "Saved \u2022 " + outW + "x" + outH
                    + (fpsOut > 0 ? " \u2022 Unique FPS " + String.format(Locale.US, "%.1f", fpsOut) : "")
                    + " \u2022 " + String.format(Locale.US, "%.1f", durationSec) + " s"
                    + " \u2022 " + String.format(Locale.US, "%.1f", sizeBytes / 1_000_000.0) + " MB";
            String note = !guardNote.isEmpty() ? guardNote
                    : !thermalNote.isEmpty() ? thermalNote : audioWarning;
            if (!note.isEmpty()) result += "\n" + note;
            lastResult = result; lastError = "";
        } else {
            lastResult = "";
            lastError = "Recording produced no usable video. Try again and record moving content.";
            if (tempFile != null && tempFile.exists()) tempFile.delete();
        }
        try {
            if (projection != null) {
                projection.unregisterCallback(projectionCallback);
                projection.stop();
            }
        } catch (Exception ignored) { }
        projection = null;
        if (encoderThread != null) { encoderThread.quitSafely(); encoderThread = null; }
        recording = false; paused = false; config = "";
        unregisterThermalGuard();
        stopForeground(true); stopSelf();
    }

    /**
     * Bitrate from the ACTUAL size being configured, never the
     * requested size. v0.2.0 kept the requested-size bitrate after a
     * fallback shrink and produced 132 MB for 52 s; that cannot recur.
     * Quality bitrate: bpp 0.07 H.264 / 0.05 HEVC. Auto floors at
     * ~6 Mbps at 720x1600@60 H.264 (HEVC floor scaled by bpp ratio),
     * scaled by
     * size/effective FPS. Low (0.6x) stays the small-file option.
     * FPS above 60 counts at 0.6x so per-frame quality does not
     * collapse at 90/120 FPS.
     * VBR caps: Auto max 12 Mbps, scaled by the Low/High factor.
     */
    private int computeBitrate(String mime, int w, int h) {
        // Same guarded algorithm as the plan display, recomputed from
        // the ACTUAL size: smooth-first ceiling, quality floor, thin
        // encoder margin and Both/Game load all factored.
        return MainActivity.guardedBitrate(w, h, fps,
                MediaFormat.MIMETYPE_VIDEO_HEVC.equals(mime),
                bitrateFactor, audioModeEffective, gameMode, encoderMaxFps);
    }

    /**
     * Create an encoder for the mime type, preferring a
     * hardware-accelerated one explicitly (API 29+
     * isHardwareAccelerated, name heuristic below that). A software
     * encoder is used only when no hardware encoder exists at all.
     */
    private MediaCodec createPreferredEncoder(String mime) throws IOException {
        return createPreferredEncoder(mime, width, height, fps);
    }

    /** v0.2.17: score EVERY encoder for exact size+rate. Old code
     *  broke on first hardware encoder even if it rejected the size. */
    private MediaCodec createPreferredEncoder(String mime, int w, int h, int f)
            throws IOException {
        MediaCodecInfo chosen = null;
        double chosenScore = -1;
        try {
            MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                boolean supports = false;
                for (String type : info.getSupportedTypes()) {
                    if (mime.equals(type)) { supports = true; break; }
                }
                if (!supports) continue;
                double score = MainActivity.isHardwareEncoder(info) ? 1000 : 0;
                try {
                    MediaCodecInfo.VideoCapabilities vc = info
                            .getCapabilitiesForType(mime).getVideoCapabilities();
                    if (vc != null) {
                        if (vc.isSizeSupported(w, h)) score += 10000;
                        if (vc.areSizeAndRateSupported(w, h, f)) score += 5000;
                        try {
                            Range<Double> ach = vc.getAchievableFrameRatesFor(w, h);
                            if (ach != null) score += Math.min(240, ach.getUpper());
                        } catch (Exception ignored) { }
                    }
                } catch (Exception ignored) { }
                if (score > chosenScore) { chosenScore = score; chosen = info; }
            }
        } catch (Exception ignored) { }
        if (chosen != null) {
            encoderNameEffective = chosen.getName();
            return MediaCodec.createByCodecName(chosen.getName());
        }
        MediaCodec codec = MediaCodec.createEncoderByType(mime);
        try { encoderNameEffective = codec.getName(); }
        catch (Exception ignored) { encoderNameEffective = "unknown"; }
        return codec;
    }

    /**
     * Fallback chain per codec: requested size with all keys, requested
     * size with minimal keys, then an aspect-preserving size inside the
     * encoder's reported ranges (bitrate recalculated for that size).
     * HEVC failure falls back to H.264 with a note. Each attempt uses a
     * fresh encoder; errors are collected so the final error names
     * every attempt instead of being empty.
     */
    private void createEncoderWithFallback() throws IOException {
        StringBuilder errors = new StringBuilder();
        String first = codecRequested == CODEC_HEVC
                ? MediaFormat.MIMETYPE_VIDEO_HEVC
                : MediaFormat.MIMETYPE_VIDEO_AVC;
        String second = codecRequested == CODEC_HEVC
                ? MediaFormat.MIMETYPE_VIDEO_AVC
                : MediaFormat.MIMETYPE_VIDEO_HEVC;
        if (tryCodecChain(first, errors)) {
            codecEffectiveLabel = codecRequested == CODEC_HEVC ? "HEVC" : "H.264";
            return;
        }
        if (tryCodecChain(second, errors)) {
            codecEffectiveLabel = codecRequested == CODEC_HEVC ? "H.264" : "HEVC";
            codecNote = "Auto-corrected to " + codecEffectiveLabel + " "
                    + width + "x" + height + " @ " + fps
                    + " FPS for smooth recording.";
            return;
        }
        throw new IOException("Encoder rejected every size/codec." + errors);
    }

    /**
     * Research fallback chain, plain note on any correction:
     * size+fps+codec -> lower fps -> lower (aspect-fit) resolution
     * -> other codec (caller) -> 720/30 safe.
     */
    private boolean tryCodecChain(String mime, StringBuilder errors) {
        int reqW = requestedWidth, reqH = requestedHeight, reqFps = fps;
        int refresh = 60;
        try { refresh = Math.round(((WindowManager) getSystemService(
                Context.WINDOW_SERVICE)).getDefaultDisplay().getRefreshRate()); }
        catch (Exception ignored) { }
        int[] fpsAsc = MainActivity.fpsOptionsForRefresh(refresh);
        int[] fpsSteps = new int[fpsAsc.length + 1];
        fpsSteps[0] = reqFps;
        for (int i = 0; i < fpsAsc.length; i++) fpsSteps[i + 1] = fpsAsc[fpsAsc.length - 1 - i];
        java.util.TreeSet<Integer> triedFps = new java.util.TreeSet<>();
        for (int f : fpsSteps) {
            if (f > reqFps || f <= 0 || !triedFps.add(f)) continue;
            if (attempt(mime, reqW, reqH, f, errors)) return true;
        }
        int[] fit = fitInsideEncoderRanges(mime, reqW, reqH);
        if (fit != null && (fit[0] != reqW || fit[1] != reqH)) {
            for (int f : fpsSteps) {
                if (f > reqFps || f <= 0) continue;
                if (attempt(mime, fit[0], fit[1], f, errors)) return true;
            }
        }
        int[] safe = aspectSizeForShortSide(reqW, reqH, 720);
        if (attempt(mime, safe[0], safe[1], Math.min(reqFps, 30), errors)) {
            return true;
        }
        fps = reqFps;
        width = reqW;
        height = reqH;
        return false;
    }

    private int[] aspectSizeForShortSide(int w, int h, int targetShort) {
        int shortSide = Math.min(w, h);
        double scale = shortSide > targetShort
                ? (double) targetShort / shortSide : 1.0;
        int sw = Math.max(2, (int) Math.round(w * scale) / 2 * 2);
        int sh = Math.max(2, (int) Math.round(h * scale) / 2 * 2);
        return new int[]{sw, sh};
    }

    private boolean attempt(String mime, int w, int h, int f,
                            StringBuilder errors) {
        try {
            tryConfigure(mime, w, h, f);
            width = w;
            height = h;
            fps = f;
            if (w != requestedWidth || h != requestedHeight
                    || f != wantedFps) {
                codecNote = "Auto-corrected to " + w + "x" + h + " @ "
                        + f + " FPS for smooth recording.";
            }
            // Density follows actual size, not requested size.
            if (requestedWidth > 0) {
                // From BASE density each attempt; old code scaled the
                // already-scaled value again on every fallback.
                densityDpi = Math.max(120, baseDensityDpi * w / requestedWidth);
            }
            return true;
        } catch (Exception e) {
            errors.append(" [").append(mime).append(" ")
                  .append(w).append("x").append(h).append("@").append(f)
                  .append(": ").append(describe(e)).append("]");
            releaseEncoderQuietly();
            return false;
        }
    }

    /**
     * level 2 = all keys, 1 = priority+B-frames+colour, 0 = minimal.
     * Level 2 includes the encoder-side FPS cap: the encoder drops
     * excess frames instead of building a backlog.
     */
    private void tryConfigure(String mime, int w, int h, int attemptFps)
            throws IOException {
        // Level 2 full keys -> level 0 minimal+cap. Old single format:
        // one rejected key failed every size/FPS step identically.
        Exception last = null;
        for (int level = 2; level >= 0; level -= 2) {
            try {
                tryConfigureLevel(mime, w, h, attemptFps, level);
                return;
            } catch (Exception e) {
                last = e;
                releaseEncoderQuietly();
            }
        }
        if (last instanceof IOException) throw (IOException) last;
        throw new IOException(last == null ? "configure failed" : describe(last));
    }

    private void tryConfigureLevel(String mime, int w, int h, int attemptFps,
                                   int level) throws IOException {
        int savedFps = fps;
        fps = attemptFps;
        int bitrate;
        try { bitrate = computeBitrate(mime, w, h); }
        finally { fps = savedFps; }
        encoder = createPreferredEncoder(mime, w, h, attemptFps);
        boolean vbr = false;
        try {
            MediaCodecInfo.VideoCapabilities vc = encoder.getCodecInfo()
                    .getCapabilitiesForType(mime).getVideoCapabilities();
            if (vc != null && vc.getBitrateRange() != null) {
                // Clamp BEFORE putting into format. Old code clamped a
                // local variable after KEY_BIT_RATE was already set.
                bitrate = vc.getBitrateRange().clamp(bitrate);
            }
            MediaCodecInfo.EncoderCapabilities encCaps = encoder.getCodecInfo()
                    .getCapabilitiesForType(mime).getEncoderCapabilities();
            vbr = encCaps != null && encCaps.isBitrateModeSupported(
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
        } catch (Exception ignored) { }
        MediaFormat format = MediaFormat.createVideoFormat(mime, w, h);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, attemptFps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        if (vbr) format.setInteger(MediaFormat.KEY_BITRATE_MODE,
                MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
        if (Build.VERSION.SDK_INT >= 29) {
            // KEY_MAX_FPS_TO_ENCODER is a FLOAT key. Old setInteger
            // could be ignored by the encoder -> 60 selected, 79.7 out.
            format.setFloat(MediaFormat.KEY_MAX_FPS_TO_ENCODER, attemptFps);
            try { format.setFloat(MediaFormat.KEY_OPERATING_RATE, attemptFps); }
            catch (Exception ignored) { }
        }
        if (level >= 2) {
            // Realtime priority + no B-frame reorder (research/scrcpy).
            try { format.setInteger(MediaFormat.KEY_PRIORITY, 0); }
            catch (Exception ignored) { }
            if (Build.VERSION.SDK_INT >= 29) {
                try { format.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0); }
                catch (Exception ignored) { }
            }
            try {
                format.setInteger(MediaFormat.KEY_PROFILE,
                        MediaFormat.MIMETYPE_VIDEO_HEVC.equals(mime)
                                ? MediaCodecInfo.CodecProfileLevel.HEVCProfileMain
                                : MediaCodecInfo.CodecProfileLevel.AVCProfileHigh);
            } catch (Exception ignored) { }
            try { format.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 500_000L); }
            catch (Exception ignored) { }
            try {
                format.setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709);
                format.setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED);
                format.setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
            } catch (Exception ignored) { }
        }
        // No KEY_LOW_LATENCY, no
        // Surface.setFrameRate (no effect on codec surface).
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        inputSurface = encoder.createInputSurface();
        encoder.start();
        actualBitrate = bitrate;
    }

    private void releaseEncoderQuietly() {
        try { if (inputSurface != null) inputSurface.release(); }
        catch (Exception ignored) { }
        inputSurface = null;
        try { if (encoder != null) encoder.release(); }
        catch (Exception ignored) { }
        encoder = null;
    }

    private int[] fitInsideEncoderRanges(String mime, int w, int h) {
        try {
            String savedEncName = encoderNameEffective;
            MediaCodec probe = createPreferredEncoder(mime, w, h, fps);
            encoderNameEffective = savedEncName;
            try {
                MediaCodecInfo.VideoCapabilities caps = probe.getCodecInfo()
                        .getCapabilitiesForType(mime)
                        .getVideoCapabilities();
                if (caps == null) return null;
                int maxW = caps.getSupportedWidths().getUpper();
                int maxH = caps.getSupportedHeights().getUpper();
                double scale = Math.min(1.0,
                        Math.min((double) maxW / w, (double) maxH / h));
                int alignW = Math.max(2, caps.getWidthAlignment());
                int alignH = Math.max(2, caps.getHeightAlignment());
                int fw = Math.max(alignW, (int) (w * scale) / alignW * alignW);
                int fh = Math.max(alignH, (int) (h * scale) / alignH * alignH);
                return new int[]{fw, fh};
            } finally {
                probe.release();
            }
        } catch (Exception e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- audio

    private int audioBufferBytes() {
        int min = AudioRecord.getMinBufferSize(AUDIO_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT);
        int chunk = AUDIO_CHUNK_FRAMES * AUDIO_CHANNELS * 2;
        return Math.max(min, chunk * 4);
    }

    private void setupAudio() throws IOException {
        if (audioModeEffective == AUDIO_MIC || audioModeEffective == AUDIO_BOTH) {
            micRecord = new AudioRecord(MediaRecorder.AudioSource.MIC,
                    AUDIO_SAMPLE_RATE, AudioFormat.CHANNEL_IN_STEREO,
                    AudioFormat.ENCODING_PCM_16BIT, audioBufferBytes());
            if (micRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IOException("Microphone AudioRecord not initialized");
            }
        }
        if (audioModeEffective == AUDIO_INTERNAL || audioModeEffective == AUDIO_BOTH) {
            // API 29+ only; guarded by the effective-mode decision above.
            AudioPlaybackCaptureConfiguration captureConfig =
                    new AudioPlaybackCaptureConfiguration.Builder(projection)
                            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                            .addMatchingUsage(AudioAttributes.USAGE_GAME)
                            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
                            .build();
            AudioFormat audioFormat = new AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(AUDIO_SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_IN_STEREO)
                    .build();
            internalRecord = new AudioRecord.Builder()
                    .setAudioPlaybackCaptureConfig(captureConfig)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(audioBufferBytes())
                    .build();
            if (internalRecord.getState() != AudioRecord.STATE_INITIALIZED) {
                throw new IOException("Internal-audio AudioRecord not initialized");
            }
        }

        MediaFormat format = MediaFormat.createAudioFormat(
                MediaFormat.MIMETYPE_AUDIO_AAC, AUDIO_SAMPLE_RATE, AUDIO_CHANNELS);
        format.setInteger(MediaFormat.KEY_AAC_PROFILE,
                MediaCodecInfo.CodecProfileLevel.AACObjectLC);
        format.setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITRATE);
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE,
                AUDIO_CHUNK_FRAMES * AUDIO_CHANNELS * 2 * 2);
        audioEncoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
        audioEncoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        audioEncoder.start();

        // AudioRecords are started AFTER the VirtualDisplay exists
        // (startAudioCapture), so audio PTS 0 aligns with the first
        // video frame instead of leading it by the setup gap.
    }

    private void startAudioCapture() {
        try { if (micRecord != null) micRecord.startRecording(); }
        catch (Exception e) {
            if (audioWarning.isEmpty()) {
                audioWarning = "Audio stopped early (" + describe(e) + ").";
            }
        }
        try { if (internalRecord != null) internalRecord.startRecording(); }
        catch (Exception e) {
            if (audioWarning.isEmpty()) {
                audioWarning = "Audio stopped early (" + describe(e) + ").";
            }
        }
        if (audioModeEffective != AUDIO_NONE && audioEncoder != null) {
            audioInputThread = new Thread(this::audioInputLoop, "recorder-audio-in");
            audioInputThread.start();
        }
    }

    private void releaseAudioQuietly() {
        try { if (micRecord != null) { micRecord.stop(); micRecord.release(); } }
        catch (Exception ignored) { }
        micRecord = null;
        try { if (internalRecord != null) { internalRecord.stop(); internalRecord.release(); } }
        catch (Exception ignored) { }
        internalRecord = null;
        try { if (audioEncoder != null) { audioEncoder.stop(); audioEncoder.release(); } }
        catch (Exception ignored) { }
        audioEncoder = null;
    }

    /** Reads PCM, mixes when both sources are on, feeds the AAC encoder. */
    private void audioInputLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO);
        int chunkBytes = AUDIO_CHUNK_FRAMES * AUDIO_CHANNELS * 2;
        byte[] micBuf = new byte[chunkBytes];
        byte[] intBuf = new byte[chunkBytes];
        byte[] mixBuf = new byte[chunkBytes];
        try {
            while (!stopping.get() && !finished.get()) {
                int micRead = 0, intRead = 0;
                if (micRecord != null) {
                    micRead = micRecord.read(micBuf, 0, chunkBytes);
                    if (micRead < 0) micRead = 0;
                }
                if (internalRecord != null) {
                    // Both mode: non-blocking internal read so one
                    // source never delays the other (serial blocking
                    // reads misaligned samples before mixing).
                    intRead = (micRecord != null
                            && Build.VERSION.SDK_INT >= 23)
                            ? internalRecord.read(intBuf, 0, chunkBytes,
                                    AudioRecord.READ_NON_BLOCKING)
                            : internalRecord.read(intBuf, 0, chunkBytes);
                    if (intRead < 0) intRead = 0;
                }
                int bytes = Math.max(micRead, intRead);
                if (bytes <= 0) {
                    if (stopping.get()) break;
                    continue;
                }
                if (paused) continue; // discard: audio PTS stays gapless
                byte[] pcm;
                if (micRecord != null && internalRecord != null) {
                    mixPcm(micBuf, micRead, intBuf, intRead, mixBuf, bytes);
                    pcm = mixBuf;
                } else if (micRecord != null) {
                    pcm = micBuf;
                } else {
                    pcm = intBuf;
                }
                feedAudioEncoder(pcm, bytes);
            }
        } catch (Exception e) {
            if (recording && !stopping.get() && audioWarning.isEmpty()) {
                audioWarning = "Audio stopped early (" + describe(e) + ").";
            }
        } finally {
            // Signal EOS so the audio drain can finish.
            try {
                if (audioEncoder != null && !finished.get()) {
                    int index = audioEncoder.dequeueInputBuffer(500_000);
                    if (index >= 0) {
                        audioEncoder.queueInputBuffer(index, 0, 0, audioPtsUs,
                                MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                    }
                }
            } catch (Exception ignored) { }
        }
    }

    private void mixPcm(byte[] a, int aLen, byte[] b, int bLen, byte[] out, int bytes) {
        for (int i = 0; i + 1 < bytes; i += 2) {
            int sa = i + 1 < aLen ? (short) ((a[i] & 0xFF) | (a[i + 1] << 8)) : 0;
            int sb = i + 1 < bLen ? (short) ((b[i] & 0xFF) | (b[i + 1] << 8)) : 0;
            int mixed = (int) ((sa + sb) * 0.7); // headroom, no clamp distortion
            if (mixed > 32767) mixed = 32767;
            if (mixed < -32768) mixed = -32768;
            out[i] = (byte) (mixed & 0xFF);
            out[i + 1] = (byte) ((mixed >> 8) & 0xFF);
        }
    }

    private void feedAudioEncoder(byte[] pcm, int bytes) {
        if (audioEncoder == null || finished.get()) return;
        int index;
        try {
            index = audioEncoder.dequeueInputBuffer(200_000);
        } catch (Exception e) {
            return;
        }
        if (index < 0) {
            // Encoder busy: drop the chunk but advance the timeline
            // so later audio stays in sync with video.
            audioPtsUs += (bytes / (AUDIO_CHANNELS * 2)) * 1_000_000L / AUDIO_SAMPLE_RATE;
            samplesDropped++;
            return;
        }
        ByteBuffer input = audioEncoder.getInputBuffer(index);
        if (input == null) return;
        input.clear();
        int toWrite = Math.min(bytes, input.remaining());
        input.put(pcm, 0, toWrite);
        long pts = audioPtsUs;
        int frames = toWrite / (AUDIO_CHANNELS * 2);
        audioPtsUs += frames * 1_000_000L / AUDIO_SAMPLE_RATE;
        try {
            audioEncoder.queueInputBuffer(index, 0, toWrite, pts, 0);
        } catch (Exception ignored) { }
    }

    // Long blocking dequeue on a dedicated thread (no 50 ms polling
    // wakeups). Async callback was rejected: pause/stop/EOS/format
    // ordering is safer owned by one drain thread per encoder.
    private void audioDrainLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT); // v0.2.11: AAC drain does not need AUDIO priority
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (!finished.get()) {
                if (stopping.get() && stopSignalElapsed > 0
                        && SystemClock.elapsedRealtime() - stopSignalElapsed > 3000) {
                    break;
                }
                int index = audioEncoder.dequeueOutputBuffer(info, 500_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    onTrackFormat(true, audioEncoder.getOutputFormat());
                } else if (index >= 0) {
                    ByteBuffer buffer = audioEncoder.getOutputBuffer(index);
                    boolean configBuffer =
                            (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (buffer != null && info.size > 0 && !configBuffer
                            && !paused && !discardUntilEos) {
                        // Discard while paused (and on stop-while-
                        // paused): audio timeline stays aligned with
                        // the rebased video timeline.
                        long outPts = Math.max(info.presentationTimeUs,
                                lastAudioOutPtsUs + 1);
                        lastAudioOutPtsUs = outPts;
                        writeSample(true, buffer, info, outPts);
                    }
                    audioEncoder.releaseOutputBuffer(index, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            if (recording && !stopping.get() && audioWarning.isEmpty()) {
                audioWarning = "Audio stopped early (" + describe(e) + ").";
            }
        } finally {
            drainFinished();
        }
    }

    // ------------------------------------------------------------- muxer core

    /** Track format arrived: writer thread starts muxer when ready. */
    private void onTrackFormat(boolean audio, MediaFormat format) {
        synchronized (muxerLock) {
            if (audio) { audioFormatKnown = true;
                if (audioTrackFormat == null) audioTrackFormat = format;
            } else { videoFormatKnown = true;
                if (videoTrackFormat == null) videoTrackFormat = format;
            }
        }
    }

    private void maybeStartMuxerWithoutAudio() {
        if (muxerStarted || !videoFormatKnown || audioFormatKnown) return;
        if (audioModeEffective == AUDIO_NONE) return;
        if (elapsedActiveMs() < 3000) return;
        if (!videoOnlyStartQueued.compareAndSet(false, true)) return;
        writerForceVideoOnly = true;
    }

    private byte[] obtainSampleBuffer(int size) {
        synchronized (sampleBufferPool) {
            java.util.Iterator<byte[]> it = sampleBufferPool.iterator();
            while (it.hasNext()) { byte[] b = it.next();
                if (b.length >= size) { it.remove(); return b; } }
        }
        return new byte[size];
    }
    private void recyclePending(WriteItem item) {
        if (item.data != null && item.data.length <= 512_000) {
            synchronized (sampleBufferPool) {
                if (sampleBufferPool.size() < 32) sampleBufferPool.add(item.data);
            }
        }
        item.data = null;
    }

    /** Copy compressed sample to writer queue; never block drain long. */
    private boolean writeSample(boolean audio, ByteBuffer buffer,
                             MediaCodec.BufferInfo info, long outPtsUs) {
        boolean key = (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
        if (writerQueuedBytes + info.size > WRITER_MAX_BYTES
                || writerQueue.remainingCapacity() == 0) {
            if (Policy.dropOnFull(audio, key)) { samplesDropped++; return false; }
        }
        WriteItem item = new WriteItem();
        item.audio = audio;
        item.data = obtainSampleBuffer(info.size);
        item.size = info.size;
        item.queuedAtMs = SystemClock.elapsedRealtime();
        buffer.position(info.offset);
        buffer.limit(info.offset + info.size);
        buffer.get(item.data, 0, info.size);
        item.info.set(0, info.size, outPtsUs, info.flags);
        boolean queued;
        try {
            queued = Policy.dropOnFull(audio, key)
                    ? writerQueue.offer(item)
                    : writerQueue.offer(item, 100, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); queued = false;
        }
        if (!queued) { samplesDropped++; recyclePending(item); return false; }
        writerQueuedBytes += info.size;
        return true;
    }

    /** Writer thread: sole owner of muxer start/write calls. */
    private void writerLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT);
        java.util.ArrayDeque<WriteItem> pending = new java.util.ArrayDeque<>();
        try {
            while (!writerEnding || !writerQueue.isEmpty()) {
                WriteItem item = writerQueue.poll(20, TimeUnit.MILLISECONDS);
                if (item != null) {
                    writerQueuedBytes -= item.size;
                    writerPeakDelayMs = Math.max(writerPeakDelayMs,
                            SystemClock.elapsedRealtime() - item.queuedAtMs);
                    if (muxerStarted) writeItemLocked(item);
                    else pending.add(item);
                }
                if (!muxerStarted) maybeStartMuxerWriter(pending);
            }
            if (!muxerStarted) maybeStartMuxerWriter(pending);
            WriteItem it;
            while ((it = pending.poll()) != null) writeItemLocked(it);
        } catch (Exception e) {
            if (lastError.isEmpty() && !stopping.get())
                lastError = "Muxer write failed: " + describe(e);
        }
    }

    private void writeItemLocked(WriteItem item) {
        int track = item.audio ? audioTrackIndex : videoTrackIndex;
        if (track < 0 || muxer == null || !muxerStarted) {
            samplesDropped++;
        } else {
            try {
                muxer.writeSampleData(track,
                        ByteBuffer.wrap(item.data, 0, item.size), item.info);
                samplesWritten++;
            } catch (Exception e) { samplesDropped++; }
        }
        recyclePending(item);
    }

    private void maybeStartMuxerWriter(java.util.ArrayDeque<WriteItem> pending) {
        if (muxerStarted || muxer == null || videoTrackFormat == null) return;
        boolean audioNeeded = audioModeEffective != AUDIO_NONE;
        if (audioNeeded && audioTrackFormat == null
                && !writerForceVideoOnly && !writerEnding) return;
        if (audioNeeded && audioTrackFormat == null) {
            audioWarning = "Audio off: audio track never started; video only.";
            audioModeEffective = AUDIO_NONE; audioNeeded = false;
        }
        try {
            videoTrackIndex = muxer.addTrack(videoTrackFormat);
            if (audioNeeded) audioTrackIndex = muxer.addTrack(audioTrackFormat);
            muxer.start(); muxerStarted = true;
        } catch (Exception e) {
            if (lastError.isEmpty())
                lastError = "Muxer start failed: " + describe(e);
            return;
        }
        WriteItem it;
        while ((it = pending.poll()) != null) writeItemLocked(it);
    }

    /** At finish: drain writer queue before muxer stop. */
    private void flushMuxer() {
        writerEnding = true;
        Thread w = writerThread;
        if (w != null && w != Thread.currentThread()) {
            try { w.join(5000); } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            if (w.isAlive()) w.interrupt();
        }
        writerThread = null;
    }

    // ------------------------------------------------------------ video drain

    // Long blocking dequeue (500 ms) on a dedicated thread: wakes
    // immediately on a frame, otherwise only to run the 3 s EOS
    // safety net / notification / rotation checks. No polling.
    private void videoDrainLoop() {
        // v0.2.11: DISPLAY priority competed with the game/UI thread;
        // -2 is timely without stealing the display slice.
        Process.setThreadPriority(-2);
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (!finished.get()) {
                // Safety net: if END_OF_STREAM never arrives within
                // 3 s of the stop signal, finish with what we have.
                if (stopping.get() && stopSignalElapsed > 0
                        && SystemClock.elapsedRealtime() - stopSignalElapsed > 3000) {
                    break;
                }
                maybeStartMuxerWithoutAudio();
                maybeUpdateNotification();
                checkRotation();
                int index = encoder.dequeueOutputBuffer(info, 500_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    onTrackFormat(false, encoder.getOutputFormat());
                } else if (index >= 0) {
                    ByteBuffer buffer = encoder.getOutputBuffer(index);
                    boolean configBuffer =
                            (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    boolean keyFrame =
                            (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                    if (buffer != null && info.size > 0 && !configBuffer) {
                        if (paused || discardUntilEos) {
                            // Discard while paused.
                        } else if ((waitingForKeyFrame || waitingKeyFrameNoRebase)
                                && !keyFrame) {
                            samplesDropped++;
                        } else {
                            if (waitingForKeyFrame) {
                                waitingForKeyFrame = false;
                                long interval = fps > 0 ? 1_000_000L / fps : 16_667;
                                videoPtsOffsetUs = info.presentationTimeUs
                                        - (lastVideoOutPtsUs + interval);
                            }
                            waitingKeyFrameNoRebase = false;
                            if (videoPtsOffsetUs == Long.MIN_VALUE) {
                                videoPtsOffsetUs = info.presentationTimeUs;
                            }
                            long outPts = info.presentationTimeUs - videoPtsOffsetUs;
                            if (outPts <= lastVideoOutPtsUs) {
                                outPts = lastVideoOutPtsUs + 1;
                            }
                            // Late-frame guard: encoder >1s behind
                            // realtime on a non-key frame = lag backlog.
                            // Drop to next keyframe (counted), keep PTS
                            // timeline for A/V sync. Never queue lag.
                            long behindUs = elapsedActiveMs() * 1000L - outPts;
                            if (!keyFrame && frameCount > 120
                                    && behindUs > 1_000_000L && !stopping.get()) {
                                samplesDropped++;
                                waitingKeyFrameNoRebase = true;
                                try {
                                    Bundle params = new Bundle();
                                    params.putInt(
                                            MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
                                    encoder.setParameters(params);
                                } catch (Exception ignored) { }
                            } else if (writeSample(false, buffer, info, outPts)) {
                                if (prevOutPtsUs >= 0 && frameCount >= 1) {
                                    long gap = outPts - prevOutPtsUs;
                                    long target = fps > 0 ? 1_000_000L / fps : 16_667;
                                    // Honest: ALL intervals count. Old
                                    // code excluded gaps >100ms, hiding
                                    // the 373ms worst gap and inflating
                                    // Stable %. Static screens will show
                                    // low stable - that is truth, noted in UI.
                                    intervalCount++;
                                    if (gap <= target * 3 / 2) stableIntervalCount++;
                                    if (gap > worstGapUs) worstGapUs = gap;
                                }
                                if (outPts != lastUniquePtsUs) {
                                    uniqueFrameCount++;
                                    lastUniquePtsUs = outPts;
                                }
                                prevOutPtsUs = outPts;
                                lastVideoOutPtsUs = outPts;
                                frameCount++;
                                if (pacing != null) {
                                    pacing.add(outPts,
                                            elapsedActiveMs() * 1000L);
                                    if (pacing.overloaded && !loadStepped
                                            && actualBitrate > 0
                                            && encoder != null) {
                                        loadStepped = true;
                                        try {
                                            Bundle lp = new Bundle();
                                            lp.putInt(MediaCodec
                                                .PARAMETER_KEY_VIDEO_BITRATE,
                                                (int) (actualBitrate * 0.85));
                                            encoder.setParameters(lp);
                                        } catch (Exception ignored) { }
                                    }
                                }
                                // Every frame: old every-4th sampling
                                // made Live FPS read ~1/4 of real.
                                noteOutputFrameForLiveFps();
                            }
                        }
                    }
                    encoder.releaseOutputBuffer(index, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            if (recording && !stopping.get()) {
                lastError = "Recording stopped by an encoder error: " + describe(e);
            }
        } finally {
            drainFinished();
        }
    }

    private void drainFinished() {
        if (drainsRemaining.decrementAndGet() <= 0) {
            finishAndPublish();
        }
    }

    // ------------------------------------------------- live meter + thermal

    /** Drain-thread only: rolling 2 s real FPS, O(1) per frame. */
    private void noteOutputFrameForLiveFps() {
        long now = SystemClock.elapsedRealtime();
        int tail = (frameTimesHead + frameTimesCount) % frameTimesMs.length;
        frameTimesMs[tail] = now;
        if (frameTimesCount < frameTimesMs.length) frameTimesCount++;
        else frameTimesHead = (frameTimesHead + 1) % frameTimesMs.length;
        while (frameTimesCount > 0
                && now - frameTimesMs[frameTimesHead] > 2000) {
            frameTimesHead = (frameTimesHead + 1) % frameTimesMs.length;
            frameTimesCount--;
        }
        if (frameTimesCount > 1) {
            long spanMs = now - frameTimesMs[frameTimesHead];
            liveFpsValue = spanMs > 0
                    ? (frameTimesCount - 1) * 1000.0 / spanMs : 0;
        } else {
            liveFpsValue = 0;
        }
    }

    /**
     * Notification update folded into the drain loop (no meter
     * thread): at most every 2 s, or sooner when live FPS moves by
     * 2+ (checked at most every 500 ms). Chronometer self-ticks.
     */
    private void maybeUpdateNotification() {
        if (!recording || finished.get() || stopping.get()) return;
        long now = SystemClock.elapsedRealtime();
        double fpsNow = liveFps();
        // v0.2.11: was up to every 500 ms (notification rebuild + IPC
        // churn during recording). Chronometer self-ticks; 5 s is plenty.
        boolean due = now - lastNotificationMs >= 5000;
        if (!due) return;
        lastNotificationMs = now;
        lastNotificationFps = fpsNow;
        updateNotification();
    }

    /** Note a mid-record rotation; capture size stays as started. */
    private long lastRotationCheckMs = 0;
    private void checkRotation() {
        if (rotatedMidRecord) return;
        // v0.2.11: this ran EVERY drain-loop iteration (per frame):
        // a WindowManager IPC per frame. Once per 2 s is enough.
        long nowMs = SystemClock.elapsedRealtime();
        if (nowMs - lastRotationCheckMs < 2000) return;
        lastRotationCheckMs = nowMs;
        try {
            WindowManager wm = (WindowManager)
                    getSystemService(Context.WINDOW_SERVICE);
            if (wm != null
                    && wm.getDefaultDisplay().getRotation() != startRotation) {
                rotatedMidRecord = true;
            }
        } catch (Exception ignored) { }
    }

    /**
     * Thermal guard (API 29+): on SEVERE heat the encoder
     * bitrate steps down (75%, then 60% at CRITICAL) so smoothness
     * survives a hot phone instead of collapsing. Fully guarded:
     * unsupported devices simply never fire / never apply.
     */
    private void registerThermalGuard() {
        if (Build.VERSION.SDK_INT < 29) return;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            thermalListener = status -> onThermalStatus(status);
            pm.addThermalStatusListener(thermalListener);
            onThermalStatus(pm.getCurrentThermalStatus());
        } catch (Exception ignored) {
            thermalListener = null;
        }
    }

    private void unregisterThermalGuard() {
        if (Build.VERSION.SDK_INT < 29 || thermalListener == null) return;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) pm.removeThermalStatusListener(thermalListener);
        } catch (Exception ignored) { }
        thermalListener = null;
    }

    private double thermalStartFactor() {
        if (Build.VERSION.SDK_INT < 29) return 1.0;
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm == null) return 1.0;
            int status = pm.getCurrentThermalStatus();
            if (status >= 4) { thermalStep = 3; thermalNote = "Phone was hot; quality lowered to protect smoothness."; return 0.60; }
            if (status >= 3) { thermalStep = 2; thermalNote = "Phone was hot; quality lowered to protect smoothness."; return 0.75; }
            if (status >= 2) { thermalStep = 1; thermalNote = "Phone was warm; quality balanced to protect smoothness."; return 0.85; }
        } catch (Exception ignored) { }
        return 1.0;
    }

    private void onThermalStatus(int status) {
        if (!recording || stopping.get()) return;
        if (useMediaRecorder) {
            // Bitrate is fixed after prepare; record honest note.
            if (status >= 2 && thermalNote.isEmpty()) {
                thermalNote = "Phone got hot during recording; next recording will balance quality to protect smoothness.";
            }
            return;
        }
        if (encoder == null) return;
        // THERMAL_STATUS_MODERATE = 2, SEVERE = 3, CRITICAL = 4.
        // Step bitrate down early to protect FPS; never restore
        // mid-record (wantedStep only ever increases).
        int wantedStep = status >= 4 ? 3 : (status >= 3 ? 2
                : (status >= 2 ? 1 : 0));
        if (wantedStep <= thermalStep || actualBitrate <= 0) return;
        double factor = wantedStep == 3 ? 0.60
                : (wantedStep == 2 ? 0.75 : 0.85);
        try {
            Bundle params = new Bundle();
            params.putInt(MediaCodec.PARAMETER_KEY_VIDEO_BITRATE,
                    (int) (actualBitrate * factor));
            encoder.setParameters(params);
            thermalStep = wantedStep;
            thermalNote = "Phone got hot during recording; bitrate stepped to "
                    + (int) (factor * 100) + "% to protect smoothness (thermal guard).";
        } catch (Exception ignored) {
            // Encoder refused: keep recording as-is, never crash.
        }
    }

    // ------------------------------------------------------------ pause/stop

    private synchronized void pauseRecording() {
        if (!recording || paused || stopping.get()) return;
        accumulatedActiveMs += SystemClock.elapsedRealtime() - activeSinceElapsed;
        if (useMediaRecorder && mediaRecorder != null
                && Build.VERSION.SDK_INT >= 24) {
            try { mediaRecorder.pause(); } catch (Exception ignored) { }
        }
        paused = true;
        updateNotification();
    }

    private synchronized void resumeRecording() {
        if (!recording || !paused || stopping.get()) return;
        if (useMediaRecorder && mediaRecorder != null
                && Build.VERSION.SDK_INT >= 24) {
            try { mediaRecorder.resume(); } catch (Exception ignored) { }
            activeSinceElapsed = SystemClock.elapsedRealtime();
            paused = false; updateNotification(); return;
        }
        // Ask for a sync frame; video drain discards until it arrives.
        waitingForKeyFrame = true;
        if (pacing != null) pacing.resetSegment();
        try {
            Bundle params = new Bundle();
            params.putInt(MediaCodec.PARAMETER_KEY_REQUEST_SYNC_FRAME, 0);
            if (encoder != null) encoder.setParameters(params);
        } catch (Exception ignored) {
            // Keep waiting: writing P-frames that reference discarded
            // paused frames would artifact until the next keyframe.
        }
        activeSinceElapsed = SystemClock.elapsedRealtime();
        paused = false;
        updateNotification();
    }

    private synchronized void stopRecording() {
        if (!recording || !stopping.compareAndSet(false, true)) return;
        stopSignalElapsed = SystemClock.elapsedRealtime();
        if (!paused) {
            accumulatedActiveMs += SystemClock.elapsedRealtime() - activeSinceElapsed;
        } else {
            // Frames encoded during the pause must never enter the
            // file (timeline jump bug); drains discard until EOS.
            discardUntilEos = true;
        }
        paused = false;
        if (useMediaRecorder) {
            try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Exception ignored) { }
            virtualDisplay = null;
            try { if (mediaRecorder != null) mediaRecorder.stop(); } catch (Exception ignored) { }
            try { if (mediaRecorder != null) { mediaRecorder.reset(); mediaRecorder.release(); } } catch (Exception ignored) { }
            mediaRecorder = null;
            finishMediaRecorder();
            return;
        }
        // Stop new frames first, then tell the encoders to flush.
        try { if (virtualDisplay != null) virtualDisplay.release(); }
        catch (Exception ignored) { }
        virtualDisplay = null;
        // Stopping AudioRecords unblocks the audio input thread, which
        // then queues EOS to the audio encoder.
        try { if (micRecord != null) micRecord.stop(); } catch (Exception ignored) { }
        try { if (internalRecord != null) internalRecord.stop(); }
        catch (Exception ignored) { }
        try { if (encoder != null) encoder.signalEndOfInputStream(); }
        catch (Exception ignored) { }
        // Drain loops see END_OF_STREAM (or their 3 s safety net) and
        // the last one calls finishAndPublish().
    }

    private void finishAndPublish() {
        if (!finished.compareAndSet(false, true)) return;
        unregisterThermalGuard();
        flushMuxer(); // every queued sample written before muxer stop
        boolean wasMuxerStarted = muxerStarted;
        long written = samplesWritten;
        try {
            if (muxer != null) {
                if (wasMuxerStarted && written > 0) {
                    try { muxer.stop(); } catch (Exception ignored) { }
                }
                muxer.release();
            }
        } catch (Exception ignored) { }
        muxer = null;

        try { if (encoder != null) { encoder.stop(); encoder.release(); } }
        catch (Exception ignored) { }
        encoder = null;
        releaseAudioQuietly();
        try { if (inputSurface != null) inputSurface.release(); }
        catch (Exception ignored) { }
        inputSurface = null;
        try { if (virtualDisplay != null) virtualDisplay.release(); }
        catch (Exception ignored) { }
        virtualDisplay = null;
        try {
            if (projection != null) {
                // Unregister first so our own stop() does not re-enter.
                projection.unregisterCallback(projectionCallback);
                projection.stop();
            }
        } catch (Exception ignored) { }
        projection = null;
        if (encoderThread != null) { encoderThread.quitSafely(); encoderThread = null; }

        double durationSec = lastVideoOutPtsUs > 0
                ? lastVideoOutPtsUs / 1_000_000.0 : 0;
        double realFps = (durationSec > 0 && frameCount > 1)
                ? (frameCount - 1) / durationSec : 0;
        double uniqueFps = (durationSec > 0 && uniqueFrameCount > 1)
                ? (uniqueFrameCount - 1) / durationSec : 0;

        boolean published = false;
        long sizeBytes = (tempFile != null && tempFile.exists()) ? tempFile.length() : 0;
        if (wasMuxerStarted && written > 0 && sizeBytes > 0) {
            published = publishToMovies();
        }

        String result;
        if (published) {
            result = "Saved \u2022 " + width + "x" + height
                    + " \u2022 " + String.format(Locale.US, "%.1f", uniqueFps) + " FPS"
                    + " \u2022 " + String.format(Locale.US, "%.1f", durationSec) + " s"
                    + " \u2022 " + String.format(Locale.US, "%.1f", sizeBytes / 1_000_000.0) + " MB";
            if (samplesDropped > 0) result += "\nDropped frames: " + samplesDropped;
            String note = !guardNote.isEmpty() ? guardNote
                    : !thermalNote.isEmpty() ? "Phone got hot; quality was lowered to protect smoothness."
                    : !audioWarning.isEmpty() ? audioWarning : "";
            if (!note.isEmpty()) result += "\n" + note;
            lastError = "";
        } else if (lastError.isEmpty()) {
            result = "";
            lastError = "Recording produced no usable video. "
                    + "Try 720 / 60 FPS and record moving content.";
            if (tempFile != null && tempFile.exists()) tempFile.delete();
        } else {
            result = "";
            if (tempFile != null && tempFile.exists()) tempFile.delete();
        }
        if (published) {
            long gaps = pacing != null ? pacing.gaps : 0;
            long worstMs = pacing != null ? pacing.worstUs / 1000 : 0;
            result += "\nReport: Unique FPS "
                    + String.format(Locale.US, "%.1f", uniqueFps)
                    + " \u2022 gaps " + gaps
                    + " \u2022 worst gap " + worstMs + " ms"
                    + " \u2022 writer delay " + writerPeakDelayMs + " ms"
                    + (loadStepped ? " \u2022 load balanced" : "");
            // Auto learning: heavy -> lighter next, good x2 -> step-up.
            try {
                android.content.SharedPreferences lp =
                        getSharedPreferences("screen_recorder_prefs", MODE_PRIVATE);
                int level = lp.getInt("learnLevel", 0);
                int streak = lp.getInt("learnGoodStreak", 0);
                boolean heavy = durationSec >= 10 && (loadStepped
                        || thermalStep > 0
                        || (fps > 0 && uniqueFps < fps * 0.85));
                boolean good = durationSec >= 10 && !heavy && pacing != null
                        && pacing.sustained();
                streak = good ? streak + 1 : 0;
                int next = Policy.learnLevel(level, heavy, good, streak);
                if (next != level) streak = 0;
                lp.edit().putInt("learnLevel", next)
                        .putInt("learnGoodStreak", streak).apply();
                if (heavy) result += "\nNext Auto will be lighter for smoothness.";
                else if (next > level)
                    result += "\nPhone handled it well; next Smooth can step up.";
            } catch (Exception ignored) { }
        }
        lastResult = result;
        recording = false;
        paused = false;
        config = "";
        stopForeground(true);
        stopSelf();
    }

    private boolean publishToMovies() {
        if (Build.VERSION.SDK_INT < 29) {
            // Pre-Android-10: keep the file in app Movies folder.
            return tempFile != null && tempFile.exists();
        }
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put(MediaStore.Video.Media.DISPLAY_NAME, displayName);
        values.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4");
        values.put(MediaStore.Video.Media.RELATIVE_PATH,
                Environment.DIRECTORY_MOVIES + "/ScreenRecorder");
        values.put(MediaStore.Video.Media.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values);
        if (uri == null) return false;
        try (FileInputStream in = new FileInputStream(tempFile);
             OutputStream out = resolver.openOutputStream(uri)) {
            if (out == null) return false;
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        } catch (IOException e) {
            resolver.delete(uri, null, null);
            return false;
        }
        values.clear();
        values.put(MediaStore.Video.Media.IS_PENDING, 0);
        resolver.update(uri, values, null, null);
        tempFile.delete();
        return true;
    }

    private void fail(String message) {
        countingDown = false;
        countdownSecondsLeft = 0;
        lastError = message;
        lastResult = "";
        recording = false;
        paused = false;
        finished.set(true);
        unregisterThermalGuard();
        // Best-effort cleanup so a failed start never leaves a zombie.
        try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Exception ignored) { }
        try { if (mediaRecorder != null) { mediaRecorder.reset(); mediaRecorder.release(); } } catch (Exception ignored) { }
        mediaRecorder = null;
        flushMuxer();
        try { if (encoder != null) { encoder.stop(); encoder.release(); } } catch (Exception ignored) { }
        releaseAudioQuietly();
        try { if (inputSurface != null) inputSurface.release(); } catch (Exception ignored) { }
        try {
            if (projection != null) {
                projection.unregisterCallback(projectionCallback);
                projection.stop();
            }
        } catch (Exception ignored) { }
        if (encoderThread != null) { encoderThread.quitSafely(); encoderThread = null; }
        virtualDisplay = null;
        encoder = null;
        inputSurface = null;
        projection = null;
        try { stopForeground(true); } catch (Exception ignored) { }
        stopSelf();
    }


    // ------------------------------------------------------------ notification

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        // DEFAULT importance so the icon + actions are visible
        // (LOW hid it in the old Femilaa attempt); sound off.
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "1MB Recorder recording", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setSound(null, null);
        channel.enableVibration(false);
        nm.createNotificationChannel(channel);
    }

    private void updateNotification() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIFICATION_ID, buildNotification());
        } catch (Exception ignored) { }
    }

    private void ensurePendingIntents() {
        if (cachedOpenPi != null) return;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT
                | PendingIntent.FLAG_IMMUTABLE;
        cachedOpenPi = PendingIntent.getActivity(this, 0,
                new Intent(this, MainActivity.class), flags);
        Intent stop = new Intent(this, RecorderService.class);
        stop.setAction(ACTION_STOP);
        cachedStopPi = PendingIntent.getService(this, 1, stop, flags);
        Intent pause = new Intent(this, RecorderService.class);
        pause.setAction(ACTION_PAUSE);
        cachedPausePi = PendingIntent.getService(this, 2, pause, flags);
        Intent resume = new Intent(this, RecorderService.class);
        resume.setAction(ACTION_RESUME);
        cachedResumePi = PendingIntent.getService(this, 3, resume, flags);
        Intent cancel = new Intent(this, RecorderService.class);
        cancel.setAction(ACTION_CANCEL_COUNTDOWN);
        cachedCancelPi = PendingIntent.getService(this, 4, cancel, flags);
    }

    private Notification buildNotification() {
        ensurePendingIntents();
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        long elapsedSec = elapsedActiveMs() / 1000;
        if (countingDown) {
            b.setContentTitle("1MB Recorder starts in "
                            + countdownSecondsLeft)
                    .setContentText("Switch to your game now if you want")
                    .setSmallIcon(android.R.drawable.ic_menu_camera)
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(cachedOpenPi)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel,
                            "Cancel", cachedCancelPi);
            return b.build();
        }
        b.setContentTitle(paused ? "Recording paused" : "Recording screen")
                .setContentText((config.isEmpty()
                        ? width + "x" + height + " @ " + fps + " FPS" : config)
                        + (paused ? "  \u2022  Paused " + String.format(Locale.US, "%02d:%02d",
                                elapsedSec / 60, elapsedSec % 60)
                                : (useMediaRecorder ? "" : "  \u2022  Live FPS "
                                        + String.format(Locale.US, "%.0f", liveFps()))))
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(cachedOpenPi)
                .addAction(paused ? android.R.drawable.ic_media_play
                                : android.R.drawable.ic_media_pause,
                        paused ? "Resume" : "Pause",
                        paused ? cachedResumePi : cachedPausePi)
                .addAction(android.R.drawable.ic_media_pause, "Stop", cachedStopPi);
        if (!paused) {
            b.setUsesChronometer(true)
                    .setWhen(System.currentTimeMillis() - elapsedActiveMs());
        }
        return b.build();
    }

    @Override public void onDestroy() {
        if (recording && !stopping.get()) stopRecording();
        super.onDestroy();
    }
}
