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
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.Surface;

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

/**
 * Hardware-direct screen recording, Phase 1 (v0.2.1):
 * MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer,
 * with optional AAC audio (internal playback capture, microphone, or both
 * mixed) muxed into the same MP4.
 *
 * Frames never touch the CPU, no software encode, no frame copying.
 * No repeat-previous-frame: the encoded FPS is the real FPS.
 *
 * Pause: encoded video/audio samples are discarded while paused and
 * timestamps are rebased on resume (video resumes on a requested sync
 * frame), so the output has no gap and stays monotonic.
 *
 * Muxer gating: MediaMuxer is started only after every enabled track's
 * output format is known; samples arriving earlier are buffered.
 */
public class RecorderService extends Service {
    public static final String ACTION_START = "action.START";
    public static final String ACTION_STOP = "action.STOP";
    public static final String ACTION_PAUSE = "action.PAUSE";
    public static final String ACTION_RESUME = "action.RESUME";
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

    public static final int CODEC_H264 = 0;
    public static final int CODEC_HEVC = 1;

    public static final int AUDIO_INTERNAL = 0;
    public static final int AUDIO_MIC = 1;
    public static final int AUDIO_BOTH = 2;
    public static final int AUDIO_NONE = 3;

    private static final String CHANNEL_ID = "screen_recorder";
    private static final int NOTIFICATION_ID = 4711;
    private static final int AUDIO_SAMPLE_RATE = 44100;
    private static final int AUDIO_CHANNELS = 2;
    private static final int AUDIO_BITRATE = 128_000;
    private static final int AUDIO_CHUNK_FRAMES = 512;
    private static final int MAX_QUEUED_SAMPLES = 1000;

    // State read by MainActivity (same process).
    private static volatile boolean recording = false;
    private static volatile boolean paused = false;
    private static volatile long accumulatedActiveMs = 0;
    private static volatile long activeSinceElapsed = 0;
    private static volatile String config = "";
    private static volatile String lastResult = "";
    private static volatile String lastError = "";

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

    private volatile String stage = "init";
    private final AtomicBoolean stopping = new AtomicBoolean(false);
    private final AtomicBoolean finished = new AtomicBoolean(false);
    private volatile long stopSignalElapsed = 0;
    private final AtomicInteger drainsRemaining = new AtomicInteger(0);

    // Muxer gating state, all guarded by muxerLock.
    private final Object muxerLock = new Object();
    private MediaFormat videoTrackFormat;
    private MediaFormat audioTrackFormat;
    private int videoTrackIndex = -1;
    private int audioTrackIndex = -1;
    private boolean muxerStarted = false;
    private long samplesWritten = 0;
    private final ArrayDeque<QueuedSample> queuedSamples = new ArrayDeque<>();

    private static class QueuedSample {
        final boolean audio;
        final byte[] data;
        final MediaCodec.BufferInfo info;
        QueuedSample(boolean audio, byte[] data, MediaCodec.BufferInfo info) {
            this.audio = audio;
            this.data = data;
            this.info = info;
        }
    }

