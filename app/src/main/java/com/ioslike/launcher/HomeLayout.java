package com.ioslike.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * The whole launcher screen. Layers, bottom to top (the same arrangement Strata uses for its glass):
 *   backdrop      wallpaper copy + scrim + pager pages        <- the glass samples exactly this layer
 *   glassLayer    one real LiquidGlassView per floating control
 *   controls      dock, page dots, edit buttons (they draw no background of their own)
 *   overlayLayer  folder / context menu / sheets / search
 *   dragLayer     the icon being dragged
 */
final class HomeLayout extends FrameLayout implements Pager.Listener {
    static final class Target {
        View view;
        GridPage page;
        Item item;
    }

    final HomeActivity act;
    final Model model;
    final GlassHost glass;

    final FrameLayout backdrop, glassLayer, controls, overlayLayer, dragLayer;
    final WallpaperView wall;
    final View scrim;
    final Pager pager;
    final ArrayList<GridPage> homePages = new ArrayList<GridPage>();
    final GridPage dockPage;
    final FrameLayout dockBox;
    final TodayView today;
    final LibraryView library;
    final DotsView dots;
    final FrameLayout dotsBox;
    final GlassButton btnAdd, btnUndo, btnRedo, btnDone;
    final ArrayList<OverlayView> overlays = new ArrayList<OverlayView>();
    final HashSet<OverlayView> dismissing = new HashSet<OverlayView>();
    final DragController drag;

    int insetTop, insetBottom;
    boolean edit;
    float cellW, cellH, gridTop, dockTop, dotsTop;
    int dockH;

    private float pageBlur, fxAmt, launchAmt;
    private ValueAnimator fxAnim, launchAnim;
    private boolean launched;
    private int rowsApplied = -1;
    private int lastW, lastH;

    // touch state
    private float downX, downY;
    private Target downTarget;
    private boolean lpFired, tapOK, pulling, downOnGrid;
    private float pullStartY;
    private SpotlightView pullSpot;
    private final int slop;
    private final Runnable lpTask = new Runnable() {
        @Override
        public void run() {
            lpFired = true;
            onLongPress();
        }
    };

    final GridPage.Factory factory = new GridPage.Factory() {
        @Override
        public View create(Item item, GridPage page) {
            Context c = getContext();
            if (item.type == Item.WIDGET) {
                View content = item.kind >= Item.W_ANDROID ? act.createWidgetView(item) : new BuiltinWidgetView(c, HomeLayout.this, item);
                return new WidgetSlot(c, item, content);
            }
            IconView iv = new IconView(c, item, page == dockPage);
            iv.setBadge(badgeFor(item));
            return iv;
        }
    };

