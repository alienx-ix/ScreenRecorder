package com.hakunaalabs.screenrecorder.prototype;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.display.DisplayManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.projection.MediaProjectionManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Range;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_CAPTURE = 1001;
    private static final int REQ_NOTIFICATION = 1002;

    // Resolution modes: short-side target. 0 = native.
    private static final int[] RES_SHORT_SIDE = {0, 1080, 720};
    private static final String[] RES_LABELS = {"Native", "1080p", "720p"};
    private static final int[] FPS_OPTIONS = {30, 60, 90, 120};

    private int resIndex = 2; // 720p first: best chance of a smooth first test
    private int fpsIndex = 1; // 60

    private Button[] resButtons;
    private Button[] fpsButtons;
    private Button startButton;
    private Button stopButton;
    private TextView infoText;
    private TextView statusText;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refreshState();
            uiHandler.postDelayed(this, 500);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(
                    new String[]{android.Manifest.permission.POST_NOTIFICATIONS},
                    REQ_NOTIFICATION);
        }
        updateSelectionUi();
    }

    @Override protected void onResume() {
        super.onResume();
        uiHandler.removeCallbacks(ticker);
        uiHandler.post(ticker);
    }

    @Override protected void onPause() {
        uiHandler.removeCallbacks(ticker);
        super.onPause();
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private TextView label(String text, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(Color.rgb(20, 24, 32));
        if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
        return t;
    }

    private Button choiceButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        b.setLayoutParams(lp);
        return b;
    }

    private void buildUi() {
        ScrollView scroll = new ScrollView(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(24), dp(20), dp(24));
        scroll.addView(root);

        TextView title = label("Screen Recorder", 28, true);
        root.addView(title);
        TextView sub = label("Prototype v0.1.1 — video only, hardware-direct record. "
                + "No fake FPS: the result shows the real recorded FPS.", 14, false);
        sub.setPadding(0, dp(4), 0, dp(16));
        root.addView(sub);

        root.addView(label("Resolution", 16, true));
        LinearLayout resRow = new LinearLayout(this);
        resRow.setOrientation(LinearLayout.HORIZONTAL);
        resButtons = new Button[RES_LABELS.length];
        for (int i = 0; i < RES_LABELS.length; i++) {
            final int idx = i;
            resButtons[i] = choiceButton(RES_LABELS[i]);
            resButtons[i].setOnClickListener(v -> {
                resIndex = idx;
                updateSelectionUi();
            });
            resRow.addView(resButtons[i]);
        }
        root.addView(resRow);

        TextView fpsLabel = label("Frame rate (FPS)", 16, true);
        fpsLabel.setPadding(0, dp(12), 0, 0);
        root.addView(fpsLabel);
        LinearLayout fpsRow = new LinearLayout(this);
        fpsRow.setOrientation(LinearLayout.HORIZONTAL);
        fpsButtons = new Button[FPS_OPTIONS.length];
        for (int i = 0; i < FPS_OPTIONS.length; i++) {
            final int idx = i;
            fpsButtons[i] = choiceButton(String.valueOf(FPS_OPTIONS[i]));
            fpsButtons[i].setOnClickListener(v -> {
                fpsIndex = idx;
                updateSelectionUi();
            });
            fpsRow.addView(fpsButtons[i]);
        }
        root.addView(fpsRow);

        infoText = label("", 14, false);
        infoText.setPadding(dp(4), dp(14), dp(4), dp(14));
        root.addView(infoText);

        startButton = new Button(this);
        startButton.setText("Start Recording");
        startButton.setAllCaps(false);
        startButton.setTextSize(18);
        startButton.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(60)));
        startButton.setOnClickListener(v -> startCaptureRequest());
        root.addView(startButton);

        stopButton = new Button(this);
        stopButton.setText("Stop Recording");
        stopButton.setAllCaps(false);
        stopButton.setTextSize(18);
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(60));
        stopLp.setMargins(0, dp(10), 0, 0);
        stopButton.setLayoutParams(stopLp);
        stopButton.setOnClickListener(v -> {
            Intent i = new Intent(this, RecorderService.class);
            i.setAction(RecorderService.ACTION_STOP);
            startService(i);
        });
        root.addView(stopButton);

        statusText = label("", 15, false);
        statusText.setPadding(dp(4), dp(18), dp(4), dp(8));
        root.addView(statusText);

        TextView note = label("Test tip: record scrolling, a video, or a game. "
                + "On a fully static screen Android sends very few new frames, "
                + "so the real FPS number will look low — that is normal, not lag. "
                + "Saved videos go to Movies/ScreenRecorder.", 13, false);
        note.setTextColor(Color.rgb(90, 98, 110));
        root.addView(note);

        setContentView(scroll);
    }

    /** Real display size in the current orientation. */
    private int[] displaySize() {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        Display display = wm.getDefaultDisplay();
        DisplayMetrics m = new DisplayMetrics();
        display.getRealMetrics(m);
        return new int[]{m.widthPixels, m.heightPixels, m.densityDpi};
    }

    private float displayRefreshRate() {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        return wm.getDefaultDisplay().getRefreshRate();
    }

    static class Plan {
        int width, height, fps, bitrate;
        String encoderName = "unknown";
        double encoderMaxFps = -1;
        boolean sizeSupported = true;
        String warning = "";
        String supportedRanges = "";
    }

    /** Compute the exact recording plan for the current selection. */
    private Plan computePlan() {
        Plan p = new Plan();
        int[] disp = displaySize();
        int dw = disp[0], dh = disp[1];
        int shortSide = Math.min(dw, dh);
        int targetShort = RES_SHORT_SIDE[resIndex];
        double scale = 1.0;
        if (targetShort > 0 && targetShort < shortSide) {
            scale = (double) targetShort / shortSide;
        }
        int w = (int) Math.round(dw * scale);
        int h = (int) Math.round(dh * scale);

        // Ask the real hardware AVC encoder what it supports.
        MediaCodecInfo.VideoCapabilities caps = null;
        MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
        for (MediaCodecInfo info : list.getCodecInfos()) {
            if (!info.isEncoder()) continue;
            for (String type : info.getSupportedTypes()) {
                if (MediaFormat.MIMETYPE_VIDEO_AVC.equals(type)) {
                    // Prefer a hardware encoder (name not starting with OMX.google / c2.android).
                    String name = info.getName();
                    boolean software = name.startsWith("OMX.google")
                            || name.startsWith("c2.android");
                    if (caps == null || !software) {
                        try {
                            caps = info.getCapabilitiesForType(type).getVideoCapabilities();
                            p.encoderName = name;
                        } catch (Exception ignored) { }
                    }
                    if (!software) break;
                }
            }
            if (caps != null && !p.encoderName.startsWith("OMX.google")
                    && !p.encoderName.startsWith("c2.android")) break;
        }

        int alignW = 2, alignH = 2;
        if (caps != null) {
            alignW = Math.max(2, caps.getWidthAlignment());
            alignH = Math.max(2, caps.getHeightAlignment());
        }
        w = Math.max(alignW, (w / alignW) * alignW);
        h = Math.max(alignH, (h / alignH) * alignH);
        p.width = w;
        p.height = h;

        int wantedFps = FPS_OPTIONS[fpsIndex];
        p.fps = wantedFps;
        if (caps != null) {
            try {
                p.sizeSupported = caps.isSizeSupported(w, h);
                Range<Integer> sw = caps.getSupportedWidths();
                Range<Integer> sh = caps.getSupportedHeights();
                if (sw != null && sh != null) {
                    p.supportedRanges = "Encoder supports width "
                            + sw.getLower() + "-" + sw.getUpper()
                            + ", height " + sh.getLower() + "-" + sh.getUpper();
                }
                Range<Double> rates = null;
                try {
                    rates = caps.getSupportedFrameRatesFor(w, h);
                } catch (Exception ignored) {
                    // Portrait size outside the reported ranges: the
                    // same pixel count in landscape usually is inside.
                    try { rates = caps.getSupportedFrameRatesFor(h, w); }
                    catch (Exception ignored2) { }
                }
                if (rates != null) {
                    p.encoderMaxFps = rates.getUpper();
                    int maxFps = (int) Math.floor(rates.getUpper());
                    if (wantedFps > maxFps && maxFps > 0) {
                        p.fps = maxFps;
                        p.warning = "Encoder max at this size is " + maxFps
                                + " FPS, so recording will use " + maxFps + " FPS (real, not fake).";
                    }
                }
            } catch (Exception e) {
                p.sizeSupported = false;
            }
        }

        // Bitrate: ~0.08 bits per pixel per frame suits screen content.
        long br = (long) ((double) w * h * p.fps * 0.08);
        br = Math.max(2_000_000L, Math.min(50_000_000L, br));
        if (caps != null) {
            Range<Integer> brRange = caps.getBitrateRange();
            if (brRange != null) br = brRange.clamp((int) br);
        }
        p.bitrate = (int) br;
        return p;
    }

    private void styleChoice(Button b, boolean selected) {
        b.setBackgroundColor(selected ? Color.rgb(21, 101, 192) : Color.rgb(225, 230, 238));
        b.setTextColor(selected ? Color.WHITE : Color.rgb(20, 24, 32));
    }

    private void updateSelectionUi() {
        for (int i = 0; i < resButtons.length; i++) styleChoice(resButtons[i], i == resIndex);
        for (int i = 0; i < fpsButtons.length; i++) styleChoice(fpsButtons[i], i == fpsIndex);
        Plan p = computePlan();
        int[] disp = displaySize();
        StringBuilder sb = new StringBuilder();
        sb.append("Display: ").append(disp[0]).append("x").append(disp[1])
          .append(" @ ").append(String.format(Locale.US, "%.0f", displayRefreshRate()))
          .append(" Hz\n");
        sb.append("Record: ").append(p.width).append("x").append(p.height)
          .append(" @ ").append(p.fps).append(" FPS, ")
          .append(String.format(Locale.US, "%.1f", p.bitrate / 1_000_000.0))
          .append(" Mbps\n");
        sb.append("Encoder: ").append(p.encoderName);
        if (p.encoderMaxFps > 0) {
            sb.append(" (max ").append(String.format(Locale.US, "%.0f", p.encoderMaxFps))
              .append(" FPS at this size)");
        }
        if (!p.supportedRanges.isEmpty()) {
            sb.append("\n").append(p.supportedRanges);
        }
        if (!p.sizeSupported) {
            sb.append("\nNote: this portrait size is outside the encoder list; "
                    + "Start will auto-fallback to a supported size if needed.");
        }
        if (!p.warning.isEmpty()) sb.append("\n").append(p.warning);
        infoText.setText(sb.toString());
        refreshState();
    }

    private void refreshState() {
        boolean recording = RecorderService.isRecording();
        startButton.setEnabled(!recording);
        stopButton.setEnabled(recording);
        for (Button b : resButtons) b.setEnabled(!recording);
        for (Button b : fpsButtons) b.setEnabled(!recording);
        if (recording) {
            long elapsed = (SystemClock.elapsedRealtime()
                    - RecorderService.recordingStartedElapsed()) / 1000;
            statusText.setText("Recording… "
                    + String.format(Locale.US, "%02d:%02d", elapsed / 60, elapsed % 60)
                    + "\n" + RecorderService.currentConfig());
        } else if (!RecorderService.lastError().isEmpty()) {
            statusText.setText("Error: " + RecorderService.lastError());
        } else if (!RecorderService.lastResult().isEmpty()) {
            statusText.setText(RecorderService.lastResult());
        } else {
            statusText.setText("Ready. Choose resolution + FPS, then Start.");
        }
    }

    private void startCaptureRequest() {
        if (RecorderService.isRecording()) return;
        MediaProjectionManager mpm = (MediaProjectionManager)
                getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        // Android 14+: createScreenCaptureIntent() lets the user pick
        // full screen or a single app. Both work with this pipeline.
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen capture permission denied", Toast.LENGTH_SHORT).show();
            return;
        }
        Plan p = computePlan();
        int[] disp = displaySize();
        Intent svc = new Intent(this, RecorderService.class);
        svc.setAction(RecorderService.ACTION_START);
        svc.putExtra(RecorderService.EXTRA_RESULT_CODE, resultCode);
        svc.putExtra(RecorderService.EXTRA_RESULT_DATA, data);
        svc.putExtra(RecorderService.EXTRA_WIDTH, p.width);
        svc.putExtra(RecorderService.EXTRA_HEIGHT, p.height);
        svc.putExtra(RecorderService.EXTRA_FPS, p.fps);
        svc.putExtra(RecorderService.EXTRA_BITRATE, p.bitrate);
        svc.putExtra(RecorderService.EXTRA_DENSITY_DPI, disp[2]);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);
        // Minimise so the recording captures the user's real screen,
        // not this app. Stop from the notification or by reopening.
        moveTaskToBack(true);
    }
}
