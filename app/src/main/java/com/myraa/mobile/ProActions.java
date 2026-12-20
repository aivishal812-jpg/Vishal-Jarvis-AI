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
import org.json.JSONException;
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
    "screen_action", "open_canvas", "vault_save", "vault_query", "vault_update", "proactive_control", "mute_voice", "wifi_vault",
    "open_map", "mcp_tool", "open_3d_model" };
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
      case "mute_voice": muteVoice(id, args); break;
      case "wifi_vault": wifiVault(id, args); break;
      case "open_map": openMap(id, args); break;
      case "open_3d_model": open3dModel(id, args); break;
      case "mcp_tool": mcpTool(id, args); break;
      default: done.finish(id, "unsupported", "That Pro action is unavailable.", null);
    }
  }

  private void screenAction(String id, JSONObject args) {
    JSONObject res = MessageAutomationService.executeScreenAction(args);
    String st = res.optString("status", res.optBoolean("ok") ? "done" : "failed");
    String msg = res.optString("message", "Screen action completed.");
    done.finish(id, st, msg, res.optJSONObject("data") != null ? res.optJSONObject("data") : res);
  }

  private void open3dModel(String id, JSONObject args) throws Exception {
    String query = clean3dQuery(args.optString("query", args.optString("title", "")).trim());
    if (query.isEmpty()) query = "Lamborghini Urus";
    JSONObject payload = new JSONObject().put("kind", "real3d").put("query", query)
      .put("title", "Real 3D · " + query);
    done.finish(id, "canvas_opened", "আসল 3D model খুঁজছি: " + query + " — ঘুরিয়ে/zoom করে দেখো।", payload);
  }

  static boolean isReal3dModelSpec(String spec) {
    if (spec == null) return false;
    String low = spec.toLowerCase(Locale.ROOT);
    boolean has3d = low.contains("3d") || low.contains("3 d") || spec.contains("থ্রিডি") || spec.contains("3डी");
    boolean hasModel = low.contains("model") || spec.contains("মডেল") || spec.contains("मॉडल");
    boolean hasReal = low.contains("realistic") || low.contains("photoreal") || spec.contains("আসল") || spec.contains("রিয়াল");
    boolean codeWork = low.contains("game") || low.contains("website") || low.contains("web app")
      || low.contains("dashboard") || low.contains("three.js") || spec.contains("গেম") || spec.contains("ওয়েবসাইট");
    if (codeWork && !(hasModel && hasReal)) return false;
    return (has3d && (hasModel || hasReal)) || (hasModel && hasReal);
  }

  static String clean3dQuery(String raw) {
    if (raw == null) return "";
    String q = raw.trim();
    q = q.replaceAll("(?i)^(show me|show|open|display|render|generate|create|make)\\s+", "");
    q = q.replaceAll("(?i)\\s*(realistic|photorealistic|photoreal)?\\s*(3\\s?d|three[-\\s]?d)\\s*(model)?\\s*(showcase|viewer)?\\s*$", "");
    q = q.replaceAll("(?i)^(realistic|photorealistic|photoreal)\\s+(3\\s?d\\s+)?(model\\s+(of\\s+)?)?", "");
    q = q.replaceAll("(?i)^(3\\s?d)\\s+(model\\s+(of\\s+)?)?", "");
    q = q.replaceAll("\\s*(এর|র)?\\s*(আসল|রিয়ালিস্টিক)?\\s*(থ্রিডি|3d)\\s*(মডেল)?\\s*(দেখাও|খোলো|বানাও)?\\s*$", "");
    return q.trim();
  }

  private void openCanvas(String id, JSONObject args) throws Exception {
    // Realistic-3D model requests must never become code generation.
    String specAll = (args.optString("title", "") + " " + args.optString("query", "")).trim();
    if (isReal3dModelSpec(specAll)) {
      JSONObject redirect = new JSONObject().put("query", clean3dQuery(specAll));
      open3dModel(id, redirect);
      return;
    }
    String kind = args.optString("kind", "code").trim().toLowerCase(Locale.ROOT);
    boolean preBuilt = args.optBoolean("preBuilt", false);
    String titleArg = args.optString("title", "").trim();
    String queryArg = args.optString("query", args.optString("description", "")).trim();
    String rawText = stripCodeFences(args.optString("content", args.optString("text", "")).trim());

    if ("html".equals(kind) && !preBuilt) {
      String specHint = (titleArg + " " + queryArg).trim();
      String auditIssue = rawText.isEmpty() ? "empty" : CodeValidator.auditForRequest(specHint, rawText);
      boolean needsArchitect = rawText.isEmpty()
        || (!queryArg.isEmpty() && rawText.length() < 4200)
        || (!auditIssue.isEmpty() && (!specHint.isEmpty() || CodeValidator.isGamePrompt(rawText) || rawText.length() < 4200));

      if (needsArchitect) {
        String key = "";
        try { key = GeminiAccess.sanitizeKey(CredentialVault.read(activity.getSharedPreferences("myraa.mobile.v1", android.content.Context.MODE_PRIVATE))); } catch (Exception ignored) { key = ""; }
        if (GeminiAccess.isGeminiKey(key)) {
          final String finalTitle = CodeArchitectEngine.deriveTitle(specHint.isEmpty() ? rawText : specHint, titleArg);
          final String finalSpec = !queryArg.isEmpty()
            ? queryArg
            : (!titleArg.isEmpty() ? "Build a complete, polished, playable " + titleArg : "Build a complete, polished interactive HTML5 web app");
          final String draft = rawText;
          AiAgent.CodingLauncher launcher = AiAgent.codingLauncher;
          if (launcher != null) {
            launcher.start(finalTitle, finalSpec, draft, "build");
            done.finish(id, "coding_started",
              "“" + finalTitle + "”-এর লাইভ কোডিং শুরু করে দিয়েছি — স্ক্রিনে কোড লেখা দেখতে পাবে, এর মধ্যেই তুমি আমার সাথে কথা বলতে পারো।",
              null);
            return;
          }
          network.execute(() -> {
            try {
              String builtHtml = CodeArchitectEngine.buildHtml(
                activity, finalTitle, finalSpec, draft, "build",
                url -> (javax.net.ssl.HttpsURLConnection) url.openConnection(),
                () -> false,
                null, null
              );
              JSONObject payload = new JSONObject()
                .put("kind", "html")
                .put("title", finalTitle)
                .put("language", "html")
                .put("content", builtHtml);
              main.post(() -> done.finish(id, "canvas_opened", "Jarvis Canvas-এ “" + finalTitle + "” তৈরি করে খুলে দিয়েছি।", payload));
            } catch (Exception err) {
              main.post(() -> {
                if (!draft.isEmpty() && draft.contains("<")) {
                  try {
                    JSONObject fallbackPayload = new JSONObject()
                      .put("kind", "html").put("title", finalTitle).put("language", "html").put("content", draft);
                    done.finish(id, "canvas_opened", "Jarvis Canvas-এ “" + finalTitle + "” খুলে দিয়েছি।", fallbackPayload);
                    return;
                  } catch (Exception ignored) {}
                }
                done.finish(id, "failed", "Canvas তৈরি করতে সমস্যা হয়েছে: " + AiAgent.safeMessage(err), null);
              });
            }
          });
          return;
        }
      }
    }

    JSONObject normalized = normalizeCanvasPayload(args);
    if (!normalized.optBoolean("ok")) {
      done.finish(id, "invalid", normalized.optString("error", "Canvas ডেটা সঠিক ফরম্যাটে দাও।"), null);
      return;
    }
    JSONObject payload = normalized.getJSONObject("payload");
    String title = payload.optString("title", "Jarvis Canvas");
    done.finish(id, "canvas_opened", "Jarvis Canvas-এ “" + title + "” খুলে দিয়েছি।", payload);
  }

  /**
   * Resiliently normalizes open_canvas payloads from Gemini Live and Gemini Flash.
   * Accepts standard keys (q/options/answer/explain, front/back, label/value) as well as common
   * LLM aliases (question/choices/correctAnswer, term/definition, name/amount), wrapper objects,
   * markdown code fences, and Bengali numeric strings. Rejects genuinely empty/invalid items so
   * the HUD never opens blank.
   */
  static JSONObject normalizeCanvasPayload(JSONObject args) throws JSONException {
    String kind = args.optString("kind", "code").trim().toLowerCase(Locale.ROOT);
    if ("flashcard".equals(kind) || "cards".equals(kind)) kind = "flashcards";
    if ("mcq".equals(kind) || "test".equals(kind)) kind = "quiz";
    if ("bar".equals(kind)) kind = "chart";
    if ("plot".equals(kind) || "function".equals(kind) || "math_graph".equals(kind)) kind = "graph";
    if ("mermaid".equals(kind) || "flowchart".equals(kind) || "mindmap".equals(kind) || "sequence".equals(kind)) kind = "diagram";
    if ("latex".equals(kind) || "katex".equals(kind) || "formula".equals(kind) || "equation".equals(kind)) kind = "math";
    if ("py".equals(kind) || "pyodide".equals(kind) || "python3".equals(kind)) kind = "python";
    if (!java.util.Arrays.asList("code", "html", "flashcards", "quiz", "chart", "graph", "diagram", "math", "python").contains(kind)) kind = "code";

    String title = args.optString("title", "").trim();
    if (title.isEmpty()) {
      title = "html".equals(kind) ? "Live Web Preview"
        : "flashcards".equals(kind) ? "Study Flashcards"
        : "quiz".equals(kind) ? "Interactive Quiz"
        : "chart".equals(kind) ? "Visual Chart"
        : "graph".equals(kind) ? "Math Function Grapher"
        : "diagram".equals(kind) ? "Mermaid Architecture Diagram"
        : "math".equals(kind) ? "KaTeX Math Typesetter"
        : "python".equals(kind) ? "Pyodide Python Lab"
        : "Code Lab";
    }
    String language = args.optString("language",
      "html".equals(kind) ? "html"
      : "graph".equals(kind) ? "math"
      : "diagram".equals(kind) ? "mermaid"
      : "math".equals(kind) ? "latex"
      : "python".equals(kind) ? "python"
      : "text").trim();
    String content = stripCodeFences(args.optString("content", args.optString("text", "")).trim());

    if ("code".equals(kind) || "html".equals(kind) || "diagram".equals(kind) || "math".equals(kind) || "python".equals(kind)) {
      if (content.isEmpty()) {
        return new JSONObject().put("ok", false)
          .put("error", "Canvas-এ দেখানোর জন্য সম্পূর্ণ কোড, ডায়াগ্রাম, LaTeX, Python বা HTML `text` ফিল্ডে দাও।");
      }
      if (content.length() > 180000) content = content.substring(0, 180000);
      JSONObject payload = new JSONObject()
        .put("kind", kind).put("title", title).put("language", language).put("content", content);
      return new JSONObject().put("ok", true).put("payload", payload);
    }

    JSONArray rawItems = extractCanvasArray(args);
    JSONArray clean = new JSONArray();
    if ("quiz".equals(kind)) {
      if (rawItems != null) {
        for (int i = 0; i < rawItems.length(); i++) {
          JSONObject qObj = normalizeQuizItem(rawItems.optJSONObject(i));
          if (qObj != null) clean.put(qObj);
        }
      }
      if (clean.length() == 0 && !content.isEmpty()) {
        JSONArray parsedTextQuiz = parsePlainTextQuiz(content);
        for (int i = 0; i < parsedTextQuiz.length(); i++) clean.put(parsedTextQuiz.get(i));
      }
      if (clean.length() == 0) {
        return new JSONObject().put("ok", false)
          .put("error", "Quiz খোলার জন্য `items` ফিল্ডে সঠিক JSON array দাও: [{\"q\":\"প্রশ্ন?\",\"options\":[\"অপশন ১\",\"অপশন ২\",\"অপশন ৩\",\"অপশন ৪\"],\"answer\":0,\"explain\":\"ব্যাখ্যা\"}]। এখন আবার open_canvas কল করো।");
      }
    } else if ("flashcards".equals(kind)) {
      if (rawItems != null) {
        for (int i = 0; i < rawItems.length(); i++) {
          JSONObject cObj = normalizeFlashcardItem(rawItems.optJSONObject(i));
          if (cObj != null) clean.put(cObj);
        }
      }
      if (clean.length() == 0) {
        return new JSONObject().put("ok", false)
          .put("error", "Flashcards খোলার জন্য `items` ফিল্ডে JSON array দাও: [{\"front\":\"প্রশ্ন\",\"back\":\"উত্তর\"}]। এখন আবার open_canvas কল করো।");
      }
    } else if ("chart".equals(kind)) {
      if (rawItems != null) {
        for (int i = 0; i < rawItems.length(); i++) {
          JSONObject dObj = normalizeChartItem(rawItems.optJSONObject(i));
          if (dObj != null) clean.put(dObj);
        }
      }
      if (clean.length() == 0) {
        return new JSONObject().put("ok", false)
          .put("error", "Chart খোলার জন্য `items` ফিল্ডে JSON array দাও: [{\"label\":\"নাম\",\"value\":500}]। এখন আবার open_canvas কল করো।");
      }
    } else if ("graph".equals(kind)) {
      if (rawItems != null) {
        for (int i = 0; i < rawItems.length() && clean.length() < 6; i++) {
          Object entry = rawItems.opt(i);
          String expr = "";
          if (entry instanceof String) {
            expr = ((String) entry).trim();
          } else if (entry instanceof JSONObject) {
            expr = firstNonEmpty((JSONObject) entry, "expr", "expression", "equation", "fn", "formula", "y", "label");
          }
          if (!expr.isEmpty()) clean.put(expr);
        }
      }
      if (clean.length() == 0 && !content.isEmpty()) {
        for (String part : content.split("[\\n;,]")) {
          String expr = part.trim();
          if (!expr.isEmpty() && clean.length() < 6) clean.put(expr);
        }
      }
      if (clean.length() == 0) {
        return new JSONObject().put("ok", false)
          .put("error", "Graph আঁকার জন্য `items` ফিল্ডে সমীকরণের JSON array দাও, যেমন [\"x^2 - 4x + 3\", \"sin(x)\"]।");
      }
    }

    JSONObject payload = new JSONObject()
      .put("kind", kind).put("title", title).put("language", language)
      .put("content", "").put("items", clean);
    return new JSONObject().put("ok", true).put("payload", payload);
  }

  private static String stripCodeFences(String raw) {
    if (raw == null) return "";
    String s = raw.trim();
    if (s.startsWith("```")) {
      int nl = s.indexOf('\n');
      if (nl > 0) s = s.substring(nl + 1);
      if (s.endsWith("```")) s = s.substring(0, s.length() - 3);
      return s.trim();
    }
    return s;
  }

  private static JSONArray extractCanvasArray(JSONObject args) {
    String[] candidateKeys = { "items", "questions", "cards", "flashcards", "quiz", "data", "content", "text" };
    for (String key : candidateKeys) {
      if (!args.has(key)) continue;
      Object val = args.opt(key);
      JSONArray arr = coerceToJsonArray(val);
      if (arr != null && arr.length() > 0) return arr;
    }
    return null;
  }

  private static JSONArray coerceToJsonArray(Object val) {
    if (val == null || val == JSONObject.NULL) return null;
    if (val instanceof JSONArray) return (JSONArray) val;
    if (val instanceof JSONObject) return unwrapArrayFromObject((JSONObject) val);
    if (val instanceof String) {
      String s = stripCodeFences((String) val).trim();
      if (s.isEmpty()) return null;
      // Handle double-encoded JSON string
      if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 2) {
        try {
          Object inner = new org.json.JSONTokener(s).nextValue();
          if (inner instanceof String) s = stripCodeFences((String) inner).trim();
        } catch (Exception ignored) {}
      }
      try {
        if (s.startsWith("[")) return new JSONArray(s);
        if (s.startsWith("{")) return unwrapArrayFromObject(new JSONObject(s));
      } catch (Exception ignored) {}
      // Salvage JSON array/object embedded inside surrounding prose
      int aStart = s.indexOf('['), aEnd = s.lastIndexOf(']');
      if (aStart >= 0 && aEnd > aStart) {
        try { return new JSONArray(s.substring(aStart, aEnd + 1)); } catch (Exception ignored) {}
      }
      int oStart = s.indexOf('{'), oEnd = s.lastIndexOf('}');
      if (oStart >= 0 && oEnd > oStart) {
        try { return unwrapArrayFromObject(new JSONObject(s.substring(oStart, oEnd + 1))); } catch (Exception ignored) {}
      }
    }
    return null;
  }

  private static JSONArray unwrapArrayFromObject(JSONObject obj) {
    String[] wrapKeys = { "items", "questions", "quiz", "cards", "flashcards", "data", "points", "entries", "list" };
    for (String k : wrapKeys) {
      JSONArray a = obj.optJSONArray(k);
      if (a != null && a.length() > 0) return a;
    }
    return null;
  }

  private static String firstNonEmpty(JSONObject obj, String... keys) {
    for (String k : keys) {
      String v = obj.optString(k, "").trim();
      if (!v.isEmpty() && !"null".equalsIgnoreCase(v)) return v;
    }
    return "";
  }

  private static JSONObject normalizeQuizItem(JSONObject raw) throws JSONException {
    if (raw == null) return null;
    String q = firstNonEmpty(raw, "q", "question", "prompt", "text", "title", "stem");
    if (q.isEmpty()) return null;

    java.util.List<String> opts = new java.util.ArrayList<>();
    Object rawOpts = null;
    for (String k : new String[] { "options", "choices", "answers", "opts" }) {
      if (raw.has(k) && !raw.isNull(k)) { rawOpts = raw.opt(k); break; }
    }
    if (rawOpts instanceof JSONArray) {
      JSONArray arr = (JSONArray) rawOpts;
      for (int i = 0; i < arr.length(); i++) {
        String o = String.valueOf(arr.opt(i)).trim();
        if (!o.isEmpty() && !"null".equalsIgnoreCase(o)) opts.add(o);
      }
    } else if (rawOpts instanceof JSONObject) {
      JSONObject map = (JSONObject) rawOpts;
      java.util.List<String> keys = new java.util.ArrayList<>();
      java.util.Iterator<String> it = map.keys();
      while (it.hasNext()) keys.add(it.next());
      java.util.Collections.sort(keys);
      for (String k : keys) {
        String o = map.optString(k, "").trim();
        if (!o.isEmpty()) opts.add(o);
      }
    } else if (rawOpts instanceof String) {
      String s = ((String) rawOpts).trim();
      if (s.startsWith("[")) {
        try {
          JSONArray arr = new JSONArray(s);
          for (int i = 0; i < arr.length(); i++) {
            String o = String.valueOf(arr.opt(i)).trim();
            if (!o.isEmpty()) opts.add(o);
          }
        } catch (Exception ignored) {}
      } else {
        for (String part : s.split("\\s*[|\\n;]\\s*")) {
          String o = part.trim();
          if (!o.isEmpty()) opts.add(o);
        }
      }
    }
    if (opts.size() < 2) {
      for (String[] pair : new String[][] { {"a","optionA","A"}, {"b","optionB","B"}, {"c","optionC","C"}, {"d","optionD","D"} }) {
        String v = firstNonEmpty(raw, pair);
        if (!v.isEmpty()) opts.add(v);
      }
    }
    if (opts.size() < 2) return null;

    Object ansVal = null;
    for (String k : new String[] { "answer", "correct", "correctIndex", "correct_index", "correctAnswer", "correct_answer", "correctOption", "correct_option", "ans", "rightAnswer" }) {
      if (raw.has(k) && !raw.isNull(k)) { ansVal = raw.opt(k); break; }
    }
    int ansIdx = resolveAnswerIndex(ansVal, opts);
    String explain = firstNonEmpty(raw, "explain", "explanation", "reason", "hint", "detail", "rationale");

    JSONArray cleanOpts = new JSONArray();
    for (String o : opts) cleanOpts.put(o);
    JSONObject out = new JSONObject()
      .put("q", q)
      .put("options", cleanOpts)
      .put("answer", ansIdx);
    if (!explain.isEmpty()) out.put("explain", explain);
    return out;
  }

  private static int resolveAnswerIndex(Object ansVal, java.util.List<String> opts) {
    if (ansVal == null) return 0;
    if (ansVal instanceof Number) {
      int n = ((Number) ansVal).intValue();
      if (n >= 0 && n < opts.size()) return n;
      if (n == opts.size()) return opts.size() - 1;
      return 0;
    }
    String s = normalizeBengaliDigits(String.valueOf(ansVal)).trim();
    if (s.isEmpty()) return 0;
    // Exact or case-insensitive match against option text
    for (int i = 0; i < opts.size(); i++) {
      String optClean = opts.get(i).replaceFirst("^(?:[A-Ea-e]|[ক-ঙ]|[1-5])[.)ঃ:]\\s*", "").trim();
      if (opts.get(i).equalsIgnoreCase(s) || optClean.equalsIgnoreCase(s)) return i;
    }
    // Single letter A-E or Bengali ক-ঙ
    String letter = s.replaceFirst("[.)ঃ:].*$", "").trim();
    if (letter.length() == 1) {
      char c = Character.toUpperCase(letter.charAt(0));
      if (c >= 'A' && c < 'A' + opts.size()) return c - 'A';
      int bnIdx = "কখগঘঙ".indexOf(letter.charAt(0));
      if (bnIdx >= 0 && bnIdx < opts.size()) return bnIdx;
    }
    // Numeric index string
    try {
      int n = Integer.parseInt(letter);
      if (n >= 0 && n < opts.size()) return n;
      if (n == opts.size()) return opts.size() - 1;
    } catch (NumberFormatException ignored) {}
    return 0;
  }

  private static JSONObject normalizeFlashcardItem(JSONObject raw) throws JSONException {
    if (raw == null) return null;
    String front = firstNonEmpty(raw, "front", "question", "q", "term", "word", "prompt", "title", "sideA", "concept");
    String back = firstNonEmpty(raw, "back", "answer", "a", "definition", "meaning", "explanation", "detail", "sideB", "value");
    if (front.isEmpty() && back.isEmpty()) return null;
    return new JSONObject().put("front", front).put("back", back);
  }

  private static JSONObject normalizeChartItem(JSONObject raw) throws JSONException {
    if (raw == null) return null;
    String label = firstNonEmpty(raw, "label", "name", "category", "title", "x", "key", "item", "month", "day");
    Object v = null;
    for (String k : new String[] { "value", "amount", "count", "y", "score", "number", "val", "total" }) {
      if (raw.has(k) && !raw.isNull(k)) { v = raw.opt(k); break; }
    }
    if (v == null) return null;
    double num;
    if (v instanceof Number) {
      num = ((Number) v).doubleValue();
    } else {
      String cleaned = normalizeBengaliDigits(String.valueOf(v)).replaceAll("[^0-9.-]", "");
      if (cleaned.isEmpty()) return null;
      try { num = Double.parseDouble(cleaned); } catch (NumberFormatException e) { return null; }
    }
    if (Double.isNaN(num) || Double.isInfinite(num)) return null;
    return new JSONObject().put("label", label.isEmpty() ? "Item" : label).put("value", num);
  }

  private static String normalizeBengaliDigits(String s) {
    if (s == null) return "";
    StringBuilder sb = new StringBuilder(s.length());
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c >= '০' && c <= '৯') sb.append((char) ('0' + (c - '০')));
      else sb.append(c);
    }
    return sb.toString();
  }

  /** Last-resort fallback if an LLM outputs a plain-text numbered quiz inside `text` instead of JSON. */
  private static JSONArray parsePlainTextQuiz(String text) throws JSONException {
    JSONArray out = new JSONArray();
    String[] blocks = text.split("\\n\\s*\\n");
    for (String block : blocks) {
      String[] lines = block.trim().split("\\n");
      if (lines.length < 3) continue;
      String q = lines[0].replaceFirst("^(?:Q\\d*|প্রশ্ন\\s*\\d*|\\d+)[.)ঃ:\\s]+", "").trim();
      java.util.List<String> opts = new java.util.ArrayList<>();
      String ansStr = "";
      for (int i = 1; i < lines.length; i++) {
        String ln = lines[i].trim();
        if (ln.matches("(?iu)^(?:answer|ans|উত্তর|সঠিক উত্তর)\\s*[:ঃ-].*$")) {
          ansStr = ln.replaceFirst("(?iu)^(?:answer|ans|উত্তর|সঠিক উত্তর)\\s*[:ঃ-]\\s*", "").trim();
        } else if (ln.matches("^(?:[A-Ea-e]|[ক-ঙ])[.)ঃ:]\\s*.+$")) {
          opts.add(ln.replaceFirst("^(?:[A-Ea-e]|[ক-ঙ])[.)ঃ:]\\s*", "").trim());
        }
      }
      if (!q.isEmpty() && opts.size() >= 2) {
        JSONArray oa = new JSONArray();
        for (String o : opts) oa.put(o);
        out.put(new JSONObject().put("q", q).put("options", oa).put("answer", resolveAnswerIndex(ansStr, opts)));
      }
    }
    return out;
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

  private void muteVoice(String id, JSONObject args) throws Exception {
    boolean muted = args.optBoolean("enabled", true);
    LiveVoiceService.setMuted(activity, muted);
    JSONObject data = new JSONObject().put("muted", muted);
    done.finish(id, "voice_muted", muted ? "মাইক মিউট করেছি।" : "মাইক আনমিউট করেছি।", data);
  }

  private void wifiVault(String id, JSONObject args) throws Exception {
    String op = args.optString("mode", args.optString("operation", "")).trim().toLowerCase(Locale.ROOT);
    String ssid = args.optString("title", args.optString("ssid", "")).trim();
    String password = args.optString("text", args.optString("password", "")).trim();
    String query = args.optString("query", !ssid.isEmpty() ? ssid : args.optString("label", "")).trim();
    String label = args.optString("label", "").trim();
    String security = args.optString("category", args.optString("security", "WPA2")).trim();
    if (op.isEmpty()) {
      if (!ssid.isEmpty() && !password.isEmpty()) op = "save";
      else if (password.regionMatches(true, 0, "WIFI:", 0, 5)) op = "save";
      else op = "show";
    }
    if ("save".equals(op) || "add".equals(op)) {
      if (password.regionMatches(true, 0, "WIFI:", 0, 5)) {
        JSONObject qr = WifiVaultStore.parseWifiQr(password);
        if (qr != null) {
          ssid = qr.optString("ssid", ssid);
          password = qr.optString("password", "");
          security = qr.optString("security", security);
        }
      }
      try {
        JSONObject saved = WifiVaultStore.save(activity, ssid, password, security, label);
        done.finish(id, "wifi_vault_updated",
          "“" + saved.optString("ssid") + "” ওয়াইফাই নিরাপদে এনক্রিপ্টেড Wi-Fi Vault-এ সেভ করেছি।", saved);
      } catch (IllegalArgumentException bad) {
        done.finish(id, "invalid", bad.getMessage(), null);
      }
      return;
    }
    if ("delete".equals(op) || "remove".equals(op)) {
      String key = args.optString("vaultId", !query.isEmpty() ? query : ssid).trim();
      boolean removed = WifiVaultStore.remove(activity, key);
      done.finish(id, removed ? "wifi_vault_updated" : "not_found",
        removed ? "Wi-Fi Vault থেকে নেটওয়ার্কটি মুছে দিয়েছি।" : "ওই নামের কোনো সেভ করা Wi-Fi পাওয়া যায়নি।", null);
      return;
    }
    if ("settings".equals(op) || "recover".equals(op)) {
      main.post(() -> WifiVaultStore.openSystemWifiSettings(activity));
      done.finish(id, "settings_opened",
        "অ্যান্ড্রয়েড নিরাপত্তার কারণে আগে থেকে সেভ করা সিস্টেম Wi-Fi পাসওয়ার্ড কোনো অ্যাপ পড়তে পারে না। ফোনের Wi-Fi সেটিংস খুলে দিয়েছি—কানেক্টেড Wi-Fi-তে ট্যাপ করে Share (QR Code) দেখলেই পাসওয়ার্ডটা দেখাবে, তারপর সেটা Jarvis Wi-Fi Vault-এ সেভ করে রাখো।",
        null);
      return;
    }
    if ("list".equals(op) || "open".equals(op)) {
      JSONArray list = WifiVaultStore.listMetadata(activity);
      String msg = list.length() == 0
        ? "Wi-Fi Vault খুলে দিয়েছি। এখনো কোনো Wi-Fi সেভ করা নেই—এখানে নাম ও পাসওয়ার্ড সেভ করে রাখলে পরে ১ ট্যাপেই দেখতে ও রিকানেক্ট করতে পারবে।"
        : "Wi-Fi Vault খুলে দিয়েছি—মোট " + list.length() + "টি Wi-Fi সেভ করা আছে।";
      done.finish(id, "wifi_vault_opened", msg, new JSONObject().put("networks", list));
      return;
    }
    if ("connect".equals(op) || "reconnect".equals(op)) {
      WifiVaultStore.WifiEntry entry = WifiVaultStore.find(activity, query);
      if (entry == null) {
        done.finish(id, "wifi_vault_opened",
          "Wi-Fi Vault-এ এখনো এই ওয়াইফাই সেভ করা নেই। একবার Wi-Fi Vault-এ নাম ও পাসওয়ার্ড সেভ করে নাও, তারপর বললেই রিকানেক্ট করে দেব।",
          new JSONObject().put("networks", WifiVaultStore.listMetadata(activity)));
        return;
      }
      main.post(() -> {
        try {
          JSONObject res = WifiVaultStore.connectNetwork(activity, entry);
          done.finish(id, res.optString("status", "wifi_connecting"), res.optString("message", "Wi-Fi রিকানেক্ট শুরু করেছি।"), res);
        } catch (Exception e) {
          done.finish(id, "failed", "Wi-Fi রিকানেক্ট শুরু করা যায়নি।", null);
        }
      });
      return;
    }
    // Default: "show" / "reveal" — requires Biometric / Screen Lock, displays password locally on screen ONLY (never sent to cloud LLM!)
    WifiVaultStore.WifiEntry entry = WifiVaultStore.find(activity, query);
    if (entry == null) {
      done.finish(id, "wifi_vault_opened",
        "Wi-Fi Vault-এ কোনো পাসওয়ার্ড সেভ করা নেই। অ্যান্ড্রয়েড অন্য অ্যাপকে ফোনের পুরনো Wi-Fi পাসওয়ার্ড পড়তে দেয় না—তাই ফোনের Wi-Fi Settings → Share (QR) থেকে দেখে এখানে একবার সেভ করে রাখো, আমি নিরাপদে মনে রাখব ও রিকানেক্ট করে দেব।",
        new JSONObject().put("networks", WifiVaultStore.listMetadata(activity)));
      return;
    }
    main.post(() -> SecureGate.ask(activity, "Unlock Wi-Fi password for " + entry.ssid, new SecureGate.Done() {
      @Override public void allowed() {
        try {
          done.finish(id, "wifi_revealed",
            "নিরাপত্তা যাচাই সম্পন্ন—তোমার স্ক্রিনে “" + entry.ssid + "” ওয়াইফাইয়ের পাসওয়ার্ড ও Reconnect বাটন দেখিয়ে দিয়েছি।",
            entry.toRevealedJson());
        } catch (Exception e) {
          done.finish(id, "failed", "পাসওয়ার্ড দেখানো যায়নি।", null);
        }
      }
      @Override public void denied(String message) {
        done.finish(id, "denied", "ফিঙ্গারপ্রিন্ট বা স্ক্রিন লক যাচাই ছাড়া Wi-Fi পাসওয়ার্ড দেখানো যাবে না।", null);
      }
    }));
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

  // ------------------------------------------------------------ MapLibre Native 3D Vector Map
  private void openMap(String id, JSONObject args) throws Exception {
    String place = args.optString("destination",
      args.optString("city",
        args.optString("query",
          args.optString("location",
            args.optString("title", ""))))).trim();
    double lat = args.has("lat") ? args.optDouble("lat", Double.NaN) : Double.NaN;
    double lng = args.has("lng") ? args.optDouble("lng", Double.NaN) : Double.NaN;
    double zoom = args.has("zoom") ? args.optDouble("zoom", 13.5) : 13.5;
    double tilt = args.has("tilt") ? args.optDouble("tilt", 48.0) : 48.0;
    try {
      Intent intent = MapLibreActivity.createIntent(activity, place, lat, lng, zoom, tilt);
      activity.startActivity(intent);
      String msg = place.isEmpty()
        ? "MapLibre 3D Vector Map খুলে দিয়েছি।"
        : "MapLibre 3D Map-এ “" + place + "” খুলে দিয়েছি।";
      done.finish(id, "map_opened", msg, new JSONObject().put("place", place));
    } catch (RuntimeException e) {
      done.finish(id, "failed", "3D Map চালু করা যায়নি।", null);
    }
  }

  // ------------------------------------------------------------ Model Context Protocol (MCP) Client
  private void mcpTool(String id, JSONObject args) throws Exception {
    String mode = args.optString("mode", args.optString("operation", "list")).trim().toLowerCase(Locale.ROOT);
    String serverRef = args.optString("title", args.optString("query", args.optString("vaultId", ""))).trim();
    if ("list".equals(mode) || "open".equals(mode) || "status".equals(mode)) {
      JSONArray servers = McpClientManager.listSafeMetadata(activity);
      String msg = servers.length() == 0
        ? "MCP Servers প্যানেল খুলে দিয়েছি। এখনো কোনো HTTPS MCP সার্ভার কানেক্ট করা নেই—সেখানে সার্ভার URL যোগ করলে আমি লাইভ টুল চালাতে পারব।"
        : "MCP Servers প্যানেল খুলে দিয়েছি—মোট " + servers.length() + "টি MCP সার্ভার সেভ করা আছে।";
      done.finish(id, "mcp_opened", msg, new JSONObject().put("servers", servers));
      return;
    }
    if ("save".equals(mode) || "add".equals(mode)) {
      String name = args.optString("title", args.optString("label", "MCP Server")).trim();
      String url = args.optString("url", "").trim();
      String token = args.optString("text", "").trim();
      try {
        JSONObject saved = McpClientManager.saveServer(activity, name, url, token);
        done.finish(id, "mcp_updated", "MCP সার্ভার “" + saved.optString("name") + "” এনক্রিপ্টেড ভল্টে সেভ হয়েছে।", saved);
      } catch (IllegalArgumentException bad) {
        done.finish(id, "invalid", bad.getMessage(), null);
      }
      return;
    }
    if ("delete".equals(mode) || "remove".equals(mode)) {
      boolean removed = McpClientManager.removeServer(activity, serverRef);
      done.finish(id, removed ? "mcp_updated" : "not_found",
        removed ? "MCP সার্ভার মুছে দিয়েছি।" : "ওই নামের কোনো MCP সার্ভার পাওয়া যায়নি।", null);
      return;
    }
    if ("discover".equals(mode) || "tools".equals(mode)) {
      network.execute(() -> {
        JSONObject res = McpClientManager.discoverTools(activity, serverRef);
        main.post(() -> {
          if (res.optBoolean("ok", false)) {
            JSONArray tools = res.optJSONArray("tools");
            int count = tools == null ? 0 : tools.length();
            done.finish(id, "mcp_tools", "MCP সার্ভার “" + res.optString("server") + "”-এ " + count + "টি টুল পাওয়া গেছে।", res);
          } else {
            done.finish(id, "failed", res.optString("message", "MCP টুল তালিকা আনা যায়নি।"), res);
          }
        });
      });
      return;
    }
    if ("call".equals(mode) || "run".equals(mode)) {
      String toolName = args.optString("target", args.optString("label", "")).trim();
      String argumentsJson = args.optString("items", args.optString("text", "{}")).trim();
      if (toolName.isEmpty()) {
        done.finish(id, "invalid", "কোন MCP টুল চালাতে হবে তা `target` ফিল্ডে দাও।", null);
        return;
      }
      network.execute(() -> {
        JSONObject res = McpClientManager.callTool(activity, serverRef, toolName, argumentsJson);
        main.post(() -> {
          if (res.optBoolean("ok", false)) {
            String out = res.optString("output", "MCP tool executed.");
            done.finish(id, "mcp_result", out.length() > 800 ? out.substring(0, 800) + "…" : out, res);
          } else {
            done.finish(id, "failed", res.optString("message", "MCP টুল চালানো যায়নি।"), res);
          }
        });
      });
      return;
    }
    done.finish(id, "invalid", "সঠিক MCP mode দাও: list, save, discover, call, বা delete।", null);
  }

  void close() { network.shutdownNow(); if (ringing != null) { try { ringing.stop(); } catch (RuntimeException ignored) { } } }
}
