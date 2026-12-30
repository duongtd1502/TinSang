package vn.vibecity.tinsang;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Gọi AI: thử lần lượt từng hãng có khóa, hãng này lỗi thì sang hãng kế. */
final class Ai {
    static final String GEMINI = "gemini", CLAUDE = "claude", OPENAI = "openai";
    static final String[] ALL = {GEMINI, CLAUDE, OPENAI};
    static final long WAIT = 40000;
    static String name(String p) { return p.equals(GEMINI) ? "Gemini" : p.equals(CLAUDE) ? "Claude" : "ChatGPT"; }
    /** Tên model hay đổi. Khi hãng bỏ một model, app tự thử model kế tiếp trong danh sách. */
    static String[] models(String p) {
        return p.equals(GEMINI) ? new String[]{"gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite"}
            : p.equals(CLAUDE) ? new String[]{"claude-haiku-5-5"} : new String[]{"gpt-6-luna", "gpt-5.4-mini"};
    }
    static final class Failed extends IOException {
        final boolean busy, badKey;
        Failed(String m, boolean busy, boolean badKey) { super(m); this.busy = busy; this.badKey = badKey; }
    }

    private final Net net;
    private final Map<String, String> keys = new LinkedHashMap<>();
    String used = "";
    /** @param keys khóa theo hãng, hãng nào đứng trước được gọi trước */
    Ai(Net net, Map<String, String> keys) { this.net = net; for (Map.Entry<String, String> e : keys.entrySet()) if (!e.getValue().isEmpty()) this.keys.put(e.getKey(), e.getValue()); }

    JSONObject ask(String prompt) throws IOException {
        if (keys.isEmpty()) throw new IOException("Chưa có khóa API. Mở Cài đặt để nhập.");
        List<String> errors = new ArrayList<>();
        for (int round = 0; round < 2; round++) {
            boolean busy = false;
            errors.clear();
            for (String p : keys.keySet()) {
                for (String model : models(p)) {
                    try {
                        JSONObject o = json(call(p, model, keys.get(p), prompt));
                        used = name(p);
                        return o;
                    } catch (InterruptedIOException e) {
                        if (Thread.currentThread().isInterrupted()) throw e;
                        errors.add(name(p) + ": quá lâu không trả lời");
                    } catch (Failed e) {
                        errors.add(name(p) + ": " + e.getMessage());
                        busy |= e.busy;
                        if (e.badKey) break;
                    } catch (IOException e) {
                        errors.add(name(p) + ": " + (e.getMessage() == null ? "lỗi mạng" : e.getMessage()));
                    }
                }
            }
            if (!busy || round == 1) break;
            net.pause(WAIT); // gói miễn phí giới hạn số lượt mỗi phút
        }
        throw new IOException(String.join("\n", new java.util.LinkedHashSet<>(errors)));
    }

    private String call(String p, String model, String key, String prompt) throws IOException {
        Map<String, String> h = new LinkedHashMap<>();
        String url;
        try {
            JSONObject b = new JSONObject();
            if (p.equals(GEMINI)) {
                url = "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent";
                h.put("x-goog-api-key", key);
                b.put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", prompt)))));
                b.put("generationConfig", new JSONObject().put("responseMimeType", "application/json"));
            } else {
                JSONArray msg = new JSONArray().put(new JSONObject().put("role", "user").put("content", prompt));
                b.put("model", model).put("messages", msg);
                if (p.equals(CLAUDE)) {
                    url = "https://api.anthropic.com/v1/messages";
                    h.put("x-api-key", key);
                    h.put("anthropic-version", "2023-06-01");
                    b.put("max_tokens", 8000);
                } else {
                    url = "https://api.openai.com/v1/chat/completions";
                    h.put("Authorization", "Bearer " + key);
                    b.put("response_format", new JSONObject().put("type", "json_object"));
                }
            }
            Net.Reply r = net.post(url, h, b.toString());
            if (r.code != 200) throw failure(r);
            JSONObject o = new JSONObject(r.body);
            StringBuilder t = new StringBuilder();
            if (p.equals(OPENAI)) t.append(o.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content"));
            else {
                JSONArray parts = p.equals(CLAUDE) ? o.getJSONArray("content") : o.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                for (int i = 0; i < parts.length(); i++) if (!parts.getJSONObject(i).optBoolean("thought")) t.append(parts.getJSONObject(i).optString("text"));
            }
            return t.toString();
        } catch (JSONException e) { throw new Failed("trả lời không đúng dạng", false, false); }
    }
    private static Failed failure(Net.Reply r) {
        String m = "";
        try { m = new JSONObject(r.body).getJSONObject("error").optString("message"); } catch (JSONException e) { m = ""; }
        String low = m.toLowerCase(java.util.Locale.ROOT);
        boolean key = r.code == 401 || r.code == 403 || r.code == 400 && low.contains("api key") || r.code == 400 && low.contains("credit") || r.code == 429 && low.contains("insufficient");
        boolean busy = !key && (r.code == 429 || r.code >= 500);
        String say = r.code == 401 || r.code == 403 || r.code == 400 && low.contains("api key") ? "khóa API không dùng được"
            : key ? "tài khoản hết tiền" : r.code == 429 ? "hết lượt gọi" : r.code == 404 ? "model không còn" : r.code >= 500 ? "máy chủ đang bận" : "không nhận yêu cầu";
        return new Failed(say + " (" + r.code + ")" + (m.isEmpty() || busy ? "" : ". " + Text.clip(m.replaceAll("\\s+", " "), 140)), busy, key);
    }
    static JSONObject json(String s) throws Failed {
        int a = s.indexOf('{'), b = s.lastIndexOf('}');
        try { if (a >= 0 && b > a) return new JSONObject(s.substring(a, b + 1)); } catch (JSONException e) { throw new Failed("trả lời không đúng dạng", false, false); }
        throw new Failed("trả lời không đúng dạng", false, false);
    }
}
