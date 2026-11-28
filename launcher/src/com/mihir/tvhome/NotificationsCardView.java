package com.mihir.tvhome;

import android.app.Dialog;
import android.app.Notification;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.provider.Settings;
import android.service.notification.StatusBarNotification;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * Compact TV-Focused Notifications Card docked directly beneath the Material You Media Player
 * in the left column of Quick Settings.
 *
 * - Shows ONLY TV-relevant notifications (software/remote updates, Play Store installs,
 *   USB/storage/Wi-Fi/hardware alerts) — Google Account / sign-in spam is strictly hidden
 * - Compact single-line rows (Title + Time only; click OK to view full details & actions)
 * - Dynamically expands vertically when > 1 notification is present while Music Player shrinks
 * - Strictly clips scrolled rows inside the scroll viewport so top cards never bleed out
 */
public class NotificationsCardView extends LinearLayout {

    public interface HostCallbacks {
        void onDismissQuickSettings();
        void onFocusTargetsChanged();
        void onNotificationCountChanged(int count);
        void onOpenWifiPanel();
        void onOpenBluetoothPanel();
        void onOpenSleepTimerPanel();
    }

    private static final class TvAlertItem {
        final String key;
        final int iconRes;
        final String title;
        final String timeLabel;
        final String fullMessage;
        final Runnable onClick;

        TvAlertItem(String key, int iconRes, String title, String timeLabel, String fullMessage, Runnable onClick) {
            this.key = key;
            this.iconRes = iconRes;
            this.title = title;
            this.timeLabel = timeLabel;
            this.fullMessage = fullMessage;
            this.onClick = onClick;
        }
    }

    private final Context ctx;
    private final HostCallbacks callbacks;

    private TextView countBadgeView;
    private TextView clearAllBtn;
    private GradientDrawable clearAllNormalBg, clearAllFocusBg;

    private MaxHeightScrollView listScrollView;
    private LinearLayout listContainer;
    private LinearLayout emptyStateView;

    private final List<View> notificationRows = new ArrayList<>();
    private final List<TvAlertItem> nativeTvAlerts = new ArrayList<>();
    private String lastFocusedNotifKey = null;
    private int upTargetId = View.NO_ID;
    private int clearUpTargetId = View.NO_ID;
    private int leftTargetId = View.NO_ID;
    private boolean listenerAttached = false;
    private boolean embeddedInScrollablePanel = false;
    private int lastReportedCount = -1;

    private final MediaMonitorService.NotificationsListener notifListener = this::refreshNotifications;

    public NotificationsCardView(Context context, HostCallbacks hostCallbacks) {
        super(context);
        this.ctx = context;
        this.callbacks = hostCallbacks;
        buildUi();
    }

