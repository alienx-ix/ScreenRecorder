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
import android.content.pm.ServiceInfo;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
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
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Hardware-direct screen recording:
 * MediaProjection -> VirtualDisplay -> MediaCodec input Surface -> MediaMuxer.
 * Frames never touch the CPU, no software encode, no frame copying.
 * No repeat-previous-frame: the encoded FPS is the real FPS.
 */
public class RecorderService extends Service {
    public static final String ACTION_START = "action.START";
    public static final String ACTION_STOP = "action.STOP";
    public static final String EXTRA_RESULT_CODE = "resultCode";
    public static final String EXTRA_RESULT_DATA = "resultData";
    public static final String EXTRA_WIDTH = "width";
    public static final String EXTRA_HEIGHT = "height";
    public static final String EXTRA_FPS = "fps";
    public static final String EXTRA_BITRATE = "bitrate";
    public static final String EXTRA_DENSITY_DPI = "densityDpi";

    private static final String CHANNEL_ID = "screen_recorder_prototype";
    private static final int NOTIFICATION_ID = 4711;

    // State read by MainActivity (same process).
    private static volatile boolean recording = false;
    private static volatile long startedElapsed = 0;
    private static volatile String config = "";
    private static volatile String lastResult = "";
    private static volatile String lastError = "";

    public static boolean isRecording() { return recording; }
    public static long recordingStartedElapsed() { return startedElapsed; }
    public static String currentConfig() { return config; }
    public static String lastResult() { return lastResult; }
    public static String lastError() { return lastError; }

    private MediaProjection projection;
    private VirtualDisplay virtualDisplay;
    private MediaCodec encoder;
    private MediaMuxer muxer;
    private Surface inputSurface;
    private HandlerThread encoderThread;
    private Thread drainThread;
    private File tempFile;
    private String displayName;
    private int width, height, fps;

    private volatile String stage = "init";
    private final AtomicBoolean stopping = new AtomicBoolean(false);
    private volatile boolean drainDone = false;
    private volatile long stopSignalElapsed = 0;

    // Real-FPS measurement from encoded frame timestamps.
    private long frameCount = 0;
    private long firstPtsUs = -1;
    private long lastPtsUs = -1;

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

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_NOT_STICKY;
        String action = intent.getAction();
        if (ACTION_STOP.equals(action)) {
            if (recording) stopRecording();
            else stopSelf();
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

    private void startRecording(Intent intent) throws IOException {
        lastError = "";
        stopping.set(false);
        frameCount = 0;
        firstPtsUs = -1;
        lastPtsUs = -1;
        drainDone = false;

        width = intent.getIntExtra(EXTRA_WIDTH, 720);
        height = intent.getIntExtra(EXTRA_HEIGHT, 1280);
        fps = intent.getIntExtra(EXTRA_FPS, 60);
        int bitrate = intent.getIntExtra(EXTRA_BITRATE, 8_000_000);
        int densityDpi = intent.getIntExtra(EXTRA_DENSITY_DPI, 320);
        int resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, 0);
        Intent resultData = intent.getParcelableExtra(EXTRA_RESULT_DATA);

        stage = "foreground service";
        // 1) Foreground FIRST, with the mediaProjection type. Android 14+
        //    refuses getMediaProjection/createVirtualDisplay otherwise.
        createChannel();
        Notification notification = buildNotification();
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIFICATION_ID, notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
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

        // 3) Hardware encoder with a Surface input, with fallback
        //    chain if the encoder rejects the requested size/keys.
        stage = "encoder configure";
        createEncoderWithFallback(bitrate);

        stage = "create muxer";
        // 4) Muxer to a temp file in app storage; published to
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

        stage = "create virtual display";
        // 5) VirtualDisplay renders the screen straight into the
        //    encoder Surface. Zero CPU frame copies.
        virtualDisplay = projection.createVirtualDisplay(
                "ScreenRecorderPrototype", width, height, densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                inputSurface, null, handler);
        if (virtualDisplay == null) throw new IOException("VirtualDisplay is null");

        stage = "start drain thread";
        config = width + "x" + height + " @ " + fps + " FPS";
        // Refresh the notification if fallback changed the size.
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(Context.NOTIFICATION_SERVICE);
            nm.notify(NOTIFICATION_ID, buildNotification());
        } catch (Exception ignored) { }
        startedElapsed = SystemClock.elapsedRealtime();
        recording = true;

