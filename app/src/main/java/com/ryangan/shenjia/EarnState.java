package com.ryangan.shenjia;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;

/** 和网页里一样的算法：按排班、时薪、休息算出"现在"赚了多少。 */
public class EarnState {
    public static final int OFF = 0, BEFORE = 1, WORK = 2, REST = 3, AFTER = 4;

    public int mode = OFF;
    public double value;      // 显示的金额（还没上班时显示今天可以赚的）
    public double earned;     // 到现在为止已赚
    public double total;      // 今天全天目标
    public double perSec;
    public double progress;   // 0..1，时间进度
    public double paidSec;    // 已工作（计薪）秒数
    public double t, a, b;    // 现在 / 上班 / 下班（当天秒数）
    public double restLeft;   // 休息剩余秒数
    public String start = "", end = "";
    public String nextKey;    // 下一个有班的日期
    public String nextStart;
    public long nextDelayMs = 60_000;
    public boolean zh = true;   // 显示语言

    static final String PREFS = "shenjia";

    static double mins(String hm) {
        String[] p = hm.split(":");
        return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    public static EarnState compute(Context c) {
        EarnState st = new EarnState();
        JSONObject db;
        try {
            String raw = c.getSharedPreferences(PREFS, 0).getString("db", null);
            db = raw == null ? new JSONObject() : new JSONObject(raw);
        } catch (Exception e) { db = new JSONObject(); }
        JSONObject shifts = db.optJSONObject("shifts");
        if (shifts == null) shifts = new JSONObject();
        JSONObject settings = db.optJSONObject("settings");
        boolean breakPaid = settings != null && settings.optBoolean("breakPaid", false);
        String lang = settings != null ? settings.optString("lang", "") : "";
        st.zh = lang.isEmpty() ? java.util.Locale.getDefault().getLanguage().equals("zh") : lang.equals("zh");

        Calendar now = Calendar.getInstance();
        String key = String.format(Locale.US, "%04d-%02d-%02d",
                now.get(Calendar.YEAR), now.get(Calendar.MONTH) + 1, now.get(Calendar.DAY_OF_MONTH));
        double t = now.get(Calendar.HOUR_OF_DAY) * 3600 + now.get(Calendar.MINUTE) * 60
                + now.get(Calendar.SECOND) + now.get(Calendar.MILLISECOND) / 1000.0;
        st.t = t;
        long toMidnight = (long) ((86400 - t) * 1000) + 1000;

        JSONObject s = shifts.optJSONObject(key);
        if (s == null) {
            st.mode = OFF;
            List<String> keys = new ArrayList<>();
            for (Iterator<String> it = shifts.keys(); it.hasNext(); ) { String k = it.next(); if (k.compareTo(key) > 0) keys.add(k); }
            Collections.sort(keys);
            if (!keys.isEmpty()) {
                st.nextKey = keys.get(0);
                JSONObject ns = shifts.optJSONObject(st.nextKey);
                st.nextStart = ns == null ? "" : ns.optString("start", "");
            }
            st.nextDelayMs = toMidnight;
            return st;
        }
        try {
            st.start = s.optString("start"); st.end = s.optString("end");
            double a = mins(st.start) * 60, b = mins(st.end) * 60;
            double rate = s.optDouble("rate", 0);
            st.a = a; st.b = b; st.perSec = rate / 3600;

            // 合并休息时间（限制在班次内）
            List<double[]> br = new ArrayList<>();
            if (!breakPaid) {
                JSONArray arr = s.optJSONArray("breaks");
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    JSONObject x = arr.getJSONObject(i);
                    double p = Math.max(a, mins(x.getString("start")) * 60), q = Math.min(b, mins(x.getString("end")) * 60);
                    if (q > p) br.add(new double[]{p, q});
                }
                Collections.sort(br, (u, v) -> Double.compare(u[0], v[0]));
                List<double[]> m = new ArrayList<>();
                for (double[] g : br) {
                    if (!m.isEmpty() && g[0] <= m.get(m.size() - 1)[1]) m.get(m.size() - 1)[1] = Math.max(m.get(m.size() - 1)[1], g[1]);
                    else m.add(new double[]{g[0], g[1]});
                }
                br = m;
            }
            st.paidSec = paid(a, b, br, t);
            st.earned = st.paidSec / 3600 * rate;
            st.total = paid(a, b, br, 86400) / 3600 * rate;
            st.progress = b > a ? Math.min(1, Math.max(0, (t - a) / (b - a))) : 0;

            double[] inBreak = null;
            for (double[] g : br) if (t >= g[0] && t < g[1]) inBreak = g;

            if (t < a) {
                st.mode = BEFORE; st.value = st.total;
                st.nextDelayMs = (long) Math.min(30_000, (a - t) * 1000 + 50);
            } else if (t >= b) {
                st.mode = AFTER; st.value = st.earned;
                st.nextDelayMs = toMidnight;
            } else if (inBreak != null) {
                st.mode = REST; st.value = st.earned; st.restLeft = inBreak[1] - t;
                st.nextDelayMs = (long) Math.min(30_000, st.restLeft * 1000 + 50);
            } else {
                st.mode = WORK; st.value = st.earned;
                st.nextDelayMs = 2_000; // 上班时每 2 秒更新
            }
        } catch (Exception e) {
            st.mode = OFF; st.nextDelayMs = 60_000;
        }
        return st;
    }

    static double paid(double a, double b, List<double[]> br, double t) {
        if (!(b > a)) return 0;
        double tt = Math.min(Math.max(t, a), b), e = tt - a;
        for (double[] g : br) e -= Math.max(0, Math.min(g[1], tt) - g[0]);
        return Math.max(0, e);
    }

    /** 秒 → h:mm */
    public static String hm(double sec) {
        long s = Math.max(0, (long) Math.floor(sec));
        return (s / 3600) + ":" + String.format(Locale.US, "%02d", (s % 3600) / 60);
    }
}
