package com.mihir.tvhome;

import android.app.ActivityManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.media.AudioManager;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Shared remote-button action resolver, memory booster & launcher helper used by
 * KeyInterceptorService, MainActivity, and QuickSettingsActivity.
 * Separates built-in TV actions from installed apps, with crisp vector icons
 * for every action and real launcher icons for every app.
 */
public final class RemoteActions {

    public static final String ACTION_SYSTEM_DEFAULT = "system_default";
    public static final String ACTION_QUICK_SETTINGS = "quick_settings";
    public static final String ACTION_GOOGLE_TV_QS = "google_tv_qs";
    public static final String ACTION_GOOGLE_TV_HOME = "google_tv_home";
    public static final String ACTION_WIFI_PANEL = "wifi_panel";
    public static final String ACTION_BLUETOOTH_PANEL = "bluetooth_panel";
    public static final String ACTION_AUDIO_OUTPUT = "audio_output";
    public static final String ACTION_SLEEP_TIMER = "sleep_timer";
    public static final String ACTION_SCREENSAVER = "screensaver";
    public static final String ACTION_BOOST_RAM = "boost_ram";
    public static final String ACTION_PLAY_PAUSE = "media_play_pause";
    public static final String ACTION_NEXT_TRACK = "media_next";
    public static final String ACTION_PREV_TRACK = "media_prev";
    public static final String ACTION_MUTE = "mute_toggle";
    public static final String ACTION_NEXT_WALLPAPER = "next_wallpaper";
    public static final String ACTION_ACCOUNTS = "accounts";
    public static final String ACTION_TV_SETTINGS = "tv_settings";
    public static final String ACTION_SLEEP_TV = "sleep_tv";
    public static final String ACTION_NONE = "none";

    // Remote button preference keys
    public static final String PREF_BTN_ASSISTANT = "btn_assistant_target";
    public static final String PREF_BTN_SETTINGS = "btn_settings_target";
    public static final String PREF_BTN_HOME_LONG = "btn_home_long_target";
    public static final String PREF_BTN_PROFILE = "profile_target";
    public static final String PREF_BTN_LIVETV = "livetv_target";
    public static final String PREF_BTN_APP1 = "btn_app1_target";
    public static final String PREF_BTN_APP2 = "btn_app2_target";
    public static final String PREF_BTN_APP3 = "btn_app3_target";
    public static final String PREF_BTN_APP4 = "btn_app4_target";

    public static final String DEFAULT_ASSISTANT_TARGET = ACTION_SYSTEM_DEFAULT;
    public static final String DEFAULT_SETTINGS_TARGET = ACTION_QUICK_SETTINGS;
    public static final String DEFAULT_HOME_LONG_TARGET = ACTION_QUICK_SETTINGS;
    public static final String DEFAULT_PROFILE_TARGET = ACTION_ACCOUNTS;
    public static final String DEFAULT_LIVETV_TARGET = "com.google.android.youtube.tvmusic";
    public static final String DEFAULT_APP1_TARGET = "com.google.android.youtube.tv";
    public static final String DEFAULT_APP2_TARGET = ACTION_SYSTEM_DEFAULT;
    public static final String DEFAULT_APP3_TARGET = ACTION_SYSTEM_DEFAULT;
    public static final String DEFAULT_APP4_TARGET = ACTION_SYSTEM_DEFAULT;

    public static final class ActionItem {
        public final String id;
        public final String label;
        public final String subtitle;
        public final boolean isApp;
        public final int iconRes;
        public final Drawable appIcon;

        public ActionItem(String id, String label, String subtitle, boolean isApp, int iconRes, Drawable appIcon) {
            this.id = id;
            this.label = label;
            this.subtitle = subtitle;
            this.isApp = isApp;
            this.iconRes = iconRes;
            this.appIcon = appIcon;
        }
    }

    private RemoteActions() {}

    public static String getAutoScreensaverLabel(int minutes) {
        if (minutes <= 0) return "Off (Disabled)";
        if (minutes == 1) return "1 Minute";
        if (minutes == 2) return "2 Minutes (Default)";
        return minutes + " Minutes";
    }

