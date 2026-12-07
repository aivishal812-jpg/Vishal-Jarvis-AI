package com.myraa.mobile;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Jarvis Pro device actions: reminders, notes, notifications, calendar, weather, daily briefing, find-my-phone. */
final class ProActions {
  interface Finisher { void finish(String id, String status, String message, JSONObject data); }
  static final int CALENDAR_REQUEST = 94;
  static final String[] ACTIONS = { "set_reminder", "list_reminders", "cancel_reminder", "save_note", "list_notes", "delete_note",
    "read_notifications", "clear_notifications", "read_calendar", "get_weather", "daily_briefing", "ring_phone", "open_jarvis_settings",
    "set_busy_mode", "reply_notification", "research_knowledge", "read_screen",
    "screen_action", "open_canvas", "vault_save", "vault_query", "vault_update", "proactive_control" };
  private final Activity activity;
  private final Finisher done;
  private final ExecutorService network = Executors.newSingleThreadExecutor();
  private final Handler main = new Handler(Looper.getMainLooper());
  private Ringtone ringing;

  ProActions(Activity activity, Finisher done) { this.activity = activity; this.done = done; }

  static boolean supports(String action) { for (String a : ACTIONS) if (a.equals(action)) return true; return false; }

  void handle(String id, String action, JSONObject args) throws Exception {
    switch (action) {
      case "set_reminder": setReminder(id, args); break;
      case "list_reminders": listReminders(id); break;
      case "cancel_reminder": cancelReminder(id, args); break;
      case "save_note": { JSONObject note = NoteStore.add(activity, args.optString("text")); done.finish(id, "saved", "Noted: \"" + note.optString("text") + "\"", note); break; }
      case "list_notes": listNotes(id); break;
      case "delete_note": {
        boolean removed = NoteStore.remove(activity, args.optString("noteId"));
        done.finish(id, removed ? "deleted" : "not_found", removed ? "Note deleted." : "No note with that id. Ask me to list notes first.", null); break;
      }
      case "read_notifications": readNotifications(id, args); break;
      case "clear_notifications": {
        if (!JarvisNotificationListener.enabled(activity)) { notificationAccess(id); break; }
        int n = JarvisNotificationListener.dismissAll();
        done.finish(id, n < 0 ? "failed" : "cleared", n < 0 ? "Android did not let me clear notifications right now." : "Cleared the notifications that could be dismissed.", null); break;
      }
      case "read_calendar": readCalendar(id, args); break;
      case "get_weather": weather(id, args.optString("city")); break;
      case "daily_briefing": briefing(id, args.optString("city")); break;
      case "ring_phone": ring(id); break;
      case "open_jarvis_settings": activity.startActivity(new Intent(activity, ProSettingsActivity.class)); done.finish(id, "opened", "Opened Jarvis Pro settings.", null); break;
      case "set_busy_mode": setBusyMode(id, args); break;
      case "reply_notification": replyNotification(id, args); break;
      case "research_knowledge": researchKnowledge(id, args); break;
      case "read_screen": readScreen(id, args); break;
      case "screen_action": screenAction(id, args); break;
      case "open_canvas": openCanvas(id, args); break;
      case "vault_save": vaultSave(id, args); break;
      case "vault_query": vaultQuery(id, args); break;
      case "vault_update": vaultUpdate(id, args); break;
      case "proactive_control": proactiveControl(id, args); break;
      default: done.finish(id, "unsupported", "That Pro action is unavailable.", null);
    }
  }

  private void screenAction(String id, JSONObject args) {
    JSONObject res = MessageAutomationService.executeScreenAction(args);
    String st = res.optString("status", res.optBoolean("ok") ? "done" : "failed");
    String msg = res.optString("message", "Screen action completed.");
    done.finish(id, st, msg, res.optJSONObject("data") != null ? res.optJSONObject("data") : res);
  }

