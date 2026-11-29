package com.ioslike.launcher;

import android.app.SearchManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** One app (or the "search the web" entry) in a list: squircle icon + name. */
final class AppRow extends View {
    final AppInfo app;
    final String label;
    final boolean web;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();

    AppRow(Context c, AppInfo app, String label, boolean web) {
        super(c);
        this.app = app;
        this.label = label;
        this.web = web;
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), Ui.dp(58));
    }

    @Override
    protected void onDraw(Canvas c) {
        float is = Ui.dpf(40);
        float top = (getHeight() - is) / 2f, left = Ui.dpf(16);
        if (web) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x33FFFFFF);
            r.set(left, top, left + is, top + is);
            c.drawRoundRect(r, Ui.dpf(10), Ui.dpf(10), p);
            p.setColor(0xFFFFFFFF);
            Glyphs.draw(c, Glyphs.SEARCH, left + is / 2f, top + is / 2f, is * 0.5f, p);
        } else if (app != null) {
            android.graphics.Bitmap b = Icons.get(app, this);
            ColorFilter cf = Icons.filter(getContext());
            p.setColorFilter(cf);
            r.set(left, top, left + is, top + is);
            if (b != null) c.drawBitmap(b, null, r, p);
            p.setColorFilter(null);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setTextSize(Ui.dpf(17));
        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(android.text.TextUtils.ellipsize(label, new android.text.TextPaint(p), getWidth() - Ui.dpf(90), android.text.TextUtils.TruncateAt.END).toString(),
                left + is + Ui.dpf(14), getHeight() / 2f - (fm.ascent + fm.descent) / 2f, p);
    }
}

/** Spotlight search: swipe down on the home screen, type, launch. */
final class SpotlightView extends OverlayView {
    private final FrameLayout field;
    private final EditText input;
    private final TextView cancel;
    private final FrameLayout panel;
    private final LinearLayout rows;
    private final ScrollView scroll;
    private final GlassHost.Pane fieldPane, panelPane;
    private final int maxPanelH;

