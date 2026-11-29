package com.ioslike.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A flat translucent search field (Today and App Library pages sit in the backdrop layer, so this is not a glass pane). */
final class FauxBar extends View {
    private final String hint;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();

    FauxBar(Context c, String hint) {
        super(c);
        this.hint = hint;
        setClickable(true);
    }

    @Override
    protected void onDraw(Canvas c) {
        r.set(0, 0, getWidth(), getHeight());
        boolean dark = Prefs.effective(getContext()) == Prefs.DARK;
        p.setStyle(Paint.Style.FILL);
        p.setColor(dark ? 0x66202024 : 0x59FFFFFF);
        c.drawRoundRect(r, getHeight() / 2f, getHeight() / 2f, p);
        p.setColor(0xCCFFFFFF);
        Glyphs.draw(c, Glyphs.SEARCH, Ui.dpf(26), getHeight() / 2f, Ui.dpf(17), p);
        p.setStyle(Paint.Style.FILL);
        p.setTextSize(Ui.dpf(17));
        p.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        p.setTextAlign(Paint.Align.LEFT);
        Paint.FontMetrics fm = p.getFontMetrics();
        c.drawText(hint, Ui.dpf(46), getHeight() / 2f - (fm.ascent + fm.descent) / 2f, p);
    }
}

/** One App Library card: a 2x2 of icons (3 big + a cluster of four small ones) with the category name under it. */
final class CategoryCard extends View {
    private final HomeLayout home;
    final String title;
    final List<AppInfo> apps;
    private final boolean compact;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF r = new RectF();
    private float downX, downY;
    private int downSlot = -2;

    CategoryCard(Context c, HomeLayout home, String title, List<AppInfo> apps, boolean compact) {
        super(c);
        this.home = home;
        this.title = title;
        this.apps = apps;
        this.compact = compact;
        setClickable(true);
        setLongClickable(true);
        setOnLongClickListener(new OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                int s = slotAt(downX, downY);
                AppInfo a = appForSlot(s);
                if (a != null) {
                    Ui.haptic(v);
                    CategoryCard.this.home.libraryLongPress(a);
                    return true;
                }
                return false;
            }
        });
    }

    private float cardH() {
        return getHeight() - Ui.dpf(26);
    }

    private float pad() {
        return Ui.dpf(14);
    }

    private float gap() {
        return Ui.dpf(12);
    }

    private float slotSize() {
        return (getWidth() - 2 * pad() - gap()) / 2f;
    }

    private RectF slotRect(int slot) {
        float ss = slotSize();
        int col = slot % 2, row = slot / 2;
        float x = pad() + col * (ss + gap()), y = pad() + row * (ss + gap());
        r.set(x, y, x + ss, y + ss);
        return r;
    }

    private boolean hasCluster() {
        return !compact && apps.size() > 4;
    }

    private int slotAt(float x, float y) {
        for (int s = 0; s < 4; s++) {
            RectF q = slotRect(s);
            if (x >= q.left && x <= q.right && y >= q.top && y <= q.bottom) return s;
        }
        return -1;
    }

    private AppInfo appForSlot(int s) {
        if (s < 0) return null;
        if (s == 3 && hasCluster()) return null;
        return s < apps.size() ? apps.get(s) : null;
    }

    @Override
    protected void onDraw(Canvas c) {
        boolean dark = Prefs.effective(getContext()) == Prefs.DARK;
        float w = getWidth(), ch = cardH();
        p.setStyle(Paint.Style.FILL);
        p.setColor(dark ? 0x66202024 : 0x59FFFFFF);
        r.set(0, 0, w, ch);
        c.drawRoundRect(r, Ui.dpf(26), Ui.dpf(26), p);

        ColorFilter cf = Icons.filter(getContext());
        p.setColorFilter(cf);
        float ss = slotSize();
        for (int s = 0; s < 4; s++) {
            if (s == 3 && hasCluster()) {
                RectF q = new RectF(slotRect(3));
                float mg = Ui.dpf(4), ms = (ss - mg) / 2f;
                for (int i = 0; i < 4; i++) {
                    int idx = 3 + i;
                    if (idx >= apps.size()) break;
                    Bitmap b = Icons.get(apps.get(idx), this);
                    float x = q.left + (i % 2) * (ms + mg), y = q.top + (i / 2) * (ms + mg);
                    r.set(x, y, x + ms, y + ms);
                    if (b != null) c.drawBitmap(b, null, r, p);
                }
            } else if (s < apps.size()) {
                Bitmap b = Icons.get(apps.get(s), this);
                RectF q = slotRect(s);
                if (b != null) c.drawBitmap(b, null, q, p);
            }
        }
        p.setColorFilter(null);

        p.setColor(0xFFFFFFFF);
        p.setTextSize(Ui.dpf(13));
        p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        p.setTextAlign(Paint.Align.CENTER);
        p.setShadowLayer(Ui.dpf(2.5f), 0, Ui.dpf(1), 0x88000000);
        c.drawText(android.text.TextUtils.ellipsize(title, new android.text.TextPaint(p), w - Ui.dpf(8), android.text.TextUtils.TruncateAt.END).toString(),
                w / 2f, ch + Ui.dpf(18), p);
        p.setShadowLayer(0, 0, 0, 0);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
            downSlot = slotAt(downX, downY);
        }
        if (e.getActionMasked() == MotionEvent.ACTION_UP && isPressed()) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (dx * dx + dy * dy < Ui.dpf(12) * Ui.dpf(12)) {
                AppInfo a = appForSlot(downSlot);
                if (a != null) home.launch(a, this);
                else if (downSlot == 3 && hasCluster()) home.openCategory(title, apps, this);
            }
        }
        return super.onTouchEvent(e);
    }
}

