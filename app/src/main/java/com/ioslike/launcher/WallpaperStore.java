package com.ioslike.launcher;

import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/**
 * The launcher's own copy of the system wallpaper.
 *
 * The real wallpaper lives in a different window that apps can't sample, so liquid glass could only ever
 * bend the icons. With photo access the launcher copies the wallpaper into its own storage and draws that copy
 * behind everything; the glass then bends it for real. Without access you can pick a photo instead.
 */
final class WallpaperStore {
    interface Callback {
        void done(boolean ok);
    }

    static Bitmap bitmap;
    static Bitmap blurred;
    private static long version;

    static long version() {
        return version;
    }

    static File file(Context c) {
        return new File(c.getFilesDir(), "wallpaper_copy.jpg");
    }

    static boolean hasCopy(Context c) {
        return bitmap != null || file(c).exists();
    }

    /** Loads the saved copy (fast path at startup). */
    static void loadSaved(Context c) {
        File f = file(c);
        if (!f.exists()) return;
        try {
            Bitmap b = BitmapFactory.decodeFile(f.getAbsolutePath());
            if (b != null) set(b);
        } catch (Throwable ignored) {
        }
    }

    private static void set(Bitmap b) {
        bitmap = b;
        blurred = makeBlur(b);
        version++;
    }

    /**
     * Copies the current system wallpaper. Needs photo/storage access on most Android versions: returns false
     * (never throws) when the system refuses to hand it over.
     */
    static void copyFromSystem(final Context c, final Callback cb) {
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    WallpaperManager wm = WallpaperManager.getInstance(app);
                    Drawable d = wm.getDrawable();
                    if (d != null) ok = store(app, toBitmap(d));
                } catch (Throwable t) {
                    ok = false;
                }
                final boolean res = ok;
                Ui.H.post(new Runnable() {
                    @Override
                    public void run() {
                        if (cb != null) cb.done(res);
                    }
                });
            }
        }).start();
    }

    /** Copies a photo the user picked (works with no permission at all). */
    static void copyFromUri(final Context c, final Uri uri, final Callback cb) {
        final Context app = c.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                boolean ok = false;
                try {
                    BitmapFactory.Options o = new BitmapFactory.Options();
                    o.inSampleSize = 1;
                    InputStream in = app.getContentResolver().openInputStream(uri);
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeStream(in, null, bounds);
                    if (in != null) in.close();
                    int target = Ui.screenH * 2;
                    while (bounds.outHeight / o.inSampleSize > target) o.inSampleSize *= 2;
                    in = app.getContentResolver().openInputStream(uri);
                    Bitmap b = BitmapFactory.decodeStream(in, null, o);
                    if (in != null) in.close();
                    if (b != null) ok = store(app, b);
                } catch (Throwable t) {
                    ok = false;
                }
                final boolean res = ok;
                Ui.H.post(new Runnable() {
                    @Override
                    public void run() {
                        if (cb != null) cb.done(res);
                    }
                });
            }
        }).start();
    }

    private static Bitmap toBitmap(Drawable d) {
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) return ((BitmapDrawable) d).getBitmap();
        int w = Math.max(1, d.getIntrinsicWidth()), h = Math.max(1, d.getIntrinsicHeight());
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        d.setBounds(0, 0, w, h);
        d.draw(c);
        return b;
    }

    /** Scales to the screen (cover, with a little extra width for parallax), saves a JPEG copy, publishes it. */
    private static boolean store(Context app, Bitmap src) {
        try {
            int sw = Ui.screenW, sh = Ui.screenH;
            float scale = Math.max(sh / (float) src.getHeight(), sw * 1.25f / src.getWidth());
            scale = Math.min(scale, 1f) < 1f && src.getHeight() > sh ? Math.max(scale, sh / (float) src.getHeight()) : scale;
            int tw = Math.round(src.getWidth() * scale), th = Math.round(src.getHeight() * scale);
            tw = Math.max(sw, tw);
            th = Math.max(sh, th);
            Bitmap out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(out);
            Paint p = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            float s2 = Math.max(tw / (float) src.getWidth(), th / (float) src.getHeight());
            float dw = src.getWidth() * s2, dh = src.getHeight() * s2;
            c.drawBitmap(src, null, new android.graphics.RectF((tw - dw) / 2f, (th - dh) / 2f, (tw + dw) / 2f, (th + dh) / 2f), p);
            FileOutputStream fo = new FileOutputStream(file(app));
            out.compress(Bitmap.CompressFormat.JPEG, 92, fo);
            fo.close();
            final Bitmap fin = out;
            Ui.H.post(new Runnable() {
                @Override
                public void run() {
                    set(fin);
                }
            });
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** Cheap blur for the "wallpaper blurs behind Today / Library / folders" effect. */
    private static Bitmap makeBlur(Bitmap src) {
        try {
            int w = 72;
            int h = Math.max(1, Math.round(w * src.getHeight() / (float) src.getWidth()));
            Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
            int[] px = new int[w * h];
            small.getPixels(px, 0, w, 0, 0, w, h);
            for (int pass = 0; pass < 3; pass++) {
                px = boxBlur(px, w, h, 3, true);
                px = boxBlur(px, w, h, 3, false);
            }
            Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            out.setPixels(px, 0, w, 0, 0, w, h);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static int[] boxBlur(int[] in, int w, int h, int r, boolean horizontal) {
        int[] out = new int[in.length];
        int n = horizontal ? w : h, lines = horizontal ? h : w;
        for (int line = 0; line < lines; line++) {
            for (int i = 0; i < n; i++) {
                int a = 0, rr = 0, g = 0, b = 0, cnt = 0;
                for (int k = -r; k <= r; k++) {
                    int j = Math.max(0, Math.min(n - 1, i + k));
                    int px = horizontal ? in[line * w + j] : in[j * w + line];
                    a += (px >>> 24);
                    rr += (px >> 16) & 0xFF;
                    g += (px >> 8) & 0xFF;
                    b += px & 0xFF;
                    cnt++;
                }
                int v = ((a / cnt) << 24) | ((rr / cnt) << 16) | ((g / cnt) << 8) | (b / cnt);
                if (horizontal) out[line * w + i] = v;
                else out[i * w + line] = v;
            }
        }
        return out;
    }
}
