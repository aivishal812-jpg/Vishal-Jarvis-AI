package com.myraa.mobile;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.BatteryManager;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Context-Aware Proactive Brain ("Proactive Jarvis").
 * Observes battery drops and headset/Bluetooth audio connections while active, and builds
 * smart situational digests combining urgent notifications, open reminders, and Vault items—
 * with strict anti-spam cooldowns.
 */
final class ProactiveMonitor {
  interface Listener {
    void onProactiveEvent(JSONObject payload);
  }

  private static final long HEADSET_COOLDOWN_MS = 12 * 60_000L;
  private static final int LOW_BATTERY_THRESHOLD = 15;
  private static final int BATTERY_RESET_THRESHOLD = 25;

  private final Context app;
  private final Listener listener;
  private boolean registered;
  private boolean lowBatteryNotified;
  private long lastHeadsetAlertAt;
  private boolean lastPluggedState;

  private final BroadcastReceiver receiver = new BroadcastReceiver() {
    @Override public void onReceive(Context context, Intent intent) {
      if (intent == null || !JarvisPrefs.proactiveMode(app)) return;
      String action = intent.getAction();
      if (Intent.ACTION_BATTERY_CHANGED.equals(action)) {
        handleBattery(intent);
      } else if (Intent.ACTION_HEADSET_PLUG.equals(action)) {
        int state = intent.getIntExtra("state", -1);
        if (state == 1 && !lastPluggedState) {
          lastPluggedState = true;
          emitHeadsetGreeting("wired");
        } else if (state == 0) {
          lastPluggedState = false;
        }
      } else if (BluetoothDevice.ACTION_ACL_CONNECTED.equals(action)) {
        emitHeadsetGreeting("bluetooth");
      }
    }
  };

  ProactiveMonitor(Context context, Listener listener) {
    this.app = context.getApplicationContext();
    this.listener = listener;
  }

  void start() {
    if (registered) return;
    IntentFilter filter = new IntentFilter();
    filter.addAction(Intent.ACTION_BATTERY_CHANGED);
    filter.addAction(Intent.ACTION_HEADSET_PLUG);
    filter.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
    try {
      if (Build.VERSION.SDK_INT >= 33) {
        app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
      } else {
        app.registerReceiver(receiver, filter);
      }
      registered = true;
    } catch (RuntimeException ignored) {}
  }

  void stop() {
    if (!registered) return;
    try { app.unregisterReceiver(receiver); } catch (RuntimeException ignored) {}
    registered = false;
  }

  private void handleBattery(Intent intent) {
    int level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
    int scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
    int status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
    if (level < 0 || scale <= 0) return;
    int pct = Math.round(level * 100f / scale);
    boolean charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL;
    if (charging || pct >= BATTERY_RESET_THRESHOLD) {
      lowBatteryNotified = false;
      return;
    }
    if (pct <= LOW_BATTERY_THRESHOLD && !lowBatteryNotified) {
      lowBatteryNotified = true;
      boolean bn = JarvisPrefs.get(app).getString("language", "bn-IN").startsWith("bn");
      String msg = bn
        ? ("ব্যাটারি মাত্র " + pct + "% বাকি আছে। ব্যাটারি সেভার অন করবে নাকি?")
        : ("Battery is down to " + pct + "%. Want to open Battery Saver?");
      emit("low_battery", bn ? "ব্যাটারি অ্যালার্ট" : "Low Battery", msg, "battery", bn ? "ব্যাটারি সেভার" : "Battery Saver", pct);
    }
  }

