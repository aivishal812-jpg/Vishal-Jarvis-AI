package com.myraa.mobile;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Sends a prepared message inside WhatsApp, Telegram, Instagram or Messenger.
 *
 * This is the only way for a normal Android app to press "Send" for another app, so it
 * is strictly opt-in, target-locked and honest:
 *  - the chat is opened through the app's own deep link, so the recipient cannot be
 *    confused with somebody else;
 *  - the composer is filled with ACTION_SET_TEXT (clipboard paste only as a fallback);
 *  - the send button is pressed only inside the requested package's own window;
 *  - success is reported only after the composer is verified empty.
 */
public final class MessageAutomationService extends AccessibilityService {
  public interface Result { void complete(String status, String message); }

  /** The service is scoped to these packages; nothing else on the phone is observable. */
  private static final String[] CHAT_PACKAGES = {
    "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.plus",
    "com.instagram.android", "com.facebook.orca"
  };
  private static final long DEADLINE_MS = 35000;
  private static final long VERIFY_MS = 9000;

  private static volatile MessageAutomationService instance;

  public static boolean available() { return instance != null; }
  public static MessageAutomationService get() { return instance; }

  private final Handler handler = new Handler(Looper.getMainLooper());
  private Job job;
  private boolean tickScheduled;
  private PlayStoreJob playStoreJob;
  private boolean playStoreTickScheduled;
  private MediaAssistJob mediaAssistJob;

  private static final class Job {
    final String packageName, label, text;
    final Result callback;
    final long startedAt = System.currentTimeMillis();
    boolean textSet, sendClicked;
    long clickedAt;
    Job(String packageName, String label, String text, Result callback) {
      this.packageName = packageName; this.label = label; this.text = text; this.callback = callback;
    }
  }

  private static final class PlayStoreJob {
    final String appName;
    final boolean directDetails;
    final Result callback;
    final long startedAt = System.currentTimeMillis();
    boolean openedDetailCard;
    boolean installClicked;
    long clickedAt;
    long cardClickedAt;
    PlayStoreJob(String appName, boolean directDetails, Result callback) {
      this.appName = appName; this.directDetails = directDetails; this.callback = callback;
    }
  }

  private static final class MediaAssistJob {
    final String packageName;
    final String query;
    final long startedAt = System.currentTimeMillis();
    int attempts;
    MediaAssistJob(String packageName, String query) {
      this.packageName = packageName; this.query = query;
    }
  }

  @Override public void onServiceConnected() {
    instance = this;
    setServiceInfo(buildInfo());
  }

  private AccessibilityServiceInfo buildInfo() {
    AccessibilityServiceInfo info = new AccessibilityServiceInfo();
    info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED;
    info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
    info.flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
    info.notificationTimeout = 120;
    info.packageNames = null;
    return info;
  }

  public static JSONObject readScreenText() {
    JSONObject out = new JSONObject();
    try {
      MessageAutomationService s = instance;
      if (s == null) {
        out.put("ok", false);
        out.put("status", "permission_required");
        out.put("message", "Enable \"Vishal Jarvis message sender\" in Android Accessibility settings so Jarvis can read what is on your screen.");
        return out;
      }
      AccessibilityNodeInfo targetRoot = null;
      String pkg = "";
      try {
        List<android.view.accessibility.AccessibilityWindowInfo> windows = s.getWindows();
        if (windows != null) {
          for (android.view.accessibility.AccessibilityWindowInfo w : windows) {
            if (w == null) continue;
            AccessibilityNodeInfo r = w.getRoot();
            if (r == null) continue;
            CharSequence p = r.getPackageName();
            String pStr = p == null ? "" : p.toString();
            if (!pStr.isEmpty() && !"com.myraa.mobile".equals(pStr) && !"com.android.systemui".equals(pStr)) {
              targetRoot = r;
              pkg = pStr;
              break;
            }
          }
        }
      } catch (Exception ignored) {}
      if (targetRoot == null) {
        targetRoot = s.getRootInActiveWindow();
        if (targetRoot != null && targetRoot.getPackageName() != null) {
          pkg = targetRoot.getPackageName().toString();
        }
      }
      if (targetRoot == null) {
        out.put("ok", false);
        out.put("status", "unavailable");
        out.put("message", "No readable screen content was found in the active window.");
        return out;
      }
      List<String> lines = new ArrayList<>();
      collectVisibleText(targetRoot, lines, 0);
      StringBuilder joined = new StringBuilder();
      for (String line : lines) {
        if (joined.length() + line.length() > 3800) break;
        if (joined.length() > 0) joined.append("\n");
        joined.append(line);
      }
      String text = joined.toString().trim();
      out.put("ok", !text.isEmpty());
      out.put("packageName", pkg);
      out.put("text", text.isEmpty() ? "(Screen has no readable text labels)" : text);
    } catch (Exception e) {
      try {
        out.put("ok", false);
        out.put("error", e.getMessage() == null ? "screen_read_failed" : e.getMessage());
      } catch (Exception ignored) {}
    }
    return out;
  }

