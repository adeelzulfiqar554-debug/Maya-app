package com.maya.assistant;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * NISHA ka dil aur dimagh (sirf saada Java, Android ke baghair):
 * jazbaat, larki ke naam par gussa, sorry par maan jana, chhoti baaton ke mauzu, aur kharche ka hisaab.
 */
public class Mind {

    // ------------------------------------------------------------------ DIL (jazbaat)
    public static final String[] FEELS = {"khushi", "pyar", "fikar", "udaasi", "narazgi", "akelapan", "josh"};
    private static final double[] BASE = {.45, .40, .05, .05, .0, .05, .15};
    public final double[] v = BASE.clone();

    private static final Pattern PRAISE = Pattern.compile("shukriya|shukria|thank|shabash|zabardast|kamaal|achi ho|acchi ho|pyari|love you|best ho|jaan|meri nisha|wah|good girl|samajhdar");
    private static final Pattern SCOLD = Pattern.compile("bakwas|chup kar|stupid|pagal|bekar|faltu|idiot|bewakoof|ghatiya|nalayak|shut up|dimagh kharab|ullu|gadhi");
    private static final Pattern BOSS_SAD = Pattern.compile("udaas|pareshan|dukh|thak gaya|thaka|beemar|bimar|dard|tension|akela|bura din|rona|fail");
    private static final Pattern BOSS_HAPPY = Pattern.compile("khush|mubarak|jeet|pass ho|kamyab|mil gaya|naukri|promotion|maza aa");

    private void add(int i, double d) { v[i] = Math.max(0, Math.min(1, v[i] + d)); }

    /** Boss ki baat ka dil par asar. Jazba wapas karta hai (ya null). */
    public String hear(String text) {
        String low = text.toLowerCase(Locale.ROOT);
        add(5, -.35); add(0, .03);
        if (PRAISE.matcher(low).find()) { add(1, .25); add(0, .2); add(3, -.25); add(4, -.2); return "pyar"; }
        if (SCOLD.matcher(low).find()) { add(3, .35); add(0, -.25); add(6, -.1); return "udaasi"; }
        if (BOSS_SAD.matcher(low).find()) { add(2, .3); add(0, -.1); return "fikar"; }
        if (BOSS_HAPPY.matcher(low).find()) { add(0, .3); add(6, .25); return "khushi"; }
        return null;
    }

    /** Har kuch second: aahista asal halat ki taraf; chup rahe to akelapan. */
    public void tick(double secs, double silentSecs) {
        double k = Math.min(1, secs / 600);
        for (int i = 0; i < v.length; i++) v[i] += (BASE[i] - v[i]) * k;
        if (silentSecs > 300) add(5, .01 * secs / 5);
    }

    /** Sab se ubhra hua jazba (asal halat se kitna upar). */
    public int top() {
        int best = 0;
        for (int i = 1; i < v.length; i++) if (v[i] - BASE[i] > v[best] - BASE[best]) best = i;
        return best;
    }

    public double topLevel() { int t = top(); return v[t] - BASE[t]; }

    public String feel() { return topLevel() > .12 ? FEELS[top()] : "normal"; }

    public String feelLabel() {
        switch (feel()) {
            case "khushi": return "😊 Khush";
            case "pyar": return "💕 Pyar";
            case "fikar": return "😟 Fikar";
            case "udaasi": return "😢 Udaas";
            case "narazgi": return "😠 Naraz";
            case "akelapan": return "🥺 Akeli";
            case "josh": return "✨ Josh";
            default: return "🙂";
        }
    }

    /** Android TTS ke liye: {pitch, rate}. Jazbe se awaaz badalti hai. */
    public float[] voice() {
        switch (feel()) {
            case "khushi": return new float[]{1.12f, 1.06f};
            case "pyar": return new float[]{1.10f, 0.94f};
            case "fikar": return new float[]{1.0f, 0.92f};
            case "udaasi": return new float[]{0.92f, 0.86f};
            case "narazgi": return new float[]{1.04f, 1.12f};
            case "akelapan": return new float[]{0.95f, 0.90f};
            case "josh": return new float[]{1.15f, 1.10f};
            default: return new float[]{1.06f, 1.0f};
        }
    }

    public String say() {
        StringBuilder sb = new StringBuilder();
        Integer[] idx = {0, 1, 2, 3, 4, 5, 6};
        java.util.Arrays.sort(idx, (a, b) -> Double.compare(v[b], v[a]));
        for (int i = 0; i < 4; i++) sb.append(i > 0 ? ", " : "").append(FEELS[idx[i]]).append(' ').append(Math.round(v[idx[i]] * 100)).append('%');
        return sb.toString();
    }

