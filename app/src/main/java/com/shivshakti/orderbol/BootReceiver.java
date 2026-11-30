package com.shivshakti.orderbol;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

public class BootReceiver extends BroadcastReceiver {
  @Override public void onReceive(Context c, Intent in) {
    String key = c.getSharedPreferences("ob", Context.MODE_PRIVATE).getString("key", "");
    if (key.isEmpty()) return;
    Intent i = new Intent(c, OrderService.class);
    if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
  }
}