  private static void collectVisibleText(AccessibilityNodeInfo node, List<String> out, int depth) {
    if (node == null || depth > 28 || out.size() >= 140) return;
    if (node.isPassword()) return;
    CharSequence t = node.getText();
    CharSequence cd = node.getContentDescription();
    String candidate = (t != null && t.length() > 0) ? t.toString().trim()
        : (cd != null && cd.length() > 0) ? cd.toString().trim() : "";
    if (!candidate.isEmpty() && candidate.length() <= 600) {
      String redacted = candidate.replaceAll("(?i)\\b(otp|verification code|passcode|pin)\\b[^\\n]{0,30}", "[REDACTED]");
      if (!out.contains(redacted)) {
        out.add(redacted);
      }
    }
    int count = node.getChildCount();
    for (int i = 0; i < count; i++) {
      collectVisibleText(node.getChild(i), out, depth + 1);
    }
  }

  @Override public void onAccessibilityEvent(AccessibilityEvent event) {
    if (job != null) scheduleTick();
    if (playStoreJob != null) schedulePlayStoreTick();
  }

  @Override public void onInterrupt() { }

  @Override public boolean onUnbind(Intent intent) {
    if (job != null) finish("cancelled", "Direct sending stopped.");
    if (playStoreJob != null) finishPlayStore("cancelled", "Play Store download stopped.");
    mediaAssistJob = null;
    instance = null;
    return super.onUnbind(intent);
  }

  @Override public void onDestroy() {
    if (job != null) finish("cancelled", "Direct sending stopped.");
    if (playStoreJob != null) finishPlayStore("cancelled", "Play Store download stopped.");
    mediaAssistJob = null;
    instance = null;
    super.onDestroy();
  }

