package com.ioslike.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;

/** Horizontal pager with finger-tracking, rubber-banding at the ends and spring settling. */
final class Pager extends ViewGroup {
    interface Listener {
        /** Scroll position in page units (e.g. 1.5 = halfway between page 1 and 2). */
        void onScrolled(float position);

        void onSettled(int index);
    }

    final ArrayList<View> pages = new ArrayList<View>();
    Listener listener;
    boolean swipeEnabled = true;
    int minPage = 0, maxPage = 0;

    private int current;
    private final int slop;
    private final int minFling;
    private VelocityTracker vt;
    private float downX, downY, lastX;
    private boolean dragging;
    private ValueAnimator anim;

    Pager(Context c) {
        super(c);
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop();
        minFling = Math.max(vc.getScaledMinimumFlingVelocity() * 4, Ui.dp(300));
        setClipChildren(false);
    }

    void setPages(List<View> list, int keepIndex) {
        removeAllViews();
        pages.clear();
        pages.addAll(list);
        for (View v : pages) addView(v);
        maxPage = pages.size() - 1;
        minPage = Math.min(minPage, maxPage);
        current = Math.max(minPage, Math.min(maxPage, keepIndex));
        stopAnim();
        requestLayout();
        post(new Runnable() {
            @Override
            public void run() {
                scrollTo(current * getWidth(), 0);
                if (listener != null) listener.onScrolled(position());
            }
        });
    }

    void setBounds(int min, int max) {
        minPage = Math.max(0, min);
        maxPage = Math.min(pages.size() - 1, max);
        if (current < minPage || current > maxPage) scrollToPage(Math.max(minPage, Math.min(maxPage, current)), true);
    }

    int current() {
        return current;
    }

    float position() {
        int w = getWidth();
        return w == 0 ? current : getScrollX() / (float) w;
    }

    void scrollToPage(int index, boolean animate) {
        index = Math.max(minPage, Math.min(maxPage, index));
        current = index;
        int target = index * getWidth();
        stopAnim();
        if (!animate || getWidth() == 0) {
            scrollTo(target, 0);
            if (listener != null) listener.onSettled(current);
            return;
        }
        anim = ValueAnimator.ofInt(getScrollX(), target);
        anim.setDuration(420);
        anim.setInterpolator(Ui.SOFT);
        anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                scrollTo((Integer) a.getAnimatedValue(), 0);
            }
        });
        anim.addListener(new AnimatorListenerAdapter() {
            boolean cancelled;

            @Override
            public void onAnimationCancel(Animator a) {
                cancelled = true;
            }

            @Override
            public void onAnimationEnd(Animator a) {
                if (!cancelled && listener != null) listener.onSettled(current);
            }
        });
        anim.start();
    }

    private void stopAnim() {
        if (anim != null) {
            anim.cancel();
            anim = null;
        }
    }

    // ------------------------------------------------------------ layout

    @Override
    protected void onMeasure(int w, int h) {
        int ww = MeasureSpec.getSize(w), hh = MeasureSpec.getSize(h);
        setMeasuredDimension(ww, hh);
        for (View v : pages) {
            v.measure(MeasureSpec.makeMeasureSpec(ww, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(hh, MeasureSpec.EXACTLY));
        }
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        int w = r - l, h = b - t;
        for (int i = 0; i < pages.size(); i++) pages.get(i).layout(i * w, 0, (i + 1) * w, h);
        if (changed && !dragging && anim == null) scrollTo(current * w, 0);
    }

    @Override
    protected void onScrollChanged(int l, int t, int ol, int ot) {
        super.onScrollChanged(l, t, ol, ot);
        if (listener != null) listener.onScrolled(position());
    }

    // ------------------------------------------------------------ touch

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (!swipeEnabled) return false;
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                downY = e.getY();
                if (anim != null) {
                    stopAnim();
                    dragging = true;
                    return true;
                }
                dragging = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = e.getX() - downX, dy = e.getY() - downY;
                if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.2f) {
                    dragging = true;
                    lastX = e.getX();
                    return true;
                }
                break;
            default:
                break;
        }
        return dragging;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (!swipeEnabled) return false;
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        int w = Math.max(1, getWidth());
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getX();
                stopAnim();
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dx = lastX - e.getX();
                lastX = e.getX();
                float target = getScrollX() + dx;
                float lo = minPage * (float) w, hi = maxPage * (float) w;
                if (target < lo) target = lo + (target - lo) * 0.35f;
                else if (target > hi) target = hi + (target - hi) * 0.35f;
                scrollTo(Math.round(target), 0);
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                vt.computeCurrentVelocity(1000);
                float vx = vt.getXVelocity();
                vt.recycle();
                vt = null;
                dragging = false;
                float pos = getScrollX() / (float) w;
                int base = (int) Math.floor(pos);
                int dest;
                if (vx < -minFling) dest = base + 1;
                else if (vx > minFling) dest = base;
                else dest = Math.round(pos);
                scrollToPage(dest, true);
                return true;
            }
            default:
                return true;
        }
    }
}
