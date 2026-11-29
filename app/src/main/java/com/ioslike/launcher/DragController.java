package com.ioslike.launcher;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.ArrayList;

/**
 * Drag and drop for icons, folders and widgets. A placeholder Item sits in the list where the dragged thing
 * will land; the other items glide around it (GridPage FLIP animation). Hovering over an icon for a moment
 * merges into a folder, holding at the screen edge flips pages, and leaving an open folder pulls the icon out.
 */
final class DragController {
    static final int Z_HOME = 0, Z_DOCK = 1, Z_TODAY = 2, Z_FOLDER = 3;
    private static final int REORDER_MS = 150, MERGE_MS = 450, EDGE_MS = 650, OUT_MS = 450;

    private final HomeLayout h;
    boolean active, busy;
    private Item item, ph;
    private GridPage curPage;
    private ArrayList<Item> curList;
    private int zone;
    private ImageView ghost;
    private float offX, offY, gw, gh, fx, fy;

    // merge
    private Item mergeTarget;
    private IconView mergeView;
    private boolean merging;

    // pending reorder
    private String pendKey = "";
    private Item pendHov;
    private boolean pendAfter, pendEnd;
    private int edgeDir;

    private final Runnable reorderTask = new Runnable() {
        @Override
        public void run() {
            doReorder();
        }
    };
    private final Runnable mergeTask = new Runnable() {
        @Override
        public void run() {
            if (mergeTarget != null && mergeView != null) {
                merging = true;
                mergeView.setHover(true);
                Ui.haptic(h);
            }
        }
    };
    private final Runnable outTask = new Runnable() {
        @Override
        public void run() {
            leaveFolder();
        }
    };
    private final Runnable edgeTask = new Runnable() {
        @Override
        public void run() {
            int d = edgeDir;
            edgeDir = 0;
            flip(d);
            if (active) edge(fx, fy);
        }
    };

    DragController(HomeLayout h) {
        this.h = h;
    }

    private int zoneOf(GridPage p) {
        if (p == h.dockPage) return Z_DOCK;
        if (p == h.today.grid) return Z_TODAY;
        if (h.homePages.contains(p)) return Z_HOME;
        return Z_FOLDER;
    }

    // ------------------------------------------------------------ lifecycle

    void start(HomeLayout.Target t, float x, float y) {
        if (active || busy || t == null) return;
        item = t.item;
        curPage = t.page;
        curList = t.page.items;
        zone = zoneOf(curPage);
        View v = t.view;
        float[] o = Views.originIn(v, h);
        gw = Math.max(1, v.getWidth());
        gh = Math.max(1, v.getHeight());
        Bitmap b = Ui.snapshot(v);
        ghost = new ImageView(h.getContext());
        ghost.setImageBitmap(b);
        ghost.setScaleType(ImageView.ScaleType.FIT_XY);
        h.dragLayer.addView(ghost, new FrameLayout.LayoutParams((int) gw, (int) gh));
        ghost.setX(o[0]);
        ghost.setY(o[1]);
        ghost.animate().scaleX(1.12f).scaleY(1.12f).setDuration(220).setInterpolator(Ui.SPRING).start();
        offX = x - o[0];
        offY = y - o[1];
        ph = Item.placeholder(item);
        int idx = curList.indexOf(item);
        if (idx >= 0) curList.set(idx, ph);
        else curList.add(ph);
        curPage.bind(curList, false);
        merging = false;
        mergeTarget = null;
        pendKey = "";
        edgeDir = 0;
        fx = x;
        fy = y;
        active = true;
        Ui.haptic(h);
    }

    void move(float x, float y) {
        if (!active) return;
        fx = x;
        fy = y;
        ghost.setX(x - offX);
        ghost.setY(y - offY);
        evaluate(x, y);
    }

    private void cancelPending() {
        Ui.H.removeCallbacks(reorderTask);
        Ui.H.removeCallbacks(mergeTask);
        Ui.H.removeCallbacks(outTask);
        Ui.H.removeCallbacks(edgeTask);
        pendKey = "";
        edgeDir = 0;
        endMerge();
    }

    void cancelNow() {
        if (active) drop();
    }

    // ------------------------------------------------------------ hover logic

