package com.mihir.tvhome;

import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.InstallSourceInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Apple TV-style home screen for Android TV.
 */
public class MainActivity extends Activity {

    // Dock defaults, hidden apps, Live TV and grid width come from res/values/config.xml.
    private static final int DOCK_SLOT_COUNT = 5;
    private static final String PREF_DOCK_SLOTS = "dock_slots_v1";
    private String[] dockApps;
    private final String[] dockSlots = new String[DOCK_SLOT_COUNT];
    private final List<App> restApps = new ArrayList<>();
    private final Set<String> hidden = new HashSet<>();
    private String liveTvPkg, inputPickerPkg;
    private int cols;

    static final class App {
        String pkg, label;
        ComponentName component;
        Drawable art;
        boolean isBanner;
        boolean isLightEdge;
        boolean isArchived;
        int color;
    }

    private final Map<String, Integer> colorCache = new HashMap<>();
    private final Map<String, Boolean> lightEdgeCache = new HashMap<>();
    private FrameLayout rootView;
    private View scrimView;
    private String wallpaperKeyLoaded = null;
    private int customWallIndex = -1;
    private final List<File> customWallFiles = new ArrayList<>();
    private final List<View> dockCards = new ArrayList<>();
    private final List<View> gridCards = new ArrayList<>();
    private final List<View> pills = new ArrayList<>();

    private HomeScrollView scroll;
    private LinearLayout content, dockRow;
    private FrameLayout hero;
    private View headerView;
    private LinearLayout editBanner;
    private GradientDrawable editBannerBg, editBannerDotBg;
    private TextView editBannerTitle, editBannerHint, editDoneBtn;
    private LinearLayout grid;
    private View glow;
    private ImageView wallBack, wallFront;
    private View gridShade;
    private String[] wallpapers = new String[0];
    private int wallIndex = -1;
    private long wallChangedAt;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable rotateWallpaper = this::nextWallpaper;
    static final long WALLPAPER_INTERVAL_MS = 10 * 60 * 1000;
    static final String PREF_AUTO_SCREENSAVER_MIN = "auto_screensaver_min";
    static final int DEFAULT_AUTO_SCREENSAVER_MIN = 2;
    static final String PREF_QS_SHOW_NOTIFICATIONS = "qs_show_notifications";
    static final String PREF_QS_SHOW_GTV_BUTTON = "qs_show_gtv_button";
    static final String PREF_QS_SHOW_MUSIC_PLAYER = "qs_show_music_player";
    static final String PREF_QS_MUSIC_POSITION = "qs_music_position";
    static final String PREF_QS_MUSIC_COMPACT = "qs_music_compact";
    static final String PREF_QS_MUSIC_ART_BG = "qs_music_art_bg";
    static final String PREF_QS_MUSIC_SHOW_PROGRESS = "qs_music_show_progress";
    static final String PREF_QS_MUSIC_HIDE_CHIPS = "qs_music_hide_chips";
    static final String PREF_QS_MUSIC_HIDE_IDLE = "qs_music_hide_idle";
    static final String PREF_DISABLE_PAGE_TRANSITIONS = "disable_page_transitions";
    static final String PREF_SHOW_RAM_CLEANER = "show_ram_cleaner";
    static final String PREF_SHOW_GTV_HOME_APP = "show_gtv_home_app";
    static final String PREF_WALLPAPER_MODE = "wallpaper_mode";
    static final String PREF_WALLPAPER_STATIC_NAME = "wallpaper_static_name";
    static final String PREF_WALLPAPER_CUSTOM_PATH = "wallpaper_custom_path";
    static final String PREF_WALLPAPER_SOLID_COLOR = "wallpaper_solid_color";
    static final String WALL_MODE_CAROUSEL = "carousel";
    static final String WALL_MODE_STATIC = "static_builtin";
    static final String WALL_MODE_CUSTOM = "custom_local";
    static final String WALL_MODE_SOLID = "solid_color";
    static final int DEFAULT_WALLPAPER_SOLID_COLOR = 0xFF0E131D;
    static final String VIRTUAL_PKG_BOOST_RAM = "__tvhome_boost_ram__";
    static final String VIRTUAL_PKG_GOOGLE_TV_HOME = "__tvhome_google_tv_home__";
    static final int REQ_PICK_WALLPAPER = 4102;
    static final String QS_MUSIC_POS_LEFT = "left";
    static final String QS_MUSIC_POS_TOP = "top";
    static final String QS_MUSIC_POS_INSIDE = "inside";
    private final Runnable autoScreensaverRunnable = this::triggerIdleScreensaver;

