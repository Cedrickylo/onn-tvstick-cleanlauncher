package com.mihir.tvhome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.format.DateFormat;
import android.view.View;
import android.view.ViewOutlineProvider;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/**
 * Miniature, non-interactive replica of the TV Home screen (greeting, clock, date, top pills and the
 * real Favorites dock) drawn over a wallpaper bitmap or a solid color. Used by the Static Wallpaper and
 * Solid Color pickers so the user can see how a background looks on the Home screen before applying it.
 * Everything is drawn on a fixed 1920x1080 logical canvas and scaled to the view width.
 */
public class HomePreviewView extends View {

    public static class DockItem {
        public Drawable art;
        public boolean banner;
        public boolean archived;
        public String label;
    }

    private static final float W = 1920f;
    private static final float H = 1080f;
    private static final int DOCK_SLOTS = 5;

    private Bitmap wallpaper;
    private boolean solidMode = true;
    private int solidColor = 0xFF0E131D;
    private final List<DockItem> dock = new ArrayList<>();
    private boolean is24h;
    private String greeting = "";
    private String timeText = "";
    private String ampmText = "";
    private String dateText = "";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rf = new RectF();
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();
    private final Path clipPath = new Path();
    private final Shader scrimShader = new LinearGradient(0, 0, 0, H,
            new int[]{0xB3000000, 0x40000000, 0x26000000, 0x8C000000, 0xE6000000},
            null, Shader.TileMode.CLAMP);
    private final float cornerPx;
    private final Drawable wifiIcon;
    private final Drawable screensaverIcon;
    private final Drawable settingsIcon;
    private final Drawable archivedCloudIcon;

