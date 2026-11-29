package com.ioslike.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;

/**
 * Home-screen data: ordered pages of items, the dock, the Today view widgets, and which apps were
 * removed from the home screen (they stay in the App Library). Includes undo/redo history.
 */
final class Model {
    static final int COLS = 4;
    static final int DOCK_MAX = 4;

    static final class Slots {
        final int[] x, y;
        int placed;

        Slots(int n) {
            x = new int[n];
            y = new int[n];
        }
    }

    final ArrayList<ArrayList<Item>> pages = new ArrayList<ArrayList<Item>>();
    final ArrayList<Item> dock = new ArrayList<Item>();
    final ArrayList<Item> today = new ArrayList<Item>();
    final HashSet<String> hidden = new HashSet<String>();
    int rows = 6;

    private final ArrayList<String> hist = new ArrayList<String>();
    private int histIdx = -1;
    private SharedPreferences sp;

    // ---------------------------------------------------------------- packing

    /** First-fit packing of items (in order) into a cols x rows grid; stops at the first that does not fit. */
    static Slots pack(List<Item> items, int cols, int rows) {
        Slots s = new Slots(items.size());
        boolean[][] occ = new boolean[rows][cols];
        int placed = 0;
        for (int i = 0; i < items.size(); i++) {
            Item it = items.get(i);
            int sx = Math.max(1, Math.min(it.spanX, cols));
            int sy = Math.max(1, Math.min(it.spanY, rows));
            boolean found = false;
            for (int r = 0; r + sy <= rows && !found; r++) {
                for (int c = 0; c + sx <= cols && !found; c++) {
                    boolean free = true;
                    for (int yy = r; yy < r + sy && free; yy++)
                        for (int xx = c; xx < c + sx; xx++)
                            if (occ[yy][xx]) {
                                free = false;
                                break;
                            }
                    if (free) {
                        for (int yy = r; yy < r + sy; yy++)
                            for (int xx = c; xx < c + sx; xx++) occ[yy][xx] = true;
                        s.x[i] = c;
                        s.y[i] = r;
                        found = true;
                    }
                }
            }
            if (!found) break;
            placed++;
        }
        s.placed = placed;
        return s;
    }

    /** Pushes whatever overflows a page onto the front of the next one (creating pages as needed). */
    static void cascade(ArrayList<ArrayList<Item>> pgs, int cols, int rows) {
        for (int p = 0; p < pgs.size(); p++) {
            ArrayList<Item> page = pgs.get(p);
            Slots s = pack(page, cols, rows);
            if (s.placed < page.size()) {
                ArrayList<Item> over = new ArrayList<Item>(page.subList(s.placed, page.size()));
                page.subList(s.placed, page.size()).clear();
                if (p + 1 >= pgs.size()) pgs.add(new ArrayList<Item>());
                pgs.get(p + 1).addAll(0, over);
            }
        }
    }

    void normalize() {
        if (pages.isEmpty()) pages.add(new ArrayList<Item>());
        cascade(pages, COLS, rows);
    }

    void pruneEmptyPages() {
        for (int i = pages.size() - 1; i >= 0 && pages.size() > 1; i--) {
            if (pages.get(i).isEmpty()) pages.remove(i);
        }
    }

    // ---------------------------------------------------------------- load / save

    void load(Context c) {
        sp = c.getSharedPreferences("launcher_layout", Context.MODE_PRIVATE);
        String s = sp.getString("layout", null);
        boolean ok = false;
        if (s != null) {
            try {
                parse(s);
                ok = true;
            } catch (Throwable ignored) {
            }
        }
        if (!ok) buildDefault(c);
        reconcile();
        normalize();
        save();
    }

