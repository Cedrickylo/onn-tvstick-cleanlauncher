package com.mihir.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.Locale;

public class KeyInterceptorService extends AccessibilityService {

    private static KeyInterceptorService sInstance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastHomeRedirectMs = 0L;
    private boolean homeLongPressTriggered = false;
    private boolean homePressedDuringDream = false;

    private volatile boolean isDreamActive = false;
    private boolean isDreamReceiverRegistered = false;

    private final BroadcastReceiver dreamStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_DREAMING_STARTED.equals(action)) {
                isDreamActive = true;
                android.util.Log.i("TVKey", "Dream started broadcast received");
            } else if (Intent.ACTION_DREAMING_STOPPED.equals(action)) {
                isDreamActive = false;
                android.util.Log.i("TVKey", "Dream stopped broadcast received");
            }
        }
    };

    private final Runnable homeLongPressRunnable = () -> {
        homeLongPressTriggered = true;
        if (homePressedDuringDream || isDreamCurrentlyShowing()) {
            dismissDreamNow();
            handler.postDelayed(() -> openQuickSettingsFromRemote(false), 200L);
        } else {
            openQuickSettingsFromRemote(false);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        sInstance = this;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) info = new AccessibilityServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        info.notificationTimeout = 50;
        setServiceInfo(info);

        if (!isDreamReceiverRegistered) {
            try {
                IntentFilter df = new IntentFilter();
                df.addAction(Intent.ACTION_DREAMING_STARTED);
                df.addAction(Intent.ACTION_DREAMING_STOPPED);
                registerReceiver(dreamStateReceiver, df);
                isDreamReceiverRegistered = true;
            } catch (Exception ignored) {}
        }

        // If booted into stock Google TV launcher before service connected, switch to tvhome.
        handler.postDelayed(this::redirectIfStockHomeVisible, 250);
    }

    private void redirectIfStockHomeVisible() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null) {
                String pkg = root.getPackageName().toString();
                if ("com.google.android.apps.tv.launcherx".equals(pkg)) {
                    launchCustomHome();
                } else if (isDreamPackage(pkg)) {
                    isDreamActive = true;
                }
            }
        } catch (Exception ignored) { }
    }

    @Override
    public void onDestroy() {
        if (sInstance == this) {
            sInstance = null;
        }
        if (isDreamReceiverRegistered) {
            try { unregisterReceiver(dreamStateReceiver); } catch (Exception ignored) {}
            isDreamReceiverRegistered = false;
        }
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    public static boolean sleepDevice() {
        if (sInstance != null) {
            return sInstance.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN);
        }
        return false;
    }

    /**
     * Opens Google TV's native Quick Settings / Notification dashboard (launcherx DashboardHandler)
     * via the official AccessibilityService GLOBAL_ACTION_NOTIFICATIONS trigger.
     */
    public static boolean openGoogleTvQuickSettings() {
        KeyInterceptorService inst = sInstance;
        if (inst == null) return false;
        inst.handler.postDelayed(() -> {
            try {
                boolean ok = inst.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS);
                android.util.Log.i("TVKey", "openGoogleTvQuickSettings via GLOBAL_ACTION_NOTIFICATIONS -> " + ok);
            } catch (Exception e) {
                android.util.Log.w("TVKey", "openGoogleTvQuickSettings failed", e);
            }
        }, 120L);
        return true;
    }

    private boolean isDreamPackage(String pkg) {
        if (pkg == null) return false;
        String lower = pkg.toLowerCase(Locale.ROOT);
        return lower.contains("dreamx")
                || lower.contains(".dreams.")
                || lower.endsWith(".dreams")
                || lower.contains("screensaver");
    }

    private boolean isDreamTopWindow() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null) {
                String pkg = root.getPackageName().toString();
                if (isDreamPackage(pkg)) {
                    return true;
                }
                CharSequence cls = root.getClassName();
                if (cls != null && (cls.toString().contains("Dream") || cls.toString().contains("Backdrop"))) {
                    return true;
                }
            }
        } catch (Exception ignored) {}
        return false;
    }

    private boolean isDreamCurrentlyShowing() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null) {
                String pkg = root.getPackageName().toString();
                CharSequence cls = root.getClassName();
                boolean dream = isDreamPackage(pkg)
                        || (cls != null && (cls.toString().contains("Dream") || cls.toString().contains("Backdrop")));
                if (dream) {
                    isDreamActive = true;
                    return true;
                }
                if (!"com.android.systemui".equals(pkg)) {
                    isDreamActive = false;
                    return false;
                }
            }
        } catch (Exception ignored) {}
        return isDreamActive;
    }

    private void dismissDreamNow() {
        android.util.Log.i("TVKey", "Dismissing active screensaver via GLOBAL_ACTION_BACK");
        isDreamActive = false;
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            return;
        }
        CharSequence pkgCs = event.getPackageName();
        CharSequence clsCs = event.getClassName();
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        String cls = clsCs != null ? clsCs.toString() : "";

        if (isDreamPackage(pkg) || cls.contains("DreamActivity") || cls.contains("Backdrop")) {
            isDreamActive = true;
            return;
        }
        if (!"com.android.systemui".equals(pkg)) {
            isDreamActive = false;
        }

        boolean isStockLauncherHome = "com.google.android.apps.tv.launcherx".equals(pkg)
                && (cls.contains("HomeActivity") || cls.contains("VanillaModeHomeActivity"));
        boolean isRecoveryHome = "com.google.android.tungsten.setupwraith".equals(pkg)
                && cls.contains("RecoveryActivity");

        if (isStockLauncherHome || isRecoveryHome) {
            long now = SystemClock.uptimeMillis();
            if (now - lastHomeRedirectMs > 250) {
                lastHomeRedirectMs = now;
                android.util.Log.i("TVKey", "Redirecting stock home window: " + pkg + "/" + cls);
                QuickSettingsActivity.closeIfOpen();
                launchCustomHome();
            }
        }
    }

    private void launchCustomHome() {
        Intent home = new Intent(this, MainActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        startActivity(home);
    }

    @Override
    public void onInterrupt() {}

    private boolean isDreamPassThroughKey(int code) {
        return code == KeyEvent.KEYCODE_DPAD_UP
                || code == KeyEvent.KEYCODE_DPAD_DOWN
                || code == KeyEvent.KEYCODE_DPAD_LEFT
                || code == KeyEvent.KEYCODE_DPAD_RIGHT
                || code == KeyEvent.KEYCODE_DPAD_CENTER
                || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                || code == KeyEvent.KEYCODE_BACK
                || code == KeyEvent.KEYCODE_ESCAPE
                || code == KeyEvent.KEYCODE_VOLUME_UP
                || code == KeyEvent.KEYCODE_VOLUME_DOWN
                || code == KeyEvent.KEYCODE_VOLUME_MUTE
                || code == KeyEvent.KEYCODE_POWER
                || code == KeyEvent.KEYCODE_SLEEP
                || code == KeyEvent.KEYCODE_WAKEUP
                || code == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                || code == KeyEvent.KEYCODE_MEDIA_PLAY
                || code == KeyEvent.KEYCODE_MEDIA_PAUSE
                || code == KeyEvent.KEYCODE_MEDIA_NEXT
                || code == KeyEvent.KEYCODE_MEDIA_PREVIOUS
                || code == KeyEvent.KEYCODE_MEDIA_STOP
                || code == KeyEvent.KEYCODE_MEDIA_FAST_FORWARD
                || code == KeyEvent.KEYCODE_MEDIA_REWIND;
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        int action = event.getAction();
        android.util.Log.i("TVKey", "onKeyEvent: action=" + action + " code=" + code + " dream=" + isDreamActive);

        // 1. HOME button: short tap = Home (or close screensaver keeping Home position); hold >= 500ms = Quick Settings
        if (code == KeyEvent.KEYCODE_HOME) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    homeLongPressTriggered = false;
                    homePressedDuringDream = isDreamCurrentlyShowing();
                    handler.removeCallbacks(homeLongPressRunnable);
                    long holdMs = Math.max(450L, ViewConfiguration.getLongPressTimeout());
                    handler.postDelayed(homeLongPressRunnable, holdMs);
                }
                return true;
            }
            if (action == KeyEvent.ACTION_UP) {
                handler.removeCallbacks(homeLongPressRunnable);
                boolean wasDream = homePressedDuringDream || isDreamCurrentlyShowing();
                homePressedDuringDream = false;
                if (!homeLongPressTriggered) {
                    if (wasDream) {
                        dismissDreamNow();
                        handler.postDelayed(() -> {
                            // If MainActivity was already right behind the screensaver, leave its scroll/focus untouched!
                            if (!MainActivity.isInForeground()) {
                                launchCustomHome();
                            }
                        }, 200L);
                    } else {
                        performShortHomeAction();
                    }
                }
                homeLongPressTriggered = false;
                return true;
            }
            return true;
        }

        // 2. Intercepted launcher/remote keys: YouTube, Settings, Profile, Live TV
        boolean match = (code == KeyEvent.KEYCODE_BUTTON_3
                || code == KeyEvent.KEYCODE_NOTIFICATION
                || code == KeyEvent.KEYCODE_SETTINGS
                || code == KeyEvent.KEYCODE_PROFILE_SWITCH
                || code == KeyEvent.KEYCODE_GUIDE);

        if (match) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (isDreamCurrentlyShowing()) {
                    dismissDreamNow();
                    handler.postDelayed(() -> handleKey(code), 200L);
                } else {
                    handleKey(code);
                }
            }
            return true;
        }

        // 3. While screensaver is active, pass through D-pad/OK/Back/Volume/Power/Media keys natively
        //    so Ambient Mode controls (such as DPAD_DOWN for Screensaver Settings) work as expected,
        //    while closing the screensaver when dedicated OEM app shortcut buttons are pressed.
        if (!isDreamPassThroughKey(code)
                && action == KeyEvent.ACTION_DOWN
                && event.getRepeatCount() == 0
                && isDreamCurrentlyShowing()) {
            // Dedicated OEM app buttons (Netflix, Disney+, Paramount+, Free TV, etc.):
            // Close screensaver AND pass the key through so the app launches on top in the foreground!
            dismissDreamNow();
            handler.postDelayed(() -> {
                if (isDreamTopWindow()) {
                    dismissDreamNow();
                }
            }, 280L);
            return super.onKeyEvent(event);
        }

        return super.onKeyEvent(event);
    }

    private void performShortHomeAction() {
        boolean closedQs = QuickSettingsActivity.closeIfOpen();
        if (MainActivity.isInForeground()) {
            MainActivity.handleHomeKey();
        } else if (!closedQs) {
            launchCustomHome();
        } else {
            // Quick Settings was open over either MainActivity or another app; ensure MainActivity comes to front if not behind it.
            handler.postDelayed(() -> {
                if (!MainActivity.isInForeground()) {
                    launchCustomHome();
                }
            }, 80);
        }
    }

    private void openQuickSettingsFromRemote(boolean toggleCloseIfOpen) {
        if (toggleCloseIfOpen && QuickSettingsActivity.closeIfOpen()) {
            return;
        }
        boolean onLauncher = MainActivity.isInForeground();
        Intent intent = new Intent(this, QuickSettingsActivity.class);
        intent.putExtra("from_launcher", onLauncher);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
    }

    private void handleKey(int code) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", Context.MODE_PRIVATE);

        // 1. YouTube button on remote: KEYCODE_BUTTON_3 (190)
        if (code == KeyEvent.KEYCODE_BUTTON_3) {
            RemoteActions.executeTarget(this, "com.google.android.youtube.tv");
            return;
        }

        // 2. Settings button on remote: KEYCODE_NOTIFICATION (83) or KEYCODE_SETTINGS (176)
        if (code == KeyEvent.KEYCODE_NOTIFICATION || code == KeyEvent.KEYCODE_SETTINGS) {
            openQuickSettingsFromRemote(true);
            return;
        }

        // 3. Profile button on remote: KEYCODE_PROFILE_SWITCH (288)
        if (code == KeyEvent.KEYCODE_PROFILE_SWITCH) {
            String target = sp.getString("profile_target", RemoteActions.DEFAULT_PROFILE_TARGET);
            RemoteActions.executeTarget(this, target);
            return;
        }

        // 4. Live TV button on remote: KEYCODE_GUIDE (172)
        if (code == KeyEvent.KEYCODE_GUIDE) {
            String target = sp.getString("livetv_target", RemoteActions.DEFAULT_LIVETV_TARGET);
            RemoteActions.executeTarget(this, target);
            return;
        }
    }
}
