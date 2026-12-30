package vn.vibecity.tinsang;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import org.json.JSONException;

/** Làm tờ tin trong nền. Đặt lịch bằng AlarmManager, chạy bằng JobScheduler khi có mạng. */
public class Fetch extends JobService {
    static final String FIRE = "vn.vibecity.tinsang.FETCH";
    private static final int JOB = 1, TRIES = 6;
    private static final long RETRY = 30 * 60000L;
    /** Bước đang làm; chuỗi rỗng nghĩa là không chạy. */
    static volatile String step = "";
    static volatile Runnable listener;
    private volatile Thread worker;

    /** Lúc bắt đầu, để giao diện đếm giây. */
    static volatile long began;
    /** Ngày cũ đang tải; chuỗi rỗng nghĩa là đang làm tờ hôm nay. */
    static volatile String doing = "";
    private static void tell(String s) { step = s; if (!s.isEmpty()) Trace.add("Bước: " + s); Runnable l = listener; if (l != null) l.run(); }
    /** Lượt đang tới giờ, -1 nếu còn sớm. Máy tắt qua mấy lượt thì chỉ làm lượt gần nhất. */
    static int slot(Context c) { return Slots.current(Prefs.slots(c), LocalTime.now().toSecondOfDay() / 60); }
    static boolean due(Context c) { int n = slot(c); return n >= 0 && Prefs.ready(c) && !Days.hasTurn(c, Days.today(), n); }
    private static String tryKey(int turn) { return Days.today() + "#" + turn; }

    static boolean triesLeft(Context c) { return !tryKey(Math.max(0, slot(c))).equals(Prefs.of(c).getString("tryDay", "")) || Prefs.of(c).getInt("tries", 0) < TRIES; }

