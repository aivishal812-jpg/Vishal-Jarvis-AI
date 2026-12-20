package com.myraa.mobile;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sends a prepared message inside WhatsApp, Telegram, Instagram or Messenger,
 * assists Play Store installs & media playback, and reads visible screen content.
 */
public final class MessageAutomationService extends AccessibilityService {
  public interface Result { void complete(String status, String message); }
  public interface ScreenshotCallback { void onResult(String base64Jpeg); }

  /** The service is scoped to these packages; nothing else on the phone is observable. */
  private static final String[] CHAT_PACKAGES = {
    "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.plus",
    "com.instagram.android", "com.facebook.orca"
  };
  private static final long DEADLINE_MS = 35000;
  private static final long VERIFY_MS = 9000;
  private static final long SNAPSHOT_CACHE_MAX_AGE_MS = 5 * 60 * 1000L;

  private static volatile MessageAutomationService instance;
  private static volatile String lastExternalPkg = "";
  private static volatile String lastExternalAppName = "";
  private static volatile String lastExternalText = "";
  private static volatile long lastExternalAt = 0L;
  private static volatile long lastSnapshotScanAt = 0L;

  public static boolean available() { return instance != null; }
  public static MessageAutomationService get() { return instance; }

  private final Handler handler = new Handler(Looper.getMainLooper());
  private final ExecutorService screenshotExecutor = Executors.newSingleThreadExecutor();
  private final AutopilotController autopilot = new AutopilotController();
  private Job job;
  private boolean tickScheduled;
  private PlayStoreJob playStoreJob;
  private boolean playStoreTickScheduled;
  private MediaAssistJob mediaAssistJob;

