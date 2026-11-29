package com.mihir.tvhome;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Google Material You (Android 14/15 Expressive) Media Player Popup Card
 * docked to the left of Quick Settings.
 *
 * Features:
 * - Dynamic Material You tonal palette extracted from live album artwork
 * - Full-bleed blurred/tinted artwork backdrop with diagonal tonal scrim
 * - Source app launcher chip + multi-session switcher + live Audio Output chip
 * - Expressive morphing Play/Pause FAB (squircle while playing <-> circle while paused)
 * - Authentic animated Material You squiggly progress bar + live elapsed/duration timer
 * - Full TV D-Pad navigation seamlessly bridged to Quick Settings tiles on the right
 */
public class MaterialMediaPlayerView extends FrameLayout {

    public interface HostCallbacks {
        void onOpenAudioOutput();
        void onDismissQuickSettings();
        void onFocusTargetsChanged();
    }

    private final Context ctx;
    private final HostCallbacks callbacks;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaSessionManager mediaSessionManager;
    private boolean sessionListenerRegistered = false;

    private final List<MediaController> availableSessions = new ArrayList<>();
    private MediaController activeController;
    private int selectedSessionIndex = 0;

    // Dynamic Material You Tonal Palette (defaults: Google Material You Periwinkle/Blue)
    private int paletteAccent = 0xFFA8C7FA;       // primaryContainer / vibrant pastel accent
    private int paletteOnAccent = 0xFF062E6F;     // onPrimaryContainer deep contrast glyph
    private int paletteScrimDark = 0xFF1A202C;    // surface tint derived from album art
    private int paletteScrimLight = 0xFF283142;   // subtle highlight tint

    // Layered visual surfaces
    private ImageView backdropArtView;
    private View scrimOverlayView;
    private View borderOverlayView;
    private GradientDrawable cardBorderDrawable;
    private LinearLayout contentCol;
    private LinearLayout topRow;
    private LinearLayout midRow;
    private LinearLayout metaCol;
    private LinearLayout transportRow;
    private LinearLayout progressCol;
    private LinearLayout timeRow;
    private LinearLayout idleHeader;
    private FrameLayout sideArtWrap;
    private ImageView sideArtView;
    private ImageView sideArtFallbackIcon;
    private boolean compactMode = false;
    private boolean albumArtBackground = true;
    private boolean showProgressBar = true;
    private boolean hideTopChips = false;
    private final Map<TextView, Boolean> marqueeStates = new IdentityHashMap<>();

    // Top bar chips
    private LinearLayout appChip;
    private ImageView appChipIcon;
    private TextView appChipLabel;
    private GradientDrawable appChipNormalBg, appChipFocusBg;

    private TextView sessionSwitchChip;
    private GradientDrawable switchChipNormalBg, switchChipFocusBg;

    private LinearLayout outputChip;
    private ImageView outputChipIcon;
    private TextView outputChipLabel;
    private GradientDrawable outputChipNormalBg, outputChipFocusBg;

    // Active Media Content
    private LinearLayout activeContainer;
    private TextView trackTitleView;
    private TextView trackArtistView;
    private FrameLayout playPauseFab;
    private ImageView playPauseIcon;
    private GradientDrawable playFabBg;

    private FrameLayout prevBtn;
    private ImageView prevIcon;
    private GradientDrawable prevNormalBg, prevFocusBg;

    private FrameLayout nextBtn;
    private ImageView nextIcon;
    private GradientDrawable nextNormalBg, nextFocusBg;

    private MaterialSquigglyProgressView squigglyProgress;
    private TextView elapsedText;
    private TextView durationText;

    // Idle Content (shown cleanly when no music/media session is active)
    private LinearLayout idleContainer;
    private ImageView idleMusicIcon;
    private TextView idleTitleView;
    private TextView idleSubView;
    private TextView idleOpenBtn;
    private GradientDrawable idleBtnNormalBg, idleBtnFocusBg;

    // Focus bridge IDs supplied by QuickSettingsActivity
    private int rightTopTargetId = View.NO_ID;
    private int rightMidTargetId = View.NO_ID;
    private int rightBottomTargetId = View.NO_ID;
    private int upLeftTargetId = View.NO_ID;
    private int upRightTargetId = View.NO_ID;
    private int downTargetId = View.NO_ID;
    private boolean embeddedInsideQuickSettings = false;
    private float cardCornerDp = 22f;

    // Artwork & progress tracking
    private String lastArtKey = null;
    private Bitmap currentArtBitmap = null;
    private boolean currentIsPlaying = false;
    private long currentDurationMs = 0L;
    private String currentAudioOutput = "TV Speakers";
    private String lastBoundAppPkg = null;
    private Boolean lastPlayIconState = null;

    private final Runnable progressTicker = new Runnable() {
        @Override
        public void run() {
            updateLiveProgress();
            if (activeController != null && currentIsPlaying) {
                handler.postDelayed(this, 500L);
            }
        }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChangedListener =
            controllers -> handler.post(() -> handleSessionsUpdated(controllers));

    private final MediaController.Callback activeControllerCallback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState state) {
            handler.post(() -> bindActiveControllerUi());
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            handler.post(() -> bindActiveControllerUi());
        }

