package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ScrollView;

import java.util.ArrayList;

/** The Today page left of the first home page: a scrollable stack of widgets with a search bar on top. */
final class TodayView extends FrameLayout {
    private final HomeLayout home;
    private final ScrollView sv;
    private final FrameLayout holder;
    final GridPage grid;
    private final FauxBar bar;
    private final EditPill edit;

    /** The "Edit" pill under the widgets. */
    private static final class EditPill extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        EditPill(Context c) {
            super(c);
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            r.set(0, 0, getWidth(), getHeight());
            p.setStyle(Paint.Style.FILL);
            p.setColor(Prefs.effective(getContext()) == Prefs.DARK ? 0x66202024 : 0x59FFFFFF);
            c.drawRoundRect(r, getHeight() / 2f, getHeight() / 2f, p);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(Ui.dpf(16));
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText("Edit", getWidth() / 2f, getHeight() / 2f - (fm.ascent + fm.descent) / 2f, p);
        }
    }

    TodayView(Context c, HomeLayout home) {
        super(c);
        this.home = home;
        sv = new ScrollView(c);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        holder = new FrameLayout(c);
        sv.addView(holder, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.screenH));
        addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        grid = new GridPage(c, Model.COLS, 60);
        grid.factory = home.factory;
        grid.labels = false;
        holder.addView(grid, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        bar = new FauxBar(c, "Search");
        holder.addView(bar, new FrameLayout.LayoutParams(0, 0));
        bar.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                TodayView.this.home.openSpotlight();
            }
        });
        edit = new EditPill(c);
        holder.addView(edit, new FrameLayout.LayoutParams(0, 0));
        edit.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                TodayView.this.home.openWidgetPicker(true);
            }
        });
    }

    /** Called from HomeLayout.onLayout with the shared cell metrics. */
    void setMetrics(float cellW, float cellH, int insetTop) {
        float padTop = insetTop + Ui.dp(76);
        grid.setGrid(60, cellW, cellH, padTop);
        positionChrome(insetTop);
        updateHeight();
    }

    private void positionChrome(int insetTop) {
        int w = home.getWidth();
        FrameLayout.LayoutParams b = (FrameLayout.LayoutParams) bar.getLayoutParams();
        b.width = w - Ui.dp(32);
        b.height = Ui.dp(46);
        b.leftMargin = Ui.dp(16);
        b.topMargin = insetTop + Ui.dp(16);
        bar.setLayoutParams(b);
    }

    void bind(ArrayList<Item> list, boolean animate) {
        grid.bind(list, animate);
        updateHeight();
    }

    private void updateHeight() {
        int rows = grid.usedRows();
        int h = Math.round(grid.padTop + rows * grid.cellH) + Ui.dp(130) + home.insetBottom;
        h = Math.max(h, home.getHeight());
        ViewGroup.LayoutParams lp = holder.getLayoutParams();
        if (lp.height != h) {
            lp.height = h;
            holder.setLayoutParams(lp);
        }
        FrameLayout.LayoutParams e = (FrameLayout.LayoutParams) edit.getLayoutParams();
        e.width = Ui.dp(110);
        e.height = Ui.dp(44);
        e.leftMargin = (home.getWidth() - Ui.dp(110)) / 2;
        e.topMargin = Math.round(grid.padTop + rows * grid.cellH) + Ui.dp(16);
        edit.setLayoutParams(e);
    }
}