  private void openCanvas(String id, JSONObject args) throws Exception {
    String kind = args.optString("kind", "code").trim().toLowerCase(Locale.ROOT);
    if (!java.util.Arrays.asList("code", "html", "flashcards", "quiz", "chart").contains(kind)) kind = "code";
    String title = args.optString("title", "").trim();
    if (title.isEmpty()) {
      title = "html".equals(kind) ? "Live Web Preview"
        : "flashcards".equals(kind) ? "Study Flashcards"
        : "quiz".equals(kind) ? "Interactive Quiz"
        : "chart".equals(kind) ? "Visual Chart"
        : "Code Lab";
    }
    String language = args.optString("language", "html".equals(kind) ? "html" : "text").trim();
    String content = args.optString("content", args.optString("text", "")).trim();
    String itemsRaw = args.optString("items", "").trim();
    JSONArray itemsArr = null;
    if (!itemsRaw.isEmpty()) {
      try { itemsArr = new JSONArray(itemsRaw); } catch (Exception ignored) {}
    } else if (args.optJSONArray("items") != null) {
      itemsArr = args.optJSONArray("items");
    }
    if (("code".equals(kind) || "html".equals(kind)) && content.isEmpty()) {
      done.finish(id, "invalid", "Canvas-এ দেখানোর জন্য কোড বা HTML কনটেন্ট দাও।", null);
      return;
    }
    if (("flashcards".equals(kind) || "quiz".equals(kind) || "chart".equals(kind)) && (itemsArr == null || itemsArr.length() == 0)) {
      done.finish(id, "invalid", "Canvas-এ দেখানোর জন্য আইটেম লিস্ট (items JSON array) দাও।", null);
      return;
    }
    if (content.length() > 24000) content = content.substring(0, 24000);
    JSONObject payload = new JSONObject()
      .put("kind", kind)
      .put("title", title)
      .put("language", language)
      .put("content", content);
    if (itemsArr != null) payload.put("items", itemsArr);
    done.finish(id, "canvas_opened", "Jarvis Canvas-এ “" + title + "” খুলে দিয়েছি।", payload);
  }

  private void vaultSave(String id, JSONObject args) throws Exception {
    try {
      JSONObject rec = KnowledgeVaultStore.save(activity, args);
      String msg = "ভল্টে সেভ করেছি: " + rec.optString("title");
      if (rec.has("amount")) msg += " (₹" + Math.round(rec.optDouble("amount")) + ")";
      done.finish(id, "vault_saved", msg, rec);
    } catch (IllegalArgumentException bad) {
      done.finish(id, "rejected", bad.getMessage(), null);
    }
  }

  private void vaultQuery(String id, JSONObject args) throws Exception {
    JSONObject res = KnowledgeVaultStore.query(
      activity,
      args.optString("query", args.optString("text", "")),
      args.optString("category", ""),
      args.optString("person", args.optString("recipient", "")),
      args.optString("status", "")
    );
    done.finish(id, "info", res.optString("summary", "ভল্ট চেক করেছি।"), res);
  }

  private void vaultUpdate(String id, JSONObject args) {
    String vid = args.optString("vaultId", args.optString("noteId", "")).trim();
    if (vid.isEmpty()) {
      done.finish(id, "invalid", "কোন ভল্ট রেকর্ডের id আপডেট বা ডিলিট করতে হবে বলো।", null);
      return;
    }
    if (args.optBoolean("delete", false)) {
      boolean removed = KnowledgeVaultStore.remove(activity, vid);
      done.finish(id, removed ? "vault_updated" : "not_found", removed ? "ভল্ট থেকে মুছে দিয়েছি।" : "ওই id-র কোনো ভল্ট রেকর্ড পাওয়া যায়নি।", null);
      return;
    }
    String st = args.optString("status", "done");
    boolean ok = KnowledgeVaultStore.updateStatus(activity, vid, st);
    done.finish(id, ok ? "vault_updated" : "not_found", ok ? ("ভল্ট রেকর্ড " + st + " মার্ক করেছি।") : "ওই id-র কোনো ভল্ট রেকর্ড পাওয়া যায়নি।", null);
  }

  private void proactiveControl(String id, JSONObject args) throws Exception {
    String mode = args.optString("mode", args.has("enabled") ? "toggle" : "status").trim().toLowerCase(Locale.ROOT);
    if ("toggle".equals(mode) || args.has("enabled")) {
      boolean on = args.optBoolean("enabled", true);
      JarvisPrefs.get(activity).edit().putBoolean(JarvisPrefs.PROACTIVE_MODE, on).apply();
      JSONObject data = new JSONObject().put("proactiveMode", on);
      done.finish(id, "proactive_changed", on ? "প্রো-অ্যাক্টিভ জার্ভিস মোড চালু করেছি।" : "প্রো-অ্যাক্টিভ জার্ভিস মোড বন্ধ করেছি।", data);
      return;
    }
    JSONObject digest = ProactiveMonitor.buildSituationalDigest(activity);
    done.finish(id, "info", digest.optString("summary", "সবকিছু স্বাভাবিক আছে।"), digest);
  }

