package com.hmlife.app;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Home-screen widgets. The web app hands over a small JSON snapshot; nothing here uses the network. */
public class Widgets extends AppWidgetProvider {
    public static class Prayer extends Widgets { }
    public static class Read extends Widgets { }
    public static class Today extends Widgets { }

    private static final String[] NAMES = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};

    static void save(Context c, String json) {
        c.getSharedPreferences("widgets", 0).edit().putString("data", json).apply();
        refresh(c);
    }

    static void refresh(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        for (Class<?> k : new Class<?>[]{Prayer.class, Read.class, Today.class}) {
            for (int id : m.getAppWidgetIds(new ComponentName(c, k))) draw(c, m, id, k);
        }
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        for (int id : ids) draw(c, m, id, getClass());
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if ("com.hmlife.app.TICK".equals(i.getAction())) refresh(c); else super.onReceive(c, i);
    }

    private static PendingIntent open(Context c, String go, int code) {
        Intent i = new Intent(c, MainActivity.class).putExtra("go", go).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static void draw(Context c, AppWidgetManager m, int id, Class<?> kind) {
        JSONObject d;
        try { d = new JSONObject(c.getSharedPreferences("widgets", 0).getString("data", "{}")); }
        catch (Exception e) { d = new JSONObject(); }
        boolean today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date()).equals(d.optString("day"));
        JSONArray prayed = today ? d.optJSONArray("prayed") : null;
        int done = 0;
        for (int i = 0; i < 5; i++) if (prayed != null && prayed.optBoolean(i)) done++;
        RemoteViews v;
        if (kind == Prayer.class) {
            v = new RemoteViews(c.getPackageName(), R.layout.w_prayer);
            JSONArray times = d.optJSONArray("times");
            v.setTextViewText(R.id.title, "الصلاة القادمة");
            if (times == null) {
                v.setTextViewText(R.id.main, "افتح التطبيق مرة");
            } else {
                Calendar now = Calendar.getInstance();
                int mins = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE), next = -1;
                for (int i = 0; i < 5; i++) if (next < 0 && minutes(times.optString(i)) > mins) next = i;
                int show = next < 0 ? 0 : next;
                v.setTextViewText(R.id.main, NAMES[show] + "  " + times.optString(show));
                int[] ids = {R.id.p0, R.id.p1, R.id.p2, R.id.p3, R.id.p4};
                for (int i = 0; i < 5; i++) {
                    v.setTextViewText(ids[i], (prayed != null && prayed.optBoolean(i) ? "✓ " : "") + NAMES[i] + "\n" + times.optString(i));
                    v.setTextColor(ids[i], i == show ? 0xFF6F4A33 : 0xFF7B634F);
                }
                schedule(c, minutes(times.optString(show)), next < 0);
            }
            v.setOnClickPendingIntent(R.id.root, open(c, "muslim", 1));
        } else if (kind == Read.class) {
            v = new RemoteViews(c.getPackageName(), R.layout.w_read);
            String book = d.optString("book");
            v.setTextViewText(R.id.title, "🔥 مداومة القراءة: " + d.optInt("streak"));
            v.setTextViewText(R.id.main, book.isEmpty() ? "أضف كتابك" : book);
            v.setTextViewText(R.id.sub, (book.isEmpty() ? "" : "صفحة " + d.optInt("page") + "/" + d.optInt("pages") + " · ")
                    + "اليوم " + (today ? d.optInt("read") : 0) + "/" + d.optInt("goal", 15) + " د");
            v.setOnClickPendingIntent(R.id.root, open(c, "reader", 2));
            v.setOnClickPendingIntent(R.id.go, open(c, "session", 3));
        } else {
            v = new RemoteViews(c.getPackageName(), R.layout.w_today);
            v.setTextViewText(R.id.title, "يومي في HM LIFE");
            v.setTextViewText(R.id.main, "الصلوات " + done + "/5  ·  الورد " + (today ? d.optInt("wird") : 0) + " صفحة");
            v.setTextViewText(R.id.sub, "المذاكرة " + (today ? d.optInt("study") : 0) + " د  ·  القراءة " + (today ? d.optInt("read") : 0) + " د");
            v.setTextViewText(R.id.extra, "واجبات متبقية: " + d.optInt("tasks"));
            v.setOnClickPendingIntent(R.id.root, open(c, "study", 4));
        }
        m.updateAppWidget(id, v);
    }

    private static int minutes(String hhmm) {
        try { String[] p = hhmm.split(":"); return Integer.parseInt(p[0].trim()) * 60 + Integer.parseInt(p[1].trim()); }
        catch (Exception e) { return -1; }
    }

    /** Redraw just after the next prayer time (inexact alarm, needs no permission). */
    private static void schedule(Context c, int at, boolean tomorrow) {
        if (at < 0) return;
        Calendar t = Calendar.getInstance();
        if (tomorrow) t.add(Calendar.DATE, 1);
        t.set(Calendar.HOUR_OF_DAY, at / 60);
        t.set(Calendar.MINUTE, at % 60 + 1);
        t.set(Calendar.SECOND, 0);
        PendingIntent p = PendingIntent.getBroadcast(c, 9, new Intent(c, Prayer.class).setAction("com.hmlife.app.TICK"),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).set(AlarmManager.RTC, t.getTimeInMillis(), p);
    }
}