    public static String getDisplayLabel(Context ctx, String target) {
        if (ACTION_SYSTEM_DEFAULT.equals(target)) {
            return "System Default";
        }
        if (target == null || target.isEmpty() || ACTION_NONE.equals(target)) {
            return "Disabled (None)";
        }
        if (ACTION_QUICK_SETTINGS.equals(target)) return "Quick Settings";
        if (ACTION_GOOGLE_TV_QS.equals(target)) return "Google TV Panel";
        if (ACTION_GOOGLE_TV_HOME.equals(target)) return "Google TV Home";
        if (ACTION_WIFI_PANEL.equals(target)) return "Wi-Fi Panel";
        if (ACTION_BLUETOOTH_PANEL.equals(target)) return "Bluetooth Panel";
        if (ACTION_AUDIO_OUTPUT.equals(target)) return "Audio Output";
        if (ACTION_SLEEP_TIMER.equals(target)) return "Sleep Timer";
        if (ACTION_SCREENSAVER.equals(target)) return "Screensaver (Ambient Mode)";
        if (ACTION_BOOST_RAM.equals(target)) return "Boost RAM";
        if (ACTION_PLAY_PAUSE.equals(target)) return "Play / Pause Media";
        if (ACTION_NEXT_TRACK.equals(target)) return "Next Track";
        if (ACTION_PREV_TRACK.equals(target)) return "Previous Track";
        if (ACTION_MUTE.equals(target)) return "Mute / Unmute Audio";
        if (ACTION_NEXT_WALLPAPER.equals(target)) return "Next Wallpaper";
        if (ACTION_ACCOUNTS.equals(target)) return "Accounts & Profiles";
        if (ACTION_TV_SETTINGS.equals(target) || "com.android.tv.settings".equals(target) || "com.android.settings".equals(target)) {
            return "All TV Settings";
        }
        if (ACTION_SLEEP_TV.equals(target)) return "Sleep TV (Standby)";

        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(target, 0);
            CharSequence label = pm.getApplicationLabel(ai);
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (Exception ignored) {}
        return target + " (Not installed)";
    }

    public static List<ActionItem> getBuiltInActions() {
        return getBuiltInActions(false, null);
    }

    public static List<ActionItem> getBuiltInActions(boolean includeSystemDefault, String defaultHint) {
        List<ActionItem> actions = new ArrayList<>();
        if (includeSystemDefault) {
            String sub = (defaultHint != null && !defaultHint.isEmpty())
                    ? ("Keep stock remote behavior (" + defaultHint + ")")
                    : "Keep default Android TV / remote button behavior";
            actions.add(new ActionItem(ACTION_SYSTEM_DEFAULT, "System Default", sub, false, R.drawable.ic_dpad, null));
        }
        actions.add(new ActionItem(ACTION_QUICK_SETTINGS, "Quick Settings", "Open launcher control center", false, R.drawable.ic_launcher_tune, null));
        actions.add(new ActionItem(ACTION_GOOGLE_TV_QS, "Google TV Panel", "Open native Google TV quick settings", false, R.drawable.ic_gtv_quick_settings, null));
        actions.add(new ActionItem(ACTION_GOOGLE_TV_HOME, "Google TV Home", "Open stock Google TV home screen", false, R.drawable.ic_google_tv_home, null));
        actions.add(new ActionItem(ACTION_WIFI_PANEL, "Wi-Fi Panel", "Open Wi-Fi networks & status", false, R.drawable.ic_wifi, null));
        actions.add(new ActionItem(ACTION_BLUETOOTH_PANEL, "Bluetooth Panel", "Manage remotes & accessories", false, R.drawable.ic_bluetooth, null));
        actions.add(new ActionItem(ACTION_AUDIO_OUTPUT, "Audio Output", "Switch TV speakers & Bluetooth audio", false, R.drawable.ic_headphones, null));
        actions.add(new ActionItem(ACTION_SLEEP_TIMER, "Sleep Timer", "Set auto-sleep countdown", false, R.drawable.ic_sleep, null));
        actions.add(new ActionItem(ACTION_SCREENSAVER, "Screensaver", "Start Ambient Mode now", false, R.drawable.ic_screensaver, null));
        actions.add(new ActionItem(ACTION_BOOST_RAM, "Boost RAM", "Close background apps & free memory", false, R.drawable.ic_ram_boost, null));
        actions.add(new ActionItem(ACTION_PLAY_PAUSE, "Play / Pause Media", "Toggle music or video playback", false, R.drawable.ic_play, null));
        actions.add(new ActionItem(ACTION_NEXT_TRACK, "Next Track", "Skip to next song or video", false, R.drawable.ic_skip_next, null));
        actions.add(new ActionItem(ACTION_PREV_TRACK, "Previous Track", "Go back to previous track", false, R.drawable.ic_skip_previous, null));
        actions.add(new ActionItem(ACTION_MUTE, "Mute / Unmute Audio", "Toggle TV audio mute", false, R.drawable.ic_volume_off, null));
        actions.add(new ActionItem(ACTION_NEXT_WALLPAPER, "Next Wallpaper", "Cycle Home screen wallpaper", false, R.drawable.ic_wallpaper, null));
        actions.add(new ActionItem(ACTION_ACCOUNTS, "Accounts & Profiles", "Open Google TV accounts", false, R.drawable.ic_profile, null));
        actions.add(new ActionItem(ACTION_TV_SETTINGS, "All TV Settings", "Open Android TV system settings", false, R.drawable.ic_settings, null));
        actions.add(new ActionItem(ACTION_SLEEP_TV, "Sleep TV (Standby)", "Put TV to sleep immediately", false, R.drawable.ic_power, null));
        actions.add(new ActionItem(ACTION_NONE, "Disabled (None)", "Do nothing when pressed", false, R.drawable.ic_block, null));
        return actions;
    }

