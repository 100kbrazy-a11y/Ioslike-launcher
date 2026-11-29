package com.ioslike.launcher;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.Context;
import android.graphics.Color;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** One thing floating above the home screen at a time (menu, sheet, folder, search). */
abstract class OverlayView extends FrameLayout {
    final HomeLayout home;

    OverlayView(HomeLayout h) {
        super(h.getContext());
        home = h;
        setClipChildren(false);
    }

    abstract void animateIn();

    /** Animates away, then runs `end` (which removes the view). */
    abstract void animateOut(Runnable end);

    /** Cleanup that must always happen when the overlay goes away (glass panes, restored views). */
    void onRemoved() {
    }

    /** Back pressed. Return true if consumed. */
    boolean onBack() {
        home.dismissOverlay(this);
        return true;
    }
}

/** A menu entry. */
final class Act {
    final String label;
    final int glyph;
    final boolean red;
    final Runnable run;

    Act(String label, int glyph, boolean red, Runnable run) {
        this.label = label;
        this.glyph = glyph;
        this.red = red;
        this.run = run;
    }
}

/** The iOS-style long-press menu: the icon lifts, a glass card of actions springs out next to it. */
final class MenuOverlay extends OverlayView {
    private final View anchor;
    private final ImageView lift;
    private final FrameLayout card;
    private GlassHost.Pane pane;
    private final float menuW;

    MenuOverlay(HomeLayout h, View anchor, List<Act> acts) {
        super(h);
        this.anchor = anchor;
        Context c = h.getContext();
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                home.dismissOverlay(MenuOverlay.this);
            }
        });

        float[] o = Views.originIn(anchor, h);
        float aw = anchor.getWidth(), ah = anchor.getHeight();
        lift = new ImageView(c);
        lift.setImageBitmap(Ui.snapshot(anchor));
        lift.setScaleType(ImageView.ScaleType.FIT_XY);
        addView(lift, new FrameLayout.LayoutParams((int) aw, (int) ah));
        lift.setX(o[0]);
        lift.setY(o[1]);
        anchor.setAlpha(0f);

        menuW = Ui.dp(250);
        card = new FrameLayout(c);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        final int rowH = Ui.dp(48);
        for (int i = 0; i < acts.size(); i++) {
            final Act a = acts.get(i);
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(Ui.dp(18), 0, Ui.dp(16), 0);
            int col0 = a.red ? 0xFFFF6961 : 0xFFFFFFFF;
            TextView t = Views.text(c, a.label, 17, col0, false);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            Views.GlyphView g = new Views.GlyphView(c, a.glyph, col0);
            row.addView(g, new LinearLayout.LayoutParams(Ui.dp(22), Ui.dp(22)));
            Views.pressable(row, new Runnable() {
                @Override
                public void run() {
                    home.dismissOverlay(MenuOverlay.this);
                    if (a.run != null) Ui.H.postDelayed(a.run, 120);
                }
            });
            col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, rowH));
            if (i < acts.size() - 1) {
                View d = new View(c);
                d.setBackgroundColor(0x33FFFFFF);
                col.addView(d, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.5f))));
            }
        }
        card.addView(col, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.setClickable(true);
        final int cardH = rowH * acts.size() + Math.max(0, acts.size() - 1);
        addView(card, new FrameLayout.LayoutParams((int) menuW, cardH));

        // place: below the icon if it fits, otherwise above; aligned with the icon, kept on screen
        float x = o[0] + aw / 2f - menuW / 2f;
        x = Math.max(Ui.dp(14), Math.min(h.getWidth() - menuW - Ui.dp(14), x));
        float y = o[1] + ah + Ui.dp(10);
        boolean below = y + cardH < h.getHeight() - Math.max(h.insetBottom, Ui.dp(16));
        if (!below) y = o[1] - cardH - Ui.dp(10);
        card.setX(x);
        card.setY(y);
        card.setPivotX(Math.max(0, Math.min(menuW, o[0] + aw / 2f - x)));
        card.setPivotY(below ? 0 : cardH);
        pane = h.glass.add(card, 16, GlassHost.DEFAULT_TINT, 40);
    }

    @Override
    void animateIn() {
        lift.animate().scaleX(1.1f).scaleY(1.1f).setDuration(260).setInterpolator(Ui.SPRING).start();
        card.setScaleX(0.4f);
        card.setScaleY(0.4f);
        card.setAlpha(0f);
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(340).setInterpolator(Ui.SPRING).start();
    }

    @Override
    void animateOut(final Runnable end) {
        card.animate().scaleX(0.6f).scaleY(0.6f).alpha(0f).setDuration(150).start();
        lift.animate().scaleX(1f).scaleY(1f).setDuration(180).setListener(new AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(Animator a) {
                end.run();
            }
        }).start();
    }

    @Override
    void onRemoved() {
        anchor.setAlpha(1f);
        home.glass.remove(pane);
    }
}

