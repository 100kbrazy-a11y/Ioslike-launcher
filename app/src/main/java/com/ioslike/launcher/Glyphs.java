package com.ioslike.launcher;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

/** Tiny stroke-drawn vector glyphs (so the APK needs no icon assets). */
final class Glyphs {
    static final int PLUS = 0, MINUS = 1, UNDO = 2, REDO = 3, SEARCH = 4, INFO = 5, PENCIL = 6, CHECK = 7,
            LIST = 8, GRID = 9, SHARE = 10, HOME = 11, TRASH = 12, WALLPAPER = 13;

    private static final Path P = new Path();
    private static final RectF R = new RectF();

    /** Draws glyph `type` centred at (cx, cy) in a box of side s, using the colour already set on p. */
    static void draw(Canvas c, int type, float cx, float cy, float s, Paint p) {
        Paint.Style oldStyle = p.getStyle();
        float oldW = p.getStrokeWidth();
        Paint.Cap oldCap = p.getStrokeCap();
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, s * 0.11f));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        float h = s / 2f;
        switch (type) {
            case PLUS:
                c.drawLine(cx - h * 0.8f, cy, cx + h * 0.8f, cy, p);
                c.drawLine(cx, cy - h * 0.8f, cx, cy + h * 0.8f, p);
                break;
            case MINUS:
                c.drawLine(cx - h * 0.8f, cy, cx + h * 0.8f, cy, p);
                break;
            case UNDO:
            case REDO: {
                boolean redo = type == REDO;
                float r = s * 0.34f;
                R.set(cx - r, cy - r * 0.55f, cx + r, cy + r * 1.45f);
                c.drawArc(R, 180, 180, false, p);
                float ex = redo ? cx + r : cx - r;
                float ey = cy + r * 0.45f;
                float hs = s * 0.2f;
                c.drawLine(ex, ey, ex - hs, ey - hs, p);
                c.drawLine(ex, ey, ex + hs, ey - hs, p);
                break;
            }
            case SEARCH:
                c.drawCircle(cx - h * 0.12f, cy - h * 0.12f, h * 0.58f, p);
                c.drawLine(cx + h * 0.3f, cy + h * 0.3f, cx + h * 0.85f, cy + h * 0.85f, p);
                break;
            case INFO:
                c.drawCircle(cx, cy, h * 0.85f, p);
                c.drawLine(cx, cy - h * 0.05f, cx, cy + h * 0.4f, p);
                p.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy - h * 0.38f, p.getStrokeWidth() * 0.6f, p);
                break;
            case PENCIL:
                c.drawLine(cx - h * 0.7f, cy + h * 0.7f, cx + h * 0.55f, cy - h * 0.55f, p);
                c.drawLine(cx - h * 0.7f, cy + h * 0.7f, cx - h * 0.72f, cy + h * 0.95f, p);
                c.drawLine(cx + h * 0.35f, cy - h * 0.75f, cx + h * 0.75f, cy - h * 0.35f, p);
                break;
            case CHECK:
                P.reset();
                P.moveTo(cx - h * 0.7f, cy + h * 0.05f);
                P.lineTo(cx - h * 0.2f, cy + h * 0.55f);
                P.lineTo(cx + h * 0.75f, cy - h * 0.55f);
                c.drawPath(P, p);
                break;
            case LIST:
                for (int i = -1; i <= 1; i++) c.drawLine(cx - h * 0.8f, cy + i * h * 0.6f, cx + h * 0.8f, cy + i * h * 0.6f, p);
                break;
            case GRID: {
                float q = h * 0.78f, g = h * 0.1f;
                R.set(cx - q, cy - q, cx - g, cy - g);
                c.drawRoundRect(R, h * 0.2f, h * 0.2f, p);
                R.set(cx + g, cy - q, cx + q, cy - g);
                c.drawRoundRect(R, h * 0.2f, h * 0.2f, p);
                R.set(cx - q, cy + g, cx - g, cy + q);
                c.drawRoundRect(R, h * 0.2f, h * 0.2f, p);
                R.set(cx + g, cy + g, cx + q, cy + q);
                c.drawRoundRect(R, h * 0.2f, h * 0.2f, p);
                break;
            }
            case SHARE:
                P.reset();
                P.moveTo(cx - h * 0.6f, cy - h * 0.1f);
                P.lineTo(cx - h * 0.6f, cy + h * 0.85f);
                P.lineTo(cx + h * 0.6f, cy + h * 0.85f);
                P.lineTo(cx + h * 0.6f, cy - h * 0.1f);
                c.drawPath(P, p);
                c.drawLine(cx, cy + h * 0.35f, cx, cy - h * 0.95f, p);
                c.drawLine(cx, cy - h * 0.95f, cx - h * 0.35f, cy - h * 0.6f, p);
                c.drawLine(cx, cy - h * 0.95f, cx + h * 0.35f, cy - h * 0.6f, p);
                break;
            case HOME:
                P.reset();
                P.moveTo(cx - h * 0.85f, cy);
                P.lineTo(cx, cy - h * 0.8f);
                P.lineTo(cx + h * 0.85f, cy);
                c.drawPath(P, p);
                c.drawRect(cx - h * 0.55f, cy, cx + h * 0.55f, cy + h * 0.8f, p);
                break;
            case TRASH:
                c.drawLine(cx - h * 0.8f, cy - h * 0.55f, cx + h * 0.8f, cy - h * 0.55f, p);
                P.reset();
                P.moveTo(cx - h * 0.55f, cy - h * 0.55f);
                P.lineTo(cx - h * 0.45f, cy + h * 0.85f);
                P.lineTo(cx + h * 0.45f, cy + h * 0.85f);
                P.lineTo(cx + h * 0.55f, cy - h * 0.55f);
                c.drawPath(P, p);
                c.drawLine(cx - h * 0.25f, cy - h * 0.55f, cx - h * 0.25f, cy - h * 0.85f, p);
                c.drawLine(cx + h * 0.25f, cy - h * 0.55f, cx + h * 0.25f, cy - h * 0.85f, p);
                c.drawLine(cx - h * 0.25f, cy - h * 0.85f, cx + h * 0.25f, cy - h * 0.85f, p);
                break;
            case WALLPAPER:
                R.set(cx - h * 0.8f, cy - h * 0.8f, cx + h * 0.8f, cy + h * 0.8f);
                c.drawRoundRect(R, h * 0.25f, h * 0.25f, p);
                P.reset();
                P.moveTo(cx - h * 0.8f, cy + h * 0.45f);
                P.lineTo(cx - h * 0.25f, cy - h * 0.05f);
                P.lineTo(cx + h * 0.15f, cy + h * 0.3f);
                P.lineTo(cx + h * 0.4f, cy + h * 0.05f);
                P.lineTo(cx + h * 0.8f, cy + h * 0.45f);
                c.drawPath(P, p);
                break;
            default:
                break;
        }
        p.setStyle(oldStyle);
        p.setStrokeWidth(oldW);
        p.setStrokeCap(oldCap);
    }
}
