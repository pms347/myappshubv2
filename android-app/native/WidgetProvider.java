package com.pms.myappshub;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public class WidgetProvider extends AppWidgetProvider {
  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) m.updateAppWidget(id, build(c)); }
  static RemoteViews build(Context c) {
    SharedPreferences sp = c.getSharedPreferences("w", 0);
    int web = StepStore.day().equals(sp.getString("wday", "")) ? sp.getInt("steps", 0) : 0;
    int v = Math.max(StepStore.today(c), web), g = Math.max(1, sp.getInt("goal", 10000));
    RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget);
    r.setTextViewText(R.id.w_steps, String.format("%,d", v));
    r.setTextViewText(R.id.w_goal, String.format("of %,d steps", g));
    r.setTextViewText(R.id.w_text, sp.getString("text", ""));
    r.setProgressBar(R.id.w_bar, 100, Math.min(100, (int) (v * 100L / g)), false);
    r.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 0, c.getPackageManager().getLaunchIntentForPackage(c.getPackageName()), PendingIntent.FLAG_IMMUTABLE));
    return r;
  }
  public static void refresh(Context c) {
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    for (int id : m.getAppWidgetIds(new ComponentName(c, WidgetProvider.class))) m.updateAppWidget(id, build(c));
  }
}
