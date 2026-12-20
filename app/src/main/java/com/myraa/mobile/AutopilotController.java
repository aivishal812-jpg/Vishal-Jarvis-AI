package com.myraa.mobile;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Autonomous Phone Agent ("Jarvis Autopilot / Mission Mode").
 * Gives the AI agent structured screen inspection, safe element tapping, typing, scrolling,
 * and navigation across external apps—with a hard safety guard against payments/deletions
 * and a floating Stop pill on screen whenever Autopilot is active.
 */
final class AutopilotController {
  private static final int MAX_INSPECT_NODES = 45;
  private static final long PILL_AUTO_HIDE_MS = 28_000L;

  /** Hard safety guard: never auto-click financial, purchase, or destructive confirmation buttons. */
  private static final Pattern SENSITIVE_BUTTON = Pattern.compile(
    "(?iu)(?:\\b(?:pay|pay\\s+now|proceed\\s+to\\s+pay|buy\\s+now|place\\s+order|checkout|proceed\\s+to\\s+checkout|"
      + "confirm\\s+order|confirm\\s+payment|confirm\\s+(?:upi|transfer|transaction)|send\\s+money|"
      + "transfer\\s+now|upi\\s+transfer|bank\\s+transfer|make\\s+payment|upi\\s+pin|enter\\s+pin|"
      + "delete\\s+account|factory\\s+reset|erase\\s+all|permanently\\s+delete|uninstall)\\b|"
      + "₹\\s*\\d|\\$\\s*\\d|পেমেন্ট|টাকা\\s*পাঠান|কিনুন|অর্ডার\\s*নিশ্চিত|আনইনস্টল|अकाउंट\\s*डिलीट|भुगतान)");

  private static volatile boolean abortedByUser = false;
  private static volatile List<ElementSnapshot> lastSnapshots = new ArrayList<>();

  private final Handler main = new Handler(Looper.getMainLooper());
  private WindowManager windowManager;
  private LinearLayout stopPill;
  private TextView pillLabel;
  private final Runnable autoHideTask = this::hideStopPill;

  static final class ElementSnapshot {
    final int index;
    final String text;
    final String desc;
    final boolean clickable;
    final boolean editable;
    final Rect bounds;

    ElementSnapshot(int index, String text, String desc, boolean clickable, boolean editable, Rect bounds) {
      this.index = index;
      this.text = text;
      this.desc = desc;
      this.clickable = clickable;
      this.editable = editable;
      this.bounds = bounds;
    }

    String combinedLabel() {
      if (!text.isEmpty() && !desc.isEmpty() && !text.equalsIgnoreCase(desc)) return text + " (" + desc + ")";
      return !text.isEmpty() ? text : desc;
    }
  }

  static boolean isSensitiveActionLabel(String text) {
    if (text == null || text.trim().isEmpty()) return false;
    return SENSITIVE_BUTTON.matcher(text.trim()).find();
  }

  static boolean isAborted() { return abortedByUser; }
  static void clearAbort() { abortedByUser = false; }

  /** Executes one structured screen automation step synchronously on the accessibility service. */
  JSONObject execute(MessageAutomationService svc, JSONObject args) {
    JSONObject out = new JSONObject();
    if (svc == null) {
      return fail("permission_required", "Autopilot ব্যবহারের জন্য Settings → Accessibility থেকে \"Vishal Jarvis message sender\" অন করো।");
    }
    String op = args.optString("operation", args.optString("command", "inspect")).trim().toLowerCase(Locale.ROOT);
    if ("stop".equals(op) || "cancel".equals(op)) {
      abortedByUser = true;
      hideStopPill();
      return ok("stopped", "Jarvis Autopilot বন্ধ করা হয়েছে।", null);
    }
    if (abortedByUser) {
      hideStopPill();
      return fail("stopped", "ব্যবহারকারী Autopilot STOP বাটনে ট্যাপ করে থামিয়ে দিয়েছেন। আর কোনো অ্যাকশন করা হচ্ছে না।");
    }
    try {
      switch (op) {
        case "inspect":
          return inspect(svc);
        case "tap":
        case "click":
          showStopPill(svc, "Autopilot · Tapping…");
          return tap(svc, args);
        case "type":
        case "input":
          showStopPill(svc, "Autopilot · Typing…");
          return type(svc, args);
        case "scroll_down":
        case "down":
          showStopPill(svc, "Autopilot · Scrolling…");
          return scroll(svc, true);
        case "scroll_up":
        case "up":
          showStopPill(svc, "Autopilot · Scrolling…");
          return scroll(svc, false);
        case "back":
          showStopPill(svc, "Autopilot · Going back…");
          boolean backed = svc.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
          return backed ? ok("done", "আগের স্ক্রিনে ফিরে গেছি।", null) : fail("failed", "Back করা যায়নি।");
        default:
          return fail("invalid", "Unsupported screen_action operation: " + op + ". Use inspect, tap, type, scroll_down, scroll_up, back, or stop.");
      }
    } catch (Exception e) {
      return fail("failed", "Screen action error: " + (e.getMessage() == null ? "unknown" : e.getMessage()));
    }
  }

