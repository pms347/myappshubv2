package com.pms.myappshub;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import java.util.Calendar;
@SuppressLint("NewApi")
public class Reminder extends BroadcastReceiver {
  static final String ACT = "com.pms.myappshub.REMIND", SNZ = "com.pms.myappshub.SNOOZE_FIRE", EVT = "com.pms.myappshub.EVT", SG = "com.pms.myappshub.SLEEPCHK";
  static final int[] TYPE = {0, 2, 1, 3, 2, 2, 1, 1, 2, 3}; // 0 greeting, 1 activity nudge, 2 meal, 3 stay on track
  static final int[] DH = {6, 8, 10, 11, 13, 16, 17, 19, 20, 22}, DM = {30, 0, 0, 0, 0, 30, 30, 30, 0, 0};
  static final String[] NAMES = {"Good morning", "Breakfast", "Start activity", "Stay on track", "Lunch", "Evening snack", "Start activity", "Last call", "Dinner", "Wind down"};
  static final String[][] T = {
    {"Good morning \u2600\uFE0F","A fresh day! Start your activity and win the morning.","Rise and shine! Even a 10-minute walk counts.","Today is a new chance. Lace up and start your activity."},
    {"Breakfast time \uD83C\uDF73","Eat healthy: fruits, eggs, idli or oats. Skip sugary and fried food.","Fuel your day well with protein and fibre, not junk.","Drink water first, then have a healthy breakfast."},
    {"Start your activity \uD83D\uDC5F","You haven't started yet today. A short walk is enough to begin!","Your habits are waiting. Tap to start an activity.","10 minutes now beats zero. Start walking!"},
    {"Stay on track \uD83D\uDCAA","Every urge passes in minutes. Drink water, stretch or step outside.","Protect your focus and your goals. You are stronger than the urge.","Keep your mind clean and busy. Start a habit or take a walk."},
    {"Lunch time \uD83E\uDD57","Choose home-cooked, balanced food. Avoid oily and fast food.","Fill half your plate with vegetables.","Eat slowly and stop when you are 80% full."},
    {"Evening snack \uD83C\uDF4E","Pick fruit, nuts or sundal instead of chips and sweets.","Choose a healthy snack and drink water.","Skip the junk. Your future self will thank you."},
    {"Start your activity \uD83D\uDC5F","Still time today! Even a 15-minute walk counts.","Your body will thank you. Tap to start an activity.","Don't skip today. Start now and keep your streak."},
    {"Last call for today \uD83C\uDF19","One short walk before the day ends. You can do it!","Close the day strong. Start an activity now.","Don't let today pass without moving. Start now."},
    {"Dinner time \uD83C\uDF72","Keep dinner light and early. Avoid fried and sugary food.","Vegetables and protein tonight, less rice and sweets.","Light dinner means better sleep and more energy tomorrow."},
    {"Wind down \uD83C\uDF19","Phone away, lights low. Late nights are when urges are strongest, so rest early.","Stay strong tonight. Put the phone down and sleep; tomorrow you will be proud.","One more clean day is a win. Good night!"}};

