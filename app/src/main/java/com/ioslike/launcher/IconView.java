package com.ioslike.launcher;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.LinearInterpolator;

import java.util.Random;

/** An app icon or a folder, drawn as an iOS-style squircle with label, badge and jiggle-mode controls. */
final class IconView extends View implements Editable {
    private static final Random RND = new Random();

    final Item item;
    final boolean dock;

    private boolean editing;
    private float editAmt, hover, pressAmt;
    private int badge;
    private ObjectAnimator jiggle;
    private ValueAnimator editAnim, hoverAnim, pressAnim;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    IconView(Context c, Item item, boolean dock) {
        super(c);
        this.item = item;
        this.dock = dock;
        text.setColor(0xFFFFFFFF);
        text.setTextSize(Ui.dpf(11.5f));
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        text.setShadowLayer(Ui.dpf(2.5f), 0, Ui.dpf(1f), 0x88000000);
        setClickable(true);
    }

    @Override
    public Item item() {
        return item;
    }

    void setBadge(int n) {
        if (n != badge) {
            badge = n;
            invalidate();
        }
    }

    int badge() {
        return badge;
    }

    // ------------------------------------------------------------ geometry

    private float labelH() {
        return (!dock && !Prefs.large) ? Ui.dpf(20) : 0f;
    }

    /** Top-left of the icon squircle in view coordinates. */
    float iconLeft() {
        return (getWidth() - Ui.iconSize) / 2f;
    }

    float iconTop() {
        return (getHeight() - Ui.iconSize - labelH()) / 2f;
    }

    @Override
    public boolean hitBody(float x, float y) {
        float is = Ui.iconSize;
        float t = iconTop();
        return Math.abs(x - getWidth() / 2f) < is * 0.62f && y > t - Ui.dpf(6) && y < t + is + labelH();
    }

    @Override
    public boolean hitDelete(float x, float y) {
        if (!editing) return false;
        float cx = iconLeft() + Ui.dpf(3), cy = iconTop() + Ui.dpf(3);
        float dx = x - cx, dy = y - cy;
        return dx * dx + dy * dy < Ui.dpf(22) * Ui.dpf(22);
    }

