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
        return new JSONObject().put("turn", turn).put("made", day.optLong("made")).put("ai", day.optString("ai")).put("broken", broken == null ? new JSONArray() : broken);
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
