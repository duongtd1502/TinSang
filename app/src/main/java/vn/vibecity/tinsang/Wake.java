package vn.vibecity.tinsang;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Đến giờ, máy vừa khởi động, app vừa cập nhật hoặc đổi giờ: đặt lại lịch và lấy tin nếu còn thiếu. */
public class Wake extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) { Fetch.plan(c); Widget.refresh(c); }
}