  private JSONObject inspect(MessageAutomationService svc) throws Exception {
    AccessibilityNodeInfo root = findBestExternalRoot(svc);
    if (root == null) {
      return fail("unavailable", "এই মুহূর্তে কোনো বাইরের অ্যাপের স্ক্রিন পাওয়া যায়নি। আগে অ্যাপটা খোলো।");
    }
    String pkg = root.getPackageName() == null ? "" : root.getPackageName().toString();
    List<ElementSnapshot> elements = new ArrayList<>();
    collectInteractive(root, elements, 0);
    lastSnapshots = elements;

    JSONArray arr = new JSONArray();
    StringBuilder summary = new StringBuilder("App: ").append(pkg).append(" (").append(elements.size()).append(" interactive elements): ");
    for (ElementSnapshot el : elements) {
      JSONObject item = new JSONObject();
      item.put("index", el.index);
      if (!el.text.isEmpty()) item.put("text", el.text);
      if (!el.desc.isEmpty()) item.put("desc", el.desc);
      if (el.editable) item.put("editable", true);
      if (el.clickable) item.put("clickable", true);
      item.put("centerX", el.bounds.centerX());
      item.put("centerY", el.bounds.centerY());
      arr.put(item);
      if (summary.length() < 1800) {
        summary.append("[").append(el.index).append("] ");
        if (el.editable) summary.append("(input) ");
        summary.append(el.combinedLabel()).append("; ");
      }
    }
    JSONObject data = new JSONObject().put("packageName", pkg).put("elements", arr);
    return ok("inspected", summary.toString().trim(), data);
  }

