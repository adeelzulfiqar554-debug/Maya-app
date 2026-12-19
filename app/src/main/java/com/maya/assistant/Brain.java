package com.maya.assistant;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** NISHA ka dimaagh (Gemini) - baat bhi karta hai aur tools (phone ke kaam) bhi chalata hai. */
public class Brain {

    public interface ToolRunner {
        String run(String name, JSONObject args);
    }

    public interface ActionLog {
        void onAction(String name);
    }

    private static final String[] MODELS = {
            "gemini-3.5-flash-lite", "gemini-3.6-flash", "gemini-3.8-flash", "gemini-flash-latest"};

    private final JSONArray history = new JSONArray();
    private String model = null;
    private boolean fast = true;

    public static class Result {
        public String text;
        public String error;
    }

    private static JSONObject fn(String name, String desc, String... props) throws Exception {
        // props: "naam|TYPE|tafseel|req"  (req = 1 zaroori, 0 optional)
        JSONObject f = new JSONObject();
        f.put("name", name);
        f.put("description", desc);
        if (props.length > 0) {
            JSONObject params = new JSONObject();
            params.put("type", "OBJECT");
            JSONObject p = new JSONObject();
            JSONArray req = new JSONArray();
            for (String s : props) {
                String[] x = s.split("\\|");
                JSONObject one = new JSONObject();
                one.put("type", x[1]);
                one.put("description", x[2]);
                p.put(x[0], one);
                if (x.length > 3 && x[3].equals("1")) req.put(x[0]);
            }
            params.put("properties", p);
            params.put("required", req);
            f.put("parameters", params);
        }
        return f;
    }

    private static JSONArray tools() throws Exception {
        JSONArray a = new JSONArray();
        a.put(fn("open_app", "Phone par koi app kholna (YouTube, WhatsApp, camera, settings, gallery, maps...)",
                "name|STRING|app ka naam|1"));
        a.put(fn("play_youtube", "YouTube par gaana/video seedha chalana (Boss gaana sunane ko kahe)", "query|STRING|kya chalana hai|1"));
        a.put(fn("web_search", "Google par search karna, sirf jab user khud kahe", "query|STRING|search|1"));
        a.put(fn("send_whatsapp", "Kisi contact ko WhatsApp message tayyar karke kholna",
                "contact|STRING|contact ka naam ya number|1", "message|STRING|message|1"));
        a.put(fn("send_location", "User ki current location kisi contact ko WhatsApp par bhejna",
                "contact|STRING|contact ka naam ya number|1"));
        a.put(fn("my_location", "User ki apni current location batana"));
        a.put(fn("call_contact", "Kisi ko phone call karna (dialer khulta hai)",
                "contact|STRING|contact ka naam ya number|1"));
        a.put(fn("send_sms", "Kisi ko SMS likh kar kholna",
                "contact|STRING|naam ya number|1", "message|STRING|message|1"));
        a.put(fn("set_alarm", "Alarm lagana", "hour|NUMBER|ghanta 0-23|1", "minute|NUMBER|minute 0-59|1",
                "label|STRING|alarm ka naam|0"));
        a.put(fn("set_timer", "Timer / kuch der baad yaad dilana", "minutes|NUMBER|kitne minute|1",
                "label|STRING|kis cheez ka|0"));
        a.put(fn("flashlight", "Torch on/off", "on|BOOLEAN|true = on, false = off|1"));
        a.put(fn("battery", "Phone ki battery batana"));
        a.put(fn("weather", "Mausam batana", "city|STRING|shehar, khali = apna shehar|0"));
        a.put(fn("navigate", "Google Maps par kisi jagah ka raasta kholna", "place|STRING|jagah|1"));
        a.put(fn("answer_call", "Bajne wali phone call utha lena (receive)"));
        a.put(fn("decline_call", "Bajne wali ya chalti phone call kaat dena"));
        a.put(fn("busy_reply", "Bajne wali call kaat kar caller ko 'abhi busy hain' wala SMS bhej dena"));
        a.put(fn("busy_mode", "Busy mode on/off: on ho to har call khud kat kar caller ko SMS chala jata hai",
                "on|BOOLEAN|true = on, false = off|1"));
        a.put(fn("remember_fact", "User ki koi zaroori baat hamesha ke liye yaad rakhna",
                "fact|STRING|baat|1"));
        a.put(fn("namaz_times", "Aaj ke namaz ke auqaat", "city|STRING|shehar, khali = phone ki location|0"));
        a.put(fn("add_expense", "Boss ka kharcha likhna (jaise '500 petrol par')", "amount|STRING|raqam rupay|1",
                "category|STRING|khana, petrol, bill, kapde, mobile, ghar, sehat, parhai, aam|0", "note|STRING|tafseel|0"));
        a.put(fn("expense_report", "Kharche ka hisaab", "period|STRING|aaj, hafta ya mahina|0"));
        a.put(fn("set_budget", "Mahine ka budget rakhna", "amount|STRING|rupay, 0 = hatao|1"));
        return a;
    }

