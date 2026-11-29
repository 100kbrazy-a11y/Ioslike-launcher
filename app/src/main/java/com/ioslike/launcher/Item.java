package com.ioslike.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

/** One thing that lives on a page: an app, a folder, a widget, or a transient drag placeholder. */
final class Item {
    static final int APP = 0, FOLDER = 1, WIDGET = 2, PLACEHOLDER = 3;

    static final int W_CLOCK = 1, W_DATE = 2, W_CALENDAR = 3, W_BATTERY = 4, W_APPS = 5, W_TODAY = 6;
    static final int W_ANDROID = 100;

    private static long seq = System.currentTimeMillis() * 1000L;

    long id = seq++;
    int type;
    String pkg = "", cls = "", label = "";
    int spanX = 1, spanY = 1;
    int kind;
    int awid = -1;
    String provider = "";
    final ArrayList<Item> kids = new ArrayList<Item>();

    static Item app(AppInfo a) {
        Item i = new Item();
        i.type = APP;
        i.pkg = a.pkg;
        i.cls = a.cls;
        i.label = a.label;
        return i;
    }

    static Item folder(String name) {
        Item i = new Item();
        i.type = FOLDER;
        i.label = name;
        return i;
    }

    static Item widget(int kind, int sx, int sy) {
        Item i = new Item();
        i.type = WIDGET;
        i.kind = kind;
        i.spanX = sx;
        i.spanY = sy;
        return i;
    }

    static Item placeholder(Item like) {
        Item i = new Item();
        i.type = PLACEHOLDER;
        if (like != null && like.type == WIDGET) {
            i.spanX = like.spanX;
            i.spanY = like.spanY;
        }
        return i;
    }

    String key() {
        return pkg + "/" + cls;
    }

    AppInfo info() {
        return type == APP ? Apps.find(pkg, cls) : null;
    }

    boolean isWidget() {
        return type == WIDGET;
    }

    static String sizeName(int sx, int sy) {
        if (sx <= 2 && sy <= 2) return "Small";
        if (sy <= 2) return "Medium";
        if (sy <= 4) return "Large";
        return "Extra Large";
    }

    /** Selectable sizes (cols x rows) per built-in widget kind. */
    static int[][] sizesFor(int kind) {
        switch (kind) {
            case W_CLOCK:
            case W_DATE:
                return new int[][]{{2, 2}};
            case W_CALENDAR:
                return new int[][]{{4, 2}, {4, 4}};
            case W_BATTERY:
                return new int[][]{{2, 2}, {4, 2}};
            case W_APPS:
                return new int[][]{{4, 2}};
            case W_TODAY:
                return new int[][]{{4, 6}};
            default:
                return new int[][]{{2, 2}, {4, 2}, {4, 4}, {4, 6}};
        }
    }

    static String widgetName(int kind) {
        switch (kind) {
            case W_CLOCK: return "Clock";
            case W_DATE: return "Date";
            case W_CALENDAR: return "Calendar";
            case W_BATTERY: return "Batteries";
            case W_APPS: return "Siri Suggestions";
            case W_TODAY: return "Today";
            default: return "Widget";
        }
    }

    static String widgetBlurb(int kind) {
        switch (kind) {
            case W_CLOCK: return "An analog clock";
            case W_DATE: return "Today's date at a glance";
            case W_CALENDAR: return "This week or the whole month";
            case W_BATTERY: return "Battery level and charging state";
            case W_APPS: return "Apps you're likely to open next";
            case W_TODAY: return "A full-page day dashboard";
            default: return "";
        }
    }

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("t", type);
        o.put("p", pkg);
        o.put("c", cls);
        o.put("l", label);
        o.put("sx", spanX);
        o.put("sy", spanY);
        o.put("k", kind);
        o.put("w", awid);
        o.put("pr", provider);
        if (!kids.isEmpty()) {
            JSONArray a = new JSONArray();
            for (Item k : kids) {
                if (k.type == PLACEHOLDER) continue;
                a.put(k.toJson());
            }
            o.put("ch", a);
        }
        return o;
    }

    static Item fromJson(JSONObject o) throws JSONException {
        Item i = new Item();
        i.type = o.optInt("t", APP);
        i.pkg = o.optString("p", "");
        i.cls = o.optString("c", "");
        i.label = o.optString("l", "");
        i.spanX = o.optInt("sx", 1);
        i.spanY = o.optInt("sy", 1);
        i.kind = o.optInt("k", 0);
        i.awid = o.optInt("w", -1);
        i.provider = o.optString("pr", "");
        JSONArray ch = o.optJSONArray("ch");
        if (ch != null) {
            for (int n = 0; n < ch.length(); n++) i.kids.add(fromJson(ch.getJSONObject(n)));
        }
        return i;
    }
}
