package com.pms.myappshub;
import android.annotation.SuppressLint;
import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.media.*;
import android.net.Uri;
import android.os.*;
@SuppressLint("NewApi")
public class AlarmService extends Service {
  static final String STOP = "com.pms.myappshub.STOP", SNOOZE = "com.pms.myappshub.SNOOZE", OFFNIGHT = "com.pms.myappshub.OFFNIGHT";
  static final int NID = 200;
  MediaPlayer mp; Vibrator vib; Notification.Builder nb; String title = "", body = "", kind = "";
  Handler h = new Handler(Looper.getMainLooper());
  public IBinder onBind(Intent i) { return null; }
  PendingIntent act(String a) { return PendingIntent.getService(this, a.hashCode(), new Intent(this, AlarmService.class).setAction(a), PendingIntent.FLAG_IMMUTABLE); }
  public int onStartCommand(Intent in, int f, int s) {
    if (in == null) { stopSelf(); return START_NOT_STICKY; }
    String a = in.getAction();
    if (STOP.equals(a)) { end(); return START_NOT_STICKY; }
    if (OFFNIGHT.equals(a)) { SleepGuard.offTonight(this); end(); return START_NOT_STICKY; }
    if (SNOOZE.equals(a)) { if (in.hasExtra("title")) { title = in.getStringExtra("title"); body = in.getStringExtra("body"); } snooze(); end(); return START_NOT_STICKY; }
    title = in.getStringExtra("title"); body = in.getStringExtra("body"); kind = in.getStringExtra("kind"); if (kind == null) kind = "";
    try {
    NotificationManager nm = getSystemService(NotificationManager.class);
    NotificationChannel ch = new NotificationChannel("alarm", "Alarms", NotificationManager.IMPORTANCE_HIGH);
    ch.setSound(null, null); ch.enableVibration(false); nm.createNotificationChannel(ch);
    PendingIntent full = PendingIntent.getActivity(this, 1, new Intent(this, AlarmActivity.class).putExtra("title", title).putExtra("body", body).putExtra("kind", kind).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    nb = new Notification.Builder(this, "alarm").setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title).setContentText(body)
      .setCategory(Notification.CATEGORY_ALARM).setOngoing(true).setFullScreenIntent(full, true).setContentIntent(full)
      .addAction(0, kind.equals("sleep") ? "Off tonight" : "Snooze", act(kind.equals("sleep") ? OFFNIGHT : SNOOZE)).addAction(0, "Dismiss", act(STOP));
    Notification n = nb.build();
    if (Build.VERSION.SDK_INT >= 29) startForeground(NID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(NID, n);
    ring(); h.postDelayed(this::quiet, 60000);
    } catch (Exception e) { Reminder.log(this, "service error: " + e); Reminder.fallback(this, title, body); stopSelf(); }
    return START_NOT_STICKY;
  }
  void ring() {
    try {
      AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE); int mx = am.getStreamMaxVolume(AudioManager.STREAM_ALARM);
      if (am.getStreamVolume(AudioManager.STREAM_ALARM) < mx / 3) am.setStreamVolume(AudioManager.STREAM_ALARM, mx * 2 / 3, 0);
    } catch (Exception e) {}
    Uri[] tries = {RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)};
    boolean ok = false;
    for (Uri u : tries) {
      if (u == null) continue;
      try {
        MediaPlayer m = new MediaPlayer();
        m.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
        m.setDataSource(this, u); m.setLooping(true); m.prepare(); m.start(); mp = m; ok = true; break;
      } catch (Exception e) { Reminder.log(this, "sound failed: " + e); }
    }
    if (!ok) { beep(); Reminder.log(this, "using beep tone"); } else Reminder.log(this, "ringing with sound");
    vib = (Vibrator) getSystemService(VIBRATOR_SERVICE);
    if (vib != null) vib.vibrate(VibrationEffect.createWaveform(new long[]{0, 700, 500}, 0));
  }
  ToneGenerator tg;
  void beep() {
    try { tg = new ToneGenerator(AudioManager.STREAM_ALARM, 100); } catch (Exception e) { return; }
    h.post(new Runnable() { public void run() { if (tg == null) return; tg.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 900); h.postDelayed(this, 1400); } });
  }
  void release() {
    h.removeCallbacksAndMessages(null);
    try { if (mp != null) { mp.stop(); mp.release(); } } catch (Exception e) {}
    mp = null; if (vib != null) vib.cancel(); if (tg != null) { tg.release(); tg = null; }
  }
  void quiet() { // stop ringing after 60 s but keep the notification visible
    release(); stopForeground(STOP_FOREGROUND_DETACH); nb.setOngoing(false);
    getSystemService(NotificationManager.class).notify(NID, nb.build()); stopSelf();
  }
  void end() { release(); stopForeground(STOP_FOREGROUND_REMOVE); getSystemService(NotificationManager.class).cancel(NID); getSystemService(NotificationManager.class).cancel(300); stopSelf(); }
  void snooze() {
    Intent in = new Intent(this, Reminder.class).setAction(Reminder.SNZ).putExtra("title", title).putExtra("body", body);
    PendingIntent pi = PendingIntent.getBroadcast(this, 899, in, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    ((AlarmManager) getSystemService(ALARM_SERVICE)).setAlarmClock(new AlarmManager.AlarmClockInfo(System.currentTimeMillis() + 10 * 60000L, Reminder.open(this)), pi);
  }
  public void onDestroy() { release(); super.onDestroy(); }
}