    private void evaluate(float x, float y) {
        float gcx = x - offX + gw / 2f, gcy = y - offY + gh / 2f;
        edge(x, y);
        GridPage target;
        if (zone == Z_FOLDER) {
            FolderOverlay f = h.openFolderOverlay();
            if (f == null) return;
            RectF pr = f.panelRect();
            float m = Ui.dp(10);
            boolean outside = x < pr.left - m || x > pr.right + m || y < pr.top - m || y > pr.bottom + m;
            if (outside) {
                if (!pendOut) {
                    pendOut = true;
                    Ui.H.postDelayed(outTask, OUT_MS);
                }
            } else if (pendOut) {
                pendOut = false;
                Ui.H.removeCallbacks(outTask);
            }
            target = f.currentPage();
        } else {
            pendOut = false;
            boolean inDock = h.inDock(x, y);
            if (inDock) {
                target = dockAcceptable() ? h.dockPage : null;
            } else {
                GridPage g = h.gridOfCurrent();
                if (g == h.today.grid && item.type != Item.WIDGET) g = null;
                target = g;
            }
        }
        if (target == null) {
            Ui.H.removeCallbacks(reorderTask);
            pendKey = "";
            endMerge();
            return;
        }
        if (target != curPage) transfer(target);
        hover(target, gcx, gcy);
    }

    private boolean pendOut;

    private boolean dockAcceptable() {
        if (item.type == Item.WIDGET) return false;
        if (zone == Z_DOCK) return true;
        int n = 0;
        for (Item i : h.dockPage.items) if (i.type != Item.PLACEHOLDER) n++;
        return n < Model.DOCK_MAX;
    }

    private void transfer(GridPage target) {
        GridPage old = curPage;
        curList.remove(ph);
        old.bind(old.items, true);
        curPage = target;
        curList = target.items;
        zone = zoneOf(target);
        curList.add(ph);
        endMerge();
        Ui.H.removeCallbacks(reorderTask);
        pendKey = "";
        settle(true);
    }

    private void hover(GridPage target, float gcx, float gcy) {
        // while the pager/folder is mid-scroll the cell geometry is moving: wait
        if (zone == Z_FOLDER) {
            FolderOverlay f = h.openFolderOverlay();
            if (f != null && Math.abs(f.pager.position() - f.pager.current()) > 0.02f) return;
        } else if (zone != Z_DOCK && Math.abs(h.pager.position() - h.pager.current()) > 0.02f) {
            return;
        }
        float[] o = Views.originIn(target, h);
        int[] cell = target.cellAt(gcx - o[0], gcy - o[1]);
        ArrayList<Item> list = target.items;
        Item hov = null;
        for (Item it : list) {
            int[] s = target.slotOf(it);
            if (s == null) continue;
            int sx = Math.max(1, Math.min(it.spanX, target.cols));
            int sy = Math.max(1, Math.min(it.spanY, target.rows));
            if (cell[0] >= s[0] && cell[0] < s[0] + sx && cell[1] >= s[1] && cell[1] < s[1] + sy) {
                hov = it;
                break;
            }
        }
        if (hov == ph) {
            Ui.H.removeCallbacks(reorderTask);
            pendKey = "";
            endMerge();
            return;
        }
        if (hov == null) {
            endMerge();
            if (list.indexOf(ph) != list.size() - 1) scheduleReorder(null, false, true);
            else {
                Ui.H.removeCallbacks(reorderTask);
                pendKey = "";
            }
            return;
        }
        if (canMerge(hov)) {
            View hv = target.viewFor(hov);
            if (hv instanceof IconView) {
                IconView iv = (IconView) hv;
                float[] ho = Views.originIn(iv, h);
                float cx = ho[0] + iv.getWidth() / 2f, cy = ho[1] + iv.iconTop() + Ui.iconSize / 2f;
                if (Math.hypot(gcx - cx, gcy - cy) < Ui.iconSize * 0.42f) {
                    startMerge(hov, iv);
                    return;
                }
            }
        }
        endMerge();
        View hv = target.viewFor(hov);
        if (hv == null) return;
        float[] ho = Views.originIn(hv, h);
        float hcx = ho[0] + hv.getWidth() / 2f, hcy = ho[1] + hv.getHeight() / 2f;
        boolean after = hov.type == Item.WIDGET ? gcy > hcy : gcx > hcx;
        scheduleReorder(hov, after, false);
    }