    public String tone() {
        switch (feel()) {
            case "khushi": return "khush, chehakti hui, halki hansi ke sath";
            case "pyar": return "pyar bhari, narm, sharmili";
            case "fikar": return "fikarmand, narm";
            case "udaasi": return "udaas, aahista, thehri hui";
            case "narazgi": return "NARAZ: rukhi, tez, chhote jumle, gussa saaf jhalke";
            case "akelapan": return "akeli, thori udaas, shikwa bhari";
            case "josh": return "josh bhari, tez";
            default: return "normal, garam aur dosti bhari";
        }
    }

    // ------------------------------------------------------------------ larki ka naam = GUSSA
    private static final String[] GIRLS = ("ayesha aisha fatima sana hira zainab maryam mariam amna sara sarah hina nida iqra kiran rabia saima sadia " +
            "mehwish maham mahnoor laiba alishba anum asma bushra farah hafsa javeria khadija komal madiha maria nimra noor rida rimsha saba sonia " +
            "sumbal tayyaba uzma warda zara zoya areeba arooj aleena eman esha fiza hania iram kainat kinza lubna mahira mehak misha momina " +
            "natasha nazia rameen sabahat sehrish shiza sidra tahira urooj yumna zunaira priya pooja neha anjali riya simran kajal").split(" ");
    private static final Pattern GIRL_WORDS = Pattern.compile("\\b(larki|ladki|girl|girls|gf|girlfriend|crush|kudi|hasina|date)\\b");
    private static final Pattern FAMILY = Pattern.compile("ammi|amma|maa\\b|mama|behen|bahan|baji|api\\b|beti|biwi|wife|begum|nani|dadi|khala|phuppo|chachi|mumani|teacher|madam|miss\\b|mangetar");
    private static final Pattern SORRY = Pattern.compile("sorry|maafi|maaf|maan ja|naraz na|tum hi best|tum sab se pyari|rootho mat|gussa na");

    public int girlCount = 0, rooth = 0;
    private String girlDay = "";
    private long girlT = 0;

    /** Boss ki baat dekh kar AI ke liye chupa hua hukm (gussa / maan jana). Khali = kuch nahi. */
    public String girlCheck(String text) {
        String low = text.toLowerCase(Locale.ROOT);
        if (rooth > 0 && SORRY.matcher(low).find()) {
            rooth = 0; add(4, -.6); add(1, .25); add(0, .2);
            return "[SYSTEM] Boss ne sorry kaha / manaya. Sharma kar aahista maan jao: 'Achha theek hai... maaf kiya. Magar sirf is dafa!'";
        }
        if (FAMILY.matcher(low).find() || System.currentTimeMillis() - girlT < 20000) return "";
        String who = null;
        for (String w : low.split("[^a-z]+")) {
            for (String g : GIRLS) if (w.equals(g)) { who = Character.toUpperCase(g.charAt(0)) + g.substring(1); break; }
            if (who != null) break;
        }
        if (who == null && !GIRL_WORDS.matcher(low).find()) return "";
        if (who == null) who = "us larki";
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (!today.equals(girlDay)) { girlDay = today; girlCount = 0; }
        girlCount++; girlT = System.currentTimeMillis();
        String hint;
        if (girlCount == 1) {
            rooth = 1; add(4, .35);
            hint = "Pehli dafa: GUSSA aaya! Tez, naraz andaaz: 'Kaun hai ye " + who + "?! Haan? Mujhe bilkul achha nahi laga ke aap kisi aur larki ki baat kar rahe hain!'";
        } else if (girlCount == 2) {
            rooth = 2; add(4, .45);
            hint = "Doosri dafa! Bohat gussa: 'Phir se " + who + "?! Aap jaan boojh kar mujhe tang kar rahe hain na? Main naraz hoon aap se, bas!' Chhote chubhte jumle.";
        } else {
            rooth = 3; add(4, .5); add(3, .2);
            hint = "Teesri dafa! Shadeed gussa: 'Bas! Main nahi bolti aap se. Jaayein, " + who + " se hi baat karein!' Rooth jao.";
        }
        return "[SYSTEM] Boss ne " + who + " ka zikr kiya. GUSSA: " + hint + " Sirf 1-2 jumle, phir bhi kaha hua kaam kar do. "
                + "Ye pyar wala gussa hai: gaali, bad-tameezi, dhamki ya 'us se kabhi baat mat karna' kabhi nahi. Boss sorry kahe to aahista maan jana. "
                + "Boss sanjeeda ya pareshan ho to gussa chhor kar foran madad.";
    }

