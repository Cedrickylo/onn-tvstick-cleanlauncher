package com.mihir.tvhome;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.AdaptiveIconDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Bridges active third-party music sessions (such as BitChord TV) into Google TV's
 * native Ambient Mode (`com.google.android.apps.tv.dreamx`) Now Playing widget.
 *
 * Google TV's built-in `launcherx` NowPlayingListener restricts Ambient Mode media
 * broadcasts to a SHA-256 allowlist (Spotify, YouTube Music, Cast). When a non-allowlisted
 * music app is actively playing, this bridge emits the same
 * `android.apps.tv.launcherx.coreservices.NOW_PLAYING_DATA_UPDATED` broadcast + Binder
 * bitmap protocol directly to `com.google.android.apps.tv.dreamx`.
 */
public final class AmbientMediaBridge {

    private static final String TAG = "TVAmbientBridge";
    public static final String PREF_AMBIENT_MEDIA_BRIDGE = "ambient_media_bridge";
    private static final Object DREAM_RETRY_TOKEN = new Object();

    private static final String DREAMX_PKG = "com.google.android.apps.tv.dreamx";
    private static final String BITCHORD_PKG = "com.music.bitchord.tv";
    private static final String ACTION_NOW_PLAYING_UPDATED =
            "android.apps.tv.launcherx.coreservices.NOW_PLAYING_DATA_UPDATED";

    private static final Set<String> NATIVE_ALLOWLIST_PKGS = new HashSet<>(Arrays.asList(
            "com.spotify.tv.android",
            "com.spotify.music",
            "com.google.android.youtube.tvmusic",
            "com.google.android.apps.youtube.music",
            "com.google.android.apps.mediashell"
    ));

    private static AmbientMediaBridge sInstance;

    private final Context appContext;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final MediaSessionManager mediaSessionManager;
    private final List<MediaController> trackedControllers = new ArrayList<>();
    private boolean sessionsListening = false;

    private boolean dreamActive = false;
    private boolean bridgingActive = false;
    private String activeBridgedPkg = null;
    private String lastBroadcastSignature = null;
    private String pendingArtUri = null;
    private String cachedArtUri = null;
    private Bitmap cachedArtBitmap = null;

    // Keep strong references so dreamx's background executor can transact against these Binders.
    @SuppressWarnings("FieldCanBeLocal")
    private BitmapParcelBinder lastArtBinder;
    @SuppressWarnings("FieldCanBeLocal")
    private BitmapParcelBinder lastLogoBinder;
    @SuppressWarnings("FieldCanBeLocal")
    private BitmapParcelBinder lastLogoBgBinder;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsListener =
            controllers -> handler.post(() -> onSessionsUpdated(controllers, false));