    public Result ask(String apiKey, String persona, String userText, ToolRunner runner, ActionLog log) {
        Result res = new Result();
        try {
            JSONObject u = new JSONObject();
            u.put("role", "user");
            u.put("parts", new JSONArray().put(new JSONObject().put("text", userText)));
            history.put(u);
            for (int round = 0; round < 4; round++) {
                JSONObject body = new JSONObject();
                body.put("system_instruction", new JSONObject().put("parts",
                        new JSONArray().put(new JSONObject().put("text", persona))));
                body.put("contents", trimmed());
                body.put("tools", new JSONArray().put(new JSONObject().put("function_declarations", tools())));

                JSONObject data = post(apiKey, body, res);
                if (data == null) {
                    history.remove(history.length() - 1);
                    return res;
                }
                JSONObject content;
                try {
                    content = data.getJSONArray("candidates").getJSONObject(0).getJSONObject("content");
                } catch (Exception e) {
                    content = new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", "Ji?")));
                }
                content.put("role", "model");
                history.put(content);
                JSONArray parts = content.optJSONArray("parts");
                if (parts == null) parts = new JSONArray();

                JSONArray responses = new JSONArray();
                StringBuilder text = new StringBuilder();
                for (int i = 0; i < parts.length(); i++) {
                    JSONObject part = parts.getJSONObject(i);
                    if (part.has("functionCall")) {
                        JSONObject call = part.getJSONObject("functionCall");
                        String name = call.optString("name");
                        JSONObject args = call.optJSONObject("args");
                        if (args == null) args = new JSONObject();
                        if (log != null) log.onAction(name);
                        String out;
                        try {
                            out = runner.run(name, args);
                        } catch (Exception e) {
                            out = "Error: " + e.getMessage();
                        }
                        JSONObject fr = new JSONObject();
                        fr.put("name", name);
                        fr.put("response", new JSONObject().put("result", out));
                        responses.put(new JSONObject().put("functionResponse", fr));
                    } else if (part.has("text") && !part.optBoolean("thought")) {
                        text.append(part.optString("text"));
                    }
                }
                if (responses.length() == 0) {
                    String t = text.toString().replaceAll("[*#`]", "").trim();
                    res.text = t.isEmpty() ? "Ji?" : t;
                    return res;
                }
                JSONObject toolMsg = new JSONObject();
                toolMsg.put("role", "user");
                toolMsg.put("parts", responses);
                history.put(toolMsg);
            }
            res.text = "Kaam ho gaya.";
        } catch (Exception e) {
            res.error = "Masla: " + e.getMessage();
        }
        return res;
    }

    /** Aakhri 30 baatein, lekin shuru hamesha user ke text se ho. */
    private JSONArray trimmed() throws Exception {
        int start = Math.max(0, history.length() - 30);
        while (start < history.length()) {
            JSONObject m = history.getJSONObject(start);
            JSONObject p0 = m.getJSONArray("parts").getJSONObject(0);
            if (m.optString("role").equals("user") && p0.has("text")) break;
            start++;
        }
        JSONArray out = new JSONArray();
        for (int i = start; i < history.length(); i++) out.put(history.get(i));
        return out;
    }

    private JSONObject post(String key, JSONObject body, Result res) {
        String[] models = model != null ? new String[]{model} : MODELS;
        String last = "?";
        for (String m : models) {
            try {
                JSONObject b = new JSONObject(body.toString());
                if (fast) {
                    b.put("generationConfig", new JSONObject()
                            .put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"))
                            .put("maxOutputTokens", 600));
                }
                int[] code = new int[1];
                String txt = http("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent",
                        key, b.toString(), code);
                if (code[0] == 400 && fast && !txt.contains("API key")) {
                    fast = false;
                    txt = http("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent",
                            key, body.toString(), code);
                }
                if (code[0] == 200) {
                    model = m;
                    return new JSONObject(txt);
                }
                if ((code[0] == 400 || code[0] == 401 || code[0] == 403) && txt.contains("API key")) {
                    res.error = "AI key ghalat hai - Settings mein sahi key daalein.";
                    return null;
                }
                if (code[0] == 429) {
                    res.error = "AI ki free limit poori ho gayi, thodi der baad koshish karein.";
                    return null;
                }
                last = m + ": " + code[0];
            } catch (Exception e) {
                res.error = "Internet nahi mila.";
                return null;
            }
        }
        res.error = "AI se jawab nahi mila (" + last + ")";
        return null;
    }

    static String http(String url, String key, String body, int[] code) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(40000);
        c.setRequestProperty("Content-Type", "application/json");
        if (key != null) c.setRequestProperty("x-goog-api-key", key);
        if (body != null) {
            c.setRequestMethod("POST");
            c.setDoOutput(true);
            try (OutputStream os = c.getOutputStream()) {
                os.write(body.getBytes(StandardCharsets.UTF_8));
            }
        }
        code[0] = c.getResponseCode();
        InputStream in = code[0] >= 400 ? c.getErrorStream() : c.getInputStream();
        if (in == null) return "";
        StringBuilder sb = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
        }
        return sb.toString();
    }
}