    // Video PTS transform: output = raw - videoPtsOffsetUs.
    private long videoPtsOffsetUs = Long.MIN_VALUE;
    private long lastVideoOutPtsUs = -1;
    private volatile boolean waitingForKeyFrame = false;
    private long frameCount = 0;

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
        if (ACTION_STOP.equals(action)) {
            if (recording) stopRecording();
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
            if (recording) return START_NOT_STICKY; // double-tap guard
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
        actualBitrate = 0;
        synchronized (muxerLock) {
            videoTrackFormat = null;
            audioTrackFormat = null;
            videoTrackIndex = -1;
            audioTrackIndex = -1;
            muxerStarted = false;
            samplesWritten = 0;
            queuedSamples.clear();
        }

        width = intent.getIntExtra(EXTRA_WIDTH, 720);
        height = intent.getIntExtra(EXTRA_HEIGHT, 1280);
        requestedWidth = width;
        requestedHeight = height;
        fps = intent.getIntExtra(EXTRA_FPS, 60);
        wantedFps = intent.getIntExtra(EXTRA_WANTED_FPS, fps);
        codecRequested = intent.getIntExtra(EXTRA_CODEC, CODEC_H264);
        bitrateFactor = intent.getDoubleExtra(EXTRA_BITRATE_FACTOR, 1.0);
        if (bitrateFactor <= 0) bitrateFactor = 1.0;
        int densityDpi = intent.getIntExtra(EXTRA_DENSITY_DPI, 320);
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

        config = codecEffectiveLabel + " " + width + "x" + height
                + " @ " + fps + " FPS, ~"
                + String.format(Locale.US, "%.1f", actualBitrate / 1_000_000.0)
                + " Mbps VBR, " + audioModeLabel(audioModeEffective);
        accumulatedActiveMs = 0;
        activeSinceElapsed = SystemClock.elapsedRealtime();
        recording = true;

        // 6) Drain threads. Audio starts before the VirtualDisplay so
        //    audio PTS 0 roughly matches the first video frame.
        stage = "start drain threads";
        drainsRemaining.set(audioEnabled ? 2 : 1);
        videoDrainThread = new Thread(this::videoDrainLoop, "recorder-video-drain");
        videoDrainThread.start();
        if (audioEnabled) {
            audioInputThread = new Thread(this::audioInputLoop, "recorder-audio-in");
            audioInputThread.start();
            audioDrainThread = new Thread(this::audioDrainLoop, "recorder-audio-drain");
            audioDrainThread.start();
        }

        stage = "create virtual display";
        // 7) VirtualDisplay renders the screen straight into the
        //    encoder Surface. Zero CPU frame copies.
        virtualDisplay = projection.createVirtualDisplay(
                "ScreenRecorder", width, height, densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                inputSurface, null, handler);
        if (virtualDisplay == null) throw new IOException("VirtualDisplay is null");

        // Refresh the notification with the final config (fallback size).
        updateNotification();
    }

    /**
     * Bitrate from the ACTUAL size being configured, never the
     * requested size. v0.2.0 kept the requested-size bitrate after a
     * fallback shrink and produced 132 MB for 52 s; that cannot recur.
     * VBR caps: Auto clamps to 1-8 Mbps, Low 0.6x, High 1.6x.
     */
    private int computeBitrate(String mime, int w, int h) {
        double bpp = MediaFormat.MIMETYPE_VIDEO_HEVC.equals(mime) ? 0.03 : 0.045;
        long br = (long) ((double) w * h * fps * bpp * bitrateFactor);
        long cap = (long) (8_000_000L * bitrateFactor);
        br = Math.max(1_000_000L, Math.min(cap, br));
        return (int) br;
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
        if (codecRequested == CODEC_HEVC) {
            if (tryCodecChain(MediaFormat.MIMETYPE_VIDEO_HEVC, errors)) {
                codecEffectiveLabel = "HEVC";
                return;
            }
            codecNote = "HEVC encoder unavailable on this phone; "
                    + "recorded with H.264 (global support) instead.";
        }
        if (tryCodecChain(MediaFormat.MIMETYPE_VIDEO_AVC, errors)) {
            codecEffectiveLabel = "H.264";
            return;
        }
        throw new IOException("Encoder rejected every size/codec." + errors);
    }

