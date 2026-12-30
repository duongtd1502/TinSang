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
    /** Nghỉ giữa các vòng: máy chủ bận thường chỉ vài giây, còn gói miễn phí giới hạn số lượt mỗi phút. */
    static final long[] WAIT = {8000, 40000};
    /** Model vừa bận thì xếp cuối hàng trong chừng này, để lần sau gọi ngay model đang chạy được. */
    static final long TIRED = 3 * 3600000L;
    static String name(String p) { return p.equals(GEMINI) ? "Gemini" : p.equals(CLAUDE) ? "Claude" : "ChatGPT"; }
    /** Tên model hay đổi. Khi hãng bỏ một model, app tự thử model kế tiếp trong danh sách. */
    static String[] models(String p) {
        return p.equals(GEMINI) ? new String[]{"gemini-3.8-flash", "gemini-3.6-flash", "gemini-3.5-flash-lite", "gemini-3.1-flash-lite"}
            : p.equals(CLAUDE) ? new String[]{"claude-haiku-5-5"} : new String[]{"gpt-6-luna", "gpt-5.4-mini"};
    }
    static final class Failed extends IOException {
        final boolean busy, badKey;
        Failed(String m, boolean busy, boolean badKey) { super(m); this.busy = busy; this.badKey = badKey; }
    }

    private final Net net;
    private final Map<String, String> keys = new LinkedHashMap<>();
    volatile String used = "";
    /** Model vừa hỏng trong lần chạy này: các lượt sau bỏ qua cho đỡ mất công chờ. */
    private final java.util.Set<String> skip = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Model → lúc hết phải xếp cuối. Được lưu lại giữa các lần chạy. */
    final Map<String, Long> tired = new java.util.concurrent.ConcurrentHashMap<>();
    private List<String> order(String p) {
        List<String> l = new ArrayList<>(java.util.Arrays.asList(models(p)));
        long now = System.currentTimeMillis();
        l.sort((a, b) -> Boolean.compare(tired.getOrDefault(a, 0L) > now, tired.getOrDefault(b, 0L) > now));
        return l;
    }
    private void rest(String model) { tired.put(model, System.currentTimeMillis() + TIRED); }
    private long tokens;
    synchronized long tokens() { return tokens; }
    private synchronized void spent(long n) { tokens += n; }
    /** @param keys khóa theo hãng, hãng nào đứng trước được gọi trước */
    Ai(Net net, Map<String, String> keys) { this.net = net; for (Map.Entry<String, String> e : keys.entrySet()) if (!e.getValue().isEmpty()) this.keys.put(e.getKey(), e.getValue()); }

    JSONObject ask(String prompt) throws IOException {
        if (keys.isEmpty()) throw new IOException("Chưa có khóa API. Mở Cài đặt để nhập.");
        List<String> errors = new ArrayList<>();
        for (int round = 0; round <= WAIT.length; round++) {
            boolean busy = false;
            errors.clear();
            int left = 0;
            for (String p : keys.keySet()) for (String m : models(p)) if (!skip.contains(m)) left++;
            if (left == 0) skip.clear();
            for (String p : keys.keySet()) {
                for (String model : order(p)) {
                    if (skip.contains(model)) continue;
                    long from = System.nanoTime();
                    try {
                        JSONObject o = json(call(p, model, keys.get(p), prompt));
                        used = name(p);
                        tired.remove(model);
                        return o;
                    } catch (InterruptedIOException e) {
                        if (Thread.currentThread().isInterrupted()) throw e;
                        errors.add(name(p) + ": quá lâu không trả lời");
                        skip.add(model);
                        rest(model);
                        Trace.add("AI " + model + ": quá thời gian chờ sau " + Trace.sec(from));
                    } catch (Failed e) {
                        errors.add(name(p) + ": " + e.getMessage());
                        busy |= e.busy;
                        Trace.add("AI " + model + ": lỗi sau " + Trace.sec(from) + ", " + e.getMessage());
                        if (e.busy) rest(model);
                        if (!e.busy || System.nanoTime() - from > 10000000000L) skip.add(model); // bận mà còn bắt chờ lâu thì thôi hẳn trong lần chạy này
                        if (e.badKey) { skip.addAll(java.util.Arrays.asList(models(p))); break; }
                    } catch (IOException e) {
                        errors.add(name(p) + ": " + (e.getMessage() == null ? "lỗi mạng" : e.getMessage()));
                        Trace.add("AI " + model + ": lỗi sau " + Trace.sec(from) + ", " + Trace.why(e));
                    }
                }
            }
            if (!busy) break;
            if (round == WAIT.length) { if (keys.size() == 1) errors.add("Nhập thêm khóa của một AI khác trong Cài đặt thì app tự chuyển sang khi " + name(keys.keySet().iterator().next()) + " bận."); break; }
            Trace.add("AI: hết lượt hoặc máy chủ bận, nghỉ " + WAIT[round] / 1000 + "s rồi thử lại");
            net.pause(WAIT[round]);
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
                b.put("generationConfig", new JSONObject().put("responseMimeType", "application/json")
                    .put("thinkingConfig", new JSONObject().put("thinkingLevel", "low"))); // mặc định là medium, chậm hơn nhiều mà tóm tắt tin không cần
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
            long from = System.nanoTime();
            Net.Reply r = net.post(url, h, b.toString());
            if (r.code != 200) throw failure(r);
            JSONObject o = new JSONObject(r.body);
            usage(p, model, o, prompt.length(), Trace.sec(from));
            StringBuilder t = new StringBuilder();
            if (p.equals(OPENAI)) t.append(o.getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content"));
            else {
                JSONArray parts = p.equals(CLAUDE) ? o.getJSONArray("content") : o.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts");
                for (int i = 0; i < parts.length(); i++) if (!parts.getJSONObject(i).optBoolean("thought")) t.append(parts.getJSONObject(i).optString("text"));
            }
            return t.toString();
        } catch (JSONException e) { throw new Failed("trả lời không đúng dạng", false, false); }
    }
    private void usage(String p, String model, JSONObject o, int chars, String took) {
        JSONObject u = o.optJSONObject(p.equals(GEMINI) ? "usageMetadata" : "usage");
        if (u == null) u = new JSONObject();
        long in = u.optLong(p.equals(GEMINI) ? "promptTokenCount" : p.equals(CLAUDE) ? "input_tokens" : "prompt_tokens");
        long out = u.optLong(p.equals(GEMINI) ? "candidatesTokenCount" : p.equals(CLAUDE) ? "output_tokens" : "completion_tokens"), think = u.optLong("thoughtsTokenCount");
        spent(in + out + think);
        Trace.add("AI " + model + ": xong sau " + took + ", gửi " + chars + " ký tự, token vào " + in + ", nghĩ " + think + ", ra " + out);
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
