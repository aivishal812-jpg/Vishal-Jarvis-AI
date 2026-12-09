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
  static final String DEFAULT_DUAL_BRAIN_MODEL = "openai/gpt-4o";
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
