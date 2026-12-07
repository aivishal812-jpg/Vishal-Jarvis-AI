package com.myraa.mobile;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Opt-in notification access so Jarvis can read recent notifications aloud when the user asks,
 *  and in Busy Mode announce incoming calls/messages and send direct replies in the background. */
public final class JarvisNotificationListener extends NotificationListenerService {
  private static final int MAX = 60;
  private static final long AUTO_REPLY_COOLDOWN_MS = 5 * 60_000L;
  private static final long DUPLICATE_ANNOUNCE_MS = 4_000L;
  private static final Set<String> MESSAGING_PACKAGES = new HashSet<>(Arrays.asList(
    "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.plus",
    "com.instagram.android", "com.facebook.orca", "com.google.android.apps.messaging",
    "com.android.mms", "com.samsung.android.messaging"
  ));
  private static final ArrayDeque<JSONObject> RECENT = new ArrayDeque<>();
  private static final ArrayDeque<ReplyTarget> REPLY_TARGETS = new ArrayDeque<>();
  private static final Map<String, Long> LAST_AUTO_REPLIED = new HashMap<>();
  private static volatile JarvisNotificationListener instance;

  private final Handler main = new Handler(Looper.getMainLooper());
  private TextToSpeech tts;
  private boolean ttsReady;
  private String pendingSpeech;
  private String lastAnnouncedSig = "";
  private long lastAnnouncedAt;

  static final class ReplyTarget {
    final String key;
    final String app;
    final String pkg;
    final String sender;
    final String message;
    final PendingIntent actionIntent;
    final RemoteInput[] remoteInputs;
    final long at;

    ReplyTarget(String key, String app, String pkg, String sender, String message,
                PendingIntent actionIntent, RemoteInput[] remoteInputs, long at) {
      this.key = key;
      this.app = app;
      this.pkg = pkg;
      this.sender = sender;
      this.message = message;
      this.actionIntent = actionIntent;
      this.remoteInputs = remoteInputs;
      this.at = at;
    }
  }

  static boolean enabled(Context context) {
    String flat = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
    return flat != null && flat.contains(new ComponentName(context, JarvisNotificationListener.class).flattenToString());
  }

  @Override public void onListenerConnected() {
    instance = this;
    initTts();
    try {
      StatusBarNotification[] active = getActiveNotifications();
      if (active != null) for (StatusBarNotification n : active) add(n, false);
    } catch (RuntimeException ignored) { }
  }

  @Override public void onListenerDisconnected() {
    instance = null;
    shutdownTts();
  }

  @Override public void onDestroy() {
    instance = null;
    shutdownTts();
    super.onDestroy();
  }

  @Override public void onNotificationPosted(StatusBarNotification sbn) {
    add(sbn, true);
  }