    SpotlightView(HomeLayout h) {
        super(h);
        Context c = h.getContext();
        int W = h.getWidth(), H = h.getHeight();
        setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                home.dismissOverlay(SpotlightView.this);
            }
        });

        int cancelW = Ui.dp(70);
        field = new FrameLayout(c);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(W - Ui.dp(16) - cancelW - Ui.dp(4), Ui.dp(50));
        flp.leftMargin = Ui.dp(16);
        flp.topMargin = h.insetTop + Ui.dp(14);
        addView(field, flp);
        Views.GlyphView mg = new Views.GlyphView(c, Glyphs.SEARCH, 0xCCFFFFFF);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(Ui.dp(22), Ui.dp(22));
        glp.leftMargin = Ui.dp(16);
        glp.gravity = Gravity.CENTER_VERTICAL;
        field.addView(mg, glp);
        input = new EditText(c);
        input.setHint("Search");
        input.setHintTextColor(0x99FFFFFF);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(17);
        input.setBackground(null);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        ilp.leftMargin = Ui.dp(46);
        ilp.rightMargin = Ui.dp(12);
        field.addView(input, ilp);
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int id, android.view.KeyEvent e) {
                String q = input.getText().toString().trim();
                if (q.length() == 0) return true;
                AppInfo first = firstMatch(q);
                if (first != null) openApp(first, field);
                else webSearch(q);
                return true;
            }
        });
        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c2) {
                refresh(s.toString().trim());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        cancel = Views.text(c, "Cancel", 17, 0xFFFFFFFF, false);
        cancel.setGravity(Gravity.CENTER);
        cancel.setShadowLayer(Ui.dpf(3), 0, Ui.dpf(1), 0x66000000);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cancelW, Ui.dp(50));
        clp.gravity = Gravity.RIGHT | Gravity.TOP;
        clp.topMargin = h.insetTop + Ui.dp(14);
        clp.rightMargin = Ui.dp(8);
        addView(cancel, clp);
        cancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                home.dismissOverlay(SpotlightView.this);
            }
        });

        maxPanelH = Math.round(H * 0.5f);
        panel = new FrameLayout(c);
        panel.setClickable(true);
        scroll = new ScrollView(c);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(rows, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        panel.addView(scroll, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(W - Ui.dp(32), Ui.dp(200));
        plp.leftMargin = Ui.dp(16);
        plp.topMargin = h.insetTop + Ui.dp(14) + Ui.dp(50) + Ui.dp(14);
        addView(panel, plp);

        fieldPane = h.glass.add(field, 25, GlassHost.DEFAULT_TINT, 40);
        panelPane = h.glass.add(panel, 28, GlassHost.DEFAULT_TINT, 40);
        refresh("");
    }

    private AppInfo firstMatch(String q) {
        List<AppInfo> m = match(q);
        return m.isEmpty() ? null : m.get(0);
    }

    private List<AppInfo> match(String q) {
        String lq = q.toLowerCase(Locale.getDefault());
        ArrayList<AppInfo> pre = new ArrayList<AppInfo>(), con = new ArrayList<AppInfo>();
        for (AppInfo a : Apps.all) {
            String l = a.label.toLowerCase(Locale.getDefault());
            if (l.startsWith(lq)) pre.add(a);
            else if (l.contains(lq) || a.pkg.toLowerCase(Locale.US).contains(lq)) con.add(a);
        }
        pre.addAll(con);
        return pre.size() > 12 ? new ArrayList<AppInfo>(pre.subList(0, 12)) : pre;
    }

    private void header(String s) {
        TextView t = Views.text(getContext(), s.toUpperCase(Locale.getDefault()), 12, 0xAAFFFFFF, true);
        t.setPadding(Ui.dp(18), Ui.dp(14), Ui.dp(18), Ui.dp(4));
        rows.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private void addApp(final AppInfo a) {
        AppRow r = new AppRow(getContext(), a, a.label, false);
        Views.pressable(r, new Runnable() {
            @Override
            public void run() {
                openApp(a, field);
            }
        });
        rows.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(58)));
    }

    private void refresh(final String q) {
        rows.removeAllViews();
        if (q.length() == 0) {
            header("Siri Suggestions");
            for (AppInfo a : Stats.suggestions(6)) addApp(a);
        } else {
            List<AppInfo> m = match(q);
            if (!m.isEmpty()) {
                header("Applications");
                for (AppInfo a : m) addApp(a);
            }
            header("Search the web");
            AppRow w = new AppRow(getContext(), null, "Search the web for “" + q + "”", true);
            Views.pressable(w, new Runnable() {
                @Override
                public void run() {
                    webSearch(q);
                }
            });
            rows.addView(w, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(58)));
        }
        rows.measure(View.MeasureSpec.makeMeasureSpec(home.getWidth() - Ui.dp(32), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int hh = Math.min(maxPanelH, rows.getMeasuredHeight() + Ui.dp(8));
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) panel.getLayoutParams();
        lp.height = hh;
        panel.setLayoutParams(lp);
    }

    private void openApp(AppInfo a, View src) {
        home.dismissOverlayNow(this);
        home.launch(a, src);
    }

    private void webSearch(String q) {
        home.dismissOverlayNow(this);
        try {
            Intent i = new Intent(Intent.ACTION_WEB_SEARCH);
            i.putExtra(SearchManager.QUERY, q);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=" + Uri.encode(q)));
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i);
            } catch (Throwable ignored) {
            }
        }
    }

    // ------------------------------------------------------------ pull-down gesture + animation

    /** 0..1 while the user drags down on the home screen. */
    void progress(float p) {
        setAlpha(p);
        field.setTranslationY((p - 1f) * Ui.dp(36));
        panel.setTranslationY((p - 1f) * Ui.dp(36));
        cancel.setTranslationY((p - 1f) * Ui.dp(36));
    }

    @Override
    void animateIn() {
        animate().alpha(1f).setDuration(220).start();
        field.animate().translationY(0f).setDuration(320).setInterpolator(Ui.SPRING).start();
        panel.animate().translationY(0f).setDuration(320).setInterpolator(Ui.SPRING).start();
        cancel.animate().translationY(0f).setDuration(320).setInterpolator(Ui.SPRING).start();
        input.postDelayed(new Runnable() {
            @Override
            public void run() {
                input.requestFocus();
                try {
                    InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable ignored) {
                }
            }
        }, 140);
    }

    @Override
    void animateOut(final Runnable end) {
        try {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        animate().alpha(0f).setDuration(200).withEndAction(end).start();
    }

    @Override
    void onRemoved() {
        home.glass.remove(fieldPane);
        home.glass.remove(panelPane);
        try {
            InputMethodManager imm = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
    }
}
