package com.mihir.tvhome;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Custom Slide-In Wi-Fi & Network Settings Panel.
 * Matches the Google TV Connected Devices right-edge slide-over panel design.
 * Features vector grayscale glyph icons, toggle slider switches, and complete settings parity.
 */
public class WifiSettingsActivity extends Activity {

    private FrameLayout rootLayout;
    private FrameLayout panelContainer;
    private LinearLayout contentLayout;
    private TvScrollView scrollView;

    private WifiManager wifiManager;
    private ConnectivityManager connectivityManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private boolean isClosing = false;
    private boolean isScanning = false;
    private boolean hasInitialFocus = false;
    private Object lastFocusedTag = null;
    private View firstFocusableRow = null;

    private final BroadcastReceiver wifiReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (isClosing) return;
            refreshWifiUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        wifiManager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        connectivityManager = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);

        // Root container: translucent background scrim over active application
        rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(0x73000000); // 45% dark scrim

        // Scrim click closes panel
        View scrimView = new View(this);
        scrimView.setClickable(true);
        scrimView.setFocusable(false);
        scrimView.setOnClickListener(v -> dismissWithAnimation());
        rootLayout.addView(scrimView, new FrameLayout.LayoutParams(-1, -1));

        // Slide-in panel docked to the right edge (420dp width)
        panelContainer = new FrameLayout(this);
        panelContainer.setClickable(true);
        panelContainer.setFocusable(false);

        GradientDrawable panelBg = new GradientDrawable();
        panelBg.setCornerRadii(new float[]{dp(20), dp(20), 0, 0, 0, 0, dp(20), dp(20)}); // Rounded left edge
        panelBg.setColor(0xF41E2228); // Frosted dark acrylic
        panelBg.setStroke(dp(1), 0x2AFFFFFF);
        panelContainer.setBackground(panelBg);

        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(dp(420), -1, Gravity.END);
        rootLayout.addView(panelContainer, plp);

        // Scrollable content area
        scrollView = new TvScrollView(this);
        scrollView.setVerticalScrollBarEnabled(false);
        scrollView.setClipToPadding(false);

        contentLayout = new LinearLayout(this);
        contentLayout.setOrientation(LinearLayout.VERTICAL);
        contentLayout.setPadding(dp(28), dp(28), dp(28), dp(36));
        scrollView.addView(contentLayout, new FrameLayout.LayoutParams(-1, -2));

        panelContainer.addView(scrollView, new FrameLayout.LayoutParams(-1, -1));

        setContentView(rootLayout);

        // Slide-in entrance animation
        panelContainer.setTranslationX(dp(440));
        panelContainer.animate()
                .translationX(0)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        // Register broadcast receivers for real-time Wi-Fi changes
        IntentFilter filter = new IntentFilter();
        filter.addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION);
        filter.addAction(WifiManager.WIFI_STATE_CHANGED_ACTION);
        filter.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        filter.addAction(ConnectivityManager.CONNECTIVITY_ACTION);
        registerReceiver(wifiReceiver, filter);

        // Build UI & trigger background scan
        refreshWifiUi();
        triggerScan();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            unregisterReceiver(wifiReceiver);
        } catch (Exception ignored) {}
    }

    @Override
    public void onBackPressed() {
        dismissWithAnimation();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            dismissWithAnimation();
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_DPAD_LEFT) {
            dismissWithAnimation();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    private void dismissWithAnimation() {
        if (isClosing) return;
        isClosing = true;

        panelContainer.animate()
                .translationX(dp(440))
                .setDuration(180)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    finish();
                    overridePendingTransition(0, 0);
                })
                .start();
    }

    private void triggerScan() {
        if (wifiManager != null && wifiManager.isWifiEnabled()) {
            isScanning = true;
            try {
                wifiManager.startScan();
            } catch (Exception ignored) {}
        }
    }

    /**
     * Rebuilds the Wi-Fi panel rows based on current hardware state.
     */
    private void refreshWifiUi() {
        View currentFocus = getCurrentFocus();
        Object focusedTag = currentFocus != null ? currentFocus.getTag() : null;

        contentLayout.removeAllViews();
        firstFocusableRow = null;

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

        // ================= HEADER =================
        TextView headerTitle = new TextView(this);
        headerTitle.setText("Network & Internet");
        headerTitle.setTextColor(0xFFFFFFFF);
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        headerTitle.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        contentLayout.addView(headerTitle);

        TextView headerSubtitle = new TextView(this);
        if (isConnected && connectedSsid != null) {
            headerSubtitle.setText("Connected to " + connectedSsid);
            headerSubtitle.setTextColor(0xFF8AB4F8); // Google blue accent
        } else if (isWifiOn) {
            headerSubtitle.setText("Wi-Fi is turned on");
            headerSubtitle.setTextColor(0xFF9AA0A6);
        } else {
            headerSubtitle.setText("Wi-Fi is turned off");
            headerSubtitle.setTextColor(0xFFEA4335); // Warning red accent
        }
        headerSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        headerSubtitle.setPadding(0, dp(2), 0, dp(18));
        contentLayout.addView(headerSubtitle);

        // ================= MASTER WI-FI TOGGLE (WITH SLIDER SWITCH) =================
        View toggleRow = createRow(
                0, // No leading icon
                "Wi-Fi",
                isWifiOn ? "Enabled" : "Disabled",
                0, // No trailing icon
                null, // No badge
                0,
                createSwitchSlider(isWifiOn),
                v -> toggleWifi(!isWifiOn)
        );
        toggleRow.setTag("wifi_toggle");
        contentLayout.addView(toggleRow);
        firstFocusableRow = toggleRow;

        if (!isWifiOn) {
            // Wi-Fi off helper notice
            TextView offNotice = new TextView(this);
            offNotice.setText("To see available networks, turn Wi-Fi on.");
            offNotice.setTextColor(0xFF9AA0A6);
            offNotice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            offNotice.setPadding(dp(8), dp(16), dp(8), dp(16));
            contentLayout.addView(offNotice);
        } else {
            // ================= AVAILABLE NETWORKS =================
            addSectionHeader("AVAILABLE NETWORKS");

            // 1. Currently Connected Network (with grayscale wifi glyph)
            if (isConnected && connectedSsid != null) {
                String freqText = currentInfo.getFrequency() >= 4900 ? "5 GHz" : "2.4 GHz";
                String speedText = currentInfo.getLinkSpeed() > 0 ? (currentInfo.getLinkSpeed() + " Mbps") : "";
                String subtitle = "Connected • " + freqText + (speedText.isEmpty() ? "" : " • " + speedText);

                final String finalSsid = connectedSsid;
                final WifiInfo finalInfo = currentInfo;
                View connectedRow = createRow(
                        R.drawable.ic_wifi,
                        connectedSsid,
                        subtitle,
                        0,
                        "DETAILS",
                        0xFF8AB4F8,
                        null,
                        v -> showConnectedNetworkDetailsDialog(finalSsid, finalInfo)
                );
                connectedRow.setTag("connected_wifi");
                contentLayout.addView(connectedRow);
            }

            // 2. Scanned Nearby Networks (with grayscale wifi glyph & lock glyph)
            List<ScanResult> scanResults = null;
            try {
                scanResults = wifiManager.getScanResults();
            } catch (Exception ignored) {}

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
                TextView scanningNotice = new TextView(this);
                scanningNotice.setText(isScanning ? "Scanning for nearby Wi-Fi networks..." : "No other networks found");
                scanningNotice.setTextColor(0xFF9AA0A6);
                scanningNotice.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                scanningNotice.setPadding(dp(8), dp(8), dp(8), dp(12));
                contentLayout.addView(scanningNotice);
            } else {
                for (ScanResult sr : sortedScans) {
                    boolean isSecured = sr.capabilities.contains("WPA") || sr.capabilities.contains("WEP") || sr.capabilities.contains("EAP");
                    String signalDesc = getSignalDescription(sr.level);
                    String sub = signalDesc + (isSecured ? " • Secured" : " • Open");

                    View networkRow = createRow(
                            R.drawable.ic_wifi, // Grayscale Wi-Fi glyph icon
                            sr.SSID,
                            sub,
                            isSecured ? R.drawable.ic_lock : 0, // Grayscale lock glyph icon
                            null,
                            0,
                            null,
                            v -> promptConnectToNetwork(sr.SSID, isSecured)
                    );
                    networkRow.setTag("net:" + sr.SSID);
                    contentLayout.addView(networkRow);
                }
            }

            // Refresh Scan Row (with grayscale refresh glyph)
            View refreshRow = createRow(
                    R.drawable.ic_refresh, // Grayscale refresh glyph icon
                    "Refresh Networks",
                    "Scan for nearby Wi-Fi access points",
                    0,
                    null,
                    0,
                    null,
                    v -> {
                        triggerScan();
                        Toast.makeText(this, "Scanning for Wi-Fi networks...", Toast.LENGTH_SHORT).show();
                        handler.postDelayed(this::refreshWifiUi, 1500);
                    }
            );
            refreshRow.setTag("refresh");
            contentLayout.addView(refreshRow);
        }

        // ================= OTHER OPTIONS (MAIN SETTINGS PARITY) =================
        addSectionHeader("OTHER OPTIONS");

        // 1. Add new network (directly launches system activity per user instruction)
        View addNetworkRow = createRow(
                R.drawable.ic_add, // Grayscale plus glyph icon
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
                        startActivity(addIntent);
                    } catch (Exception e) {
                        openFullNetworkSettings();
                    }
                }
        );
        addNetworkRow.setTag("add");
        contentLayout.addView(addNetworkRow);

        // 2. Scanning always available (WITH SLIDER SWITCH)
        boolean scanningAlways = isScanningAlwaysAvailable();
        View scanningAlwaysRow = createRow(
                0, // No leading icon
                "Scanning always available",
                "Let apps scan for networks even when Wi-Fi is off",
                0,
                null,
                0,
                createSwitchSlider(scanningAlways), // Slider switch
                v -> {
                    toggleScanningAlwaysAvailable(!scanningAlways);
                    refreshWifiUi();
                }
        );
        scanningAlwaysRow.setTag("scanning_always");
        contentLayout.addView(scanningAlwaysRow);

        // 3. Open Full TV Network Settings (with grayscale gear glyph)
        View fullSettingsRow = createRow(
                R.drawable.ic_settings, // Grayscale gear glyph icon
                "Open Full Network Settings",
                "Advanced Android TV system settings",
                0,
                null,
                0,
                null,
                v -> openFullNetworkSettings()
        );
        fullSettingsRow.setTag("full_settings");
        contentLayout.addView(fullSettingsRow);

        // Focus management: only auto-focus the top row on INITIAL launch.
        // On background scan updates, preserve the user's active focus selection so it never jumps!
        if (!hasInitialFocus) {
            if (firstFocusableRow != null) {
                hasInitialFocus = true;
                firstFocusableRow.post(() -> firstFocusableRow.requestFocus());
            }
        } else if (lastFocusedTag != null) {
            for (int i = 0; i < contentLayout.getChildCount(); i++) {
                View child = contentLayout.getChildAt(i);
                if (lastFocusedTag.equals(child.getTag())) {
                    child.requestFocus();
                    break;
                }
            }
        }
    }

    private void addSectionHeader(String title) {
        TextView header = new TextView(this);
        header.setText(title);
        header.setTextColor(0xFF8AB4F8); // Google blue accent
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        header.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        header.setPadding(0, dp(18), 0, dp(8));
        contentLayout.addView(header);
    }

    /**
     * Builds a modern toggle switch slider view with rounded track and circular thumb.
     */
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
        thumbBg.setColor(isChecked ? 0xFFFFFFFF : 0xFF9AA0A6);
        thumb.setBackground(thumbBg);

        track.addView(thumb, tlp);

        // Tag view with state references for focus transitions
        track.setTag(new Object[]{trackBg, thumbBg, isChecked});
        return track;
    }

    /**
     * Creates a high-contrast Leanback focusable card row supporting vector drawables, text, badges, and sliders.
     */
    private View createRow(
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
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setFocusable(true);
        row.setClickable(true);

        GradientDrawable normalBg = new GradientDrawable();
        normalBg.setCornerRadius(dp(12));
        normalBg.setColor(0x1AFFFFFF); // Translucent slate card
        normalBg.setStroke(dp(1), 0x14FFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(12));
        focusBg.setColor(0xFFFFFFFF); // High-contrast crisp white focus card

        row.setBackground(normalBg);

        // 1. Leading Grayscale Glyph Icon (if present)
        ImageView leadingIcon = null;
        if (leadingIconRes != 0) {
            leadingIcon = new ImageView(this);
            leadingIcon.setImageResource(leadingIconRes);
            leadingIcon.setColorFilter(0xFF9AA0A6); // Grayscale
            leadingIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(22), dp(22));
            ilp.setMargins(0, 0, dp(14), 0);
            row.addView(leadingIcon, ilp);
        }

        // 2. Text Column (Title & Subtitle)
        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1.0f);
        textCol.setLayoutParams(tlp);

        TextView titleView = new TextView(this);
        titleView.setText(title);
        titleView.setTextColor(0xFFFFFFFF);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        titleView.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
        textCol.addView(titleView);

        TextView subView = null;
        if (subtitle != null && !subtitle.isEmpty()) {
            subView = new TextView(this);
            subView.setText(subtitle);
            subView.setTextColor(0xFF9AA0A6);
            subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            subView.setPadding(0, dp(2), 0, 0);
            textCol.addView(subView);
        }
        row.addView(textCol);

        // 3. Trailing Lock Glyph Icon (if present)
        ImageView trailingIcon = null;
        if (trailingIconRes != 0) {
            trailingIcon = new ImageView(this);
            trailingIcon.setImageResource(trailingIconRes);
            trailingIcon.setColorFilter(0xFF80868B); // Grayscale
            trailingIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams tlpIcon = new LinearLayout.LayoutParams(dp(18), dp(18));
            tlpIcon.setMargins(dp(8), 0, dp(4), 0);
            row.addView(trailingIcon, tlpIcon);
        }

        // 4. Trailing Badge Text (e.g. DETAILS / DHCP)
        TextView badgeView = null;
        if (badgeText != null && !badgeText.isEmpty()) {
            badgeView = new TextView(this);
            badgeView.setText(badgeText);
            badgeView.setTextColor(badgeColor != 0 ? badgeColor : 0xFFFFFFFF);
            badgeView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            badgeView.setTypeface(Typeface.SANS_SERIF, Typeface.BOLD);
            badgeView.setPadding(dp(10), dp(4), dp(10), dp(4));

            GradientDrawable bgb = new GradientDrawable();
            bgb.setCornerRadius(dp(8));
            bgb.setColor(0x28FFFFFF);
            badgeView.setBackground(bgb);

            row.addView(badgeView);
        }

        // 5. Custom Trailing Widget (e.g. Switch Slider)
        if (customTrailingWidget != null) {
            row.addView(customTrailingWidget);
        }

        final ImageView finalLeadIcon = leadingIcon;
        final ImageView finalTrailIcon = trailingIcon;
        final TextView finalSubView = subView;
        final TextView finalBadgeView = badgeView;
        final View finalSlider = customTrailingWidget;

        row.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                lastFocusedTag = v.getTag();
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
                titleView.setTextColor(0xFFFFFFFF);
                if (finalSubView != null) finalSubView.setTextColor(0xFF9AA0A6);
                if (finalLeadIcon != null) finalLeadIcon.setColorFilter(0xFF9AA0A6);
                if (finalTrailIcon != null) finalTrailIcon.setColorFilter(0xFF80868B);
                if (finalBadgeView != null) {
                    finalBadgeView.setTextColor(badgeColor != 0 ? badgeColor : 0xFFFFFFFF);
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

    private void toggleWifi(boolean enable) {
        if (wifiManager == null) return;
        try {
            wifiManager.setWifiEnabled(enable);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.Panel.ACTION_WIFI));
            } catch (Exception ignored) {}
        }
        handler.postDelayed(this::refreshWifiUi, 400);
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
        } catch (Exception ignored) {}
    }

    private String getSignalDescription(int rssi) {
        if (rssi >= -55) return "Excellent signal";
        if (rssi >= -68) return "Good signal";
        if (rssi >= -80) return "Fair signal";
        return "Weak signal";
    }

    /**
     * Shows detailed info for the currently connected Wi-Fi network with Disconnect / Forget action.
     */
    private void showConnectedNetworkDetailsDialog(String ssid, WifiInfo info) {
        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle(ssid);

        int ip = info.getIpAddress();
        String ipStr = String.format(Locale.US, "%d.%d.%d.%d",
                (ip & 0xff), (ip >> 8 & 0xff), (ip >> 16 & 0xff), (ip >> 24 & 0xff));
        String freq = info.getFrequency() >= 4900 ? "5 GHz" : "2.4 GHz";
        int speed = info.getLinkSpeed();
        int rssi = info.getRssi();

        String message = "Status: Connected\n"
                + "Signal strength: " + getSignalDescription(rssi) + " (" + rssi + " dBm)\n"
                + "Frequency: " + freq + " (" + info.getFrequency() + " MHz)\n"
                + (speed > 0 ? ("Link speed: " + speed + " Mbps\n") : "")
                + "IP Address: " + ipStr + "\n"
                + "MAC: " + info.getMacAddress();

        builder.setMessage(message);
        builder.setPositiveButton("Forget Network", (dialog, which) -> {
            try {
                if (wifiManager != null) {
                    wifiManager.disconnect();
                    wifiManager.removeNetwork(info.getNetworkId());
                    wifiManager.saveConfiguration();
                }
            } catch (Exception ignored) {}
            refreshWifiUi();
            Toast.makeText(this, "Disconnected from " + ssid, Toast.LENGTH_SHORT).show();
        });
        builder.setNegativeButton("Close", null);
        builder.show();
    }

    /**
     * Prompts password for secured network or connects immediately to open network.
     */
    private void promptConnectToNetwork(String ssid, boolean isSecured) {
        if (!isSecured) {
            connectOpenNetwork(ssid);
            return;
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert);
        builder.setTitle("Connect to " + ssid);

        LinearLayout dialogView = new LinearLayout(this);
        dialogView.setOrientation(LinearLayout.VERTICAL);
        dialogView.setPadding(dp(24), dp(12), dp(24), dp(12));

        TextView promptText = new TextView(this);
        promptText.setText("Enter Wi-Fi Password:");
        promptText.setTextColor(0xFFFFFFFF);
        promptText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        promptText.setPadding(0, 0, 0, dp(8));
        dialogView.addView(promptText);

        EditText passwordInput = new EditText(this);
        passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        passwordInput.setHint("Password");
        passwordInput.setSingleLine(true);
        passwordInput.setFocusable(true);
        dialogView.addView(passwordInput);

        CheckBox showPass = new CheckBox(this);
        showPass.setText("Show password");
        showPass.setTextColor(0xFF9AA0A6);
        showPass.setPadding(0, dp(8), 0, 0);
        showPass.setOnCheckedChangeListener((btn, isChecked) -> {
            if (isChecked) {
                passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            } else {
                passwordInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
            }
            passwordInput.setSelection(passwordInput.getText().length());
        });
        dialogView.addView(showPass);

        builder.setView(dialogView);
        builder.setPositiveButton("Connect", (dialog, which) -> {
            String password = passwordInput.getText().toString();
            connectSecuredNetwork(ssid, password);
        });
        builder.setNeutralButton("System Setup", (dialog, which) -> {
            try {
                Intent setupIntent = new Intent();
                setupIntent.setComponent(new ComponentName("com.android.tv.settings", "com.android.tv.settings.connectivity.setup.WifiSetupActivity"));
                setupIntent.putExtra("wifi_ssid", ssid);
                startActivity(setupIntent);
            } catch (Exception e) {
                openFullNetworkSettings();
            }
        });
        builder.setNegativeButton("Cancel", null);
        builder.show();
    }

    private void connectOpenNetwork(String ssid) {
        try {
            WifiConfiguration conf = new WifiConfiguration();
            conf.SSID = "\"" + ssid + "\"";
            conf.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
            int netId = wifiManager.addNetwork(conf);
            if (netId != -1) {
                wifiManager.disconnect();
                wifiManager.enableNetwork(netId, true);
                wifiManager.reconnect();
                Toast.makeText(this, "Connecting to " + ssid + "...", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            openFullNetworkSettings();
        }
        handler.postDelayed(this::refreshWifiUi, 1500);
    }

    private void connectSecuredNetwork(String ssid, String password) {
        try {
            WifiConfiguration conf = new WifiConfiguration();
            conf.SSID = "\"" + ssid + "\"";
            conf.preSharedKey = "\"" + password + "\"";
            int netId = wifiManager.addNetwork(conf);
            if (netId != -1) {
                wifiManager.disconnect();
                wifiManager.enableNetwork(netId, true);
                wifiManager.reconnect();
                Toast.makeText(this, "Connecting to " + ssid + "...", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Could not add network configuration", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            openFullNetworkSettings();
        }
        handler.postDelayed(this::refreshWifiUi, 1800);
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

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