    public static List<ActionItem> getSelectableApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Set<String> seen = new HashSet<>();
        seen.add(ctx.getPackageName());
        seen.add("com.android.tv.settings");
        seen.add("com.android.settings");
        seen.add("com.droidlogic.tv.settings");

        List<ActionItem> appItems = new ArrayList<>();
        List<ResolveInfo> resolved = new ArrayList<>();
        try {
            resolved.addAll(pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0));
        } catch (Exception ignored) {}
        try {
            resolved.addAll(pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0));
        } catch (Exception ignored) {}

        for (ResolveInfo ri : resolved) {
            if (ri == null || ri.activityInfo == null) continue;
            ActivityInfo ai = ri.activityInfo;
            if (!seen.add(ai.packageName)) continue;
            CharSequence lbl = ri.loadLabel(pm);
            String label = (lbl != null && lbl.length() > 0) ? lbl.toString() : ai.packageName;
            Drawable icon = null;
            try {
                icon = pm.getApplicationIcon(ai.packageName);
            } catch (Exception e) {
                try { icon = ri.loadIcon(pm); } catch (Exception ignored) {}
            }
            appItems.add(new ActionItem(ai.packageName, label, ai.packageName, true, 0, icon));
        }
        Collections.sort(appItems, (a, b) -> a.label.compareToIgnoreCase(b.label));
        return appItems;
    }

    public static List<ActionItem> getSelectableActions(Context ctx) {
        List<ActionItem> items = new ArrayList<>(getBuiltInActions());
        items.addAll(getSelectableApps(ctx));
        return items;
    }

    public static void executeTarget(Context ctx, String target) {
        if (ctx == null || target == null || target.isEmpty()
                || ACTION_NONE.equals(target) || ACTION_SYSTEM_DEFAULT.equals(target)) {
            return;
        }
        if (ACTION_BOOST_RAM.equals(target)) {
            boostRam(ctx);
            return;
        }
        if (ACTION_ACCOUNTS.equals(target)) {
            try {
                Intent i = new Intent("android.settings.SYNC_SETTINGS");
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
            } catch (Exception e) {
                startSafe(ctx, new Intent(Settings.ACTION_SETTINGS));
            }
            return;
        }
        if (ACTION_TV_SETTINGS.equals(target) || "com.android.tv.settings".equals(target) || "com.android.settings".equals(target)) {
            startSafe(ctx, new Intent(Settings.ACTION_SETTINGS));
            return;
        }
        if (ACTION_QUICK_SETTINGS.equals(target)) {
            Intent i = new Intent(ctx, QuickSettingsActivity.class);
            i.putExtra("from_launcher", MainActivity.isInForeground());
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startSafe(ctx, i);
            return;
        }
        if (ACTION_GOOGLE_TV_QS.equals(target)) {
            if (!KeyInterceptorService.openGoogleTvQuickSettings()) {
                Toast.makeText(ctx, "Enable TV Home Accessibility to open Google TV Panel", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (ACTION_GOOGLE_TV_HOME.equals(target)) {
            KeyInterceptorService.openGoogleTvHome(ctx);
            return;
        }
        if (ACTION_WIFI_PANEL.equals(target)) {
            openDirectQuickSettingsPanel(ctx, "wifi");
            return;
        }
        if (ACTION_BLUETOOTH_PANEL.equals(target)) {
            openDirectQuickSettingsPanel(ctx, "bluetooth");
            return;
        }
        if (ACTION_AUDIO_OUTPUT.equals(target)) {
            openDirectQuickSettingsPanel(ctx, "audio");
            return;
        }
        if (ACTION_SLEEP_TIMER.equals(target)) {
            openDirectQuickSettingsPanel(ctx, "sleep");
            return;
        }
        if (ACTION_SCREENSAVER.equals(target)) {
            startAmbientMode(ctx);
            return;
        }
        if (ACTION_PLAY_PAUSE.equals(target)) {
            dispatchMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
            return;
        }
        if (ACTION_NEXT_TRACK.equals(target)) {
            dispatchMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_NEXT);
            return;
        }
        if (ACTION_PREV_TRACK.equals(target)) {
            dispatchMediaKey(ctx, KeyEvent.KEYCODE_MEDIA_PREVIOUS);
            return;
        }
        if (ACTION_MUTE.equals(target)) {
            try {
                AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) {
                    am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
                }
            } catch (Exception ignored) {}
            return;
        }
        if (ACTION_NEXT_WALLPAPER.equals(target)) {
            Intent wallIntent = new Intent(ctx, MainActivity.class);
            wallIntent.setAction("com.mihir.tvhome.ACTION_NEXT_WALLPAPER");
            wallIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startSafe(ctx, wallIntent);
            return;
        }
        if (ACTION_SLEEP_TV.equals(target)) {
            if (!KeyInterceptorService.sleepDevice()) {
                startAmbientMode(ctx);
            }
            return;
        }

        // Launch Android TV Leanback app first, then fall back to standard launcher intent.
        PackageManager pm = ctx.getPackageManager();
        Intent launchIntent = null;
        try {
            launchIntent = pm.getLeanbackLaunchIntentForPackage(target);
        } catch (Exception ignored) {}
        if (launchIntent == null) {
            try {
                launchIntent = pm.getLaunchIntentForPackage(target);
            } catch (Exception ignored) {}
        }
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            if (startSafe(ctx, launchIntent)) {
                return;
            }
        }
        Toast.makeText(ctx, "App not installed: " + target, Toast.LENGTH_SHORT).show();
    }

    private static void openDirectQuickSettingsPanel(Context ctx, String panelName) {
        Intent i = new Intent(ctx, QuickSettingsActivity.class);
        i.putExtra("from_launcher", MainActivity.isInForeground());
        i.putExtra("open_panel", panelName);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startSafe(ctx, i);
    }

    private static void dispatchMediaKey(Context ctx, int keyCode) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                long now = SystemClock.uptimeMillis();
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
            }
        } catch (Exception ignored) {}
    }

    /**
     * Safely terminates background cached/streaming apps to reclaim RAM on 1.5 GB TV sticks,
     * while protecting TV Home, remote/Bluetooth services, IME, and any actively playing media app.
     */
    public static void boostRam(Context ctx) {
        if (ctx == null) return;
        ActivityManager am = (ActivityManager) ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return;

        ActivityManager.MemoryInfo beforeInfo = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(beforeInfo);
        long beforeAvailMb = beforeInfo.availMem / (1024L * 1024L);

        Set<String> protectedPkgs = new HashSet<>();
        protectedPkgs.add(ctx.getPackageName());
        protectedPkgs.add("android");
        protectedPkgs.add("com.android.systemui");
        protectedPkgs.add("com.android.bluetooth");
        protectedPkgs.add("com.android.tv.settings");
        protectedPkgs.add("com.android.providers.settings");
        protectedPkgs.add("com.droidlogic.android.tv.connecteddevices");
        protectedPkgs.add("com.onn.bluetoothconnect");
        protectedPkgs.add("com.onn.updatenotification");
        protectedPkgs.add("com.gretzky.GlobalKey");
        protectedPkgs.add("com.gretzky.hwinfo");
        protectedPkgs.add("com.google.android.gms");
        protectedPkgs.add("com.google.android.gsf");
        protectedPkgs.add("com.google.android.inputmethod.latin");
        protectedPkgs.add("com.google.android.apps.tv.dreamx");
        protectedPkgs.add("com.google.android.apps.tv.launcherx");

        // Keep actively playing audio/video session alive so music does not cut out!
        try {
            MediaSessionManager msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm != null) {
                List<MediaController> sessions = msm.getActiveSessions(new ComponentName(ctx, MediaMonitorService.class));
                if (sessions != null) {
                    for (MediaController mc : sessions) {
                        if (mc == null) continue;
                        PlaybackState ps = mc.getPlaybackState();
                        int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
                        if (st == PlaybackState.STATE_PLAYING
                                || st == PlaybackState.STATE_BUFFERING
                                || st == PlaybackState.STATE_PAUSED) {
                            String mediaPkg = mc.getPackageName();
                            if (mediaPkg != null && !mediaPkg.isEmpty()) {
                                protectedPkgs.add(mediaPkg);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        PackageManager pm = ctx.getPackageManager();
        Set<String> candidates = new HashSet<>();
        try {
            List<ResolveInfo> leanback = pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
            for (ResolveInfo ri : leanback) {
                if (ri != null && ri.activityInfo != null) candidates.add(ri.activityInfo.packageName);
            }
        } catch (Exception ignored) {}
        try {
            List<ResolveInfo> standard = pm.queryIntentActivities(
                    new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
            for (ResolveInfo ri : standard) {
                if (ri != null && ri.activityInfo != null) candidates.add(ri.activityInfo.packageName);
            }
        } catch (Exception ignored) {}
        try {
            for (ApplicationInfo ai : pm.getInstalledApplications(0)) {
                if (ai == null) continue;
                boolean isPersistent = (ai.flags & ApplicationInfo.FLAG_PERSISTENT) != 0;
                boolean isCoreSystem = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                        && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
                if (!isPersistent && !isCoreSystem) {
                    candidates.add(ai.packageName);
                }
            }
        } catch (Exception ignored) {}

        int closedCount = 0;
        for (String pkg : candidates) {
            if (pkg == null || pkg.isEmpty() || protectedPkgs.contains(pkg)) continue;
            try {
                am.killBackgroundProcesses(pkg);
                closedCount++;
            } catch (Exception ignored) {}
        }

        final int targeted = closedCount;
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            ActivityManager.MemoryInfo afterInfo = new ActivityManager.MemoryInfo();
            am.getMemoryInfo(afterInfo);
            long afterAvailMb = afterInfo.availMem / (1024L * 1024L);
            long freedMb = afterAvailMb - beforeAvailMb;
            String msg;
            if (freedMb > 1) {
                msg = "Boost RAM: Freed +" + freedMb + " MB (" + afterAvailMb + " MB free)";
            } else {
                msg = "Boost RAM: Optimized " + targeted + " apps (" + afterAvailMb + " MB free)";
            }
            Toast.makeText(ctx.getApplicationContext(), msg, Toast.LENGTH_SHORT).show();
        }, 320L);
    }

    public static void startAmbientMode(Context ctx) {
        if (ctx == null) return;
        try {
            Intent intent = new Intent("com.google.android.pano.action.SLEEP");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
        } catch (Exception e) {
            try {
                Intent intent = new Intent();
                intent.setComponent(new ComponentName("com.android.tv.settings",
                        "com.android.tv.settings.device.display.daydream.DaydreamVoiceAction"));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(intent);
            } catch (Exception e2) {
                try {
                    Intent intent = new Intent("com.android.tv.settings.ambient");
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    ctx.startActivity(intent);
                } catch (Exception e3) {
                    startSafe(ctx, new Intent(Settings.ACTION_DREAM_SETTINGS));
                }
            }
        }
    }

    private static boolean startSafe(Context ctx, Intent intent) {
        try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
