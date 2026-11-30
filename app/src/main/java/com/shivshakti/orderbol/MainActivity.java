package com.shivshakti.orderbol;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

public class MainActivity extends Activity {
  static final String API = "https://shiv-shakti-flower.hatchable.site/api/owner-orders";
  SharedPreferences p; LinearLayout list; TextView status;
  final Handler ui = new Handler(Looper.getMainLooper());
  boolean visible = false;

  @Override protected void onCreate(Bundle b) {
    super.onCreate(b);
    p = getSharedPreferences("ob", MODE_PRIVATE);
    if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
    if (p.getString("key", "").isEmpty()) showSetup(); else { startSvc(); showOrders(); }
  }

  void startSvc() {
    Intent i = new Intent(this, OrderService.class);
    if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
  }

  void showSetup() {
    LinearLayout l = new LinearLayout(this);
    l.setOrientation(LinearLayout.VERTICAL);
    l.setPadding(40, 60, 40, 40);
    TextView t = new TextView(this);
    t.setTextSize(20);
    t.setText("Shiv Shakti Flower\nদোকানের চাবি (owner key) লিখুন:");
    EditText k = new EditText(this);
    k.setText(p.getString("key", ""));
    Button go = new Button(this);
    go.setText("Start / চালু করুন");
    go.setOnClickListener(v -> {
      p.edit().putString("key", k.getText().toString().trim()).apply();
      startSvc(); showOrders();
    });
    l.addView(t); l.addView(k); l.addView(go);
    setContentView(l);
  }

