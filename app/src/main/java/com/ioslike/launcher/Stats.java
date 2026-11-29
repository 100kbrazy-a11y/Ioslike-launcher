package com.ioslike.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

/** Launch counts, used for "Siri Suggestions" and the App Library's Suggestions card. */
final class Stats {
    private static SharedPreferences sp;

    static void init(Context c) {
        sp = c.getSharedPreferences("launcher_stats", Context.MODE_PRIVATE);
    }

    static void record(String key) {
        if (sp == null) return;
        sp.edit().putInt("c_" + key, sp.getInt("c_" + key, 0) + 1)
                .putLong("t_" + key, System.currentTimeMillis()).apply();
    }

    static int count(String key) {
        return sp == null ? 0 : sp.getInt("c_" + key, 0);
    }

    static long last(String key) {
        return sp == null ? 0 : sp.getLong("t_" + key, 0);
    }

    /** Most-used apps first (recent usage breaks ties); padded with the newest installs. */
    static List<AppInfo> suggestions(int n) {
        ArrayList<AppInfo> used = new ArrayList<AppInfo>();
        for (AppInfo a : Apps.all) if (count(a.key) > 0) used.add(a);
        Collections.sort(used, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                long sa = count(a.key) * 1000L + last(a.key) / 100000L;
                long sb = count(b.key) * 1000L + last(b.key) / 100000L;
                return sa == sb ? 0 : (sa < sb ? 1 : -1);
            }
        });
        ArrayList<AppInfo> out = new ArrayList<AppInfo>();
        HashSet<String> seen = new HashSet<String>();
        for (AppInfo a : used) {
            if (out.size() >= n) break;
            out.add(a);
            seen.add(a.key);
        }
        if (out.size() < n) {
            for (AppInfo a : recent(Apps.all.size())) {
                if (out.size() >= n) break;
                if (seen.add(a.key)) out.add(a);
            }
        }
        return out;
    }

    static List<AppInfo> recent(int n) {
        ArrayList<AppInfo> l = new ArrayList<AppInfo>(Apps.all);
        Collections.sort(l, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                return a.installTime == b.installTime ? 0 : (a.installTime < b.installTime ? 1 : -1);
            }
        });
        return l.size() > n ? new ArrayList<AppInfo>(l.subList(0, n)) : l;
    }
}
