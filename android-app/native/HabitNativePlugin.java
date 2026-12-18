package com.pms.myappshub;
import android.Manifest;
import android.app.NotificationManager;
import android.content.*;
import android.net.Uri;
import android.os.Build;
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
