package vn.vibecity.tinsang;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import java.time.LocalDate;
import org.json.JSONArray;
import org.json.JSONObject;

/** Widget lớn: mỗi mảng một dòng, hiện tin chưa đọc đầu tiên. */
public class Widget extends AppWidgetProvider {
    static final String[] WEEK = {"Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ nhật"};
    private static final int[] ROW = {R.id.row0, R.id.row1, R.id.row2, R.id.row3}, CAT = {R.id.cat0, R.id.cat1, R.id.cat2, R.id.cat3}, TITLE = {R.id.title0, R.id.title1, R.id.title2, R.id.title3};

    /** Widget nhỏ: chỉ tin tiếp theo. */
    public static class Next extends Widget { }

    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { if (Fetch.due(c) && Fetch.triesLeft(c)) Fetch.now(c); refresh(c); }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        ComponentName big = new ComponentName(c, Widget.class), small = new ComponentName(c, Next.class);
        if (m.getAppWidgetIds(big).length + m.getAppWidgetIds(small).length == 0) return;
        JSONObject day = Days.latest(c);
        m.updateAppWidget(big, big(c, day));
        m.updateAppWidget(small, small(c, day));
    }
    private static PendingIntent open(Context c, String path) {
        Intent i = new Intent(c, MainActivity.class).setAction(Intent.ACTION_VIEW).setData(Uri.parse("tinsang://mo/" + path)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
    private static String empty(Context c) { return Prefs.ready(c) ? "Chưa có tin. Chạm để mở app." : "Chạm để nhập khóa API."; }

    private static RemoteViews big(Context c, JSONObject day) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_big);
        v.setViewVisibility(R.id.empty, day == null ? View.VISIBLE : View.GONE);
        v.setViewVisibility(R.id.rows, day == null ? View.GONE : View.VISIBLE);
        LocalDate d = day == null ? LocalDate.now() : LocalDate.parse(day.optString("date"));
        v.setTextViewText(R.id.day, String.valueOf(d.getDayOfMonth()));
        v.setTextViewText(R.id.week, WEEK[d.getDayOfWeek().getValue() - 1] + ", tháng " + d.getMonthValue());
        if (day == null) {
            v.setTextViewText(R.id.count, "");
            v.setTextViewText(R.id.empty, empty(c));
            v.setOnClickPendingIntent(R.id.root, open(c, ""));
            return v;
        }
        JSONArray a = day.optJSONArray("items");
        String date = d.toString();
        v.setTextViewText(R.id.count, "Đã đọc " + Days.read(day) + "/" + a.length());
        v.setOnClickPendingIntent(R.id.root, open(c, date));
        for (int t = 0; t < ROW.length; t++) {
            JSONObject show = null;
            int left = 0, all = 0;
            for (int i = 0; i < a.length(); i++) {
                JSONObject x = a.optJSONObject(i);
                if (!x.optString("topic").equals(News.TOPICS[t].id)) continue;
                all++;
                if (show == null) show = x;
                if (!x.optBoolean("read") && left++ == 0) show = x;
            }
            v.setViewVisibility(ROW[t], show == null ? View.GONE : View.VISIBLE);
            if (show == null) continue;
            v.setTextViewText(CAT[t], News.TOPICS[t].name + (left == 0 ? ", đọc đủ " + all + " tin" : ", còn " + left + " tin"));
            v.setTextViewText(TITLE[t], show.optString("title"));
            v.setTextColor(TITLE[t], c.getColor(left == 0 ? R.color.soft : R.color.ink));
            v.setOnClickPendingIntent(ROW[t], open(c, date + "/" + show.optString("id")));
        }
        return v;
    }
    private static RemoteViews small(Context c, JSONObject day) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_next);
        JSONArray a = day == null ? null : day.optJSONArray("items");
        String head = "Tin Sáng", title = empty(c), path = "";
        if (a != null) {
            head = "Đã đọc đủ " + a.length() + " tin"; title = "Xong rồi, đi làm thôi!"; path = day.optString("date");
            for (int i = 0; i < a.length(); i++) if (!a.optJSONObject(i).optBoolean("read")) {
                head = "Tin tiếp theo, đã đọc " + Days.read(day) + "/" + a.length(); title = a.optJSONObject(i).optString("title"); path += "/" + a.optJSONObject(i).optString("id");
                break;
            }
        }
        v.setTextViewText(R.id.count, head);
        v.setTextViewText(R.id.title0, title);
        v.setOnClickPendingIntent(R.id.root, open(c, path));
        return v;
    }
}
