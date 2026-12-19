package com.maya.assistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.telephony.TelephonyManager;

import java.util.Locale;

/**
 * Call aaye to: (1) Busy mode on ho to call kaat kar SMS, warna (2) naam bol kar batao.
 * Maya app khuli ho to announcement aur "utha lo / kaat do" MainActivity khud karti hai.
 */
public class CallReceiver extends BroadcastReceiver {

    private static boolean announced = false, answered = false;
    private static TextToSpeech tts;

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (!TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        final Context c = ctx.getApplicationContext();
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        @SuppressWarnings("deprecation")
        String num = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        SharedPreferences p = CallHelper.prefs(c);

        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            if (!CallHelper.ringing) {                       // nayi call
                CallHelper.ringing = true;
                announced = answered = false;
                CallHelper.number = "";
                CallHelper.caller = "";
            }
            if (num != null && !num.isEmpty()) {
                CallHelper.number = num;
                CallHelper.caller = CallHelper.nameFor(c, num);
            }
            if (p.getBoolean("busy_mode", false)) {           // busy: kaat do aur SMS
                if (num != null && !num.isEmpty() && !announced) {
                    announced = true;
                    String r = CallHelper.busyReply(c);
                    Notifier.message(c, "🔕 " + (CallHelper.caller.isEmpty() ? num : CallHelper.caller) + " ka call: " + r);
                }
                return;
            }
            if (!p.getBoolean("call_announce", true) || announced) return;
            final PendingResult pr = goAsync();
            // Android number do dafa bhejta hai - thora ruk kar naam ke saath bolo
            long wait = (num == null || num.isEmpty()) ? 1500 : 0;
            new Handler(Looper.getMainLooper()).postDelayed(() -> {
                if (announced || !CallHelper.ringing) {
                    pr.finish();
                    return;
                }
                announced = true;
                String who = CallHelper.caller;
                Notifier.call(c, CallHelper.announcement(c, who));
                CallHelper.Listener l = CallHelper.listener;
                if (l != null) {                              // Maya khuli hai - wo bolegi aur sunegi
                    l.onIncomingCall(who);
                    pr.finish();
                    return;
                }
                speak(c, CallHelper.announcement(c, who), pr);
            }, wait);
            return;
        }

        if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            answered = true;
            CallHelper.ringing = false;
            stopTts();
            Notifier.clearCall(c);
            CallHelper.Listener l = CallHelper.listener;
            if (l != null) l.onCallEnded();
            return;
        }

        if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            CallHelper.ringing = false;
            stopTts();
            Notifier.clearCall(c);
            CallHelper.Listener l = CallHelper.listener;
            if (l != null) l.onCallEnded();
        }
    }

    private static void speak(Context c, String text, PendingResult pr) {
        Handler h = new Handler(Looper.getMainLooper());
        h.postDelayed(() -> {                                 // zyada se zyada 9 sec
            try {
                pr.finish();
            } catch (Exception ignored) {
            }
        }, 9000);
        stopTts();
        final TextToSpeech[] holder = new TextToSpeech[1];
        holder[0] = new TextToSpeech(c, st -> {
            if (st != TextToSpeech.SUCCESS || holder[0] == null) return;
            holder[0].setLanguage(new Locale("en", "IN"));
            holder[0].speak(text, TextToSpeech.QUEUE_FLUSH, null, "call1");
            holder[0].speak(text, TextToSpeech.QUEUE_ADD, null, "call2");   // do dafa, ringtone ke upar
        });
        tts = holder[0];
    }

    private static void stopTts() {
        try {
            if (tts != null) {
                tts.stop();
                tts.shutdown();
            }
        } catch (Exception ignored) {
        }
        tts = null;
    }
}
