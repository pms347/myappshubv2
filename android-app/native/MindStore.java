package com.pms.myappshub;
import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;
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
    try {
      AppOpsManager a = (AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE); int uid = Process.myUid(); String pkg = c.getPackageName();
      int mode = Build.VERSION.SDK_INT >= 29 ? a.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, uid, pkg) : a.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, uid, pkg);
      if (mode == AppOpsManager.MODE_DEFAULT) return c.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED;
      return mode == AppOpsManager.MODE_ALLOWED;
    } catch (Exception e) { return false; }
  }
  static boolean canOverlay(Context c) { return Settings.canDrawOverlays(c); }

  static Set<String> watch(Context c) { Set<String> s = new HashSet<>(); for (String x : p(c).getString("watch", "").split(",")) if (!x.isEmpty()) s.add(x); return s; }
  /** home screen, system UI: not counted as screen time */
  static Set<String> ignored(Context c) {
    Set<String> s = new HashSet<>(); s.add("com.android.systemui"); s.add("android");
    try { for (ResolveInfo r : c.getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)) s.add(r.activityInfo.packageName); } catch (Exception e) {}
    return s;
  }

  // ---- statistics from the phone's usage log (works for the last few days, even if this app was not running)
  static class Rec { final int type; final String pkg, cls; final long ts; Rec(int t, String p, String c, long s) { type = t; pkg = p == null ? "" : p; cls = c == null ? "" : c; ts = s; } }
  static class Day {
    final Map<String, Long> ms = new HashMap<>(); final Map<String, Integer> opens = new HashMap<>(); int unlocks = 0, screenOn = 0; final int[] hours = new int[24];
    int pickups() { return unlocks > 0 ? unlocks : screenOn; }
    int totalOpens() { int t = 0; for (int v : opens.values()) t += v; return t; }
  }
  static Day dayOf(Map<String, Day> m, long t) { String d = day(t); Day x = m.get(d); if (x == null) { x = new Day(); m.put(d, x); } return x; }
  static int hour(long t) { Calendar x = Calendar.getInstance(); x.setTimeInMillis(t); return x.get(Calendar.HOUR_OF_DAY); }
  /** event types: 1 app to foreground, 2 app to background, 15 screen on, 16 screen off, 18 unlocked */
  static Map<String, Day> feed(List<Rec> ev, long now, Set<String> ig) {
    Map<String, Day> out = new HashMap<>(); Map<String, Long> open = new HashMap<>(); String lastPkg = "";
    for (Rec e : ev) {
      switch (e.type) {
        case 1:
          open.put(e.pkg + "/" + e.cls, e.ts);
          if (!e.pkg.equals(lastPkg)) { lastPkg = e.pkg; if (!ig.contains(e.pkg)) { Day d = dayOf(out, e.ts); Integer o = d.opens.get(e.pkg); d.opens.put(e.pkg, o == null ? 1 : o + 1); } }
          break;
        case 2: { Long s = open.remove(e.pkg + "/" + e.cls); if (s != null) addMs(out, e.pkg, s, e.ts, ig); break; }
        case 15: dayOf(out, e.ts).screenOn++; break;
        case 16: lastPkg = ""; break;
        case 18: { Day d = dayOf(out, e.ts); d.unlocks++; d.hours[hour(e.ts)]++; break; }
        default: break;
      }
    }
    for (Map.Entry<String, Long> o : open.entrySet()) { long s = o.getValue(); addMs(out, o.getKey().substring(0, o.getKey().indexOf('/')), s, Math.min(now, s + 6 * 3600000L), ig); }
    return out;
  }
  /** add a foreground session to the per-day totals, splitting it at midnight */
  static void addMs(Map<String, Day> out, String pkg, long s, long e, Set<String> ig) {
    if (ig.contains(pkg) || e <= s) return;
    while (s < e) {
      long seg = Math.min(e, dayStart(s) + 86400000L) - s; Day d = dayOf(out, s);
      Long old = d.ms.get(pkg); d.ms.put(pkg, (old == null ? 0 : old) + seg); s += seg;
    }
  }
  static Map<String, Day> stats(Context c, int days) {
    long now = System.currentTimeMillis(), from = dayStart(now - (days - 1) * 86400000L);
    UsageStatsManager u = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE);
    UsageEvents ev = u.queryEvents(from, now); UsageEvents.Event e = new UsageEvents.Event(); List<Rec> l = new ArrayList<>();
    while (ev.hasNextEvent()) { ev.getNextEvent(e); int t = e.getEventType(); if (t == 1 || t == 2 || t == 15 || t == 16 || t == 18) l.add(new Rec(t, e.getPackageName(), e.getClassName(), e.getTimeStamp())); }
    return feed(l, now, ignored(c));
  }
  /** day -> package -> milliseconds (used by the pause screen) */
  static Map<String, Map<String, Long>> usage(Context c, int days) {
    Map<String, Map<String, Long>> r = new HashMap<>(); for (Map.Entry<String, Day> e : stats(c, days).entrySet()) r.put(e.getKey(), e.getValue().ms); return r;
  }
  static long sum(Map<String, Long> m, Set<String> only) { long t = 0; if (m != null) for (Map.Entry<String, Long> e : m.entrySet()) if (only == null || only.contains(e.getKey())) t += e.getValue(); return t; }
  static long socialToday(Context c) { Day d = stats(c, 1).get(day(System.currentTimeMillis())); return d == null ? 0 : sum(d.ms, watch(c)); }
  /** unlocks for a day: the larger of the phone's usage log and what this app counted live */
  static int pickupsAll(Context c, long t) { return Math.max(pickups(c, t), p(c).getInt("pkd" + day(t), 0)); }

  /** cached today's numbers for widgets (-1 when usage access is off) */
  static void refreshScreen(Context c) {
    if (!hasUsage(c)) return; long now = System.currentTimeMillis();
    if (now - p(c).getLong("scrAt", 0) < 60000) return;
    Day d = stats(c, 1).get(day(now)); long tot = d == null ? 0 : sum(d.ms, null);
    p(c).edit().putLong("scr", tot).putLong("scrAt", now).putString("scrDay", day(now)).putInt("pkd" + day(now), d == null ? 0 : d.pickups()).apply();
  }
  static long cachedScreen(Context c) { return day(System.currentTimeMillis()).equals(p(c).getString("scrDay", "")) ? p(c).getLong("scr", -1) : -1; }

  /** today's unlocks and app opens for the status line */
  static JSONObject status(Context c) throws JSONException {
    JSONObject o = new JSONObject(); long now = System.currentTimeMillis(); int live = pickups(c, now), logged = 0, opens = 0;
    boolean u = hasUsage(c);
    if (u) { try { Day d = stats(c, 1).get(day(now)); if (d != null) { logged = d.pickups(); opens = d.totalOpens(); } } catch (Exception e) {} }
    o.put("usage", u).put("overlay", canOverlay(c)).put("live", live).put("unlocks", logged).put("opens", opens).put("pickups", Math.max(live, logged)); return o;
  }

  /** everything the Mind screen needs: 7 days of totals, unlocks, app opens and the most used apps */
  static JSONObject report(Context c) throws JSONException {
    JSONObject o = new JSONObject(); boolean has = hasUsage(c); o.put("usage", has).put("overlay", canOverlay(c));
    long now = System.currentTimeMillis(); JSONArray pk = new JSONArray(), days = new JSONArray(), apps = new JSONArray(), hrs = new JSONArray();
    Set<String> w = watch(c); Map<String, Day> st = has ? stats(c, 7) : new HashMap<String, Day>();
    Map<String, Long> week = new HashMap<>(), today = new HashMap<>(); Map<String, Integer> op7 = new HashMap<>(), opT = new HashMap<>();
    for (int i = 6; i >= 0; i--) {
      long t = now - i * 86400000L; String d = day(t); Day x = st.get(d); int pick = Math.max(pickups(c, t), x == null ? 0 : x.pickups());
      days.put(new JSONObject().put("d", d).put("total", x == null ? 0 : sum(x.ms, null)).put("social", x == null ? 0 : sum(x.ms, w)).put("unlocks", pick).put("opens", x == null ? 0 : x.totalOpens())); pk.put(pick);
      if (x != null) {
        for (Map.Entry<String, Long> e : x.ms.entrySet()) { Long a = week.get(e.getKey()); week.put(e.getKey(), (a == null ? 0 : a) + e.getValue()); if (i == 0) today.put(e.getKey(), e.getValue()); }
        for (Map.Entry<String, Integer> e : x.opens.entrySet()) { Integer a = op7.get(e.getKey()); op7.put(e.getKey(), (a == null ? 0 : a) + e.getValue()); if (i == 0) opT.put(e.getKey(), e.getValue()); }
        if (i == 0) for (int h = 0; h < 24; h++) hrs.put(x.hours[h]);
      }
    }
    if (hrs.length() == 0) for (int h = 0; h < 24; h++) hrs.put(0);
    List<Map.Entry<String, Long>> l = new ArrayList<>(week.entrySet()); Collections.sort(l, (a, b) -> Long.compare(b.getValue(), a.getValue()));
    PackageManager pm = c.getPackageManager();
    for (int i = 0; i < l.size() && i < 25; i++) {
      String pkg = l.get(i).getKey(), label = pkg; try { label = pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) {}
      Long td = today.get(pkg); Integer ot = opT.get(pkg), o7 = op7.get(pkg);
      apps.put(new JSONObject().put("pkg", pkg).put("label", label).put("ms7", l.get(i).getValue()).put("ms", td == null ? 0 : td).put("opens", ot == null ? 0 : ot).put("opens7", o7 == null ? 0 : o7));
    }
    o.put("days", days).put("pickups", pk).put("apps", apps).put("hours", hrs); return o;
  }
}
