package com.mihir.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.View;

/**
 * Vector-drawn silhouette of the physical onn. Google TV remote that highlights
 * whichever button is currently selected in the Remote Buttons Customization screen.
 */
public class OnnRemoteGlyphView extends View {

    public static final String BTN_ASSISTANT = "assistant";
    public static final String BTN_SETTINGS = "settings";
    public static final String BTN_HOME_LONG = "home_long";
    public static final String BTN_PROFILE = "profile";
    public static final String BTN_LIVE_TV = "live_tv";
    public static final String BTN_APP_1 = "app1";
    public static final String BTN_APP_2 = "app2";
    public static final String BTN_APP_3 = "app3";
    public static final String BTN_APP_4 = "app4";

    private String highlightedButton = BTN_ASSISTANT;
    private String captionTitle = "Google Assistant";

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint bodyStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint darkBtnPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerOkPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint btnStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint iconFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint captionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint brandPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holdPillFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holdPillStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint holdTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF bodyRect = new RectF();
    private final RectF pillRect = new RectF();
    private final RectF arcRect = new RectF();
    private final Path tempPath = new Path();

    private Drawable assistantIcon;
    private Drawable settingsIcon;
    private Drawable homeIcon;
    private Drawable liveTvIcon;

    public OnnRemoteGlyphView(Context context) {
        super(context);
        initPaints(context);
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private Drawable loadVector(Context ctx, int resId) {
        Drawable d = ctx.getDrawable(resId);
        return d != null ? d.mutate() : null;
    }

    private void initPaints(Context ctx) {
        bodyPaint.setColor(0xFF171B22);
        bodyStrokePaint.setStyle(Paint.Style.STROKE);
        bodyStrokePaint.setStrokeWidth(dp(1.4f));
        bodyStrokePaint.setColor(0x38FFFFFF);

        btnPaint.setColor(0xFF282F3A);
        darkBtnPaint.setColor(0xFF101318);
        centerOkPaint.setColor(0xFF2B323E);

        btnStrokePaint.setStyle(Paint.Style.STROKE);
        btnStrokePaint.setStrokeWidth(dp(0.9f));
        btnStrokePaint.setColor(0x2CFFFFFF);

        iconStrokePaint.setStyle(Paint.Style.STROKE);
        iconStrokePaint.setStrokeCap(Paint.Cap.ROUND);
        iconStrokePaint.setStrokeJoin(Paint.Join.ROUND);

        iconFillPaint.setStyle(Paint.Style.FILL);

        glowPaint.setColor(0x458AB4F8);
        glowPaint.setStyle(Paint.Style.FILL);

        activeFillPaint.setColor(0xFF8AB4F8);
        activeStrokePaint.setStyle(Paint.Style.STROKE);
        activeStrokePaint.setStrokeWidth(dp(2f));
        activeStrokePaint.setColor(Color.WHITE);

        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        captionPaint.setColor(0xFFA8C7FA);
        captionPaint.setTextAlign(Paint.Align.CENTER);
        captionPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        brandPaint.setColor(0x70FFFFFF);
        brandPaint.setTextAlign(Paint.Align.CENTER);
        brandPaint.setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD));

