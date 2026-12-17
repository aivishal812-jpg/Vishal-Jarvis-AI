package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;

/** Keys for the Jarvis Pro features. Everything lives in the app's private preferences. */
final class JarvisPrefs {
  static final String FILE = "myraa.mobile.v1";
  static final String WAKE_WORD = "pro.wakeWord";
  static final String SECURE_ACTIONS = "pro.secureActions";
  static final String FALLBACK_MODEL = "pro.fallbackModel";
  static final String HOME_CITY = "pro.homeCity";
  static final String LOCK_SCREEN = "pro.lockScreen";
  static final String SILENT_MIC = "pro.silentMic";
  static final String BUSY_MODE = "pro.busyMode";
  static final String BUSY_AUTO_REPLY = "pro.busyAutoReply";
  static final String BUSY_REPLY_TEXT = "pro.busyReplyText";
  static final String PROACTIVE_MODE = "pro.proactiveMode";
  static final String DUAL_BRAIN_MOA = "pro.dualBrainMoa";
  static final String DUAL_BRAIN_FAILOVER = "pro.dualBrainFailover";
  static final String DUAL_BRAIN_MODEL = "pro.dualBrainModel";
  static final String ACTIVE_SLOT = "pro.activeSlot";
  static final String GEMINI_AUTO_SWITCH = "pro.geminiAutoSwitch";
  static final String GITHUB_AUTO_SWITCH = "pro.githubAutoSwitch";
  static final String OPENROUTER_AUTO_SWITCH = "pro.openrouterAutoSwitch";
  static final String OPENROUTER_MODEL = "pro.openrouterModel";
  static final String GEMINI_DISCOVERED_MODELS = "pro.geminiDiscoveredModels";
  static final String GITHUB_DISCOVERED_MODELS = "pro.githubDiscoveredModels";
  static final String OPENROUTER_DISCOVERED_MODELS = "pro.openrouterDiscoveredModels";
  static final String OMNI_ENDPOINT = "pro.omniEndpoint";
  static final String OMNI_COMPRESSION = "pro.omniCompression";
  static final String OMNI_TOKENS_SAVED = "pro.omniTokensSaved";
  static final String SLOT_AUTO = "auto";
  static final String DEFAULT_DUAL_BRAIN_MODEL = "openai/gpt-4o";
  static final String DEFAULT_OPENROUTER_MODEL = "openrouter/free";
  static final String DEFAULT_BUSY_REPLY = "আমি এখন একটু ব্যস্ত আছি, একটু পরে কথা বলছি।";
  static final String EXTRA_FROM_WAKE = "com.myraa.mobile.FROM_WAKE";
  static final String EXTRA_AUTO_VOICE = "com.myraa.mobile.AUTO_VOICE";
  static final String DEFAULT_FALLBACK = "gemini-2.5-flash";
  static SharedPreferences get(Context context) { return context.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
  static boolean wakeWord(Context c) { return get(c).getBoolean(WAKE_WORD, false); }
  static boolean lockScreen(Context c) { return get(c).getBoolean(LOCK_SCREEN, true); }
  static boolean secureActions(Context c) { return get(c).getBoolean(SECURE_ACTIONS, false); }
  static boolean busyMode(Context c) { return get(c).getBoolean(BUSY_MODE, false); }
  static boolean busyAutoReply(Context c) { return get(c).getBoolean(BUSY_AUTO_REPLY, false); }
  static boolean proactiveMode(Context c) { return get(c).getBoolean(PROACTIVE_MODE, true); }
  static boolean dualBrainMoa(Context c) { return get(c).getBoolean(DUAL_BRAIN_MOA, true); }
  static boolean dualBrainFailover(Context c) { return get(c).getBoolean(DUAL_BRAIN_FAILOVER, true); }
  static boolean omniCompression(Context c) { return get(c).getBoolean(OMNI_COMPRESSION, true); }
  static String omniEndpoint(Context c) {
    if (c == null) return "";
    String v = get(c).getString(OMNI_ENDPOINT, "");
    return v == null ? "" : v.trim();
  }
  static long omniTokensSaved(Context c) { return c == null ? 0L : Math.max(0L, get(c).getLong(OMNI_TOKENS_SAVED, 0L)); }
  static void addOmniTokensSaved(Context c, int delta) {
    if (c == null || delta <= 0) return;
    long next = Math.min(100_000_000L, omniTokensSaved(c) + delta);
    get(c).edit().putLong(OMNI_TOKENS_SAVED, next).apply();
  }
  static String activeSlot(Context c) {
    String s = get(c).getString(ACTIVE_SLOT, GeminiAccess.PROVIDER_GEMINI);
    if (SLOT_AUTO.equalsIgnoreCase(s)) return SLOT_AUTO;
    if (GeminiAccess.PROVIDER_GITHUB.equalsIgnoreCase(s)) return GeminiAccess.PROVIDER_GITHUB;
    if (GeminiAccess.PROVIDER_OPENROUTER.equalsIgnoreCase(s)) return GeminiAccess.PROVIDER_OPENROUTER;
    // OpenAI keys live in the primary (Slot 1) credential, but get their own
    // slot so saving/selecting OpenAI is an explicit, sticky choice instead
    // of being silently folded back into the Gemini slot.
    if (GeminiAccess.PROVIDER_OPENAI.equalsIgnoreCase(s)) return GeminiAccess.PROVIDER_OPENAI;
    return GeminiAccess.PROVIDER_GEMINI;
  }
  static boolean geminiAutoSwitch(Context c) { return get(c).getBoolean(GEMINI_AUTO_SWITCH, true); }
  static boolean githubAutoSwitch(Context c) { return get(c).getBoolean(GITHUB_AUTO_SWITCH, true); }
  static boolean openrouterAutoSwitch(Context c) { return get(c).getBoolean(OPENROUTER_AUTO_SWITCH, true); }
  static String openrouterModel(Context c) {
    String v = get(c).getString(OPENROUTER_MODEL, DEFAULT_OPENROUTER_MODEL);
    return v == null || !v.matches("[A-Za-z0-9._:/-]{2,120}") ? DEFAULT_OPENROUTER_MODEL : v.trim();
  }
  static java.util.List<String> geminiDiscoveredModels(Context c) {
    return readModelList(c, GEMINI_DISCOVERED_MODELS);
  }
  static void saveGeminiDiscoveredModels(Context c, java.util.List<String> models) {
    saveModelList(c, GEMINI_DISCOVERED_MODELS, models);
  }
  static java.util.List<String> githubDiscoveredModels(Context c) {
    return readModelList(c, GITHUB_DISCOVERED_MODELS);
  }
  static void saveGithubDiscoveredModels(Context c, java.util.List<String> models) {
    saveModelList(c, GITHUB_DISCOVERED_MODELS, models);
  }
  static java.util.List<String> openrouterDiscoveredModels(Context c) {
    return readModelList(c, OPENROUTER_DISCOVERED_MODELS);
  }
  static void saveOpenrouterDiscoveredModels(Context c, java.util.List<String> models) {
    saveModelList(c, OPENROUTER_DISCOVERED_MODELS, models);
  }
  private static java.util.List<String> readModelList(Context c, String key) {
    java.util.List<String> out = new java.util.ArrayList<>();
    if (c == null) return out;
    try {
      org.json.JSONArray arr = new org.json.JSONArray(get(c).getString(key, "[]"));
      for (int i = 0; i < arr.length(); i++) {
        String m = arr.optString(i, "").trim();
        if (!m.isEmpty() && !out.contains(m)) out.add(m);
      }
    } catch (Exception ignored) { }
    return out;
  }
  private static void saveModelList(Context c, String key, java.util.List<String> models) {
    if (c == null || models == null || models.isEmpty()) return;
    org.json.JSONArray arr = new org.json.JSONArray();
    java.util.LinkedHashSet<String> seen = new java.util.LinkedHashSet<>();
    for (String m : models) {
      if (m != null && !m.trim().isEmpty() && seen.add(m.trim())) arr.put(m.trim());
    }
    if (arr.length() > 0) {
      get(c).edit().putString(key, arr.toString()).apply();
    }
  }
  static String dualBrainModel(Context c) {
    String v = get(c).getString(DUAL_BRAIN_MODEL, DEFAULT_DUAL_BRAIN_MODEL);
    return v == null || !v.matches("[A-Za-z0-9._/-]{2,120}") ? DEFAULT_DUAL_BRAIN_MODEL : v.trim();
  }
  static String busyReplyText(Context c) {
    String v = get(c).getString(BUSY_REPLY_TEXT, DEFAULT_BUSY_REPLY);
    return v == null || v.trim().isEmpty() ? DEFAULT_BUSY_REPLY : v.trim();
  }
  static String fallbackModel(Context c) {
    String value = get(c).getString(FALLBACK_MODEL, DEFAULT_FALLBACK);
    return value == null || !value.matches("[A-Za-z0-9._-]{0,100}") ? DEFAULT_FALLBACK : value.trim();
  }
  static String homeCity(Context c) { String v = get(c).getString(HOME_CITY, ""); return v == null ? "" : v.trim(); }
  private JarvisPrefs() {}
}