  public static JSONObject executeScreenAction(JSONObject args) {
    if (PaymentGuard.active()) { JSONObject o=new JSONObject(); try{o.put("status","blocked_payment");o.put("message","VJ is paused while a payment app is open, for your safety.");}catch(Exception ignored){} return o; }
    MessageAutomationService svc = instance;
    if (svc == null) return new AutopilotController().execute(null, args);
    return svc.autopilot.execute(svc, args);
  }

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
    info.eventTypes = AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        | AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED
        | AccessibilityEvent.TYPE_VIEW_CLICKED
        | AccessibilityEvent.TYPE_VIEW_SCROLLED;
    info.feedbackType = AccessibilityServiceInfo.FEEDBACK_GENERIC;
    info.flags = AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS
        | AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS
        | AccessibilityServiceInfo.FLAG_REQUEST_ENHANCED_WEB_ACCESSIBILITY;
    info.notificationTimeout = 100;
    info.packageNames = null;
    return info;
  }

  private static boolean isIgnoredSystemPackage(String pkg) {
    if (pkg == null || pkg.isEmpty()) return true;
    if ("com.myraa.mobile".equals(pkg) || "com.android.systemui".equals(pkg)) return true;
    String low = pkg.toLowerCase(Locale.ROOT);
    return low.contains("inputmethod") || low.contains("gboard") || low.contains("swiftkey")
        || low.contains("keyboard") || low.contains("honeyboard") || low.contains("latinime");
  }

  private static String resolveAppName(Context ctx, String pkg) {
    if (pkg == null || pkg.isEmpty()) return "";
    try {
      PackageManager pm = ctx.getPackageManager();
      ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
      CharSequence label = pm.getApplicationLabel(ai);
      if (label != null && label.length() > 0) return label.toString().trim();
    } catch (Exception ignored) {}
    return pkg;
  }

  private static final class ScreenExtraction {
    final String pkg;
    final String appName;
    final String text;
    final boolean fromCache;
    ScreenExtraction(String pkg, String appName, String text, boolean fromCache) {
      this.pkg = pkg; this.appName = appName; this.text = text; this.fromCache = fromCache;
    }
  }

  private static ScreenExtraction extractBestExternalScreen(MessageAutomationService s) {
    List<AccessibilityNodeInfo> candidateRoots = new ArrayList<>();
    List<String> candidatePkgs = new ArrayList<>();

    // 1. Inspect all interactive application windows, prioritizing active/focused/topmost non-Jarvis windows
    try {
      List<AccessibilityWindowInfo> windows = s.getWindows();
      if (windows != null && !windows.isEmpty()) {
        List<AccessibilityWindowInfo> sorted = new ArrayList<>(windows);
        Collections.sort(sorted, (a, b) -> {
          int scoreA = windowPriority(a);
          int scoreB = windowPriority(b);
          return Integer.compare(scoreB, scoreA);
        });
        for (AccessibilityWindowInfo w : sorted) {
          if (w == null) continue;
          if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD
              || w.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue;
          AccessibilityNodeInfo r = w.getRoot();
          if (r == null) continue;
          try { r.refresh(); } catch (RuntimeException ignored) {}
          CharSequence p = r.getPackageName();
          String pStr = p == null ? "" : p.toString();
          if (isIgnoredSystemPackage(pStr)) continue;
          candidateRoots.add(r);
          candidatePkgs.add(pStr);
        }
      }
    } catch (Exception ignored) {}

    // 2. Also include active window root if it is a non-Jarvis app not already listed
    try {
      AccessibilityNodeInfo activeRoot = s.getRootInActiveWindow();
      if (activeRoot != null) {
        try { activeRoot.refresh(); } catch (RuntimeException ignored) {}
        CharSequence p = activeRoot.getPackageName();
        String pStr = p == null ? "" : p.toString();
        if (!isIgnoredSystemPackage(pStr) && !candidatePkgs.contains(pStr)) {
          candidateRoots.add(0, activeRoot);
          candidatePkgs.add(0, pStr);
        }
      }
    } catch (Exception ignored) {}

    String bestPkg = "";
    String bestText = "";
    for (int i = 0; i < candidateRoots.size(); i++) {
      AccessibilityNodeInfo root = candidateRoots.get(i);
      String pkg = candidatePkgs.get(i);
      String text = extractTextFromRoot(root);
      if (text.length() > bestText.length()) {
        bestText = text;
        bestPkg = pkg;
        if (bestText.length() >= 120) break; // strong live match from topmost app
      }
    }

    if (!bestText.isEmpty()) {
      String appName = resolveAppName(s, bestPkg);
      lastExternalPkg = bestPkg;
      lastExternalAppName = appName;
      lastExternalText = bestText;
      lastExternalAt = System.currentTimeMillis();
      return new ScreenExtraction(bestPkg, appName, bestText, false);
    }

    // 3. If user switched back to Vishal Jarvis (pure black orb) or active window has no text,
    // use the recently cached external screen snapshot so Jarvis can still read what they were viewing.
    long age = System.currentTimeMillis() - lastExternalAt;
    if (!lastExternalText.isEmpty() && age >= 0 && age <= SNAPSHOT_CACHE_MAX_AGE_MS) {
      return new ScreenExtraction(lastExternalPkg, lastExternalAppName, lastExternalText, true);
    }

    if (!candidatePkgs.isEmpty()) {
      String fallbackPkg = candidatePkgs.get(0);
      return new ScreenExtraction(fallbackPkg, resolveAppName(s, fallbackPkg), "", false);
    }
    return new ScreenExtraction("", "", "", false);
  }

  private static int windowPriority(AccessibilityWindowInfo w) {
    if (w == null) return -1000;
    int score = 0;
    if (w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION) score += 1000;
    else if (w.getType() == AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER) score -= 500;
    else if (w.getType() == AccessibilityWindowInfo.TYPE_SYSTEM) score += 100;
    if (w.isActive()) score += 400;
    if (w.isFocused()) score += 300;
    score += Math.min(200, w.getLayer() * 4);
    return score;
  }

  private static String extractTextFromRoot(AccessibilityNodeInfo root) {
    if (root == null) return "";
    Set<String> lines = new LinkedHashSet<>();
    // Pass 1: strictly visible nodes first
    collectVisibleText(root, lines, 0, true);
    // Pass 2: if sparse (e.g., WebView/Compose/custom views where isVisibleToUser is false on virtual nodes), read all non-empty nodes
    if (lines.size() < 4) {
      collectVisibleText(root, lines, 0, false);
    }
    StringBuilder joined = new StringBuilder();
    for (String line : lines) {
      if (joined.length() + line.length() > 5500) break;
      if (joined.length() > 0) joined.append("\n");
      joined.append(line);
    }
    return joined.toString().trim();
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
      ScreenExtraction ext = extractBestExternalScreen(s);
      out.put("ok", !ext.text.isEmpty());
      out.put("packageName", ext.pkg);
      out.put("appName", ext.appName);
      out.put("fromCache", ext.fromCache);
      out.put("text", ext.text);
      if (ext.text.isEmpty()) {
        out.put("status", "visual_only");
        out.put("message", ext.appName.isEmpty()
            ? "No readable text labels found on screen right now."
            : "The visible app (" + ext.appName + ") has no accessible text labels (likely an image, video, or custom canvas).");
      }
    } catch (Exception e) {
      try {
        out.put("ok", false);
        out.put("error", e.getMessage() == null ? "screen_read_failed" : e.getMessage());
      } catch (Exception ignored) {}
    }
    return out;
  }

  /** Captures a lightweight compressed JPEG screenshot on Android 11+ (API 30+) so Gemini Live can visually see images/videos/screens. */
  public static void captureScreenJpeg(ScreenshotCallback callback) {
    if (callback == null) return;
    MessageAutomationService s = instance;
    if (s == null || Build.VERSION.SDK_INT < 30) {
      callback.onResult(null);
      return;
    }
    try {
      s.takeScreenshot(Display.DEFAULT_DISPLAY, s.screenshotExecutor, new TakeScreenshotCallback() {
        @Override public void onSuccess(ScreenshotResult result) {
          Bitmap hw = null;
          Bitmap sw = null;
          Bitmap scaled = null;
          try {
            hw = Bitmap.wrapHardwareBuffer(result.getHardwareBuffer(), result.getColorSpace());
            if (hw == null) { callback.onResult(null); return; }
            sw = hw.copy(Bitmap.Config.ARGB_8888, false);
            if (sw == null) { callback.onResult(null); return; }
            int maxDim = 768;
            int w = sw.getWidth(), h = sw.getHeight();
            if (w > maxDim || h > maxDim) {
              float ratio = Math.min((float) maxDim / w, (float) maxDim / h);
              scaled = Bitmap.createScaledBitmap(sw, Math.max(1, Math.round(w * ratio)), Math.max(1, Math.round(h * ratio)), true);
            } else {
              scaled = sw;
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            scaled.compress(Bitmap.CompressFormat.JPEG, 70, baos);
            String b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP);
            callback.onResult(b64);
          } catch (Throwable ignored) {
            callback.onResult(null);
          } finally {
            try { result.getHardwareBuffer().close(); } catch (Throwable ignored) {}
            if (scaled != null && scaled != sw) { try { scaled.recycle(); } catch (Throwable ignored) {} }
            if (sw != null) { try { sw.recycle(); } catch (Throwable ignored) {} }
            if (hw != null) { try { hw.recycle(); } catch (Throwable ignored) {} }
          }
        }
        @Override public void onFailure(int errorCode) {
          callback.onResult(null);
        }
      });
    } catch (Throwable ignored) {
      callback.onResult(null);
    }
  }

  private static void appendCleanCandidate(CharSequence raw, Set<String> out) {
    if (raw == null || out.size() >= 240) return;
    String candidate = raw.toString().replaceAll("\\s+", " ").trim();
    if (candidate.isEmpty() || candidate.length() > 800) return;
    String redacted = candidate.replaceAll("(?i)\\b(otp|verification code|passcode|pin)\\b[^\\n]{0,30}", "[REDACTED]");
    out.add(redacted);
  }

  private static void collectVisibleText(AccessibilityNodeInfo node, Set<String> out, int depth, boolean visibleOnly) {
    if (node == null || depth > 55 || out.size() >= 240) return;
    try {
      if (node.isPassword()) return;
      if (!visibleOnly || node.isVisibleToUser()) {
        appendCleanCandidate(node.getText(), out);
        appendCleanCandidate(node.getContentDescription(), out);
        if (Build.VERSION.SDK_INT >= 26) {
          CharSequence hint = node.getHintText();
          if (hint != null && hint.length() > 0 && (node.getText() == null || node.getText().length() == 0)) {
            appendCleanCandidate(hint, out);
          }
        }
        if (Build.VERSION.SDK_INT >= 28) {
          appendCleanCandidate(node.getPaneTitle(), out);
          appendCleanCandidate(node.getTooltipText(), out);
        }
        if (Build.VERSION.SDK_INT >= 30) {
          appendCleanCandidate(node.getStateDescription(), out);
        }
      }
      int count = node.getChildCount();
      for (int i = 0; i < count && out.size() < 240; i++) {
        AccessibilityNodeInfo child = node.getChild(i);
        if (child != null) collectVisibleText(child, out, depth + 1, visibleOnly);
      }
    } catch (RuntimeException ignored) {}
  }

  @Override public void onAccessibilityEvent(AccessibilityEvent event) {
    if (job != null) scheduleTick();
    if (playStoreJob != null) schedulePlayStoreTick();
    if (event != null) {
      CharSequence pkgCs = event.getPackageName();
      String pkg = pkgCs == null ? "" : pkgCs.toString();
      PaymentGuard.onForeground(this, pkg);
      if (MacroStore.recording) {
        String label = "";
        try {
          AccessibilityNodeInfo srcNode = event.getSource();
          if (srcNode != null) {
            CharSequence t = srcNode.getText();
            CharSequence d = srcNode.getContentDescription();
            label = t != null && t.length() > 0 ? t.toString() : (d == null ? "" : d.toString());
          }
        } catch (RuntimeException ignored) {}
        MacroStore.onEvent(pkg, label, event.getEventType() == AccessibilityEvent.TYPE_VIEW_CLICKED);
      }
      if (!PaymentGuard.active() && !PaymentGuard.isPaymentPackage(pkg) && !isIgnoredSystemPackage(pkg)) {
        long now = System.currentTimeMillis();
        if (now - lastSnapshotScanAt >= 3000L) { // battery: was 650ms full-tree scans
          lastSnapshotScanAt = now;
          try {
            AccessibilityNodeInfo src = getRootInActiveWindow();
            if (src != null && src.getPackageName() != null && !isIgnoredSystemPackage(src.getPackageName().toString())) {
              String text = extractTextFromRoot(src);
              if (!text.isEmpty()) {
                lastExternalPkg = src.getPackageName().toString();
                lastExternalAppName = resolveAppName(this, lastExternalPkg);
                lastExternalText = text;
                lastExternalAt = now;
              }
            }
          } catch (RuntimeException ignored) {}
        }
      }
    }
  }

  @Override public void onInterrupt() { }

  @Override public boolean onUnbind(Intent intent) {
    if (job != null) finish("cancelled", "Direct sending stopped.");
    if (playStoreJob != null) finishPlayStore("cancelled", "Play Store download stopped.");
    autopilot.hideStopPill();
    mediaAssistJob = null;
    instance = null;
    return super.onUnbind(intent);
  }

  @Override public void onDestroy() {
    if (job != null) finish("cancelled", "Direct sending stopped.");
    if (playStoreJob != null) finishPlayStore("cancelled", "Play Store download stopped.");
    autopilot.hideStopPill();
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
      if (current.text.length() > 400 || current.text.contains("\n")) {
        // Give WhatsApp a moment to lay out long essays/code and switch mic -> send button.
        scheduleTick();
        return;
      }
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

  private boolean pasteText(Job job, AccessibilityNodeInfo composer) {
    try {
      ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
      if (clipboard == null) return false;
      clipboard.setPrimaryClip(ClipData.newPlainText("Vishal Jarvis", job.text));
      composer.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
      return composer.performAction(AccessibilityNodeInfo.ACTION_PASTE);
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  private boolean setText(Job job, AccessibilityNodeInfo composer) {
    boolean longOrMultiline = job.text != null && (job.text.length() > 400 || job.text.contains("\n"));
    if (longOrMultiline && pasteText(job, composer)) {
      return true;
    }
    Bundle arguments = new Bundle();
    arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, job.text);
    try {
      if (composer.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments) && length(composer.getText()) > 0) return true;
    } catch (RuntimeException ignored) { }
    // Fallback for apps that ignore ACTION_SET_TEXT: paste from the clipboard.
    return pasteText(job, composer);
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
    autopilot.hideStopPill();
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
