package com.pms.myappshub;
import android.content.*;
public class StepStore {
  static SharedPreferences p(Context c) { return c.getSharedPreferences("steps", 0); }
  static String day() { return new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date()); }
  public static void onCounter(Context c, long v) {
    SharedPreferences sp = p(c); SharedPreferences.Editor e = sp.edit();
    if (!day().equals(sp.getString("day", ""))) e.putString("day", day()).putLong("base", v).putLong("carry", 0);
    else if (v < sp.getLong("base", 0)) e.putLong("carry", sp.getLong("carry", 0) + sp.getLong("last", 0) - sp.getLong("base", 0)).putLong("base", 0);
    e.putLong("last", v).apply();
  }
  public static int today(Context c) {
    SharedPreferences sp = p(c);
    if (!day().equals(sp.getString("day", ""))) return 0;
    return (int) (sp.getLong("carry", 0) + sp.getLong("last", 0) - sp.getLong("base", 0));
  }
}
