package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;

import com.example.liquidglass.GlassMaterial;
import com.example.liquidglass.LiquidGlassView;

import java.util.ArrayList;

/**
 * Liquid glass under every floating control, the same way Strata Music Next does it.
 *
 * The screen is three layers: the backdrop (wallpaper copy + pages), the glass (real LiquidGlassViews) and the
 * controls on top. A control registered here IS a pane of glass: the pane is moved and resized to the control
 * right before every frame (so it can never lag behind), and the control draws no background of its own.
 * The glass samples only the backdrop layer, so it bends the wallpaper and icons behind it, never the controls on it.
 */
final class GlassHost implements ViewTreeObserver.OnPreDrawListener {
    static final class Pane {
        final View control;
        final float[] radii;
        int tint;
        int z;
        float alpha = 1f;
        final View view;
        final boolean real;
        String applied = "";

        Pane(View control, float[] radii, int tint, int z, View view, boolean real) {
            this.control = control;
            this.radii = radii;
            this.tint = tint;
            this.z = z;
            this.view = view;
            this.real = real;
        }
    }

    /** Default glass tint, as in Strata: dark, 40% opaque. */
    static final int DEFAULT_TINT = 0x661A1A20;

    private final Context ctx;
    private final FrameLayout root;
    private final FrameLayout layer;
    private final View source;
    private final ArrayList<Pane> panes = new ArrayList<Pane>();
    private final float[] pts = new float[8];
    private final RectF box = new RectF();
    private String order = "";

    GlassHost(Context ctx, FrameLayout root, FrameLayout layer, View backdropSource) {
        this.ctx = ctx;
        this.root = root;
        this.layer = layer;
        this.source = backdropSource;
        root.getViewTreeObserver().addOnPreDrawListener(this);
    }

    Pane add(View control, float radiusDp, int tint, int z) {
        float r = Ui.dpf(radiusDp);
        return add(control, new float[]{r, r, r, r}, tint, z);
    }

    Pane add(View control, float[] radiiPx, int tint, int z) {
        View v;
        boolean real = true;
        try {
            LiquidGlassView g = new LiquidGlassView(ctx);
            g.setBackdropSource(source);
            g.setEnableDynamicBackground(true);
            v = g;
        } catch (Throwable t) {
            real = false;
            v = new View(ctx);
            v.setBackground(Ui.glass(0x55202024, radiiPx[0], 0x22FFFFFF));
        }
        v.setClickable(false);
        v.setFocusable(false);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        v.setVisibility(View.INVISIBLE);
        layer.addView(v, new FrameLayout.LayoutParams(1, 1));
        Pane p = new Pane(control, radiiPx, tint, z, v, real);
        panes.add(p);
        order = "";
        return p;
    }

    void remove(Pane p) {
        if (p == null) return;
        panes.remove(p);
        layer.removeView(p.view);
        order = "";
    }

    /** Settings changed: re-apply every pane's look. */
    void restyle() {
        for (Pane p : panes) p.applied = "";
    }

    @Override
    public boolean onPreDraw() {
        for (int i = 0; i < panes.size(); i++) sync(panes.get(i));
        StringBuilder sb = new StringBuilder();
        for (Pane p : panes) sb.append(p.z).append(',');
        String o = sb.toString();
        if (!o.equals(order)) {
            order = o;
            ArrayList<Pane> sorted = new ArrayList<Pane>(panes);
            java.util.Collections.sort(sorted, new java.util.Comparator<Pane>() {
                @Override
                public int compare(Pane a, Pane b) {
                    return a.z < b.z ? -1 : (a.z == b.z ? 0 : 1);
                }
            });
            for (Pane p : sorted) p.view.bringToFront();
        }
        return true;
    }

