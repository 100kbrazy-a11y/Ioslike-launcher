package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

/** Draws the launcher's wallpaper copy with horizontal parallax and a blurred crossfade. */
final class WallpaperView extends View {
    private float parallax; // 0..1 across all pages
    private float blur;     // 0..1
    private final Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final RectF dst = new RectF();

    WallpaperView(Context c) {
        super(c);
    }

    void setParallax(float v) {
        parallax = Ui.clamp(v, 0f, 1f);
        invalidate();
    }

    void setBlur(float v) {
        v = Ui.clamp(v, 0f, 1f);
        if (Math.abs(v - blur) < 0.004f) return;
        blur = v;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (WallpaperStore.bitmap == null) return;
        int w = getWidth(), h = getHeight();
        float bw = WallpaperStore.bitmap.getWidth(), bh = WallpaperStore.bitmap.getHeight();
        float s = Math.max(h / bh, w / bw);
        float dw = bw * s, dh = bh * s;
        float x = -(dw - w) * parallax;
        dst.set(x, (h - dh) / 2f, x + dw, (h - dh) / 2f + dh);
        p.setAlpha(255);
        c.drawBitmap(WallpaperStore.bitmap, null, dst, p);
        if (blur > 0.01f && WallpaperStore.blurred != null) {
            p.setAlpha(Math.round(255 * blur));
            c.drawBitmap(WallpaperStore.blurred, null, dst, p);
            p.setAlpha(255);
        }
    }
}
