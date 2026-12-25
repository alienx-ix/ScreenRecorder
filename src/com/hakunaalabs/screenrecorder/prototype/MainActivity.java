package com.hakunaalabs.screenrecorder.prototype;

import android.app.Activity;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.DisplayMetrics;
import android.util.Range;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_CAPTURE = 1001;
    private static final int REQ_NOTIFICATION = 1002;
    private static final int REQ_MIC = 1003;
    private static final int REQ_DELETE = 1004;
    private static final String PREFS = "screen_recorder_settings";

    // Resolution modes: short-side target, largest -> smallest.
    // v0.2.10: shown dynamically per phone (only options the screen
    // can really give); no Native/540 labels, no unsupported labels.
    private static final int[] RES_SHORT_SIDE = {1440, 1080, 960, 720, 640, 480};
    private static final String[] RES_LABELS =
            {"2K", "1080", "960", "720", "640", "480"};
    private static final int AUTO_BEST_VERSION = 32; // v0.2.12 algorithm rework re-analyse
    // Codec mode: 0 = Auto (app picks best per size), 1 = H.264, 2 = HEVC.
    private static final int CODEC_AUTO = 0, CODEC_H264_MODE = 1, CODEC_HEVC_MODE = 2;
    private static final String[] AUDIO_LABELS =
            {"Internal", "Microphone", "Internal + Mic", "None"};
    private static final String[] BITRATE_LABELS = {"Auto", "Low", "High"};
    private static final double[] BITRATE_FACTORS = {1.0, 0.6, 1.6};
    // Codec: 0 = H.264 (global support, default), 1 = HEVC (small size).
    // v0.2.8: Direct recording only. No engine choice is shown or used.
    private static final String[] CODEC_LABELS =
            {"Auto\nBest for size", "H.264\nPlays everywhere", "HEVC\nSmaller file"};

    private int resIndex = 3;     // 720 (index into RES_SHORT_SIDE)
    private int fpsValue = 60;    // selected FPS value (dynamic options)
    private int audioIndex = 0;   // Internal
    private int bitrateIndex = 0; // Auto
    private int codecIndex = CODEC_AUTO; // Auto default
    private boolean gameMode = false;
    private int autoBestVersion = 0;

    private boolean night;
    private int colorBg, colorCard, colorText, colorSub, colorAccent,
            colorUnselected, colorRecord;

    private Button[] resButtons;
    private int[] resOptionIdx = new int[0]; // dynamic, per screen
    private int[] fpsOptions = new int[0];   // dynamic, per refresh
    private Button[] fpsButtons;
    private Button[] audioButtons;
    private Button[] bitrateButtons;
    private Button[] codecButtons;
    private Button gameModeButton;
    private Button detailsButton;
    private TextView heroSummary;
    private LinearLayout controlRow;
    private boolean detailsShown = false;
    private Button autoBestButton;
    private Button recordButton;
    private Button pauseButton;
    private Button stopButton;
    private TextView infoText;
    private TextView statusText;
    private LinearLayout recordingsContainer;
    private FrameLayout countdownOverlay;
    private TextView countdownText;
    private boolean prevRecording = false;
    private boolean countingDown = false;
    private int countdownGeneration = 0;

    // Pending start data held during the countdown.
    private int pendingResultCode;
    private Intent pendingResultData;

    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            refreshState();
            uiHandler.postDelayed(this, 1000); // v0.2.12 meter max 1/sec
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        loadSettings();
        setupColors();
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
        refreshRecordings();
    }

    @Override protected void onPause() {
        uiHandler.removeCallbacks(ticker);
        super.onPause();
    }

    private void loadSettings() {
        SharedPreferences p = getSharedPreferences(PREFS, MODE_PRIVATE);
        resIndex = clamp(p.getInt("resIndexV10", 3), RES_LABELS.length);
        fpsValue = p.getInt("fpsValue", 60);
        audioIndex = clamp(p.getInt("audioIndex", 0), AUDIO_LABELS.length);
        bitrateIndex = clamp(p.getInt("bitrateIndex", 0), BITRATE_LABELS.length);
        codecIndex = clamp(p.getInt("codecMode", CODEC_AUTO), CODEC_LABELS.length);
        gameMode = p.getBoolean("gameMode", false);
        autoBestVersion = p.getInt("autoBestVersion", 0);
        // v0.2.9: first launch / upgrade — the app analyses this
        // device's real encoder max per size/codec and sets the
        // Auto Best default itself. Manual changes afterwards are
        // respected; the Auto Best button re-applies on demand.
        computeDynamicOptions();
        if (!contains(resOptionIdx, resIndex)) {
            resIndex = resOptionIdx.length > 0
                    ? resOptionIdx[resOptionIdx.length - 1] : 3;
        }
        if (!contains(fpsOptions, fpsValue)) fpsValue = nearestFpsOption(fpsValue);
        if (autoBestVersion < AUTO_BEST_VERSION) {
            if (applyAutoBest()) {
                autoBestVersion = AUTO_BEST_VERSION;
                saveSettings();
            }
        }
    }

    private static int clamp(int v, int count) {
        return Math.max(0, Math.min(count - 1, v));
    }

    private static boolean contains(int[] a, int v) {
        for (int x : a) if (x == v) return true;
        return false;
    }

    /** Dynamic options: sizes this screen can give, FPS this refresh paces cleanly. */
    private void computeDynamicOptions() {
        int[] disp = displaySize();
        resOptionIdx = resOptionsForScreen(Math.min(disp[0], disp[1]));
        fpsOptions = fpsOptionsForRefresh(Math.round(displayRefreshRate()));
    }

    static int[] resOptionsForScreen(int shortSide) {
        java.util.List<Integer> out = new ArrayList<>();
        for (int i = 0; i < RES_SHORT_SIDE.length; i++) {
            if (RES_SHORT_SIDE[i] <= shortSide) out.add(i);
        }
        if (out.isEmpty()) out.add(RES_SHORT_SIDE.length - 1);
        int[] r = new int[out.size()];
        for (int i = 0; i < r.length; i++) r[i] = out.get(i);
        return r;
    }

    static int[] fpsOptionsForRefresh(int refresh) {
        if (refresh == 60) return new int[]{24, 30, 60};
        if (refresh == 90) return new int[]{24, 30, 45, 90};
        if (refresh == 120) return new int[]{24, 30, 40, 60, 120};
        if (refresh == 144) return new int[]{24, 36, 48, 72, 144};
        java.util.TreeSet<Integer> out = new java.util.TreeSet<>();
        if (refresh > 0) {
            for (int n = 1; n <= 8; n++) {
                if (refresh % n == 0 && refresh / n >= 15) out.add(refresh / n);
            }
            if (refresh % 24 == 0) out.add(24);
            if (refresh % 30 == 0) out.add(30);
        }
        if (out.isEmpty()) { out.add(24); out.add(30); out.add(60); }
        int[] r = new int[out.size()];
        int i = 0;
        for (int v : out) r[i++] = v;
        return r;
    }

    private int nearestFpsOption(int wanted) {
        int best = fpsOptions.length > 0 ? fpsOptions[0] : 60;
        for (int v : fpsOptions) {
            if (Math.abs(v - wanted) < Math.abs(best - wanted)) best = v;
        }
        return best;
    }

    private void saveSettings() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putInt("resIndexV10", resIndex)
                .putInt("fpsValue", fpsValue)
                .putInt("audioIndex", audioIndex)
                .putInt("bitrateIndex", bitrateIndex)
                .putInt("codecMode", codecIndex)
                .putBoolean("gameMode", gameMode)
                .putInt("autoBestVersion", autoBestVersion)
                .apply();
    }

    private void setupColors() {
        night = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (night) {
            colorBg = Color.rgb(13, 15, 20);
            colorCard = Color.rgb(27, 31, 40);
            colorText = Color.rgb(240, 243, 247);
            colorSub = Color.rgb(165, 173, 187);
            colorAccent = Color.rgb(0, 145, 160);
            colorUnselected = Color.rgb(40, 46, 58);
        } else {
            colorBg = Color.rgb(246, 247, 249);
            colorCard = Color.WHITE;
            colorText = Color.rgb(22, 26, 34);
            colorSub = Color.rgb(96, 104, 116);
            colorAccent = Color.rgb(0, 121, 140);
            colorUnselected = Color.rgb(232, 236, 241);
        }
        colorRecord = Color.rgb(211, 47, 47);
        getWindow().setStatusBarColor(colorBg);
        getWindow().setNavigationBarColor(colorBg);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color, int radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radiusDp));
        return d;
    }

    private GradientDrawable cardBackground() {
        GradientDrawable d = rounded(colorCard, 20);
        d.setStroke(Math.max(1, dp(1)),
                night ? Color.rgb(48, 55, 68) : Color.rgb(226, 231, 238));
        return d;
    }

    private TextView label(String text, float size, boolean bold) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(size);
        t.setTextColor(colorText);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        return t;
    }

    private Button choiceButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setMinHeight(dp(52));
        b.setPadding(dp(4), dp(6), dp(4), dp(6));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        b.setLayoutParams(lp);
        return b;
    }

    private LinearLayout choiceRow(String[] labels, Button[] buttons,
                                   java.util.function.IntConsumer onPick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            buttons[i] = choiceButton(labels[i]);
            buttons[i].setOnClickListener(v -> {
                gameMode = false; // manual change exits Game Mode preset
                onPick.accept(idx);
                saveSettings();
                updateSelectionUi();
            });
            row.addView(buttons[i]);
        }
        return row;
    }

    private TextView sectionLabel(String text) {
        TextView t = label(text, 15, true);
        t.setPadding(dp(2), dp(16), 0, dp(5));
        return t;
    }

    private TextView groupLabel(String text) {
        TextView t = label(text.toUpperCase(Locale.US), 12, true);
        t.setTextColor(colorAccent);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(2), dp(18), 0, 0);
        return t;
    }

    private void buildUi() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(colorBg);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // 16dp side padding keeps every control reachable at 320dp
        // wide and at large font sizes; content scrolls vertically.
        root.setPadding(dp(16), dp(28), dp(16), dp(28));
        scroll.addView(root);
        frame.addView(scroll);

        root.addView(label("1MB Recorder", 30, true));
        TextView sub = label("Smooth screen recording. Real FPS, no fake frames.",
                15, false);
        sub.setTextColor(colorSub);
        sub.setPadding(0, dp(5), 0, dp(18));
        root.addView(sub);

        // Hero card: plain-words Auto Best summary first, no
        // technical table on the home screen.
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(cardBackground());
        hero.setPadding(dp(18), dp(18), dp(18), dp(16));
        root.addView(hero);

        TextView heroTitle = label("Best for your phone", 13, true);
        heroTitle.setTextColor(colorAccent);
        heroTitle.setLetterSpacing(0.08f);
        hero.addView(heroTitle);

        heroSummary = label("", 24, true);
        heroSummary.setPadding(0, dp(6), 0, dp(2));
        hero.addView(heroSummary);

        TextView heroNote = label(
                "Checked from your phone itself. One tap sets the smoothest size and frame rate it can really record.",
                14, false);
        heroNote.setTextColor(colorSub);
        heroNote.setLineSpacing(0, 1.15f);
        hero.addView(heroNote);

        autoBestButton = new Button(this);
        autoBestButton.setAllCaps(false);
        autoBestButton.setTextSize(16);
        autoBestButton.setMinHeight(dp(54));
        LinearLayout.LayoutParams abLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        abLp.setMargins(0, dp(16), 0, 0);
        autoBestButton.setLayoutParams(abLp);
        autoBestButton.setOnClickListener(v -> {
            if (applyAutoBest()) {
                autoBestVersion = AUTO_BEST_VERSION;
                gameMode = false;
                saveSettings();
                updateSelectionUi();
                Toast.makeText(this, "Auto Best is on", Toast.LENGTH_SHORT).show();
            }
        });
        hero.addView(autoBestButton);

        gameModeButton = new Button(this);
        gameModeButton.setAllCaps(false);
        gameModeButton.setTextSize(16);
        gameModeButton.setMinHeight(dp(54));
        LinearLayout.LayoutParams gmLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        gmLp.setMargins(0, dp(10), 0, 0);
        gameModeButton.setLayoutParams(gmLp);
        gameModeButton.setOnClickListener(v -> toggleGameMode());
        hero.addView(gameModeButton);

        // Big Record button directly under the hero.
        recordButton = new Button(this);
        recordButton.setText("\u25CF  Record");
        recordButton.setAllCaps(false);
        recordButton.setTextSize(21);
        recordButton.setTypeface(recordButton.getTypeface(), Typeface.BOLD);
        recordButton.setTextColor(Color.WHITE);
        recordButton.setBackground(rounded(colorRecord, 36));
        recordButton.setMinHeight(dp(72));
        LinearLayout.LayoutParams recLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        recLp.setMargins(0, dp(18), 0, 0);
        recordButton.setLayoutParams(recLp);
        recordButton.setOnClickListener(v -> onRecordTapped());
        root.addView(recordButton);

        controlRow = new LinearLayout(this);
        controlRow.setOrientation(LinearLayout.HORIZONTAL);
        controlRow.setVisibility(View.GONE);
        pauseButton = new Button(this);
        pauseButton.setText("Pause");
        pauseButton.setAllCaps(false);
        pauseButton.setTextSize(17);
        pauseButton.setMinHeight(dp(56));
        pauseButton.setBackground(rounded(colorUnselected, 16));
        pauseButton.setTextColor(colorText);
        LinearLayout.LayoutParams pauseLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        pauseLp.setMargins(0, dp(12), dp(6), 0);
        pauseButton.setLayoutParams(pauseLp);
        pauseButton.setOnClickListener(v -> {
            Intent i = new Intent(this, RecorderService.class);
            i.setAction(RecorderService.isPaused()
                    ? RecorderService.ACTION_RESUME : RecorderService.ACTION_PAUSE);
            startService(i);
        });
        controlRow.addView(pauseButton);

        stopButton = new Button(this);
        stopButton.setText("Stop");
        stopButton.setAllCaps(false);
        stopButton.setTextSize(17);
        stopButton.setMinHeight(dp(56));
        stopButton.setBackground(rounded(colorRecord, 16));
        stopButton.setTextColor(Color.WHITE);
        LinearLayout.LayoutParams stopLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        stopLp.setMargins(dp(6), dp(12), 0, 0);
        stopButton.setLayoutParams(stopLp);
        stopButton.setOnClickListener(v -> {
            Intent i = new Intent(this, RecorderService.class);
            i.setAction(RecorderService.ACTION_STOP);
            startService(i);
        });
        controlRow.addView(stopButton);
        root.addView(controlRow);

        statusText = label("", 15, false);
        statusText.setLineSpacing(0, 1.2f);
        statusText.setPadding(dp(4), dp(16), dp(4), dp(4));
        root.addView(statusText);

        // Settings card, grouped in plain words.
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBackground());
        card.setPadding(dp(14), dp(2), dp(14), dp(16));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(0, dp(14), 0, 0);
        card.setLayoutParams(cardLp);
        root.addView(card);

        TextView settingsTitle = label("Settings", 20, true);
        settingsTitle.setPadding(dp(2), dp(14), 0, 0);
        card.addView(settingsTitle);

        card.addView(groupLabel("Video"));
        card.addView(sectionLabel("Size"));
        // Dynamic sizes for this screen, plain labels only, 3 per row.
        resButtons = new Button[resOptionIdx.length];
        LinearLayout resRow1 = new LinearLayout(this);
        resRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout resRow2 = new LinearLayout(this);
        resRow2.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < resOptionIdx.length; i++) {
            final int idx = resOptionIdx[i];
            resButtons[i] = choiceButton(RES_LABELS[idx]);
            resButtons[i].setOnClickListener(v -> {
                gameMode = false;
                resIndex = idx;
                saveSettings();
                updateSelectionUi();
            });
            (i < 3 ? resRow1 : resRow2).addView(resButtons[i]);
        }
        card.addView(resRow1);
        card.addView(resRow2);

        card.addView(sectionLabel("Frame rate"));
        fpsButtons = new Button[fpsOptions.length];
        String[] fpsLabels = new String[fpsOptions.length];
        for (int i = 0; i < fpsOptions.length; i++) {
            fpsLabels[i] = fpsOptions[i] + " FPS";
        }
        card.addView(choiceRow(fpsLabels, fpsButtons, i -> fpsValue = fpsOptions[i]));

        card.addView(groupLabel("Sound"));
        card.addView(sectionLabel("Audio"));
        audioButtons = new Button[AUDIO_LABELS.length];
        LinearLayout audioRow1 = new LinearLayout(this);
        audioRow1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout audioRow2 = new LinearLayout(this);
        audioRow2.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < AUDIO_LABELS.length; i++) {
            final int idx = i;
            audioButtons[i] = choiceButton(AUDIO_LABELS[i]);
            audioButtons[i].setOnClickListener(v -> {
                gameMode = false;
                audioIndex = idx;
                saveSettings();
                updateSelectionUi();
            });
            (i < 2 ? audioRow1 : audioRow2).addView(audioButtons[i]);
        }
        card.addView(audioRow1);
        card.addView(audioRow2);

        card.addView(groupLabel("Quality"));
        card.addView(sectionLabel("Format"));
        codecButtons = new Button[CODEC_LABELS.length];
        card.addView(choiceRow(CODEC_LABELS, codecButtons, i -> codecIndex = i));

        card.addView(sectionLabel("Video quality"));
        String[] qualityLabels = {"Auto\nBalanced", "Low\nSmall file", "High\nBest quality"};
        bitrateButtons = new Button[BITRATE_LABELS.length];
        card.addView(choiceRow(qualityLabels, bitrateButtons, i -> bitrateIndex = i));

        // Technical phone details are hidden until asked for.
        detailsButton = new Button(this);
        detailsButton.setAllCaps(false);
        detailsButton.setTextSize(15);
        detailsButton.setMinHeight(dp(52));
        detailsButton.setBackground(rounded(colorUnselected, 14));
        detailsButton.setTextColor(colorText);
        LinearLayout.LayoutParams detLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        detLp.setMargins(dp(3), dp(20), dp(3), 0);
        detailsButton.setLayoutParams(detLp);
        detailsButton.setOnClickListener(v -> {
            detailsShown = !detailsShown;
            infoText.setVisibility(detailsShown ? View.VISIBLE : View.GONE);
            detailsButton.setText(detailsShown
                    ? "Hide phone details" : "Phone details");
        });
        detailsButton.setText("Phone details");
        card.addView(detailsButton);

        infoText = label("", 13, false);
        infoText.setTextColor(colorSub);
        infoText.setLineSpacing(0, 1.25f);
        infoText.setPadding(dp(4), dp(12), dp(4), 0);
        infoText.setVisibility(View.GONE);
        card.addView(infoText);

        TextView recTitle = label("Recordings", 20, true);
        recTitle.setPadding(0, dp(24), 0, dp(10));
        root.addView(recTitle);
        recordingsContainer = new LinearLayout(this);
        recordingsContainer.setOrientation(LinearLayout.VERTICAL);
        root.addView(recordingsContainer);

        TextView note = label("Saved to Movies/ScreenRecorder. On a fully static screen "
                + "Android sends very few new frames, so real FPS looks low \u2014 that is "
                + "normal, not lag. Internal audio records media/game sound from apps "
                + "that allow capture.", 13, false);
        note.setTextColor(colorSub);
        note.setLineSpacing(0, 1.25f);
        note.setPadding(0, dp(16), 0, 0);
        root.addView(note);

        TextView version = label("1MB Recorder v0.2.12", 12, false);
        version.setTextColor(colorSub);
        version.setGravity(Gravity.CENTER);
        version.setPadding(0, dp(20), 0, 0);
        root.addView(version);

        // Countdown overlay (hidden until recording starts)
        countdownOverlay = new FrameLayout(this);
        countdownOverlay.setBackgroundColor(
                Color.argb(235, night ? 10 : 250, night ? 12 : 250, night ? 16 : 252));
        countdownOverlay.setVisibility(View.GONE);
        LinearLayout cdBox = new LinearLayout(this);
        cdBox.setOrientation(LinearLayout.VERTICAL);
        cdBox.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams cdLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT);
        cdBox.setLayoutParams(cdLp);
        TextView cdLabel = label("Recording starts in", 18, false);
        cdLabel.setGravity(Gravity.CENTER);
        cdBox.addView(cdLabel);
        countdownText = label("3", 96, true);
        countdownText.setGravity(Gravity.CENTER);
        cdBox.addView(countdownText);
        Button cancel = new Button(this);
        cancel.setText("Cancel");
        cancel.setAllCaps(false);
        cancel.setTextSize(17);
        cancel.setMinHeight(dp(56));
        cancel.setBackground(rounded(colorUnselected, 16));
        cancel.setTextColor(colorText);
        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(
                dp(180), LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelLp.gravity = Gravity.CENTER_HORIZONTAL;
        cancelLp.setMargins(0, dp(24), 0, 0);
        cancel.setLayoutParams(cancelLp);
        cancel.setOnClickListener(v -> cancelCountdown());
        cdBox.addView(cancel);
        countdownOverlay.addView(cdBox);
        frame.addView(countdownOverlay);

        setContentView(frame);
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
        int wantedFps;
        String codecLabel = "H.264";
        int codecActual = 0; // 0 H.264, 1 HEVC (after Auto pick)
        String encoderName = "unknown";
        double encoderMaxFps = -1;
        boolean sizeSupported = true;
        String warning = "";
        String supportedRanges = "";
    }

    /**
     * Game Mode preset: one tap = Direct recording (zero extra GPU
     * pass competing with the game), the Auto
     * Best smooth size from this device's analysed encoder max
     * (largest size sustaining clean 60 FPS, else highest clean FPS
     * size — no longer fixed 720p), FPS target 60 snapped to a clean
     * divisor, Internal + Mic audio, Auto bitrate. Codec keeps the
     * user's choice. Manual change exits the preset.
     */
    private void toggleGameMode() {
        if (gameMode) {
            gameMode = false;
        } else {
            int[] auto = autoBestChoice();
            if (auto != null) resIndex = auto[0];
            codecIndex = CODEC_AUTO;
            audioIndex = RecorderService.AUDIO_BOTH;
            bitrateIndex = 0;             // Auto
            fpsValue = fpsOptionAtMost(60); // 60 target, dynamic set
            gameMode = true;
        }
        saveSettings();
        updateSelectionUi();
    }

    static boolean isHardwareEncoder(MediaCodecInfo info) {
        if (Build.VERSION.SDK_INT >= 29) {
            try { return info.isHardwareAccelerated(); }
            catch (Exception ignored) { }
        }
        String name = info.getName();
        return !name.startsWith("OMX.google") && !name.startsWith("c2.android");
    }

    /**
     * Snap FPS down to a clean display-refresh divisor (120 Hz ->
     * 120/60/40/30, 90 Hz -> 90/45/30, 60 Hz -> 60/30) that is
     * <= wanted, <= refresh and <= encoder max (when known). Judder
     * values like 47 FPS on a 120 Hz panel pace irregularly and look
     * worse than a clean divisor; Game Mode must not collapse to 30
     * when the encoder can sustain 40.
     */
    static int snapFpsToDivisor(int wanted, int refresh, double encoderMax) {
        int cap = wanted;
        if (refresh > 0) cap = Math.min(cap, refresh);
        if (encoderMax > 0) cap = Math.min(cap, (int) Math.floor(encoderMax));
        if (refresh <= 0) return Math.max(1, cap);
        int best = 0;
        for (int n = 1; n <= 8; n++) {
            if (refresh % n != 0) continue;
            int divisor = refresh / n;
            if (divisor <= cap && divisor > best) best = divisor;
        }
        // No clean divisor fits (very low encoder max): use the cap
        // itself rather than refusing to record.
        return best > 0 ? best : Math.max(1, cap);
    }

    /**
     * v0.2.9 any-choice-best guard. Encoder-reported max is a claim,
     * not a sustained guarantee. When the margin above the effective
     * clean FPS is thin, encoder load (bitrate ceiling) is reduced
     * instead of silently forcing an unsustainable rate; when the
     * choice itself exceeds refresh/encoder max, FPS is snapped to
     * the clean divisor below it and the caller shows a plain note.
     */
    static double marginLoadFactor(int effectiveFps, double encoderMax) {
        if (effectiveFps <= 0 || encoderMax <= 0) return 0.85;
        double ratio = encoderMax / effectiveFps;
        if (ratio >= 1.25) return 1.0;
        if (ratio >= 1.10) return 0.92;
        if (ratio >= 1.0) return 0.82;
        return 0.75;
    }

    static double comboLoadFactor(int audioMode, boolean gameMode) {
        boolean both = audioMode == RecorderService.AUDIO_BOTH;
        if (both && gameMode) return 0.85;
        if (both || gameMode) return 0.92;
        return 1.0;
    }

    /**
     * Single guarded bitrate used by BOTH the plan display and the
     * service (recomputed there from the actual encoder size), so
     * every size x FPS x codec x quality x audio x Game Mode combo
     * gets a smooth-first ceiling and a quality floor.
     * qualityFactor: Auto 1.0, Low 0.6, High 1.6.
     */
    static int guardedBitrate(int w, int h, int fps, boolean hevc,
                              double qualityFactor, int audioMode,
                              boolean gameMode, double encoderMax) {
        double bpp = hevc ? 0.043 : 0.06;
        double effFps = Math.min(fps, 60) + 0.6 * Math.max(0, fps - 60);
        double pixels = (double) w * h;
        long br = (long) (pixels * effFps * bpp * qualityFactor);
        long floor = 0;
        if (qualityFactor == 1.0) { // Auto floor; Low stays small-file
            double floorBase = hevc ? 5_000_000.0 * (0.043 / 0.06) : 5_000_000.0;
            floor = (long) (floorBase * (pixels / (720.0 * 1600.0))
                    * (effFps / 60.0));
            br = Math.max(br, floor);
        }
        // Smooth-first ceiling: even High quality cannot overload the
        // encoder; ceiling grows only 1.25x for High, not the full 1.6x.
        double ceilingBpp = hevc ? 0.055 : 0.075;
        long ceiling = (long) (pixels * effFps * ceilingBpp
                * Math.min(qualityFactor, 1.25));
        br = Math.min(br, Math.max(ceiling, 800_000L));
        // Thin encoder margin / Both-audio / Game load: step the
        // ceiling down to protect FPS, but never below 80% of the
        // Auto quality floor (not blocky).
        double load = marginLoadFactor(fps, encoderMax)
                * comboLoadFactor(audioMode, gameMode);
        long loaded = (long) (br * load);
        if (floor > 0) loaded = Math.max(loaded, (long) (floor * 0.8));
        long cap = (long) (12_000_000L * qualityFactor);
        loaded = Math.max(800_000L, Math.min(cap, loaded));
        return (int) loaded;
    }

    // ------------------------------------------------ device analysis
    // The app analyses this device itself. For every
    // candidate size (2K/1080/960/720/640/480, aspect-preserving
    // from the display) x codec (H.264, HEVC if present) it asks the
    // real hardware encoder: isSizeSupported + supported frame-rate
    // max, then derives the achievable clean divisor FPS. Result is
    // cached per display size/refresh, so taps never re-enumerate
    // codecs.

    static class Cap {
        int resIndex, width, height, cleanFps;
        double encoderMaxFps = -1;
        boolean sizeSupported = false;
        boolean encoderPresent = false;
        String encoderName = "unknown";
        String supportedRanges = "";
        Range<Integer> bitrateRange;
    }

    private Cap[][] capCache; // [codec][res]
    private String capCacheKey = "";

    private int[] sizeForRes(int resIdx, int dw, int dh, int alignW, int alignH) {
        int shortSide = Math.min(dw, dh);
        int targetShort = RES_SHORT_SIDE[resIdx];
        double scale = 1.0;
        if (targetShort > 0 && targetShort < shortSide) {
            scale = (double) targetShort / shortSide;
        }
        int w = (int) Math.round(dw * scale);
        int h = (int) Math.round(dh * scale);
        w = Math.max(alignW, (w / alignW) * alignW);
        h = Math.max(alignH, (h / alignH) * alignH);
        return new int[]{w, h};
    }

    private Cap[][] analyseDevice() {
        int[] disp = displaySize();
        int refresh = Math.round(displayRefreshRate());
        String key = disp[0] + "x" + disp[1] + "@" + refresh;
        if (capCache != null && key.equals(capCacheKey)) return capCache;
        Cap[][] caps = new Cap[2][RES_LABELS.length]; // [H.264, HEVC][size]
        MediaCodecList list = new MediaCodecList(MediaCodecList.REGULAR_CODECS);
        for (int c = 0; c < 2; c++) {
            String mime = c == 1 ? MediaFormat.MIMETYPE_VIDEO_HEVC
                    : MediaFormat.MIMETYPE_VIDEO_AVC;
            MediaCodecInfo chosen = null;
            boolean chosenHardware = false;
            for (MediaCodecInfo info : list.getCodecInfos()) {
                if (!info.isEncoder()) continue;
                boolean supports = false;
                for (String type : info.getSupportedTypes()) {
                    if (mime.equals(type)) { supports = true; break; }
                }
                if (!supports) continue;
                boolean hardware = isHardwareEncoder(info);
                if (chosen == null || (hardware && !chosenHardware)) {
                    chosen = info;
                    chosenHardware = hardware;
                    if (hardware) break;
                }
            }
            MediaCodecInfo.VideoCapabilities vc = null;
            String encName = "unknown";
            if (chosen != null) {
                try {
                    vc = chosen.getCapabilitiesForType(mime)
                            .getVideoCapabilities();
                    encName = chosen.getName();
                } catch (Exception ignored) { }
            }
            int alignW = 2, alignH = 2;
            if (vc != null) {
                alignW = Math.max(2, vc.getWidthAlignment());
                alignH = Math.max(2, vc.getHeightAlignment());
            }
            for (int r = 0; r < RES_LABELS.length; r++) {
                Cap cap = new Cap();
                cap.resIndex = r;
                cap.encoderPresent = vc != null;
                cap.encoderName = encName;
                int[] size = sizeForRes(r, disp[0], disp[1], alignW, alignH);
                cap.width = size[0];
                cap.height = size[1];
                if (vc != null) {
                    try {
                        cap.sizeSupported = vc.isSizeSupported(cap.width, cap.height);
                        Range<Integer> sw = vc.getSupportedWidths();
                        Range<Integer> sh = vc.getSupportedHeights();
                        if (sw != null && sh != null) {
                            cap.supportedRanges = "Encoder supports width "
                                    + sw.getLower() + "-" + sw.getUpper()
                                    + ", height " + sh.getLower() + "-"
                                    + sh.getUpper();
                        }
                        cap.bitrateRange = vc.getBitrateRange();
                    } catch (Exception ignored) { }
                    try {
                        Range<Double> rates = vc.getSupportedFrameRatesFor(
                                cap.width, cap.height);
                        if (rates != null) cap.encoderMaxFps = rates.getUpper();
                    } catch (Exception ignored) {
                        // Unsupported size: max unknown, clean FPS stays
                        // a refresh-only estimate and Auto Best avoids
                        // unsupported sizes when a supported one exists.
                    }
                }
                cap.cleanFps = snapFpsToDivisor(Math.max(refresh, 24), refresh, cap.encoderMaxFps);
                caps[c][r] = cap;
            }
        }
        capCache = caps;
        capCacheKey = key;
        return caps;
    }

    /**
     * Auto Best across BOTH codecs and this screen's dynamic sizes:
     * largest size sustaining clean 60 (strict 15% margin first),
     * else highest clean FPS; ties larger size, then H.264.
     * Returns {resIndex, codecActual, cleanFps} or null.
     * HEVC 720@60 therefore beats H.264 480@60 on Alien's phone.
     */
    private int[] autoBestChoice() {
        Cap[][] caps = analyseDevice();
        boolean anySupported = false;
        for (int r : resOptionIdx) {
            for (int c = 0; c < 2; c++) {
                if (caps[c][r].encoderPresent && caps[c][r].sizeSupported) {
                    anySupported = true;
                }
            }
        }
        // v0.2.11: three margin passes. A thin-margin 720@60
        // (encoder max exactly 60) no longer beats a comfortable
        // 640@60: sustained smoothness over nominal size.
        for (int pass = 0; pass < 3; pass++) {
            for (int r : resOptionIdx) {
                int bestCodec = -1;
                for (int c = 0; c < 2; c++) {
                    Cap cap = caps[c][r];
                    if (!cap.encoderPresent) continue;
                    if (anySupported && !cap.sizeSupported) continue;
                    if (cap.cleanFps < 60) continue;
                    if (pass == 0 && cap.encoderMaxFps < 69) continue;
                    if (pass == 1 && cap.encoderMaxFps < 66) continue;
                    if (bestCodec < 0
                            || cap.cleanFps > caps[bestCodec][r].cleanFps) {
                        bestCodec = c;
                    }
                }
                if (bestCodec >= 0) {
                    return new int[]{r, bestCodec, caps[bestCodec][r].cleanFps};
                }
            }
        }
        int[] best = null;
        for (int r : resOptionIdx) {
            for (int c = 0; c < 2; c++) {
                Cap cap = caps[c][r];
                if (!cap.encoderPresent) continue;
                if (anySupported && !cap.sizeSupported) continue;
                if (best == null || cap.cleanFps > best[2]) {
                    best = new int[]{r, c, cap.cleanFps};
                }
            }
        }
        return best;
    }

    private int fpsOptionAtMost(int target) {
        int best = fpsOptions.length > 0 ? fpsOptions[0] : target;
        for (int v : fpsOptions) if (v <= target && v > best) best = v;
        return best;
    }

    private int fpsOptionForClean(int cleanFps) {
        for (int v : fpsOptions) if (v >= cleanFps) return v;
        return fpsOptions.length > 0 ? fpsOptions[fpsOptions.length - 1] : cleanFps;
    }

    /**
     * Codec Auto pick for a size: H.264 where it supports the size at
     * the wanted rate (plays everywhere); HEVC when H.264 cannot do
     * the size/rate but HEVC can. Manual mode is honoured.
     */
    private int effectiveCodec(int resIdx, int wantedFps) {
        if (codecIndex == CODEC_H264_MODE) return 0;
        if (codecIndex == CODEC_HEVC_MODE) return 1;
        Cap[][] caps = analyseDevice();
        Cap h264 = caps[0][resIdx];
        Cap hevc = caps[1][resIdx];
        int refresh = Math.round(displayRefreshRate());
        int target = Math.min(wantedFps, refresh > 0 ? refresh : wantedFps);
        boolean h264Ok = h264.encoderPresent && h264.sizeSupported
                && h264.cleanFps >= target;
        if (h264Ok) return 0;
        boolean hevcOk = hevc.encoderPresent && hevc.sizeSupported;
        if (hevcOk && (!h264.sizeSupported || hevc.cleanFps > h264.cleanFps)) {
            return 1;
        }
        if (h264.encoderPresent && h264.sizeSupported) return 0;
        if (hevcOk) return 1;
        return h264.encoderPresent ? 0 : 1;
    }

    private boolean applyAutoBest() {
        int[] auto = autoBestChoice();
        if (auto == null) return false;
        resIndex = auto[0];
        codecIndex = CODEC_AUTO;
        fpsValue = fpsOptionForClean(auto[2]);
        bitrateIndex = 0;  // Auto quality
        return true;
    }

    /** Compute the exact recording plan for the current selection. */
    private Plan computePlan() {
        Plan p = new Plan();
        p.wantedFps = fpsValue;
        p.codecActual = effectiveCodec(resIndex, fpsValue);
        p.codecLabel = p.codecActual == 1 ? "HEVC" : "H.264";
        Cap cap = analyseDevice()[p.codecActual][resIndex];
        p.width = cap.width;
        p.height = cap.height;
        p.encoderName = cap.encoderName;
        p.encoderMaxFps = cap.encoderMaxFps;
        p.sizeSupported = cap.sizeSupported;
        p.supportedRanges = cap.supportedRanges;
        int refresh = Math.round(displayRefreshRate());
        p.fps = snapFpsToDivisor(fpsValue, refresh, p.encoderMaxFps);
        StringBuilder warn = new StringBuilder();
        if (codecIndex == CODEC_AUTO && p.codecActual == 1) {
            warn.append("Format auto: HEVC for this size, smooth quality. ");
        }
        if (p.fps < fpsValue) {
            warn.append("Recording auto-set to ").append(p.fps)
                .append(" FPS, your phone's smooth rate at this size.");
        } else if (p.encoderMaxFps > 0 && p.encoderMaxFps < p.fps * 1.10) {
            warn.append("Near your phone limit; quality auto-balanced "
                    + "to protect smoothness.");
        }
        p.warning = warn.toString().trim();
        long br = guardedBitrate(p.width, p.height, p.fps, p.codecActual == 1,
                BITRATE_FACTORS[bitrateIndex], audioIndex, gameMode,
                p.encoderMaxFps);
        if (cap.bitrateRange != null) br = cap.bitrateRange.clamp((int) br);
        p.bitrate = (int) br;
        return p;
    }

    private void styleChoice(Button b, boolean selected) {
        b.setBackground(rounded(selected ? colorAccent : colorUnselected, 12));
        b.setTextColor(selected ? Color.WHITE : colorText);
    }

    private void updateSelectionUi() {
        int refresh = Math.round(displayRefreshRate());
        Plan p = computePlan();
        Cap cap = analyseDevice()[p.codecActual][resIndex];
        for (int i = 0; i < resButtons.length; i++) {
            styleChoice(resButtons[i], resOptionIdx[i] == resIndex);
            resButtons[i].setTextSize(15);
            resButtons[i].setText(RES_LABELS[resOptionIdx[i]]);
        }
        int prevEffective = -1;
        for (int i = 0; i < fpsButtons.length; i++) {
            int option = fpsOptions[i];
            styleChoice(fpsButtons[i], option == fpsValue);
            int effective = snapFpsToDivisor(option, refresh, cap.encoderMaxFps);
            boolean enabled = effective > prevEffective;
            fpsButtons[i].setEnabled(enabled);
            fpsButtons[i].setAlpha(enabled ? 1f : 0.4f);
            fpsButtons[i].setTextSize(14);
            fpsButtons[i].setText(option + " FPS");
            prevEffective = Math.max(prevEffective, effective);
        }
        for (int i = 0; i < audioButtons.length; i++) {
            styleChoice(audioButtons[i], i == audioIndex);
        }
        for (int i = 0; i < bitrateButtons.length; i++) {
            styleChoice(bitrateButtons[i], i == bitrateIndex);
        }
        for (int i = 0; i < codecButtons.length; i++) {
            styleChoice(codecButtons[i], i == codecIndex);
        }
        int[] auto = autoBestChoice();
        boolean autoBestOn = auto != null && resIndex == auto[0]
                && fpsValue == fpsOptionForClean(auto[2])
                && codecIndex == CODEC_AUTO
                && bitrateIndex == 0 && !gameMode;
        if (auto != null) {
            Cap autoCap = analyseDevice()[auto[1]][auto[0]];
            heroSummary.setText(RES_LABELS[auto[0]] + " \u2022 "
                    + auto[2] + " FPS");
            autoBestButton.setText(autoBestOn
                    ? "Auto Best is on" : "Use Auto Best");
            heroSummary.setContentDescription(autoCap.width + "x" + autoCap.height);
        } else {
            heroSummary.setText("Auto Best");
            autoBestButton.setText("Use Auto Best");
        }
        autoBestButton.setBackground(rounded(
                autoBestOn ? colorAccent : colorUnselected, 16));
        autoBestButton.setTextColor(autoBestOn ? Color.WHITE : colorText);
        gameModeButton.setText(gameMode ? "Game Mode is on" : "Game Mode");
        gameModeButton.setBackground(rounded(gameMode ? colorAccent : colorUnselected, 16));
        gameModeButton.setTextColor(gameMode ? Color.WHITE : colorText);
        int[] disp = displaySize();
        StringBuilder sb = new StringBuilder();
        sb.append("Screen: ").append(disp[0]).append("x").append(disp[1])
          .append(" @ ").append(refresh).append(" Hz\n");
        if (gameMode) sb.append("Game Mode: ON\n");
        sb.append("Record: ").append(RES_LABELS[resIndex]).append(" (")
          .append(p.width).append("x").append(p.height).append(") ")
          .append(p.codecLabel).append(" @ ").append(p.fps).append(" FPS, ~")
          .append(String.format(Locale.US, "%.0f",
                  p.bitrate / 8.0 * 60 / 1_000_000.0))
          .append(" MB/min max, ").append(AUDIO_LABELS[audioIndex]);
sb.append("\nAlgorithm rework v0.2.12: fresh low-load Direct core.");
        if (!p.warning.isEmpty()) sb.append("\n").append(p.warning);
        infoText.setText(sb.toString());
        refreshState();
    }

    private boolean minimisedForRecording = false;

    private void refreshState() {
        boolean recording = RecorderService.isRecording();
        if (countingDown) {
            if (RecorderService.isCountingDown()) {
                countdownText.setText(
                        String.valueOf(RecorderService.countdownSecondsLeft()));
            } else if (recording) {
                countingDown = false;
                countdownOverlay.setVisibility(View.GONE);
                if (!minimisedForRecording) {
                    minimisedForRecording = true;
                    // Minimise so the recording captures the real
                    // screen, not this app.
                    moveTaskToBack(true);
                }
            } else {
                // Countdown cancelled/failed in the service.
                countingDown = false;
                countdownOverlay.setVisibility(View.GONE);
            }
        }
        if (!recording && !countingDown) minimisedForRecording = false;
        boolean busy = recording || countingDown;
        if (!busy && fpsButtons != null && fpsButtons.length > 0
                && !fpsButtons[0].isEnabled()) {
            // Recording just ended: restore sustainable FPS buttons.
            updateSelectionUi();
            return;
        }
        controlRow.setVisibility(recording ? View.VISIBLE : View.GONE);
        recordButton.setEnabled(!busy);
        recordButton.setAlpha(busy ? 0.45f : 1f);
        pauseButton.setEnabled(recording);
        stopButton.setEnabled(recording);
        pauseButton.setText(RecorderService.isPaused() ? "Resume" : "Pause");
        for (Button b : resButtons) b.setEnabled(!busy);
        if (busy) {
            for (Button b : fpsButtons) b.setEnabled(false);
        }
        for (Button b : audioButtons) b.setEnabled(!busy);
        for (Button b : bitrateButtons) b.setEnabled(!busy);
        for (Button b : codecButtons) b.setEnabled(!busy);
        gameModeButton.setEnabled(!busy);
        autoBestButton.setEnabled(!busy);
        if (recording) {
            long elapsed = RecorderService.elapsedActiveMs() / 1000;
            statusText.setText((RecorderService.isPaused() ? "Paused  " : "Recording  ")
                    + String.format(Locale.US, "%02d:%02d", elapsed / 60, elapsed % 60)
                    + (RecorderService.isPaused() ? ""
                            : "   Live FPS: " + String.format(Locale.US, "%.0f",
                                    RecorderService.liveFps()))
                    + "\n" + RecorderService.currentConfig());
        } else if (!RecorderService.lastError().isEmpty()) {
            statusText.setText("Error: " + RecorderService.lastError());
        } else if (!RecorderService.lastResult().isEmpty()) {
            statusText.setText(RecorderService.lastResult());
        } else {
            statusText.setText("Ready to record.");
        }
        if (prevRecording && !recording) {
            refreshRecordings();
        }
        prevRecording = recording;
    }

    // ------------------------------------------------------------- start flow

    private void onRecordTapped() {
        if (RecorderService.isRecording() || countingDown) return;
        // Internal audio needs Android 10+; degrade clearly, don't crash.
        if (Build.VERSION.SDK_INT < 29
                && (audioIndex == RecorderService.AUDIO_INTERNAL
                || audioIndex == RecorderService.AUDIO_BOTH)) {
            if (audioIndex == RecorderService.AUDIO_BOTH) {
                audioIndex = RecorderService.AUDIO_MIC;
                Toast.makeText(this,
                        "Internal audio needs Android 10+ — microphone only",
                        Toast.LENGTH_LONG).show();
            } else {
                audioIndex = RecorderService.AUDIO_NONE;
                Toast.makeText(this,
                        "Internal audio needs Android 10+ — recording without audio",
                        Toast.LENGTH_LONG).show();
            }
            saveSettings();
            updateSelectionUi();
        }
        if (audioIndex != RecorderService.AUDIO_NONE
                && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
            // Required for mic and for internal playback capture alike.
            requestPermissions(
                    new String[]{android.Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        startCaptureRequest();
    }

    @Override public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_MIC) return;
        boolean granted = grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        if (!granted) {
            audioIndex = RecorderService.AUDIO_NONE;
            saveSettings();
            updateSelectionUi();
            Toast.makeText(this,
                    "Microphone permission denied — recording without audio",
                    Toast.LENGTH_LONG).show();
        }
        startCaptureRequest();
    }

    private void startCaptureRequest() {
        if (RecorderService.isRecording() || countingDown) return;
        MediaProjectionManager mpm = (MediaProjectionManager)
                getSystemService(Context.MEDIA_PROJECTION_SERVICE);
        // Android 14+: createScreenCaptureIntent() lets the user pick
        // full screen or a single app. Both work with this pipeline.
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_CAPTURE);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DELETE) {
            refreshRecordings();
            return;
        }
        if (requestCode != REQ_CAPTURE) return;
        if (resultCode != RESULT_OK || data == null) {
            Toast.makeText(this, "Screen capture permission denied",
                    Toast.LENGTH_SHORT).show();
            return;
        }
        pendingResultCode = resultCode;
        pendingResultData = data;
        startCountdown();
    }

    /**
     * Countdown runs INSIDE the service: the foreground
     * service starts immediately on permission grant, so switching to
     * a game during the countdown can no longer fail the FGS start
     * (Android 12+ background FGS restriction). This overlay only
     * mirrors the service countdown and offers Cancel.
     */
    private void startCountdown() {
        countingDown = true;
        countdownGeneration++;
        countdownOverlay.setVisibility(View.VISIBLE);
        countdownText.setText("3");
        refreshState();
        launchRecordingService();
    }

    private void cancelCountdown() {
        Intent i = new Intent(this, RecorderService.class);
        i.setAction(RecorderService.ACTION_CANCEL_COUNTDOWN);
        startService(i);
        countingDown = false;
        countdownOverlay.setVisibility(View.GONE);
        Toast.makeText(this, "Recording cancelled", Toast.LENGTH_SHORT).show();
        refreshState();
    }

    private void launchRecordingService() {
        if (pendingResultData == null) return;
        Plan p = computePlan();
        int[] disp = displaySize();
        Intent svc = new Intent(this, RecorderService.class);
        svc.setAction(RecorderService.ACTION_START);
        svc.putExtra(RecorderService.EXTRA_RESULT_CODE, pendingResultCode);
        svc.putExtra(RecorderService.EXTRA_RESULT_DATA, pendingResultData);
        svc.putExtra(RecorderService.EXTRA_WIDTH, p.width);
        svc.putExtra(RecorderService.EXTRA_HEIGHT, p.height);
        svc.putExtra(RecorderService.EXTRA_FPS, p.fps);
        svc.putExtra(RecorderService.EXTRA_BITRATE, p.bitrate);
        // v0.2.11: density scaled to the record size, not native:
        // native density on a smaller VirtualDisplay made the
        // compositor render/scale at the wrong density.
        int scaledDensity = disp[0] > 0
                ? Math.max(120, disp[2] * p.width / disp[0]) : disp[2];
        svc.putExtra(RecorderService.EXTRA_DENSITY_DPI, scaledDensity);
        svc.putExtra(RecorderService.EXTRA_AUDIO_MODE, audioIndex);
        svc.putExtra(RecorderService.EXTRA_CODEC, p.codecActual);
        svc.putExtra(RecorderService.EXTRA_BITRATE_FACTOR,
                BITRATE_FACTORS[bitrateIndex]);
        svc.putExtra(RecorderService.EXTRA_WANTED_FPS, p.wantedFps);
        svc.putExtra(RecorderService.EXTRA_GAME_MODE, gameMode);
        svc.putExtra(RecorderService.EXTRA_DEVICE_MAX_NOTE, "");
        svc.putExtra(RecorderService.EXTRA_ENCODER_MAX, p.encoderMaxFps);
        svc.putExtra(RecorderService.EXTRA_GUARD_NOTE, p.warning);
        svc.putExtra(RecorderService.EXTRA_START_ROTATION,
                getWindowManager().getDefaultDisplay().getRotation());
        pendingResultData = null;
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);
        // Stay in front during the countdown so Cancel is visible;
        // refreshState minimises us once recording actually starts.
        // Switching to a game manually is equally safe now.
        refreshState();
    }

    // --------------------------------------------------------- recordings list

    private static class RecordingItem {
        Uri uri;
        String name;
        long dateAddedSec;
        long sizeBytes;
        long durationMs;
    }

    private List<RecordingItem> queryRecordings() {
        List<RecordingItem> items = new ArrayList<>();
        boolean q = Build.VERSION.SDK_INT >= 29;
        String[] projection = q
                ? new String[]{MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.SIZE,
                        MediaStore.Video.Media.DURATION}
                : new String[]{MediaStore.Video.Media._ID,
                        MediaStore.Video.Media.DISPLAY_NAME,
                        MediaStore.Video.Media.DATE_ADDED,
                        MediaStore.Video.Media.SIZE};
        String selection = q
                ? MediaStore.Video.Media.RELATIVE_PATH + " LIKE ?"
                : MediaStore.Video.Media.DATA + " LIKE ?";
        String[] args = q
                ? new String[]{"Movies/ScreenRecorder%"}
                : new String[]{"%/Movies/ScreenRecorder/%"};
        try (Cursor c = getContentResolver().query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI, projection,
                selection, args, MediaStore.Video.Media.DATE_ADDED + " DESC")) {
            if (c == null) return items;
            int idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID);
            int nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME);
            int dateCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED);
            int sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE);
            int durCol = q ? c.getColumnIndex(MediaStore.Video.Media.DURATION) : -1;
            while (c.moveToNext() && items.size() < 50) {
                RecordingItem item = new RecordingItem();
                item.uri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(idCol));
                item.name = c.getString(nameCol);
                item.dateAddedSec = c.getLong(dateCol);
                item.sizeBytes = c.getLong(sizeCol);
                item.durationMs = durCol >= 0 ? c.getLong(durCol) : 0;
                items.add(item);
            }
        } catch (Exception ignored) {
            // Empty/unreadable MediaStore: show empty state, never crash.
        }
        return items;
    }

    private void refreshRecordings() {
        if (recordingsContainer == null) return;
        recordingsContainer.removeAllViews();
        List<RecordingItem> items = queryRecordings();
        if (items.isEmpty()) {
            TextView empty = label("No recordings yet. Your saved videos will appear here.",
                    14, false);
            empty.setTextColor(colorSub);
            empty.setPadding(dp(4), dp(8), dp(4), dp(8));
            recordingsContainer.addView(empty);
            return;
        }
        SimpleDateFormat dateFmt = new SimpleDateFormat("dd MMM yyyy, hh:mm a",
                Locale.getDefault());
        for (RecordingItem item : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackground(cardBackground());
            row.setPadding(dp(14), dp(10), dp(14), dp(10));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, 0, 0, dp(10));
            row.setLayoutParams(rowLp);

            TextView name = label(item.name == null ? "Recording" : item.name, 15, true);
            row.addView(name);
            long durSec = item.durationMs / 1000;
            String meta = dateFmt.format(new Date(item.dateAddedSec * 1000))
                    + "  •  " + String.format(Locale.US, "%.1f MB",
                            item.sizeBytes / 1_000_000.0)
                    + (item.durationMs > 0
                            ? "  •  " + String.format(Locale.US, "%02d:%02d",
                                    durSec / 60, durSec % 60)
                            : "");
            TextView metaText = label(meta, 13, false);
            metaText.setTextColor(colorSub);
            metaText.setPadding(0, dp(2), 0, dp(6));
            row.addView(metaText);

            LinearLayout actions = new LinearLayout(this);
            actions.setOrientation(LinearLayout.HORIZONTAL);
            Button play = smallButton("Play");
            play.setOnClickListener(v -> playRecording(item));
            actions.addView(play);
            Button share = smallButton("Share");
            share.setOnClickListener(v -> shareRecording(item));
            actions.addView(share);
            Button delete = smallButton("Delete");
            delete.setOnClickListener(v -> deleteRecording(item));
            actions.addView(delete);
            row.addView(actions);

            row.setOnClickListener(v -> playRecording(item));
            recordingsContainer.addView(row);
        }
    }

    private Button smallButton(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setBackground(rounded(colorUnselected, 10));
        b.setTextColor(colorText);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.setMargins(dp(3), 0, dp(3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void playRecording(RecordingItem item) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(item.uri, "video/mp4");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(i);
        } catch (Exception e) {
            Toast.makeText(this, "No video player found", Toast.LENGTH_SHORT).show();
        }
    }

    private void shareRecording(RecordingItem item) {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("video/mp4");
            i.putExtra(Intent.EXTRA_STREAM, item.uri);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Share recording"));
        } catch (Exception e) {
            Toast.makeText(this, "Share failed: " + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void deleteRecording(RecordingItem item) {
        try {
            int deleted = getContentResolver().delete(item.uri, null, null);
            if (deleted > 0) {
                Toast.makeText(this, "Deleted", Toast.LENGTH_SHORT).show();
            }
            refreshRecordings();
        } catch (SecurityException e) {
            // Android 10+: ask the system for delete consent instead
            // of crashing.
            try {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.app.PendingIntent pi = MediaStore.createDeleteRequest(
                            getContentResolver(),
                            java.util.Collections.singletonList(item.uri));
                    startIntentSenderForResult(pi.getIntentSender(), REQ_DELETE,
                            null, 0, 0, 0);
                } else if (Build.VERSION.SDK_INT >= 29
                        && e instanceof android.app.RecoverableSecurityException) {
                    android.app.RecoverableSecurityException rse =
                            (android.app.RecoverableSecurityException) e;
                    startIntentSenderForResult(
                            rse.getUserAction().getActionIntent().getIntentSender(),
                            REQ_DELETE, null, 0, 0, 0);
                } else {
                    Toast.makeText(this, "Delete not allowed for this file",
                            Toast.LENGTH_SHORT).show();
                }
            } catch (Exception ex) {
                Toast.makeText(this, "Delete failed: " + ex.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Delete failed: " + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }
}
