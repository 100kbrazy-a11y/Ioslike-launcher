package com.ioslike.launcher;

import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Renders app icons into iOS-style squircles (async) and provides the appearance colour filter. */
final class Icons {
    private static Context app;
    private static PackageManager pm;
    private static final HashMap<String, Bitmap> cache = new HashMap<String, Bitmap>();
    private static final HashMap<String, ArrayList<View>> waiting = new HashMap<String, ArrayList<View>>();
    private static final HashMap<Integer, Bitmap> masks = new HashMap<Integer, Bitmap>();
    private static final ExecutorService pool = Executors.newFixedThreadPool(2);

    private static ColorFilter filter;
    private static int filterStyle = -1;
    private static float filterHue = -1;

    static void init(Context c) {
        app = c.getApplicationContext();
        pm = app.getPackageManager();
    }

    static void clear() {
        cache.clear();
    }

    /** Returns the rendered icon, or null while it is being prepared (the view is invalidated when ready). */
    static Bitmap get(final AppInfo a, View v) {
        final int size = Math.round(Ui.iconSize);
        final String key = a.key + "@" + size;
        Bitmap b = cache.get(key);
        if (b != null) return b;
        ArrayList<View> w = waiting.get(key);
        if (w != null) {
            if (v != null && !w.contains(v)) w.add(v);
            return null;
        }
        w = new ArrayList<View>();
        if (v != null) w.add(v);
        waiting.put(key, w);
        pool.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap r = render(a, size);
                Ui.H.post(new Runnable() {
                    @Override
                    public void run() {
                        cache.put(key, r);
                        ArrayList<View> ws = waiting.remove(key);
                        if (ws != null) for (View x : ws) x.invalidate();
                    }
                });
            }
        });
        return null;
    }

    private static synchronized Bitmap mask(int size) {
        Bitmap m = masks.get(size);
        if (m == null) {
            m = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setColor(Color.WHITE);
            new Canvas(m).drawPath(Ui.squircle(size), p);
            masks.put(size, m);
        }
        return m;
    }

    private static Bitmap render(AppInfo a, int size) {
        Bitmap out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        try {
            Drawable d = null;
            try {
                d = pm.getActivityIcon(a.cn);
            } catch (Throwable ignored) {
            }
            if (d == null) d = pm.getDefaultActivityIcon();
            boolean done = false;
            try {
                done = drawAdaptive(c, d, size);
            } catch (Throwable ignored) {
            }
            if (!done) drawLegacy(c, d, size);
        } catch (Throwable t) {
            c.drawColor(0xFFC7C7CC);
        }
        Paint p = new Paint();
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
        c.drawBitmap(mask(size), 0, 0, p);
        return out;
    }

    /** Adaptive icons (API 26+) via reflection: draw both layers full-bleed, the squircle mask does the rest. */
    private static boolean drawAdaptive(Canvas c, Drawable d, int size) throws Exception {
        if (Build.VERSION.SDK_INT < 26 || d == null) return false;
        Class<?> cls = Class.forName("android.graphics.drawable.AdaptiveIconDrawable");
        if (!cls.isInstance(d)) return false;
        Drawable bg = (Drawable) cls.getMethod("getBackground").invoke(d);
        Drawable fg = (Drawable) cls.getMethod("getForeground").invoke(d);
        int inset = Math.round(size * 0.25f);
        c.drawColor(Color.WHITE);
        Rect r = new Rect(-inset, -inset, size + inset, size + inset);
        if (bg != null) {
            bg.setBounds(r);
            bg.draw(c);
        }
        if (fg != null) {
            fg.setBounds(r);
            fg.draw(c);
        }
        return true;
    }

    /** Legacy icons: full-bleed art fills the squircle; glyph-on-transparent art sits on a white tile. */
    private static void drawLegacy(Canvas c, Drawable d, int size) {
        Bitmap tmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas tc = new Canvas(tmp);
        d.setBounds(0, 0, size, size);
        d.draw(tc);
        int step = Math.max(1, size / 24), total = 0, opaque = 0;
        for (int y = 0; y < size; y += step) {
            for (int x = 0; x < size; x += step) {
                total++;
                if (Color.alpha(tmp.getPixel(x, y)) > 200) opaque++;
            }
        }
        Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        if (total > 0 && opaque / (float) total > 0.82f) {
            c.drawBitmap(tmp, 0, 0, p);
        } else {
            c.drawColor(Color.WHITE);
            int in = Math.round(size * 0.14f);
            c.drawBitmap(tmp, null, new Rect(in, in, size - in, size - in), p);
        }
    }

    /** Colour filter for the current appearance (null for the default light look). */
    static ColorFilter filter(Context c) {
        int st = Prefs.effective(c);
        if (st == filterStyle && Prefs.hue == filterHue) return filter;
        filterStyle = st;
        filterHue = Prefs.hue;
        if (st == Prefs.DARK) {
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0.85f);
            ColorMatrix s = new ColorMatrix();
            s.setScale(0.6f, 0.6f, 0.6f, 1f);
            cm.postConcat(s);
            filter = new ColorMatrixColorFilter(cm);
        } else if (st == Prefs.TINTED) {
            int t = Prefs.tint();
            float r = Color.red(t) / 255f, g = Color.green(t) / 255f, b = Color.blue(t) / 255f;
            ColorMatrix cm = new ColorMatrix();
            cm.setSaturation(0f);
            ColorMatrix s = new ColorMatrix(new float[]{
                    r * 1.05f, 0, 0, 0, 0,
                    0, g * 1.05f, 0, 0, 0,
                    0, 0, b * 1.05f, 0, 0,
                    0, 0, 0, 1, 0});
            cm.postConcat(s);
            filter = new ColorMatrixColorFilter(cm);
        } else {
            filter = null;
        }
        return filter;
    }
}