  @Override public void onReceive(Context c, Intent in) {
    String a = in.getAction();
    log(c, "received " + a);
    if (SNZ.equals(a)) { startAlarm(c, in.getStringExtra("title"), in.getStringExtra("body")); return; }
    if (SG.equals(a)) { SleepGuard.check(c); return; }
    if (EVT.equals(a)) { evShow(c, in); return; }
    if (!ACT.equals(a)) { armAll(c); evArmAll(c); SleepGuard.arm(c); return; } // boot or app update
    int i = in.getIntExtra("i", 0);
    arm(c, i); show(c, i);
  }
  static PendingIntent open(Context c) { return PendingIntent.getActivity(c, 0, c.getPackageManager().getLaunchIntentForPackage(c.getPackageName()), PendingIntent.FLAG_IMMUTABLE); }
  static void armAll(Context c) { for (int i = 0; i < DH.length; i++) arm(c, i); }
  static void arm(Context c, int i) {
    SharedPreferences p = c.getSharedPreferences("rem", 0);
    AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
    PendingIntent pi = PendingIntent.getBroadcast(c, 500 + i, new Intent(c, Reminder.class).setAction(ACT).putExtra("i", i), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    if (!p.getBoolean("on" + i, true)) { am.cancel(pi); return; }
    Calendar t = Calendar.getInstance();
    t.set(Calendar.HOUR_OF_DAY, p.getInt("h" + i, DH[i])); t.set(Calendar.MINUTE, p.getInt("m" + i, DM[i])); t.set(Calendar.SECOND, 0); t.set(Calendar.MILLISECOND, 0);
    if (t.getTimeInMillis() <= System.currentTimeMillis() + 1000) t.add(Calendar.DAY_OF_YEAR, 1);
    p.edit().putLong("t" + i, t.getTimeInMillis()).apply();
    am.setAlarmClock(new AlarmManager.AlarmClockInfo(t.getTimeInMillis(), open(c)), pi);
  }
  static void show(Context c, int i) {
    if (TYPE[i] == 1) { // skip the nudge if an activity was started today or the step goal is met
      SharedPreferences p = c.getSharedPreferences("rem", 0);
      int g = c.getSharedPreferences("w", 0).getInt("goal", 10000);
      if (StepStore.day().equals(p.getString("actday", "")) || StepStore.today(c) >= g) return;
    }
    String[] t = T[i];
    startAlarm(c, t[0], t[1 + Calendar.getInstance().get(Calendar.DAY_OF_YEAR) % 3]);
  }
  static void startAlarm(Context c, String title, String body) { startAlarm(c, title, body, ""); }
  static void startAlarm(Context c, String title, String body, String kind) {
    log(c, "start alarm: " + title);
    try {
      Intent s = new Intent(c, AlarmService.class).putExtra("title", title).putExtra("body", body).putExtra("kind", kind);
      if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(s); else c.startService(s);
    } catch (Exception e) { log(c, "service start failed: " + e); fallback(c, title, body); }
  }
  // Backup: a loud high-priority notification with the alarm sound if the ringing service cannot start
  static void fallback(Context c, String title, String body) {
    log(c, "backup alarm notification posted");
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    Uri u = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
    NotificationChannel ch = new NotificationChannel("alarm_fb", "Alarm (backup)", NotificationManager.IMPORTANCE_HIGH);
    ch.setSound(u, new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()); ch.enableVibration(true); ch.setVibrationPattern(new long[]{0, 700, 500, 700});
    nm.createNotificationChannel(ch);
    PendingIntent full = PendingIntent.getActivity(c, 2, new Intent(c, AlarmActivity.class).putExtra("title", title).putExtra("body", body).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    Notification n = new Notification.Builder(c, "alarm_fb").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(body)
      .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true).setFullScreenIntent(full, true).setContentIntent(full).build();
    n.flags |= Notification.FLAG_INSISTENT;
    nm.notify(300, n);
  }
  static void log(Context c, String m) {
    try {
      SharedPreferences p = c.getSharedPreferences("dbg", 0);
      String line = new java.text.SimpleDateFormat("dd HH:mm:ss", java.util.Locale.US).format(new java.util.Date()) + " " + m;
      String[] a = (line + "\n" + p.getString("l", "")).split("\n"); StringBuilder sb = new StringBuilder();
      for (int i = 0; i < a.length && i < 8; i++) { if (i > 0) sb.append("\n"); sb.append(a[i]); }
      p.edit().putString("l", sb.toString()).apply();
    } catch (Exception e) {}
  }
  static String logText(Context c) { return c.getSharedPreferences("dbg", 0).getString("l", ""); }
  // ---- calendar event reminders (set from the hub's Calendar app) ----
  static PendingIntent evPi(Context c, org.json.JSONObject o) throws org.json.JSONException {
    Intent in = new Intent(c, Reminder.class).setAction(EVT).putExtra("title", o.getString("title")).putExtra("body", o.optString("body", "")).putExtra("nid", o.getInt("id"));
    return PendingIntent.getBroadcast(c, o.getInt("id"), in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  static void evCancelAll(Context c) {
    try {
      org.json.JSONArray a = new org.json.JSONArray(c.getSharedPreferences("ev", 0).getString("items", "[]"));
      AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
      for (int i = 0; i < a.length(); i++) am.cancel(evPi(c, a.getJSONObject(i)));
    } catch (Exception e) {}
  }
  static void evArmAll(Context c) {
    try {
      org.json.JSONArray a = new org.json.JSONArray(c.getSharedPreferences("ev", 0).getString("items", "[]"));
      AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE); long now = System.currentTimeMillis();
      for (int i = 0; i < a.length(); i++) {
        org.json.JSONObject o = a.getJSONObject(i); long at = o.getLong("at"); if (at <= now) continue;
        PendingIntent pi = evPi(c, o);
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); }
      }
    } catch (Exception e) {}
  }
  static void evSync(Context c, org.json.JSONArray items) {
    evCancelAll(c); c.getSharedPreferences("ev", 0).edit().putString("items", items.toString()).apply(); evArmAll(c);
  }
  static void evShow(Context c, Intent in) {
    NotificationManager nm = c.getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("events", "Calendar events", NotificationManager.IMPORTANCE_HIGH));
    String body = in.getStringExtra("body");
    nm.notify(in.getIntExtra("nid", 1), new Notification.Builder(c, "events").setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(in.getStringExtra("title")).setContentText(body)
      .setStyle(new Notification.BigTextStyle().bigText(body)).setAutoCancel(true).setContentIntent(open(c)).build());
  }
  static void test(Context c, int sec) {
    Intent in = new Intent(c, Reminder.class).setAction(SNZ).putExtra("title", "Test alarm \u23F0").putExtra("body", "If you can hear this, alarms work.");
    PendingIntent pi = PendingIntent.getBroadcast(c, 898, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + sec * 1000L, open(c)), pi);
  }
}
