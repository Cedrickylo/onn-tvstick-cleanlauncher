package com.mihir.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.bluetooth.BluetoothA2dp;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothClass;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothHeadset;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.location.LocationManager;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.media.MediaRouter;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Modern Quick Settings Control Center Card & Slide-Over Panel Overlay.
 * Features a 2x2 dashboard card with real-time clock, date, Wi-Fi SSID, Bluetooth device name,
 * and slide-over side menus for Wi-Fi, Bluetooth quick access, Sleep Timer, and Audio Output.
 * Uses TvScrollView for official Android TV style middle-aligned vertical scrolling.
 */
public class QuickSettingsActivity extends Activity {

    private FrameLayout rootLayout;
    private FrameLayout mainCardFrame;
    private TvScrollView mainCardScrollView;
    private LinearLayout mainCard;
    private TextView headerTooltipView;
    private LinearLayout leftColumn;
    private LinearLayout headerRowView;
    private FrameLayout topInlineMediaContainer;
    private FrameLayout inlineMediaContainer;
    private View inlineMediaDivider;
    private View notifDivider;
    private MaterialMediaPlayerView mediaPlayerView;
    private NotificationsCardView notificationsCardView;
    private boolean prefShowNotifications = true;
    private boolean prefShowGtvButton = true;
    private boolean prefShowMusicPlayer = true;
    private boolean prefCompactMusic = false;
    private boolean prefMusicArtBg = true;
    private boolean prefMusicShowProgress = true;
    private boolean prefMusicHideChips = false;
    private boolean prefMusicHideIdle = false;
    private String prefMusicPosition = MainActivity.QS_MUSIC_POS_LEFT;
    private FrameLayout slidePanelContainer;
    private TvScrollView slideScrollView;
    private LinearLayout slideContentLayout;
    private boolean currentPanelIsDrawer = false;
    private String lastHomeSettingsFocusedTag = null;
    private String lastMusicSettingsFocusedTag = null;

    private View wifiTile;
    private View btTile;
    private View sleepTile;
    private View screensaverTile;
    private View audioTile;
    private View launcherSettingsTile;
    private View row3Spacer;
    private ImageView googleTvQsBtn;
    private ImageView settingsBtn;

    private TextView wifiSubtitleView;
    private TextView btSubtitleView;
    private TextView sleepSubtitleView;
    private TextView screensaverSubtitleView;
    private TextView audioSubtitleView;
    private TextView launcherSettingsSubtitleView;

    private View lastFocusedTile;
    private String currentActivePanel = null;
    private boolean openedDirectlyFromHome = false;
    private boolean openedFromLauncher = false;
    private boolean backPressedInside = false;
    private boolean dpadLeftPressedInside = false;
    private boolean settingsUpPressedInside = false;
    private boolean pendingInitialEmbeddedPlayFocus = false;

    // Static Wallpaper / Solid Color live Home preview (left side of the drawer)
    private LinearLayout wallpaperPreviewHost;
    private HomePreviewView wallpaperPreviewView;
    private TextView wallpaperPreviewCaption;
    private final LruCache<String, Bitmap> previewBitmapCache = new LruCache<>(3);
    private int previewRequestToken = 0;
    private Runnable pendingPreviewRunnable;

    // Wi-Fi Management
    private WifiManager wifiManager;
    private ConnectivityManager connectivityManager;
    private LocationManager locationManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isWifiReceiverRegistered = false;
    private boolean isScanning = false;
    private boolean hasInitialWifiFocus = false;
    private boolean wifiShowAllNetworks = false;
    private String activeWifiDetailsSsid = null;
    private Object lastWifiFocusedTag = null;
    private View firstWifiFocusableRow = null;
    private final Runnable wifiScanTimeoutRunnable = () -> {
        if (isScanning) {
            isScanning = false;
            if (isSlidePanelOpen() && "wifi".equals(currentActivePanel)) {
                refreshWifiUi();
            }
        }
    };

    // Bluetooth & Audio Management (Live Proxies, Broadcast Auto-Refresh & Device Details)
    private static final UUID UUID_BATTERY_SERVICE = UUID.fromString("0000180f-0000-1000-8000-00805f9b34fb");
    private static final UUID UUID_BATTERY_LEVEL = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb");
    private static final UUID UUID_DEVICE_INFO_SERVICE = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb");
    private static final UUID UUID_FIRMWARE_REV = UUID.fromString("00002a26-0000-1000-8000-00805f9b34fb");

    private AudioManager audioManager;
    private BluetoothManager bluetoothManager;
    private BluetoothA2dp a2dpProxy;
    private BluetoothHeadset headsetProxy;
    private boolean isBtReceiverRegistered = false;
    private boolean isAudioCallbackRegistered = false;
    private Object lastBtFocusedTag = null;
    private Object lastAudioFocusedTag = null;
    private BluetoothDevice activeDetailsDevice = null;
    private BluetoothGatt activeDetailGatt = null;
    private final Map<String, Integer> liveBatteryCache = new HashMap<>();
    private final Map<String, String> liveFirmwareCache = new HashMap<>();

    private final BluetoothProfile.ServiceListener btProfileListener = new BluetoothProfile.ServiceListener() {
        @Override
        public void onServiceConnected(int profile, BluetoothProfile proxy) {
            if (isFinishing() || isDestroyed()) {
                try {
                    BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
                    if (ad != null) ad.closeProfileProxy(profile, proxy);
                } catch (Exception ignored) {}
                return;
            }
            if (profile == BluetoothProfile.A2DP && proxy instanceof BluetoothA2dp) {
                a2dpProxy = (BluetoothA2dp) proxy;
            } else if (profile == BluetoothProfile.HEADSET && proxy instanceof BluetoothHeadset) {
                headsetProxy = (BluetoothHeadset) proxy;
            }
            refreshBluetoothAndAudioPanelsIfVisible();
        }

        @Override
        public void onServiceDisconnected(int profile) {
            if (profile == BluetoothProfile.A2DP) a2dpProxy = null;
            else if (profile == BluetoothProfile.HEADSET) headsetProxy = null;
        }
    };