        // 6) Drain encoded data into the muxer on its own thread.
        drainThread = new Thread(this::drainLoop, "recorder-drain");
        drainThread.start();
    }

    /**
     * Try, in order: requested size with all keys, requested size
     * with minimal keys, then an aspect-preserving size inside the
     * encoder's reported supported ranges. Each attempt uses a fresh
     * encoder; failures are collected so the final error names every
     * attempt instead of being empty.
     */
    private void createEncoderWithFallback(int bitrate) throws IOException {
        int reqW = width, reqH = height;
        StringBuilder errors = new StringBuilder();

        // Attempt 1: requested size, all keys.
        try {
            tryConfigure(reqW, reqH, bitrate, true);
            return;
        } catch (Exception e) {
            errors.append(" [requested ").append(reqW).append("x").append(reqH)
                  .append(": ").append(describe(e)).append("]");
            releaseEncoderQuietly();
        }
        // Attempt 2: requested size, minimal keys only.
        try {
            tryConfigure(reqW, reqH, bitrate, false);
            return;
        } catch (Exception e) {
            errors.append(" [minimal keys: ").append(describe(e)).append("]");
            releaseEncoderQuietly();
        }
        // Attempt 3: fit inside encoder supported ranges, same aspect.
        int[] fit = fitInsideEncoderRanges(reqW, reqH);
        if (fit != null && (fit[0] != reqW || fit[1] != reqH)) {
            try {
                tryConfigure(fit[0], fit[1], bitrate, false);
                width = fit[0];
                height = fit[1];
                return;
            } catch (Exception e) {
                errors.append(" [fallback ").append(fit[0]).append("x")
                      .append(fit[1]).append(": ").append(describe(e)).append("]");
                releaseEncoderQuietly();
            }
        }
        throw new IOException("Encoder rejected every size." + errors);
    }

    private void tryConfigure(int w, int h, int bitrate, boolean allKeys)
            throws IOException {
        MediaFormat format = MediaFormat.createVideoFormat(
                MediaFormat.MIMETYPE_VIDEO_AVC, w, h);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        if (allKeys) {
            format.setInteger(MediaFormat.KEY_PRIORITY, 0);
            if (Build.VERSION.SDK_INT >= 23) {
                format.setInteger(MediaFormat.KEY_OPERATING_RATE, fps);
            }
        }
        // Deliberately NO KEY_REPEAT_PREVIOUS_FRAME_AFTER: duplicate
        // frames would fake the FPS. Real frames only.
        encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        inputSurface = encoder.createInputSurface();
        encoder.start();
    }

    private void releaseEncoderQuietly() {
        try { if (inputSurface != null) inputSurface.release(); }
        catch (Exception ignored) { }
        inputSurface = null;
        try { if (encoder != null) encoder.release(); }
        catch (Exception ignored) { }
        encoder = null;
    }

    private int[] fitInsideEncoderRanges(int w, int h) {
        try {
            MediaCodec probe = MediaCodec.createEncoderByType(
                    MediaFormat.MIMETYPE_VIDEO_AVC);
            try {
                MediaCodecInfo.VideoCapabilities caps = probe.getCodecInfo()
                        .getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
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

    private void drainLoop() {
        MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        int trackIndex = -1;
        boolean muxerStarted = false;
        try {
            while (!drainDone) {
                // Safety net: if END_OF_STREAM never arrives within
                // 3 s of the stop signal, finish with what we have
                // instead of hanging forever.
                if (stopping.get() && stopSignalElapsed > 0
                        && SystemClock.elapsedRealtime() - stopSignalElapsed > 3000) {
                    break;
                }
                int index = encoder.dequeueOutputBuffer(info, 10_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (muxerStarted) throw new IOException("Format changed twice");
                    trackIndex = muxer.addTrack(encoder.getOutputFormat());
                    muxer.start();
                    muxerStarted = true;
                } else if (index >= 0) {
                    ByteBuffer buffer = encoder.getOutputBuffer(index);
                    boolean configBuffer =
                            (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (buffer != null && info.size > 0 && muxerStarted && !configBuffer) {
                        buffer.position(info.offset);
                        buffer.limit(info.offset + info.size);
                        muxer.writeSampleData(trackIndex, buffer, info);
                        frameCount++;
                        if (firstPtsUs < 0) firstPtsUs = info.presentationTimeUs;
                        lastPtsUs = info.presentationTimeUs;
                    }
                    encoder.releaseOutputBuffer(index, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        break;
                    }
                }
                // index == INFO_TRY_AGAIN_LATER: loop again.
            }
        } catch (Exception e) {
            if (recording && !stopping.get()) {
                lastError = "Recording stopped by an encoder error: " + describe(e);
            }
        } finally {
            finishAndPublish(muxerStarted);
        }
    }

    private synchronized void stopRecording() {
        if (!recording || !stopping.compareAndSet(false, true)) return;
        stopSignalElapsed = SystemClock.elapsedRealtime();
        // Stop new frames first, then tell the encoder to flush.
        try { if (virtualDisplay != null) virtualDisplay.release(); }
        catch (Exception ignored) { }
        virtualDisplay = null;
        try { if (encoder != null) encoder.signalEndOfInputStream(); }
        catch (Exception ignored) { }
        // drainLoop sees END_OF_STREAM (or its 3 s safety net) and
        // calls finishAndPublish().
    }

    private void finishAndPublish(boolean muxerStarted) {
        String result;
        try {
            if (muxer != null) {
                if (muxerStarted) {
                    try { muxer.stop(); } catch (Exception ignored) { }
                }
                muxer.release();
            }
        } catch (Exception ignored) { }
        muxer = null;

        try { if (encoder != null) { encoder.stop(); encoder.release(); } }
        catch (Exception ignored) { }
        encoder = null;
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

        double durationSec = (firstPtsUs >= 0 && lastPtsUs > firstPtsUs)
                ? (lastPtsUs - firstPtsUs) / 1_000_000.0 : 0;
        double realFps = (durationSec > 0 && frameCount > 1)
                ? (frameCount - 1) / durationSec : 0;

        boolean published = false;
        long sizeBytes = (tempFile != null && tempFile.exists()) ? tempFile.length() : 0;
        if (muxerStarted && sizeBytes > 0) {
            published = publishToMovies();
        }

        if (published) {
            result = "Saved: Movies/ScreenRecorder/" + displayName
                    + "\n" + config
                    + "\nFrames: " + frameCount
                    + "  Duration: " + String.format(Locale.US, "%.1f", durationSec) + " s"
                    + "\nReal FPS: " + String.format(Locale.US, "%.1f", realFps)
                    + "\nSize: " + String.format(Locale.US, "%.1f", sizeBytes / 1_000_000.0) + " MB";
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
        // Best-effort cleanup so a failed start never leaves a zombie.
        try { if (virtualDisplay != null) virtualDisplay.release(); } catch (Exception ignored) { }
        try { if (encoder != null) { encoder.stop(); encoder.release(); } } catch (Exception ignored) { }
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

    private void createChannel() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
                getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return;
        // DEFAULT importance so the icon + Stop action are visible
        // (LOW hid it in the old Femilaa attempt); sound off.
        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID, "Screen recording", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setSound(null, null);
        channel.enableVibration(false);
        nm.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent openPi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Intent stop = new Intent(this, RecorderService.class);
        stop.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);
        return b.setContentTitle("Recording screen")
                .setContentText(width + "x" + height + " @ " + fps + " FPS")
                .setSmallIcon(android.R.drawable.ic_menu_camera)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setUsesChronometer(true)
                .setWhen(System.currentTimeMillis())
                .setContentIntent(openPi)
                .addAction(android.R.drawable.ic_media_pause, "Stop", stopPi)
                .build();
    }

    @Override public void onDestroy() {
        if (recording && !stopping.get()) stopRecording();
        super.onDestroy();
    }
}
