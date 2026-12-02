package com.ryangan.shenjia;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 闹钟到点 → 更新小部件，并安排下一次。 */
public class TickReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) { WidgetUpdater.updateAll(c); }
}
