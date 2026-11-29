package com.mihir.tvhome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Rect;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;

/**
 * Android TV-optimized ScrollView that smoothly glides toward the focused item
 * (keeping it comfortably centered) when navigating at normal pace, and switches
 * cleanly to instant scrolling during rapid key repeats or when transitions are disabled.
 */
public class TvScrollView extends ScrollView {

    private static final long FAST_INTERVAL_MS = 120L;
    private static final int FAST_STREAK_REQUIRED = 3;

    private int maxHeightPx = 0;
    private ValueAnimator scrollAnim;
    private long lastScrollReqMs = 0L;
    private int fastScrollStreak = 0;

    public TvScrollView(Context context) {
        super(context);
    }

    public TvScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public TvScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setMaxHeightPx(int maxHeightPx) {
        if (this.maxHeightPx != maxHeightPx) {
            this.maxHeightPx = maxHeightPx;
            requestLayout();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (maxHeightPx > 0) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            int capped = (mode == MeasureSpec.UNSPECIFIED) ? maxHeightPx : Math.min(size, maxHeightPx);
            heightMeasureSpec = MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST);
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
    }

    @Override
    public void requestChildFocus(View child, View focused) {
        super.requestChildFocus(child, focused);
        centerFocusedChild(focused);
    }

    public void centerFocusedChild(View focused) {
        if (focused == null) return;
        post(() -> {
            if (!isAttachedToWindow() || focused.getParent() == null || getChildCount() == 0) return;

            int[] scrollCoords = new int[2];
            int[] focusCoords = new int[2];
            getLocationOnScreen(scrollCoords);
            focused.getLocationOnScreen(focusCoords);

            int viewportHeight = getHeight();
            if (viewportHeight <= 0) return;

            int viewportCenter = viewportHeight / 2;
            int focusCenterInViewport = (focusCoords[1] - scrollCoords[1]) + (focused.getHeight() / 2);

            int deltaY = focusCenterInViewport - viewportCenter;
            int maxScroll = Math.max(0, getChildAt(0).getHeight() - viewportHeight);
            int curScroll = getScrollY();
            int targetY = Math.max(0, Math.min(maxScroll, curScroll + deltaY));
            if (Math.abs(targetY - curScroll) <= 6) return;

            boolean disabled = getContext()
                    .getSharedPreferences("tvhome_prefs", Context.MODE_PRIVATE)
                    .getBoolean(MainActivity.PREF_DISABLE_PAGE_TRANSITIONS, false);
            long now = SystemClock.uptimeMillis();
            if ((now - lastScrollReqMs) < FAST_INTERVAL_MS) {
                fastScrollStreak++;
            } else {
                fastScrollStreak = 0;
            }
            lastScrollReqMs = now;
            boolean isFast = fastScrollStreak >= FAST_STREAK_REQUIRED;

            if (scrollAnim != null) {
                scrollAnim.cancel();
                scrollAnim = null;
            }
            if (disabled || isFast) {
                scrollTo(0, targetY);
            } else {
                scrollAnim = ValueAnimator.ofInt(curScroll, targetY);
                scrollAnim.setDuration(220L);
                scrollAnim.setInterpolator(new DecelerateInterpolator(2.0f));
                scrollAnim.addUpdateListener(a -> scrollTo(0, (int) a.getAnimatedValue()));
                scrollAnim.start();
            }
        });
    }

    @Override
    protected void onDetachedFromWindow() {
        if (scrollAnim != null) {
            scrollAnim.cancel();
            scrollAnim = null;
        }
        super.onDetachedFromWindow();
    }

    @Override
    protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
        // Prevent synchronous ScrollView jumps before our adaptive transition runs.
        return 0;
    }
}
