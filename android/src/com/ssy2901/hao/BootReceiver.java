package com.ssy2901.hao;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机、应用更新后、以及备用闹钟响起时，恢复后台接收 */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        NotifyService.sync(context);
    }
}
