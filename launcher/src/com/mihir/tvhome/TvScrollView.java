package com.mihir.tvhome;

import android.content.Context;
import android.graphics.Rect;
import android.util.AttributeSet;
import android.view.View;
import android.widget.ScrollView;

/**
 * Android TV-optimized ScrollView that scrolls when the focused item
 * moves past the middle area of the viewport, keeping the active highlight
 * comfortably centered like official Google TV / Android TV menus.
 */
public class TvScrollView extends ScrollView {

    private int maxHeightPx = 0;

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
            if (!isAttachedToWindow() || focused.getParent() == null) return;

            int[] scrollCoords = new int[2];
            int[] focusCoords = new int[2];
            getLocationOnScreen(scrollCoords);
            focused.getLocationOnScreen(focusCoords);

            int viewportHeight = getHeight();
            if (viewportHeight <= 0) return;

            int viewportCenter = viewportHeight / 2;
            int focusCenterInViewport = (focusCoords[1] - scrollCoords[1]) + (focused.getHeight() / 2);

            int deltaY = focusCenterInViewport - viewportCenter;
            if (Math.abs(deltaY) > 8) {
                smoothScrollBy(0, deltaY);
            }
        });
    }

    @Override
    protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
        if (getChildCount() == 0) return 0;

        int height = getHeight();
        if (height <= 0) return 0;

        int scrollY = getScrollY();
        int maxScroll = Math.max(0, getChildAt(0).getHeight() - height);

        int screenCenter = scrollY + (height / 2);
        int rectCenter = rect.centerY();

        int delta = rectCenter - screenCenter;

        if (scrollY + delta < 0) {
            delta = -scrollY;
        } else if (scrollY + delta > maxScroll) {
            delta = maxScroll - scrollY;
        }

        return delta;
    }
}