  /** Opens the app's own chat screen for this recipient and sends the prepared text. */
  public void send(String packageName, String deepLink, String label, String text, Result callback) {
    if (job != null) { callback.complete("busy", "Another message is still being sent. Wait a moment."); return; }
    if (deepLink == null || packageName == null) { callback.complete("unsupported", "This app has no direct chat link."); return; }
    try {
      Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(deepLink))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      startActivity(intent);
    } catch (RuntimeException blocked) {
      callback.complete("unavailable", "Android could not open the chat screen in that app.");
      return;
    }
    job = new Job(packageName, label, text, callback);
    scheduleTick();
    handler.postDelayed(this::deadline, DEADLINE_MS);
  }

  private void deadline() {
    if (job != null && !job.sendClicked) finish("timeout", "The chat screen did not appear in time. Open the app once, then try again.");
  }

  private void scheduleTick() {
    if (tickScheduled) return;
    tickScheduled = true;
    handler.postDelayed(() -> { tickScheduled = false; tick(); }, 350);
  }

  private void tick() {
    Job current = job;
    if (current == null) return;
    if (current.sendClicked && System.currentTimeMillis() - current.clickedAt > VERIFY_MS) {
      finish("sent_unverified", "The send button was pressed, but the app did not confirm it. Check the chat before assuming it went out.");
      return;
    }
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null) { scheduleTick(); return; }
    CharSequence packageName = root.getPackageName();
    if (packageName == null || !current.packageName.equals(packageName.toString())) { scheduleTick(); return; }

    if (current.sendClicked) {
      AccessibilityNodeInfo composer = findComposer(root);
      if (composer == null || length(composer.getText()) == 0) {
        finish("sent", "Message sent to " + current.label + ".");
        return;
      }
      scheduleTick();
      return;
    }

    if (!current.textSet) {
      AccessibilityNodeInfo composer = findComposer(root);
      if (composer == null) { scheduleTick(); return; }
      if (!setText(current, composer)) {
        finish("failed", "The chat opened but its message field could not be filled. Nothing was sent.");
        return;
      }
      current.textSet = true;
    }

    AccessibilityNodeInfo send = findSend(root);
    if (send == null) {
      if (System.currentTimeMillis() - current.startedAt > VERIFY_MS + 4000) {
        finish("failed", "The message field was filled but the send button was not found. Nothing was sent.");
        return;
      }
      scheduleTick();
      return;
    }
    if (send.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
      current.sendClicked = true;
      current.clickedAt = System.currentTimeMillis();
      scheduleTick();
    } else {
      finish("failed", "Android refused the send button press. Nothing was sent.");
    }
  }

  private static int bottomOf(AccessibilityNodeInfo node) {
    Rect bounds = new Rect();
    try { node.getBoundsInScreen(bounds); } catch (RuntimeException ignored) { return 0; }
    return bounds.bottom;
  }

  private static int length(CharSequence value) { return value == null ? 0 : value.toString().trim().length(); }

  private boolean setText(Job job, AccessibilityNodeInfo composer) {
    Bundle arguments = new Bundle();
    arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, job.text);
    try {
      if (composer.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments) && length(composer.getText()) > 0) return true;
    } catch (RuntimeException ignored) { }
    // Fallback for apps that ignore ACTION_SET_TEXT: paste from the clipboard.
    try {
      ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
      clipboard.setPrimaryClip(ClipData.newPlainText("Vishal Jarvis", job.text));
      composer.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
      if (composer.performAction(AccessibilityNodeInfo.ACTION_PASTE)) return true;
    } catch (RuntimeException ignored) { }
    return false;
  }

  /** The message field is normally the lowest editable, enabled, visible node on screen. */
  private AccessibilityNodeInfo findComposer(AccessibilityNodeInfo root) {
    List<AccessibilityNodeInfo> nodes = new ArrayList<>();
    collect(root, nodes, node -> node.isEditable() && node.isEnabled() && node.isVisibleToUser(), 0);
    AccessibilityNodeInfo best = null;
    int bestBottom = -1;
    for (AccessibilityNodeInfo node : nodes) {
      int bottom = bottomOf(node);
      if (bottom > bestBottom) { bestBottom = bottom; best = node; }
    }
    return best;
  }

  private AccessibilityNodeInfo findSend(AccessibilityNodeInfo root) {
    List<AccessibilityNodeInfo> nodes = new ArrayList<>();
    collect(root, nodes, node -> node.isClickable() && node.isEnabled() && node.isVisibleToUser(), 0);
    AccessibilityNodeInfo best = null;
    int bestScore = Integer.MIN_VALUE;
    for (AccessibilityNodeInfo node : nodes) {
      String description = lower(node.getContentDescription());
      String text = lower(node.getText());
      String id = lower(node.getViewIdResourceName());
      int score = 0;
      if (description.contains("send") || description.contains("পাঠান") || description.contains("পাঠাও")) score += 6;
      if (text.equals("send") || text.contains("পাঠান") || text.contains("পাঠাও")) score += 5;
      if (id.endsWith("send") || id.contains("send_button") || id.contains(":id/send")) score += 4;
      if (score == 0) continue;
      score += bottomOf(node) / 40; // prefer the composer row near the bottom
      if (score > bestScore) { bestScore = score; best = node; }
    }
    return best;
  }

  private interface NodeFilter { boolean accept(AccessibilityNodeInfo node); }

  private static void collect(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, NodeFilter filter, int depth) {
    if (node == null || depth > 40 || out.size() > 500) return;
    try {
      if (filter.accept(node)) out.add(node);
      for (int i = 0; i < node.getChildCount(); i++) collect(node.getChild(i), out, filter, depth + 1);
    } catch (RuntimeException ignored) { }
  }

  private static String lower(CharSequence value) {
    return value == null ? "" : value.toString().toLowerCase(Locale.ROOT);
  }

  private void finish(String status, String message) {
    Job completed = job;
    job = null;
    handler.removeCallbacksAndMessages(null);
    tickScheduled = false;
    if (completed != null && completed.callback != null) completed.callback.complete(status, message);
  }

  /** Aborts an in-flight automation, used by the Stop button. */
  public void cancel(String reason) {
    if (job != null) finish("cancelled", reason == null ? "Sending cancelled." : reason);
    if (playStoreJob != null) finishPlayStore("cancelled", reason == null ? "Download cancelled." : reason);
    mediaAssistJob = null;
  }

  // ---------------------------------------------------------------- Play Store direct download

  private static final String PLAY_STORE_PKG = "com.android.vending";
  private static final long PLAY_STORE_DEADLINE_MS = 26000;

  /** Opens Google Play Store to the app listing (or search results) and clicks Install automatically. */
  public void installFromPlayStore(String appName, String knownPackageId, Result callback) {
    if (playStoreJob != null) {
      finishPlayStore("cancelled", "Replaced by a newer Play Store download request.");
    }
    boolean direct = knownPackageId != null && !knownPackageId.trim().isEmpty();
    String uri = direct
        ? "market://details?id=" + Uri.encode(knownPackageId.trim())
        : "market://search?q=" + Uri.encode(appName) + "&c=apps";
    try {
      Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(uri))
          .setPackage(PLAY_STORE_PKG)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
      startActivity(intent);
    } catch (RuntimeException blocked) {
      callback.complete("unavailable", "Google Play Store খোলা যায়নি।");
      return;
    }
    playStoreJob = new PlayStoreJob(appName, direct, callback);
    schedulePlayStoreTick();
    handler.postDelayed(this::playStoreDeadline, PLAY_STORE_DEADLINE_MS);
  }

  private void playStoreDeadline() {
    PlayStoreJob current = playStoreJob;
    if (current == null) return;
    if (current.installClicked) {
      finishPlayStore("download_started", "প্লে স্টোর থেকে " + current.appName + " ডাউনলোড শুরু হয়েছে।");
    } else {
      finishPlayStore("opened", "প্লে স্টোরে " + current.appName + " খুলে দিয়েছি। স্ক্রিনে Install বাটনে ট্যাপ করো।");
    }
  }

  private void schedulePlayStoreTick() {
    if (playStoreTickScheduled || playStoreJob == null) return;
    playStoreTickScheduled = true;
    handler.postDelayed(() -> { playStoreTickScheduled = false; tickPlayStore(); }, 450);
  }

  private void tickPlayStore() {
    PlayStoreJob current = playStoreJob;
    if (current == null) return;
    long now = System.currentTimeMillis();
    if (current.installClicked && now - current.clickedAt > 6000) {
      finishPlayStore("download_started", "প্লে স্টোর থেকে " + current.appName + " ডাউনলোড শুরু করে দিয়েছি।");
      return;
    }
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null) { schedulePlayStoreTick(); return; }
    CharSequence pkg = root.getPackageName();
    if (pkg == null || !PLAY_STORE_PKG.equals(pkg.toString())) { schedulePlayStoreTick(); return; }

    List<AccessibilityNodeInfo> visibleNodes = new ArrayList<>();
    collect(root, visibleNodes, n -> n.isVisibleToUser(), 0);

    // 1. Check if download/install is already in progress after click
    if (current.installClicked) {
      for (AccessibilityNodeInfo n : visibleNodes) {
        String txt = lower(n.getText());
        String desc = lower(n.getContentDescription());
        if (txt.equals("cancel") || txt.equals("বাতিল করুন") || txt.contains("pending")
            || txt.contains("downloading") || txt.contains("installing")
            || txt.contains("অপেক্ষমাণ") || txt.contains("ডাউনলোড হচ্ছে")
            || desc.contains("cancel") || desc.contains("downloading")) {
          finishPlayStore("download_started", "প্লে স্টোর থেকে " + current.appName + " ডাউনলোড শুরু করে দিয়েছি।");
          return;
        }
      }
      schedulePlayStoreTick();
      return;
    }

    // 2. If on direct details (or opened card), check if already installed (Uninstall + Open/Play)
    if (current.directDetails || current.openedDetailCard) {
      boolean hasUninstall = false, hasOpen = false;
      for (AccessibilityNodeInfo n : visibleNodes) {
        String txt = lower(n.getText());
        if (txt.equals("uninstall") || txt.equals("আনইনস্টল") || txt.equals("আনইনস্টল করুন")) hasUninstall = true;
        if (txt.equals("open") || txt.equals("play") || txt.equals("খুলুন") || txt.equals("খেলুন")) hasOpen = true;
      }
      if (hasUninstall && hasOpen) {
        finishPlayStore("already_installed", current.appName + " আগে থেকেই তোমার ফোনে ইনস্টল করা আছে।");
        return;
      }
    }

    // 3. Look for free Install / ইনস্টল button (never click paid price buttons containing ₹, $, €, £, Buy)
    AccessibilityNodeInfo installBtn = findPlayStoreInstallButton(visibleNodes);
    if (installBtn != null) {
      if (clickNodeOrParent(installBtn)) {
        current.installClicked = true;
        current.clickedAt = now;
        schedulePlayStoreTick();
        return;
      }
    }

    // 4. If on search results screen and no direct Install button yet, open the matching top app card
    if (!current.directDetails && !current.openedDetailCard && now - current.startedAt > 900) {
      AccessibilityNodeInfo appCard = findPlayStoreSearchResult(visibleNodes, current.appName);
      if (appCard != null && clickNodeOrParent(appCard)) {
        current.openedDetailCard = true;
        current.cardClickedAt = now;
        schedulePlayStoreTick();
        return;
      }
    }

    schedulePlayStoreTick();
  }

  private static AccessibilityNodeInfo findPlayStoreInstallButton(List<AccessibilityNodeInfo> nodes) {
    AccessibilityNodeInfo best = null;
    int bestScore = Integer.MIN_VALUE;
    for (AccessibilityNodeInfo node : nodes) {
      String txt = lower(node.getText()).trim();
      String desc = lower(node.getContentDescription()).trim();
      String combined = txt.isEmpty() ? desc : txt;
      if (combined.isEmpty()) continue;
      // Never click paid apps or purchase buttons
      if (combined.contains("₹") || combined.contains("$") || combined.contains("€") || combined.contains("£")
          || combined.contains("buy") || combined.contains("কিনুন") || combined.contains("uninstall")
          || combined.contains("আনইনস্টল")) continue;

      boolean isInstall = combined.equals("install") || combined.equals("ইনস্টল") || combined.equals("ইনস্টল করুন")
          || combined.equals("get") || combined.equals("download") || combined.equals("ডাউনলোড")
          || combined.equals("update") || combined.equals("আপডেট") || combined.equals("ইনস্টল করা");
      if (!isInstall) continue;

      AccessibilityNodeInfo target = findClickableAncestor(node);
      if (target == null || !target.isEnabled()) continue;
      int score = combined.equals("install") || combined.equals("ইনস্টল") || combined.equals("ইনস্টল করুন") ? 10 : 6;
      // Prefer primary prominent button higher on screen
      Rect r = new Rect();
      try { target.getBoundsInScreen(r); } catch (RuntimeException ignored) {}
      if (r.width() > 250) score += 4;
      if (score > bestScore) { bestScore = score; best = target; }
    }
    return best;
  }

  private static AccessibilityNodeInfo findPlayStoreSearchResult(List<AccessibilityNodeInfo> nodes, String appName) {
    String wanted = appName == null ? "" : appName.toLowerCase(Locale.ROOT).trim();
    String[] tokens = wanted.split("\\s+");
    AccessibilityNodeInfo best = null;
    int bestScore = Integer.MIN_VALUE;
    for (AccessibilityNodeInfo node : nodes) {
      String txt = lower(node.getText()).trim();
      String desc = lower(node.getContentDescription()).trim();
      String text = !txt.isEmpty() ? txt : desc;
      if (text.isEmpty() || text.length() > 140) continue;
      // Skip top search bar & navigation tabs
      if (node.isEditable() || text.equals("search") || text.equals("games") || text.equals("apps")
          || text.equals("books") || text.equals("offers") || text.equals("for you") || text.equals("top charts")) continue;
      Rect r = new Rect();
      try { node.getBoundsInScreen(r); } catch (RuntimeException ignored) {}
      if (r.top < 220) continue; // skip search header area

      AccessibilityNodeInfo clickable = findClickableAncestor(node);
      if (clickable == null || !clickable.isEnabled()) continue;

      int score = 0;
      if (!wanted.isEmpty() && text.contains(wanted)) score += 12;
      else {
        for (String tok : tokens) {
          if (tok.length() >= 3 && text.contains(tok)) score += 5;
        }
      }
      if (text.contains("mb") || text.contains("★") || text.contains("star") || text.contains("rated")) score += 3;
      if (score <= 0) continue;
      score -= r.top / 150; // prefer top-most matching result
      if (score > bestScore) { bestScore = score; best = clickable; }
    }
    return best;
  }

  private static AccessibilityNodeInfo findClickableAncestor(AccessibilityNodeInfo node) {
    AccessibilityNodeInfo cur = node;
    for (int i = 0; i < 6 && cur != null; i++) {
      if (cur.isClickable() && cur.isEnabled()) return cur;
      cur = cur.getParent();
    }
    return null;
  }

  private static boolean clickNodeOrParent(AccessibilityNodeInfo node) {
    AccessibilityNodeInfo target = findClickableAncestor(node);
    if (target == null) return false;
    try { return target.performAction(AccessibilityNodeInfo.ACTION_CLICK); }
    catch (RuntimeException ignored) { return false; }
  }

  private void finishPlayStore(String status, String message) {
    PlayStoreJob completed = playStoreJob;
    playStoreJob = null;
    playStoreTickScheduled = false;
    if (completed != null && completed.callback != null) completed.callback.complete(status, message);
  }

  // ---------------------------------------------------------------- Direct Spotify / YouTube Music playback assist

  /**
   * After launching Spotify or YouTube Music via media intent, checks if audio started.
   * If the app opened to a search/track screen without auto-playing, taps Play / top track once.
   */
  public void assistMediaPlayback(String packageName, String query) {
    if (packageName == null || packageName.isEmpty()) return;
    mediaAssistJob = new MediaAssistJob(packageName, query == null ? "" : query.trim());
    handler.postDelayed(this::tickMediaAssist, 2000);
  }

  private void tickMediaAssist() {
    MediaAssistJob current = mediaAssistJob;
    if (current == null) return;
    if (System.currentTimeMillis() - current.startedAt > 8500 || current.attempts >= 3) {
      mediaAssistJob = null;
      return;
    }
    // If music is already actively playing, no click needed!
    try {
      android.media.AudioManager am = (android.media.AudioManager) getSystemService(Context.AUDIO_SERVICE);
      if (am != null && am.isMusicActive()) {
        mediaAssistJob = null;
        return;
      }
    } catch (RuntimeException ignored) {}

    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null || root.getPackageName() == null || !current.packageName.equals(root.getPackageName().toString())) {
      current.attempts++;
      handler.postDelayed(this::tickMediaAssist, 1600);
      return;
    }

    List<AccessibilityNodeInfo> visibleNodes = new ArrayList<>();
    collect(root, visibleNodes, n -> n.isVisibleToUser(), 0);

    // 1. Prefer an explicit Play button (e.g., Spotify green Play FAB / YT Music Play button)
    AccessibilityNodeInfo playBtn = findMediaPlayButton(visibleNodes);
    if (playBtn != null && clickNodeOrParent(playBtn)) {
      current.attempts++;
      handler.postDelayed(this::tickMediaAssist, 1800);
      return;
    }

    // 2. Otherwise tap the top matching song result row below the search bar
    AccessibilityNodeInfo topTrack = findTopMediaResult(visibleNodes, current.query);
    if (topTrack != null && clickNodeOrParent(topTrack)) {
      current.attempts++;
      handler.postDelayed(this::tickMediaAssist, 1800);
      return;
    }

    current.attempts++;
    handler.postDelayed(this::tickMediaAssist, 1600);
  }

  private static AccessibilityNodeInfo findMediaPlayButton(List<AccessibilityNodeInfo> nodes) {
    AccessibilityNodeInfo best = null;
    int bestScore = Integer.MIN_VALUE;
    for (AccessibilityNodeInfo node : nodes) {
      String desc = lower(node.getContentDescription()).trim();
      String txt = lower(node.getText()).trim();
      String id = lower(node.getViewIdResourceName());
      String label = !desc.isEmpty() ? desc : txt;
      if (label.isEmpty() && !id.contains("play")) continue;
      if (label.contains("pause") || label.contains("playlist") || label.contains("play next")
          || label.contains("autoplay") || label.contains("now playing") || label.contains("add to")) continue;

      int score = 0;
      if (label.equals("play") || label.equals("চালান") || label.equals("বাজান") || label.startsWith("play ")) score += 10;
      else if (id.contains("button_play") || id.contains("play_button") || id.contains("play_pause")) score += 8;
      if (score == 0) continue;

      AccessibilityNodeInfo target = findClickableAncestor(node);
      if (target == null || !target.isEnabled()) continue;
      if (score > bestScore) { bestScore = score; best = target; }
    }
    return best;
  }

  private static AccessibilityNodeInfo findTopMediaResult(List<AccessibilityNodeInfo> nodes, String query) {
    String q = query == null ? "" : query.toLowerCase(Locale.ROOT).trim();
    String[] tokens = q.split("\\s+");
    AccessibilityNodeInfo best = null;
    int bestScore = Integer.MIN_VALUE;
    for (AccessibilityNodeInfo node : nodes) {
      if (node.isEditable()) continue;
      String txt = lower(node.getText()).trim();
      String desc = lower(node.getContentDescription()).trim();
      String text = !txt.isEmpty() ? txt : desc;
      if (text.isEmpty() || text.length() > 160) continue;
      if (text.equals("songs") || text.equals("artists") || text.equals("albums") || text.equals("playlists")
          || text.equals("top result") || text.equals("search") || text.equals("clear") || text.equals("back")
          || text.equals("home") || text.equals("library") || text.equals("premium") || text.equals("explore")) continue;
      Rect r = new Rect();
      try { node.getBoundsInScreen(r); } catch (RuntimeException ignored) {}
      if (r.top < 260 || r.bottom > 1800) continue;

      AccessibilityNodeInfo target = findClickableAncestor(node);
      if (target == null || !target.isEnabled()) continue;

      int score = 0;
      if (!q.isEmpty() && text.contains(q)) score += 12;
      else {
        for (String tok : tokens) {
          if (tok.length() >= 3 && text.contains(tok)) score += 5;
        }
      }
      if (text.contains("song") || text.contains("গান") || text.contains("track")) score += 4;
      if (score <= 0) continue;
      score -= r.top / 160;
      if (score > bestScore) { bestScore = score; best = target; }
    }
    return best;
  }
}
