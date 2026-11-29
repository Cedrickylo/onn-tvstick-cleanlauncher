package com.mihir.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.View;

/**
 * Vector-drawn silhouette of the onn. Google TV remote that highlights whichever
 * physical button is currently selected in the Remote Buttons Customization screen.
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
    private final Paint btnStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glyphPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint activeStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint labelPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint badgeTextPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint captionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF bodyRect = new RectF();
    private final RectF pillRect = new RectF();

    public OnnRemoteGlyphView(Context context) {
        super(context);
        initPaints();
    }

    private float dp(float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private void initPaints() {
        bodyPaint.setColor(0xFF171B22);
        bodyStrokePaint.setStyle(Paint.Style.STROKE);
        bodyStrokePaint.setStrokeWidth(dp(1.4f));
        bodyStrokePaint.setColor(0x38FFFFFF);

        btnPaint.setColor(0xFF262C36);
        btnStrokePaint.setStyle(Paint.Style.STROKE);
        btnStrokePaint.setStrokeWidth(dp(0.9f));
        btnStrokePaint.setColor(0x28FFFFFF);

        glyphPaint.setColor(0xB3FFFFFF);
        glyphPaint.setStyle(Paint.Style.STROKE);
        glyphPaint.setStrokeWidth(dp(1.3f));
        glyphPaint.setStrokeCap(Paint.Cap.ROUND);
        glyphPaint.setStrokeJoin(Paint.Join.ROUND);

        glowPaint.setColor(0x458AB4F8);
        glowPaint.setStyle(Paint.Style.FILL);

        activeFillPaint.setColor(0xFF8AB4F8);
        activeStrokePaint.setStyle(Paint.Style.STROKE);
        activeStrokePaint.setStrokeWidth(dp(2f));
        activeStrokePaint.setColor(Color.WHITE);

        labelPaint.setColor(0xD8FFFFFF);
        labelPaint.setTextAlign(Paint.Align.CENTER);
        labelPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));

        badgeTextPaint.setColor(0xFF0B192C);
        badgeTextPaint.setTextAlign(Paint.Align.CENTER);
        badgeTextPaint.setTypeface(Typeface.create("sans-serif-bold", Typeface.BOLD));

        captionPaint.setColor(0xFFA8C7FA);
        captionPaint.setTextAlign(Paint.Align.CENTER);
        captionPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        captionPaint.setTextSize(dp(11.5f));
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
        float bodyRadius = rw * 0.24f;

        // Subtle ambient aura behind remote
        bodyRect.set(left, top, right, bottom);
        c.drawRoundRect(bodyRect, bodyRadius, bodyRadius, bodyPaint);
        c.drawRoundRect(bodyRect, bodyRadius, bodyRadius, bodyStrokePaint);

        float padX = rw * 0.14f;
        float colW = (rw - padX * 2f);
        float colLeft = left + padX;
        float rSmall = rw * 0.085f;
        float rMed = rw * 0.10f;

        // Row 1: Power (left) + Input (right)
        float yTopBtns = top + rh * 0.075f;
        drawCircleBtn(c, colLeft + rSmall, yTopBtns, rSmall, false, null);
        drawCircleBtn(c, right - padX - rSmall, yTopBtns, rSmall, false, null);

        // Power tiny dot + Input box hint
        glyphPaint.setColor(0x99F87171);
        c.drawCircle(colLeft + rSmall, yTopBtns, rSmall * 0.42f, glyphPaint);
        glyphPaint.setColor(0xAAFFFFFF);
        c.drawRect(right - padX - rSmall * 1.35f, yTopBtns - rSmall * 0.32f,
                right - padX - rSmall * 0.65f, yTopBtns + rSmall * 0.32f, glyphPaint);

        // Row 2: D-Pad Circle
        float dpadCy = top + rh * 0.205f;
        float dpadR = rw * 0.34f;
        c.drawCircle(cx, dpadCy, dpadR, btnPaint);
        c.drawCircle(cx, dpadCy, dpadR, btnStrokePaint);
        c.drawCircle(cx, dpadCy, dpadR * 0.38f, bodyPaint);
        c.drawCircle(cx, dpadCy, dpadR * 0.38f, btnStrokePaint);

        // Row 3: Back (left) | Home (center) | Assistant (right)
        float yNav = top + rh * 0.355f;
        float xNavL = colLeft + rSmall;
        float xNavC = cx;
        float xNavR = right - padX - rSmall;
        drawCircleBtn(c, xNavL, yNav, rSmall, false, "←");
        drawCircleBtn(c, xNavC, yNav, rSmall * 1.08f, BTN_HOME_LONG.equals(highlightedButton), "⌂");
        drawCircleBtn(c, xNavR, yNav, rSmall, BTN_ASSISTANT.equals(highlightedButton), "●");
        if (BTN_HOME_LONG.equals(highlightedButton)) {
            badgeTextPaint.setTextSize(dp(6.5f));
            c.drawText("HOLD", xNavC, yNav - rSmall * 1.35f, captionPaintTextPaint());
        }

        // Row 4: Profile (left) | Settings (center) | Live TV (right)
        float yAct = top + rh * 0.45f;
        drawCircleBtn(c, xNavL, yAct, rSmall, BTN_PROFILE.equals(highlightedButton), "P");
        drawCircleBtn(c, xNavC, yAct, rSmall, BTN_SETTINGS.equals(highlightedButton), "⚙");
        drawCircleBtn(c, xNavR, yAct, rSmall, BTN_LIVE_TV.equals(highlightedButton), "TV");

        // Row 5: Volume pill (left) + Channel pill (right) + Mute button (center-top)
        float rockerTop = top + rh * 0.525f;
        float rockerBot = top + rh * 0.675f;
        float rockerW = colW * 0.27f;
        pillRect.set(colLeft, rockerTop, colLeft + rockerW, rockerBot);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnPaint);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnStrokePaint);

        pillRect.set(right - padX - rockerW, rockerTop, right - padX, rockerBot);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnPaint);
        c.drawRoundRect(pillRect, rockerW / 2f, rockerW / 2f, btnStrokePaint);

        // Mute button in middle
        drawCircleBtn(c, cx, rockerTop + rockerW * 0.55f, rSmall * 0.9f, false, "×");

        // Vol +/- hints
        labelPaint.setTextSize(dp(8.5f));
        labelPaint.setColor(0x99FFFFFF);
        c.drawText("+", colLeft + rockerW / 2f, rockerTop + (rockerBot - rockerTop) * 0.30f, labelPaint);
        c.drawText("−", colLeft + rockerW / 2f, rockerTop + (rockerBot - rockerTop) * 0.80f, labelPaint);

        // Bottom 2x2 App Shortcut Buttons (YT, Netflix, Disney+, Paramount+)
        float appTop1 = top + rh * 0.725f;
        float appH = rh * 0.068f;
        float appGapX = rw * 0.08f;
        float appGapY = rh * 0.025f;
        float appW = (colW - appGapX) / 2f;
        float appCorner = dp(5);

        RectF r1 = new RectF(colLeft, appTop1, colLeft + appW, appTop1 + appH);
        RectF r2 = new RectF(colLeft + appW + appGapX, appTop1, colLeft + colW, appTop1 + appH);
        RectF r3 = new RectF(colLeft, appTop1 + appH + appGapY, colLeft + appW, appTop1 + appH * 2f + appGapY);
        RectF r4 = new RectF(colLeft + appW + appGapX, appTop1 + appH + appGapY, colLeft + colW, appTop1 + appH * 2f + appGapY);

        drawAppBtn(c, r1, appCorner, BTN_APP_1.equals(highlightedButton), "YT");
        drawAppBtn(c, r2, appCorner, BTN_APP_2.equals(highlightedButton), "NF");
        drawAppBtn(c, r3, appCorner, BTN_APP_3.equals(highlightedButton), "D+");
        drawAppBtn(c, r4, appCorner, BTN_APP_4.equals(highlightedButton), "P+");

        // Highlight caption below remote
        if (captionTitle != null && !captionTitle.isEmpty()) {
            captionPaint.setTextSize(dp(11.5f));
            c.drawText(captionTitle, cx, bottom + dp(18), captionPaint);
        }
    }

    private Paint captionPaintTextPaint() {
        captionPaint.setTextSize(dp(7.5f));
        return captionPaint;
    }

    private void drawCircleBtn(Canvas c, float cx, float cy, float r, boolean active, String txt) {
        if (active) {
            c.drawCircle(cx, cy, r * 1.55f, glowPaint);
            c.drawCircle(cx, cy, r * 1.08f, activeFillPaint);
            c.drawCircle(cx, cy, r * 1.08f, activeStrokePaint);
        } else {
            c.drawCircle(cx, cy, r, btnPaint);
            c.drawCircle(cx, cy, r, btnStrokePaint);
        }
        if (txt != null && !txt.isEmpty()) {
            labelPaint.setTextSize(Math.max(dp(6.5f), r * 0.95f));
            labelPaint.setColor(active ? 0xFF0D1420 : 0xCCFFFFFF);
            Paint.FontMetrics fm = labelPaint.getFontMetrics();
            float ty = cy - (fm.ascent + fm.descent) / 2f;
            c.drawText(txt, cx, ty, labelPaint);
        }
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
        labelPaint.setTextSize(dp(8.5f));
        labelPaint.setColor(active ? 0xFF0D1420 : 0xD8FFFFFF);
        Paint.FontMetrics fm = labelPaint.getFontMetrics();
        float ty = rect.centerY() - (fm.ascent + fm.descent) / 2f;
        c.drawText(txt, rect.centerX(), ty, labelPaint);
    }
}
