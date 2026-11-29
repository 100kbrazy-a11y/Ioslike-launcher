package com.ioslike.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * Button content for Done, +, undo/redo, Search and Customize. It draws only its glyph/text: the glass behind it is a
 * real LiquidGlassView pane registered with GlassHost (set {@link #fillOn} for a flat translucent fallback).
 */
final class GlassButton extends View {
    String text;
    int glyph = -1;
    int fill = 0x73303034;
    boolean fillOn = false;
    int fg = 0xFFFFFFFF;
    float textSp = 16f;
    boolean bold = true;
    private float press;
    private ValueAnimator pa;
    private float enabledAlpha = 1f;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    GlassButton(Context c) {
        super(c);
        setClickable(true);
    }

    GlassButton text(String t) {
        text = t;
        invalidate();
        return this;
    }

    GlassButton glyph(int g) {
        glyph = g;
        invalidate();
        return this;
    }

    @Override
    public void setEnabled(boolean e) {
        super.setEnabled(e);
        enabledAlpha = e ? 1f : 0.35f;
        invalidate();
    }

    @Override
    public void setPressed(boolean pr) {
        boolean was = isPressed();
        super.setPressed(pr);
        if (was == pr) return;
        if (pa != null) pa.cancel();
        pa = ValueAnimator.ofFloat(press, pr ? 1f : 0f);
        pa.setDuration(pr ? 80 : 200);
        pa.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                press = (Float) a.getAnimatedValue();
                invalidate();
            }
        });
        pa.start();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        float sc = 1f - 0.05f * press;
        c.save();
        c.scale(sc, sc, w / 2f, h / 2f);
        r.set(0, 0, w, h);
        if (fillOn) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(fill);
            p.setAlpha(Math.round(Color255(fill) * enabledAlpha * (1f - 0.2f * press)));
            c.drawRoundRect(r, h / 2f, h / 2f, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Ui.dpf(0.6f));
            p.setColor(0x26FFFFFF);
            c.drawRoundRect(r, h / 2f, h / 2f, p);
        }

        p.setColor(fg);
        p.setAlpha(Math.round(255 * enabledAlpha));
        float gs = h * 0.42f;
        boolean hasText = text != null && text.length() > 0;
        if (glyph >= 0 && !hasText) {
            Glyphs.draw(c, glyph, w / 2f, h / 2f, gs, p);
        } else if (hasText) {
            p.setStyle(Paint.Style.FILL);
            p.setTextSize(Ui.dpf(textSp));
            p.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
            p.setTextAlign(Paint.Align.LEFT);
            float tw = p.measureText(text);
            float total = tw + (glyph >= 0 ? gs + Ui.dpf(7) : 0f);
            float x = (w - total) / 2f;
            if (glyph >= 0) {
                Glyphs.draw(c, glyph, x + gs / 2f, h / 2f, gs, p);
                p.setStyle(Paint.Style.FILL);
                x += gs + Ui.dpf(7);
            }
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(text, x, h / 2f - (fm.ascent + fm.descent) / 2f, p);
        }
        c.restore();
    }

    private static int Color255(int argb) {
        return (argb >>> 24) & 0xFF;
    }
}