    private void buildUi() {
        setOrientation(VERTICAL);
        setPadding(0, 0, 0, 0);
        setClickable(false);
        setFocusable(false);
        // Strict clipping so scrolled notifications never bleed out the top edge
        setClipChildren(true);
        setClipToPadding(true);

        // ================= HEADER ROW =================
        LinearLayout headerRow = new LinearLayout(ctx);
        headerRow.setOrientation(HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView bellIcon = new ImageView(ctx);
        bellIcon.setImageResource(R.drawable.ic_notifications);
        bellIcon.setColorFilter(0xFFA8C7FA);
        LinearLayout.LayoutParams bilp = new LinearLayout.LayoutParams(dp(15), dp(15));
        bilp.setMargins(dp(2), 0, dp(6), 0);
        headerRow.addView(bellIcon, bilp);

        TextView headerTitle = text(11.5f, "sans-serif-bold", 0xE6FFFFFF);
        headerTitle.setText("TV Notifications");
        headerTitle.setSingleLine(true);
        headerTitle.setEllipsize(TextUtils.TruncateAt.END);
        headerRow.addView(headerTitle);

        countBadgeView = text(9.5f, "sans-serif-bold", 0xFFA8C7FA);
        countBadgeView.setPadding(dp(6), dp(1.5f), dp(6), dp(1.5f));
        countBadgeView.setVisibility(View.GONE);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(9));
        badgeBg.setColor(0x2EA8C7FA);
        countBadgeView.setBackground(badgeBg);
        LinearLayout.LayoutParams bdl = new LinearLayout.LayoutParams(-2, -2);
        bdl.setMargins(dp(6), 0, 0, 0);
        headerRow.addView(countBadgeView, bdl);

        headerRow.addView(new View(ctx), new LinearLayout.LayoutParams(0, 1, 1f));

        clearAllBtn = text(10f, "sans-serif-medium", 0xDCE8EAED);
        clearAllBtn.setId(View.generateViewId());
        clearAllBtn.setText("Clear all");
        clearAllBtn.setPadding(dp(9), dp(3.5f), dp(9), dp(3.5f));
        clearAllBtn.setSingleLine(true);
        clearAllBtn.setFocusable(true);
        clearAllBtn.setFocusableInTouchMode(false);
        clearAllBtn.setClickable(true);
        clearAllBtn.setVisibility(View.GONE);

        clearAllNormalBg = new GradientDrawable();
        clearAllNormalBg.setCornerRadius(dp(12));
        clearAllNormalBg.setColor(0x1EFFFFFF);
        clearAllNormalBg.setStroke(dp(1), 0x22FFFFFF);

        clearAllFocusBg = new GradientDrawable();
        clearAllFocusBg.setCornerRadius(dp(12));
        clearAllFocusBg.setColor(Color.WHITE);

        clearAllBtn.setBackground(clearAllNormalBg);
        clearAllBtn.setOnFocusChangeListener((v, has) -> {
            clearAllBtn.setBackground(has ? clearAllFocusBg : clearAllNormalBg);
            clearAllBtn.setTextColor(has ? 0xFF111318 : 0xDCE8EAED);
            v.animate().scaleX(has ? 1.04f : 1f).scaleY(has ? 1.04f : 1f)
                    .setDuration(140)
                    .setInterpolator(has ? new OvershootInterpolator(1.3f) : new DecelerateInterpolator())
                    .start();
        });
        clearAllBtn.setOnClickListener(v -> {
            MediaMonitorService.dismissAllClearable();
            Toast.makeText(ctx, "Notifications cleared", Toast.LENGTH_SHORT).show();
            postDelayed(this::refreshNotifications, 220L);
        });
        headerRow.addView(clearAllBtn, new LinearLayout.LayoutParams(-2, -2));

        addView(headerRow, llp(-1, -2, 0, 0, 0, dp(6)));

        // ================= STRICTLY CLIPPED SCROLLABLE NOTIFICATION LIST =================
        listScrollView = new MaxHeightScrollView(ctx, computeMaxScrollHeightPx());
        listScrollView.setVerticalScrollBarEnabled(false);
        listScrollView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        listScrollView.setClipChildren(true);
        listScrollView.setClipToPadding(true);
        listScrollView.setClipToOutline(true);
        listScrollView.setVerticalFadingEdgeEnabled(true);
        listScrollView.setFadingEdgeLength(dp(10));
        listScrollView.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRect(0, 0, view.getWidth(), view.getHeight());
            }
        });

        listContainer = new LinearLayout(ctx);
        listContainer.setOrientation(VERTICAL);
        listContainer.setClipChildren(true);
        listContainer.setClipToPadding(true);
        listScrollView.addView(listContainer, new FrameLayout.LayoutParams(-1, -2));
        addView(listScrollView, new LinearLayout.LayoutParams(-1, -2));

        // ================= COMPACT EMPTY STATE =================
        emptyStateView = new LinearLayout(ctx);
        emptyStateView.setOrientation(HORIZONTAL);
        emptyStateView.setGravity(Gravity.CENTER_VERTICAL);
        emptyStateView.setPadding(dp(12), dp(9), dp(12), dp(9));

        GradientDrawable emptyBg = new GradientDrawable();
        emptyBg.setCornerRadius(dp(12));
        emptyBg.setColor(0x0EFFFFFF);
        emptyBg.setStroke(dp(1), 0x10FFFFFF);
        emptyStateView.setBackground(emptyBg);

        TextView emptyText = text(11.5f, "sans-serif", 0xFF9AA0A6);
        emptyText.setText("No new TV notifications");
        emptyStateView.addView(emptyText, new LinearLayout.LayoutParams(-1, -2));
        addView(emptyStateView, new LinearLayout.LayoutParams(-1, -2));

        refreshNotifications();
    }

    public void startListening() {
        if (!listenerAttached) {
            MediaMonitorService.addListener(notifListener);
            listenerAttached = true;
        }
        refreshNotifications();
    }

    public void stopListening() {
        if (listenerAttached) {
            MediaMonitorService.removeListener(notifListener);
            listenerAttached = false;
        }
    }

    /**
     * Updates live native TV system alerts (Wi-Fi disconnected, Remote low battery,
     * Sleep Timer active, Low internal storage) displayed right alongside Android TV notifications.
     */
    public void updateSystemTvAlerts(
            boolean wifiOff,
            boolean wifiDisconnected,
            String lowBatteryDeviceName,
            int lowBatteryPercent,
            String sleepTimerStatus
    ) {
        nativeTvAlerts.clear();

        if (wifiOff) {
            nativeTvAlerts.add(new TvAlertItem(
                    "tv_alert_wifi_off",
                    R.drawable.ic_wifi,
                    "Wi-Fi is turned off",
                    "Now",
                    "Turn on Wi-Fi in Network & Internet to connect your TV.",
                    () -> { if (callbacks != null) callbacks.onOpenWifiPanel(); }
            ));
        } else if (wifiDisconnected) {
            nativeTvAlerts.add(new TvAlertItem(
                    "tv_alert_wifi_disc",
                    R.drawable.ic_wifi,
                    "Wi-Fi not connected",
                    "Now",
                    "Your TV is not connected to a Wi-Fi network. Open Wi-Fi settings to reconnect.",
                    () -> { if (callbacks != null) callbacks.onOpenWifiPanel(); }
            ));
        }

        if (lowBatteryDeviceName != null && lowBatteryPercent >= 0 && lowBatteryPercent <= 20) {
            nativeTvAlerts.add(new TvAlertItem(
                    "tv_alert_remote_bat",
                    R.drawable.ic_bluetooth,
                    lowBatteryDeviceName + " battery low (" + lowBatteryPercent + "%)",
                    "Now",
                    "Replace or recharge your Bluetooth accessory batteries soon.",
                    () -> { if (callbacks != null) callbacks.onOpenBluetoothPanel(); }
            ));
        }

        if (sleepTimerStatus != null && !"Off".equalsIgnoreCase(sleepTimerStatus) && !sleepTimerStatus.trim().isEmpty()) {
            nativeTvAlerts.add(new TvAlertItem(
                    "tv_alert_sleep",
                    R.drawable.ic_sleep,
                    "Sleep timer: " + sleepTimerStatus,
                    "Active",
                    "Your TV will automatically sleep when the timer finishes.",
                    () -> { if (callbacks != null) callbacks.onOpenSleepTimerPanel(); }
            ));
        }

        long freeMb = getFreeStorageMb();
        if (freeMb >= 0 && freeMb < 500L) {
            nativeTvAlerts.add(new TvAlertItem(
                    "tv_alert_storage",
                    R.drawable.ic_settings,
                    "TV storage running low (" + freeMb + " MB left)",
                    "Alert",
                    "Free up storage space in TV Settings to keep apps and updates running smoothly.",
                    () -> {
                        try {
                            Intent i = new Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
                            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            ctx.startActivity(i);
                            if (callbacks != null) callbacks.onDismissQuickSettings();
                        } catch (Exception e) {
                            try {
                                Intent s = new Intent(Settings.ACTION_SETTINGS);
                                s.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                                ctx.startActivity(s);
                                if (callbacks != null) callbacks.onDismissQuickSettings();
                            } catch (Exception ignored) {}
                        }
                    }
            ));
        }

        refreshNotifications();
    }

    public void wireFocusTargets(int upTargetId, int clearUpTargetId, int leftTargetId) {
        this.upTargetId = upTargetId;
        this.clearUpTargetId = clearUpTargetId != View.NO_ID ? clearUpTargetId : upTargetId;
        this.leftTargetId = leftTargetId;
        applyInternalFocusGraph();
    }

    public void setEmbeddedInScrollablePanel(boolean embedded) {
        if (this.embeddedInScrollablePanel != embedded) {
            this.embeddedInScrollablePanel = embedded;
            if (listScrollView != null) {
                listScrollView.setMaxHeightPx(computeMaxScrollHeightPx());
                listScrollView.requestLayout();
            }
        }
    }

    private int computeMaxScrollHeightPx() {
        if (embeddedInScrollablePanel) {
            return -1;
        }
        float fs = Math.max(0.85f, Math.min(1.35f, ctx.getResources().getConfiguration().fontScale));
        // Sleek v1.9 proportions leave extra height (~204dp at 1.0x, ~176dp at 1.3x) for embedded notifications
        float maxDp = 204f - Math.max(0f, fs - 1f) * 90f;
        return dp(Math.max(150f, maxDp));
    }

    public View getFirstFocusableView() {
        if (!notificationRows.isEmpty()) {
            return notificationRows.get(0);
        }
        if (clearAllBtn.getVisibility() == View.VISIBLE) {
            return clearAllBtn;
        }
        return null;
    }

    public int getNotificationCount() {
        return notificationRows.size();
    }

    public void refreshNotifications() {
        boolean hadFocusInside = findFocus() != null;
        boolean clearAllHadFocus = clearAllBtn.hasFocus();

        List<StatusBarNotification> sysItems = MediaMonitorService.getFilteredNotifications();
        int totalCount = nativeTvAlerts.size() + sysItems.size();

        // Scale max scroll viewport to match live system font scaling cleanly inside Quick Settings
        listScrollView.setMaxHeightPx(computeMaxScrollHeightPx());

        listContainer.removeAllViews();
        notificationRows.clear();

        if (totalCount == 0) {
            countBadgeView.setVisibility(View.GONE);
            clearAllBtn.setVisibility(View.GONE);
            listScrollView.setVisibility(View.GONE);
            emptyStateView.setVisibility(View.VISIBLE);
            applyInternalFocusGraph();
            notifyCountAndFocus(0);
            return;
        }

        emptyStateView.setVisibility(View.GONE);
        listScrollView.setVisibility(View.VISIBLE);

        countBadgeView.setText(String.valueOf(totalCount));
        countBadgeView.setVisibility(View.VISIBLE);

        boolean anyClearable = false;
        for (StatusBarNotification sbn : sysItems) {
            if (sbn.isClearable()) {
                anyClearable = true;
                break;
            }
        }
        clearAllBtn.setVisibility(anyClearable ? View.VISIBLE : View.GONE);

        // 1. Native live TV status alerts first (Wi-Fi / Remote battery / Sleep timer / Storage)
        for (final TvAlertItem alert : nativeTvAlerts) {
            View row = createCompactRow(
                    alert.key,
                    null,
                    alert.iconRes,
                    alert.title,
                    alert.fullMessage,
                    alert.onClick
            );
            listContainer.addView(row);
            notificationRows.add(row);
        }

        // 2. Filtered Android TV notifications (software/remote updates, Play Store, system alerts)
        for (final StatusBarNotification sbn : sysItems) {
            Notification n = sbn.getNotification();
            Bundle extras = n.extras;
            String pkg = sbn.getPackageName();

            String titleStr = MediaMonitorService.extractCharSeq(extras, Notification.EXTRA_TITLE);
            if (titleStr.isEmpty()) titleStr = MediaMonitorService.extractCharSeq(extras, Notification.EXTRA_TITLE_BIG);
            String bodyStr = MediaMonitorService.extractCharSeq(extras, Notification.EXTRA_BIG_TEXT);
            if (bodyStr.isEmpty()) bodyStr = MediaMonitorService.extractCharSeq(extras, Notification.EXTRA_TEXT);
            if (bodyStr.isEmpty()) bodyStr = MediaMonitorService.extractCharSeq(extras, Notification.EXTRA_SUB_TEXT);
            if (titleStr.isEmpty()) titleStr = getAppLabel(pkg);

            String timeStr = formatCompactRelativeTime(sbn.getPostTime());
            String appName = getAppLabel(pkg);
            String metaStr = timeStr.isEmpty() ? appName : (appName + " • " + timeStr);
            String descStr = !bodyStr.isEmpty() ? bodyStr : appName;

            final String finalTitle = titleStr;
            final String finalBody = bodyStr;
            final String finalMeta = metaStr;

            View row = createCompactRow(
                    sbn.getKey(),
                    loadNotificationIcon(sbn),
                    R.drawable.ic_notifications,
                    finalTitle,
                    descStr,
                    () -> showNotificationActionDialog(sbn, finalTitle, finalBody, finalMeta)
            );
            listContainer.addView(row);
            notificationRows.add(row);
        }

        applyInternalFocusGraph();
        notifyCountAndFocus(totalCount);

        if (hadFocusInside) {
            if (clearAllHadFocus && clearAllBtn.getVisibility() == View.VISIBLE) {
                clearAllBtn.requestFocus();
            } else {
                View target = null;
                if (lastFocusedNotifKey != null) {
                    for (View r : notificationRows) {
                        if (lastFocusedNotifKey.equals(r.getTag())) {
                            target = r;
                            break;
                        }
                    }
                }
                if (target == null && !notificationRows.isEmpty()) {
                    target = notificationRows.get(0);
                }
                if (target != null) {
                    target.requestFocus();
                }
            }
        }
    }

    private void notifyCountAndFocus(int totalCount) {
        if (callbacks != null) {
            if (totalCount != lastReportedCount) {
                lastReportedCount = totalCount;
                callbacks.onNotificationCountChanged(totalCount);
            }
            callbacks.onFocusTargetsChanged();
        }
    }

    /**
     * Taller two-line notification card:
     * [ 20dp Icon ]  [ Title + Description (auto-marquees on focus; no timestamp) ]
     */
    private View createCompactRow(
            final String rowKey,
            Drawable customDrawable,
            int fallbackIconRes,
            String titleStr,
            String descStr,
            Runnable onClick
    ) {
        LinearLayout row = new LinearLayout(ctx);
        row.setId(View.generateViewId());
        row.setTag(rowKey);
        row.setOrientation(HORIZONTAL);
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
        normalBg.setStroke(dp(1), 0x1AFFFFFF);

        GradientDrawable focusBg = new GradientDrawable();
        focusBg.setCornerRadius(dp(13));
        focusBg.setColor(Color.WHITE);

        row.setBackground(normalBg);

        ImageView iconView = new ImageView(ctx);
        final boolean tintableIcon;
        if (customDrawable != null) {
            iconView.setImageDrawable(customDrawable);
            tintableIcon = false;
        } else {
            iconView.setImageResource(fallbackIconRes);
            iconView.setColorFilter(0xFFA8C7FA);
            tintableIcon = true;
        }
        iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(20), dp(20));
        ilp.setMargins(0, 0, dp(9), 0);
        row.addView(iconView, ilp);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(VERTICAL);
        textCol.setClipChildren(true);
        textCol.setClipToPadding(true);

        TextView titleView = text(11.5f, "sans-serif-medium", Color.WHITE);
        titleView.setText(titleStr);
        titleView.setIncludeFontPadding(false);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleView.setMarqueeRepeatLimit(-1);
        textCol.addView(titleView, new LinearLayout.LayoutParams(-1, -2));

        TextView descView = null;
        if (descStr != null && !descStr.trim().isEmpty()) {
            descView = text(10f, "sans-serif", 0xB8E8EAED);
            descView.setText(descStr.trim());
            descView.setIncludeFontPadding(false);
            descView.setSingleLine(true);
            descView.setEllipsize(TextUtils.TruncateAt.END);
            descView.setMarqueeRepeatLimit(-1);
            textCol.addView(descView, llp(-1, -2, 0, dp(2.5f), 0, 0));
        }

        row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        final TextView finalDesc = descView;
        row.setOnFocusChangeListener((v, has) -> {
            row.setBackground(has ? focusBg : normalBg);
            titleView.setTextColor(has ? 0xFF101214 : Color.WHITE);
            titleView.setHorizontalFadingEdgeEnabled(has);
            titleView.setFadingEdgeLength(dp(8));
            titleView.setHorizontallyScrolling(has);
            titleView.setEllipsize(has ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
            titleView.setSelected(has);
            if (finalDesc != null) {
                finalDesc.setTextColor(has ? 0xFF444444 : 0xB8E8EAED);
                finalDesc.setHorizontalFadingEdgeEnabled(has);
                finalDesc.setFadingEdgeLength(dp(8));
                finalDesc.setHorizontallyScrolling(has);
                finalDesc.setEllipsize(has ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
                finalDesc.setSelected(has);
            }
            if (tintableIcon) iconView.setColorFilter(has ? 0xFF101214 : 0xFFA8C7FA);
            if (has) lastFocusedNotifKey = rowKey;
        });

        row.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, dp(3), 0, dp(3));
        row.setLayoutParams(rlp);
        return row;
    }

    private void showNotificationActionDialog(
            final StatusBarNotification sbn,
            String titleStr,
            String bodyStr,
            String metaStr
    ) {
        Dialog dlg = new Dialog(ctx, android.R.style.Theme_DeviceDefault_Dialog_NoActionBar);
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawableResource(android.R.color.transparent);
        }

        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(VERTICAL);
        card.setPadding(dp(26), dp(22), dp(26), dp(20));

        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(22));
        bg.setColor(0xF6181C24);
        bg.setStroke(dp(1), 0x33FFFFFF);
        card.setBackground(bg);

        LinearLayout headRow = new LinearLayout(ctx);
        headRow.setOrientation(HORIZONTAL);
        headRow.setGravity(Gravity.CENTER_VERTICAL);

        ImageView iv = new ImageView(ctx);
        Drawable d = loadNotificationIcon(sbn);
        if (d != null) {
            iv.setImageDrawable(d);
        } else {
            iv.setImageResource(R.drawable.ic_notifications);
            iv.setColorFilter(0xFFA8C7FA);
        }
        headRow.addView(iv, llp(dp(22), dp(22), 0, 0, dp(10), 0));

        TextView meta = text(11.5f, "sans-serif-medium", 0xFFA8C7FA);
        meta.setText(metaStr);
        headRow.addView(meta);
        card.addView(headRow, llp(-1, -2, 0, 0, 0, dp(10)));

        TextView headTitle = text(16.5f, "sans-serif-bold", Color.WHITE);
        headTitle.setText(titleStr);
        card.addView(headTitle);

        if (bodyStr != null && !bodyStr.isEmpty()) {
            TextView msg = text(12.5f, "sans-serif", 0xDCE8EAED);
            msg.setText(bodyStr);
            msg.setLineSpacing(dp(3), 1f);
            card.addView(msg, llp(-1, -2, 0, dp(8), 0, dp(16)));
        } else {
            card.addView(new View(ctx), new LinearLayout.LayoutParams(1, dp(14)));
        }

        List<View> actionButtons = new ArrayList<>();
        Notification n = sbn.getNotification();

        if (n.contentIntent != null) {
            View openBtn = createDialogActionRow("Open", "Launch notification action", () -> {
                dlg.dismiss();
                try {
                    n.contentIntent.send();
                    if ((n.flags & Notification.FLAG_AUTO_CANCEL) != 0 && sbn.isClearable()) {
                        MediaMonitorService.dismissNotification(sbn.getKey());
                    }
                    if (callbacks != null) callbacks.onDismissQuickSettings();
                } catch (Exception e) {
                    Toast.makeText(ctx, "Unable to open notification", Toast.LENGTH_SHORT).show();
                }
            });
            card.addView(openBtn);
            actionButtons.add(openBtn);
        }

        if (n.actions != null) {
            for (final Notification.Action act : n.actions) {
                if (act == null || act.title == null || act.actionIntent == null) continue;
                final String actLabel = act.title.toString().trim();
                if (actLabel.isEmpty()) continue;
                View actBtn = createDialogActionRow(actLabel, "Notification action", () -> {
                    dlg.dismiss();
                    try {
                        act.actionIntent.send();
                        if (callbacks != null) callbacks.onDismissQuickSettings();
                    } catch (Exception e) {
                        Toast.makeText(ctx, "Action unavailable", Toast.LENGTH_SHORT).show();
                    }
                });
                card.addView(actBtn);
                actionButtons.add(actBtn);
            }
        }

        if (sbn.isClearable()) {
            View dismissBtn = createDialogActionRow("Dismiss", "Remove this notification", () -> {
                dlg.dismiss();
                MediaMonitorService.dismissNotification(sbn.getKey());
                postDelayed(this::refreshNotifications, 180L);
            });
            card.addView(dismissBtn);
            actionButtons.add(dismissBtn);
        }

        View closeBtn = createDialogActionRow("Close", null, dlg::dismiss);
        card.addView(closeBtn);
        actionButtons.add(closeBtn);

        for (int i = 0; i < actionButtons.size(); i++) {
            View b = actionButtons.get(i);
            b.setId(View.generateViewId());
            if (i > 0) b.setNextFocusUpId(actionButtons.get(i - 1).getId());
            if (i < actionButtons.size() - 1) b.setNextFocusDownId(actionButtons.get(i + 1).getId());
            b.setNextFocusLeftId(b.getId());
            b.setNextFocusRightId(b.getId());
        }

        dlg.setContentView(card, new ViewGroup.LayoutParams(dp(440), -2));
        dlg.show();
        if (!actionButtons.isEmpty()) {
            actionButtons.get(0).post(() -> actionButtons.get(0).requestFocus());
        }
    }

    private View createDialogActionRow(String title, String subtitle, Runnable onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(VERTICAL);
        row.setPadding(dp(16), dp(10), dp(16), dp(10));
        row.setFocusable(true);
        row.setFocusableInTouchMode(false);
        row.setClickable(true);

        GradientDrawable norm = new GradientDrawable();
        norm.setCornerRadius(dp(12));
        norm.setColor(0x1AFFFFFF);
        norm.setStroke(dp(1), 0x16FFFFFF);

        GradientDrawable foc = new GradientDrawable();
        foc.setCornerRadius(dp(12));
        foc.setColor(Color.WHITE);

        row.setBackground(norm);

        TextView t = text(13f, "sans-serif-medium", Color.WHITE);
        t.setText(title);
        row.addView(t);

        TextView s = null;
        if (subtitle != null && !subtitle.isEmpty()) {
            s = text(10.5f, "sans-serif", 0xFF9AA0A6);
            s.setText(subtitle);
            row.addView(s, llp(-1, -2, 0, dp(1), 0, 0));
        }
        final TextView finalSub = s;
        row.setOnFocusChangeListener((v, has) -> {
            row.setBackground(has ? foc : norm);
            t.setTextColor(has ? 0xFF101214 : Color.WHITE);
            if (finalSub != null) finalSub.setTextColor(has ? 0xFF3C4043 : 0xFF9AA0A6);
        });
        row.setOnClickListener(v -> onClick.run());

        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(3), 0, dp(3));
        row.setLayoutParams(lp);
        return row;
    }

    private void applyInternalFocusGraph() {
        boolean hasClear = clearAllBtn.getVisibility() == View.VISIBLE;
        int nCount = notificationRows.size();

        if (hasClear) {
            clearAllBtn.setNextFocusLeftId(leftTargetId != View.NO_ID ? leftTargetId : clearAllBtn.getId());
            clearAllBtn.setNextFocusUpId(clearUpTargetId != View.NO_ID ? clearUpTargetId : clearAllBtn.getId());
            clearAllBtn.setNextFocusRightId(clearAllBtn.getId());
            clearAllBtn.setNextFocusDownId(nCount > 0 ? notificationRows.get(0).getId() : clearAllBtn.getId());
        }

        for (int i = 0; i < nCount; i++) {
            View r = notificationRows.get(i);
            r.setNextFocusLeftId(leftTargetId != View.NO_ID ? leftTargetId : r.getId());
            r.setNextFocusRightId(r.getId());
            if (i == 0) {
                r.setNextFocusUpId(hasClear ? clearAllBtn.getId()
                        : (upTargetId != View.NO_ID ? upTargetId : r.getId()));
            } else {
                r.setNextFocusUpId(notificationRows.get(i - 1).getId());
            }
            r.setNextFocusDownId(i < nCount - 1 ? notificationRows.get(i + 1).getId() : r.getId());
        }
    }

    private long getFreeStorageMb() {
        try {
            StatFs stat = new StatFs(Environment.getDataDirectory().getPath());
            return stat.getAvailableBytes() / (1024L * 1024L);
        } catch (Exception e) {
            return -1L;
        }
    }

    private Drawable loadNotificationIcon(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        try {
            return ctx.getPackageManager().getApplicationIcon(pkg);
        } catch (Exception ignored) {}
        try {
            Icon small = sbn.getNotification().getSmallIcon();
            if (small != null) {
                return small.loadDrawable(ctx);
            }
        } catch (Exception ignored) {}
        return null;
    }

    private String getAppLabel(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "TV";
        if ("com.google.android.gms".equals(pkg)) return "System Update";
        if ("com.onn.updatenotification".equals(pkg)) return "TV Update";
        if ("com.google.android.tv.dfuservice".equals(pkg)) return "Remote Update";
        if ("com.droidlogic.android.tv.connecteddevices".equals(pkg)) return "Accessory";
        if ("com.android.vending".equals(pkg)) return "Play Store";
        if ("android".equals(pkg)) return "Android TV";
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            if (l != null && l.length() > 0) return l.toString();
        } catch (Exception ignored) {}
        return pkg;
    }

    private static String formatCompactRelativeTime(long postTimeMs) {
        if (postTimeMs <= 0L) return "";
        long diffSec = Math.max(0L, (System.currentTimeMillis() - postTimeMs) / 1000L);
        if (diffSec < 60L) return "Just now";
        long mins = diffSec / 60L;
        if (mins < 60L) return mins + "m";
        long hrs = mins / 60L;
        if (hrs < 24L) return hrs + "h";
        long days = hrs / 24L;
        return days + "d";
    }

    private TextView text(float sp, String font, int color) {
        TextView t = new TextView(ctx);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTypeface(Typeface.create(font, Typeface.NORMAL));
        t.setTextColor(color);
        return t;
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }

    private LinearLayout.LayoutParams llp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    /** TvScrollView variant that wraps compactly and strictly clamps max viewport height. */
    private static final class MaxHeightScrollView extends TvScrollView {
        private int maxHeightPx;

        MaxHeightScrollView(Context context, int maxHeightPx) {
            super(context);
            this.maxHeightPx = maxHeightPx;
        }

        @Override
        public void setMaxHeightPx(int maxHeightPx) {
            if (this.maxHeightPx != maxHeightPx) {
                this.maxHeightPx = maxHeightPx;
                requestLayout();
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            if (maxHeightPx <= 0) {
                // Inside unified scrollable Quick Settings: expand naturally so outer TvScrollView scrolls everything seamlessly
                int expandedSpec = MeasureSpec.makeMeasureSpec(1 << 28, MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, expandedSpec);
                return;
            }
            int cappedHeightSpec = MeasureSpec.makeMeasureSpec(maxHeightPx, MeasureSpec.AT_MOST);
            super.onMeasure(widthMeasureSpec, cappedHeightSpec);
        }

        @Override
        public void requestChildFocus(View child, View focused) {
            if (maxHeightPx <= 0) {
                // Propagate focus coordinates directly to outer Quick Settings TvScrollView
                if (getParent() != null) {
                    getParent().requestChildFocus(this, focused);
                }
                return;
            }
            super.requestChildFocus(child, focused);
        }
    }
}