    private boolean canMerge(Item hov) {
        if (zone == Z_TODAY || zone == Z_FOLDER) return false;
        if (item.type != Item.APP) return false;
        return hov.type == Item.APP || (hov.type == Item.FOLDER && hov.kids.size() < 27);
    }

    private void startMerge(Item hov, IconView iv) {
        if (mergeTarget == hov) return;
        endMerge();
        Ui.H.removeCallbacks(reorderTask);
        pendKey = "";
        mergeTarget = hov;
        mergeView = iv;
        Ui.H.postDelayed(mergeTask, MERGE_MS);
    }

    private void endMerge() {
        Ui.H.removeCallbacks(mergeTask);
        if (mergeView != null && merging) mergeView.setHover(false);
        mergeTarget = null;
        mergeView = null;
        merging = false;
    }

    private void scheduleReorder(Item hov, boolean after, boolean end) {
        String key = (hov == null ? 0 : hov.id) + ":" + after + ":" + end;
        if (key.equals(pendKey)) return;
        Ui.H.removeCallbacks(reorderTask);
        pendKey = key;
        pendHov = hov;
        pendAfter = after;
        pendEnd = end;
        Ui.H.postDelayed(reorderTask, REORDER_MS);
    }

    private void doReorder() {
        if (!active || ph == null) return;
        pendKey = "";
        curList.remove(ph);
        int idx;
        if (pendEnd || pendHov == null) {
            idx = curList.size();
        } else {
            int hi = curList.indexOf(pendHov);
            idx = hi < 0 ? curList.size() : (pendAfter ? hi + 1 : hi);
        }
        curList.add(idx, ph);
        settle(true);
    }

    /** Re-packs after the lists changed, and re-finds the page/list that holds the placeholder. */
    private void settle(boolean animate) {
        if (zone == Z_FOLDER) {
            FolderOverlay f = h.openFolderOverlay();
            if (f == null) return;
            f.relayout(animate);
            for (int i = 0; i < f.fpages.size(); i++) {
                if (f.fpages.get(i).contains(ph)) {
                    curList = f.fpages.get(i);
                    curPage = f.gpages.get(Math.min(i, f.gpages.size() - 1));
                }
            }
            return;
        }
        Model m = h.model;
        Model.cascade(m.pages, Model.COLS, m.rows);
        if (m.pages.size() != h.homePages.size()) h.rebuildPages(h.pager.current());
        h.bindAll(animate);
        for (int i = 0; i < m.pages.size(); i++) {
            if (m.pages.get(i).contains(ph)) {
                curList = m.pages.get(i);
                curPage = h.homePages.get(i);
                zone = Z_HOME;
                return;
            }
        }
        if (m.dock.contains(ph)) {
            curList = m.dock;
            curPage = h.dockPage;
            zone = Z_DOCK;
        } else if (m.today.contains(ph)) {
            curList = m.today;
            curPage = h.today.grid;
            zone = Z_TODAY;
        }
    }

    // ------------------------------------------------------------ edge flipping

    private void edge(float x, float y) {
        int dir = 0;
        if (zone == Z_FOLDER) {
            FolderOverlay f = h.openFolderOverlay();
            if (f != null) {
                RectF pr = f.panelRect();
                if (x < pr.left + Ui.dp(26)) dir = -1;
                else if (x > pr.right - Ui.dp(26)) dir = 1;
            }
        } else if (zone != Z_DOCK || true) {
            if (x < Ui.dp(28)) dir = -1;
            else if (x > h.getWidth() - Ui.dp(28)) dir = 1;
        }
        if (dir == edgeDir) return;
        Ui.H.removeCallbacks(edgeTask);
        edgeDir = dir;
        if (dir != 0) Ui.H.postDelayed(edgeTask, EDGE_MS);
    }

