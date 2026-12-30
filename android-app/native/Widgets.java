package com.pms.myappshub;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.widget.RemoteViews;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import org.json.JSONArray;
import org.json.JSONObject;

/** Nothing-style home-screen widgets: black, white and red with dot-matrix numerals, drawn as bitmaps. */
public class Widgets {
  static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, DIM = 0xFF8C8C8C, RED = 0xFFD71921, TILE = 0xFF121212, OFF = 0xFF2E2E2E, GREEN = 0xFF3DDC84;
  static final int[] MOODC = {0xFFEF4444, 0xFFF59E0B, 0xFF94A3B8, 0xFF22C55E, 0xFF06B6D4};
  static final String[] TYPES = {"steps", "stepswide", "alarm", "mood", "tasks", "finance", "hub", "mind"};
  static final Class<?>[] CLASSES = {StepsWidget.class, StepsWideWidget.class, AlarmWidget.class, MoodWidget.class, TasksWidget.class, FinanceWidget.class, HubWidget.class, MindWidget.class};
  static final Paint.Align LEFT = Paint.Align.LEFT, CENTER = Paint.Align.CENTER, RIGHT = Paint.Align.RIGHT;
  static Typeface dotFace;

  static Typeface dot(Context c) {
    if (dotFace == null) { try { dotFace = Typeface.createFromAsset(c.getAssets(), "fonts/doto.ttf"); } catch (Exception e) { dotFace = Typeface.MONOSPACE; } }
    return dotFace;
  }