  void showOrders() {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setBackgroundColor(Color.parseColor("#FFF8EE"));
    LinearLayout top = new LinearLayout(this);
    top.setPadding(24, 24, 24, 12);
    top.setOrientation(LinearLayout.HORIZONTAL);
    status = new TextView(this);
    status.setTextSize(16);
    status.setText("Orders / অর্ডার");
    status.setTypeface(null, Typeface.BOLD);
    status.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 1));
    Button ref = small("⟳ Refresh", "#E8590C");
    ref.setOnClickListener(v -> load());
    Button set = small("⚙ Key", "#777777");
    set.setOnClickListener(v -> showSetup());
    top.addView(status); top.addView(ref); top.addView(set);
    ScrollView sv = new ScrollView(this);
    list = new LinearLayout(this);
    list.setOrientation(LinearLayout.VERTICAL);
    list.setPadding(16, 8, 16, 40);
    sv.addView(list);
    root.addView(top);
    root.addView(sv, new LinearLayout.LayoutParams(-1, -1));
    setContentView(root);
    load();
  }

  Button small(String txt, String color) {
    Button b = new Button(this);
    b.setText(txt);
    b.setAllCaps(false);
    b.setTextColor(Color.WHITE);
    GradientDrawable g = new GradientDrawable(); g.setColor(Color.parseColor(color)); g.setCornerRadius(18);
    b.setBackground(g);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.setMargins(8, 4, 8, 4);
    b.setLayoutParams(lp);
    return b;
  }

  @Override protected void onResume() { super.onResume(); visible = true; tick(); }
  @Override protected void onPause() { super.onPause(); visible = false; }
  void tick() {
    if (!visible) return;
    if (list != null) load();
    ui.postDelayed(this::tick, 15000);
  }

  String http(String method, String body) throws Exception {
    HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
    c.setRequestMethod(method);
    c.setRequestProperty("X-Owner-Key", p.getString("key", ""));
    c.setConnectTimeout(15000); c.setReadTimeout(15000);
    if (body != null) {
      c.setDoOutput(true);
      c.setRequestProperty("Content-Type", "application/json");
      OutputStream o = c.getOutputStream(); o.write(body.getBytes("UTF-8")); o.close();
    }
    int code = c.getResponseCode();
    BufferedReader r = new BufferedReader(new InputStreamReader(code < 400 ? c.getInputStream() : c.getErrorStream(), "UTF-8"));
    StringBuilder sb = new StringBuilder(); String line;
    while ((line = r.readLine()) != null) sb.append(line);
    c.disconnect();
    if (code == 401) throw new Exception("ভুল চাবি / Wrong key");
    if (code == 409) throw new Exception("আগেই বদলানো হয়েছে / Already changed");
    if (code >= 400) throw new Exception("Error " + code);
    return sb.toString();
  }

  void load() {
    new Thread(() -> {
      try {
        JSONArray a = new JSONArray(http("GET", null));
        ui.post(() -> render(a));
      } catch (Exception e) {
        ui.post(() -> status.setText("⚠ " + e.getMessage()));
      }
    }).start();
  }

  void change(String id, String st) {
    new Thread(() -> {
      try {
        JSONObject b = new JSONObject(); b.put("id", id); b.put("status", st);
        http("POST", b.toString());
      } catch (Exception e) {
        ui.post(() -> status.setText("⚠ " + e.getMessage()));
      }
      load();
    }).start();
  }

  static String label(String s) {
    switch (s) {
      case "new": return "🆕 New / নতুন";
      case "packed": return "✅ Accepted / অ্যাকসেপ্ট";
      case "out_for_delivery": return "🛵 Out for delivery / ডেলিভারিতে";
      case "delivered": return "🎉 Delivered / পৌঁছে গেছে";
      case "cancelled": return "❌ Cancelled / বাতিল";
    }
    return s;
  }

  String time(String iso) {
    try {
      SimpleDateFormat in = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US);
      in.setTimeZone(TimeZone.getTimeZone("UTC"));
      Date d = in.parse(iso.substring(0, 19));
      SimpleDateFormat out = new SimpleDateFormat("d MMM, h:mm a", Locale.US);
      out.setTimeZone(TimeZone.getTimeZone("Asia/Kolkata"));
      return out.format(d);
    } catch (Exception e) { return ""; }
  }

  void render(JSONArray a) {
    list.removeAllViews();
    int fresh = 0;
    for (int i = 0; i < a.length(); i++) {
      JSONObject o = a.optJSONObject(i);
      if (o == null) continue;
      String st = o.optString("status");
      if ("new".equals(st)) fresh++;
      list.addView(card(o, st));
    }
    if (a.length() == 0) { TextView t = new TextView(this); t.setText("No orders yet / এখনও অর্ডার নেই"); t.setPadding(16, 40, 16, 16); list.addView(t); }
    status.setText("Orders / অর্ডার  •  New: " + fresh);
  }

  View card(JSONObject o, String st) {
    LinearLayout c = new LinearLayout(this);
    c.setOrientation(LinearLayout.VERTICAL);
    c.setPadding(28, 22, 28, 22);
    GradientDrawable g = new GradientDrawable();
    g.setColor(Color.WHITE); g.setCornerRadius(24);
    g.setStroke("new".equals(st) ? 6 : 2, Color.parseColor("new".equals(st) ? "#E8590C" : "#E0D6C8"));
    c.setBackground(g);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2); lp.setMargins(0, 10, 0, 10);
    c.setLayoutParams(lp);

    String id = o.optString("id");
    TextView head = new TextView(this);
    head.setTextSize(18); head.setTypeface(null, Typeface.BOLD);
    head.setText(o.optString("customer_name") + "   ₹" + o.optString("total"));
    c.addView(head);
    TextView sub = new TextView(this);
    sub.setText(label(st) + "   •   " + time(o.optString("created_at")));
    c.addView(sub);

    StringBuilder items = new StringBuilder();
    try {
      Object it = o.opt("items");
      JSONArray ia = it instanceof JSONArray ? (JSONArray) it : new JSONArray(String.valueOf(it));
      for (int i = 0; i < ia.length(); i++) {
        JSONObject x = ia.getJSONObject(i);
        items.append("• ").append(x.optString("name")).append("  × ").append(x.optString("qty")).append("   ₹").append(x.optString("price")).append("\n");
      }
    } catch (Exception e) { }
    TextView it = new TextView(this);
    it.setTextSize(16); it.setPadding(0, 10, 0, 6);
    it.setText(items.toString().trim());
    c.addView(it);

    String pm = o.optString("pay_method");
    TextView info = new TextView(this);
    info.setText(("upi".equals(pm) ? "💳 UPI" : "wallet".equals(pm) ? "👛 Wallet" : "💵 Cash on delivery")
      + (o.isNull("distance_km") ? "" : "   🛵 " + o.optString("distance_km") + " km • ₹" + o.optString("delivery_pay"))
      + "\n🏠 " + o.optString("address"));
    c.addView(info);

    LinearLayout row1 = new LinearLayout(this);
    String phone = o.optString("phone");
    Button call = small("📞 Call", "#2B8A3E");
    call.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone))));
    row1.addView(call);
    if (!o.isNull("lat")) {
      String lat = o.optString("lat"), lng = o.optString("lng");
      Button map = small("📍 Map", "#1971C2");
      map.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/dir/?api=1&destination=" + lat + "," + lng))));
      row1.addView(map);
    }
    c.addView(row1);

    LinearLayout row2 = new LinearLayout(this);
    if ("new".equals(st)) {
      Button ac = small("✅ Accept / অ্যাকসেপ্ট", "#E8590C");
      ac.setOnClickListener(v -> change(id, "packed"));
      row2.addView(ac);
    }
    if ("packed".equals(st)) {
      Button out = small("🛵 Out for delivery", "#E8590C");
      out.setOnClickListener(v -> change(id, "out_for_delivery"));
      row2.addView(out);
    }
    if ("out_for_delivery".equals(st) || "packed".equals(st)) {
      Button dl = small("🎉 Delivered", "#2B8A3E");
      dl.setOnClickListener(v -> change(id, "delivered"));
      row2.addView(dl);
    }
    if ("new".equals(st) || "packed".equals(st)) {
      Button rj = small("❌ Reject / বাতিল", "#C92A2A");
      rj.setOnClickListener(v -> new AlertDialog.Builder(this)
        .setMessage("Cancel this order? / অর্ডারটা বাতিল করবেন?")
        .setPositiveButton("Yes / হ্যাঁ", (d, w) -> change(id, "cancelled"))
        .setNegativeButton("No / না", null).show());
      row2.addView(rj);
    }
    if (row2.getChildCount() > 0) c.addView(row2);
    return c;
  }
}