    private void flip(int dir) {
        if (dir == 0) return;
        if (zone == Z_FOLDER) {
            FolderOverlay f = h.openFolderOverlay();
            if (f == null) return;
            int t = f.pager.current() + dir;
            if (t < 0 || t >= f.gpages.size()) return;
            f.pager.scrollToPage(t, true);
            return;
        }
        int cur = h.pager.current();
        int n = h.homePages.size();
        int tgt = cur + dir;
        if (tgt < 0) return;
        if (tgt == 0 && item.type != Item.WIDGET) return;
        if (tgt > n) {
            if (dir > 0 && cur == n) {
                ArrayList<Item> last = h.model.pages.get(n - 1);
                int real = 0;
                for (Item i : last) if (i.type != Item.PLACEHOLDER) real++;
                if (real == 0) return;
                h.model.pages.add(new ArrayList<Item>());
                h.rebuildPages(cur);
            } else {
                return;
            }
        }
        if (tgt > h.homePages.size()) return;
        h.pager.scrollToPage(tgt, true);
        Ui.haptic(h);
    }

    // ------------------------------------------------------------ leaving a folder

    private void leaveFolder() {
        pendOut = false;
        if (!active || zone != Z_FOLDER) return;
        FolderOverlay f = h.openFolderOverlay();
        if (f == null) return;
        curList.remove(ph);
        f.relayout(false);
        f.flatten();
        h.dismissOverlayNow(f);
        GridPage g = h.gridOfCurrent();
        if (g == null || g == h.today.grid) g = h.currentHomePage();
        curPage = g;
        curList = g.items;
        zone = Z_HOME;
        curList.add(ph);
        settle(true);
        Ui.haptic(h);
    }

    // ------------------------------------------------------------ drop

    void drop() {
        if (!active) return;
        boolean doMerge = merging && mergeTarget != null && mergeView != null;
        Ui.H.removeCallbacks(reorderTask);
        Ui.H.removeCallbacks(outTask);
        Ui.H.removeCallbacks(edgeTask);
        pendOut = false;
        active = false;
        busy = true;
        final ImageView g = ghost;
        if (doMerge) {
            finishMerge(g);
            return;
        }
        endMerge();
        int[] s = curPage.slotOf(ph);
        final ArrayList<Item> list = curList;
        Runnable end = new Runnable() {
            @Override
            public void run() {
                int idx = list.indexOf(ph);
                if (idx >= 0) list.set(idx, item);
                else list.add(item);
                h.dragLayer.removeView(g);
                ghost = null;
                afterDrop();
            }
        };
        if (s == null) {
            end.run();
            return;
        }
        float[] r = new float[4];
        curPage.rectFor(ph, s[0], s[1], r);
        float[] o = Views.originIn(curPage, h);
        float tw = r[2] - r[0], th = r[3] - r[1];
        float cx = o[0] + r[0] + tw / 2f, cy = o[1] + r[1] + th / 2f;
        g.animate().x(cx - gw / 2f).y(cy - gh / 2f).scaleX(tw / gw).scaleY(th / gh)
                .setDuration(300).setInterpolator(Ui.SPRING).withEndAction(end).start();
    }

    private void finishMerge(final ImageView g) {
        final Item tgt = mergeTarget;
        IconView tv = mergeView;
        float[] ho = Views.originIn(tv, h);
        float tcx = ho[0] + tv.getWidth() / 2f, tcy = ho[1] + tv.iconTop() + Ui.iconSize / 2f;
        tv.setHover(false);
        mergeTarget = null;
        mergeView = null;
        merging = false;
        curList.remove(ph);
        if (tgt.type == Item.APP) {
            Item f = Item.folder(Apps.folderNameFor(tgt, item));
            f.kids.add(tgt);
            f.kids.add(item);
            int idx = curList.indexOf(tgt);
            if (idx >= 0) curList.set(idx, f);
        } else {
            tgt.kids.add(item);
        }
        h.relayoutModel(false);
        g.animate().x(tcx - gw / 2f).y(tcy - gh / 2f).scaleX(0.4f).scaleY(0.4f).alpha(0f)
                .setDuration(260).setInterpolator(Ui.EASE).withEndAction(new Runnable() {
                    @Override
                    public void run() {
                        h.dragLayer.removeView(g);
                        ghost = null;
                        h.refreshIcon(tgt);
                        afterDrop();
                    }
                }).start();
    }

    private void afterDrop() {
        FolderOverlay f = zone == Z_FOLDER ? h.openFolderOverlay() : null;
        if (f != null) {
            f.relayout(false);
            f.flatten();
        } else {
            h.relayoutModel(false);
        }
        h.model.commit();
        h.updateUndo();
        h.refreshBadges();
        ph = null;
        item = null;
        busy = false;
    }
}
