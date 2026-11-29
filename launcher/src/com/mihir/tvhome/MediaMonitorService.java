package com.mihir.tvhome;

import android.app.Notification;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Lightweight NotificationListenerService enabling BOTH:
 * 1. MediaSessionManager.getActiveSessions() for the Material You Media Player popup
 * 2. TV-focused notifications inside Quick Settings (software/remote updates, Play Store installs,
 *    system/storage/hardware alerts) while hiding Google Account / sign-in / security spam.
 */
public class MediaMonitorService extends NotificationListenerService {

    public interface NotificationsListener {
        void onNotificationsChanged();
    }

    private static volatile MediaMonitorService sInstance;
    private static final Handler sMainHandler = new Handler(Looper.getMainLooper());
    private static final CopyOnWriteArrayList<NotificationsListener> sListeners = new CopyOnWriteArrayList<>();

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        sInstance = this;
        AmbientMediaBridge.init(this);
        notifyListeners();
    }

    @Override
    public void onListenerDisconnected() {
        if (sInstance == this) {
            sInstance = null;
        }
        super.onListenerDisconnected();
        notifyListeners();
    }

    @Override
    public void onDestroy() {
        if (sInstance == this) {
            sInstance = null;
        }
        super.onDestroy();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        notifyListeners();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        notifyListeners();
    }

    public static void addListener(NotificationsListener listener) {
        if (listener != null && !sListeners.contains(listener)) {
            sListeners.add(listener);
        }
    }

    public static void removeListener(NotificationsListener listener) {
        if (listener != null) {
            sListeners.remove(listener);
        }
    }

    public static boolean isConnected() {
        return sInstance != null;
    }

    private static void notifyListeners() {
        MediaMonitorService inst = sInstance;
        if (inst != null) {
            AmbientMediaBridge.onNotificationsUpdated(inst);
        }
        sMainHandler.post(() -> {
            for (NotificationsListener l : sListeners) {
                try {
                    l.onNotificationsChanged();
                } catch (Exception ignored) {}
            }
        });
    }

    /** Returns the most recent active transport/media notification for `pkg`, or null if none. */
    public static StatusBarNotification getMediaNotificationForPackage(String pkg) {
        MediaMonitorService inst = sInstance;
        if (inst == null || pkg == null || pkg.isEmpty()) return null;
        StatusBarNotification[] active;
        try {
            active = inst.getActiveNotifications();
        } catch (Exception e) {
            return null;
        }
        if (active == null) return null;
        StatusBarNotification best = null;
        for (StatusBarNotification sbn : active) {
            if (sbn == null || sbn.getNotification() == null) continue;
            if (!pkg.equals(sbn.getPackageName())) continue;
            Notification n = sbn.getNotification();
            Bundle extras = n.extras;
            String template = extras != null ? extras.getString(Notification.EXTRA_TEMPLATE) : null;
            boolean isMedia = Notification.CATEGORY_TRANSPORT.equals(n.category)
                    || (extras != null && extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) != null)
                    || (template != null && template.contains("MediaStyle"));
            if (!isMedia && (extras == null || extras.getCharSequence(Notification.EXTRA_TITLE) == null)) {
                continue;
            }
            if (best == null || sbn.getPostTime() > best.getPostTime()) {
                best = sbn;
            }
        }
        return best;
    }

    /**
     * Returns filtered TV-relevant notifications sorted newest-first.
     * Explicitly hides Google Account / sign-in / security alerts, media transport duplicates,
     * auto group summaries, empty stubs, and silent foreground-service banners.
     */
    public static List<StatusBarNotification> getFilteredNotifications() {
        List<StatusBarNotification> result = new ArrayList<>();
        MediaMonitorService inst = sInstance;
        if (inst == null) return result;

        StatusBarNotification[] active;
        try {
            active = inst.getActiveNotifications();
        } catch (Exception e) {
            return result;
        }
        if (active == null) return result;

        for (StatusBarNotification sbn : active) {
            if (sbn == null || sbn.getNotification() == null) continue;
            Notification n = sbn.getNotification();
            String pkg = sbn.getPackageName() != null ? sbn.getPackageName() : "";
            String tag = sbn.getTag() != null ? sbn.getTag() : "";
            String group = n.getGroup() != null ? n.getGroup() : "";
            String channelId = n.getChannelId() != null ? n.getChannelId() : "";
            int flags = n.flags;

            // 1. Skip group summary container shells (e.g. ranker_group)
            if ((flags & Notification.FLAG_GROUP_SUMMARY) != 0) continue;

            // 2. Skip our own launcher notifications & Android's accessibility reminder for KeyInterceptorService
            if ("com.mihir.tvhome".equals(pkg)) continue;
            if ("android".equals(pkg) && tag.contains("com.mihir.tvhome")) continue;

            Bundle extras = n.extras;

            // 3. Skip media playback notifications (shown richly in MaterialMediaPlayerView above)
            if (Notification.CATEGORY_TRANSPORT.equals(n.category)) continue;
            if (extras != null && extras.getParcelable(Notification.EXTRA_MEDIA_SESSION) != null) continue;
            String template = extras != null ? extras.getString(Notification.EXTRA_TEMPLATE) : null;
            if (template != null && template.contains("MediaStyle")) continue;
            if (channelId.toLowerCase(Locale.ROOT).contains("playback")
                    && (flags & Notification.FLAG_FOREGROUND_SERVICE) != 0) {
                continue;
            }

            // 4. Extract title & text; skip empty stubs (e.g. launcherx NotificationCenterControlChannel)
            String title = extractCharSeq(extras, Notification.EXTRA_TITLE);
            if (title.isEmpty()) title = extractCharSeq(extras, Notification.EXTRA_TITLE_BIG);
            String text = extractCharSeq(extras, Notification.EXTRA_BIG_TEXT);
            if (text.isEmpty()) text = extractCharSeq(extras, Notification.EXTRA_TEXT);
            if (text.isEmpty()) text = extractCharSeq(extras, Notification.EXTRA_SUB_TEXT);
            if (title.isEmpty() && text.isEmpty()) continue;

            // 5. Explicitly hide Google Account / sign-in / security / auth / promo notifications
            if (isGoogleAccountOrNonTvNoise(pkg, tag, channelId, group, title, text)) {
                continue;
            }

            // 6. Skip silent background foreground-service running stubs without progress or actions
            int progressMax = extras != null ? extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) : 0;
            boolean isSilentFgStub = (flags & Notification.FLAG_FOREGROUND_SERVICE) != 0
                    && !sbn.isClearable()
                    && text.isEmpty()
                    && progressMax <= 0
                    && (n.actions == null || n.actions.length == 0);
            if (isSilentFgStub) continue;

            // 7. Keep only TV-relevant notifications (updates, hardware/remote, Wi-Fi/system, Play Store, TV tools)
            if (!isTvRelevantNotification(pkg, channelId, title, text, progressMax)) {
                continue;
            }

            result.add(sbn);
        }

        Collections.sort(result, (a, b) -> Long.compare(b.getPostTime(), a.getPostTime()));
        return result;
    }

    private static boolean isGoogleAccountOrNonTvNoise(
            String pkg, String tag, String channelId, String group, String title, String text
    ) {
        String tagLow = tag.toLowerCase(Locale.ROOT);
        String chanLow = channelId.toLowerCase(Locale.ROOT);
        String grpLow = group.toLowerCase(Locale.ROOT);
        String combined = (title + " " + text).toLowerCase(Locale.ROOT);

        // Block GMS account/security/store-renderer sign-in alerts
        if (tagLow.contains("gmscore_store_renderer")
                || chanLow.contains("security_alert")
                || chanLow.contains("auth")
                || chanLow.contains("account")
                || chanLow.contains("fido")
                || chanLow.contains("signin")
                || chanLow.contains("login")
                || grpLow.contains("authgroup")
                || grpLow.contains("auth")) {
            return true;
        }

        // Block sign-in / Google account / security wording from any package
        if (combined.contains("new sign-in")
                || combined.contains("signed in to")
                || combined.contains("google account")
                || combined.contains("secure your account")
                || combined.contains("verify it's you")
                || combined.contains("security alert")
                || combined.contains("account action required")
                || combined.contains("critical security")) {
            return true;
        }

        // For Google Play Services (com.google.android.gms), allow ONLY system/OTA/TV update alerts
        if ("com.google.android.gms".equals(pkg)) {
            boolean isOtaOrSystemUpdate = chanLow.contains("ota")
                    || chanLow.contains("system_update")
                    || chanLow.contains("update")
                    || combined.contains("system update")
                    || combined.contains("software update")
                    || combined.contains("android tv")
                    || combined.contains("restart to update");
            return !isOtaOrSystemUpdate;
        }

        return false;
    }

    private static boolean isTvRelevantNotification(
            String pkg, String channelId, String title, String text, int progressMax
    ) {
        // Always allow core TV hardware, firmware, system, update, store & local-transfer packages
        if ("com.onn.updatenotification".equals(pkg)
                || "com.google.android.tv.dfuservice".equals(pkg)
                || "com.droidlogic.android.tv.connecteddevices".equals(pkg)
                || "com.android.tv.settings".equals(pkg)
                || "com.droidlogic.tv.settings".equals(pkg)
                || "com.onn.bluetoothconnect".equals(pkg)
                || "com.android.bluetooth".equals(pkg)
                || "com.android.systemui".equals(pkg)
                || "android".equals(pkg)
                || "com.android.vending".equals(pkg)
                || "com.google.android.packageinstaller".equals(pkg)
                || "com.android.providers.downloads".equals(pkg)
                || "org.localsend.localsend_app".equals(pkg)) {
            return true;
        }

        // Also allow OTA/update notifications from GMS (already vetted above) or any TV update/system keyword
        String combined = (channelId + " " + title + " " + text).toLowerCase(Locale.ROOT);
        if (progressMax > 0
                || combined.contains("update")
                || combined.contains("firmware")
                || combined.contains("remote")
                || combined.contains("wi-fi")
                || combined.contains("wifi")
                || combined.contains("storage")
                || combined.contains("usb")
                || combined.contains("hdmi")
                || combined.contains("bluetooth")
                || combined.contains("battery")
                || combined.contains("download")
                || combined.contains("install")) {
            return true;
        }

        return false;
    }

    public static boolean dismissNotification(String key) {
        MediaMonitorService inst = sInstance;
        if (inst == null || key == null) return false;
        try {
            inst.cancelNotification(key);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static void dismissAllClearable() {
        MediaMonitorService inst = sInstance;
        if (inst == null) return;
        for (StatusBarNotification sbn : getFilteredNotifications()) {
            if (sbn.isClearable()) {
                try {
                    inst.cancelNotification(sbn.getKey());
                } catch (Exception ignored) {}
            }
        }
    }

    public static String extractCharSeq(Bundle extras, String key) {
        if (extras == null || key == null) return "";
        CharSequence cs = extras.getCharSequence(key);
        return cs != null ? cs.toString().trim() : "";
    }

    /**
     * Checks active system notifications (especially Google TV's dfuservice) to detect
     * whether a remote firmware update is currently pending.
     */
    public static boolean hasPendingRemoteFirmwareUpdate() {
        MediaMonitorService inst = sInstance;
        if (inst == null) return false;
        StatusBarNotification[] active;
        try {
            active = inst.getActiveNotifications();
        } catch (Exception e) {
            return false;
        }
        if (active == null) return false;
        for (StatusBarNotification sbn : active) {
            if (sbn == null || sbn.getNotification() == null) continue;
            String pkg = sbn.getPackageName() != null ? sbn.getPackageName() : "";
            Bundle extras = sbn.getNotification().extras;
            String title = extractCharSeq(extras, Notification.EXTRA_TITLE).toLowerCase(Locale.ROOT);
            String text = extractCharSeq(extras, Notification.EXTRA_TEXT).toLowerCase(Locale.ROOT);
            String combined = title + " " + text;
            if ("com.google.android.tv.dfuservice".equals(pkg)) {
                if (combined.contains("update") || combined.contains("firmware") || combined.contains("available") || !title.isEmpty()) {
                    return true;
                }
            } else if (combined.contains("remote") && (combined.contains("update available") || combined.contains("firmware update"))) {
                return true;
            }
        }
        return false;
    }
}
