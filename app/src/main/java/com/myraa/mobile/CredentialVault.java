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

/** The existing Keystore alias and preference format are shared by the UI and jobs. */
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
  static void writeGithubToken(SharedPreferences.Editor editor, String value) throws Exception {
    if (value == null || value.trim().isEmpty()) {
      editor.remove("ghTokenCipher").remove("ghTokenIv");
      return;
    }
    writeNamed(editor, "ghTokenCipher", "ghTokenIv", value.trim());
  }
  static String readGithubToken(SharedPreferences prefs) {
    try { return readNamed(prefs, "ghTokenCipher", "ghTokenIv"); } catch (Exception e) { return ""; }
  }
  static boolean hasGithubToken(SharedPreferences prefs) {
    return prefs != null && prefs.contains("ghTokenCipher") && prefs.contains("ghTokenIv");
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