  private void researchKnowledge(String id, JSONObject args) {
    String query = args.optString("query", args.optString("text", "")).trim();
    if (query.isEmpty()) {
      done.finish(id, "invalid", "What topic, person, news or calculation should I look up?", null);
      return;
    }
    network.execute(() -> {
      JSONObject data = KnowledgeClient.research(query);
      String summary = data.optString("summary", "Research completed.");
      main.post(() -> done.finish(id, "info", summary, data));
    });
  }

  private void readScreen(String id, JSONObject args) {
    String url = args.optString("url", "").trim();
    if (!url.isEmpty()) {
      network.execute(() -> {
        JSONObject page = KnowledgeClient.readWebpage(url);
        main.post(() -> {
          if (!page.optBoolean("ok")) {
            done.finish(id, "failed", page.optString("error", "Could not read that webpage."), page);
          } else {
            done.finish(id, "info", "Webpage (" + page.optString("title") + "): " + page.optString("text"), page);
          }
        });
      });
      return;
    }
    JSONObject screen = MessageAutomationService.readScreenText();
    if ("permission_required".equals(screen.optString("status"))) {
      done.finish(id, "permission_required", screen.optString("message", "Enable Accessibility for Vishal Jarvis so it can read your screen."), screen);
      return;
    }
    final boolean hasText = screen.optBoolean("ok") && !screen.optString("text", "").trim().isEmpty();
    final boolean fromCache = screen.optBoolean("fromCache", false);
    final String appLabel = !screen.optString("appName", "").isEmpty()
        ? screen.optString("appName")
        : screen.optString("packageName", "Current screen");
    final String text = screen.optString("text", "").trim();

    // On Android 11+ (API 30+), also capture a fast visual JPEG screenshot when another app is visible
    // (or when accessibility text is sparse/empty) so Gemini Live can literally see images, videos and UI.
    if (Build.VERSION.SDK_INT >= 30 && (!fromCache || !hasText)) {
      final java.util.concurrent.atomic.AtomicBoolean completed = new java.util.concurrent.atomic.AtomicBoolean(false);
      Runnable fallbackTimer = () -> {
        if (completed.compareAndSet(false, true)) {
          finishScreenRead(id, hasText, fromCache, appLabel, text, null, screen);
        }
      };
      main.postDelayed(fallbackTimer, 1300);
      MessageAutomationService.captureScreenJpeg(b64 -> {
        if (completed.compareAndSet(false, true)) {
          main.removeCallbacks(fallbackTimer);
          main.post(() -> finishScreenRead(id, hasText, fromCache, appLabel, text, b64, screen));
        }
      });
      return;
    }
    finishScreenRead(id, hasText, fromCache, appLabel, text, null, screen);
  }

  private void finishScreenRead(String id, boolean hasText, boolean fromCache, String appLabel, String text, String screenshotB64, JSONObject screen) {
    try {
      if (screenshotB64 != null && !screenshotB64.isEmpty()) {
        screen.put("screenshotBase64", screenshotB64);
        screen.put("hasVisualFrame", true);
      }
    } catch (Exception ignored) {}
    boolean hasVisual = screenshotB64 != null && !screenshotB64.isEmpty();
    if (!hasText && !hasVisual) {
      done.finish(id, screen.optString("status", "unavailable"),
          "এখন স্ক্রিনে পড়ার মতো কোনো লেখা দেখা যাচ্ছে না। যে অ্যাপের স্ক্রিন পড়াতে চাও সেটি খুলে আবার জিজ্ঞাসা করো (অথবা Settings → Permissions থেকে Accessibility অন আছে কি না দেখে নাও)।", screen);
      return;
    }
    StringBuilder msg = new StringBuilder();
    if (fromCache) {
      msg.append("Last viewed app screen (").append(appLabel).append("):\n");
    } else {
      msg.append("Live screen (").append(appLabel).append("):\n");
    }
    if (hasText) {
      msg.append(text);
    }
    if (hasVisual) {
      if (hasText) msg.append("\n\n");
      msg.append("[A live visual screenshot frame of the screen has just been sent to your vision input — describe what you see directly.]");
    }
    done.finish(id, "info", msg.toString(), screen);
  }

