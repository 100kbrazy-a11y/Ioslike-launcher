package com.ioslike.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;

/** Home-screen appearance settings (icon style, tint, size) and the Liquid Glass tuning (same knobs as Strata). */
final class Prefs {
    static final int LIGHT = 0, DARK = 1, TINTED = 2, AUTO = 3;

    static SharedPreferences sp;
    static int style = LIGHT;
    static float hue = 215f;
    static boolean large = false;
    static boolean badges = true;
    static boolean askedWallpaper = false;

    // Liquid glass (defaults match Strata Music Next)
    static boolean liquid = true;
    static float glassThick = 24f;
    static float glassBend = 0.6f;
    static float glassSplit = 0.16f;
    static float glassFrost = 0.25f;
    static float glassOpacity = 0.5f;
    static boolean glassShine = true;

    static void init(Context c) {
        sp = c.getSharedPreferences("launcher_prefs", Context.MODE_PRIVATE);
        style = sp.getInt("style", LIGHT);
        hue = sp.getFloat("hue", 215f);
        large = sp.getBoolean("large", false);
        badges = sp.getBoolean("badges", true);
        askedWallpaper = sp.getBoolean("askedWp", false);
        liquid = sp.getBoolean("liquid", true);
        glassThick = sp.getFloat("glassThick", 24f);
        glassBend = sp.getFloat("glassBend", 0.6f);
        glassSplit = sp.getFloat("glassSplit", 0.16f);
        glassFrost = sp.getFloat("glassFrost", 0.25f);
        glassOpacity = sp.getFloat("glassOpacity", 0.5f);
        glassShine = sp.getBoolean("glassShine", true);
    }

    static void save() {
        sp.edit().putInt("style", style).putFloat("hue", hue).putBoolean("large", large).putBoolean("badges", badges).putBoolean("askedWp", askedWallpaper)
                .putBoolean("liquid", liquid).putFloat("glassThick", glassThick).putFloat("glassBend", glassBend)
                .putFloat("glassSplit", glassSplit).putFloat("glassFrost", glassFrost)
                .putFloat("glassOpacity", glassOpacity).putBoolean("glassShine", glassShine).apply();
    }

    static void resetGlass() {
        liquid = true;
        glassThick = 24f;
        glassBend = 0.6f;
        glassSplit = 0.16f;
        glassFrost = 0.25f;
        glassOpacity = 0.5f;
        glassShine = true;
        save();
    }

    /** Resolves AUTO into LIGHT or DARK from the system night mode. */
    static int effective(Context c) {
        if (style != AUTO) return style;
        int night = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES ? DARK : LIGHT;
    }

    static int tint() {
        return Color.HSVToColor(new float[]{hue, 0.62f, 1f});
    }
}