  private void initTts() {
    if (tts != null) return;
    try {
      tts = new TextToSpeech(getApplicationContext(), status -> {
        ttsReady = status == TextToSpeech.SUCCESS;
        if (ttsReady && tts != null) {
          tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { AiTaskEvents.speaking = true; }
            @Override public void onDone(String id) { AiTaskEvents.speaking = false; WakeWordService.poke(getApplicationContext()); }
            @Override public void onError(String id) { AiTaskEvents.speaking = false; WakeWordService.poke(getApplicationContext()); }
          });
          String wait = pendingSpeech;
          pendingSpeech = null;
          if (wait != null) speakAloud(wait);
        }
      });
    } catch (RuntimeException ignored) { }
  }

  private void shutdownTts() {
    AiTaskEvents.speaking = false;
    if (tts != null) {
      try { tts.stop(); tts.shutdown(); } catch (RuntimeException ignored) { }
      tts = null;
      ttsReady = false;
    }
  }

  private void add(StatusBarNotification sbn, boolean isNewPost) {
    if (sbn == null || getPackageName().equals(sbn.getPackageName())) return;
    Notification n = sbn.getNotification();
    if (n == null || (n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;
    boolean isCall = Notification.CATEGORY_CALL.equals(n.category);
    if (!isCall && (n.flags & Notification.FLAG_ONGOING_EVENT) != 0) return;

    Bundle extras = n.extras;
    String title = text(extras, Notification.EXTRA_TITLE);
    String body = text(extras, Notification.EXTRA_BIG_TEXT);
    if (body.isEmpty()) body = text(extras, Notification.EXTRA_TEXT);
    if (title.isEmpty() && body.isEmpty()) return;

    boolean secret = looksSecret(title + " " + body);
    String safeBody = secret ? "(hidden: looks like a code or password)" : body;
    String appLabel = label(sbn.getPackageName());
    ReplyTarget replyTarget = extractReplyTarget(sbn, n, appLabel, title, safeBody);
    if (replyTarget != null) {
      synchronized (REPLY_TARGETS) {
        Iterator<ReplyTarget> it = REPLY_TARGETS.iterator();
        while (it.hasNext()) {
          ReplyTarget existing = it.next();
          if (existing.key.equals(sbn.getKey()) || (existing.sender.equalsIgnoreCase(title) && existing.pkg.equals(sbn.getPackageName()))) {
            it.remove();
          }
        }
        REPLY_TARGETS.addFirst(replyTarget);
        while (REPLY_TARGETS.size() > 25) REPLY_TARGETS.removeLast();
      }
    }

    boolean urgent = !secret && isUrgentNotification(sbn.getPackageName(), title, safeBody, isCall, replyTarget != null);
    JSONObject item = new JSONObject();
    try {
      item.put("app", appLabel).put("package", sbn.getPackageName()).put("title", cut(title, 120))
        .put("text", cut(safeBody, 400)).put("at", sbn.getPostTime()).put("key", sbn.getKey())
        .put("canReply", replyTarget != null).put("urgent", urgent);
    } catch (Exception ignored) { return; }
    synchronized (RECENT) {
      Iterator<JSONObject> it = RECENT.iterator();
      while (it.hasNext()) if (it.next().optString("key").equals(sbn.getKey())) it.remove();
      RECENT.addFirst(item);
      while (RECENT.size() > MAX) RECENT.removeLast();
    }

    if (isNewPost && JarvisPrefs.busyMode(this)) {
      handleBusyModeNotification(sbn, n, appLabel, title, body, secret, isCall, replyTarget);
    }
  }

  private ReplyTarget extractReplyTarget(StatusBarNotification sbn, Notification n, String appLabel, String title, String body) {
    if (n.actions == null) return null;
    for (Notification.Action action : n.actions) {
      if (action == null || action.actionIntent == null) continue;
      RemoteInput[] inputs = action.getRemoteInputs();
      if (inputs != null && inputs.length > 0) {
        return new ReplyTarget(sbn.getKey(), appLabel, sbn.getPackageName(), title, body,
          action.actionIntent, inputs, sbn.getPostTime());
      }
    }
    return null;
  }

  private void handleBusyModeNotification(StatusBarNotification sbn, Notification n, String appLabel,
                                          String title, String body, boolean secret, boolean isCall,
                                          ReplyTarget replyTarget) {
    if (secret) return; // Never announce OTPs or security codes aloud
    String pkg = sbn.getPackageName();
    boolean isMsgCategory = Notification.CATEGORY_MESSAGE.equals(n.category);
    boolean isKnownMsgApp = MESSAGING_PACKAGES.contains(pkg);
    if (!isCall && !isMsgCategory && !isKnownMsgApp && replyTarget == null) return;
    if (isNoiseOrSummary(title, body)) return;

    long now = SystemClock.elapsedRealtime();
    String sig = pkg + "|" + title + "|" + body;
    if (sig.equals(lastAnnouncedSig) && now - lastAnnouncedAt < DUPLICATE_ANNOUNCE_MS) return;
    lastAnnouncedSig = sig;
    lastAnnouncedAt = now;

    boolean bn = JarvisPrefs.get(this).getString("language", "bn-IN").startsWith("bn");
    String cleanSender = cleanSender(title);
    if (isCall) {
      String spoken = bn
        ? (cleanSender + "-এর কল আসছে।")
        : ("Incoming call from " + cleanSender + ".");
      speakAloud(spoken);
      return;
    }

    String shortBody = cut(body, 140);
    boolean autoReplied = false;
    if (JarvisPrefs.busyAutoReply(this) && replyTarget != null && !isLikelyGroupTitle(title)) {
      String senderKey = pkg + ":" + cleanSender.toLowerCase(Locale.ROOT);
      Long lastSent = LAST_AUTO_REPLIED.get(senderKey);
      if (lastSent == null || System.currentTimeMillis() - lastSent >= AUTO_REPLY_COOLDOWN_MS) {
        String autoText = JarvisPrefs.busyReplyText(this);
        if (sendRemoteReply(getApplicationContext(), replyTarget, autoText)) {
          LAST_AUTO_REPLIED.put(senderKey, System.currentTimeMillis());
          autoReplied = true;
        }
      }
    }

    String spoken;
    if (bn) {
      spoken = cleanSender + " " + appLabel + "-এ মেসেজ পাঠিয়েছে: " + shortBody + "।";
      if (autoReplied) spoken += " বিজি মোড অটো-রিপ্লাই পাঠিয়ে দেওয়া হয়েছে।";
    } else {
      spoken = cleanSender + " sent a message on " + appLabel + ": " + shortBody + ".";
      if (autoReplied) spoken += " Busy Mode auto-reply sent.";
    }
    speakAloud(spoken);
  }

  private static boolean isNoiseOrSummary(String title, String body) {
    String combined = (title + " " + body).toLowerCase(Locale.ROOT).trim();
    if (combined.isEmpty()) return true;
    if (combined.matches(".*\\b\\d+\\s+new\\s+messages?\\b.*")) return true;
    if (combined.matches(".*\\bmessages?\\s+from\\s+\\d+\\s+chats?\\b.*")) return true;
    if (combined.contains("checking for new messages") || combined.contains("whatsapp web is currently active")) return true;
    if (combined.contains("backup in progress") || combined.contains("uploading media")) return true;
    return false;
  }

  private static boolean isLikelyGroupTitle(String title) {
    if (title == null) return false;
    return title.contains("(") && title.contains("messages)") || title.contains(":");
  }

  private static String cleanSender(String title) {
    if (title == null || title.trim().isEmpty()) return "কেউ একজন";
    return title.replaceAll("\\s*\\(\\d+\\s*messages?\\)\\s*", "").trim();
  }

  private void speakAloud(String text) {
    if (text == null || text.trim().isEmpty()) return;
    if (LiveVoiceService.running || VoiceCommandActivity.active) return; // Don't interrupt active live call
    main.post(() -> {
      initTts();
      if (!ttsReady || tts == null) {
        pendingSpeech = text;
        return;
      }
      BeepMuter.unmuteNow();
      String lang = JarvisPrefs.get(this).getString("language", "bn-IN");
      tts.setLanguage(Locale.forLanguageTag(lang));
      tts.setSpeechRate(1.12f);
      Bundle params = new Bundle();
      int vol = JarvisPrefs.get(this).getInt("voiceVolume", 165);
      params.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, vol <= 0 ? 0f : Math.min(1.0f, vol / 100f));
      params.putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_MUSIC);
      String limited = text.substring(0, Math.min(text.length(), TextToSpeech.getMaxSpeechInputLength()));
      tts.speak(limited, TextToSpeech.QUEUE_ADD, params, "busy-announce-" + SystemClock.elapsedRealtime());
    });
  }

  static boolean sendRemoteReply(Context context, ReplyTarget target, String replyText) {
    if (target == null || target.actionIntent == null || target.remoteInputs == null || replyText == null || replyText.trim().isEmpty()) {
      return false;
    }
    try {
      Intent fillIn = new Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
      Bundle results = new Bundle();
      for (RemoteInput input : target.remoteInputs) {
        results.putCharSequence(input.getResultKey(), replyText.trim());
      }
      RemoteInput.addResultsToIntent(target.remoteInputs, fillIn, results);
      target.actionIntent.send(context, 0, fillIn);
      return true;
    } catch (Exception e) {
      return false;
    }
  }

  /** Finds the latest replyable notification (optionally matching a sender name or app) and sends a direct background reply. */
  static JSONObject replyToLatest(Context context, String recipientFilter, String appFilter, String replyText) {
    JSONObject out = new JSONObject();
    if (replyText == null || replyText.trim().isEmpty()) {
      try { out.put("ok", false).put("message", "What message should I reply with?"); } catch (Exception ignored) { }
      return out;
    }
    String rec = recipientFilter == null ? "" : recipientFilter.trim().toLowerCase(Locale.ROOT);
    String app = appFilter == null ? "" : appFilter.trim().toLowerCase(Locale.ROOT);
    ReplyTarget chosen = null;
    synchronized (REPLY_TARGETS) {
      for (ReplyTarget t : REPLY_TARGETS) {
        boolean appOk = app.isEmpty() || t.app.toLowerCase(Locale.ROOT).contains(app) || t.pkg.toLowerCase(Locale.ROOT).contains(app);
        boolean recOk = rec.isEmpty() || t.sender.toLowerCase(Locale.ROOT).contains(rec)
          || BengaliPhonetics.fold(t.sender).contains(BengaliPhonetics.fold(rec));
        if (appOk && recOk) {
          chosen = t;
          break;
        }
      }
    }
    if (chosen == null) {
      try {
        out.put("ok", false).put("message", rec.isEmpty()
          ? "No recent replyable notification was found."
          : "No recent notification from " + recipientFilter + " with direct reply.");
      } catch (Exception ignored) { }
      return out;
    }
    boolean sent = sendRemoteReply(context, chosen, replyText);
    try {
      out.put("ok", sent)
        .put("sender", chosen.sender)
        .put("app", chosen.app)
        .put("text", replyText.trim())
        .put("message", sent
          ? ("Replied to " + chosen.sender + " on " + chosen.app + ": \"" + replyText.trim() + "\"")
          : ("Android could not send the notification reply to " + chosen.sender + "."));
    } catch (Exception ignored) { }
    return out;
  }

  private String label(String pkg) {
    try { PackageManager pm = getPackageManager(); return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
    catch (Exception e) { return pkg; }
  }
  private static String text(Bundle extras, String key) {
    if (extras == null) return ""; CharSequence value = extras.getCharSequence(key); return value == null ? "" : value.toString().trim();
  }
  private static String cut(String s, int max) { return s.length() > max ? s.substring(0, max) + "…" : s; }
  static boolean looksSecret(String text) {
    String lower = text.toLowerCase(Locale.ROOT);
    return (lower.contains("otp") || lower.contains("verification code") || lower.contains("one time password") || lower.contains("ওটিপি") || lower.contains("password"))
      && text.matches("(?s).*\\b\\d{4,8}\\b.*");
  }
  static boolean isUrgentNotification(String pkg, String title, String body, boolean isCall, boolean canReply) {
    if (isCall) return true;
    String combined = ((title == null ? "" : title) + " " + (body == null ? "" : body)).toLowerCase(Locale.ROOT);
    if (isNoiseOrSummary(title == null ? "" : title, body == null ? "" : body)) return false;
    if (combined.matches(".*(?:%\\s*off|flat\\s+\\d+%|sale|offer|cashback|coupon|promo|subscribe|newsletter|ডিসকাউন্ট|অফার).*")) return false;
    if (combined.matches(".*(?:urgent|emergency|asap|call me|missed call|important|help|জরুরি|দরকার|তাড়াতাড়ি|এখনই|কল করো|মিসড কল|जल्दी|जरूरी).*")) return true;
    return canReply && MESSAGING_PACKAGES.contains(pkg) && !isLikelyGroupTitle(title);
  }

  /** Priority/urgent recent notifications only (filters out promos, OTPs, and noisy summaries). */
  static JSONArray urgentRecent(int limit) {
    JSONArray out = new JSONArray();
    List<JSONObject> copy;
    synchronized (RECENT) { copy = new ArrayList<>(RECENT); }
    for (JSONObject item : copy) {
      if (!item.optBoolean("urgent", false)) continue;
      JSONObject view = new JSONObject();
      try {
        view.put("app", item.optString("app")).put("title", item.optString("title"))
          .put("text", item.optString("text")).put("at", item.optLong("at"))
          .put("canReply", item.optBoolean("canReply", false));
      } catch (Exception ignored) {}
      out.put(view);
      if (out.length() >= limit) break;
    }
    return out;
  }

  /** Most recent notifications, newest first, optionally filtered by app name. */
  static JSONArray recent(int limit, String appFilter) {
    String filter = appFilter == null ? "" : appFilter.trim().toLowerCase(Locale.ROOT);
    JSONArray out = new JSONArray();
    List<JSONObject> copy;
    synchronized (RECENT) { copy = new ArrayList<>(RECENT); }
    for (JSONObject item : copy) {
      if (!filter.isEmpty() && !item.optString("app").toLowerCase(Locale.ROOT).contains(filter) && !item.optString("package").toLowerCase(Locale.ROOT).contains(filter)) continue;
      JSONObject view = new JSONObject();
      try {
        view.put("app", item.optString("app")).put("title", item.optString("title"))
          .put("text", item.optString("text")).put("at", item.optLong("at"))
          .put("canReply", item.optBoolean("canReply", false));
      } catch (Exception ignored) { }
      out.put(view);
      if (out.length() >= limit) break;
    }
    return out;
  }
  static boolean connected() { return instance != null; }
  /** Clears notifications Jarvis already read, when the user asks. */
  static int dismissAll() {
    JarvisNotificationListener service = instance; if (service == null) return -1;
    try { service.cancelAllNotifications(); } catch (RuntimeException e) { return -1; }
    synchronized (RECENT) { int n = RECENT.size(); RECENT.clear(); return n; }
  }
}
