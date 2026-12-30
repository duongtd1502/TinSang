package vn.vibecity.tinsang;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Mỗi ngày một file trong files/days. App không bao giờ tự xóa các file này. files/prev giữ bản trước khi lấy lại tin, chỉ trong 7 ngày. */
final class Days {
    private static final Object LOCK = new Object();
    private static final String NAME = "\\d{4}-\\d{2}-\\d{2}";
    static String today() { return LocalDate.now().toString(); }
    private static File dir(Context c) { return new File(c.getFilesDir(), "days"); }
    /** Tên các ngày đã có, cũ trước mới sau. */
    static String[] list(Context c) {
        String[] f = dir(c).list((d, n) -> n.matches(NAME + "\\.json"));
        if (f == null) return new String[0];
        for (int i = 0; i < f.length; i++) f[i] = f[i].substring(0, 10);
        Arrays.sort(f);
        return f;
    }
    static boolean has(Context c, String date) { return date.matches(NAME) && new File(dir(c), date + ".json").isFile(); }
    static JSONObject load(Context c, String date) { return has(c, date) ? read(new File(dir(c), date + ".json")) : null; }
    private static JSONObject read(File f) {
        synchronized (LOCK) {
            try (InputStream in = new FileInputStream(f)) {
                ByteArrayOutputStream o = new ByteArrayOutputStream();
                byte[] b = new byte[16384];
                for (int n; (n = in.read(b)) != -1; ) o.write(b, 0, n);
                return new JSONObject(new String(o.toByteArray(), StandardCharsets.UTF_8));
            } catch (IOException | JSONException e) { return null; }
        }
    }
    static JSONObject latest(Context c) { String[] l = list(c); return l.length == 0 ? null : load(c, l[l.length - 1]); }
    static void save(Context c, JSONObject day) throws IOException {
        synchronized (LOCK) {
            write(dir(c), day.optString("date"), day);
        }
    }
    private static void write(File d, String name, JSONObject o) throws IOException {
        File to = new File(d, name + ".json"), tmp = new File(d, name + ".tmp");
        if (!d.isDirectory() && !d.mkdirs()) throw new IOException("Không tạo được chỗ lưu tin");
        try (FileOutputStream s = new FileOutputStream(tmp)) { s.write(o.toString().getBytes(StandardCharsets.UTF_8)); s.getFD().sync(); }
        if (!tmp.renameTo(to)) throw new IOException("Không lưu được tin");
    }

    private static File prevDir(Context c) { return new File(c.getFilesDir(), "prev"); }
    /** Bản trước khi lấy lại tin; null nếu không có. */
    static JSONObject prev(Context c, String date) { File f = new File(prevDir(c), date + ".json"); return date.matches(NAME) && f.isFile() ? read(f) : null; }
    /** Thay tin của một lượt. @param before bản cần cất để xem lại, null nếu đã cất rồi */
    static void replace(Context c, String date, JSONObject fresh, int turn, JSONObject before) throws IOException, JSONException {
        synchronized (LOCK) {
            JSONObject now = load(c, date); // đọc lại vì có thể vừa đọc thêm tin trong lúc chờ
            if (now == null) throw new IOException("Không đọc được tờ tin đang có");
            if (before != null) { prune(c); write(prevDir(c), date, before); }
            save(c, Slots.replace(now, fresh, turn));
        }
    }
    /** Đổi chỗ bản đang dùng và bản trước. */
    static void restore(Context c, String date) throws IOException, JSONException {
        synchronized (LOCK) {
            JSONObject old = prev(c, date), now = load(c, date);
            if (old == null || now == null) throw new IOException("Không còn bản trước");
            write(prevDir(c), date, now);
            save(c, old.put("rev", now.optInt("rev") + 1));
        }
    }
    static void prune(Context c) {
        File[] f = prevDir(c).listFiles();
        if (f != null) for (File x : f) if (System.currentTimeMillis() - x.lastModified() > 7 * 86400000L) x.delete();
    }

