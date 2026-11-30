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
import android.speech.tts.UtteranceProgressListener;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public class OrderService extends Service {
  static final String URL_ORDERS = "https://shiv-shakti-flower.hatchable.site/api/owner-orders";
  HandlerThread th; Handler h; TextToSpeech bn, hi; PowerManager.WakeLock wl;
  boolean first = true;
  final Map<String, String> next = new HashMap<>();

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
    hi = new TextToSpeech(this, s -> { if (s == TextToSpeech.SUCCESS) hi.setLanguage(new Locale("hi", "IN")); });
    bn = new TextToSpeech(this, s -> {
      if (s != TextToSpeech.SUCCESS) return;
      bn.setLanguage(new Locale("bn", "IN"));
      bn.setOnUtteranceProgressListener(new UtteranceProgressListener() {
        @Override public void onStart(String id) {}
        @Override public void onError(String id) { done(id); }
        @Override public void onDone(String id) { done(id); }
      });
    });
    th = new HandlerThread("poll"); th.start(); h = new Handler(th.getLooper());
    h.post(this::poll);
  }

  // When a Bengali line finishes, speak its Hindi version.
  void done(String id) {
    String t;
    synchronized (next) { t = next.remove(id); }
    if (t != null && hi != null) hi.speak(t, TextToSpeech.QUEUE_ADD, null, id + "h");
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
          String bnMsg = "নতুন অর্ডার। " + name + "। " + items(o.opt("items"), false) + " মোট " + total + " টাকা।";
          String hiMsg = "नया ऑर्डर आया है। " + name + "। " + items(o.opt("items"), true) + " कुल " + total + " रुपये।";
          getSystemService(NotificationManager.class).notify(id.hashCode(), build("ord", "নতুন অর্ডার", "নতুন অর্ডার • " + name + " • ₹" + total));
          String u = id + "-" + System.currentTimeMillis();
          synchronized (next) { next.put(u, hiMsg); }
          bn.speak(bnMsg, TextToSpeech.QUEUE_ADD, null, u);
        }
        p.edit().putStringSet("seen", seen).apply();
        first = false;
      }
      c.disconnect();
    } catch (Exception e) { }
    h.postDelayed(this::poll, 20000);
  }

  String items(Object it, boolean hiLang) {
    try {
      JSONArray a = it instanceof JSONArray ? (JSONArray) it : new JSONArray(String.valueOf(it));
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < a.length(); i++) {
        JSONObject x = a.getJSONObject(i);
        String full = x.optString("name", x.optString("title"));
        String[] parts = full.split(" / ");
        String name = hiLang ? (parts.length > 1 ? parts[1] : parts[0]) : parts[0];
        String q = x.optString("qty", x.optString("quantity", "1"));
        sb.append(name).append(" ").append(q).append(hiLang ? " पीस। " : "টা। ");
      }
      return sb.toString();
    } catch (Exception e) { return ""; }
  }

  @Override public void onDestroy() {
    if (h != null) h.removeCallbacksAndMessages(null);
    if (th != null) th.quitSafely();
    if (bn != null) bn.shutdown();
    if (hi != null) hi.shutdown();
    if (wl != null && wl.isHeld()) wl.release();
    super.onDestroy();
  }
}