  private JSONObject tap(MessageAutomationService svc, JSONObject args) throws Exception {
    String targetText = args.optString("target", args.optString("text", args.optString("query", ""))).trim();
    int elementIndex = args.optInt("elementIndex", -1);
    boolean forceConfirm = args.optBoolean("confirm", false);

    if (isSensitiveActionLabel(targetText) && !forceConfirm) {
      return fail("confirmation_required", "নিরাপত্তার জন্য “" + targetText + "” বাটনে অটো-ট্যাপ করিনি। পেমেন্ট বা গুরুত্বপূর্ণ অ্যাকশন হলে নিজে ট্যাপ করো অথবা পরিষ্কার অনুমতি দাও।");
    }

    AccessibilityNodeInfo root = findBestExternalRoot(svc);
    if (root == null) {
      return fail("unavailable", "ট্যাপ করার মতো কোনো অ্যাক্টিভ স্ক্রিন পাওয়া যায়নি।");
    }

    // 1. Tap by explicit elementIndex from last inspect
    if (elementIndex >= 0 && elementIndex < lastSnapshots.size()) {
      ElementSnapshot snap = lastSnapshots.get(elementIndex);
      if (isSensitiveActionLabel(snap.combinedLabel()) && !forceConfirm) {
        return fail("confirmation_required", "নিরাপত্তার জন্য “" + snap.combinedLabel() + "” বাটনে অটো-ট্যাপ থামিয়েছি। এটা নিজে কনফার্ম করো।");
      }
      boolean tapped = tapBounds(svc, root, snap.bounds, snap.combinedLabel());
      return tapped
        ? ok("tapped", "“" + snap.combinedLabel() + "” ট্যাপ করেছি।", new JSONObject().put("label", snap.combinedLabel()))
        : fail("failed", "“" + snap.combinedLabel() + "” ট্যাপ করা যায়নি।");
    }

    if (targetText.isEmpty()) {
      return fail("invalid", "কোন বাটন বা অপশনে ট্যাপ করতে হবে বলো (target বা elementIndex দাও)।");
    }

    // 2. Find best matching node on the current screen
    List<AccessibilityNodeInfo> all = new ArrayList<>();
    collectVisible(root, all, 0);
    AccessibilityNodeInfo best = null;
    String bestLabel = "";
    int bestScore = 0;
    String needle = targetText.toLowerCase(Locale.ROOT);
    String needleFold = BengaliPhonetics.fold(needle);

    for (AccessibilityNodeInfo node : all) {
      String txt = clean(node.getText());
      String desc = clean(node.getContentDescription());
      String combined = !txt.isEmpty() ? txt : desc;
      if (combined.isEmpty()) continue;
      String low = combined.toLowerCase(Locale.ROOT);
      int score = 0;
      if (low.equals(needle)) score = 100;
      else if (low.startsWith(needle)) score = 85;
      else if (low.contains(needle)) score = 70;
      else if (!needleFold.isEmpty() && BengaliPhonetics.fold(low).contains(needleFold)) score = 62;
      if (score == 0) continue;
      AccessibilityNodeInfo clickable = findClickableAncestor(node);
      if (clickable != null) score += 15;
      if (score > bestScore) {
        bestScore = score;
        best = clickable != null ? clickable : node;
        bestLabel = combined;
      }
    }

    if (best == null) {
      return fail("not_found", "স্ক্রিনে “" + targetText + "” খুঁজে পাওয়া যায়নি। আগে inspect বা scroll_down করে দেখতে পারো।");
    }
    if (isSensitiveActionLabel(bestLabel) && !forceConfirm) {
      return fail("confirmation_required", "নিরাপত্তার জন্য “" + bestLabel + "” বাটনে অটো-ট্যাপ থামিয়েছি। এটা নিজে কনফার্ম করো।");
    }

    Rect visionBounds = new Rect(); try { best.getBoundsInScreen(visionBounds); } catch (RuntimeException ignored) {}
    AutopilotVision.show(svc, visionBounds, "Tap: " + bestLabel);
    boolean clicked = false;
    try { clicked = best.performAction(AccessibilityNodeInfo.ACTION_CLICK); } catch (RuntimeException ignored) {}
    if (!clicked) {
      Rect r = new Rect();
      try { best.getBoundsInScreen(r); } catch (RuntimeException ignored) {}
      if (!r.isEmpty()) clicked = dispatchTapGesture(svc, r.centerX(), r.centerY());
    }
    return clicked
      ? ok("tapped", "“" + bestLabel + "” ট্যাপ করেছি।", new JSONObject().put("label", bestLabel))
      : fail("failed", "“" + bestLabel + "” ট্যাপ করা যায়নি।");
  }

