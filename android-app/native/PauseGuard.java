package com.pms.myappshub;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.Map;

/** Shows a "pause" screen over apps you chose to watch, so opening them takes a moment of thought. Runs inside StepService. */
public class PauseGuard {
  static final String PHRASE = "I choose to continue";
  final Context c; final Handler h = new Handler(Looper.getMainLooper());
  static volatile String dbgFg = ""; static volatile long dbgTick = 0; static volatile int dbgShown = 0;
  String lastFg = ""; View overlay; Runnable counter; int left = 0;
  PauseGuard(Context c) { this.c = c; }
  final Runnable tick = new Runnable() { public void run() { try { step(); } catch (Exception e) { Reminder.log(c, "pause guard: " + e); } h.postDelayed(this, 1500); } };
  void start() { h.removeCallbacks(tick); h.post(tick); }
  void stop() { h.removeCallbacks(tick); hide(); }

  void step() {
    SharedPreferences p = MindStore.p(c);
    if (!p.getBoolean("pauseOn", false) || !MindStore.hasUsage(c) || !MindStore.canOverlay(c)) { hide(); return; }
    if (!((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive()) { hide(); lastFg = ""; return; }
    String f = foreground(); if (f != null) lastFg = f;
    dbgFg = lastFg; dbgTick = System.currentTimeMillis();
    boolean needPause = MindStore.watch(c).contains(lastFg) && System.currentTimeMillis() > p.getLong("au_" + lastFg, 0);
    if (needPause && overlay == null) show(lastFg); else if (!needPause && overlay != null) hide();
  }
  String foreground() {
    UsageStatsManager u = (UsageStatsManager) c.getSystemService(Context.USAGE_STATS_SERVICE); long now = System.currentTimeMillis();
    UsageEvents ev = u.queryEvents(now - 4000, now + 1000); UsageEvents.Event e = new UsageEvents.Event(); String f = null;
    while (ev.hasNextEvent()) { ev.getNextEvent(e); if (e.getEventType() == UsageEvents.Event.MOVE_TO_FOREGROUND) f = e.getPackageName(); }
    return f;
  }
  static TextView tv(Context c, String s, float sp, boolean bold, float d) {
    TextView t = new TextView(c); t.setText(s); t.setTextColor(Color.WHITE); t.setTextSize(sp); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, (int) (14 * d));
    if (bold) t.setTypeface(null, android.graphics.Typeface.BOLD); return t;
  }
  static Button btn(Context c, String s, String color, float d) {
    Button b = new Button(c); b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundColor(Color.parseColor(color));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.topMargin = (int) (12 * d); b.setLayoutParams(lp); return b;
  }
  void show(final String pkg) {
    hide(); final SharedPreferences p = MindStore.p(c); final float d = c.getResources().getDisplayMetrics().density;
    final int secs = p.getInt("pauseSec", 10), allowMin = p.getInt("allowMin", 5);
    long social = 0, appMs = 0;
    try { MindStore.Day dd = MindStore.stats(c, 1).get(MindStore.day(System.currentTimeMillis())); if (dd != null) { social = MindStore.sum(dd.ms, MindStore.watch(c)); Long a = dd.ms.get(pkg); appMs = a == null ? 0 : a; } } catch (Exception e) {}
    final boolean strict = p.getBoolean("strict", true) && social >= p.getInt("limitSocial", 45) * 60000L;
    String label = pkg; try { label = c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)).toString(); } catch (Exception e) {}
    LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setBackgroundColor(Color.parseColor("#0d0d12"));
    int pad = (int) (28 * d); l.setPadding(pad, pad, pad, pad);
    l.addView(tv(c, "Pause", 30, true, d)); l.addView(tv(c, "You opened " + label, 18, false, d));
    l.addView(tv(c, "Watched apps today: " + (social / 60000) + " min \u00B7 " + label + ": " + (appMs / 60000) + " min \u00B7 Pickups: " + MindStore.pickupsAll(c, System.currentTimeMillis()) + (strict ? "\nYou are past your daily limit." : ""), 14, false, d));
    final TextView count = tv(c, "", 44, true, d); l.addView(count);
    final EditText et = new EditText(c); et.setTextColor(Color.WHITE); et.setHintTextColor(Color.GRAY); et.setHint(PHRASE); et.setSingleLine(true);
    if (strict) l.addView(et);
    final Button go = btn(c, "Go back", "#10b981", d), cont = btn(c, "", "#475569", d); l.addView(go); l.addView(cont);
    go.setOnClickListener(v -> { hide(); c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); });
    cont.setOnClickListener(v -> { if (!cont.isEnabled()) return; p.edit().putLong("au_" + pkg, System.currentTimeMillis() + allowMin * 60000L).apply(); hide(); });
    left = secs;
    counter = new Runnable() { public void run() {
      if (overlay == null) return;
      boolean typed = !strict || PHRASE.equalsIgnoreCase(et.getText().toString().trim());
      count.setText(left > 0 ? String.valueOf(left) : "\u2713"); cont.setEnabled(left <= 0 && typed);
      cont.setText(left > 0 ? "Wait " + left + "s..." : (typed ? "Continue for " + allowMin + " min" : "Type the phrase above to continue")); cont.setAlpha(cont.isEnabled() ? 1f : 0.5f);
      if (left > 0) left--; h.postDelayed(this, 1000);
    } };
    WindowManager.LayoutParams lp = new WindowManager.LayoutParams(-1, -1, Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE, WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.OPAQUE);
    lp.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
    ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).addView(l, lp); overlay = l; h.post(counter);
    dbgShown++; Reminder.log(c, "pause screen for " + pkg);
  }
  void hide() {
    if (counter != null) h.removeCallbacks(counter);
    if (overlay != null) { try { ((WindowManager) c.getSystemService(Context.WINDOW_SERVICE)).removeView(overlay); } catch (Exception e) {} overlay = null; }
  }
}
