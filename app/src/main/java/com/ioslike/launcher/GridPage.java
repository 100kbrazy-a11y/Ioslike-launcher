package com.ioslike.launcher;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * A cols x rows grid of icons/widgets driven by an ordered list of Items. Items flow first-fit; when the
 * list changes, views glide to their new slots (FLIP animation).
 */
final class GridPage extends ViewGroup {
    interface Factory {
        View create(Item item, GridPage page);
    }

    final int cols;
    int rows;
    float cellW, cellH;
    float padTop;
    boolean labels = true;
    boolean editing;
    boolean touchHole = true;

    Factory factory;
    ArrayList<Item> items = new ArrayList<Item>();
    private final HashMap<Long, View> views = new HashMap<Long, View>();
    private Model.Slots slots = new Model.Slots(0);

    GridPage(Context c, int cols, int rows) {
        super(c);
        this.cols = cols;
        this.rows = rows;
        setClipChildren(false);
        setClipToPadding(false);
        setClickable(true);
        setLongClickable(true);
    }

    void setGrid(int rows, float cellW, float cellH, float padTop) {
        boolean changed = rows != this.rows || cellW != this.cellW || cellH != this.cellH || padTop != this.padTop;
        this.rows = rows;
        this.cellW = cellW;
        this.cellH = cellH;
        this.padTop = padTop;
        if (changed) layoutItems(false);
    }

    /** Points the page at a list (kept by reference) and syncs child views to it. */
    void bind(ArrayList<Item> list, boolean animate) {
        items = list;
        Iterator<Map.Entry<Long, View>> it = views.entrySet().iterator();
        HashMap<Long, Item> live = new HashMap<Long, Item>();
        for (Item i : list) if (i.type != Item.PLACEHOLDER) live.put(i.id, i);
        while (it.hasNext()) {
            Map.Entry<Long, View> e = it.next();
            if (!live.containsKey(e.getKey())) {
                removeView(e.getValue());
                it.remove();
            }
        }
        for (Item i : list) {
            if (i.type == Item.PLACEHOLDER || views.containsKey(i.id)) continue;
            View v = factory.create(i, this);
            if (v == null) continue;
            v.setTag(i);
            views.put(i.id, v);
            addView(v);
            if (v instanceof Editable) ((Editable) v).setEditing(editing);
        }
        layoutItems(animate);
    }

    View viewFor(Item i) {
        return views.get(i.id);
    }

    Iterable<View> allViews() {
        return views.values();
    }

    void setEditing(boolean e) {
        editing = e;
        for (View v : views.values()) if (v instanceof Editable) ((Editable) v).setEditing(e);
    }

    // ------------------------------------------------------------ geometry

    float iconTopOffset() {
        float block = Ui.iconSize + (labels ? Ui.labelBlock() : 0f);
        return (cellH - block) / 2f;
    }

    /** Rectangle (page coords) for an item placed at cell (cx, cy). */
    void rectFor(Item it, int cx, int cy, float[] out) {
        int spx = Math.max(1, Math.min(it.spanX, cols));
        int spy = Math.max(1, Math.min(it.spanY, rows));
        if (it.type == Item.WIDGET) {
            float padX = (cellW - Ui.iconSize) / 2f;
            float t = cy * cellH + iconTopOffset() + padTop;
            out[0] = cx * cellW + padX;
            out[1] = t;
            out[2] = (cx + spx) * cellW - padX;
            out[3] = t + (spy - 1) * cellH + Ui.iconSize;
        } else {
            out[0] = cx * cellW;
            out[1] = cy * cellH + padTop;
            out[2] = out[0] + cellW;
            out[3] = out[1] + cellH;
        }
    }

    /** Rows actually occupied (for scrollable pages such as Today). */
    int usedRows() {
        int r = 0;
        for (int i = 0; i < slots.placed && i < items.size(); i++) {
            r = Math.max(r, slots.y[i] + Math.max(1, items.get(i).spanY));
        }
        return r;
    }

    int[] cellAt(float px, float py) {
        int cx = (int) Math.floor(px / Math.max(1f, cellW));
        int cy = (int) Math.floor((py - padTop) / Math.max(1f, cellH));
        cx = Math.max(0, Math.min(cols - 1, cx));
        cy = Math.max(0, Math.min(rows - 1, cy));
        return new int[]{cx, cy};
    }

    /** Slot (cell x, y) of an item in the current packing, or null. */
    int[] slotOf(Item it) {
        int idx = items.indexOf(it);
        if (idx < 0 || idx >= slots.placed) return null;
        return new int[]{slots.x[idx], slots.y[idx]};
    }

    /** Topmost Editable under the given page-local point, or null. */
    View editableAt(float px, float py) {
        for (int i = getChildCount() - 1; i >= 0; i--) {
            View v = getChildAt(i);
            if (!(v instanceof Editable) || v.getVisibility() != VISIBLE) continue;
            float lx = px - (v.getLeft() + v.getTranslationX());
            float ly = py - (v.getTop() + v.getTranslationY());
            if (((Editable) v).hitBody(lx, ly) || ((Editable) v).hitDelete(lx, ly)) return v;
        }
        return null;
    }

    // ------------------------------------------------------------ layout

    void layoutItems(boolean animate) {
        slots = Model.pack(items, cols, rows);
        float[] r = new float[4];
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            View v = views.get(it.id);
            if (v == null) continue;
            if (i >= slots.placed) {
                v.setVisibility(INVISIBLE);
                continue;
            }
            v.setVisibility(VISIBLE);
            rectFor(it, slots.x[i], slots.y[i], r);
            int l = Math.round(r[0]), t = Math.round(r[1]), rr = Math.round(r[2]), b = Math.round(r[3]);
            float oldX = v.getLeft() + v.getTranslationX();
            float oldY = v.getTop() + v.getTranslationY();
            boolean first = v.getWidth() == 0 && v.getHeight() == 0;
            v.measure(MeasureSpec.makeMeasureSpec(rr - l, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(b - t, MeasureSpec.EXACTLY));
            v.layout(l, t, rr, b);
            if (animate && !first && (Math.abs(oldX - l) > 1 || Math.abs(oldY - t) > 1)) {
                v.setTranslationX(oldX - l);
                v.setTranslationY(oldY - t);
                v.animate().translationX(0f).translationY(0f).setDuration(320).setInterpolator(Ui.EASE).start();
            } else if (!animate) {
                v.animate().cancel();
                v.setTranslationX(0f);
                v.setTranslationY(0f);
            }
        }
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        setMeasuredDimension(MeasureSpec.getSize(wSpec), MeasureSpec.getSize(hSpec));
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        // children are positioned by layoutItems(); re-apply (without animation) after a parent layout pass
        float[] rr = new float[4];
        for (int i = 0; i < items.size() && i < slots.placed; i++) {
            Item it = items.get(i);
            View v = views.get(it.id);
            if (v == null) continue;
            rectFor(it, slots.x[i], slots.y[i], rr);
            int vl = Math.round(rr[0]), vt = Math.round(rr[1]), vr = Math.round(rr[2]), vb = Math.round(rr[3]);
            if (v.getWidth() != vr - vl || v.getHeight() != vb - vt) {
                v.measure(MeasureSpec.makeMeasureSpec(vr - vl, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(vb - vt, MeasureSpec.EXACTLY));
            }
            v.layout(vl, vt, vr, vb);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        // swallow so long-press on the empty background works; clicks on empty space do nothing
        return super.onTouchEvent(e);
    }
}
