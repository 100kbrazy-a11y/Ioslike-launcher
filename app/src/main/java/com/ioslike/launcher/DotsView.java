package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;

/** Page indicator: a "list" glyph for Today, dots for home pages, a grid glyph for the App Library. */
final class DotsView extends View {
    private int count;
    private float position;
    private int first, last;
    boolean plain;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);

    DotsView(Context c) {
        super(c);
    }

    void set(int count, float position, int first, int last) {
        this.count = count;
        this.position = position;
        this.first = first;
        this.last = last;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int n = last - first + 1;
        if (n <= 0) return;
        float step = Ui.dpf(15);
        float total = (n - 1) * step;
        float x0 = (getWidth() - total) / 2f, cy = getHeight() / 2f;
        for (int i = first; i <= last; i++) {
            float a = 0.38f + 0.62f * Math.max(0f, 1f - Math.abs(position - i));
            p.setColor(0xFFFFFFFF);
            p.setAlpha(Math.round(255 * a));
            p.setStyle(Paint.Style.FILL);
            float x = x0 + (i - first) * step;
            if (!plain && i == 0 && first == 0) {
                Glyphs.draw(c, Glyphs.LIST, x, cy, Ui.dpf(9), p);
            } else if (!plain && i == count - 1 && last == count - 1) {
                Glyphs.draw(c, Glyphs.GRID, x, cy, Ui.dpf(9), p);
            } else {
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(x, cy, Ui.dpf(3.3f), p);
            }
        }
    }
}
