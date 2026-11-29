package com.ioslike.launcher;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/** Wraps a widget (built-in or hosted Android widget): rounded clip, jiggle and the "-" badge in edit mode. */
final class WidgetSlot extends FrameLayout implements Editable {
    private static final Random RND = new Random();

    final Item item;
    final View content;
    private boolean editing;
    private float editAmt;
    private ObjectAnimator jiggle;
    private ValueAnimator editAnim;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    WidgetSlot(Context c, Item item, View content) {
        super(c);
        this.item = item;
        this.content = content;
        addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setWillNotDraw(false);
        if (item.kind >= Item.W_ANDROID) {
            // Hosted widgets are arbitrary views: clip them to the same rounded shape as built-in cards.
            setClipToOutline(true);
            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View v, Outline o) {
                    o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dpf(22));
                }
            });
        }
    }

    @Override
    public Item item() {
        return item;
    }

    @Override
    public boolean hitBody(float x, float y) {
        return x >= 0 && y >= 0 && x <= getWidth() && y <= getHeight();
    }

    @Override
    public boolean hitDelete(float x, float y) {
        if (!editing) return false;
        float cx = Ui.dpf(16), cy = Ui.dpf(16);
        float dx = x - cx, dy = y - cy;
        return dx * dx + dy * dy < Ui.dpf(22) * Ui.dpf(22);
    }

    @Override
    public void setEditing(boolean e) {
        if (e == editing) return;
        editing = e;
        if (editAnim != null) editAnim.cancel();
        editAnim = ValueAnimator.ofFloat(editAmt, e ? 1f : 0f);
        editAnim.setDuration(220);
        editAnim.setInterpolator(Ui.EASE);
        editAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                editAmt = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        editAnim.start();
        if (e) {
            if (jiggle == null) {
                jiggle = ObjectAnimator.ofFloat(this, View.ROTATION, -0.9f, 0.9f);
                jiggle.setDuration(105 + RND.nextInt(40));
                jiggle.setRepeatCount(ValueAnimator.INFINITE);
                jiggle.setRepeatMode(ValueAnimator.REVERSE);
                jiggle.setInterpolator(new LinearInterpolator());
                jiggle.start();
                jiggle.setCurrentPlayTime(RND.nextInt(90));
            }
        } else {
            if (jiggle != null) {
                jiggle.cancel();
                jiggle = null;
            }
            animate().rotation(0f).setDuration(140).start();
        }
    }

    /** In edit mode taps must not reach the widget content. */
    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
        return editing || super.onInterceptTouchEvent(ev);
    }

    @Override
    protected void dispatchDraw(Canvas c) {
        super.dispatchDraw(c);
        if (editAmt > 0.01f) {
            float r = Ui.dpf(11) * editAmt;
            float bx = Ui.dpf(16), by = Ui.dpf(16);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(Ui.alpha(0xFF3A3A3C, 0.92f));
            c.drawCircle(bx, by, r, paint);
            paint.setColor(0xFFFFFFFF);
            Glyphs.draw(c, Glyphs.MINUS, bx, by, r, paint);
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (jiggle != null) {
            jiggle.cancel();
            jiggle = null;
            setRotation(0f);
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (editing && jiggle == null) {
            editing = false;
            setEditing(true);
        }
    }
}