    private boolean tryCodecChain(String mime, StringBuilder errors) {
        int reqW = requestedWidth, reqH = requestedHeight;
        width = reqW;
        height = reqH;
        try {
            tryConfigure(mime, reqW, reqH, true);
            return true;
        } catch (Exception e) {
            errors.append(" [").append(mime).append(" requested ")
                  .append(reqW).append("x").append(reqH)
                  .append(": ").append(describe(e)).append("]");
            releaseEncoderQuietly();
        }
        try {
            tryConfigure(mime, reqW, reqH, false);
            return true;
        } catch (Exception e) {
            errors.append(" [").append(mime).append(" minimal keys: ")
                  .append(describe(e)).append("]");
            releaseEncoderQuietly();
        }
        int[] fit = fitInsideEncoderRanges(mime, reqW, reqH);
        if (fit != null && (fit[0] != reqW || fit[1] != reqH)) {
            try {
                tryConfigure(mime, fit[0], fit[1], false);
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

    private void tryConfigure(String mime, int w, int h, boolean allKeys)
            throws IOException {
        int bitrate = computeBitrate(mime, w, h);
        MediaFormat format = MediaFormat.createVideoFormat(mime, w, h);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 4);
        encoder = MediaCodec.createEncoderByType(mime);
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
        if (allKeys) {
            format.setInteger(MediaFormat.KEY_PRIORITY, 0);
            if (Build.VERSION.SDK_INT >= 23) {
                format.setInteger(MediaFormat.KEY_OPERATING_RATE, fps);
            }
            if (Build.VERSION.SDK_INT >= 29) {
                // Cap frames fed to the encoder at the selected FPS:
                // smoother timing, less encoder load.
                format.setInteger(MediaFormat.KEY_MAX_FPS_TO_ENCODER, fps);
            }
        }
        // Deliberately NO KEY_REPEAT_PREVIOUS_FRAME_AFTER: duplicate
        // frames would fake the FPS. Real frames only.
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
            MediaCodec probe = MediaCodec.createEncoderByType(mime);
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

        if (micRecord != null) micRecord.startRecording();
        if (internalRecord != null) internalRecord.startRecording();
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
                    intRead = internalRecord.read(intBuf, 0, chunkBytes);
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
                    int index = audioEncoder.dequeueInputBuffer(100_000);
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
            int mixed = sa + sb;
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
            index = audioEncoder.dequeueInputBuffer(50_000);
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

    private void audioDrainLoop() {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        try {
            while (!finished.get()) {
                if (stopping.get() && stopSignalElapsed > 0
                        && SystemClock.elapsedRealtime() - stopSignalElapsed > 3000) {
                    break;
                }
                int index = audioEncoder.dequeueOutputBuffer(info, 10_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    onTrackFormat(true, audioEncoder.getOutputFormat());
                } else if (index >= 0) {
                    ByteBuffer buffer = audioEncoder.getOutputBuffer(index);
                    boolean configBuffer =
                            (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (buffer != null && info.size > 0 && !configBuffer) {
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

    /** Registers a track format; starts the muxer when all tracks known. */
    private void onTrackFormat(boolean audio, MediaFormat format) {
        synchronized (muxerLock) {
            if (audio) {
                if (audioTrackFormat == null) audioTrackFormat = format;
            } else {
                if (videoTrackFormat == null) videoTrackFormat = format;
            }
            boolean audioNeeded = audioModeEffective != AUDIO_NONE;
            if (muxerStarted || muxer == null) return;
            if (videoTrackFormat == null) return;
            if (audioNeeded && audioTrackFormat == null) return;
            videoTrackIndex = muxer.addTrack(videoTrackFormat);
            if (audioNeeded) audioTrackIndex = muxer.addTrack(audioTrackFormat);
            muxer.start();
            muxerStarted = true;
            // Flush buffered samples in arrival order.
            QueuedSample s;
            while ((s = queuedSamples.poll()) != null) {
                writeSampleLocked(s.audio, s.data, s.info);
            }
        }
    }

    /**
     * Watchdog: if the audio track format never arrives (audio encoder
     * died silently), start the muxer video-only after 3 s instead of
     * buffering forever and losing the whole recording. Late audio
     * samples are then dropped by writeSampleLocked (no track).
     */
    private void maybeStartMuxerWithoutAudio() {
        synchronized (muxerLock) {
            if (muxerStarted || muxer == null || videoTrackFormat == null) return;
            if (audioModeEffective == AUDIO_NONE || audioTrackFormat != null) return;
            if (elapsedActiveMs() < 3000) return;
            audioWarning = "Audio off: audio track never started; video only.";
            audioModeEffective = AUDIO_NONE;
            videoTrackIndex = muxer.addTrack(videoTrackFormat);
            muxer.start();
            muxerStarted = true;
            QueuedSample s;
            while ((s = queuedSamples.poll()) != null) {
                writeSampleLocked(s.audio, s.data, s.info);
            }
        }
    }

    private void writeSample(boolean audio, ByteBuffer buffer,
                             MediaCodec.BufferInfo info, long outPtsUs) {
        byte[] data = new byte[info.size];
        buffer.position(info.offset);
        buffer.limit(info.offset + info.size);
        buffer.get(data);
        MediaCodec.BufferInfo copy = new MediaCodec.BufferInfo();
        copy.set(0, data.length, outPtsUs, info.flags);
        synchronized (muxerLock) {
            if (muxerStarted) {
                writeSampleLocked(audio, data, copy);
            } else if (queuedSamples.size() < MAX_QUEUED_SAMPLES) {
                queuedSamples.add(new QueuedSample(audio, data, copy));
            }
            // If the queue is full the muxer never started (a track
            // format never arrived); dropping beats crashing/hanging.
        }
    }

    private void writeSampleLocked(boolean audio, byte[] data,
                                   MediaCodec.BufferInfo info) {
        int track = audio ? audioTrackIndex : videoTrackIndex;
        if (track < 0 || muxer == null) return;
        try {
            muxer.writeSampleData(track, ByteBuffer.wrap(data), info);
            samplesWritten++;
        } catch (Exception e) {
            if (lastError.isEmpty() && !stopping.get()) {
                lastError = "Muxer write failed: " + describe(e);
            }
        }
    }

    // ------------------------------------------------------------ video drain

    private void videoDrainLoop() {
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
                int index = encoder.dequeueOutputBuffer(info, 10_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    onTrackFormat(false, encoder.getOutputFormat());
                } else if (index >= 0) {
                    ByteBuffer buffer = encoder.getOutputBuffer(index);
                    boolean configBuffer =
                            (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    boolean keyFrame =
                            (info.flags & MediaCodec.BUFFER_FLAG_KEY_FRAME) != 0;
                    if (buffer != null && info.size > 0 && !configBuffer) {
                        if (paused) {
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
                            lastVideoOutPtsUs = outPts;
                            writeSample(false, buffer, info, outPts);
                            frameCount++;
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
            waitingForKeyFrame = false;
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
        boolean wasMuxerStarted;
        long written;
        synchronized (muxerLock) {
            wasMuxerStarted = muxerStarted;
            written = samplesWritten;
        }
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
                    + "\n" + config
                    + "\nFrames: " + frameCount
                    + "  Duration: " + String.format(Locale.US, "%.1f", durationSec) + " s"
                    + "\nReal FPS: " + String.format(Locale.US, "%.1f", realFps)
                    + "\nSize: " + String.format(Locale.US, "%.1f", sizeBytes / 1_000_000.0) + " MB"
                    + (durationSec > 0
                            ? " (" + String.format(Locale.US, "%.1f",
                                    sizeBytes / 1_000_000.0 / durationSec * 60)
                                    + " MB/min)"
                            : "");
            if (!codecNote.isEmpty()) result += "\nNote: " + codecNote;
            if (width != requestedWidth || height != requestedHeight) {
                result += "\nNote: encoder does not support "
                        + requestedWidth + "x" + requestedHeight
                        + "; recorded at actual size " + width + "x" + height
                        + " with bitrate recalculated for that size.";
            }
            if (wantedFps > fps) {
                result += "\nNote: " + wantedFps + " FPS selected, recorded at "
                        + fps + " FPS (display/encoder real limit).";
            }
            if (!audioWarning.isEmpty()) result += "\nNote: " + audioWarning;
            lastError = "";
        } else if (lastError.isEmpty()) {
            result = "";
            lastError = "Recording produced no usable video. "
                    + "Try 720p / 60 FPS and record moving content.";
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
        lastError = message;
        lastResult = "";
        recording = false;
        paused = false;
        finished.set(true);
        // Best-effort cleanup so a failed start never leaves a zombie.
        try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Exception ignored) { }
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
                CHANNEL_ID, "Screen recording", NotificationManager.IMPORTANCE_DEFAULT);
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

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, RecorderService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent pauseResume = new Intent(this, RecorderService.class);
        pauseResume.setAction(paused ? ACTION_RESUME : ACTION_PAUSE);
        PendingIntent pauseResumePi = PendingIntent.getService(this, 2, pauseResume,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        long elapsedSec = elapsedActiveMs() / 1000;
        b.setContentTitle(paused ? "Recording paused" : "Recording screen")
                .setContentText((config.isEmpty()
                        ? width + "x" + height + " @ " + fps + " FPS" : config)
                        + (paused ? "  •  " + String.format(Locale.US, "%02d:%02d",
                                elapsedSec / 60, elapsedSec % 60) : ""))
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openPi)
                .addAction(paused ? android.R.drawable.ic_media_play
                                : android.R.drawable.ic_media_pause,
                        paused ? "Resume" : "Pause", pauseResumePi)
                .addAction(android.R.drawable.ic_media_pause, "Stop", stopPi);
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
