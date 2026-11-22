package com.mihir.tvhome;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.View;

/**
 * Authentic Google Material You (Android 13/14/15) squiggly media progress bar:
 * - Animated flowing sine wave on the played portion while playing
 * - Smoothly flattens amplitude to a straight line when paused
 * - Material You vertical capsule thumb + muted translucent remaining track
 */
public class MaterialSquigglyProgressView extends View {

    private final Paint wavePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint thumbPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path wavePath = new Path();
    private final RectF thumbRect = new RectF();

    private float progress = 0f; // 0..1
    private boolean playing = false;
    private float currentAmpFraction = 0f; // 0 = flat (paused), 1 = wavy (playing)
    private float phasePx = 0f;
    private long lastFrameMs = 0L;

    private final float density;
    private final float waveLengthPx;
    private final float maxAmplitudePx;
    private final float strokeWidthPx;
    private final float thumbW;
    private final float thumbH;

    public MaterialSquigglyProgressView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        waveLengthPx = 22f * density;
        maxAmplitudePx = 2.6f * density;
        strokeWidthPx = 2.6f * density;
        thumbW = 4f * density;
        thumbH = 14f * density;

        wavePaint.setStyle(Paint.Style.STROKE);
        wavePaint.setStrokeCap(Paint.Cap.ROUND);
        wavePaint.setStrokeJoin(Paint.Join.ROUND);
        wavePaint.setStrokeWidth(strokeWidthPx);
        wavePaint.setColor(0xFFA8C7FA);

        trackPaint.setStyle(Paint.Style.STROKE);
        trackPaint.setStrokeCap(Paint.Cap.ROUND);
        trackPaint.setStrokeWidth(strokeWidthPx);
        trackPaint.setColor(0x47FFFFFF);

        thumbPaint.setStyle(Paint.Style.FILL);
        thumbPaint.setColor(0xFFA8C7FA);
    }

    public void setAccentColor(int accentColor) {
        wavePaint.setColor(accentColor);
        thumbPaint.setColor(accentColor);
        invalidate();
    }

    public void setProgress(float fraction) {
        float clamped = Math.max(0f, Math.min(1f, fraction));
        if (Math.abs(clamped - progress) > 0.0005f) {
            progress = clamped;
            invalidate();
        }
    }

    public void setPlaying(boolean isPlaying) {
        if (playing != isPlaying) {
            playing = isPlaying;
            lastFrameMs = SystemClock.uptimeMillis();
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        long now = SystemClock.uptimeMillis();
        float dtSec = lastFrameMs > 0 ? Math.min(0.05f, (now - lastFrameMs) / 1000f) : 0.016f;
        lastFrameMs = now;

        // Smoothly morph amplitude between 1 (playing) and 0 (paused)
        float targetAmp = playing ? 1f : 0f;
        if (currentAmpFraction < targetAmp) {
            currentAmpFraction = Math.min(targetAmp, currentAmpFraction + dtSec * 4.5f);
        } else if (currentAmpFraction > targetAmp) {
            currentAmpFraction = Math.max(targetAmp, currentAmpFraction - dtSec * 4.5f);
        }
        if (playing || currentAmpFraction > 0.01f) {
            phasePx = (phasePx + dtSec * 28f * density) % waveLengthPx;
        }

        float pad = thumbW * 0.75f + strokeWidthPx;
        float startX = pad;
        float endX = w - pad;
        if (endX <= startX) return;

        float cy = h * 0.5f;
        float thumbX = startX + (endX - startX) * progress;

        // 1. Remaining straight track (right of thumb)
        float gap = thumbW * 1.15f;
        if (thumbX + gap < endX) {
            canvas.drawLine(thumbX + gap, cy, endX, cy, trackPaint);
        }

        // 2. Played squiggly wave (left of thumb)
        float waveEnd = thumbX - gap;
        if (waveEnd > startX) {
            float amp = maxAmplitudePx * currentAmpFraction;
            if (amp < 0.25f) {
                canvas.drawLine(startX, cy, waveEnd, cy, wavePaint);
            } else {
                wavePath.reset();
                float step = Math.max(2f, 2f * density);
                float fadeLen = 10f * density;
                boolean first = true;
                for (float x = startX; x <= waveEnd; x += step) {
                    // Gently taper amplitude near the thumb so it meets cleanly
                    float distFromEnd = waveEnd - x;
                    float taper = distFromEnd < fadeLen ? (distFromEnd / fadeLen) : 1f;
                    float angle = (float) (((x - startX - phasePx) / waveLengthPx) * Math.PI * 2.0);
                    float y = cy + (float) Math.sin(angle) * amp * taper;
                    if (first) {
                        wavePath.moveTo(x, y);
                        first = false;
                    } else {
                        wavePath.lineTo(x, y);
                    }
                }
                wavePath.lineTo(waveEnd, cy);
                canvas.drawPath(wavePath, wavePaint);
            }
        }

        // 3. Material You vertical pill thumb
        thumbRect.set(
                thumbX - thumbW * 0.5f,
                cy - thumbH * 0.5f,
                thumbX + thumbW * 0.5f,
                cy + thumbH * 0.5f
        );
        canvas.drawRoundRect(thumbRect, thumbW * 0.5f, thumbW * 0.5f, thumbPaint);

        // Continue animation loop only while playing or transitioning wave amplitude
        if (playing || Math.abs(currentAmpFraction - targetAmp) > 0.01f) {
            postInvalidateOnAnimation();
        }
    }
}
