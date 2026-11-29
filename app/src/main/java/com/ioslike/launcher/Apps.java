package com.ioslike.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.lang.reflect.Field;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;

/** A launchable activity. */
final class AppInfo {
    final String pkg, cls, label, key;
    final ComponentName cn;
    final long installTime;
    final int androidCategory;
    final boolean system;
    int group = -1;

    AppInfo(String pkg, String cls, String label, long installTime, int androidCategory, boolean system) {
        this.pkg = pkg;
        this.cls = cls;
        this.label = label;
        this.key = pkg + "/" + cls;
        this.cn = new ComponentName(pkg, cls);
        this.installTime = installTime;
        this.androidCategory = androidCategory;
        this.system = system;
    }
}

/** Installed-app registry and App Library categorisation. */
final class Apps {
    static final String[] GROUPS = {
            "Social", "Entertainment", "Productivity & Finance", "Utilities", "Games",
            "Information & Reading", "Creativity", "Health & Fitness", "Shopping & Food", "Travel", "Other"
    };
    static final int G_SOCIAL = 0, G_ENT = 1, G_PROD = 2, G_UTIL = 3, G_GAMES = 4, G_INFO = 5,
            G_CREATE = 6, G_HEALTH = 7, G_SHOP = 8, G_TRAVEL = 9, G_OTHER = 10;

    static final ArrayList<AppInfo> all = new ArrayList<AppInfo>();
    static final HashMap<String, AppInfo> byKey = new HashMap<String, AppInfo>();

    private static final String[][] KEYWORDS = {
            {"facebook", "instagram", "whatsapp", "twitter", "telegram", "snapchat", "messenger", "discord", "reddit",
                    "tiktok", "signal", "linkedin", "pinterest", "mms", "messaging", "contacts", "dialer", "phone", "sms"},
            {"music", "spotify", "youtube", "netflix", "video", "player", "tv", "podcast", "radio", "disney", "hulu",
                    "twitch", "prime", "audio", "movies"},
            {"mail", "docs", "drive", "office", "calendar", "notes", "keep", "sheets", "slides", "bank", "pay",
                    "wallet", "finance", "word", "excel", "pdf", "todo", "tasks", "paypal", "venmo"},
            {"settings", "clock", "calculator", "calc", "files", "filemanager", "documentsui", "weather", "flashlight",
                    "recorder", "vpn", "security", "cleaner", "launcher", "wallpaper", "devicecare", "tools", "backup"},
            {"game", "games", "puzzle", "racing", "casino", "chess"},
            {"news", "reader", "books", "kindle", "wikipedia", "translate", "browser", "chrome", "firefox", "search",
                    "magazine"},
            {"camera", "photo", "gallery", "photos", "editor", "draw", "paint", "design", "canva", "video editor",
                    "snap", "studio"},
            {"health", "fit", "fitness", "workout", "run", "sleep", "meditat", "step", "calorie", "yoga"},
            {"shop", "amazon", "ebay", "food", "delivery", "eats", "grocery", "restaurant", "pizza", "store",
                    "market", "coffee"},
            {"map", "maps", "travel", "uber", "lyft", "airline", "flight", "hotel", "booking", "transit", "navigation",
                    "waze", "trip"},
    };

    static void load(Context c) {
        PackageManager pm = c.getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN, null);
        i.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
        ArrayList<AppInfo> out = new ArrayList<AppInfo>();
        String self = c.getPackageName();
        for (ResolveInfo ri : list) {
            if (ri.activityInfo == null || self.equals(ri.activityInfo.packageName)) continue;
            String pkg = ri.activityInfo.packageName;
            String cls = ri.activityInfo.name;
            CharSequence lab = null;
            try {
                lab = ri.loadLabel(pm);
            } catch (Throwable ignored) {
            }
            String label = lab == null ? pkg : lab.toString().trim();
            long t = 0;
            try {
                PackageInfo pi = pm.getPackageInfo(pkg, 0);
                t = pi.firstInstallTime;
            } catch (Throwable ignored) {
            }
            ApplicationInfo ai = ri.activityInfo.applicationInfo;
            int cat = -1;
            try {
                Field f = ApplicationInfo.class.getField("category");
                cat = f.getInt(ai);
            } catch (Throwable ignored) {
            }
            boolean sys = ai != null && (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            out.add(new AppInfo(pkg, cls, label, t, cat, sys));
        }
        final Collator col = Collator.getInstance(Locale.getDefault());
        col.setStrength(Collator.PRIMARY);
        Collections.sort(out, new Comparator<AppInfo>() {
            @Override
            public int compare(AppInfo a, AppInfo b) {
                int r = col.compare(a.label, b.label);
                return r != 0 ? r : a.key.compareTo(b.key);
            }
        });
        all.clear();
        all.addAll(out);
        byKey.clear();
        for (AppInfo a : all) byKey.put(a.key, a);
    }

    static AppInfo find(String pkg, String cls) {
        AppInfo a = byKey.get(pkg + "/" + cls);
        return a != null ? a : findByPkg(pkg);
    }

    static AppInfo findByPkg(String pkg) {
        for (AppInfo a : all) if (a.pkg.equals(pkg)) return a;
        return null;
    }

    static int group(AppInfo a) {
        if (a.group >= 0) return a.group;
        int g = -1;
        switch (a.androidCategory) {
            case 0: g = G_GAMES; break;
            case 1:
            case 2: g = G_ENT; break;
            case 3: g = G_CREATE; break;
            case 4: g = G_SOCIAL; break;
            case 5: g = G_INFO; break;
            case 6: g = G_TRAVEL; break;
            case 7: g = G_PROD; break;
            case 8: g = G_UTIL; break;
            default: break;
        }
        if (g < 0) {
            String hay = (a.pkg + " " + a.label).toLowerCase(Locale.US);
            order:
            for (int gi = 0; gi < KEYWORDS.length; gi++) {
                for (String k : KEYWORDS[gi]) {
                    if (hay.contains(k)) {
                        // KEYWORDS rows are in a different order than group ids; map explicitly.
                        g = ROW_TO_GROUP[gi];
                        break order;
                    }
                }
            }
        }
        if (g < 0) g = a.system ? G_UTIL : G_OTHER;
        a.group = g;
        return g;
    }

    private static final int[] ROW_TO_GROUP = {
            G_SOCIAL, G_ENT, G_PROD, G_UTIL, G_GAMES, G_INFO, G_CREATE, G_HEALTH, G_SHOP, G_TRAVEL
    };

    /** A sensible default name for a freshly-made folder. */
    static String folderNameFor(Item a, Item b) {
        AppInfo x = a == null ? null : a.info();
        AppInfo y = b == null ? null : b.info();
        if (x != null && y != null && group(x) == group(y) && group(x) != G_OTHER) return GROUPS[group(x)];
        if (x != null && group(x) != G_OTHER) return GROUPS[group(x)];
        if (y != null && group(y) != G_OTHER) return GROUPS[group(y)];
        return "Folder";
    }
}