  private JSONObject type(MessageAutomationService svc, JSONObject args) throws Exception {
    String value = args.optString("text", args.optString("query", "")).trim();
    String targetHint = args.optString("target", "").trim().toLowerCase(Locale.ROOT);
    boolean submit = args.optBoolean("submit", true);
    if (value.isEmpty()) return fail("invalid", "কী টাইপ করতে হবে বলো।");

    AccessibilityNodeInfo root = findBestExternalRoot(svc);
    if (root == null) return fail("unavailable", "টাইপ করার মতো কোনো অ্যাক্টিভ অ্যাপ খোলা নেই।");

    List<AccessibilityNodeInfo> editables = new ArrayList<>();
    collectVisibleEditable(root, editables, 0);
    AccessibilityNodeInfo chosen = null;
    if (!targetHint.isEmpty()) {
      for (AccessibilityNodeInfo ed : editables) {
        String h = (clean(ed.getText()) + " " + clean(ed.getContentDescription()) + " "
          + (Build.VERSION.SDK_INT >= 26 ? clean(ed.getHintText()) : "")).toLowerCase(Locale.ROOT);
        if (h.contains(targetHint)) { chosen = ed; break; }
      }
    }
    if (chosen == null) {
      for (AccessibilityNodeInfo ed : editables) {
        if (ed.isFocused()) { chosen = ed; break; }
      }
    }
    if (chosen == null && !editables.isEmpty()) chosen = editables.get(0);

    // If no editable field is open yet, check if there is a visible "Search" icon/bar to tap first
    if (chosen == null) {
      List<AccessibilityNodeInfo> all = new ArrayList<>();
      collectVisible(root, all, 0);
      for (AccessibilityNodeInfo n : all) {
        String label = (clean(n.getText()) + " " + clean(n.getContentDescription())).toLowerCase(Locale.ROOT);
        if (label.contains("search") || label.contains("সার্চ") || label.contains("খুঁজুন")) {
          AccessibilityNodeInfo clickTarget = findClickableAncestor(n);
          if (clickTarget != null) {
            try { clickTarget.performAction(AccessibilityNodeInfo.ACTION_CLICK); } catch (RuntimeException ignored) {}
            return ok("search_opened", "সার্চ বক্স খুলেছি, এবার আবার টাইপ করো।", null);
          }
        }
      }
      return fail("not_found", "এই স্ক্রিনে কোনো টাইপ করার বক্স পাওয়া যায়নি।");
    }

    Rect typeBounds = new Rect(); try { chosen.getBoundsInScreen(typeBounds); } catch (RuntimeException ignored) {}
    AutopilotVision.show(svc, typeBounds, "Type: " + value);
    try { chosen.performAction(AccessibilityNodeInfo.ACTION_CLICK); } catch (RuntimeException ignored) {}
    try { chosen.performAction(AccessibilityNodeInfo.ACTION_FOCUS); } catch (RuntimeException ignored) {}

    boolean filled = false;
    Bundle b = new Bundle();
    b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value);
    try { filled = chosen.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b); } catch (RuntimeException ignored) {}
    if (!filled) {
      try {
        ClipboardManager cb = (ClipboardManager) svc.getSystemService(Context.CLIPBOARD_SERVICE);
        if (cb != null) {
          cb.setPrimaryClip(ClipData.newPlainText("Vishal Jarvis", value));
          filled = chosen.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        }
      } catch (RuntimeException ignored) {}
    }
    if (!filled) return fail("failed", "ইনপুট বক্সে টেক্সট বসানো যায়নি।");

    if (submit && Build.VERSION.SDK_INT >= 30) {
      try { chosen.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId()); } catch (RuntimeException ignored) {}
    }
    return ok("typed", "“" + value + "” টাইপ করেছি।", new JSONObject().put("text", value).put("submitted", submit));
  }

  private JSONObject scroll(MessageAutomationService svc, boolean down) {
    AccessibilityNodeInfo root = findBestExternalRoot(svc);
    boolean scrolled = false;
    if (root != null) {
      AccessibilityNodeInfo scrollable = findScrollable(root, 0);
      if (scrollable != null) {
        int action = down ? AccessibilityNodeInfo.ACTION_SCROLL_FORWARD : AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD;
        try { scrolled = scrollable.performAction(action); } catch (RuntimeException ignored) {}
      }
    }
    if (!scrolled && Build.VERSION.SDK_INT >= 24) {
      DisplayMetrics dm = svc.getResources().getDisplayMetrics();
      float cx = dm.widthPixels * 0.5f;
      float startY = down ? dm.heightPixels * 0.72f : dm.heightPixels * 0.30f;
      float endY = down ? dm.heightPixels * 0.28f : dm.heightPixels * 0.72f;
      scrolled = dispatchSwipeGesture(svc, cx, startY, cx, endY, 320);
    }
    return scrolled
      ? ok("scrolled", down ? "নিচে স্ক্রল করেছি।" : "উপরে স্ক্রল করেছি।", null)
      : fail("failed", "এই স্ক্রিনে আর স্ক্রল করা যায়নি।");
  }

  // ------------------------------------------------------------------ Floating Safety Stop Pill

  void showStopPill(MessageAutomationService svc, String statusText) {
    main.removeCallbacks(autoHideTask);
    main.post(() -> {
      try {
        if (stopPill == null) {
          windowManager = svc.getSystemService(WindowManager.class);
          if (windowManager == null) return;
          LinearLayout root = new LinearLayout(svc);
          root.setOrientation(LinearLayout.HORIZONTAL);
          root.setGravity(Gravity.CENTER_VERTICAL);
          int padH = dp(svc, 12), padV = dp(svc, 7);
          root.setPadding(padH, padV, dp(svc, 8), padV);
          GradientDrawable bg = new GradientDrawable();
          bg.setColor(Color.argb(235, 10, 14, 24));
          bg.setCornerRadius(dp(svc, 999));
          bg.setStroke(dp(svc, 1), Color.argb(140, 56, 189, 248));
          root.setBackground(bg);
          root.setElevation(dp(svc, 10));

          pillLabel = new TextView(svc);
          pillLabel.setTextColor(Color.rgb(226, 244, 255));
          pillLabel.setTextSize(12);
          pillLabel.setTypeface(Typeface.DEFAULT_BOLD);
          pillLabel.setPadding(0, 0, dp(svc, 10), 0);

          TextView stopBtn = new TextView(svc);
          stopBtn.setText("STOP");
          stopBtn.setTextColor(Color.WHITE);
          stopBtn.setTextSize(11);
          stopBtn.setTypeface(Typeface.DEFAULT_BOLD);
          stopBtn.setPadding(dp(svc, 10), dp(svc, 4), dp(svc, 10), dp(svc, 4));
          GradientDrawable stopBg = new GradientDrawable();
          stopBg.setColor(Color.rgb(220, 38, 38));
          stopBg.setCornerRadius(dp(svc, 999));
          stopBtn.setBackground(stopBg);
          stopBtn.setOnClickListener(v -> {
            abortedByUser = true;
            hideStopPill();
          });

          root.addView(pillLabel);
          root.addView(stopBtn);

          WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
          );
          lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
          lp.y = dp(svc, 42);
          windowManager.addView(root, lp);
          stopPill = root;
        }
        if (pillLabel != null) pillLabel.setText(statusText);
        main.postDelayed(autoHideTask, PILL_AUTO_HIDE_MS);
      } catch (RuntimeException ignored) { }
    });
  }

  void hideStopPill() {
    main.removeCallbacks(autoHideTask);
    main.post(() -> {
      if (stopPill != null && windowManager != null) {
        try { windowManager.removeView(stopPill); } catch (RuntimeException ignored) { }
      }
      stopPill = null;
      pillLabel = null;
    });
  }

  // ------------------------------------------------------------------ Helpers

  private static AccessibilityNodeInfo findBestExternalRoot(MessageAutomationService svc) {
    try {
      List<AccessibilityWindowInfo> windows = svc.getWindows();
      if (windows != null && !windows.isEmpty()) {
        List<AccessibilityWindowInfo> sorted = new ArrayList<>(windows);
        Collections.sort(sorted, (a, b) -> Integer.compare(windowScore(b), windowScore(a)));
        for (AccessibilityWindowInfo w : sorted) {
          if (w == null || w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
          AccessibilityNodeInfo r = w.getRoot();
          if (r == null) continue;
          String p = r.getPackageName() == null ? "" : r.getPackageName().toString();
          if ("com.myraa.mobile".equals(p) || "com.android.systemui".equals(p)) continue;
          return r;
        }
      }
    } catch (RuntimeException ignored) {}
    try {
      AccessibilityNodeInfo active = svc.getRootInActiveWindow();
      if (active != null && active.getPackageName() != null && !"com.myraa.mobile".equals(active.getPackageName().toString())) {
        return active;
      }
    } catch (RuntimeException ignored) {}
    return null;
  }

  private static int windowScore(AccessibilityWindowInfo w) {
    if (w == null) return -1000;
    int s = w.getType() == AccessibilityWindowInfo.TYPE_APPLICATION ? 1000 : 0;
    if (w.isActive()) s += 400;
    if (w.isFocused()) s += 300;
    return s + Math.min(200, w.getLayer() * 4);
  }

  private static void collectInteractive(AccessibilityNodeInfo node, List<ElementSnapshot> out, int depth) {
    if (node == null || depth > 42 || out.size() >= MAX_INSPECT_NODES) return;
    try {
      if (node.isVisibleToUser() && !node.isPassword()) {
        String txt = clean(node.getText());
        String desc = clean(node.getContentDescription());
        if (txt.isEmpty() && Build.VERSION.SDK_INT >= 26) txt = clean(node.getHintText());
        boolean clickable = node.isClickable() && node.isEnabled();
        boolean editable = node.isEditable() && node.isEnabled();
        if ((clickable || editable) && (!txt.isEmpty() || !desc.isEmpty())) {
          Rect r = new Rect();
          node.getBoundsInScreen(r);
          if (!r.isEmpty() && r.width() > 8 && r.height() > 8) {
            out.add(new ElementSnapshot(out.size(), cut(txt, 90), cut(desc, 90), clickable, editable, r));
          }
        }
      }
      int count = node.getChildCount();
      for (int i = 0; i < count && out.size() < MAX_INSPECT_NODES; i++) {
        collectInteractive(node.getChild(i), out, depth + 1);
      }
    } catch (RuntimeException ignored) {}
  }

  private static void collectVisible(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, int depth) {
    if (node == null || depth > 42 || out.size() >= 450) return;
    try {
      if (node.isVisibleToUser() && !node.isPassword()) out.add(node);
      for (int i = 0; i < node.getChildCount() && out.size() < 450; i++) collectVisible(node.getChild(i), out, depth + 1);
    } catch (RuntimeException ignored) {}
  }

  private static void collectVisibleEditable(AccessibilityNodeInfo node, List<AccessibilityNodeInfo> out, int depth) {
    if (node == null || depth > 42 || out.size() >= 20) return;
    try {
      if (node.isVisibleToUser() && node.isEditable() && node.isEnabled()) out.add(node);
      for (int i = 0; i < node.getChildCount(); i++) collectVisibleEditable(node.getChild(i), out, depth + 1);
    } catch (RuntimeException ignored) {}
  }

  private static AccessibilityNodeInfo findScrollable(AccessibilityNodeInfo node, int depth) {
    if (node == null || depth > 30) return null;
    try {
      if (node.isVisibleToUser() && node.isScrollable()) return node;
      for (int i = 0; i < node.getChildCount(); i++) {
        AccessibilityNodeInfo found = findScrollable(node.getChild(i), depth + 1);
        if (found != null) return found;
      }
    } catch (RuntimeException ignored) {}
    return null;
  }

  private static AccessibilityNodeInfo findClickableAncestor(AccessibilityNodeInfo node) {
    AccessibilityNodeInfo cur = node;
    for (int i = 0; i < 6 && cur != null; i++) {
      if (cur.isClickable() && cur.isEnabled()) return cur;
      cur = cur.getParent();
    }
    return null;
  }

  private static boolean tapBounds(MessageAutomationService svc, AccessibilityNodeInfo root, Rect bounds, String label) {
    List<AccessibilityNodeInfo> all = new ArrayList<>();
    collectVisible(root, all, 0);
    for (AccessibilityNodeInfo n : all) {
      Rect r = new Rect();
      try { n.getBoundsInScreen(r); } catch (RuntimeException ignored) { continue; }
      if (r.equals(bounds) && n.isClickable() && n.isEnabled()) {
        try { if (n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true; } catch (RuntimeException ignored) {}
      }
    }
    if (!bounds.isEmpty()) return dispatchTapGesture(svc, bounds.centerX(), bounds.centerY());
    return false;
  }

  private static boolean dispatchTapGesture(MessageAutomationService svc, float x, float y) {
    if (Build.VERSION.SDK_INT < 24 || x <= 0 || y <= 0) return false;
    try {
      Path p = new Path();
      p.moveTo(x, y);
      GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, 70);
      return svc.dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(), null, null);
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  private static boolean dispatchSwipeGesture(MessageAutomationService svc, float x1, float y1, float x2, float y2, long ms) {
    if (Build.VERSION.SDK_INT < 24) return false;
    try {
      Path p = new Path();
      p.moveTo(x1, y1);
      p.lineTo(x2, y2);
      GestureDescription.StrokeDescription stroke = new GestureDescription.StrokeDescription(p, 0, ms);
      return svc.dispatchGesture(new GestureDescription.Builder().addStroke(stroke).build(), null, null);
    } catch (RuntimeException ignored) {
      return false;
    }
  }

  private static String clean(CharSequence cs) { return cs == null ? "" : cs.toString().replaceAll("\\s+", " ").trim(); }
  private static String cut(String s, int max) { return s.length() > max ? s.substring(0, max) : s; }
  private static int dp(Context ctx, int v) { return Math.round(v * ctx.getResources().getDisplayMetrics().density); }

  private static JSONObject ok(String status, String msg, JSONObject data) {
    JSONObject o = new JSONObject();
    try {
      o.put("ok", true).put("status", status).put("message", msg);
      if (data != null) o.put("data", data);
    } catch (Exception ignored) {}
    return o;
  }

  private static JSONObject fail(String status, String msg) {
    JSONObject o = new JSONObject();
    try { o.put("ok", false).put("status", status).put("message", msg); } catch (Exception ignored) {}
    return o;
  }
}
