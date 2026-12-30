package vn.vibecity.tinsang;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Widget chính, danh sách cuộn được. Ô cao: quyển lịch ở trên, tin gom theo mảng. Ô thấp: quyển lịch bên trái, tin xen kẽ các mảng. */
public class Widget extends AppWidgetProvider {
    static final String[] WEEK = {"Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ nhật"};
    static final int[] COLOR = {R.color.t_vn, R.color.t_tg, R.color.t_cn, R.color.t_bd};
    static final int[] TINT = {R.color.s_vn, R.color.s_tg, R.color.s_cn, R.color.s_bd};
    private static final int[] TOP = {R.drawable.top_vn, R.drawable.top_tg, R.drawable.top_cn, R.drawable.top_bd}, END = {R.drawable.end_vn, R.drawable.end_tg, R.drawable.end_cn, R.drawable.end_bd};
    private static final int[] PILL = {R.drawable.pill_vn, R.drawable.pill_tg, R.drawable.pill_cn, R.drawable.pill_bd};
    /** Từ chiều cao này (khoảng 4 ô) thì đủ chỗ để gom theo mảng. */
    private static final int TALL = 350;

    /** Widget nhỏ: chỉ tin tiếp theo. */
    public static class Next extends Widget { }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { if (Fetch.due(c) && Fetch.triesLeft(c)) Fetch.now(c); refresh(c); }
    @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { refresh(c); }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] big = m.getAppWidgetIds(new ComponentName(c, Widget.class)), small = m.getAppWidgetIds(new ComponentName(c, Next.class));
        if (big.length + small.length == 0) return;
        JSONObject day = Days.latest(c);
        for (int id : big) {
            // Khi cầm dọc, chiều cao thật là MAX_HEIGHT; launcher không báo thì coi như thấp
            boolean tall = m.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) >= TALL;
            m.updateAppWidget(id, big(c, day, id, tall));
            if (Build.VERSION.SDK_INT < 31) m.notifyAppWidgetViewDataChanged(id, R.id.list);
        }
        if (small.length > 0) m.updateAppWidget(small, small(c, day));
    }
    private static Intent target(Context c) { return new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP); }
    private static Uri uri(String path) { return Uri.parse("tinsang://mo/" + path); }
    private static PendingIntent open(Context c, String path) {
        return PendingIntent.getActivity(c, 0, target(c).setData(uri(path)), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static String empty(Context c) { return Prefs.ready(c) ? "Chưa có tin. Chạm để mở app." : "Chạm để nhập khóa API."; }

    /** Lần lượt mỗi mảng một tin để ô nhỏ vẫn thấy đủ mảng; tin đã đọc xuống cuối. */
    static List<JSONObject> order(JSONArray a) {
        List<JSONObject> out = new ArrayList<>();
        for (int read = 0; read < 2; read++) for (int turn = 0, added = 1; added > 0; turn++) {
            added = 0;
            for (News.Topic t : News.ALL) {
                int n = 0;
                for (int i = 0; i < a.length(); i++) {
                    JSONObject x = a.optJSONObject(i);
                    if (!x.optString("topic").equals(t.id) || x.optBoolean("read") != (read == 1) || n++ != turn) continue;
                    out.add(x);
                    added++;
                    break;
                }
            }
        }
        return out;
    }
    private static RemoteViews row(Context c, JSONObject day, JSONObject x, int topic, boolean tall) {
        boolean read = x.optBoolean("read");
        String shorter = x.optString("short");
        RemoteViews v = new RemoteViews(c.getPackageName(), tall ? R.layout.widget_row : R.layout.widget_row_side);
        if (tall) v.setInt(R.id.row, "setBackgroundResource", TINT[News.ALL.get(topic).color]);
        else {
            v.setInt(R.id.dot, "setColorFilter", c.getColor(COLOR[News.ALL.get(topic).color]));
            v.setViewVisibility(R.id.dot, read ? View.INVISIBLE : View.VISIBLE);
        }
        v.setTextViewText(R.id.title, shorter.isEmpty() ? x.optString("title") : shorter);
        v.setTextColor(R.id.title, read ? c.getColor(R.color.gray) : 0xFF000000);
        v.setContentDescription(R.id.title, News.ALL.get(topic).name + (read ? ", đã đọc: " : ": ") + x.optString("title"));
        v.setOnClickFillInIntent(R.id.row, new Intent().setData(uri(day.optString("date") + "/" + x.optString("id"))));
        return v;
    }
    private static List<RemoteViews> rows(Context c, JSONObject day, boolean tall) {
        List<RemoteViews> l = new ArrayList<>();
        if (day == null || day.optJSONArray("items") == null) return l;
        List<JSONObject> all = order(Slots.items(day, Slots.last(day)));
        all.removeIf(x -> x.optBoolean("bad")); // tin đã bấm Không hợp thì thôi hiện
        if (!tall) {
            for (JSONObject x : all) for (int t = 0; t < News.ALL.size(); t++) if (News.ALL.get(t).id.equals(x.optString("topic"))) l.add(row(c, day, x, t, false));
            return l;
        }
        for (int t = 0; t < News.ALL.size(); t++) {
            boolean first = true;
            for (JSONObject x : all) {
                if (!News.ALL.get(t).id.equals(x.optString("topic"))) continue;
                if (first) {
                    RemoteViews n = new RemoteViews(c.getPackageName(), R.layout.widget_name);
                    n.setTextViewText(R.id.name, News.ALL.get(t).name);
                    n.setInt(R.id.name, "setBackgroundResource", PILL[News.ALL.get(t).color]);
                    n.setInt(R.id.box, "setBackgroundResource", TOP[News.ALL.get(t).color]);
                    l.add(n);
                    first = false;
                }
                l.add(row(c, day, x, t, true));
            }
            if (first) continue;
            // Dòng cuối của mảng bo góc dưới, để cả mảng thành một khối
            float dp = c.getResources().getDisplayMetrics().density;
            RemoteViews last = l.get(l.size() - 1);
            last.setInt(R.id.row, "setBackgroundResource", END[News.ALL.get(t).color]);
            last.setViewPadding(R.id.row, Math.round(12 * dp), Math.round(4 * dp), Math.round(12 * dp), Math.round(10 * dp));
        }
        return l;
    }
    /** Android 11 trở xuống lấy từng dòng qua dịch vụ này; bản mới hơn nhận thẳng danh sách. */
    public static class Rows extends RemoteViewsService {
        @Override public RemoteViewsFactory onGetViewFactory(Intent i) {
            Context c = getApplicationContext();
            boolean tall = i.getBooleanExtra("tall", false);
            return new RemoteViewsFactory() {
                private List<RemoteViews> l = new ArrayList<>();
                @Override public void onCreate() { }
                @Override public void onDataSetChanged() { l = rows(c, Days.latest(c), tall); }
                @Override public void onDestroy() { }
                @Override public int getCount() { return l.size(); }
                @Override public RemoteViews getViewAt(int n) { return n < l.size() ? l.get(n) : null; }
                @Override public RemoteViews getLoadingView() { return null; }
                @Override public int getViewTypeCount() { return 2; }
                @Override public long getItemId(int n) { return n; }
                @Override public boolean hasStableIds() { return false; }
            };
        }
    }

    @SuppressWarnings("deprecation") private static RemoteViews big(Context c, JSONObject day, int id, boolean tall) {
        RemoteViews v = new RemoteViews(c.getPackageName(), tall ? R.layout.widget_big : R.layout.widget_side);
        LocalDate d = day == null ? LocalDate.now() : LocalDate.parse(day.optString("date"));
        JSONArray now = day == null ? new JSONArray() : Slots.items(day, Slots.last(day));
        int all = now.length(), read = Days.read(now);
        String part = day == null ? "" : Slots.NAME[Slots.last(day)];
        v.setTextViewText(R.id.day, String.valueOf(d.getDayOfMonth()));
        v.setTextViewText(R.id.week, WEEK[d.getDayOfWeek().getValue() - 1]);
        v.setTextViewText(R.id.count, day == null ? (tall ? "Tin Sáng" : "") : tall ? part + (read == all ? ": đọc xong" : ": còn " + (all - read) + " tin") : part + (read == all ? ", xong" : ", còn " + (all - read)));
        if (tall) {
            v.setTextViewText(R.id.done, day == null ? "" : "Đã đọc " + read + "/" + all);
            v.setProgressBar(R.id.bar, Math.max(1, all), read, false);
        }
        v.setTextViewText(R.id.empty, empty(c));
        v.setViewVisibility(R.id.empty, day == null ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.list, day == null ? View.GONE : View.VISIBLE);
        PendingIntent whole = open(c, day == null ? "" : d.toString());
        v.setOnClickPendingIntent(R.id.head, whole);
        v.setOnClickPendingIntent(R.id.empty, whole);
        if (Build.VERSION.SDK_INT >= 31) {
            RemoteViews.RemoteCollectionItems.Builder b = new RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(2);
            List<RemoteViews> l = rows(c, day, tall);
            for (int i = 0; i < l.size(); i++) b.addItem(i, l.get(i));
            v.setRemoteAdapter(R.id.list, b.build());
        } else v.setRemoteAdapter(R.id.list, new Intent(c, Rows.class).putExtra("tall", tall).setData(Uri.parse("tinsang://dong/" + id + "/" + tall)));
        // Mẫu này phải sửa được để từng dòng điền đường dẫn của mình; đích đã cố định là app này
        v.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(c, 2, target(c), PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
        return v;
    }
    private static RemoteViews small(Context c, JSONObject day) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_next);
        JSONArray a = day == null ? null : Slots.items(day, Slots.last(day));
        String head = "Tin Sáng", title = empty(c), path = "";
        if (a != null) {
            head = "Đã đọc đủ " + a.length() + " tin"; title = "Xong rồi, đi làm thôi!"; path = day.optString("date");
            JSONObject next = a.length() == 0 ? null : order(a).get(0);
            if (next != null && !next.optBoolean("read")) { head = "Tin tiếp theo, đã đọc " + Days.read(a) + "/" + a.length(); title = next.optString("title"); path += "/" + next.optString("id"); }
        }
        v.setTextViewText(R.id.count, head);
        v.setTextViewText(R.id.title, title);
        v.setOnClickPendingIntent(R.id.root, open(c, path));
        return v;
    }
}