  // ------------------------------------------------------------------ data
  static JSONObject wd(Context c) { try { return new JSONObject(c.getSharedPreferences("w", 0).getString("wd", "{}")); } catch (Exception e) { return new JSONObject(); } }
  static int goal(Context c) { return Math.max(1, c.getSharedPreferences("w", 0).getInt("goal", 10000)); }
  static int steps(Context c) {
    SharedPreferences sp = c.getSharedPreferences("w", 0);
    int web = StepStore.day().equals(sp.getString("wday", "")) ? sp.getInt("steps", 0) : 0;
    return Math.max(StepStore.today(c), web);
  }
  static String nf(long n) { return NumberFormat.getIntegerInstance(new Locale("en", "IN")).format(n); }
  static String clock(Context c, long at) {
    return new SimpleDateFormat(android.text.format.DateFormat.is24HourFormat(c) ? "HH:mm" : "h:mm a", Locale.getDefault()).format(new Date(at));
  }
  static String in(long at) {
    long m = Math.max(0, (at - System.currentTimeMillis()) / 60000);
    return m < 60 ? "in " + m + "m" : "in " + (m / 60) + "h " + (m % 60) + "m";
  }
  /** {time, slot index} of the next enabled alarm, or null */
  static long[] nextAlarm(Context c) {
    SharedPreferences p = c.getSharedPreferences("rem", 0); long now = System.currentTimeMillis(), best = 0; int idx = -1;
    for (int i = 0; i < Reminder.DH.length; i++) {
      if (!p.getBoolean("on" + i, true)) continue;
      long t = p.getLong("t" + i, 0);
      if (t > now && (best == 0 || t < best)) { best = t; idx = i; }
    }
    return best == 0 ? null : new long[]{best, idx};
  }
  /** next calendar event reminder: {title, time as text} or null */
  static Object[] nextEvent(Context c) {
    try {
      JSONArray a = new JSONArray(c.getSharedPreferences("ev", 0).getString("items", "[]")); long now = System.currentTimeMillis(), best = 0; String t = "";
      for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); long at = o.getLong("at"); if (at > now && (best == 0 || at < best)) { best = at; t = o.getString("title"); } }
      return best == 0 ? null : new Object[]{t, best};
    } catch (Exception e) { return null; }
  }

  // ------------------------------------------------------------------ plumbing
  public static void refreshAll(Context c) {
    try { MindStore.refreshScreen(c); } catch (Exception e) {}
    AppWidgetManager m = AppWidgetManager.getInstance(c);
    for (int k = 0; k < CLASSES.length; k++) for (int id : m.getAppWidgetIds(new ComponentName(c, CLASSES[k]))) update(c, m, id, TYPES[k]);
  }
  static void update(Context c, AppWidgetManager m, int id, String type) {
    try { m.updateAppWidget(id, build(c, m.getAppWidgetOptions(id), type, id)); } catch (Exception e) { Reminder.log(c, "widget error: " + e); }
  }
  static PendingIntent tap(Context c, String app, int req) {
    Intent i = new Intent(c, MainActivity.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("open", app == null ? "" : app);
    return PendingIntent.getActivity(c, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
  }
  static RemoteViews build(Context c, Bundle o, String type, int id) {
    float d = c.getResources().getDisplayMetrics().density;
    boolean sq = type.equals("steps") || type.equals("alarm") || type.equals("mood") || type.equals("mind");
    int wdp = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0), hdp = o == null ? 0 : o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
    if (wdp < 60) wdp = sq ? 150 : 320;
    if (hdp < 60) hdp = type.equals("hub") ? 320 : 150;
    int w = Math.min(Math.round(wdp * d), 1100), h = Math.min(Math.round(hdp * d), 1100);
    Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
    G g = new G(new Canvas(b), w, h, d, dot(c));
    JSONObject wd = wd(c);
    g.rect(0, 0, w, h, 28, BLACK);
    switch (type) {
      case "steps": drawSteps(c, g); break;
      case "stepswide": drawStepsWide(c, g); break;
      case "alarm": drawAlarm(c, g); break;
      case "mood": drawMood(g, wd); break;
      case "tasks": drawTasks(g, wd); break;
      case "finance": drawFinance(g, wd); break;
      case "mind": drawMind(c, g); break;
      default: drawHub(c, g, wd);
    }
    RemoteViews r = new RemoteViews(c.getPackageName(), type.equals("hub") ? R.layout.widget_hub : type.equals("mind") ? R.layout.widget_mind : R.layout.widget_img);
    r.setImageViewBitmap(R.id.w_img, b);
    int base = id * 16;
    if (type.equals("hub")) {
      r.setOnClickPendingIntent(R.id.t1, tap(c, "habitwalk", base + 1)); r.setOnClickPendingIntent(R.id.t2, tap(c, "habitwalk", base + 2));
      r.setOnClickPendingIntent(R.id.t3, tap(c, "mood", base + 3)); r.setOnClickPendingIntent(R.id.t4, tap(c, "tasks", base + 4));
      r.setOnClickPendingIntent(R.id.t5, tap(c, "tasks", base + 5)); r.setOnClickPendingIntent(R.id.t6, tap(c, "expense", base + 6));
    } else if (type.equals("mind")) {
      r.setOnClickPendingIntent(R.id.m1, tap(c, "habitwalk:mind", base + 1)); r.setOnClickPendingIntent(R.id.m2, tap(c, "habitwalk:urge", base + 2));
    } else {
      String app = type.equals("mood") ? "mood" : type.equals("tasks") ? "tasks" : type.equals("finance") ? "expense" : "habitwalk";
      r.setOnClickPendingIntent(R.id.w_root, tap(c, app, base));
    }
    return r;
  }

  // ------------------------------------------------------------------ drawing kit (all sizes in dp unless named px)
  static class G {
    final Canvas cv; final int w, h; final float d; final Typeface dot; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    G(Canvas cv, int w, int h, float d, Typeface dot) { this.cv = cv; this.w = w; this.h = h; this.d = d; this.dot = dot; }
    float dp(float v) { return v * d; }
    void rect(float x, float y, float rw, float rh, float rdp, int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); cv.drawRoundRect(new RectF(x, y, x + rw, y + rh), dp(rdp), dp(rdp), p); }
    void dotc(float cx, float cy, float rdp, int color) { p.setStyle(Paint.Style.FILL); p.setColor(color); cv.drawCircle(cx, cy, dp(rdp), p); }
    void text(String s, float x, float y, float sizeDp, int color, Typeface f, Paint.Align a) {
      p.setStyle(Paint.Style.FILL); p.setTypeface(f); p.setTextSize(dp(sizeDp)); p.setColor(color); p.setTextAlign(a); cv.drawText(s, x, y, p);
    }
    /** text whose vertical centre is cy */
    void ctext(String s, float x, float cy, float sizeDp, int color, Typeface f, Paint.Align a) { text(s, x, cy + dp(sizeDp * 0.36f), sizeDp, color, f, a); }
    float fitSize(String s, float maxWdp, float sizeDp, Typeface f) { p.setTypeface(f); float sz = sizeDp; while (sz > 8) { p.setTextSize(dp(sz)); if (p.measureText(s) <= dp(maxWdp)) break; sz -= 1; } return sz; }
    void fit(String s, float x, float y, float maxWdp, float sizeDp, int color, Typeface f, Paint.Align a) { text(s, x, y, fitSize(s, maxWdp, sizeDp, f), color, f, a); }
    void cfit(String s, float x, float cy, float maxWdp, float sizeDp, int color, Typeface f, Paint.Align a) { ctext(s, x, cy, fitSize(s, maxWdp, sizeDp, f), color, f, a); }
    void ring(float cx, float cy, float Rdp, int n, float frac, float dotR, int on) {
      int k = Math.round(Math.min(1f, frac) * n);
      for (int i = 0; i < n; i++) { double a = -Math.PI / 2 + 2 * Math.PI * i / n; dotc(cx + (float) Math.cos(a) * dp(Rdp), cy + (float) Math.sin(a) * dp(Rdp), dotR, i < k ? on : OFF); }
    }
    void bar(float x, float y, float wpx, int n, float frac, float dotR, int on) {
      float step = wpx / n; int k = Math.round(Math.min(1f, frac) * n);
      for (int i = 0; i < n; i++) dotc(x + step * (i + 0.5f), y, dotR, i < k ? on : OFF);
    }
    float width(String s, float sizeDp, Typeface f) { p.setTypeface(f); p.setTextSize(dp(sizeDp)); return p.measureText(s); }
    /** wrapped lines; returns the y after the last line */
    float wrap(String s, float x, float y, float maxWpx, float sizeDp, int color, Typeface f, int maxLines) {
      p.setStyle(Paint.Style.FILL); p.setTypeface(f); p.setTextSize(dp(sizeDp)); p.setColor(color); p.setTextAlign(Paint.Align.LEFT);
      float lh = dp(sizeDp * 1.25f); int line = 0; String rest = s == null ? "" : s.trim();
      while (!rest.isEmpty() && line < maxLines) {
        int n = p.breakText(rest, true, maxWpx, null); if (n <= 0) break;
        if (n < rest.length()) { int sp = rest.lastIndexOf(' ', n); if (sp > 0 && line < maxLines - 1) n = sp; }
        String part = rest.substring(0, n).trim();
        if (line == maxLines - 1 && n < rest.length()) part = part.substring(0, Math.max(0, part.length() - 1)) + "\u2026";
        cv.drawText(part, x, y + lh * line, p); rest = rest.substring(n).trim(); line++;
      }
      return y + lh * line;
    }
  }
  static void label(G g, String s, float x, float y) { g.dotc(x, y - g.dp(3.2f), 2.2f, RED); g.text(s, x + g.dp(9), y, 9, DIM, g.dot, LEFT); }
  /** rupee sign from the system font (the dot font has no rupee glyph) + number in the dot font */
  static void money(G g, String num, float x, float y, float maxWdp, float sizeDp, int color) {
    float sz = sizeDp; while (sz > 9 && g.width("\u20B9", sz * 0.8f, Typeface.DEFAULT_BOLD) + g.dp(3) + g.width(num, sz, g.dot) > g.dp(maxWdp)) sz -= 1;
    g.text("\u20B9", x, y, sz * 0.8f, color, Typeface.DEFAULT_BOLD, LEFT);
    g.text(num, x + g.width("\u20B9", sz * 0.8f, Typeface.DEFAULT_BOLD) + g.dp(3), y, sz, color, g.dot, LEFT);
  }
  static String inr(double v) { return nf(Math.round(v)); }
  static void weekBars(G g, Context c, float x, float y, float wpx, float hpx, int goal) {
    int[] wk = StepStore.week(c); wk[6] = steps(c);
    String[] L = {"S", "M", "T", "W", "T", "F", "S"}; Calendar cal = Calendar.getInstance();
    float colW = wpx / 7, rows = 6, rowH = (hpx - g.dp(12)) / rows;
    for (int i = 0; i < 7; i++) {
      int lvl = Math.min(6, (int) Math.ceil(6.0 * wk[i] / goal)); if (wk[i] > 0 && lvl == 0) lvl = 1;
      float cx = x + colW * (i + 0.5f);
      for (int r = 0; r < 6; r++) g.dotc(cx, y + hpx - g.dp(12) - rowH * (r + 0.5f), 2.3f, r < lvl ? (i == 6 ? RED : WHITE) : OFF);
      Calendar dc = (Calendar) cal.clone(); dc.add(Calendar.DAY_OF_YEAR, i - 6);
      g.text(L[dc.get(Calendar.DAY_OF_WEEK) - 1], cx, y + hpx, 8, i == 6 ? RED : DIM, g.dot, CENTER);
    }
  }

  // ------------------------------------------------------------------ widgets
  static void drawSteps(Context c, G g) {
    int st = steps(c), goal = goal(c); float cx = g.w / 2f, cy = g.h / 2f, R = Math.min(g.w, g.h) / g.d / 2f - 14;
    g.ring(cx, cy, R, 44, st / (float) goal, 2.2f, RED);
    g.text("STEPS", cx, cy - g.dp(R * 0.42f), 9, DIM, g.dot, CENTER);
    g.cfit(nf(st), cx, cy + g.dp(2), R * 1.45f, 30, WHITE, g.dot, CENTER);
    g.text("/ " + nf(goal), cx, cy + g.dp(R * 0.62f), 10, DIM, g.dot, CENTER);
  }
  static void drawStepsWide(Context c, G g) {
    int st = steps(c), goal = goal(c); float cy = g.h / 2f, R = g.h / g.d / 2f - 14, cx = g.h / 2f;
    g.ring(cx, cy, R, 40, st / (float) goal, 2.1f, RED);
    g.text("GOAL", cx, cy - g.dp(R * 0.28f), 8, DIM, g.dot, CENTER);
    g.cfit(Math.round(100f * st / goal) + "%", cx, cy + g.dp(R * 0.12f), R * 1.2f, 20, WHITE, g.dot, CENTER);
    float x0 = g.h + g.dp(6), aw = g.w - x0 - g.dp(14);
    label(g, "STEPS TODAY", x0, g.dp(24));
    g.fit(nf(st), x0, g.dp(60), aw / g.d, 34, WHITE, g.dot, LEFT);
    g.text(String.format(Locale.US, "%.2f km  \u00B7  %d kcal", st * 0.00075, Math.round(st * 0.04)), x0, g.dp(80), 11, DIM, Typeface.DEFAULT, LEFT);
    weekBars(g, c, x0, g.dp(90), aw, g.h - g.dp(90) - g.dp(8), goal);
  }
  static void drawAlarm(Context c, G g) {
    long[] a = nextAlarm(c); float x = g.dp(16);
    label(g, "NEXT ALARM", x, g.dp(26));
    if (a == null) { g.text("No alarm", x, g.h * 0.55f, 18, WHITE, g.dot, LEFT); g.text("Open Habit & Walk to set", x, g.h * 0.55f + g.dp(24), 11, DIM, Typeface.DEFAULT, LEFT); return; }
    g.fit(clock(c, a[0]), x, g.h * 0.55f, g.w / g.d - 30, 42, WHITE, g.dot, LEFT);
    g.fit(Reminder.NAMES[(int) a[1]], x, g.h * 0.55f + g.dp(26), g.w / g.d - 30, 15, WHITE, Typeface.DEFAULT_BOLD, LEFT);
    g.text(in(a[0]), x, g.h - g.dp(16), 12, RED, g.dot, LEFT);
  }
  static void drawMood(G g, JSONObject wd) {
    JSONObject m = wd.optJSONObject("mood"); float x = g.dp(16); label(g, "MOOD", x, g.dp(26));
    if (m == null || m.optInt("score", 0) < 1) { g.text("No mood yet", x, g.h * 0.55f, 17, WHITE, g.dot, LEFT); g.text("Tap to log today", x, g.h * 0.55f + g.dp(22), 11, RED, Typeface.DEFAULT, LEFT); return; }
    g.text(m.optString("emoji", ""), x, g.h * 0.55f, 40, WHITE, Typeface.DEFAULT, LEFT);
    g.text(m.optString("label", ""), x + g.dp(58), g.h * 0.55f - g.dp(8), 15, WHITE, Typeface.DEFAULT_BOLD, LEFT);
    g.text(m.optBoolean("today") ? "TODAY" : "LAST LOGGED", x + g.dp(58), g.h * 0.55f + g.dp(8), 9, m.optBoolean("today") ? DIM : RED, g.dot, LEFT);
    moodWeek(g, m, x, g.h - g.dp(20), g.w - 2 * x);
  }
  static void moodWeek(G g, JSONObject m, float x, float y, float wpx) {
    JSONArray wk = m.optJSONArray("week"); int n = wk == null ? 0 : wk.length(); float step = wpx / 7;
    for (int i = 0; i < 7; i++) {
      int idx = i - (7 - n); int sc = idx >= 0 && wk != null ? wk.optInt(idx, 0) : 0;
      g.dotc(x + step * (i + 0.5f), y, 4f, sc >= 1 && sc <= 5 ? MOODC[sc - 1] : OFF);
    }
  }
  static void drawTasks(G g, JSONObject wd) {
    JSONObject t = wd.optJSONObject("task"), hb = wd.optJSONObject("habits"); float x = g.dp(16), lw = g.w - g.dp(110);
    label(g, "NEXT TASK", x, g.dp(26));
    String title = t == null ? "" : t.optString("title", "");
    if (title.isEmpty()) g.text("All clear", x, g.dp(64), 20, WHITE, g.dot, LEFT);
    else {
      float y = g.wrap(title, x, g.dp(56), lw, 17, WHITE, Typeface.DEFAULT_BOLD, 2);
      String due = t.optString("dueLabel", ""); if (!due.isEmpty()) g.text(due, x, y + g.dp(2), 12, t.optBoolean("overdue") ? RED : DIM, Typeface.DEFAULT, LEFT);
    }
    if (t != null) g.text(t.optInt("open", 0) + " open", x, g.h - g.dp(16), 10, DIM, g.dot, LEFT);
    float cx = g.w - g.dp(52), cy = g.h * 0.44f; int done = hb == null ? 0 : hb.optInt("done"), tot = hb == null ? 0 : hb.optInt("total");
    g.ring(cx, cy, 26, 24, tot == 0 ? 0 : done / (float) tot, 2f, RED);
    g.ctext(done + "/" + tot, cx, cy, 15, WHITE, g.dot, CENTER);
    g.text("HABITS", cx, cy + g.dp(46), 9, DIM, g.dot, CENTER);
  }
  static void drawFinance(G g, JSONObject wd) {
    JSONObject f = wd.optJSONObject("fin"); float x = g.dp(16); label(g, "THIS MONTH", x, g.dp(26));
    if (f == null) { g.text("No data yet", x, g.dp(66), 18, WHITE, g.dot, LEFT); g.text("Open My Apps Hub once", x, g.dp(88), 11, DIM, Typeface.DEFAULT, LEFT); return; }
    float lw = g.w * 0.56f / g.d - 16;
    money(g, inr(f.optDouble("month", 0)), x, g.dp(66), lw, 32, WHITE);
    g.text("Today \u20B9" + inr(f.optDouble("today", 0)), x, g.dp(88), 12, DIM, Typeface.DEFAULT, LEFT);
    g.text("IN \u20B9" + inr(f.optDouble("income", 0)) + "   OUT \u20B9" + inr(f.optDouble("expense", 0)), x, g.h - g.dp(16), 10, DIM, Typeface.DEFAULT, LEFT);
    float rx = g.w * 0.60f; double bal = f.optDouble("income", 0) - f.optDouble("expense", 0);
    g.text("BALANCE", rx, g.dp(26), 9, DIM, g.dot, LEFT);
    money(g, (bal < 0 ? "-" : "") + inr(Math.abs(bal)), rx, g.dp(52), g.w / g.d - rx / g.d - 14, 20, bal < 0 ? RED : GREEN);
    JSONObject gl = f.optJSONObject("goal");
    if (gl != null) {
      g.text(gl.optString("name", "Goal"), rx, g.dp(88), 11, WHITE, Typeface.DEFAULT, LEFT);
      g.bar(rx, g.h - g.dp(22), g.w - rx - g.dp(14), 14, gl.optInt("pct", 0) / 100f, 2.2f, RED);
      g.text(gl.optInt("pct", 0) + "%", g.w - g.dp(14), g.h - g.dp(34), 10, DIM, g.dot, RIGHT);
    }
  }
  static String hm(long ms) { long m = ms / 60000; return m < 60 ? m + "m" : (m / 60) + "h " + (m % 60) + "m"; }
  static void drawMind(Context c, G g) {
    float x = g.dp(16); int pk = MindStore.pickupsAll(c, System.currentTimeMillis()); long ms = MindStore.cachedScreen(c);
    label(g, "MIND", x, g.dp(26));
    g.fit(String.valueOf(pk), x, g.dp(66), 90, 34, WHITE, g.dot, LEFT);
    g.text("PICKUPS TODAY", x, g.dp(82), 8.5f, DIM, g.dot, LEFT);
    g.text(ms < 0 ? "Allow usage access" : "Screen " + hm(ms), x, g.dp(102), 12, ms < 0 ? RED : WHITE, Typeface.DEFAULT, LEFT);
    float ph = g.h * 0.20f; g.rect(g.dp(10), g.h - ph - g.dp(10), g.w - g.dp(20), ph, 14, RED);
    g.ctext("I HAVE AN URGE", g.w / 2f, g.h - ph / 2f - g.dp(10), 11, WHITE, g.dot, CENTER);
  }
  static void drawHub(Context c, G g, JSONObject wd) {
    float cw = g.w / 2f, ch = g.h / 3f, m = g.dp(5), tw = cw - 2 * m, th = ch - 2 * m, pad = g.dp(12); float[] tx = new float[6], ty = new float[6];
    for (int i = 0; i < 6; i++) { tx[i] = (i % 2) * cw + m; ty[i] = (i / 2) * ch + m; g.rect(tx[i], ty[i], tw, th, 16, TILE); }
    float inner = tw / g.d - 24;
    // 1 steps
    int st = steps(c), goal = goal(c);
    g.text("STEPS", tx[0] + pad, ty[0] + g.dp(20), 8.5f, DIM, g.dot, LEFT);
    g.fit(nf(st), tx[0] + pad, ty[0] + th * 0.62f, inner, 24, WHITE, g.dot, LEFT);
    g.bar(tx[0] + pad, ty[0] + th - g.dp(14), tw - 2 * pad, 12, st / (float) goal, 1.9f, RED);
    // 2 alarm
    long[] a = nextAlarm(c);
    g.text("NEXT ALARM", tx[1] + pad, ty[1] + g.dp(20), 8.5f, DIM, g.dot, LEFT);
    if (a == null) g.text("None", tx[1] + pad, ty[1] + th * 0.62f, 20, WHITE, g.dot, LEFT);
    else { g.fit(clock(c, a[0]), tx[1] + pad, ty[1] + th * 0.62f, inner, 24, WHITE, g.dot, LEFT); g.fit(Reminder.NAMES[(int) a[1]] + " \u00B7 " + in(a[0]), tx[1] + pad, ty[1] + th - g.dp(11), inner, 10, DIM, Typeface.DEFAULT, LEFT); }
    // 3 mood
    JSONObject md = wd.optJSONObject("mood");
    g.text("MOOD", tx[2] + pad, ty[2] + g.dp(20), 8.5f, DIM, g.dot, LEFT);
    if (md == null || md.optInt("score", 0) < 1) g.text("Tap to log", tx[2] + pad, ty[2] + th * 0.62f, 12, RED, Typeface.DEFAULT, LEFT);
    else { g.text(md.optString("emoji"), tx[2] + pad, ty[2] + th * 0.66f, 28, WHITE, Typeface.DEFAULT, LEFT); g.fit(md.optString("label"), tx[2] + pad + g.dp(40), ty[2] + th * 0.62f, inner - 40, 14, WHITE, Typeface.DEFAULT_BOLD, LEFT); }
    // 4 habits
    JSONObject hb = wd.optJSONObject("habits"); int done = hb == null ? 0 : hb.optInt("done"), tot = hb == null ? 0 : hb.optInt("total");
    g.text("HABITS TODAY", tx[3] + pad, ty[3] + g.dp(20), 8.5f, DIM, g.dot, LEFT);
    g.text(done + "/" + tot, tx[3] + pad, ty[3] + th * 0.62f, 26, WHITE, g.dot, LEFT);
    g.bar(tx[3] + pad, ty[3] + th - g.dp(14), tw - 2 * pad, 12, tot == 0 ? 0 : done / (float) tot, 1.9f, RED);
    // 5 next task
    JSONObject t = wd.optJSONObject("task");
    g.text("NEXT TASK", tx[4] + pad, ty[4] + g.dp(20), 8.5f, DIM, g.dot, LEFT);
    String title = t == null ? "" : t.optString("title", "");
    if (title.isEmpty()) g.text("All clear", tx[4] + pad, ty[4] + th * 0.62f, 16, WHITE, g.dot, LEFT);
    else { g.wrap(title, tx[4] + pad, ty[4] + g.dp(38), tw - 2 * pad, 12, WHITE, Typeface.DEFAULT_BOLD, 2); g.text(t.optString("dueLabel", ""), tx[4] + pad, ty[4] + th - g.dp(11), 10, t.optBoolean("overdue") ? RED : DIM, Typeface.DEFAULT, LEFT); }
    // 6 finance
    JSONObject f = wd.optJSONObject("fin");
    g.text("THIS MONTH", tx[5] + pad, ty[5] + g.dp(20), 8.5f, DIM, g.dot, LEFT);
    if (f == null) g.text("No data", tx[5] + pad, ty[5] + th * 0.62f, 16, WHITE, g.dot, LEFT);
    else { money(g, inr(f.optDouble("month", 0)), tx[5] + pad, ty[5] + th * 0.62f, inner, 22, WHITE); g.text("Today \u20B9" + inr(f.optDouble("today", 0)), tx[5] + pad, ty[5] + th - g.dp(11), 10, DIM, Typeface.DEFAULT, LEFT); }
  }
}