    public HomePreviewView(Context context) {
        super(context);
        float d = context.getResources().getDisplayMetrics().density;
        cornerPx = 18f * d;
        wifiIcon = loadTintedIcon(context, R.drawable.ic_wifi);
        screensaverIcon = loadTintedIcon(context, R.drawable.ic_screensaver);
        settingsIcon = loadTintedIcon(context, R.drawable.ic_settings);
        archivedCloudIcon = loadTintedIcon(context, R.drawable.ic_archived_cloud);
        setWillNotDraw(false);
        setClipToOutline(true);
        setElevation(14f * d);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), cornerPx);
            }
        });
        refreshClock();
    }

    public void setSolid(int color) {
        solidMode = true;
        solidColor = color;
        invalidate();
    }

    public void setWallpaper(Bitmap bm) {
        if (bm == null) return;
        wallpaper = bm;
        solidMode = false;
        invalidate();
    }

    public void setDock(List<DockItem> items) {
        dock.clear();
        for (int i = 0; i < DOCK_SLOTS; i++) {
            dock.add(items != null && i < items.size() ? items.get(i) : null);
        }
        invalidate();
    }

    public void refreshClock() {
        Calendar now = Calendar.getInstance();
        int h = now.get(Calendar.HOUR_OF_DAY);
        is24h = DateFormat.is24HourFormat(getContext());
        greeting = h < 5 ? "GOOD NIGHT" : h < 12 ? "GOOD MORNING" : h < 17 ? "GOOD AFTERNOON" : "GOOD EVENING";
        int min = now.get(Calendar.MINUTE);
        if (is24h) {
            timeText = String.format(Locale.US, "%02d:%02d", h, min);
            ampmText = "";
        } else {
            int h12 = h % 12 == 0 ? 12 : h % 12;
            timeText = h12 + ":" + String.format(Locale.US, "%02d", min);
            ampmText = h < 12 ? "AM" : "PM";
        }
        dateText = String.format(Locale.getDefault(), "%tA, %<te %<tB", now).toUpperCase(Locale.getDefault());
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float s = getWidth() / W;
        if (s <= 0f) return;
        canvas.save();
        canvas.scale(s, s);

        // 1. Background (wallpaper cover-fit or solid color)
        if (!solidMode && wallpaper != null && !wallpaper.isRecycled()) {
            int bw = wallpaper.getWidth();
            int bh = wallpaper.getHeight();
            float want = W / H;
            if ((float) bw / bh > want) {
                int sw = Math.round(bh * want);
                srcRect.set((bw - sw) / 2, 0, (bw - sw) / 2 + sw, bh);
            } else {
                int sh = Math.round(bw / want);
                srcRect.set(0, (bh - sh) / 2, bw, (bh - sh) / 2 + sh);
            }
            dstRect.set(0, 0, (int) W, (int) H);
            canvas.drawBitmap(wallpaper, srcRect, dstRect, paint);
        } else {
            canvas.drawColor(solidMode ? solidColor : Color.BLACK);
        }

        // 2. Scrim (same gradient as the real Home; 0.18 strength for solid colors)
        paint.setShader(scrimShader);
        paint.setAlpha(solidMode ? 46 : 255);
        canvas.drawRect(0, 0, W, H, paint);
        paint.setShader(null);
        paint.setAlpha(255);

        // 3. Greeting, clock, date
        drawText(canvas, greeting, 100f, 98f, 28f, 0xCCFFFFFF, Typeface.create("sans-serif", Typeface.NORMAL), 0.32f);
        drawText(canvas, timeText, 100f, 258f, 168f, Color.WHITE, Typeface.create("sans-serif-light", Typeface.NORMAL), 0f);
        if (!ampmText.isEmpty()) {
            textPaint.setTextSize(168f);
            textPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            textPaint.setLetterSpacing(0f);
            float tw = textPaint.measureText(timeText);
            drawText(canvas, ampmText, 100f + tw + 22f, 253f, 36f, 0xCCFFFFFF, Typeface.create("sans-serif", Typeface.BOLD), 0f);
        }
        drawText(canvas, dateText, 100f, 328f, 28f, 0xE6FFFFFF, Typeface.create("sans-serif", Typeface.NORMAL), 0.25f);

        // 4. Top-right pills (real vector glyphs right-aligned from x = 1823)
        float pillRight = 1823f;
        pillRight = drawPillRight(canvas, pillRight, 73f, settingsIcon, "Settings") - 20f;
        pillRight = drawPillRight(canvas, pillRight, 73f, screensaverIcon, "Screensaver") - 20f;
        drawPillRight(canvas, pillRight, 73f, wifiIcon, null);

        // 5. Focused app title + Favorites dock
        DockItem first = dock.isEmpty() ? null : dock.get(0);
        if (first != null && first.label != null) {
            drawText(canvas, first.label, 113f, 714f, 68f, Color.WHITE, Typeface.create("sans-serif-light", Typeface.NORMAL), 0f);
        }
        rf.set(97f, 762f, 1823f, 1019f);
        paint.setColor(0x2AFFFFFF);
        canvas.drawRoundRect(rf, 52f, 52f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(0x22FFFFFF);
        canvas.drawRoundRect(rf, 52f, 52f, paint);
        paint.setStyle(Paint.Style.FILL);

        float tileW = 289f;
        float tileH = 162f;
        float step = 337.5f;
        for (int i = 0; i < DOCK_SLOTS; i++) {
            float left = 140f + i * step;
            float top = 809f;
            DockItem item = i < dock.size() ? dock.get(i) : null;
            if (i == 0 && item != null) {
                drawTile(canvas, left, top, tileW, tileH, item, true);
            } else {
                drawTile(canvas, left, top, tileW, tileH, item, false);
            }
        }

        canvas.restore();

        // 6. Soft border around the whole preview card
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, getResources().getDisplayMetrics().density));
        paint.setColor(0x33FFFFFF);
        rf.set(0.5f, 0.5f, getWidth() - 0.5f, getHeight() - 0.5f);
        canvas.drawRoundRect(rf, cornerPx, cornerPx, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);
    }

    private void drawText(Canvas c, String text, float x, float baseline, float size, int color, Typeface tf, float letterSpacing) {
        if (text == null || text.isEmpty()) return;
        textPaint.setTextSize(size);
        textPaint.setColor(color);
        textPaint.setTypeface(tf);
        textPaint.setLetterSpacing(letterSpacing);
        textPaint.setShadowLayer(14f, 0f, 2f, 0xB3000000);
        c.drawText(text, x, baseline, textPaint);
        textPaint.setShadowLayer(0f, 0f, 0f, 0);
    }

    private static Drawable loadTintedIcon(Context ctx, int resId) {
        Drawable raw = ctx.getDrawable(resId);
        if (raw == null) return null;
        Drawable d = raw.mutate();
        d.setColorFilter(0xE6FFFFFF, PorterDuff.Mode.SRC_IN);
        return d;
    }

    private float drawPillRight(Canvas c, float r, float t, Drawable icon, String label) {
        float h = 60f;
        float b = t + h;
        float iconSz = 28f;
        boolean hasText = label != null && !label.isEmpty();
        Typeface pillTf = Typeface.create("sans-serif-medium", Typeface.NORMAL);
        float w;
        if (!hasText) {
            w = 60f;
        } else {
            textPaint.setTextSize(22f);
            textPaint.setTypeface(pillTf);
            textPaint.setLetterSpacing(0f);
            float tw = textPaint.measureText(label);
            w = 28f * 2f + iconSz + 14f + tw;
        }
        float l = r - w;

        rf.set(l, t, r, b);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x66000000);
        c.drawRoundRect(rf, 30f, 30f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f);
        paint.setColor(0x33FFFFFF);
        c.drawRoundRect(rf, 30f, 30f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.WHITE);

        float cy = (t + b) / 2f;
        int il = Math.round(hasText ? (l + 28f) : ((l + r) / 2f - iconSz / 2f));
        int it = Math.round(cy - iconSz / 2f);
        if (icon != null) {
            icon.setBounds(il, it, il + Math.round(iconSz), it + Math.round(iconSz));
            icon.draw(c);
        }
        if (hasText) {
            drawText(c, label, il + iconSz + 14f, cy + 8f, 22f, 0xE6FFFFFF, pillTf, 0f);
        }
        return l;
    }

    private void drawTile(Canvas c, float left, float top, float w, float h, DockItem item, boolean focused) {
        float l = left, t = top, r = left + w, b = top + h;
        if (focused) {
            float cx = left + w / 2f, cy = top + h / 2f;
            float nw = w * 1.12f, nh = h * 1.12f;
            l = cx - nw / 2f;
            r = cx + nw / 2f;
            t = cy - nh / 2f;
            b = cy + nh / 2f;
            // Unified focus ring: white outer edge, black inner edge
            rf.set(l - 8f, t - 8f, r + 8f, b + 8f);
            paint.setColor(0xF5FFFFFF);
            c.drawRoundRect(rf, 28f, 28f, paint);
            rf.set(l - 4.5f, t - 4.5f, r + 4.5f, b + 4.5f);
            paint.setColor(0xFF12151C);
            c.drawRoundRect(rf, 25f, 25f, paint);
        }
        rf.set(l, t, r, b);
        if (item == null || item.art == null) {
            paint.setColor(0x14FFFFFF);
            c.drawRoundRect(rf, 22f, 22f, paint);
            paint.setColor(Color.WHITE);
            return;
        }
        clipPath.reset();
        clipPath.addRoundRect(rf, 22f, 22f, Path.Direction.CW);
        c.save();
        c.clipPath(clipPath);
        paint.setColor(item.banner ? 0xFF1C1C1E : 0xFF22262D);
        c.drawRect(rf, paint);

        float rw = r - l, rh = b - t;
        int iw = item.art.getIntrinsicWidth();
        int ih = item.art.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            iw = (int) rw;
            ih = (int) rh;
        }
        float scale;
        float areaW = rw, areaH = rh;
        if (item.banner) {
            scale = Math.max(rw / iw, rh / ih);
        } else {
            areaW = rw - 44f * (rw / w);
            areaH = rh - 28f * (rh / h);
            scale = Math.min(areaW / iw, areaH / ih);
        }
        int dw = Math.round(iw * scale);
        int dh = Math.round(ih * scale);
        int dl = Math.round((l + r) / 2f - dw / 2f);
        int dt = Math.round((t + b) / 2f - dh / 2f);
        item.art.setBounds(dl, dt, dl + dw, dt + dh);
        item.art.draw(c);
        if (item.archived) {
            float badgeSz = 38f * (rw / w);
            float bx = r - 12f * (rw / w) - badgeSz / 2f;
            float by = b - 12f * (rh / h) - badgeSz / 2f;
            paint.setColor(0xDE10131A);
            c.drawCircle(bx, by, badgeSz / 2f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setColor(0x66FFFFFF);
            c.drawCircle(bx, by, badgeSz / 2f, paint);
            paint.setStyle(Paint.Style.FILL);
            if (archivedCloudIcon != null) {
                float icR = 11f * (rw / w);
                archivedCloudIcon.setBounds(
                        Math.round(bx - icR), Math.round(by - icR),
                        Math.round(bx + icR), Math.round(by + icR));
                archivedCloudIcon.draw(c);
            }
        }
        c.restore();
        paint.setColor(Color.WHITE);
    }
}
