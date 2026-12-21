package com.pms.myappshub;
import android.Manifest;
import android.app.NotificationManager;
import android.content.*;
import android.net.Uri;
import android.app.PendingIntent;
import android.os.Build;
import android.os.PowerManager;
import android.provider.Settings;
import com.getcapacitor.*;
import com.getcapacitor.annotation.*;
@CapacitorPlugin(name = "HabitNative", permissions = {
  @Permission(strings = {Manifest.permission.ACTIVITY_RECOGNITION}, alias = "act"),
  @Permission(strings = {Manifest.permission.POST_NOTIFICATIONS}, alias = "notif")})
public class HabitNativePlugin extends Plugin {
  @PluginMethod public void start(PluginCall c) {
    if (getPermissionState("act") != PermissionState.GRANTED) { requestPermissionForAlias("act", c, "permDone"); return; }
    StepService.begin(getContext()); c.resolve();
  }
  @PermissionCallback public void permDone(PluginCall c) {
    if (getPermissionState("act") == PermissionState.GRANTED) { StepService.begin(getContext()); c.resolve(); } else c.reject("Permission denied");
  }
  @PluginMethod public void getSteps(PluginCall c) { JSObject o = new JSObject(); o.put("steps", StepStore.today(getContext())); c.resolve(o); }
  @PluginMethod public void updateWidget(PluginCall c) {
    getContext().getSharedPreferences("w", 0).edit().putInt("steps", c.getInt("steps", 0)).putInt("goal", c.getInt("goal", 10000))
      .putString("text", c.getString("text", "")).putString("wday", StepStore.day()).apply();
    WidgetProvider.refresh(getContext()); c.resolve();
  }
  @PluginMethod public void markActivity(PluginCall c) {
    getContext().getSharedPreferences("rem", 0).edit().putString("actday", StepStore.day()).apply(); c.resolve();
  }
  @PluginMethod public void setReminders(PluginCall c) {
    try {
      JSArray a = c.getArray("slots"); SharedPreferences.Editor e = getContext().getSharedPreferences("rem", 0).edit();
      for (int i = 0; i < a.length() && i < Reminder.DH.length; i++) { org.json.JSONObject o = a.getJSONObject(i); e.putInt("h" + i, o.getInt("h")).putInt("m" + i, o.getInt("m")).putBoolean("on" + i, o.getBoolean("on")); }
      e.apply();
    } catch (Exception ex) {}
    if (getPermissionState("notif") != PermissionState.GRANTED) { requestPermissionForAlias("notif", c, "remDone"); return; }
    finishRem(c);
  }
  @PluginMethod public void alarmStatus(PluginCall c) {
    Context x = getContext(); SharedPreferences p = x.getSharedPreferences("rem", 0); int armed = 0; long next = 0;
    for (int i = 0; i < Reminder.DH.length; i++) {
      PendingIntent pi = PendingIntent.getBroadcast(x, 500 + i, new Intent(x, Reminder.class).setAction(Reminder.ACT).putExtra("i", i), PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
      if (pi != null) { armed++; long t = p.getLong("t" + i, 0); if (t > 0 && (next == 0 || t < next)) next = t; }
    }
    NotificationManager nm = x.getSystemService(NotificationManager.class);
    JSObject o = new JSObject(); o.put("armed", armed); o.put("next", next); o.put("notif", nm.areNotificationsEnabled());
    o.put("fsi", Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent());
    o.put("batt", ((PowerManager) x.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(x.getPackageName()));
    c.resolve(o);
  }
  @PluginMethod public void testAlarm(PluginCall c) {
    int d = c.getInt("delay", 0);
    if (d <= 0) Reminder.startAlarm(getContext(), "Test alarm \u23F0", "If you can hear this, alarms work."); else Reminder.test(getContext(), d);
    c.resolve();
  }
  @PermissionCallback public void remDone(PluginCall c) { finishRem(c); }
  void finishRem(PluginCall c) {
    Reminder.armAll(getContext());
    try { // Android 14+: full-screen alarm screen needs this one-time allowance
      if (Build.VERSION.SDK_INT >= 34) {
        NotificationManager nm = getContext().getSystemService(NotificationManager.class);
        SharedPreferences p = getContext().getSharedPreferences("rem", 0);
        if (!nm.canUseFullScreenIntent() && !p.getBoolean("fsAsked", false)) {
          p.edit().putBoolean("fsAsked", true).apply();
          getContext().startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getContext().getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        }
      }
    } catch (Exception ex) {}
    c.resolve();
  }
}
