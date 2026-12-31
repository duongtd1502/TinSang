package vn.vibecity.tinsang;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Báo khi có tin mới. Chỉ một thông báo, lượt sau thay lượt trước; app đang mở thì không báo. */
final class Notify {
    private static final String CHANNEL = "tin2"; // đổi mã vì Android không cho app tự nâng mức của kênh đã tạo
    private static final int ID = 1, FAIL = 2, LINES = 6;

    private static NotificationManager manager(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Tin mới", NotificationManager.IMPORTANCE_HIGH); // bật lên đầu màn hình
        ch.enableVibration(true);
        ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
        m.deleteNotificationChannel("tin");
        ch.setDescription("Báo khi app lấy xong tin");
        m.createNotificationChannel(ch); // gọi lại nhiều lần cũng không đổi lựa chọn của người dùng
        return m;
    }
    static boolean wanted(Context c) { return Prefs.of(c).getBoolean("notify", true); }
    static boolean granted(Context c) { return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED; }
    /** Android có cho hiện không: tính cả quyền, công tắc của app và của riêng kênh này. */
    static boolean allowed(Context c) {
        NotificationManager m = manager(c);
        return granted(c) && m.areNotificationsEnabled() && m.getNotificationChannel(CHANNEL).getImportance() != NotificationManager.IMPORTANCE_NONE;
    }
    static boolean on(Context c) { return wanted(c) && allowed(c); }
    /** Mở app thì gỡ thông báo. Ghi lại nó còn nằm đó không, để biết máy có tự dọn mất không. */
    static void clear(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        int n = m.getActiveNotifications().length;
        if (n > 0) Trace.add("Mở app, gỡ " + n + " thông báo còn trên thanh");
        m.cancel(ID); m.cancel(FAIL);
    }
    /** Tình trạng của máy lúc gửi: mức của kênh, chuông, không làm phiền. */
    private static String how(Context c) {
        NotificationManager m = c.getSystemService(NotificationManager.class);
        int ring = c.getSystemService(android.media.AudioManager.class).getRingerMode(), level = m.getNotificationChannel(CHANNEL).getImportance();
        return ", mức " + level + (level >= NotificationManager.IMPORTANCE_HIGH ? " (bật lên màn hình)" : " (chỉ nằm trên thanh)")
            + ", chuông " + (ring == android.media.AudioManager.RINGER_MODE_NORMAL ? "bật" : ring == android.media.AudioManager.RINGER_MODE_VIBRATE ? "rung" : "tắt")
            + ", không làm phiền " + (m.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL ? "tắt" : "đang bật");
    }
    private static boolean silent(Context c) {
        if (Fetch.listener != null) return true; // đang mở app thì kết quả hiện ngay trên màn hình rồi
        String why = !wanted(c) ? "bạn đã tắt trong Cài đặt" : !allowed(c) ? "Android chưa cho phép" : null;
        if (why != null) Trace.add("Không gửi thông báo: " + why);
        return why != null;
    }
    /** Báo lấy tin hỏng. Để riêng với thông báo tin mới, nên không che mất tin của lượt trước. */
    static void failed(Context c, String date, String title, String why, String then) {
        if (silent(c)) return;
        try {
            String text = why + "\n" + then;
            manager(c).notify(FAIL, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify).setColor(c.getColor(R.color.red))
                .setContentTitle(title).setContentText(why).setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(Widget.open(c, date)).setVisibility(Notification.VISIBILITY_PUBLIC).setAutoCancel(true).setShowWhen(true).build());
            Trace.add("Đã gửi thông báo lỗi" + how(c));
        } catch (RuntimeException e) { Trace.add("Không gửi được thông báo: " + Trace.why(e)); }
    }

    /** @param items các tin vừa lấy; tin đã đọc hoặc bị loại không tính */
    static void done(Context c, String date, JSONArray items, String what) {
        c.getSystemService(NotificationManager.class).cancel(FAIL); // lấy được rồi thì gỡ thông báo lỗi cũ
        if (silent(c)) return;
        // Tin đã lưu xong rồi, thông báo trục trặc thì chỉ ghi lại chứ không tính là lấy tin hỏng
        try { show(c, date, items, what); } catch (RuntimeException e) { Trace.add("Không gửi được thông báo: " + Trace.why(e)); }
    }
    /** @param date chuỗi rỗng là thông báo thử, khi đó what là cả tiêu đề */
    static boolean show(Context c, String date, JSONArray items, String what) {
        List<JSONObject> l = Widget.order(items);
        l.removeIf(x -> x.optBoolean("read") || x.optBoolean("bad"));
        if (l.isEmpty()) return false;
        Notification.InboxStyle s = new Notification.InboxStyle();
        for (int i = 0; i < l.size() && i < LINES; i++) s.addLine(l.get(i).optString("title"));
        if (l.size() > LINES) s.setSummaryText("và " + (l.size() - LINES) + " tin nữa");
        manager(c).notify(ID, new Notification.Builder(c, CHANNEL).setSmallIcon(R.drawable.ic_notify).setColor(c.getColor(R.color.red))
            .setContentTitle(date.isEmpty() ? what : l.size() + " " + what).setContentText(l.get(0).optString("title")).setStyle(s)
            .setContentIntent(Widget.open(c, date)).setVisibility(Notification.VISIBILITY_PUBLIC).setAutoCancel(true).setShowWhen(true).build());
        Trace.add("Đã gửi thông báo, " + l.size() + " tin" + how(c));
        return true;
    }
}