  private void emitHeadsetGreeting(String source) {
    long now = System.currentTimeMillis();
    if (now - lastHeadsetAlertAt < HEADSET_COOLDOWN_MS) return;
    lastHeadsetAlertAt = now;
    boolean bn = JarvisPrefs.get(app).getString("language", "bn-IN").startsWith("bn");
    int urgentCount = JarvisNotificationListener.urgentRecent(5).length();
    int dueReminders = countUpcomingReminders(app);
    String msg;
    if (urgentCount > 0) {
      msg = bn
        ? ("অডিও কানেক্ট হয়েছে। " + urgentCount + "টি জরুরি মেসেজ আছে—শোনাবো নাকি গান চালাবো?")
        : ("Audio connected. You have " + urgentCount + " priority message(s)—want a quick recap or music?");
    } else if (dueReminders > 0) {
      msg = bn
        ? ("অডিও কানেক্ট হয়েছে। আজ " + dueReminders + "টি রিমাইন্ডার আছে—শুনবে নাকি Spotify চালাবো?")
        : ("Audio connected. You have " + dueReminders + " reminder(s) today—read them or play music?");
    } else {
      msg = bn
        ? "অডিও কানেক্ট হয়েছে! Spotify-এ গান চালাবো নাকি কোনো কাজ আছে?"
        : "Audio connected! Want to play music on Spotify or check your updates?";
    }
    emit("headset_connected",
      bn ? ("bluetooth".equals(source) ? "ব্লুটুথ অডিও কানেক্টেড" : "হেডফোন কানেক্টেড") : "Audio Connected",
      msg,
      urgentCount > 0 ? "read_notifications" : "play_music",
      bn ? (urgentCount > 0 ? "মেসেজ শোনো" : "গান চালাও") : (urgentCount > 0 ? "Read Urgent" : "Play Music"),
      urgentCount);
  }

  private void emit(String kind, String title, String message, String ctaAction, String ctaLabel, int metric) {
    if (listener == null) return;
    JSONObject payload = new JSONObject();
    try {
      payload.put("type", "proactive-alert")
        .put("kind", kind)
        .put("title", title)
        .put("message", message)
        .put("ctaAction", ctaAction)
        .put("ctaLabel", ctaLabel)
        .put("metric", metric)
        .put("at", System.currentTimeMillis());
      listener.onProactiveEvent(payload);
    } catch (Exception ignored) {}
  }

  private static int countUpcomingReminders(Context c) {
    JSONArray list = ReminderStore.all(c);
    long end = System.currentTimeMillis() + 86_400_000L;
    int count = 0;
    for (int i = 0; i < list.length(); i++) {
      JSONObject r = list.optJSONObject(i);
      if (r != null && r.optLong("at") <= end) count++;
    }
    return count;
  }

  /** Builds a real-time proactive situational report (battery, urgent notifications, reminders, open vault promises/study). */
  static JSONObject buildSituationalDigest(Context c) {
    JSONObject out = new JSONObject();
    StringBuilder sb = new StringBuilder();
    try {
      boolean enabled = JarvisPrefs.proactiveMode(c);
      out.put("proactiveMode", enabled);
      Intent bat = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
      int pct = -1;
      boolean charging = false;
      if (bat != null) {
        int lvl = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int sc = bat.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        int st = bat.getIntExtra(BatteryManager.EXTRA_STATUS, 0);
        if (lvl >= 0 && sc > 0) pct = Math.round(lvl * 100f / sc);
        charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL;
      }
      out.put("batteryPercent", pct).put("charging", charging);
      if (pct >= 0) sb.append("Battery ").append(pct).append("%").append(charging ? " (charging)" : "").append(". ");

      JSONArray urgent = JarvisNotificationListener.urgentRecent(5);
      out.put("urgentNotifications", urgent);
      if (urgent.length() > 0) {
        sb.append(urgent.length()).append(" urgent message(s): ");
        for (int i = 0; i < Math.min(urgent.length(), 3); i++) {
          JSONObject u = urgent.getJSONObject(i);
          sb.append(u.optString("title")).append(" on ").append(u.optString("app")).append(" (").append(u.optString("text")).append("); ");
        }
      } else {
        sb.append("No urgent missed messages. ");
      }

      int dueRem = countUpcomingReminders(c);
      out.put("upcomingReminders", dueRem);
      if (dueRem > 0) sb.append(dueRem).append(" reminder(s) due within 24h. ");

      JSONObject openPromises = KnowledgeVaultStore.query(c, "", "promises", "", "open");
      JSONObject openStudy = KnowledgeVaultStore.query(c, "", "study", "", "open");
      out.put("openPromises", openPromises.optInt("count", 0));
      out.put("openStudyItems", openStudy.optInt("count", 0));
      if (openPromises.optInt("count", 0) > 0) sb.append(openPromises.optInt("count")).append(" open promise(s) in Vault. ");
      if (openStudy.optInt("count", 0) > 0) sb.append(openStudy.optInt("count")).append(" open study item(s) in Vault. ");
      out.put("summary", sb.toString().trim());
    } catch (Exception ignored) {}
    return out;
  }
}
