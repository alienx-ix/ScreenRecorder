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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;

/**
 * 1MB Recorder v0.2.9: Direct recording only, strict algorithm guard.
 * MediaProjection -> VirtualDisplay -> MediaCodec input Surface ->
 * MediaMuxer, with optional AAC audio (internal playback capture,
 * microphone, or both mixed) muxed into the same MP4.
 *
 * Frames never touch the CPU and there is no extra GPU pass, no
 * software encode and no frame copying. No repeat-previous-frame:
 * the encoded FPS is the real FPS. Clean display-refresh divisor FPS
 * only, hardware encoder verified, quality bitrate, countdown inside
 * the service, thermal guard and a non-blocking writer queue.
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
    private static final int AUDIO_BITRATE = 128_000;
    private static final int AUDIO_CHUNK_FRAMES = 2048; // v0.2.11: half the audio wakeups/mix passes
    private static final int MAX_QUEUED_SAMPLES = 240;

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
    private Surface inputSurface;
    private HandlerThread encoderThread;
    private Thread videoDrainThread;
    private Thread audioInputThread;
    private Thread audioDrainThread;
    private Thread writerThread;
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

    // Muxer state is owned by the single writer thread: drain
    // threads only enqueue copied samples, so file writes can never
    // stall the encoder drain. Track formats and the video-only
    // watchdog travel through the same queue, preserving order.
    // Queue-full policy: offer with a short timeout; on timeout drop
    // (counted) rather than deadlock or stall the encoder. The queue
    // holds ~1.5 s of samples; late non-key frames drop (counted)
    // instead of building a backlog the encoder must wait behind.
    // storage pressure; a dropped non-keyframe may artifact until the
    // next keyframe, which beats a frozen recording.
    private static final int WRITE_QUEUE_CAPACITY = 90;
    private final BlockingQueue<WriteItem> writeQueue =
            new ArrayBlockingQueue<>(WRITE_QUEUE_CAPACITY);
    private final ArrayDeque<WriteItem> pendingSamples = new ArrayDeque<>();
    private final ArrayDeque<byte[]> sampleBufferPool = new ArrayDeque<>();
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
        static final int SAMPLE = 0, FORMAT = 1, START_VIDEO_ONLY = 2, POISON = 3;
        int type;
        boolean audio;
        byte[] data;
        int size;
        final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        MediaFormat format;
        CountDownLatch done;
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
            case AUDIO_INTERNAL: return "Internal audio";
            case AUDIO_MIC: return "Microphone";
            case AUDIO_BOTH: return "Internal + Mic";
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
        writeQueue.clear();
        pendingSamples.clear();

        width = intent.getIntExtra(EXTRA_WIDTH, 720);
        height = intent.getIntExtra(EXTRA_HEIGHT, 1280);
        requestedWidth = width;
        requestedHeight = height;
        fps = intent.getIntExtra(EXTRA_FPS, 60);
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

        config = (gameMode ? "Game Mode, " : "")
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
        writerThread = new Thread(this::writerLoop, "recorder-writer");
        writerThread.start();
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
        MediaCodecInfo chosen = null;
        boolean chosenHardware = false;
        try {
            MediaCodecList list =
                    new MediaCodecList(MediaCodecList.REGULAR_CODECS);
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                boolean supports = false;
                for (String type : info.getSupportedTypes()) {
                    if (mime.equals(type)) { supports = true; break; }
                }
                if (!supports) continue;
                boolean hardware = MainActivity.isHardwareEncoder(info);
                if (chosen == null || (hardware && !chosenHardware)) {
                    chosen = info;
                    chosenHardware = hardware;
                    if (hardware) break;
                }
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
            codecNote = "Format auto-corrected to " + codecEffectiveLabel
                    + " for this size.";
            return;
        }
        throw new IOException("Encoder rejected every size/codec." + errors);
    }

    private boolean tryCodecChain(String mime, StringBuilder errors) {
        int reqW = requestedWidth, reqH = requestedHeight;
        width = reqW;
        height = reqH;
        // Graduated fallback: all keys -> priority+B-frames+colour ->
        // minimal keys -> aspect-fit size. One rejected key no longer
        // loses every smoothness/quality key at once.
        int[] levels = {2, 1, 0};
        String[] levelNames = {"all keys", "mid keys", "minimal keys"};
        for (int i = 0; i < levels.length; i++) {
            try {
                tryConfigure(mime, reqW, reqH, levels[i]);
                return true;
            } catch (Exception e) {
                errors.append(" [").append(mime).append(" ").append(levelNames[i])
                      .append(" ").append(reqW).append("x").append(reqH)
                      .append(": ").append(describe(e)).append("]");
                releaseEncoderQuietly();
            }
        }
        int[] fit = fitInsideEncoderRanges(mime, reqW, reqH);
        if (fit != null && (fit[0] != reqW || fit[1] != reqH)) {
            try {
                tryConfigure(mime, fit[0], fit[1], 0);
                width = fit[0];
                height = fit[1];
                return true;
            } catch (Exception e) {
                errors.append(" [").append(mime).append(" fallback ")
                      .append(fit[0]).append("x").append(fit[1])
                      .append(": ").append(describe(e)).append("]");
                releaseEncoderQuietly();
            }
        }
        return false;
    }

    /**
     * level 2 = all keys, 1 = priority+B-frames+colour, 0 = minimal.
     * Level 2 includes the encoder-side FPS cap: the encoder drops
     * excess frames instead of building a backlog.
     */
    private void tryConfigure(String mime, int w, int h, int level)
            throws IOException {
        int bitrate = computeBitrate(mime, w, h);
        MediaFormat format = MediaFormat.createVideoFormat(mime, w, h);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 4); // v0.2.11: 2s keyframes spiked encoder load; 4s halves spikes, seek still fine
        encoder = createPreferredEncoder(mime);
        // VBR: static screen content shrinks automatically instead of
        // burning a constant bitrate. Only when the encoder supports it.
        try {
            MediaCodecInfo.EncoderCapabilities encCaps = encoder.getCodecInfo()
                    .getCapabilitiesForType(mime).getEncoderCapabilities();
            if (encCaps != null && encCaps.isBitrateModeSupported(
                    MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)) {
                format.setInteger(MediaFormat.KEY_BITRATE_MODE,
                        MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR);
            }
        } catch (Exception ignored) { }
        if (level >= 1) {
            format.setInteger(MediaFormat.KEY_PRIORITY, 0);
            if (Build.VERSION.SDK_INT >= 29) {
                // No B-frames: encoder never holds a frame back
                // waiting for a future one; timing stays regular.
                format.setInteger(MediaFormat.KEY_MAX_B_FRAMES, 0);
            }
            // Colour correctness (scrcpy sets LIMITED range): screen
            // content is BT.709 limited-range SDR.
            try {
                format.setInteger(MediaFormat.KEY_COLOR_RANGE,
                        MediaFormat.COLOR_RANGE_LIMITED);
                format.setInteger(MediaFormat.KEY_COLOR_STANDARD,
                        MediaFormat.COLOR_STANDARD_BT709);
                format.setInteger(MediaFormat.KEY_COLOR_TRANSFER,
                        MediaFormat.COLOR_TRANSFER_SDR_VIDEO);
            } catch (Exception ignored) { }
            applyProfileLevel(mime, format);
        }
        if (Build.VERSION.SDK_INT >= 29) {
            // Cap frames fed to the encoder at the selected FPS, at
            // EVERY fallback level (v0.2.11: minimal-keys fallback
            // previously lost the cap and flooded the encoder).
            format.setInteger(MediaFormat.KEY_MAX_FPS_TO_ENCODER, fps);
        }
        if (level >= 1 && Build.VERSION.SDK_INT >= 29) {
            // Tell the encoder its real operating rate so Qualcomm
            // clocks for exactly this rate, not a guessed maximum.
            try { format.setFloat(MediaFormat.KEY_OPERATING_RATE, fps); }
            catch (Exception ignored) { }
        }
        // v0.2.11: KEY_LOW_LATENCY removed. It is a streaming key;
        // on Qualcomm it can force a fast/low-quality encode mode
        // with worse frame pacing. File recording wants steady
        // throughput, not minimum latency.
        // Deliberately NO KEY_REPEAT_PREVIOUS_FRAME_AFTER: duplicate
        // frames would fake the FPS. Real frames only.
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        inputSurface = encoder.createInputSurface();
        if (Build.VERSION.SDK_INT >= 30) {
            // Real FPS cap at the producer: tell SurfaceFlinger this
            // surface is a fixed-rate source at the selected FPS, so a
            // 120 Hz screen does not flood a 60 FPS recording (v0.2.9
            // produced 79.7 real FPS at selected 60). Best-effort hint;
            // KEY_MAX_FPS_TO_ENCODER + KEY_FRAME_RATE back it up.
            try {
                inputSurface.setFrameRate(fps,
                        android.view.Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE);
            } catch (Exception ignored) { }
        }
        encoder.start();
        actualBitrate = bitrate;
    }

    /** Explicit High profile (H.264) / Main (HEVC) where supported. */
    private void applyProfileLevel(String mime, MediaFormat format) {
        try {
            int wantedProfile = MediaFormat.MIMETYPE_VIDEO_HEVC.equals(mime)
                    ? MediaCodecInfo.CodecProfileLevel.HEVCProfileMain
                    : MediaCodecInfo.CodecProfileLevel.AVCProfileHigh;
            MediaCodecInfo.CodecProfileLevel[] levels = encoder.getCodecInfo()
                    .getCapabilitiesForType(mime).profileLevels;
            boolean profileSupported = false;
            for (MediaCodecInfo.CodecProfileLevel pl : levels) {
                if (pl.profile == wantedProfile) profileSupported = true;
            }
            if (profileSupported) {
                format.setInteger(MediaFormat.KEY_PROFILE, wantedProfile);
                // v0.2.11: no KEY_LEVEL. Forcing the encoder's MAX
                // level (e.g. HEVC 6.2) makes Qualcomm allocate/clock
                // for a far bigger stream than this recording; the
                // encoder picks the smallest sufficient level itself.
            }
        } catch (Exception ignored) {
            // Encoder default profile; graduated fallback covers rejects.
        }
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
            MediaCodec probe = createPreferredEncoder(mime);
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

    /** Enqueues a track format; the writer starts the muxer. */
    private void onTrackFormat(boolean audio, MediaFormat format) {
        if (audio) audioFormatKnown = true; else videoFormatKnown = true;
        WriteItem item = new WriteItem();
        item.type = WriteItem.FORMAT;
        item.audio = audio;
        item.format = format;
        enqueue(item, true);
    }

    /**
     * Watchdog: if the audio track format never arrives (audio encoder
     * died silently), start the muxer video-only after 3 s instead of
     * buffering forever and losing the whole recording.
     */
    private void maybeStartMuxerWithoutAudio() {
        if (muxerStarted || !videoFormatKnown || audioFormatKnown) return;
        if (audioModeEffective == AUDIO_NONE) return;
        if (elapsedActiveMs() < 3000) return;
        if (!videoOnlyStartQueued.compareAndSet(false, true)) return;
        WriteItem item = new WriteItem();
        item.type = WriteItem.START_VIDEO_ONLY;
        enqueue(item, true);
    }

    private void enqueue(WriteItem item, boolean important) {
        // Non-key video: never block the encoder drain (a blocked
        // drain backpressures the encoder and the game feels it).
        // Keyframes/audio/formats get a 100 ms timeout only.
        boolean queued;
        if (important) {
            try {
                queued = writeQueue.offer(item, 100, TimeUnit.MILLISECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                queued = false;
            }
        } else {
            queued = writeQueue.offer(item);
        }
        if (!queued) {
            samplesDropped++;
            recycleWriteItem(item);
        }
    }

    private final ArrayDeque<WriteItem> writeItemPool = new ArrayDeque<>();
    private WriteItem obtainWriteItem() {
        synchronized (writeItemPool) {
            WriteItem it = writeItemPool.poll();
            if (it != null) return it;
        }
        return new WriteItem();
    }
    private void recycleWriteItem(WriteItem item) {
        recycle(item);
        item.format = null;
        item.done = null;
        item.size = 0;
        synchronized (writeItemPool) {
            if (writeItemPool.size() < 64) writeItemPool.add(item);
        }
    }

    private byte[] obtainSampleBuffer(int size) {
        synchronized (sampleBufferPool) {
            byte[] b = sampleBufferPool.poll();
            if (b != null && b.length >= size) return b;
        }
        return new byte[size];
    }

    private void recycle(WriteItem item) {
        if (item.data != null && item.data.length <= 512_000) {
            synchronized (sampleBufferPool) {
                if (sampleBufferPool.size() < 32) sampleBufferPool.add(item.data);
            }
        }
        item.data = null;
    }

    /** Copies the sample (pooled buffer) and enqueues for the writer. */
    private void writeSample(boolean audio, ByteBuffer buffer,
                             MediaCodec.BufferInfo info, long outPtsUs) {
        WriteItem item = obtainWriteItem(); // v0.2.11: no per-frame allocation
        item.type = WriteItem.SAMPLE;
        item.audio = audio;
        item.data = obtainSampleBuffer(info.size);
        item.size = info.size;
        buffer.position(info.offset);
        buffer.limit(info.offset + info.size);
        buffer.get(item.data, 0, info.size);
        item.info.set(0, info.size, outPtsUs, info.flags);
        boolean keyFrame =
                (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
        enqueue(item, audio || keyFrame);
    }

    /** Single writer thread: owns every MediaMuxer call. */
    private void writerLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT); // v0.2.11: BACKGROUND starved the writer, queue filled, drain blocked on keyframes
        try {
            while (true) {
                WriteItem item = writeQueue.take();
                if (item.type == WriteItem.POISON) {
                    // All prior items processed: queue fully flushed.
                    if (item.done != null) item.done.countDown();
                    return;
                } else if (item.type == WriteItem.FORMAT) {
                    if (item.audio) {
                        if (audioTrackFormat == null) audioTrackFormat = item.format;
                    } else {
                        if (videoTrackFormat == null) videoTrackFormat = item.format;
                    }
                    maybeStartMuxer(false);
                } else if (item.type == WriteItem.START_VIDEO_ONLY) {
                    maybeStartMuxer(true);
                } else {
                    if (muxerStarted) {
                        writeSampleWriter(item);
                        recycleWriteItem(item);
                    } else if (pendingSamples.size() < MAX_QUEUED_SAMPLES) {
                        pendingSamples.add(item);
                    } else {
                        samplesDropped++;
                        recycleWriteItem(item);
                    }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** Writer-thread only. Starts muxer when tracks are known. */
    private void maybeStartMuxer(boolean forceVideoOnly) {
        if (muxerStarted || muxer == null || videoTrackFormat == null) return;
        boolean audioNeeded = audioModeEffective != AUDIO_NONE;
        if (audioNeeded && audioTrackFormat == null && !forceVideoOnly) return;
        if (audioNeeded && audioTrackFormat == null) {
            audioWarning = "Audio off: audio track never started; video only.";
            audioModeEffective = AUDIO_NONE;
            audioNeeded = false;
        }
        videoTrackIndex = muxer.addTrack(videoTrackFormat);
        if (audioNeeded) audioTrackIndex = muxer.addTrack(audioTrackFormat);
        muxer.start();
        muxerStarted = true;
        WriteItem s;
        while ((s = pendingSamples.poll()) != null) {
            writeSampleWriter(s); // drops audio if no audio track
            recycleWriteItem(s);
        }
    }

    /** Writer-thread only. */
    private void writeSampleWriter(WriteItem item) {
        int track = item.audio ? audioTrackIndex : videoTrackIndex;
        if (track < 0 || muxer == null) return;
        try {
            muxer.writeSampleData(track,
                    ByteBuffer.wrap(item.data, 0, item.size), item.info);
            samplesWritten++;
        } catch (Exception e) {
            if (lastError.isEmpty() && !stopping.get()) {
                lastError = "Muxer write failed: " + describe(e);
            }
        }
    }

    /** Flushes the writer queue fully before the muxer is stopped. */
    private void flushWriter() {
        Thread t = writerThread;
        if (t == null) return;
        WriteItem poison = new WriteItem();
        poison.type = WriteItem.POISON;
        poison.done = new CountDownLatch(1);
        try {
            // Poison goes last: everything enqueued before it is
            // written first. Drains have already finished, so no new
            // samples can arrive behind it.
            if (writeQueue.offer(poison, 5, TimeUnit.SECONDS)) {
                poison.done.await(5, TimeUnit.SECONDS);
            }
            t.join(5000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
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
                        } else if (waitingForKeyFrame && !keyFrame) {
                            // Discard until the requested sync frame so
                            // resumed video never references paused frames.
                        } else {
                            if (waitingForKeyFrame) {
                                waitingForKeyFrame = false;
                                // Rebase: first resumed frame lands one
                                // frame interval after the last written.
                                long interval = fps > 0 ? 1_000_000L / fps : 16_667;
                                videoPtsOffsetUs = info.presentationTimeUs
                                        - (lastVideoOutPtsUs + interval);
                            }
                            if (videoPtsOffsetUs == Long.MIN_VALUE) {
                                videoPtsOffsetUs = info.presentationTimeUs;
                            }
                            long outPts = info.presentationTimeUs - videoPtsOffsetUs;
                            if (outPts <= lastVideoOutPtsUs) {
                                outPts = lastVideoOutPtsUs + 1;
                            }
                            if (prevOutPtsUs >= 0 && frameCount > 1) {
                                long gap = outPts - prevOutPtsUs;
                                long target = fps > 0 ? 1_000_000L / fps : 16_667;
                                // Static screen: Android sends no new
                                // frames, so a long gap is not lag.
                                // Only moving-content gaps count.
                                if (gap <= Math.max(target * 4, 100_000L)) {
                                    intervalCount++;
                                    if (gap <= target * 3 / 2) stableIntervalCount++;
                                    if (gap > worstGapUs) worstGapUs = gap;
                                }
                            }
                            prevOutPtsUs = outPts;
                            lastVideoOutPtsUs = outPts;
                            writeSample(false, buffer, info, outPts);
                            frameCount++;
                            if ((frameCount & 3) == 0) noteOutputFrameForLiveFps();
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

    private void onThermalStatus(int status) {
        if (!recording || stopping.get() || encoder == null) return;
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
        paused = true;
        updateNotification();
    }

    private synchronized void resumeRecording() {
        if (!recording || !paused || stopping.get()) return;
        // Ask for a sync frame; video drain discards until it arrives.
        waitingForKeyFrame = true;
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
        flushWriter(); // every queued sample written before muxer stop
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

        boolean published = false;
        long sizeBytes = (tempFile != null && tempFile.exists()) ? tempFile.length() : 0;
        if (wasMuxerStarted && written > 0 && sizeBytes > 0) {
            published = publishToMovies();
        }

        String result;
        if (published) {
            result = "Saved: Movies/ScreenRecorder/" + displayName
                    + "\nCodec: " + codecEffectiveLabel
                    + "  Size: " + width + "x" + height
                    + "\nFPS selected/effective: " + wantedFps + "/" + fps
                    + "  Game Mode: " + (gameMode ? "ON" : "off")
                    + "\n" + config
                    + "\nFrames: " + frameCount
                    + "  Duration: " + String.format(Locale.US, "%.1f", durationSec) + " s"
                    + "\nReal FPS: " + String.format(Locale.US, "%.1f", realFps)
                    + "  Stable: " + (intervalCount > 0
                            ? String.format(Locale.US, "%.0f%%",
                                    stableIntervalCount * 100.0 / intervalCount)
                            : "n/a")
                    + "  Worst gap: " + String.format(Locale.US, "%.0f ms",
                            worstGapUs / 1000.0)
                    + "\nSize: " + String.format(Locale.US, "%.1f", sizeBytes / 1_000_000.0) + " MB"
                    + (durationSec > 0
                            ? " (" + String.format(Locale.US, "%.1f",
                                    sizeBytes / 1_000_000.0 / durationSec * 60)
                                    + " MB/min)"
                            : "");
            if (!codecNote.isEmpty()) result += "\nNote: " + codecNote;
            if (width != requestedWidth || height != requestedHeight) {
                result += "\nNote: recorded at actual size " + width + "x" + height
                        + " (best for this phone), bitrate matched to that size.";
            }
            if (wantedFps > fps) {
                result += "\nNote: " + wantedFps + " FPS selected, recorded at "
                        + fps + " FPS (your phone's real limit at this size).";
            }
            result += "\nEncoder: " + encoderNameEffective;
            if (!deviceMaxNote.isEmpty()) {
                result += "\n" + deviceMaxNote;
            }
            if (rotatedMidRecord) {
                result += "\nNote: phone rotated during recording; "
                        + "capture size stayed " + width + "x" + height
                        + " as started. Start in landscape for landscape games.";
            }
            if (!guardNote.isEmpty()) result += "\nNote: " + guardNote;
            result += "\nDropped samples: " + samplesDropped;
            if (!thermalNote.isEmpty()) result += "\nNote: " + thermalNote;
            if (!audioWarning.isEmpty()) result += "\nNote: " + audioWarning;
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
        flushWriter();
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
                                : "  \u2022  Live FPS " + String.format(Locale.US, "%.0f",
                                        liveFps())))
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
