package com.ioslike.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;

/** An opened folder (or App Library category): a glass panel that springs out of its icon, with a 3x3 paged grid. */
final class FolderOverlay extends OverlayView implements Pager.Listener {
    final Item folder;
    final boolean readOnly;
    final ArrayList<ArrayList<Item>> fpages = new ArrayList<ArrayList<Item>>();
    final ArrayList<GridPage> gpages = new ArrayList<GridPage>();
    final Pager pager;
    final FrameLayout panel;
    final EditText title;
    final DotsView dots;
    private final RectF iconRect;
    private final GlassHost.Pane pane;
    private final int pw, ph, pad, cw, ch, panelLeft, panelTop;

    FolderOverlay(final HomeLayout h, Item folder, RectF iconRect, boolean readOnly) {
        super(h);
        this.folder = folder;
        this.readOnly = readOnly;
        this.iconRect = iconRect;
        Context c = h.getContext();
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (title.hasFocus()) {
                    commitTitle();
                    return;
                }
                home.dismissOverlay(FolderOverlay.this);
            }
        });

        ArrayList<Item> flat = new ArrayList<Item>(folder.kids);
        fpages.add(flat);
        Model.cascade(fpages, 3, 3);

        int W = h.getWidth(), H = h.getHeight();
        pw = Math.min(W - Ui.dp(40), Ui.dp(400));
        pad = Ui.dp(14);
        cw = (pw - 2 * pad) / 3;
        ch = Math.max(cw, Math.round(Ui.iconSize + Ui.labelBlock() + Ui.dp(24)));
        ph = 3 * ch + 2 * pad;
        panelLeft = (W - pw) / 2;
        panelTop = Math.max(h.insetTop + Ui.dp(90), (H - ph) / 2 - Ui.dp(14));

        panel = new FrameLayout(c);
        panel.setClickable(true);
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(pw, ph);
        plp.leftMargin = panelLeft;
        plp.topMargin = panelTop;
        addView(panel, plp);

        pager = new Pager(c);
        FrameLayout.LayoutParams pgl = new FrameLayout.LayoutParams(pw - 2 * pad, 3 * ch);
        pgl.leftMargin = pad;
        pgl.topMargin = pad;
        panel.addView(pager, pgl);
        pager.listener = this;
        buildPages(0);

        title = new EditText(c);
        title.setText(folder.label);
        title.setTextColor(0xFFFFFFFF);
        title.setHintTextColor(0x88FFFFFF);
        title.setTextSize(26);
        title.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        title.setGravity(Gravity.CENTER);
        title.setBackground(null);
        title.setSingleLine(true);
        title.setSelectAllOnFocus(true);
        title.setShadowLayer(Ui.dpf(3), 0, Ui.dpf(1), 0x66000000);
        title.setImeOptions(EditorInfo.IME_ACTION_DONE);
        title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        title.setEnabled(!readOnly);
        title.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int id, android.view.KeyEvent e) {
                commitTitle();
                return true;
            }
        });
        FrameLayout.LayoutParams tlp = new FrameLayout.LayoutParams(pw, Ui.dp(50));
        tlp.leftMargin = panelLeft;
        tlp.topMargin = panelTop - Ui.dp(58);
        addView(title, tlp);

        dots = new DotsView(c);
        dots.plain = true;
        FrameLayout.LayoutParams dlp = new FrameLayout.LayoutParams(pw, Ui.dp(16));
        dlp.leftMargin = panelLeft;
        dlp.topMargin = panelTop + ph + Ui.dp(14);
        addView(dots, dlp);
        updateDots(0);

        pane = h.glass.add(panel, 40, GlassHost.DEFAULT_TINT, 40);
    }

    private void commitTitle() {
        String s = title.getText().toString().trim();
        if (s.length() == 0) s = "Folder";
        folder.label = s;
        title.setText(s);
        title.clearFocus();
        try {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(title.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        home.model.save();
        home.refreshIcon(folder);
    }

    // ------------------------------------------------------------ pages

    private GridPage newPage() {
        GridPage gp = new GridPage(getContext(), 3, 3);
        gp.factory = home.factory;
        gp.labels = !Prefs.large;
        gp.setGrid(3, cw, ch, 0f);
        gp.setEditing(home.edit);
        gp.setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                if (!readOnly) home.enterEdit();
                return true;
            }
        });
        return gp;
    }

    private void buildPages(int keep) {
        gpages.clear();
        for (int i = 0; i < fpages.size(); i++) {
            GridPage gp = newPage();
            gp.bind(fpages.get(i), false);
            gpages.add(gp);
        }
        pager.setPages(new ArrayList<View>(gpages), keep);
        pager.setBounds(0, gpages.size() - 1);
    }

    /** Re-flows after a list changed (drag in/out). */
    void relayout(boolean animate) {
        Model.cascade(fpages, 3, 3);
        for (int i = fpages.size() - 1; i > 0; i--) if (fpages.get(i).isEmpty()) fpages.remove(i);
        if (fpages.size() != gpages.size()) {
            buildPages(Math.min(pager.current(), fpages.size() - 1));
        } else {
            for (int i = 0; i < gpages.size(); i++) gpages.get(i).bind(fpages.get(i), animate);
        }
        updateDots(pager.position());
    }

    void setEditing(boolean e) {
        for (GridPage g : gpages) g.setEditing(e);
    }

    GridPage currentPage() {
        return gpages.get(Math.max(0, Math.min(gpages.size() - 1, pager.current())));
    }

    void removeKid(Item it) {
        for (ArrayList<Item> l : fpages) l.remove(it);
        relayout(true);
        flatten();
    }

    /** Panel bounds in root coordinates. */
    RectF panelRect() {
        return new RectF(panelLeft, panelTop, panelLeft + pw, panelTop + ph);
    }

    /** Writes the pages back into the folder's item list (placeholders dropped). */
    void flatten() {
        folder.kids.clear();
        for (ArrayList<Item> l : fpages) for (Item i : l) if (i.type != Item.PLACEHOLDER) folder.kids.add(i);
    }

    private void updateDots(float pos) {
        int n = gpages.size();
        dots.setVisibility(n > 1 ? VISIBLE : INVISIBLE);
        dots.set(n, pos, 0, n - 1);
    }

    @Override
    public void onScrolled(float position) {
        updateDots(position);
    }

    @Override
    public void onSettled(int index) {
        updateDots(index);
    }

    // ------------------------------------------------------------ animation

    @Override
    void animateIn() {
        float s0 = Math.max(0.1f, iconRect.width() / pw);
        float cx = panelLeft + pw / 2f, cy = panelTop + ph / 2f;
        panel.setPivotX(pw / 2f);
        panel.setPivotY(ph / 2f);
        panel.setScaleX(s0);
        panel.setScaleY(s0);
        panel.setTranslationX(iconRect.centerX() - cx);
        panel.setTranslationY(iconRect.centerY() - cy);
        panel.setAlpha(0f);
        panel.animate().scaleX(1f).scaleY(1f).translationX(0f).translationY(0f).alpha(1f)
                .setDuration(520).setInterpolator(Ui.SPRING).start();
        title.setAlpha(0f);
        dots.setAlpha(0f);
        title.animate().alpha(1f).setStartDelay(140).setDuration(240).start();
        dots.animate().alpha(1f).setStartDelay(140).setDuration(240).start();
    }

    @Override
    void animateOut(final Runnable end) {
        try {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(title.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        if (title.hasFocus()) commitTitle();
        float s0 = Math.max(0.1f, iconRect.width() / pw);
        float cx = panelLeft + pw / 2f, cy = panelTop + ph / 2f;
        title.animate().alpha(0f).setStartDelay(0).setDuration(120).start();
        dots.animate().alpha(0f).setStartDelay(0).setDuration(120).start();
        panel.animate().scaleX(s0).scaleY(s0).translationX(iconRect.centerX() - cx).translationY(iconRect.centerY() - cy)
                .alpha(0f).setDuration(300).setInterpolator(Ui.EASE).setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator a) {
                        end.run();
                    }
                }).start();
    }

    @Override
    void onRemoved() {
        home.glass.remove(pane);
        flatten();
        home.folderClosed(this);
    }
}
