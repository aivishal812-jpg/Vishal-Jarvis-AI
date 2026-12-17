package com.myraa.mobile;

import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Encrypted credential storage. The primary slot holds only the main
 * Gemini API key; Hugging Face / 3D-service keys are separate features
 * and are kept as-is. Secondary AI-provider tokens from older builds
 * are only ever cleared (see {@link #clearObsoleteProviderTokens}).
 * The existing Keystore alias and preference format are shared by the
 * UI and jobs.
 */
final class CredentialVault {
  private static final String ALIAS = "myraa.mobile.gemini.v1";
  private static SecretKey key() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
    KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
      .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
    return generator.generateKey();
  }
  static void write(SharedPreferences.Editor editor, String value) throws Exception {
    writeNamed(editor, "keyCipher", "keyIv", value);
  }
  static String read(SharedPreferences prefs) throws Exception {
    return readNamed(prefs, "keyCipher", "keyIv");
  }
  /**
   * True only when a decryptable Gemini-format key is saved. A leftover
   * non-Gemini primary key from an older build counts as missing.
   */
  static boolean hasValidPrimaryKey(SharedPreferences prefs) {
    if (prefs == null || !prefs.contains("keyCipher") || !prefs.contains("keyIv")) return false;
    try {
      return GeminiAccess.isGeminiKey(read(prefs));
    } catch (Exception ignored) {
      return false;
    }
  }
  /** True when secondary AI-provider tokens from an older build are still stored. */
  static boolean hasObsoleteProviderTokens(SharedPreferences prefs) {
    return prefs != null
      && (prefs.contains("ghTokenCipher") || prefs.contains("ghTokenIv")
        || prefs.contains("orTokenCipher") || prefs.contains("orTokenIv"));
  }
  /** Deletes secondary AI-provider tokens; never touches the Gemini/HF/3D keys. */
  static void clearObsoleteProviderTokens(SharedPreferences.Editor editor) {
    if (editor == null) return;
    editor.remove("ghTokenCipher").remove("ghTokenIv")
      .remove("orTokenCipher").remove("orTokenIv");
  }
  static void writeHfToken(SharedPreferences.Editor editor, String value) throws Exception {
    if (value == null || value.trim().isEmpty()) {
      editor.remove("hfTokenCipher").remove("hfTokenIv");
      return;
    }
    writeNamed(editor, "hfTokenCipher", "hfTokenIv", value.trim());
  }
  static String readHfToken(SharedPreferences prefs) {
    try { return readNamed(prefs, "hfTokenCipher", "hfTokenIv"); } catch (Exception e) { return ""; }
  }
  static boolean hasHfToken(SharedPreferences prefs) {
    return prefs != null && prefs.contains("hfTokenCipher") && prefs.contains("hfTokenIv");
  }
  static void write3dKey(SharedPreferences.Editor editor, String provider, String value) throws Exception {
    String p = sanitizeKeyName(provider);
    if (p.isEmpty()) return;
    String ck = "k3d_" + p + "_c";
    String ik = "k3d_" + p + "_iv";
    if (value == null || value.trim().isEmpty()) {
      editor.remove(ck).remove(ik);
      return;
    }
    writeNamed(editor, ck, ik, value.trim());
  }
  static String read3dKey(SharedPreferences prefs, String provider) {
    String p = sanitizeKeyName(provider);
    if (p.isEmpty()) return "";
    try { return readNamed(prefs, "k3d_" + p + "_c", "k3d_" + p + "_iv"); } catch (Exception e) { return ""; }
  }
  static boolean has3dKey(SharedPreferences prefs, String provider) {
    String p = sanitizeKeyName(provider);
    if (p.isEmpty() || prefs == null) return false;
    return prefs.contains("k3d_" + p + "_c") && prefs.contains("k3d_" + p + "_iv");
  }
  static void clearAll3dKeys(SharedPreferences.Editor editor) {
    String[] providers = new String[] { "sketchfab", "meshy", "tripo", "rodin", "studio3d", "cesium" };
    for (String p : providers) {
      editor.remove("k3d_" + p + "_c").remove("k3d_" + p + "_iv");
    }
  }
  private static String sanitizeKeyName(String provider) {
    if (provider == null) return "";
    String clean = provider.trim().toLowerCase(java.util.Locale.ROOT);
    if (clean.equals("sketchfab") || clean.equals("meshy") || clean.equals("tripo")
        || clean.equals("rodin") || clean.equals("studio3d") || clean.equals("cesium")) {
      return clean;
    }
    return "";
  }
  private static void writeNamed(SharedPreferences.Editor editor, String cipherKey, String ivKey, String value) throws Exception {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key());
    editor.putString(cipherKey, Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP))
      .putString(ivKey, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP));
  }
  private static String readNamed(SharedPreferences prefs, String cipherKey, String ivKey) throws Exception {
    if (prefs == null || !prefs.contains(cipherKey) || !prefs.contains(ivKey)) return "";
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(prefs.getString(ivKey, ""), Base64.NO_WRAP)));
    return new String(cipher.doFinal(Base64.decode(prefs.getString(cipherKey, ""), Base64.NO_WRAP)), StandardCharsets.UTF_8);
  }
  private CredentialVault() {}
}