/** The App Library page: Suggestions, Recently Added and one card per category; search opens an A-Z list. */
final class LibraryView extends FrameLayout {
    private final HomeLayout home;
    private final ScrollView sv;
    private final LinearLayout col;
    private LibraryList list;
    private int builtWidth = -1;

    LibraryView(Context c, HomeLayout home) {
        super(c);
        this.home = home;
        sv = new ScrollView(c);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        sv.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addView(sv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    boolean listOpen() {
        return list != null;
    }

    void closeList() {
        if (list != null) {
            removeView(list);
            list = null;
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w > 0 && w != builtWidth) refresh();
    }

    void refresh() {
        int w = getWidth();
        if (w <= 0) return;
        builtWidth = w;
        Context c = getContext();
        col.removeAllViews();
        View top = new View(c);
        col.addView(top, new LinearLayout.LayoutParams(1, home.insetTop + Ui.dp(16)));

        FauxBar bar = new FauxBar(c, "App Library");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(w - Ui.dp(32), Ui.dp(46));
        blp.leftMargin = Ui.dp(16);
        col.addView(bar, blp);
        bar.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                openList();
            }
        });
        View sp = new View(c);
        col.addView(sp, new LinearLayout.LayoutParams(1, Ui.dp(18)));

        ArrayList<Object[]> cards = new ArrayList<Object[]>();
        cards.add(new Object[]{"Suggestions", Stats.suggestions(4), Boolean.TRUE});
        cards.add(new Object[]{"Recently Added", Stats.recent(4), Boolean.TRUE});
        ArrayList<ArrayList<AppInfo>> groups = new ArrayList<ArrayList<AppInfo>>();
        for (int g = 0; g < Apps.GROUPS.length; g++) groups.add(new ArrayList<AppInfo>());
        for (AppInfo a : Apps.all) groups.get(Apps.group(a)).add(a);
        ArrayList<Integer> order = new ArrayList<Integer>();
        for (int g = 0; g < groups.size(); g++) if (!groups.get(g).isEmpty()) order.add(g);
        final ArrayList<ArrayList<AppInfo>> gg = groups;
        Collections.sort(order, new Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                int d = gg.get(b).size() - gg.get(a).size();
                if (d != 0) return d;
                return a - b;
            }
        });
        for (int g : order) cards.add(new Object[]{Apps.GROUPS[g], groups.get(g), Boolean.FALSE});

        int margin = Ui.dp(16), gapX = Ui.dp(18);
        int cardW = (w - 2 * margin - gapX) / 2;
        int cardH = cardW + Ui.dp(26);
        for (int i = 0; i < cards.size(); i += 2) {
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int k = 0; k < 2 && i + k < cards.size(); k++) {
                Object[] d = cards.get(i + k);
                @SuppressWarnings("unchecked")
                List<AppInfo> apps = (List<AppInfo>) d[1];
                CategoryCard cc = new CategoryCard(c, home, (String) d[0], apps, ((Boolean) d[2]).booleanValue());
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardW, cardH);
                lp.leftMargin = k == 0 ? margin : gapX;
                lp.bottomMargin = Ui.dp(14);
                row.addView(cc, lp);
            }
            col.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        View bottom = new View(c);
        col.addView(bottom, new LinearLayout.LayoutParams(1, home.insetBottom + Ui.dp(60)));
    }

    void openList() {
        if (list != null) return;
        list = new LibraryList(getContext(), home, this);
        addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        list.open();
    }
}

/** The App Library's A-Z list with a search field and a side index. */
final class LibraryList extends FrameLayout {
    private final HomeLayout home;
    private final LibraryView owner;
    private final EditText input;
    private final LinearLayout rows;
    private final ScrollView sv;
    private final ArrayList<String> letters = new ArrayList<String>();
    private final ArrayList<View> letterViews = new ArrayList<View>();