    private void parse(String s) throws Exception {
        JSONObject o = new JSONObject(s);
        ArrayList<ArrayList<Item>> np = new ArrayList<ArrayList<Item>>();
        JSONArray pa = o.getJSONArray("pages");
        for (int i = 0; i < pa.length(); i++) np.add(readList(pa.getJSONArray(i)));
        ArrayList<Item> nd = readList(o.getJSONArray("dock"));
        ArrayList<Item> nt = readList(o.optJSONArray("today") == null ? new JSONArray() : o.getJSONArray("today"));
        HashSet<String> nh = new HashSet<String>();
        JSONArray ha = o.optJSONArray("hidden");
        if (ha != null) for (int i = 0; i < ha.length(); i++) nh.add(ha.getString(i));
        pages.clear();
        pages.addAll(np);
        dock.clear();
        dock.addAll(nd);
        today.clear();
        today.addAll(nt);
        hidden.clear();
        hidden.addAll(nh);
    }

    private static ArrayList<Item> readList(JSONArray a) throws Exception {
        ArrayList<Item> l = new ArrayList<Item>();
        for (int i = 0; i < a.length(); i++) l.add(Item.fromJson(a.getJSONObject(i)));
        return l;
    }

    private static JSONArray writeList(List<Item> l) throws Exception {
        JSONArray a = new JSONArray();
        for (Item it : l) {
            if (it.type == Item.PLACEHOLDER) continue;
            a.put(it.toJson());
        }
        return a;
    }

    String snapshot() {
        try {
            JSONObject o = new JSONObject();
            JSONArray pa = new JSONArray();
            for (ArrayList<Item> p : pages) pa.put(writeList(p));
            o.put("pages", pa);
            o.put("dock", writeList(dock));
            o.put("today", writeList(today));
            JSONArray ha = new JSONArray();
            for (String h : hidden) ha.put(h);
            o.put("hidden", ha);
            return o.toString();
        } catch (Throwable t) {
            return "{}";
        }
    }

    void save() {
        if (sp != null) sp.edit().putString("layout", snapshot()).apply();
    }

    // ---------------------------------------------------------------- defaults & reconcile

    private void buildDefault(Context c) {
        pages.clear();
        dock.clear();
        today.clear();
        hidden.clear();
        PackageManager pm = c.getPackageManager();
        Intent[] wanted = {
                new Intent(Intent.ACTION_DIAL),
                new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
                new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.example.com")),
                new Intent(MediaStore.ACTION_IMAGE_CAPTURE)
        };
        HashSet<String> used = new HashSet<String>();
        for (Intent in : wanted) {
            try {
                ResolveInfo ri = pm.resolveActivity(in, PackageManager.MATCH_DEFAULT_ONLY);
                if (ri == null || ri.activityInfo == null) continue;
                String p = ri.activityInfo.packageName;
                if ("android".equals(p)) continue;
                AppInfo a = Apps.findByPkg(p);
                if (a != null && dock.size() < DOCK_MAX && used.add(a.key)) dock.add(Item.app(a));
            } catch (Throwable ignored) {
            }
        }
        ArrayList<Item> first = new ArrayList<Item>();
        for (AppInfo a : Apps.all) if (!used.contains(a.key)) first.add(Item.app(a));
        pages.add(first);

        today.add(Item.widget(Item.W_CLOCK, 2, 2));
        today.add(Item.widget(Item.W_DATE, 2, 2));
        today.add(Item.widget(Item.W_CALENDAR, 4, 2));
        today.add(Item.widget(Item.W_BATTERY, 4, 2));
        today.add(Item.widget(Item.W_APPS, 4, 2));
    }

    /** Drops uninstalled apps and appends newly installed ones to the last page. */
    void reconcile() {
        HashSet<String> placed = new HashSet<String>();
        scrub(dock, placed);
        for (ArrayList<Item> p : pages) scrub(p, placed);
        if (pages.isEmpty()) pages.add(new ArrayList<Item>());
        // forget hidden apps that no longer exist
        Iterator<String> hi = hidden.iterator();
        while (hi.hasNext()) if (Apps.byKey.get(hi.next()) == null) hi.remove();
        ArrayList<Item> last = pages.get(pages.size() - 1);
        for (AppInfo a : Apps.all) {
            if (!placed.contains(a.key) && !hidden.contains(a.key)) last.add(Item.app(a));
        }
    }

