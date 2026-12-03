package com.ryangan.shenjia;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.util.Locale;

/** 画小部件 + 安排下一次更新。 */
public class WidgetUpdater {
    static final String ACTION_TICK = "com.ryangan.shenjia.TICK";
    static final int[] INT_IDS = {R.id.i0, R.id.i1, R.id.i2, R.id.i3};

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] small = m.getAppWidgetIds(new ComponentName(c, SmallWidget.class));
        int[] medium = m.getAppWidgetIds(new ComponentName(c, MediumWidget.class));
        if (small.length + medium.length == 0) { cancel(c); return; }
        EarnState s = EarnState.compute(c);
        if (small.length > 0) { RemoteViews v = build(c, s, false); for (int id : small) m.updateAppWidget(id, v); }
        if (medium.length > 0) { RemoteViews v = build(c, s, true); for (int id : medium) m.updateAppWidget(id, v); }
        schedule(c, s.nextDelayMs);
    }

    static String rm(double v) { return String.format(Locale.US, "RM %,.2f", v); }

    static RemoteViews build(Context c, EarnState s, boolean big) {
        RemoteViews v = new RemoteViews(c.getPackageName(), big ? R.layout.widget_medium : R.layout.widget_small);

        // 点一下打开 App
        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.root, PendingIntent.getActivity(c, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));

        // 状态
        final boolean zh = s.zh;
        String[] names = zh ? new String[]{"今天没班", "还没上班", "上班中", "休息中", "已下班"}
                            : new String[]{"No shift today", "Not started", "Working", "On break", "Off work"};
        int dot = s.mode == EarnState.WORK ? R.drawable.dot_green : s.mode == EarnState.REST ? R.drawable.dot_orange : R.drawable.dot_gray;
        v.setImageViewResource(R.id.dot, dot);
        String label = names[s.mode];
        if (big) {
            String k = zh ? (s.mode == EarnState.BEFORE ? "今天可以赚" : s.mode == EarnState.OFF ? "好好休息" : s.mode == EarnState.AFTER ? "今天赚了" : "今天已赚")
                          : (s.mode == EarnState.BEFORE ? "Can earn today" : s.mode == EarnState.OFF ? "Rest up" : "Earned today");
            label = label + " · " + k;
        }
        v.setTextViewText(R.id.status, label);

        // 金额：翻页卡数字
        long cents = (long) Math.floor(Math.max(0, s.value) * 100 + 1e-6);
        long ip = Math.min(9999, cents / 100);
        int fp = (int) (cents % 100);
        String is = String.valueOf(ip);
        int n = is.length();
        float size = big ? (n <= 2 ? 34 : n == 3 ? 30 : 26) : (n <= 2 ? 24 : n == 3 ? 20 : 17);
        for (int i = 0; i < 4; i++) {
            int pos = i - (4 - n); // 在 is 里的位置
            if (pos < 0) v.setViewVisibility(INT_IDS[i], View.GONE);
            else {
                v.setViewVisibility(INT_IDS[i], View.VISIBLE);
                v.setTextViewText(INT_IDS[i], String.valueOf(is.charAt(pos)));
                v.setTextViewTextSize(INT_IDS[i], TypedValue.COMPLEX_UNIT_SP, size);
            }
        }
        v.setTextViewText(R.id.f0, String.valueOf(fp / 10));
        v.setTextViewText(R.id.f1, String.valueOf(fp % 10));
        v.setTextViewTextSize(R.id.f0, TypedValue.COMPLEX_UNIT_SP, size);
        v.setTextViewTextSize(R.id.f1, TypedValue.COMPLEX_UNIT_SP, size);
        v.setTextViewTextSize(R.id.dot_sep, TypedValue.COMPLEX_UNIT_SP, size * .82f);

        v.setProgressBar(R.id.bar, 1000, (int) Math.round(s.progress * 1000), false);

        String sub;
        switch (s.mode) {
            case EarnState.WORK: sub = zh ? "还有 " + EarnState.hm(s.b - s.t) + " 下班" : EarnState.hm(s.b - s.t) + " until off"; break;
            case EarnState.REST: sub = zh ? "休息还剩 " + EarnState.hm(s.restLeft) : "Break: " + EarnState.hm(s.restLeft) + " left"; break;
            case EarnState.BEFORE: sub = zh ? s.start + " 开工 · 还有 " + EarnState.hm(s.a - s.t) : "Starts " + s.start + " · in " + EarnState.hm(s.a - s.t); break;
            case EarnState.AFTER: sub = zh ? "今天辛苦了" : "Great work today"; break;
            default:
                if (s.nextKey != null) {
                    int mo = Integer.parseInt(s.nextKey.substring(5, 7)), da = Integer.parseInt(s.nextKey.substring(8, 10));
                    String[] M = {"Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec"};
                    sub = zh ? "下一班 " + mo + "/" + da + " " + s.nextStart : "Next: " + M[mo - 1] + " " + da + ", " + s.nextStart;
                } else sub = zh ? "打开 App 排班" : "Open the app to add shifts";
        }

        if (!big) {
            v.setTextViewText(R.id.sub, sub);
        } else {
            boolean has = s.mode != EarnState.OFF;
            v.setTextViewText(R.id.pct, has && s.total > 0 ? String.format(Locale.US, "%.1f%%", s.earned / s.total * 100) : "");
            v.setTextViewText(R.id.target, has ? (zh ? "目标 " : "Target ") + rm(s.total) : "");
            v.setTextViewText(R.id.persec, has ? String.format(Locale.US, zh ? "每秒 RM %.4f" : "RM %.4f / sec", s.perSec) : "");
            v.setTextViewText(R.id.tstart, has ? s.start : "");
            v.setTextViewText(R.id.tend, has ? s.end : "");
            String row;
            if (s.mode == EarnState.WORK) row = zh ? "已工作 " + EarnState.hm(s.paidSec) + " · 离下班 " + EarnState.hm(s.b - s.t)
                                                   : "Worked " + EarnState.hm(s.paidSec) + " · " + EarnState.hm(s.b - s.t) + " to go";
            else if (s.mode == EarnState.REST) row = zh ? "已工作 " + EarnState.hm(s.paidSec) + " · 休息还剩 " + EarnState.hm(s.restLeft)
                                                   : "Worked " + EarnState.hm(s.paidSec) + " · break " + EarnState.hm(s.restLeft) + " left";
            else row = sub;
            v.setTextViewText(R.id.row, row);
        }
        return v;
    }

    static PendingIntent tickIntent(Context c) {
        Intent i = new Intent(c, TickReceiver.class).setAction(ACTION_TICK);
        return PendingIntent.getBroadcast(c, 1, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** RTC（不唤醒手机）：锁屏时不会耗电，一亮屏马上继续。 */
    static void schedule(Context c, long delayMs) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        long at = System.currentTimeMillis() + Math.max(1000, delayMs);
        PendingIntent pi = tickIntent(c);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) am.set(AlarmManager.RTC, at, pi);
            else am.setExact(AlarmManager.RTC, at, pi);
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC, at, pi);
        }
    }

    static void cancel(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am != null) am.cancel(tickIntent(c));
    }
}
