package com.pms.myappshub;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
@SuppressLint("NewApi")
public class AlarmActivity extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    setShowWhenLocked(true); setTurnScreenOn(true); getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER); l.setPadding(60, 60, 60, 60); l.setBackgroundColor(Color.parseColor("#0d0d12"));
    l.addView(tv(getIntent().getStringExtra("title"), 30, true)); l.addView(tv(getIntent().getStringExtra("body"), 18, false));
    if ("sleep".equals(getIntent().getStringExtra("kind"))) {
      l.addView(btn("OK, I'm going to sleep", "#10b981", v -> { svc(AlarmService.STOP); finish(); }));
      l.addView(btn("Turn off for tonight", "#475569", v -> { svc(AlarmService.OFFNIGHT); finish(); }));
    } else {
    l.addView(btn("Start activity", "#10b981", v -> { svc(AlarmService.STOP); startActivity(getPackageManager().getLaunchIntentForPackage(getPackageName())); finish(); }));
    l.addView(btn("Snooze 10 min", "#6366f1", v -> { svc(AlarmService.SNOOZE); finish(); }));
    l.addView(btn("Dismiss", "#475569", v -> { svc(AlarmService.STOP); finish(); }));
    }
    setContentView(l);
  }
  TextView tv(String s, int sp, boolean bold) { TextView t = new TextView(this); t.setText(s); t.setTextColor(Color.WHITE); t.setTextSize(sp); t.setGravity(Gravity.CENTER); t.setPadding(0, 0, 0, 30); if (bold) t.setTypeface(null, Typeface.BOLD); return t; }
  Button btn(String s, String c, View.OnClickListener k) { Button b = new Button(this); b.setText(s); b.setTextColor(Color.WHITE); b.setBackgroundColor(Color.parseColor(c)); b.setOnClickListener(k); LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = 24; b.setLayoutParams(p); return b; }
  void svc(String a) { startService(new Intent(this, AlarmService.class).setAction(a).putExtra("title", getIntent().getStringExtra("title")).putExtra("body", getIntent().getStringExtra("body"))); }
}
