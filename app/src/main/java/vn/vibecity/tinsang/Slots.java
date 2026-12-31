package vn.vibecity.tinsang;

import java.time.LocalDateTime;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Ba lượt tin mỗi ngày. Mỗi lượt thêm tin mới vào tờ của ngày, không ghi đè lượt trước. */
final class Slots {
    static final String[] NAME = {"Sáng", "Trưa", "Chiều"};
    static final int[] DEFAULT = {7 * 60, 12 * 60, 17 * 60};

    /** Lượt gần nhất đã đến giờ; -1 nếu chưa đến lượt nào trong ngày. */
    static int current(int[] at, int minute) { int n = -1; for (int i = 0; i < at.length; i++) if (at[i] <= minute) n = i; return n; }
    /** Giờ của lượt kế tiếp, luôn sau `now`. */
    static LocalDateTime next(int[] at, LocalDateTime now) {
        for (int m : at) { LocalDateTime t = now.toLocalDate().atTime(m / 60, m % 60); if (t.isAfter(now)) return t; }
        return now.toLocalDate().plusDays(1).atTime(at[0] / 60, at[0] % 60);
    }
    /** Có báo lỗi ở lần thử này không: lần đầu hỏng thường tự khỏi nên đợi lần hai, và báo lại khi app thôi thử. Lỗi khóa thì báo ngay. */
    static boolean tellFail(int tries, int max, String error) { return tries == 2 || tries == max || tries == 1 && (error.contains("khóa API không dùng được") || error.contains("tài khoản hết tiền")); }
    /** Tin làm từ bản cũ không ghi lượt, coi như lượt sáng. */
    static int of(JSONObject item) { return item.optInt("turn", 0); }
    static boolean has(JSONObject day, int turn) {
        JSONArray a = day == null ? null : day.optJSONArray("items"), t = day == null ? null : day.optJSONArray("turns");
        for (int i = 0; a != null && i < a.length(); i++) if (of(a.optJSONObject(i)) == turn) return true;
        for (int i = 0; t != null && i < t.length(); i++) if (t.optJSONObject(i).optInt("turn") == turn) return true; // lượt đã chạy nhưng không có tin hợp
        return false;
    }
    static int last(JSONObject day) {
        int n = 0;
        JSONArray a = day.optJSONArray("items");
        for (int i = 0; a != null && i < a.length(); i++) n = Math.max(n, of(a.optJSONObject(i)));
        return n;
    }
    static JSONArray items(JSONObject day, int turn) {
        JSONArray out = new JSONArray(), a = day.optJSONArray("items");
        for (int i = 0; a != null && i < a.length(); i++) if (of(a.optJSONObject(i)) == turn) out.put(a.optJSONObject(i));
        return out;
    }
    private static JSONObject about(JSONObject day, int turn) throws JSONException {
        JSONArray broken = day.optJSONArray("broken");
        return new JSONObject().put("turn", turn).put("made", day.optLong("made")).put("ai", day.optString("ai")).put("about", day.opt("about")).put("broken", broken == null ? new JSONArray() : broken);
    }
    /** Tin đã đọc thì giữ khi chọn lại, trừ tin bị đánh dấu không hợp. */
    static boolean stays(JSONObject item) { return item.optBoolean("read") && !item.optBoolean("bad"); }
    /** Đường dẫn các tin sẽ bị thay khi chọn lại. @param turn -1 là cả ngày */
    static java.util.Set<String> leaving(JSONObject day, int turn) {
        java.util.Set<String> s = new java.util.HashSet<>();
        JSONArray a = day.optJSONArray("items");
        for (int i = 0; a != null && i < a.length(); i++) if ((turn < 0 || of(a.optJSONObject(i)) == turn) && !stays(a.optJSONObject(i))) s.add(a.optJSONObject(i).optString("url"));
        return s;
    }
    /** Thay các tin chưa đọc của một lượt bằng tin vừa chọn lại. @param turn -1 là cả ngày, gộp về một lượt */
    static JSONObject replace(JSONObject old, JSONObject fresh, int turn) throws JSONException {
        java.util.Set<String> gone = leaving(old, turn), ids = new java.util.HashSet<>();
        JSONArray items = new JSONArray(), a = old.getJSONArray("items"), b = fresh.getJSONArray("items"), turns = new JSONArray(), was = old.optJSONArray("turns");
        int to = Math.max(0, turn), kept = 0, added = 0;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.getJSONObject(i);
            boolean mine = turn < 0 || of(x) == turn;
            if (mine && !stays(x)) continue;
            if (mine) { kept++; x.put("turn", to); x.remove("fresh"); }
            ids.add(x.getString("id"));
            items.put(x);
        }
        for (int i = 0; i < b.length(); i++) {
            JSONObject x = b.getJSONObject(i);
            String topic = x.getString("topic");
            int n = to * 100 + 1;
            while (!ids.add(topic + n)) n++;
            boolean isNew = !gone.contains(x.optString("url")); // tin cũ được chọn lại thì không tính là mới
            if (isNew) added++; else kept++;
            items.put(x.put("id", topic + n).put("turn", to).put("fresh", isNew));
        }
        JSONObject now = about(fresh, to).put("redo", new JSONObject().put("at", fresh.optLong("made")).put("added", added).put("kept", kept));
        if (was == null) was = new JSONArray().put(about(old, 0));
        for (int i = 0; i < was.length(); i++) {
            JSONObject t = was.getJSONObject(i);
            if (t.optInt("turn") == to) now.put("made", t.optLong("made")); // giữ giờ gốc để các lượt sau biết đã lấy tin tới đâu
            if (turn >= 0 && t.optInt("turn") != to) turns.put(t);
        }
        return old.put("items", items).put("turns", turns.put(now)).put("rev", old.optInt("rev") + 1);
    }
    /** Ghép lượt vừa làm vào tờ đang có. @param old null nếu ngày này chưa có gì */
    static JSONObject merge(JSONObject old, JSONObject fresh, int turn) throws JSONException {
        JSONArray items = fresh.getJSONArray("items");
        for (int i = 0; i < items.length(); i++) {
            JSONObject x = items.getJSONObject(i);
            String id = x.getString("id");
            x.put("turn", turn).put("id", id.substring(0, 2) + (Integer.parseInt(id.substring(2)) + turn * 100)); // mã tin không trùng giữa các lượt
        }
        if (old == null) return fresh.put("turns", new JSONArray().put(about(fresh, turn)));
        if (old.optJSONArray("turns") == null) old.put("turns", new JSONArray().put(about(old, 0)));
        old.getJSONArray("turns").put(about(fresh, turn));
        for (int i = 0; i < items.length(); i++) old.getJSONArray("items").put(items.getJSONObject(i));
        return old;
    }
}
