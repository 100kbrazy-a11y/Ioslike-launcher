package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.Window;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

import java.lang.reflect.Method;
import java.util.HashMap;

/** Shared UI helpers: units, interpolators, shapes, window blur. */
final class Ui {
    static float density = 1f;
    static int screenW = 1080;
    static int screenH = 2400;
    /** Icon edge length in px (squircle). */
    static float iconSize = 160f;

    static final Handler H = new Handler(Looper.getMainLooper());

    static final Interpolator EASE = new PathInterpolator(0.22f, 0.9f, 0.28f, 1f);
    /** Slightly bouncy spring (iOS-ish open/close). */
    static final Interpolator SPRING = new Spring(9f, 9.5f);
    /** Critically damped-looking spring (page settle). */
    static final Interpolator SOFT = new Spring(11f, 8f);

    private static final HashMap<Integer, Path> SQUIRCLES = new HashMap<Integer, Path>();
    private static Method blurMethod;
    private static boolean blurLooked;

    static void init(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        density = dm.density;
        screenW = Math.min(dm.widthPixels, dm.heightPixels);
        screenH = Math.max(dm.widthPixels, dm.heightPixels);
        updateMetrics();
    }

    /** Recomputes the icon size from the screen width and the "large icons" preference. */
    static void updateMetrics() {
        iconSize = Math.round(screenW / 4f * (Prefs.large ? 0.74f : 0.62f));
    }

    static float labelBlock() {
        return Prefs.large ? 0f : dp(20);
    }

    static int dp(float v) {
        return Math.round(v * density);
    }

    static float dpf(float v) {
        return v * density;
    }

    static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : (v > hi ? hi : v);
    }

    static int alpha(int color, float a) {
        return Color.argb(Math.round(clamp(a, 0, 1) * 255), Color.red(color), Color.green(color), Color.blue(color));
    }

    /** Spring-like interpolator: 1 - e^(-d t) cos(w t). */
    static final class Spring implements Interpolator {
        private final float d, w;

        Spring(float damping, float freq) {
            d = damping;
            w = freq;
        }

        @Override
        public float getInterpolation(float t) {
            if (t >= 1f) return 1f;
            return (float) (1.0 - Math.exp(-d * t) * Math.cos(w * t));
        }
    }

    /** Superellipse ("squircle") path inside a size x size box. */
    static Path squircle(float size) {
        int key = Math.round(size * 4);
        Path cached = SQUIRCLES.get(key);
        if (cached != null) return cached;
        Path p = new Path();
        int n = 160;
        float r = size / 2f;
        double e = 2.0 / 5.0;
        for (int i = 0; i <= n; i++) {
            double t = 2 * Math.PI * i / n;
            double c = Math.cos(t), s = Math.sin(t);
            float x = r + (float) (r * Math.signum(c) * Math.pow(Math.abs(c), e));
            float y = r + (float) (r * Math.signum(s) * Math.pow(Math.abs(s), e));
            if (i == 0) p.moveTo(x, y);
            else p.lineTo(x, y);
        }
        p.close();
        SQUIRCLES.put(key, p);
        return p;
    }

    static GradientDrawable round(int fill, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(radiusPx);
        return g;
    }

    static GradientDrawable glass(int fill, float radiusPx, int stroke) {
        GradientDrawable g = round(fill, radiusPx);
        g.setStroke(Math.max(1, dp(0.6f)), stroke);
        return g;
    }

    static void haptic(View v) {
        try {
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        } catch (Throwable ignored) {
        }
    }

    static Bitmap snapshot(View v) {
        int w = Math.max(1, v.getWidth()), h = Math.max(1, v.getHeight());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        v.draw(new Canvas(b));
        return b;
    }

    /** Backdrop blur behind the (translucent) window; API 31+, silently ignored elsewhere. */
    static void blur(Window w, int radiusPx) {
        try {
            if (!blurLooked) {
                blurLooked = true;
                blurMethod = Window.class.getMethod("setBackgroundBlurRadius", int.class);
            }
            if (blurMethod != null) blurMethod.invoke(w, radiusPx);
        } catch (Throwable t) {
            blurMethod = null;
        }
    }

    static boolean blurSupported() {
        return blurMethod != null || !blurLooked;
    }
}