    HomeLayout(HomeActivity act, Model model) {
        super(act);
        this.act = act;
        this.model = model;
        Context c = act;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setClipChildren(false);

        backdrop = new FrameLayout(c);
        wall = new WallpaperView(c);
        backdrop.addView(wall, new LayoutParams(-1, -1));
        scrim = new View(c);
        scrim.setBackgroundColor(Color.BLACK);
        backdrop.addView(scrim, new LayoutParams(-1, -1));
        pager = new Pager(c);
        pager.listener = this;
        backdrop.addView(pager, new LayoutParams(-1, -1));
        addView(backdrop, new LayoutParams(-1, -1));

        glassLayer = new FrameLayout(c);
        glassLayer.setClipChildren(false);
        addView(glassLayer, new LayoutParams(-1, -1));

        controls = new FrameLayout(c);
        controls.setClipChildren(false);
        addView(controls, new LayoutParams(-1, -1));

        overlayLayer = new FrameLayout(c);
        addView(overlayLayer, new LayoutParams(-1, -1));
        dragLayer = new FrameLayout(c);
        dragLayer.setClipChildren(false);
        addView(dragLayer, new LayoutParams(-1, -1));

        glass = new GlassHost(c, this, glassLayer, backdrop);

        // pages
        today = new TodayView(c, this);
        library = new LibraryView(c, this);
        dockPage = new GridPage(c, Model.DOCK_MAX, 1);
        dockPage.factory = factory;
        dockPage.labels = false;

        dockBox = new FrameLayout(c);
        dockBox.setClipChildren(false);
        dockBox.addView(dockPage, new LayoutParams(-1, -1));
        controls.addView(dockBox, new LayoutParams(10, 10));
        glass.add(dockBox, 34, GlassHost.DEFAULT_TINT, 10);

        dotsBox = new FrameLayout(c);
        dots = new DotsView(c);
        dotsBox.addView(dots, new LayoutParams(-1, -1));
        controls.addView(dotsBox, new LayoutParams(10, 10));
        glass.add(dotsBox, 14, GlassHost.DEFAULT_TINT, 10);

        btnAdd = chromeButton(Glyphs.PLUS, null, 40, 0);
        btnUndo = chromeButton(Glyphs.UNDO, null, 40, 0);
        btnRedo = chromeButton(Glyphs.REDO, null, 40, 0);
        btnDone = chromeButton(-1, "Done", 84, 1);
        btnAdd.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                openWidgetPicker(pager.current() == 0);
            }
        });
        btnUndo.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (HomeLayout.this.model.undo()) afterUndoRedo();
            }
        });
        btnRedo.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (HomeLayout.this.model.redo()) afterUndoRedo();
            }
        });
        btnDone.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                exitEdit();
            }
        });

        drag = new DragController(this);
        NotifListener.changed = new Runnable() {
            @Override
            public void run() {
                refreshBadges();
            }
        };
    }

    private GlassButton chromeButton(int glyph, String text, int widthDp, int z) {
        GlassButton b = new GlassButton(getContext());
        if (glyph >= 0) b.glyph(glyph);
        if (text != null) b.text(text);
        b.setAlpha(0f);
        b.setVisibility(INVISIBLE);
        controls.addView(b, new LayoutParams(Ui.dp(widthDp), Ui.dp(40)));
        glass.add(b, 20, GlassHost.DEFAULT_TINT, 12);
        return b;
    }

    // ------------------------------------------------------------ metrics and pages

    void setInsets(int top, int bottom) {
        insetTop = top;
        insetBottom = bottom;
        applyMetrics();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w != lastW || h != lastH) {
            lastW = w;
            lastH = h;
            applyMetrics();
        }
    }

    void applyMetrics() {
        int W = getWidth(), H = getHeight();
        if (W <= 0 || H <= 0) return;
        Ui.updateMetrics();
        int bottom = Math.max(insetBottom, Ui.dp(10));
        dockH = Math.round(Ui.iconSize + Ui.dp(26));
        int dm = Ui.dp(10);
        dockTop = H - bottom - dockH;
        int dotsH = Ui.dp(26);
        dotsTop = dockTop - Ui.dp(12) - dotsH;
        gridTop = insetTop + Ui.dp(6);
        float minCell = Ui.iconSize + Ui.labelBlock() + Ui.dp(12);
        float avail = dotsTop - gridTop - Ui.dp(6);
        int rows = 6;
        while (rows > 4 && avail / rows < minCell) rows--;
        cellW = W / (float) Model.COLS;
        cellH = Math.min(avail / rows, minCell * 1.5f);

        LayoutParams dl = (LayoutParams) dockBox.getLayoutParams();
        dl.width = W - 2 * dm;
        dl.height = dockH;
        dl.leftMargin = dm;
        dl.topMargin = Math.round(dockTop);
        dockBox.setLayoutParams(dl);
        dockPage.setGrid(1, (W - 2 * dm) / (float) Model.DOCK_MAX, dockH, 0f);

        if (rows != rowsApplied) {
            rowsApplied = rows;
            model.rows = rows;
            model.normalize();
        }
        rebuildPages(Math.max(1, pager.current()));
        for (GridPage g : homePages) g.setGrid(rows, cellW, cellH, gridTop);
        today.setMetrics(cellW, cellH, insetTop);
        bindAll(false);
        layoutDots();

        int top = insetTop + Ui.dp(8);
        place(btnAdd, Ui.dp(16), top, Gravity.LEFT);
        place(btnUndo, Ui.dp(64), top, Gravity.LEFT);
        place(btnRedo, Ui.dp(112), top, Gravity.LEFT);
        place(btnDone, Ui.dp(16), top, Gravity.RIGHT);
        library.refresh();
        applyFx();
    }

    private void place(View v, int margin, int top, int grav) {
        LayoutParams lp = (LayoutParams) v.getLayoutParams();
        lp.gravity = grav | Gravity.TOP;
        if (grav == Gravity.RIGHT) lp.rightMargin = margin;
        else lp.leftMargin = margin;
        lp.topMargin = top;
        v.setLayoutParams(lp);
    }

    private void layoutDots() {
        int n = pager.pages.size();
        int w = Math.max(Ui.dp(64), n * Ui.dp(15) + Ui.dp(30));
        LayoutParams lp = (LayoutParams) dotsBox.getLayoutParams();
        lp.width = w;
        lp.height = Ui.dp(26);
        lp.leftMargin = (getWidth() - w) / 2;
        lp.topMargin = Math.round(dotsTop);
        dotsBox.setLayoutParams(lp);
        dots.set(n, pager.position(), 0, n - 1);
    }

    private GridPage newHomePage() {
        GridPage g = new GridPage(getContext(), Model.COLS, model.rows);
        g.factory = factory;
        g.setGrid(model.rows, cellW, cellH, gridTop);
        g.setEditing(edit);
        return g;
    }

    /** Makes the pager match the model: [Today] [home pages...] [App Library]. */
    void rebuildPages(int keep) {
        boolean same = homePages.size() == model.pages.size() && pager.pages.size() == homePages.size() + 2;
        if (same) return;
        while (homePages.size() < model.pages.size()) homePages.add(newHomePage());
        while (homePages.size() > model.pages.size()) homePages.remove(homePages.size() - 1);
        ArrayList<View> v = new ArrayList<View>();
        v.add(today);
        v.addAll(homePages);
        v.add(library);
        pager.minPage = 0;
        pager.setPages(v, Math.max(0, Math.min(keep, v.size() - 1)));
        pager.setBounds(0, v.size() - 1);
        layoutDots();
    }

    /** Re-syncs every page's views with the model lists. */
    void bindAll(boolean animate) {
        for (int i = 0; i < homePages.size() && i < model.pages.size(); i++) homePages.get(i).bind(model.pages.get(i), animate);
        dockPage.bind(model.dock, animate);
        today.bind(model.today, animate);
    }

    /** Called after anything changed the item lists: re-pack, drop empty pages, re-bind. */
    void relayoutModel(boolean animate) {
        model.normalize();
        int keep = pager.current();
        if (!edit) model.pruneEmptyPages();
        rebuildPages(keep);
        bindAll(animate);
        layoutDots();
    }

    GridPage currentHomePage() {
        int i = Math.max(1, Math.min(homePages.size(), pager.current()));
        return homePages.get(i - 1);
    }

    /** The grid under the pager's current page (null on the App Library). */
    GridPage gridOfCurrent() {
        int i = pager.current();
        if (i == 0) return today.grid;
        if (i >= 1 && i <= homePages.size()) return homePages.get(i - 1);
        return null;
    }

    GridPage pageUnder(float x, float y) {
        for (int i = 0; i < pager.pages.size(); i++) {
            View p = pager.pages.get(i);
            float[] o = Views.originIn(p, this);
            if (x >= o[0] && x < o[0] + p.getWidth()) {
                if (p == today) return today.grid;
                if (p instanceof GridPage) return (GridPage) p;
                return null;
            }
        }
        return null;
    }

    boolean inDock(float x, float y) {
        float[] o = Views.originIn(dockBox, this);
        return x >= o[0] - Ui.dp(6) && x <= o[0] + dockBox.getWidth() + Ui.dp(6) && y >= o[1] - Ui.dp(10)
                && y <= o[1] + dockBox.getHeight() + Ui.dp(10);
    }

    // ------------------------------------------------------------ pager callbacks and visual state

    @Override
    public void onScrolled(float pos) {
        int n = pager.pages.size();
        dots.set(n, pos, 0, n - 1);
        float par = Ui.clamp((pos - 1f) / Math.max(1f, n - 3f), 0f, 1f);
        wall.setParallax(par);
        float b = pos < 1f ? 1f - pos : (pos > n - 2f ? pos - (n - 2f) : 0f);
        pageBlur = Ui.clamp(b, 0f, 1f);
        dockBox.setAlpha(pos > n - 2f ? 1f - Ui.clamp(pos - (n - 2f), 0f, 1f) : 1f);
        applyFx();
    }

    @Override
    public void onSettled(int index) {
        if (index != pager.pages.size() - 1) library.closeList();
    }

    void applyFx() {
        float blur = Math.max(pageBlur, fxAmt * 0.85f);
        wall.setBlur(blur);
        boolean dark = Prefs.effective(getContext()) == Prefs.DARK;
        float a = (dark ? 0.30f : 0.07f) + 0.26f * blur + (edit ? 0.05f : 0f);
        scrim.setAlpha(Ui.clamp(a, 0f, 0.7f));
        float vis = 1f - launchAmt;
        controls.setAlpha(Ui.clamp(1f - fxAmt, 0f, 1f) * vis);
        pager.setAlpha((1f - 0.55f * fxAmt) * vis);
        float sc = 1f + 0.14f * launchAmt;
        pager.setScaleX(sc);
        pager.setScaleY(sc);
        controls.setScaleX(sc);
        controls.setScaleY(sc);
    }

    private void animateFx() {
        float to = overlays.isEmpty() ? 0f : 1f;
        if (fxAnim != null) fxAnim.cancel();
        fxAnim = ValueAnimator.ofFloat(fxAmt, to);
        fxAnim.setDuration(280);
        fxAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                fxAmt = (Float) a.getAnimatedValue();
                applyFx();
            }
        });
        fxAnim.start();
    }

    void onWallpaperChanged() {
        wall.invalidate();
        applyFx();
        glass.restyle();
    }

    /** Appearance changed (style, hue, icon size): redraw everything. */
    void restyleAll() {
        Icons.clear();
        Ui.updateMetrics();
        applyMetrics();
        for (GridPage g : homePages) invalidateTree(g);
        invalidateTree(dockPage);
        invalidateTree(today);
        library.refresh();
        applyFx();
        glass.restyle();
        invalidate();
    }

    private void invalidateTree(View v) {
        v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) invalidateTree(g.getChildAt(i));
        }
    }

    // ------------------------------------------------------------ edit mode

    void enterEdit() {
        if (edit) return;
        edit = true;
        model.resetHistory();
        setEditingAll(true);
        showChrome(true);
        updateUndo();
        applyFx();
    }

    void exitEdit() {
        if (!edit) return;
        drag.cancelNow();
        edit = false;
        setEditingAll(false);
        showChrome(false);
        relayoutModel(true);
        for (OverlayView o : new ArrayList<OverlayView>(overlays)) {
            if (o instanceof FolderOverlay) ((FolderOverlay) o).flatten();
        }
        model.commit();
        library.refresh();
        applyFx();
    }

    private void setEditingAll(boolean e) {
        for (GridPage g : homePages) g.setEditing(e);
        dockPage.setEditing(e);
        today.grid.setEditing(e);
        for (OverlayView o : overlays) if (o instanceof FolderOverlay) ((FolderOverlay) o).setEditing(e);
    }

    private void showChrome(boolean on) {
        View[] bs = {btnAdd, btnUndo, btnRedo, btnDone};
        for (int i = 0; i < bs.length; i++) {
            final View b = bs[i];
            b.animate().cancel();
            if (on) {
                b.setVisibility(VISIBLE);
                b.setTranslationY(-Ui.dp(14));
                b.animate().alpha(1f).translationY(0f).setStartDelay(i * 30L).setDuration(380).setInterpolator(Ui.SPRING).setListener(null).start();
            } else {
                b.animate().alpha(0f).translationY(-Ui.dp(10)).setStartDelay(0).setDuration(200).setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator a) {
                        if (!edit) b.setVisibility(INVISIBLE);
                    }
                }).start();
            }
        }
    }

    void updateUndo() {
        btnUndo.setEnabled(model.canUndo());
        btnRedo.setEnabled(model.canRedo());
    }

    private void afterUndoRedo() {
        for (OverlayView o : new ArrayList<OverlayView>(overlays)) if (o instanceof FolderOverlay) dismissOverlayNow(o);
        rowsApplied = model.rows;
        model.normalize();
        rebuildPages(pager.current());
        bindAll(false);
        updateUndo();
        library.refresh();
    }

    // ------------------------------------------------------------ overlays

    void addOverlay(OverlayView o) {
        overlayLayer.addView(o, new LayoutParams(-1, -1));
        overlays.add(o);
        o.animateIn();
        animateFx();
    }

    void dismissOverlay(final OverlayView o) {
        if (!overlays.contains(o) || !dismissing.add(o)) return;
        o.animateOut(new Runnable() {
            @Override
            public void run() {
                dismissOverlayNow(o);
            }
        });
    }

    void dismissOverlayNow(OverlayView o) {
        if (o == null || !overlays.contains(o)) return;
        overlays.remove(o);
        dismissing.remove(o);
        o.animate().cancel();
        overlayLayer.removeView(o);
        o.onRemoved();
        animateFx();
    }

    void dismissAllOverlays() {
        for (OverlayView o : new ArrayList<OverlayView>(overlays)) dismissOverlayNow(o);
    }

    FolderOverlay openFolderOverlay() {
        for (int i = overlays.size() - 1; i >= 0; i--) if (overlays.get(i) instanceof FolderOverlay) return (FolderOverlay) overlays.get(i);
        return null;
    }

    private View openedFolderSrc;

    void openFolder(Item folder, View src) {
        if (!overlays.isEmpty()) return;
        float[] o = Views.originIn(src, this);
        float il = src instanceof IconView ? ((IconView) src).iconLeft() : 0f;
        float it = src instanceof IconView ? ((IconView) src).iconTop() : 0f;
        RectF r = new RectF(o[0] + il, o[1] + it, o[0] + il + Ui.iconSize, o[1] + it + Ui.iconSize);
        FolderOverlay f = new FolderOverlay(this, folder, r, false);
        f.setEditing(edit);
        openedFolderSrc = src;
        src.setAlpha(0f);
        addOverlay(f);
    }

    void openCategory(String title, List<AppInfo> apps, View src) {
        if (!overlays.isEmpty()) return;
        Item f = Item.folder(title);
        for (AppInfo a : apps) f.kids.add(Item.app(a));
        float[] o = Views.originIn(src, this);
        float cx = o[0] + src.getWidth() / 2f, cy = o[1] + src.getHeight() / 2f - Ui.dp(10);
        RectF r = new RectF(cx - Ui.dp(30), cy - Ui.dp(30), cx + Ui.dp(30), cy + Ui.dp(30));
        addOverlay(new FolderOverlay(this, f, r, true));
    }

    void folderClosed(FolderOverlay f) {
        if (openedFolderSrc != null) {
            openedFolderSrc.setAlpha(1f);
            openedFolderSrc = null;
        }
        if (f.readOnly) return;
        if (f.folder.kids.isEmpty()) model.remove(f.folder);
        model.commit();
        relayoutModel(false);
        refreshIcon(f.folder);
        updateUndo();
    }

    void refreshIcon(Item it) {
        for (GridPage g : homePages) {
            View v = g.viewFor(it);
            if (v != null) v.invalidate();
        }
        View v = dockPage.viewFor(it);
        if (v != null) v.invalidate();
    }

    void openSpotlight() {
        if (!overlays.isEmpty()) return;
        SpotlightView s = new SpotlightView(this);
        s.progress(0f);
        s.setAlpha(0f);
        addOverlay(s);
    }

    void openWidgetPicker(boolean toToday) {
        if (!overlays.isEmpty()) return;
        addOverlay(Sheets.widgetPicker(this, toToday));
    }

    /** Adds a freshly created widget to Today or to the home page being shown. */
    void addWidgetItem(Item w, boolean toToday) {
        if (toToday) {
            model.today.add(w);
        } else {
            int i = Math.max(1, Math.min(homePages.size(), pager.current())) - 1;
            model.pages.get(i).add(w);
        }
        relayoutModel(true);
        model.commit();
        updateUndo();
    }

    void openCustomize() {
        dismissAllOverlays();
        addOverlay(Sheets.customize(this));
    }

    // ------------------------------------------------------------ launching apps

    void launch(AppInfo a, View src) {
        Stats.record(a.key);
        Intent i = new Intent(Intent.ACTION_MAIN);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        i.setComponent(a.cn);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            Bundle b = null;
            if (src != null && src.getWidth() > 0) {
                b = ActivityOptions.makeScaleUpAnimation(src, 0, 0, src.getWidth(), src.getHeight()).toBundle();
            }
            act.startActivity(i, b);
        } catch (Throwable t) {
            Toast.makeText(getContext(), "Can't open " + a.label, Toast.LENGTH_SHORT).show();
            return;
        }
        launched = true;
        animateLaunch(true);
    }

    private void animateLaunch(final boolean out) {
        if (launchAnim != null) launchAnim.cancel();
        launchAnim = ValueAnimator.ofFloat(launchAmt, out ? 1f : 0f);
        launchAnim.setDuration(out ? 300 : 420);
        launchAnim.setInterpolator(out ? Ui.EASE : Ui.SPRING);
        launchAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator a) {
                launchAmt = Ui.clamp((Float) a.getAnimatedValue(), 0f, 1f);
                applyFx();
            }
        });
        launchAnim.start();
    }

    /** Back on the launcher after an app: the home screen zooms back in. */
    void onReturned() {
        if (launched) {
            launched = false;
            launchAmt = 1f;
            applyFx();
            animateLaunch(false);
        }
        refreshBadges();
    }

    // ------------------------------------------------------------ badges

    int badgeFor(Item it) {
        if (!Prefs.badges) return 0;
        if (it.type == Item.APP) return NotifListener.count(it.pkg);
        if (it.type == Item.FOLDER) {
            int n = 0;
            for (Item k : it.kids) if (k.type == Item.APP) n += NotifListener.count(k.pkg);
            return n;
        }
        return 0;
    }

    void refreshBadges() {
        ArrayList<GridPage> all = new ArrayList<GridPage>(homePages);
        all.add(dockPage);
        for (OverlayView o : overlays) if (o instanceof FolderOverlay) all.addAll(((FolderOverlay) o).gpages);
        for (GridPage g : all) {
            for (View v : g.allViews()) if (v instanceof IconView) ((IconView) v).setBadge(badgeFor(((IconView) v).item));
        }
    }

    // ------------------------------------------------------------ package changes

    void onPackagesChanged() {
        Icons.clear();
        model.reconcile();
        model.normalize();
        model.save();
        relayoutModel(false);
        library.refresh();
        refreshBadges();
    }

    // ------------------------------------------------------------ back / home

    boolean onBack() {
        if (!overlays.isEmpty()) {
            overlays.get(overlays.size() - 1).onBack();
            return true;
        }
        if (library.listOpen()) {
            library.closeList();
            return true;
        }
        if (edit) {
            exitEdit();
            return true;
        }
        if (pager.current() != 1) pager.scrollToPage(1, true);
        return true;
    }

    void onHomePressed() {
        dismissAllOverlays();
        library.closeList();
        if (edit) exitEdit();
        else if (pager.current() != 1) pager.scrollToPage(1, true);
    }

    // ------------------------------------------------------------ item actions

    void libraryLongPress(final AppInfo a) {
        ArrayList<Act> acts = new ArrayList<Act>();
        if (!model.isPlacedOnHome(a.key)) {
            acts.add(new Act("Add to Home Screen", Glyphs.PLUS, false, new Runnable() {
                @Override
                public void run() {
                    model.addApp(a);
                    model.commit();
                    relayoutModel(false);
                    Toast.makeText(getContext(), "Added to Home Screen", Toast.LENGTH_SHORT).show();
                }
            }));
        }
        acts.add(new Act("Delete App", Glyphs.TRASH, true, new Runnable() {
            @Override
            public void run() {
                uninstall(a.pkg);
            }
        }));
        dismissAllOverlays();
        addOverlay(SheetOverlay.actions(this, a.label, acts));
    }

    void uninstall(String pkg) {
        try {
            Intent i = new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Throwable t) {
            Toast.makeText(getContext(), "Can't uninstall this app", Toast.LENGTH_SHORT).show();
        }
    }

    private void appInfo(String pkg) {
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            act.startActivity(i);
        } catch (Throwable ignored) {
        }
    }

    /** "-" badge / Remove menu entry. */
    void confirmRemove(final Item it) {
        ArrayList<Act> acts = new ArrayList<Act>();
        String title;
        if (it.type == Item.APP) {
            title = "Remove “" + it.label + "”?";
            acts.add(new Act("Remove from Home Screen", -1, false, new Runnable() {
                @Override
                public void run() {
                    hideAndRemove(it);
                }
            }));
            final AppInfo a = it.info();
            if (a != null) {
                acts.add(new Act("Delete App", -1, true, new Runnable() {
                    @Override
                    public void run() {
                        uninstall(a.pkg);
                    }
                }));
            }
        } else if (it.type == Item.FOLDER) {
            title = "Remove “" + it.label + "”? Its apps stay in the App Library.";
            acts.add(new Act("Remove Folder", -1, true, new Runnable() {
                @Override
                public void run() {
                    hideAndRemove(it);
                }
            }));
        } else {
            title = "Remove this widget?";
            acts.add(new Act("Remove Widget", -1, true, new Runnable() {
                @Override
                public void run() {
                    hideAndRemove(it);
                }
            }));
        }
        addOverlay(SheetOverlay.actions(this, title, acts));
    }

    private void hideAndRemove(Item it) {
        collectHide(it);
        model.remove(it);
        if (it.type == Item.WIDGET && it.awid >= 0) act.deleteWidget(it.awid);
        for (OverlayView o : new ArrayList<OverlayView>(overlays)) {
            if (o instanceof FolderOverlay && ((FolderOverlay) o).folder == it) dismissOverlayNow(o);
        }
        relayoutModel(true);
        model.commit();
        updateUndo();
        library.refresh();
    }

    private void collectHide(Item it) {
        if (it.type == Item.APP) model.hidden.add(it.key());
        else if (it.type == Item.FOLDER) for (Item k : it.kids) collectHide(k);
    }

    private void resizeWidget(final Item it) {
        ArrayList<Act> acts = new ArrayList<Act>();
        int[][] sizes = Item.sizesFor(it.kind);
        for (int i = 0; i < sizes.length; i++) {
            final int sx = sizes[i][0], sy = sizes[i][1];
            String name = Item.sizeName(sx, sy) + " (" + sx + "×" + sy + ")";
            acts.add(new Act(name, -1, false, new Runnable() {
                @Override
                public void run() {
                    it.spanX = sx;
                    it.spanY = sy;
                    relayoutModel(true);
                    model.commit();
                }
            }));
        }
        addOverlay(SheetOverlay.actions(this, "Widget Size", acts));
    }

    private void showItemMenu(final Target t) {
        final Item it = t.item;
        ArrayList<Act> acts = new ArrayList<Act>();
        acts.add(new Act("Edit Home Screen", Glyphs.PENCIL, false, new Runnable() {
            @Override
            public void run() {
                enterEdit();
            }
        }));
        if (it.type == Item.APP) {
            acts.add(new Act("App Info", Glyphs.INFO, false, new Runnable() {
                @Override
                public void run() {
                    appInfo(it.pkg);
                }
            }));
            acts.add(new Act("Remove App", Glyphs.MINUS, true, new Runnable() {
                @Override
                public void run() {
                    confirmRemove(it);
                }
            }));
        } else if (it.type == Item.FOLDER) {
            acts.add(new Act("Rename", Glyphs.PENCIL, false, new Runnable() {
                @Override
                public void run() {
                    View v = t.page.viewFor(it);
                    if (v != null) openFolder(it, v);
                }
            }));
            acts.add(new Act("Remove Folder", Glyphs.MINUS, true, new Runnable() {
                @Override
                public void run() {
                    confirmRemove(it);
                }
            }));
        } else {
            if (Item.sizesFor(it.kind).length > 1) {
                acts.add(new Act("Widget Size", Glyphs.GRID, false, new Runnable() {
                    @Override
                    public void run() {
                        resizeWidget(it);
                    }
                }));
            }
            acts.add(new Act("Remove Widget", Glyphs.MINUS, true, new Runnable() {
                @Override
                public void run() {
                    confirmRemove(it);
                }
            }));
        }
        addOverlay(new MenuOverlay(this, t.view, acts));
    }

    private void showHomeSheet() {
        ArrayList<Act> acts = new ArrayList<Act>();
        acts.add(new Act("Edit Home Screen", Glyphs.PENCIL, false, new Runnable() {
            @Override
            public void run() {
                enterEdit();
            }
        }));
        acts.add(new Act("Add Widget", Glyphs.PLUS, false, new Runnable() {
            @Override
            public void run() {
                openWidgetPicker(pager.current() == 0);
            }
        }));
        acts.add(new Act("Customize…", Glyphs.WALLPAPER, false, new Runnable() {
            @Override
            public void run() {
                openCustomize();
            }
        }));
        addOverlay(SheetOverlay.actions(this, null, acts));
    }

    // ------------------------------------------------------------ touch handling

    Target findTarget(float x, float y) {
        GridPage p;
        FolderOverlay f = openFolderOverlay();
        if (!overlays.isEmpty()) {
            if (f == null || overlays.get(overlays.size() - 1) != f) return null;
            if (!f.panelRect().contains(x, y)) return null;
            p = f.currentPage();
        } else if (inDock(x, y)) {
            p = dockPage;
        } else {
            p = pageUnder(x, y);
        }
        if (p == null) return null;
        float[] o = Views.originIn(p, this);
        View v = p.editableAt(x - o[0], y - o[1]);
        if (v == null || !(v instanceof Editable)) return null;
        Target t = new Target();
        t.view = v;
        t.page = p;
        t.item = ((Editable) v).item();
        return t;
    }

    private void onLongPress() {
        Ui.haptic(this);
        FolderOverlay f = openFolderOverlay();
        if (f != null && overlays.get(overlays.size() - 1) == f) {
            if (downTarget == null) return;
            if (f.readOnly) {
                AppInfo a = downTarget.item.info();
                if (a != null) libraryLongPress(a);
            } else {
                if (!edit) enterEdit();
                drag.start(downTarget, downX, downY);
            }
            return;
        }
        if (!overlays.isEmpty()) return;
        if (edit) {
            if (downTarget != null) drag.start(downTarget, downX, downY);
            return;
        }
        if (downTarget == null) showHomeSheet();
        else showItemMenu(downTarget);
    }

    private boolean lpAllowed() {
        if (drag.busy) return false;
        int cur = pager.current();
        if (!overlays.isEmpty()) return openFolderOverlay() != null;
        return cur >= 0 && cur <= pager.pages.size() - 2;
    }

    private void handleTap(Target t, float x, float y) {
        float[] o = Views.originIn(t.view, this);
        float lx = x - o[0], ly = y - o[1];
        Item it = t.item;
        if (edit) {
            if (t.view instanceof Editable && ((Editable) t.view).hitDelete(lx, ly)) {
                FolderOverlay f = openFolderOverlay();
                if (f != null && !f.readOnly && it.type == Item.APP) {
                    f.removeKid(it);
                    model.hidden.add(it.key());
                    model.commit();
                    updateUndo();
                } else {
                    confirmRemove(it);
                }
                return;
            }
            if (it.type == Item.FOLDER && overlays.isEmpty()) openFolder(it, t.view);
            return;
        }
        if (it.type == Item.APP) {
            AppInfo a = it.info();
            if (a != null) {
                FolderOverlay f = openFolderOverlay();
                if (f != null) dismissOverlayNow(f);
                launch(a, t.view);
            }
        } else if (it.type == Item.FOLDER && overlays.isEmpty()) {
            openFolder(it, t.view);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (drag.active || pulling) return true;
        int a = e.getActionMasked();
        float x = e.getX(), y = e.getY();
        switch (a) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                downY = y;
                lpFired = false;
                pulling = false;
                tapOK = true;
                removeCallbacks(lpTask);
                downTarget = drag.busy ? null : findTarget(x, y);
                downOnGrid = y < dotsTop && !inDock(x, y);
                if (lpAllowed() && (downTarget != null || overlays.isEmpty())) {
                    postDelayed(lpTask, ViewConfiguration.getLongPressTimeout());
                }
                break;
            case MotionEvent.ACTION_MOVE: {
                float dx = x - downX, dy = y - downY;
                boolean moved = dx * dx + dy * dy > slop * slop;
                if (moved) {
                    tapOK = false;
                    if (!lpFired) removeCallbacks(lpTask);
                }
                if (lpFired) return true;
                if (moved && edit && downTarget != null && (overlays.isEmpty() || openFolderOverlay() != null)) {
                    drag.start(downTarget, downX, downY);
                    drag.move(x, y);
                    return true;
                }
                if (moved && !edit && overlays.isEmpty() && downOnGrid && dy > slop * 1.5f && dy > Math.abs(dx) * 1.5f
                        && pager.current() >= 1 && pager.current() <= homePages.size()) {
                    beginPull(y);
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(lpTask);
                if (lpFired) return true;
                if (a == MotionEvent.ACTION_UP && tapOK && downTarget != null) {
                    boolean widgetLive = downTarget.view instanceof WidgetSlot && !edit;
                    if (!widgetLive) {
                        handleTap(downTarget, x, y);
                        return true;
                    }
                }
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int a = e.getActionMasked();
        float x = e.getX(), y = e.getY();
        if (drag.active) {
            if (a == MotionEvent.ACTION_MOVE) drag.move(x, y);
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) drag.drop();
            return true;
        }
        if (pulling) {
            float p = Ui.clamp((y - pullStartY) / Ui.dp(130), 0f, 1f);
            if (a == MotionEvent.ACTION_MOVE) {
                if (pullSpot != null) pullSpot.progress(p);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                finishPull(a == MotionEvent.ACTION_UP && p > 0.4f);
            }
            return true;
        }
        if (lpFired) {
            if (a == MotionEvent.ACTION_MOVE && downTarget != null && !overlays.isEmpty()
                    && overlays.get(overlays.size() - 1) instanceof MenuOverlay) {
                float dx = x - downX, dy = y - downY;
                if (dx * dx + dy * dy > slop * slop * 4) {
                    dismissOverlayNow(overlays.get(overlays.size() - 1));
                    enterEdit();
                    drag.start(downTarget, downX, downY);
                    drag.move(x, y);
                }
            }
            return true;
        }
        return true;
    }

    private void beginPull(float y) {
        pulling = true;
        pullStartY = y;
        removeCallbacks(lpTask);
        pullSpot = new SpotlightView(this);
        pullSpot.setAlpha(0f);
        pullSpot.progress(0f);
        overlayLayer.addView(pullSpot, new LayoutParams(-1, -1));
        overlays.add(pullSpot);
    }

    private void finishPull(boolean commit) {
        pulling = false;
        SpotlightView s = pullSpot;
        pullSpot = null;
        if (s == null) return;
        if (commit) {
            s.animateIn();
            animateFx();
        } else {
            s.animate().alpha(0f).setDuration(160).withEndAction(new Runnable() {
                @Override
                public void run() {
                }
            }).start();
            dismissOverlayNow(s);
        }
    }
}