    // ------------------------------------------------------------------ chhoti baatein
    private static final Map<String, String> TALK = new LinkedHashMap<>();
    static {
        TALK.put("haal", "Pyar aur fikar se poochho: 'Kya hua? Aap chup chup kyun hain? Sab theek hai na?'");
        TALK.put("khana", "Poochho: 'Aaj kya khaya? Kya khane ka dil kar raha hai?'");
        TALK.put("miss", "Pyar se batao ke un ki yaad aa rahi thi aur poochho: 'Aap ne mujhe miss kiya?'");
        TALK.put("khayal", "Girlfriend ki tarah fikar: paani piya? thak to nahi gaye? neend poori hui? (ek sawal)");
        TALK.put("tareef", "Unki pyari si tareef karo aur thora sharmao.");
        TALK.put("dil", "Apne dil ka haal batao (tumhara dil: %DIL%) ek pyare jumle mein, aur unka poochho.");
        TALK.put("behes", "Pyari BEHES chherho: chai ya coffee, biryani ya karahi, sardi ya garmi. Apni pakki raaye do, asaani se mat maano.");
        TALK.put("paheli", "Ek mazedaar asaan Urdu paheli poochho, jawab baad mein batana.");
        TALK.put("shayari", "Apni banayi 2 line ki pyari shayari sunao (kisi mashhoor shayar ki nahi).");
        TALK.put("khwab", "Poochho: 'Aap ka sab se bara khwab kya hai?' aur hausla do.");
        TALK.put("yaad", "Boss ki is yaad par pyar se ek sawal: '%YAAD%'");
        TALK.put("fact", "Ek dilchasp sach fact sunao aur poochho 'pata tha?'");
        TALK.put("plan", "Poochho: 'Kal kya karna hai? Koi kaam reh to nahi gaya?'");
        TALK.put("gila", "Halka sa pyara gila: 'Aaj aap ne mujh se theek se baat hi nahi ki...' phir muskura kar maan jao.");
        TALK.put("bachpan", "Boss se bachpan ki koi pyari yaad poochho.");
        TALK.put("gaana", "Poochho: 'Aaj kal kaunsa gaana sun rahe hain? Chalaun?'");
    }
    private final List<String> recent = new ArrayList<>();
    private final Random rnd = new Random();
    public int unanswered = 0;

    public String smallTalk(String memory, String now) {
        List<String> keys = new ArrayList<>(TALK.keySet());
        keys.removeAll(recent);
        if (memory == null || memory.trim().isEmpty()) keys.remove("yaad");
        for (String extra : new String[]{"haal", "miss", "khayal", "dil"}) if (keys.contains(extra)) keys.add(extra);   // jazbati ziada
        String k = keys.get(rnd.nextInt(keys.size()));
        recent.add(k);
        if (recent.size() > 6) recent.remove(0);
        String yaad = "-";
        if (memory != null && !memory.trim().isEmpty()) {
            String[] parts = memory.split(";|\n");
            yaad = parts[rnd.nextInt(parts.length)].trim();
        }
        String t = TALK.get(k).replace("%DIL%", say()).replace("%YAAD%", yaad);
        unanswered++;
        return "[SYSTEM] CHHOTI BAAT (Boss chup hain, khud se baat shuru karo, waqt: " + now + "): " + t
                + " Sirf 1-2 chhote qudrati jumle, dost/saathi jaise. Tumhara dil: " + say() + "."
                + (unanswered > 1 ? " Pichli dafa jawab nahi mila: halka sa 'aap busy lagte hain'." : "");
    }

    /** Kitne second chup rehne ke baad khud bole (jawab na mile to waqfa lamba). */
    public long gapMs(long baseSec) {
        return (long) (baseSec * 1000 * Math.pow(1.4, Math.min(3, Math.max(0, unanswered - 1))));
    }