    private final AudioDeviceCallback audioDeviceCallback = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] addedDevices) {
            handler.post(() -> refreshBluetoothAndAudioPanelsIfVisible());
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] removedDevices) {
            handler.post(() -> refreshBluetoothAndAudioPanelsIfVisible());
        }
    };

    private final BroadcastReceiver bluetoothReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if ("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED".equals(action)) {
                BluetoothDevice dev = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1);
                if (dev != null && level >= 0 && level <= 100) {
                    liveBatteryCache.put(dev.getAddress(), level);
                }
            }
            refreshBluetoothAndAudioPanelsIfVisible();
        }
    };

    private void refreshBluetoothAndAudioPanelsIfVisible() {
        updateTileSubtitles();
        if (!isSlidePanelOpen()) return;
        if ("bluetooth".equals(currentActivePanel)) {
            refreshBluetoothUi(false);
        } else if ("bt_details".equals(currentActivePanel)) {
            refreshBluetoothDeviceDetailsUi(false);
        } else if ("audio".equals(currentActivePanel)) {
            refreshAudioOutputUi(false);
        }
    }

    private static QuickSettingsActivity sInstance;

    public static boolean closeIfOpen() {
        QuickSettingsActivity inst = sInstance;
        if (inst != null && !inst.isFinishing()) {
            inst.runOnUiThread(inst::finish);
            return true;
        }
        return false;
    }

    private final BroadcastReceiver wifiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent != null ? intent.getAction() : null;
            if (WifiManager.SCAN_RESULTS_AVAILABLE_ACTION.equals(action)) {
                isScanning = false;
                handler.removeCallbacks(wifiScanTimeoutRunnable);
            }
            updateTileSubtitles();
            if (isSlidePanelOpen()) {
                if ("wifi".equals(currentActivePanel)) {
                    refreshWifiUi();
                } else if ("wifi_details".equals(currentActivePanel)) {
                    refreshWifiDetailsUi(false);
                }
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        sInstance = this;

        wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
        locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        bluetoothManager = (BluetoothManager) getSystemService(Context.BLUETOOTH_SERVICE);

        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(0x55000000); // Translucent dimming scrim
        rootLayout.setClipChildren(false);
        rootLayout.setClipToPadding(false);

        // Dismiss area: clicking anywhere outside closes the popup
        View dismissArea = new View(this);
        dismissArea.setClickable(true);
        dismissArea.setFocusable(false);
        dismissArea.setOnClickListener(v -> {
            if (isSlidePanelOpen()) {
                closeSlidePanel();
                if (openedDirectlyFromHome) {
                    dismissAndFinish();
                }
            } else {
                dismissAndFinish();
            }
        });
        rootLayout.addView(dismissArea, new FrameLayout.LayoutParams(-1, -1));

        // 1. Build Main 3x2 Control Center Card
        buildMainCard();

        // 2. Build Left Column: Google Material You Music Player + Google TV Notifications
        buildLeftColumn();

        // 3. Build Slide-Over Side Panel Container
        buildSlidePanelContainer();

        setContentView(rootLayout);

        // Register Wi-Fi state broadcast receiver
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(wifiReceiver, filter);
        isWifiReceiverRegistered = true;

        // Register real-time Bluetooth & Audio state receivers so panels update immediately without reopening
        IntentFilter btFilter = new IntentFilter();
        btFilter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        btFilter.addAction(BluetoothAdapter.ACTION_CONNECTION_STATE_CHANGED);
        btFilter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        btFilter.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        btFilter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        btFilter.addAction(BluetoothDevice.ACTION_NAME_CHANGED);
        btFilter.addAction("android.bluetooth.device.action.ALIAS_CHANGED");
        btFilter.addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED");
        btFilter.addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED);
        btFilter.addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED);
        btFilter.addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        registerReceiver(bluetoothReceiver, btFilter);
        isBtReceiverRegistered = true;

        if (audioManager != null) {
            try {
                audioManager.registerAudioDeviceCallback(audioDeviceCallback, handler);
                isAudioCallbackRegistered = true;
            } catch (Exception ignored) {}
        }
        try {
            BluetoothAdapter btAd = BluetoothAdapter.getDefaultAdapter();
            if (btAd != null && btAd.isEnabled()) {
                btAd.getProfileProxy(this, btProfileListener, BluetoothProfile.A2DP);
                btAd.getProfileProxy(this, btProfileListener, BluetoothProfile.HEADSET);
            }
        } catch (Exception ignored) {}

        Intent startIntent = getIntent();
        boolean fromLauncher = startIntent != null && startIntent.getBooleanExtra("from_launcher", false);
        applyLauncherSettingsVisibility(fromLauncher);
        pendingInitialEmbeddedPlayFocus = true;
        applyQuickSettingsLayoutPrefs();
        updateTileSubtitles();
        if (mediaPlayerView != null) {
            mediaPlayerView.startListening();
        }
        if (notificationsCardView != null) {
            notificationsCardView.startListening();
        }

        // Check if launched directly into a floating sub-panel (e.g. Home Wi-Fi pill or remote shortcut)
        String directPanel = startIntent != null ? startIntent.getStringExtra("open_panel") : null;
        if (openDirectPanelIfRequested(directPanel)) {
            pendingInitialEmbeddedPlayFocus = false;
            return;
        }
        openedDirectlyFromHome = false;
        if (mainCardFrame != null) mainCardFrame.setVisibility(View.VISIBLE);
        if (leftColumn != null) leftColumn.setVisibility(isLeftMediaPlayerVisible() ? View.VISIBLE : View.GONE);
        focusInitialMainTarget();
    }

    private boolean isEmbeddedMediaPlayerActive() {
        boolean isEmbedded = MainActivity.QS_MUSIC_POS_TOP.equals(prefMusicPosition)
                || MainActivity.QS_MUSIC_POS_INSIDE.equals(prefMusicPosition);
        return prefShowMusicPlayer && isEmbedded
                && mediaPlayerView != null
                && mediaPlayerView.getVisibility() == View.VISIBLE
                && mediaPlayerView.hasActiveMedia();
    }

    private View getInitialMainFocusTarget() {
        if (isEmbeddedMediaPlayerActive()) {
            View playTarget = mediaPlayerView.getDefaultFocusTarget();
            if (playTarget != null && playTarget.getVisibility() == View.VISIBLE) {
                return playTarget;
            }
        }
        return wifiTile;
    }

    private void focusInitialMainTarget() {
        View target = getInitialMainFocusTarget();
        if (target != null) {
            if (mediaPlayerView != null && target == mediaPlayerView.getDefaultFocusTarget()) {
                pendingInitialEmbeddedPlayFocus = false;
            }
            target.post(target::requestFocus);
        }
    }

    private boolean openDirectPanelIfRequested(String panel) {
        if ("wifi".equals(panel) || "bluetooth".equals(panel) || "audio".equals(panel) || "sleep".equals(panel)) {
            openedDirectlyFromHome = true;
            if (mainCardFrame != null) mainCardFrame.setVisibility(View.GONE);
            if (leftColumn != null) leftColumn.setVisibility(View.GONE);
            if ("wifi".equals(panel)) {
                openWifiPanel();
            } else if ("bluetooth".equals(panel)) {
                openBluetoothPanel();
            } else if ("audio".equals(panel)) {
                openAudioOutputPanel();
            } else {
                openSleepTimerPanel();
            }
            return true;
        }
        return false;
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null) {
            if (intent.hasExtra("from_launcher")) {
                applyLauncherSettingsVisibility(intent.getBooleanExtra("from_launcher", false));
            }
            if (!openDirectPanelIfRequested(intent.getStringExtra("open_panel"))) {
                openedDirectlyFromHome = false;
                pendingInitialEmbeddedPlayFocus = true;
                applyQuickSettingsLayoutPrefs();
                if (mainCardFrame != null) {
                    mainCardFrame.setVisibility(View.VISIBLE);
                    mainCardFrame.setAlpha(1.0f);
                }
                if (leftColumn != null) {
                    leftColumn.setVisibility(isLeftMediaPlayerVisible() ? View.VISIBLE : View.GONE);
                    leftColumn.setAlpha(1.0f);
                }
                focusInitialMainTarget();
            } else {
                pendingInitialEmbeddedPlayFocus = false;
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyQuickSettingsLayoutPrefs();
        updateTileSubtitles();
        if (mediaPlayerView != null) {
            mediaPlayerView.refreshActiveSessions();
        }
        if (notificationsCardView != null) {
            notificationsCardView.refreshNotifications();
        }
        if (isSlidePanelOpen()) {
            if ("wifi".equals(currentActivePanel)) {
                refreshWifiUi();
                triggerWifiScan();
            } else if ("wifi_details".equals(currentActivePanel)) {
                refreshWifiDetailsUi(false);
            } else if ("bluetooth".equals(currentActivePanel)) {
                refreshBluetoothUi(false);
            } else if ("bt_details".equals(currentActivePanel)) {
                refreshBluetoothDeviceDetailsUi(false);
            } else if ("audio".equals(currentActivePanel)) {
                refreshAudioOutputUi(false);
            }
        } else {
            if (lastFocusedTile != null && lastFocusedTile.getVisibility() == View.VISIBLE) {
                lastFocusedTile.post(() -> lastFocusedTile.requestFocus());
            } else {
                focusInitialMainTarget();
            }
        }
    }

    @Override
    protected void onDestroy() {
        if (sInstance == this) {
            sInstance = null;
        }
        if (mediaPlayerView != null) {
            mediaPlayerView.stopListening();
        }
        if (notificationsCardView != null) {
            notificationsCardView.stopListening();
        }
        closeDetailGatt();
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
        if (isWifiReceiverRegistered) {
            try {
                unregisterReceiver(wifiReceiver);
            } catch (Exception ignored) {}
            isWifiReceiverRegistered = false;
        }
        if (isBtReceiverRegistered) {
            try {
                unregisterReceiver(bluetoothReceiver);
            } catch (Exception ignored) {}
            isBtReceiverRegistered = false;
        }
        if (isAudioCallbackRegistered && audioManager != null) {
            try {
                audioManager.unregisterAudioDeviceCallback(audioDeviceCallback);
            } catch (Exception ignored) {}
            isAudioCallbackRegistered = false;
        }
        try {
            BluetoothAdapter btAd = BluetoothAdapter.getDefaultAdapter();
            if (btAd != null) {
                if (a2dpProxy != null) {
                    btAd.closeProfileProxy(BluetoothProfile.A2DP, a2dpProxy);
                    a2dpProxy = null;
                }
                if (headsetProxy != null) {
                    btAd.closeProfileProxy(BluetoothProfile.HEADSET, headsetProxy);
                    headsetProxy = null;
                }
            }
        } catch (Exception ignored) {}
    }

    /**
     * Builds the modern 2x2 Control Center card positioned at the top-right.
     */
    private float getSystemFontScale() {
        float fs = getResources().getConfiguration().fontScale;
        return Math.max(0.85f, Math.min(1.35f, fs));
    }

    private int sdpW(float baseDp) {
        float fs = getSystemFontScale();
        return dp(Math.round(baseDp * (1f + (fs - 1f) * 0.18f)));
    }

    private int sdpH(float baseDp) {
        float fs = getSystemFontScale();
        return dp(Math.round(baseDp * (1f + (fs - 1f) * 0.28f)));
    }

    private void setMarqueeActive(TextView tv, boolean active) {
        if (tv == null) return;
        tv.setSingleLine(true);
        tv.setMarqueeRepeatLimit(-1);
        tv.setHorizontalFadingEdgeEnabled(active);
        tv.setFadingEdgeLength(dp(8));
        tv.setHorizontallyScrolling(active);
        tv.setEllipsize(active ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
        tv.setSelected(active);
    }

    private void showHeaderTooltip(String label, int endMarginPx) {
        if (headerTooltipView == null) return;
        headerTooltipView.setText(label);
        if (headerTooltipView.getLayoutParams() instanceof FrameLayout.LayoutParams) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) headerTooltipView.getLayoutParams();
            lp.rightMargin = Math.max(0, endMarginPx - dp(6));
            headerTooltipView.setLayoutParams(lp);
        }
        headerTooltipView.animate().cancel();
        if (headerTooltipView.getVisibility() != View.VISIBLE) {
            headerTooltipView.setAlpha(0f);
            headerTooltipView.setVisibility(View.VISIBLE);
        }
        headerTooltipView.animate().alpha(1f).setDuration(130).start();
    }

    private void syncHeaderTooltipVisibility() {
        if (headerTooltipView == null) return;
        boolean gtvFoc = googleTvQsBtn != null && googleTvQsBtn.hasFocus();
        boolean setFoc = settingsBtn != null && settingsBtn.hasFocus();
        if (gtvFoc) {
            showHeaderTooltip("Google TV", dp(46));
        } else if (setFoc) {
            showHeaderTooltip("All Settings", dp(12));
        } else if (headerTooltipView.getVisibility() == View.VISIBLE) {
            headerTooltipView.animate().cancel();
            headerTooltipView.animate()
                    .alpha(0f)
                    .setDuration(110)
                    .withEndAction(() -> headerTooltipView.setVisibility(View.GONE))
                    .start();
        }
    }

    private void buildMainCard() {
        float fs = getSystemFontScale();
        int mainCardWidth = sdpW(328);
        int topMargin = fs > 1.12f ? dp(26) : dp(34);
        int endMargin = fs > 1.12f ? dp(28) : dp(32);

        mainCardFrame = new FrameLayout(this);
        mainCardFrame.setClipChildren(true);
        mainCardFrame.setClipToPadding(true);
        mainCardFrame.setClipToOutline(true);
        mainCardFrame.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
            }
        });

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(0xF21C2026); // Frosted dark acrylic
        bg.setStroke(dp(1), 0x2AFFFFFF);
        mainCardFrame.setBackground(bg);

        mainCardScrollView = new TvScrollView(this);
        mainCardScrollView.setVerticalScrollBarEnabled(false);
        mainCardScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        mainCardScrollView.setMaxHeightPx(computeMainCardMaxHeightPx());
        mainCardScrollView.setClipToPadding(true);

        mainCard = new LinearLayout(this);
        mainCard.setOrientation(LinearLayout.VERTICAL);
        mainCard.setPadding(dp(12), dp(12), dp(12), dp(12));
        mainCard.setClickable(true);
        mainCard.setFocusable(false);

        mainCardScrollView.addView(mainCard, new FrameLayout.LayoutParams(-1, -2));
        mainCardFrame.addView(mainCardScrollView, new FrameLayout.LayoutParams(-1, -2));

        // Clean borderless label shown right below the 2 top header icons on focus (no pill backdrop, unclipped shadow bleed padding)
        headerTooltipView = text(10, "sans-serif-medium", 0xF2FFFFFF);
        headerTooltipView.setIncludeFontPadding(false);
        headerTooltipView.setSingleLine(true);
        headerTooltipView.setPadding(dp(8), dp(6), dp(8), dp(8));
        headerTooltipView.setBackground(null);
        headerTooltipView.setShadowLayer(dp(5), 0, dp(1), 0xEE000000);
        headerTooltipView.setElevation(dp(12));
        headerTooltipView.setVisibility(View.GONE);
        FrameLayout.LayoutParams tipLp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.TOP);
        tipLp.setMargins(0, dp(52), dp(6), 0);
        mainCardFrame.addView(headerTooltipView, tipLp);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(mainCardWidth, -2, Gravity.END | Gravity.TOP);
        clp.setMargins(0, topMargin, endMargin, 0);
        rootLayout.addView(mainCardFrame, clp);

        // ================= ROW 0: HEADER (Time & Date on Left, Google TV & Settings on Right) =================
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout dateCol = new LinearLayout(this);
        dateCol.setOrientation(LinearLayout.VERTICAL);

        TextClock timeClock = new TextClock(this);
        timeClock.setFormat12Hour("h:mm a");
        timeClock.setFormat24Hour("HH:mm");
        timeClock.setTextColor(Color.WHITE);
        timeClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        timeClock.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        dateCol.addView(timeClock);

        TextClock dateClock = new TextClock(this);
        dateClock.setFormat12Hour("EEE, d MMM");
        dateClock.setFormat24Hour("EEE, d MMM");
        dateClock.setTextColor(0xFF9AA0A6);
        dateClock.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
        dateClock.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        dateCol.addView(dateClock, llp(-2, -2, 0, dp(1), 0, 0));

        headerRow.addView(dateCol, new LinearLayout.LayoutParams(0, -2, 1f));

        int hdrBtnSz = dp(36);
        // Google TV (LauncherX) Quick Settings Button (placed to the left of Settings gear)
        googleTvQsBtn = new ImageView(this);
        googleTvQsBtn.setImageResource(R.drawable.ic_gtv_quick_settings);
        googleTvQsBtn.setImageTintList(ColorStateList.valueOf(0xFF9AA0A6));
        googleTvQsBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        googleTvQsBtn.setFocusable(true);
        googleTvQsBtn.setFocusableInTouchMode(false);
        googleTvQsBtn.setClickable(true);
        googleTvQsBtn.setContentDescription("Google TV Quick Settings");

        GradientDrawable gtvBtnNormal = new GradientDrawable();
        gtvBtnNormal.setCornerRadius(hdrBtnSz / 2f);
        gtvBtnNormal.setColor(0x1AFFFFFF);
        gtvBtnNormal.setStroke(dp(1), 0x22FFFFFF);

        GradientDrawable gtvBtnFocus = new GradientDrawable();
        gtvBtnFocus.setCornerRadius(hdrBtnSz / 2f);
        gtvBtnFocus.setColor(Color.WHITE);

        googleTvQsBtn.setBackground(gtvBtnNormal);
        googleTvQsBtn.setOnFocusChangeListener((v, has) -> {
            googleTvQsBtn.setBackground(has ? gtvBtnFocus : gtvBtnNormal);
            googleTvQsBtn.setImageTintList(ColorStateList.valueOf(has ? 0xFF111111 : 0xFF9AA0A6));
            handler.post(this::syncHeaderTooltipVisibility);
        });
        googleTvQsBtn.setOnClickListener(v -> {
            if (KeyInterceptorService.openGoogleTvQuickSettings()) {
                dismissAndFinish();
            } else {
                Toast.makeText(this, "Enable TV Home Accessibility to open Google TV Quick Settings", Toast.LENGTH_SHORT).show();
            }
        });

        headerRow.addView(googleTvQsBtn, llp(hdrBtnSz, hdrBtnSz, 0, 0, dp(6), 0));

        // Settings Gear Button
        settingsBtn = new ImageView(this);
        settingsBtn.setImageResource(R.drawable.ic_settings);
        settingsBtn.setImageTintList(ColorStateList.valueOf(0xFF9AA0A6));
        settingsBtn.setPadding(dp(9), dp(9), dp(9), dp(9));
        settingsBtn.setFocusable(true);
        settingsBtn.setFocusableInTouchMode(false);
        settingsBtn.setClickable(true);
        settingsBtn.setContentDescription("Android TV Settings");

        GradientDrawable sBtnNormal = new GradientDrawable();
        sBtnNormal.setCornerRadius(hdrBtnSz / 2f);
        sBtnNormal.setColor(0x1AFFFFFF);
        sBtnNormal.setStroke(dp(1), 0x22FFFFFF);

        GradientDrawable sBtnFocus = new GradientDrawable();
        sBtnFocus.setCornerRadius(hdrBtnSz / 2f);
        sBtnFocus.setColor(Color.WHITE);

        settingsBtn.setBackground(sBtnNormal);
        settingsBtn.setOnFocusChangeListener((v, has) -> {
            settingsBtn.setBackground(has ? sBtnFocus : sBtnNormal);
            settingsBtn.setImageTintList(ColorStateList.valueOf(has ? 0xFF111111 : 0xFF9AA0A6));
            handler.post(this::syncHeaderTooltipVisibility);
        });
        settingsBtn.setOnClickListener(v -> launchApp(new Intent(Settings.ACTION_SETTINGS)));
        settingsBtn.setOnLongClickListener(v -> {
            showLauncherSettingsDialog();
            return true;
        });

        headerRow.addView(settingsBtn, new LinearLayout.LayoutParams(hdrBtnSz, hdrBtnSz));
        headerRowView = headerRow;
        mainCard.addView(headerRow, llp(-1, -2, dp(2), dp(1), 0, dp(16)));

        // ================= OPTIONAL TOP MUSIC PLAYER SLOT (BETWEEN DATE & TIME AND TILES) =================
        topInlineMediaContainer = new FrameLayout(this);
        topInlineMediaContainer.setClipChildren(false);
        topInlineMediaContainer.setClipToPadding(false);
        topInlineMediaContainer.setVisibility(View.GONE);
        mainCard.addView(topInlineMediaContainer, llp(-1, -2, 0, 0, 0, dp(10)));

        // ================= ROW 1: WI-FI & BLUETOOTH TILES =================
        int tileH = sdpH(54);
        int tileGap = dp(7);

        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);

        wifiSubtitleView = new TextView(this);
        wifiTile = createTile(R.drawable.ic_wifi, "Wi-Fi", wifiSubtitleView, () -> {
            lastFocusedTile = wifiTile;
            openedDirectlyFromHome = false;
            openWifiPanel();
        });

        btSubtitleView = new TextView(this);
        btTile = createTile(R.drawable.ic_bluetooth, "Bluetooth", btSubtitleView, () -> {
            lastFocusedTile = btTile;
            openBluetoothPanel();
        });

        row1.addView(wifiTile, new LinearLayout.LayoutParams(0, tileH, 1f));
        View space1 = new View(this);
        row1.addView(space1, new LinearLayout.LayoutParams(tileGap, tileH));
        row1.addView(btTile, new LinearLayout.LayoutParams(0, tileH, 1f));

        mainCard.addView(row1, llp(-1, -2, 0, 0, 0, tileGap));

        // ================= ROW 2: SLEEP TIMER & SCREENSAVER TILES =================
        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);

        sleepSubtitleView = new TextView(this);
        sleepTile = createTile(R.drawable.ic_sleep, "Sleep Timer", sleepSubtitleView, () -> {
            lastFocusedTile = sleepTile;
            openSleepTimerPanel();
        });

        screensaverSubtitleView = new TextView(this);
        screensaverTile = createTile(R.drawable.ic_screensaver, "Screensaver", screensaverSubtitleView, () -> {
            lastFocusedTile = screensaverTile;
            startScreensaver();
        });

        row2.addView(sleepTile, new LinearLayout.LayoutParams(0, tileH, 1f));
        View space2 = new View(this);
        row2.addView(space2, new LinearLayout.LayoutParams(tileGap, tileH));
        row2.addView(screensaverTile, new LinearLayout.LayoutParams(0, tileH, 1f));

        mainCard.addView(row2, llp(-1, -2, 0, 0, 0, tileGap));

        // ================= ROW 3: AUDIO OUTPUT & HOME SETTINGS (LAUNCHER ONLY) =================
        LinearLayout row3 = new LinearLayout(this);
        row3.setOrientation(LinearLayout.HORIZONTAL);

        audioSubtitleView = new TextView(this);
        audioTile = createTile(R.drawable.ic_volume, "Audio Output", audioSubtitleView, () -> {
            lastFocusedTile = audioTile;
            openAudioOutputPanel();
        });

        launcherSettingsSubtitleView = new TextView(this);
        launcherSettingsTile = createTile(R.drawable.ic_launcher_tune, "Home Settings", launcherSettingsSubtitleView, () -> {
            lastFocusedTile = launcherSettingsTile;
            showLauncherSettingsDialog();
        });

        row3.addView(audioTile, new LinearLayout.LayoutParams(0, tileH, 1f));
        View space3 = new View(this);
        row3.addView(space3, new LinearLayout.LayoutParams(tileGap, tileH));
        row3.addView(launcherSettingsTile, new LinearLayout.LayoutParams(0, tileH, 1f));

        row3Spacer = new View(this);
        row3Spacer.setFocusable(false);
        row3Spacer.setClickable(false);
        row3Spacer.setVisibility(View.GONE);
        row3.addView(row3Spacer, new LinearLayout.LayoutParams(0, tileH, 1f));

        mainCard.addView(row3, llp(-1, -2, 0, 0, 0, 0));

        // ================= OPTIONAL INLINE MUSIC PLAYER SLOT (BETWEEN TILES & NOTIFICATIONS) =================
        inlineMediaDivider = new View(this);
        inlineMediaDivider.setBackgroundColor(0x1EFFFFFF);
        inlineMediaDivider.setVisibility(View.GONE);
        mainCard.addView(inlineMediaDivider, llp(-1, dp(1), dp(2), dp(9), dp(2), dp(8)));

        inlineMediaContainer = new FrameLayout(this);
        inlineMediaContainer.setClipChildren(false);
        inlineMediaContainer.setClipToPadding(false);
        inlineMediaContainer.setVisibility(View.GONE);
        mainCard.addView(inlineMediaContainer, llp(-1, -2, 0, 0, 0, 0));

        // ================= EMBEDDED TV NOTIFICATIONS SECTION (GOOGLE TV LAYOUT) =================
        notifDivider = new View(this);
        notifDivider.setBackgroundColor(0x1EFFFFFF);
        mainCard.addView(notifDivider, llp(-1, dp(1), dp(2), dp(9), dp(2), dp(7)));

        notificationsCardView = new NotificationsCardView(this, new NotificationsCardView.HostCallbacks() {
            @Override
            public void onDismissQuickSettings() {
                dismissAndFinish();
            }

            @Override
            public void onFocusTargetsChanged() {
                setupDpadNavigation();
            }

            @Override
            public void onNotificationCountChanged(int count) {
                updateLeftColumnSizing();
            }

            @Override
            public void onOpenWifiPanel() {
                lastFocusedTile = wifiTile;
                openWifiPanel();
            }

            @Override
            public void onOpenBluetoothPanel() {
                lastFocusedTile = btTile;
                openBluetoothPanel();
            }

            @Override
            public void onOpenSleepTimerPanel() {
                lastFocusedTile = sleepTile;
                openSleepTimerPanel();
            }
        });
        mainCard.addView(notificationsCardView, new LinearLayout.LayoutParams(-1, -2));

        // Setup D-Pad Spatial Navigation Matrix
        setupDpadNavigation();
    }

    /**
     * Constructs a compact horizontal control center tile with glyph icon on the left,
     * title + live subtitle beside it, and smooth auto-marquee when highlighted.
     */
    private View createTile(int iconRes, String title, TextView subtitleView, Runnable onClick) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.HORIZONTAL);
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(dp(10), dp(6), dp(9), dp(6));
        tile.setClipChildren(true);
        tile.setClipToPadding(true);
        tile.setFocusable(true);
        tile.setFocusableInTouchMode(false);
        tile.setClickable(true);
        tile.setId(View.generateViewId());

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(14));
        normalBg.setColor(0x1AFFFFFF);
        normalBg.setStroke(dp(1), 0x22FFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(14));
        focusBg.setColor(Color.WHITE);

        tile.setBackground(normalBg);

        // Tile Glyph Icon (Left)
        int icSz = dp(18);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        icon.setImageTintList(ColorStateList.valueOf(0xFF9AA0A6));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(icSz, icSz);
        ilp.setMargins(0, 0, dp(8), 0);
        tile.addView(icon, ilp);

        // Title + Subtitle Column (Right of Icon)
        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setClipChildren(true);
        textCol.setClipToPadding(true);

        TextView titleView = text(12, "sans-serif", Color.WHITE);
        titleView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleView.setText(title);
        titleView.setIncludeFontPadding(false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setMarqueeRepeatLimit(-1);
        textCol.addView(titleView, new LinearLayout.LayoutParams(-1, -2));

        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
        subtitleView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        subtitleView.setTextColor(0xB3FFFFFF);
        subtitleView.setIncludeFontPadding(false);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        subtitleView.setMarqueeRepeatLimit(-1);
        textCol.addView(subtitleView, llp(-1, -2, 0, dp(2), 0, 0));

        tile.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        tile.setOnFocusChangeListener((v, has) -> {
            tile.setBackground(has ? focusBg : normalBg);
            icon.setImageTintList(ColorStateList.valueOf(has ? 0xFF111111 : 0xFF9AA0A6));
            titleView.setTextColor(has ? 0xFF111111 : Color.WHITE);
            subtitleView.setTextColor(has ? 0xFF444444 : 0xB3FFFFFF);
            setMarqueeActive(titleView, has);
            setMarqueeActive(subtitleView, has);
        });

        tile.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });

        return tile;
    }

    private void applyLauncherSettingsVisibility(boolean fromLauncher) {
        openedFromLauncher = fromLauncher;
        if (launcherSettingsTile != null) {
            launcherSettingsTile.setVisibility(fromLauncher ? View.VISIBLE : View.GONE);
        }
        if (row3Spacer != null) {
            row3Spacer.setVisibility(fromLauncher ? View.GONE : View.INVISIBLE);
        }
        if (!fromLauncher && lastFocusedTile == launcherSettingsTile) {
            lastFocusedTile = audioTile != null ? audioTile : wifiTile;
        }
        setupDpadNavigation();
    }

    /**
     * Configures D-Pad navigation paths across the 3x2 control center grid,
     * dynamically skipping Launcher Settings when opened over non-launcher apps.
     */
    private void setupDpadNavigation() {
        if (googleTvQsBtn != null && googleTvQsBtn.getId() == View.NO_ID) {
            googleTvQsBtn.setId(View.generateViewId());
        }
        if (settingsBtn.getId() == View.NO_ID) {
            settingsBtn.setId(View.generateViewId());
        }

        boolean showLauncherTile = openedFromLauncher
                && launcherSettingsTile != null
                && launcherSettingsTile.getVisibility() == View.VISIBLE;

        boolean hideForIdle = prefMusicHideIdle && (mediaPlayerView == null || !mediaPlayerView.hasActiveMedia());
        boolean hasMediaPlayer = prefShowMusicPlayer && !hideForIdle && mediaPlayerView != null;
        boolean musicTop = hasMediaPlayer && MainActivity.QS_MUSIC_POS_TOP.equals(prefMusicPosition);
        boolean musicInside = hasMediaPlayer && MainActivity.QS_MUSIC_POS_INSIDE.equals(prefMusicPosition);
        boolean musicEmbedded = musicTop || musicInside;
        boolean musicLeft = hasMediaPlayer && !musicEmbedded && leftColumn != null && leftColumn.getVisibility() == View.VISIBLE;

        int leftMediaTargetId = (musicLeft && mediaPlayerView.getDefaultFocusTarget() != null)
                ? mediaPlayerView.getDefaultFocusTarget().getId()
                : View.NO_ID;
        int embeddedDefaultId = (musicEmbedded && mediaPlayerView.hasActiveMedia()
                && mediaPlayerView.getDefaultFocusTarget() != null)
                ? mediaPlayerView.getDefaultFocusTarget().getId()
                : View.NO_ID;
        int embeddedMediaTopLeftId = embeddedDefaultId != View.NO_ID
                ? embeddedDefaultId
                : ((musicEmbedded && mediaPlayerView.getTopLeftFocusTarget() != null)
                        ? mediaPlayerView.getTopLeftFocusTarget().getId()
                        : View.NO_ID);
        int embeddedMediaTopRightId = embeddedDefaultId != View.NO_ID
                ? embeddedDefaultId
                : ((musicEmbedded && mediaPlayerView.getTopRightFocusTarget() != null)
                        ? mediaPlayerView.getTopRightFocusTarget().getId()
                        : embeddedMediaTopLeftId);
        int embeddedMediaBottomId = embeddedDefaultId != View.NO_ID
                ? embeddedDefaultId
                : ((musicEmbedded && mediaPlayerView.getBottomFocusTarget() != null)
                        ? mediaPlayerView.getBottomFocusTarget().getId()
                        : View.NO_ID);

        boolean hasGtvBtn = googleTvQsBtn != null && googleTvQsBtn.getVisibility() == View.VISIBLE;
        if (hasGtvBtn) {
            googleTvQsBtn.setNextFocusDownId(
                    (musicTop && embeddedMediaTopLeftId != View.NO_ID) ? embeddedMediaTopLeftId : wifiTile.getId());
            googleTvQsBtn.setNextFocusRightId(settingsBtn.getId());
            googleTvQsBtn.setNextFocusLeftId(leftMediaTargetId != View.NO_ID ? leftMediaTargetId : googleTvQsBtn.getId());
        }

        settingsBtn.setNextFocusDownId(
                (musicTop && embeddedMediaTopRightId != View.NO_ID) ? embeddedMediaTopRightId : btTile.getId());
        settingsBtn.setNextFocusLeftId(hasGtvBtn
                ? googleTvQsBtn.getId()
                : (leftMediaTargetId != View.NO_ID ? leftMediaTargetId : settingsBtn.getId()));
        settingsBtn.setNextFocusRightId(settingsBtn.getId());

        View firstNotifView = (prefShowNotifications && notificationsCardView != null
                && notificationsCardView.getVisibility() == View.VISIBLE)
                ? notificationsCardView.getFirstFocusableView()
                : null;
        int notifTargetId = firstNotifView != null ? firstNotifView.getId() : View.NO_ID;

        int wifiUpId = (musicTop && embeddedMediaBottomId != View.NO_ID)
                ? embeddedMediaBottomId
                : (hasGtvBtn ? googleTvQsBtn.getId() : settingsBtn.getId());
        int btUpId = (musicTop && embeddedMediaBottomId != View.NO_ID)
                ? embeddedMediaBottomId
                : settingsBtn.getId();

        wifiTile.setNextFocusRightId(btTile.getId());
        wifiTile.setNextFocusDownId(sleepTile.getId());
        wifiTile.setNextFocusUpId(wifiUpId);
        wifiTile.setNextFocusLeftId(leftMediaTargetId != View.NO_ID ? leftMediaTargetId : wifiTile.getId());

        btTile.setNextFocusLeftId(wifiTile.getId());
        btTile.setNextFocusDownId(screensaverTile.getId());
        btTile.setNextFocusUpId(btUpId);
        btTile.setNextFocusRightId(btTile.getId());

        sleepTile.setNextFocusUpId(wifiTile.getId());
        sleepTile.setNextFocusRightId(screensaverTile.getId());
        sleepTile.setNextFocusDownId(audioTile.getId());
        sleepTile.setNextFocusLeftId(leftMediaTargetId != View.NO_ID ? leftMediaTargetId : sleepTile.getId());

        screensaverTile.setNextFocusUpId(btTile.getId());
        screensaverTile.setNextFocusLeftId(sleepTile.getId());
        screensaverTile.setNextFocusDownId(showLauncherTile ? launcherSettingsTile.getId() : audioTile.getId());
        screensaverTile.setNextFocusRightId(screensaverTile.getId());

        int audioDownId = musicInside && embeddedMediaTopLeftId != View.NO_ID
                ? embeddedMediaTopLeftId
                : (notifTargetId != View.NO_ID ? notifTargetId : audioTile.getId());
        audioTile.setNextFocusUpId(sleepTile.getId());
        audioTile.setNextFocusRightId(showLauncherTile ? launcherSettingsTile.getId() : audioTile.getId());
        audioTile.setNextFocusDownId(audioDownId);
        audioTile.setNextFocusLeftId(leftMediaTargetId != View.NO_ID ? leftMediaTargetId : audioTile.getId());

        if (mediaPlayerView != null) {
            if (musicTop) {
                mediaPlayerView.wireRightFocusTargets(View.NO_ID, View.NO_ID, View.NO_ID);
                mediaPlayerView.wireUpFocusTargets(
                        hasGtvBtn ? googleTvQsBtn.getId() : settingsBtn.getId(),
                        settingsBtn.getId());
                mediaPlayerView.wireDownFocusTarget(wifiTile.getId());
            } else if (musicInside) {
                mediaPlayerView.wireRightFocusTargets(View.NO_ID, View.NO_ID, View.NO_ID);
                mediaPlayerView.wireUpFocusTargets(audioTile.getId(),
                        showLauncherTile ? launcherSettingsTile.getId() : audioTile.getId());
                mediaPlayerView.wireDownFocusTarget(notifTargetId);
            } else {
                mediaPlayerView.wireRightFocusTargets(wifiTile.getId(), sleepTile.getId(), audioTile.getId());
                mediaPlayerView.wireUpFocusTargets(View.NO_ID, View.NO_ID);
                mediaPlayerView.wireDownFocusTarget(View.NO_ID);
            }
        }
        if (notificationsCardView != null) {
            int notifUpId = (musicInside && embeddedMediaBottomId != View.NO_ID)
                    ? embeddedMediaBottomId
                    : audioTile.getId();
            int clearUpId = (musicInside && embeddedMediaBottomId != View.NO_ID)
                    ? embeddedMediaBottomId
                    : (showLauncherTile ? launcherSettingsTile.getId() : audioTile.getId());
            notificationsCardView.wireFocusTargets(notifUpId, clearUpId, leftMediaTargetId);
        }

        if (launcherSettingsTile != null) {
            int launcherDownId = musicInside && embeddedMediaTopRightId != View.NO_ID
                    ? embeddedMediaTopRightId
                    : (notifTargetId != View.NO_ID ? notifTargetId : launcherSettingsTile.getId());
            launcherSettingsTile.setNextFocusUpId(screensaverTile.getId());
            launcherSettingsTile.setNextFocusLeftId(audioTile.getId());
            launcherSettingsTile.setNextFocusDownId(launcherDownId);
            launcherSettingsTile.setNextFocusRightId(launcherSettingsTile.getId());
        }

        // Pressing DPAD_UP on the top header buttons closes the menu strictly on ACTION_UP (no key leak)
        View.OnKeyListener headerUpCloseListener = (v, keyCode, event) -> {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    if (event.getRepeatCount() == 0) settingsUpPressedInside = true;
                    return true;
                }
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    if (settingsUpPressedInside) {
                        settingsUpPressedInside = false;
                        dismissAndFinish();
                    }
                    return true;
                }
            }
            return false;
        };
        if (googleTvQsBtn != null) {
            googleTvQsBtn.setOnKeyListener(headerUpCloseListener);
        }
        settingsBtn.setOnKeyListener(headerUpCloseListener);
    }

    /**
     * Builds the floating Google Material You Media Player popup immediately to the left of Quick Settings,
     * dynamically sized to follow the system font scaling cleanly, with shadow-bleed padding so drop shadows never clip.
     */
    private void buildLeftColumn() {
        leftColumn = new LinearLayout(this);
        leftColumn.setOrientation(LinearLayout.VERTICAL);
        leftColumn.setClipChildren(false);
        leftColumn.setClipToPadding(false);

        int shPadH = dp(22);
        int shPadTop = dp(12);
        int shPadBot = dp(28);
        leftColumn.setPadding(shPadH, shPadTop, shPadH, shPadBot);

        mediaPlayerView = new MaterialMediaPlayerView(this, new MaterialMediaPlayerView.HostCallbacks() {
            @Override
            public void onOpenAudioOutput() {
                lastFocusedTile = audioTile;
                openAudioOutputPanel();
            }

            @Override
            public void onDismissQuickSettings() {
                dismissAndFinish();
            }

            @Override
            public void onFocusTargetsChanged() {
                applyQuickSettingsLayoutPrefs();
                if (pendingInitialEmbeddedPlayFocus && !isSlidePanelOpen() && isEmbeddedMediaPlayerActive()) {
                    pendingInitialEmbeddedPlayFocus = false;
                    View playTarget = mediaPlayerView.getDefaultFocusTarget();
                    if (playTarget != null) playTarget.post(playTarget::requestFocus);
                }
            }
        });
        leftColumn.addView(mediaPlayerView, new LinearLayout.LayoutParams(-1, mediaPlayerView.getRecommendedHeightPx()));

        float fs = getSystemFontScale();
        int topMargin = fs > 1.12f ? dp(26) : dp(34);
        int qsEndMargin = fs > 1.12f ? dp(28) : dp(32);
        int mainCardWidth = sdpW(328);
        int mediaEndMargin = qsEndMargin + mainCardWidth + dp(14);

        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                mediaPlayerView.getRecommendedWidthPx() + shPadH * 2, -2, Gravity.END | Gravity.TOP);
        clp.setMargins(0, Math.max(0, topMargin - shPadTop), Math.max(0, mediaEndMargin - shPadH), 0);
        rootLayout.addView(leftColumn, clp);
        setupDpadNavigation();
    }

    private int computeMainCardMaxHeightPx() {
        float fs = getSystemFontScale();
        int topMargin = fs > 1.12f ? dp(26) : dp(34);
        int screenH = getResources().getDisplayMetrics().heightPixels;
        return Math.max(dp(360), screenH - topMargin - dp(24));
    }

    private boolean isLeftMediaPlayerVisible() {
        boolean hideForIdle = prefMusicHideIdle && (mediaPlayerView == null || !mediaPlayerView.hasActiveMedia());
        return prefShowMusicPlayer && !hideForIdle && MainActivity.QS_MUSIC_POS_LEFT.equals(prefMusicPosition);
    }

    /**
     * Applies Home Settings Quick Panel visibility & placement preferences:
     * - Show/hide TV Notifications & Google TV header button
     * - Show/hide Material You Music Player & Hide When Nothing Playing
     * - Music Player placement ("left", "top" between Date & Time and tiles, or "inside" between tiles & notifications)
     * - Hide App/Output chips in compact mode, album art background vs tile-matched solid card, plus progress bar & timestamp visibility
     */
    private void applyQuickSettingsLayoutPrefs() {
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        prefShowNotifications = sp.getBoolean(MainActivity.PREF_QS_SHOW_NOTIFICATIONS, true);
        prefShowGtvButton = sp.getBoolean(MainActivity.PREF_QS_SHOW_GTV_BUTTON, true);
        prefShowMusicPlayer = sp.getBoolean(MainActivity.PREF_QS_SHOW_MUSIC_PLAYER, true);
        prefCompactMusic = sp.getBoolean(MainActivity.PREF_QS_MUSIC_COMPACT, false);
        prefMusicArtBg = sp.getBoolean(MainActivity.PREF_QS_MUSIC_ART_BG, true);
        prefMusicShowProgress = sp.getBoolean(MainActivity.PREF_QS_MUSIC_SHOW_PROGRESS, true);
        prefMusicHideChips = sp.getBoolean(MainActivity.PREF_QS_MUSIC_HIDE_CHIPS, false);
        if (googleTvQsBtn != null) {
            googleTvQsBtn.setVisibility(prefShowGtvButton ? View.VISIBLE : View.GONE);
        }
        String rawPos = sp.getString(MainActivity.PREF_QS_MUSIC_POSITION, MainActivity.QS_MUSIC_POS_LEFT);
        if (MainActivity.QS_MUSIC_POS_TOP.equals(rawPos)) {
            prefMusicPosition = MainActivity.QS_MUSIC_POS_TOP;
        } else if (MainActivity.QS_MUSIC_POS_INSIDE.equals(rawPos)) {
            prefMusicPosition = MainActivity.QS_MUSIC_POS_INSIDE;
        } else {
            prefMusicPosition = MainActivity.QS_MUSIC_POS_LEFT;
        }
        boolean isEmbeddedPos = MainActivity.QS_MUSIC_POS_TOP.equals(prefMusicPosition)
                || MainActivity.QS_MUSIC_POS_INSIDE.equals(prefMusicPosition);
        prefMusicHideIdle = sp.getBoolean(MainActivity.PREF_QS_MUSIC_HIDE_IDLE, isEmbeddedPos);

        if (mediaPlayerView != null) {
            mediaPlayerView.setEmbeddedInsideQuickSettings(isEmbeddedPos);
            mediaPlayerView.setCompactMode(prefCompactMusic);
            mediaPlayerView.setHideTopChips(prefMusicHideChips);
            mediaPlayerView.setAlbumArtBackground(prefMusicArtBg);
            mediaPlayerView.setShowProgressBar(prefMusicShowProgress);
        }

        boolean hideForIdle = prefMusicHideIdle && (mediaPlayerView == null || !mediaPlayerView.hasActiveMedia());
        boolean effectiveShowMusic = prefShowMusicPlayer && !hideForIdle;
        boolean musicTop = effectiveShowMusic && MainActivity.QS_MUSIC_POS_TOP.equals(prefMusicPosition);
        boolean musicInside = effectiveShowMusic && MainActivity.QS_MUSIC_POS_INSIDE.equals(prefMusicPosition);
        boolean musicEmbedded = musicTop || musicInside;
        boolean musicLeft = effectiveShowMusic && !musicEmbedded;

        if (mediaPlayerView != null) {
            if (musicTop && topInlineMediaContainer != null) {
                if (mediaPlayerView.getParent() != topInlineMediaContainer) {
                    if (mediaPlayerView.getParent() instanceof ViewGroup) {
                        ((ViewGroup) mediaPlayerView.getParent()).removeView(mediaPlayerView);
                    }
                    topInlineMediaContainer.addView(mediaPlayerView,
                            new FrameLayout.LayoutParams(-1, mediaPlayerView.getRecommendedHeightPx()));
                }
                mediaPlayerView.setVisibility(View.VISIBLE);
            } else if (musicInside && inlineMediaContainer != null) {
                if (mediaPlayerView.getParent() != inlineMediaContainer) {
                    if (mediaPlayerView.getParent() instanceof ViewGroup) {
                        ((ViewGroup) mediaPlayerView.getParent()).removeView(mediaPlayerView);
                    }
                    inlineMediaContainer.addView(mediaPlayerView,
                            new FrameLayout.LayoutParams(-1, mediaPlayerView.getRecommendedHeightPx()));
                }
                mediaPlayerView.setVisibility(View.VISIBLE);
            } else if (musicLeft && leftColumn != null) {
                if (mediaPlayerView.getParent() != leftColumn) {
                    if (mediaPlayerView.getParent() instanceof ViewGroup) {
                        ((ViewGroup) mediaPlayerView.getParent()).removeView(mediaPlayerView);
                    }
                    leftColumn.addView(mediaPlayerView,
                            new LinearLayout.LayoutParams(-1, mediaPlayerView.getRecommendedHeightPx()));
                }
                mediaPlayerView.setVisibility(View.VISIBLE);
            } else {
                mediaPlayerView.setVisibility(View.GONE);
            }
        }

        if (headerRowView != null && headerRowView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams hlp = (LinearLayout.LayoutParams) headerRowView.getLayoutParams();
            int wantedBottom = musicTop ? dp(10) : dp(16);
            if (hlp.bottomMargin != wantedBottom) {
                hlp.bottomMargin = wantedBottom;
                headerRowView.setLayoutParams(hlp);
            }
        }
        if (topInlineMediaContainer != null) {
            topInlineMediaContainer.setVisibility(musicTop ? View.VISIBLE : View.GONE);
        }
        if (inlineMediaDivider != null) {
            inlineMediaDivider.setVisibility(musicInside ? View.VISIBLE : View.GONE);
        }
        if (inlineMediaContainer != null) {
            inlineMediaContainer.setVisibility(musicInside ? View.VISIBLE : View.GONE);
        }

        if (leftColumn != null && !openedDirectlyFromHome && !isSlidePanelOpen()) {
            leftColumn.setVisibility(musicLeft ? View.VISIBLE : View.GONE);
        }

        if (notifDivider != null) {
            notifDivider.setVisibility(prefShowNotifications ? View.VISIBLE : View.GONE);
        }
        if (notificationsCardView != null) {
            notificationsCardView.setVisibility(prefShowNotifications ? View.VISIBLE : View.GONE);
            notificationsCardView.setEmbeddedInScrollablePanel(musicEmbedded && prefShowNotifications);
        }
        if (mainCardScrollView != null) {
            mainCardScrollView.setMaxHeightPx(computeMainCardMaxHeightPx());
        }

        updateLeftColumnSizing();
        setupDpadNavigation();
    }

    /**
     * Keeps the compact Material You music player synced to its sleek default height (active vs idle).
     */
    private void updateLeftColumnSizing() {
        if (mediaPlayerView == null) return;
        int desiredHeight = mediaPlayerView.getRecommendedHeightPx();
        ViewGroup.LayoutParams lp = mediaPlayerView.getLayoutParams();
        if (lp != null && lp.height != desiredHeight) {
            lp.height = desiredHeight;
            mediaPlayerView.setLayoutParams(lp);
        }
    }

    /**
     * Builds the unified sub-panel container that adapts cleanly between:
     * - Floating Card (exact Quick Settings width, margins, padding & rounded card style) for Wi-Fi, Bluetooth, Sleep Timer & Audio Output
     * - Android TV right-side Slide-Over Drawer (full-height, auto-scaled) for Home Settings
     */
    private void buildSlidePanelContainer() {
        slidePanelContainer = new FrameLayout(this);
        slidePanelContainer.setVisibility(View.GONE);
        slidePanelContainer.setClipChildren(true);
        slidePanelContainer.setClipToPadding(true);
        slidePanelContainer.setClipToOutline(true);

        slideScrollView = new TvScrollView(this);
        slideScrollView.setVerticalScrollBarEnabled(false);
        slideScrollView.setClipChildren(true);
        slideScrollView.setClipToPadding(true);

        slideContentLayout = new LinearLayout(this);
        slideContentLayout.setOrientation(LinearLayout.VERTICAL);

        slideScrollView.addView(slideContentLayout, new FrameLayout.LayoutParams(-1, -2));
        slidePanelContainer.addView(slideScrollView, new FrameLayout.LayoutParams(-1, -2));

        rootLayout.addView(slidePanelContainer, new FrameLayout.LayoutParams(sdpW(328), -2, Gravity.END | Gravity.TOP));
        configurePanelContainerStyle(false);
        buildWallpaperPreviewHost();
    }

    // =========================================================================
    // WALLPAPER LIVE HOME PREVIEW (Static Wallpaper & Solid Color pickers)
    // =========================================================================

    private void buildWallpaperPreviewHost() {
        int screenW = getResources().getDisplayMetrics().widthPixels;
        int margin = dp(28);
        int w = Math.min(dp(560), screenW - sdpW(346) - margin * 2);
        if (w < dp(240)) w = dp(240);

        wallpaperPreviewHost = new LinearLayout(this);
        wallpaperPreviewHost.setOrientation(LinearLayout.VERTICAL);
        wallpaperPreviewHost.setClipChildren(false);
        wallpaperPreviewHost.setClipToPadding(false);
        wallpaperPreviewHost.setVisibility(View.GONE);

        wallpaperPreviewView = new HomePreviewView(this);
        wallpaperPreviewHost.addView(wallpaperPreviewView, new LinearLayout.LayoutParams(w, w * 9 / 16));

        wallpaperPreviewCaption = text(13, "sans-serif-bold", Color.WHITE);
        wallpaperPreviewCaption.setIncludeFontPadding(false);
        wallpaperPreviewCaption.setSingleLine(true);
        wallpaperPreviewCaption.setEllipsize(TextUtils.TruncateAt.END);
        wallpaperPreviewHost.addView(wallpaperPreviewCaption, llp(-1, -2, dp(4), dp(12), 0, 0));

        TextView hint = text(10.5f, "sans-serif", 0xFF9AA0A6);
        hint.setText("Home screen preview • Press OK to apply");
        hint.setIncludeFontPadding(false);
        wallpaperPreviewHost.addView(hint, llp(-1, -2, dp(4), dp(3), 0, 0));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, -2, Gravity.START | Gravity.CENTER_VERTICAL);
        lp.leftMargin = margin;
        rootLayout.addView(wallpaperPreviewHost, lp);
    }

    private void showWallpaperPreview() {
        if (wallpaperPreviewHost == null) return;
        wallpaperPreviewView.setDock(loadPreviewDock());
        wallpaperPreviewView.refreshClock();
        if (rootLayout != null) rootLayout.setBackgroundColor(0xE00C0F14);
        if (mainCardFrame != null) mainCardFrame.setVisibility(View.INVISIBLE);
        if (leftColumn != null) leftColumn.setVisibility(View.GONE);
        if (wallpaperPreviewHost.getVisibility() != View.VISIBLE) {
            wallpaperPreviewHost.setAlpha(0f);
            wallpaperPreviewHost.setVisibility(View.VISIBLE);
            wallpaperPreviewHost.animate().alpha(1f).setDuration(160).start();
        }
    }

    private void hideWallpaperPreview() {
        if (wallpaperPreviewHost == null || wallpaperPreviewHost.getVisibility() != View.VISIBLE) return;
        wallpaperPreviewHost.animate().cancel();
        wallpaperPreviewHost.setVisibility(View.GONE);
        previewRequestToken++;
        if (pendingPreviewRunnable != null) {
            handler.removeCallbacks(pendingPreviewRunnable);
            pendingPreviewRunnable = null;
        }
        if (rootLayout != null) rootLayout.setBackgroundColor(0x55000000);
        if (isSlidePanelOpen() && currentPanelIsDrawer && !openedDirectlyFromHome && mainCardFrame != null) {
            mainCardFrame.setVisibility(View.VISIBLE);
            mainCardFrame.setAlpha(0.25f);
        }
        if (leftColumn != null && !openedDirectlyFromHome && isLeftMediaPlayerVisible()) {
            leftColumn.setVisibility(View.VISIBLE);
        }
    }

    private void attachPreviewFocus(View row, Runnable onFocused) {
        final View.OnFocusChangeListener orig = row.getOnFocusChangeListener();
        row.setOnFocusChangeListener((v, has) -> {
            if (orig != null) orig.onFocusChange(v, has);
            if (has) onFocused.run();
        });
    }

    private void previewSolidColor(int color, String name) {
        if (wallpaperPreviewView == null) return;
        wallpaperPreviewView.setSolid(color);
        wallpaperPreviewCaption.setText("Preview • " + name);
    }

    private void previewStaticWallpaper(final String fname, String label, boolean immediate) {
        if (wallpaperPreviewView == null) return;
        wallpaperPreviewCaption.setText("Preview • " + label);
        Bitmap cached = previewBitmapCache.get(fname);
        if (cached != null) {
            wallpaperPreviewView.setWallpaper(cached);
            return;
        }
        if (pendingPreviewRunnable != null) handler.removeCallbacks(pendingPreviewRunnable);
        final int token = ++previewRequestToken;
        pendingPreviewRunnable = () -> new Thread(() -> {
            final Bitmap bm = decodePreviewAsset(fname);
            handler.post(() -> {
                if (bm == null) return;
                previewBitmapCache.put(fname, bm);
                if (token == previewRequestToken && wallpaperPreviewView != null) {
                    wallpaperPreviewView.setWallpaper(bm);
                }
            });
        }).start();
        if (immediate) {
            handler.post(pendingPreviewRunnable);
        } else {
            handler.postDelayed(pendingPreviewRunnable, 100L);
        }
    }

    private Bitmap decodePreviewAsset(String fname) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = getAssets().open("wallpapers/" + fname)) {
                BitmapFactory.decodeStream(is, null, bounds);
            }
            int sample = 1;
            while (bounds.outWidth / (sample * 2) >= 960) sample *= 2;
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.RGB_565;
            try (InputStream is = getAssets().open("wallpapers/" + fname)) {
                return BitmapFactory.decodeStream(is, null, opts);
            }
        } catch (Exception e) {
            return null;
        }
    }

    /** Reads the user's real Favorites dock (same prefs/defaults as the Home screen). */
    private List<HomePreviewView.DockItem> loadPreviewDock() {
        PackageManager pm = getPackageManager();
        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        List<String> pkgs = new ArrayList<>();
        if (sp.contains("dock_slots_v1")) {
            String[] parts = sp.getString("dock_slots_v1", "").split("\\|", -1);
            for (int i = 0; i < 5; i++) {
                pkgs.add(i < parts.length && parts[i] != null ? parts[i].trim() : "");
            }
        } else {
            Set<String> seen = new HashSet<>();
            for (String p : getResources().getStringArray(R.array.dock_apps)) {
                if (pkgs.size() >= 5) break;
                if (resolvePreviewDockItem(pm, p) != null && seen.add(p)) pkgs.add(p);
            }
            while (pkgs.size() < 5) pkgs.add("");
        }
        List<HomePreviewView.DockItem> items = new ArrayList<>();
        for (String pkg : pkgs) items.add(resolvePreviewDockItem(pm, pkg));
        return items;
    }

    private HomePreviewView.DockItem resolvePreviewDockItem(PackageManager pm, String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        if (MainActivity.VIRTUAL_PKG_GOOGLE_TV_HOME.equals(pkg)) {
            HomePreviewView.DockItem item = new HomePreviewView.DockItem();
            item.banner = true;
            item.art = MainActivity.createGoogleTvHomeBannerDrawable(this);
            item.archived = false;
            item.label = "Google TV Home";
            return item;
        }
        try {
            Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER).setPackage(pkg);
            List<ResolveInfo> list = pm.queryIntentActivities(q, 0);
            if (list.isEmpty()) {
                q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(pkg);
                list = pm.queryIntentActivities(q, 0);
            }
            if (list.isEmpty()) return null;
            ResolveInfo ri = list.get(0);
            ActivityInfo ai = ri.activityInfo;
            Drawable banner = ai.loadBanner(pm);
            if (banner == null) banner = ai.applicationInfo.loadBanner(pm);
            HomePreviewView.DockItem item = new HomePreviewView.DockItem();
            item.banner = banner != null;
            item.art = banner != null ? banner : ri.loadIcon(pm);
            item.archived = MainActivity.isActivityArchived(pm, ai);
            item.label = String.valueOf(ri.loadLabel(pm));
            return item;
        } catch (Exception e) {
            return null;
        }
    }

    private void configurePanelContainerStyle(boolean asAndroidTvDrawer) {
        currentPanelIsDrawer = asAndroidTvDrawer;
        float fs = getSystemFontScale();
        int topMargin = fs > 1.12f ? dp(26) : dp(34);
        int endMargin = fs > 1.12f ? dp(28) : dp(32);

        if (asAndroidTvDrawer) {
            int drawerWidth = sdpW(346);
            GradientDrawable dBg = new GradientDrawable();
            dBg.setCornerRadii(new float[]{dp(22), dp(22), 0, 0, 0, 0, dp(22), dp(22)});
            dBg.setColor(0xF6181C24);
            dBg.setStroke(dp(1), 0x2AFFFFFF);
            slidePanelContainer.setBackground(dBg);
            slidePanelContainer.setElevation(dp(24));
            slidePanelContainer.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth() + dp(22), view.getHeight(), dp(22));
                }
            });

            slideScrollView.setMaxHeightPx(0);
            slideScrollView.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
            slideContentLayout.setPadding(dp(20), dp(22), dp(20), dp(24));

            FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(drawerWidth, -1, Gravity.END);
            dlp.setMargins(0, 0, 0, 0);
            slidePanelContainer.setLayoutParams(dlp);
        } else {
            int cardWidth = sdpW(328);
            GradientDrawable fBg = new GradientDrawable();
            fBg.setCornerRadius(dp(20));
            fBg.setColor(0xF21C2026);
            fBg.setStroke(dp(1), 0x2AFFFFFF);
            slidePanelContainer.setBackground(fBg);
            slidePanelContainer.setElevation(dp(16));
            slidePanelContainer.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(20));
                }
            });

            int screenH = getResources().getDisplayMetrics().heightPixels;
            int maxCardH = Math.max(dp(280), screenH - topMargin - dp(24));
            slideScrollView.setMaxHeightPx(maxCardH);
            slideScrollView.setLayoutParams(new FrameLayout.LayoutParams(-1, -2));
            slideContentLayout.setPadding(dp(12), dp(12), dp(12), dp(12));

            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(cardWidth, -2, Gravity.END | Gravity.TOP);
            flp.setMargins(0, topMargin, endMargin, 0);
            slidePanelContainer.setLayoutParams(flp);
        }
        slideScrollView.scrollTo(0, 0);
    }

    // =========================================================================
    // WI-FI SLIDE-OVER PANEL (IN-CARD NATIVE OVERLAY)
    // =========================================================================

    private void openWifiPanel() {
        currentActivePanel = "wifi";
        hasInitialWifiFocus = false;
        wifiShowAllNetworks = false;
        activeWifiDetailsSsid = null;
        lastWifiFocusedTag = null;
        refreshWifiUi();
        triggerWifiScan();
        animateOpenSlidePanel(firstWifiFocusableRow, false);
    }

    private void triggerWifiScan() {
        handler.removeCallbacks(wifiScanTimeoutRunnable);
        if (wifiManager != null && wifiManager.isWifiEnabled()) {
            isScanning = true;
            boolean started = false;
            try {
                started = wifiManager.startScan();
            } catch (Exception ignored) {}
            handler.postDelayed(wifiScanTimeoutRunnable, started ? 6000L : 1800L);
        } else {
            isScanning = false;
        }
    }

    private boolean isLocationEnabled() {
        try {
            if (locationManager != null) {
                return locationManager.isLocationEnabled();
            }
        } catch (Exception ignored) {}
        return false;
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void refreshWifiUi() {
        if (!"wifi".equals(currentActivePanel)) return;

        slideContentLayout.removeAllViews();
        firstWifiFocusableRow = null;
        List<View> focusableRows = new ArrayList<>();

        boolean isWifiOn = wifiManager != null && wifiManager.isWifiEnabled();
        WifiInfo currentInfo = isWifiOn && wifiManager != null ? wifiManager.getConnectionInfo() : null;
        NetworkInfo netInfo = connectivityManager != null ? connectivityManager.getActiveNetworkInfo() : null;
        boolean isConnected = isWifiOn && netInfo != null && netInfo.isConnected()
                && netInfo.getType() == ConnectivityManager.TYPE_WIFI;

        String connectedSsid = null;
        if (isConnected && currentInfo != null) {
            String s = currentInfo.getSSID();
            if (s != null && s.startsWith("\"") && s.endsWith("\"") && s.length() >= 2) {
                s = s.substring(1, s.length() - 1);
            }
            if (s != null && !s.equals("<unknown ssid>") && !s.isEmpty()) {
                connectedSsid = s;
            }
        }

        // Header Title & Subtitle (matching Quick Settings compact scale)
        TextView headerTitle = text(16, "sans-serif-bold", Color.WHITE);
        headerTitle.setText("Network & Internet");
        headerTitle.setIncludeFontPadding(false);
        slideContentLayout.addView(headerTitle, llp(-1, -2, dp(2), dp(1), 0, 0));

        TextView headerSubtitle = text(10.5f, "sans-serif", 0xFF9AA0A6);
        headerSubtitle.setIncludeFontPadding(false);
        headerSubtitle.setSingleLine(true);
        headerSubtitle.setEllipsize(TextUtils.TruncateAt.END);
        if (isConnected && connectedSsid != null) {
            headerSubtitle.setText("Connected to " + connectedSsid);
            headerSubtitle.setTextColor(0xFF8AB4F8);
        } else if (isWifiOn) {
            headerSubtitle.setText("Wi-Fi is turned on");
            headerSubtitle.setTextColor(0xFF9AA0A6);
        } else {
            headerSubtitle.setText("Wi-Fi is turned off");
            headerSubtitle.setTextColor(0xFFEA4335);
        }
        slideContentLayout.addView(headerSubtitle, llp(-1, -2, dp(2), dp(2), 0, dp(10)));

        // 1. Wi-Fi Toggle Row with Slider
        View wifiToggleRow = createWifiRow(
                0,
                "Wi-Fi",
                isWifiOn ? "Enabled" : "Disabled",
                0,
                null,
                0,
                createSwitchSlider(isWifiOn),
                v -> {
                    toggleWifi(!isWifiOn);
                    refreshWifiUi();
                }
        );
        wifiToggleRow.setTag("wifi_toggle");
        slideContentLayout.addView(wifiToggleRow);
        focusableRows.add(wifiToggleRow);
        firstWifiFocusableRow = wifiToggleRow;

        // 2. Connected Network (if Wi-Fi is on and connected)
        if (isWifiOn && isConnected && connectedSsid != null) {
            addWifiSectionHeader("CONNECTED NETWORK");

            String freq = (currentInfo != null && currentInfo.getFrequency() >= 4900) ? "5 GHz" : "2.4 GHz";
            int speed = currentInfo != null ? currentInfo.getLinkSpeed() : -1;
            String speedStr = speed > 0 ? (" • " + speed + " Mbps") : "";
            String connectedSub = "Connected • " + freq + speedStr;

            final String finalSsid = connectedSsid;
            View connectedRow = createWifiRow(
                    R.drawable.ic_wifi,
                    connectedSsid,
                    connectedSub,
                    0,
                    "DETAILS",
                    0xFF8AB4F8,
                    null,
                    v -> openWifiNetworkDetails(finalSsid)
            );
            connectedRow.setTag("connected:" + connectedSsid);
            slideContentLayout.addView(connectedRow);
            focusableRows.add(connectedRow);
        }

        // 3. Available Networks (shows first 3 with Show all / See fewer toggle)
        if (isWifiOn) {
            addWifiSectionHeader("AVAILABLE NETWORKS");

            List<ScanResult> scanResults = wifiManager != null ? wifiManager.getScanResults() : null;
            Map<String, ScanResult> uniqueScans = new HashMap<>();
            if (scanResults != null) {
                for (ScanResult sr : scanResults) {
                    if (sr.SSID == null || sr.SSID.trim().isEmpty()) continue;
                    if (connectedSsid != null && sr.SSID.equals(connectedSsid)) continue;

                    ScanResult existing = uniqueScans.get(sr.SSID);
                    if (existing == null || sr.level > existing.level) {
                        uniqueScans.put(sr.SSID, sr);
                    }
                }
            }

            List<ScanResult> sortedScans = new ArrayList<>(uniqueScans.values());
            Collections.sort(sortedScans, (a, b) -> Integer.compare(b.level, a.level));

            if (sortedScans.isEmpty()) {
                boolean locEnabled = isLocationEnabled();
                boolean hasLocPerm = hasLocationPermission();
                if (!locEnabled || !hasLocPerm) {
                    TextView locNotice = text(11, "sans-serif", 0xFFFDE68A);
                    locNotice.setText("Android 14 hides nearby Wi-Fi networks while Location is off. Turn on \"Use Wi-Fi to estimate location\" once to list networks here.");
                    locNotice.setPadding(dp(12), dp(10), dp(12), dp(10));
                    GradientDrawable noticeBg = new GradientDrawable();
                    noticeBg.setCornerRadius(dp(10));
                    noticeBg.setColor(0x26F59E0B);
                    noticeBg.setStroke(dp(1), 0x55FBBF24);
                    locNotice.setBackground(noticeBg);
                    slideContentLayout.addView(locNotice, llp(-1, -2, 0, dp(2), 0, dp(6)));

                    View enableLocRow = createWifiRow(
                            R.drawable.ic_settings,
                            "Enable Location for Wi-Fi Scan",
                            "Opens Privacy → Location settings",
                            0,
                            null,
                            0,
                            null,
                            v -> openLocationSettings()
                    );
                    enableLocRow.setTag("enable_location");
                    slideContentLayout.addView(enableLocRow);
                    focusableRows.add(enableLocRow);

                    View sysListRow = createWifiRow(
                            R.drawable.ic_wifi,
                            "Open System Wi-Fi List",
                            "View & connect in native Android TV panel",
                            0,
                            null,
                            0,
                            null,
                            v -> openWifiSystemPanel()
                    );
                    sysListRow.setTag("sys_wifi_list");
                    slideContentLayout.addView(sysListRow);
                    focusableRows.add(sysListRow);
                } else {
                    TextView scanningNotice = text(12, "sans-serif", 0xFF9AA0A6);
                    scanningNotice.setText(isScanning ? "Scanning for nearby Wi-Fi networks..." : "No other networks found");
                    scanningNotice.setPadding(dp(8), dp(8), dp(8), dp(12));
                    slideContentLayout.addView(scanningNotice);
                }
            } else {
                int maxVisible = wifiShowAllNetworks ? sortedScans.size() : Math.min(3, sortedScans.size());
                for (int i = 0; i < maxVisible; i++) {
                    ScanResult sr = sortedScans.get(i);
                    boolean isSecured = sr.capabilities != null && (sr.capabilities.contains("WPA") || sr.capabilities.contains("WEP") || sr.capabilities.contains("EAP"));
                    String signalDesc = getSignalDescription(sr.level);
                    String sub = signalDesc + (isSecured ? " • Secured" : " • Open");

                    View networkRow = createWifiRow(
                            R.drawable.ic_wifi,
                            sr.SSID,
                            sub,
                            isSecured ? R.drawable.ic_lock : 0,
                            null,
                            0,
                            null,
                            v -> openGoogleTvWifiConnect(sr.SSID)
                    );
                    networkRow.setTag("net:" + sr.SSID);
                    slideContentLayout.addView(networkRow);
                    focusableRows.add(networkRow);
                }

                if (sortedScans.size() > 3) {
                    int remaining = sortedScans.size() - 3;
                    View toggleAllRow = createWifiRow(
                            wifiShowAllNetworks ? R.drawable.ic_expand_less : R.drawable.ic_expand_more,
                            wifiShowAllNetworks ? "See fewer" : "Show all",
                            wifiShowAllNetworks
                                    ? "Show top 3 networks only"
                                    : ("Show " + remaining + " more " + (remaining == 1 ? "network" : "networks")),
                            0,
                            null,
                            0,
                            null,
                            v -> {
                                wifiShowAllNetworks = !wifiShowAllNetworks;
                                lastWifiFocusedTag = "wifi_toggle_show_all";
                                refreshWifiUi();
                            }
                    );
                    toggleAllRow.setTag("wifi_toggle_show_all");
                    slideContentLayout.addView(toggleAllRow);
                    focusableRows.add(toggleAllRow);
                }
            }

            // Refresh Scan Row
            View refreshRow = createWifiRow(
                    R.drawable.ic_refresh,
                    "Refresh Networks",
                    "Scan for nearby Wi-Fi access points",
                    0,
                    null,
                    0,
                    null,
                    v -> {
                        triggerWifiScan();
                        Toast.makeText(this, "Scanning for Wi-Fi networks...", Toast.LENGTH_SHORT).show();
                        handler.postDelayed(this::refreshWifiUi, 1500);
                    }
            );
            refreshRow.setTag("refresh");
            slideContentLayout.addView(refreshRow);
            focusableRows.add(refreshRow);
        }

        // 4. Other Options (Google TV Settings parity)
        addWifiSectionHeader("OTHER OPTIONS");

        View quickConnectRow = createWifiRow(
                R.drawable.ic_qr_connect,
                "Quick Connect",
                "Scan QR code on your phone to connect",
                0,
                null,
                0,
                null,
                v -> openQuickConnectQrScreen()
        );
        quickConnectRow.setTag("quick_connect");
        slideContentLayout.addView(quickConnectRow);
        focusableRows.add(quickConnectRow);

        View addNetworkRow = createWifiRow(
                R.drawable.ic_add,
                "Add new network",
                "Manually configure SSID & credentials",
                0,
                null,
                0,
                null,
                v -> {
                    try {
                        Intent addIntent = new Intent();
                        addIntent.setComponent(new ComponentName("com.android.tv.settings", "com.android.tv.settings.connectivity.AddWifiNetworkActivity"));
                        addIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(addIntent);
                    } catch (Exception e) {
                        openFullNetworkSettings();
                    }
                }
        );
        addNetworkRow.setTag("add");
        slideContentLayout.addView(addNetworkRow);
        focusableRows.add(addNetworkRow);

        boolean scanningAlways = isScanningAlwaysAvailable();
        View scanningAlwaysRow = createWifiRow(
                0,
                "Scanning always available",
                "Let apps scan for networks even when Wi-Fi is off",
                0,
                null,
                0,
                createSwitchSlider(scanningAlways),
                v -> {
                    toggleScanningAlwaysAvailable(!scanningAlways);
                    refreshWifiUi();
                }
        );
        scanningAlwaysRow.setTag("scanning_always");
        slideContentLayout.addView(scanningAlwaysRow);
        focusableRows.add(scanningAlwaysRow);

        View fullSettingsRow = createWifiRow(
                R.drawable.ic_settings,
                "Open Full Network Settings",
                "Advanced Android TV system settings",
                0,
                null,
                0,
                null,
                v -> openFullNetworkSettings()
        );
        fullSettingsRow.setTag("full_settings");
        slideContentLayout.addView(fullSettingsRow);
        focusableRows.add(fullSettingsRow);

        // Chain focusable rows vertically
        chainFocusableRows(focusableRows);

        // Focus retention across background scans and onCreate -> onResume rebuilds
        boolean restored = false;
        if (lastWifiFocusedTag != null) {
            for (int i = 0; i < slideContentLayout.getChildCount(); i++) {
                View child = slideContentLayout.getChildAt(i);
                if (lastWifiFocusedTag.equals(child.getTag())) {
                    final View target = child;
                    target.post(target::requestFocus);
                    restored = true;
                    break;
                }
            }
        }
        if (!restored && firstWifiFocusableRow != null) {
            hasInitialWifiFocus = true;
            final View target = firstWifiFocusableRow;
            target.post(target::requestFocus);
        }
    }

    private void addWifiSectionHeader(String title) {
        addPanelSectionHeader(title);
    }

    private void addPanelSectionHeader(String title) {
        TextView header = text(11, "sans-serif-bold", 0xFF8AB4F8);
        header.setText(title);
        header.setPadding(dp(4), dp(16), 0, dp(6));
        slideContentLayout.addView(header);
    }

    private View createWifiRow(
            int leadingIconRes,
            String title,
            String subtitle,
            int trailingIconRes,
            String badgeText,
            int badgeColor,
            View customTrailingWidget,
            View.OnClickListener onClick
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(9), dp(11), dp(9));
        row.setClipChildren(true);
        row.setClipToPadding(true);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setClickable(true);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(13));
        normalBg.setColor(0x18FFFFFF);
        normalBg.setStroke(dp(1), 0x18FFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(13));
        focusBg.setColor(Color.WHITE);

        row.setBackground(normalBg);

        ImageView leadingIcon = null;
        if (leadingIconRes != 0) {
            leadingIcon = new ImageView(this);
            leadingIcon.setImageResource(leadingIconRes);
            leadingIcon.setColorFilter(0xFF9AA0A6);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(18), dp(18));
            ilp.setMargins(0, 0, dp(9), 0);
            row.addView(leadingIcon, ilp);
        }

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setClipChildren(true);
        textCol.setClipToPadding(true);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.0f));

        TextView titleView = text(12, "sans-serif", Color.WHITE);
        titleView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleView.setText(title);
        titleView.setIncludeFontPadding(false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setMarqueeRepeatLimit(-1);
        textCol.addView(titleView);

        TextView subView = null;
        if (subtitle != null && !subtitle.isEmpty()) {
            subView = text(10, "sans-serif", 0xFF9AA0A6);
            subView.setText(subtitle);
            subView.setIncludeFontPadding(false);
            subView.setSingleLine(true);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            subView.setMarqueeRepeatLimit(-1);
            subView.setPadding(0, dp(2), 0, 0);
            textCol.addView(subView);
        }
        row.addView(textCol);

        ImageView trailingIcon = null;
        if (trailingIconRes != 0) {
            trailingIcon = new ImageView(this);
            trailingIcon.setImageResource(trailingIconRes);
            trailingIcon.setColorFilter(0xFF80868B);
            LinearLayout.LayoutParams tlpIcon = new LinearLayout.LayoutParams(dp(16), dp(16));
            tlpIcon.setMargins(dp(7), 0, dp(2), 0);
            row.addView(trailingIcon, tlpIcon);
        }

        TextView badgeView = null;
        if (badgeText != null && !badgeText.isEmpty()) {
            badgeView = text(10, "sans-serif-bold", badgeColor != 0 ? badgeColor : Color.WHITE);
            badgeView.setText(badgeText);
            badgeView.setIncludeFontPadding(false);
            badgeView.setPadding(dp(8), dp(3), dp(8), dp(3));

            GradientDrawable bgb = new GradientDrawable();
            bgb.setCornerRadius(dp(8));
            bgb.setColor(0x28FFFFFF);
            badgeView.setBackground(bgb);
            row.addView(badgeView);
        }

        if (customTrailingWidget != null) {
            row.addView(customTrailingWidget);
        }

        final ImageView finalLeadIcon = leadingIcon;
        final ImageView finalTrailIcon = trailingIcon;
        final TextView finalSubView = subView;
        final TextView finalBadgeView = badgeView;
        final View finalSlider = customTrailingWidget;

        row.setOnFocusChangeListener((v, hasFocus) -> {
            setMarqueeActive(titleView, hasFocus);
            if (finalSubView != null) setMarqueeActive(finalSubView, hasFocus);
            if (hasFocus) {
                lastWifiFocusedTag = v.getTag();
                row.setBackground(focusBg);
                titleView.setTextColor(0xFF101214);
                if (finalSubView != null) finalSubView.setTextColor(0xFF3C4043);
                if (finalLeadIcon != null) finalLeadIcon.setColorFilter(0xFF101214);
                if (finalTrailIcon != null) finalTrailIcon.setColorFilter(0xFF3C4043);
                if (finalBadgeView != null) {
                    finalBadgeView.setTextColor(0xFF101214);
                    GradientDrawable bf = new GradientDrawable();
                    bf.setCornerRadius(dp(8));
                    bf.setColor(0x22000000);
                    finalBadgeView.setBackground(bf);
                }
                if (finalSlider != null && finalSlider.getTag() instanceof Object[]) {
                    Object[] tag = (Object[]) finalSlider.getTag();
                    GradientDrawable trBg = (GradientDrawable) tag[0];
                    GradientDrawable thBg = (GradientDrawable) tag[1];
                    boolean checked = (Boolean) tag[2];
                    trBg.setColor(checked ? 0xFF1A73E8 : 0xFFDADCE0);
                    thBg.setColor(checked ? 0xFFFFFFFF : 0xFF5F6368);
                }
            } else {
                row.setBackground(normalBg);
                titleView.setTextColor(Color.WHITE);
                if (finalSubView != null) finalSubView.setTextColor(0xFF9AA0A6);
                if (finalLeadIcon != null) finalLeadIcon.setColorFilter(0xFF9AA0A6);
                if (finalTrailIcon != null) finalTrailIcon.setColorFilter(0xFF80868B);
                if (finalBadgeView != null) {
                    finalBadgeView.setTextColor(badgeColor != 0 ? badgeColor : Color.WHITE);
                    GradientDrawable bf = new GradientDrawable();
                    bf.setCornerRadius(dp(8));
                    bf.setColor(0x28FFFFFF);
                    finalBadgeView.setBackground(bf);
                }
                if (finalSlider != null && finalSlider.getTag() instanceof Object[]) {
                    Object[] tag = (Object[]) finalSlider.getTag();
                    GradientDrawable trBg = (GradientDrawable) tag[0];
                    GradientDrawable thBg = (GradientDrawable) tag[1];
                    boolean checked = (Boolean) tag[2];
                    trBg.setColor(checked ? 0xFF8AB4F8 : 0xFF3C4043);
                    thBg.setColor(checked ? 0xFFFFFFFF : 0xFF9AA0A6);
                }
            }
        });

        row.setOnClickListener(onClick);

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, dp(3), 0, dp(3));
        row.setLayoutParams(rlp);

        return row;
    }

    private FrameLayout createSwitchSlider(boolean isChecked) {
        FrameLayout track = new FrameLayout(this);
        track.setLayoutParams(new LinearLayout.LayoutParams(dp(44), dp(24)));

        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setCornerRadius(dp(12));
        trackBg.setColor(isChecked ? 0xFF8AB4F8 : 0xFF3C4043);
        track.setBackground(trackBg);

        View thumb = new View(this);
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(dp(18), dp(18));
        tlp.gravity = Gravity.CENTER_VERTICAL;
        tlp.leftMargin = isChecked ? dp(22) : dp(4);

        GradientDrawable thumbBg = new GradientDrawable();
        thumbBg.setShape(GradientDrawable.OVAL);
        thumbBg.setColor(isChecked ? Color.WHITE : 0xFF9AA0A6);
        thumb.setBackground(thumbBg);

        track.addView(thumb, tlp);
        track.setTag(new Object[]{trackBg, thumbBg, isChecked});
        return track;
    }

    private void toggleWifi(boolean enable) {
        if (wifiManager == null) return;
        boolean changed = false;
        try {
            changed = wifiManager.setWifiEnabled(enable);
        } catch (Exception ignored) {}
        if (!changed) {
            // Android 10-14 blocks third-party apps from calling setWifiEnabled() and returns false silently.
            // Open Android TV's native Network slide-in drawer so the toggle works immediately.
            openWifiSystemPanel();
            return;
        }
        handler.postDelayed(this::refreshWifiUi, 500);
    }

    private void openWifiSystemPanel() {
        try {
            Intent panelIntent = new Intent(Settings.Panel.ACTION_WIFI);
            panelIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(panelIntent);
        } catch (Exception e) {
            openFullNetworkSettings();
        }
    }

    private void openLocationSettings() {
        try {
            Intent locIntent = new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS);
            locIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(locIntent);
        } catch (Exception e) {
            openFullNetworkSettings();
        }
    }

    private boolean isScanningAlwaysAvailable() {
        try {
            return Settings.Global.getInt(getContentResolver(), "wifi_scan_always_enabled", 0) == 1;
        } catch (Exception e) {
            return false;
        }
    }

    private void toggleScanningAlwaysAvailable(boolean enable) {
        try {
            Settings.Global.putInt(getContentResolver(), "wifi_scan_always_enabled", enable ? 1 : 0);
            if (isScanningAlwaysAvailable() == enable) {
                return;
            }
        } catch (Exception ignored) {}
        Toast.makeText(this, "Opening Network settings to change scanning...", Toast.LENGTH_SHORT).show();
        openWifiSystemPanel();
    }

    private String getSignalDescription(int rssi) {
        if (rssi >= -55) return "Excellent signal";
        if (rssi >= -68) return "Good signal";
        if (rssi >= -80) return "Fair signal";
        return "Weak signal";
    }

    /**
     * Opens Wi-Fi Details inline inside the floating card (matching Bluetooth Device Details — no center popup).
     */
    private void openWifiNetworkDetails(String ssid) {
        if (ssid == null || ssid.isEmpty()) return;
        activeWifiDetailsSsid = ssid;
        lastWifiFocusedTag = "connected:" + ssid;
        currentActivePanel = "wifi_details";
        View first = refreshWifiDetailsUi(true);
        if (first != null) {
            first.post(first::requestFocus);
        }
    }

    private View refreshWifiDetailsUi(boolean initialOpen) {
        if (!"wifi_details".equals(currentActivePanel)) return null;

        boolean isWifiOn = wifiManager != null && wifiManager.isWifiEnabled();
        WifiInfo info = isWifiOn && wifiManager != null ? wifiManager.getConnectionInfo() : null;
        NetworkInfo netInfo = connectivityManager != null ? connectivityManager.getActiveNetworkInfo() : null;
        boolean isConnected = isWifiOn && netInfo != null && netInfo.isConnected()
                && netInfo.getType() == ConnectivityManager.TYPE_WIFI;

        if (!isConnected) {
            activeWifiDetailsSsid = null;
            currentActivePanel = "wifi";
            refreshWifiUi();
            return firstWifiFocusableRow;
        }

        String ssid = activeWifiDetailsSsid;
        if (info != null && info.getSSID() != null) {
            String raw = info.getSSID();
            if (raw.startsWith("\"") && raw.endsWith("\"") && raw.length() >= 2) {
                raw = raw.substring(1, raw.length() - 1);
            }
            if (!raw.isEmpty() && !"<unknown ssid>".equals(raw)) {
                ssid = raw;
                activeWifiDetailsSsid = raw;
            }
        }
        if (ssid == null || ssid.isEmpty()) ssid = "Wi-Fi Network";

        Object prevFocusedTag = null;
        View currFocus = slideContentLayout.findFocus();
        if (currFocus != null) prevFocusedTag = currFocus.getTag();

        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);
        List<View> focusableRows = new ArrayList<>();

        TextView title = text(16, "sans-serif-bold", Color.WHITE);
        title.setText(ssid);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        slideContentLayout.addView(title, llp(-1, -2, dp(2), dp(1), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF8AB4F8);
        sub.setIncludeFontPadding(false);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setText("Connected • Press BACK for Wi-Fi list");
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(2), 0, dp(6)));

        addPanelSectionHeader("ACTIONS");
        final String finalSsid = ssid;
        final WifiInfo finalInfo = info;

        View forgetRow = createPanelRow(
                R.drawable.ic_delete,
                "Forget network",
                "Disconnect and remove saved credentials",
                false,
                () -> forgetConnectedWifiNetwork(finalSsid, finalInfo)
        );
        forgetRow.setTag("wfd_forget");
        slideContentLayout.addView(forgetRow);
        focusableRows.add(forgetRow);

        View netSettingsRow = createPanelRow(
                R.drawable.ic_settings,
                "Network settings",
                "IP settings, proxy & advanced options",
                false,
                this::openFullNetworkSettings
        );
        netSettingsRow.setTag("wfd_settings");
        slideContentLayout.addView(netSettingsRow);
        focusableRows.add(netSettingsRow);

        // Network Information Section (matches Bluetooth Device Details card style)
        int ip = info != null ? info.getIpAddress() : 0;
        String ipStr = ip != 0
                ? String.format(Locale.US, "%d.%d.%d.%d",
                        (ip & 0xff), (ip >> 8 & 0xff), (ip >> 16 & 0xff), (ip >> 24 & 0xff))
                : "Unavailable";
        int freqMhz = info != null ? info.getFrequency() : 0;
        String freqLabel = freqMhz >= 4900 ? ("5 GHz (" + freqMhz + " MHz)")
                : (freqMhz > 0 ? ("2.4 GHz (" + freqMhz + " MHz)") : "Unavailable");
        int speed = info != null ? info.getLinkSpeed() : 0;
        int rssi = info != null ? info.getRssi() : 0;
        String sigLabel = getShortSignalLabel(rssi) + (rssi != 0 ? (" (" + rssi + " dBm)") : "");
        String mac = info != null ? info.getMacAddress() : null;
        if (mac == null || mac.isEmpty() || "02:00:00:00:00:00".equals(mac)) {
            mac = "Private / Randomized";
        }

        addPanelSectionHeader("NETWORK INFORMATION");
        addDeviceInfoRow("Status", "Connected", 0xFF81C995);
        addDeviceInfoRow("Signal strength", sigLabel);
        addDeviceInfoRow("Frequency", freqLabel);
        if (speed > 0) {
            addDeviceInfoRow("Link speed", speed + " Mbps");
        }
        addDeviceInfoRow("IP address", ipStr);
        addDeviceInfoRow("MAC address", mac);

        chainFocusableRows(focusableRows);
        if (!initialOpen && prevFocusedTag != null) {
            restorePanelFocus(focusableRows, prevFocusedTag);
        }
        return !focusableRows.isEmpty() ? focusableRows.get(0) : null;
    }

    private String getShortSignalLabel(int rssi) {
        if (rssi >= -55) return "Excellent";
        if (rssi >= -68) return "Good";
        if (rssi >= -80) return "Fair";
        return "Weak";
    }

    private void forgetConnectedWifiNetwork(String ssid, WifiInfo info) {
        boolean removed = false;
        try {
            if (wifiManager != null && info != null && info.getNetworkId() != -1) {
                wifiManager.disconnect();
                removed = wifiManager.removeNetwork(info.getNetworkId());
                if (removed) {
                    wifiManager.saveConfiguration();
                }
            }
        } catch (Exception ignored) {}

        if (removed) {
            Toast.makeText(this, "Forgot " + ssid, Toast.LENGTH_SHORT).show();
            activeWifiDetailsSsid = null;
            currentActivePanel = "wifi";
            refreshWifiUi();
        } else {
            // Android 10–14 restricts third-party apps from forgetting user-saved Wi-Fi networks directly.
            Toast.makeText(this, "Opening Google TV Network settings to forget " + ssid + "...", Toast.LENGTH_SHORT).show();
            openFullNetworkSettings();
        }
    }

    /**
     * Launches Google TV's native Wi-Fi connection screen directly instead of showing a custom password popup.
     * Note: Android 14 gates single-SSID WifiConnectionActivity behind signature-only NETWORK_SETTINGS,
     * so opening Google TV's native NetworkActivity lets the user connect using the official TV keyboard & QR flow.
     */
    private void openGoogleTvWifiConnect(String ssid) {
        Toast.makeText(this, "Select \"" + ssid + "\" in Google TV Wi-Fi to connect", Toast.LENGTH_SHORT).show();
        openWifiSystemPanel();
    }

    /**
     * Launches Google TV's native Quick Connect (Wi-Fi Easy Connect QR code) screen directly.
     */
    private void openQuickConnectQrScreen() {
        try {
            Intent qrIntent = new Intent("com.android.settings.wifi.action.ADD_WIFI_NETWORK");
            qrIntent.setComponent(new ComponentName("com.android.tv.settings",
                    "com.android.tv.settings.connectivity.AddWifiNetworkActivity"));
            qrIntent.putExtra("com.android.tv.settings.connectivity.type", "easyconnect");
            qrIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(qrIntent);
            dismissAndFinish();
        } catch (Exception e) {
            Toast.makeText(this, "Opening Google TV Network settings...", Toast.LENGTH_SHORT).show();
            openFullNetworkSettings();
        }
    }

    private void openFullNetworkSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_WIFI_SETTINGS);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    // =========================================================================
    // SLEEP TIMER SLIDE-OVER PANEL
    // =========================================================================

    private void openSleepTimerPanel() {
        currentActivePanel = "sleep";
        slideContentLayout.removeAllViews();
        List<View> focusableRows = new ArrayList<>();

        TextView title = text(16, "sans-serif-bold", Color.WHITE);
        title.setText("Sleep Timer");
        title.setIncludeFontPadding(false);
        slideContentLayout.addView(title, llp(-1, -2, dp(2), dp(1), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Put TV to sleep after elapsed time");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(2), 0, dp(10)));

        int[] durations = {0, 15, 30, 45, 60, 90, 120};
        int activeDuration = SleepTimerManager.getDurationMinutes();

        for (int i = 0; i < durations.length; i++) {
            final int minutes = durations[i];
            boolean isSelected = (minutes == 0 && activeDuration == 0) || (minutes > 0 && minutes == activeDuration);
            String label = SleepTimerManager.formatDuration(minutes);

            View row = createRadioOptionRow(label, isSelected, () -> {
                SleepTimerManager.setTimer(this, minutes);
                updateTileSubtitles();
                closeSlidePanel();
            });

            focusableRows.add(row);
            slideContentLayout.addView(row, llp(-1, -2, 0, 0, 0, dp(6)));
        }

        chainFocusableRows(focusableRows);
        animateOpenSlidePanel(!focusableRows.isEmpty() ? focusableRows.get(0) : null, false);
    }

    // =========================================================================
    // AUDIO OUTPUT FLOATING PANEL (REAL SWITCHING + LIVE AUTO-UPDATE)
    // =========================================================================

    private void openAudioOutputPanel() {
        currentActivePanel = "audio";
        lastAudioFocusedTag = null;
        View first = refreshAudioOutputUi(true);
        animateOpenSlidePanel(first, false);
    }

    private View refreshAudioOutputUi(boolean initialOpen) {
        if (!"audio".equals(currentActivePanel)) return null;
        slideContentLayout.removeAllViews();
        List<View> focusableRows = new ArrayList<>();

        TextView title = text(16, "sans-serif-bold", Color.WHITE);
        title.setText("Audio Output");
        title.setIncludeFontPadding(false);
        slideContentLayout.addView(title, llp(-1, -2, dp(2), dp(1), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Choose sound playback device");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(2), 0, dp(6)));

        String activeAudio = getActiveAudioOutputName();
        boolean isHdmiActive = "TV Speakers (HDMI)".equals(activeAudio);

        // 1. Output Devices Section
        addPanelSectionHeader("OUTPUT DEVICES");
        View hdmiRow = createRadioPanelRow(
                R.drawable.ic_volume,
                "TV Speakers (HDMI)",
                isHdmiActive ? "Active output" : "Switch audio back to TV speakers",
                isHdmiActive,
                () -> switchAudioToHdmi()
        );
        hdmiRow.setTag("audio_hdmi");
        attachFocusTagTracker(hdmiRow, false);
        slideContentLayout.addView(hdmiRow);
        focusableRows.add(hdmiRow);

        // 2. Bluetooth Audio Devices Section
        List<BluetoothDevice> audioDevices = getPairedAudioDevices();
        if (!audioDevices.isEmpty()) {
            addPanelSectionHeader("BLUETOOTH AUDIO");
            for (BluetoothDevice dev : audioDevices) {
                String devName = getDeviceDisplayName(dev);
                boolean isConn = isDeviceConnected(dev);
                boolean isActiveOut = !isHdmiActive && (devName.equalsIgnoreCase(activeAudio)
                        || (dev.getName() != null && dev.getName().equalsIgnoreCase(activeAudio))
                        || isAudioDeviceActive(dev));

                String rowSub = isActiveOut
                        ? "Connected • Active output"
                        : (isConn ? "Connected • Press OK to route audio" : "Paired • Press OK to connect");
                View btRow = createRadioPanelRow(
                        getBluetoothDeviceIconRes(dev),
                        devName,
                        rowSub,
                        isActiveOut,
                        () -> switchAudioToBluetooth(dev)
                );
                btRow.setTag("audio_bt:" + dev.getAddress());
                attachFocusTagTracker(btRow, false);
                slideContentLayout.addView(btRow);
                focusableRows.add(btRow);
            }
        }

        // 3. Other Options Section
        addPanelSectionHeader("OTHER OPTIONS");
        View sysSwitchRow = createPanelRow(
                R.drawable.ic_volume,
                "System Audio Switcher",
                "Open Android TV native output switcher",
                false,
                this::openSystemMediaOutputDialog
        );
        sysSwitchRow.setTag("audio_sys_switcher");
        attachFocusTagTracker(sysSwitchRow, false);
        slideContentLayout.addView(sysSwitchRow);
        focusableRows.add(sysSwitchRow);

        View addRow = createPanelRow(
                R.drawable.ic_add,
                "Connect another device",
                "Pair new speakers or headphones",
                false,
                this::launchAddAccessoryScreen
        );
        addRow.setTag("audio_add_device");
        attachFocusTagTracker(addRow, false);
        slideContentLayout.addView(addRow);
        focusableRows.add(addRow);

        chainFocusableRows(focusableRows);
        if (!initialOpen) {
            restorePanelFocus(focusableRows, lastAudioFocusedTag);
        }
        return !focusableRows.isEmpty() ? focusableRows.get(0) : null;
    }

    // =========================================================================
    // BLUETOOTH PANEL (MULTI-DEVICE CONNECTED + LIVE AUTO-UPDATE + DETAILS)
    // =========================================================================

    private void openBluetoothPanel() {
        closeDetailGatt();
        currentActivePanel = "bluetooth";
        activeDetailsDevice = null;
        lastBtFocusedTag = null;
        View first = refreshBluetoothUi(true);
        animateOpenSlidePanel(first, false);
    }

    private View refreshBluetoothUi(boolean initialOpen) {
        if (!"bluetooth".equals(currentActivePanel)) return null;
        slideContentLayout.removeAllViews();
        List<View> focusableRows = new ArrayList<>();

        TextView title = text(16, "sans-serif-bold", Color.WHITE);
        title.setText("Bluetooth");
        title.setIncludeFontPadding(false);
        slideContentLayout.addView(title, llp(-1, -2, dp(2), dp(1), 0, 0));

        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        boolean btOn = adapter != null && adapter.isEnabled();
        TextView sub = text(10.5f, "sans-serif", btOn ? 0xFF9AA0A6 : 0xFFEA4335);
        sub.setIncludeFontPadding(false);
        sub.setText(btOn ? "Connected and paired accessories" : "Bluetooth is turned off");
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(2), 0, dp(6)));

        List<BluetoothDevice> connectedDevs = new ArrayList<>();
        List<BluetoothDevice> pairedDevs = new ArrayList<>();
        Set<String> seenAddrs = new HashSet<>();

        if (btOn) {
            // Collect ALL bonded devices and classify every connected one accurately across GATT/A2DP/HFP/HID
            Set<BluetoothDevice> bonded = null;
            try {
                bonded = adapter.getBondedDevices();
            } catch (Exception ignored) {}

            if (bonded != null) {
                for (BluetoothDevice dev : bonded) {
                    if (dev == null || !seenAddrs.add(dev.getAddress())) continue;
                    if (isDeviceConnected(dev)) {
                        connectedDevs.add(dev);
                    } else {
                        pairedDevs.add(dev);
                    }
                }
            }
            // Also include any GATT-connected devices not yet seen
            try {
                if (bluetoothManager != null) {
                    for (BluetoothDevice dev : bluetoothManager.getConnectedDevices(BluetoothProfile.GATT)) {
                        if (dev != null && seenAddrs.add(dev.getAddress())) {
                            connectedDevs.add(dev);
                        }
                    }
                }
            } catch (Exception ignored) {}

            // Fallback heuristic if adapter reports connected but per-device queries were hidden
            if (connectedDevs.isEmpty() && getAdapterConnectionState(adapter) == BluetoothAdapter.STATE_CONNECTED) {
                for (BluetoothDevice dev : new ArrayList<>(pairedDevs)) {
                    String n = getDeviceDisplayName(dev);
                    if (n.toLowerCase(Locale.ROOT).contains("remote")) {
                        connectedDevs.add(dev);
                        pairedDevs.remove(dev);
                        break;
                    }
                }
            }
        }

        Collections.sort(connectedDevs, (a, b) -> getDeviceDisplayName(a).compareToIgnoreCase(getDeviceDisplayName(b)));
        Collections.sort(pairedDevs, (a, b) -> getDeviceDisplayName(a).compareToIgnoreCase(getDeviceDisplayName(b)));

        // 1. Connected Devices Section (shows ALL connected devices with device-specific icons & right-side DETAILS)
        if (!connectedDevs.isEmpty()) {
            addPanelSectionHeader(connectedDevs.size() == 1 ? "CONNECTED DEVICE" : "CONNECTED DEVICES");
            for (final BluetoothDevice dev : connectedDevs) {
                String name = getDeviceDisplayName(dev);
                int bat = getDeviceBattery(dev);
                String subText = bat >= 0 ? ("Connected • Battery " + bat + "%") : "Connected";

                View connRow = createPanelRowWithBadge(
                        getBluetoothDeviceIconRes(dev),
                        name,
                        subText,
                        "DETAILS",
                        0xFF8AB4F8,
                        () -> openBluetoothDeviceDetails(dev)
                );
                connRow.setTag("bt_dev:" + dev.getAddress());
                attachFocusTagTracker(connRow, true);
                slideContentLayout.addView(connRow);
                focusableRows.add(connRow);
            }
        }

        // 2. Paired (Disconnected) Accessories Section
        if (!pairedDevs.isEmpty()) {
            addPanelSectionHeader("PAIRED ACCESSORIES");
            for (final BluetoothDevice dev : pairedDevs) {
                String name = getDeviceDisplayName(dev);
                View row = createPanelRowWithBadge(
                        getBluetoothDeviceIconRes(dev),
                        name,
                        "Disconnected",
                        "DETAILS",
                        0xFFBDC1C6,
                        () -> openBluetoothDeviceDetails(dev)
                );
                row.setTag("bt_dev:" + dev.getAddress());
                attachFocusTagTracker(row, true);
                slideContentLayout.addView(row);
                focusableRows.add(row);
            }
        }

        // 3. Other Options Section
        addPanelSectionHeader("OTHER OPTIONS");
        View pairRow = createPanelRow(
                R.drawable.ic_add,
                "Pair remote or accessory",
                "Search for nearby Bluetooth devices",
                false,
                this::launchAddAccessoryScreen
        );
        pairRow.setTag("bt_pair");
        attachFocusTagTracker(pairRow, true);
        slideContentLayout.addView(pairRow);
        focusableRows.add(pairRow);

        View remoteButtonsRow = createPanelRow(
                R.drawable.ic_dpad,
                "Set up remote buttons",
                "Control volume, power & input on TVs",
                false,
                this::launchSetUpRemoteButtons
        );
        remoteButtonsRow.setTag("bt_setup_remote_buttons");
        attachFocusTagTracker(remoteButtonsRow, true);
        slideContentLayout.addView(remoteButtonsRow);
        focusableRows.add(remoteButtonsRow);

        View settingsRow = createPanelRow(
                R.drawable.ic_settings,
                "More Bluetooth settings",
                "Open system connected devices",
                false,
                this::launchConnectedDevices
        );
        settingsRow.setTag("bt_more_settings");
        attachFocusTagTracker(settingsRow, true);
        slideContentLayout.addView(settingsRow);
        focusableRows.add(settingsRow);

        chainFocusableRows(focusableRows);
        if (!initialOpen) {
            restorePanelFocus(focusableRows, lastBtFocusedTag);
        }
        return !focusableRows.isEmpty() ? focusableRows.get(0) : null;
    }

    // =========================================================================
    // BLUETOOTH DEVICE DETAILS SUB-PANEL (RENAME, FORGET, BATTERY, FIRMWARE, MAC)
    // =========================================================================

    private void openBluetoothDeviceDetails(BluetoothDevice dev) {
        if (dev == null) return;
        closeDetailGatt();
        activeDetailsDevice = dev;
        lastBtFocusedTag = "bt_dev:" + dev.getAddress();
        currentActivePanel = "bt_details";

        if (isDeviceConnected(dev)) {
            readGattDeviceDetails(dev);
        }

        View first = refreshBluetoothDeviceDetailsUi(true);
        if (first != null) {
            first.post(first::requestFocus);
        }
    }

    private View refreshBluetoothDeviceDetailsUi(boolean initialOpen) {
        if (!"bt_details".equals(currentActivePanel) || activeDetailsDevice == null) return null;

        // If device was unbonded/forgotten while details view was open, return to Bluetooth list
        try {
            if (activeDetailsDevice.getBondState() == BluetoothDevice.BOND_NONE && !isDeviceConnected(activeDetailsDevice)) {
                closeDetailGatt();
                activeDetailsDevice = null;
                currentActivePanel = "bluetooth";
                View first = refreshBluetoothUi(false);
                if (first != null) first.post(first::requestFocus);
                return first;
            }
        } catch (Exception ignored) {}

        final BluetoothDevice dev = activeDetailsDevice;
        final String addr = dev.getAddress() != null ? dev.getAddress() : "Unavailable";
        final String name = getDeviceDisplayName(dev);
        final boolean connected = isDeviceConnected(dev);
        final int battery = getDeviceBattery(dev);
        final String firmware = getDeviceFirmwareDisplay(dev, connected);

        Object prevFocusedTag = null;
        View currFocus = slideContentLayout.findFocus();
        if (currFocus != null) prevFocusedTag = currFocus.getTag();

        slideContentLayout.removeAllViews();
        List<View> focusableRows = new ArrayList<>();

        TextView title = text(16, "sans-serif-bold", Color.WHITE);
        title.setText(name);
        title.setIncludeFontPadding(false);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        slideContentLayout.addView(title, llp(-1, -2, dp(2), dp(1), 0, 0));

        TextView sub = text(10.5f, "sans-serif", connected ? 0xFF8AB4F8 : 0xFF9AA0A6);
        sub.setIncludeFontPadding(false);
        sub.setText(connected ? "Connected • Press BACK for Bluetooth list" : "Disconnected • Press BACK for Bluetooth list");
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(2), 0, dp(6)));

        // Actions Section
        addPanelSectionHeader("ACTIONS");

        boolean isRemote = isRemoteDevice(dev);

        // Never show Disconnect for TV remotes (prevents locking out the user's remote); only show Forget (and Rename).
        if (!isRemote) {
            View connRow = createPanelRow(
                    getBluetoothDeviceIconRes(dev),
                    connected ? "Disconnect" : "Connect",
                    connected ? "Disconnect this Bluetooth device" : "Connect to this Bluetooth device",
                    false,
                    () -> {
                        if (connected) {
                            disconnectBluetoothDevice(dev);
                        } else {
                            connectBluetoothDevice(dev);
                        }
                    }
            );
            connRow.setTag("btd_conn");
            slideContentLayout.addView(connRow);
            focusableRows.add(connRow);
        }

        View renameRow = createPanelRow(
                R.drawable.ic_edit,
                "Rename",
                "Change device display name",
                false,
                () -> showRenameBluetoothDialog(dev)
        );
        renameRow.setTag("btd_rename");
        slideContentLayout.addView(renameRow);
        focusableRows.add(renameRow);

        View forgetRow = createPanelRow(
                R.drawable.ic_delete,
                "Forget",
                "Unpair this device from TV",
                false,
                () -> showForgetBluetoothDialog(dev)
        );
        forgetRow.setTag("btd_forget");
        slideContentLayout.addView(forgetRow);
        focusableRows.add(forgetRow);

        // Device Information Section (matching Android TV Connected Device Details)
        addPanelSectionHeader("DEVICE INFORMATION");
        addDeviceInfoRow("Battery level", battery >= 0 ? (battery + "%") : (connected ? "Not reported" : "Unavailable"));
        addDeviceInfoRow("Firmware version", firmware);
        if (isRemote) {
            boolean updatePending = MediaMonitorService.hasPendingRemoteFirmwareUpdate();
            String swStatus = updatePending ? "Update available" : (connected ? "Up to date" : "Connect to check");
            int swColor = updatePending ? 0xFFFBBF24 : (connected ? 0xFF81C995 : 0xFF9AA0A6);
            addDeviceInfoRow("Remote software", swStatus, swColor);
        }
        addDeviceInfoRow("Bluetooth address", addr);

        chainFocusableRows(focusableRows);
        if (!initialOpen && prevFocusedTag != null) {
            restorePanelFocus(focusableRows, prevFocusedTag);
        }
        return !focusableRows.isEmpty() ? focusableRows.get(0) : null;
    }

    private void addDeviceInfoRow(String label, String value) {
        addDeviceInfoRow(label, value, Color.WHITE);
    }

    private void addDeviceInfoRow(String label, String value, int valueColor) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(10), dp(12), dp(10));
        row.setFocusable(false);

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        bg.setColor(0x0EFFFFFF);
        bg.setStroke(dp(1), 0x10FFFFFF);
        row.setBackground(bg);

        TextView lblView = text(11.5f, "sans-serif", 0xFF9AA0A6);
        lblView.setText(label);
        lblView.setIncludeFontPadding(false);
        lblView.setSingleLine(true);
        LinearLayout.LayoutParams ll = new LinearLayout.LayoutParams(0, -2, 1f);
        ll.setMargins(0, 0, dp(8), 0);
        row.addView(lblView, ll);

        TextView valView = text(11.5f, "sans-serif-medium", valueColor);
        valView.setText(value);
        valView.setIncludeFontPadding(false);
        valView.setSingleLine(true);
        valView.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(valView, new LinearLayout.LayoutParams(-2, -2));

        slideContentLayout.addView(row, llp(-1, -2, 0, dp(3), 0, dp(3)));
    }

    private void attachFocusTagTracker(View row, boolean isBtPanel) {
        View.OnFocusChangeListener existing = row.getOnFocusChangeListener();
        row.setOnFocusChangeListener((v, hasFocus) -> {
            if (existing != null) existing.onFocusChange(v, hasFocus);
            if (hasFocus) {
                if (isBtPanel) lastBtFocusedTag = v.getTag();
                else lastAudioFocusedTag = v.getTag();
            }
        });
    }

    private void restorePanelFocus(List<View> rows, Object targetTag) {
        if (rows == null || rows.isEmpty()) return;
        if (targetTag != null) {
            for (View r : rows) {
                if (targetTag.equals(r.getTag())) {
                    r.requestFocus();
                    return;
                }
            }
        }
        rows.get(0).requestFocus();
    }

    /**
     * Chains focusable rows vertically and confines horizontal focus so D-Pad does not escape.
     */
    private void chainFocusableRows(List<View> rows) {
        for (int i = 0; i < rows.size(); i++) {
            View row = rows.get(i);
            row.setId(View.generateViewId());
            if (i > 0) {
                row.setNextFocusUpId(rows.get(i - 1).getId());
            }
            if (i < rows.size() - 1) {
                row.setNextFocusDownId(rows.get(i + 1).getId());
            }
            row.setNextFocusLeftId(row.getId());
            row.setNextFocusRightId(row.getId());
        }
    }

    /**
     * Taller option card with Material Radio Button icon (used in Sleep Timer).
     */
    private View createRadioOptionRow(String label, boolean isSelected, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(13), dp(13), dp(13), dp(13));
        row.setClipChildren(true);
        row.setClipToPadding(true);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setClickable(true);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(13));
        normalBg.setColor(0x18FFFFFF);
        normalBg.setStroke(dp(1), 0x18FFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(13));
        focusBg.setColor(Color.WHITE);

        row.setBackground(normalBg);

        TextView labelView = text(12.5f, "sans-serif", Color.WHITE);
        labelView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        labelView.setText(label);
        labelView.setIncludeFontPadding(false);
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        labelView.setMarqueeRepeatLimit(-1);
        row.addView(labelView, new LinearLayout.LayoutParams(0, -2, 1f));

        ImageView radioIcon = new ImageView(this);
        radioIcon.setImageResource(isSelected ? R.drawable.ic_radio_checked : R.drawable.ic_radio_unchecked);
        radioIcon.setColorFilter(isSelected ? 0xFF8AB4F8 : 0x66FFFFFF);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(19), dp(19));
        rlp.setMargins(dp(8), 0, 0, 0);
        row.addView(radioIcon, rlp);

        row.setOnFocusChangeListener((v, has) -> {
            row.setBackground(has ? focusBg : normalBg);
            labelView.setTextColor(has ? 0xFF111111 : Color.WHITE);
            setMarqueeActive(labelView, has);
            radioIcon.setColorFilter(has
                    ? (isSelected ? 0xFF1A73E8 : 0xFF5F6368)
                    : (isSelected ? 0xFF8AB4F8 : 0x66FFFFFF));
        });

        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    /**
     * Unified row with Material Radio Button icon (used in Audio Output & Remote Action Picker).
     */
    private View createPanelRow(int leadingIconRes, String title, String subtitle, boolean showCheckmark, Runnable onClick) {
        return createPanelRowInternal(leadingIconRes, null, title, subtitle, null, 0, showCheckmark, false, false, false, false, onClick);
    }

    /**
     * Unified row with interactive Android TV switch slider (e.g. Home Settings Quick Panel toggles).
     */
    private View createTogglePanelRow(int leadingIconRes, String title, String subtitle, boolean isChecked, Runnable onClick) {
        return createPanelRowInternal(leadingIconRes, null, title, subtitle, null, 0, false, false, false, true, isChecked, onClick);
    }

    private View createRadioPanelRow(int leadingIconRes, String title, String subtitle, boolean isSelected, Runnable onClick) {
        return createPanelRowInternal(leadingIconRes, null, title, subtitle, null, 0, false, true, isSelected, false, false, onClick);
    }

    private View createRadioPanelRowWithDrawable(Drawable leadingDrawable, String title, String subtitle, boolean isSelected, Runnable onClick) {
        return createPanelRowInternal(0, leadingDrawable, title, subtitle, null, 0, false, true, isSelected, false, false, onClick);
    }

    private View createPanelRowWithBadge(int leadingIconRes, String title, String subtitle, String badgeText, int badgeColor, Runnable onClick) {
        return createPanelRowInternal(leadingIconRes, null, title, subtitle, badgeText, badgeColor, false, false, false, false, false, onClick);
    }

    private View createPanelRowInternal(
            int leadingIconRes,
            Drawable leadingDrawable,
            String title,
            String subtitle,
            String badgeText,
            int badgeColor,
            boolean showCheckmark,
            boolean showRadio,
            boolean isSelected,
            boolean showToggle,
            boolean toggleChecked,
            Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(11), dp(9), dp(11), dp(9));
        row.setClipChildren(true);
        row.setClipToPadding(true);
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setClickable(true);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(13));
        normalBg.setColor(0x18FFFFFF);
        normalBg.setStroke(dp(1), 0x18FFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(13));
        focusBg.setColor(Color.WHITE);

        row.setBackground(normalBg);

        ImageView leadingIcon = null;
        if (leadingDrawable != null) {
            ImageView appIcon = new ImageView(this);
            appIcon.setImageDrawable(leadingDrawable);
            appIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            appIcon.setClipToOutline(true);
            appIcon.setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(5));
                }
            });
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
            ilp.setMargins(0, 0, dp(10), 0);
            row.addView(appIcon, ilp);
        } else if (leadingIconRes != 0) {
            leadingIcon = new ImageView(this);
            leadingIcon.setImageResource(leadingIconRes);
            leadingIcon.setColorFilter(0xFF9AA0A6);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(18), dp(18));
            ilp.setMargins(0, 0, dp(9), 0);
            row.addView(leadingIcon, ilp);
        }

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setClipChildren(true);
        textCol.setClipToPadding(true);
        textCol.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1.0f));

        TextView titleView = text(12, "sans-serif", Color.WHITE);
        titleView.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleView.setText(title);
        titleView.setIncludeFontPadding(false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setMarqueeRepeatLimit(-1);
        textCol.addView(titleView);

        TextView subView = null;
        if (subtitle != null && !subtitle.isEmpty()) {
            subView = text(10, "sans-serif", 0xFF9AA0A6);
            subView.setText(subtitle);
            subView.setIncludeFontPadding(false);
            subView.setSingleLine(true);
            subView.setEllipsize(TextUtils.TruncateAt.END);
            subView.setMarqueeRepeatLimit(-1);
            subView.setPadding(0, dp(2), 0, 0);
            textCol.addView(subView);
        }
        row.addView(textCol);

        TextView badgeView = null;
        if (badgeText != null && !badgeText.isEmpty()) {
            badgeView = text(10, "sans-serif-bold", badgeColor != 0 ? badgeColor : Color.WHITE);
            badgeView.setText(badgeText);
            badgeView.setIncludeFontPadding(false);
            badgeView.setPadding(dp(8), dp(3), dp(8), dp(3));
            GradientDrawable bgb = new GradientDrawable();
            bgb.setCornerRadius(dp(8));
            bgb.setColor(0x28FFFFFF);
            badgeView.setBackground(bgb);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            blp.setMargins(dp(8), 0, 0, 0);
            row.addView(badgeView, blp);
        }

        ImageView radioView = null;
        TextView checkView = null;
        FrameLayout toggleView = null;
        if (showToggle) {
            toggleView = createSwitchSlider(toggleChecked);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(dp(44), dp(24));
            tlp.setMargins(dp(8), 0, 0, 0);
            row.addView(toggleView, tlp);
        } else if (showRadio) {
            radioView = new ImageView(this);
            radioView.setImageResource(isSelected ? R.drawable.ic_radio_checked : R.drawable.ic_radio_unchecked);
            radioView.setColorFilter(isSelected ? 0xFF8AB4F8 : 0x66FFFFFF);
            LinearLayout.LayoutParams rlpIcon = new LinearLayout.LayoutParams(dp(19), dp(19));
            rlpIcon.setMargins(dp(8), 0, 0, 0);
            row.addView(radioView, rlpIcon);
        } else if (showCheckmark) {
            checkView = text(12.5f, "sans-serif-bold", 0xFF8AB4F8);
            checkView.setText("✓");
            checkView.setIncludeFontPadding(false);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-2, -2);
            clp.setMargins(dp(8), 0, 0, 0);
            row.addView(checkView, clp);
        }

        final ImageView finalIcon = leadingIcon;
        final TextView finalSub = subView;
        final TextView finalBadge = badgeView;
        final ImageView finalRadio = radioView;
        final TextView finalCheck = checkView;
        final FrameLayout finalToggle = toggleView;

        row.setOnFocusChangeListener((v, has) -> {
            row.setBackground(has ? focusBg : normalBg);
            titleView.setTextColor(has ? 0xFF101214 : Color.WHITE);
            setMarqueeActive(titleView, has);
            if (finalSub != null) {
                finalSub.setTextColor(has ? 0xFF3C4043 : 0xFF9AA0A6);
                setMarqueeActive(finalSub, has);
            }
            if (finalIcon != null) finalIcon.setColorFilter(has ? 0xFF101214 : 0xFF9AA0A6);
            if (finalBadge != null) {
                finalBadge.setTextColor(has ? 0xFF101214 : (badgeColor != 0 ? badgeColor : Color.WHITE));
                GradientDrawable bf = new GradientDrawable();
                bf.setCornerRadius(dp(8));
                bf.setColor(has ? 0x22000000 : 0x28FFFFFF);
                finalBadge.setBackground(bf);
            }
            if (finalRadio != null) {
                finalRadio.setColorFilter(has
                        ? (isSelected ? 0xFF1A73E8 : 0xFF5F6368)
                        : (isSelected ? 0xFF8AB4F8 : 0x66FFFFFF));
            }
            if (finalCheck != null) finalCheck.setTextColor(has ? 0xFF1A73E8 : 0xFF8AB4F8);
            if (finalToggle != null && finalToggle.getTag() instanceof Object[]) {
                Object[] tag = (Object[]) finalToggle.getTag();
                GradientDrawable trBg = (GradientDrawable) tag[0];
                GradientDrawable thBg = (GradientDrawable) tag[1];
                boolean checked = (Boolean) tag[2];
                if (has) {
                    trBg.setColor(checked ? 0xFF1A73E8 : 0xFFDADCE0);
                    thBg.setColor(checked ? 0xFFFFFFFF : 0xFF5F6368);
                } else {
                    trBg.setColor(checked ? 0xFF8AB4F8 : 0xFF3C4043);
                    thBg.setColor(checked ? 0xFFFFFFFF : 0xFF9AA0A6);
                }
            }
        });

        row.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, dp(3), 0, dp(3));
        row.setLayoutParams(rlp);
        return row;
    }

    private void animateOpenSlidePanel(View focusTarget, boolean asAndroidTvDrawer) {
        configurePanelContainerStyle(asAndroidTvDrawer);

        if (mainCardFrame != null) {
            mainCardFrame.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            if (openedDirectlyFromHome) {
                mainCardFrame.setVisibility(View.GONE);
            } else if (asAndroidTvDrawer) {
                mainCardFrame.setVisibility(View.VISIBLE);
                mainCardFrame.animate().alpha(0.25f).setDuration(180).start();
            } else {
                // Floating card replaces Quick Settings cleanly in-place (no ghost Quick Settings card behind it!)
                mainCardFrame.animate().cancel();
                mainCardFrame.setAlpha(0f);
                mainCardFrame.setVisibility(View.INVISIBLE);
            }
        }
        if (leftColumn != null) {
            leftColumn.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            if (openedDirectlyFromHome || !isLeftMediaPlayerVisible()) {
                leftColumn.setVisibility(View.GONE);
            } else {
                leftColumn.setVisibility(View.VISIBLE);
                leftColumn.animate().alpha(0.25f).setDuration(180).start();
            }
        }

        slidePanelContainer.animate().cancel();
        slidePanelContainer.setVisibility(View.VISIBLE);
        if (asAndroidTvDrawer) {
            slidePanelContainer.setAlpha(1f);
            slidePanelContainer.setTranslationX(sdpW(370));
            slidePanelContainer.animate()
                    .translationX(0f)
                    .setDuration(220)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        } else {
            slidePanelContainer.setAlpha(0f);
            slidePanelContainer.setTranslationX(dp(18));
            slidePanelContainer.animate()
                    .alpha(1f)
                    .translationX(0f)
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .start();
        }

        if (focusTarget != null) {
            focusTarget.post(() -> focusTarget.requestFocus());
        }
    }

    private void closeSlidePanel() {
        if (!isSlidePanelOpen()) return;
        hideWallpaperPreview();

        closeDetailGatt();
        activeDetailsDevice = null;
        activeWifiDetailsSsid = null;
        currentActivePanel = null;

        if (openedDirectlyFromHome) {
            slidePanelContainer.setVisibility(View.GONE);
            return;
        }

        if (mainCardFrame != null) {
            mainCardFrame.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            mainCardFrame.setVisibility(View.VISIBLE);
            mainCardFrame.animate().alpha(1.0f).setDuration(180).start();
        }
        if (leftColumn != null) {
            leftColumn.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
            if (isLeftMediaPlayerVisible()) {
                leftColumn.setVisibility(View.VISIBLE);
                leftColumn.animate().alpha(1.0f).setDuration(180).start();
            } else {
                leftColumn.setVisibility(View.GONE);
            }
        }

        if (currentPanelIsDrawer) {
            slidePanelContainer.animate()
                    .translationX(sdpW(370))
                    .setDuration(180)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> slidePanelContainer.setVisibility(View.GONE))
                    .start();
        } else {
            slidePanelContainer.animate()
                    .alpha(0f)
                    .translationX(dp(14))
                    .setDuration(150)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        slidePanelContainer.setVisibility(View.GONE);
                        slidePanelContainer.setAlpha(1f);
                        slidePanelContainer.setTranslationX(0f);
                    })
                    .start();
        }

        if (lastFocusedTile != null) {
            lastFocusedTile.post(() -> lastFocusedTile.requestFocus());
        } else if (wifiTile != null) {
            wifiTile.post(() -> wifiTile.requestFocus());
        }
    }

    private boolean isSlidePanelOpen() {
        return slidePanelContainer != null && slidePanelContainer.getVisibility() == View.VISIBLE;
    }

    /**
     * Refreshes the subtitle text on each of the 4 tiles to reflect real-time hardware status.
     */
    private void updateTileSubtitles() {
        String wifiStatus = getConnectedWifiSsid();
        String sleepStatus = SleepTimerManager.getStatusText();
        if (wifiSubtitleView != null) {
            wifiSubtitleView.setText(wifiStatus);
        }
        if (btSubtitleView != null) {
            btSubtitleView.setText(getConnectedBluetoothDevice());
        }
        if (sleepSubtitleView != null) {
            sleepSubtitleView.setText(sleepStatus);
        }
        if (screensaverSubtitleView != null) {
            screensaverSubtitleView.setText("Ambient Mode");
        }
        String activeAudio = getActiveAudioOutputName();
        if (audioSubtitleView != null) {
            audioSubtitleView.setText(activeAudio);
        }
        if (mediaPlayerView != null) {
            mediaPlayerView.updateAudioOutputLabel(activeAudio);
        }
        if (launcherSettingsSubtitleView != null) {
            launcherSettingsSubtitleView.setText("Layout & Remote");
        }
        if (notificationsCardView != null) {
            boolean wifiOff = "Off".equalsIgnoreCase(wifiStatus);
            boolean wifiDisc = "Disconnected".equalsIgnoreCase(wifiStatus);
            String lowBatName = null;
            int lowBatPct = -1;
            try {
                BluetoothAdapter btAd = BluetoothAdapter.getDefaultAdapter();
                if (btAd != null && btAd.isEnabled()) {
                    Set<BluetoothDevice> bonded = btAd.getBondedDevices();
                    if (bonded != null) {
                        for (BluetoothDevice d : bonded) {
                            if (isDeviceConnected(d)) {
                                int b = getDeviceBattery(d);
                                if (b >= 0 && b <= 20) {
                                    lowBatName = getDeviceDisplayName(d);
                                    lowBatPct = b;
                                    break;
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
            notificationsCardView.updateSystemTvAlerts(wifiOff, wifiDisc, lowBatName, lowBatPct, sleepStatus);
        }
    }

    private void startScreensaver() {
        dismissAndFinish();
        try {
            Intent intent = new Intent("com.google.android.pano.action.SLEEP");
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (Exception e) {
            try {
                Intent intent = new Intent();
                intent.setComponent(new ComponentName("com.android.tv.settings", "com.android.tv.settings.device.display.daydream.DaydreamVoiceAction"));
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
            } catch (Exception e2) {
                try {
                    Intent intent = new Intent("com.google.android.tv.settings.ambient");
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(intent);
                } catch (Exception e3) {
                    try {
                        Intent intent = new Intent(Settings.ACTION_DREAM_SETTINGS);
                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(intent);
                    } catch (Exception ignored) {}
                }
            }
        }
    }

    private String getConnectedWifiSsid() {
        try {
            if (wifiManager == null || !wifiManager.isWifiEnabled()) {
                return "Off";
            }
            NetworkInfo netInfo = connectivityManager != null ? connectivityManager.getActiveNetworkInfo() : null;
            if (netInfo != null && netInfo.isConnected() && netInfo.getType() == ConnectivityManager.TYPE_WIFI) {
                WifiInfo wifiInfo = wifiManager.getConnectionInfo();
                if (wifiInfo != null) {
                    String ssid = wifiInfo.getSSID();
                    if (ssid != null && ssid.startsWith("\"") && ssid.endsWith("\"") && ssid.length() >= 2) {
                        ssid = ssid.substring(1, ssid.length() - 1);
                    }
                    if (ssid != null && !ssid.isEmpty() && !ssid.equals("<unknown ssid>")) {
                        return ssid;
                    }
                }
                return "Connected";
            }
            return "Disconnected";
        } catch (Exception e) {
            return "Wi-Fi";
        }
    }

    private String getDeviceDisplayName(BluetoothDevice dev) {
        if (dev == null) return "Bluetooth Device";
        try {
            String alias = dev.getAlias();
            if (alias != null && !alias.trim().isEmpty()) return alias.trim();
        } catch (Exception ignored) {}
        try {
            String name = dev.getName();
            if (name != null && !name.trim().isEmpty()) return name.trim();
        } catch (Exception ignored) {}
        String addr = dev.getAddress();
        return addr != null ? addr : "Bluetooth Device";
    }

    private String getConnectedBluetoothDevice() {
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                return "Off";
            }
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded == null || bonded.isEmpty()) {
                return "No devices";
            }
            List<BluetoothDevice> connected = new ArrayList<>();
            for (BluetoothDevice dev : bonded) {
                if (isDeviceConnected(dev)) {
                    connected.add(dev);
                }
            }
            if (!connected.isEmpty()) {
                // Prioritize connected audio device name if present, else show first + count
                BluetoothDevice primary = connected.get(0);
                for (BluetoothDevice d : connected) {
                    BluetoothClass cls = d.getBluetoothClass();
                    if (cls != null && cls.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO) {
                        primary = d;
                        break;
                    }
                }
                String name = getDeviceDisplayName(primary);
                if (connected.size() > 1) {
                    return name + " +" + (connected.size() - 1);
                }
                return name;
            }
            if (getAdapterConnectionState(adapter) == BluetoothAdapter.STATE_CONNECTED) {
                for (BluetoothDevice dev : bonded) {
                    String name = getDeviceDisplayName(dev);
                    if (name.toLowerCase(Locale.ROOT).contains("remote")) {
                        return name;
                    }
                }
                return "Connected";
            }
            return "Disconnected";
        } catch (Exception e) {
            return "Bluetooth";
        }
    }

    private int getAdapterConnectionState(BluetoothAdapter adapter) {
        if (adapter == null) return BluetoothAdapter.STATE_DISCONNECTED;
        try {
            Method mState = adapter.getClass().getMethod("getConnectionState");
            return (Integer) mState.invoke(adapter);
        } catch (Exception ignored) {
            if (adapter.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothProfile.STATE_CONNECTED
                    || adapter.getProfileConnectionState(BluetoothProfile.HEADSET) == BluetoothProfile.STATE_CONNECTED) {
                return BluetoothAdapter.STATE_CONNECTED;
            }
        }
        return BluetoothAdapter.STATE_DISCONNECTED;
    }

    private int getDeviceBattery(BluetoothDevice dev) {
        if (dev == null) return -1;
        String addr = dev.getAddress();
        try {
            Method m = dev.getClass().getMethod("getBatteryLevel");
            Object res = m.invoke(dev);
            if (res instanceof Integer) {
                int lv = (Integer) res;
                if (lv >= 0 && lv <= 100) {
                    if (addr != null) liveBatteryCache.put(addr, lv);
                    return lv;
                }
            }
        } catch (Exception ignored) {}
        if (addr != null && liveBatteryCache.containsKey(addr)) {
            return liveBatteryCache.get(addr);
        }
        return -1;
    }

    private String getDeviceFirmwareDisplay(BluetoothDevice dev, boolean connected) {
        if (dev == null) return "Unavailable";
        String addr = dev.getAddress();
        if (addr != null && liveFirmwareCache.containsKey(addr)) {
            return liveFirmwareCache.get(addr);
        }
        // Try BluetoothDevice.getMetadata(METADATA_SOFTWARE_VERSION = 16 or METADATA_HARDWARE_VERSION = 3)
        try {
            Method getMeta = dev.getClass().getMethod("getMetadata", int.class);
            for (int key : new int[]{16, 3}) {
                Object bytesObj = getMeta.invoke(dev, key);
                if (bytesObj instanceof byte[] && ((byte[]) bytesObj).length > 0) {
                    String val = new String((byte[]) bytesObj, StandardCharsets.UTF_8).trim();
                    if (!val.isEmpty()) {
                        if (addr != null) liveFirmwareCache.put(addr, val);
                        return val;
                    }
                }
            }
        } catch (Exception ignored) {}
        if (!connected) return "Connect to read";
        return activeDetailGatt != null ? "Reading..." : "Not reported by device";
    }

    private void closeDetailGatt() {
        BluetoothGatt g = activeDetailGatt;
        activeDetailGatt = null;
        if (g != null) {
            try { g.disconnect(); } catch (Exception ignored) {}
            try { g.close(); } catch (Exception ignored) {}
        }
    }

    /**
     * Reads BLE GATT Battery Service (0x180F/0x2A19) and Device Information Service
     * Firmware Revision (0x180A/0x2A26) asynchronously, then closes the GATT handle cleanly.
     */
    private void readGattDeviceDetails(final BluetoothDevice dev) {
        if (dev == null) return;
        final String addr = dev.getAddress();
        try {
            activeDetailGatt = dev.connectGatt(this, false, new BluetoothGattCallback() {
                private final List<BluetoothGattCharacteristic> queue = new ArrayList<>();

                @Override
                public void onConnectionStateChange(BluetoothGatt gatt, int status, int newState) {
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        try { gatt.discoverServices(); } catch (Exception e) { finishRead(gatt); }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        finishRead(gatt);
                    }
                }

                @Override
                public void onServicesDiscovered(BluetoothGatt gatt, int status) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finishRead(gatt);
                        return;
                    }
                    BluetoothGattService dis = gatt.getService(UUID_DEVICE_INFO_SERVICE);
                    if (dis != null) {
                        BluetoothGattCharacteristic fw = dis.getCharacteristic(UUID_FIRMWARE_REV);
                        if (fw != null) queue.add(fw);
                    }
                    BluetoothGattService bas = gatt.getService(UUID_BATTERY_SERVICE);
                    if (bas != null) {
                        BluetoothGattCharacteristic bat = bas.getCharacteristic(UUID_BATTERY_LEVEL);
                        if (bat != null) queue.add(bat);
                    }
                    readNext(gatt);
                }

                @Override
                public void onCharacteristicRead(BluetoothGatt gatt, BluetoothGattCharacteristic ch, int status) {
                    if (status == BluetoothGatt.GATT_SUCCESS && ch != null && ch.getValue() != null) {
                        UUID u = ch.getUuid();
                        if (UUID_FIRMWARE_REV.equals(u)) {
                            String fw = new String(ch.getValue(), StandardCharsets.UTF_8).trim();
                            if (!fw.isEmpty() && addr != null) {
                                liveFirmwareCache.put(addr, fw);
                            }
                        } else if (UUID_BATTERY_LEVEL.equals(u) && ch.getValue().length > 0) {
                            int pct = ch.getValue()[0] & 0xFF;
                            if (pct >= 0 && pct <= 100 && addr != null) {
                                liveBatteryCache.put(addr, pct);
                            }
                        }
                    }
                    readNext(gatt);
                }

                private void readNext(BluetoothGatt gatt) {
                    if (queue.isEmpty()) {
                        finishRead(gatt);
                        return;
                    }
                    BluetoothGattCharacteristic next = queue.remove(0);
                    try {
                        if (!gatt.readCharacteristic(next)) {
                            readNext(gatt);
                        }
                    } catch (Exception e) {
                        finishRead(gatt);
                    }
                }

                private void finishRead(BluetoothGatt gatt) {
                    handler.post(() -> {
                        if (activeDetailGatt == gatt) {
                            activeDetailGatt = null;
                        }
                        try { gatt.disconnect(); } catch (Exception ignored) {}
                        try { gatt.close(); } catch (Exception ignored) {}
                        if (isSlidePanelOpen() && "bt_details".equals(currentActivePanel)) {
                            refreshBluetoothDeviceDetailsUi(false);
                        }
                    });
                }
            });
            // Guard timeout: always close GATT if device doesn't respond within 4 seconds
            final BluetoothGatt scheduledGatt = activeDetailGatt;
            handler.postDelayed(() -> {
                if (scheduledGatt != null && activeDetailGatt == scheduledGatt) {
                    closeDetailGatt();
                    if (isSlidePanelOpen() && "bt_details".equals(currentActivePanel)) {
                        refreshBluetoothDeviceDetailsUi(false);
                    }
                }
            }, 4000L);
        } catch (Exception ignored) {
            activeDetailGatt = null;
        }
    }

    private String getActiveAudioOutputName() {
        try {
            if (audioManager != null) {
                AudioDeviceInfo[] devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
                if (devices != null) {
                    for (AudioDeviceInfo dev : devices) {
                        int type = dev.getType();
                        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                                || type == AudioDeviceInfo.TYPE_BLE_HEADSET
                                || type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
                            CharSequence name = dev.getProductName();
                            if (name != null && name.length() > 0) {
                                return name.toString();
                            }
                            return "Bluetooth Audio";
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return "TV Speakers (HDMI)";
    }

    private boolean isAudioDeviceActive(BluetoothDevice btDev) {
        if (btDev == null) return false;
        String addr = btDev.getAddress();
        String dispName = getDeviceDisplayName(btDev);
        String rawName = null;
        try { rawName = btDev.getName(); } catch (Exception ignored) {}

        // 1. Public SDK check via AudioManager output devices (reliable on Android 14)
        try {
            if (audioManager != null) {
                AudioDeviceInfo[] outs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS);
                if (outs != null) {
                    for (AudioDeviceInfo info : outs) {
                        int type = info.getType();
                        if (type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
                                || type == AudioDeviceInfo.TYPE_BLE_HEADSET
                                || type == AudioDeviceInfo.TYPE_BLE_SPEAKER) {
                            String infoAddr = info.getAddress();
                            if (addr != null && infoAddr != null && addr.equalsIgnoreCase(infoAddr)) {
                                return true;
                            }
                            CharSequence pName = info.getProductName();
                            if (pName != null) {
                                String pn = pName.toString();
                                if (dispName.equalsIgnoreCase(pn) || (rawName != null && rawName.equalsIgnoreCase(pn))) {
                                    return true;
                                }
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        // 2. MediaRouter selected live-audio route check
        try {
            MediaRouter mr = (MediaRouter) getSystemService(Context.MEDIA_ROUTER_SERVICE);
            if (mr != null) {
                MediaRouter.RouteInfo sel = mr.getSelectedRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO);
                if (sel != null && sel != mr.getDefaultRoute() && sel.getName() != null) {
                    String rn = sel.getName().toString();
                    if (dispName.equalsIgnoreCase(rn) || (rawName != null && rawName.equalsIgnoreCase(rn))) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {}

        // 3. Fallback: A2DP active/connected check
        try {
            if (a2dpProxy != null && a2dpProxy.getConnectionState(btDev) == BluetoothProfile.STATE_CONNECTED) {
                try {
                    Method getActive = a2dpProxy.getClass().getMethod("getActiveDevice");
                    Object active = getActive.invoke(a2dpProxy);
                    if (active instanceof BluetoothDevice && addr != null) {
                        return addr.equalsIgnoreCase(((BluetoothDevice) active).getAddress());
                    }
                } catch (Exception ignored) {}
                return true;
            }
        } catch (Exception ignored) {}
        return false;
    }

    private List<BluetoothDevice> getPairedAudioDevices() {
        List<BluetoothDevice> list = new ArrayList<>();
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null && adapter.isEnabled()) {
                Set<BluetoothDevice> bonded = adapter.getBondedDevices();
                if (bonded != null) {
                    for (BluetoothDevice dev : bonded) {
                        BluetoothClass btClass = dev.getBluetoothClass();
                        boolean isAudioClass = btClass != null && btClass.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO;
                        boolean isA2dpConn = a2dpProxy != null && a2dpProxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED;
                        if (isAudioClass || isA2dpConn) {
                            list.add(dev);
                        }
                    }
                }
            }
        } catch (Exception ignored) {}
        return list;
    }

    /** Multi-profile connected check across GATT, A2DP, HFP, and reflection fallback. */
    private boolean isDeviceConnected(BluetoothDevice dev) {
        if (dev == null) return false;
        String addr = dev.getAddress();
        try {
            if (a2dpProxy != null && a2dpProxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED) {
                return true;
            }
        } catch (Exception ignored) {}
        try {
            if (headsetProxy != null && headsetProxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED) {
                return true;
            }
        } catch (Exception ignored) {}
        try {
            if (bluetoothManager != null && addr != null) {
                for (int prof : new int[]{BluetoothProfile.GATT, BluetoothProfile.GATT_SERVER}) {
                    for (BluetoothDevice d : bluetoothManager.getConnectedDevices(prof)) {
                        if (d != null && addr.equals(d.getAddress())) return true;
                    }
                }
            }
        } catch (Exception ignored) {}
        try {
            Method m = BluetoothDevice.class.getMethod("isConnected");
            Boolean res = (Boolean) m.invoke(dev);
            return res != null && res;
        } catch (Exception ignored) {
            return false;
        }
    }

    private void switchAudioToHdmi() {
        if ("TV Speakers (HDMI)".equals(getActiveAudioOutputName())) {
            Toast.makeText(this, "TV Speakers (HDMI) is already active", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            MediaRouter mr = (MediaRouter) getSystemService(Context.MEDIA_ROUTER_SERVICE);
            if (mr != null && mr.getDefaultRoute() != null) {
                mr.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, mr.getDefaultRoute());
            }
        } catch (Exception ignored) {}

        // Clear active Bluetooth audio device on Android 13/14+ if permitted
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null) {
                Method rem = adapter.getClass().getMethod("removeActiveDevice", int.class);
                rem.setAccessible(true);
                rem.invoke(adapter, 0); // BluetoothAdapter.ACTIVE_DEVICE_AUDIO
            }
        } catch (Exception ignored) {}

        // Clear active A2DP device and disconnect active A2DP sink so HDMI becomes active immediately
        if (a2dpProxy != null) {
            try {
                Method setActive = a2dpProxy.getClass().getMethod("setActiveDevice", BluetoothDevice.class);
                setActive.setAccessible(true);
                setActive.invoke(a2dpProxy, new Object[]{null});
            } catch (Exception ignored) {}
            try {
                Method disc = a2dpProxy.getClass().getMethod("disconnect", BluetoothDevice.class);
                disc.setAccessible(true);
                for (BluetoothDevice d : a2dpProxy.getConnectedDevices()) {
                    disc.invoke(a2dpProxy, d);
                }
            } catch (Exception ignored) {}
        }

        Toast.makeText(this, "Switching audio to TV Speakers (HDMI)...", Toast.LENGTH_SHORT).show();
        // Refresh silently inside our own Audio Output panel — never pop up Google TV's audio switcher
        handler.postDelayed(() -> {
            updateTileSubtitles();
            refreshBluetoothAndAudioPanelsIfVisible();
        }, 550L);
        handler.postDelayed(() -> {
            updateTileSubtitles();
            refreshBluetoothAndAudioPanelsIfVisible();
        }, 1500L);
    }

    private void switchAudioToBluetooth(BluetoothDevice dev) {
        if (dev == null) return;
        String name = getDeviceDisplayName(dev);
        if (isAudioDeviceActive(dev)) {
            Toast.makeText(this, name + " is already active", Toast.LENGTH_SHORT).show();
            return;
        }

        boolean wasConnected = isDeviceConnected(dev);
        boolean attempted = false;

        try {
            MediaRouter mr = (MediaRouter) getSystemService(Context.MEDIA_ROUTER_SERVICE);
            if (mr != null) {
                int count = mr.getRouteCount();
                String rawName = null;
                try { rawName = dev.getName(); } catch (Exception ignored) {}
                for (int i = 0; i < count; i++) {
                    MediaRouter.RouteInfo ri = mr.getRouteAt(i);
                    if (ri != null && ri.getName() != null
                            && (name.equalsIgnoreCase(ri.getName().toString())
                            || (rawName != null && rawName.equalsIgnoreCase(ri.getName().toString())))) {
                        mr.selectRoute(MediaRouter.ROUTE_TYPE_LIVE_AUDIO, ri);
                        attempted = true;
                        break;
                    }
                }
            }
        } catch (Exception ignored) {}

        if (a2dpProxy != null) {
            try {
                Method conn = a2dpProxy.getClass().getMethod("connect", BluetoothDevice.class);
                conn.setAccessible(true);
                Object r = conn.invoke(a2dpProxy, dev);
                if (r instanceof Boolean && (Boolean) r) attempted = true;
            } catch (Exception ignored) {}
            try {
                Method setAct = a2dpProxy.getClass().getMethod("setActiveDevice", BluetoothDevice.class);
                setAct.setAccessible(true);
                Object r = setAct.invoke(a2dpProxy, dev);
                if (r instanceof Boolean && (Boolean) r) attempted = true;
            } catch (Exception ignored) {}
        }

        // Also attempt Android 13/14+ BluetoothAdapter.setActiveDevice(dev, ACTIVE_DEVICE_AUDIO)
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter != null) {
                Method setAct = adapter.getClass().getMethod("setActiveDevice", BluetoothDevice.class, int.class);
                setAct.setAccessible(true);
                Object r = setAct.invoke(adapter, dev, 0); // ACTIVE_DEVICE_AUDIO
                if (r instanceof Boolean && (Boolean) r) attempted = true;
            }
        } catch (Exception ignored) {}

        if (!attempted) {
            Toast.makeText(this, "Could not connect to " + name + " — ensure it is powered on", Toast.LENGTH_SHORT).show();
            return;
        }

        Toast.makeText(this, wasConnected ? ("Switching audio to " + name + "...") : ("Connecting & switching to " + name + "..."), Toast.LENGTH_SHORT).show();
        // Stay cleanly inside our Audio Output panel while Bluetooth A2DP completes its handshake (never auto-pop Google TV's dialog).
        // AudioDeviceCallback & bluetoothReceiver will also refresh immediately upon connection.
        handler.postDelayed(this::refreshBluetoothAndAudioPanelsIfVisible, 700L);
        handler.postDelayed(this::refreshBluetoothAndAudioPanelsIfVisible, 1700L);
        handler.postDelayed(this::refreshBluetoothAndAudioPanelsIfVisible, 3000L);
    }

    private void openSystemMediaOutputDialog() {
        try {
            Intent i = new Intent("com.android.systemui.TV_MEDIA_OUTPUT_DIALOG");
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            dismissAndFinish();
        } catch (Exception e) {
            try {
                Intent sound = new Intent(Settings.ACTION_SOUND_SETTINGS);
                sound.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(sound);
                dismissAndFinish();
            } catch (Exception e2) {
                launchConnectedDevices();
                dismissAndFinish();
            }
        }
    }

    private void connectBluetoothDevice(BluetoothDevice dev) {
        if (dev == null) return;
        boolean ok = false;
        if (a2dpProxy != null) {
            try {
                Method m = a2dpProxy.getClass().getMethod("connect", BluetoothDevice.class);
                m.setAccessible(true);
                Object r = m.invoke(a2dpProxy, dev);
                if (r instanceof Boolean && (Boolean) r) ok = true;
            } catch (Exception ignored) {}
        }
        if (!ok && headsetProxy != null) {
            try {
                Method m = headsetProxy.getClass().getMethod("connect", BluetoothDevice.class);
                m.setAccessible(true);
                Object r = m.invoke(headsetProxy, dev);
                if (r instanceof Boolean && (Boolean) r) ok = true;
            } catch (Exception ignored) {}
        }
        if (ok) {
            Toast.makeText(this, "Connecting to " + getDeviceDisplayName(dev) + "...", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Opening Bluetooth settings to connect...", Toast.LENGTH_SHORT).show();
            launchConnectedDevices();
        }
    }

    private void disconnectBluetoothDevice(BluetoothDevice dev) {
        if (dev == null) return;
        boolean ok = false;
        if (a2dpProxy != null) {
            try {
                Method m = a2dpProxy.getClass().getMethod("disconnect", BluetoothDevice.class);
                m.setAccessible(true);
                Object r = m.invoke(a2dpProxy, dev);
                if (r instanceof Boolean && (Boolean) r) ok = true;
            } catch (Exception ignored) {}
        }
        if (headsetProxy != null) {
            try {
                Method m = headsetProxy.getClass().getMethod("disconnect", BluetoothDevice.class);
                m.setAccessible(true);
                Object r = m.invoke(headsetProxy, dev);
                if (r instanceof Boolean && (Boolean) r) ok = true;
            } catch (Exception ignored) {}
        }
        if (ok) {
            Toast.makeText(this, "Disconnecting " + getDeviceDisplayName(dev) + "...", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Opening Bluetooth settings to disconnect...", Toast.LENGTH_SHORT).show();
            launchConnectedDevices();
        }
    }

    private void showRenameBluetoothDialog(final BluetoothDevice dev) {
        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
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
        head.setText("Rename Device");
        card.addView(head);

        TextView sub = text(12, "sans-serif", 0xFF9AA0A6);
        sub.setText("Enter a new display name for " + getDeviceDisplayName(dev));
        card.addView(sub, llp(-1, -2, 0, dp(4), 0, dp(14)));

        EditText input = new EditText(this);
        input.setText(getDeviceDisplayName(dev));
        input.setSelection(input.getText().length());
        input.setSingleLine(true);
        input.setTextColor(Color.WHITE);
        input.setHintTextColor(0xFF9AA0A6);
        input.setPadding(dp(14), dp(10), dp(14), dp(10));
        GradientDrawable inBg = new GradientDrawable();
        inBg.setCornerRadius(dp(10));
        inBg.setColor(0x1EFFFFFF);
        inBg.setStroke(dp(1), 0x44FFFFFF);
        input.setBackground(inBg);
        card.addView(input, llp(-1, -2, 0, 0, 0, dp(18)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);

        TextView cancelBtn = dialogPillButton("Cancel", dlg::dismiss);
        TextView saveBtn = dialogPillButton("Save", () -> {
            String newName = input.getText().toString().trim();
            dlg.dismiss();
            if (newName.isEmpty()) return;
            boolean renamed = false;
            try {
                int status = dev.setAlias(newName);
                renamed = (status == 0); // BluetoothStatusCodes.SUCCESS == 0
            } catch (Exception ignored) {}
            if (renamed) {
                Toast.makeText(this, "Renamed to " + newName, Toast.LENGTH_SHORT).show();
                refreshBluetoothAndAudioPanelsIfVisible();
            } else {
                Toast.makeText(this, "Android 14 requires system settings to rename this device", Toast.LENGTH_SHORT).show();
                launchConnectedDevices();
            }
        });

        btnRow.addView(cancelBtn, llp(-2, -2, 0, 0, dp(10), 0));
        btnRow.addView(saveBtn, llp(-2, -2, 0, 0, 0, 0));
        card.addView(btnRow, new LinearLayout.LayoutParams(-1, -2));

        dlg.setContentView(card, new ViewGroup.LayoutParams(dp(440), -2));
        dlg.show();
        input.requestFocus();
    }

    private void showForgetBluetoothDialog(final BluetoothDevice dev) {
        Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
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
        head.setText("Forget " + getDeviceDisplayName(dev) + "?");
        card.addView(head);

        TextView msg = text(13, "sans-serif", 0xCCB3BAC5);
        msg.setText("Your TV will no longer connect automatically to this device. You will need to pair it again.");
        card.addView(msg, llp(-1, -2, 0, dp(8), 0, dp(20)));

        LinearLayout btnRow = new LinearLayout(this);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END);

        TextView cancelBtn = dialogPillButton("Cancel", dlg::dismiss);
        TextView forgetBtn = dialogPillButton("Forget", () -> {
            dlg.dismiss();
            boolean removed = false;
            try {
                Method m = dev.getClass().getMethod("removeBond");
                Object res = m.invoke(dev);
                if (res instanceof Boolean && (Boolean) res) removed = true;
            } catch (Exception ignored) {}
            if (removed) {
                Toast.makeText(this, "Forgot " + getDeviceDisplayName(dev), Toast.LENGTH_SHORT).show();
                closeDetailGatt();
                activeDetailsDevice = null;
                currentActivePanel = "bluetooth";
                View first = refreshBluetoothUi(false);
                if (first != null) first.post(first::requestFocus);
            } else {
                Toast.makeText(this, "Opening Bluetooth settings to forget device...", Toast.LENGTH_SHORT).show();
                launchConnectedDevices();
            }
        });

        cancelBtn.setNextFocusRightId(forgetBtn.getId());
        forgetBtn.setNextFocusLeftId(cancelBtn.getId());
        btnRow.addView(cancelBtn, llp(-2, -2, 0, 0, dp(10), 0));
        btnRow.addView(forgetBtn, llp(-2, -2, 0, 0, 0, 0));
        card.addView(btnRow, new LinearLayout.LayoutParams(-1, -2));

        dlg.setContentView(card, new ViewGroup.LayoutParams(dp(440), -2));
        dlg.show();
        cancelBtn.requestFocus();
    }

    private TextView dialogPillButton(String label, Runnable onClick) {
        TextView btn = text(13, "sans-serif-bold", Color.WHITE);
        btn.setId(View.generateViewId());
        btn.setText(label);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(dp(20), dp(10), dp(20), dp(10));
        btn.setFocusable(true);
        btn.setClickable(true);
        GradientDrawable norm = new GradientDrawable();
        norm.setCornerRadius(dp(12));
        norm.setColor(0x22FFFFFF);
        GradientDrawable foc = new GradientDrawable();
        foc.setCornerRadius(dp(12));
        foc.setColor(Color.WHITE);
        btn.setBackground(norm);
        btn.setOnFocusChangeListener((v, has) -> {
            btn.setBackground(has ? foc : norm);
            btn.setTextColor(has ? 0xFF111111 : Color.WHITE);
        });
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private enum BluetoothDeviceKind {
        REMOTE_OR_CONTROLLER,
        AUDIO,
        KEYBOARD_MOUSE,
        UNKNOWN
    }

    /**
     * Classifies a paired Bluetooth device using BluetoothClass, GATT/Classic UUIDs,
     * active audio profiles, and well-known device name patterns so the UI displays
     * exact hardware icons (D-Pad, Headphones, Keyboard/Mouse, or fallback Bluetooth)
     * and protects remotes from accidental Disconnect.
     */
    private BluetoothDeviceKind classifyBluetoothDevice(BluetoothDevice dev) {
        if (dev == null) return BluetoothDeviceKind.UNKNOWN;
        String name = getDeviceDisplayName(dev).toLowerCase(Locale.ROOT);
        String rawName = "";
        try {
            if (dev.getName() != null) rawName = dev.getName().toLowerCase(Locale.ROOT);
        } catch (Exception ignored) {}
        String combined = name + " " + rawName;

        // 1. Check audio devices first via BluetoothClass, A2DP/HFP profile, UUIDs, and audio keywords
        BluetoothClass btClass = null;
        try { btClass = dev.getBluetoothClass(); } catch (Exception ignored) {}
        if (btClass != null && btClass.getMajorDeviceClass() == BluetoothClass.Device.Major.AUDIO_VIDEO) {
            return BluetoothDeviceKind.AUDIO;
        }
        try {
            if (a2dpProxy != null && a2dpProxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED) {
                return BluetoothDeviceKind.AUDIO;
            }
            if (headsetProxy != null && headsetProxy.getConnectionState(dev) == BluetoothProfile.STATE_CONNECTED) {
                return BluetoothDeviceKind.AUDIO;
            }
        } catch (Exception ignored) {}

        boolean hasAudioUuid = false;
        boolean hasHidUuid = false;
        try {
            ParcelUuid[] uuids = dev.getUuids();
            if (uuids != null) {
                for (ParcelUuid pu : uuids) {
                    if (pu == null || pu.getUuid() == null) continue;
                    String u = pu.getUuid().toString().toLowerCase(Locale.ROOT);
                    if (u.startsWith("0000110b") || u.startsWith("0000110d")
                            || u.startsWith("00001108") || u.startsWith("0000111e")
                            || u.startsWith("0000184e") || u.startsWith("0000184f")
                            || u.startsWith("00001853")) {
                        hasAudioUuid = true;
                    } else if (u.startsWith("00001124") || u.startsWith("00001812")) {
                        hasHidUuid = true;
                    }
                }
            }
        } catch (Exception ignored) {}

        if (hasAudioUuid
                || combined.contains("headphone") || combined.contains("earbud")
                || combined.contains("earphone") || combined.contains("buds")
                || combined.contains("airpod") || combined.contains("pods")
                || combined.contains("speaker") || combined.contains("soundbar")
                || combined.contains("headset") || combined.contains("miniso")
                || combined.contains("jbl") || combined.contains("bose")
                || combined.contains("soundcore") || combined.contains("beats")
                || combined.contains("marshall") || combined.contains("sennheiser")
                || combined.contains("edifier") || combined.contains("sony wh")
                || combined.contains("sony wf") || combined.contains("audio")) {
            return BluetoothDeviceKind.AUDIO;
        }

        // 2. Explicit Keyboard / Mouse check
        if (combined.contains("keyboard") || combined.contains("mouse")
                || combined.contains("trackpad") || combined.contains("touchpad")
                || combined.contains("keychron") || combined.contains("mx keys")
                || combined.contains("mx master") || combined.contains("k380")
                || combined.contains("k400") || combined.contains("logitech")) {
            return BluetoothDeviceKind.KEYBOARD_MOUSE;
        }

        // 3. Explicit Remote / Game Controller check (e.g. Onn-Remote, Google TV Remote, Xbox, DualSense, 8BitDo)
        if (combined.contains("remote") || combined.contains("rcu")
                || combined.contains("onn-") || combined.contains("onn ")
                || combined.contains("chromecast") || combined.contains("google tv")
                || combined.contains("controller") || combined.contains("gamepad")
                || combined.contains("joystick") || combined.contains("xbox")
                || combined.contains("dualshock") || combined.contains("dualsense")
                || combined.contains("pro controller") || combined.contains("joy-con")
                || combined.contains("8bitdo") || combined.contains("stadia")
                || combined.contains("gamesir") || combined.contains("flydigi")) {
            return BluetoothDeviceKind.REMOTE_OR_CONTROLLER;
        }

        // 4. Inspect BluetoothClass Peripheral minor device class bits
        if (btClass != null && btClass.getMajorDeviceClass() == BluetoothClass.Device.Major.PERIPHERAL) {
            int devClass = btClass.getDeviceClass();
            int minor = devClass & 0xFC;
            // Keyboard (0x40), Pointing/Mouse (0x80), Combo (0xC0)
            if ((minor & 0xC0) != 0) {
                return BluetoothDeviceKind.KEYBOARD_MOUSE;
            }
            // Joystick (0x04), Gamepad (0x08), Remote Control (0x0C)
            int lowMinor = devClass & 0x3C;
            if (lowMinor == 0x04 || lowMinor == 0x08 || lowMinor == 0x0C) {
                return BluetoothDeviceKind.REMOTE_OR_CONTROLLER;
            }
        }

        // 5. BLE HID fallback (most Android TV remotes are LE HID devices with uncategorized CoD)
        if (hasHidUuid) {
            return BluetoothDeviceKind.REMOTE_OR_CONTROLLER;
        }
        return BluetoothDeviceKind.UNKNOWN;
    }

    private boolean isRemoteDevice(BluetoothDevice dev) {
        return classifyBluetoothDevice(dev) == BluetoothDeviceKind.REMOTE_OR_CONTROLLER;
    }

    private int getBluetoothDeviceIconRes(BluetoothDevice dev) {
        BluetoothDeviceKind kind = classifyBluetoothDevice(dev);
        if (kind == BluetoothDeviceKind.REMOTE_OR_CONTROLLER) return R.drawable.ic_dpad;
        if (kind == BluetoothDeviceKind.AUDIO) return R.drawable.ic_headphones;
        if (kind == BluetoothDeviceKind.KEYBOARD_MOUSE) return R.drawable.ic_keyboard_mouse;
        return R.drawable.ic_bluetooth;
    }

    private void launchSetUpRemoteButtons() {
        // Primary: Google TV's exact Two-Panel "Set up remote buttons" SliceActivity (requires WRITE_SECURE_SETTINGS)
        try {
            Intent sliceIntent = new Intent("android.settings.SLICE_SETTINGS");
            sliceIntent.setComponent(new ComponentName("com.android.tv.settings",
                    "com.android.tv.settings.slice.SliceActivity"));
            sliceIntent.putExtra("slice_uri", "content://com.google.android.tv.axel.sliceprovider/main");
            sliceIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(sliceIntent);
            dismissAndFinish();
            return;
        } catch (Exception ignored) {}

        // Fallback 1: Axel IR setup wizard (exported, no special permission required)
        try {
            Intent irIntent = new Intent("com.google.android.tv.IR_WIZARD");
            irIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(irIntent);
            dismissAndFinish();
            return;
        } catch (Exception ignored) {}

        // Fallback 2: Connected Devices system screen
        launchConnectedDevices();
    }

    private void launchConnectedDevices() {
        try {
            Intent bIntent = new Intent();
            bIntent.setComponent(new ComponentName("com.droidlogic.android.tv.connecteddevices", "com.google.android.tv.btservices.settings.ConnectedDevicesSettingsActivity"));
            bIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(bIntent);
        } catch (Exception e) {
            launchAddAccessoryScreen();
        }
    }

    private void launchAddAccessoryScreen() {
        try {
            Intent pIntent = new Intent();
            pIntent.setComponent(new ComponentName("com.android.tv.settings", "com.android.tv.settings.accessories.AddAccessoryActivity"));
            pIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(pIntent);
        } catch (Exception e2) {
            launchApp(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    private void launchApp(Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        dismissAndFinish();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        int action = event.getAction();
        if (action == KeyEvent.ACTION_DOWN) {
            pendingInitialEmbeddedPlayFocus = false;
        }

        // Isolate BACK strictly inside QuickSettingsActivity:
        // Consume ACTION_DOWN without finishing, and close strictly on ACTION_UP so
        // the underlying app (e.g., YouTube/Netflix) never receives a leaked ACTION_UP.
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    backPressedInside = true;
                }
                return true;
            }
            if (action == KeyEvent.ACTION_UP) {
                if (backPressedInside) {
                    backPressedInside = false;
                    handleBackDismiss();
                }
                return true;
            }
            return true;
        }

        if (code == KeyEvent.KEYCODE_DPAD_LEFT && isSlidePanelOpen()) {
            if (action == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) {
                    dpadLeftPressedInside = true;
                }
                return true;
            }
            if (action == KeyEvent.ACTION_UP) {
                if (dpadLeftPressedInside) {
                    dpadLeftPressedInside = false;
                    handleBackDismiss();
                }
                return true;
            }
            return true;
        }

        return super.dispatchKeyEvent(event);
    }

    @Override
    public void onBackPressed() {
        handleBackDismiss();
    }

    private void handleBackDismiss() {
        if (isSlidePanelOpen()) {
            // Back inside Wi-Fi Details smoothly returns to the Wi-Fi list inside the same floating card!
            if ("wifi_details".equals(currentActivePanel)) {
                activeWifiDetailsSsid = null;
                currentActivePanel = "wifi";
                refreshWifiUi();
                return;
            }
            // Back inside Bluetooth Device Details smoothly returns to the Bluetooth list!
            if ("bt_details".equals(currentActivePanel)) {
                closeDetailGatt();
                activeDetailsDevice = null;
                currentActivePanel = "bluetooth";
                refreshBluetoothUi(false);
                return;
            }
            // Back inside nested wallpaper sub-pickers returns to Wallpaper menu
            if ("home_settings_wallpaper_static".equals(currentActivePanel)
                    || "home_settings_wallpaper_color".equals(currentActivePanel)) {
                openHomeWallpaperPickerInDrawer();
                return;
            }
            // Back inside Music Player Position returns to the Customize Music Player submenu!
            if ("home_settings_music_pos".equals(currentActivePanel)) {
                openHomeMusicSettingsInDrawer();
                return;
            }
            // Back inside Home Settings sub-pickers smoothly returns to the Home Settings slide-over drawer!
            if ("home_settings_screensaver".equals(currentActivePanel)
                    || "home_settings_wallpaper".equals(currentActivePanel)
                    || "home_settings_music".equals(currentActivePanel)) {
                currentActivePanel = "home_settings";
                View restore = refreshHomeSettingsUi(false);
                if (restore != null) restore.post(restore::requestFocus);
                return;
            }
            closeSlidePanel();
            if (openedDirectlyFromHome) {
                dismissAndFinish();
            }
            return;
        }
        dismissAndFinish();
    }

    private void dismissAndFinish() {
        finish();
        overridePendingTransition(0, 0);
    }

    /**
     * Opens Home Settings as an authentic Android TV right-side slide-over drawer
     * (auto-scaled to system scaling, with inline slide-over sub-pickers).
     */
    private void showLauncherSettingsDialog() {
        currentActivePanel = "home_settings";
        lastHomeSettingsFocusedTag = null;
        View first = refreshHomeSettingsUi(true);
        animateOpenSlidePanel(first, true);
    }

    private View refreshHomeSettingsUi(boolean initialOpen) {
        if (!"home_settings".equals(currentActivePanel)) return null;
        hideWallpaperPreview();
        slideContentLayout.removeAllViews();
        List<View> focusableRows = new ArrayList<>();

        TextView title = text(18, "sans-serif-bold", Color.WHITE);
        title.setText("Home Settings");
        title.setIncludeFontPadding(false);
        slideContentLayout.addView(title, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Customize your home screen, auto screensaver & remote");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(8)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        int ssMins = sp.getInt(MainActivity.PREF_AUTO_SCREENSAVER_MIN, MainActivity.DEFAULT_AUTO_SCREENSAVER_MIN);

        addPanelSectionHeader("HOME SCREEN");
        View rowEditLayout = createPanelRow(
                R.drawable.ic_favorites_layout,
                "Edit Favorites Bar Layout",
                "Move, add, or remove apps on your 5-slot dock",
                false,
                () -> {
                    Intent editIntent = new Intent(this, MainActivity.class);
                    editIntent.setAction("com.mihir.tvhome.ACTION_EDIT_LAYOUT");
                    editIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(editIntent);
                    dismissAndFinish();
                }
        );
        rowEditLayout.setTag("hs_layout");
        slideContentLayout.addView(rowEditLayout);
        focusableRows.add(rowEditLayout);

        View rowAutoSs = createPanelRow(
                R.drawable.ic_screensaver,
                "Auto Screensaver (Home Idle)",
                RemoteActions.getAutoScreensaverLabel(ssMins),
                false,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_screensaver";
                    openHomeScreensaverPickerInDrawer();
                }
        );
        rowAutoSs.setTag("hs_screensaver");
        slideContentLayout.addView(rowAutoSs);
        focusableRows.add(rowAutoSs);

        boolean showRamBoost = sp.getBoolean(MainActivity.PREF_SHOW_RAM_CLEANER, true);

        View rowWallpaper = createPanelRow(
                R.drawable.ic_palette,
                "Wallpaper & Background",
                getWallpaperSummaryLabel(sp),
                false,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_wallpaper";
                    openHomeWallpaperPickerInDrawer();
                }
        );
        rowWallpaper.setTag("hs_wallpaper");
        slideContentLayout.addView(rowWallpaper);
        focusableRows.add(rowWallpaper);

        View rowRamCleaner = createTogglePanelRow(
                R.drawable.ic_ram_boost,
                "Show \"Boost RAM\" in Apps",
                showRamBoost ? "Quickly close background apps to free RAM" : "Hidden from All Apps grid",
                showRamBoost,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_ram_boost";
                    sp.edit().putBoolean(MainActivity.PREF_SHOW_RAM_CLEANER, !showRamBoost).apply();
                    notifyMainActivityPrefsChanged();
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowRamCleaner.setTag("hs_ram_boost");
        slideContentLayout.addView(rowRamCleaner);
        focusableRows.add(rowRamCleaner);

        boolean showGtvHomeApp = sp.getBoolean(MainActivity.PREF_SHOW_GTV_HOME_APP, true);
        View rowGtvHomeApp = createTogglePanelRow(
                R.drawable.ic_google_tv_home,
                "Show \"Google TV\" in Apps",
                showGtvHomeApp ? "Open stock Google TV home screen from All Apps" : "Hidden from All Apps grid",
                showGtvHomeApp,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_gtv_home_app";
                    sp.edit().putBoolean(MainActivity.PREF_SHOW_GTV_HOME_APP, !showGtvHomeApp).apply();
                    notifyMainActivityPrefsChanged();
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowGtvHomeApp.setTag("hs_gtv_home_app");
        slideContentLayout.addView(rowGtvHomeApp);
        focusableRows.add(rowGtvHomeApp);

        boolean ambientBridge = sp.getBoolean(AmbientMediaBridge.PREF_AMBIENT_MEDIA_BRIDGE, true);
        View rowAmbientBridge = createTogglePanelRow(
                R.drawable.ic_screensaver,
                "Ambient Mode Media Bridge",
                ambientBridge ? "Show BitChord TV & music apps in Google TV Ambient Mode" : "Only stock Google TV Ambient Mode apps",
                ambientBridge,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_ambient_bridge";
                    sp.edit().putBoolean(AmbientMediaBridge.PREF_AMBIENT_MEDIA_BRIDGE, !ambientBridge).apply();
                    AmbientMediaBridge.syncFromPrefs(this);
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowAmbientBridge.setTag("hs_ambient_bridge");
        slideContentLayout.addView(rowAmbientBridge);
        focusableRows.add(rowAmbientBridge);

        boolean disablePageTransitions = sp.getBoolean(MainActivity.PREF_DISABLE_PAGE_TRANSITIONS, false);
        View rowDisableTransitions = createTogglePanelRow(
                R.drawable.ic_page_transition,
                "Disable Page Transitions",
                disablePageTransitions
                        ? "Instant jump scrolling with no transition"
                        : "Smooth scroll transitions (auto-instant on fast scroll)",
                disablePageTransitions,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_disable_transitions";
                    sp.edit().putBoolean(MainActivity.PREF_DISABLE_PAGE_TRANSITIONS, !disablePageTransitions).apply();
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowDisableTransitions.setTag("hs_disable_transitions");
        slideContentLayout.addView(rowDisableTransitions);
        focusableRows.add(rowDisableTransitions);

        boolean showNotifs = sp.getBoolean(MainActivity.PREF_QS_SHOW_NOTIFICATIONS, true);
        boolean showGtvButton = sp.getBoolean(MainActivity.PREF_QS_SHOW_GTV_BUTTON, true);
        boolean showMusic = sp.getBoolean(MainActivity.PREF_QS_SHOW_MUSIC_PLAYER, true);
        boolean compactMusic = sp.getBoolean(MainActivity.PREF_QS_MUSIC_COMPACT, false);
        boolean musicArtBg = sp.getBoolean(MainActivity.PREF_QS_MUSIC_ART_BG, true);
        boolean musicShowProgress = sp.getBoolean(MainActivity.PREF_QS_MUSIC_SHOW_PROGRESS, true);
        String musicPos = sp.getString(MainActivity.PREF_QS_MUSIC_POSITION, MainActivity.QS_MUSIC_POS_LEFT);

        addPanelSectionHeader("QUICK SETTINGS PANEL");
        View rowQsNotifs = createTogglePanelRow(
                R.drawable.ic_notifications,
                "Show Notifications",
                showNotifs ? "TV notifications shown inside Quick Settings" : "Hidden from Quick Settings",
                showNotifs,
                () -> {
                    lastHomeSettingsFocusedTag = "qs_show_notifs";
                    sp.edit().putBoolean(MainActivity.PREF_QS_SHOW_NOTIFICATIONS, !showNotifs).apply();
                    applyQuickSettingsLayoutPrefs();
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowQsNotifs.setTag("qs_show_notifs");
        slideContentLayout.addView(rowQsNotifs);
        focusableRows.add(rowQsNotifs);

        View rowQsGtvBtn = createTogglePanelRow(
                R.drawable.ic_gtv_quick_settings,
                "Show Google TV Button",
                showGtvButton ? "Google TV Quick Settings button shown in header" : "Hidden from Quick Settings header",
                showGtvButton,
                () -> {
                    lastHomeSettingsFocusedTag = "qs_show_gtv_btn";
                    sp.edit().putBoolean(MainActivity.PREF_QS_SHOW_GTV_BUTTON, !showGtvButton).apply();
                    applyQuickSettingsLayoutPrefs();
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowQsGtvBtn.setTag("qs_show_gtv_btn");
        slideContentLayout.addView(rowQsGtvBtn);
        focusableRows.add(rowQsGtvBtn);

        View rowQsMusic = createTogglePanelRow(
                R.drawable.ic_music_note,
                "Show Music Player",
                showMusic ? "Media player card enabled in Quick Settings" : "Hidden from Quick Settings",
                showMusic,
                () -> {
                    lastHomeSettingsFocusedTag = "qs_show_music";
                    sp.edit().putBoolean(MainActivity.PREF_QS_SHOW_MUSIC_PLAYER, !showMusic).apply();
                    applyQuickSettingsLayoutPrefs();
                    View restore = refreshHomeSettingsUi(false);
                    if (restore != null) restore.post(restore::requestFocus);
                }
        );
        rowQsMusic.setTag("qs_show_music");
        slideContentLayout.addView(rowQsMusic);
        focusableRows.add(rowQsMusic);

        String posShort;
        if (MainActivity.QS_MUSIC_POS_TOP.equals(musicPos)) {
            posShort = "Top of Panel";
        } else if (MainActivity.QS_MUSIC_POS_INSIDE.equals(musicPos)) {
            posShort = "Between Tiles & Notifs";
        } else {
            posShort = "Left of Panel";
        }
        String musicCustomizeSub = showMusic
                ? (posShort + (compactMusic ? " • Compact" : " • Standard") + (musicArtBg ? "" : " • Solid BG")
                + (musicShowProgress ? "" : " • No Bar"))
                : "Enable Show Music Player to customize";

        View rowCustomizeMusic = createPanelRow(
                R.drawable.ic_music_customize,
                "Customize Music Player",
                musicCustomizeSub,
                false,
                showMusic ? () -> {
                    lastHomeSettingsFocusedTag = "qs_music_customize";
                    lastMusicSettingsFocusedTag = null;
                    openHomeMusicSettingsInDrawer();
                } : null
        );
        rowCustomizeMusic.setTag("qs_music_customize");
        if (!showMusic) {
            rowCustomizeMusic.setAlpha(0.38f);
            rowCustomizeMusic.setEnabled(false);
            rowCustomizeMusic.setFocusable(false);
            rowCustomizeMusic.setFocusableInTouchMode(false);
            rowCustomizeMusic.setClickable(false);
            rowCustomizeMusic.setOnClickListener(null);
        }
        slideContentLayout.addView(rowCustomizeMusic);
        if (showMusic) {
            focusableRows.add(rowCustomizeMusic);
        }

        addPanelSectionHeader("REMOTE BUTTONS");
        View rowRemoteVisual = createPanelRow(
                R.drawable.ic_remote_control,
                "Customize Remote Buttons",
                "Assistant, Profile, Settings, Home Hold, Live TV & App 1–4",
                false,
                () -> {
                    lastHomeSettingsFocusedTag = "hs_remote_setup";
                    showRemoteButtonsSetupOverlay();
                }
        );
        rowRemoteVisual.setTag("hs_remote_setup");
        slideContentLayout.addView(rowRemoteVisual);
        focusableRows.add(rowRemoteVisual);

        chainFocusableRows(focusableRows);
        if (!initialOpen && lastHomeSettingsFocusedTag != null) {
            for (View r : focusableRows) {
                if (lastHomeSettingsFocusedTag.equals(r.getTag())) {
                    return r;
                }
            }
        }
        return !focusableRows.isEmpty() ? focusableRows.get(0) : null;
    }

    private void notifyMainActivityPrefsChanged() {
        Intent refreshIntent = new Intent(this, MainActivity.class);
        refreshIntent.setAction("com.mihir.tvhome.ACTION_REFRESH_PREFS");
        refreshIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(refreshIntent);
    }

    private String getWallpaperSummaryLabel(SharedPreferences sp) {
        String mode = sp.getString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_CAROUSEL);
        if (MainActivity.WALL_MODE_SOLID.equals(mode)) {
            int col = sp.getInt(MainActivity.PREF_WALLPAPER_SOLID_COLOR, MainActivity.DEFAULT_WALLPAPER_SOLID_COLOR);
            return "Solid Color (" + getSolidColorName(col) + ")";
        }
        if (MainActivity.WALL_MODE_STATIC.equals(mode)) {
            String name = sp.getString(MainActivity.PREF_WALLPAPER_STATIC_NAME, "01.jpg");
            return "Static Wallpaper (" + name.replace(".jpg", "") + ")";
        }
        if (MainActivity.WALL_MODE_CUSTOM.equals(mode)) {
            if (sp.getString(MainActivity.PREF_WALLPAPER_CUSTOM_PATH, "").isEmpty()
                    && MainActivity.countCustomFolderPhotos() == 0) {
                int col = sp.getInt(MainActivity.PREF_WALLPAPER_SOLID_COLOR, MainActivity.DEFAULT_WALLPAPER_SOLID_COLOR);
                return "Solid Color (" + getSolidColorName(col) + ")";
            }
            return "Custom Local Photo / Folder";
        }
        return "Nature Carousel (Every 10m)";
    }

    private static final int[][] SOLID_WALLPAPER_PALETTE = {
            {0xFF000000},
            {0xFF0E131D},
            {0xFF0B1628},
            {0xFF0B1D17},
            {0xFF1A1918},
            {0xFF1B1124},
            {0xFF131736},
            {0xFF1E2229}
    };

    private static final String[] SOLID_WALLPAPER_NAMES = {
            "Pitch Black (OLED)",
            "Midnight Slate",
            "Deep Navy",
            "Forest Night",
            "Warm Charcoal",
            "Deep Plum",
            "Royal Indigo",
            "Matte Graphite"
    };

    private String getSolidColorName(int color) {
        for (int i = 0; i < SOLID_WALLPAPER_PALETTE.length; i++) {
            if (SOLID_WALLPAPER_PALETTE[i][0] == color) return SOLID_WALLPAPER_NAMES[i];
        }
        return "Custom";
    }

    private void openHomeWallpaperPickerInDrawer() {
        hideWallpaperPreview();
        currentActivePanel = "home_settings_wallpaper";
        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Wallpaper & Background");
        head.setIncludeFontPadding(false);
        slideContentLayout.addView(head, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Choose carousel, static photo, custom image, or solid color • Press BACK");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String mode = sp.getString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_CAROUSEL);

        List<View> rows = new ArrayList<>();
        View selected = null;

        View rowCarousel = createRadioPanelRow(
                R.drawable.ic_wallpaper,
                "Nature Carousel (Default)",
                "Rotates 12 curated 1080p wallpapers every 10 minutes",
                MainActivity.WALL_MODE_CAROUSEL.equals(mode),
                () -> {
                    sp.edit().putString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_CAROUSEL).apply();
                    notifyMainActivityPrefsChanged();
                    Toast.makeText(this, "Wallpaper: Nature Carousel", Toast.LENGTH_SHORT).show();
                    openHomeWallpaperPickerInDrawer();
                }
        );
        slideContentLayout.addView(rowCarousel);
        rows.add(rowCarousel);
        if (MainActivity.WALL_MODE_CAROUSEL.equals(mode)) selected = rowCarousel;

        View rowNextNow = createPanelRow(
                R.drawable.ic_refresh,
                "Next Wallpaper Now",
                "Skip immediately to the next wallpaper image",
                false,
                () -> {
                    if (!MainActivity.WALL_MODE_CAROUSEL.equals(sp.getString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_CAROUSEL))
                            && !MainActivity.WALL_MODE_CUSTOM.equals(sp.getString(MainActivity.PREF_WALLPAPER_MODE, ""))) {
                        sp.edit().putString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_CAROUSEL).apply();
                    }
                    Intent wallIntent = new Intent(this, MainActivity.class);
                    wallIntent.setAction("com.mihir.tvhome.ACTION_NEXT_WALLPAPER");
                    wallIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(wallIntent);
                    Toast.makeText(this, "Wallpaper changed", Toast.LENGTH_SHORT).show();
                }
        );
        slideContentLayout.addView(rowNextNow);
        rows.add(rowNextNow);

        View rowStatic = createRadioPanelRow(
                R.drawable.ic_wallpaper,
                "Static Nature Wallpaper",
                MainActivity.WALL_MODE_STATIC.equals(mode)
                        ? ("Fixed: " + sp.getString(MainActivity.PREF_WALLPAPER_STATIC_NAME, "01.jpg"))
                        : "Pick a single fixed photo (disables rotation)",
                MainActivity.WALL_MODE_STATIC.equals(mode),
                this::openStaticWallpaperPickerInDrawer
        );
        slideContentLayout.addView(rowStatic);
        rows.add(rowStatic);
        if (MainActivity.WALL_MODE_STATIC.equals(mode)) selected = rowStatic;

        View rowSolid = createRadioPanelRow(
                R.drawable.ic_palette,
                "Solid Color Background",
                MainActivity.WALL_MODE_SOLID.equals(mode)
                        ? ("Color: " + getSolidColorName(sp.getInt(MainActivity.PREF_WALLPAPER_SOLID_COLOR, MainActivity.DEFAULT_WALLPAPER_SOLID_COLOR)))
                        : "Clean solid dark background (zero wallpaper RAM)",
                MainActivity.WALL_MODE_SOLID.equals(mode),
                this::openSolidColorPickerInDrawer
        );
        slideContentLayout.addView(rowSolid);
        rows.add(rowSolid);
        if (MainActivity.WALL_MODE_SOLID.equals(mode)) selected = rowSolid;

        addPanelSectionHeader("CUSTOM LOCAL SOURCE");
        View rowPickPhoto = createPanelRow(
                R.drawable.ic_add,
                "Choose Custom Image File",
                "Open Android TV file picker for a photo on USB/storage",
                false,
                () -> {
                    Intent pickIntent = new Intent(this, MainActivity.class);
                    pickIntent.setAction("com.mihir.tvhome.ACTION_PICK_WALLPAPER_FILE");
                    pickIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(pickIntent);
                    dismissAndFinish();
                }
        );
        slideContentLayout.addView(rowPickPhoto);
        rows.add(rowPickPhoto);

        int folderCount = MainActivity.countCustomFolderPhotos();
        boolean hasFolderPhotos = folderCount > 0;
        boolean folderSelected = hasFolderPhotos
                && MainActivity.WALL_MODE_CUSTOM.equals(mode)
                && sp.getString(MainActivity.PREF_WALLPAPER_CUSTOM_PATH, "").isEmpty();
        String folderSub = hasFolderPhotos
                ? (folderCount + (folderCount == 1 ? " photo" : " photos") + " in /sdcard/Pictures/TVHome")
                : "No photos in /sdcard/Pictures/TVHome (add images to enable)";

        View rowFolder = createRadioPanelRow(
                R.drawable.ic_wallpaper,
                "Use /Pictures/TVHome Folder",
                folderSub,
                folderSelected,
                hasFolderPhotos ? () -> {
                    if (MainActivity.countCustomFolderPhotos() <= 0) {
                        Toast.makeText(this, "No photos in /sdcard/Pictures/TVHome", Toast.LENGTH_SHORT).show();
                        openHomeWallpaperPickerInDrawer();
                        return;
                    }
                    sp.edit()
                            .putString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_CUSTOM)
                            .remove(MainActivity.PREF_WALLPAPER_CUSTOM_PATH)
                            .apply();
                    notifyMainActivityPrefsChanged();
                    Toast.makeText(this, "Using /sdcard/Pictures/TVHome", Toast.LENGTH_SHORT).show();
                    openHomeWallpaperPickerInDrawer();
                } : null
        );
        if (!hasFolderPhotos) {
            rowFolder.setAlpha(0.38f);
            rowFolder.setEnabled(false);
            rowFolder.setFocusable(false);
            rowFolder.setFocusableInTouchMode(false);
            rowFolder.setClickable(false);
            rowFolder.setOnClickListener(null);
        }
        slideContentLayout.addView(rowFolder);
        if (hasFolderPhotos) {
            rows.add(rowFolder);
            if (folderSelected) selected = rowFolder;
        }

        chainFocusableRows(rows);
        View initial = selected != null ? selected : (!rows.isEmpty() ? rows.get(0) : null);
        if (initial != null) initial.post(initial::requestFocus);
    }

    private void openStaticWallpaperPickerInDrawer() {
        currentActivePanel = "home_settings_wallpaper_static";
        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Static Wallpaper");
        head.setIncludeFontPadding(false);
        slideContentLayout.addView(head, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Pick one fixed wallpaper without auto-rotation • Press BACK");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String current = sp.getString(MainActivity.PREF_WALLPAPER_STATIC_NAME, "01.jpg");
        String[] list = null;
        try { list = getAssets().list("wallpapers"); } catch (Exception ignored) {}
        if (list == null || list.length == 0) list = new String[]{"01.jpg"};

        List<View> rows = new ArrayList<>();
        View selected = null;
        String initFname = list[0];
        String initLabel = "Nature Wallpaper #1";
        for (int i = 0; i < list.length; i++) {
            final String fname = list[i];
            boolean isSel = fname.equals(current)
                    && MainActivity.WALL_MODE_STATIC.equals(sp.getString(MainActivity.PREF_WALLPAPER_MODE, ""));
            String label = "Nature Wallpaper #" + (i + 1);
            View row = createRadioPanelRow(R.drawable.ic_wallpaper, label, fname, isSel, () -> {
                sp.edit()
                        .putString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_STATIC)
                        .putString(MainActivity.PREF_WALLPAPER_STATIC_NAME, fname)
                        .apply();
                notifyMainActivityPrefsChanged();
                Toast.makeText(this, "Static Wallpaper: " + label, Toast.LENGTH_SHORT).show();
                openHomeWallpaperPickerInDrawer();
            });
            slideContentLayout.addView(row);
            rows.add(row);
            attachPreviewFocus(row, () -> previewStaticWallpaper(fname, label, false));
            if (isSel) {
                selected = row;
                initFname = fname;
                initLabel = label;
            }
        }
        showWallpaperPreview();
        previewStaticWallpaper(initFname, initLabel, true);
        chainFocusableRows(rows);
        View initial = selected != null ? selected : (!rows.isEmpty() ? rows.get(0) : null);
        if (initial != null) initial.post(initial::requestFocus);
    }

    private void openSolidColorPickerInDrawer() {
        currentActivePanel = "home_settings_wallpaper_color";
        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Solid Color Background");
        head.setIncludeFontPadding(false);
        slideContentLayout.addView(head, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Disables wallpaper photos completely to save RAM • Press BACK");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        int currentColor = sp.getInt(MainActivity.PREF_WALLPAPER_SOLID_COLOR, MainActivity.DEFAULT_WALLPAPER_SOLID_COLOR);
        boolean isSolidActive = MainActivity.WALL_MODE_SOLID.equals(sp.getString(MainActivity.PREF_WALLPAPER_MODE, ""));

        List<View> rows = new ArrayList<>();
        View selected = null;
        int initColor = SOLID_WALLPAPER_PALETTE[0][0];
        String initColorName = SOLID_WALLPAPER_NAMES[0];
        for (int i = 0; i < SOLID_WALLPAPER_PALETTE.length; i++) {
            final int colorVal = SOLID_WALLPAPER_PALETTE[i][0];
            final String colorName = SOLID_WALLPAPER_NAMES[i];
            boolean isSel = isSolidActive && colorVal == currentColor;

            GradientDrawable swatch = new GradientDrawable();
            swatch.setShape(GradientDrawable.OVAL);
            swatch.setColor(colorVal);
            swatch.setStroke(dp(2), 0x88FFFFFF);
            swatch.setSize(dp(22), dp(22));

            View row = createRadioPanelRowWithDrawable(swatch, colorName, String.format("#%06X", (0xFFFFFF & colorVal)), isSel, () -> {
                sp.edit()
                        .putString(MainActivity.PREF_WALLPAPER_MODE, MainActivity.WALL_MODE_SOLID)
                        .putInt(MainActivity.PREF_WALLPAPER_SOLID_COLOR, colorVal)
                        .apply();
                notifyMainActivityPrefsChanged();
                Toast.makeText(this, "Background: " + colorName, Toast.LENGTH_SHORT).show();
                openHomeWallpaperPickerInDrawer();
            });
            slideContentLayout.addView(row);
            rows.add(row);
            attachPreviewFocus(row, () -> previewSolidColor(colorVal, colorName));
            if (isSel) {
                selected = row;
                initColor = colorVal;
                initColorName = colorName;
            }
        }
        showWallpaperPreview();
        previewSolidColor(initColor, initColorName);
        chainFocusableRows(rows);
        View initial = selected != null ? selected : (!rows.isEmpty() ? rows.get(0) : null);
        if (initial != null) initial.post(initial::requestFocus);
    }

    /**
     * Opens a Google TV style Dual-Pane Remote Buttons Customizer:
     * - Left pane displays the onn. Google TV remote graphic highlighting the focused button
     * - Right pane lists all 9 remappable buttons (Assistant, Settings, Home Long-Press,
     *   Profile, Live TV, and the 4 bottom App Shortcut buttons) and switches inline to
     *   each button's action/app radio picker.
     */
    private void showRemoteButtonsSetupOverlay() {
        final Dialog dlg = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen);
        Window win = dlg.getWindow();
        if (win != null) {
            win.setBackgroundDrawableResource(android.R.color.transparent);
            win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }

        final String[] lastSelectedTag = {null};
        final boolean[] inActionPicker = {false};

        FrameLayout backdrop = new FrameLayout(this);
        backdrop.setBackgroundColor(0xD80A0D12);
        backdrop.setClickable(true);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setPadding(dp(18), dp(18), dp(18), dp(18));
        card.setClickable(true);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setCornerRadius(dp(22));
        cardBg.setColor(0xF5191D24);
        cardBg.setStroke(dp(1), 0x33FFFFFF);
        card.setBackground(cardBg);

        // Left Pane: Interactive onn. Google TV Remote Glyph
        LinearLayout leftPane = new LinearLayout(this);
        leftPane.setOrientation(LinearLayout.VERTICAL);
        leftPane.setGravity(Gravity.CENTER);
        leftPane.setPadding(dp(8), dp(8), dp(14), dp(8));

        final OnnRemoteGlyphView remoteGlyph = new OnnRemoteGlyphView(this);
        leftPane.addView(remoteGlyph, new LinearLayout.LayoutParams(sdpW(195), sdpH(385)));
        card.addView(leftPane, new LinearLayout.LayoutParams(-2, -1));

        // Vertical Divider
        View vDiv = new View(this);
        vDiv.setBackgroundColor(0x22FFFFFF);
        card.addView(vDiv, llp(dp(1), -1, dp(4), dp(6), dp(16), dp(6)));

        // Right Pane: Header + Scrollable Button List OR Action Picker
        LinearLayout rightPane = new LinearLayout(this);
        rightPane.setOrientation(LinearLayout.VERTICAL);
        rightPane.setLayoutParams(new LinearLayout.LayoutParams(0, -1, 1f));

        final TextView rightTitle = text(17, "sans-serif-bold", Color.WHITE);
        rightTitle.setIncludeFontPadding(false);
        rightPane.addView(rightTitle, llp(-1, -2, dp(2), dp(2), 0, 0));

        final TextView rightSub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        rightSub.setIncludeFontPadding(false);
        rightPane.addView(rightSub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        final TvScrollView rightScroll = new TvScrollView(this);
        rightScroll.setVerticalScrollBarEnabled(false);
        rightScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        final LinearLayout rightList = new LinearLayout(this);
        rightList.setOrientation(LinearLayout.VERTICAL);
        rightScroll.addView(rightList, new FrameLayout.LayoutParams(-1, -2));
        rightPane.addView(rightScroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        card.addView(rightPane);
        backdrop.addView(card, new FrameLayout.LayoutParams(sdpW(720), sdpH(430), Gravity.CENTER));
        dlg.setContentView(backdrop, new ViewGroup.LayoutParams(-1, -1));

        // Watch focus movement inside rightList so the left remote graphic glows immediately
        backdrop.getViewTreeObserver().addOnGlobalFocusChangeListener((oldF, newF) -> {
            if (!inActionPicker[0] && newF != null && newF.getTag() instanceof String[]) {
                String[] info = (String[]) newF.getTag();
                remoteGlyph.setHighlightedButton(info[0], info[1]);
            }
        });

        final Runnable[] renderButtonListRef = new Runnable[1];

        class ButtonDef {
            final String btnId, label, prefKey, defTarget, defaultHint;
            final int iconRes;
            final boolean allowSysDefault;
            ButtonDef(String btnId, int iconRes, String label, String prefKey, String defTarget, boolean allowSysDefault, String defaultHint) {
                this.btnId = btnId;
                this.iconRes = iconRes;
                this.label = label;
                this.prefKey = prefKey;
                this.defTarget = defTarget;
                this.allowSysDefault = allowSysDefault;
                this.defaultHint = defaultHint;
            }
        }

        final ButtonDef[] defs = {
                new ButtonDef(OnnRemoteGlyphView.BTN_ASSISTANT, R.drawable.ic_assistant, "Google Assistant Button",
                        RemoteActions.PREF_BTN_ASSISTANT, RemoteActions.DEFAULT_ASSISTANT_TARGET, true, "Google Assistant"),
                new ButtonDef(OnnRemoteGlyphView.BTN_PROFILE, R.drawable.ic_profile, "Profile Button",
                        RemoteActions.PREF_BTN_PROFILE, RemoteActions.DEFAULT_PROFILE_TARGET, false, null),
                new ButtonDef(OnnRemoteGlyphView.BTN_SETTINGS, R.drawable.ic_settings, "Settings Button (Gear)",
                        RemoteActions.PREF_BTN_SETTINGS, RemoteActions.DEFAULT_SETTINGS_TARGET, false, null),
                new ButtonDef(OnnRemoteGlyphView.BTN_HOME_LONG, R.drawable.ic_home_glyph, "Home Button (Long Press)",
                        RemoteActions.PREF_BTN_HOME_LONG, RemoteActions.DEFAULT_HOME_LONG_TARGET, false, null),
                new ButtonDef(OnnRemoteGlyphView.BTN_LIVE_TV, R.drawable.ic_live_tv, "Live TV Button",
                        RemoteActions.PREF_BTN_LIVETV, RemoteActions.DEFAULT_LIVETV_TARGET, false, null),
                new ButtonDef(OnnRemoteGlyphView.BTN_APP_1, R.drawable.ic_apps_shortcut, "App 1 (YouTube)",
                        RemoteActions.PREF_BTN_APP1, RemoteActions.DEFAULT_APP1_TARGET, true, "YouTube"),
                new ButtonDef(OnnRemoteGlyphView.BTN_APP_2, R.drawable.ic_apps_shortcut, "App 2 (Netflix)",
                        RemoteActions.PREF_BTN_APP2, RemoteActions.DEFAULT_APP2_TARGET, true, "Netflix"),
                new ButtonDef(OnnRemoteGlyphView.BTN_APP_3, R.drawable.ic_apps_shortcut, "App 3 (Disney+)",
                        RemoteActions.PREF_BTN_APP3, RemoteActions.DEFAULT_APP3_TARGET, true, "Disney+"),
                new ButtonDef(OnnRemoteGlyphView.BTN_APP_4, R.drawable.ic_apps_shortcut, "App 4 (Paramount+)",
                        RemoteActions.PREF_BTN_APP4, RemoteActions.DEFAULT_APP4_TARGET, true, "Paramount+")
        };

        final java.util.function.Consumer<ButtonDef> openPickerForButton = def -> {
            inActionPicker[0] = true;
            lastSelectedTag[0] = def.btnId;
            remoteGlyph.setHighlightedButton(def.btnId, def.label);
            rightTitle.setText(def.label);
            rightSub.setText("Choose action or app • Press BACK to return to buttons");
            rightList.removeAllViews();
            rightScroll.scrollTo(0, 0);

            SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
            String current = sp.getString(def.prefKey, def.defTarget);
            List<View> rows = new ArrayList<>();
            View selected = null;

            List<RemoteActions.ActionItem> actions = RemoteActions.getBuiltInActions(def.allowSysDefault, def.defaultHint);
            TextView actHdr = text(10, "sans-serif-bold", 0xFF8AB4F8);
            actHdr.setText("ACTIONS");
            actHdr.setLetterSpacing(0.14f);
            rightList.addView(actHdr, llp(-1, -2, dp(4), dp(4), 0, dp(4)));

            for (final RemoteActions.ActionItem item : actions) {
                boolean isSel = item.id.equals(current);
                View r = createRadioPanelRow(item.iconRes, item.label, item.subtitle, isSel, () -> {
                    sp.edit().putString(def.prefKey, item.id).apply();
                    Toast.makeText(this, def.label + " → " + item.label, Toast.LENGTH_SHORT).show();
                    renderButtonListRef[0].run();
                });
                rightList.addView(r);
                rows.add(r);
                if (isSel) selected = r;
            }

            List<RemoteActions.ActionItem> apps = RemoteActions.getSelectableApps(this);
            if (!apps.isEmpty()) {
                TextView appHdr = text(10, "sans-serif-bold", 0xFF8AB4F8);
                appHdr.setText("INSTALLED APPS");
                appHdr.setLetterSpacing(0.14f);
                rightList.addView(appHdr, llp(-1, -2, dp(4), dp(12), 0, dp(4)));

                for (final RemoteActions.ActionItem item : apps) {
                    boolean isSel = item.id.equals(current);
                    View r = createRadioPanelRowWithDrawable(item.appIcon, item.label, item.subtitle, isSel, () -> {
                        sp.edit().putString(def.prefKey, item.id).apply();
                        Toast.makeText(this, def.label + " → " + item.label, Toast.LENGTH_SHORT).show();
                        renderButtonListRef[0].run();
                    });
                    rightList.addView(r);
                    rows.add(r);
                    if (isSel) selected = r;
                }
            }

            chainFocusableRows(rows);
            View init = selected != null ? selected : (!rows.isEmpty() ? rows.get(0) : null);
            if (init != null) init.post(init::requestFocus);
        };

        renderButtonListRef[0] = () -> {
            inActionPicker[0] = false;
            rightTitle.setText("Customize Remote Buttons");
            rightSub.setText("Highlight any button on the remote to remap its action");
            rightList.removeAllViews();
            rightScroll.scrollTo(0, 0);

            SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
            List<View> rows = new ArrayList<>();
            View restoreFocus = null;
            for (final ButtonDef def : defs) {
                String cur = sp.getString(def.prefKey, def.defTarget);
                String curLabel = RemoteActions.getDisplayLabel(this, cur);
                View r = createPanelRow(def.iconRes, def.label, curLabel, false, () -> openPickerForButton.accept(def));
                r.setTag(new String[]{def.btnId, def.label});
                rightList.addView(r);
                rows.add(r);
                if (def.btnId.equals(lastSelectedTag[0])) {
                    restoreFocus = r;
                }
            }
            chainFocusableRows(rows);
            View init = restoreFocus != null ? restoreFocus : (!rows.isEmpty() ? rows.get(0) : null);
            if (init != null) {
                String[] info = (String[]) init.getTag();
                remoteGlyph.setHighlightedButton(info[0], info[1]);
                init.post(init::requestFocus);
            }
        };

        dlg.setOnKeyListener((d, keyCode, event) -> {
            if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_ESCAPE)
                    && event.getAction() == KeyEvent.ACTION_UP) {
                if (inActionPicker[0]) {
                    renderButtonListRef[0].run();
                } else {
                    dlg.dismiss();
                }
                return true;
            }
            return false;
        });

        dlg.setOnDismissListener(d -> {
            if ("home_settings".equals(currentActivePanel)) {
                View restore = refreshHomeSettingsUi(false);
                if (restore != null) restore.post(restore::requestFocus);
            }
        });

        renderButtonListRef[0].run();
        dlg.show();
    }

    private void openHomeMusicSettingsInDrawer() {
        currentActivePanel = "home_settings_music";
        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Customize Music Player");
        head.setIncludeFontPadding(false);
        slideContentLayout.addView(head, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Position, layout, artwork background & progress bar • Press BACK");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        boolean compactMusic = sp.getBoolean(MainActivity.PREF_QS_MUSIC_COMPACT, false);
        boolean hideChips = sp.getBoolean(MainActivity.PREF_QS_MUSIC_HIDE_CHIPS, false);
        boolean musicArtBg = sp.getBoolean(MainActivity.PREF_QS_MUSIC_ART_BG, true);
        boolean musicShowProgress = sp.getBoolean(MainActivity.PREF_QS_MUSIC_SHOW_PROGRESS, true);
        String musicPos = sp.getString(MainActivity.PREF_QS_MUSIC_POSITION, MainActivity.QS_MUSIC_POS_LEFT);
        boolean isEmbeddedPos = MainActivity.QS_MUSIC_POS_TOP.equals(musicPos)
                || MainActivity.QS_MUSIC_POS_INSIDE.equals(musicPos);
        boolean hideIdle = sp.getBoolean(MainActivity.PREF_QS_MUSIC_HIDE_IDLE, isEmbeddedPos);

        String musicPosLabel;
        if (MainActivity.QS_MUSIC_POS_TOP.equals(musicPos)) {
            musicPosLabel = "Top of Quick Settings (Below Date & Time)";
        } else if (MainActivity.QS_MUSIC_POS_INSIDE.equals(musicPos)) {
            musicPosLabel = "Inside Quick Settings (Between Tiles & Notifications)";
        } else {
            musicPosLabel = "Left of Quick Panel (Default)";
        }

        List<View> rows = new ArrayList<>();

        int musicPosIcon = MainActivity.QS_MUSIC_POS_TOP.equals(musicPos) ? R.drawable.ic_music_pos_top
                : (MainActivity.QS_MUSIC_POS_INSIDE.equals(musicPos) ? R.drawable.ic_music_pos_inside
                : R.drawable.ic_music_pos_left);
        View rowMusicPos = createPanelRow(
                musicPosIcon,
                "Music Player Position",
                musicPosLabel,
                false,
                () -> {
                    lastMusicSettingsFocusedTag = "qs_music_pos";
                    openHomeMusicPositionPickerInDrawer();
                }
        );
        rowMusicPos.setTag("qs_music_pos");
        slideContentLayout.addView(rowMusicPos);
        rows.add(rowMusicPos);

        View rowCompactMusic = createTogglePanelRow(
                R.drawable.ic_music_compact,
                "Compact Music Player",
                compactMusic ? "Sleek single-row player (time on left & right)" : "Full-size Material You card (time below bar)",
                compactMusic,
                () -> {
                    lastMusicSettingsFocusedTag = "qs_music_compact";
                    sp.edit().putBoolean(MainActivity.PREF_QS_MUSIC_COMPACT, !compactMusic).apply();
                    applyQuickSettingsLayoutPrefs();
                    openHomeMusicSettingsInDrawer();
                }
        );
        rowCompactMusic.setTag("qs_music_compact");
        slideContentLayout.addView(rowCompactMusic);
        rows.add(rowCompactMusic);

        View rowHideChips = createTogglePanelRow(
                R.drawable.ic_music_hide_chips,
                "Hide App & Output Chips",
                !compactMusic
                        ? "Enable Compact Music Player to use"
                        : (hideChips ? "App name & audio output chips hidden" : "App name & audio output chips visible"),
                compactMusic && hideChips,
                compactMusic ? () -> {
                    lastMusicSettingsFocusedTag = "qs_music_hide_chips";
                    sp.edit().putBoolean(MainActivity.PREF_QS_MUSIC_HIDE_CHIPS, !hideChips).apply();
                    applyQuickSettingsLayoutPrefs();
                    openHomeMusicSettingsInDrawer();
                } : null
        );
        rowHideChips.setTag("qs_music_hide_chips");
        if (!compactMusic) {
            rowHideChips.setAlpha(0.38f);
            rowHideChips.setEnabled(false);
            rowHideChips.setFocusable(false);
            rowHideChips.setFocusableInTouchMode(false);
            rowHideChips.setClickable(false);
            rowHideChips.setOnClickListener(null);
        }
        slideContentLayout.addView(rowHideChips);
        if (compactMusic) {
            rows.add(rowHideChips);
        }

        View rowMusicArtBg = createTogglePanelRow(
                R.drawable.ic_music_art_bg,
                "Album Art as Background",
                musicArtBg ? "Blurred album art fills player card" : "Tile-matched solid card with album art on left",
                musicArtBg,
                () -> {
                    lastMusicSettingsFocusedTag = "qs_music_art_bg";
                    sp.edit().putBoolean(MainActivity.PREF_QS_MUSIC_ART_BG, !musicArtBg).apply();
                    applyQuickSettingsLayoutPrefs();
                    openHomeMusicSettingsInDrawer();
                }
        );
        rowMusicArtBg.setTag("qs_music_art_bg");
        slideContentLayout.addView(rowMusicArtBg);
        rows.add(rowMusicArtBg);

        View rowMusicProgress = createTogglePanelRow(
                R.drawable.ic_music_progress,
                "Show Progress Bar & Time",
                musicShowProgress ? "Seek bar and elapsed/total time visible" : "Progress bar and timestamps hidden",
                musicShowProgress,
                () -> {
                    lastMusicSettingsFocusedTag = "qs_music_progress";
                    sp.edit().putBoolean(MainActivity.PREF_QS_MUSIC_SHOW_PROGRESS, !musicShowProgress).apply();
                    applyQuickSettingsLayoutPrefs();
                    openHomeMusicSettingsInDrawer();
                }
        );
        rowMusicProgress.setTag("qs_music_progress");
        slideContentLayout.addView(rowMusicProgress);
        rows.add(rowMusicProgress);

        View rowHideIdle = createTogglePanelRow(
                R.drawable.ic_music_hide_idle,
                "Hide When Nothing Playing",
                hideIdle ? "Hidden in Quick Settings when idle (auto on inside QS)" : "Shows 'Nothing playing' card when idle",
                hideIdle,
                () -> {
                    lastMusicSettingsFocusedTag = "qs_music_hide_idle";
                    sp.edit().putBoolean(MainActivity.PREF_QS_MUSIC_HIDE_IDLE, !hideIdle).apply();
                    applyQuickSettingsLayoutPrefs();
                    openHomeMusicSettingsInDrawer();
                }
        );
        rowHideIdle.setTag("qs_music_hide_idle");
        slideContentLayout.addView(rowHideIdle);
        rows.add(rowHideIdle);

        chainFocusableRows(rows);
        View focusTarget = !rows.isEmpty() ? rows.get(0) : null;
        if (lastMusicSettingsFocusedTag != null) {
            for (View r : rows) {
                if (lastMusicSettingsFocusedTag.equals(r.getTag())) {
                    focusTarget = r;
                    break;
                }
            }
        }
        if (focusTarget != null) focusTarget.post(focusTarget::requestFocus);
    }

    private void openHomeMusicPositionPickerInDrawer() {
        currentActivePanel = "home_settings_music_pos";
        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Music Player Position");
        head.setIncludeFontPadding(false);
        slideContentLayout.addView(head, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Choose where the Music Player appears • Press BACK");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        String current = sp.getString(MainActivity.PREF_QS_MUSIC_POSITION, MainActivity.QS_MUSIC_POS_LEFT);

        String[][] options = {
                {MainActivity.QS_MUSIC_POS_LEFT, "Left of Quick Panel (Default)", "Floating Material You card beside Quick Settings", String.valueOf(R.drawable.ic_music_pos_left)},
                {MainActivity.QS_MUSIC_POS_TOP, "Top of Quick Settings", "Placed between Date & Time and Wi-Fi / Bluetooth tiles", String.valueOf(R.drawable.ic_music_pos_top)},
                {MainActivity.QS_MUSIC_POS_INSIDE, "Between Tiles & Notifications", "Placed below tiles & above notifications; whole panel scrolls", String.valueOf(R.drawable.ic_music_pos_inside)}
        };

        List<View> rows = new ArrayList<>();
        View selectedRow = null;
        for (final String[] opt : options) {
            boolean isSel = opt[0].equals(current);
            View row = createRadioPanelRow(Integer.parseInt(opt[3]), opt[1], opt[2], isSel, () -> {
                SharedPreferences.Editor ed = sp.edit().putString(MainActivity.PREF_QS_MUSIC_POSITION, opt[0]);
                boolean embeddedPos = MainActivity.QS_MUSIC_POS_TOP.equals(opt[0])
                        || MainActivity.QS_MUSIC_POS_INSIDE.equals(opt[0]);
                if (embeddedPos) {
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_COMPACT, true);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_HIDE_CHIPS, true);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_ART_BG, false);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_SHOW_PROGRESS, false);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_HIDE_IDLE, true);
                } else {
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_COMPACT, false);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_HIDE_CHIPS, false);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_ART_BG, true);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_SHOW_PROGRESS, true);
                    ed.putBoolean(MainActivity.PREF_QS_MUSIC_HIDE_IDLE, false);
                }
                ed.apply();
                applyQuickSettingsLayoutPrefs();
                Toast.makeText(this, "Music Player: " + opt[1], Toast.LENGTH_SHORT).show();
                openHomeMusicSettingsInDrawer();
            });
            slideContentLayout.addView(row);
            rows.add(row);
            if (isSel) selectedRow = row;
        }
        chainFocusableRows(rows);
        final View initial = selectedRow != null ? selectedRow : (!rows.isEmpty() ? rows.get(0) : null);
        if (initial != null) initial.post(initial::requestFocus);
    }

    private void openHomeScreensaverPickerInDrawer() {
        currentActivePanel = "home_settings_screensaver";
        slideContentLayout.removeAllViews();
        slideScrollView.scrollTo(0, 0);

        TextView head = text(17, "sans-serif-bold", Color.WHITE);
        head.setText("Auto Screensaver");
        head.setIncludeFontPadding(false);
        slideContentLayout.addView(head, llp(-1, -2, dp(2), dp(2), 0, 0));

        TextView sub = text(10.5f, "sans-serif", 0xFF9AA0A6);
        sub.setText("Starts Ambient Mode after inactivity on Home • Press BACK");
        sub.setIncludeFontPadding(false);
        slideContentLayout.addView(sub, llp(-1, -2, dp(2), dp(3), 0, dp(10)));

        SharedPreferences sp = getSharedPreferences("tvhome_prefs", MODE_PRIVATE);
        int current = sp.getInt(MainActivity.PREF_AUTO_SCREENSAVER_MIN, MainActivity.DEFAULT_AUTO_SCREENSAVER_MIN);
        int[] options = {0, 1, 2, 5, 10, 15};

        List<View> rows = new ArrayList<>();
        View selectedRow = null;
        for (final int mins : options) {
            boolean isSel = (mins == current);
            View row = createRadioOptionRow(RemoteActions.getAutoScreensaverLabel(mins), isSel, () -> {
                sp.edit().putInt(MainActivity.PREF_AUTO_SCREENSAVER_MIN, mins).apply();
                Intent refreshIntent = new Intent(this, MainActivity.class);
                refreshIntent.setAction("com.mihir.tvhome.ACTION_REFRESH_PREFS");
                refreshIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(refreshIntent);
                Toast.makeText(this, "Auto Screensaver: " + RemoteActions.getAutoScreensaverLabel(mins), Toast.LENGTH_SHORT).show();
                currentActivePanel = "home_settings";
                View restore = refreshHomeSettingsUi(false);
                if (restore != null) restore.post(restore::requestFocus);
            });
            slideContentLayout.addView(row, llp(-1, -2, 0, 0, 0, dp(6)));
            rows.add(row);
            if (isSel) selectedRow = row;
        }
        chainFocusableRows(rows);
        final View initial = selectedRow != null ? selectedRow : (!rows.isEmpty() ? rows.get(0) : null);
        if (initial != null) initial.post(initial::requestFocus);
    }

    private TextView text(float sp, String font, int color) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Typeface.create(font, Typeface.NORMAL));
        t.setTextColor(color);
        return t;
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private LinearLayout.LayoutParams llp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }
}