    private void scrub(ArrayList<Item> list, HashSet<String> placed) {
        Iterator<Item> it = list.iterator();
        while (it.hasNext()) {
            Item i = it.next();
            if (i.type == Item.APP) {
                AppInfo a = Apps.find(i.pkg, i.cls);
                if (a == null || !placed.add(a.key)) {
                    it.remove();
                } else {
                    i.pkg = a.pkg;
                    i.cls = a.cls;
                    i.label = a.label;
                }
            } else if (i.type == Item.FOLDER) {
                scrub(i.kids, placed);
                if (i.kids.isEmpty()) it.remove();
            } else if (i.type == Item.PLACEHOLDER) {
                it.remove();
            }
        }
    }

    // ---------------------------------------------------------------- edits

    /** Removes an item (and any empty folder left behind) from wherever it lives. */
    boolean remove(Item target) {
        boolean r = removeFrom(dock, target);
        for (ArrayList<Item> p : pages) r |= removeFrom(p, target);
        r |= removeFrom(today, target);
        return r;
    }

    private boolean removeFrom(ArrayList<Item> list, Item target) {
        boolean r = false;
        Iterator<Item> it = list.iterator();
        while (it.hasNext()) {
            Item i = it.next();
            if (i == target) {
                it.remove();
                r = true;
            } else if (i.type == Item.FOLDER) {
                if (removeFrom(i.kids, target)) {
                    r = true;
                    if (i.kids.isEmpty()) it.remove();
                }
            }
        }
        return r;
    }

    /** The list that directly contains the item, or null. */
    ArrayList<Item> listOf(Item target) {
        if (dock.contains(target)) return dock;
        for (ArrayList<Item> p : pages) if (p.contains(target)) return p;
        if (today.contains(target)) return today;
        for (ArrayList<Item> p : pages)
            for (Item i : p) if (i.type == Item.FOLDER && i.kids.contains(target)) return i.kids;
        for (Item i : dock) if (i.type == Item.FOLDER && i.kids.contains(target)) return i.kids;
        return null;
    }

    boolean isPlacedOnHome(String key) {
        for (Item i : dock) if (contains(i, key)) return true;
        for (ArrayList<Item> p : pages) for (Item i : p) if (contains(i, key)) return true;
        return false;
    }

    private boolean contains(Item i, String key) {
        if (i.type == Item.APP) return i.key().equals(key);
        if (i.type == Item.FOLDER) for (Item k : i.kids) if (contains(k, key)) return true;
        return false;
    }

    void addApp(AppInfo a) {
        hidden.remove(a.key);
        if (isPlacedOnHome(a.key)) return;
        if (pages.isEmpty()) pages.add(new ArrayList<Item>());
        pages.get(pages.size() - 1).add(Item.app(a));
        normalize();
    }

    // ---------------------------------------------------------------- undo / redo

    void resetHistory() {
        hist.clear();
        hist.add(snapshot());
        histIdx = 0;
    }

    /** Call after each completed edit. */
    void commit() {
        String s = snapshot();
        if (histIdx >= 0 && histIdx < hist.size() && hist.get(histIdx).equals(s)) {
            save();
            return;
        }
        while (hist.size() > histIdx + 1) hist.remove(hist.size() - 1);
        hist.add(s);
        histIdx = hist.size() - 1;
        if (hist.size() > 40) {
            hist.remove(0);
            histIdx--;
        }
        save();
    }

    boolean canUndo() {
        return histIdx > 0;
    }

    boolean canRedo() {
        return histIdx >= 0 && histIdx < hist.size() - 1;
    }

    boolean undo() {
        if (!canUndo()) return false;
        histIdx--;
        return restore(hist.get(histIdx));
    }

    boolean redo() {
        if (!canRedo()) return false;
        histIdx++;
        return restore(hist.get(histIdx));
    }

    private boolean restore(String s) {
        try {
            parse(s);
            reconcile();
            normalize();
            save();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
