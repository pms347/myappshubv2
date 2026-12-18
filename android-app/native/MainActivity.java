package com.pms.myappshub;
import android.os.Bundle;
import com.getcapacitor.BridgeActivity;
public class MainActivity extends BridgeActivity {
  @Override public void onCreate(Bundle s) { registerPlugin(HabitNativePlugin.class); super.onCreate(s); }
}
