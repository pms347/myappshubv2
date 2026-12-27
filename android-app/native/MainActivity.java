package com.pms.myappshub;
import android.Manifest;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.BridgeActivity;
import java.util.ArrayList;
public class MainActivity extends BridgeActivity {
  ActivityResultLauncher<String[]> permLauncher;
  boolean dialogShowing = false;
  @Override public void onCreate(Bundle s) {
    registerPlugin(HabitNativePlugin.class);
    super.onCreate(s);
    View root = findViewById(android.R.id.content);
    root.setBackgroundColor(Color.parseColor("#0d0d12"));
    ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
      Insets b = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout() | WindowInsetsCompat.Type.ime());
      v.setPadding(b.left, b.top, b.right, b.bottom);
      return WindowInsetsCompat.CONSUMED;
    });
    WindowCompat.getInsetsController(getWindow(), root).setAppearanceLightStatusBars(false);
    ViewCompat.requestApplyInsets(root);
    handleOpen(getIntent());
    permLauncher = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), r -> { startServices(); setup(); });
  }
  @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); handleOpen(i); }
  void handleOpen(Intent i) {
    String id = i == null ? null : i.getStringExtra("open");
    if (id == null || id.isEmpty()) return;
    i.removeExtra("open"); tryOpen(id, 0);
  }
  // the hub page may still be loading, so keep trying for about 10 seconds
  void tryOpen(final String id, final int n) {
    new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
      try {
        getBridge().getWebView().evaluateJavascript("(window.__openApp&&window.__openApp('" + id + "'))?1:0", v -> { if (!"1".equals(v) && n < 14) tryOpen(id, n + 1); });
      } catch (Exception e) { if (n < 14) tryOpen(id, n + 1); }
    }, n == 0 ? 500 : 800);
  }
  @Override public void onResume() { super.onResume(); startServices(); setup(); }
  boolean granted(String p) { return ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED; }
  // Step counting and alarms are started by the app itself, so they never depend on the web page
  void startServices() {
    try { if (granted(Manifest.permission.ACTIVITY_RECOGNITION)) StepService.begin(this); } catch (Exception e) {}
    try { Reminder.armAll(this); Reminder.evArmAll(this); SleepGuard.ensure(this); } catch (Exception e) {}
  }
  // First launch: ask for every permission once, then the two special settings
  void setup() {
    if (dialogShowing) return;
    SharedPreferences p = getSharedPreferences("app", 0);
    if (!p.getBoolean("p_runtime", false)) {
      p.edit().putBoolean("p_runtime", true).apply();
      ArrayList<String> l = new ArrayList<>();
      String[] want = {Manifest.permission.ACTIVITY_RECOGNITION, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
      for (String w : want) if (!granted(w)) l.add(w);
      if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) l.add(Manifest.permission.POST_NOTIFICATIONS);
      if (!l.isEmpty()) { permLauncher.launch(l.toArray(new String[0])); return; }
    }
    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
    if (!p.getBoolean("p_batt", false) && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
      ask("Keep alarms and steps running", "Allow My Apps Hub to run in the background so alarms ring on time and your steps keep counting.", "p_batt",
        () -> startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName()))));
      return;
    }
    if (Build.VERSION.SDK_INT >= 34 && !p.getBoolean("p_fsi", false) && !getSystemService(NotificationManager.class).canUseFullScreenIntent()) {
      ask("Show alarms on the lock screen", "Turn on full-screen notifications for My Apps Hub so alarms can wake your screen.", "p_fsi",
        () -> startActivity(new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:" + getPackageName()))));
      return;
    }
    if (!p.getBoolean("p_usage", false) && !MindStore.hasUsage(this)) {
      ask("See your screen time", "Allow usage access so the app can show your screen time and pickups, and pause the apps you choose.", "p_usage",
        () -> startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)));
      return;
    }
    if (!p.getBoolean("p_overlay", false) && !Settings.canDrawOverlays(this)) {
      ask("Show the pause screen", "Allow display over other apps so the pause screen can appear on top of the apps you watch.", "p_overlay",
        () -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
    }
  }
  void ask(String title, String msg, String key, Runnable go) {
    dialogShowing = true;
    new AlertDialog.Builder(this).setTitle(title).setMessage(msg).setCancelable(false)
      .setPositiveButton("Allow", (d, w) -> { getSharedPreferences("app", 0).edit().putBoolean(key, true).apply(); dialogShowing = false; go.run(); })
      .setNegativeButton("Not now", (d, w) -> { getSharedPreferences("app", 0).edit().putBoolean(key, true).apply(); dialogShowing = false; setup(); }).show();
  }
}
