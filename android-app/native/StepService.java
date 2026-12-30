package com.pms.myappshub;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.*;
import android.os.*;
@SuppressLint("NewApi")
public class StepService extends Service implements SensorEventListener {
  long last = 0;
  static volatile boolean running = false;
  BroadcastReceiver scr; PauseGuard guard;
  public IBinder onBind(Intent i) { return null; }
  public static void begin(Context c) { Intent i = new Intent(c, StepService.class); if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i); }
  public int onStartCommand(Intent i, int f, int s) {
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("steps", "Step counting", NotificationManager.IMPORTANCE_LOW));
    Notification n = new Notification.Builder(this, "steps").setContentTitle("Habit Walk").setContentText("Counting your steps").setSmallIcon(android.R.drawable.ic_menu_directions).build();
    if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH); else startForeground(1, n);
    SensorManager sm = (SensorManager) getSystemService(SENSOR_SERVICE); sm.unregisterListener(this);
    Sensor sc = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER);
    if (sc != null) sm.registerListener(this, sc, SensorManager.SENSOR_DELAY_NORMAL);
    if (scr == null) {
      scr = new BroadcastReceiver() { public void onReceive(Context c, Intent i) { Widgets.refreshAll(c); SleepGuard.screenOn(c); if (Intent.ACTION_USER_PRESENT.equals(i.getAction())) MindStore.pickup(c); } };
      IntentFilter flt = new IntentFilter(Intent.ACTION_SCREEN_ON); flt.addAction(Intent.ACTION_USER_PRESENT);
      if (Build.VERSION.SDK_INT >= 33) registerReceiver(scr, flt, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(scr, flt);
    }
    running = true;
    if (guard == null) guard = new PauseGuard(this);
    guard.start();
    Widgets.refreshAll(this);
    return START_STICKY;
  }
  public void onSensorChanged(SensorEvent e) {
    StepStore.onCounter(this, (long) e.values[0]);
    long t = System.currentTimeMillis(); if (t - last > 30000) { last = t; Widgets.refreshAll(this); }
  }
  public void onAccuracyChanged(Sensor s, int a) {}
  @Override public void onDestroy() { running = false; if (guard != null) guard.stop(); if (scr != null) { try { unregisterReceiver(scr); } catch (Exception e) {} scr = null; } super.onDestroy(); }
}
