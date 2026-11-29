package com.mihir.tvhome;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Toast;

import java.util.Locale;

public class KeyInterceptorService extends AccessibilityService {

    private static KeyInterceptorService sInstance;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastHomeRedirectMs = 0L;
    private long lastQsRedirectMs = 0L;
    private static volatile long allowGoogleTvQsUntilMs = 0L;
    private static volatile boolean googleTvQsSessionActive = false;
    private static volatile long allowGoogleTvHomeUntilMs = 0L;
    private static volatile boolean googleTvHomeSessionActive = false;
    private boolean homeLongPressTriggered = false;
    private boolean homePressedDuringDream = false;

    private volatile boolean isDreamActive = false;
    private boolean isDreamReceiverRegistered = false;

    private void updateDreamState(boolean active, String reason) {
        boolean changed = (isDreamActive != active);
        isDreamActive = active;
        if (changed) {
            android.util.Log.i("TVKey", "Dream state -> " + active + " (" + reason + ")");
            AmbientMediaBridge.onDreamStateChanged(this, active);
        }
    }

    private final BroadcastReceiver dreamStateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (Intent.ACTION_DREAMING_STARTED.equals(action)) {
                updateDreamState(true, "ACTION_DREAMING_STARTED");
            } else if (Intent.ACTION_DREAMING_STOPPED.equals(action)) {
                updateDreamState(false, "ACTION_DREAMING_STOPPED");
            }
        }
    };

    private final Runnable homeLongPressRunnable = () -> {
        homeLongPressTriggered = true;
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", Context.MODE_PRIVATE);
        String target = sp.getString(RemoteActions.PREF_BTN_HOME_LONG, RemoteActions.DEFAULT_HOME_LONG_TARGET);
        if (RemoteActions.ACTION_SYSTEM_DEFAULT.equals(target) || RemoteActions.ACTION_NONE.equals(target)) {
            if (homePressedDuringDream || isDreamCurrentlyShowing()) {
                dismissDreamNow();
            }
            return;
        }
        if (homePressedDuringDream || isDreamCurrentlyShowing()) {
            dismissDreamNow();
            handler.postDelayed(() -> dispatchConfiguredTarget(target), 200L);
        } else {
            dispatchConfiguredTarget(target);
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        sInstance = this;
        AccessibilityServiceInfo info = getServiceInfo();
        if (info == null) info = new AccessibilityServiceInfo();
        info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_WINDOWS_CHANGED;
        info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
        info.flags |= AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        info.notificationTimeout = 40;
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
        AmbientMediaBridge.init(this);
        handler.post(this::redirectIfStockHomeVisible);
        handler.postDelayed(this::redirectIfStockHomeVisible, 250);
    }

    private void redirectIfStockHomeVisible() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null && root.getPackageName() != null) {
                String pkg = root.getPackageName().toString();
                CharSequence clsCs = root.getClassName();
                String cls = clsCs != null ? clsCs.toString() : "";
                if (isDreamPackage(pkg)) {
                    updateDreamState(true, "redirectIfStockHomeVisible:" + pkg);
                } else {
                    checkAndEnforceCustomLauncher(pkg, cls, true);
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

    public static boolean isDreamCurrentlyActive() {
        KeyInterceptorService inst = sInstance;
        return inst != null && inst.isDreamCurrentlyShowing();
    }

    public static void clearGoogleTvHomeSession() {
        if (SystemClock.uptimeMillis() > allowGoogleTvHomeUntilMs) {
            googleTvHomeSessionActive = false;
            allowGoogleTvHomeUntilMs = 0L;
        }
    }

    /**
     * Opens the stock Google TV Home screen (`com.google.android.apps.tv.launcherx`) explicitly
     * from TV Home / Remote Actions, keeping a session flag active until the user presses HOME
     * or returns to TV Home so KeyInterceptorService does not immediately bounce back.
     */
    public static boolean openGoogleTvHome(Context ctx) {
        if (ctx == null) return false;
        googleTvHomeSessionActive = true;
        allowGoogleTvHomeUntilMs = SystemClock.uptimeMillis() + 6000L;
        QuickSettingsActivity.closeIfOpen();

        PackageManager pm = ctx.getPackageManager();
        try {
            ApplicationInfo ai = pm.getApplicationInfo("com.google.android.apps.tv.launcherx", 0);
            if (!ai.enabled) {
                googleTvHomeSessionActive = false;
                allowGoogleTvHomeUntilMs = 0L;
                Toast.makeText(ctx, "Google TV Home is disabled", Toast.LENGTH_SHORT).show();
                return false;
            }
        } catch (Exception e) {
            googleTvHomeSessionActive = false;
            allowGoogleTvHomeUntilMs = 0L;
            Toast.makeText(ctx, "Google TV Home is not installed", Toast.LENGTH_SHORT).show();
            return false;
        }

        Intent home = new Intent(Intent.ACTION_MAIN);
        home.addCategory(Intent.CATEGORY_HOME);
        home.setPackage("com.google.android.apps.tv.launcherx");
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            ctx.startActivity(home);
            return true;
        } catch (Exception e) {
            try {
                Intent explicit = new Intent(Intent.ACTION_MAIN);
                explicit.addCategory(Intent.CATEGORY_HOME);
                explicit.setComponent(new ComponentName(
                        "com.google.android.apps.tv.launcherx",
                        "com.google.android.apps.tv.launcherx.home.HomeActivity"));
                explicit.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
                ctx.startActivity(explicit);
                return true;
            } catch (Exception e2) {
                googleTvHomeSessionActive = false;
                allowGoogleTvHomeUntilMs = 0L;
                Toast.makeText(ctx, "Unable to open Google TV Home", Toast.LENGTH_SHORT).show();
                return false;
            }
        }
    }

    /**
     * Opens Google TV's native Quick Settings / Notification dashboard (launcherx DashboardHandler)
     * via the official AccessibilityService GLOBAL_ACTION_NOTIFICATIONS trigger.
     */
    public static boolean openGoogleTvQuickSettings() {
        KeyInterceptorService inst = sInstance;
        if (inst == null) return false;
        googleTvQsSessionActive = true;
        allowGoogleTvQsUntilMs = SystemClock.uptimeMillis() + 6000L;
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
        updateDreamState(false, "dismissDreamNow");
        performGlobalAction(GLOBAL_ACTION_BACK);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) return;
        int type = event.getEventType();
        if (type != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && type != AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            return;
        }
        CharSequence pkgCs = event.getPackageName();
        CharSequence clsCs = event.getClassName();
        if (pkgCs == null && type == AccessibilityEvent.TYPE_WINDOWS_CHANGED) {
            try {
                AccessibilityNodeInfo root = getRootInActiveWindow();
                if (root != null) {
                    pkgCs = root.getPackageName();
                    clsCs = root.getClassName();
                }
            } catch (Exception ignored) {}
        }
        if (pkgCs == null) return;
        String pkg = pkgCs.toString();
        String cls = clsCs != null ? clsCs.toString() : "";

        if (isDreamPackage(pkg) || cls.contains("DreamActivity") || cls.contains("Backdrop")) {
            updateDreamState(true, "window:" + pkg);
            return;
        }
        if (!"com.android.systemui".equals(pkg) && !isDreamTopWindow()) {
            updateDreamState(false, "window:" + pkg);
        }
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && "com.mihir.tvhome".equals(pkg)
                && cls.contains("MainActivity")
                && SystemClock.uptimeMillis() > allowGoogleTvHomeUntilMs) {
            googleTvHomeSessionActive = false;
        }
        if (!"com.google.android.apps.tv.launcherx".equals(pkg)
                && !"com.android.systemui".equals(pkg)
                && SystemClock.uptimeMillis() > allowGoogleTvQsUntilMs) {
            googleTvQsSessionActive = false;
        }

        checkAndEnforceCustomLauncher(pkg, cls, type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED);
    }

    private boolean isAllowedLauncherxScreen(String cls) {
        if (cls == null) return false;
        return cls.contains("ProfileChooser")
                || cls.contains("AccountVerification")
                || cls.contains("ProfileLock")
                || cls.contains("AppInstaller")
                || cls.contains("AddChannel")
                || cls.contains("Reauth")
                || cls.contains("EntityActivity")
                || cls.contains("ChatActivity")
                || cls.contains("BluetoothValidation");
    }

    private void checkAndEnforceCustomLauncher(String pkg, String cls, boolean isWindowState) {
        long now = SystemClock.uptimeMillis();
        if ("com.google.android.apps.tv.launcherx".equals(pkg)) {
            boolean isDashboard = cls != null && cls.contains("Dashboard");
            boolean isStockHomeCls = cls != null && (cls.contains("MainActivity")
                    || cls.contains("HomeActivity")
                    || cls.contains("LauncherActivity")
                    || cls.endsWith(".Home"));
            if (googleTvHomeSessionActive || now <= allowGoogleTvHomeUntilMs) {
                if (isDashboard) {
                    googleTvQsSessionActive = true;
                } else {
                    googleTvHomeSessionActive = true;
                }
                return;
            }
            if (isDashboard) {
                if (googleTvQsSessionActive || now <= allowGoogleTvQsUntilMs) {
                    googleTvQsSessionActive = true;
                    return;
                }
                if (now - lastQsRedirectMs > 600) {
                    lastQsRedirectMs = now;
                    android.util.Log.i("TVKey", "Redirecting unintended Google TV Quick Settings -> TV Home QS");
                    performGlobalAction(GLOBAL_ACTION_BACK);
                    handler.postDelayed(() -> openQuickSettingsFromRemote(false), 120L);
                }
                return;
            }
            if (googleTvQsSessionActive || now <= allowGoogleTvQsUntilMs) {
                if (!isStockHomeCls || !isWindowState) {
                    return;
                }
                googleTvQsSessionActive = false;
            }
            if (!isAllowedLauncherxScreen(cls) && now - lastHomeRedirectMs > 220) {
                lastHomeRedirectMs = now;
                android.util.Log.i("TVKey", "Redirecting stock home window: " + pkg + "/" + cls);
                QuickSettingsActivity.closeIfOpen();
                launchCustomHome();
            }
            return;
        }

        boolean isRecoveryHome = "com.google.android.tungsten.setupwraith".equals(pkg)
                && cls != null && cls.contains("RecoveryActivity");
        if (isRecoveryHome && now - lastHomeRedirectMs > 220) {
            lastHomeRedirectMs = now;
            android.util.Log.i("TVKey", "Redirecting SetupWraith recovery home: " + pkg + "/" + cls);
            QuickSettingsActivity.closeIfOpen();
            launchCustomHome();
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
                        googleTvHomeSessionActive = false;
                        allowGoogleTvHomeUntilMs = 0L;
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

        // 2. Intercepted customizable remote keys (Assistant, Settings, Profile, Live TV, 4 App shortcuts).
        //    If configured to ACTION_SYSTEM_DEFAULT, let the key pass through natively to the OS/OEM handler!
        String configuredTarget = getCustomTargetForKey(code);
        if (configuredTarget != null && !RemoteActions.ACTION_SYSTEM_DEFAULT.equals(configuredTarget)) {
            if (action == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                if (isDreamCurrentlyShowing()) {
                    dismissDreamNow();
                    handler.postDelayed(() -> dispatchConfiguredTarget(configuredTarget), 200L);
                } else {
                    dispatchConfiguredTarget(configuredTarget);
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
        googleTvQsSessionActive = false;
        googleTvHomeSessionActive = false;
        allowGoogleTvHomeUntilMs = 0L;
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

    private String getCustomTargetForKey(int code) {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", Context.MODE_PRIVATE);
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

    private void dispatchConfiguredTarget(String target) {
        if (target == null || target.isEmpty() || RemoteActions.ACTION_NONE.equals(target)
                || RemoteActions.ACTION_SYSTEM_DEFAULT.equals(target)) {
            return;
        }
        if (RemoteActions.ACTION_QUICK_SETTINGS.equals(target)) {
            openQuickSettingsFromRemote(true);
            return;
        }
        RemoteActions.executeTarget(this, target);
    }
}
