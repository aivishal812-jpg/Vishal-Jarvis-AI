package com.myraa.mobile;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.net.wifi.WifiNetworkSuggestion;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Hardware-backed AES-256-GCM Wi-Fi Password Vault & official Android Wi-Fi Reconnect helper.
 * Passwords are encrypted at rest via AndroidKeyStore and NEVER included in metadata snapshots,
 * logs, or cloud LLM prompts/tool responses. Reconnect uses Android 11+ ACTION_WIFI_ADD_NETWORKS
 * and Android 10+ WifiNetworkSuggestion (zero root, zero location permission).
 */
final class WifiVaultStore {
  private static final String KEY_ALIAS = "vishal.jarvis.wifi.v1";
  private static final String PREF_CIPHER = "pro.wifi_vault.cipher";
  private static final String PREF_IV = "pro.wifi_vault.iv";
  private static final int MAX_NETWORKS = 30;
  private static final List<String> VALID_SECURITIES = Arrays.asList("WPA2", "WPA3", "OPEN");

  static final class WifiEntry {
    final String id;
    final String ssid;
    final String password;
    final String security;
    final String label;
    final long updatedAt;

    WifiEntry(String id, String ssid, String password, String security, String label, long updatedAt) {
      this.id = id;
      this.ssid = ssid;
      this.password = password;
      this.security = security;
      this.label = label;
      this.updatedAt = updatedAt;
    }

    /** Safe public metadata (NEVER contains the plaintext password). */
    JSONObject toSafeMetadata() throws JSONException {
      return new JSONObject()
        .put("id", id)
        .put("ssid", ssid)
        .put("security", security)
        .put("label", label)
        .put("hasPassword", password != null && !password.isEmpty())
        .put("updatedAt", updatedAt);
    }

    /** Full record ONLY for local on-device display after biometric/screen-lock verification. */
    JSONObject toRevealedJson() throws JSONException {
      return toSafeMetadata()
        .put("password", password)
        .put("qrString", buildWifiQrString(ssid, password, security));
    }
  }

  private static SecretKey key() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (store.containsAlias(KEY_ALIAS)) return (SecretKey) store.getKey(KEY_ALIAS, null);
    KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    generator.init(new KeyGenParameterSpec.Builder(
        KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
      .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
      .build());
    return generator.generateKey();
  }

