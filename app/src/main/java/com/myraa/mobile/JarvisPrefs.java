package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Keys for the Jarvis Pro features. Everything lives in the app's private
 * preferences. Gemini-only: obsolete multi-provider preferences from older
 * builds are cleared by {@link #normalizeGeminiOnly(Context)} without
 * touching the Gemini key, notes, reminders, or other settings.
 */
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
  static final String GEMINI_AUTO_SWITCH = "pro.geminiAutoSwitch";
  static final String GEMINI_DISCOVERED_MODELS = "pro.geminiDiscoveredModels";
  static final String DEFAULT_BUSY_REPLY = "আমি এখন একটু ব্যস্ত আছি, একটু পরে কথা বলছি।";
  static final String EXTRA_FROM_WAKE = "com.myraa.mobile.FROM_WAKE";
  static final String EXTRA_AUTO_VOICE = "com.myraa.mobile.AUTO_VOICE";
  static final String DEFAULT_FALLBACK = GeminiAccess.DEFAULT_GEMINI_MODEL;

  /**
   * Preference keys written by removed multi-provider features (secondary
   * slots, dual-brain, custom gateway). Migration deletes exactly these
   * keys — nothing else. Names are kept only so old installs can be
   * cleaned; no code reads them any more.
   */
  private static final String[] OBSOLETE_PREF_KEYS = {
    "pro.activeSlot",
    "pro.dualBrainMoa",
    "pro.dualBrainFailover",
    "pro.dualBrainModel",
    "pro.githubAutoSwitch",
    "pro.githubDiscoveredModels",
    "pro.openrouterAutoSwitch",
    "pro.openrouterModel",
    "pro.openrouterDiscoveredModels",
    "pro.omniEndpoint",
    "pro.omniCompression",
    "pro.omniTokensSaved"
  };

  static SharedPreferences get(Context context) { return context.getSharedPreferences(FILE, Context.MODE_PRIVATE); }
  static boolean wakeWord(Context c) { return get(c).getBoolean(WAKE_WORD, false); }
  static boolean lockScreen(Context c) { return get(c).getBoolean(LOCK_SCREEN, true); }
  static boolean secureActions(Context c) { return get(c).getBoolean(SECURE_ACTIONS, false); }
  static boolean silentMic(Context c) { return get(c).getBoolean(SILENT_MIC, true); }
  static boolean busyMode(Context c) { return get(c).getBoolean(BUSY_MODE, false); }
  static boolean busyAutoReply(Context c) { return get(c).getBoolean(BUSY_AUTO_REPLY, false); }
  static boolean proactiveMode(Context c) { return get(c).getBoolean(PROACTIVE_MODE, true); }

  /** There is only one slot now; kept so older call sites keep compiling during transition. */
  static String activeSlot(Context c) {
    return GeminiAccess.PROVIDER_GEMINI;
  }

  static boolean geminiAutoSwitch(Context c) { return get(c).getBoolean(GEMINI_AUTO_SWITCH, true); }

  static List<String> geminiDiscoveredModels(Context c) {
    List<String> out = new ArrayList<>();
    if (c == null) return out;
    try {
      org.json.JSONArray arr = new org.json.JSONArray(get(c).getString(GEMINI_DISCOVERED_MODELS, "[]"));
      for (int i = 0; i < arr.length(); i++) {
        String m = arr.optString(i, "").trim();
        if (GeminiAccess.isGeminiModel(m) && !out.contains(m)) out.add(m);
      }
    } catch (Exception ignored) { }
    return out;
  }

  static void saveGeminiDiscoveredModels(Context c, List<String> models) {
    if (c == null || models == null || models.isEmpty()) return;
    org.json.JSONArray arr = new org.json.JSONArray();
    LinkedHashSet<String> seen = new LinkedHashSet<>();
    for (String m : models) {
      if (m != null && GeminiAccess.isGeminiModel(m.trim()) && seen.add(m.trim())) arr.put(m.trim());
    }
    if (arr.length() > 0) {
      get(c).edit().putString(GEMINI_DISCOVERED_MODELS, arr.toString()).apply();
    }
  }

  static String busyReplyText(Context c) {
    String v = get(c).getString(BUSY_REPLY_TEXT, DEFAULT_BUSY_REPLY);
    return v == null || v.trim().isEmpty() ? DEFAULT_BUSY_REPLY : v.trim();
  }

  /** Fallback Gemini model; any stale non-Gemini value normalizes to the default. */
  static String fallbackModel(Context c) {
    return normalizeModelName(get(c).getString(FALLBACK_MODEL, DEFAULT_FALLBACK));
  }

  static String homeCity(Context c) { String v = get(c).getString(HOME_CITY, ""); return v == null ? "" : v.trim(); }

  /**
   * Pure model-name normalization: a valid Gemini model id is kept as-is;
   * anything else (empty, a removed provider's model, the never-shipped
   * "gemini-3.5-flash") becomes the Gemini default.
   */
  static String normalizeModelName(String model) {
    String m = model == null ? "" : model.trim().replaceFirst("^models/", "");
    if ("gemini-3.5-flash".equalsIgnoreCase(m)) return GeminiAccess.DEFAULT_GEMINI_MODEL;
    return GeminiAccess.isGeminiModel(m) ? m : GeminiAccess.DEFAULT_GEMINI_MODEL;
  }

  /** Pure check used by migration and tests: is this an obsolete multi-provider pref key? */
  static boolean isObsoletePrefKey(String key) {
    if (key == null) return false;
    for (String obsolete : OBSOLETE_PREF_KEYS) {
      if (obsolete.equals(key)) return true;
    }
    return false;
  }

  static List<String> obsoletePrefKeys() {
    return new ArrayList<>(Arrays.asList(OBSOLETE_PREF_KEYS));
  }

  /**
   * One-way Gemini-only migration, safe to call on every app/agent start
   * (idempotent; writes only when something actually changes):
   * - deletes obsolete multi-provider prefs (slots, dual-brain, gateway)
   *   and secondary provider tokens;
   * - resets a non-Gemini saved model / fallback model to the Gemini
   *   default and pins the saved provider to "gemini";
   * - filters the discovered-models list down to Gemini models;
   * - if the primary saved key is not a Gemini key format, clears it so
   *   it is treated as missing and never sent anywhere.
   * The Gemini key itself, notes, reminders, memory, and every other
   * setting are left untouched.
   */
  static void normalizeGeminiOnly(Context context) {
    if (context == null) return;
    SharedPreferences prefs = get(context);
    SharedPreferences.Editor editor = prefs.edit();
    boolean dirty = false;

    for (String key : OBSOLETE_PREF_KEYS) {
      if (prefs.contains(key)) {
        editor.remove(key);
        dirty = true;
      }
    }
    if (CredentialVault.hasObsoleteProviderTokens(prefs)) {
      CredentialVault.clearObsoleteProviderTokens(editor);
      dirty = true;
    }
    // v2.4.0: removed 3D cloud keys; wipe any stored values.
    CredentialVault.clearAll3dKeys(editor);
    dirty = true;

    if (prefs.contains("model")) {
      String normalized = normalizeModelName(prefs.getString("model", ""));
      if (!normalized.equals(prefs.getString("model", ""))) {
        editor.putString("model", normalized);
        dirty = true;
      }
    }
    if (!GeminiAccess.PROVIDER_GEMINI.equals(prefs.getString("provider", ""))) {
      editor.putString("provider", GeminiAccess.PROVIDER_GEMINI);
      dirty = true;
    }
    if (prefs.contains(FALLBACK_MODEL)) {
      String normalized = normalizeModelName(prefs.getString(FALLBACK_MODEL, ""));
      if (!normalized.equals(prefs.getString(FALLBACK_MODEL, ""))) {
        editor.putString(FALLBACK_MODEL, normalized);
        dirty = true;
      }
    }
    if (prefs.contains(GEMINI_DISCOVERED_MODELS)) {
      List<String> filtered = geminiDiscoveredModels(context);
      org.json.JSONArray arr = new org.json.JSONArray();
      for (String m : filtered) arr.put(m);
      if (!arr.toString().equals(prefs.getString(GEMINI_DISCOVERED_MODELS, "[]"))) {
        if (filtered.isEmpty()) editor.remove(GEMINI_DISCOVERED_MODELS);
        else editor.putString(GEMINI_DISCOVERED_MODELS, arr.toString());
        dirty = true;
      }
    }

    // A primary key that is not Gemini-format (saved by an older
    // multi-provider build) counts as "no key": clear it locally so it
    // can never be sent to Google or anywhere else. If it cannot be
    // decrypted we leave it alone; hasValidPrimaryKey already reports
    // it as missing.
    try {
      String primary = CredentialVault.read(prefs);
      if (primary != null && !primary.trim().isEmpty() && !GeminiAccess.isGeminiKey(primary)) {
        editor.remove("keyCipher").remove("keyIv");
        dirty = true;
      }
    } catch (Exception ignored) { }

    if (dirty) editor.apply();
  }

  private JarvisPrefs() {}
}
