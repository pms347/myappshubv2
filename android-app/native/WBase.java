package com.pms.myappshub;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;
public abstract class WBase extends AppWidgetProvider {
  abstract String type();
  @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { for (int id : ids) Widgets.update(c, m, id, type()); }
  @Override public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle o) { Widgets.update(c, m, id, type()); }
}