        holdPillFillPaint.setColor(0xFF0D1420);
        holdPillFillPaint.setStyle(Paint.Style.FILL);
        holdPillStrokePaint.setColor(0xFFA8C7FA);
        holdPillStrokePaint.setStyle(Paint.Style.STROKE);
        holdPillStrokePaint.setStrokeWidth(dp(1.2f));
        holdTextPaint.setColor(Color.WHITE);
        holdTextPaint.setTextAlign(Paint.Align.CENTER);
        holdTextPaint.setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD));
        holdTextPaint.setTextSize(dp(7.6f));

        assistantIcon = loadVector(ctx, R.drawable.ic_assistant);
        settingsIcon = loadVector(ctx, R.drawable.ic_settings);
        homeIcon = loadVector(ctx, R.drawable.ic_home_glyph);
        liveTvIcon = loadVector(ctx, R.drawable.ic_live_tv);
    }

    public void setHighlightedButton(String buttonId, String caption) {
        this.highlightedButton = buttonId != null ? buttonId : BTN_ASSISTANT;
        this.captionTitle = caption != null ? caption : "";
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        super.onDraw(c);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float captionH = dp(24);
        float availH = Math.max(dp(160), h - captionH - dp(8));
        float rw = Math.min(w * 0.72f, availH * 0.34f);
        float rh = Math.min(availH, rw / 0.31f);
        float cx = w / 2f;
        float top = (availH - rh) / 2f + dp(4);
        float left = cx - rw / 2f;
        float right = cx + rw / 2f;
        float bottom = top + rh;
        float bodyRadius = rw * 0.23f;

        // Remote shell
        bodyRect.set(left, top, right, bottom);
        c.drawRoundRect(bodyRect, bodyRadius, bodyRadius, bodyPaint);
        c.drawRoundRect(bodyRect, bodyRadius, bodyRadius, bodyStrokePaint);

        float padX = rw * 0.135f;
        float colW = rw - padX * 2f;
        float colLeft = left + padX;
        float rBtn = rw * 0.084f;
        float xLeft = colLeft + rBtn;
        float xRight = right - padX - rBtn;

        // Row 1: Power (top-left) | Mic pinhole dot (center) | Input (top-right)
        float yTopBtns = top + rh * 0.062f;
        drawCircleShell(c, xLeft, yTopBtns, rBtn, false, false);
        drawPowerIcon(c, xLeft, yTopBtns, rBtn * 0.56f, 0xCCFFFFFF);

        iconFillPaint.setColor(0x88FFFFFF);
        c.drawCircle(cx, top + rh * 0.080f, rw * 0.017f, iconFillPaint);

        drawCircleShell(c, xRight, yTopBtns, rBtn, false, false);
        drawInputIcon(c, xRight, yTopBtns, rBtn * 0.56f, 0xCCFFFFFF);

        // Row 2 (arc ABOVE D-Pad): Profile (left) | Google Assistant (center, raised & dark) | Settings (right)
        float yUpperSides = top + rh * 0.158f;
        float yAssistant = top + rh * 0.132f;

        boolean profActive = BTN_PROFILE.equals(highlightedButton);
        drawCircleShell(c, xLeft, yUpperSides, rBtn, profActive, false);
        drawProfilePersonIcon(c, xLeft, yUpperSides, rBtn * 0.62f, profActive ? 0xFF0D1420 : 0xCCFFFFFF);

        boolean asstActive = BTN_ASSISTANT.equals(highlightedButton);
        drawCircleShell(c, cx, yAssistant, rBtn * 1.04f, asstActive, true);
        drawDrawableIcon(c, assistantIcon, cx, yAssistant, rBtn * 1.15f, asstActive ? 0xFF0D1420 : 0xDDE8EAED);

        boolean setActive = BTN_SETTINGS.equals(highlightedButton);
        drawCircleShell(c, xRight, yUpperSides, rBtn, setActive, false);
        drawDrawableIcon(c, settingsIcon, xRight, yUpperSides, rBtn * 1.12f, setActive ? 0xFF0D1420 : 0xCCFFFFFF);

        // Row 3: D-Pad outer dark ring + inner lighter OK circle (spaced clear of Row 2 & Row 4)
        float dpadCy = top + rh * 0.304f;
        float dpadR = rw * 0.34f;
        c.drawCircle(cx, dpadCy, dpadR, darkBtnPaint);
        c.drawCircle(cx, dpadCy, dpadR, btnStrokePaint);
        c.drawCircle(cx, dpadCy, dpadR * 0.40f, centerOkPaint);
        c.drawCircle(cx, dpadCy, dpadR * 0.40f, btnStrokePaint);

        // Row 4 (arc BELOW D-Pad): Back (left) | Home (center, lowered & dark) | Live TV (right)
        float yLowerSides = top + rh * 0.448f;
        float yHome = top + rh * 0.474f;

        drawCircleShell(c, xLeft, yLowerSides, rBtn, false, false);
        drawBackArrowIcon(c, xLeft, yLowerSides, rBtn * 0.54f, 0xCCFFFFFF);

        boolean homeActive = BTN_HOME_LONG.equals(highlightedButton);
        drawCircleShell(c, cx, yHome, rBtn * 1.04f, homeActive, true);
        drawDrawableIcon(c, homeIcon, cx, yHome, rBtn * 1.08f, homeActive ? 0xFF0D1420 : 0xDDE8EAED);
        if (homeActive) {
            float badgeW = holdTextPaint.measureText("HOLD") + dp(10);
            float badgeH = dp(13);
            float badgeCy = yHome + rBtn * 2.02f;
            pillRect.set(cx - badgeW / 2f, badgeCy - badgeH / 2f, cx + badgeW / 2f, badgeCy + badgeH / 2f);
            c.drawRoundRect(pillRect, badgeH / 2f, badgeH / 2f, holdPillFillPaint);
            c.drawRoundRect(pillRect, badgeH / 2f, badgeH / 2f, holdPillStrokePaint);
            Paint.FontMetrics fm = holdTextPaint.getFontMetrics();
            float ty = badgeCy - (fm.ascent + fm.descent) / 2f;
            c.drawText("HOLD", cx, ty, holdTextPaint);
        }

        boolean tvActive = BTN_LIVE_TV.equals(highlightedButton);
        drawCircleShell(c, xRight, yLowerSides, rBtn, tvActive, false);
        drawDrawableIcon(c, liveTvIcon, xRight, yLowerSides, rBtn * 1.10f, tvActive ? 0xFF0D1420 : 0xCCFFFFFF);

        // Row 5: Volume pill (+/-) | Mute (center circle) | Channel pill (^ / v)
        float rockerTop = top + rh * 0.548f;
        float rockerBot = top + rh * 0.692f;
        float rockerH = rockerBot - rockerTop;
        float rockerW = colW * 0.28f;

        // Left Volume pill
        pillRect.set(colLeft, rockerTop, colLeft + rockerW, rockerBot);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnPaint);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnStrokePaint);
        float volCx = colLeft + rockerW / 2f;
        drawPlusIcon(c, volCx, rockerTop + rockerH * 0.26f, rockerW * 0.25f, 0xCCFFFFFF);
        drawMinusIcon(c, volCx, rockerTop + rockerH * 0.74f, rockerW * 0.25f, 0xCCFFFFFF);

        // Center Mute button
        float yMute = (rockerTop + rockerBot) / 2f;
        float rMute = rBtn * 0.84f;
        drawCircleShell(c, cx, yMute, rMute, false, false);
        drawMuteSpeakerIcon(c, cx, yMute, rMute * 0.62f, 0xCCFFFFFF);

        // Right Channel pill
        float chLeft = right - padX - rockerW;
        pillRect.set(chLeft, rockerTop, chLeft + rockerW, rockerBot);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnPaint);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnStrokePaint);
        float chCx = chLeft + rockerW / 2f;
        drawChevronIcon(c, chCx, rockerTop + rockerH * 0.26f, rockerW * 0.24f, true, 0xCCFFFFFF);
        drawChevronIcon(c, chCx, rockerTop + rockerH * 0.74f, rockerW * 0.24f, false, 0xCCFFFFFF);

        // Row 6 & 7: Bottom 2x2 Stadium App Shortcut Buttons (App 1, App 2, App 3, App 4)
        float appTop1 = top + rh * 0.728f;
        float appH = rh * 0.064f;
        float appGapX = rw * 0.07f;
        float appGapY = rh * 0.020f;
        float appW = (colW - appGapX) / 2f;
        float appCorner = appH / 2f;

        RectF r1 = new RectF(colLeft, appTop1, colLeft + appW, appTop1 + appH);
        RectF r2 = new RectF(colLeft + appW + appGapX, appTop1, colLeft + colW, appTop1 + appH);
        RectF r3 = new RectF(colLeft, appTop1 + appH + appGapY, colLeft + appW, appTop1 + appH * 2f + appGapY);
        RectF r4 = new RectF(colLeft + appW + appGapX, appTop1 + appH + appGapY, colLeft + colW, appTop1 + appH * 2f + appGapY);

        drawAppBtn(c, r1, appCorner, BTN_APP_1.equals(highlightedButton), "App 1");
        drawAppBtn(c, r2, appCorner, BTN_APP_2.equals(highlightedButton), "App 2");
        drawAppBtn(c, r3, appCorner, BTN_APP_3.equals(highlightedButton), "App 3");
        drawAppBtn(c, r4, appCorner, BTN_APP_4.equals(highlightedButton), "App 4");

        // Subtle "onn." wordmark at bottom of remote
        brandPaint.setTextSize(Math.max(dp(7.5f), rw * 0.115f));
        c.drawText("onn.", cx, top + rh * 0.942f, brandPaint);

        // Highlight caption below remote
        if (captionTitle != null && !captionTitle.isEmpty()) {
            captionPaint.setTextSize(dp(11.5f));
            c.drawText(captionTitle, cx, bottom + dp(18), captionPaint);
        }
    }

    private void drawCircleShell(Canvas c, float cx, float cy, float r, boolean active, boolean darkBase) {
        if (active) {
            c.drawCircle(cx, cy, r * 1.55f, glowPaint);
            c.drawCircle(cx, cy, r * 1.08f, activeFillPaint);
            c.drawCircle(cx, cy, r * 1.08f, activeStrokePaint);
        } else {
            c.drawCircle(cx, cy, r, darkBase ? darkBtnPaint : btnPaint);
            c.drawCircle(cx, cy, r, btnStrokePaint);
        }
    }

    private void drawDrawableIcon(Canvas c, Drawable d, float cx, float cy, float size, int tint) {
        if (d == null) return;
        int half = Math.round(size / 2f);
        d.setTint(tint);
        d.setBounds(Math.round(cx) - half, Math.round(cy) - half, Math.round(cx) + half, Math.round(cy) + half);
        d.draw(c);
    }

    private void drawPowerIcon(Canvas c, float cx, float cy, float r, int color) {
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.1f), r * 0.24f));
        arcRect.set(cx - r, cy - r, cx + r, cy + r);
        c.drawArc(arcRect, -55f, 290f, false, iconStrokePaint);
        c.drawLine(cx, cy - r * 1.15f, cx, cy - r * 0.1f, iconStrokePaint);
    }

    private void drawInputIcon(Canvas c, float cx, float cy, float r, int color) {
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.05f), r * 0.22f));
        float left = cx - r * 0.65f;
        float top = cy - r * 0.85f;
        float right = cx + r * 0.95f;
        float bot = cy + r * 0.85f;
        tempPath.reset();
        tempPath.moveTo(left + r * 0.2f, top);
        tempPath.lineTo(right, top);
        tempPath.lineTo(right, bot);
        tempPath.lineTo(left + r * 0.2f, bot);
        c.drawPath(tempPath, iconStrokePaint);
        // Arrow entering from left
        float ax1 = cx - r * 1.05f;
        float ax2 = cx + r * 0.35f;
        c.drawLine(ax1, cy, ax2, cy, iconStrokePaint);
        c.drawLine(ax2 - r * 0.42f, cy - r * 0.40f, ax2, cy, iconStrokePaint);
        c.drawLine(ax2 - r * 0.42f, cy + r * 0.40f, ax2, cy, iconStrokePaint);
    }

    private void drawProfilePersonIcon(Canvas c, float cx, float cy, float r, int color) {
        iconFillPaint.setColor(color);
        // Head circle
        c.drawCircle(cx, cy - r * 0.36f, r * 0.34f, iconFillPaint);
        // Shoulders dome
        arcRect.set(cx - r * 0.72f, cy + r * 0.08f, cx + r * 0.72f, cy + r * 1.15f);
        c.drawArc(arcRect, 180f, 180f, true, iconFillPaint);
    }

    private void drawBackArrowIcon(Canvas c, float cx, float cy, float r, int color) {
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.1f), r * 0.24f));
        float lx = cx - r * 0.85f;
        float rx = cx + r * 0.85f;
        c.drawLine(rx, cy, lx, cy, iconStrokePaint);
        c.drawLine(lx + r * 0.55f, cy - r * 0.55f, lx, cy, iconStrokePaint);
        c.drawLine(lx + r * 0.55f, cy + r * 0.55f, lx, cy, iconStrokePaint);
    }

    private void drawPlusIcon(Canvas c, float cx, float cy, float r, int color) {
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.15f), r * 0.28f));
        c.drawLine(cx - r, cy, cx + r, cy, iconStrokePaint);
        c.drawLine(cx, cy - r, cx, cy + r, iconStrokePaint);
    }

    private void drawMinusIcon(Canvas c, float cx, float cy, float r, int color) {
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.15f), r * 0.28f));
        c.drawLine(cx - r, cy, cx + r, cy, iconStrokePaint);
    }

    private void drawChevronIcon(Canvas c, float cx, float cy, float r, boolean up, int color) {
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.15f), r * 0.28f));
        float dy = up ? -r * 0.35f : r * 0.35f;
        float edgeY = up ? cy + r * 0.35f : cy - r * 0.35f;
        tempPath.reset();
        tempPath.moveTo(cx - r, edgeY);
        tempPath.lineTo(cx, cy + dy);
        tempPath.lineTo(cx + r, edgeY);
        c.drawPath(tempPath, iconStrokePaint);
    }

    private void drawMuteSpeakerIcon(Canvas c, float cx, float cy, float r, int color) {
        iconFillPaint.setColor(color);
        tempPath.reset();
        // Speaker body on left
        tempPath.moveTo(cx - r * 0.90f, cy - r * 0.30f);
        tempPath.lineTo(cx - r * 0.45f, cy - r * 0.30f);
        tempPath.lineTo(cx - r * 0.05f, cy - r * 0.72f);
        tempPath.lineTo(cx - r * 0.05f, cy + r * 0.72f);
        tempPath.lineTo(cx - r * 0.45f, cy + r * 0.30f);
        tempPath.lineTo(cx - r * 0.90f, cy + r * 0.30f);
        tempPath.close();
        c.drawPath(tempPath, iconFillPaint);

        // Crisp "X" on right
        iconStrokePaint.setColor(color);
        iconStrokePaint.setStrokeWidth(Math.max(dp(1.05f), r * 0.22f));
        float xL = cx + r * 0.25f;
        float xR = cx + r * 0.82f;
        float yT = cy - r * 0.28f;
        float yB = cy + r * 0.28f;
        c.drawLine(xL, yT, xR, yB, iconStrokePaint);
        c.drawLine(xR, yT, xL, yB, iconStrokePaint);
    }

    private void drawAppBtn(Canvas c, RectF rect, float corner, boolean active, String txt) {
        if (active) {
            RectF halo = new RectF(rect.left - dp(4), rect.top - dp(4), rect.right + dp(4), rect.bottom + dp(4));
            c.drawRoundRect(halo, corner + dp(3), corner + dp(3), glowPaint);
            c.drawRoundRect(rect, corner, corner, activeFillPaint);
            c.drawRoundRect(rect, corner, corner, activeStrokePaint);
        } else {
            c.drawRoundRect(rect, corner, corner, btnPaint);
            c.drawRoundRect(rect, corner, corner, btnStrokePaint);
        }
        labelPaint.setTextSize(dp(7.8f));
        labelPaint.setColor(active ? 0xFF0D1420 : 0xD8FFFFFF);
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        float ty = rect.centerY() - (fm.ascent + fm.descent) / 2f;
        c.drawText(txt, rect.centerX(), ty, labelPaint);
    }
}
