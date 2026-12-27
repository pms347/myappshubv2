package com.pms.myappshub;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;
import android.provider.Settings;
import java.util.*;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Phone pickups, screen time per app (Android usage access) and the list of apps to watch. */
public class MindStore {
  static SharedPreferences p(Context c) { return c.getSharedPreferences("mind", 0); }
  static String day(long t) { return new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(t)); }
  static long dayStart(long t) { Calendar x = Calendar.getInstance(); x.setTimeInMillis(t); x.set(Calendar.HOUR_OF_DAY, 0); x.set(Calendar.MINUTE, 0); x.set(Calendar.SECOND, 0); x.set(Calendar.MILLISECOND, 0); return x.getTimeInMillis(); }

  // ---- pickups (each unlock counts once; unlocks within 15 s of each other count as one)
  static void pickup(Context c) {
    SharedPreferences sp = p(c); long now = System.currentTimeMillis();
    if (now - sp.getLong("lastPk", 0) < 15000) return;
    String k = "pk" + day(now);
    sp.edit().putLong("lastPk", now).putInt(k, sp.getInt(k, 0) + 1).apply();
  }
  static int pickups(Context c, long t) { return p(c).getInt("pk" + day(t), 0); }

  // ---- permissions
  static boolean hasUsage(Context c) {
    try { AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE); return a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.getPackageName()) == AppOpsManager.MODE_ALLOWED; }
    catch (Exception e) { return false; }
  }
  static boolean canOverlay(Context c) { return Settings.canDrawOverlays(c); }

  static Set<String> watch(Context c) { Set<String> s = new HashSet<>(); for (String x : p(c).getString("watch", "").split(",")) if (!x.isEmpty()) s.add(x); return s; }
  /** home screen, system UI: not counted as screen time */
  static Set<String> ignored(Context c) {
    Set<String> s = new HashSet<>(); s.add("com.android.systemui"); s.add("android");
    try { for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) s.add(r.activityInfo.packageName); } catch (Exception e) {}
    return s;
  }

  // ---- screen time from usage events, split at midnight: day -> package -> milliseconds
  static Map<String, Map<String, Long>> usage(Context c, int days) {
    Map<String, Map<String, Long>> out = new HashMap<>(); long now = System.currentTimeMillis(), from = dayStart(now - (days - 1) * 86400000L);
    UsageStatsManager u = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
    UsageEvents ev = u.queryEvents(from, now); UsageEvents.Event e = new UsageEvents.Event();
    Map<String, Long> open = new HashMap<>(); Set<String> ig = ignored(c);
    while (ev.hasNextEvent()) {
      ev.getNextEvent(e); String k = e.getPackageName() + "/" + e.getClassName(); int t = e.getEventType();
      if (t == UsageEvents.Event.MOVE_TO_FOREGROUND) open.put(k, e.getTimeStamp());
      else if (t == UsageEvents.Event.MOVE_TO_BACKGROUND) { Long s = open.remove(k); if (s != null) add(out, e.getPackageName(), s, e.getTimeStamp(), ig); }
    }
    for (Map.Entry<String, Long> o : open.entrySet()) { long s = o.getValue(); add(out, o.getKey().substring(0, o.getKey().indexOf('/')), s, Math.min(now, s + 6 * 3600000L), ig); }
    return out;
  }
  /** add a foreground session to the per-day totals, splitting it at midnight */
  static void add(Map<String, Map<String, Long>> out, String pkg, long s, long e, Set<String> ig) {
    if (ig.contains(pkg) || e <= s) return;
    while (s < e) {
      long seg = Math.min(e, dayStart(s) + 86400000L) - s; String d = day(s);
      Map<String, Long> m = out.get(d); if (m == null) { m = new HashMap<>(); out.put(d, m); }
      Long old = m.get(pkg); m.put(pkg, (old == null ? 0 : old) + seg); s += seg;
    }
  }
  static long sum(Map<String, Long> m, Set<String> only) { long t = 0; if (m != null) for (Map.Entry<String, Long> e : m.entrySet()) if (only == null || only.contains(e.getKey())) t += e.getValue(); return t; }
  static long socialToday(Context c) { Map<String, Map<String, Long>> u = usage(c, 1); return sum(u.get(day(System.currentTimeMillis())), watch(c)); }

  /** cached today's screen time for widgets (-1 when usage access is off) */
  static void refreshScreen(Context c) {
    if (!hasUsage(c)) return; long now = System.currentTimeMillis();
    if (now - p(c).getLong("scrAt", 0) < 60000) return;
    long tot = sum(usage(c, 1).get(day(now)), null);
    p(c).edit().putLong("scr", tot).putLong("scrAt", now).putString("scrDay", day(now)).apply();
  }
  static long cachedScreen(Context c) { return day(System.currentTimeMillis()).equals(p(c).getString("scrDay", "")) ? p(c).getLong("scr", -1) : -1; }

  /** everything the Mind screen needs: 7 days of totals, pickups and the most used apps */
  static JSONObject report(Context c) throws JSONException {
    JSONObject o = new JSONObject(); o.put("usage", hasUsage(c)); o.put("overlay", canOverlay(c));
    long now = System.currentTimeMillis(); JSONArray pk = new JSONArray(), days = new JSONArray(), apps = new JSONArray();
    Set<String> w = watch(c); Map<String, Map<String, Long>> u = hasUsage(c) ? usage(c, 7) : new HashMap<String, Map<String, Long>>();
    Map<String, Long> week = new HashMap<>(), today = new HashMap<>();
    for (int i = 6; i >= 0; i--) {
      long t = now - i * 86400000L; String d = day(t); Map<String, Long> m = u.get(d);
      days.put(new JSONObject().put("d", d).put("total", sum(m, null)).put("social", sum(m, w))); pk.put(pickups(c, t));
      if (m != null) for (Map.Entry<String, Long> e : m.entrySet()) { Long a = week.get(e.getKey()); week.put(e.getKey(), (a == null ? 0 : a) + e.getValue()); if (i == 0) today.put(e.getKey(), e.getValue()); }
    }
    List<Map.Entry<String, Long>> l = new ArrayList<>(week.entrySet()); Collections.sort(l, (a, b) -> Long.compare(b.getValue(), a.getValue()));
    PackageManager pm = c.getPackageManager();
    for (int i = 0; i < l.size() && i < 25; i++) {
      String pkg = l.get(i).getKey(), label = pkg; try { label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) {}
      Long td = today.get(pkg); apps.put(new JSONObject().put("pkg", pkg).put("label", label).put("ms7", l.get(i).getValue()).put("ms", td == null ? 0 : td));
    }
    o.put("days", days).put("pickups", pk).put("apps", apps); return o;
  }
}
