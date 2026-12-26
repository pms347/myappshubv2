package com.pms.myappshub;
import android.content.*;
import java.util.Calendar;
public class StepStore {
  static SharedPreferences p(Context c) { return c.getSharedPreferences("steps", 0); }
  static String day() { return new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(new java.util.Date()); }
  public static void onCounter(Context c, long v) {
    SharedPreferences sp = p(c); SharedPreferences.Editor e = sp.edit();
    String d = day(), pd = sp.getString("day", "");
    long base = sp.getLong("base", 0), carry = sp.getLong("carry", 0), last = sp.getLong("last", 0);
    if (!d.equals(pd)) {
      if (!pd.isEmpty()) e.putInt("h" + pd, (int) (carry + last - base)); // keep yesterday's final total
      base = v; carry = 0; e.putString("day", d).putLong("base", base).putLong("carry", 0).putInt("hl", 0);
    } else if (v < base) {
      carry = carry + last - base; base = 0; e.putLong("carry", carry).putLong("base", 0);
    }
    e.putLong("last", v);
    int tot = (int) (carry + v - base);
    if (Math.abs(tot - sp.getInt("hl", 0)) >= 15) e.putInt("h" + d, tot).putInt("hl", tot);
    e.apply();
  }
  public static int today(Context c) {
    SharedPreferences sp = p(c);
    if (!day().equals(sp.getString("day", ""))) return 0;
    return (int) (sp.getLong("carry", 0) + sp.getLong("last", 0) - sp.getLong("base", 0));
  }
  /** last 7 days, oldest first, today last */
  public static int[] week(Context c) {
    int[] w = new int[7]; SharedPreferences sp = p(c); Calendar cal = Calendar.getInstance();
    java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US);
    for (int i = 6; i >= 0; i--) { Calendar x = (Calendar) cal.clone(); x.add(Calendar.DAY_OF_YEAR, -i); w[6 - i] = i == 0 ? today(c) : sp.getInt("h" + f.format(x.getTime()), 0); }
    return w;
  }
}
