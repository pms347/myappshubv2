package com.pms.myappshub;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import com.getcapacitor.BridgeActivity;
public class MainActivity extends BridgeActivity {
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
  }
}