    LibraryList(Context c, HomeLayout home, LibraryView owner) {
        super(c);
        this.home = home;
        this.owner = owner;
        setBackgroundColor(0x00000000);
        setClickable(true);

        FrameLayout bar = new FrameLayout(c);
        bar.setBackground(Ui.round(Prefs.effective(c) == Prefs.DARK ? 0x66202024 : 0x59FFFFFF, Ui.dpf(23)));
        FrameLayout.LayoutParams blp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(46));
        blp.leftMargin = Ui.dp(16);
        blp.rightMargin = Ui.dp(84);
        blp.topMargin = home.insetTop + Ui.dp(16);
        addView(bar, blp);
        input = new EditText(c);
        input.setHint("App Library");
        input.setHintTextColor(0x99FFFFFF);
        input.setTextColor(0xFFFFFFFF);
        input.setTextSize(17);
        input.setBackground(null);
        input.setSingleLine(true);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        ilp.leftMargin = Ui.dp(46);
        ilp.rightMargin = Ui.dp(12);
        bar.addView(input, ilp);
        Views.GlyphView mg = new Views.GlyphView(c, Glyphs.SEARCH, 0xCCFFFFFF);
        FrameLayout.LayoutParams glp = new FrameLayout.LayoutParams(Ui.dp(20), Ui.dp(20));
        glp.leftMargin = Ui.dp(16);
        glp.gravity = Gravity.CENTER_VERTICAL;
        bar.addView(mg, glp);

        TextView cancel = Views.text(c, "Cancel", 17, 0xFFFFFFFF, false);
        cancel.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(Ui.dp(76), Ui.dp(46));
        clp.gravity = Gravity.RIGHT | Gravity.TOP;
        clp.topMargin = home.insetTop + Ui.dp(16);
        addView(cancel, clp);
        cancel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                close();
            }
        });

        sv = new ScrollView(c);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        rows = new LinearLayout(c);
        rows.setOrientation(LinearLayout.VERTICAL);
        sv.addView(rows, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams slp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        slp.topMargin = home.insetTop + Ui.dp(72);
        addView(sv, slp);

        input.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c2) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c2) {
                fill(s.toString().trim());
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        fill("");
        addIndex(c);
    }

    private void addIndex(Context c) {
        final LinearLayout idx = new LinearLayout(c);
        idx.setOrientation(LinearLayout.VERTICAL);
        idx.setGravity(Gravity.CENTER);
        for (int i = 0; i < letters.size(); i++) {
            TextView t = Views.text(c, letters.get(i), 11, 0xFFFFFFFF, true);
            t.setGravity(Gravity.CENTER);
            idx.addView(t, new LinearLayout.LayoutParams(Ui.dp(24), 0, 1f));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(Ui.dp(26), ViewGroup.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.RIGHT;
        lp.topMargin = home.insetTop + Ui.dp(84);
        lp.bottomMargin = home.insetBottom + Ui.dp(90);
        addView(idx, lp);
        idx.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (letters.isEmpty()) return true;
                int n = letters.size();
                int i = (int) Math.max(0, Math.min(n - 1, e.getY() / Math.max(1f, idx.getHeight()) * n));
                if (i < letterViews.size()) sv.scrollTo(0, letterViews.get(i).getTop());
                return true;
            }
        });
    }

    private void fill(String q) {
        rows.removeAllViews();
        letters.clear();
        letterViews.clear();
        String lq = q.toLowerCase(Locale.getDefault());
        String cur = "";
        Context c = getContext();
        for (final AppInfo a : Apps.all) {
            if (lq.length() > 0 && !a.label.toLowerCase(Locale.getDefault()).contains(lq)) continue;
            String l = a.label.length() == 0 ? "#" : a.label.substring(0, 1).toUpperCase(Locale.getDefault());
            if (!Character.isLetter(l.charAt(0))) l = "#";
            if (!l.equals(cur)) {
                cur = l;
                TextView t = Views.text(c, l, 14, 0xAAFFFFFF, true);
                t.setPadding(Ui.dp(20), Ui.dp(12), 0, Ui.dp(2));
                rows.addView(t, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                letters.add(l);
                letterViews.add(t);
            }
            AppRow r = new AppRow(c, a, a.label, false);
            Views.pressable(r, new Runnable() {
                @Override
                public void run() {
                    home.launch(a, input);
                }
            });
            r.setLongClickable(true);
            r.setOnLongClickListener(new OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    Ui.haptic(v);
                    home.libraryLongPress(a);
                    return true;
                }
            });
            rows.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(58)));
        }
        View pad = new View(c);
        rows.addView(pad, new LinearLayout.LayoutParams(1, home.insetBottom + Ui.dp(100)));
    }

    void open() {
        setAlpha(0f);
        animate().alpha(1f).setDuration(220).start();
        input.postDelayed(new Runnable() {
            @Override
            public void run() {
                input.requestFocus();
                try {
                    android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                            getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
                    imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
                } catch (Throwable ignored) {
                }
            }
        }, 120);
    }

    void close() {
        try {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            imm.hideSoftInputFromWindow(input.getWindowToken(), 0);
        } catch (Throwable ignored) {
        }
        animate().alpha(0f).setDuration(180).withEndAction(new Runnable() {
            @Override
            public void run() {
                owner.closeList();
            }
        }).start();
    }
}