    private void triggerIdleScreensaver() {
        if (sInForeground && !isEditMode && !isMenuShowing() && !isFinishing() && !isDestroyed()) {
            startAmbientMode();
        } else if (sInForeground) {
            resetIdleScreensaverTimer();
        }
    }
    private TextView greeting, clock, ampm, date, title, appsLabel;
    private LinearLayout homeNowPlayingRow;
    private ImageView homeNowPlayingArt, homeNowPlayingAppIcon;
    private TextView homeNowPlayingTitle, homeNowPlayingArtist, homeNowPlayingApp;
    private MediaSessionManager homeMediaSessionManager;
    private final List<MediaController> homeTrackedControllers = new ArrayList<>();
    private boolean homeMediaListening = false;
    private String homeLastMediaKey = null;
    private String homeLastArtUrl = null;
    private final MediaSessionManager.OnActiveSessionsChangedListener homeSessionsListener =
            this::updateHomeNowPlaying;
    private final MediaController.Callback homeControllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            handler.post(() -> refreshHomeNowPlaying());
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            handler.post(() -> refreshHomeNowPlaying());
        }

        @Override
        public void onSessionDestroyed() {
            handler.post(() -> refreshHomeNowPlaying());
        }
    };
    private final MediaMonitorService.NotificationsListener homeNotifMediaListener =
            () -> handler.post(this::refreshHomeNowPlaying);
    private View wifiPill, ambientPill, settingsPill;
    private int glowColor = 0xFF3A3A3A;
    private float glowCenterY = 0.78f;
    private ValueAnimator glowAnim;
    private ValueAnimator homeScrollAnim;
    private long lastHomeScrollMs = 0L;
    private int homeFastScrollStreak = 0;
    private boolean tickRegistered = false;
    private int lastFocusedId = View.NO_ID;
    private int lastFocusedDockSlot = -1;
    private String lastFocusedGridPkg = null;
    private int lastFocusedPillIdx = -1;
    private int savedScrollY = 0;
    private boolean launchingScreensaver = false;
    private boolean suppressFocusScroll = false;
    private boolean backPressedInside = false;
    private boolean centerPressedInside = false;
    private long lastResumedAtMs = 0L;
    private boolean firstShow = true;
    private int packageSeq;
    private PopupWindow inputsPopup;
    private Dialog activeDialog;

    // Inline Homescreen Layout Editor state
    private boolean isEditMode = false;
    private boolean singleMoveMode = false;
    private int grabbedDockSlot = -1;
    private int originalMoveSlot = 0;
    private String[] preEditDockSnapshot = null;
    private App pendingInsertApp = null;
    private int pendingFocusDockSlot = -1;
    private String pendingFocusGridPkg = null;

    private static MainActivity sInstance;
    private static volatile boolean sInForeground;

    public static boolean isInForeground() { return sInForeground; }

    public static void handleHomeKey() {
        MainActivity inst = sInstance;
        if (inst != null) {
            inst.runOnUiThread(() -> inst.onNewIntent(new Intent(Intent.ACTION_MAIN)));
        }
    }

    private BroadcastReceiver tick;
    private BroadcastReceiver packages;

    // ---------------------------------------------------------------- lifecycle

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        sInstance = this;
        tick = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { updateClock(); updateWifi(); }
        };
        packages = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) { buildApps(); }
        };
        dockApps = getResources().getStringArray(R.array.dock_apps);
        hidden.addAll(Arrays.asList(getResources().getStringArray(R.array.hidden_apps)));
        hidden.add(getPackageName());
        hidden.add("com.android.tv.settings");
        hidden.add("com.android.settings");
        hidden.add("com.droidlogic.tv.settings");
        liveTvPkg = getString(R.string.live_tv_package);
        inputPickerPkg = getString(R.string.input_picker_package);
        cols = getResources().getInteger(R.integer.columns);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        setContentView(buildUi());
        buildApps();

        IntentFilter pf = new IntentFilter();
        pf.addAction(Intent.ACTION_PACKAGE_ADDED);
        pf.addAction(Intent.ACTION_PACKAGE_REMOVED);
        pf.addAction(Intent.ACTION_PACKAGE_CHANGED);
        pf.addDataScheme("package");
        registerReceiver(packages, pf);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!tickRegistered) {
            IntentFilter tf = new IntentFilter(Intent.ACTION_TIME_TICK);
            tf.addAction(Intent.ACTION_TIME_CHANGED);
            tf.addAction(Intent.ACTION_TIMEZONE_CHANGED);
            tf.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
            registerReceiver(tick, tf);
            tickRegistered = true;
        }
        updateClock();
        updateWifi();
        startHomeMediaListening();
    }

    @Override
    protected void onResume() {
        super.onResume();
        sInForeground = true;
        launchingScreensaver = false;
        backPressedInside = false;
        centerPressedInside = false;
        lastResumedAtMs = SystemClock.uptimeMillis();
        KeyInterceptorService.clearGoogleTvHomeSession();
        AmbientMediaBridge.init(this);
        updateClock();
        updateWifi();
        if (!homeMediaListening) {
            startHomeMediaListening();
        } else {
            refreshHomeNowPlaying();
        }

        // Catch installs/removals that happened while another app was in front.
        if (getPackageManager().getChangedPackages(packageSeq) != null) {
            buildApps();
        } else {
            restoreSavedFocusAndScroll();
        }

        if (firstShow) { firstShow = false; playEntrance(); }
        applyWallpaperMode(false);
        resetIdleScreensaverTimer();
    }

    private void captureCurrentFocusState() {
        if (scroll != null) {
            savedScrollY = scroll.getScrollY();
        }
        View cur = getCurrentFocus();
        if (cur == null) return;
        lastFocusedId = cur.getId();
        int pIdx = pills.indexOf(cur);
        if (pIdx >= 0) {
            lastFocusedPillIdx = pIdx;
            lastFocusedDockSlot = -1;
            lastFocusedGridPkg = null;
            return;
        }
        int dIdx = dockCards.indexOf(cur);
        if (dIdx >= 0) {
            lastFocusedDockSlot = dIdx;
            lastFocusedGridPkg = null;
            lastFocusedPillIdx = -1;
            return;
        }
        if (gridCards.contains(cur) && cur.getTag() instanceof App) {
            lastFocusedGridPkg = ((App) cur.getTag()).pkg;
            lastFocusedDockSlot = -1;
            lastFocusedPillIdx = -1;
        }
    }

    private View resolveSavedFocusView() {
        if (lastFocusedId != View.NO_ID) {
            View v = findViewById(lastFocusedId);
            if (v != null && v.isFocusable() && v.getVisibility() == View.VISIBLE) {
                return v;
            }
        }
        if (lastFocusedGridPkg != null) {
            for (View gc : gridCards) {
                if (gc.getTag() instanceof App && lastFocusedGridPkg.equals(((App) gc.getTag()).pkg)) {
                    return gc;
                }
            }
        }
        if (lastFocusedDockSlot >= 0 && lastFocusedDockSlot < dockCards.size()) {
            return dockCards.get(lastFocusedDockSlot);
        }
        if (lastFocusedPillIdx >= 0 && lastFocusedPillIdx < pills.size()) {
            return pills.get(lastFocusedPillIdx);
        }
        return !dockCards.isEmpty() ? dockCards.get(0) : null;
    }

    private void restoreSavedFocusAndScroll() {
        final int targetScrollY = savedScrollY;
        final View target = resolveSavedFocusView();
        suppressFocusScroll = true;
        try {
            if (target != null) {
                target.requestFocus();
            }
            if (scroll != null && targetScrollY > 0) {
                scroll.scrollTo(0, targetScrollY);
            }
        } finally {
            suppressFocusScroll = false;
        }
        if (scroll != null) {
            scroll.post(() -> {
                if (!sInForeground || launchingScreensaver) return;
                suppressFocusScroll = true;
                try {
                    if (target != null && getCurrentFocus() != target) {
                        target.requestFocus();
                    }
                    if (targetScrollY > 0) {
                        scroll.scrollTo(0, targetScrollY);
                    }
                } finally {
                    suppressFocusScroll = false;
                }
            });
        }
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        resetIdleScreensaverTimer();
    }

    private void resetIdleScreensaverTimer() {
        handler.removeCallbacks(autoScreensaverRunnable);
        if (!sInForeground) return;
        int mins = getSharedPreferences("tvhome_prefs", MODE_PRIVATE)
                .getInt(PREF_AUTO_SCREENSAVER_MIN, DEFAULT_AUTO_SCREENSAVER_MIN);
        if (mins > 0) {
            handler.postDelayed(autoScreensaverRunnable, mins * 60_000L);
        }
    }

    @Override
    protected void onPause() {
        captureCurrentFocusState();
        sInForeground = false;
        backPressedInside = false;
        centerPressedInside = false;
        super.onPause();
        handler.removeCallbacks(rotateWallpaper);
        handler.removeCallbacks(autoScreensaverRunnable);
        closeActiveMenu();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopHomeMediaListening();
        if (tickRegistered) {
            try { unregisterReceiver(tick); } catch (Exception ignored) {}
            tickRegistered = false;
        }
    }

    @Override
    protected void onDestroy() {
        if (sInstance == this) {
            sInstance = null;
        }
        handler.removeCallbacksAndMessages(null);
        stopHomeMediaListening();
        if (tickRegistered) {
            try { unregisterReceiver(tick); } catch (Exception ignored) {}
            tickRegistered = false;
        }
        unregisterReceiver(packages);
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        resetIdleScreensaverTimer();
        String action = intent != null ? intent.getAction() : null;
        if ("com.mihir.tvhome.ACTION_SHOW_SETTINGS".equals(action)) {
            closeActiveMenu();
            openQuickSettings(null);
            return;
        }
        if ("com.mihir.tvhome.ACTION_EDIT_LAYOUT".equals(action)) {
            closeActiveMenu();
            enterLayoutEditor(-1, null);
            return;
        }
        if ("com.mihir.tvhome.ACTION_NEXT_WALLPAPER".equals(action)) {
            nextWallpaper();
            return;
        }
        if ("com.mihir.tvhome.ACTION_PICK_WALLPAPER_FILE".equals(action)) {
            pickCustomWallpaperFile();
            return;
        }
        if ("com.mihir.tvhome.ACTION_REFRESH_PREFS".equals(action)) {
            applyWallpaperMode(true);
            buildApps();
            resetIdleScreensaverTimer();
            return;
        }

        // Home button pressed while launcher is already open:
        // Cancel any uncommitted edit mode or close open menus and return focus to dock.
        if (isEditMode) {
            cancelLayoutEditor(false);
            scroll.smoothScrollTo(0, 0);
            return;
        }
        if (isMenuShowing()) {
            closeActiveMenu();
            if (!dockCards.isEmpty()) dockCards.get(0).requestFocus();
            scroll.smoothScrollTo(0, 0);
        }
    }

    private void openQuickSettings(String openPanel) {
        Intent intent = new Intent(this, QuickSettingsActivity.class);
        intent.putExtra("from_launcher", true);
        if (openPanel != null) {
            intent.putExtra("open_panel", openPanel);
        }
        startActivity(intent);
    }

    private boolean isMenuShowing() {
        boolean popupShowing = inputsPopup != null && inputsPopup.isShowing();
        boolean dialogShowing = activeDialog != null && activeDialog.isShowing();
        return popupShowing || dialogShowing;
    }

    private void closeActiveMenu() {
        if (inputsPopup != null) {
            inputsPopup.dismiss();
            inputsPopup = null;
        }
        if (activeDialog != null) {
            activeDialog.dismiss();
            activeDialog = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (isEditMode) {
            cancelLayoutEditor(true);
            return;
        }
        // Ignore stray BACK events right after waking from screensaver / returning to Home
        if (SystemClock.uptimeMillis() - lastResumedAtMs < 450L) {
            return;
        }
        // Home has nowhere to go back to; Back from the grid returns to the dock.
        if (scroll.getScrollY() > 0 && !dockCards.isEmpty()) dockCards.get(0).requestFocus();
    }

    // ---------------------------------------------------------------- layout

    private View buildUi() {
        rootView = new FrameLayout(this);
        rootView.setBackgroundColor(Color.BLACK);

        // Wallpaper: two stacked layers so a new photo can crossfade in over the old one.
        wallBack = wallpaperLayer();
        wallFront = wallpaperLayer();
        rootView.addView(wallBack, new FrameLayout.LayoutParams(-1, -1));
        rootView.addView(wallFront, new FrameLayout.LayoutParams(-1, -1));
        // Scrim: darker at the top (clock, pills) and bottom (dock) so text stays readable.
        scrimView = new View(this);
        scrimView.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xB3000000, 0x40000000, 0x26000000, 0x8C000000, 0xE6000000}));
        rootView.addView(scrimView, new FrameLayout.LayoutParams(-1, -1));
        gridShade = new View(this);
        gridShade.setBackgroundColor(0xB3000000);
        gridShade.setAlpha(0f);
        rootView.addView(gridShade, new FrameLayout.LayoutParams(-1, -1));
        try {
            wallpapers = getAssets().list("wallpapers");
        } catch (java.io.IOException ignored) { }

        glow = new View(this);
        rootView.addView(glow, new FrameLayout.LayoutParams(-1, -1));
        setGlow(glowColor);

        scroll = new HomeScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setFillViewport(true);
        rootView.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false);
        content.setClipToPadding(false);
        scroll.addView(content, new FrameLayout.LayoutParams(-1, -2));

        // Hero: exactly one screen tall, header on top, title + dock at the bottom.
        hero = new FrameLayout(this);
        hero.setClipChildren(false);
        hero.setClipToPadding(false);
        int screenH = getResources().getDisplayMetrics().heightPixels;
        content.addView(hero, new LinearLayout.LayoutParams(-1, screenH));

        headerView = buildHeader();
        hero.addView(headerView, lp(-1, -2, Gravity.TOP, dp(48), dp(36), dp(48), 0));

        editBanner = buildEditBanner();
        editBanner.setVisibility(View.GONE);
        hero.addView(editBanner, lp(-1, -2, Gravity.TOP, dp(48), dp(28), dp(48), 0));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setClipChildren(false);
        bottom.setClipToPadding(false);
        hero.addView(bottom, lp(-1, -2, Gravity.BOTTOM, dp(48), 0, dp(48), dp(30)));

        title = text(34, "sans-serif-light", Color.WHITE);
        title.setShadowLayer(dp(18), 0, 0, 0x66000000);
        title.setSingleLine(true);
        title.setPadding(dp(20), dp(18), dp(20), dp(18));
        bottom.addView(title, llp(-2, -2, dp(8) - dp(20), -dp(18), -dp(20), dp(14) - dp(18)));

        dockRow = new LinearLayout(this);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        dockRow.setGravity(Gravity.CENTER);
        dockRow.setClipChildren(false);
        dockRow.setClipToPadding(false);
        dockRow.setPadding(dp(20), dp(22), dp(20), dp(22));
        GradientDrawable band = new GradientDrawable();
        band.setCornerRadius(dp(26));
        band.setColor(0x1FFFFFFF);
        band.setStroke(dp(1), 0x14FFFFFF);
        dockRow.setBackground(band);
        bottom.addView(dockRow, new LinearLayout.LayoutParams(-1, -2));

        appsLabel = text(11, "sans-serif-medium", 0x99FFFFFF);
        appsLabel.setText("ALL APPS");
        appsLabel.setLetterSpacing(0.22f);
        content.addView(appsLabel, llp(-2, -2, dp(68), dp(8), 0, dp(18)));

        grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false);
        grid.setClipToPadding(false);
        content.addView(grid, llp(-1, -2, dp(68), 0, dp(68), dp(160)));
        return rootView;
    }

    private View buildHeader() {
        FrameLayout header = new FrameLayout(this);
        header.setClipChildren(false);
        header.setClipToPadding(false);

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setClipChildren(false);
        left.setClipToPadding(false);

        greeting = text(12, "sans-serif-bold", 0xCCFFFFFF);
        greeting.setLetterSpacing(0.25f);
        greeting.setSingleLine(true);
        // Transparent blur-bleed padding + compensating negative margins so 12dp text shadow never clips at view edges
        greeting.setPadding(dp(14), dp(12), dp(22), dp(12));
        greeting.setShadowLayer(dp(12), 0, dp(1), 0xB3000000);
        left.addView(greeting, llp(-2, -2, -dp(14), -dp(12), 0, -dp(12)));

        LinearLayout clockRow = new LinearLayout(this);
        clockRow.setOrientation(LinearLayout.HORIZONTAL);
        clockRow.setBaselineAligned(false);
        clockRow.setGravity(Gravity.BOTTOM);
        clockRow.setClipChildren(false);
        clockRow.setClipToPadding(false);
        clock = text(78, "sans-serif-bold", Color.WHITE);
        clock.setIncludeFontPadding(false);
        clock.setPadding(dp(14), dp(14), dp(14), dp(14));
        clock.setShadowLayer(dp(12), 0, dp(1), 0xB3000000);
        clockRow.addView(clock, llp(-2, -2, 0, 0, 0, 0));
        ampm = text(18, "sans-serif-bold", 0xCCFFFFFF);
        ampm.setPadding(dp(12), dp(12), dp(12), dp(12));
        ampm.setShadowLayer(dp(12), 0, dp(1), 0xB3000000);
        clockRow.addView(ampm, llp(-2, -2, dp(8) - dp(14) - dp(12), 0, 0, dp(16)));
        left.addView(clockRow, llp(-2, -2, -dp(14), dp(2) - dp(14), -dp(14), dp(2) - dp(14)));

        date = text(15, "sans-serif-bold", 0xEEFFFFFF);
        date.setSingleLine(true);
        date.setLetterSpacing(0.20f);
        date.setPadding(dp(14), dp(12), dp(22), dp(12));
        date.setShadowLayer(dp(12), 0, dp(1), 0xB3000000);
        left.addView(date, llp(-2, -2, -dp(14), -dp(12), 0, -dp(12)));

        // Transparent Now Playing widget tucked cleanly below Date & Time (unclipped shadows + drop shadow behind album art)
        homeNowPlayingRow = new LinearLayout(this);
        homeNowPlayingRow.setOrientation(LinearLayout.HORIZONTAL);
        homeNowPlayingRow.setGravity(Gravity.CENTER_VERTICAL);
        homeNowPlayingRow.setBackgroundColor(Color.TRANSPARENT);
        homeNowPlayingRow.setClipChildren(false);
        homeNowPlayingRow.setClipToPadding(false);
        homeNowPlayingRow.setFocusable(false);
        homeNowPlayingRow.setClickable(false);
        homeNowPlayingRow.setVisibility(View.GONE);

        FrameLayout artShadowWrap = new FrameLayout(this);
        artShadowWrap.setClipToOutline(false);
        artShadowWrap.setElevation(dp(12));
        artShadowWrap.setTranslationZ(dp(4));
        artShadowWrap.setOutlineAmbientShadowColor(0xF0000000);
        artShadowWrap.setOutlineSpotShadowColor(0xF0000000);
        GradientDrawable artShadowBg = new GradientDrawable();
        artShadowBg.setCornerRadius(dp(8));
        artShadowBg.setColor(0x66000000);
        artShadowWrap.setBackground(artShadowBg);
        artShadowWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(8));
            }
        });

        homeNowPlayingArt = new ImageView(this);
        homeNowPlayingArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        homeNowPlayingArt.setBackgroundColor(0x33000000);
        homeNowPlayingArt.setClipToOutline(true);
        homeNowPlayingArt.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(8));
            }
        });
        artShadowWrap.addView(homeNowPlayingArt, new FrameLayout.LayoutParams(-1, -1));
        homeNowPlayingRow.addView(artShadowWrap, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout npMetaCol = new LinearLayout(this);
        npMetaCol.setOrientation(LinearLayout.VERTICAL);
        npMetaCol.setBackgroundColor(Color.TRANSPARENT);
        npMetaCol.setClipChildren(false);
        npMetaCol.setClipToPadding(false);

        homeNowPlayingTitle = text(14, "sans-serif-bold", Color.WHITE);
        homeNowPlayingTitle.setIncludeFontPadding(false);
        homeNowPlayingTitle.setSingleLine(true);
        homeNowPlayingTitle.setEllipsize(TextUtils.TruncateAt.END);
        homeNowPlayingTitle.setPadding(dp(12), dp(10), dp(16), dp(10));
        homeNowPlayingTitle.setShadowLayer(dp(10), 0, dp(1), 0xCC000000);
        npMetaCol.addView(homeNowPlayingTitle, llp(-2, -2, -dp(12), -dp(10), -dp(16), -dp(10)));

        homeNowPlayingArtist = text(12, "sans-serif-medium", 0xDEFFFFFF);
        homeNowPlayingArtist.setIncludeFontPadding(false);
        homeNowPlayingArtist.setSingleLine(true);
        homeNowPlayingArtist.setEllipsize(TextUtils.TruncateAt.END);
        homeNowPlayingArtist.setPadding(dp(12), dp(10), dp(16), dp(10));
        homeNowPlayingArtist.setShadowLayer(dp(10), 0, dp(1), 0xCC000000);
        npMetaCol.addView(homeNowPlayingArtist, llp(-2, -2, -dp(12), dp(1) - dp(10), -dp(16), -dp(10)));

        LinearLayout npAppRow = new LinearLayout(this);
        npAppRow.setOrientation(LinearLayout.HORIZONTAL);
        npAppRow.setGravity(Gravity.CENTER_VERTICAL);
        npAppRow.setBackgroundColor(Color.TRANSPARENT);
        npAppRow.setClipChildren(false);
        npAppRow.setClipToPadding(false);

        homeNowPlayingAppIcon = new ImageView(this);
        homeNowPlayingAppIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        homeNowPlayingAppIcon.setClipToOutline(true);
        homeNowPlayingAppIcon.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(3));
            }
        });
        LinearLayout.LayoutParams npAppIcLp = new LinearLayout.LayoutParams(dp(12), dp(12));
        npAppIcLp.setMargins(0, 0, dp(5), 0);
        npAppRow.addView(homeNowPlayingAppIcon, npAppIcLp);

        homeNowPlayingApp = text(10.5f, "sans-serif-medium", 0xC4FFFFFF);
        homeNowPlayingApp.setIncludeFontPadding(false);
        homeNowPlayingApp.setSingleLine(true);
        homeNowPlayingApp.setEllipsize(TextUtils.TruncateAt.END);
        homeNowPlayingApp.setPadding(dp(12), dp(10), dp(16), dp(10));
        homeNowPlayingApp.setShadowLayer(dp(10), 0, dp(1), 0xCC000000);
        npAppRow.addView(homeNowPlayingApp, llp(-2, -2, -dp(12), -dp(10), -dp(16), -dp(10)));

        npMetaCol.addView(npAppRow, llp(-2, -2, 0, dp(3), 0, 0));
        homeNowPlayingRow.addView(npMetaCol, llp(-1, -2, dp(11), 0, 0, 0));
        left.addView(homeNowPlayingRow, llp(-1, -2, 0, dp(10), 0, 0));

        header.addView(left, new FrameLayout.LayoutParams(dp(540), -2, Gravity.START | Gravity.TOP));

        LinearLayout right = new LinearLayout(this);
        right.setGravity(Gravity.CENTER_VERTICAL);
        right.setClipChildren(false);

        // Header pills: Wi-Fi, Screensaver, and Settings (with vector glyphs)
        wifiPill = pill(R.drawable.ic_wifi, null);
        wifiPill.setOnClickListener(v -> openQuickSettings("wifi"));
        ambientPill = pill(R.drawable.ic_screensaver, "Screensaver");
        ambientPill.setOnClickListener(v -> startAmbientMode());
        settingsPill = pill(R.drawable.ic_settings, "Settings");
        settingsPill.setOnClickListener(v -> openQuickSettings(null));
        for (View p : new View[]{wifiPill, ambientPill, settingsPill}) {
            right.addView(p, llp(-2, dp(30), dp(10), 0, 0, 0));
            pills.add(p);
        }
        header.addView(right, new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP));
        return header;
    }

    private View pill(int iconRes, String label) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.HORIZONTAL);
        p.setGravity(Gravity.CENTER);
        p.setFocusable(true);
        p.setId(View.generateViewId());
        p.setClipChildren(false);

        int padH = (label == null || label.isEmpty()) ? dp(10) : dp(14);
        p.setPadding(padH, 0, padH, 0);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(15));
        bg.setColor(0x66000000);
        bg.setStroke(dp(1), 0x33FFFFFF);
        p.setBackground(bg);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setColorFilter(0xE6FFFFFF);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        int iconSize = dp(14);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconSize, iconSize);
        if (label != null && !label.isEmpty()) {
            ilp.setMargins(0, 0, dp(7), 0);
        }
        p.addView(icon, ilp);

        TextView tv = null;
        if (label != null && !label.isEmpty()) {
            tv = text(11, "sans-serif-medium", 0xE6FFFFFF);
            tv.setText(label);
            tv.setGravity(Gravity.CENTER_VERTICAL);
            p.addView(tv);
        }

        final TextView finalTv = tv;
        p.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0xF2FFFFFF : 0x66000000);
            icon.setColorFilter(has ? 0xFF111111 : 0xE6FFFFFF);
            if (finalTv != null) {
                finalTv.setTextColor(has ? 0xFF111111 : 0xE6FFFFFF);
            }
            v.animate().scaleX(has ? 1.08f : 1f).scaleY(has ? 1.08f : 1f)
                    .setInterpolator(new OvershootInterpolator(2f)).setDuration(220).start();
            if (has) {
                if (!sInForeground || launchingScreensaver) return;
                lastFocusedId = v.getId();
                lastFocusedPillIdx = pills.indexOf(v);
                lastFocusedDockSlot = -1;
                lastFocusedGridPkg = null;
                if (!suppressFocusScroll) {
                    scroll.smoothScrollTo(0, 0);
                    savedScrollY = 0;
                }
                fadeGlow(1f);
            }
        });
        return p;
    }

    // ---------------------------------------------------------------- edit banner

    private LinearLayout buildEditBanner() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(20), dp(12), dp(16), dp(12));

        editBannerBg = new GradientDrawable();
        editBannerBg.setCornerRadius(dp(16));
        editBannerBg.setColor(0xEB151B26);
        editBannerBg.setStroke(dp(1.5f), 0x808AB4F8);
        bar.setBackground(editBannerBg);

        View dot = new View(this);
        editBannerDotBg = new GradientDrawable();
        editBannerDotBg.setShape(GradientDrawable.OVAL);
        editBannerDotBg.setColor(0xFF8AB4F8);
        dot.setBackground(editBannerDotBg);
        bar.addView(dot, llp(dp(9), dp(9), 0, 0, dp(12), 0));

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);

        editBannerTitle = text(12, "sans-serif-bold", 0xFF8AB4F8);
        editBannerTitle.setLetterSpacing(0.10f);
        editBannerTitle.setText("EDITING FAVORITES BAR");
        textCol.addView(editBannerTitle);

        editBannerHint = text(11, "sans-serif", 0xD9FFFFFF);
        editBannerHint.setText("OK Confirm & Save   •   BACK Cancel & Revert");
        editBannerHint.setSingleLine(true);
        editBannerHint.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(editBannerHint, llp(-1, -2, 0, dp(2), 0, 0));

        bar.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        editDoneBtn = text(12, "sans-serif-bold", Color.WHITE);
        editDoneBtn.setId(View.generateViewId());
        editDoneBtn.setText("Save");
        editDoneBtn.setGravity(Gravity.CENTER);
        editDoneBtn.setPadding(dp(20), dp(8), dp(20), dp(8));
        editDoneBtn.setFocusable(true);
        editDoneBtn.setClickable(true);
        GradientDrawable dNorm = new GradientDrawable();
        dNorm.setCornerRadius(dp(18));
        dNorm.setColor(0x28FFFFFF);
        dNorm.setStroke(dp(1), 0x44FFFFFF);
        GradientDrawable dFocus = new GradientDrawable();
        dFocus.setCornerRadius(dp(18));
        dFocus.setColor(Color.WHITE);
        editDoneBtn.setBackground(dNorm);
        editDoneBtn.setOnFocusChangeListener((v, has) -> {
            editDoneBtn.setBackground(has ? dFocus : dNorm);
            editDoneBtn.setTextColor(has ? 0xFF111111 : Color.WHITE);
        });
        editDoneBtn.setOnClickListener(v -> {
            if (pendingInsertApp != null) {
                cancelLayoutEditor(true);
            } else {
                confirmLayoutEditor();
            }
        });
        bar.addView(editDoneBtn, llp(-2, -2, dp(16), 0, 0, 0));

        return bar;
    }

    private void updateEditBannerUi() {
        if (headerView != null) headerView.setVisibility(isEditMode ? View.GONE : View.VISIBLE);
        if (editBanner != null) editBanner.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
        if (!isEditMode || editBannerTitle == null || editBannerHint == null) return;

        boolean isSwapUi = pendingInsertApp != null;
        if (editBannerBg != null) {
            editBannerBg.setColor(isSwapUi ? 0xF0221B12 : 0xEB151B26);
            editBannerBg.setStroke(dp(1.5f), isSwapUi ? 0x99FBBF24 : 0x808AB4F8);
        }
        if (editBannerDotBg != null) {
            editBannerDotBg.setColor(isSwapUi ? 0xFFFBBF24 : 0xFF8AB4F8);
        }
        editBannerTitle.setTextColor(isSwapUi ? 0xFFFCD34D : 0xFF8AB4F8);
        if (editDoneBtn != null) {
            editDoneBtn.setText(isSwapUi ? "Cancel" : "Save");
        }

        if (isSwapUi) {
            editBannerTitle.setText("CHOOSE A FAVORITE TO REPLACE WITH " + pendingInsertApp.label.toUpperCase(Locale.getDefault()));
            editBannerHint.setText("◀ ▶ Select favorite slot   •   OK Replace   •   BACK Cancel");
        } else if (grabbedDockSlot >= 0 && grabbedDockSlot < DOCK_SLOT_COUNT) {
            String pkg = dockSlots[grabbedDockSlot];
            String appName = title != null && title.getText() != null ? title.getText().toString() : "App";
            editBannerTitle.setText("MOVING SLOT #" + (grabbedDockSlot + 1) + (pkg != null && !pkg.isEmpty() ? "  •  " + appName.toUpperCase(Locale.getDefault()) : ""));
            editBannerHint.setText("◀ ▶ Reorder slot   •   ▼ Remove to All Apps   •   OK Save   •   BACK Cancel");
        } else if (singleMoveMode) {
            editBannerTitle.setText("REMOVED FROM FAVORITES BAR");
            editBannerHint.setText("▲ Select Save to confirm   •   OK on + Slot to add app   •   BACK Cancel & Restore");
        } else {
            editBannerTitle.setText("EDITING FAVORITES BAR");
            editBannerHint.setText("OK on Favorite to move   •   OK on + Slot to add   •   ▲ Save   •   BACK Cancel");
        }
    }

    /** Enters full Favorites Bar Layout Editor (e.g. from Launcher Settings) with snapshot for BACK cancel. */
    private void enterLayoutEditor(int grabSlotIdx, App appToAddFromGrid) {
        if (appToAddFromGrid != null) {
            handleAddAppToFavorites(appToAddFromGrid);
            return;
        }
        if (grabSlotIdx >= 0 && grabSlotIdx < DOCK_SLOT_COUNT
                && dockSlots[grabSlotIdx] != null && !dockSlots[grabSlotIdx].isEmpty()) {
            startSingleDockMove(grabSlotIdx);
            return;
        }
        preEditDockSnapshot = Arrays.copyOf(dockSlots, DOCK_SLOT_COUNT);
        originalMoveSlot = 0;
        singleMoveMode = false;
        isEditMode = true;
        pendingInsertApp = null;
        grabbedDockSlot = -1;
        pendingFocusDockSlot = 0;
        scroll.smoothScrollTo(0, 0);
        buildApps();
    }

    /** Starts a single-card Move operation from Favorites Bar long-press (OK saves, BACK reverts). */
    private void startSingleDockMove(int slotIdx) {
        preEditDockSnapshot = Arrays.copyOf(dockSlots, DOCK_SLOT_COUNT);
        originalMoveSlot = slotIdx;
        singleMoveMode = true;
        isEditMode = true;
        pendingInsertApp = null;
        grabbedDockSlot = slotIdx;
        pendingFocusDockSlot = slotIdx;
        scroll.smoothScrollTo(0, 0);
        buildApps();
    }

    /** Enters Swap UI directly on the Favorites Bar when replacing an existing favorite with an All Apps item. */
    private void enterSwapUiForApp(App app) {
        if (app == null) return;
        preEditDockSnapshot = Arrays.copyOf(dockSlots, DOCK_SLOT_COUNT);
        originalMoveSlot = 0;
        singleMoveMode = false;
        isEditMode = true;
        grabbedDockSlot = -1;
        pendingInsertApp = app;
        pendingFocusDockSlot = 0;
        scroll.smoothScrollTo(0, 0);
        buildApps();
    }

    /** Commits all in-memory Favorites Bar edits to SharedPreferences and exits Edit Mode. */
    private void confirmLayoutEditor() {
        int focusSlot = grabbedDockSlot >= 0 ? grabbedDockSlot : originalMoveSlot;
        saveDockSlots();
        isEditMode = false;
        singleMoveMode = false;
        grabbedDockSlot = -1;
        pendingInsertApp = null;
        preEditDockSnapshot = null;
        pendingFocusDockSlot = Math.max(0, Math.min(DOCK_SLOT_COUNT - 1, focusSlot));
        buildApps();
    }

    /** Cancels active Move / Swap / Edit session and restores the exact previous Favorites Bar state. */
    private void cancelLayoutEditor(boolean showToast) {
        boolean wasSwap = pendingInsertApp != null;
        String returnGridPkg = wasSwap ? pendingInsertApp.pkg : null;
        int returnSlot = originalMoveSlot;

        if (preEditDockSnapshot != null) {
            System.arraycopy(preEditDockSnapshot, 0, dockSlots, 0, DOCK_SLOT_COUNT);
        }
        isEditMode = false;
        singleMoveMode = false;
        grabbedDockSlot = -1;
        pendingInsertApp = null;
        preEditDockSnapshot = null;

        if (returnGridPkg != null) {
            pendingFocusGridPkg = returnGridPkg;
            pendingFocusDockSlot = -1;
        } else {
            pendingFocusDockSlot = Math.max(0, Math.min(DOCK_SLOT_COUNT - 1, returnSlot));
        }

        buildApps();
        if (showToast) {
            Toast.makeText(this, wasSwap ? "Swap cancelled" : "Move cancelled", Toast.LENGTH_SHORT).show();
        }
    }

    private int findFirstEmptyDockSlot() {
        for (int i = 0; i < DOCK_SLOT_COUNT; i++) {
            if (dockSlots[i] == null || dockSlots[i].isEmpty()) return i;
        }
        return -1;
    }

    /** In-memory preview swap during Move; persisted only when confirmed via OK / Save. */
    private void swapDockSlots(int fromIdx, int toIdx) {
        if (fromIdx < 0 || fromIdx >= DOCK_SLOT_COUNT || toIdx < 0 || toIdx >= DOCK_SLOT_COUNT) return;
        String tmp = dockSlots[fromIdx];
        dockSlots[fromIdx] = dockSlots[toIdx];
        dockSlots[toIdx] = tmp;
        grabbedDockSlot = toIdx;
        pendingFocusDockSlot = toIdx;
        buildApps();
    }

    /** In-memory preview removal to All Apps during Move; revertible via BACK until confirmed via Save. */
    private void removeDockSlotToAllApps(int slotIdx) {
        if (slotIdx < 0 || slotIdx >= DOCK_SLOT_COUNT) return;
        dockSlots[slotIdx] = "";
        grabbedDockSlot = -1;
        pendingFocusDockSlot = slotIdx;
        buildApps();
    }

    /**
     * Handles "Add to Favorites" from an All Apps item:
     * - If an empty dotted '+' slot exists, adds directly into the next available slot and saves.
     * - If all 5 favorite slots are full, asks the user whether to replace an existing favorite icon.
     */
    private void handleAddAppToFavorites(App app) {
        if (app == null) return;
        int emptyIdx = findFirstEmptyDockSlot();
        if (emptyIdx >= 0) {
            dockSlots[emptyIdx] = app.pkg;
            saveDockSlots();
            pendingFocusDockSlot = emptyIdx;
            scroll.smoothScrollTo(0, 0);
            buildApps();
            Toast.makeText(this, "Added " + app.label + " to Favorites (Slot #" + (emptyIdx + 1) + ")", Toast.LENGTH_SHORT).show();
        } else {
            showReplaceFavoriteConfirmDialog(app);
        }
    }

    /** Confirmation dialog shown when adding an All Apps item to a full 5-slot Favorites Bar. */
    private void showReplaceFavoriteConfirmDialog(final App app) {
        closeActiveMenu();

        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(26), dp(24), dp(26), dp(22));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(0xF5181C24);
        bg.setStroke(dp(1), 0x2EFFFFFF);
        card.setBackground(bg);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Favorites Bar is Full");
        card.addView(head);

        TextView msg = text(13, "sans-serif", 0xCCB3BAC5);
        msg.setText("All 5 favorite slots are already used. Would you like to replace one of your favorite icons with " + app.label + "?");
        msg.setLineSpacing(dp(3), 1f);
        card.addView(msg, llp(-1, -2, 0, dp(8), 0, dp(22)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);

        TextView cancelBtn = dialogActionButton("Cancel", () -> dlg.dismiss());
        TextView replaceBtn = dialogActionButton("Yes, Replace", () -> {
            dlg.dismiss();
            enterSwapUiForApp(app);
        });

        cancelBtn.setNextFocusLeftId(cancelBtn.getId());
        cancelBtn.setNextFocusRightId(replaceBtn.getId());
        cancelBtn.setNextFocusUpId(cancelBtn.getId());
        cancelBtn.setNextFocusDownId(cancelBtn.getId());

        replaceBtn.setNextFocusLeftId(cancelBtn.getId());
        replaceBtn.setNextFocusRightId(replaceBtn.getId());
        replaceBtn.setNextFocusUpId(replaceBtn.getId());
        replaceBtn.setNextFocusDownId(replaceBtn.getId());

        btnRow.addView(cancelBtn, llp(-2, -2, 0, 0, dp(10), 0));
        btnRow.addView(replaceBtn, llp(-2, -2, 0, 0, 0, 0));
        card.addView(btnRow, new LinearLayout.LayoutParams(-1, -2));

        dlg.setContentView(card, new ViewGroup.LayoutParams(dp(440), -2));
        activeDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (activeDialog == dlg) activeDialog = null;
        });
        dlg.show();
        replaceBtn.requestFocus();
    }

    private TextView dialogActionButton(String label, Runnable onClick) {
        TextView btn = text(13, "sans-serif-bold", Color.WHITE);
        btn.setId(View.generateViewId());
        btn.setText(label);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(20), dp(11), dp(20), dp(11));
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(false);
        btn.setClickable(true);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(12));
        normalBg.setColor(0x22FFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(12));
        focusBg.setColor(Color.WHITE);

        btn.setBackground(normalBg);
        btn.setOnFocusChangeListener((v, has) -> {
            btn.setBackground(has ? focusBg : normalBg);
            btn.setTextColor(has ? 0xFF111111 : Color.WHITE);
        });
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private void addAppToFavoritesFromEditor(App app) {
        if (app == null) return;
        int emptyIdx = findFirstEmptyDockSlot();
        if (emptyIdx >= 0) {
            dockSlots[emptyIdx] = app.pkg;
            grabbedDockSlot = emptyIdx;
            pendingInsertApp = null;
            pendingFocusDockSlot = emptyIdx;
            scroll.smoothScrollTo(0, 0);
            buildApps();
        } else {
            showReplaceFavoriteConfirmDialog(app);
        }
    }

    // ---------------------------------------------------------------- dock persistence

    private void loadDockSlots(Map<String, App> installedByPkg) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        Arrays.fill(dockSlots, "");
        if (sp.contains(PREF_DOCK_SLOTS)) {
            String raw = sp.getString(PREF_DOCK_SLOTS, "");
            String[] parts = raw.split("\\|", -1);
            Set<String> seen = new HashSet<>();
            for (int i = 0; i < DOCK_SLOT_COUNT && i < parts.length; i++) {
                String pkg = parts[i] != null ? parts[i].trim() : "";
                if (!pkg.isEmpty() && installedByPkg.containsKey(pkg) && seen.add(pkg)) {
                    dockSlots[i] = pkg;
                } else {
                    dockSlots[i] = "";
                }
            }
        } else {
            int idx = 0;
            Set<String> seen = new HashSet<>();
            for (String p : dockApps) {
                if (idx >= DOCK_SLOT_COUNT) break;
                if (installedByPkg.containsKey(p) && seen.add(p)) {
                    dockSlots[idx++] = p;
                }
            }
            saveDockSlots();
        }
    }

    private void saveDockSlots() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < DOCK_SLOT_COUNT; i++) {
            if (i > 0) sb.append('|');
            if (dockSlots[i] != null) sb.append(dockSlots[i]);
        }
        getSharedPreferences("tvhome_prefs", MODE_PRIVATE)
                .edit()
                .putString(PREF_DOCK_SLOTS, sb.toString())
                .apply();
    }

    // ---------------------------------------------------------------- apps

    private void buildApps() {
        PackageManager pm = getPackageManager();
        android.content.pm.ChangedPackages changed = pm.getChangedPackages(packageSeq);
        if (changed != null) packageSeq = changed.getSequenceNumber();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        Map<String, App> byPkg = new HashMap<>();
        List<ResolveInfo> activities = new ArrayList<>(pm.queryIntentActivities(q, 0));
        Intent standard = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo ri : pm.queryIntentActivities(standard, 0)) {
            boolean exists = false;
            for (ResolveInfo r : activities) {
                if (r.activityInfo.packageName.equals(ri.activityInfo.packageName)) {
                    exists = true; break;
                }
            }
            if (!exists) activities.add(ri);
        }
        for (ResolveInfo ri : activities) {
            ActivityInfo ai = ri.activityInfo;
            if (hidden.contains(ai.packageName) || byPkg.containsKey(ai.packageName)) continue;
            App a = new App();
            a.pkg = ai.packageName;
            a.label = String.valueOf(ri.loadLabel(pm));
            a.component = new ComponentName(ai.packageName, ai.name);
            Drawable banner = ai.loadBanner(pm);
            if (banner == null) banner = ai.applicationInfo.loadBanner(pm);
            a.isBanner = banner != null;
            a.art = banner != null ? banner : ri.loadIcon(pm);
            a.isArchived = isActivityArchived(pm, ai);
            a.color = sampleColor(a.pkg, a.art);
            a.isLightEdge = sampleIsLightEdge(a.pkg, a.art, a.isBanner);
            byPkg.put(a.pkg, a);
        }

        // Catch Android 15+ OS-archived apps that queryIntentActivities(..., 0) may omit
        try {
            android.content.pm.LauncherApps la =
                    (android.content.pm.LauncherApps) getSystemService(Context.LAUNCHER_APPS_SERVICE);
            if (la != null) {
                for (android.content.pm.LauncherActivityInfo lai :
                        la.getActivityList(null, android.os.Process.myUserHandle())) {
                    ComponentName cn = lai.getComponentName();
                    if (cn == null) continue;
                    String pkg = cn.getPackageName();
                    if (hidden.contains(pkg) || byPkg.containsKey(pkg)) continue;
                    App a = new App();
                    a.pkg = pkg;
                    a.label = String.valueOf(lai.getLabel());
                    a.component = cn;
                    ApplicationInfo aiInfo = lai.getApplicationInfo();
                    Drawable banner = aiInfo != null ? aiInfo.loadBanner(pm) : null;
                    a.isBanner = banner != null;
                    a.art = banner != null ? banner : lai.getIcon(0);
                    a.isArchived = isApplicationArchived(aiInfo)
                            || cn.getClassName().startsWith("com.google.android.archive.")
                            || cn.getClassName().endsWith(".ReactivateActivity");
                    a.color = sampleColor(a.pkg, a.art);
                    a.isLightEdge = sampleIsLightEdge(a.pkg, a.art, a.isBanner);
                    byPkg.put(a.pkg, a);
                }
            }
        } catch (Throwable ignored) {}

        SharedPreferences prefs = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        if (prefs.getBoolean(PREF_SHOW_GTV_HOME_APP, true) && isGoogleTvLauncherInstalled(pm)) {
            App gtvApp = new App();
            gtvApp.pkg = VIRTUAL_PKG_GOOGLE_TV_HOME;
            gtvApp.label = "Google TV Home";
            gtvApp.isBanner = true;
            gtvApp.isLightEdge = false;
            gtvApp.color = 0xFF2563EB;
            gtvApp.art = createGoogleTvHomeBannerDrawable(this);
            byPkg.put(gtvApp.pkg, gtvApp);
        }

        // Preserve uncommitted in-memory edits while in Edit/Move/Swap Mode
        if (!isEditMode) {
            loadDockSlots(byPkg);
        }
        App[] resolvedDock = new App[DOCK_SLOT_COUNT];
        App firstDockApp = null;
        for (int i = 0; i < DOCK_SLOT_COUNT; i++) {
            String pkg = dockSlots[i];
            if (pkg != null && !pkg.isEmpty() && byPkg.containsKey(pkg)) {
                resolvedDock[i] = byPkg.remove(pkg);
                if (firstDockApp == null) firstDockApp = resolvedDock[i];
            }
        }

        // ALL APPS stays strictly alphabetical (A-Z) at all times.
        restApps.clear();
        restApps.addAll(byPkg.values());
        Collections.sort(restApps, (x, y) -> x.label.compareToIgnoreCase(y.label));

        if (!isEditMode && getSharedPreferences("tvhome_prefs", MODE_PRIVATE).getBoolean(PREF_SHOW_RAM_CLEANER, true)) {
            App boostApp = new App();
            boostApp.pkg = VIRTUAL_PKG_BOOST_RAM;
            boostApp.label = "Boost RAM";
            boostApp.isBanner = true;
            boostApp.isLightEdge = false;
            boostApp.color = 0xFF10B981;
            boostApp.art = createBoostRamBannerDrawable();
            restApps.add(0, boostApp);
        }

        dockRow.removeAllViews();
        grid.removeAllViews();
        dockCards.clear();
        gridCards.clear();

        // Always render exactly 5 fixed equal-width slots so icons NEVER enlarge when < 5 apps are pinned.
        for (int i = 0; i < DOCK_SLOT_COUNT; i++) {
            View slotView = (resolvedDock[i] != null)
                    ? tile(resolvedDock[i], true, i)
                    : emptyDockSlotTile(i);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.setMargins(i == 0 ? 0 : dp(10), 0, i == DOCK_SLOT_COUNT - 1 ? 0 : dp(10), 0);
            dockRow.addView(slotView, p);
        }

        LinearLayout row = null;
        for (int i = 0; i < restApps.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(this);
                row.setClipChildren(false);
                row.setClipToPadding(false);
                grid.addView(row, llp(-1, -2, 0, 0, 0, dp(26)));
            }
            View tile = tile(restApps.get(i), false, -1);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1f);
            p.setMargins(i % cols == 0 ? 0 : dp(10), 0, i % cols == cols - 1 ? 0 : dp(10), 0);
            row.addView(tile, p);
        }
        // Pad the last row so tiles keep their width.
        if (row != null) for (int i = restApps.size() % cols; i != 0 && i < cols; i++) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, 1, 1f);
            p.setMargins(dp(10), 0, i == cols - 1 ? 0 : dp(10), 0);
            row.addView(new View(this), p);
        }
        appsLabel.setVisibility(restApps.isEmpty() ? View.GONE : View.VISIBLE);
        wireFocus();

        if (firstDockApp != null) {
            title.setText(firstDockApp.label);
            setGlow(firstDockApp.color);
        } else {
            title.setText("Favorites Bar • Click + to add an app");
            setGlow(0xFF3A3A3A);
        }

        View focusTarget = null;
        boolean explicitPendingFocus = false;
        if (pendingFocusDockSlot >= 0 && pendingFocusDockSlot < dockCards.size()) {
            focusTarget = dockCards.get(pendingFocusDockSlot);
            pendingFocusDockSlot = -1;
            explicitPendingFocus = true;
        } else if (pendingFocusGridPkg != null) {
            for (View gc : gridCards) {
                Object tag = gc.getTag();
                if (tag instanceof App && pendingFocusGridPkg.equals(((App) tag).pkg)) {
                    focusTarget = gc;
                    explicitPendingFocus = true;
                    break;
                }
            }
            pendingFocusGridPkg = null;
        }
        if (focusTarget == null) {
            focusTarget = resolveSavedFocusView();
        }
        if (focusTarget != null) {
            final View ft = focusTarget;
            final boolean preserveScroll = !explicitPendingFocus && savedScrollY > 0 && gridCards.contains(ft);
            final int keepY = savedScrollY;
            suppressFocusScroll = preserveScroll;
            try {
                ft.requestFocus();
                if (preserveScroll && scroll != null) {
                    scroll.scrollTo(0, keepY);
                }
            } finally {
                suppressFocusScroll = false;
            }
            ft.post(() -> {
                if (launchingScreensaver) return;
                suppressFocusScroll = preserveScroll;
                try {
                    ft.requestFocus();
                    if (preserveScroll && scroll != null) {
                        scroll.scrollTo(0, keepY);
                    }
                } finally {
                    suppressFocusScroll = false;
                }
            });
        }

        updateEditBannerUi();
    }

    /** A 16:9 empty dotted-line slot with a centered '+' icon for unoccupied Favorites positions. */
    private View emptyDockSlotTile(final int slotIdx) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        box.setPadding(dp(2), dp(2), dp(2), dp(2));

        FrameLayout card = new AspectFrame(this);
        card.setId(View.generateViewId());
        card.setFocusable(true);
        card.setDefaultFocusHighlightEnabled(false);
        card.setClickable(true);
        card.setTag("empty_slot_" + slotIdx);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(10));
        normalBg.setColor(0x12FFFFFF);
        normalBg.setStroke(dp(2), 0x66FFFFFF, dp(7), dp(5));

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(10));
        focusBg.setColor(0x2EFFFFFF);
        focusBg.setStroke(dp(2), 0xFFFFFFFF, dp(7), dp(5));

        card.setBackground(normalBg);

        ImageView plusIcon = new ImageView(this);
        plusIcon.setImageResource(R.drawable.ic_add);
        plusIcon.setImageTintList(ColorStateList.valueOf(0xB3FFFFFF));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER);
        card.addView(plusIcon, plp);

        box.addView(card, new LinearLayout.LayoutParams(-1, -2));

        card.setOnClickListener(v -> {
            if (isEditMode && pendingInsertApp != null) {
                dockSlots[slotIdx] = pendingInsertApp.pkg;
                saveDockSlots();
                pendingInsertApp = null;
                grabbedDockSlot = -1;
                pendingFocusDockSlot = slotIdx;
                buildApps();
            } else {
                showAppPickerForSlot(slotIdx);
            }
        });

        card.setOnFocusChangeListener((v, has) -> {
            card.setBackground(has ? focusBg : normalBg);
            plusIcon.setImageTintList(ColorStateList.valueOf(has ? Color.WHITE : 0xB3FFFFFF));
            float s = has ? 1.08f : 1f;
            v.animate().scaleX(s).scaleY(s).translationZ(has ? dp(10) : 0)
                    .setInterpolator(has ? new OvershootInterpolator(1.6f) : new DecelerateInterpolator())
                    .setDuration(has ? 260 : 180).start();
            if (!has) return;
            if (launchingScreensaver) return;
            lastFocusedId = v.getId();
            lastFocusedDockSlot = slotIdx;
            lastFocusedGridPkg = null;
            lastFocusedPillIdx = -1;
            if (isEditMode && pendingInsertApp != null) {
                title.setText("Place " + pendingInsertApp.label + " in Slot #" + (slotIdx + 1));
            } else {
                title.setText("Add App to Slot #" + (slotIdx + 1));
            }
            title.animate().alpha(1f).setDuration(200).start();
            animateGlow(0xFF3A3A3A);
            fadeGlow(1f);
            if (!suppressFocusScroll) {
                scroll.smoothScrollTo(0, 0);
                savedScrollY = 0;
            }
        });

        dockCards.add(card);
        return box;
    }

    /** A 16:9 card with the app's banner; supports long-press context menu and inline Favorites editing. */
    private View tile(App app, boolean inDock, int dockSlotIdx) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setClipChildren(false);
        box.setClipToPadding(false);

        final boolean isGrabbed = isEditMode && inDock && grabbedDockSlot == dockSlotIdx;
        final boolean isSwapTarget = isEditMode && inDock && pendingInsertApp != null;
        final boolean useDualHighlight = !isGrabbed && !isSwapTarget;

        // Focus scale wrapper (unified dual-edge ring across all cards: black inner border + crisp white outer border)
        FrameLayout focusWrap = new FrameLayout(this);
        focusWrap.setClipChildren(false);
        focusWrap.setClipToPadding(false);
        focusWrap.setPadding(dp(2), dp(2), dp(2), dp(2));
        focusWrap.setBackgroundColor(Color.TRANSPARENT);

        GradientDrawable outerRing = null;
        if (useDualHighlight) {
            outerRing = new GradientDrawable();
            outerRing.setCornerRadius(dp(12));
            outerRing.setColor(0xF5FFFFFF);
        }

        FrameLayout card = new AspectFrame(this);
        card.setId(View.generateViewId());
        card.setFocusable(true);
        card.setDefaultFocusHighlightEnabled(false);
        card.setClickable(true);
        card.setLongClickable(true);
        card.setTag(app);
        card.setClipToOutline(true);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(10));
            }
        });
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(app.isBanner ? 0xFF1C1C1E : darken(app.color, 0.45f));
        card.setBackground(bg);

        ImageView img = new ImageView(this);
        img.setImageDrawable(app.art);
        img.setAlpha(app.isArchived ? 0.78f : 1.0f);
        if (app.isBanner) {
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(img, new FrameLayout.LayoutParams(-1, -1));
        } else {
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            card.addView(img, new FrameLayout.LayoutParams(-1, -1));
            img.setPadding(dp(22), dp(14), dp(22), dp(14));
        }
        if (app.isArchived) {
            card.addView(createArchivedBadge(dp(24), dp(14)),
                    lp(dp(24), dp(24), Gravity.BOTTOM | Gravity.END, 0, 0, dp(6), dp(6)));
        }

        // Focus ring:
        // - Sky-blue while moving, warm amber while swapping
        // - Unified deep obsidian (#12151C) inside with crisp white outer border (#FFFFFF) on every app card
        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(dp(10));
        int ringColor = isGrabbed ? 0xFF8AB4F8
                : (isSwapTarget ? 0xFFFBBF24 : 0xFF12151C);
        int strokePx = dp(useDualHighlight ? 3.5f : 3f);
        ring.setStroke(strokePx, ringColor);
        if (useDualHighlight) {
            // Keep app banners clean without a gray wash overlay so the black inner / white outer ring pops cleanly
            ring.setColor(Color.TRANSPARENT);
        } else {
            ring.setOrientation(GradientDrawable.Orientation.TL_BR);
            ring.setColors(new int[]{
                    isGrabbed ? 0x388AB4F8 : 0x33FBBF24,
                    0x00FFFFFF,
                    0x00FFFFFF
            });
        }
        View shine = new View(this);
        shine.setBackground(ring);
        shine.setAlpha(isGrabbed ? 1f : 0f);
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(-1, -1);
        if (useDualHighlight) {
            // Extend 1px under the rounded clip outline so zero subpixel card edge bleeds outside the dark border
            slp.setMargins(-1, -1, -1, -1);
        }
        card.addView(shine, slp);

        // Left / Right move arrow indicators while actively moving a favorite slot
        if (isGrabbed) {
            focusWrap.setTranslationY(-dp(6));
            card.addView(moveArrowBadge("◀", dockSlotIdx > 0), lp(dp(24), dp(24), Gravity.START | Gravity.CENTER_VERTICAL, dp(6), 0, 0, 0));
            card.addView(moveArrowBadge("▶", dockSlotIdx < DOCK_SLOT_COUNT - 1), lp(dp(24), dp(24), Gravity.END | Gravity.CENTER_VERTICAL, 0, 0, dp(6), 0));
        }

        focusWrap.addView(card, new FrameLayout.LayoutParams(-1, -2));
        box.addView(focusWrap, new LinearLayout.LayoutParams(-1, -2));

        TextView label = text(11, "sans-serif-medium", Color.WHITE);
        label.setText(app.label);
        label.setSingleLine(true);
        label.setGravity(Gravity.CENTER);
        label.setAlpha(0f);
        if (!inDock) box.addView(label, llp(-1, -2, 0, dp(10), 0, 0));

        card.setOnClickListener(v -> {
            if (isEditMode) {
                if (inDock) {
                    if (pendingInsertApp != null) {
                        String oldLabel = app.label;
                        String insertedLabel = pendingInsertApp.label;
                        dockSlots[dockSlotIdx] = pendingInsertApp.pkg;
                        saveDockSlots();
                        isEditMode = false;
                        singleMoveMode = false;
                        pendingInsertApp = null;
                        preEditDockSnapshot = null;
                        grabbedDockSlot = -1;
                        pendingFocusDockSlot = dockSlotIdx;
                        Toast.makeText(this, "Replaced " + oldLabel + " with " + insertedLabel, Toast.LENGTH_SHORT).show();
                        buildApps();
                    } else if (grabbedDockSlot == dockSlotIdx) {
                        if (singleMoveMode) {
                            confirmLayoutEditor();
                            Toast.makeText(this, "Favorites updated", Toast.LENGTH_SHORT).show();
                        } else {
                            grabbedDockSlot = -1;
                            pendingFocusDockSlot = dockSlotIdx;
                            buildApps();
                        }
                    } else {
                        grabbedDockSlot = dockSlotIdx;
                        pendingFocusDockSlot = dockSlotIdx;
                        buildApps();
                    }
                } else {
                    addAppToFavoritesFromEditor(app);
                }
                return;
            }
            launchAppItem(app);
        });

        card.setOnLongClickListener(v -> {
            if (isEditMode) return true;
            showAppContextMenu(app, inDock, dockSlotIdx);
            return true;
        });

        if (isGrabbed) {
            card.setOnKeyListener((v, keyCode, event) -> {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
                    if (dockSlotIdx > 0) swapDockSlots(dockSlotIdx, dockSlotIdx - 1);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_RIGHT) {
                    if (dockSlotIdx < DOCK_SLOT_COUNT - 1) swapDockSlots(dockSlotIdx, dockSlotIdx + 1);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN) {
                    removeDockSlotToAllApps(dockSlotIdx);
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    return true;
                }
                return false;
            });
        }

        final GradientDrawable finalOuterRing = outerRing;
        card.setOnFocusChangeListener((v, has) -> {
            float s = has ? (inDock ? 1.12f : 1.1f) : 1f;
            focusWrap.animate().cancel();
            shine.animate().cancel();
            label.animate().cancel();

            // Single smooth, unified focus transition (no double gray-then-black pop or heavy overshoot bounce)
            focusWrap.animate().scaleX(s).scaleY(s).translationZ(has ? dp(8) : 0)
                    .setInterpolator(new DecelerateInterpolator(2.0f))
                    .setDuration(has ? 190 : 150).start();
            if (has || isGrabbed) {
                if (finalOuterRing != null) {
                    // Snap outer contrasting ring + inner ring cleanly together at 0ms (no double flash)
                    focusWrap.setBackground(finalOuterRing);
                    shine.setAlpha(1f);
                } else {
                    shine.animate().alpha(1f).setInterpolator(new DecelerateInterpolator()).setDuration(90).start();
                }
            } else {
                if (finalOuterRing != null) {
                    focusWrap.setBackground(null);
                }
                shine.setAlpha(0f);
            }
            label.animate().alpha(has ? 1f : 0f).translationY(has ? dp(4) : 0)
                    .setInterpolator(new DecelerateInterpolator())
                    .setDuration(160).start();
            if (!has) return;
            if (launchingScreensaver) return;
            lastFocusedId = v.getId();
            if (inDock) {
                lastFocusedDockSlot = dockSlotIdx;
                lastFocusedGridPkg = null;
                lastFocusedPillIdx = -1;
                if (isEditMode && pendingInsertApp != null) {
                    title.setText("Replace " + app.label + " with " + pendingInsertApp.label);
                } else {
                    title.setText(app.label);
                }
                title.animate().alpha(1f).setDuration(200).start();
                glowCenterY = 0.78f;
                animateGlow(app.color);
                fadeGlow(1f, false);
                if (!suppressFocusScroll) {
                    scrollHomeSmoothOrInstant(0);
                    savedScrollY = 0;
                }
                if (isGrabbed) updateEditBannerUi();
            } else {
                lastFocusedGridPkg = app.pkg;
                lastFocusedDockSlot = -1;
                lastFocusedPillIdx = -1;
                glowCenterY = 0.55f;
                animateGlow(app.color);
                fadeGlow(0.88f, true);
                title.animate().alpha(0f).setDuration(200).start();
                if (!suppressFocusScroll) {
                    scrollToRow(box);
                }
            }
        });

        (inDock ? dockCards : gridCards).add(card);
        return box;
    }

    private TextView moveArrowBadge(String glyph, boolean enabled) {
        TextView tv = text(10, "sans-serif-bold", enabled ? Color.WHITE : 0x55FFFFFF);
        tv.setText(glyph);
        tv.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(enabled ? 0xCC0D1117 : 0x550D1117);
        tv.setBackground(bg);
        return tv;
    }

    private Drawable createBoostRamBannerDrawable() {
        final Drawable boltIcon = getDrawable(R.drawable.ic_ram_boost);
        return new Drawable() {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                int w = b.width();
                int h = b.height();
                if (w <= 0 || h <= 0) return;

                bgPaint.setShader(new LinearGradient(
                        0, 0, w, h,
                        new int[]{0xFF0A2E2B, 0xFF0F514A, 0xFF0E7466},
                        null,
                        Shader.TileMode.CLAMP
                ));
                canvas.drawRect(b, bgPaint);

                float cx = w * 0.25f;
                float cy = h * 0.50f;
                float r = h * 0.26f;
                ringPaint.setColor(0x28FFFFFF);
                canvas.drawCircle(cx, cy, r, ringPaint);

                if (boltIcon != null) {
                    int ir = Math.round(r * 0.62f);
                    boltIcon.setTint(0xFF6EE7B7);
                    boltIcon.setBounds(Math.round(cx - ir), Math.round(cy - ir),
                            Math.round(cx + ir), Math.round(cy + ir));
                    boltIcon.draw(canvas);
                }

                titlePaint.setColor(Color.WHITE);
                titlePaint.setTextSize(h * 0.19f);
                titlePaint.setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD));

                subPaint.setColor(0xCCA7F3D0);
                subPaint.setTextSize(h * 0.115f);
                subPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

                float tx = w * 0.43f;
                canvas.drawText("Boost RAM", tx, cy - h * 0.02f, titlePaint);
                canvas.drawText("Free Memory", tx, cy + h * 0.16f, subPaint);
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter colorFilter) {}
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }

    static boolean isGoogleTvLauncherInstalled(PackageManager pm) {
        if (pm == null) return false;
        try {
            ApplicationInfo ai = pm.getApplicationInfo("com.google.android.apps.tv.launcherx", 0);
            return ai != null && ai.enabled;
        } catch (Exception ignored) {
            return false;
        }
    }

    static Drawable createGoogleTvHomeBannerDrawable(Context ctx) {
        final Drawable tvIcon = ctx.getDrawable(R.drawable.ic_google_tv_home);
        return new Drawable() {
            private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint titlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint subPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

            @Override
            public void draw(Canvas canvas) {
                Rect b = getBounds();
                int w = b.width();
                int h = b.height();
                if (w <= 0 || h <= 0) return;

                bgPaint.setShader(new LinearGradient(
                        0, 0, w, h,
                        new int[]{0xFF0E172A, 0xFF172B4D, 0xFF1D4ED8},
                        null,
                        Shader.TileMode.CLAMP
                ));
                canvas.drawRect(b, bgPaint);

                float cx = w * 0.22f;
                float cy = h * 0.50f;
                float r = h * 0.26f;
                ringPaint.setColor(0x28FFFFFF);
                canvas.drawCircle(cx, cy, r, ringPaint);

                if (tvIcon != null) {
                    int ir = Math.round(r * 0.62f);
                    tvIcon.setTint(0xFF93C5FD);
                    tvIcon.setBounds(Math.round(cx - ir), Math.round(cy - ir),
                            Math.round(cx + ir), Math.round(cy + ir));
                    tvIcon.draw(canvas);
                }

                titlePaint.setColor(Color.WHITE);
                titlePaint.setTextSize(h * 0.185f);
                titlePaint.setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD));

                subPaint.setColor(0xCCBFDBFE);
                subPaint.setTextSize(h * 0.11f);
                subPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));

                float tx = w * 0.39f;
                canvas.drawText("Google TV", tx, cy - h * 0.02f, titlePaint);
                canvas.drawText("Home Screen", tx, cy + h * 0.16f, subPaint);
            }

            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter colorFilter) {}
            @Override public int getOpacity() { return PixelFormat.OPAQUE; }
        };
    }

    static boolean isApplicationArchived(ApplicationInfo info) {
        if (info == null) return false;
        try {
            Object val = ApplicationInfo.class.getField("isArchived").get(info);
            if (Boolean.TRUE.equals(val)) return true;
        } catch (Throwable ignored) {}
        return info.metaData != null && info.metaData.getBoolean("com.android.vending.archive", false);
    }

    static boolean isActivityArchived(PackageManager pm, ActivityInfo ai) {
        if (ai == null) return false;
        if (ai.name != null && (ai.name.startsWith("com.google.android.archive.")
                || ai.name.endsWith(".ReactivateActivity"))) {
            return true;
        }
        if (isApplicationArchived(ai.applicationInfo)) return true;
        if (pm != null && ai.packageName != null) {
            try {
                ApplicationInfo full = pm.getApplicationInfo(ai.packageName, PackageManager.GET_META_DATA);
                if (isApplicationArchived(full)) return true;
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private View createArchivedBadge(int badgeSizePx, int iconSizePx) {
        FrameLayout badge = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(0xDE10131A);
        bg.setStroke(dp(1), 0x66FFFFFF);
        badge.setBackground(bg);
        badge.setElevation(dp(2));

        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_archived_cloud);
        icon.setColorFilter(0xF5FFFFFF);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        badge.addView(icon, new FrameLayout.LayoutParams(iconSizePx, iconSizePx, Gravity.CENTER));
        return badge;
    }

    private void launchAppItem(App app) {
        if (app == null) return;
        if (VIRTUAL_PKG_BOOST_RAM.equals(app.pkg)) {
            RemoteActions.boostRam(this);
            return;
        }
        if (VIRTUAL_PKG_GOOGLE_TV_HOME.equals(app.pkg)) {
            KeyInterceptorService.openGoogleTvHome(this);
            return;
        }
        if (app.component == null) {
            if (app.isArchived && app.pkg != null) {
                try {
                    launch(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + app.pkg))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception e) {
                    try {
                        launch(new Intent(Intent.ACTION_VIEW,
                                Uri.parse("https://play.google.com/store/apps/details?id=" + app.pkg))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                    } catch (Exception ignored) {}
                }
            }
            return;
        }
        launch(new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
    }

    /** Full-screen frosted long-press context menu matching reference layout (Move, Open, View in Play Store). */
    private void showAppContextMenu(App app, boolean inDock, int dockSlotIdx) {
        if (app == null) return;
        if (VIRTUAL_PKG_BOOST_RAM.equals(app.pkg)) {
            closeActiveMenu();
            Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
            Window win = dlg.getWindow();
            if (win != null) {
                win.setBackgroundDrawableResource(android.R.color.transparent);
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            FrameLayout backdrop = new FrameLayout(this);
            backdrop.setBackgroundColor(0xEB14171D);
            backdrop.setClickable(true);
            backdrop.setOnClickListener(v -> dlg.dismiss());

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            TextView runBtn = contextMenuPill("Run Boost RAM Now", () -> {
                dlg.dismiss();
                RemoteActions.boostRam(this);
            });
            TextView hideBtn = contextMenuPill("Hide from Apps", () -> {
                dlg.dismiss();
                getSharedPreferences("tvhome_prefs", MODE_PRIVATE).edit()
                        .putBoolean(PREF_SHOW_RAM_CLEANER, false).apply();
                Toast.makeText(this, "Hidden — re-enable anytime in Home Settings", Toast.LENGTH_SHORT).show();
                buildApps();
            });
            row.addView(runBtn, llp(dp(290), dp(48), 0, 0, 0, dp(12)));
            row.addView(hideBtn, llp(dp(290), dp(48), 0, 0, 0, 0));
            runBtn.setNextFocusDownId(hideBtn.getId());
            runBtn.setNextFocusUpId(runBtn.getId());
            hideBtn.setNextFocusUpId(runBtn.getId());
            hideBtn.setNextFocusDownId(hideBtn.getId());
            backdrop.addView(row, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            dlg.setContentView(backdrop, new ViewGroup.LayoutParams(-1, -1));
            activeDialog = dlg;
            dlg.setOnDismissListener(d -> { if (activeDialog == dlg) activeDialog = null; });
            dlg.show();
            runBtn.requestFocus();
            return;
        }
        if (VIRTUAL_PKG_GOOGLE_TV_HOME.equals(app.pkg)) {
            closeActiveMenu();
            Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
            Window win = dlg.getWindow();
            if (win != null) {
                win.setBackgroundDrawableResource(android.R.color.transparent);
                win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            }
            FrameLayout backdrop = new FrameLayout(this);
            backdrop.setBackgroundColor(0xEB14171D);
            backdrop.setClickable(true);
            backdrop.setOnClickListener(v -> dlg.dismiss());

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            TextView primaryBtn = contextMenuPill(inDock ? "Move" : "Add to Favorites", () -> {
                dlg.dismiss();
                if (inDock) {
                    startSingleDockMove(dockSlotIdx);
                } else {
                    handleAddAppToFavorites(app);
                }
            });
            TextView openBtn = contextMenuPill("Open Google TV Home", () -> {
                dlg.dismiss();
                KeyInterceptorService.openGoogleTvHome(this);
            });
            TextView secondaryBtn = contextMenuPill(inDock ? "Remove from Favorites" : "Hide from Apps", () -> {
                dlg.dismiss();
                if (inDock && dockSlotIdx >= 0 && dockSlotIdx < DOCK_SLOT_COUNT) {
                    dockSlots[dockSlotIdx] = "";
                    saveDockSlots();
                    pendingFocusDockSlot = dockSlotIdx;
                    buildApps();
                } else {
                    getSharedPreferences("tvhome_prefs", MODE_PRIVATE).edit()
                            .putBoolean(PREF_SHOW_GTV_HOME_APP, false).apply();
                    Toast.makeText(this, "Hidden — re-enable anytime in Home Settings", Toast.LENGTH_SHORT).show();
                    buildApps();
                }
            });
            row.addView(primaryBtn, llp(dp(290), dp(48), 0, 0, 0, dp(12)));
            row.addView(openBtn, llp(dp(290), dp(48), 0, 0, 0, dp(12)));
            row.addView(secondaryBtn, llp(dp(290), dp(48), 0, 0, 0, 0));
            primaryBtn.setNextFocusUpId(primaryBtn.getId());
            primaryBtn.setNextFocusDownId(openBtn.getId());
            openBtn.setNextFocusUpId(primaryBtn.getId());
            openBtn.setNextFocusDownId(secondaryBtn.getId());
            secondaryBtn.setNextFocusUpId(openBtn.getId());
            secondaryBtn.setNextFocusDownId(secondaryBtn.getId());
            backdrop.addView(row, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
            dlg.setContentView(backdrop, new ViewGroup.LayoutParams(-1, -1));
            activeDialog = dlg;
            dlg.setOnDismissListener(d -> { if (activeDialog == dlg) activeDialog = null; });
            dlg.show();
            primaryBtn.requestFocus();
            return;
        }
        closeActiveMenu();

        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        FrameLayout backdrop = new FrameLayout(this);
        backdrop.setBackgroundColor(0xEB14171D);
        backdrop.setClickable(true);
        backdrop.setOnClickListener(v -> dlg.dismiss());

        LinearLayout centerRow = new LinearLayout(this);
        centerRow.setOrientation(LinearLayout.HORIZONTAL);
        centerRow.setGravity(Gravity.CENTER_VERTICAL);
        centerRow.setClickable(true);

        // Left Column: Large 16:9 Rounded App Banner Card + Centered Name Below
        LinearLayout leftCol = new LinearLayout(this);
        leftCol.setOrientation(LinearLayout.VERTICAL);
        leftCol.setGravity(Gravity.CENTER_HORIZONTAL);

        FrameLayout previewCard = new AspectFrame(this);
        previewCard.setClipToOutline(true);
        previewCard.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(14));
            }
        });
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(app.isBanner ? 0xFF14161A : darken(app.color, 0.45f));
        previewCard.setBackground(cardBg);

        ImageView previewImg = new ImageView(this);
        previewImg.setImageDrawable(app.art);
        previewImg.setAlpha(app.isArchived ? 0.78f : 1.0f);
        if (app.isBanner) {
            previewImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
            previewCard.addView(previewImg, new FrameLayout.LayoutParams(-1, -1));
        } else {
            previewImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
            previewCard.addView(previewImg, new FrameLayout.LayoutParams(-1, -1));
            previewImg.setPadding(dp(34), dp(22), dp(34), dp(22));
        }
        if (app.isArchived) {
            previewCard.addView(createArchivedBadge(dp(30), dp(17)),
                    lp(dp(30), dp(30), Gravity.BOTTOM | Gravity.END, 0, 0, dp(8), dp(8)));
        }
        leftCol.addView(previewCard, new LinearLayout.LayoutParams(dp(280), -2));

        TextView appNameView = text(15, "sans-serif-medium", 0xF0FFFFFF);
        appNameView.setText(app.isArchived ? (app.label + " (Archived)") : app.label);
        appNameView.setGravity(Gravity.CENTER);
        appNameView.setSingleLine(true);
        appNameView.setEllipsize(TextUtils.TruncateAt.END);
        leftCol.addView(appNameView, llp(dp(280), -2, 0, dp(14), 0, 0));

        centerRow.addView(leftCol, new LinearLayout.LayoutParams(-2, -2));

        // Spacer between card and pill menu
        centerRow.addView(new View(this), new LinearLayout.LayoutParams(dp(56), dp(1)));

        // Right Column: Stacked Full-Pill Action Buttons
        // Dock apps show "Move"; All Apps show "Add to Favorites".
        LinearLayout rightCol = new LinearLayout(this);
        rightCol.setOrientation(LinearLayout.VERTICAL);

        TextView primaryBtn = contextMenuPill(inDock ? "Move" : "Add to Favorites", () -> {
            dlg.dismiss();
            if (inDock) {
                startSingleDockMove(dockSlotIdx);
            } else {
                handleAddAppToFavorites(app);
            }
        });
        TextView openBtn = contextMenuPill("Open", () -> {
            dlg.dismiss();
            launchAppItem(app);
        });
        boolean fromPlayStore = isInstalledFromPlayStore(app.pkg);
        TextView thirdBtn = fromPlayStore
                ? contextMenuPill("View in Play Store", () -> {
                    dlg.dismiss();
                    openInPlayStore(app.pkg);
                })
                : contextMenuPill("More Info", () -> {
                    dlg.dismiss();
                    openAppDetailsSettings(app.pkg);
                });
        TextView uninstallBtn = contextMenuPill("Uninstall", () -> {
            dlg.dismiss();
            uninstallAppPackage(app.pkg, app.label);
        });

        rightCol.addView(primaryBtn, llp(dp(290), dp(46), 0, 0, 0, dp(10)));
        rightCol.addView(openBtn, llp(dp(290), dp(46), 0, 0, 0, dp(10)));
        rightCol.addView(thirdBtn, llp(dp(290), dp(46), 0, 0, 0, dp(10)));
        rightCol.addView(uninstallBtn, llp(dp(290), dp(46), 0, 0, 0, 0));

        // Explicit D-Pad chaining without wrapping
        primaryBtn.setNextFocusUpId(primaryBtn.getId());
        primaryBtn.setNextFocusDownId(openBtn.getId());
        primaryBtn.setNextFocusLeftId(primaryBtn.getId());
        primaryBtn.setNextFocusRightId(primaryBtn.getId());

        openBtn.setNextFocusUpId(primaryBtn.getId());
        openBtn.setNextFocusDownId(thirdBtn.getId());
        openBtn.setNextFocusLeftId(openBtn.getId());
        openBtn.setNextFocusRightId(openBtn.getId());

        thirdBtn.setNextFocusUpId(openBtn.getId());
        thirdBtn.setNextFocusDownId(uninstallBtn.getId());
        thirdBtn.setNextFocusLeftId(thirdBtn.getId());
        thirdBtn.setNextFocusRightId(thirdBtn.getId());

        uninstallBtn.setNextFocusUpId(thirdBtn.getId());
        uninstallBtn.setNextFocusDownId(uninstallBtn.getId());
        uninstallBtn.setNextFocusLeftId(uninstallBtn.getId());
        uninstallBtn.setNextFocusRightId(uninstallBtn.getId());

        centerRow.addView(rightCol, new LinearLayout.LayoutParams(-2, -2));
        backdrop.addView(centerRow, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));

        dlg.setContentView(backdrop, new ViewGroup.LayoutParams(-1, -1));
        activeDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (activeDialog == dlg) activeDialog = null;
        });
        dlg.show();
        primaryBtn.requestFocus();
    }

    private TextView contextMenuPill(String label, Runnable onClick) {
        TextView btn = text(15, "sans-serif-medium", 0xFFE8EAED);
        btn.setId(View.generateViewId());
        btn.setText(label);
        btn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        btn.setPadding(dp(26), 0, dp(26), 0);
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(false);
        btn.setClickable(true);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(24));
        normalBg.setColor(0x1AFFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(24));
        focusBg.setColor(0xFFE8EAED);

        btn.setBackground(normalBg);
        btn.setOnFocusChangeListener((v, has) -> {
            btn.setBackground(has ? focusBg : normalBg);
            btn.setTextColor(has ? 0xFF14171D : 0xFFE8EAED);
        });
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private boolean isInstalledFromPlayStore(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            PackageManager pm = getPackageManager();
            InstallSourceInfo info = pm.getInstallSourceInfo(pkg);
            if (info != null) {
                String installer = info.getInstallingPackageName();
                if ("com.android.vending".equals(installer)
                        || "com.google.android.feedback".equals(installer)) {
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private void openAppDetailsSettings(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        try {
            Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", pkg, null));
            details.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(details);
        } catch (Exception e) {
            Toast.makeText(this, "Unable to open App Info", Toast.LENGTH_SHORT).show();
        }
    }

    private void uninstallAppPackage(String pkg, String label) {
        if (pkg == null || pkg.isEmpty()) return;
        try {
            ApplicationInfo ai = getPackageManager().getApplicationInfo(pkg, 0);
            boolean isFactorySystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            if (isFactorySystem) {
                Toast.makeText(this, (label != null ? label : "System app") + " is a system app — opening App Info", Toast.LENGTH_SHORT).show();
                openAppDetailsSettings(pkg);
                return;
            }
        } catch (Exception ignored) {}
        try {
            Intent del = new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null));
            del.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(del);
        } catch (Exception e) {
            openAppDetailsSettings(pkg);
        }
    }

    private void startHomeMediaListening() {
        MediaMonitorService.addListener(homeNotifMediaListener);
        if (homeMediaSessionManager == null) {
            homeMediaSessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        }
        if (homeMediaSessionManager != null && !homeMediaListening) {
            try {
                ComponentName listenerComp = new ComponentName(this, MediaMonitorService.class);
                homeMediaSessionManager.addOnActiveSessionsChangedListener(homeSessionsListener, listenerComp);
                homeMediaListening = true;
            } catch (SecurityException | IllegalArgumentException ignored) {}
        }
        refreshHomeNowPlaying();
    }

    private void stopHomeMediaListening() {
        MediaMonitorService.removeListener(homeNotifMediaListener);
        if (homeMediaSessionManager != null && homeMediaListening) {
            try {
                homeMediaSessionManager.removeOnActiveSessionsChangedListener(homeSessionsListener);
            } catch (Exception ignored) {}
            homeMediaListening = false;
        }
        clearHomeTrackedControllers();
    }

    private void clearHomeTrackedControllers() {
        for (MediaController mc : homeTrackedControllers) {
            try {
                mc.unregisterCallback(homeControllerCallback);
            } catch (Exception ignored) {}
        }
        homeTrackedControllers.clear();
    }

    private void refreshHomeNowPlaying() {
        if (homeMediaSessionManager == null) {
            homeMediaSessionManager = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
        }
        if (homeMediaSessionManager == null) {
            hideHomeNowPlaying();
            return;
        }
        try {
            ComponentName listenerComp = new ComponentName(this, MediaMonitorService.class);
            List<MediaController> list = homeMediaSessionManager.getActiveSessions(listenerComp);
            updateHomeNowPlaying(list);
        } catch (Exception e) {
            hideHomeNowPlaying();
        }
    }

    private void hideHomeNowPlaying() {
        homeLastMediaKey = null;
        homeLastArtUrl = null;
        if (homeNowPlayingRow != null) {
            homeNowPlayingRow.setVisibility(View.GONE);
        }
    }

    private void updateHomeNowPlaying(List<MediaController> controllers) {
        if (homeNowPlayingRow == null) return;
        clearHomeTrackedControllers();

        MediaController best = null;
        int bestPriority = -1;
        if (controllers != null) {
            for (MediaController mc : controllers) {
                if (mc == null) continue;
                try {
                    mc.registerCallback(homeControllerCallback, handler);
                    homeTrackedControllers.add(mc);
                } catch (Exception ignored) {}
                PlaybackState ps = mc.getPlaybackState();
                int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
                boolean playing = st == PlaybackState.STATE_PLAYING
                        || st == PlaybackState.STATE_BUFFERING
                        || st == PlaybackState.STATE_FAST_FORWARDING
                        || st == PlaybackState.STATE_REWINDING;
                boolean paused = st == PlaybackState.STATE_PAUSED;
                if (!playing && !paused) continue;
                MediaMetadata meta = mc.getMetadata();
                String t = meta != null ? meta.getString(MediaMetadata.METADATA_KEY_TITLE) : null;
                if (t == null || t.trim().isEmpty()) {
                    CharSequence dt = meta != null ? meta.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) : null;
                    t = dt != null ? dt.toString() : null;
                }
                if (t == null || t.trim().isEmpty()) continue;
                int prio = playing ? 2 : 1;
                if (prio > bestPriority) {
                    bestPriority = prio;
                    best = mc;
                }
            }
        }

        if (best == null) {
            hideHomeNowPlaying();
            return;
        }

        MediaMetadata meta = best.getMetadata();
        PlaybackState ps = best.getPlaybackState();
        boolean isPlaying = ps != null && (ps.getState() == PlaybackState.STATE_PLAYING
                || ps.getState() == PlaybackState.STATE_BUFFERING);

        String trackTitle = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
        if (trackTitle == null || trackTitle.trim().isEmpty()) {
            CharSequence dt = meta.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
            trackTitle = dt != null ? dt.toString() : "";
        }
        String artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (artist == null || artist.trim().isEmpty()) {
            artist = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        }
        if (artist == null || artist.trim().isEmpty()) {
            CharSequence ds = meta.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
            artist = ds != null ? ds.toString() : "";
        }

        String pkg = best.getPackageName();
        String appName = pkg;
        Drawable appIcon = null;
        try {
            PackageManager pm = getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence lbl = pm.getApplicationLabel(ai);
            if (lbl != null && lbl.length() > 0) appName = lbl.toString();
            appIcon = pm.getApplicationIcon(ai);
        } catch (Exception ignored) {}

        homeNowPlayingTitle.setText(trackTitle.trim());
        if (artist != null && !artist.trim().isEmpty()) {
            homeNowPlayingArtist.setText(artist.trim());
            homeNowPlayingArtist.setVisibility(View.VISIBLE);
        } else {
            homeNowPlayingArtist.setVisibility(View.GONE);
        }
        if (appIcon != null) {
            homeNowPlayingAppIcon.setImageDrawable(appIcon);
            homeNowPlayingAppIcon.setVisibility(View.VISIBLE);
        } else {
            homeNowPlayingAppIcon.setVisibility(View.GONE);
        }
        homeNowPlayingApp.setText((appName != null ? appName : "Music") + (isPlaying ? "  •  Playing" : "  •  Paused"));

        String mediaKey = pkg + "|" + trackTitle + "|" + (artist != null ? artist : "");
        Bitmap artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (artBmp == null) artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (artBmp == null) artBmp = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);

        String artUriStr = null;
        if (artBmp == null) {
            artUriStr = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
            if (artUriStr == null || artUriStr.isEmpty()) artUriStr = meta.getString(MediaMetadata.METADATA_KEY_ART_URI);
            if (artUriStr == null || artUriStr.isEmpty()) artUriStr = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
        }

        if (artBmp != null) {
            homeLastArtUrl = null;
            homeNowPlayingArt.setImageBitmap(artBmp);
            homeNowPlayingArt.setPadding(0, 0, 0, 0);
            homeNowPlayingArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
            homeNowPlayingArt.setColorFilter(null);
            homeNowPlayingArt.setBackgroundColor(0x22000000);
        } else if (artUriStr != null && !artUriStr.isEmpty()) {
            if (!artUriStr.equals(homeLastArtUrl) || !mediaKey.equals(homeLastMediaKey)) {
                homeLastArtUrl = artUriStr;
                setHomeNowPlayingPlaceholderArt();
                fetchHomeArtFromUri(artUriStr, mediaKey);
            }
        } else {
            homeLastArtUrl = null;
            setHomeNowPlayingPlaceholderArt();
        }
        homeLastMediaKey = mediaKey;
        homeNowPlayingRow.setVisibility(View.VISIBLE);
    }

    private void setHomeNowPlayingPlaceholderArt() {
        homeNowPlayingArt.setImageResource(R.drawable.ic_music_note);
        homeNowPlayingArt.setScaleType(ImageView.ScaleType.FIT_CENTER);
        homeNowPlayingArt.setPadding(dp(10), dp(10), dp(10), dp(10));
        homeNowPlayingArt.setColorFilter(0xCCFFFFFF);
        homeNowPlayingArt.setBackgroundColor(0x38000000);
    }

    private void fetchHomeArtFromUri(String uriStr, String expectedKey) {
        new Thread(() -> {
            Bitmap loaded = null;
            try {
                if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
                    HttpURLConnection conn = (HttpURLConnection) new URL(uriStr).openConnection();
                    conn.setConnectTimeout(4500);
                    conn.setReadTimeout(4500);
                    conn.setDoInput(true);
                    conn.connect();
                    try (InputStream is = conn.getInputStream()) {
                        loaded = BitmapFactory.decodeStream(is);
                    }
                    conn.disconnect();
                } else {
                    try (InputStream is = getContentResolver().openInputStream(Uri.parse(uriStr))) {
                        if (is != null) loaded = BitmapFactory.decodeStream(is);
                    }
                }
            } catch (Exception ignored) {}
            final Bitmap finalBmp = loaded;
            if (finalBmp != null) {
                handler.post(() -> {
                    if (expectedKey.equals(homeLastMediaKey) && homeNowPlayingArt != null) {
                        homeNowPlayingArt.setImageBitmap(finalBmp);
                        homeNowPlayingArt.setPadding(0, 0, 0, 0);
                        homeNowPlayingArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        homeNowPlayingArt.setColorFilter(null);
                        homeNowPlayingArt.setBackgroundColor(0x22000000);
                    }
                });
            }
        }).start();
    }

    private void openInPlayStore(String pkg) {
        if (pkg == null || pkg.isEmpty()) return;
        try {
            Intent market = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg));
            market.setPackage("com.android.vending");
            market.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(market);
        } catch (Exception e) {
            try {
                Intent web = new Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=" + pkg));
                web.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(web);
            } catch (Exception e2) {
                Toast.makeText(this, "App listing not available in Play Store", Toast.LENGTH_SHORT).show();
            }
        }
    }

    /** Alphabetical App Picker modal opened when clicking any empty dotted '+' slot in the Favorites Bar. */
    private void showAppPickerForSlot(final int slotIdx) {
        closeActiveMenu();

        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
        }

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(24), dp(22), dp(24), dp(20));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(0xF5181C24);
        bg.setStroke(dp(1), 0x2EFFFFFF);
        card.setBackground(bg);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Add App to Favorite Slot #" + (slotIdx + 1));
        card.addView(head);

        TextView sub = text(11, "sans-serif", 0xFF9AA0A6);
        sub.setText("Choose an app from All Apps (A–Z) to place in this dock position");
        card.addView(sub, llp(-1, -2, 0, dp(3), 0, dp(14)));

        TvScrollView sv = new TvScrollView(this);
        sv.setVerticalScrollBarEnabled(false);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list, new FrameLayout.LayoutParams(-1, -2));

        List<View> rows = new ArrayList<>();
        if (restApps.isEmpty()) {
            TextView empty = text(12, "sans-serif", 0xB3FFFFFF);
            empty.setText("All installed apps are already in your Favorites Bar.");
            empty.setPadding(dp(8), dp(12), dp(8), dp(12));
            list.addView(empty);
        } else {
            for (final App app : restApps) {
                LinearLayout row = new LinearLayout(this);
                row.setId(View.generateViewId());
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(9), dp(14), dp(9));
                row.setFocusable(true);
                row.setClickable(true);

                GradientDrawable rNorm = new GradientDrawable();
                rNorm.setCornerRadius(dp(12));
                rNorm.setColor(0x18FFFFFF);

                GradientDrawable rFocus = new GradientDrawable();
                rFocus.setCornerRadius(dp(12));
                rFocus.setColor(Color.WHITE);

                row.setBackground(rNorm);

                FrameLayout thumb = new AspectFrame(this);
                thumb.setClipToOutline(true);
                thumb.setOutlineProvider(new ViewOutlineProvider() {
                    @Override public void getOutline(View v, Outline o) {
                        o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(6));
                    }
                });
                GradientDrawable tBg = new GradientDrawable();
                tBg.setColor(app.isBanner ? 0xFF1C1C1E : darken(app.color, 0.45f));
                thumb.setBackground(tBg);

                ImageView tImg = new ImageView(this);
                tImg.setImageDrawable(app.art);
                tImg.setScaleType(app.isBanner ? ImageView.ScaleType.CENTER_CROP : ImageView.ScaleType.FIT_CENTER);
                if (!app.isBanner) tImg.setPadding(dp(6), dp(4), dp(6), dp(4));
                thumb.addView(tImg, new FrameLayout.LayoutParams(-1, -1));
                row.addView(thumb, llp(dp(56), -2, 0, 0, dp(14), 0));

                TextView nameView = text(14, "sans-serif-medium", Color.WHITE);
                nameView.setText(app.label);
                nameView.setSingleLine(true);
                nameView.setEllipsize(TextUtils.TruncateAt.END);
                row.addView(nameView, new LinearLayout.LayoutParams(0, -2, 1f));

                TextView addTag = text(11, "sans-serif-bold", 0xFF8AB4F8);
                addTag.setText("+ Add");
                row.addView(addTag, llp(-2, -2, dp(10), 0, 0, 0));

                row.setOnFocusChangeListener((v, has) -> {
                    row.setBackground(has ? rFocus : rNorm);
                    nameView.setTextColor(has ? 0xFF111111 : Color.WHITE);
                    addTag.setTextColor(has ? 0xFF1A73E8 : 0xFF8AB4F8);
                });
                row.setOnClickListener(v -> {
                    dockSlots[slotIdx] = app.pkg;
                    if (!isEditMode) {
                        saveDockSlots();
                    }
                    pendingFocusDockSlot = slotIdx;
                    dlg.dismiss();
                    buildApps();
                });

                list.addView(row, llp(-1, -2, 0, dp(3), 0, dp(3)));
                rows.add(row);
            }
        }

        // Cancel button
        TextView cancelBtn = text(12, "sans-serif-medium", Color.WHITE);
        cancelBtn.setId(View.generateViewId());
        cancelBtn.setText("Cancel");
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setPadding(0, dp(11), 0, dp(11));
        cancelBtn.setFocusable(true);
        cancelBtn.setClickable(true);
        GradientDrawable cNorm = new GradientDrawable();
        cNorm.setCornerRadius(dp(12));
        cNorm.setColor(0x22FFFFFF);
        GradientDrawable cFocus = new GradientDrawable();
        cFocus.setCornerRadius(dp(12));
        cFocus.setColor(Color.WHITE);
        cancelBtn.setBackground(cNorm);
        cancelBtn.setOnFocusChangeListener((v, has) -> {
            cancelBtn.setBackground(has ? cFocus : cNorm);
            cancelBtn.setTextColor(has ? 0xFF111111 : Color.WHITE);
        });
        cancelBtn.setOnClickListener(v -> dlg.dismiss());

        rows.add(cancelBtn);
        for (int i = 0; i < rows.size(); i++) {
            View r = rows.get(i);
            r.setNextFocusUpId(rows.get(Math.max(0, i - 1)).getId());
            r.setNextFocusDownId(rows.get(Math.min(rows.size() - 1, i + 1)).getId());
            r.setNextFocusLeftId(r.getId());
            r.setNextFocusRightId(r.getId());
        }

        card.addView(sv, new LinearLayout.LayoutParams(-1, dp(260)));
        card.addView(cancelBtn, llp(-1, -2, 0, dp(12), 0, 0));

        dlg.setContentView(card, new ViewGroup.LayoutParams(dp(450), -2));
        activeDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (activeDialog == dlg) activeDialog = null;
        });
        dlg.show();
        if (!rows.isEmpty()) rows.get(0).requestFocus();
    }

    /** Explicit D-pad targets: one row per press, ends of rows and of the top bar don't wrap. */
    private void wireFocus() {
        int d = dockCards.size(), g = gridCards.size();
        for (int i = 0; i < pills.size(); i++) {
            View p = pills.get(i);
            p.setNextFocusLeftId(i == 0 ? p.getId() : pills.get(i - 1).getId());
            p.setNextFocusRightId(i == pills.size() - 1 ? p.getId() : pills.get(i + 1).getId());
            p.setNextFocusUpId(p.getId());
            p.setNextFocusDownId(d > 0 ? dockCards.get(Math.min(d - 1, d / 2)).getId() : p.getId());
        }
        if (editDoneBtn != null) {
            editDoneBtn.setNextFocusUpId(editDoneBtn.getId());
            editDoneBtn.setNextFocusLeftId(editDoneBtn.getId());
            editDoneBtn.setNextFocusRightId(editDoneBtn.getId());
            editDoneBtn.setNextFocusDownId(d > 0 ? dockCards.get(0).getId() : editDoneBtn.getId());
        }

        int topId = isEditMode
                ? (editDoneBtn != null ? editDoneBtn.getId() : View.NO_ID)
                : (pills.isEmpty() ? View.NO_ID : pills.get(0).getId());
        for (int i = 0; i < d; i++) {
            View c = dockCards.get(i);
            c.setNextFocusUpId(topId != View.NO_ID ? topId : c.getId());
            c.setNextFocusLeftId(i == 0 ? c.getId() : dockCards.get(i - 1).getId());
            c.setNextFocusRightId(i == d - 1 ? c.getId() : dockCards.get(i + 1).getId());
            c.setNextFocusDownId(g > 0 ? gridCards.get(Math.min(i, g - 1)).getId() : c.getId());
        }
        int lastRow = (g - 1) / cols;
        for (int j = 0; j < g; j++) {
            View c = gridCards.get(j);
            int r = j / cols, col = j % cols;
            c.setNextFocusUpId(r == 0
                    ? (d > 0 ? dockCards.get(Math.min(col, d - 1)).getId() : (topId != View.NO_ID ? topId : c.getId()))
                    : gridCards.get(j - cols).getId());
            c.setNextFocusDownId(j + cols < g ? gridCards.get(j + cols).getId()
                    : r < lastRow ? gridCards.get(g - 1).getId() : c.getId());
            c.setNextFocusLeftId(col == 0 ? c.getId() : gridCards.get(j - 1).getId());
            c.setNextFocusRightId(col == cols - 1 || j == g - 1 ? c.getId() : gridCards.get(j + 1).getId());
        }
    }

    private void scrollHomeSmoothOrInstant(int targetY) {
        if (scroll == null || content == null) return;
        int max = Math.max(0, content.getHeight() - scroll.getHeight());
        int clamped = Math.max(0, Math.min(targetY, max));
        boolean disableTrans = getSharedPreferences("tvhome_prefs", MODE_PRIVATE)
                .getBoolean(PREF_DISABLE_PAGE_TRANSITIONS, false);
        long now = SystemClock.uptimeMillis();
        if ((now - lastHomeScrollMs) < 120L) {
            homeFastScrollStreak++;
        } else {
            homeFastScrollStreak = 0;
        }
        lastHomeScrollMs = now;
        boolean isFast = homeFastScrollStreak >= 3;
        if (homeScrollAnim != null) {
            homeScrollAnim.cancel();
            homeScrollAnim = null;
        }
        int curY = scroll.getScrollY();
        if (disableTrans || isFast || Math.abs(clamped - curY) <= 2) {
            scroll.scrollTo(0, clamped);
        } else {
            homeScrollAnim = ValueAnimator.ofInt(curY, clamped);
            homeScrollAnim.setDuration(240L);
            homeScrollAnim.setInterpolator(new DecelerateInterpolator(2.0f));
            homeScrollAnim.addUpdateListener(a -> scroll.scrollTo(0, (int) a.getAnimatedValue()));
            homeScrollAnim.start();
        }
    }

    private void scrollToRow(View tileBox) {
        View row = (View) tileBox.getParent();
        int y = grid.getTop() + row.getTop();
        int screenH = getResources().getDisplayMetrics().heightPixels;
        // First grid row: slide the dock band up to the top edge; later rows centre on screen.
        View band = (View) dockRow.getParent();
        int target = grid.indexOfChild(row) == 0
                ? hero.getTop() + band.getTop() + dockRow.getTop() - dp(22)
                : y - (int) (screenH * 0.42f);
        scrollHomeSmoothOrInstant(target);
    }

    // ---------------------------------------------------------------- settings & popups

    private void startAmbientMode() {
        captureCurrentFocusState();
        launchingScreensaver = true;
        RemoteActions.startAmbientMode(this);
        // Safety reset in case Ambient Mode failed to open and MainActivity stayed visible
        handler.postDelayed(() -> launchingScreensaver = false, 1500L);
    }

    private void showSettingsChoicePopup(View anchor) {
        if (inputsPopup != null) { inputsPopup.dismiss(); inputsPopup = null; }
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(12), dp(12), dp(12), dp(12));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(18));
        bg.setColor(0xF21C1C20);
        bg.setStroke(dp(1), 0x33FFFFFF);
        list.setBackground(bg);

        PopupWindow pw = new PopupWindow(list, dp(240), -2, true);
        List<TextView> rows = new ArrayList<>();

        rows.add(menuRow("⚙  TV Settings", () -> launch(new Intent(Settings.ACTION_SETTINGS))));
        rows.add(menuRow("🛠  Home Settings", this::showLauncherSettingsDialog));
        rows.add(menuRow("👤  Accounts & Profiles", () -> {
            try { launch(new Intent("android.settings.SYNC_SETTINGS")); } catch (Exception e) { launch(new Intent(Settings.ACTION_SETTINGS)); }
        }));
        rows.add(menuRow("📶  Network & Wi-Fi", () -> launch(new Intent(this, WifiSettingsActivity.class))));
        rows.add(menuRow("📱  Bluetooth & Remotes", () -> {
            try {
                Intent bIntent = new Intent();
                bIntent.setComponent(new ComponentName("com.droidlogic.android.tv.connecteddevices", "com.google.android.tv.btservices.settings.ConnectedDevicesSettingsActivity"));
                launch(bIntent);
            } catch (Exception e) {
                try {
                    Intent pIntent = new Intent();
                    pIntent.setComponent(new ComponentName("com.android.tv.settings", "com.android.tv.settings.accessories.AddAccessoryActivity"));
                    launch(pIntent);
                } catch (Exception e2) {
                    launch(new Intent(Settings.ACTION_SETTINGS));
                }
            }
        }));

        for (TextView r : rows) {
            r.setOnClickListener(v -> { pw.dismiss(); ((Runnable) v.getTag()).run(); });
            list.addView(r, new LinearLayout.LayoutParams(-1, dp(44)));
        }
        for (int i = 0; i < rows.size(); i++) {
            TextView r = rows.get(i);
            r.setNextFocusUpId(rows.get(Math.max(0, i - 1)).getId());
            r.setNextFocusDownId(rows.get(Math.min(rows.size() - 1, i + 1)).getId());
            r.setNextFocusLeftId(r.getId());
            r.setNextFocusRightId(r.getId());
        }
        if (!rows.isEmpty()) {
            rows.get(0).setOnKeyListener((v, keyCode, event) -> {
                if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                    if (event.getAction() == KeyEvent.ACTION_DOWN) {
                        pw.dismiss();
                    }
                    return true;
                }
                return false;
            });
        }
        pw.setOutsideTouchable(true);
        pw.setElevation(dp(20));
        pw.setOnDismissListener(() -> { inputsPopup = null; if (anchor != null) anchor.requestFocus(); });
        inputsPopup = pw;
        View anchorView = anchor != null ? anchor : (settingsPill != null ? settingsPill : getWindow().getDecorView());
        pw.showAsDropDown(anchorView, dp(-100), dp(10), Gravity.START);
        if (!rows.isEmpty()) rows.get(0).requestFocus();
    }

    private TextView menuRow(String text, Runnable action) {
        TextView r = text(12, "sans-serif-medium", 0xE6FFFFFF);
        r.setText(text);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(14), 0, dp(14), 0);
        r.setFocusable(true);
        r.setId(View.generateViewId());
        r.setTag(action);
        GradientDrawable h = new GradientDrawable();
        h.setCornerRadius(dp(10));
        r.setBackground(h);
        r.setOnFocusChangeListener((v, has) -> {
            h.setColor(has ? 0x33FFFFFF : 0x00000000);
            ((TextView) v).setTextColor(has ? Color.WHITE : 0xE6FFFFFF);
            v.animate().scaleX(has ? 1.03f : 1f).scaleY(has ? 1.03f : 1f).setDuration(120).start();
        });
        return r;
    }

    private void showLauncherSettingsDialog() {
        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(28), dp(24), dp(28), dp(24));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(0xF018181A);
        bg.setStroke(dp(1), 0x2EFFFFFF);
        card.setBackground(bg);

        TextView head = text(18, "sans-serif-bold", Color.WHITE);
        head.setText("🛠 Home Settings");
        card.addView(head);

        TextView sub = text(11, "sans-serif", 0x99FFFFFF);
        sub.setText("Customize your home screen and remote button actions");
        card.addView(sub, llp(-1, -2, 0, dp(4), 0, dp(18)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);

        View rowProfile = configOption("👤 Profile Button Action",
                "accounts".equals(sp.getString("profile_target", "accounts")) ? "Accounts & Profiles" : sp.getString("profile_target", "accounts"),
                () -> cycleProfileTarget(dlg));
        card.addView(rowProfile, llp(-1, -2, 0, 0, 0, dp(10)));

        View rowLiveTv = configOption("📺 Live TV Button Action",
                sp.getString("livetv_target", "com.example.iptvplayer").equals("com.example.iptvplayer") ? "IPTV Player" : sp.getString("livetv_target", "com.example.iptvplayer"),
                () -> cycleLiveTvTarget(dlg));
        card.addView(rowLiveTv, llp(-1, -2, 0, 0, 0, dp(10)));

        View rowWall = configOption("🖼 Next Nature Wallpaper", "Press OK to cycle wallpaper now", () -> {
            nextWallpaper();
            Toast.makeText(this, "Wallpaper changed", Toast.LENGTH_SHORT).show();
        });
        card.addView(rowWall, llp(-1, -2, 0, 0, 0, dp(18)));

        TextView close = text(12, "sans-serif-bold", Color.WHITE);
        close.setText("Done (Back to Home)");
        close.setGravity(Gravity.CENTER);
        close.setPadding(0, dp(12), 0, dp(12));
        close.setFocusable(true);
        GradientDrawable cbg = new GradientDrawable();
        cbg.setCornerRadius(dp(12));
        cbg.setColor(0x22FFFFFF);
        close.setBackground(cbg);
        close.setOnFocusChangeListener((v, has) -> {
            cbg.setColor(has ? 0xF2FFFFFF : 0x22FFFFFF);
            ((TextView) v).setTextColor(has ? 0xFF111111 : Color.WHITE);
        });
        close.setOnClickListener(v -> dlg.dismiss());
        card.addView(close, new LinearLayout.LayoutParams(-1, -2));

        dlg.setContentView(card, new ViewGroup.LayoutParams(dp(440), -2));
        activeDialog = dlg;
        dlg.setOnDismissListener(d -> {
            if (activeDialog == dlg) activeDialog = null;
        });
        dlg.show();
        rowProfile.requestFocus();
    }

    private View configOption(String title, String currentVal, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(14), dp(10), dp(14), dp(10));
        row.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(0x1AFFFFFF);
        row.setBackground(bg);

        TextView t = text(12, "sans-serif-bold", Color.WHITE);
        t.setText(title);
        row.addView(t);

        TextView val = text(10, "sans-serif", 0xB3FFFFFF);
        val.setText(currentVal);
        row.addView(val, llp(-1, -2, 0, dp(2), 0, 0));

        row.setOnClickListener(v -> onClick.run());
        row.setOnFocusChangeListener((v, has) -> {
            bg.setColor(has ? 0x44FFFFFF : 0x1AFFFFFF);
            bg.setStroke(has ? dp(2) : 0, has ? Color.WHITE : 0);
            v.animate().scaleX(has ? 1.02f : 1f).scaleY(has ? 1.02f : 1f).setDuration(120).start();
        });
        return row;
    }

    private void cycleProfileTarget(Dialog dlg) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String curr = sp.getString("profile_target", "accounts");
        String next = "accounts".equals(curr) ? "com.android.tv.settings" : "accounts";
        sp.edit().putString("profile_target", next).apply();
        dlg.dismiss();
        showLauncherSettingsDialog();
    }

    private void cycleLiveTvTarget(Dialog dlg) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String curr = sp.getString("livetv_target", "com.example.iptvplayer");
        String next = "com.example.iptvplayer".equals(curr) ? "com.google.android.youtube.tv" : "com.example.iptvplayer";
        sp.edit().putString("livetv_target", next).apply();
        dlg.dismiss();
        showLauncherSettingsDialog();
    }

    private void updateClock() {
        Calendar now = Calendar.getInstance();
        int h = now.get(Calendar.HOUR_OF_DAY);
        greeting.setText(h < 5 ? "GOOD NIGHT" : h < 12 ? "GOOD MORNING" : h < 17 ? "GOOD AFTERNOON" : "GOOD EVENING");
        boolean is24 = android.text.format.DateFormat.is24HourFormat(this);
        clock.setText(new SimpleDateFormat(is24 ? "H:mm" : "h:mm", Locale.getDefault()).format(now.getTime()));
        ampm.setText(is24 ? "" : (now.get(Calendar.AM_PM) == Calendar.AM ? "AM" : "PM"));
        date.setText(new SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(now.getTime()).toUpperCase(Locale.getDefault()));
    }

    private void updateWifi() {
        boolean isConnected = false;
        try {
            WifiManager wm = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
            if (wm != null && wm.getConnectionInfo() != null) {
                if (wm.getConnectionInfo().getNetworkId() != -1) isConnected = true;
            }
        } catch (SecurityException ignored) { }
        if (wifiPill instanceof ViewGroup) {
            View child = ((ViewGroup) wifiPill).getChildAt(0);
            if (child instanceof ImageView) {
                ((ImageView) child).setColorFilter(wifiPill.hasFocus() ? 0xFF111111 : (isConnected ? 0xE6FFFFFF : 0x80FFFFFF));
            }
        }
    }

    // ---------------------------------------------------------------- glow

    private void setGlow(int color) {
        glowColor = color;
        GradientDrawable g = new GradientDrawable();
        g.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        g.setGradientCenter(0.5f, glowCenterY);
        g.setGradientRadius(getResources().getDisplayMetrics().widthPixels * 0.62f);
        g.setColors(new int[]{withAlpha(color, 0.5f), withAlpha(color, 0.14f), Color.TRANSPARENT});
        glow.setBackground(g);
    }

    private void animateGlow(int to) {
        if (glowAnim != null) glowAnim.cancel();
        glowAnim = ValueAnimator.ofObject(new ArgbEvaluator(), glowColor, to);
        glowAnim.setDuration(450);
        glowAnim.addUpdateListener(a -> setGlow((int) a.getAnimatedValue()));
        glowAnim.start();
    }

    private void fadeGlow(float alpha) {
        fadeGlow(alpha, alpha < 1f);
    }

    private void fadeGlow(float alpha, boolean showGridShade) {
        glow.animate().alpha(alpha).setDuration(300).start();
        gridShade.animate().alpha(showGridShade ? 1f : 0f).setDuration(300).start();
    }

    // ---------------------------------------------------------------- wallpaper

    private ImageView wallpaperLayer() {
        ImageView v = new ImageView(this);
        v.setScaleType(ImageView.ScaleType.CENTER_CROP);
        return v;
    }

    private void applyWallpaperMode(boolean forceReload) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String mode = sp.getString(PREF_WALLPAPER_MODE, WALL_MODE_CAROUSEL);

        if (WALL_MODE_SOLID.equals(mode)) {
            handler.removeCallbacks(rotateWallpaper);
            wallpaperKeyLoaded = null;
            int solid = sp.getInt(PREF_WALLPAPER_SOLID_COLOR, DEFAULT_WALLPAPER_SOLID_COLOR);
            if (rootView != null) rootView.setBackgroundColor(solid);
            if (scrimView != null) scrimView.setAlpha(0.18f);
            if (wallFront != null) {
                wallFront.animate().cancel();
                wallFront.setImageDrawable(null);
            }
            if (wallBack != null) {
                wallBack.animate().cancel();
                wallBack.setImageDrawable(null);
            }
            return;
        }

        if (rootView != null) rootView.setBackgroundColor(Color.BLACK);
        if (scrimView != null) scrimView.setAlpha(1.0f);

        if (WALL_MODE_STATIC.equals(mode)) {
            handler.removeCallbacks(rotateWallpaper);
            String target = sp.getString(PREF_WALLPAPER_STATIC_NAME,
                    wallpapers.length > 0 ? wallpapers[0] : "01.jpg");
            String key = "static:" + target;
            if (!forceReload && key.equals(wallpaperKeyLoaded) && wallFront.getDrawable() != null) {
                return;
            }
            wallpaperKeyLoaded = key;
            new Thread(() -> {
                Bitmap bm = decodeAssetWallpaper("wallpapers/" + target);
                runOnUiThread(() -> showWallpaper(bm));
            }).start();
            return;
        }

        if (WALL_MODE_CUSTOM.equals(mode)) {
            String customPath = sp.getString(PREF_WALLPAPER_CUSTOM_PATH, "");
            if (customPath != null && !customPath.isEmpty()) {
                handler.removeCallbacks(rotateWallpaper);
                String key = "custom_uri:" + customPath;
                if (!forceReload && key.equals(wallpaperKeyLoaded) && wallFront.getDrawable() != null) {
                    return;
                }
                wallpaperKeyLoaded = key;
                final String targetUri = customPath;
                new Thread(() -> {
                    Bitmap bm = decodeCustomWallpaper(targetUri);
                    runOnUiThread(() -> {
                        if (bm != null) {
                            showWallpaper(bm);
                        } else {
                            Toast.makeText(this, "Could not load custom image — using Solid Color", Toast.LENGTH_SHORT).show();
                            applySolidFallbackWallpaper(sp, true);
                        }
                    });
                }).start();
                return;
            }
            // Scan /sdcard/Pictures/TVHome folder
            refreshCustomWallpaperFiles();
            if (!customWallFiles.isEmpty()) {
                if (customWallFiles.size() == 1) {
                    handler.removeCallbacks(rotateWallpaper);
                    File f = customWallFiles.get(0);
                    String key = "custom_file:" + f.getAbsolutePath() + ":" + f.lastModified();
                    if (!forceReload && key.equals(wallpaperKeyLoaded) && wallFront.getDrawable() != null) return;
                    wallpaperKeyLoaded = key;
                    new Thread(() -> {
                        Bitmap bm = decodeCustomWallpaper(f.getAbsolutePath());
                        runOnUiThread(() -> {
                            if (bm != null) showWallpaper(bm);
                            else applySolidFallbackWallpaper(sp, true);
                        });
                    }).start();
                } else if (forceReload || wallpaperKeyLoaded == null || !wallpaperKeyLoaded.startsWith("custom_dir:")
                        || SystemClock.elapsedRealtime() - wallChangedAt >= WALLPAPER_INTERVAL_MS) {
                    nextCustomFolderWallpaper();
                } else {
                    scheduleWallpaper(WALLPAPER_INTERVAL_MS - (SystemClock.elapsedRealtime() - wallChangedAt));
                }
                return;
            }
            applySolidFallbackWallpaper(sp, true);
            return;
        }

        // Default: Nature Carousel
        if (forceReload || wallIndex < 0 || wallpaperKeyLoaded == null || !wallpaperKeyLoaded.startsWith("carousel:")
                || SystemClock.elapsedRealtime() - wallChangedAt >= WALLPAPER_INTERVAL_MS) {
            nextWallpaper();
        } else {
            scheduleWallpaper(WALLPAPER_INTERVAL_MS - (SystemClock.elapsedRealtime() - wallChangedAt));
        }
    }

    static int countCustomFolderPhotos() {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "TVHome");
            File[] list = dir.isDirectory() ? dir.listFiles() : null;
            if (list == null) return 0;
            int count = 0;
            for (File f : list) {
                if (f == null || !f.isFile() || !f.canRead() || f.length() <= 0) continue;
                String low = f.getName().toLowerCase(Locale.ROOT);
                if (low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png") || low.endsWith(".webp")) {
                    count++;
                }
            }
            return count;
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private void applySolidFallbackWallpaper(SharedPreferences sp, boolean persistSolidMode) {
        handler.removeCallbacks(rotateWallpaper);
        wallpaperKeyLoaded = null;
        if (persistSolidMode && sp != null) {
            sp.edit()
                    .putString(PREF_WALLPAPER_MODE, WALL_MODE_SOLID)
                    .remove(PREF_WALLPAPER_CUSTOM_PATH)
                    .apply();
        }
        int solid = sp != null ? sp.getInt(PREF_WALLPAPER_SOLID_COLOR, DEFAULT_WALLPAPER_SOLID_COLOR)
                : DEFAULT_WALLPAPER_SOLID_COLOR;
        if (rootView != null) rootView.setBackgroundColor(solid);
        if (scrimView != null) scrimView.setAlpha(0.18f);
        if (wallFront != null) {
            wallFront.animate().cancel();
            wallFront.setImageDrawable(null);
        }
        if (wallBack != null) {
            wallBack.animate().cancel();
            wallBack.setImageDrawable(null);
        }
    }

    private void refreshCustomWallpaperFiles() {
        customWallFiles.clear();
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "TVHome");
            File[] list = dir.isDirectory() ? dir.listFiles() : null;
            if (list != null) {
                for (File f : list) {
                    if (f == null || !f.isFile() || !f.canRead() || f.length() <= 0) continue;
                    String low = f.getName().toLowerCase(Locale.ROOT);
                    if (low.endsWith(".jpg") || low.endsWith(".jpeg") || low.endsWith(".png") || low.endsWith(".webp")) {
                        customWallFiles.add(f);
                    }
                }
                Collections.sort(customWallFiles, (a, b) -> a.getName().compareToIgnoreCase(b.getName()));
            }
        } catch (Throwable ignored) {}
    }

    private void nextCustomFolderWallpaper() {
        handler.removeCallbacks(rotateWallpaper);
        refreshCustomWallpaperFiles();
        if (customWallFiles.isEmpty()) {
            applySolidFallbackWallpaper(getSharedPreferences("tvhome_prefs", MODE_PRIVATE), true);
            return;
        }
        customWallIndex = (customWallIndex + 1) % customWallFiles.size();
        File f = customWallFiles.get(customWallIndex);
        wallChangedAt = SystemClock.elapsedRealtime();
        wallpaperKeyLoaded = "custom_dir:" + f.getAbsolutePath();
        new Thread(() -> {
            Bitmap bm = decodeCustomWallpaper(f.getAbsolutePath());
            runOnUiThread(() -> {
                if (bm != null) showWallpaper(bm);
                else applySolidFallbackWallpaper(getSharedPreferences("tvhome_prefs", MODE_PRIVATE), true);
            });
        }).start();
        scheduleWallpaper(WALLPAPER_INTERVAL_MS);
    }

    private Bitmap decodeAssetWallpaper(String assetPath) {
        try (InputStream in = getAssets().open(assetPath)) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeStream(in, null, o);
        } catch (java.io.IOException ignored) {
            return null;
        }
    }

    private Bitmap decodeCustomWallpaper(String pathOrUri) {
        try {
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                try (InputStream is = getContentResolver().openInputStream(Uri.parse(pathOrUri))) {
                    if (is != null) BitmapFactory.decodeStream(is, null, opts);
                }
            } else {
                BitmapFactory.decodeFile(pathOrUri, opts);
            }
            int sample = 1;
            int w = opts.outWidth;
            int h = opts.outHeight;
            while (w / sample > 1920 || h / sample > 1080) {
                sample *= 2;
            }
            BitmapFactory.Options dec = new BitmapFactory.Options();
            dec.inSampleSize = sample;
            dec.inPreferredConfig = Bitmap.Config.RGB_565;
            if (pathOrUri.startsWith("content://") || pathOrUri.startsWith("file://")) {
                try (InputStream is = getContentResolver().openInputStream(Uri.parse(pathOrUri))) {
                    return is != null ? BitmapFactory.decodeStream(is, null, dec) : null;
                }
            }
            return BitmapFactory.decodeFile(pathOrUri, dec);
        } catch (Exception e) {
            return null;
        }
    }

    private void pickCustomWallpaperFile() {
        try {
            Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            pick.setType("image/*");
            pick.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
            startActivityForResult(pick, REQ_PICK_WALLPAPER);
        } catch (Exception e) {
            Toast.makeText(this, "No file picker found — place images in /sdcard/Pictures/TVHome", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_WALLPAPER && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Exception ignored) {}
            getSharedPreferences("tvhome_prefs", MODE_PRIVATE).edit()
                    .putString(PREF_WALLPAPER_MODE, WALL_MODE_CUSTOM)
                    .putString(PREF_WALLPAPER_CUSTOM_PATH, uri.toString())
                    .apply();
            applyWallpaperMode(true);
            Toast.makeText(this, "Custom wallpaper applied", Toast.LENGTH_SHORT).show();
        }
    }

    private void nextWallpaper() {
        handler.removeCallbacks(rotateWallpaper);
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String mode = sp.getString(PREF_WALLPAPER_MODE, WALL_MODE_CAROUSEL);
        if (WALL_MODE_CUSTOM.equals(mode) && sp.getString(PREF_WALLPAPER_CUSTOM_PATH, "").isEmpty()) {
            nextCustomFolderWallpaper();
            return;
        }
        if (wallpapers.length == 0) return;
        if (wallIndex < 0) wallIndex = getPreferences(MODE_PRIVATE).getInt("wallpaper", -1);
        wallIndex = (wallIndex + 1) % wallpapers.length;
        getPreferences(MODE_PRIVATE).edit().putInt("wallpaper", wallIndex).apply();
        wallChangedAt = SystemClock.elapsedRealtime();
        String name = "wallpapers/" + wallpapers[wallIndex];
        wallpaperKeyLoaded = "carousel:" + wallpapers[wallIndex];
        new Thread(() -> {
            Bitmap bm = decodeAssetWallpaper(name);
            runOnUiThread(() -> showWallpaper(bm));
        }).start();
        scheduleWallpaper(WALLPAPER_INTERVAL_MS);
    }

    private boolean firstWallpaper = true;

    private void showWallpaper(Bitmap bm) {
        if (bm == null || isDestroyed()) return;
        ImageView old = wallFront;
        wallFront = wallBack;
        wallBack = old;
        ViewGroup root = (ViewGroup) wallFront.getParent();
        root.removeView(wallFront);
        root.addView(wallFront, 1, new FrameLayout.LayoutParams(-1, -1));
        wallFront.setImageBitmap(bm);
        wallFront.setAlpha(0f);
        wallFront.animate().alpha(1f).setDuration(firstWallpaper ? 600 : 2000).withEndAction(() -> {
            wallBack.setImageDrawable(null);
        }).start();
        firstWallpaper = false;
    }

    private void scheduleWallpaper(long delay) {
        handler.removeCallbacks(rotateWallpaper);
        handler.postDelayed(rotateWallpaper, Math.max(1000, delay));
    }

    private int sampleColor(String pkg, Drawable d) {
        Integer cached = colorCache.get(pkg);
        if (cached != null) return cached;
        int color = 0xFF3A3A3A;
        try {
            Bitmap bm = Bitmap.createBitmap(24, 14, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, 24, 14);
            d.draw(c);
            float[] hsv = new float[3];
            double r = 0, g = 0, b = 0, w = 0;
            for (int y = 0; y < 14; y++) for (int x = 0; x < 24; x++) {
                int p = bm.getPixel(x, y);
                if (Color.alpha(p) < 128) continue;
                Color.colorToHSV(p, hsv);
                double weight = 0.05 + hsv[1] * hsv[2];
                r += Color.red(p) * weight; g += Color.green(p) * weight; b += Color.blue(p) * weight; w += weight;
            }
            bm.recycle();
            if (w > 0) {
                Color.colorToHSV(Color.rgb((int) (r / w), (int) (g / w), (int) (b / w)), hsv);
                if (hsv[1] > 0.12f) { hsv[1] = Math.max(hsv[1], 0.75f); hsv[2] = 0.85f; }
                else { hsv[1] = 0f; hsv[2] = 0.45f; }
                color = Color.HSVToColor(hsv);
            }
        } catch (RuntimeException ignored) { }
        colorCache.put(pkg, color);
        return color;
    }

    /**
     * Samples the outer 2px border perimeter of a banner drawable to determine whether
     * a bright white focus ring would blend in (e.g., YouTube, Netflix, Play Store, Viu).
     */
    private boolean sampleIsLightEdge(String pkg, Drawable d, boolean isBanner) {
        if (!isBanner || d == null) return false;
        Boolean cached = lightEdgeCache.get(pkg);
        if (cached != null) return cached;
        boolean light = false;
        try {
            int w = 32, h = 18;
            Bitmap bm = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(bm);
            d.setBounds(0, 0, w, h);
            d.draw(c);
            double lumSum = 0.0;
            int count = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    if (x >= 2 && x < w - 2 && y >= 2 && y < h - 2) continue;
                    int p = bm.getPixel(x, y);
                    if (Color.alpha(p) < 160) continue;
                    double lum = (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)) / 255.0;
                    lumSum += lum;
                    count++;
                }
            }
            bm.recycle();
            if (count > 0) {
                light = (lumSum / count) >= 0.62;
            }
        } catch (RuntimeException ignored) {}
        lightEdgeCache.put(pkg, light);
        return light;
    }

    // ---------------------------------------------------------------- entrance

    private void playEntrance() {
        View header = hero.getChildAt(0);
        header.setAlpha(0f);
        header.setTranslationY(-dp(12));
        header.animate().alpha(1f).translationY(0).setDuration(500).setStartDelay(80).start();
        title.setAlpha(0f);
        title.animate().alpha(1f).setDuration(500).setStartDelay(200).start();
        for (int i = 0; i < dockRow.getChildCount(); i++) {
            View t = dockRow.getChildAt(i);
            t.setAlpha(0f);
            t.setTranslationY(dp(24));
            t.animate().alpha(1f).translationY(0).setInterpolator(new DecelerateInterpolator(2f))
                    .setDuration(450).setStartDelay(160 + i * 60L).start();
        }
    }

    // ---------------------------------------------------------------- remote keys

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        resetIdleScreensaverTimer();
        int code = e.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) {
                    backPressedInside = true;
                }
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                if (!backPressedInside) {
                    // Ignore leaked ACTION_UP from dismissing screensaver or another overlay
                    return true;
                }
                backPressedInside = false;
            }
        }
        if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                if (e.getRepeatCount() == 0) {
                    centerPressedInside = true;
                }
            } else if (e.getAction() == KeyEvent.ACTION_UP) {
                if (!centerPressedInside) {
                    // Ignore orphaned ACTION_UP from dismissing screensaver or overlay so Home apps aren't clicked unintentionally
                    return true;
                }
                centerPressedInside = false;
            }
        }
        if (code == KeyEvent.KEYCODE_MENU) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                openQuickSettings(null);
            }
            return true;
        }
        String mappedTarget = getCustomTargetForKey(code);
        if (mappedTarget != null && !RemoteActions.ACTION_SYSTEM_DEFAULT.equals(mappedTarget)) {
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) {
                if (RemoteActions.ACTION_QUICK_SETTINGS.equals(mappedTarget)) {
                    openQuickSettings(null);
                } else {
                    RemoteActions.executeTarget(this, mappedTarget);
                }
            }
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    private String getCustomTargetForKey(int code) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        if (code == KeyEvent.KEYCODE_VOICE_ASSIST
                || code == KeyEvent.KEYCODE_ASSIST
                || code == KeyEvent.KEYCODE_SEARCH) {
            return sp.getString(RemoteActions.PREF_BTN_ASSISTANT, RemoteActions.DEFAULT_ASSISTANT_TARGET);
        }
        if (code == KeyEvent.KEYCODE_NOTIFICATION || code == KeyEvent.KEYCODE_SETTINGS) {
            return sp.getString(RemoteActions.PREF_BTN_SETTINGS, RemoteActions.DEFAULT_SETTINGS_TARGET);
        }
        if (code == KeyEvent.KEYCODE_PROFILE_SWITCH) {
            return sp.getString(RemoteActions.PREF_BTN_PROFILE, RemoteActions.DEFAULT_PROFILE_TARGET);
        }
        if (code == KeyEvent.KEYCODE_GUIDE) {
            return sp.getString(RemoteActions.PREF_BTN_LIVETV, RemoteActions.DEFAULT_LIVETV_TARGET);
        }
        if (code == KeyEvent.KEYCODE_BUTTON_3) {
            return sp.getString(RemoteActions.PREF_BTN_APP1, RemoteActions.DEFAULT_APP1_TARGET);
        }
        if (code == KeyEvent.KEYCODE_BUTTON_4) {
            return sp.getString(RemoteActions.PREF_BTN_APP2, RemoteActions.DEFAULT_APP2_TARGET);
        }
        if (code == KeyEvent.KEYCODE_BUTTON_9) {
            return sp.getString(RemoteActions.PREF_BTN_APP3, RemoteActions.DEFAULT_APP3_TARGET);
        }
        if (code == KeyEvent.KEYCODE_BUTTON_10) {
            return sp.getString(RemoteActions.PREF_BTN_APP4, RemoteActions.DEFAULT_APP4_TARGET);
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private boolean launch(Intent i) {
        try {
            if (!i.hasCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private boolean isInstalled(String pkg) {
        if (pkg == null || pkg.isEmpty()) return false;
        try {
            getPackageManager().getPackageInfo(pkg, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private void openPackage(String pkg) {
        Intent i = getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
        if (i == null) i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) launch(i);
    }

    private TextView text(float sp, String family, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Typeface.create(family, Typeface.NORMAL));
        t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private static FrameLayout.LayoutParams lp(int w, int h, int gravity, int l, int t, int r, int b) {
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h, gravity);
        p.setMargins(l, t, r, b);
        return p;
    }

    private static LinearLayout.LayoutParams llp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    private static int withAlpha(int c, float a) {
        return Color.argb(Math.round(a * 255), Color.red(c), Color.green(c), Color.blue(c));
    }

    private static int darken(int c, float f) {
        return Color.rgb((int) (Color.red(c) * f), (int) (Color.green(c) * f), (int) (Color.blue(c) * f));
    }

    /** 16:9 container. */
    static final class AspectFrame extends FrameLayout {
        AspectFrame(Context c) { super(c); }
        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            super.onMeasure(w, MeasureSpec.makeMeasureSpec(width * 9 / 16, MeasureSpec.EXACTLY));
        }
    }

    /** ScrollView that never auto-scrolls to the focused child; the activity scrolls it by row. */
    static final class HomeScrollView extends android.widget.ScrollView {
        HomeScrollView(Context c) { super(c); }
        @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect r) { return 0; }
    }
}
