package vn.vibecity.tinsang;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public class MainActivity extends Activity {
    static final String REPO = "duongtd1502/TinSang";
    private final ExecutorService work = Executors.newSingleThreadExecutor(), online = Executors.newSingleThreadExecutor();
    private WebView web;
    private View top, bottom;
    private volatile Ota.Info update;
    private volatile String target = "";
    private boolean ready;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Logs.start(this);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.paper));
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setBlockNetworkLoads(true); // giao diện không có đường ra mạng; chỉ phần Java lấy tin, gọi AI và cập nhật
        s.setAllowContentAccess(false);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
        });
        web.addJavascriptInterface(new Bridge(), "Native");
        top = new View(this); bottom = new View(this);
        top.setBackgroundColor(getColor(R.color.red));
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.paper));
        root.addView(top, new LinearLayout.LayoutParams(-1, 0));
        root.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));
        root.addView(bottom, new LinearLayout.LayoutParams(-1, 0));
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int l, t, r, bt;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                l = i.left; t = i.top; r = i.right; bt = i.bottom;
            } else { l = in.getSystemWindowInsetLeft(); t = in.getSystemWindowInsetTop(); r = in.getSystemWindowInsetRight(); bt = in.getSystemWindowInsetBottom(); }
            v.setPadding(l, 0, r, 0);
            size(top, t); size(bottom, bt);
            return in;
        });
        setContentView(root);
        if (b == null) take(getIntent());
        web.loadUrl("file:///android_asset/index.html");
    }
    /** Biểu tượng tối trên nền sáng, để giờ và pin luôn đọc được. */
    @SuppressWarnings("deprecation") private void darkIcons(boolean status, boolean nav, int up, int down) {
        if (Build.VERSION.SDK_INT >= 30) {
            android.view.WindowInsetsController w = getWindow().getInsetsController();
            if (w == null) return;
            int s = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS, n = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            w.setSystemBarsAppearance((status ? s : 0) | (nav ? n : 0), s | n);
        } else {
            getWindow().getDecorView().setSystemUiVisibility((status ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : 0) | (nav ? View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0));
        }
        if (Build.VERSION.SDK_INT < 35) {
            getWindow().setStatusBarColor(up);
            getWindow().setNavigationBarColor(down);
        }
    }
    private static void size(View v, int h) { if (v.getLayoutParams().height != h) { v.getLayoutParams().height = h; v.requestLayout(); } }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); take(i); if (ready) sendTarget(); }
    @Override protected void onStart() {
        super.onStart();
        Fetch.listener = this::state;
        Fetch.plan(this);
        Notify.clear(this);
        if (ready) { state(); send("notify", obj()); } // có thể vừa đổi quyền trong cài đặt Android
    }
    @Override protected void onStop() { super.onStop(); Fetch.listener = null; }
    @Override protected void onDestroy() {
        work.shutdown();
        online.shutdown();
        web.removeJavascriptInterface("Native");
        ((LinearLayout) web.getParent()).removeAllViews();
        web.destroy();
        super.onDestroy();
    }
    @Override @SuppressWarnings("deprecation") public void onBackPressed() { web.evaluateJavascript("window.onBack&&onBack()", r -> { if (!"true".equals(r)) moveTaskToBack(true); }); }

    private void askNotify() {
        SharedPreferences s = Prefs.of(this);
        boolean before = s.getBoolean("askedNotify", false);
        s.edit().putBoolean("askedNotify", true).apply();
        // Đã từ chối hẳn thì Android không hỏi nữa, phải bật trong cài đặt của máy
        if (Build.VERSION.SDK_INT >= 33 && !Notify.granted(this) && (!before || shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)))
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        else go(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }
    @Override public void onRequestPermissionsResult(int code, String[] names, int[] results) { super.onRequestPermissionsResult(code, names, results); send("notify", obj()); }

    private void take(Intent i) {
        Uri u = i == null ? null : i.getData();
        if (u != null && "tinsang".equals(u.getScheme()) && u.getPath() != null && u.getPath().matches("/(\\d{4}-\\d{2}-\\d{2}(/[a-z]{2}\\d{1,3})?)?")) target = u.getPath().substring(1);
    }
    private void sendTarget() { String t = target; target = ""; if (!t.isEmpty()) send("target", obj("path", t)); }
    private void send(String event, JSONObject data) {
        String js = "nat(" + JSONObject.quote(event) + "," + data.toString().replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") + ")";
        runOnUiThread(() -> { if (!isDestroyed()) web.evaluateJavascript(js, null); });
    }
    private static JSONObject obj(Object... kv) {
        JSONObject o = new JSONObject();
        try { for (int i = 0; i < kv.length; i += 2) o.put((String) kv[i], kv[i + 1]); } catch (JSONException e) { throw new IllegalStateException(e); }
        return o;
    }
    private static Integer[] box(int[] a) { Integer[] b = new Integer[a.length]; for (int i = 0; i < a.length; i++) b[i] = a[i]; return b; }
    private void state() { send("state", obj("step", Fetch.step, "began", Fetch.began, "due", Fetch.due(this), "slot", Fetch.slot(this), "slots", new JSONArray(java.util.Arrays.asList(box(Prefs.slots(this)))), "doing", Fetch.doing, "pastDate", Prefs.of(this).getString("pastDate", ""), "pastError", Prefs.of(this).getString("pastError", ""), "redoTurn", Fetch.redoTurn, "redoDate", Fetch.doing.equals("redo") ? Fetch.redoDate : Prefs.of(this).getString("redoDate", ""), "redoError", Prefs.of(this).getString("redoError", ""), "error", Prefs.of(this).getString("error", ""), "ready", Prefs.ready(this))); }
    private void go(Intent i) { runOnUiThread(() -> { try { startActivity(i); } catch (ActivityNotFoundException e) { send("message", obj("message", "Máy không có ứng dụng để mở mục này")); } }); }

    final class Bridge {
        @JavascriptInterface public String info() { return obj("version", BuildConfig.VERSION_NAME, "trial", BuildConfig.DEBUG).toString(); }
        @JavascriptInterface public void ready() {
            runOnUiThread(() -> {
                ready = true; state(); sendTarget();
                // Hỏi quyền một lần, khi app đã dùng được
                if (Prefs.ready(MainActivity.this) && Notify.wanted(MainActivity.this) && !Notify.granted(MainActivity.this) && !Prefs.of(MainActivity.this).getBoolean("askedNotify", false)) askNotify();
            });
            online.execute(() -> { Days.prune(MainActivity.this); Ota.clean(MainActivity.this); });
            if (!BuildConfig.DEBUG && System.currentTimeMillis() - Prefs.of(MainActivity.this).getLong("checked", 0) > 86400000L) checkUpdate(false);
        }
        /** Ngày nào có tin, đã đọc bao nhiêu. */
        @JavascriptInterface public String days() {
            return Days.index(MainActivity.this).toString();
        }
        @JavascriptInterface public String day(String date) { JSONObject d = Days.load(MainActivity.this, date); return d == null ? "" : d.toString(); }
        /** Bản trước khi lấy lại tin; chuỗi rỗng nếu không có. */
        @JavascriptInterface public String prev(String date) { JSONObject d = Days.prev(MainActivity.this, date); return d == null ? "" : d.toString(); }
        @JavascriptInterface public String restore(String date) {
            try { Days.restore(MainActivity.this, date); Widget.refresh(MainActivity.this); return "ok"; } catch (java.io.IOException | JSONException e) { return "error"; }
        }
        @JavascriptInterface public String redo(String date, String turns) { return date.matches("\\d{4}-\\d{2}-\\d{2}") && turns.matches("[0-2](,[0-2]){0,2}") && Fetch.redo(MainActivity.this, date, turns) ? "ok" : "error"; }
        @JavascriptInterface public void markBad(String date, String id, boolean on) {
            work.execute(() -> {
                try { JSONObject i = Days.markBad(MainActivity.this, date, id, on); if (i != null) Prefs.setBad(MainActivity.this, i, on); Widget.refresh(MainActivity.this); }
                catch (java.io.IOException | JSONException e) { send("message", obj("message", "Chưa lưu được lựa chọn này")); }
            });
        }
        @JavascriptInterface public void forgetBad() { Prefs.of(MainActivity.this).edit().remove("bad").apply(); }
        @JavascriptInterface public String topics() {
            JSONArray a = new JSONArray();
            for (News.Topic t : News.ALL) {
                JSONArray f = new JSONArray();
                java.util.LinkedHashSet<String> once = new java.util.LinkedHashSet<>();
                for (News.Feed x : t.feeds) once.add(x.source);
                for (String x : once) f.put(x);
                a.put(obj("id", t.id, "name", t.name, "tone", t.tone(), "old", t.feeds.length == 0, "feeds", f));
            }
            return a.toString();
        }
        @JavascriptInterface public void markRead(String date, String id) {
            work.execute(() -> { try { Days.markRead(MainActivity.this, date, id); Widget.refresh(MainActivity.this); } catch (java.io.IOException | JSONException e) { send("message", obj("message", "Chưa lưu được tin đã đọc")); } });
        }
        @JavascriptInterface public void open(String url) { if (url.startsWith("https://")) go(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE)); }
        /** Màu hai dải trên dưới: red cho danh sách, mã mảng khi đọc một tin, green khi đọc xong, light cho Cài đặt. */
        @JavascriptInterface public void bar(String kind) {
            boolean light = kind.equals("light"), green = kind.equals("green");
            int up = light ? R.color.group : green ? R.color.green : R.color.red, down = light ? R.color.group : green ? R.color.green : R.color.paper;
            for (News.Topic t : News.ALL) if (t.id.equals(kind)) { up = Widget.COLOR[t.color]; down = Widget.TINT[t.color]; }
            int a = getColor(up), b = getColor(down);
            runOnUiThread(() -> { top.setBackgroundColor(a); bottom.setBackgroundColor(b); darkIcons(light, !green, a, b); });
        }
        @JavascriptInterface public void fetch() {
            Prefs.of(MainActivity.this).edit().putString("error", "").putInt("tries", 0).apply();
            Fetch.now(MainActivity.this);
        }

        @JavascriptInterface public void notifyMe(boolean on) {
            Prefs.of(MainActivity.this).edit().putBoolean("notify", on).apply();
            if (on && !Notify.allowed(MainActivity.this)) runOnUiThread(MainActivity.this::askNotify);
        }
        @JavascriptInterface public void notifySettings() { go(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())); }
        /** Gửi thử bằng tin đang có, để biết máy có chặn không. */
        @JavascriptInterface public String tryNotify() {
            JSONArray a = new JSONArray();
            for (String t : new String[]{"Khi có tin mới, các tựa tin sẽ hiện ở đây", "Chạm vào thông báo để mở app"}) a.put(obj("title", t, "topic", "tc"));
            if (!Notify.on(MainActivity.this)) return "error";
            android.content.Context c = getApplicationContext();
            new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> Notify.show(c, "", a, "Thông báo thử của Tin Sáng"), 10000); // đủ thời gian khóa màn hình
            return "ok";
        }
        /** Tải lại tờ của một ngày đã qua. */
        @JavascriptInterface public void past(String date) { if (date.matches("\\d{4}-\\d{2}-\\d{2}")) Fetch.past(MainActivity.this, date); }

        @JavascriptInterface public String settings() {
            JSONArray a = new JSONArray();
            for (String p : Ai.ALL) { String k = Prefs.api(MainActivity.this, p); a.put(obj("id", p, "name", Ai.name(p), "tail", k.length() < 8 ? "" : k.substring(k.length() - 4), "on", !k.isEmpty())); }
            return obj("main", Prefs.main(MainActivity.this), "slots", new JSONArray(java.util.Arrays.asList(box(Prefs.slots(MainActivity.this)))), "about", Prefs.about(MainActivity.this), "bad", Prefs.bad(MainActivity.this).length(), "size", Days.size(MainActivity.this), "notify", Notify.on(MainActivity.this), "ai", a).toString();
        }
        @JavascriptInterface public String setKey(String provider, String key) {
            if (!java.util.Arrays.asList(Ai.ALL).contains(provider)) return "error";
            try { Prefs.setApi(MainActivity.this, provider, key.replaceAll("\\s+", "")); } catch (java.security.GeneralSecurityException | java.io.IOException e) { return "error"; }
            Widget.refresh(MainActivity.this);
            return "ok";
        }
        @JavascriptInterface public void set(String name, String value) {
            SharedPreferences.Editor e = Prefs.of(MainActivity.this).edit();
            if (name.equals("main") && java.util.Arrays.asList(Ai.ALL).contains(value)) e.putString("main", value).apply();
            else if (name.equals("about")) e.putString("about", Text.clip(value.trim(), 300)).apply();
            else if (name.matches("minute[12]?") && value.matches("\\d{1,4}") && Integer.parseInt(value) < 1440) { e.putInt(name, Integer.parseInt(value)).commit(); Fetch.plan(MainActivity.this); state(); }
        }
        /** Gọi thử một câu ngắn để biết khóa có dùng được không. */
        @JavascriptInterface public void test(String provider) {
            online.execute(() -> {
                Map<String, String> k = new LinkedHashMap<>();
                k.put(provider, Prefs.api(MainActivity.this, provider));
                String m = Ai.name(provider) + " chạy tốt.";
                boolean ok = true;
                Trace.add("Thử khóa " + Ai.name(provider));
                try { new Ai(new Http() { @Override public void pause(long ms) { } }, k).ask("Trả về đúng JSON này: {\"ok\":true}"); }
                catch (java.io.IOException e) { ok = false; m = e.getMessage() == null ? "Lỗi mạng" : e.getMessage(); }
                send("tested", obj("id", provider, "ok", ok, "message", m));
            });
        }
        @JavascriptInterface public String logs() { return Logs.read(MainActivity.this); }
        @JavascriptInterface public void trial() { Prefs.of(MainActivity.this).edit().putBoolean("trial", true).apply(); Fetch.now(MainActivity.this); }
        @JavascriptInterface public void clearLogs() { Logs.clear(MainActivity.this); }
        @JavascriptInterface public void log(String s) { Trace.add("Giao diện: " + Text.clip(s, 400)); }
        private String report(String note) { return "Góp ý cho app Tin Sáng " + BuildConfig.VERSION_NAME + ":\n" + (note.trim().isEmpty() ? "(không ghi)" : note.trim()) + "\n\nNhật ký:\n" + Logs.read(MainActivity.this); }
        @JavascriptInterface public void shareLogs(String note) { go(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Nhật ký Tin Sáng").putExtra(Intent.EXTRA_TEXT, report(note)), "Gửi nhật ký")); }
        @JavascriptInterface public void copyLogs(String note) {
            runOnUiThread(() -> { getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Nhật ký Tin Sáng", report(note))); send("message", obj("message", "Đã chép. Dán vào khung chat để gửi.")); });
        }
        @JavascriptInterface public void pinWidget() {
            runOnUiThread(() -> {
                AppWidgetManager m = getSystemService(AppWidgetManager.class);
                if (!m.isRequestPinAppWidgetSupported() || !m.requestPinAppWidget(new ComponentName(MainActivity.this, Widget.class), null, null))
                    send("message", obj("message", "Giữ tay trên màn hình chính, chọn Widget rồi tìm Tin Sáng"));
            });
        }

        @JavascriptInterface public void checkUpdate(boolean manual) {
            online.execute(() -> {
                try {
                    Ota.Info i = Ota.check(MainActivity.this, REPO);
                    Prefs.of(MainActivity.this).edit().putLong("checked", System.currentTimeMillis()).apply();
                    update = i;
                    if (i != null) send("update", obj("name", i.name, "notes", i.notes));
                    else if (manual) send("update", obj("message", "Bạn đang dùng bản mới nhất."));
                } catch (Exception e) {
                    if (manual) send("update", obj("message", String.valueOf(e.getMessage()).contains("404") ? "Chưa có bản phát hành nào trên GitHub." : "Chưa kiểm tra được. Hãy xem lại kết nối mạng."));
                }
            });
        }
        @JavascriptInterface public void downloadUpdate() {
            online.execute(() -> {
                Ota.Info i = update;
                if (i == null) { send("update", obj("message", "Hãy kiểm tra cập nhật lại.")); return; }
                try {
                    if (!getPackageManager().canRequestPackageInstalls()) {
                        send("update", obj("name", i.name, "notes", i.notes, "message", "Hãy cho phép Tin Sáng cài ứng dụng, rồi quay lại bấm Tải và cài đặt."));
                        go(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName())));
                        return;
                    }
                    Ota.download(MainActivity.this, REPO, i);
                    send("update", obj("name", i.name, "notes", i.notes));
                    go(Ota.installIntent(MainActivity.this));
                } catch (Exception e) { send("update", obj("name", i.name, "notes", i.notes, "message", "Chưa tải được bản mới: " + (e.getMessage() == null ? "lỗi mạng" : e.getMessage()))); }
            });
        }
    }
}
