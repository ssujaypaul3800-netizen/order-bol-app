package com.shivshakti.orderbol;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {
  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    SharedPreferences p = getSharedPreferences("ob", MODE_PRIVATE);
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(40, 60, 40, 40);
    TextView t = new TextView(this);
    t.setTextSize(20);
    t.setText("শিব শক্তি ফ্লাওয়ার\nনতুন অর্ডার এলে বাংলায় পড়ে শোনাবে।\n\nদোকানের চাবি (owner key) লিখুন:");
    EditText k = new EditText(this);
    k.setText(p.getString("key", ""));
    Button start = new Button(this);
    start.setText("চালু করুন");
    Button stop = new Button(this);
    stop.setText("বন্ধ করুন");
    TextView st = new TextView(this);
    st.setTextSize(18);
    l.addView(t); l.addView(k); l.addView(start); l.addView(stop); l.addView(st);
    setContentView(l);
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    start.setOnClickListener(v -> {
      p.edit().putString("key", k.getText().toString().trim()).apply();
      Intent i = new Intent(this, OrderService.class);
      if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
      st.setText("✅ চালু হয়েছে। অ্যাপ বন্ধ করলেও কাজ করবে।");
    });
    stop.setOnClickListener(v -> {
      stopService(new Intent(this, OrderService.class));
      st.setText("⏹ বন্ধ করা হয়েছে।");
    });
  }
}