    /** Mục lục cho lịch: ngày → số tin, đã đọc, lần sửa. Nhờ nó app không phải mở lại mọi tờ cũ mỗi lần chạy. */
    private static JSONObject index;
    static JSONArray index(Context c) {
        synchronized (LOCK) {
            File at = new File(c.getFilesDir(), "index.json");
            if (index == null) index = at.isFile() ? read(at) : null;
            if (index == null) index = new JSONObject();
            JSONArray out = new JSONArray();
            JSONObject fresh = new JSONObject();
            boolean changed = false;
            try {
                for (String d : list(c)) {
                    File f = new File(dir(c), d + ".json");
                    String mark = f.length() + "-" + f.lastModified();
                    JSONObject x = index.optJSONObject(d);
                    if (x == null || !mark.equals(x.optString("mark"))) {
                        JSONObject day = load(c, d);
                        if (day == null || day.optJSONArray("items") == null) continue;
                        x = new JSONObject().put("date", d).put("all", day.optJSONArray("items").length()).put("read", read(day)).put("rev", day.optInt("rev")).put("mark", mark);
                        changed = true;
                    }
                    fresh.put(d, x);
                    out.put(x);
                }
                index = fresh;
                if (changed) write(c.getFilesDir(), "index", fresh);
            } catch (IOException | JSONException e) { Trace.add("Không ghi được mục lục: " + Trace.why(e)); }
            return out;
        }
    }
    /** Tổng dung lượng app đang dùng để lưu tin, nhật ký và file tạm, tính bằng byte. */
    static long size(Context c) { return size(c.getFilesDir()) + size(c.getCacheDir()); }
    private static long size(File f) {
        File[] l = f.listFiles();
        if (l == null) return f.length();
        long n = 0;
        for (File x : l) n += size(x);
        return n;
    }
    static boolean hasTurn(Context c, String date, int turn) { return has(c, date) && Slots.has(load(c, date), turn); }
    /** Thêm một lượt tin vào tờ của ngày, giữ nguyên tin và dấu đã đọc của lượt trước. */
    static void append(Context c, JSONObject fresh, int turn) throws IOException, JSONException {
        synchronized (LOCK) {
            String date = fresh.getString("date");
            JSONObject old = load(c, date);
            if (old == null && has(c, date)) throw new IOException("Không đọc được tờ tin đang có");
            if (!Slots.has(old, turn)) save(c, Slots.merge(old, fresh, turn));
        }
    }
    static void markRead(Context c, String date, String id) throws IOException, JSONException {
        synchronized (LOCK) {
            JSONObject d = load(c, date);
            if (d == null) return;
            JSONArray a = d.getJSONArray("items");
            for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).optString("id").equals(id) && !a.getJSONObject(i).optBoolean("read")) { a.getJSONObject(i).put("read", true); save(c, d); return; }
        }
    }
    /** Đánh dấu hoặc bỏ dấu "Không hợp". Trả về tin đó, null nếu không thấy. */
    static JSONObject markBad(Context c, String date, String id, boolean on) throws IOException, JSONException {
        synchronized (LOCK) {
            JSONObject d = load(c, date);
            JSONArray a = d == null ? new JSONArray() : d.getJSONArray("items");
            for (int i = 0; i < a.length(); i++) if (a.getJSONObject(i).optString("id").equals(id)) { a.getJSONObject(i).put("bad", on).put("read", true); save(c, d); return a.getJSONObject(i); }
            return null;
        }
    }
    /** Đường dẫn các tin của 7 tờ gần nhất, để hôm sau không lặp lại. */
    static Set<String> recentUrls(Context c) {
        Set<String> s = new HashSet<>();
        String[] l = list(c);
        for (int i = Math.max(0, l.length - 7); i < l.length; i++) {
            JSONObject d = load(c, l[i]);
            JSONArray a = d == null ? null : d.optJSONArray("items");
            for (int k = 0; a != null && k < a.length(); k++) s.add(a.optJSONObject(k).optString("url"));
        }
        return s;
    }
    /** Đường dẫn các tin của tờ trong vòng 3 ngày quanh ngày này, để không lặp tin. */
    static Set<String> urlsNear(Context c, LocalDate day) {
        Set<String> s = new HashSet<>();
        for (int k = -3; k <= 3; k++) {
            JSONObject d = load(c, day.plusDays(k).toString());
            JSONArray a = d == null ? null : d.optJSONArray("items");
            for (int i = 0; a != null && i < a.length(); i++) s.add(a.optJSONObject(i).optString("url"));
        }
        return s;
    }
    static int read(JSONObject day) { return read(day.optJSONArray("items")); }
    static int read(JSONArray a) {
        int n = 0;
        for (int i = 0; a != null && i < a.length(); i++) if (a.optJSONObject(i).optBoolean("read")) n++;
        return n;
    }
}