    static void now(Context c) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        if (!step.isEmpty() || js.getPendingJob(JOB) != null) return;
        Logs.start(c);
        Prefs.of(c).edit().putLong("asked", System.currentTimeMillis()).apply();
        ComponentName me = new ComponentName(c, Fetch.class);
        if (Build.VERSION.SDK_INT >= 31 && js.schedule(new JobInfo.Builder(JOB, me).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setExpedited(true).build()) == JobScheduler.RESULT_SUCCESS) return;
        js.schedule(new JobInfo.Builder(JOB, me).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).build());
    }
    private static void alarm(Context c, long at) {
        PendingIntent pi = PendingIntent.getBroadcast(c, 1, new Intent(c, Wake.class).setAction(FIRE), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        c.getSystemService(AlarmManager.class).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }
    private static long nextAt(Context c) { return Slots.next(Prefs.slots(c), java.time.LocalDateTime.now()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    /** Đặt lịch cho lượt kế tiếp; lượt hiện tại còn thiếu thì lấy luôn. */
    static void plan(Context c) {
        boolean late = due(c);
        if (late && !step.isEmpty()) { alarm(c, System.currentTimeMillis() + 60000); return; } // đang bận, một phút sau xem lại
        alarm(c, nextAt(c));
        if (late) now(c);
    }

    @Override public boolean onStartJob(JobParameters p) {
        Logs.start(this);
        Thread t = new Thread(() -> { work(); jobFinished(p, false); }, "tin-sang");
        worker = t;
        t.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) {
        Trace.add("ANDROID DỪNG VIỆC LẤY TIN" + (Build.VERSION.SDK_INT >= 31 ? ", mã lý do " + p.getStopReason() : ""));
        Thread t = worker;
        if (t != null) t.interrupt();
        return due(this);
    }
    private String network() {
        android.net.ConnectivityManager m = getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities n = m.getNetworkCapabilities(m.getActiveNetwork());
        return n == null ? "không có" : (n.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ? "Wi-Fi" : n.hasTransport(android.net.NetworkCapabilities.TRANSPORT_CELLULAR) ? "di động" : "khác")
            + (n.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) ? " qua VPN" : "");
    }
    /** Xin tải lại tờ của một ngày đã qua. */
    static void past(Context c, String date) {
        if (!step.isEmpty() || Days.has(c, date) || date.compareTo(Days.today()) >= 0) return;
        Prefs.of(c).edit().putString("want", date).remove("pastError").apply();
        now(c);
    }
    private void head(String what) {
        began = System.currentTimeMillis();
        Trace.add("=== " + what + ", app " + BuildConfig.VERSION_NAME + ", " + Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE + ", mạng " + network() + ", pin " + (getSystemService(android.os.PowerManager.class).isIgnoringBatteryOptimizations(getPackageName()) ? "không hạn chế" : "có tối ưu"));
        Trace.add("Android cho chạy sau " + (began - Prefs.of(this).getLong("asked", began)) / 1000 + "s kể từ lúc yêu cầu");
    }
    private static String say(Exception e) {
        return Thread.currentThread().isInterrupted() ? "Máy đã tạm dừng việc lấy tin. App sẽ thử lại." : e instanceof IOException && e.getMessage() != null ? e.getMessage() : "Có lỗi khi làm tờ tin (" + e.getClass().getSimpleName() + ").";
    }
    private void workPast(String date) {
        long from = System.nanoTime();
        String error = "";
        Ai ai = new Ai(new Http(), Prefs.keys(this));
        doing = date;
        try {
            head("TẢI NGÀY CŨ " + date);
            tell("Đang chuẩn bị");
            LocalDate d = LocalDate.parse(date);
            Days.save(this, new Maker(new Http(), ai, Fetch::tell).past(d, Prefs.about(this), Days.urlsNear(this, d), System.currentTimeMillis()));
        } catch (IOException | JSONException | RuntimeException e) {
            error = say(e).replace(" App sẽ thử lại.", " Hãy bấm tải lại.");
            Trace.add("KHÔNG THÀNH: " + error + " [" + Trace.why(e) + "]");
        }
        Trace.add("=== HẾT, tổng " + Trace.sec(from) + ", " + ai.tokens() + " token");
        Prefs.of(this).edit().putString("pastError", error).putString("pastDate", date).apply();
        Widget.refresh(this);
        tell("");
        doing = "";
    }
    private void work() {
        String want = Prefs.of(this).getString("want", "");
        if (!want.isEmpty()) {
            Prefs.of(this).edit().remove("want").apply();
            if (!Days.has(this, want)) workPast(want);
            if (Thread.currentThread().isInterrupted() || !due(this)) return;
        }
        String today = Days.today(), error = "";
        int turn = Math.max(0, slot(this));
        boolean have = Days.hasTurn(this, today, turn);
        // Chạy thử: đi đủ các bước để đo giờ nhưng không lưu tin
        boolean trial = have && Prefs.of(this).getBoolean("trial", false);
        Prefs.of(this).edit().remove("trial").apply();
        if (have && !trial) return;
        doing = trial ? "trial" : "";
        long from = System.nanoTime();
        Ai ai = null;
        try {
            head("LẤY TIN " + Slots.NAME[turn].toUpperCase(java.util.Locale.ROOT));
            tell("Đang chuẩn bị");
            Net net = new Http();
            ai = new Ai(net, Prefs.keys(this));
            if (trial) Trace.add("Đây là lần chạy thử, không lưu tin");
            org.json.JSONObject fresh = new Maker(net, ai, Fetch::tell).make(today, Prefs.about(this), Days.recentUrls(this), System.currentTimeMillis(), Days.load(this, today));
            if (!trial) Days.append(this, fresh, turn);
        } catch (IOException | JSONException | RuntimeException e) {
            error = say(e);
            Trace.add("KHÔNG THÀNH: " + error + " [" + Trace.why(e) + "]");
        }
        Trace.add("=== HẾT, tổng " + Trace.sec(from) + ", " + (ai == null ? 0 : ai.tokens()) + " token");
        if (trial) { tell(""); doing = ""; return; }
        android.content.SharedPreferences s = Prefs.of(this);
        int tries = tryKey(turn).equals(s.getString("tryDay", "")) ? s.getInt("tries", 0) + 1 : 1;
        s.edit().putString("error", error).putString("tryDay", tryKey(turn)).putInt("tries", tries).apply();
        if (error.isEmpty()) plan(this);
        // Khi báo thức này kêu, Wake đặt lại lịch bình thường
        else alarm(this, tries < TRIES && Prefs.ready(this) ? Math.min(System.currentTimeMillis() + RETRY, nextAt(this)) : nextAt(this));
        Widget.refresh(this);
        tell("");
    }
}