/** Bottom sheet on a real glass pane: action sheets, Customize, widget gallery. */
final class SheetOverlay extends OverlayView {
    private final FrameLayout panel;
    private GlassHost.Pane pane;
    private final int panelH;

    /** heightPx <= 0 wraps the content. */
    SheetOverlay(HomeLayout h, View content, int heightPx) {
        super(h);
        Context c = h.getContext();
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                home.dismissOverlay(SheetOverlay.this);
            }
        });
        panel = new FrameLayout(c);
        panel.setClickable(true);
        panel.addView(content, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                heightPx > 0 ? heightPx : ViewGroup.LayoutParams.WRAP_CONTENT));
        int w = h.getWidth() - Ui.dp(16);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, heightPx > 0 ? heightPx : ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        lp.bottomMargin = Math.max(h.insetBottom, Ui.dp(8));
        addView(panel, lp);
        panelH = heightPx;
        pane = h.glass.add(panel, 34, GlassHost.DEFAULT_TINT, 50);
    }

    @Override
    void animateIn() {
        panel.setTranslationY(Ui.screenH);
        panel.post(new Runnable() {
            @Override
            public void run() {
                panel.setTranslationY(panel.getHeight() + Ui.dp(40));
                panel.animate().translationY(0f).setDuration(480).setInterpolator(Ui.SPRING).start();
            }
        });
    }

    @Override
    void animateOut(final Runnable end) {
        panel.animate().translationY(panel.getHeight() + Ui.dp(60)).setDuration(260).setInterpolator(Ui.EASE)
                .setListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator a) {
                        end.run();
                    }
                }).start();
    }

    @Override
    void onRemoved() {
        home.glass.remove(pane);
    }

    /** iOS-style action sheet: optional title, buttons, and a separate Cancel. */
    static SheetOverlay actions(HomeLayout h, String title, List<Act> acts) {
        Context c = h.getContext();
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
        if (title != null) {
            TextView t = Views.text(c, title, 13, 0xCCFFFFFF, true);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(20), Ui.dp(14), Ui.dp(20), Ui.dp(12));
            col.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        final SheetOverlay[] self = new SheetOverlay[1];
        ArrayList<Act> all = new ArrayList<Act>(acts);
        all.add(new Act("Cancel", -1, false, null));
        for (int i = 0; i < all.size(); i++) {
            final Act a = all.get(i);
            View d = new View(c);
            d.setBackgroundColor(0x33FFFFFF);
            col.addView(d, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, Ui.dp(0.5f))));
            boolean cancel = i == all.size() - 1;
            TextView t = Views.text(c, a.label, 19, a.red ? 0xFFFF6961 : (cancel ? 0xFFFFFFFF : 0xFF64B5FF), cancel);
            t.setGravity(Gravity.CENTER);
            Views.pressable(t, new Runnable() {
                @Override
                public void run() {
                    h.dismissOverlayNow(self[0]);
                    if (a.run != null) Ui.H.postDelayed(a.run, 150);
                }
            });
            col.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(56)));
        }
        self[0] = new SheetOverlay(h, col, 0);
        return self[0];
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        super.onTouchEvent(e);
        return true;
    }
}