  private static synchronized JSONArray loadDecryptedRaw(Context context) {
    android.content.SharedPreferences prefs = JarvisPrefs.get(context);
    if (!prefs.contains(PREF_CIPHER) || !prefs.contains(PREF_IV)) return new JSONArray();
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      byte[] iv = Base64.decode(prefs.getString(PREF_IV, ""), Base64.NO_WRAP);
      byte[] ct = Base64.decode(prefs.getString(PREF_CIPHER, ""), Base64.NO_WRAP);
      cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
      String plain = new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
      return new JSONArray(plain);
    } catch (Exception ignored) {
      return new JSONArray();
    }
  }

  private static synchronized void saveEncryptedRaw(Context context, JSONArray arr) throws Exception {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key());
    byte[] ct = cipher.doFinal(arr.toString().getBytes(StandardCharsets.UTF_8));
    JarvisPrefs.get(context).edit()
      .putString(PREF_CIPHER, Base64.encodeToString(ct, Base64.NO_WRAP))
      .putString(PREF_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
      .commit();
  }

  static String normalizeSecurity(String raw) {
    if (raw == null) return "WPA2";
    String s = raw.trim().toUpperCase(Locale.ROOT);
    if ("WPA3".equals(s) || "SAE".equals(s)) return "WPA3";
    if ("OPEN".equals(s) || "NONE".equals(s) || "NOPASS".equals(s)) return "OPEN";
    return "WPA2";
  }

  /** Pure validation so both runtime storage and JVM unit tests enforce identical rules. */
  static WifiEntry validateAndBuild(String existingId, String rawSsid, String rawPassword, String rawSecurity, String rawLabel) {
    String ssid = sanitizeControl(rawSsid).trim();
    if (ssid.isEmpty() || ssid.length() > 32) {
      throw new IllegalArgumentException("সঠিক Wi-Fi নাম (SSID, ১–৩২ অক্ষর) দাও।");
    }
    String security = normalizeSecurity(rawSecurity);
    if (!VALID_SECURITIES.contains(security)) security = "WPA2";
    String password = rawPassword == null ? "" : rawPassword.replaceAll("[\\r\\n]", "");
    if ("OPEN".equals(security)) {
      password = "";
    } else {
      if (password.length() < 8 || password.length() > 63) {
        throw new IllegalArgumentException("WPA2/WPA3 Wi-Fi পাসওয়ার্ড কমপক্ষে ৮ থেকে ৬৩ অক্ষরের হতে হবে।");
      }
    }
    String label = sanitizeControl(rawLabel).trim();
    if (label.length() > 40) label = label.substring(0, 40);
    String id = (existingId != null && !existingId.trim().isEmpty())
      ? existingId.trim()
      : "wifi-" + UUID.randomUUID().toString().substring(0, 7);
    return new WifiEntry(id, ssid, password, security, label, System.currentTimeMillis());
  }

  static synchronized JSONObject save(Context context, String rawSsid, String rawPassword, String rawSecurity, String rawLabel) throws Exception {
    JSONArray arr = loadDecryptedRaw(context);
    String cleanSsid = sanitizeControl(rawSsid).trim();
    String existingId = null;
    int existingIdx = -1;
    for (int i = 0; i < arr.length(); i++) {
      JSONObject o = arr.optJSONObject(i);
      if (o != null && cleanSsid.equalsIgnoreCase(o.optString("ssid", ""))) {
        existingId = o.optString("id", "");
        existingIdx = i;
        break;
      }
    }
    WifiEntry entry = validateAndBuild(existingId, rawSsid, rawPassword, rawSecurity, rawLabel);
    JSONObject stored = new JSONObject()
      .put("id", entry.id)
      .put("ssid", entry.ssid)
      .put("password", entry.password)
      .put("security", entry.security)
      .put("label", entry.label)
      .put("updatedAt", entry.updatedAt);

    JSONArray next = new JSONArray();
    for (int i = 0; i < arr.length(); i++) {
      if (i == existingIdx) continue;
      next.put(arr.get(i));
    }
    while (next.length() >= MAX_NETWORKS) {
      JSONArray trimmed = new JSONArray();
      for (int i = 1; i < next.length(); i++) trimmed.put(next.get(i));
      next = trimmed;
    }
    next.put(stored);
    saveEncryptedRaw(context, next);
    return entry.toSafeMetadata();
  }

  /** Returns ONLY safe metadata (NEVER plaintext passwords) for UI list and state(). */
  static synchronized JSONArray listMetadata(Context context) {
    JSONArray raw = loadDecryptedRaw(context);
    JSONArray out = new JSONArray();
    for (int i = raw.length() - 1; i >= 0; i--) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      try {
        out.put(fromJson(o).toSafeMetadata());
      } catch (JSONException ignored) {}
    }
    return out;
  }

  /** Decrypts a matching entry in memory ONLY for biometric-verified reveal or direct OS reconnect. */
  static synchronized WifiEntry find(Context context, String idOrQuery) {
    JSONArray raw = loadDecryptedRaw(context);
    if (raw.length() == 0) return null;
    String q = idOrQuery == null ? "" : idOrQuery.trim();
    if (q.isEmpty()) {
      // Default to most recently saved network when the user says "my wifi" without specifying SSID
      JSONObject latest = raw.optJSONObject(raw.length() - 1);
      return latest == null ? null : fromJson(latest);
    }
    String low = q.toLowerCase(Locale.ROOT);
    // 1. Exact ID or exact SSID/label match
    for (int i = raw.length() - 1; i >= 0; i--) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      if (q.equals(o.optString("id")) || low.equals(o.optString("ssid").toLowerCase(Locale.ROOT))
          || (!o.optString("label").isEmpty() && low.equals(o.optString("label").toLowerCase(Locale.ROOT)))) {
        return fromJson(o);
      }
    }
    // 2. Partial substring or Bengali/English phonetic match
    String qKey = BengaliPhonetics.phoneticKey(low);
    for (int i = raw.length() - 1; i >= 0; i--) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      String hay = (o.optString("ssid") + " " + o.optString("label")).toLowerCase(Locale.ROOT);
      if (hay.contains(low)) return fromJson(o);
      if (!qKey.isEmpty() && BengaliPhonetics.phoneticKey(hay).contains(qKey)) return fromJson(o);
    }
    return raw.length() == 1 ? fromJson(raw.optJSONObject(0)) : null;
  }

  static synchronized boolean remove(Context context, String idOrSsid) {
    if (idOrSsid == null || idOrSsid.trim().isEmpty()) return false;
    String needle = idOrSsid.trim();
    JSONArray raw = loadDecryptedRaw(context);
    JSONArray next = new JSONArray();
    boolean removed = false;
    for (int i = 0; i < raw.length(); i++) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      if (needle.equals(o.optString("id")) || needle.equalsIgnoreCase(o.optString("ssid"))) {
        removed = true;
      } else {
        next.put(o);
      }
    }
    if (removed) {
      try { saveEncryptedRaw(context, next); } catch (Exception ignored) {}
    }
    return removed;
  }

  /**
   * Reconnects / saves the Wi-Fi credentials directly into Android Wi-Fi using official APIs:
   * - Android 11+ (API 30+): Settings.ACTION_WIFI_ADD_NETWORKS (native OS Save & Connect dialog)
   * - Android 10+ (API 29+): WifiManager.addNetworkSuggestions (auto-connect suggestion)
   * - Fallback: opens Android Wi-Fi Settings directly.
   */
  static JSONObject connectNetwork(Activity activity, WifiEntry entry) throws JSONException {
    if (entry == null) {
      return new JSONObject().put("ok", false).put("status", "not_found")
        .put("message", "কোনো সেভ করা Wi-Fi পাওয়া যায়নি। আগে Wi-Fi Vault-এ নাম ও পাসওয়ার্ড সেভ করো।");
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      WifiNetworkSuggestion.Builder builder = new WifiNetworkSuggestion.Builder()
        .setSsid(entry.ssid);
      if ("WPA3".equals(entry.security)) {
        builder.setWpa3Passphrase(entry.password);
      } else if ("WPA2".equals(entry.security) && !entry.password.isEmpty()) {
        builder.setWpa2Passphrase(entry.password);
      }
      WifiNetworkSuggestion suggestion = builder.build();

      // Register suggestion so Android can auto-reconnect when in range
      try {
        WifiManager wm = (WifiManager) activity.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) {
          List<WifiNetworkSuggestion> list = new ArrayList<>();
          list.add(suggestion);
          wm.removeNetworkSuggestions(list);
          wm.addNetworkSuggestions(list);
        }
      } catch (RuntimeException ignored) {}

      // On Android 11+ (API 30+), open the official system dialog to save & connect immediately
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        try {
          ArrayList<WifiNetworkSuggestion> suggestions = new ArrayList<>();
          suggestions.add(suggestion);
          Bundle bundle = new Bundle();
          bundle.putParcelableArrayList(Settings.EXTRA_WIFI_NETWORK_LIST, suggestions);
          Intent intent = new Intent(Settings.ACTION_WIFI_ADD_NETWORKS);
          intent.putExtras(bundle);
          activity.startActivity(intent);
          return new JSONObject().put("ok", true).put("status", "wifi_connecting")
            .put("ssid", entry.ssid)
            .put("message", "“" + entry.ssid + "” ওয়াইফাই সেভ ও রিকানেক্ট করার সিস্টেম পপ-আপ খুলে দিয়েছি—Save ট্যাপ করলেই কানেক্ট হয়ে যাবে।");
        } catch (RuntimeException ignored) {}
      }
    }

    openSystemWifiSettings(activity);
    return new JSONObject().put("ok", true).put("status", "settings_opened")
      .put("ssid", entry.ssid)
      .put("message", "Wi-Fi সেটিংস খুলে দিয়েছি—সেখান থেকে “" + entry.ssid + "” ট্যাপ করে কানেক্ট করো।");
  }

  static void openSystemWifiSettings(Activity activity) {
    try {
      activity.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));
    } catch (RuntimeException ignored) {}
  }

  /** Parses standard Android Wi-Fi Share QR text: WIFI:T:WPA;S:MyWifi;P:SecretPass;; */
  static JSONObject parseWifiQr(String raw) throws JSONException {
    if (raw == null) return null;
    String s = raw.trim();
    if (!s.regionMatches(true, 0, "WIFI:", 0, 5)) return null;
    String body = s.substring(5);
    String ssid = "", pass = "", type = "WPA2";
    List<String> parts = splitUnescaped(body, ';');
    for (String part : parts) {
      int colon = indexOfUnescaped(part, ':');
      if (colon <= 0) continue;
      String k = part.substring(0, colon).trim().toUpperCase(Locale.ROOT);
      String v = unescapeQr(part.substring(colon + 1));
      if ("S".equals(k)) ssid = v;
      else if ("P".equals(k)) pass = v;
      else if ("T".equals(k)) type = normalizeSecurity(v);
    }
    if (ssid.trim().isEmpty()) return null;
    return new JSONObject()
      .put("ssid", ssid.trim())
      .put("password", pass)
      .put("security", type);
  }

  static String buildWifiQrString(String ssid, String password, String security) {
    String t = "OPEN".equals(security) ? "nopass" : ("WPA3".equals(security) ? "SAE" : "WPA");
    return "WIFI:T:" + t + ";S:" + escapeQr(ssid) + ";P:" + escapeQr(password) + ";;";
  }

  private static String escapeQr(String v) {
    if (v == null) return "";
    return v.replace("\\", "\\\\").replace(";", "\\;").replace(":", "\\:").replace(",", "\\,");
  }

  private static String unescapeQr(String v) {
    StringBuilder sb = new StringBuilder(v.length());
    boolean esc = false;
    for (int i = 0; i < v.length(); i++) {
      char c = v.charAt(i);
      if (esc) { sb.append(c); esc = false; }
      else if (c == '\\') esc = true;
      else sb.append(c);
    }
    return sb.toString();
  }

  private static List<String> splitUnescaped(String s, char sep) {
    List<String> out = new ArrayList<>();
    StringBuilder cur = new StringBuilder();
    boolean esc = false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (esc) { cur.append('\\').append(c); esc = false; }
      else if (c == '\\') esc = true;
      else if (c == sep) { out.add(cur.toString()); cur.setLength(0); }
      else cur.append(c);
    }
    if (cur.length() > 0) out.add(cur.toString());
    return out;
  }

  private static int indexOfUnescaped(String s, char ch) {
    boolean esc = false;
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (esc) esc = false;
      else if (c == '\\') esc = true;
      else if (c == ch) return i;
    }
    return -1;
  }

  private static WifiEntry fromJson(JSONObject o) {
    return new WifiEntry(
      o.optString("id", ""),
      o.optString("ssid", ""),
      o.optString("password", ""),
      normalizeSecurity(o.optString("security", "WPA2")),
      o.optString("label", ""),
      o.optLong("updatedAt", 0L)
    );
  }

  private static String sanitizeControl(String s) {
    return s == null ? "" : s.replaceAll("[\\p{Cntrl}]", "");
  }

  private WifiVaultStore() {}
}