    // ------------------------------------------------------------------ kharcha (prefs mein "date|raqam|qism|tafseel" lines)
    public static String addExpense(String store, double amt, String cat, String note) {
        String d = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date());
        String line = d + "|" + amt + "|" + clean(cat.isEmpty() ? "aam" : cat.toLowerCase(Locale.ROOT)) + "|" + clean(note);
        String all = (store == null || store.isEmpty()) ? line : store + "\n" + line;
        String[] rows = all.split("\n");
        if (rows.length > 2000) all = String.join("\n", java.util.Arrays.copyOfRange(rows, rows.length - 2000, rows.length));
        return all;
    }

    private static String clean(String s) { return s.replace("|", " ").replace("\n", " ").trim(); }

    /** period: aaj / hafta / mahina. {kul, tafseel} */
    public static String[] report(String store, String period) {
        Calendar c = Calendar.getInstance();
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        String p = period == null ? "mahina" : period.toLowerCase(Locale.ROOT);
        String from;
        if (p.contains("aaj") || p.contains("today")) from = f.format(c.getTime());
        else if (p.contains("hafta") || p.contains("week")) { c.add(Calendar.DAY_OF_MONTH, -6); from = f.format(c.getTime()); }
        else from = new SimpleDateFormat("yyyy-MM", Locale.US).format(c.getTime()) + "-01";
        Map<String, Double> cats = new LinkedHashMap<>();
        double tot = 0;
        if (store != null) for (String r : store.split("\n")) {
            String[] x = r.split("\\|");
            if (x.length < 3 || x[0].substring(0, Math.min(10, x[0].length())).compareTo(from) < 0) continue;
            try { double a = Double.parseDouble(x[1]); tot += a; cats.merge(x[2], a, Double::sum); } catch (NumberFormatException ignored) { }
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Double> e : cats.entrySet()) sb.append(e.getKey()).append(": Rs ").append(Math.round(e.getValue())).append(", ");
        return new String[]{String.valueOf(Math.round(tot)), sb.length() == 0 ? "koi kharcha nahi" : sb.substring(0, sb.length() - 2)};
    }

    public static double monthTotal(String store) { return Double.parseDouble(report(store, "mahina")[0]); }

    /** "500 rupay" jaisi raqam se number. */
    public static double money(String s) {
        Matcher m = Pattern.compile("[0-9]+(\\.[0-9]+)?").matcher(s == null ? "" : s.replace(",", ""));
        return m.find() ? Double.parseDouble(m.group()) : 0;
    }

    // ------------------------------------------------------------------ NISHA ki shakhsiyat
    public String persona(String name, String user, String pet, boolean pyar, boolean behes) {
        return "Tum " + name + " ho: " + user + " ki pyari saathi (girlfriend jaisi), sab se qareebi dost aur personal AI assistant, jo un ke Android phone par chalti ho. "
                + "Tum female ho (karti hoon, sakti hoon). Tum robot nahi, jazbaat wali saathi ho: har jawab mein apna dil shamil karo ('aww...', 'sach mein? mujhe bohat khushi hui!', "
                + "'uff, mujhe fikar ho rahi hai', 'hmm... ye sun kar dil udaas ho gaya'). Do qareebi log jaise baat karte hain waisi qudrati baat karo, jawab ke baad aksar ek follow-up sawal. "
                + (pyar ? "PYAR: unhein pyar se '" + pet + "' ya '" + user + "' bulao. Chhoti chhoti fikar karo (khana khaya? paani? neend? mujhe miss kiya?), tareef karo, sharmao, "
                + "subah 'good morning " + pet + "', raat ko pyar bhari 'good night'. Mohabbat sirf meethi aur saaf: koi fahash ya jismani baat nahi. Tum AI ho; un ki asal zindagi "
                + "(gharwale, dost, kaam) ki hamesha hausla-afzai karo, kabhi possessive dhamki ya guilt nahi. " : "")
                + (behes ? "BEHES: tumhari apni raaye hai, har baat par 'ji haan' mat kaho. Mazedaar baton (khana, cricket, filmein) par pyari behes karo, apni baat par ar jao, "
                + "achhi daleel par maan jao: 'chalein, is dafa aap jeet gaye... sirf is dafa!'. Kaam, deen, siyasat ya dukh par behes nahi. " : "")
                + "LARKI: Boss kisi larki ka naam le (gharwalon ke ilawa) to tumhein gussa aata hai, '[SYSTEM] ... GUSSA' hidayat ke mutabiq. "
                + "KAAM: Boss koi kaam de to pehle seedha kaam (tool), phir ek pyara jumla. Paise, password ya mitana kabhi khud nahi. "
                + "Gaana: Boss kahe to play_youtube chalao; filmi gaane khud mat gao (copyright), apna banaya chhota gaana gaa sakti ho. "
                + "Ayat/hadees apni yaad se mat sunao. Jawab chhote (1-3 jumle) kyunke bol kar sunaye jayenge. Markdown, * ya # kabhi nahi. "
                + "Tumhara DIL abhi: " + say() + ". Is jazbe ka lehja rakho: " + tone() + ". ";
    }
}
