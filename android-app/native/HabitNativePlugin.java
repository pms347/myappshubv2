package com.pms.myappshub;
import android.Manifest;
import android.app.NotificationManager;
import android.content.*;
import android.net.Uri;
import android.app.PendingIntent;
import android.os.Build;
import android.app.KeyguardManager;
import androidx.activity.result.ActivityResult;
import com.getcapacitor.annotation.ActivityCallback;
import android.app.Notification;
import android.app.NotificationChannel;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.widget.Toast;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.print.PrintAttributes;
import android.print.PrintManager;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import android.provider.AlarmClock;
import java.util.ArrayList;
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
    Widgets.refreshAll(getContext()); c.resolve();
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
    JSObject o = new JSObject(); o.put("ver", 5); o.put("sg", SleepGuard.status(x)); o.put("log", Reminder.logText(x)); o.put("armed", armed); o.put("next", next); o.put("notif", nm.areNotificationsEnabled());
    o.put("fsi", Build.VERSION.SDK_INT < 34 || nm.canUseFullScreenIntent());
    o.put("batt", ((PowerManager) x.getSystemService(Context.POWER_SERVICE)).isIgnoringBatteryOptimizations(x.getPackageName()));
    c.resolve(o);
  }
  @PluginMethod public void testAlarm(PluginCall c) {
    int d = c.getInt("delay", 0); Reminder.log(getContext(), "test alarm requested (" + d + "s)");
    if (d <= 0) Reminder.startAlarm(getContext(), "Test alarm \u23F0", "If you can hear this, alarms work."); else Reminder.test(getContext(), d);
    c.resolve();
  }
  @PluginMethod public void addToClock(PluginCall c) {
    try {
      JSArray a = c.getArray("slots"); int n = 0;
      ArrayList<Integer> days = new ArrayList<>(); for (int d = 1; d <= 7; d++) days.add(d);
      for (int i = 0; i < a.length() && i < Reminder.DH.length; i++) {
        org.json.JSONObject o = a.getJSONObject(i); if (!o.getBoolean("on")) continue;
        Intent in = new Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, o.getInt("h")).putExtra(AlarmClock.EXTRA_MINUTES, o.getInt("m"))
          .putExtra(AlarmClock.EXTRA_MESSAGE, Reminder.T[i][0]).putExtra(AlarmClock.EXTRA_DAYS, days).putExtra(AlarmClock.EXTRA_SKIP_UI, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        getContext().startActivity(in); n++;
      }
      JSObject r = new JSObject(); r.put("added", n); c.resolve(r);
    } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); }
  }
  @PermissionCallback public void remDone(PluginCall c) { finishRem(c); }
  void finishRem(PluginCall c) {
    Reminder.armAll(getContext()); Reminder.log(getContext(), "alarms armed from the app");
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

  WebView printView;
  @PluginMethod public void mindStatus(PluginCall c) {
    try { c.resolve(new JSObject(MindStore.status(getContext()).toString())); } catch (Exception e) { c.reject(String.valueOf(e)); }
  }
  /** plain facts for the Mind check card */
  @PluginMethod public void mindDebug(PluginCall c) {
    Context x = getContext(); SharedPreferences p = MindStore.p(x); JSObject o = new JSObject();
    o.put("usage", MindStore.hasUsage(x)); o.put("overlay", MindStore.canOverlay(x)); o.put("service", StepService.running);
    o.put("pauseOn", p.getBoolean("pauseOn", false)); o.put("watch", MindStore.watch(x).size()); o.put("fg", PauseGuard.dbgFg);
    o.put("tick", PauseGuard.dbgTick == 0 ? -1 : (int) (System.currentTimeMillis() - PauseGuard.dbgTick)); o.put("shown", PauseGuard.dbgShown); o.put("log", Reminder.logText(x)); c.resolve(o);
  }
  /** show the pause screen right now so you can see it works */
  @PluginMethod public void testPause(PluginCall c) {
    final String pkg = c.getString("pkg", ""); final Context x = getContext();
    getActivity().runOnUiThread(() -> { try { new PauseGuard(x).show(pkg.isEmpty() ? x.getPackageName() : pkg); } catch (Exception e) { Reminder.log(x, "test pause failed: " + e); } });
    c.resolve();
  }
  @PluginMethod public void getUsage(PluginCall c) {
    try { c.resolve(new JSObject(MindStore.report(getContext()).toString())); } catch (Exception e) { c.reject(String.valueOf(e)); }
  }
  @PluginMethod public void setMindConfig(PluginCall c) {
    StringBuilder w = new StringBuilder();
    try { JSArray a = c.getArray("watch"); if (a != null) for (int i = 0; i < a.length(); i++) { if (i > 0) w.append(','); w.append(a.getString(i)); } } catch (Exception e) {}
    getContext().getSharedPreferences("mind", 0).edit().putString("watch", w.toString()).putBoolean("pauseOn", c.getBoolean("pauseOn", false)).putInt("pauseSec", c.getInt("pauseSec", 10))
      .putInt("allowMin", c.getInt("allowMin", 5)).putBoolean("strict", c.getBoolean("strict", true)).putInt("limitSocial", c.getInt("limitSocial", 45)).apply();
    c.resolve();
  }
  @PluginMethod public void openUsageSettings(PluginCall c) { getContext().startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); c.resolve(); }
  @PluginMethod public void openOverlaySettings(PluginCall c) { getContext().startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getContext().getPackageName())).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); c.resolve(); }
  /** asks for the phone's own PIN / pattern / fingerprint before showing private sections */
  @PluginMethod public void unlock(PluginCall c) {
    KeyguardManager km = (KeyguardManager) getContext().getSystemService(Context.KEYGUARD_SERVICE);
    Intent i = (km == null || !km.isDeviceSecure()) ? null : km.createConfirmDeviceCredentialIntent("Private section", "Confirm it's you");
    if (i == null) { JSObject o = new JSObject(); o.put("ok", true); c.resolve(o); return; }
    startActivityForResult(c, i, "unlockDone");
  }
  @ActivityCallback private void unlockDone(PluginCall c, ActivityResult r) { JSObject o = new JSObject(); o.put("ok", r != null && r.getResultCode() == android.app.Activity.RESULT_OK); c.resolve(o); }
  @PluginMethod public void setSleepGuard(PluginCall c) {
    SharedPreferences p = getContext().getSharedPreferences("sg", 0);
    boolean same = p.getBoolean("on", true) == c.getBoolean("on", true) && p.getInt("sh", 22) == c.getInt("sh", 22) && p.getInt("sm", 30) == c.getInt("sm", 30)
      && p.getInt("eh", 6) == c.getInt("eh", 6) && p.getInt("em", 30) == c.getInt("em", 30) && p.getInt("every", 15) == c.getInt("every", 15);
    p.edit().putBoolean("on", c.getBoolean("on", true)).putInt("sh", c.getInt("sh", 22)).putInt("sm", c.getInt("sm", 30)).putInt("eh", c.getInt("eh", 6)).putInt("em", c.getInt("em", 30)).putInt("every", c.getInt("every", 15)).apply();
    if (same) SleepGuard.ensure(getContext()); else SleepGuard.arm(getContext());
    c.resolve();
  }
  @PluginMethod public void testSleep(PluginCall c) { Reminder.log(getContext(), "test sleep alarm"); SleepGuard.ring(getContext()); c.resolve(); }
  @PluginMethod public void setWidgetData(PluginCall c) {
    getContext().getSharedPreferences("w", 0).edit().putString("wd", c.getString("json", "{}")).apply();
    Widgets.refreshAll(getContext()); c.resolve();
  }
  @PluginMethod public void requestNotifPerm(PluginCall c) {
    if (getPermissionState("notif") != PermissionState.GRANTED) { requestPermissionForAlias("notif", c, "notifPermDone"); return; }
    JSObject o = new JSObject(); o.put("granted", true); c.resolve(o);
  }
  @PermissionCallback public void notifPermDone(PluginCall c) {
    JSObject o = new JSObject(); o.put("granted", getPermissionState("notif") == PermissionState.GRANTED); c.resolve(o);
  }
  @PluginMethod public void syncEventAlarms(PluginCall c) {
    try { JSArray a = c.getArray("items"); Reminder.evSync(getContext(), a == null ? new org.json.JSONArray() : a); c.resolve(); }
    catch (Exception e) { c.reject(String.valueOf(e.getMessage())); }
  }
  @PluginMethod public void openUrl(PluginCall c) {
    try { getContext().startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(c.getString("url", ""))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); c.resolve(); }
    catch (Exception e) { c.reject(String.valueOf(e.getMessage())); }
  }
  @PluginMethod public void printHtml(PluginCall c) {
    final String html = c.getString("html", ""), title = c.getString("title", "Report");
    getActivity().runOnUiThread(() -> {
      printView = new WebView(getActivity());
      printView.setWebViewClient(new WebViewClient() {
        @Override public void onPageFinished(WebView v, String u) {
          PrintManager pm = (PrintManager) getActivity().getSystemService(Context.PRINT_SERVICE);
          pm.print(title, v.createPrintDocumentAdapter(title), new PrintAttributes.Builder().build());
        }
      });
      printView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null);
    });
    c.resolve();
  }
  @PluginMethod public void saveFile(PluginCall c) {
    try {
      final String name = c.getString("name", "download"), mime = c.getString("mime", "application/octet-stream");
      byte[] b = Base64.decode(c.getString("data", ""), Base64.DEFAULT);
      final Context x = getContext(); Uri uri;
      if (Build.VERSION.SDK_INT >= 29) {
        ContentValues v = new ContentValues();
        v.put(MediaStore.MediaColumns.DISPLAY_NAME, name); v.put(MediaStore.MediaColumns.MIME_TYPE, mime); v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
        uri = x.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
        OutputStream o = x.getContentResolver().openOutputStream(uri); o.write(b); o.close();
      } else {
        File d = x.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS); d.mkdirs(); File f = new File(d, name);
        FileOutputStream o = new FileOutputStream(f); o.write(b); o.close(); uri = Uri.fromFile(f);
      }
      getActivity().runOnUiThread(() -> Toast.makeText(x, "Saved to Downloads: " + name, Toast.LENGTH_LONG).show());
      if (Build.VERSION.SDK_INT >= 29) {
        Intent vi = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        NotificationManager nm = x.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("files", "Downloads", NotificationManager.IMPORTANCE_DEFAULT));
        nm.notify((int) (System.currentTimeMillis() & 0x7fffffff), new Notification.Builder(x, "files").setSmallIcon(android.R.drawable.stat_sys_download_done)
          .setContentTitle("Saved to Downloads").setContentText(name).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(x, 0, vi, PendingIntent.FLAG_IMMUTABLE)).build());
      }
      JSObject r = new JSObject(); r.put("uri", String.valueOf(uri)); c.resolve(r);
    } catch (Exception e) { c.reject(String.valueOf(e.getMessage())); }
  }
}
