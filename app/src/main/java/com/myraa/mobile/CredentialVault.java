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
 * Gemini API key; the Gemini key is the only stored credential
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
  /** Deletes secondary AI-provider tokens; never touches the Gemini key. */
  static void clearObsoleteProviderTokens(SharedPreferences.Editor editor) {
    if (editor == null) return;
    editor.remove("ghTokenCipher").remove("ghTokenIv")
      .remove("orTokenCipher").remove("orTokenIv");
  }
  // v2.4.0: 3D cloud keys removed; stored values are wiped on upgrade.
  static void clearAll3dKeys(SharedPreferences.Editor editor) {
    if (editor == null) return;
    editor.remove("hfTokenCipher").remove("hfTokenIv");
    String[] providers = new String[] { "sketchfab", "meshy", "tripo", "rodin", "studio3d", "cesium" };
    for (String p : providers) {
      editor.remove("k3d_" + p + "_c").remove("k3d_" + p + "_iv");
    }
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