  // ------------------------------------------------------------ reminders
  private void setReminder(String id, JSONObject args) throws Exception {
    String text = args.optString("text", "").trim();
    if (text.isEmpty() || text.length() > 300) { done.finish(id, "invalid", "What should I remind you about? Keep it under 300 characters.", null); return; }
    long now = System.currentTimeMillis();
    long at = args.optLong("atTime", 0);
    int minutes = args.optInt("inMinutes", 0);
    if (at <= 0 && minutes > 0) at = now + minutes * 60_000L;
    if (at <= now + 5_000L) { done.finish(id, "invalid", "Give a future time for the reminder (for example in 20 minutes, or tomorrow at 9 am).", null); return; }
    if (at > now + 366L * 86_400_000L) { done.finish(id, "invalid", "Reminders can be set up to one year ahead.", null); return; }
    String repeat = args.optString("repeat", "none");
    if (!"daily".equals(repeat) && !"weekly".equals(repeat)) repeat = "none";
    JSONObject item = ReminderStore.add(activity, text, at, repeat);
    ReminderScheduler.schedule(activity, item);
    String when = new SimpleDateFormat("EEEE d MMMM, h:mm a", Locale.US).format(new Date(at));
    StringBuilder message = new StringBuilder("Reminder set for ").append(when);
    if (!"none".equals(repeat)) message.append(", repeating ").append(repeat);
    message.append(": ").append(text).append('.');
    if (Build.VERSION.SDK_INT >= 33 && activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
      message.append(" Allow notifications for Vishal Jarvis, otherwise the reminder cannot pop up.");
    else if (!ReminderScheduler.exactAllowed(activity)) message.append(" Android may deliver it a few minutes late; allow \"Alarms & reminders\" in Jarvis Pro settings for exact timing.");
    done.finish(id, "reminder_set", message.toString(), item);
  }
  private void listReminders(String id) throws Exception {
    JSONArray list = ReminderStore.all(activity);
    if (list.length() == 0) { done.finish(id, "info", "You have no reminders.", new JSONObject().put("reminders", list)); return; }
    StringBuilder text = new StringBuilder("Your reminders: ");
    SimpleDateFormat f = new SimpleDateFormat("EEE d MMM h:mm a", Locale.US);
    for (int i = 0; i < list.length() && i < 15; i++) {
      JSONObject r = list.getJSONObject(i);
      text.append(i + 1).append(") ").append(f.format(new Date(r.optLong("at")))).append(" — ").append(r.optString("text"))
        .append(" [id ").append(r.optString("id")).append("]").append("none".equals(r.optString("repeat")) ? "" : " (" + r.optString("repeat") + ")").append("; ");
    }
    done.finish(id, "info", text.toString().trim(), new JSONObject().put("reminders", list));
  }
  private void cancelReminder(String id, JSONObject args) throws Exception {
    String key = args.optString("reminderId", "").trim();
    String match = args.optString("text", "").trim().toLowerCase(Locale.ROOT);
    JSONArray list = ReminderStore.all(activity);
    for (int i = 0; i < list.length(); i++) {
      JSONObject r = list.getJSONObject(i);
      if ((!key.isEmpty() && r.optString("id").equals(key)) || (key.isEmpty() && !match.isEmpty() && r.optString("text").toLowerCase(Locale.ROOT).contains(match))) {
        ReminderScheduler.cancel(activity, r.optString("id")); ReminderStore.remove(activity, r.optString("id"));
        done.finish(id, "deleted", "Cancelled the reminder: " + r.optString("text"), null); return;
      }
    }
    done.finish(id, "not_found", "I could not find that reminder. Ask me to list reminders first.", null);
  }
  private void listNotes(String id) throws Exception {
    JSONArray notes = NoteStore.all(activity);
    if (notes.length() == 0) { done.finish(id, "info", "You have no notes yet.", new JSONObject().put("notes", notes)); return; }
    StringBuilder text = new StringBuilder("Your latest notes: ");
    for (int i = notes.length() - 1, n = 0; i >= 0 && n < 15; i--, n++) {
      JSONObject note = notes.getJSONObject(i);
      text.append("• ").append(note.optString("text")).append(" [id ").append(note.optString("id")).append("] ");
    }
    done.finish(id, "info", text.toString().trim(), new JSONObject().put("notes", notes));
  }

  // ------------------------------------------------------------ notifications & calendar
  private void notificationAccess(String id) {
    try { activity.startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); } catch (RuntimeException ignored) { }
    done.finish(id, "permission_required", "Turn on \"Vishal Jarvis\" in the Notification access screen I just opened, then ask again.", null);
  }
  private void readNotifications(String id, JSONObject args) throws Exception {
    if (!JarvisNotificationListener.enabled(activity)) { notificationAccess(id); return; }
    int limit = Math.max(1, Math.min(20, args.optInt("limit", 8)));
    JSONArray items = JarvisNotificationListener.recent(limit, args.optString("app"));
    if (items.length() == 0) { done.finish(id, "info", args.optString("app").isEmpty() ? "No new notifications." : "No recent notifications from " + args.optString("app") + ".", new JSONObject().put("notifications", items)); return; }
    StringBuilder text = new StringBuilder();
    SimpleDateFormat f = new SimpleDateFormat("h:mm a", Locale.US);
    for (int i = 0; i < items.length(); i++) {
      JSONObject n = items.getJSONObject(i);
      text.append(n.optString("app")).append(" (").append(f.format(new Date(n.optLong("at")))).append("): ")
        .append(n.optString("title")).append(n.optString("text").isEmpty() ? "" : " — " + n.optString("text")).append('\n');
    }
    done.finish(id, "info", text.toString().trim(), new JSONObject().put("notifications", items));
  }
  private void setBusyMode(String id, JSONObject args) throws Exception {
    boolean enabled = args.optBoolean("enabled", true);
    String customText = args.optString("text", "").trim();
    boolean hasAutoFlag = args.has("autoReply");
    boolean autoReply = hasAutoFlag ? args.optBoolean("autoReply", false) : (!customText.isEmpty() || JarvisPrefs.busyAutoReply(activity));
    if (!enabled) autoReply = false;
    android.content.SharedPreferences.Editor ed = JarvisPrefs.get(activity).edit()
      .putBoolean(JarvisPrefs.BUSY_MODE, enabled)
      .putBoolean(JarvisPrefs.BUSY_AUTO_REPLY, autoReply);
    if (!customText.isEmpty() && customText.length() <= 280) {
      ed.putString(JarvisPrefs.BUSY_REPLY_TEXT, customText);
    }
    ed.apply();
    if (enabled && !JarvisNotificationListener.enabled(activity)) {
      notificationAccess(id);
      return;
    }
    JSONObject data = new JSONObject()
      .put("busyMode", enabled)
      .put("autoReply", autoReply)
      .put("replyText", JarvisPrefs.busyReplyText(activity));
    String msg;
    if (!enabled) {
      msg = "Busy Mode turned off.";
    } else if (autoReply) {
      msg = "Busy Mode is ON with auto-reply: \"" + JarvisPrefs.busyReplyText(activity) + "\"";
    } else {
      msg = "Busy Mode is ON. Incoming calls and messages will be read aloud so you can reply by voice.";
    }
    done.finish(id, "busy_mode_changed", msg, data);
  }
  private void replyNotification(String id, JSONObject args) throws Exception {
    if (!JarvisNotificationListener.enabled(activity)) { notificationAccess(id); return; }
    String replyText = args.optString("text", "").trim();
    String recipient = args.optString("recipient", "").trim();
    String app = args.optString("app", "").trim();
    JSONObject res = JarvisNotificationListener.replyToLatest(activity, recipient, app, replyText);
    boolean ok = res.optBoolean("ok", false);
    done.finish(id, ok ? "sent" : "not_found", res.optString("message", ok ? "Reply sent." : "Could not reply to notification."), res);
  }
  private void readCalendar(String id, JSONObject args) throws Exception {
    if (activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
      activity.requestPermissions(new String[]{ Manifest.permission.READ_CALENDAR }, CALENDAR_REQUEST);
      done.finish(id, "permission_required", "Allow Calendar access in the prompt, then ask me again.", null); return;
    }
    int days = Math.max(1, Math.min(31, args.optInt("days", 1)));
    JSONArray events = CalendarReader.upcoming(activity, days, 25);
    done.finish(id, "info", events.length() == 0 ? "No events in the next " + days + (days == 1 ? " day." : " days.") : describeEvents(events), new JSONObject().put("events", events));
  }
  private static String describeEvents(JSONArray events) {
    StringBuilder text = new StringBuilder(events.length() + " event(s): ");
    for (int i = 0; i < events.length(); i++) {
      JSONObject e = events.optJSONObject(i); if (e == null) continue;
      text.append(e.optString("when")).append(" — ").append(e.optString("title")).append(e.optString("location").isEmpty() ? "" : " @ " + e.optString("location")).append("; ");
    }
    return text.toString().trim();
  }