    private void sync(Pane p) {
        View c = p.control;
        View v = p.view;
        float alpha = 1f;
        boolean visible = true;
        View cur = c;
        // effective visibility/alpha through the ancestor chain
        while (true) {
            if (cur.getVisibility() != View.VISIBLE) {
                visible = false;
                break;
            }
            alpha *= cur.getAlpha();
            ViewParent par = cur.getParent();
            if (par == root) break;
            if (!(par instanceof View)) {
                visible = false;
                break;
            }
            cur = (View) par;
        }
        if (!visible || c.getWidth() == 0 || c.getHeight() == 0 || !bounds(c)) {
            if (v.getVisibility() != View.INVISIBLE) v.setVisibility(View.INVISIBLE);
            return;
        }
        int w = Math.max(1, Math.round(box.width()));
        int h = Math.max(1, Math.round(box.height()));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
        if (lp.width != w || lp.height != h || v.getWidth() != w || v.getHeight() != h) {
            lp.width = w;
            lp.height = h;
            v.setLayoutParams(lp);
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
            v.layout(0, 0, w, h);
        }
        if (v.getTranslationX() != box.left) v.setTranslationX(box.left);
        if (v.getTranslationY() != box.top) v.setTranslationY(box.top);
        float a = alpha * p.alpha;
        int vis = a <= 0.01f ? View.INVISIBLE : View.VISIBLE;
        if (v.getVisibility() != vis) v.setVisibility(vis);
        if (v.getAlpha() != a) v.setAlpha(a);
        if (p.real) style(p, (LiquidGlassView) v);
    }

    /** Bounds of a control in root coordinates, following every ancestor's transform and scroll. */
    private boolean bounds(View v) {
        float w = v.getWidth(), h = v.getHeight();
        pts[0] = 0;
        pts[1] = 0;
        pts[2] = w;
        pts[3] = 0;
        pts[4] = w;
        pts[5] = h;
        pts[6] = 0;
        pts[7] = h;
        View cur = v;
        while (true) {
            Matrix m = cur.getMatrix();
            if (!m.isIdentity()) m.mapPoints(pts);
            for (int i = 0; i < 8; i += 2) {
                pts[i] += cur.getLeft();
                pts[i + 1] += cur.getTop();
            }
            ViewParent par = cur.getParent();
            if (par == root) break;
            if (!(par instanceof View)) return false;
            View pv = (View) par;
            for (int i = 0; i < 8; i += 2) {
                pts[i] -= pv.getScrollX();
                pts[i + 1] -= pv.getScrollY();
            }
            cur = pv;
        }
        float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r = -Float.MAX_VALUE, b = -Float.MAX_VALUE;
        for (int i = 0; i < 8; i += 2) {
            l = Math.min(l, pts[i]);
            r = Math.max(r, pts[i]);
            t = Math.min(t, pts[i + 1]);
            b = Math.max(b, pts[i + 1]);
        }
        box.set(l, t, r, b);
        return true;
    }

    /** Same mapping as Strata's Liquid.frame(): settings -> LiquidGlassView properties. */
    private void style(Pane p, LiquidGlassView g) {
        float d = Ui.density;
        String key = p.radii[0] + "|" + p.radii[1] + "|" + p.radii[2] + "|" + p.radii[3] + "|" + p.tint + "|"
                + Prefs.liquid + "|" + Prefs.glassThick + "|" + Prefs.glassBend + "|" + Prefs.glassSplit + "|"
                + Prefs.glassFrost + "|" + Prefs.glassOpacity + "|" + Prefs.glassShine;
        if (key.equals(p.applied)) return;
        p.applied = key;
        g.setCornerRadiusTopLeft(p.radii[0]);
        g.setCornerRadiusTopRight(p.radii[1]);
        g.setCornerRadiusBottomRight(p.radii[2]);
        g.setCornerRadiusBottomLeft(p.radii[3]);
        int t = p.tint;
        float a = Color.alpha(t) / 255f;
        a = Math.max(0f, Math.min(0.95f, a * Prefs.glassOpacity * 2f));
        g.setGlassTint(Color.argb(Math.round(a * 255f), Color.red(t), Color.green(t), Color.blue(t)));
        g.setMaterial(GlassMaterial.REGULAR);
        if (Prefs.liquid) {
            g.setBevelWidth(Ui.clamp(Prefs.glassThick * d, 2f, 200f));
            g.setRefractionHeight(Ui.clamp(Prefs.glassBend * Prefs.glassThick * d * 2.2f, 0f, 300f));
            g.setDispersionStrength(Prefs.glassSplit);
            g.setBlurAmount(Prefs.glassFrost * 0.25f);
            g.setEnableSensorHighlight(Prefs.glassShine);
        } else {
            // Liquid Glass off = the same panes as plain frosted glass
            g.setBevelWidth(2f);
            g.setRefractionHeight(0f);
            g.setDispersionStrength(0f);
            g.setBlurAmount((0.35f + Prefs.glassFrost) * 0.25f);
            g.setEnableSensorHighlight(false);
        }
    }
}
