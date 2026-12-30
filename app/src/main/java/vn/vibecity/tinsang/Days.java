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

/** Mỗi ngày một file trong files/days. App không bao giờ tự xóa các file này. */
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
    static JSONObject load(Context c, String date) {
        if (!has(c, date)) return null;
        synchronized (LOCK) {
            try (InputStream in = new FileInputStream(new File(dir(c), date + ".json"))) {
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
            File d = dir(c), to = new File(d, day.optString("date") + ".json"), tmp = new File(d, to.getName() + ".tmp");
            if (!d.isDirectory() && !d.mkdirs()) throw new IOException("Không tạo được chỗ lưu tin");
            try (FileOutputStream o = new FileOutputStream(tmp)) { o.write(day.toString().getBytes(StandardCharsets.UTF_8)); o.getFD().sync(); }
            if (!tmp.renameTo(to)) throw new IOException("Không lưu được tin");
        }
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