  // ------------------------------------------------------------ weather & briefing
  private String city(String given) { String c = given == null ? "" : given.trim(); return c.isEmpty() ? JarvisPrefs.homeCity(activity) : c; }
  private void weather(String id, String given) {
    final String place = city(given);
    if (place.isEmpty()) { done.finish(id, "invalid", "Which city? Tell me the city, or save your home city in Jarvis Pro settings.", null); return; }
    network.execute(() -> {
      try { JSONObject w = WeatherClient.forecast(place); main.post(() -> done.finish(id, "info", w.optString("summary"), w)); }
      catch (IllegalArgumentException e) { main.post(() -> done.finish(id, "not_found", e.getMessage(), null)); }
      catch (Exception e) { main.post(() -> done.finish(id, "failed", "The weather service could not be reached. Check the internet connection.", null)); }
    });
  }
  private void briefing(String id, String given) {
    final String place = city(given);
    final boolean calendar = activity.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    network.execute(() -> {
      JSONObject data = new JSONObject();
      StringBuilder text = new StringBuilder();
      try {
        String now = new SimpleDateFormat("EEEE, d MMMM yyyy, h:mm a", Locale.US).format(new Date());
        data.put("time", now); text.append("It is ").append(now).append(". ");
        android.content.Intent battery = activity.registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (battery != null) {
          int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
          if (level >= 0 && scale > 0) { int p = Math.round(level * 100f / scale); data.put("battery", p); text.append("Battery ").append(p).append("%. "); }
        }
        if (!place.isEmpty()) {
          try { JSONObject w = WeatherClient.forecast(place); data.put("weather", w); text.append("Weather: ").append(w.optString("summary")).append(' '); }
          catch (Exception e) { text.append("Weather unavailable right now. "); }
        } else text.append("(Save your home city in Jarvis Pro settings to include weather.) ");
        if (calendar) {
          JSONArray events = CalendarReader.upcoming(activity, 1, 10); data.put("events", events);
          text.append(events.length() == 0 ? "No calendar events today. " : "Today: " + describeEvents(events) + " ");
        } else text.append("(Allow Calendar to include today's events.) ");
        JSONArray reminders = ReminderStore.all(activity); long end = System.currentTimeMillis() + 86_400_000L; int due = 0;
        StringBuilder r = new StringBuilder();
        for (int i = 0; i < reminders.length(); i++) { JSONObject item = reminders.getJSONObject(i); if (item.optLong("at") <= end) { due++; r.append(item.optString("text")).append("; "); } }
        data.put("remindersNext24h", due);
        if (due > 0) text.append("Reminders in the next 24 hours: ").append(r).append(' ');
        if (JarvisNotificationListener.enabled(activity)) {
          JSONArray notes = JarvisNotificationListener.recent(5, null); data.put("notifications", notes);
          if (notes.length() > 0) text.append(notes.length()).append(" recent notification(s), latest from ").append(notes.getJSONObject(0).optString("app")).append('.');
        }
        main.post(() -> done.finish(id, "info", text.toString().trim(), data));
      } catch (Exception e) { main.post(() -> done.finish(id, "failed", "I could not put the briefing together.", null)); }
    });
  }

  // ------------------------------------------------------------ find my phone
  private void ring(String id) {
    try {
      if (ringing != null && ringing.isPlaying()) { ringing.stop(); ringing = null; done.finish(id, "stopped", "Stopped ringing.", null); return; }
      AudioManager audio = (AudioManager) activity.getSystemService(android.content.Context.AUDIO_SERVICE);
      if (audio != null) audio.setStreamVolume(AudioManager.STREAM_ALARM, audio.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0);
      android.net.Uri tone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
      if (tone == null) tone = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
      ringing = RingtoneManager.getRingtone(activity, tone);
      if (ringing == null) { done.finish(id, "unavailable", "This phone has no alarm sound to play.", null); return; }
      ringing.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build());
      ringing.play();
      final Ringtone mine = ringing;
      main.postDelayed(() -> { if (mine.isPlaying()) mine.stop(); }, 20_000);
      done.finish(id, "ringing", "Ringing loudly for 20 seconds so you can find the phone. Say ring phone again to stop.", null);
    } catch (RuntimeException e) { done.finish(id, "failed", "Android could not play the alarm sound.", null); }
  }

  void close() { network.shutdownNow(); if (ringing != null) { try { ringing.stop(); } catch (RuntimeException ignored) { } } }
}
