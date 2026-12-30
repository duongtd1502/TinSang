package vn.vibecity.tinsang;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Cài đặt. Khóa API được mã hóa bằng khóa nằm trong Android Keystore, không rời khỏi máy. */
final class Prefs {
    private static final String ALIAS = "tinsang-api";
    static SharedPreferences of(Context c) { return c.getSharedPreferences("app", Context.MODE_PRIVATE); }
    static int[] slots(Context c) {
        int[] m = new int[Slots.DEFAULT.length];
        for (int i = 0; i < m.length; i++) m[i] = of(c).getInt(i == 0 ? "minute" : "minute" + i, Slots.DEFAULT[i]);
        for (int i = 1; i < m.length; i++) if (m[i] <= m[i - 1]) return Slots.DEFAULT.clone();
        return m;
    }
    static String about(Context c) { return of(c).getString("about", ""); }
    static String main(Context c) { return of(c).getString("main", Ai.GEMINI); }

    /** Nhớ model nào đang bận để lần chạy sau không mất công chờ nó. */
    static void loadTired(Context c, Ai ai) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(of(c).getString("tired", "{}"));
            for (java.util.Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); ai.tired.put(k, o.optLong(k)); }
        } catch (org.json.JSONException e) { ai.tired.clear(); }
    }
    static void saveTired(Context c, Ai ai) { of(c).edit().putString("tired", new org.json.JSONObject(ai.tired).toString()).apply(); }
    private static final int BAD = 40;
    /** Các tin người đọc bấm "Không hợp", mới nhất ở cuối, giữ 40 tin gần nhất. */
    static synchronized org.json.JSONArray bad(Context c) { try { return new org.json.JSONArray(of(c).getString("bad", "[]")); } catch (org.json.JSONException e) { return new org.json.JSONArray(); } }
    static synchronized void setBad(Context c, org.json.JSONObject item, boolean on) throws org.json.JSONException {
        org.json.JSONArray a = bad(c), out = new org.json.JSONArray();
        for (int i = on ? Math.max(0, a.length() - BAD + 1) : 0; i < a.length(); i++) if (!a.getJSONObject(i).optString("url").equals(item.optString("url"))) out.put(a.get(i));
        if (on) out.put(new org.json.JSONObject().put("url", item.optString("url")).put("title", item.optString("title")).put("topic", item.optString("topic")));
        of(c).edit().putString("bad", out.toString()).apply();
    }
    static java.util.List<String> bad(Context c, String field) {
        java.util.List<String> l = new java.util.ArrayList<>();
        org.json.JSONArray a = bad(c);
        for (int i = 0; i < a.length(); i++) l.add(a.optJSONObject(i).optString(field));
        return l;
    }

    private static SecretKey key() throws GeneralSecurityException, java.io.IOException {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey k = (SecretKey) ks.getKey(ALIAS, null);
        if (k != null) return k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());
        return g.generateKey();
    }
    static void setApi(Context c, String provider, String value) throws GeneralSecurityException, java.io.IOException {
        if (value.isEmpty()) { of(c).edit().remove("api-" + provider).apply(); return; }
        Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
        x.init(Cipher.ENCRYPT_MODE, key());
        byte[] body = x.doFinal(value.getBytes(StandardCharsets.UTF_8));
        of(c).edit().putString("api-" + provider, Base64.encodeToString(x.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(body, Base64.NO_WRAP)).apply();
    }
    static String api(Context c, String provider) {
        String[] s = of(c).getString("api-" + provider, "").split(":");
        if (s.length != 2) return "";
        try {
            Cipher x = Cipher.getInstance("AES/GCM/NoPadding");
            x.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(s[0], Base64.NO_WRAP)));
            return new String(x.doFinal(Base64.decode(s[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | java.io.IOException | IllegalArgumentException e) { return ""; } // khóa hỏng thì coi như chưa nhập
    }
    /** AI chính đứng đầu, các AI khác có khóa làm dự phòng. */
    static Map<String, String> keys(Context c) {
        Map<String, String> m = new LinkedHashMap<>();
        m.put(main(c), api(c, main(c)));
        for (String p : Ai.ALL) if (!m.containsKey(p)) m.put(p, api(c, p));
        return m;
    }
    static boolean ready(Context c) { for (String k : keys(c).values()) if (!k.isEmpty()) return true; return false; }
}
