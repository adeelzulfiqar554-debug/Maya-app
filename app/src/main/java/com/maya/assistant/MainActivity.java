package com.maya.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity implements RecognitionListener, TextToSpeech.OnInitListener,
        CallHelper.Listener {

    private static final int BG = 0xFF070A14, PANEL = 0xFF0D1424, LINE = 0xFF1C2742, INK = 0xFFEAF0FF,
            MUTE = 0xFF8090B0, ROSE = 0xFFFF6FAE, GOLD = 0xFFFFC65C, GREEN = 0xFF4DFF9A, CYAN = 0xFF3FE0FF;
    private static final int REQ_MIC = 1, REQ_LOC = 2, REQ_CONTACTS = 3, REQ_CALLS = 4;

    private SharedPreferences prefs;
    private OrbView orb;
    private TextView status, micBtn;
    private LinearLayout chat;
    private ScrollView chatScroll;
    private EditText input;

    private SpeechRecognizer recognizer;
    private TextToSpeech tts;
    private boolean ttsReady = false, urduVoice = false;
    private boolean listening = false, handsFree = true, busy = false;
    private int silentCount = 0;

    private final Brain brain = new Brain();
    private final Mind mind = new Mind();                    // NISHA ka dil
    private long lastAct = System.currentTimeMillis();       // aakhri baat-cheet
    private final Runnable lifeLoop = new Runnable() {       // har 5 sec: dil + chhoti baatein
        @Override
        public void run() {
            try { life(); } catch (Exception ignored) { }
            ui.postDelayed(this, 5000);
        }
    };
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    // ------------------------------------------------------------------ setup
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("maya", MODE_PRIVATE);
        buildUi();
        ui.postDelayed(lifeLoop, 8000);
        tts = new TextToSpeech(this, this);
        if (SpeechRecognizer.isRecognitionAvailable(this)) {
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(this);
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
        } else if (!prefs.getBoolean("asked_calls", false)) {
            askCallPermissions();
        }
        if (key().isEmpty()) {
            addSys("Shuru karne ke liye upar ⚙ dabayein aur apni Gemini key daalein (aistudio.google.com/apikey). Ya key copy karke seedha neeche likhne wali jagah paste karke bhej dein.");
        }
    }

    private String key() {
        return prefs.getString("key", "").trim();
    }

    private String userName() {
        return prefs.getString("user", "Boss");
    }

    private String mayaName() {
        return prefs.getString("name", "Nisha");
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(14), dp(14), dp(14), dp(10));

        // --- header
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(spaced(mayaName().toUpperCase(Locale.ROOT)));
        title.setTextColor(ROSE);
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(22);
        gear.setTextColor(INK);
        gear.setPadding(dp(14), dp(6), dp(14), dp(6));
        gear.setBackground(round(LINE, 12));
        gear.setOnClickListener(v -> {
            try {
                openSettings();
            } catch (Throwable t) {
                addSys("Settings nahi khuli: " + t + " - key seedha neeche paste karke bhej dein");
            }
        });
        top.addView(gear);
        root.addView(top);

        // --- orb
        orb = new OrbView(this);
        orb.setOnClickListener(v -> toggleMic());
        root.addView(orb, new LinearLayout.LayoutParams(-1, dp(230)));

        status = new TextView(this);
        status.setGravity(Gravity.CENTER);
        status.setTextColor(ROSE);
        status.setTextSize(15);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setText("Online");
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        // --- chat
        chatScroll = new ScrollView(this);
        chatScroll.setBackground(round(PANEL, 18));
        chat = new LinearLayout(this);
        chat.setOrientation(LinearLayout.VERTICAL);
        chat.setPadding(dp(10), dp(10), dp(10), dp(10));
        chatScroll.addView(chat);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, 0, 1);
        lp.topMargin = dp(10);
        root.addView(chatScroll, lp);

        // --- quick chips
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        String[][] quick = {{"🌤 Mausam", "aaj mausam kaisa hai"}, {"🎵 Gaana", "koi acha sa gaana chalao"},
                {"📍 Location", "meri location kya hai"}, {"🔦 Torch", "torch on karo"},
                {"⏰ Timer", "5 minute ka timer lagao"}, {"🔋 Battery", "battery kitni hai"}};
        for (String[] q : quick) {
            TextView t = new TextView(this);
            t.setText(q[0]);
            t.setTextColor(INK);
            t.setTextSize(13);
            t.setPadding(dp(12), dp(7), dp(12), dp(7));
            t.setBackground(round(LINE, 16));
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(-2, -2);
            cl.rightMargin = dp(6);
            t.setOnClickListener(v -> send(q[1]));
            chips.addView(t, cl);
        }
        hs.addView(chips);
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(-1, -2);
        hl.topMargin = dp(8);
        root.addView(hs, hl);

        // --- input bar
        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        micBtn = new TextView(this);
        micBtn.setText("🎤");
        micBtn.setTextSize(22);
        micBtn.setGravity(Gravity.CENTER);
        micBtn.setBackground(round(ROSE, 26));
        micBtn.setOnClickListener(v -> toggleMic());
        bar.addView(micBtn, new LinearLayout.LayoutParams(dp(52), dp(52)));
        input = new EditText(this);
        input.setHint(mayaName() + " se kuch poochiye…");
        input.setHintTextColor(MUTE);
        input.setTextColor(INK);
        input.setTextSize(15);
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setBackground(round(PANEL, 24));
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        input.setOnEditorActionListener((v, id, e) -> {
            sendInput();
            return true;
        });
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(0, -2, 1);
        il.leftMargin = dp(8);
        il.rightMargin = dp(8);
        bar.addView(input, il);
        TextView sendBtn = new TextView(this);
        sendBtn.setText("➤");
        sendBtn.setTextSize(20);
        sendBtn.setTextColor(BG);
        sendBtn.setGravity(Gravity.CENTER);
        sendBtn.setBackground(round(GOLD, 26));
        sendBtn.setOnClickListener(v -> sendInput());
        bar.addView(sendBtn, new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = dp(8);
        root.addView(bar, bl);

        // Android 15+ app ko status bar ke neeche tak kheench deta hai - ⚙ button status bar ke peeche chhup jata tha.
        // System bars aur keyboard jitni jagah chhor kar padding do.
        final int padL = dp(14), padT = dp(14), padR = dp(14), padB = dp(10);
        root.setOnApplyWindowInsetsListener((v, ins) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
                l = bars.left; t = bars.top; r = bars.right; b = bars.bottom;
            } else {
                l = ins.getSystemWindowInsetLeft(); t = ins.getSystemWindowInsetTop();
                r = ins.getSystemWindowInsetRight(); b = ins.getSystemWindowInsetBottom();
            }
            v.setPadding(padL + l, padT + t, padR + r, padB + b);
            return ins;
        });
        setContentView(root);
        root.requestApplyInsets();
    }

    private static String spaced(String s) {
        StringBuilder b = new StringBuilder();
        for (char ch : s.toCharArray()) b.append(ch).append(' ');
        return b.toString().trim();
    }

    // ------------------------------------------------------------------ chat bubbles
    private void addBubble(String who, String text, boolean user) {
        ui.post(() -> {
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setGravity(user ? Gravity.END : Gravity.START);
            TextView name = new TextView(this);
            String time = new SimpleDateFormat("hh:mm a", Locale.US).format(new Date());
            name.setText(who + "  ·  " + time);
            name.setTextColor(user ? GOLD : ROSE);
            name.setTextSize(11);
            box.addView(name);
            TextView msg = new TextView(this);
            msg.setText(text);
            msg.setTextColor(INK);
            msg.setTextSize(15);
            msg.setTextIsSelectable(true);
            msg.setPadding(dp(12), dp(9), dp(12), dp(9));
            msg.setBackground(round(user ? 0xFF2B2240 : 0xFF16213A, 14));
            LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(-2, -2);
            ml.topMargin = dp(3);
            if (user) ml.leftMargin = dp(50);
            else ml.rightMargin = dp(50);
            box.addView(msg, ml);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
            bl.bottomMargin = dp(10);
            chat.addView(box, bl);
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void addSys(String text) {
        ui.post(() -> {
            TextView t = new TextView(this);
            t.setText(text);
            t.setTextColor(MUTE);
            t.setTextSize(12);
            t.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
            LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2);
            l.bottomMargin = dp(8);
            chat.addView(t, l);
            chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void setState(int s, String text) {
        ui.post(() -> {
            orb.setState(s);
            int[] cols = {ROSE, GREEN, GOLD, CYAN};
            status.setTextColor(cols[s]);
            status.setText(text);
            micBtn.setBackground(round(s == OrbView.LISTENING ? GREEN : ROSE, 26));
        });
    }

    // ------------------------------------------------------------------ voice out
    @Override
    public void onInit(int st) {
        if (st != TextToSpeech.SUCCESS) return;
        Locale ur = new Locale("ur", "PK");
        int r = tts.isLanguageAvailable(ur);
        if (r >= TextToSpeech.LANG_AVAILABLE) {
            tts.setLanguage(ur);
            urduVoice = true;
        } else {
            tts.setLanguage(new Locale("en", "IN"));
        }
        tts.setSpeechRate(1.0f);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
                setState(OrbView.SPEAKING, "Bol rahi hoon…");
            }

            @Override
            public void onDone(String id) {
                afterSpeaking();
            }

            @Override
            public void onError(String id) {
                afterSpeaking();
            }
        });
        ttsReady = true;
        greet();
    }

    private void greet() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        String g = h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
        String roman = g + " " + userName() + "! Main " + mayaName() + " hoon. Sunao, tabiyat kaisi hai?";
        String urdu = (h < 12 ? "صبح بخیر " : h < 17 ? "سلام " : "شام بخیر ")
                + userName() + "! میں " + mayaName() + " ہوں۔ سناؤ، طبیعت کیسی ہے؟";
        say(urdu + " ||| " + roman);
    }

    /** "urdu ||| roman" - screen par roman, awaaz mein urdu (agar Urdu awaaz ho). */
    private void say(String reply) {
        String spoken, shown;
        int i = reply.indexOf("|||");
        if (i >= 0) {
            spoken = reply.substring(0, i).trim();
            shown = reply.substring(i + 3).trim();
            if (shown.isEmpty()) shown = spoken;
            if (!urduVoice) spoken = shown;
        } else {
            spoken = shown = reply.trim();
        }
        addBubble(mayaName(), shown, false);
        if (!visible) Notifier.message(this, shown);       // screen band / app peeche - watch par dikhe
        spoken = spoken.replaceAll("https?://\\S+", "");
        if (ttsReady && !spoken.isEmpty()) {
            float[] pv = mind.voice();                        // jazbe se awaaz: khushi tez/oonchi, udaasi dheemi
            tts.setPitch(pv[0]);
            tts.setSpeechRate(pv[1]);
            if (recognizer != null && listening) { recognizer.cancel(); listening = false; }
            tts.speak(spoken, TextToSpeech.QUEUE_FLUSH, null, "maya" + System.currentTimeMillis());
        } else {
            afterSpeaking();
        }
    }

    private void afterSpeaking() {
        ui.postDelayed(() -> {
            busy = false;
            lastAct = System.currentTimeMillis();
            if (handsFree && hasMic()) startListening();
            else setState(OrbView.IDLE, "Online  " + mind.feelLabel());
        }, 350);
    }

    // ------------------------------------------------------------------ voice in
    private boolean hasMic() {
        return recognizer != null
                && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void toggleMic() {
        if (tts != null && tts.isSpeaking()) {             // bolte waqt dabaya = chup ho kar suno
            tts.stop();
            busy = false;
            handsFree = true;
            silentCount = 0;
            startListening();
            return;
        }
        if (listening) {
            handsFree = false;
            recognizer.stopListening();
            setState(OrbView.IDLE, "Mic band - dobara dabayein");
            return;
        }
        if (!hasMic()) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_MIC);
            return;
        }
        handsFree = true;
        silentCount = 0;
        startListening();
    }

    private void startListening() {
        if (!hasMic() || busy) return;
        Intent it = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE, prefs.getString("lang", "en-IN"));
        it.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
        it.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
        try {
            recognizer.startListening(it);
            listening = true;
            setState(OrbView.LISTENING, "Sun rahi hoon…");
        } catch (Exception e) {
            addSys("Mic shuru nahi ho saka: " + e.getMessage());
        }
    }

    @Override
    public void onReadyForSpeech(Bundle params) {
    }

    @Override
    public void onBeginningOfSpeech() {
    }

    @Override
    public void onRmsChanged(float rms) {
        orb.setLevel(Math.max(0f, (rms + 2f) / 12f));
    }

    @Override
    public void onBufferReceived(byte[] buffer) {
    }

    @Override
    public void onEndOfSpeech() {
        listening = false;
    }

    @Override
    public void onError(int error) {
        listening = false;
        if (busy) return;
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            silentCount++;
            if (handsFree && silentCount < 3) {
                ui.postDelayed(this::startListening, 300);
                return;
            }
            handsFree = false;
            setState(OrbView.IDLE, "Pause - baat karni ho to gole ko dabayein");
            return;
        }
        if (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY || error == SpeechRecognizer.ERROR_CLIENT) {
            ui.postDelayed(this::startListening, 600);
            return;
        }
        setState(OrbView.IDLE, "Mic masla (" + error + ") - gole ko dabayein");
    }

    @Override
    public void onResults(Bundle results) {
        listening = false;
        ArrayList<String> m = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (m == null || m.isEmpty() || m.get(0).trim().isEmpty()) {
            onError(SpeechRecognizer.ERROR_NO_MATCH);
            return;
        }
        silentCount = 0;
        send(m.get(0).trim());
    }

    @Override
    public void onPartialResults(Bundle partial) {
        ArrayList<String> m = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (m != null && !m.isEmpty() && !m.get(0).isEmpty()) {
            String t = m.get(0);
            ui.post(() -> status.setText("“" + t + "”"));
        }
    }

    @Override
    public void onEvent(int eventType, Bundle params) {
    }

    // ------------------------------------------------------------------ baat-cheet
    private void sendInput() {
        String t = input.getText().toString().trim();
        input.setText("");
        if (!t.isEmpty()) send(t);
    }

    private void send(String text) {
        if (tts != null) tts.stop();
        String low = text.toLowerCase(Locale.ROOT).trim();
        String raw = text.trim();
        if ((raw.startsWith("AIza") || raw.startsWith("AQ.")) && raw.length() >= 30 && raw.matches("[A-Za-z0-9._\\-]+")) {   // chat mein key = save
            prefs.edit().putString("key", raw).apply();
            addSys("🔑 Gemini key save ho gayi ✅ Ab mujh se kuch bhi poochiye!");
            say("شکریہ! اب میں ہر بات کا جواب دوں گی۔ ||| Shukriya! Ab main har baat ka jawab dungi.");
            return;
        }
        if (low.startsWith("mera naam ") && low.split(" ").length <= 4) {
            String nm = raw.substring(10).trim();
            if (!nm.isEmpty()) {
                prefs.edit().putString("user", nm).apply();
                addSys("Naam save: " + nm);
            }
        }
        addBubble("Aap", text, true);
        if (low.equals("chup") || low.equals("bas") || low.equals("stop") || low.contains("chup ho jao")) {
            handsFree = false;
            setState(OrbView.IDLE, "Chup ho gayi 🤐 - gole ko dabayein");
            return;
        }
        if (handleCallCommand(low)) return;
        if (key().isEmpty()) {
            say("پہلے سیٹنگز میں جیمنائی کی ڈالیں۔ ||| Pehle upar ⚙ Settings mein Gemini key daalein, phir main har baat ka jawab dungi.");
            return;
        }
        busy = true;
        lastAct = System.currentTimeMillis(); mind.unanswered = 0;
        String hidden = mind.girlCheck(raw);                  // larki ka naam = gussa, sorry = maan jana
        mind.hear(raw);
        final String toAi = hidden.isEmpty() ? text : text + "\n\n" + hidden;
        setState(OrbView.THINKING, "Soch rahi hoon… " + mind.feelLabel());
        worker.execute(() -> {
            long t0 = System.currentTimeMillis();
            Brain.Result r = brain.ask(key(), persona(), toAi, this::runTool,
                    n -> addSys("> " + n.replace('_', ' ') + "…"));
            if (r.error != null) {
                addSys(r.error);
                ui.post(() -> say("معاف کیجیے، ابھی رابطہ نہیں ہو سکا۔ ||| Maaf kijiye, abhi rabta nahi ho saka."));
                return;
            }
            addSys("> jawab " + String.format(Locale.US, "%.1f", (System.currentTimeMillis() - t0) / 1000.0) + " sec");
            ui.post(() -> say(r.text));
        });
    }

    private String persona() {
        String now = new SimpleDateFormat("EEEE dd MMMM yyyy, hh:mm a", Locale.US).format(new Date());
        String mem = prefs.getString("memory", "");
        String format = urduVoice
                ? "AWAAZ KE LIYE ZAROORI FORMAT: har jawab do hisson mein: PEHLE saaf Urdu script (اردو) mein, phir ' ||| ', "
                + "phir wahi jawab Roman Urdu mein. Misaal: میں ٹھیک ہوں، آپ سناؤ؟ ||| Main theek hoon, aap sunao? "
                + "English baat ho to dono hisse English mein. "
                : "Roman Urdu ya user ki zubaan mein jawab do. ";
        double month = Mind.monthTotal(prefs.getString("kharcha", ""));
        return mind.persona(mayaName(), userName(), prefs.getString("pet", "Jaan"), prefs.getBoolean("pyar", true), prefs.getBoolean("behes", true))
                + format
                + "Tools: alarm/timer, WhatsApp, call, SMS, YouTube, mausam, namaz_times, add_expense ('500 petrol par kharch kiye'), expense_report, set_budget, remember_fact. "
                + "Boss koi zaroori baat bataye (pasand, gharwale, kaam) to remember_fact. "
                + "Abhi waqt: " + now + ". Is mahine ka kharcha: Rs " + Math.round(month) + ". "
                + "User ke baare mein yaad: " + (mem.isEmpty() ? "abhi kuch nahi" : mem) + ".";
    }

    /** Har 5 second: dil ki halat, aur chup ho to khud se chhoti baat. */
    private void life() {
        long now = System.currentTimeMillis();
        mind.tick(5, (now - lastAct) / 1000.0);
        int base = prefs.getInt("chatty_sec", 45);
        if (base <= 0 || !visible || !ttsReady || busy || listening && silentCount == 0 && now - lastAct < 8000) return;
        if (key().isEmpty() || (tts != null && tts.isSpeaking())) return;
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h >= 2 && h < 7) return;                          // raat ko aaram
        if (now - lastAct < mind.gapMs(base)) return;
        busy = true; lastAct = now;
        if (recognizer != null && listening) { recognizer.cancel(); listening = false; }
        String t = new SimpleDateFormat("hh:mm a, EEEE", Locale.US).format(new Date());
        String prompt = mind.smallTalk(prefs.getString("memory", ""), t);
        setState(OrbView.THINKING, "Kuch kehna hai… " + mind.feelLabel());
        worker.execute(() -> {
            Brain.Result r = brain.ask(key(), persona(), prompt, this::runTool, null);
            if (r.error != null || r.text == null) { ui.post(this::afterSpeaking); return; }
            ui.post(() -> say(r.text));
        });
    }

    // ------------------------------------------------------------------ phone ke kaam (tools)
    private String runTool(String name, JSONObject a) {
        switch (name) {
            case "open_app": return openApp(a.optString("name"));
            case "play_youtube": return youtube(a.optString("query"));
            case "namaz_times": return namaz(a.optString("city", ""));
            case "add_expense": {
                double amt = Mind.money(a.optString("amount", String.valueOf(a.optDouble("amount", 0))));
                if (amt <= 0) return "Raqam samajh nahi aayi";
                String st = Mind.addExpense(prefs.getString("kharcha", ""), amt, a.optString("category", "aam"), a.optString("note", ""));
                prefs.edit().putString("kharcha", st).apply();
                double tot = Mind.monthTotal(st), bud = prefs.getFloat("budget", 0);
                String warn = bud > 0 && tot >= bud ? " Budget khatam ho gaya!" : bud > 0 && tot >= .8 * bud ? " Budget ka 80% kharch ho chuka." : "";
                return "Likh liya: Rs " + Math.round(amt) + " (" + a.optString("category", "aam") + "). Is mahine kul Rs " + Math.round(tot) + "." + warn;
            }
            case "expense_report": {
                String[] r = Mind.report(prefs.getString("kharcha", ""), a.optString("period", "mahina"));
                return "Kul Rs " + r[0] + ". Tafseel: " + r[1];
            }
            case "set_budget": {
                double amt = Mind.money(a.optString("amount", String.valueOf(a.optDouble("amount", 0))));
                prefs.edit().putFloat("budget", (float) amt).apply();
                return amt > 0 ? "Mahine ka budget Rs " + Math.round(amt) : "Budget hata diya";
            }
            case "web_search": return openUrl("https://www.google.com/search?q=" + enc(a.optString("query")),
                    "Google par search kar diya");
            case "send_whatsapp": return whatsapp(a.optString("contact"), a.optString("message"));
            case "send_location": return sendLocation(a.optString("contact"));
            case "my_location": return myLocation();
            case "call_contact": return call(a.optString("contact"));
            case "send_sms": return sms(a.optString("contact"), a.optString("message"));
            case "set_alarm": return alarm(a.optInt("hour"), a.optInt("minute"), a.optString("label", "Nisha alarm"));
            case "set_timer": return timer(a.optDouble("minutes", 1), a.optString("label", "Nisha timer"));
            case "flashlight": return torch(a.optBoolean("on", true));
            case "battery": return battery();
            case "weather": return weather(a.optString("city", ""));
            case "navigate": return openUrl("https://www.google.com/maps/dir/?api=1&destination=" + enc(a.optString("place")),
                    a.optString("place") + " ka raasta khol diya");
            case "answer_call": return CallHelper.answer(this);
            case "decline_call": return CallHelper.decline(this);
            case "busy_reply": return CallHelper.busyReply(this);
            case "busy_mode": {
                boolean on = a.optBoolean("on", true);
                prefs.edit().putBoolean("busy_mode", on).apply();
                if (on && !callPermsOk()) ui.post(this::askCallPermissions);
                return on ? "Busy mode on - ab har call khud kat kar SMS chala jayega"
                        : "Busy mode band - ab calls normal aayengi";
            }
            case "remember_fact": {
                String mem = prefs.getString("memory", "");
                prefs.edit().putString("memory", (mem.isEmpty() ? "" : mem + "; ") + a.optString("fact")).apply();
                return "Yaad rakh liya";
            }
        }
        return "Ye kaam nahi aata";
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private String launch(Intent it, String ok) {
        it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(it);
            return ok;
        } catch (ActivityNotFoundException e) {
            return "Ye kaam karne wali app phone mein nahi mili";
        }
    }

    private String openUrl(String url, String ok) {
        return launch(new Intent(Intent.ACTION_VIEW, Uri.parse(url)), ok);
    }

    private String openApp(String name) {
        String n = name.toLowerCase(Locale.ROOT).trim();
        Map<String, String> pk = new HashMap<>();
        pk.put("youtube", "com.google.android.youtube");
        pk.put("whatsapp", "com.whatsapp");
        pk.put("chrome", "com.android.chrome");
        pk.put("maps", "com.google.android.apps.maps");
        pk.put("gmail", "com.google.android.gm");
        pk.put("instagram", "com.instagram.android");
        pk.put("facebook", "com.facebook.katana");
        pk.put("tiktok", "com.zhiliaoapp.musically");
        PackageManager pm = getPackageManager();
        for (Map.Entry<String, String> e : pk.entrySet()) {
            if (n.contains(e.getKey())) {
                Intent it = pm.getLaunchIntentForPackage(e.getValue());
                if (it != null) return launch(it, e.getKey() + " khol diya");
            }
        }
        if (n.contains("camera")) return launch(new Intent("android.media.action.STILL_IMAGE_CAMERA"), "Camera khol diya");
        if (n.contains("setting")) return launch(new Intent(android.provider.Settings.ACTION_SETTINGS), "Settings khol di");
        Intent q = new Intent(Intent.ACTION_MAIN);
        q.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(q, 0);
        for (ResolveInfo ri : apps) {                       // naam se dhoondo (Gallery, Calculator, Clock...)
            String label = ri.loadLabel(pm).toString().toLowerCase(Locale.ROOT);
            if (!label.isEmpty() && (n.contains(label) || label.contains(n))) {
                Intent it = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
                if (it != null) return launch(it, label + " khol diya");
            }
        }
        return name + " naam ki app nahi mili";
    }

    /** Settings ke contacts, phir phone ki contact list se number dhoondo. */
    private String findNumber(String who) {
        String w = who.toLowerCase(Locale.ROOT).trim();
        if (w.replaceAll("[^0-9]", "").length() >= 10) return who.replaceAll("[^0-9+]", "");
        for (String line : prefs.getString("contacts", "").split("\n")) {
            String[] kv = line.split("=");
            if (kv.length == 2 && !kv[0].trim().isEmpty()
                    && (w.contains(kv[0].trim().toLowerCase(Locale.ROOT)) || kv[0].trim().toLowerCase(Locale.ROOT).contains(w))) {
                return kv[1].trim();
            }
        }
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            ui.post(() -> requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, REQ_CONTACTS));
            return null;
        }
        try (Cursor c = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?", new String[]{"%" + who.trim() + "%"}, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {
        }
        return null;
    }

    private static String intl(String num) {
        String n = num.replaceAll("[^0-9+]", "");
        if (n.startsWith("+")) return n.substring(1);
        if (n.startsWith("00")) return n.substring(2);
        if (n.startsWith("0")) return "92" + n.substring(1);
        return n;
    }

    private String whatsapp(String who, String msg) {
        String num = findNumber(who);
        if (num == null) return "'" + who + "' ka number nahi mila. Contacts ki ijazat dein ya Settings mein add karein.";
        return openUrl("https://wa.me/" + intl(num) + "?text=" + enc(msg),
                "WhatsApp par " + who + " ki chat message ke saath khol di - bas Send dabayein");
    }

    private String call(String who) {
        String num = findNumber(who);
        if (num == null) return "'" + who + "' ka number nahi mila";
        return launch(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + num)), who + " ka number dial par laga diya");
    }

    private String sms(String who, String msg) {
        String num = findNumber(who);
        if (num == null) return "'" + who + "' ka number nahi mila";
        Intent it = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + num));
        it.putExtra("sms_body", msg);
        return launch(it, "SMS tayyar hai - bas Send dabayein");
    }

    private Location getLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            ui.post(() -> requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_LOC));
            return null;
        }
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        Location best = null;
        try {
            for (String p : lm.getProviders(true)) {
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            boolean stale = best == null || System.currentTimeMillis() - best.getTime() > 5 * 60 * 1000;
            if (stale && Build.VERSION.SDK_INT >= 30) {
                String prov = lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ? LocationManager.GPS_PROVIDER
                        : LocationManager.NETWORK_PROVIDER;
                final Location[] got = new Location[1];
                CountDownLatch latch = new CountDownLatch(1);
                lm.getCurrentLocation(prov, null, getMainExecutor(), l -> {
                    got[0] = l;
                    latch.countDown();
                });
                latch.await(12, TimeUnit.SECONDS);
                if (got[0] != null) best = got[0];
            }
        } catch (SecurityException | InterruptedException ignored) {
        }
        return best;
    }

    private String myLocation() {
        Location l = getLocation();
        if (l == null) return "Location nahi mili - location on karein aur ijazat dein";
        return "Aap ki location: https://maps.google.com/?q=" + l.getLatitude() + "," + l.getLongitude();
    }

    private String sendLocation(String who) {
        Location l = getLocation();
        if (l == null) return "Location nahi mili - phone ki location on karein aur ijazat dein, phir dobara kahein";
        String link = "https://maps.google.com/?q=" + l.getLatitude() + "," + l.getLongitude();
        return whatsapp(who, "Meri location: " + link + "  - " + mayaName() + " ki taraf se");
    }

    /** Seedha gaana chalao (search ka safa nahi). */
    private String youtube(String q) {
        try {
            int[] code = new int[1];
            String html = Brain.http("https://www.youtube.com/results?search_query=" + enc(q) + "&sp=EgIQAQ%253D%253D", null, null, code);
            java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"videoId\":\"([\\w-]{11})\"").matcher(html);
            if (m.find()) {
                String id = m.group(1);
                Intent app = new Intent(Intent.ACTION_VIEW, Uri.parse("vnd.youtube:" + id));
                app.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try { startActivity(app); return q + " chala diya"; }
                catch (ActivityNotFoundException e) { return openUrl("https://www.youtube.com/watch?v=" + id, q + " chala diya"); }
            }
        } catch (Exception ignored) { }
        return openUrl("https://www.youtube.com/results?search_query=" + enc(q), "YouTube par " + q + " dhoond diya, pehla video chala dein");
    }

    /** Namaz ke auqaat (aladhan.com), shehar ya phone ki location se. */
    private String namaz(String city) {
        try {
            int[] code = new int[1];
            String url;
            if (city == null || city.trim().isEmpty()) {
                Location loc = getLocation();
                url = loc != null ? "https://api.aladhan.com/v1/timings?latitude=" + loc.getLatitude() + "&longitude=" + loc.getLongitude() + "&method=1&school=1"
                        : "https://api.aladhan.com/v1/timingsByCity?city=Lahore&country=Pakistan&method=1&school=1";
            } else {
                url = "https://api.aladhan.com/v1/timingsByCity?city=" + enc(city) + "&country=Pakistan&method=1&school=1";
            }
            JSONObject t = new JSONObject(Brain.http(url, null, null, code)).getJSONObject("data").getJSONObject("timings");
            return "Fajr " + t.getString("Fajr") + ", Zohar " + t.getString("Dhuhr") + ", Asr " + t.getString("Asr")
                    + ", Maghrib " + t.getString("Maghrib") + ", Isha " + t.getString("Isha");
        } catch (Exception e) {
            return "Namaz ka waqt nahi mil saka (internet?)";
        }
    }

    private String alarm(int hour, int minute, String label) {
        Intent it = new Intent(AlarmClock.ACTION_SET_ALARM);
        it.putExtra(AlarmClock.EXTRA_HOUR, hour);
        it.putExtra(AlarmClock.EXTRA_MINUTES, minute);
        it.putExtra(AlarmClock.EXTRA_MESSAGE, label);
        it.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        return launch(it, String.format(Locale.US, "Alarm %02d:%02d par laga diya", hour, minute));
    }

    private String timer(double minutes, String label) {
        Intent it = new Intent(AlarmClock.ACTION_SET_TIMER);
        it.putExtra(AlarmClock.EXTRA_LENGTH, (int) Math.max(1, Math.round(minutes * 60)));
        it.putExtra(AlarmClock.EXTRA_MESSAGE, label);
        it.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        return launch(it, "Timer laga diya: " + minutes + " minute");
    }

    private String torch(boolean on) {
        try {
            CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean flash = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (flash != null && flash) {
                    cm.setTorchMode(id, on);
                    return on ? "Torch on kar di" : "Torch band kar di";
                }
            }
            return "Is phone mein torch nahi mili";
        } catch (Exception e) {
            return "Torch nahi chal saki";
        }
    }

    private String battery() {
        BatteryManager bm = (BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        int pct = bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        boolean ch = bm.isCharging();
        return "Battery " + pct + " percent hai" + (ch ? ", charge ho rahi hai" : "");
    }

    private String weather(String city) {
        try {
            int[] code = new int[1];
            String txt = Brain.http("https://wttr.in/" + enc(city) + "?format=j1", null, null, code);
            JSONObject d = new JSONObject(txt);
            JSONObject c = d.getJSONArray("current_condition").getJSONObject(0);
            String area = city;
            try {
                area = d.getJSONArray("nearest_area").getJSONObject(0).getJSONArray("areaName")
                        .getJSONObject(0).getString("value");
            } catch (Exception ignored) {
            }
            return area + " mein abhi " + c.getString("temp_C") + " degree, "
                    + c.getJSONArray("weatherDesc").getJSONObject(0).getString("value")
                    + ", nami " + c.getString("humidity") + "%";
        } catch (Exception e) {
            return "Mausam nahi mil saka";
        }
    }

    // ------------------------------------------------------------------ phone calls
    private static final String[] CALL_PERMS = {Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG, Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.READ_CONTACTS, Manifest.permission.SEND_SMS};

    private boolean visible = false;

    private String[] wantedPerms() {
        if (Build.VERSION.SDK_INT < 33) return CALL_PERMS;
        String[] all = java.util.Arrays.copyOf(CALL_PERMS, CALL_PERMS.length + 1);
        all[CALL_PERMS.length] = Manifest.permission.POST_NOTIFICATIONS;
        return all;
    }

    private boolean callPermsOk() {
        for (String pm : wantedPerms()) {
            if (checkSelfPermission(pm) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private void askCallPermissions() {
        prefs.edit().putBoolean("asked_calls", true).apply();
        if (!callPermsOk()) requestPermissions(wantedPerms(), REQ_CALLS);
    }

    /** Call bajte waqt "utha lo / kaat do / busy" - AI se pehle, foran. */
    private boolean handleCallCommand(String low) {
        if (!CallHelper.ringing) return false;
        String r = null;
        if (low.contains("busy") || low.contains("message") || low.contains("msg") || low.contains("sms")
                || low.contains("baad mein")) {
            r = CallHelper.busyReply(this);
        } else if (low.contains("kaat") || low.contains("kat do") || low.contains("kato") || low.contains("reject")
                || low.contains("cut") || low.contains("band karo") || low.contains("nahi")) {
            r = CallHelper.decline(this);
        } else if (low.contains("utha") || low.contains("uthao") || low.contains("receive") || low.contains("answer")
                || low.contains("pick") || low.contains("haan") || low.contains("han ji") || low.contains("baat karao")) {
            r = CallHelper.answer(this);
        }
        if (r == null) return false;
        addSys("> " + r);
        setState(OrbView.IDLE, r);
        busy = false;
        return true;                                       // call par Maya chup rahe
    }

    @Override
    public void onIncomingCall(String who) {
        ui.post(() -> {
            if (recognizer != null && listening) recognizer.cancel();
            listening = false;
            busy = false;
            handsFree = true;
            silentCount = 0;
            String line = CallHelper.announcement(this, who);
            addSys("📞 " + line);
            say(line + ". Utha loon, kaat doon, ya busy ka message bhej doon? ||| "
                    + line + ". Utha loon, kaat doon, ya busy ka message bhej doon?");
        });
    }

    @Override
    public void onCallEnded() {
        ui.post(() -> {
            if (recognizer != null && listening) recognizer.cancel();
            listening = false;
            if (tts != null) tts.stop();
            handsFree = false;                             // call ke dauran mic band
            setState(OrbView.IDLE, "Call - baat khatam ho to gole ko dabayein");
        });
    }

    // ------------------------------------------------------------------ settings
    private void openSettings() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(10), dp(20), dp(0));
        EditText eKey = field(box, "Gemini AI key (aistudio.google.com/apikey)", key(), true);
        EditText eUser = field(box, "Aap ko kya bulaye", userName(), false);
        EditText eName = field(box, "Assistant ka naam", mayaName(), false);
        EditText ePet = field(box, "Pyar se kya bulaye (Jaan, Shona...)", prefs.getString("pet", "Jaan"), false);
        EditText eChat = field(box, "Chup rahein to kitne second baad khud baat kare (0 = kabhi nahi)", String.valueOf(prefs.getInt("chatty_sec", 45)), false);
        CheckBox cPyar = check(box, "💕 Pyar mode (girlfriend jaisi baatein)", prefs.getBoolean("pyar", true));
        CheckBox cBehes = check(box, "😤 Behes (apni raaye par ar jaye)", prefs.getBoolean("behes", true));
        EditText eLang = field(box, "Mic ki zubaan (en-IN = Roman, ur-PK = Urdu)", prefs.getString("lang", "en-IN"), false);
        EditText eCon = field(box, "Contacts (har line: naam = number)", prefs.getString("contacts", ""), false);
        eCon.setSingleLine(false);
        eCon.setMinLines(3);
        CheckBox cAnn = check(box, "📞 Call aaye to naam bol kar batao", prefs.getBoolean("call_announce", true));
        CheckBox cWatch = check(box, "⌚ Watch / notification par paigham bhejo", prefs.getBoolean("watch", true));
        CheckBox cBusy = check(box, "🔕 Busy mode (har call kaat kar SMS bhejo)", prefs.getBoolean("busy_mode", false));
        EditText eBusy = field(box, "Busy SMS (khaali = '" + userName() + " abhi busy hain...')",
                prefs.getString("busy_msg", ""), false);
        ScrollView sv = new ScrollView(this);
        sv.addView(box);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("⚙  Settings")
                .setView(sv)
                .setPositiveButton("Save", (d, w) -> {
                    prefs.edit().putString("key", eKey.getText().toString().trim())
                            .putString("user", eUser.getText().toString().trim().isEmpty() ? "Boss" : eUser.getText().toString().trim())
                            .putString("name", eName.getText().toString().trim().isEmpty() ? "Nisha" : eName.getText().toString().trim())
                            .putString("pet", ePet.getText().toString().trim().isEmpty() ? "Jaan" : ePet.getText().toString().trim())
                            .putInt("chatty_sec", Math.max(0, (int) Mind.money(eChat.getText().toString())))
                            .putBoolean("pyar", cPyar.isChecked())
                            .putBoolean("behes", cBehes.isChecked())
                            .putString("lang", eLang.getText().toString().trim().isEmpty() ? "en-IN" : eLang.getText().toString().trim())
                            .putString("contacts", eCon.getText().toString())
                            .putBoolean("call_announce", cAnn.isChecked())
                            .putBoolean("busy_mode", cBusy.isChecked())
                            .putBoolean("watch", cWatch.isChecked())
                            .putString("busy_msg", eBusy.getText().toString().trim()).apply();
                    addSys("Settings save ho gayi ✅");
                    if ((cAnn.isChecked() || cBusy.isChecked()) && !callPermsOk()) askCallPermissions();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private CheckBox check(LinearLayout box, String label, boolean on) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setChecked(on);
        cb.setTextSize(14);
        cb.setPadding(0, dp(8), 0, dp(4));
        box.addView(cb);
        return cb;
    }

    private EditText field(LinearLayout box, String label, String value, boolean secret) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setTextColor(MUTE);
        l.setTextSize(12);
        l.setPadding(0, dp(10), 0, dp(2));
        box.addView(l);
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextSize(15);
        e.setSingleLine(true);
        if (secret) e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        box.addView(e);
        return e;
    }

    // ------------------------------------------------------------------ lifecycle
    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        boolean ok = res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED;
        if (req == REQ_MIC && ok && ttsReady && !busy) startListening();
        if (req == REQ_MIC && !prefs.getBoolean("asked_calls", false)) ui.postDelayed(this::askCallPermissions, 400);
        if (req == REQ_CALLS) addSys(callPermsOk() ? "📞 Calls ki ijazat mil gayi ✅ ab call aaye to bataungi"
                : "📞 Calls ki kuch ijazat nahi mili - Settings mein dobara ON kar ke Save karein");
        if (req == REQ_LOC) addSys(ok ? "Location ki ijazat mil gayi ✅ ab dobara kahein" : "Location ki ijazat nahi mili");
        if (req == REQ_CONTACTS) addSys(ok ? "Contacts ki ijazat mil gayi ✅ ab dobara kahein" : "Contacts ki ijazat nahi mili");
    }

    @Override
    protected void onResume() {
        super.onResume();
        CallHelper.listener = this;
        visible = true;
        if (ttsReady && handsFree && !busy && !listening && (tts == null || !tts.isSpeaking())) {
            ui.postDelayed(this::startListening, 500);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (CallHelper.listener == this) CallHelper.listener = null;
        visible = false;
        if (recognizer != null && listening) recognizer.cancel();
        listening = false;
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        worker.shutdownNow();
        super.onDestroy();
    }
}
