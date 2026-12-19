package com.maya.assistant;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.ContactsContract;
import android.telecom.TelecomManager;
import android.telephony.SmsManager;

/** Phone calls ke kaam: naam dhoondna, call uthana/kaatna, busy SMS. */
public final class CallHelper {

    /** Abhi bajne wali call (MainActivity aur CallReceiver dono dekhte hain). */
    public static volatile boolean ringing = false;
    public static volatile String number = "";
    public static volatile String caller = "";

    /** MainActivity khuli ho to us ko batao. */
    public interface Listener {
        void onIncomingCall(String who);

        void onCallEnded();
    }

    public static volatile Listener listener;

    private CallHelper() {
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("maya", Context.MODE_PRIVATE);
    }

    static boolean has(Context c, String perm) {
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    /** Number se contact ka naam (na mile to number hi). */
    public static String nameFor(Context c, String num) {
        if (num == null || num.trim().isEmpty()) return "";
        if (has(c, Manifest.permission.READ_CONTACTS)) {
            try (Cursor cur = c.getContentResolver().query(
                    Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(num)),
                    new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    String n = cur.getString(0);
                    if (n != null && !n.trim().isEmpty()) return n.trim();
                }
            } catch (Exception ignored) {
            }
        }
        return spaced(num);
    }

    /** Number ko alag alag hisson mein, taake awaaz mein saaf suna jaye. */
    private static String spaced(String num) {
        StringBuilder b = new StringBuilder();
        for (char ch : num.replaceAll("[^0-9+]", "").toCharArray()) b.append(ch).append(' ');
        return b.toString().trim();
    }

    /** Ek jumla: "Adeel, Ali ka call aa raha hai". */
    public static String announcement(Context c, String who) {
        String user = prefs(c).getString("user", "Boss");
        if (who == null || who.isEmpty()) return user + ", call aa raha hai";
        return user + ", " + who + " ka call aa raha hai";
    }

    public static String answer(Context c) {
        if (!ringing) return "Abhi koi call nahi aa raha";
        if (Build.VERSION.SDK_INT < 26) return "Is phone par khud call uthana mumkin nahi";
        if (!has(c, Manifest.permission.ANSWER_PHONE_CALLS)) return "Call uthane ki ijazat nahi - NISHA ki Settings mein 'Call ki ijazat' dein";
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            tm.acceptRingingCall();
            return "Call utha liya";
        } catch (SecurityException e) {
            return "Call uthane ki ijazat nahi mili";
        } catch (Exception e) {
            return "Call nahi utha saki";
        }
    }

    public static String decline(Context c) {
        if (Build.VERSION.SDK_INT < 28) return "Is phone par khud call kaatna mumkin nahi";
        if (!has(c, Manifest.permission.ANSWER_PHONE_CALLS)) return "Call kaatne ki ijazat nahi - NISHA ki Settings mein 'Call ki ijazat' dein";
        try {
            TelecomManager tm = (TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
            boolean ok = tm.endCall();
            return ok ? "Call kaat diya" : "Abhi koi call nahi tha";
        } catch (SecurityException e) {
            return "Call kaatne ki ijazat nahi mili";
        } catch (Exception e) {
            return "Call nahi kaat saki";
        }
    }

    public static String busyMessage(Context c) {
        String user = prefs(c).getString("user", "Boss");
        String def = user + " abhi busy hain, thori der mein aap ko call karenge. - " + prefs(c).getString("name", "Nisha");
        String m = prefs(c).getString("busy_msg", "").trim();
        return m.isEmpty() ? def : m;
    }

    /** Seedha SMS bhejo (Send dabane ki zaroorat nahi). */
    public static String sendSms(Context c, String num, String text) {
        if (num == null || num.replaceAll("[^0-9]", "").length() < 5) return "Number nahi mila, SMS nahi gaya";
        if (!has(c, Manifest.permission.SEND_SMS)) return "SMS bhejne ki ijazat nahi";
        try {
            SmsManager sm = Build.VERSION.SDK_INT >= 31 ? c.getSystemService(SmsManager.class) : SmsManager.getDefault();
            sm.sendMultipartTextMessage(num, null, sm.divideMessage(text), null, null);
            return "SMS bhej diya";
        } catch (Exception e) {
            return "SMS nahi gaya";
        }
    }

    /** Call kaat kar busy SMS. */
    public static String busyReply(Context c) {
        String num = number;
        String r = decline(c);
        String s = sendSms(c, num, busyMessage(c));
        return r + ", " + s;
    }
}
