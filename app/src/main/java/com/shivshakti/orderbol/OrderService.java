package com.shivshakti.orderbol;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.PowerManager;
import android.speech.tts.TextToSpeech;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public class OrderService extends Service {
  static final String URL_ORDERS = "https://shiv-shakti-flower.hatchable.site/api/owner-orders";
  HandlerThread th; Handler h; TextToSpeech tts; PowerManager.WakeLock wl;
  boolean first = true;
  volatile boolean hindi = false;

  @Override public IBinder onBind(Intent i) { return null; }

  @Override public void onCreate() {
    super.onCreate();
    NotificationManager nm = getSystemService(NotificationManager.class);
    if (Build.VERSION.SDK_INT >= 26) {
      nm.createNotificationChannel(new NotificationChannel("run", "চালু আছে", NotificationManager.IMPORTANCE_LOW));
      nm.createNotificationChannel(new NotificationChannel("ord", "নতুন অর্ডার", NotificationManager.IMPORTANCE_HIGH));
    }
    Notification n = build("run", "অর্ডার বল চালু আছে", "নতুন অর্ডার এলে পড়ে শোনাবে");
    if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC); else startForeground(1, n);
    PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
    wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "orderbol:poll");
    wl.acquire();
    tts = new TextToSpeech(this, s -> {
      if (s != TextToSpeech.SUCCESS) return;
      int r = tts.setLanguage(new Locale("bn", "IN"));
      if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
        tts.setLanguage(new Locale("hi", "IN"));
        hindi = true;
      }
    });
    th = new HandlerThread("poll"); th.start(); h = new Handler(th.getLooper());
    h.post(this::poll);
  }

  @Override public int onStartCommand(Intent i, int f, int id) { return START_STICKY; }

  Notification build(String ch, String title, String text) {
    Notification.Builder b = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, ch) : new Notification.Builder(this);
    return b.setSmallIcon(android.R.drawable.ic_popup_reminder).setContentTitle(title).setContentText(text).build();
  }

  // Never speak phone numbers: drop any run of 5 or more digits.
  static String noPhone(String s) {
    return String.valueOf(s == null ? "" : s).replaceAll("[0-9০-৯+\\-\\s]{5,}", " ").trim();
  }

  void poll() {
    try {
      SharedPreferences p = getSharedPreferences("ob", MODE_PRIVATE);
      String key = p.getString("key", "");
      HttpURLConnection c = (HttpURLConnection) new URL(URL_ORDERS).openConnection();
      c.setRequestProperty("X-Owner-Key", key);
      c.setConnectTimeout(15000); c.setReadTimeout(15000);
      if (c.getResponseCode() == 200) {
        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
        StringBuilder sb = new StringBuilder(); String line;
        while ((line = r.readLine()) != null) sb.append(line);
        JSONArray a = new JSONArray(sb.toString());
        Set<String> seen = new HashSet<>(p.getStringSet("seen", new HashSet<>()));
        boolean fresh = seen.isEmpty() && first;
        for (int i = a.length() - 1; i >= 0; i--) {
          JSONObject o = a.getJSONObject(i);
          String id = o.optString("id");
          if (seen.contains(id)) continue;
          seen.add(id);
          if (fresh) continue;
          String name = noPhone(o.optString("customer_name"));
          String total = o.optString("total");
          String msg = hindi
            ? "नया ऑर्डर आया है। " + name + "। " + items(o.opt("items"), true) + " कुल " + total + " रुपये।"
            : "নতুন অর্ডার। " + name + "। " + items(o.opt("items"), false) + " মোট " + total + " টাকা।";
          String note = "নতুন অর্ডার • " + name + " • ₹" + total;
          getSystemService(NotificationManager.class).notify(id.hashCode(), build("ord", "নতুন অর্ডার", note));
          tts.speak(msg, TextToSpeech.QUEUE_ADD, null, id);
          tts.speak(msg, TextToSpeech.QUEUE_ADD, null, id + "b");
        }
        p.edit().putStringSet("seen", seen).apply();
        first = false;
      }
      c.disconnect();
    } catch (Exception e) { }
    h.postDelayed(this::poll, 20000);
  }

  String items(Object it, boolean hi) {
    try {
      JSONArray a = it instanceof JSONArray ? (JSONArray) it : new JSONArray(String.valueOf(it));
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < a.length(); i++) {
        JSONObject x = a.getJSONObject(i);
        String full = x.optString("name", x.optString("title"));
        String[] parts = full.split(" / ");
        String name = hi ? (parts.length > 1 ? parts[1] : parts[0]) : parts[0];
        String q = x.optString("qty", x.optString("quantity", "1"));
        sb.append(name).append(" ").append(q).append(hi ? " पीस। " : "টা। ");
      }
      return sb.toString();
    } catch (Exception e) { return ""; }
  }

  @Override public void onDestroy() {
    if (h != null) h.removeCallbacksAndMessages(null);
    if (th != null) th.quitSafely();
    if (tts != null) tts.shutdown();
    if (wl != null && wl.isHeld()) wl.release();
    super.onDestroy();
  }
}
