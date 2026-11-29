package com.ioslike.launcher;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.CompoundButton;
import android.content.res.ColorStateList;

import java.util.ArrayList;
import java.util.List;

/** The big glass sheets: Customize (appearance, liquid glass tuning, wallpaper) and the widget gallery. */
final class Sheets {
    private static final int WHITE = 0xFFFFFFFF, DIM = 0xAAFFFFFF, BLUE = 0xFF64B5FF;

    // ------------------------------------------------------------ small building blocks

    private static TextView header(Context c, String s) {
        TextView t = Views.text(c, s.toUpperCase(), 12, DIM, true);
        t.setPadding(Ui.dp(4), Ui.dp(20), 0, Ui.dp(8));
        return t;
    }

    private static LinearLayout card(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(Ui.round(0x26FFFFFF, Ui.dpf(16)));
        return l;
    }

    private static View divider(Context c) {
        View d = new View(c);
        d.setBackgroundColor(0x26FFFFFF);
        return d;
    }

    interface FloatSet {
        void set(float v);
    }

    interface BoolSet {
        void set(boolean v);
    }

    interface IntSet {
        void set(int v);
    }

    private static View switchRow(Context c, String label, boolean on, final BoolSet cb) {
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(16), 0, Ui.dp(14), 0);
        row.addView(Views.text(c, label, 16, WHITE, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(c);
        sw.setChecked(on);
        try {
            sw.setThumbTintList(ColorStateList.valueOf(WHITE));
            sw.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}},
                    new int[]{0xFF34C759, 0x66FFFFFF}));
        } catch (Throwable ignored) {
        }
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton b, boolean v) {
                cb.set(v);
            }
        });
        row.addView(sw);
        row.setMinimumHeight(Ui.dp(52));
        return row;
    }

    private static View seekRow(Context c, String label, float min, float max, float value, final String fmt, final FloatSet cb) {
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(4));
        LinearLayout top = new LinearLayout(c);
        top.addView(Views.text(c, label, 16, WHITE, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView val = Views.text(c, String.format(fmt, value), 14, DIM, false);
        top.addView(val);
        col.addView(top);
        final SeekBar sb = new SeekBar(c);
        final float lo = min, hi = max;
        sb.setMax(1000);
        sb.setProgress(Math.round((value - lo) / (hi - lo) * 1000f));
        try {
            sb.setProgressTintList(ColorStateList.valueOf(0xFF64B5FF));
            sb.setThumbTintList(ColorStateList.valueOf(WHITE));
        } catch (Throwable ignored) {
        }
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                float v = lo + (hi - lo) * p / 1000f;
                val.setText(String.format(fmt, v));
                if (fromUser) cb.set(v);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        col.addView(sb, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(34)));
        return col;
    }

    /** Pill selector: Light / Dark / Tinted / Auto. */
    private static final class Segmented extends View {
        private final String[] names;
        private int sel;
        private final IntSet cb;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        Segmented(Context c, String[] names, int sel, IntSet cb) {
            super(c);
            this.names = names;
            this.sel = sel;
            this.cb = cb;
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth() / (float) names.length, h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x26FFFFFF);
            r.set(0, 0, getWidth(), h);
            c.drawRoundRect(r, h / 2f, h / 2f, p);
            r.set(sel * w + Ui.dpf(3), Ui.dpf(3), (sel + 1) * w - Ui.dpf(3), h - Ui.dpf(3));
            p.setColor(0x66FFFFFF);
            c.drawRoundRect(r, h / 2f, h / 2f, p);
            p.setColor(WHITE);
            p.setTextSize(Ui.dpf(14));
            p.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            p.setTextAlign(Paint.Align.CENTER);
            Paint.FontMetrics fm = p.getFontMetrics();
            for (int i = 0; i < names.length; i++) c.drawText(names[i], i * w + w / 2f, h / 2f - (fm.ascent + fm.descent) / 2f, p);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                int i = (int) Math.max(0, Math.min(names.length - 1, e.getX() / (getWidth() / (float) names.length)));
                if (i != sel) {
                    sel = i;
                    invalidate();
                    cb.set(i);
                }
            }
            return super.onTouchEvent(e);
        }
    }

    private static View buttonRow(Context c, String label, boolean red, Runnable run) {
        TextView t = Views.text(c, label, 16, red ? 0xFFFF6961 : BLUE, false);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
        Views.pressable(t, run);
        t.setMinimumHeight(Ui.dp(52));
        return t;
    }

    // ------------------------------------------------------------ Customize

    static SheetOverlay customize(final HomeLayout h) {
        final Context c = h.getContext();
        final SheetOverlay[] self = new SheetOverlay[1];
        ScrollView sv = new ScrollView(c);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(24));
        sv.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout title = new LinearLayout(c);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(Ui.dp(4), Ui.dp(14), Ui.dp(4), 0);
        title.addView(Views.text(c, "Customize", 22, WHITE, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView done = Views.text(c, "Done", 17, BLUE, true);
        done.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.dismissOverlay(self[0]);
            }
        });
        title.addView(done);
        col.addView(title);

        // --- appearance
        col.addView(header(c, "Icons"));
        final LinearLayout app = card(c);
        final LinearLayout hueHolder = new LinearLayout(c);
        hueHolder.setOrientation(LinearLayout.VERTICAL);
        col.addView(new Segmented(c, new String[]{"Light", "Dark", "Tinted", "Auto"}, Prefs.style, new IntSet() {
            @Override
            public void set(int v) {
                Prefs.style = v;
                Prefs.save();
                hueHolder.setVisibility(v == Prefs.TINTED ? View.VISIBLE : View.GONE);
                h.restyleAll();
            }
        }), new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(40)));
        hueHolder.addView(seekRow(c, "Tint colour", 0f, 360f, Prefs.hue, "%.0f°", new FloatSet() {
            @Override
            public void set(float v) {
                Prefs.hue = v;
                Prefs.save();
                h.restyleAll();
            }
        }));
        hueHolder.setVisibility(Prefs.style == Prefs.TINTED ? View.VISIBLE : View.GONE);
        app.addView(hueHolder);
        app.addView(switchRow(c, "Large icons", Prefs.large, new BoolSet() {
            @Override
            public void set(boolean v) {
                Prefs.large = v;
                Prefs.save();
                h.restyleAll();
            }
        }));
        app.addView(divider(c));
        app.addView(switchRow(c, "Notification badges", Prefs.badges, new BoolSet() {
            @Override
            public void set(boolean v) {
                Prefs.badges = v;
                Prefs.save();
                h.refreshBadges();
            }
        }));
        if (!NotifListener.enabled(c)) {
            app.addView(divider(c));
            app.addView(buttonRow(c, "Allow notification access…", false, new Runnable() {
                @Override
                public void run() {
                    try {
                        Intent i = new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS");
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        c.startActivity(i);
                    } catch (Throwable ignored) {
                    }
                }
            }));
        }
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.topMargin = Ui.dp(10);
        col.addView(app, clp);

        // --- liquid glass
        col.addView(header(c, "Liquid Glass"));
        LinearLayout lg = card(c);
        lg.addView(switchRow(c, "Liquid Glass", Prefs.liquid, new BoolSet() {
            @Override
            public void set(boolean v) {
                Prefs.liquid = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(divider(c));
        lg.addView(seekRow(c, "Thickness", 4f, 48f, Prefs.glassThick, "%.0f", new FloatSet() {
            @Override
            public void set(float v) {
                Prefs.glassThick = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(seekRow(c, "Bend", 0f, 1.5f, Prefs.glassBend, "%.2f", new FloatSet() {
            @Override
            public void set(float v) {
                Prefs.glassBend = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(seekRow(c, "Colour split", 0f, 0.5f, Prefs.glassSplit, "%.2f", new FloatSet() {
            @Override
            public void set(float v) {
                Prefs.glassSplit = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(seekRow(c, "Frost", 0f, 1f, Prefs.glassFrost, "%.2f", new FloatSet() {
            @Override
            public void set(float v) {
                Prefs.glassFrost = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(seekRow(c, "Opacity", 0f, 1f, Prefs.glassOpacity, "%.2f", new FloatSet() {
            @Override
            public void set(float v) {
                Prefs.glassOpacity = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(divider(c));
        lg.addView(switchRow(c, "Moving shine", Prefs.glassShine, new BoolSet() {
            @Override
            public void set(boolean v) {
                Prefs.glassShine = v;
                Prefs.save();
                h.glass.restyle();
            }
        }));
        lg.addView(divider(c));
        lg.addView(buttonRow(c, "Reset glass to defaults", false, new Runnable() {
            @Override
            public void run() {
                Prefs.resetGlass();
                h.glass.restyle();
                h.dismissOverlay(self[0]);
                Ui.H.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        h.openCustomize();
                    }
                }, 320);
            }
        }));
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        col.addView(lg, llp);

        // --- wallpaper
        col.addView(header(c, "Wallpaper"));
        LinearLayout wp = card(c);
        TextView status = Views.text(c, WallpaperStore.hasCopy(c)
                ? "The glass is bending the launcher's copy of your wallpaper."
                : "No wallpaper copy yet – the glass can only bend icons until you add one.", 14, DIM, false);
        status.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(10));
        wp.addView(status);
        wp.addView(divider(c));
        wp.addView(buttonRow(c, "Copy current system wallpaper", false, new Runnable() {
            @Override
            public void run() {
                h.dismissOverlay(self[0]);
                h.act.updateWallpaperCopy();
            }
        }));
        wp.addView(divider(c));
        wp.addView(buttonRow(c, "Choose a photo…", false, new Runnable() {
            @Override
            public void run() {
                h.act.pickPhoto();
            }
        }));
        col.addView(wp, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        int sheetH = Math.min(Math.round(h.getHeight() * 0.82f), h.getHeight() - h.insetTop - Ui.dp(40));
        self[0] = new SheetOverlay(h, sv, sheetH);
        return self[0];
    }

    // ------------------------------------------------------------ widget gallery

    static SheetOverlay widgetPicker(final HomeLayout h, final boolean toToday) {
        final Context c = h.getContext();
        final SheetOverlay[] self = new SheetOverlay[1];
        ScrollView sv = new ScrollView(c);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(Ui.dp(16), Ui.dp(8), Ui.dp(16), Ui.dp(24));
        sv.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout title = new LinearLayout(c);
        title.setGravity(Gravity.CENTER_VERTICAL);
        title.setPadding(Ui.dp(4), Ui.dp(14), Ui.dp(4), 0);
        title.addView(Views.text(c, "Add Widget", 22, WHITE, true), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView cancel = Views.text(c, "Cancel", 17, BLUE, false);
        cancel.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(4), Ui.dp(8));
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                h.dismissOverlay(self[0]);
            }
        });
        title.addView(cancel);
        col.addView(title);
        TextView where = Views.text(c, toToday ? "Adds to the Today page" : "Adds to this Home Screen page", 13, DIM, false);
        where.setPadding(Ui.dp(4), Ui.dp(2), 0, 0);
        col.addView(where);

        int[] kinds = {Item.W_CLOCK, Item.W_DATE, Item.W_CALENDAR, Item.W_BATTERY, Item.W_APPS, Item.W_TODAY};
        col.addView(header(c, "iOS-style widgets"));
        LinearLayout built = card(c);
        for (int k = 0; k < kinds.length; k++) {
            final int kind = kinds[k];
            if (k > 0) built.addView(divider(c));
            LinearLayout row = new LinearLayout(c);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setPadding(Ui.dp(16), Ui.dp(12), Ui.dp(16), Ui.dp(12));
            row.addView(Views.text(c, Item.widgetName(kind), 17, WHITE, true));
            TextView b = Views.text(c, Item.widgetBlurb(kind), 13, DIM, false);
            b.setPadding(0, Ui.dp(2), 0, Ui.dp(8));
            row.addView(b);
            LinearLayout chips = new LinearLayout(c);
            int[][] sizes = Item.sizesFor(kind);
            for (int s = 0; s < sizes.length; s++) {
                final int sx = sizes[s][0], sy = sizes[s][1];
                TextView chip = Views.text(c, Item.sizeName(sx, sy) + "  " + sx + "×" + sy, 14, WHITE, true);
                chip.setGravity(Gravity.CENTER);
                chip.setBackground(Ui.round(0x40FFFFFF, Ui.dpf(17)));
                chip.setPadding(Ui.dp(14), 0, Ui.dp(14), 0);
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        h.dismissOverlay(self[0]);
                        h.addWidgetItem(Item.widget(kind, sx, sy), toToday);
                    }
                });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(34));
                lp.rightMargin = Ui.dp(8);
                chips.addView(chip, lp);
            }
            row.addView(chips);
            built.addView(row);
        }
        col.addView(built);

        // Android widgets
        List<AppWidgetProviderInfo> list = new ArrayList<AppWidgetProviderInfo>();
        try {
            list = AppWidgetManager.getInstance(c).getInstalledProviders();
        } catch (Throwable ignored) {
        }
        if (!list.isEmpty()) {
            col.addView(header(c, "Android widgets"));
            LinearLayout and = card(c);
            boolean first = true;
            for (final AppWidgetProviderInfo info : list) {
                String name;
                try {
                    name = String.valueOf(info.loadLabel(c.getPackageManager()));
                } catch (Throwable t) {
                    name = info.provider.getShortClassName();
                }
                final float dpW = info.minWidth / Ui.density, dpH = info.minHeight / Ui.density;
                final int sx = Math.max(1, Math.min(4, Math.round((dpW + 30f) / 70f)));
                final int sy = Math.max(1, Math.min(6, Math.round((dpH + 30f) / 70f)));
                if (!first) and.addView(divider(c));
                first = false;
                LinearLayout row = new LinearLayout(c);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(Ui.dp(16), 0, Ui.dp(16), 0);
                row.addView(Views.text(c, name, 16, WHITE, false), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                row.addView(Views.text(c, sx + "×" + sy, 14, DIM, false));
                Views.pressable(row, new Runnable() {
                    @Override
                    public void run() {
                        h.dismissOverlay(self[0]);
                        h.act.requestAddWidget(info, sx, sy, toToday);
                    }
                });
                and.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(52)));
            }
            col.addView(and);
        }

        int sheetH = Math.min(Math.round(h.getHeight() * 0.82f), h.getHeight() - h.insetTop - Ui.dp(40));
        self[0] = new SheetOverlay(h, sv, sheetH);
        return self[0];
    }
}
