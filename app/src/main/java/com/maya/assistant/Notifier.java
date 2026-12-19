package com.maya.assistant;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Maya ke paigham notification bana kar bhejta hai.
 * Huawei Health / Wear OS / doosri smartwatch apps phone ke notifications watch par dikhati hain,
 * is liye yahi rasta watch tak pahunchta hai.
 */
public final class Notifier {

    private static final String CH_CALL = "maya_calls";
    private static final String CH_MSG = "maya_msgs";
    private static final int ID_CALL = 7001;
    private static int nextId = 7100;

    private Notifier() {
    }

    private static NotificationManager nm(Context c) {
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (m != null && Build.VERSION.SDK_INT >= 26) {
            if (m.getNotificationChannel(CH_CALL) == null) {
                NotificationChannel ch = new NotificationChannel(CH_CALL, "NISHA - Calls", NotificationManager.IMPORTANCE_HIGH);
                ch.setDescription("Kis ka call aa raha hai");
                ch.enableVibration(true);
                m.createNotificationChannel(ch);
            }
            if (m.getNotificationChannel(CH_MSG) == null) {
                NotificationChannel ch = new NotificationChannel(CH_MSG, "NISHA - Jawab", NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("NISHA ke jawab, reminders, timer");
                m.createNotificationChannel(ch);
            }
        }
        return m;
    }

    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    private static PendingIntent openApp(Context c) {
        Intent i = new Intent(c, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static Notification.Builder builder(Context c, String channel) {
        Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(c, channel) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_dialog_info)
                .setAutoCancel(true)
                .setContentIntent(openApp(c));
        return b;
    }

    /** Call aa raha hai - watch par vibrate ke saath. */
    public static void call(Context c, String line) {
        if (!CallHelper.prefs(c).getBoolean("watch", true) || !allowed(c)) return;
        try {
            NotificationManager m = nm(c);
            if (m == null) return;
            Notification n = builder(c, CH_CALL)
                    .setContentTitle("📞 " + CallHelper.prefs(c).getString("name", "Nisha"))
                    .setContentText(line)
                    .setCategory(Notification.CATEGORY_CALL)
                    .build();
            m.notify(ID_CALL, n);
        } catch (Exception ignored) {
        }
    }

    public static void clearCall(Context c) {
        try {
            NotificationManager m = nm(c);
            if (m != null) m.cancel(ID_CALL);
        } catch (Exception ignored) {
        }
    }

    /** Maya ka koi bhi paigham (jawab, busy SMS, timer...). */
    public static void message(Context c, String text) {
        if (text == null || text.trim().isEmpty()) return;
        if (!CallHelper.prefs(c).getBoolean("watch", true) || !allowed(c)) return;
        try {
            NotificationManager m = nm(c);
            if (m == null) return;
            String t = text.trim();
            Notification n = builder(c, CH_MSG)
                    .setContentTitle(CallHelper.prefs(c).getString("name", "Nisha"))
                    .setContentText(t.length() > 90 ? t.substring(0, 90) + "…" : t)
                    .setStyle(new Notification.BigTextStyle().bigText(t))
                    .build();
            int id = nextId++;
            if (nextId > 7130) nextId = 7100;                   // purane khud badal jayein, dher na lage
            m.notify(id, n);
        } catch (Exception ignored) {
        }
    }
}