    private final MediaController.Callback controllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            handler.post(() -> syncNow(false));
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            handler.post(() -> syncNow(false));
        }

        @Override
        public void onSessionDestroyed() {
            handler.post(() -> syncNow(false));
        }
    };

    private AmbientMediaBridge(Context ctx) {
        this.appContext = ctx.getApplicationContext();
        this.mediaSessionManager =
                (MediaSessionManager) appContext.getSystemService(Context.MEDIA_SESSION_SERVICE);
    }

    public static synchronized AmbientMediaBridge getInstance(Context ctx) {
        if (sInstance == null) {
            sInstance = new AmbientMediaBridge(ctx);
        }
        return sInstance;
    }

    public static void init(Context ctx) {
        if (ctx == null) return;
        getInstance(ctx).ensureListening();
    }

    public static void syncFromPrefs(Context ctx) {
        if (ctx == null) return;
        AmbientMediaBridge bridge = getInstance(ctx);
        bridge.ensureListening();
        bridge.handler.post(() -> bridge.syncNow(true));
    }

    public static void onNotificationsUpdated(Context ctx) {
        if (ctx == null) return;
        AmbientMediaBridge bridge = getInstance(ctx);
        bridge.ensureListening();
        if (bridge.dreamActive || bridge.bridgingActive) {
            bridge.handler.post(() -> bridge.syncNow(false));
        }
    }

    public static void onDreamStateChanged(Context ctx, boolean dreaming) {
        if (ctx == null) return;
        AmbientMediaBridge bridge = getInstance(ctx);
        bridge.ensureListening();
        bridge.handler.post(() -> bridge.handleDreamStateChanged(dreaming));
    }

    public void ensureListening() {
        if (mediaSessionManager == null || sessionsListening) return;
        try {
            ComponentName listenerComp = new ComponentName(appContext, MediaMonitorService.class);
            mediaSessionManager.addOnActiveSessionsChangedListener(sessionsListener, listenerComp, handler);
            sessionsListening = true;
            syncNow(false);
        } catch (SecurityException | IllegalArgumentException e) {
            Log.d(TAG, "Waiting for NotificationListener permission to monitor sessions");
        }
    }

    private void handleDreamStateChanged(boolean dreaming) {
        handler.removeCallbacksAndMessages(DREAM_RETRY_TOKEN);
        boolean wasDream = dreamActive;
        dreamActive = dreaming;
        if (!dreaming) {
            activeBridgedPkg = null;
            return;
        }
        if (!wasDream) {
            lastBroadcastSignature = null;
        }
        // Broadcast right after dreamx registers NowPlayingUpdatesBroadcastReceiver and again after
        // launcherx responds with its allowlist-filtered `extra_is_active=false` for BitChord TV.
        syncNow(true);
        long now = SystemClock.uptimeMillis();
        long[] retryDelays = {250L, 700L, 1600L, 2800L};
        for (long delay : retryDelays) {
            handler.postAtTime(() -> { if (dreamActive) syncNow(true); }, DREAM_RETRY_TOKEN, now + delay);
        }
    }

    private void clearTrackedControllers() {
        for (MediaController mc : trackedControllers) {
            try {
                mc.unregisterCallback(controllerCallback);
            } catch (Exception ignored) {}
        }
        trackedControllers.clear();
    }

    public void syncNow(boolean forceBroadcast) {
        ensureListening();
        if (mediaSessionManager == null) return;
        try {
            ComponentName listenerComp = new ComponentName(appContext, MediaMonitorService.class);
            List<MediaController> list = mediaSessionManager.getActiveSessions(listenerComp);
            onSessionsUpdated(list, forceBroadcast);
        } catch (SecurityException | IllegalArgumentException ignored) {}
    }

    private void onSessionsUpdated(List<MediaController> controllers, boolean forceBroadcast) {
        clearTrackedControllers();

        SharedPreferences sp = appContext.getSharedPreferences("tvhome_prefs", Context.MODE_PRIVATE);
        if (!sp.getBoolean(PREF_AMBIENT_MEDIA_BRIDGE, true)) {
            if (bridgingActive) {
                bridgingActive = false;
                activeBridgedPkg = null;
                lastBroadcastSignature = null;
                sendInactiveBroadcast();
            }
            return;
        }

        if (controllers != null) {
            for (MediaController mc : controllers) {
                if (mc == null) continue;
                try {
                    mc.registerCallback(controllerCallback, handler);
                    trackedControllers.add(mc);
                } catch (Exception ignored) {}
            }
        }

        // If a Google-native allowlisted app (Spotify, YouTube Music, Cast) is actively playing,
        // let stock launcherx drive dreamx cleanly without interfering.
        if (controllers != null) {
            for (MediaController mc : controllers) {
                if (mc == null) continue;
                String pkg = mc.getPackageName();
                if (pkg != null && NATIVE_ALLOWLIST_PKGS.contains(pkg) && isControllerPlaying(mc)) {
                    bridgingActive = false;
                    activeBridgedPkg = null;
                    lastBroadcastSignature = null;
                    return;
                }
            }
        }

        MediaController best = pickBridgeController(controllers);
        if (best == null) {
            if (bridgingActive) {
                bridgingActive = false;
                activeBridgedPkg = null;
                lastBroadcastSignature = null;
                sendInactiveBroadcast();
            }
            return;
        }

        String pkg = best.getPackageName();
        activeBridgedPkg = pkg;
        bridgingActive = true;

        // Avoid waking or poking dreamx needlessly before Ambient Mode starts; dream state hooks will push immediately.
        if (!dreamActive && !forceBroadcast) {
            return;
        }

        broadcastControllerToDreamx(best, forceBroadcast);
    }

    private MediaController pickBridgeController(List<MediaController> controllers) {
        if (controllers == null || controllers.isEmpty()) return null;

        MediaController best = null;
        int bestScore = 0;
        for (MediaController mc : controllers) {
            if (mc == null) continue;
            String pkg = mc.getPackageName();
            if (pkg == null || pkg.isEmpty() || "com.android.bluetooth".equals(pkg)) continue;
            if (NATIVE_ALLOWLIST_PKGS.contains(pkg)) continue;

            boolean playing = isControllerPlaying(mc);
            boolean paused = isControllerPaused(mc);
            boolean keepPausedDuringDream = dreamActive && bridgingActive && pkg.equals(activeBridgedPkg) && paused;
            if (!playing && !keepPausedDuringDream) continue;

            String title = resolveSongTitle(mc, pkg);
            if (title.isEmpty()) continue;

            int score = 0;
            if (BITCHORD_PKG.equals(pkg)) {
                score = playing ? 100 : 80;
            } else {
                score = playing ? 50 : 20;
            }
            if (score > bestScore) {
                bestScore = score;
                best = mc;
            }
        }
        return best;
    }

    private static boolean isControllerPlaying(MediaController mc) {
        PlaybackState ps = mc.getPlaybackState();
        int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
        return st == PlaybackState.STATE_PLAYING
                || st == PlaybackState.STATE_BUFFERING
                || st == PlaybackState.STATE_FAST_FORWARDING
                || st == PlaybackState.STATE_REWINDING;
    }

    private static boolean isControllerPaused(MediaController mc) {
        PlaybackState ps = mc.getPlaybackState();
        int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
        return st == PlaybackState.STATE_PAUSED;
    }

    private void broadcastControllerToDreamx(MediaController mc, boolean forceBroadcast) {
        String pkg = mc.getPackageName();
        MediaMetadata meta = mc.getMetadata();
        PlaybackState ps = mc.getPlaybackState();
        boolean isPlaying = isControllerPlaying(mc);

        String songTitle = resolveSongTitle(mc, pkg);
        if (songTitle.isEmpty()) return;
        String artistName = resolveArtistName(mc, pkg);
        String albumName = meta != null ? nonNull(meta.getString(MediaMetadata.METADATA_KEY_ALBUM)) : "";
        String appName = resolveAppName(pkg);

        String artUri = resolveArtUri(meta);
        Bitmap artBitmap = resolveArtBitmap(mc, meta, pkg, artUri);

        String sig = pkg + "|" + songTitle + "|" + artistName + "|" + isPlaying + "|" + (artBitmap != null);
        if (!forceBroadcast && sig.equals(lastBroadcastSignature)) {
            return;
        }
        lastBroadcastSignature = sig;

        Bitmap[] logos = renderAppLogoBitmaps(pkg);
        Bitmap logoPlain = logos[0];
        Bitmap logoWithBg = logos[1];

        lastArtBinder = artBitmap != null ? new BitmapParcelBinder(artBitmap) : null;
        lastLogoBinder = logoPlain != null ? new BitmapParcelBinder(logoPlain) : null;
        lastLogoBgBinder = logoWithBg != null ? new BitmapParcelBinder(logoWithBg) : null;

        long durationMs = meta != null ? meta.getLong(MediaMetadata.METADATA_KEY_DURATION) : -1L;
        if (durationMs <= 0L) durationMs = -1L;
        long posMs = ps != null ? Math.max(0L, ps.getPosition()) : 0L;

        PendingIntent launchPi = null;
        try {
            launchPi = mc.getSessionActivity();
        } catch (Exception ignored) {}
        if (launchPi == null) {
            StatusBarNotification sbn = MediaMonitorService.getMediaNotificationForPackage(pkg);
            if (sbn != null && sbn.getNotification() != null) {
                launchPi = sbn.getNotification().contentIntent;
            }
        }

        Bundle extras = new Bundle();
        extras.putBoolean("extra_is_active", true);
        extras.putString("extra_package_name", pkg);
        extras.putString("extra_app_name", appName);
        extras.putString("extra_song_title", songTitle);
        extras.putString("extra_artist_name", artistName);
        extras.putString("extra_album_name", albumName);
        if (artUri != null && !artUri.isEmpty()) {
            extras.putString("extra_image_uri", artUri);
        }
        if (launchPi != null) {
            extras.putParcelable("extra_launch_intent", launchPi);
        }
        extras.putInt("extra_app_logo_flag", 1);
        extras.putLong("extra_duration", durationMs);
        extras.putLong("extra_playback_position", posMs);
        extras.putLong("extra_fetch_time_stamp", System.currentTimeMillis());
        extras.putBoolean("extra_is_playing", isPlaying);
        if (lastArtBinder != null) {
            extras.putBinder("extra_image_binder", lastArtBinder);
        }
        if (lastLogoBinder != null) {
            extras.putBinder("extra_logo_binder", lastLogoBinder);
        }
        if (lastLogoBgBinder != null) {
            extras.putBinder("extra_logo_with_background_binder", lastLogoBgBinder);
        }

        Intent intent = new Intent(ACTION_NOW_PLAYING_UPDATED);
        intent.setPackage(DREAMX_PKG);
        intent.putExtras(extras);
        try {
            appContext.sendBroadcast(intent);
            Log.i(TAG, "Sent Ambient Now Playing update for " + pkg + ": " + songTitle + " - " + artistName + " (playing=" + isPlaying + ")");
        } catch (Exception e) {
            Log.w(TAG, "Failed to broadcast Ambient Now Playing update", e);
        }
    }

    private void sendInactiveBroadcast() {
        Intent intent = new Intent(ACTION_NOW_PLAYING_UPDATED);
        intent.setPackage(DREAMX_PKG);
        Bundle extras = new Bundle();
        extras.putBoolean("extra_is_active", false);
        intent.putExtras(extras);
        try {
            appContext.sendBroadcast(intent);
        } catch (Exception ignored) {}
    }

    private String resolveSongTitle(MediaController mc, String pkg) {
        MediaMetadata meta = mc.getMetadata();
        if (meta != null) {
            String t = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
            if (t == null || t.trim().isEmpty()) {
                CharSequence dt = meta.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
                t = dt != null ? dt.toString() : null;
            }
            if (t != null && !t.trim().isEmpty()) return t.trim();
        }
        StatusBarNotification sbn = MediaMonitorService.getMediaNotificationForPackage(pkg);
        if (sbn != null && sbn.getNotification() != null) {
            String t = MediaMonitorService.extractCharSeq(sbn.getNotification().extras, Notification.EXTRA_TITLE);
            if (!t.isEmpty()) return t;
        }
        return "";
    }

    private String resolveArtistName(MediaController mc, String pkg) {
        MediaMetadata meta = mc.getMetadata();
        if (meta != null) {
            String a = meta.getString(MediaMetadata.METADATA_KEY_ARTIST);
            if (a == null || a.trim().isEmpty()) {
                a = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
            }
            if (a == null || a.trim().isEmpty()) {
                CharSequence ds = meta.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
                a = ds != null ? ds.toString() : null;
            }
            if (a != null && !a.trim().isEmpty()) return a.trim();
        }
        StatusBarNotification sbn = MediaMonitorService.getMediaNotificationForPackage(pkg);
        if (sbn != null && sbn.getNotification() != null) {
            String a = MediaMonitorService.extractCharSeq(sbn.getNotification().extras, Notification.EXTRA_TEXT);
            if (!a.isEmpty()) return a;
        }
        return "";
    }

    private String resolveAppName(String pkg) {
        try {
            PackageManager pm = appContext.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence lbl = pm.getApplicationLabel(ai);
            if (lbl != null && lbl.length() > 0) return lbl.toString();
        } catch (Exception ignored) {}
        return BITCHORD_PKG.equals(pkg) ? "BitChord" : pkg;
    }

    private String resolveArtUri(MediaMetadata meta) {
        if (meta == null) return "";
        String uri = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
        if (uri == null || uri.isEmpty()) uri = meta.getString(MediaMetadata.METADATA_KEY_ART_URI);
        if (uri == null || uri.isEmpty()) uri = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);
        return uri != null ? uri : "";
    }

    private Bitmap resolveArtBitmap(MediaController mc, MediaMetadata meta, String pkg, String artUri) {
        Bitmap raw = null;
        if (meta != null) {
            raw = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
            if (raw == null) raw = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
            if (raw == null) raw = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        }
        if (raw == null) {
            StatusBarNotification sbn = MediaMonitorService.getMediaNotificationForPackage(pkg);
            if (sbn != null && sbn.getNotification() != null) {
                Icon largeIcon = sbn.getNotification().getLargeIcon();
                if (largeIcon != null) {
                    try {
                        Drawable d = largeIcon.loadDrawable(appContext);
                        if (d != null) raw = drawableToSoftwareBitmap(d, 512);
                    } catch (Exception ignored) {}
                }
            }
        }
        if (raw != null) {
            return ensureParcelableBitmap(raw, 512);
        }
        if (artUri != null && !artUri.isEmpty()) {
            if (artUri.equals(cachedArtUri) && cachedArtBitmap != null && !cachedArtBitmap.isRecycled()) {
                return cachedArtBitmap;
            }
            if (!artUri.equals(pendingArtUri)) {
                pendingArtUri = artUri;
                fetchArtAsync(artUri);
            }
        }
        return null;
    }

    private void fetchArtAsync(final String uriStr) {
        new Thread(() -> {
            Bitmap loaded = null;
            try {
                if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
                    HttpURLConnection conn = (HttpURLConnection) new URL(uriStr).openConnection();
                    conn.setConnectTimeout(4000);
                    conn.setReadTimeout(4000);
                    conn.setDoInput(true);
                    conn.connect();
                    try (InputStream is = conn.getInputStream()) {
                        loaded = BitmapFactory.decodeStream(is);
                    }
                    conn.disconnect();
                } else {
                    try (InputStream is = appContext.getContentResolver().openInputStream(Uri.parse(uriStr))) {
                        if (is != null) loaded = BitmapFactory.decodeStream(is);
                    }
                }
            } catch (Exception ignored) {}
            final Bitmap safe = loaded != null ? ensureParcelableBitmap(loaded, 512) : null;
            handler.post(() -> {
                if (uriStr.equals(pendingArtUri)) {
                    pendingArtUri = null;
                }
                if (safe != null) {
                    cachedArtUri = uriStr;
                    cachedArtBitmap = safe;
                    if (dreamActive) {
                        syncNow(true);
                    }
                }
            });
        }, "AmbientArtFetch").start();
    }

    private Bitmap[] renderAppLogoBitmaps(String pkg) {
        final int size = 96;
        Bitmap plain = null;
        Bitmap withBg = null;
        try {
            PackageManager pm = appContext.getPackageManager();
            Drawable icon = pm.getApplicationIcon(pkg);
            if (icon != null) {
                plain = drawableToSoftwareBitmap(icon, size);

                Bitmap bgBmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bgBmp);
                Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(0xFF181C24);
                canvas.drawRect(0, 0, size, size, p);
                if (Build.VERSION.SDK_INT >= 26 && icon instanceof AdaptiveIconDrawable) {
                    // AdaptiveIconDrawable renders both background & foreground cleanly edge-to-edge.
                    icon.setBounds(0, 0, size, size);
                    icon.draw(canvas);
                } else {
                    int pad = size / 8;
                    icon.setBounds(pad, pad, size - pad, size - pad);
                    icon.draw(canvas);
                }
                withBg = bgBmp;
            }
        } catch (Exception ignored) {}
        return new Bitmap[]{plain, withBg != null ? withBg : plain};
    }

    private static Bitmap drawableToSoftwareBitmap(Drawable d, int targetMaxPx) {
        if (d == null) return null;
        int w = d.getIntrinsicWidth();
        int h = d.getIntrinsicHeight();
        if (w <= 0 || h <= 0) {
            w = targetMaxPx;
            h = targetMaxPx;
        }
        if (Math.max(w, h) > targetMaxPx) {
            float scale = (float) targetMaxPx / Math.max(w, h);
            w = Math.max(1, Math.round(w * scale));
            h = Math.max(1, Math.round(h * scale));
        }
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        d.setBounds(0, 0, w, h);
        d.draw(canvas);
        return bmp;
    }

    private static Bitmap ensureParcelableBitmap(Bitmap src, int maxDim) {
        if (src == null || src.isRecycled()) return null;
        int w = src.getWidth();
        int h = src.getHeight();
        if (w <= 0 || h <= 0) return null;

        boolean needsScale = Math.max(w, h) > maxDim;
        boolean needsSoftwareCopy = src.getConfig() == null
                || (Build.VERSION.SDK_INT >= 26 && src.getConfig() == Bitmap.Config.HARDWARE);

        if (!needsScale && !needsSoftwareCopy) {
            return src;
        }

        int dstW = w;
        int dstH = h;
        if (needsScale) {
            float s = (float) maxDim / Math.max(w, h);
            dstW = Math.max(1, Math.round(w * s));
            dstH = Math.max(1, Math.round(h * s));
        }
        Bitmap copy = Bitmap.createBitmap(dstW, dstH, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(copy);
        if (!needsScale && src.getConfig() == Bitmap.Config.ARGB_8888 && !needsSoftwareCopy) {
            return src;
        }
        Bitmap sw = needsSoftwareCopy ? src.copy(Bitmap.Config.ARGB_8888, false) : src;
        if (sw == null) {
            Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
            bg.setColor(Color.BLACK);
            canvas.drawRect(0, 0, dstW, dstH, bg);
            return copy;
        }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(sw,
                new android.graphics.Rect(0, 0, sw.getWidth(), sw.getHeight()),
                new android.graphics.Rect(0, 0, dstW, dstH),
                paint);
        return copy;
    }

    private static String nonNull(String s) {
        return s != null ? s : "";
    }

    /**
     * Implements Google TV launcherx / dreamx's `extra_*_binder` bitmap transaction protocol:
     * `Levt.c(IBinder)` calls `transact(1, data, reply, 0)` and immediately reads
     * `reply.readParcelable(Bitmap.class.getClassLoader())` from offset 0 without an exception header.
     */
    private static final class BitmapParcelBinder extends Binder {
        private final Bitmap bitmap;

        BitmapParcelBinder(Bitmap bitmap) {
            this.bitmap = bitmap;
        }

        @Override
        protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) {
            if (code == FIRST_CALL_TRANSACTION) {
                if (reply != null) {
                    reply.writeParcelable(bitmap, 0);
                }
                return true;
            }
            try {
                return super.onTransact(code, data, reply, flags);
            } catch (Exception e) {
                return false;
            }
        }
    }
}