        @Override
        public void onSessionDestroyed() {
            handler.post(() -> refreshActiveSessions());
        }
    };

    public MaterialMediaPlayerView(Context context, HostCallbacks hostCallbacks) {
        super(context);
        this.ctx = context;
        this.callbacks = hostCallbacks;
        buildMaterialYouUi();
    }

    private void buildMaterialYouUi() {
        setClickable(true);
        setFocusable(false);
        setClipToOutline(true);
        setElevation(dp(12));
        setOutlineSpotShadowColor(0x99000000);
        setOutlineAmbientShadowColor(0x55000000);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(cardCornerDp));
            }
        });

        // 1. Full-bleed Album Artwork Backdrop
        backdropArtView = new ImageView(ctx);
        backdropArtView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdropArtView.setAlpha(0.88f);
        addView(backdropArtView, new LayoutParams(-1, -1));

        // 2. Dynamic Material You Tonal Scrim Gradient
        scrimOverlayView = new View(ctx);
        addView(scrimOverlayView, new LayoutParams(-1, -1));

        // 3. Foreground Content Column (compact v1.9 silhouette with gentle font-scale padding)
        contentCol = new LinearLayout(ctx);
        contentCol.setOrientation(LinearLayout.VERTICAL);
        contentCol.setPadding(dp(14), dp(10), dp(14), dp(10));
        contentCol.setClipChildren(false);
        contentCol.setClipToPadding(false);
        addView(contentCol, new LayoutParams(-1, -1));

        // ================= TOP BAR: APP CHIP + SESSION SWITCHER + OUTPUT CHIP =================
        topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setClipChildren(false);
        topRow.setClipToPadding(false);

        // App Source Chip (Left) — strictly clipped inside pill with dynamic anti-clipping width + focus marquee
        appChip = new LinearLayout(ctx);
        appChip.setId(View.generateViewId());
        appChip.setOrientation(LinearLayout.HORIZONTAL);
        appChip.setGravity(Gravity.CENTER_VERTICAL);
        appChip.setPadding(dp(7), dp(4), dp(9), dp(4));
        appChip.setClipChildren(true);
        appChip.setClipToPadding(true);
        appChip.setFocusable(true);
        appChip.setFocusableInTouchMode(false);
        appChip.setClickable(true);

        appChipNormalBg = pillDrawable(0x2EFFFFFF, 0x26FFFFFF, dp(14));
        appChipFocusBg = pillDrawable(Color.WHITE, Color.WHITE, dp(14));
        appChip.setBackground(appChipNormalBg);

        appChipIcon = new ImageView(ctx);
        appChipIcon.setImageResource(R.drawable.ic_music_note);
        appChipIcon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ailp = new LinearLayout.LayoutParams(dp(15), dp(15));
        ailp.setMargins(0, 0, dp(5), 0);
        appChip.addView(appChipIcon, ailp);

        appChipLabel = text(10.5f, "sans-serif-medium", Color.WHITE);
        appChipLabel.setText("Music");
        appChipLabel.setSingleLine(true);
        appChipLabel.setIncludeFontPadding(false);
        appChipLabel.setEllipsize(TextUtils.TruncateAt.END);
        appChipLabel.setMarqueeRepeatLimit(-1);
        appChip.addView(appChipLabel);

        appChip.setOnFocusChangeListener((v, has) -> {
            appChip.setBackground(has ? appChipFocusBg : appChipNormalBg);
            appChipLabel.setTextColor(has ? 0xFF111318 : Color.WHITE);
            if (activeController == null) {
                appChipIcon.setColorFilter(has ? 0xFF111318 : paletteAccent);
            }
            animateScale(v, has ? 1.02f : 1f);
            scheduleCardMarqueeSync();
        });
        appChip.setOnClickListener(v -> openActiveOrPreferredMusicApp());
        topRow.addView(appChip, new LinearLayout.LayoutParams(-2, -2));

        // Multi-Session Switcher Pill (only shown when >1 active media session exists)
        sessionSwitchChip = text(9.5f, "sans-serif-bold", 0xE6FFFFFF);
        sessionSwitchChip.setId(View.generateViewId());
        sessionSwitchChip.setPadding(dp(7), dp(4), dp(7), dp(4));
        sessionSwitchChip.setSingleLine(true);
        sessionSwitchChip.setIncludeFontPadding(false);
        sessionSwitchChip.setFocusable(true);
        sessionSwitchChip.setFocusableInTouchMode(false);
        sessionSwitchChip.setClickable(true);
        sessionSwitchChip.setVisibility(View.GONE);
        switchChipNormalBg = pillDrawable(0x26FFFFFF, 0x24FFFFFF, dp(12));
        switchChipFocusBg = pillDrawable(Color.WHITE, Color.WHITE, dp(12));
        sessionSwitchChip.setBackground(switchChipNormalBg);
        sessionSwitchChip.setOnFocusChangeListener((v, has) -> {
            sessionSwitchChip.setBackground(has ? switchChipFocusBg : switchChipNormalBg);
            sessionSwitchChip.setTextColor(has ? 0xFF111318 : 0xE6FFFFFF);
            animateScale(v, has ? 1.03f : 1f);
            scheduleCardMarqueeSync();
        });
        sessionSwitchChip.setOnClickListener(v -> cycleNextSession());
        LinearLayout.LayoutParams sslp = new LinearLayout.LayoutParams(-2, -2);
        sslp.setMargins(dp(5), 0, 0, 0);
        topRow.addView(sessionSwitchChip, sslp);

        // Flexible spacer with guaranteed minimum separation between left and right chips
        View topSpacer = new View(ctx);
        topSpacer.setMinimumWidth(dp(6));
        topRow.addView(topSpacer, new LinearLayout.LayoutParams(0, 1, 1f));

        // Material You Output Chip (Right — opens Audio Output panel directly!)
        outputChip = new LinearLayout(ctx);
        outputChip.setId(View.generateViewId());
        outputChip.setOrientation(LinearLayout.HORIZONTAL);
        outputChip.setGravity(Gravity.CENTER_VERTICAL);
        outputChip.setPadding(dp(8), dp(4), dp(9), dp(4));
        outputChip.setClipChildren(true);
        outputChip.setClipToPadding(true);
        outputChip.setFocusable(true);
        outputChip.setFocusableInTouchMode(false);
        outputChip.setClickable(true);

        outputChipNormalBg = pillDrawable(0x30A8C7FA, 0x38FFFFFF, dp(14));
        outputChipFocusBg = pillDrawable(Color.WHITE, Color.WHITE, dp(14));
        outputChip.setBackground(outputChipNormalBg);

        outputChipIcon = new ImageView(ctx);
        outputChipIcon.setImageResource(R.drawable.ic_volume);
        outputChipIcon.setColorFilter(paletteAccent);
        LinearLayout.LayoutParams oilp = new LinearLayout.LayoutParams(dp(13), dp(13));
        oilp.setMargins(0, 0, dp(5), 0);
        outputChip.addView(outputChipIcon, oilp);

        outputChipLabel = text(10.5f, "sans-serif-medium", Color.WHITE);
        outputChipLabel.setText(currentAudioOutput);
        outputChipLabel.setSingleLine(true);
        outputChipLabel.setIncludeFontPadding(false);
        outputChipLabel.setEllipsize(TextUtils.TruncateAt.END);
        outputChipLabel.setMarqueeRepeatLimit(-1);
        outputChip.addView(outputChipLabel);

        outputChip.setOnFocusChangeListener((v, has) -> {
            outputChip.setBackground(has ? outputChipFocusBg : outputChipNormalBg);
            outputChipLabel.setTextColor(has ? 0xFF111318 : Color.WHITE);
            outputChipIcon.setColorFilter(has ? 0xFF111318 : paletteAccent);
            animateScale(v, has ? 1.02f : 1f);
            scheduleCardMarqueeSync();
        });
        outputChip.setOnClickListener(v -> {
            if (callbacks != null) callbacks.onOpenAudioOutput();
        });
        topRow.addView(outputChip, new LinearLayout.LayoutParams(-2, -2));

        contentCol.addView(topRow, llp(-1, -2, 0, 0, 0, sdpH(5)));

        // ================= ACTIVE PLAYER BODY =================
        activeContainer = new LinearLayout(ctx);
        activeContainer.setOrientation(LinearLayout.VERTICAL);
        activeContainer.setClipChildren(false);
        activeContainer.setClipToPadding(false);

        // Middle Row: Optional Side Album Art + Track Title/Artist on Left, Material You Play/Pause FAB on Right
        midRow = new LinearLayout(ctx);
        midRow.setOrientation(LinearLayout.HORIZONTAL);
        midRow.setGravity(Gravity.CENTER_VERTICAL);
        midRow.setClipChildren(false);
        midRow.setClipToPadding(false);

        sideArtWrap = new FrameLayout(ctx);
        GradientDrawable sideArtBg = new GradientDrawable();
        sideArtBg.setColor(0xFF282E3A);
        sideArtBg.setCornerRadius(dp(9));
        sideArtWrap.setBackground(sideArtBg);
        sideArtWrap.setClipToOutline(true);
        sideArtWrap.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(compactMode ? 7 : 9));
            }
        });
        sideArtFallbackIcon = new ImageView(ctx);
        sideArtFallbackIcon.setImageResource(R.drawable.ic_music_note);
        sideArtFallbackIcon.setColorFilter(0x88FFFFFF);
        sideArtWrap.addView(sideArtFallbackIcon, new LayoutParams(dp(20), dp(20), Gravity.CENTER));
        sideArtView = new ImageView(ctx);
        sideArtView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        sideArtWrap.addView(sideArtView, new LayoutParams(-1, -1));
        sideArtWrap.setVisibility(View.GONE);
        midRow.addView(sideArtWrap, llp(dp(48), dp(48), 0, 0, dp(10), 0));

        metaCol = new LinearLayout(ctx);
        metaCol.setOrientation(LinearLayout.VERTICAL);
        metaCol.setClipChildren(true);
        metaCol.setClipToPadding(true);

        trackTitleView = text(14.5f, "sans-serif-medium", Color.WHITE);
        trackTitleView.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        trackTitleView.setSingleLine(true);
        trackTitleView.setEllipsize(TextUtils.TruncateAt.END);
        trackTitleView.setMarqueeRepeatLimit(-1);
        trackTitleView.setShadowLayer(dp(6), 0, dp(1), 0x88000000);
        metaCol.addView(trackTitleView, new LinearLayout.LayoutParams(-1, -2));

        trackArtistView = text(11f, "sans-serif", 0xDCE8EAED);
        trackArtistView.setSingleLine(true);
        trackArtistView.setEllipsize(TextUtils.TruncateAt.END);
        trackArtistView.setMarqueeRepeatLimit(-1);
        trackArtistView.setShadowLayer(dp(5), 0, dp(1), 0x77000000);
        metaCol.addView(trackArtistView, llp(-1, -2, 0, dp(2), 0, 0));

        LinearLayout.LayoutParams mclp = new LinearLayout.LayoutParams(0, -2, 1f);
        mclp.setMargins(0, 0, dp(12), 0);
        midRow.addView(metaCol, mclp);

        // Expressive Material You Morphing Play/Pause FAB (keeps sleek compact proportions)
        int fabSz = dp(44);
        int fabIcSz = dp(22);
        playPauseFab = new FrameLayout(ctx);
        playPauseFab.setId(View.generateViewId());
        playPauseFab.setFocusable(true);
        playPauseFab.setFocusableInTouchMode(false);
        playPauseFab.setClickable(true);
        playPauseFab.setElevation(dp(6));

        playFabBg = new GradientDrawable();
        playFabBg.setColor(paletteAccent);
        playFabBg.setCornerRadius(fabSz / 2f);
        playPauseFab.setBackground(playFabBg);

        playPauseIcon = new ImageView(ctx);
        playPauseIcon.setImageResource(R.drawable.ic_play);
        playPauseIcon.setColorFilter(paletteOnAccent);
        playPauseFab.addView(playPauseIcon, new LayoutParams(fabIcSz, fabIcSz, Gravity.CENTER));

        playPauseFab.setOnFocusChangeListener((v, has) -> {
            updatePlayFabAppearance(has);
            animateScale(v, has ? 1.07f : 1f);
            scheduleCardMarqueeSync();
        });
        playPauseFab.setOnClickListener(v -> togglePlayPause());

        midRow.addView(playPauseFab, new LinearLayout.LayoutParams(fabSz, fabSz));
        activeContainer.addView(midRow, new LinearLayout.LayoutParams(-1, 0, 1f));

        // Bottom Transport Row: [ Prev ]  [ Elapsed | Squiggly Progress | Duration ]  [ Next ]
        transportRow = new LinearLayout(ctx);
        transportRow.setOrientation(LinearLayout.HORIZONTAL);
        transportRow.setGravity(Gravity.CENTER_VERTICAL);
        transportRow.setClipChildren(false);
        transportRow.setClipToPadding(false);

        int tBtnSz = dp(32);
        prevNormalBg = pillDrawable(0x20FFFFFF, 0x18FFFFFF, tBtnSz / 2);
        prevFocusBg = pillDrawable(Color.WHITE, Color.WHITE, tBtnSz / 2);
        prevBtn = createTransportIconButton(R.drawable.ic_skip_previous, prevNormalBg, prevFocusBg, () -> skipPrevious());
        prevIcon = (ImageView) prevBtn.getChildAt(0);
        transportRow.addView(prevBtn, new LinearLayout.LayoutParams(tBtnSz, tBtnSz));

        progressCol = new LinearLayout(ctx);
        progressCol.setOrientation(LinearLayout.VERTICAL);
        progressCol.setGravity(Gravity.CENTER_VERTICAL);

        squigglyProgress = new MaterialSquigglyProgressView(ctx);
        squigglyProgress.setAccentColor(paletteAccent);
        progressCol.addView(squigglyProgress, new LinearLayout.LayoutParams(-1, dp(16)));

        timeRow = new LinearLayout(ctx);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);

        elapsedText = text(9.5f, "sans-serif-medium", 0xCCE8EAED);
        elapsedText.setIncludeFontPadding(false);
        elapsedText.setSingleLine(true);
        elapsedText.setFontFeatureSettings("tnum");
        elapsedText.setMinWidth(dp(26));
        elapsedText.setText("0:00");
        timeRow.addView(elapsedText, new LinearLayout.LayoutParams(0, -2, 1f));

        durationText = text(9.5f, "sans-serif-medium", 0xA8E8EAED);
        durationText.setIncludeFontPadding(false);
        durationText.setSingleLine(true);
        durationText.setFontFeatureSettings("tnum");
        durationText.setMinWidth(dp(26));
        durationText.setText("0:00");
        durationText.setGravity(Gravity.END);
        timeRow.addView(durationText, new LinearLayout.LayoutParams(dp(36), -2));

        progressCol.addView(timeRow, llp(-1, -2, dp(3), dp(1), dp(3), 0));

        LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, -2, 1f);
        pclp.setMargins(dp(8), 0, dp(8), 0);
        transportRow.addView(progressCol, pclp);

        nextNormalBg = pillDrawable(0x20FFFFFF, 0x18FFFFFF, tBtnSz / 2);
        nextFocusBg = pillDrawable(Color.WHITE, Color.WHITE, tBtnSz / 2);
        nextBtn = createTransportIconButton(R.drawable.ic_skip_next, nextNormalBg, nextFocusBg, () -> skipNext());
        nextIcon = (ImageView) nextBtn.getChildAt(0);
        transportRow.addView(nextBtn, new LinearLayout.LayoutParams(tBtnSz, tBtnSz));

        activeContainer.addView(transportRow, llp(-1, -2, 0, dp(4), 0, 0));
        contentCol.addView(activeContainer, new LinearLayout.LayoutParams(-1, 0, 1f));

        // ================= IDLE BODY (SCALES WITH SYSTEM FONT SCALE — ZERO BUTTON CUTOFF) =================
        idleContainer = new LinearLayout(ctx);
        idleContainer.setOrientation(LinearLayout.VERTICAL);
        idleContainer.setGravity(Gravity.CENTER_VERTICAL);
        idleContainer.setVisibility(View.GONE);
        idleContainer.setClipChildren(false);
        idleContainer.setClipToPadding(false);

        idleHeader = new LinearLayout(ctx);
        idleHeader.setOrientation(LinearLayout.HORIZONTAL);
        idleHeader.setGravity(Gravity.CENTER_VERTICAL);

        int badgeSz = dp(30);
        FrameLayout noteBadge = new FrameLayout(ctx);
        GradientDrawable noteBg = new GradientDrawable();
        noteBg.setCornerRadius(dp(11));
        noteBg.setColor(0x2EA8C7FA);
        noteBadge.setBackground(noteBg);
        idleMusicIcon = new ImageView(ctx);
        idleMusicIcon.setImageResource(R.drawable.ic_music_note);
        idleMusicIcon.setColorFilter(paletteAccent);
        noteBadge.addView(idleMusicIcon, new LayoutParams(dp(16), dp(16), Gravity.CENTER));
        idleHeader.addView(noteBadge, llp(badgeSz, badgeSz, 0, 0, dp(10), 0));

        LinearLayout idleTextCol = new LinearLayout(ctx);
        idleTextCol.setOrientation(LinearLayout.VERTICAL);
        idleTextCol.setClipChildren(true);
        idleTextCol.setClipToPadding(true);

        idleTitleView = text(13f, "sans-serif-bold", Color.WHITE);
        idleTitleView.setText("Nothing playing");
        idleTitleView.setIncludeFontPadding(false);
        idleTitleView.setSingleLine(true);
        idleTitleView.setEllipsize(TextUtils.TruncateAt.END);
        idleTitleView.setMarqueeRepeatLimit(-1);
        idleTextCol.addView(idleTitleView);

        idleSubView = text(10f, "sans-serif", 0xB8E8EAED);
        idleSubView.setText("Play music to control it here");
        idleSubView.setIncludeFontPadding(false);
        idleSubView.setSingleLine(true);
        idleSubView.setEllipsize(TextUtils.TruncateAt.END);
        idleSubView.setMarqueeRepeatLimit(-1);
        idleTextCol.addView(idleSubView, llp(-1, -2, 0, dp(2), 0, 0));

        idleHeader.addView(idleTextCol, new LinearLayout.LayoutParams(0, -2, 1f));
        idleContainer.addView(idleHeader, llp(-1, -2, 0, dp(1), 0, dp(7)));

        idleOpenBtn = text(11.5f, "sans-serif-bold", paletteOnAccent);
        idleOpenBtn.setId(View.generateViewId());
        idleOpenBtn.setText("Open Music Player");
        idleOpenBtn.setIncludeFontPadding(false);
        idleOpenBtn.setSingleLine(true);
        idleOpenBtn.setEllipsize(TextUtils.TruncateAt.END);
        idleOpenBtn.setMarqueeRepeatLimit(-1);
        idleOpenBtn.setGravity(Gravity.CENTER);
        idleOpenBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
        idleOpenBtn.setFocusable(true);
        idleOpenBtn.setFocusableInTouchMode(false);
        idleOpenBtn.setClickable(true);

        idleBtnNormalBg = pillDrawable(paletteAccent, 0, dp(17));
        idleBtnFocusBg = pillDrawable(Color.WHITE, Color.WHITE, dp(17));
        idleOpenBtn.setBackground(idleBtnNormalBg);
        idleOpenBtn.setOnFocusChangeListener((v, has) -> {
            idleOpenBtn.setBackground(has ? idleBtnFocusBg : idleBtnNormalBg);
            idleOpenBtn.setTextColor(has ? 0xFF111318 : paletteOnAccent);
            animateScale(v, has ? 1.02f : 1f);
            scheduleCardMarqueeSync();
        });
        idleOpenBtn.setOnClickListener(v -> openActiveOrPreferredMusicApp());
        idleContainer.addView(idleOpenBtn, new LinearLayout.LayoutParams(-1, -2));

        contentCol.addView(idleContainer, new LinearLayout.LayoutParams(-1, 0, 1f));

        // 4. Subtle Glass Border Overlay
        borderOverlayView = new View(ctx);
        cardBorderDrawable = new GradientDrawable();
        cardBorderDrawable.setCornerRadius(dp(cardCornerDp));
        cardBorderDrawable.setColor(Color.TRANSPARENT);
        cardBorderDrawable.setStroke(dp(1), 0x33FFFFFF);
        borderOverlayView.setBackground(cardBorderDrawable);
        borderOverlayView.setClickable(false);
        borderOverlayView.setFocusable(false);
        addView(borderOverlayView, new LayoutParams(-1, -1));

        applyMaterialYouTheme();
        showIdleState();
        recomputeTopChipBudgets();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w > 0 && w != oldw) {
            post(this::recomputeTopChipBudgets);
        }
    }

    /**
     * Dynamically distributes horizontal width between the App Name chip and Audio Output chip
     * (accounting for the optional multi-session switcher) so neither chip ever overflows,
     * squeezes the other off-screen, or hard-clips text past its pill border.
     */
    private void recomputeTopChipBudgets() {
        if (appChipLabel == null || outputChipLabel == null || appChip == null || outputChip == null) {
            return;
        }
        int cardW = getWidth() > 0 ? getWidth() : getRecommendedWidthPx();
        int padH = contentCol != null ? (contentCol.getPaddingLeft() + contentCol.getPaddingRight()) : dp(28);
        int availableRowW = Math.max(dp(140), cardW - padH);

        int switchTotal = 0;
        if (sessionSwitchChip != null && sessionSwitchChip.getVisibility() == View.VISIBLE) {
            CharSequence swTxt = sessionSwitchChip.getText();
            int swTextW = swTxt != null ? (int) Math.ceil(sessionSwitchChip.getPaint().measureText(swTxt.toString())) : dp(28);
            switchTotal = swTextW + sessionSwitchChip.getPaddingLeft() + sessionSwitchChip.getPaddingRight() + dp(7);
        }

        int minGap = dp(6);
        int budget = Math.max(dp(100), availableRowW - switchTotal - minGap);

        int appChrome = appChip.getPaddingLeft() + appChip.getPaddingRight() + dp(15) + dp(5);
        int outChrome = outputChip.getPaddingLeft() + outputChip.getPaddingRight() + dp(13) + dp(5);

        CharSequence appTxt = appChipLabel.getText();
        CharSequence outTxt = outputChipLabel.getText();
        // Add +4dp glyph-bearing cushion so BoringLayout never false-ellipsizes short names
        int wantAppText = (appTxt != null ? (int) Math.ceil(appChipLabel.getPaint().measureText(appTxt.toString())) : 0) + dp(4);
        int wantOutText = (outTxt != null ? (int) Math.ceil(outputChipLabel.getPaint().measureText(outTxt.toString())) : 0) + dp(4);

        int wantAppTotal = appChrome + wantAppText;
        int wantOutTotal = outChrome + wantOutText;

        int allocAppTotal;
        int allocOutTotal;
        if (wantAppTotal + wantOutTotal <= budget) {
            // Both chips fit comfortably in full — zero truncation!
            allocAppTotal = wantAppTotal;
            allocOutTotal = wantOutTotal;
        } else {
            int half = budget / 2;
            if (wantAppTotal <= half) {
                allocAppTotal = wantAppTotal;
                allocOutTotal = budget - allocAppTotal;
            } else if (wantOutTotal <= half) {
                allocOutTotal = wantOutTotal;
                allocAppTotal = budget - allocOutTotal;
            } else {
                // Both names are long — balanced split (46% app / 54% output) with clean ellipsis/marquee
                allocAppTotal = (int) (budget * 0.46f);
                allocOutTotal = budget - allocAppTotal;
            }
        }

        int maxAppText = Math.max(dp(28), allocAppTotal - appChrome);
        int maxOutText = Math.max(dp(28), allocOutTotal - outChrome);
        if (appChipLabel.getMaxWidth() != maxAppText) appChipLabel.setMaxWidth(maxAppText);
        if (outputChipLabel.getMaxWidth() != maxOutText) outputChipLabel.setMaxWidth(maxOutText);
    }

    private FrameLayout createTransportIconButton(int iconRes, GradientDrawable normalBg, GradientDrawable focusBg, Runnable onClick) {
        FrameLayout btn = new FrameLayout(ctx);
        btn.setId(View.generateViewId());
        btn.setFocusable(true);
        btn.setFocusableInTouchMode(false);
        btn.setClickable(true);
        btn.setBackground(normalBg);

        ImageView iv = new ImageView(ctx);
        iv.setImageResource(iconRes);
        iv.setColorFilter(Color.WHITE);
        int tIcSz = dp(18);
        btn.addView(iv, new LayoutParams(tIcSz, tIcSz, Gravity.CENTER));

        btn.setOnFocusChangeListener((v, has) -> {
            btn.setBackground(has ? focusBg : normalBg);
            iv.setColorFilter(has ? 0xFF111318 : Color.WHITE);
            animateScale(v, has ? 1.08f : 1f);
            scheduleCardMarqueeSync();
        });
        btn.setOnClickListener(v -> {
            if (onClick != null) onClick.run();
        });
        return btn;
    }

    // =========================================================================
    // PUBLIC LIFECYCLE & FOCUS BRIDGE
    // =========================================================================

    public void startListening() {
        try {
            if (mediaSessionManager == null) {
                mediaSessionManager = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            }
            if (mediaSessionManager != null) {
                ComponentName listenerComp = new ComponentName(ctx, MediaMonitorService.class);
                if (!sessionListenerRegistered) {
                    mediaSessionManager.addOnActiveSessionsChangedListener(sessionsChangedListener, listenerComp);
                    sessionListenerRegistered = true;
                }
                refreshActiveSessions();
                if (callbacks != null) {
                    callbacks.onFocusTargetsChanged();
                }
            }
        } catch (SecurityException se) {
            // NotificationListener not granted yet; show clean idle card without crashing
            showIdleState();
            if (callbacks != null) callbacks.onFocusTargetsChanged();
        } catch (Exception ignored) {
            showIdleState();
            if (callbacks != null) callbacks.onFocusTargetsChanged();
        }
    }

    public void stopListening() {
        handler.removeCallbacksAndMessages(null);
        detachActiveController();
        if (mediaSessionManager != null && sessionListenerRegistered) {
            try {
                mediaSessionManager.removeOnActiveSessionsChangedListener(sessionsChangedListener);
            } catch (Exception ignored) {}
            sessionListenerRegistered = false;
        }
    }

    public boolean hasActiveMedia() {
        return activeController != null && activeContainer != null && activeContainer.getVisibility() == View.VISIBLE;
    }

    public void updateAudioOutputLabel(String outputName) {
        if (outputName == null || outputName.trim().isEmpty()) {
            outputName = "TV Speakers";
        }
        String shortLabel = "TV Speakers (HDMI)".equals(outputName) ? "TV Speakers" : outputName;
        currentAudioOutput = shortLabel;
        setTextIfChanged(outputChipLabel, shortLabel);
        if (outputChipIcon != null) {
            boolean isBt = !"TV Speakers".equals(shortLabel);
            outputChipIcon.setImageResource(isBt ? R.drawable.ic_bluetooth : R.drawable.ic_volume);
        }
        recomputeTopChipBudgets();
    }

    public void wireRightFocusTargets(int topRightId, int midRightId, int bottomRightId) {
        this.rightTopTargetId = topRightId;
        this.rightMidTargetId = midRightId;
        this.rightBottomTargetId = bottomRightId;
        applyInternalFocusGraph();
    }

    public void wireUpFocusTargets(int upLeftId, int upRightId) {
        this.upLeftTargetId = upLeftId;
        this.upRightTargetId = upRightId != View.NO_ID ? upRightId : upLeftId;
        applyInternalFocusGraph();
    }

    public void wireDownFocusTarget(int downTargetId) {
        this.downTargetId = downTargetId;
        applyInternalFocusGraph();
    }

    public void setEmbeddedInsideQuickSettings(boolean embedded) {
        if (this.embeddedInsideQuickSettings != embedded) {
            this.embeddedInsideQuickSettings = embedded;
            this.cardCornerDp = embedded ? 16f : 22f;
            setElevation(embedded ? 0f : dp(12));
            if (cardBorderDrawable != null) {
                cardBorderDrawable.setCornerRadius(dp(cardCornerDp));
            }
            applyMaterialYouTheme();
            invalidateOutline();
        }
    }

    public void setCompactMode(boolean compact) {
        if (this.compactMode == compact && midRow != null) return;
        this.compactMode = compact;
        applyCompactModeLayout();
    }

    public void setAlbumArtBackground(boolean enabled) {
        if (this.albumArtBackground == enabled && sideArtWrap != null) return;
        this.albumArtBackground = enabled;
        if (sideArtWrap != null) {
            sideArtWrap.setVisibility(enabled ? View.GONE : View.VISIBLE);
        }
        if (backdropArtView != null) {
            backdropArtView.setVisibility(enabled ? View.VISIBLE : View.GONE);
        }
        applyMaterialYouTheme();
        requestLayout();
    }

    public void setShowProgressBar(boolean show) {
        if (this.showProgressBar == show && transportRow != null) return;
        this.showProgressBar = show;
        applyCompactModeLayout();
    }

    public void setHideTopChips(boolean hide) {
        if (this.hideTopChips == hide && topRow != null) return;
        this.hideTopChips = hide;
        applyCompactModeLayout();
    }

    private boolean areChipsHidden() {
        return compactMode && hideTopChips;
    }

    private void applyCompactModeLayout() {
        if (contentCol == null || midRow == null || transportRow == null || idleHeader == null || idleContainer == null) {
            return;
        }
        boolean inlineButtons = compactMode || !showProgressBar;
        if (topRow != null) {
            topRow.setVisibility(areChipsHidden() ? View.GONE : View.VISIBLE);
        }

        if (sideArtWrap != null) {
            sideArtWrap.setVisibility(albumArtBackground ? View.GONE : View.VISIBLE);
            int artSz = compactMode ? dp(38) : dp(48);
            if (sideArtWrap.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams alp = (LinearLayout.LayoutParams) sideArtWrap.getLayoutParams();
                alp.width = artSz;
                alp.height = artSz;
                alp.rightMargin = compactMode ? dp(8) : dp(10);
                sideArtWrap.setLayoutParams(alp);
            }
            sideArtWrap.invalidateOutline();
        }

        if (compactMode) {
            contentCol.setPadding(dp(11), dp(7), dp(11), dp(7));
            if (topRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams tlp = (LinearLayout.LayoutParams) topRow.getLayoutParams();
                tlp.bottomMargin = dp(3);
                topRow.setLayoutParams(tlp);
            }
        } else {
            contentCol.setPadding(dp(14), dp(10), dp(14), dp(10));
            if (topRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams tlp = (LinearLayout.LayoutParams) topRow.getLayoutParams();
                tlp.bottomMargin = sdpH(5);
                topRow.setLayoutParams(tlp);
            }
        }

        detatchFromParent(prevBtn);
        detatchFromParent(playPauseFab);
        detatchFromParent(nextBtn);
        detatchFromParent(progressCol);

        if (inlineButtons) {
            int smBtn = compactMode ? dp(28) : dp(32);
            int smFab = compactMode ? dp(34) : dp(40);
            if (metaCol.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams mlp = (LinearLayout.LayoutParams) metaCol.getLayoutParams();
                mlp.rightMargin = compactMode ? dp(8) : dp(10);
                metaCol.setLayoutParams(mlp);
            }
            LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(smBtn, smBtn);
            pLp.rightMargin = dp(5);
            midRow.addView(prevBtn, pLp);

            LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(smFab, smFab);
            fLp.rightMargin = dp(5);
            midRow.addView(playPauseFab, fLp);
            playFabBg.setCornerRadius(smFab / 2f);

            midRow.addView(nextBtn, new LinearLayout.LayoutParams(smBtn, smBtn));

            transportRow.setVisibility(showProgressBar ? View.VISIBLE : View.GONE);
            if (showProgressBar) {
                LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, -2, 1f);
                pclp.setMargins(0, 0, 0, 0);
                transportRow.addView(progressCol, pclp);
            }
        } else {
            int fabSz = dp(44);
            int tBtnSz = dp(32);
            if (metaCol.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams mlp = (LinearLayout.LayoutParams) metaCol.getLayoutParams();
                mlp.rightMargin = dp(12);
                metaCol.setLayoutParams(mlp);
            }
            midRow.addView(playPauseFab, new LinearLayout.LayoutParams(fabSz, fabSz));
            playFabBg.setCornerRadius(fabSz / 2f);

            transportRow.setVisibility(View.VISIBLE);
            transportRow.addView(prevBtn, new LinearLayout.LayoutParams(tBtnSz, tBtnSz));
            LinearLayout.LayoutParams pclp = new LinearLayout.LayoutParams(0, -2, 1f);
            pclp.setMargins(dp(8), 0, dp(8), 0);
            transportRow.addView(progressCol, pclp);
            transportRow.addView(nextBtn, new LinearLayout.LayoutParams(tBtnSz, tBtnSz));
        }

        if (progressCol != null && elapsedText != null && durationText != null && squigglyProgress != null) {
            detatchFromParent(elapsedText);
            detatchFromParent(squigglyProgress);
            detatchFromParent(durationText);
            detatchFromParent(timeRow);
            progressCol.removeAllViews();
            if (timeRow != null) timeRow.removeAllViews();

            if (compactMode) {
                progressCol.setOrientation(LinearLayout.HORIZONTAL);
                progressCol.setGravity(Gravity.CENTER_VERTICAL);
                elapsedText.setGravity(Gravity.START);
                progressCol.addView(elapsedText, llp(dp(34), -2, 0, 0, dp(6), 0));
                progressCol.addView(squigglyProgress, new LinearLayout.LayoutParams(0, dp(12), 1f));
                durationText.setGravity(Gravity.END);
                progressCol.addView(durationText, llp(dp(34), -2, dp(6), 0, 0, 0));
            } else {
                progressCol.setOrientation(LinearLayout.VERTICAL);
                progressCol.setGravity(Gravity.CENTER_VERTICAL);
                elapsedText.setGravity(Gravity.START);
                progressCol.addView(squigglyProgress, new LinearLayout.LayoutParams(-1, dp(16)));
                if (timeRow != null) {
                    timeRow.addView(elapsedText, new LinearLayout.LayoutParams(0, -2, 1f));
                    durationText.setGravity(Gravity.END);
                    timeRow.addView(durationText, new LinearLayout.LayoutParams(dp(36), -2));
                    progressCol.addView(timeRow, llp(-1, -2, dp(3), dp(1), dp(3), 0));
                }
            }
        }

        float timeSp = compactMode ? 8.5f : 9.5f;
        if (elapsedText != null) elapsedText.setTextSize(TypedValue.COMPLEX_UNIT_SP, timeSp);
        if (durationText != null) durationText.setTextSize(TypedValue.COMPLEX_UNIT_SP, timeSp);
        if (transportRow.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams trlp = (LinearLayout.LayoutParams) transportRow.getLayoutParams();
            trlp.topMargin = compactMode ? dp(2) : dp(4);
            transportRow.setLayoutParams(trlp);
        }

        if (compactMode) {
            // Idle single-row bar
            if (idleSubView != null) idleSubView.setVisibility(View.GONE);
            detatchFromParent(idleOpenBtn);
            idleOpenBtn.setPadding(dp(11), dp(6), dp(11), dp(6));
            idleHeader.addView(idleOpenBtn, new LinearLayout.LayoutParams(-2, -2));
            if (idleHeader.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams ihlp = (LinearLayout.LayoutParams) idleHeader.getLayoutParams();
                ihlp.bottomMargin = 0;
                idleHeader.setLayoutParams(ihlp);
            }
        } else {
            // Standard idle card
            if (idleSubView != null) idleSubView.setVisibility(View.VISIBLE);
            detatchFromParent(idleOpenBtn);
            idleOpenBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
            idleContainer.addView(idleOpenBtn, new LinearLayout.LayoutParams(-1, -2));
            if (idleHeader.getLayoutParams() instanceof LinearLayout.LayoutParams) {
                LinearLayout.LayoutParams ihlp = (LinearLayout.LayoutParams) idleHeader.getLayoutParams();
                ihlp.bottomMargin = dp(7);
                idleHeader.setLayoutParams(ihlp);
            }
        }
        applyInternalFocusGraph();
        requestLayout();
    }

    private void detatchFromParent(View v) {
        if (v != null && v.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) v.getParent()).removeView(v);
        }
    }

    public int getRecommendedWidthPx() {
        return sdpW(340);
    }

    public int getRecommendedHeightPx() {
        boolean isActive = activeController != null && activeContainer.getVisibility() == View.VISIBLE;
        float fs = getSystemFontScale();
        if (areChipsHidden()) {
            if (isActive) {
                float base = showProgressBar
                        ? (embeddedInsideQuickSettings ? 68f : 74f)
                        : (embeddedInsideQuickSettings ? 54f : 60f);
                return dp(base * (1f + (fs - 1f) * 0.25f));
            }
            return dp((embeddedInsideQuickSettings ? 48f : 54f) * (1f + (fs - 1f) * 0.35f));
        }
        if (compactMode) {
            if (isActive) {
                float base = showProgressBar
                        ? (embeddedInsideQuickSettings ? 92f : 98f)
                        : (embeddedInsideQuickSettings ? 76f : 82f);
                return dp(base * (1f + (fs - 1f) * 0.25f));
            }
            return dp((embeddedInsideQuickSettings ? 68f : 74f) * (1f + (fs - 1f) * 0.35f));
        }
        if (isActive) {
            float base = showProgressBar
                    ? (embeddedInsideQuickSettings ? 144f : 152f)
                    : (embeddedInsideQuickSettings ? 102f : 108f);
            return dp(base * (1f + (fs - 1f) * 0.28f));
        }
        // Subtle extra vertical cushion on idle card when fontScale > 1.0 so "Open {app}" never clips
        return dp((embeddedInsideQuickSettings ? 124f : 134f) * (1f + (fs - 1f) * 0.52f));
    }

    /**
     * Auto-marquees every potentially truncated text field in the Media Player card whenever
     * D-Pad focus is anywhere inside the card, and restores clean ellipsis when focus leaves.
     */
    private void scheduleCardMarqueeSync() {
        post(this::syncCardMarqueeState);
    }

    private void syncCardMarqueeState() {
        boolean cardFocused = findFocus() != null;
        setMarqueeActive(appChipLabel, cardFocused);
        setMarqueeActive(outputChipLabel, cardFocused);
        setMarqueeActive(trackTitleView, cardFocused);
        setMarqueeActive(trackArtistView, cardFocused);
        setMarqueeActive(idleTitleView, cardFocused);
        setMarqueeActive(idleSubView, cardFocused);
        setMarqueeActive(idleOpenBtn, cardFocused);
    }

    private void setMarqueeActive(TextView tv, boolean active) {
        if (tv == null) return;
        Boolean prev = marqueeStates.get(tv);
        if (prev != null && prev == active && tv.isSelected() == active) {
            return;
        }
        marqueeStates.put(tv, active);
        tv.setSingleLine(true);
        tv.setMarqueeRepeatLimit(-1);
        tv.setHorizontalFadingEdgeEnabled(active);
        tv.setFadingEdgeLength(dp(8));
        tv.setHorizontallyScrolling(active);
        tv.setEllipsize(active ? TextUtils.TruncateAt.MARQUEE : TextUtils.TruncateAt.END);
        tv.setSelected(active);
    }

    private static void setTextIfChanged(TextView tv, CharSequence text) {
        if (tv == null) return;
        CharSequence next = text != null ? text : "";
        if (!TextUtils.equals(tv.getText(), next)) {
            tv.setText(next);
        }
    }

    private float getSystemFontScale() {
        float fs = ctx.getResources().getConfiguration().fontScale;
        return Math.max(0.85f, Math.min(1.35f, fs));
    }

    private int sdpW(float baseDp) {
        float fs = getSystemFontScale();
        return dp(baseDp * (1f + (fs - 1f) * 0.18f));
    }

    private int sdpH(float baseDp) {
        float fs = getSystemFontScale();
        return dp(baseDp * (1f + (fs - 1f) * 0.28f));
    }

    public View getTopLeftFocusTarget() {
        if (areChipsHidden()) {
            return hasActiveMedia() ? prevBtn : idleOpenBtn;
        }
        return appChip;
    }

    public View getTopRightFocusTarget() {
        if (areChipsHidden()) {
            return hasActiveMedia() ? nextBtn : idleOpenBtn;
        }
        return outputChip != null ? outputChip : appChip;
    }

    /** Primary landing view when user presses DPAD_LEFT from Quick Settings tiles. */
    public View getDefaultFocusTarget() {
        if (activeController != null && activeContainer.getVisibility() == View.VISIBLE) {
            return playPauseFab;
        }
        return idleOpenBtn;
    }

    /** Bottom-row landing view when user presses DPAD_UP from the Notifications card below. */
    public View getBottomFocusTarget() {
        if (activeController != null && activeContainer.getVisibility() == View.VISIBLE) {
            return nextBtn;
        }
        return idleOpenBtn;
    }

    private void applyInternalFocusGraph() {
        boolean isActive = activeController != null && activeContainer.getVisibility() == View.VISIBLE;
        boolean hasSwitcher = sessionSwitchChip.getVisibility() == View.VISIBLE;
        boolean chipsHidden = areChipsHidden();

        // Top row chips
        int resolvedUpLeft = upLeftTargetId != View.NO_ID ? upLeftTargetId : appChip.getId();
        int resolvedUpRight = upRightTargetId != View.NO_ID ? upRightTargetId : outputChip.getId();
        appChip.setNextFocusLeftId(appChip.getId());
        appChip.setNextFocusUpId(resolvedUpLeft);
        appChip.setNextFocusRightId(hasSwitcher ? sessionSwitchChip.getId() : outputChip.getId());
        appChip.setNextFocusDownId(isActive ? playPauseFab.getId() : idleOpenBtn.getId());

        if (hasSwitcher) {
            sessionSwitchChip.setNextFocusLeftId(appChip.getId());
            sessionSwitchChip.setNextFocusRightId(outputChip.getId());
            sessionSwitchChip.setNextFocusUpId(resolvedUpLeft);
            sessionSwitchChip.setNextFocusDownId(isActive ? playPauseFab.getId() : idleOpenBtn.getId());
        }

        outputChip.setNextFocusLeftId(hasSwitcher ? sessionSwitchChip.getId() : appChip.getId());
        outputChip.setNextFocusUpId(resolvedUpRight);
        outputChip.setNextFocusRightId(rightTopTargetId != View.NO_ID ? rightTopTargetId : outputChip.getId());
        outputChip.setNextFocusDownId(isActive ? playPauseFab.getId() : idleOpenBtn.getId());

        if (isActive) {
            if (compactMode || !showProgressBar) {
                int upPrev = chipsHidden
                        ? (upLeftTargetId != View.NO_ID ? upLeftTargetId : prevBtn.getId())
                        : appChip.getId();
                int upRightOrChip = chipsHidden
                        ? (upRightTargetId != View.NO_ID ? upRightTargetId : playPauseFab.getId())
                        : outputChip.getId();
                int upNext = chipsHidden
                        ? (upRightTargetId != View.NO_ID ? upRightTargetId : nextBtn.getId())
                        : outputChip.getId();

                // Inline controls: [ Prev ] [ Play/Pause ] [ Next ]
                prevBtn.setNextFocusLeftId(prevBtn.getId());
                prevBtn.setNextFocusUpId(upPrev);
                prevBtn.setNextFocusRightId(playPauseFab.getId());
                prevBtn.setNextFocusDownId(downTargetId != View.NO_ID ? downTargetId : prevBtn.getId());

                playPauseFab.setNextFocusLeftId(prevBtn.getId());
                playPauseFab.setNextFocusUpId(upRightOrChip);
                playPauseFab.setNextFocusRightId(nextBtn.getId());
                playPauseFab.setNextFocusDownId(downTargetId != View.NO_ID ? downTargetId : playPauseFab.getId());

                nextBtn.setNextFocusLeftId(playPauseFab.getId());
                nextBtn.setNextFocusUpId(upNext);
                nextBtn.setNextFocusRightId(rightMidTargetId != View.NO_ID ? rightMidTargetId
                        : (rightTopTargetId != View.NO_ID ? rightTopTargetId : nextBtn.getId()));
                nextBtn.setNextFocusDownId(downTargetId != View.NO_ID ? downTargetId : nextBtn.getId());
            } else {
                // Standard media controls
                playPauseFab.setNextFocusUpId(outputChip.getId());
                playPauseFab.setNextFocusLeftId(prevBtn.getId());
                playPauseFab.setNextFocusRightId(rightTopTargetId != View.NO_ID ? rightTopTargetId : playPauseFab.getId());
                playPauseFab.setNextFocusDownId(nextBtn.getId());

                prevBtn.setNextFocusLeftId(prevBtn.getId());
                prevBtn.setNextFocusUpId(appChip.getId());
                prevBtn.setNextFocusRightId(nextBtn.getId());
                prevBtn.setNextFocusDownId(downTargetId != View.NO_ID ? downTargetId : prevBtn.getId());

                nextBtn.setNextFocusLeftId(prevBtn.getId());
                nextBtn.setNextFocusUpId(playPauseFab.getId());
                nextBtn.setNextFocusRightId(rightMidTargetId != View.NO_ID ? rightMidTargetId
                        : (rightBottomTargetId != View.NO_ID ? rightBottomTargetId : nextBtn.getId()));
                nextBtn.setNextFocusDownId(downTargetId != View.NO_ID ? downTargetId : nextBtn.getId());
            }
        } else {
            // Idle open music button
            idleOpenBtn.setNextFocusLeftId(idleOpenBtn.getId());
            idleOpenBtn.setNextFocusUpId(chipsHidden
                    ? (upRightTargetId != View.NO_ID ? upRightTargetId : idleOpenBtn.getId())
                    : outputChip.getId());
            idleOpenBtn.setNextFocusRightId(rightMidTargetId != View.NO_ID ? rightMidTargetId
                    : (rightTopTargetId != View.NO_ID ? rightTopTargetId : idleOpenBtn.getId()));
            idleOpenBtn.setNextFocusDownId(downTargetId != View.NO_ID ? downTargetId : idleOpenBtn.getId());
        }
    }

    // =========================================================================
    // MEDIA SESSION DISCOVERY & LIVE STATE BINDING
    // =========================================================================

    public void refreshActiveSessions() {
        if (mediaSessionManager == null) return;
        try {
            ComponentName listenerComp = new ComponentName(ctx, MediaMonitorService.class);
            List<MediaController> list = mediaSessionManager.getActiveSessions(listenerComp);
            handleSessionsUpdated(list);
        } catch (SecurityException se) {
            showIdleState();
        } catch (Exception ignored) {
            showIdleState();
        }
    }

    private void handleSessionsUpdated(List<MediaController> rawList) {
        String prevPkg = activeController != null ? activeController.getPackageName() : null;
        availableSessions.clear();

        if (rawList != null) {
            for (MediaController mc : rawList) {
                if (mc == null) continue;
                if (isUsableSession(mc)) {
                    availableSessions.add(mc);
                }
            }
        }

        if (availableSessions.isEmpty()) {
            detachActiveController();
            showIdleState();
            return;
        }

        // Prioritize PLAYING / BUFFERING session, else keep previous package if still valid, else index 0
        int bestIdx = -1;
        for (int i = 0; i < availableSessions.size(); i++) {
            PlaybackState ps = availableSessions.get(i).getPlaybackState();
            if (ps != null && (ps.getState() == PlaybackState.STATE_PLAYING
                    || ps.getState() == PlaybackState.STATE_BUFFERING)) {
                bestIdx = i;
                break;
            }
        }
        if (bestIdx < 0 && prevPkg != null) {
            for (int i = 0; i < availableSessions.size(); i++) {
                if (prevPkg.equals(availableSessions.get(i).getPackageName())) {
                    bestIdx = i;
                    break;
                }
            }
        }
        if (bestIdx < 0) bestIdx = 0;

        selectedSessionIndex = Math.min(bestIdx, availableSessions.size() - 1);
        attachActiveController(availableSessions.get(selectedSessionIndex));
    }

    private boolean isUsableSession(MediaController mc) {
        PlaybackState ps = mc.getPlaybackState();
        MediaMetadata meta = mc.getMetadata();
        boolean hasTitle = extractTitle(meta) != null;
        if (ps != null) {
            int st = ps.getState();
            if (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING) {
                return true;
            }
            if (st == PlaybackState.STATE_PAUSED && hasTitle) {
                return true;
            }
            if (st == PlaybackState.STATE_ERROR && !hasTitle) {
                return false;
            }
        }
        return hasTitle;
    }

    private void attachActiveController(MediaController mc) {
        if (activeController == mc) {
            bindActiveControllerUi();
            return;
        }
        detachActiveController();
        activeController = mc;
        if (activeController != null) {
            try {
                activeController.registerCallback(activeControllerCallback, handler);
            } catch (Exception ignored) {}
            bindActiveControllerUi();
        } else {
            showIdleState();
        }
    }

    private void detachActiveController() {
        handler.removeCallbacks(progressTicker);
        if (activeController != null) {
            try {
                activeController.unregisterCallback(activeControllerCallback);
            } catch (Exception ignored) {}
            activeController = null;
        }
    }

    private void cycleNextSession() {
        if (availableSessions.size() <= 1) return;
        selectedSessionIndex = (selectedSessionIndex + 1) % availableSessions.size();
        attachActiveController(availableSessions.get(selectedSessionIndex));
    }

    private void bindActiveControllerUi() {
        if (activeController == null) {
            showIdleState();
            return;
        }

        boolean wasIdle = activeContainer.getVisibility() != View.VISIBLE;
        activeContainer.setVisibility(View.VISIBLE);
        idleContainer.setVisibility(View.GONE);

        // Session switcher badge when >1 player is active
        if (availableSessions.size() > 1) {
            sessionSwitchChip.setVisibility(View.VISIBLE);
            sessionSwitchChip.setText((selectedSessionIndex + 1) + "/" + availableSessions.size() + " ⇄");
        } else {
            sessionSwitchChip.setVisibility(View.GONE);
        }

        // Source app icon & name
        String pkg = activeController.getPackageName();
        bindSourceAppChip(pkg);
        recomputeTopChipBudgets();

        // Metadata
        MediaMetadata meta = activeController.getMetadata();
        String title = extractTitle(meta);
        String artist = extractArtist(meta);
        currentDurationMs = meta != null ? Math.max(0L, meta.getLong(MediaMetadata.METADATA_KEY_DURATION)) : 0L;

        setTextIfChanged(trackTitleView, title != null ? title : getAppLabel(pkg));
        if (artist != null && !artist.isEmpty()) {
            setTextIfChanged(trackArtistView, artist);
            trackArtistView.setVisibility(View.VISIBLE);
        } else {
            setTextIfChanged(trackArtistView, getAppLabel(pkg));
            trackArtistView.setVisibility(View.VISIBLE);
        }

        // Playback state
        PlaybackState ps = activeController.getPlaybackState();
        int st = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
        currentIsPlaying = (st == PlaybackState.STATE_PLAYING || st == PlaybackState.STATE_BUFFERING);

        if (lastPlayIconState == null || lastPlayIconState != currentIsPlaying) {
            lastPlayIconState = currentIsPlaying;
            playPauseIcon.setImageResource(currentIsPlaying ? R.drawable.ic_pause : R.drawable.ic_play);
        }
        updatePlayFabAppearance(playPauseFab.hasFocus());
        squigglyProgress.setPlaying(currentIsPlaying);

        // Update artwork & Material You dynamic colors
        loadArtworkAndTheme(meta, pkg);

        // Live progress update
        updateLiveProgress();
        handler.removeCallbacks(progressTicker);
        if (currentIsPlaying) {
            handler.postDelayed(progressTicker, 500L);
        }

        applyInternalFocusGraph();
        if (wasIdle && callbacks != null) {
            callbacks.onFocusTargetsChanged();
        }
    }

    private void showIdleState() {
        boolean wasActive = activeContainer.getVisibility() == View.VISIBLE;
        handler.removeCallbacks(progressTicker);
        currentIsPlaying = false;
        currentDurationMs = 0L;
        lastArtKey = null;
        currentArtBitmap = null;
        lastBoundAppPkg = null;
        lastPlayIconState = null;

        activeContainer.setVisibility(View.GONE);
        idleContainer.setVisibility(View.VISIBLE);
        sessionSwitchChip.setVisibility(View.GONE);

        backdropArtView.setImageDrawable(null);
        if (sideArtView != null) sideArtView.setImageDrawable(null);
        if (sideArtFallbackIcon != null) sideArtFallbackIcon.setVisibility(View.VISIBLE);
        appChipIcon.clearColorFilter();
        appChipIcon.setImageResource(R.drawable.ic_music_note);
        appChipIcon.setColorFilter(appChip.hasFocus() ? 0xFF111318 : paletteAccent);
        setTextIfChanged(appChipLabel, "Media");
        recomputeTopChipBudgets();

        // Reset to signature Google Material You dark-slate / periwinkle palette
        paletteAccent = 0xFFA8C7FA;
        paletteOnAccent = 0xFF062E6F;
        paletteScrimDark = 0xFF1A202D;
        paletteScrimLight = 0xFF283349;
        applyMaterialYouTheme();

        String prefMusicLabel = getPreferredMusicAppLabel();
        setTextIfChanged(idleOpenBtn, prefMusicLabel != null ? ("Open " + prefMusicLabel) : "Open Music App");
        setTextIfChanged(idleSubView, "Play music to control it here");

        applyInternalFocusGraph();
        if (wasActive && callbacks != null) {
            callbacks.onFocusTargetsChanged();
        }
    }

    private void updateLiveProgress() {
        if (activeController == null) return;
        PlaybackState ps = activeController.getPlaybackState();
        long posMs = 0L;
        if (ps != null) {
            posMs = ps.getPosition();
            if (currentIsPlaying && ps.getLastPositionUpdateTime() > 0) {
                long delta = SystemClock.elapsedRealtime() - ps.getLastPositionUpdateTime();
                float speed = ps.getPlaybackSpeed() > 0f ? ps.getPlaybackSpeed() : 1f;
                posMs += (long) (delta * speed);
            }
        }
        if (posMs < 0L) posMs = 0L;
        if (currentDurationMs > 0L && posMs > currentDurationMs) {
            posMs = currentDurationMs;
        }

        boolean longDuration = currentDurationMs >= 3600_000L;
        int wantElW = (longDuration || posMs >= 3600_000L) ? dp(46) : dp(34);
        if (elapsedText.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams elp = (LinearLayout.LayoutParams) elapsedText.getLayoutParams();
            if (elp.weight == 0f && elp.width != wantElW) {
                elp.width = wantElW;
                elapsedText.setLayoutParams(elp);
            }
        }
        int wantDurW = longDuration ? dp(46) : (compactMode ? dp(34) : dp(36));
        if (durationText.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams dlp = (LinearLayout.LayoutParams) durationText.getLayoutParams();
            if (dlp.weight == 0f && dlp.width != wantDurW) {
                dlp.width = wantDurW;
                durationText.setLayoutParams(dlp);
            }
        }

        setTextIfChanged(elapsedText, formatTime(posMs));
        if (currentDurationMs > 0L) {
            setTextIfChanged(durationText, formatTime(currentDurationMs));
            durationText.setVisibility(View.VISIBLE);
            squigglyProgress.setProgress((float) posMs / (float) currentDurationMs);
        } else {
            setTextIfChanged(durationText, currentIsPlaying ? "LIVE" : "--:--");
            durationText.setVisibility(View.VISIBLE);
            squigglyProgress.setProgress(currentIsPlaying ? 0.55f : 0f);
        }
    }

    // =========================================================================
    // TRANSPORT CONTROLS & APP LAUNCH
    // =========================================================================

    private static final int CTRL_PLAY_PAUSE = 0;
    private static final int CTRL_PREV = 1;
    private static final int CTRL_NEXT = 2;

    private void togglePlayPause() {
        dispatchMediaControl(CTRL_PLAY_PAUSE);
    }

    private void skipPrevious() {
        dispatchMediaControl(CTRL_PREV);
    }

    private void skipNext() {
        dispatchMediaControl(CTRL_NEXT);
    }

    /**
     * Robust 3-tier transport dispatcher so Play/Pause, Previous, and Next work across every
     * Android TV player (Media3/BitChord TV, Spotify, YouTube Music, Plex):
     * 1) MediaController.TransportControls
     * 2) MediaController.dispatchMediaButtonEvent(KeyEvent)
     * 3) AudioManager.dispatchMediaKeyEvent(KeyEvent)
     */
    private void dispatchMediaControl(final int controlType) {
        if (activeController == null) {
            refreshActiveSessions();
        }
        final MediaController mc = activeController;
        if (mc == null) {
            if (controlType == CTRL_PLAY_PAUSE) {
                openActiveOrPreferredMusicApp();
            }
            return;
        }

        final String pkg = mc.getPackageName();
        PlaybackState beforePs = mc.getPlaybackState();
        final int beforeState = beforePs != null ? beforePs.getState() : PlaybackState.STATE_NONE;
        final long beforePos = beforePs != null ? beforePs.getPosition() : -1L;
        MediaMetadata beforeMeta = mc.getMetadata();
        final String beforeTitle = extractTitle(beforeMeta);
        final boolean wasPlaying = (beforeState == PlaybackState.STATE_PLAYING || beforeState == PlaybackState.STATE_BUFFERING);

        Log.i("TVMedia", "dispatchMediaControl type=" + controlType + " pkg=" + pkg + " state=" + beforeState);

        // Tier 1: Direct TransportControls
        try {
            MediaController.TransportControls tc = mc.getTransportControls();
            if (controlType == CTRL_PLAY_PAUSE) {
                if (wasPlaying) tc.pause();
                else tc.play();
            } else if (controlType == CTRL_PREV) {
                tc.skipToPrevious();
            } else {
                tc.skipToNext();
            }
        } catch (Exception e) {
            Log.w("TVMedia", "Tier1 TransportControls threw", e);
        }

        final int mediaKeyCode = controlType == CTRL_PLAY_PAUSE
                ? KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                : (controlType == CTRL_PREV ? KeyEvent.KEYCODE_MEDIA_PREVIOUS : KeyEvent.KEYCODE_MEDIA_NEXT);

        // Tier 2 verification (180ms): if controller state/track did not change, send session media KeyEvents
        handler.postDelayed(() -> {
            if (didMediaControlTakeEffect(mc, controlType, beforeState, beforePos, beforeTitle)) {
                handler.post(this::bindActiveControllerUi);
                return;
            }
            Log.i("TVMedia", "Tier2 dispatchMediaButtonEvent key=" + mediaKeyCode + " pkg=" + pkg);
            boolean sent = false;
            try {
                long now = SystemClock.uptimeMillis();
                boolean downOk = mc.dispatchMediaButtonEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, mediaKeyCode, 0));
                boolean upOk = mc.dispatchMediaButtonEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, mediaKeyCode, 0));
                sent = downOk || upOk;
            } catch (Exception ignored) {}

            // Tier 3 verification (200ms): fallback to system AudioManager hardware media-key dispatch
            final boolean tier2Sent = sent;
            handler.postDelayed(() -> {
                if (!tier2Sent || !didMediaControlTakeEffect(mc, controlType, beforeState, beforePos, beforeTitle)) {
                    Log.i("TVMedia", "Tier3 AudioManager.dispatchMediaKeyEvent key=" + mediaKeyCode);
                    dispatchSystemMediaKey(mediaKeyCode);
                    handler.postDelayed(this::refreshActiveSessions, 220L);
                } else {
                    bindActiveControllerUi();
                }
            }, 200L);
        }, 180L);
    }

    private boolean didMediaControlTakeEffect(MediaController mc, int controlType, int beforeState, long beforePos, String beforeTitle) {
        if (mc == null) return true;
        try {
            PlaybackState ps = mc.getPlaybackState();
            int afterState = ps != null ? ps.getState() : PlaybackState.STATE_NONE;
            if (controlType == CTRL_PLAY_PAUSE) {
                boolean beforePlaying = (beforeState == PlaybackState.STATE_PLAYING || beforeState == PlaybackState.STATE_BUFFERING);
                boolean afterPlaying = (afterState == PlaybackState.STATE_PLAYING || afterState == PlaybackState.STATE_BUFFERING);
                return beforePlaying != afterPlaying;
            }
            String afterTitle = extractTitle(mc.getMetadata());
            if (beforeTitle != null && afterTitle != null && !beforeTitle.equals(afterTitle)) {
                return true;
            }
            long afterPos = ps != null ? ps.getPosition() : -1L;
            return controlType == CTRL_PREV && beforePos > 3500L && afterPos >= 0L && afterPos < 2500L;
        } catch (Exception e) {
            return false;
        }
    }

    private void dispatchSystemMediaKey(int keyCode) {
        try {
            AudioManager am = (AudioManager) ctx.getSystemService(Context.AUDIO_SERVICE);
            if (am != null) {
                long now = SystemClock.uptimeMillis();
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0));
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0));
            }
        } catch (Exception ignored) {}
    }

    private void openActiveOrPreferredMusicApp() {
        if (activeController != null) {
            try {
                PendingIntent pi = activeController.getSessionActivity();
                if (pi != null) {
                    pi.send();
                    if (callbacks != null) callbacks.onDismissQuickSettings();
                    return;
                }
            } catch (Exception ignored) {}
            String pkg = activeController.getPackageName();
            if (pkg != null && !pkg.isEmpty()) {
                RemoteActions.executeTarget(ctx, pkg);
                if (callbacks != null) callbacks.onDismissQuickSettings();
                return;
            }
        }
        String targetPkg = findPreferredMusicPackage();
        if (targetPkg != null) {
            RemoteActions.executeTarget(ctx, targetPkg);
            if (callbacks != null) callbacks.onDismissQuickSettings();
        } else {
            Toast.makeText(ctx, "No music app installed", Toast.LENGTH_SHORT).show();
        }
    }

    private String findPreferredMusicPackage() {
        String[] candidates = {
                "com.music.bitchord.tv",
                "com.spotify.tv.android",
                "com.google.android.youtube.tvmusic",
                "com.google.android.youtube.tv"
        };
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : candidates) {
            try {
                pm.getPackageInfo(pkg, 0);
                return pkg;
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String getPreferredMusicAppLabel() {
        String pkg = findPreferredMusicPackage();
        return pkg != null ? getAppLabel(pkg) : null;
    }

    // =========================================================================
    // ALBUM ARTWORK & DYNAMIC MATERIAL YOU TONAL PALETTE EXTRACTION
    // =========================================================================

    private void loadArtworkAndTheme(MediaMetadata meta, String pkg) {
        if (meta == null) {
            clearArtworkWithDefaultTheme();
            return;
        }
        Bitmap inline = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (inline == null) inline = meta.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (inline == null) inline = meta.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);

        String title = extractTitle(meta);
        if (inline != null && !inline.isRecycled()) {
            String key = "bmp:" + pkg + ":" + title + ":" + inline.getWidth() + "x" + inline.getHeight() + ":" + inline.getGenerationId();
            if (!key.equals(lastArtKey)) {
                lastArtKey = key;
                applyArtworkBitmap(inline);
            }
            return;
        }

        String uriStr = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI);
        if (uriStr == null || uriStr.isEmpty()) uriStr = meta.getString(MediaMetadata.METADATA_KEY_ART_URI);
        if (uriStr == null || uriStr.isEmpty()) uriStr = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI);

        if (uriStr != null && !uriStr.isEmpty()) {
            final String artKey = "uri:" + uriStr;
            if (artKey.equals(lastArtKey)) return;
            lastArtKey = artKey;
            final String targetUri = uriStr;
            new Thread(() -> {
                Bitmap fetched = fetchBitmapFromUri(targetUri);
                handler.post(() -> {
                    if (!artKey.equals(lastArtKey)) return;
                    if (fetched != null) {
                        applyArtworkBitmap(fetched);
                    } else {
                        clearArtworkWithDefaultTheme();
                    }
                });
            }).start();
        } else {
            clearArtworkWithDefaultTheme();
        }
    }

    private Bitmap fetchBitmapFromUri(String uriStr) {
        try {
            if (uriStr.startsWith("http://") || uriStr.startsWith("https://")) {
                HttpURLConnection conn = (HttpURLConnection) new URL(uriStr).openConnection();
                conn.setConnectTimeout(3500);
                conn.setReadTimeout(3500);
                conn.setDoInput(true);
                conn.connect();
                try (InputStream is = conn.getInputStream()) {
                    return BitmapFactory.decodeStream(is);
                } finally {
                    conn.disconnect();
                }
            } else {
                Uri uri = Uri.parse(uriStr);
                try (InputStream is = ctx.getContentResolver().openInputStream(uri)) {
                    if (is != null) {
                        return BitmapFactory.decodeStream(is);
                    }
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void clearArtworkWithDefaultTheme() {
        currentArtBitmap = null;
        backdropArtView.setImageDrawable(null);
        if (sideArtView != null) sideArtView.setImageDrawable(null);
        if (sideArtFallbackIcon != null) sideArtFallbackIcon.setVisibility(View.VISIBLE);
        paletteAccent = 0xFFA8C7FA;
        paletteOnAccent = 0xFF062E6F;
        paletteScrimDark = 0xFF1A202D;
        paletteScrimLight = 0xFF283349;
        applyMaterialYouTheme();
    }

    private void applyArtworkBitmap(Bitmap bm) {
        currentArtBitmap = bm;
        backdropArtView.setImageBitmap(bm);
        if (sideArtView != null) sideArtView.setImageBitmap(bm);
        if (sideArtFallbackIcon != null) sideArtFallbackIcon.setVisibility(bm != null ? View.GONE : View.VISIBLE);
        extractMaterialYouPalette(bm);
        applyMaterialYouTheme();
    }

    /**
     * Extracts a Google Material You dark-mode tonal palette (vibrant pastel accent,
     * deep on-accent ink, and rich atmospheric surface scrim) from album artwork.
     */
    private void extractMaterialYouPalette(Bitmap bm) {
        if (bm == null || bm.isRecycled()) return;
        try {
            Bitmap small = Bitmap.createScaledBitmap(bm, 24, 24, true);
            float[] hsv = new float[3];
            double sinSum = 0.0, cosSum = 0.0, satSum = 0.0, weightSum = 0.0;

            for (int y = 0; y < 24; y++) {
                for (int x = 0; x < 24; x++) {
                    int px = small.getPixel(x, y);
                    if (Color.alpha(px) < 180) continue;
                    Color.colorToHSV(px, hsv);
                    float s = hsv[1];
                    float v = hsv[2];
                    if (v < 0.14f || v > 0.96f || s < 0.12f) continue;
                    double w = (s * s) * (0.4 + 0.6 * v);
                    double rad = Math.toRadians(hsv[0]);
                    sinSum += Math.sin(rad) * w;
                    cosSum += Math.cos(rad) * w;
                    satSum += s * w;
                    weightSum += w;
                }
            }
            if (small != bm) small.recycle();

            if (weightSum > 0.05) {
                float avgHue = (float) Math.toDegrees(Math.atan2(sinSum, cosSum));
                if (avgHue < 0f) avgHue += 360f;
                float avgSat = (float) (satSum / weightSum);

                // Material You pastel primary accent (high lightness, tasteful saturation)
                float accentSat = Math.max(0.32f, Math.min(0.56f, avgSat * 0.72f));
                paletteAccent = Color.HSVToColor(new float[]{avgHue, accentSat, 0.96f});

                // Material You deep ink for icon inside accent FAB
                float inkSat = Math.max(0.45f, Math.min(0.76f, avgSat * 0.90f));
                paletteOnAccent = Color.HSVToColor(new float[]{avgHue, inkSat, 0.16f});

                // Atmospheric tinted dark surface for artwork scrim
                float scrimSat = Math.max(0.24f, Math.min(0.52f, avgSat * 0.62f));
                paletteScrimDark = Color.HSVToColor(new float[]{avgHue, scrimSat, 0.11f});
                paletteScrimLight = Color.HSVToColor(new float[]{avgHue, scrimSat * 0.85f, 0.22f});
            } else {
                // Monochrome artwork -> sleek neutral Material You blue-slate
                paletteAccent = 0xFFD3E3FD;
                paletteOnAccent = 0xFF0B1F3A;
                paletteScrimDark = 0xFF181B22;
                paletteScrimLight = 0xFF282D38;
            }
        } catch (Exception ignored) {}
    }

    private void applyMaterialYouTheme() {
        if (backdropArtView != null) {
            backdropArtView.setVisibility(albumArtBackground ? View.VISIBLE : View.GONE);
        }
        GradientDrawable scrim;
        if (albumArtBackground) {
            // Diagonal atmospheric scrim over album art so artwork shines through on top-right while text stays razor sharp
            int darkStop = withAlpha(paletteScrimDark, currentArtBitmap != null ? 0.90f : 0.96f);
            int midStop = withAlpha(paletteScrimDark, currentArtBitmap != null ? 0.72f : 0.94f);
            int lightStop = withAlpha(paletteScrimLight, currentArtBitmap != null ? 0.45f : 0.90f);
            scrim = new GradientDrawable(
                    GradientDrawable.Orientation.BL_TR,
                    new int[]{darkStop, midStop, lightStop}
            );
            if (cardBorderDrawable != null) {
                cardBorderDrawable.setStroke(dp(1), 0x33FFFFFF);
            }
        } else {
            // Solid card matching the exact Quick Panel button surface (0x1AFFFFFF over dark panel / 0xF233373C floating)
            scrim = new GradientDrawable();
            scrim.setColor(embeddedInsideQuickSettings ? 0x1AFFFFFF : 0xF233373C);
            if (cardBorderDrawable != null) {
                cardBorderDrawable.setStroke(dp(1), 0x22FFFFFF);
            }
        }
        scrim.setCornerRadius(dp(cardCornerDp));
        scrimOverlayView.setBackground(scrim);

        // Update dynamic accent across Material You widgets
        squigglyProgress.setAccentColor(paletteAccent);
        outputChipNormalBg.setColor(withAlpha(paletteAccent, 0.20f));
        outputChipNormalBg.setStroke(dp(1), withAlpha(paletteAccent, 0.34f));
        if (!outputChip.hasFocus()) {
            outputChipIcon.setColorFilter(paletteAccent);
        }

        idleBtnNormalBg.setColor(paletteAccent);
        if (!idleOpenBtn.hasFocus()) {
            idleOpenBtn.setTextColor(paletteOnAccent);
        }
        if (idleMusicIcon != null) {
            idleMusicIcon.setColorFilter(paletteAccent);
        }

        updatePlayFabAppearance(playPauseFab.hasFocus());
    }

    /** Expressive Material You morphing FAB: squircle while playing <-> full circle while paused. */
    private void updatePlayFabAppearance(boolean hasFocus) {
        if (playFabBg == null) return;
        playFabBg.setColor(hasFocus ? Color.WHITE : paletteAccent);
        int fabSz = compactMode ? dp(34) : (!showProgressBar ? dp(40) : dp(44));
        playFabBg.setCornerRadius(currentIsPlaying ? (fabSz * 0.30f) : (fabSz * 0.50f));
        playFabBg.setStroke(hasFocus ? dp(2.5f) : 0, hasFocus ? 0xFFFFFFFF : Color.TRANSPARENT);
        if (playPauseFab.getBackground() != playFabBg) {
            playPauseFab.setBackground(playFabBg);
        } else {
            playPauseFab.invalidate();
        }
        playPauseIcon.setColorFilter(hasFocus ? 0xFF111318 : paletteOnAccent);
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private void bindSourceAppChip(String pkg) {
        String label = getAppLabel(pkg);
        setTextIfChanged(appChipLabel, label);
        if (pkg != null && pkg.equals(lastBoundAppPkg)) {
            return;
        }
        lastBoundAppPkg = pkg;
        appChipIcon.clearColorFilter();
        try {
            Drawable icon = ctx.getPackageManager().getApplicationIcon(pkg);
            appChipIcon.setImageDrawable(icon);
        } catch (Exception e) {
            appChipIcon.setImageResource(R.drawable.ic_music_note);
            appChipIcon.setColorFilter(appChip.hasFocus() ? 0xFF111318 : paletteAccent);
        }
        recomputeTopChipBudgets();
    }

    private String getAppLabel(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "Music";
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            CharSequence l = pm.getApplicationLabel(ai);
            if (l != null && l.length() > 0) return l.toString();
        } catch (Exception ignored) {}
        return pkg;
    }

    private String extractTitle(MediaMetadata meta) {
        if (meta == null) return null;
        String t = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (t == null || t.trim().isEmpty()) t = meta.getString(MediaMetadata.METADATA_KEY_TITLE);
        return (t != null && !t.trim().isEmpty()) ? t.trim() : null;
    }

    private String extractArtist(MediaMetadata meta) {
        if (meta == null) return null;
        String a = meta.getString(MediaMetadata.METADATA_KEY_ARTIST);
        if (a == null || a.trim().isEmpty()) a = meta.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        if (a == null || a.trim().isEmpty()) a = meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST);
        return (a != null && !a.trim().isEmpty()) ? a.trim() : null;
    }

    private static String formatTime(long ms) {
        long totalSec = Math.max(0L, ms / 1000L);
        long hours = totalSec / 3600L;
        long mins = (totalSec % 3600L) / 60L;
        long secs = totalSec % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, mins, secs);
        }
        return String.format(Locale.US, "%d:%02d", mins, secs);
    }

    private void animateScale(View v, float target) {
        v.animate()
                .scaleX(target)
                .scaleY(target)
                .setDuration(target > 1f ? 180 : 140)
                .setInterpolator(target > 1f ? new OvershootInterpolator(1.5f) : new DecelerateInterpolator())
                .start();
    }

    private GradientDrawable pillDrawable(int fillColor, int strokeColor, int radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(radiusPx);
        gd.setColor(fillColor);
        if (strokeColor != 0) {
            gd.setStroke(dp(1), strokeColor);
        }
        return gd;
    }

    private static int withAlpha(int rgb, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return Color.argb(a, Color.red(rgb), Color.green(rgb), Color.blue(rgb));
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
}
