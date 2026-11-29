package com.ioslike.launcher;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.HashMap;

/** Counts active notifications per package so the home screen can show red badges. */
public class NotifListener extends NotificationListenerService {
    private static final HashMap<String, Integer> COUNTS = new HashMap<String, Integer>();
    static Runnable changed;

    static int count(String pkg) {
        Integer n = COUNTS.get(pkg);
        return n == null ? 0 : n;
    }

    static boolean enabled(Context c) {
        try {
            String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
            return s != null && s.contains(c.getPackageName());
        } catch (Throwable t) {
            return false;
        }
    }

    private void recount() {
        HashMap<String, Integer> m = new HashMap<String, Integer>();
        try {
            StatusBarNotification[] list = getActiveNotifications();
            if (list != null) {
                for (StatusBarNotification s : list) {
                    Notification n = s.getNotification();
                    if (n == null) continue;
                    if ((n.flags & (Notification.FLAG_ONGOING_EVENT | Notification.FLAG_GROUP_SUMMARY)) != 0) continue;
                    Integer c = m.get(s.getPackageName());
                    m.put(s.getPackageName(), c == null ? 1 : c + 1);
                }
            }
        } catch (Throwable ignored) {
        }
        synchronized (COUNTS) {
            COUNTS.clear();
            COUNTS.putAll(m);
        }
        Ui.H.post(new Runnable() {
            @Override
            public void run() {
                if (changed != null) changed.run();
            }
        });
    }

    @Override
    public void onListenerConnected() {
        recount();
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        recount();
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        recount();
    }

    static ComponentName component(Context c) {
        return new ComponentName(c, NotifListener.class);
    }
}