    // ------------------------------------------------------------ states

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
        if (e) startJiggle();
        else stopJiggle();
    }

    /** Merge-target highlight shown while another icon hovers over this one. */
    void setHover(boolean on) {
        float to = on ? 1f : 0f;
        if (hoverAnim != null) hoverAnim.cancel();
        hoverAnim = ValueAnimator.ofFloat(hover, to);
        hoverAnim.setDuration(220);
        hoverAnim.setInterpolator(Ui.SPRING);
        hoverAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                hover = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        hoverAnim.start();
    }

    @Override
    public void setPressed(boolean p) {
        boolean was = isPressed();
        super.setPressed(p);
        if (was == p) return;
        if (pressAnim != null) pressAnim.cancel();
        pressAnim = ValueAnimator.ofFloat(pressAmt, p ? 1f : 0f);
        pressAnim.setDuration(p ? 90 : 220);
        pressAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                pressAmt = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        pressAnim.start();
    }

    private void startJiggle() {
        if (jiggle != null) return;
        float amp = 2.1f;
        jiggle = ObjectAnimator.ofFloat(this, View.ROTATION, -amp, amp);
        jiggle.setDuration(95 + RND.nextInt(45));
        jiggle.setRepeatCount(ValueAnimator.INFINITE);
        jiggle.setRepeatMode(ValueAnimator.REVERSE);
        jiggle.setInterpolator(new LinearInterpolator());
        jiggle.start();
        jiggle.setCurrentPlayTime(RND.nextInt(90));
    }

    private void stopJiggle() {
        if (jiggle != null) {
            jiggle.cancel();
            jiggle = null;
        }
        animate().rotation(0f).setDuration(140).start();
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
        if (editing && jiggle == null) startJiggle();
    }

    // ------------------------------------------------------------ drawing

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), MeasureSpec.getSize(h));
    }

    @Override
    protected void onDraw(Canvas c) {
        float is = Ui.iconSize;
        float left = iconLeft(), top = iconTop();
        float cx = left + is / 2f, cy = top + is / 2f;

        if (hover > 0f) {
            float g = is * (1f + 0.3f * hover);
            fill.setColor(Ui.alpha(0xFF8E8E93, 0.6f * hover));
            c.save();
            c.translate(cx - g / 2f, cy - g / 2f);
            c.drawPath(Ui.squircle(g), fill);
            c.restore();
        }

        c.save();
        float sc = 1f - 0.12f * hover - 0.07f * pressAmt;
        c.scale(sc, sc, cx, cy);
        paint.setColorFilter(Icons.filter(getContext()));
        paint.setAlpha(Math.round(255 * (1f - 0.25f * pressAmt)));
        if (item.type == Item.APP) drawApp(c, left, top, is);
        else if (item.type == Item.FOLDER) drawFolder(c, left, top, is);
        c.restore();

        if (badge > 0) drawBadge(c, left + is - Ui.dpf(3), top + Ui.dpf(3));

        if (editAmt > 0.01f) {
            float r = Ui.dpf(11) * editAmt;
            float bx = left + Ui.dpf(3), by = top + Ui.dpf(3);
            fill.setColor(Ui.alpha(0xFF3A3A3C, 0.92f));
            c.drawCircle(bx, by, r, fill);
            Paint g = fill;
            g.setColor(0xFFFFFFFF);
            Glyphs.draw(c, Glyphs.MINUS, bx, by, r * 1.0f, g);
            g.setStyle(Paint.Style.FILL);
        }

        float lh = labelH();
        if (lh > 0f) {
            String s = item.type == Item.FOLDER ? item.label : item.label;
            if (s == null) s = "";
            CharSequence e = TextUtils.ellipsize(s, text, getWidth() - Ui.dpf(6), TextUtils.TruncateAt.END);
            text.setAlpha(Math.round(255 * (1f - 0.2f * pressAmt)));
            c.drawText(e, 0, e.length(), getWidth() / 2f, top + is + Ui.dpf(15), text);
        }
    }

    private void drawApp(Canvas c, float left, float top, float is) {
        AppInfo a = item.info();
        Bitmap b = a == null ? null : Icons.get(a, this);
        rect.set(left, top, left + is, top + is);
        if (b != null) {
            c.drawBitmap(b, null, rect, paint);
        } else {
            fill.setColor(0x33FFFFFF);
            c.save();
            c.translate(left, top);
            c.drawPath(Ui.squircle(is), fill);
            c.restore();
        }
    }

    private void drawFolder(Canvas c, float left, float top, float is) {
        c.save();
        c.translate(left, top);
        int style = Prefs.effective(getContext());
        fill.setColor(style == Prefs.DARK ? 0x66202024 : 0x59FFFFFF);
        c.drawPath(Ui.squircle(is), fill);
        float pad = is * 0.13f, gap = is * 0.05f;
        float m = (is - 2 * pad - 2 * gap) / 3f;
        int n = Math.min(9, item.kids.size());
        for (int i = 0; i < n; i++) {
            Item k = item.kids.get(i);
            AppInfo a = k.info();
            if (a == null) continue;
            Bitmap b = Icons.get(a, this);
            int col = i % 3, row = i / 3;
            float x = pad + col * (m + gap), y = pad + row * (m + gap);
            rect.set(x, y, x + m, y + m);
            if (b != null) c.drawBitmap(b, null, rect, paint);
        }
        c.restore();
    }

    private void drawBadge(Canvas c, float cx, float cy) {
        String s = badge > 99 ? "99+" : String.valueOf(badge);
        float r = Ui.dpf(10);
        float w = s.length() > 1 ? r * 1.0f + (s.length() - 1) * Ui.dpf(5) : r;
        fill.setColor(0xFFFF3B30);
        rect.set(cx - w, cy - r, cx + w, cy + r);
        c.drawRoundRect(rect, r, r, fill);
        Paint t = text;
        float old = t.getTextSize();
        int oldA = t.getAlpha();
        t.setShadowLayer(0, 0, 0, 0);
        t.setAlpha(255);
        t.setTextSize(Ui.dpf(12));
        c.drawText(s, cx, cy + Ui.dpf(4.2f), t);
        t.setTextSize(old);
        t.setAlpha(oldA);
        t.setShadowLayer(Ui.dpf(2.5f), 0, Ui.dpf(1f), 0x88000000);
    }
}
