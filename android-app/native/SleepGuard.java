package com.pms.myappshub;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.PowerManager;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/** Rings an alarm every few minutes while the phone is awake between bedtime and wake-up time. */
public class SleepGuard {
  static final String[] MSG = {"It's late. Put the phone down and go to sleep.", "Your goal is less phone and more sleep. Switch the screen off now.", "Screen time at night costs you tomorrow. Sleep now.", "Time to sleep. The phone can wait until morning."};
  static SharedPreferences p(Context c) { return c.getSharedPreferences("sg", 0); }
  static boolean on(Context c) { return p(c).getBoolean("on", true); }
  static int sh(Context c) { return p(c).getInt("sh", 22); }
  static int sm(Context c) { return p(c).getInt("sm", 30); }
  static int eh(Context c) { return p(c).getInt("eh", 6); }
  static int em(Context c) { return p(c).getInt("em", 30); }
  static int every(Context c) { return Math.max(1, p(c).getInt("every", 15)); }

  static boolean inWindow(Context c, long t) {
    Calendar x = Calendar.getInstance(); x.setTimeInMillis(t);
    int cur = x.get(Calendar.HOUR_OF_DAY) * 60 + x.get(Calendar.MINUTE), s = sh(c) * 60 + sm(c), e = eh(c) * 60 + em(c);
    if (s == e) return false;
    return s > e ? (cur >= s || cur < e) : (cur >= s && cur < e);
  }
  static long nextAt(Context c, long now, int h, int m) {
    Calendar x = Calendar.getInstance(); x.setTimeInMillis(now); x.set(Calendar.HOUR_OF_DAY, h); x.set(Calendar.MINUTE, m); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0);
    if (x.getTimeInMillis() <= now) x.add(Calendar.DAY_OF_YEAR, 1);
    return x.getTimeInMillis();
  }
  static PendingIntent pi(Context c) { return PendingIntent.getBroadcast(c, 700, new Intent(c, Reminder.class).setAction(Reminder.SG), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE); }
  static void set(Context c, long at) {
    AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
    p(c).edit().putLong("next", at).apply();
    try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c)); } catch (SecurityException e) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c)); }
  }
  /** (re)start the chain of checks from now */
  static void arm(Context c) {
    if (!on(c)) { ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(pi(c)); p(c).edit().putLong("next", 0).apply(); return; }
    long now = System.currentTimeMillis(), at;
    if (inWindow(c, now)) { at = now + every(c) * 60000L; if (!inWindow(c, at)) at = nextAt(c, now, sh(c), sm(c)); }
    else at = nextAt(c, now, sh(c), sm(c));
    set(c, at);
  }
  /** keep the existing schedule if there is one */
  static void ensure(Context c) { if (on(c) && p(c).getLong("next", 0) > System.currentTimeMillis()) return; arm(c); }
  static void check(Context c) {
    arm(c); // schedule the next check first so the chain never breaks
    long now = System.currentTimeMillis();
    if (!on(c) || !inWindow(c, now) || now < p(c).getLong("offUntil", 0)) { Reminder.log(c, "sleep check: not needed"); return; }
    PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
    if (!pm.isInteractive()) { Reminder.log(c, "sleep check: screen is off"); return; }
    ring(c);
  }
  static void ring(Context c) {
    String m = MSG[(int) ((System.currentTimeMillis() / 60000) % MSG.length)];
    Reminder.startAlarm(c, "Time to sleep \uD83D\uDE34", m, "sleep");
  }
  /** screen turned on during the night: check again in 2 minutes instead of waiting for the next slot */
  static void screenOn(Context c) {
    long now = System.currentTimeMillis();
    if (!on(c) || !inWindow(c, now) || now < p(c).getLong("offUntil", 0)) return;
    if (p(c).getLong("next", 0) - now > 150000L) set(c, now + 120000L);
  }
  static void offTonight(Context c) {
    p(c).edit().putLong("offUntil", nextAt(c, System.currentTimeMillis(), eh(c), em(c))).apply();
    Reminder.log(c, "sleep guard off until morning");
  }
  static String status(Context c) {
    if (!on(c)) return "Sleep guard is off";
    long now = System.currentTimeMillis(), next = p(c).getLong("next", 0);
    String s = inWindow(c, now) ? "Active now" : String.format(Locale.US, "Starts at %02d:%02d", sh(c), sm(c));
    if (now < p(c).getLong("offUntil", 0)) s += " \u00B7 off until morning";
    if (next > now) s += " \u00B7 next check " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date(next));
    return s;
  }
}
