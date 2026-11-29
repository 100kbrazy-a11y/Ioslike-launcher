package com.ioslike.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Environment;
import android.os.StatFs;
import android.provider.AlarmClock;
import android.view.MotionEvent;
import android.view.View;

import java.text.DateFormatSymbols;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Self-drawn widgets: Clock, Date, Calendar, Batteries, Siri Suggestions and the XL "Today" dashboard. */
final class BuiltinWidgetView extends View {
    private static final int RED = 0xFFFF3B30, ORANGE = 0xFFFF9500, GREEN = 0xFF34C759;

    private static final Typeface MED = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface LIGHT = Typeface.create("sans-serif-light", Typeface.NORMAL);
    private static final Typeface REG = Typeface.create("sans-serif", Typeface.NORMAL);

    private final HomeLayout home;
    private final Item item;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private int battery = -1;
    private boolean charging;
    private float downX, downY;
    private final float[] appX = new float[4];
    private final AppInfo[] appInfos = new AppInfo[4];
    private boolean attached;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            readBattery();
            invalidate();
            if (attached) postDelayed(this, item.kind == Item.W_CLOCK ? 1000 : 20000);
        }
    };

    BuiltinWidgetView(Context c, HomeLayout home, Item item) {
        super(c);
        this.home = home;
        this.item = item;
        setClickable(true);
        setLongClickable(true);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        attached = true;
        post(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        attached = false;
        removeCallbacks(tick);
    }

    private void readBattery() {
        try {
            Intent i = getContext().registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return;
            int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
            int status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            battery = level < 0 ? -1 : Math.round(level * 100f / Math.max(1, scale));
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ touch

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            downX = e.getX();
            downY = e.getY();
        }
        if (e.getActionMasked() == MotionEvent.ACTION_UP && isPressed()) {
            float dx = e.getX() - downX, dy = e.getY() - downY;
            if (dx * dx + dy * dy < Ui.dpf(12) * Ui.dpf(12)) tapped(e.getX(), e.getY());
        }
        return super.onTouchEvent(e);
    }

    private void tapped(float x, float y) {
        try {
            if (item.kind == Item.W_APPS) {
                for (int i = 0; i < 4; i++) {
                    if (appInfos[i] != null && Math.abs(x - appX[i]) < getWidth() / 8f) {
                        home.launch(appInfos[i], this);
                        return;
                    }
                }
                return;
            }
            Intent in;
            if (item.kind == Item.W_CLOCK) {
                in = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
            } else if (item.kind == Item.W_BATTERY) {
                in = new Intent(Intent.ACTION_POWER_USAGE_SUMMARY);
            } else {
                in = new Intent(Intent.ACTION_VIEW, Uri.parse("content://com.android.calendar/time/" + System.currentTimeMillis()));
            }
            in.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(in);
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ drawing

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        boolean dark = Prefs.effective(getContext()) == Prefs.DARK;
        boolean clock = item.kind == Item.W_CLOCK;
        int bg = clock ? 0xFF1C1C1E : (dark ? 0xF21C1C1E : 0xF5FFFFFF);
        int fg = (clock || dark) ? 0xFFFFFFFF : 0xFF111114;
        int sub = (clock || dark) ? 0xFF98989F : 0xFF6C6C70;
        int track = (clock || dark) ? 0x33FFFFFF : 0x1F000000;

        p.setStyle(Paint.Style.FILL);
        p.setColor(bg);
        r.set(0, 0, w, h);
        c.drawRoundRect(r, Ui.dpf(22), Ui.dpf(22), p);

        switch (item.kind) {
            case Item.W_CLOCK:
                drawClock(c, w, h);
                break;
            case Item.W_DATE:
                drawDate(c, w, h, fg, sub);
                break;
            case Item.W_CALENDAR:
                if (item.spanY <= 2) drawWeek(c, w, h, fg, sub);
                else drawCalendarCard(c, 0, 0, w, h, fg, sub);
                break;
            case Item.W_BATTERY:
                drawBatteryCard(c, w, h, fg, sub, track);
                break;
            case Item.W_APPS:
                drawApps(c, w, h, fg, sub);
                break;
            case Item.W_TODAY:
                drawToday(c, w, h, fg, sub, track);
                break;
            default:
                break;
        }
    }

    private void text(Canvas c, String s, float x, float y, float size, int color, Typeface tf, Paint.Align al) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setTextSize(size);
        p.setTypeface(tf);
        p.setTextAlign(al);
        c.drawText(s, x, y, p);
    }

    // ---- clock

    private void drawClock(Canvas c, float w, float h) {
        Calendar cal = Calendar.getInstance();
        float sec = cal.get(Calendar.SECOND);
        float min = cal.get(Calendar.MINUTE) + sec / 60f;
        float hr = cal.get(Calendar.HOUR) + min / 60f;
        float cx = w / 2f, cy = h / 2f;
        float R = Math.min(w, h) / 2f - Ui.dpf(13);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 0; i < 60; i++) {
            boolean big = i % 5 == 0;
            double a = Math.PI * 2 * i / 60;
            float len = big ? Ui.dpf(6) : Ui.dpf(3);
            p.setStrokeWidth(big ? Ui.dpf(1.8f) : Ui.dpf(0.9f));
            p.setColor(big ? 0xFFFFFFFF : 0x80FFFFFF);
            float x1 = cx + (float) Math.sin(a) * R, y1 = cy - (float) Math.cos(a) * R;
            float x2 = cx + (float) Math.sin(a) * (R - len), y2 = cy - (float) Math.cos(a) * (R - len);
            c.drawLine(x1, y1, x2, y2, p);
        }
        String[] nums = {"12", "3", "6", "9"};
        float[][] pos = {{0, -1}, {1, 0}, {0, 1}, {-1, 0}};
        for (int i = 0; i < 4; i++) {
            float tx = cx + pos[i][0] * R * 0.66f, ty = cy + pos[i][1] * R * 0.66f;
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(MED);
            p.setTextSize(R * 0.27f);
            p.setTextAlign(Paint.Align.CENTER);
            p.setColor(0xFFFFFFFF);
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(nums[i], tx, ty - (fm.ascent + fm.descent) / 2f, p);
        }
        hand(c, cx, cy, hr / 12f * 360f, R * 0.5f, Ui.dpf(4), 0xFFFFFFFF);
        hand(c, cx, cy, min / 60f * 360f, R * 0.76f, Ui.dpf(3), 0xFFFFFFFF);
        hand(c, cx, cy, sec / 60f * 360f, R * 0.82f, Ui.dpf(1.4f), ORANGE);
        p.setStyle(Paint.Style.FILL);
        p.setColor(ORANGE);
        c.drawCircle(cx, cy, Ui.dpf(3.2f), p);
    }

    private void hand(Canvas c, float cx, float cy, float deg, float len, float width, int color) {
        double a = Math.toRadians(deg);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(width);
        p.setColor(color);
        c.drawLine(cx, cy, cx + (float) Math.sin(a) * len, cy - (float) Math.cos(a) * len, p);
    }

    // ---- date

    private void drawDate(Canvas c, float w, float h, int fg, int sub) {
        Date now = new Date();
        float pad = Ui.dpf(14);
        String dow = new SimpleDateFormat("EEEE", Locale.getDefault()).format(now).toUpperCase(Locale.getDefault());
        String day = new SimpleDateFormat("d", Locale.getDefault()).format(now);
        String month = new SimpleDateFormat("MMMM", Locale.getDefault()).format(now);
        text(c, dow, pad, pad + Ui.dpf(13), Ui.dpf(13), RED, MED, Paint.Align.LEFT);
        text(c, day, pad - Ui.dpf(2), h * 0.66f, Math.min(h * 0.46f, Ui.dpf(64)), fg, LIGHT, Paint.Align.LEFT);
        text(c, month, pad, h - pad, Ui.dpf(13), sub, MED, Paint.Align.LEFT);
    }

    // ---- calendar

    private String[] weekdayLetters(int first) {
        String[] sw = new DateFormatSymbols().getShortWeekdays();
        String[] out = new String[7];
        for (int i = 0; i < 7; i++) {
            int idx = ((first - 1 + i) % 7) + 1;
            String s = sw[idx];
            out[i] = s == null || s.length() == 0 ? "?" : s.substring(0, 1).toUpperCase(Locale.getDefault());
        }
        return out;
    }

    /** Week strip for the 4x2 size. */
    private void drawWeek(Canvas c, float w, float h, int fg, int sub) {
        Calendar cal = Calendar.getInstance();
        float pad = Ui.dpf(14);
        String head = new SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(cal.getTime());
        text(c, head.toUpperCase(Locale.getDefault()), pad, pad + Ui.dpf(11), Ui.dpf(12), RED, MED, Paint.Align.LEFT);
        int first = cal.getFirstDayOfWeek();
        int todayDow = cal.get(Calendar.DAY_OF_WEEK);
        int offset = (todayDow - first + 7) % 7;
        Calendar d = (Calendar) cal.clone();
        d.add(Calendar.DAY_OF_MONTH, -offset);
        String[] letters = weekdayLetters(first);
        float colW = (w - 2 * pad) / 7f;
        float top = h * 0.5f;
        for (int i = 0; i < 7; i++) {
            float cx = pad + colW * (i + 0.5f);
            text(c, letters[i], cx, top, Ui.dpf(11), sub, MED, Paint.Align.CENTER);
            boolean today = i == offset;
            float cy = top + Ui.dpf(24);
            if (today) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(RED);
                c.drawCircle(cx, cy - Ui.dpf(5), Ui.dpf(15), p);
            }
            text(c, String.valueOf(d.get(Calendar.DAY_OF_MONTH)), cx, cy, Ui.dpf(16), today ? 0xFFFFFFFF : fg, today ? MED : REG, Paint.Align.CENTER);
            d.add(Calendar.DAY_OF_MONTH, 1);
        }
    }

    /** Month grid card (4x4), also reused inside the Today widget. */
    private void drawCalendarCard(Canvas c, float l, float t, float rr, float b, int fg, int sub) {
        float pad = Ui.dpf(14);
        Calendar cal = Calendar.getInstance();
        String title = new SimpleDateFormat("MMMM", Locale.getDefault()).format(cal.getTime());
        String year = new SimpleDateFormat("yyyy", Locale.getDefault()).format(cal.getTime());
        text(c, title, l + pad, t + pad + Ui.dpf(17), Ui.dpf(20), RED, MED, Paint.Align.LEFT);
        text(c, year, rr - pad, t + pad + Ui.dpf(17), Ui.dpf(14), sub, MED, Paint.Align.RIGHT);
        drawMonth(c, l + pad, t + pad + Ui.dpf(30), rr - pad, b - pad, fg, sub);
    }

    private void drawMonth(Canvas c, float l, float t, float rr, float b, int fg, int sub) {
        Calendar cal = Calendar.getInstance();
        int today = cal.get(Calendar.DAY_OF_MONTH);
        int first = cal.getFirstDayOfWeek();
        Calendar m = (Calendar) cal.clone();
        m.set(Calendar.DAY_OF_MONTH, 1);
        int lead = (m.get(Calendar.DAY_OF_WEEK) - first + 7) % 7;
        int days = m.getActualMaximum(Calendar.DAY_OF_MONTH);
        int rowsNeeded = (lead + days + 6) / 7;
        float colW = (rr - l) / 7f;
        float rowH = Math.min((b - t) / (rowsNeeded + 1), Ui.dpf(34));
        String[] letters = weekdayLetters(first);
        for (int i = 0; i < 7; i++) {
            text(c, letters[i], l + colW * (i + 0.5f), t + rowH * 0.62f, Ui.dpf(11), sub, MED, Paint.Align.CENTER);
        }
        for (int d = 1; d <= days; d++) {
            int idx = lead + d - 1;
            int col = idx % 7, row = idx / 7 + 1;
            float cx = l + colW * (col + 0.5f), cy = t + rowH * (row + 0.62f);
            boolean isToday = d == today;
            if (isToday) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(RED);
                c.drawCircle(cx, cy - rowH * 0.3f, Math.min(rowH * 0.46f, Ui.dpf(15)), p);
            }
            text(c, String.valueOf(d), cx, cy - Ui.dpf(1), Ui.dpf(14), isToday ? 0xFFFFFFFF : fg, isToday ? MED : REG, Paint.Align.CENTER);
        }
    }

    // ---- battery

    private void ring(Canvas c, float cx, float cy, float R, float stroke, int track, int color, float frac) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(stroke);
        p.setColor(track);
        c.drawCircle(cx, cy, R, p);
        p.setColor(color);
        r.set(cx - R, cy - R, cx + R, cy + R);
        c.drawArc(r, -90, 360f * Ui.clamp(frac, 0.02f, 1f), false, p);
    }

    private void drawBatteryCard(Canvas c, float w, float h, int fg, int sub, int track) {
        float frac = battery < 0 ? 0f : battery / 100f;
        int color = charging ? GREEN : (battery >= 0 && battery <= 20 ? RED : (battery > 20 ? GREEN : sub));
        String pct = battery < 0 ? "--" : battery + "%";
        if (item.spanX <= 2) {
            float R = Math.min(w, h) / 2f - Ui.dpf(26);
            ring(c, w / 2f, h / 2f - Ui.dpf(6), R, Ui.dpf(9), track, color, frac);
            text(c, pct, w / 2f, h / 2f - Ui.dpf(6) + R * 0.2f, R * 0.52f, fg, MED, Paint.Align.CENTER);
            text(c, charging ? "Charging" : "Battery", w / 2f, h - Ui.dpf(12), Ui.dpf(12), sub, MED, Paint.Align.CENTER);
        } else {
            float pad = Ui.dpf(16);
            float R = h / 2f - pad - Ui.dpf(4);
            ring(c, pad + R + Ui.dpf(4), h / 2f, R, Ui.dpf(9), track, color, frac);
            text(c, pct, pad + R + Ui.dpf(4), h / 2f + R * 0.2f, R * 0.5f, fg, MED, Paint.Align.CENTER);
            float tx = pad * 2 + R * 2 + Ui.dpf(14);
            text(c, "BATTERY", tx, h * 0.34f, Ui.dpf(12), sub, MED, Paint.Align.LEFT);
            text(c, charging ? "Charging" : "On battery", tx, h * 0.34f + Ui.dpf(30), Ui.dpf(21), fg, MED, Paint.Align.LEFT);
            text(c, battery < 0 ? "" : (charging ? "Plugged in" : (battery <= 20 ? "Low — plug in soon" : "Looking good")), tx, h * 0.34f + Ui.dpf(52), Ui.dpf(13), sub, REG, Paint.Align.LEFT);
        }
    }

    // ---- siri suggestions

    private void drawApps(Canvas c, float w, float h, int fg, int sub) {
        List<AppInfo> apps = Stats.suggestions(4);
        float pad = Ui.dpf(14);
        text(c, "SUGGESTIONS", pad, pad + Ui.dpf(10), Ui.dpf(11), sub, MED, Paint.Align.LEFT);
        float colW = (w - 2 * pad) / 4f;
        float is = Math.min(Ui.iconSize, colW - Ui.dpf(8));
        float top = h * 0.3f;
        ColorFilter cf = Icons.filter(getContext());
        p.setColorFilter(cf);
        for (int i = 0; i < 4; i++) {
            appInfos[i] = i < apps.size() ? apps.get(i) : null;
            float cx = pad + colW * (i + 0.5f);
            appX[i] = cx;
            if (appInfos[i] == null) continue;
            Bitmap b = Icons.get(appInfos[i], this);
            r.set(cx - is / 2f, top, cx + is / 2f, top + is);
            if (b != null) c.drawBitmap(b, null, r, p);
            String label = appInfos[i].label;
            if (label.length() > 9) label = label.substring(0, 8) + "…";
            text(c, label, cx, top + is + Ui.dpf(15), Ui.dpf(11), fg, MED, Paint.Align.CENTER);
        }
        p.setColorFilter(null);
    }

    // ---- today (extra large)

    private void drawToday(Canvas c, float w, float h, int fg, int sub, int track) {
        Date now = new Date();
        float pad = Ui.dpf(18);
        String dow = new SimpleDateFormat("EEEE", Locale.getDefault()).format(now).toUpperCase(Locale.getDefault());
        String day = new SimpleDateFormat("d", Locale.getDefault()).format(now);
        String full = new SimpleDateFormat("MMMM yyyy", Locale.getDefault()).format(now);
        text(c, dow, pad, pad + Ui.dpf(13), Ui.dpf(14), RED, MED, Paint.Align.LEFT);
        text(c, day, pad - Ui.dpf(2), pad + Ui.dpf(72), Ui.dpf(66), fg, LIGHT, Paint.Align.LEFT);
        text(c, full, w - pad, pad + Ui.dpf(13), Ui.dpf(14), sub, MED, Paint.Align.RIGHT);
        String time = new SimpleDateFormat("h:mm", Locale.getDefault()).format(now);
        text(c, time, w - pad, pad + Ui.dpf(62), Ui.dpf(40), fg, LIGHT, Paint.Align.RIGHT);

        float calTop = pad + Ui.dpf(92);
        float calBottom = h * 0.70f;
        drawMonth(c, pad, calTop, w - pad, calBottom, fg, sub);

        // bottom row: battery + storage
        float rowTop = h * 0.74f;
        float cardH = h - pad - rowTop;
        float half = (w - 2 * pad - Ui.dpf(10)) / 2f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(track);
        r.set(pad, rowTop, pad + half, rowTop + cardH);
        c.drawRoundRect(r, Ui.dpf(16), Ui.dpf(16), p);
        r.set(pad + half + Ui.dpf(10), rowTop, w - pad, rowTop + cardH);
        c.drawRoundRect(r, Ui.dpf(16), Ui.dpf(16), p);

        float frac = battery < 0 ? 0f : battery / 100f;
        int bc = charging ? GREEN : (battery >= 0 && battery <= 20 ? RED : GREEN);
        float R = Math.min(cardH / 2f - Ui.dpf(14), Ui.dpf(30));
        ring(c, pad + Ui.dpf(14) + R, rowTop + cardH / 2f, R, Ui.dpf(7), track, bc, frac);
        text(c, battery < 0 ? "--" : battery + "%", pad + Ui.dpf(14) + R, rowTop + cardH / 2f + Ui.dpf(5), Ui.dpf(13), fg, MED, Paint.Align.CENTER);
        float tx = pad + Ui.dpf(26) + R * 2;
        text(c, "Battery", tx, rowTop + cardH / 2f - Ui.dpf(2), Ui.dpf(14), fg, MED, Paint.Align.LEFT);
        text(c, charging ? "Charging" : "On battery", tx, rowTop + cardH / 2f + Ui.dpf(15), Ui.dpf(12), sub, REG, Paint.Align.LEFT);

        // storage
        float sx = pad + half + Ui.dpf(10) + Ui.dpf(14);
        float used = 0f;
        String info = "";
        try {
            StatFs fs = new StatFs(Environment.getDataDirectory().getPath());
            long total = fs.getBlockCountLong() * fs.getBlockSizeLong();
            long free = fs.getAvailableBlocksLong() * fs.getBlockSizeLong();
            used = total <= 0 ? 0f : (total - free) / (float) total;
            info = String.format(Locale.US, "%.0f GB free", free / 1073741824.0);
        } catch (Throwable ignored) {
        }
        text(c, "Storage", sx, rowTop + cardH / 2f - Ui.dpf(8), Ui.dpf(14), fg, MED, Paint.Align.LEFT);
        float barL = sx, barR = w - pad - Ui.dpf(14), barY = rowTop + cardH / 2f + Ui.dpf(4);
        p.setColor(track);
        r.set(barL, barY, barR, barY + Ui.dpf(7));
        c.drawRoundRect(r, Ui.dpf(4), Ui.dpf(4), p);
        p.setColor(ORANGE);
        r.set(barL, barY, barL + (barR - barL) * Ui.clamp(used, 0.03f, 1f), barY + Ui.dpf(7));
        c.drawRoundRect(r, Ui.dpf(4), Ui.dpf(4), p);
        text(c, info, sx, barY + Ui.dpf(24), Ui.dpf(12), sub, REG, Paint.Align.LEFT);
    }
}
