package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewParent;
import android.widget.TextView;

/** Small shared view helpers. */
final class Views {
    static TextView text(Context c, CharSequence s, float sp, int color, boolean medium) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setIncludeFontPadding(false);
        return t;
    }

    /** Highlights while pressed and runs the action on a click. */
    static void pressable(final View v, final Runnable action) {
        v.setClickable(true);
        v.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        view.setBackgroundColor(0x33FFFFFF);
                        break;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                    case MotionEvent.ACTION_OUTSIDE:
                        view.setBackgroundColor(0);
                        break;
                    default:
                        break;
                }
                return false;
            }
        });
        v.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                action.run();
            }
        });
    }

    /** Top-left of v in root coordinates (follows layout offsets, translation and scroll; ignores scale/rotation). */
    static float[] originIn(View v, View root) {
        float x = 0, y = 0;
        View cur = v;
        while (cur != root) {
            x += cur.getLeft() + cur.getTranslationX();
            y += cur.getTop() + cur.getTranslationY();
            ViewParent p = cur.getParent();
            if (!(p instanceof View)) break;
            View pv = (View) p;
            if (pv != root) {
                x -= pv.getScrollX();
                y -= pv.getScrollY();
            }
            cur = pv;
        }
        return new float[]{x, y};
    }

    /** A view that just draws one of the stroke glyphs. */
    static final class GlyphView extends View {
        private final int glyph;
        private int color;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

        GlyphView(Context c, int glyph, int color) {
            super(c);
            this.glyph = glyph;
            this.color = color;
        }

        @Override
        protected void onDraw(Canvas c) {
            p.setColor(color);
            Glyphs.draw(c, glyph, getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) * 0.8f, p);
        }
    }
}
