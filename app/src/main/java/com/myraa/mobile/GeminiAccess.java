package com.myraa.mobile;

import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * Gemini-only credential checks, model detection/selection, Live tokens,
 * WAV transcription, and safe errors. The app runs solely on the user's
 * main Google Gemini API key; any other key format is rejected locally
 * and is never sent to any endpoint.
 */
public final class GeminiAccess {
  public static final String PROVIDER_GEMINI = "gemini";

  public static final String USER_AGENT = "VishalJarvis/2.1 (Android)";

  public static final String DEFAULT_GEMINI_MODEL = "gemini-2.5-flash";
  public static final String[] PREFERRED_GEMINI_MODELS = {
    "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-3-flash-preview", "gemini-3.1-flash-lite",
    "gemini-2.0-flash", "gemini-2.5-pro", "gemini-2.0-flash-lite"
  };

  /** Shown when a saved/pasted key is not a Gemini key. */
  static final String GEMINI_KEY_REQUIRED_MESSAGE =
    "এই অ্যাপ এখন শুধু Google Gemini API Key দিয়েই চলে। Settings (⚙️)-এ Google AI Studio থেকে নেওয়া Gemini API Key (AIza… বা AQ.… দিয়ে শুরু) পেস্ট করে Save চাপো। "
    + "This app now runs only with a Google Gemini API key. Paste a Gemini key from Google AI Studio (starts with AIza… or AQ.…) in Settings and tap Save.";

  public interface Connections { HttpsURLConnection open(URL url) throws IOException; }
  public interface ConnectionObserver { void opened(HttpsURLConnection connection); }
  private final Connections connections;
  public GeminiAccess() { this(url -> (HttpsURLConnection) url.openConnection()); }
  public GeminiAccess(Connections connections) { this.connections = connections; }

  public static final class VerificationResult {
    public final String provider;
    public final String model;
    public final boolean autoDetectedModel;
    public final List<String> availableModels;
    public VerificationResult(String provider, String model, boolean autoDetectedModel, List<String> availableModels) {
      this.provider = provider;
      this.model = model;
      this.autoDetectedModel = autoDetectedModel;
      this.availableModels = availableModels;
    }
    public String providerLabel() {
      return "Google Gemini";
    }
  }

  public static final class Failure extends Exception {
    public final String code;
    public final int status;
    public final String providerCode;
    public final String failedGeneration;
    public Failure(String code, int status, String message) {
      this(code, status, message, "", "");
    }
    public Failure(String code, int status, String message, String providerCode, String failedGeneration) {
      super(message);
      this.code = code;
      this.status = status;
      this.providerCode = providerCode == null ? "" : providerCode;
      this.failedGeneration = failedGeneration == null ? "" : failedGeneration;
    }
  }

  /**
   * Ordered Gemini fallback models for automatic 404/429/5xx recovery,
   * capped at 3 so one failure cannot cascade into a minutes-long stall.
   */
  public static List<String> geminiFallbackCandidates(String currentModel) {
    List<String> out = new ArrayList<>();
    for (String candidate : PREFERRED_GEMINI_MODELS) {
      if (out.size() >= 3) break;
      if (currentModel == null || !candidate.equalsIgnoreCase(currentModel.trim())) {
        out.add(candidate);
      }
    }
    return out;
  }

  /** True for Gemini model ids ("gemini-2.5-flash", optionally "models/…"). */
  public static boolean isGeminiModel(String model) {
    if (model == null) return false;
    String m = model.trim().replaceFirst("^models/", "").toLowerCase(Locale.ROOT);
    return m.startsWith("gemini-") && m.matches("[a-z0-9._-]{3,100}");
  }

  /**
   * Smart Gemini task router across models available to the user's API key:
   * picks Pro/strongest Flash for complex coding/math/reasoning, and fast
   * Flash/Flash-Lite for quick chat. Non-Gemini entries in a stale
   * discovered list are ignored.
   */
  public static String pickSmartGeminiModel(String prompt, List<String> discovered, boolean coding, boolean math, boolean hasMedia) {
    List<String> pool = new ArrayList<>();
    if (discovered != null) {
      for (String d : discovered) {
        if (isGeminiModel(d) && !pool.contains(d.trim())) pool.add(d.trim());
      }
    }
    if (pool.isEmpty()) pool.addAll(Arrays.asList(PREFERRED_GEMINI_MODELS));
    String p = prompt == null ? "" : prompt.trim();
    boolean heavy = coding || math || hasMedia || p.length() >= 140;
    String[] order = heavy
      ? new String[] { "gemini-2.5-pro", "gemini-2.5-flash", "gemini-3-flash-preview", "gemini-2.0-flash", "gemini-2.5-flash-lite" }
      : new String[] { "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-3-flash-preview", "gemini-2.0-flash", "gemini-2.5-pro" };
    for (String pref : order) {
      for (String avail : pool) {
        if (avail.equalsIgnoreCase(pref)) return avail;
      }
    }
    for (String pref : order) {
      for (String avail : pool) {
        if (avail.toLowerCase(Locale.ROOT).startsWith(pref.toLowerCase(Locale.ROOT))) return avail;
      }
    }
    return pickBestGeminiModel(pool);
  }

  public static String pickBestGeminiModel(List<String> available) {
    if (available == null || available.isEmpty()) return "";
    List<String> pool = new ArrayList<>();
    for (String avail : available) {
      if (isGeminiModel(avail)) pool.add(avail.trim());
    }
    if (pool.isEmpty()) return "";
    for (String pref : PREFERRED_GEMINI_MODELS) {
      for (String avail : pool) {
        if (avail.equalsIgnoreCase(pref)) return avail;
      }
    }
    for (String pref : PREFERRED_GEMINI_MODELS) {
      for (String avail : pool) {
        if (avail.toLowerCase(Locale.ROOT).startsWith(pref.toLowerCase(Locale.ROOT))) return avail;
      }
    }
    for (String avail : pool) {
      if (avail.toLowerCase(Locale.ROOT).contains("flash")) return avail;
    }
    return pool.get(0);
  }

  /**
   * Extracts a clean API key even if the user pasted an .env assignment
   * (`GEMINI_API_KEY=AIza…`), a `Bearer …` prefix, surrounding quotes, or
   * invisible whitespace. A non-Gemini value is returned cleaned but
   * unchanged in substance, so {@link #isGeminiKey} can reject it.
   */
  public static String sanitizeKey(String rawKey) {
    if (rawKey == null) return "";
    String s = rawKey.replaceAll("[\\u200B-\\u200D\\uFEFF]", "").trim();
    if (s.isEmpty()) return "";
    // A Gemini token anywhere in the pasted text wins outright, so an
    // "=" inside/after the key can never be mistaken for an env assignment.
    java.util.regex.Matcher token = java.util.regex.Pattern
      .compile("(AIza[A-Za-z0-9._-]{20,200}|AQ\\.[A-Za-z0-9._-]{10,300})")
      .matcher(s);
    if (token.find()) return token.group(1);
    // Strip leading environment variable or label prefix such as "GEMINI_API_KEY = "
    int eq = s.indexOf('=');
    if (eq > 0 && eq < 40) {
      String lhs = s.substring(0, eq).trim();
      if (lhs.matches("(?i)[A-Z0-9_\\s-]{2,38}")) {
        s = s.substring(eq + 1).trim();
      }
    } else if (s.regionMatches(true, 0, "Bearer ", 0, 7)) {
      s = s.substring(7).trim();
    }
    // Strip surrounding quotes or backticks
    while (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\""))
        || (s.startsWith("'") && s.endsWith("'"))
        || (s.startsWith("`") && s.endsWith("`")))) {
      s = s.substring(1, s.length() - 1).trim();
    }
    return s.replaceAll("\\s+", "");
  }

  /**
   * True only for Google Gemini API key formats: classic AI Studio keys
   * (`AIza…`) and newer Google auth keys (`AQ.…`). Everything else is
   * treated as "no Gemini key saved" and must never be sent anywhere.
   */
  public static boolean isGeminiKey(String rawKey) {
    String key = sanitizeKey(rawKey);
    return key.matches("AIza[A-Za-z0-9._-]{20,200}")
      || key.matches("AQ\\.[A-Za-z0-9._-]{10,300}");
  }

  /** Concise human-friendly display badge for the active Gemini model. */
  public static String shortModelLabel(String model) {
    String m = model == null ? "" : model.trim().replaceFirst("^models/", "");
    if (m.isEmpty() || !isGeminiModel(m)) return "Gemini 2.5 Flash";
    String pretty = m.replaceFirst("(?i)^gemini-", "Gemini ")
      .replace("-preview", "")
      .replace("-", " ");
    String[] parts = pretty.split("\\s+");
    StringBuilder sb = new StringBuilder();
    for (String part : parts) {
      if (part.isEmpty()) continue;
      if (sb.length() > 0) sb.append(' ');
      sb.append(Character.toUpperCase(part.charAt(0))).append(part.substring(1));
    }
    return sb.toString();
  }

  /** Safe, user-facing error for a Gemini HTTP failure. Never echoes the key. */
  public static Failure failure(int status, String payload) {
    String reason = "", message = "", providerCode = "";
    try {
      JSONObject root = new JSONObject(payload == null ? "" : payload);
      JSONObject error = root.optJSONObject("error");
      if (error != null) {
        providerCode = error.optString("code", "");
        message = error.optString("message", providerCode);
        JSONArray details = error.optJSONArray("details");
        if (details != null) for (int i = 0; i < details.length(); i++) {
          JSONObject detail = details.optJSONObject(i);
          if (detail != null && !detail.optString("reason").isEmpty()) { reason = detail.optString("reason"); break; }
        }
      } else {
        message = root.optString("message", root.optString("error", ""));
      }
    } catch (JSONException ignored) {
      String trimmedPayload = payload == null ? "" : payload.trim();
      if (!trimmedPayload.isEmpty() && !trimmedPayload.toLowerCase(Locale.ROOT).startsWith("<")) {
        message = cutSafe(trimmedPayload);
      }
    }

    // A quota/billing exhaustion (HTTP 429) cannot be fixed by waiting or
    // rotating Gemini models, unlike a transient rate limit.
    String quotaText = (providerCode + " " + reason + " " + message).toLowerCase(Locale.ROOT);
    if (quotaText.contains("insufficient_quota") || quotaText.contains("billing_not_active")
        || quotaText.contains("exceeded your current quota")) {
      return new Failure("INSUFFICIENT_QUOTA", status,
        "Google Gemini says this key's project has no remaining quota/credit (insufficient_quota). The key itself is recognised, but chat will fail until quota/billing is restored for the Google project, or you save another Gemini key in Settings.",
        providerCode.isEmpty() ? "insufficient_quota" : providerCode, "");
    }
    if (status == 408 || status == 409) return new Failure("PROVIDER_BUSY", status, "Google Gemini was busy or the request timed out. Your key and conversation were kept. Try again.");
    if (status == 413) return new Failure("PAYLOAD_TOO_LARGE", status, "Google Gemini rejected the request because it exceeded the model's token limit. Try a shorter request or switch Gemini models in Settings.");
    if (status == 429) return new Failure("QUOTA_EXCEEDED", status, "Google Gemini is rate-limiting this key right now (quota or too many requests). Your key is still valid; wait a moment or try another Gemini model in Settings.");
    if (status >= 500) return new Failure("PROVIDER_UNAVAILABLE", status, "Google Gemini is temporarily unavailable. Your key and conversation were kept. Try again later.");

    Map<String,String> known = new LinkedHashMap<>();
    known.put("ACCOUNT_STATE_INVALID", "Google says the service account linked to this key is disabled or deleted. Create a key linked to an active service account in Google AI Studio, or have your project administrator restore it.");
    known.put("CONSUMER_SUSPENDED", "Google says this key's project or consumer is suspended. Resolve its status in Google AI Studio or Google Cloud, then check the key again. Changing Vishal Jarvis's model cannot repair a suspended project.");
    known.put("API_KEY_INVALID", "Google says this API key is invalid. Create a replacement in Google AI Studio and enter it only in the key field.");
    known.put("API_KEY_EXPIRED", "Google says this API key has expired. Create a replacement in Google AI Studio.");
    known.put("API_KEY_SERVICE_BLOCKED", "This key is not allowed to use the Gemini API. Check its API restrictions and linked project in Google Cloud.");
    known.put("SERVICE_DISABLED", "The Gemini API is disabled for this key's project. Enable the Generative Language API in Google Cloud.");
    known.put("API_KEY_HTTP_REFERRER_BLOCKED", "This key's website restrictions do not permit this Android app. Review its application restrictions in Google Cloud.");
    known.put("API_KEY_IP_ADDRESS_BLOCKED", "Google blocked this key because of its allowed IP addresses. Review its application restrictions in Google Cloud.");
    known.put("API_KEY_ANDROID_APP_BLOCKED", "This key's Android application restrictions do not match Vishal Jarvis's package and signing certificate. Review them in Google Cloud.");
    for (Map.Entry<String,String> entry : known.entrySet()) {
      if (entry.getKey().equals(reason) || message.contains(entry.getKey())) return new Failure(entry.getKey(), status, entry.getValue());
    }
    String lower = message.toLowerCase(Locale.ROOT);
    if (lower.contains("leaked") || lower.contains("exposed")) return new Failure("API_KEY_LEAKED", status, "Google blocked this key as exposed. Replace it in Google AI Studio and paste the new key only into Vishal Jarvis's key field, never into chat.");
    if (lower.contains("api key not valid")) return new Failure("API_KEY_INVALID", status, known.get("API_KEY_INVALID"));
    if (status == 404) return new Failure("MODEL_UNAVAILABLE", status, "Google could not find this model for your key. Check the model identifier in Settings or choose a Gemini model available to your project.");
    if (status == 401 || status == 403) return new Failure("GOOGLE_ACCESS_DENIED", status, "Google denied this key or project access. Check its project, linked service account and API restrictions in Google AI Studio or Google Cloud.");
    return new Failure("GOOGLE_HTTP_ERROR", status,
      "Google returned HTTP " + status + (message.isEmpty() ? ". Your key and conversation were kept." : ": " + cutSafe(message)),
      providerCode, "");
  }

  private static String cutSafe(String msg) {
    String clean = msg.replaceAll("[\\r\\n]+", " ").trim();
    return clean.length() > 140 ? clean.substring(0, 140) + "…" : clean;
  }

  public void verify(String key, String model, ConnectionObserver observer) throws Exception {
    verifyAndDetectModel(key, model, observer);
  }

  /**
   * Verifies the main Gemini API key and auto-detects the best working
   * Gemini model. A non-Gemini key is rejected locally, before any
   * network call, with a clear message to add a Gemini key.
   */
  public VerificationResult verifyAndDetectModel(String rawKey, String requestedModel, ConnectionObserver observer) throws Exception {
    String key = sanitizeKey(rawKey);
    if (key.isEmpty()) {
      throw new Failure("KEY_FORMAT_INVALID", 0,
        "Gemini API Key দাও — Google AI Studio থেকে নেওয়া AIza… বা AQ.… দিয়ে শুরু হওয়া key Settings-এ পেস্ট করে Save চাপো। "
        + "Enter a complete Gemini API key (starts with AIza… or AQ.…) from Google AI Studio, without spaces.");
    }
    if (!isGeminiKey(key)) {
      throw new Failure("GEMINI_KEY_REQUIRED", 0, GEMINI_KEY_REQUIRED_MESSAGE);
    }
    return verifyGemini(key, requestedModel == null ? "" : requestedModel.trim(), observer);
  }

  /**
   * Opens response/error stream and transparently unzips GZIP by inspecting magic bytes (0x1f 0x8b)
   * as well as Content-Encoding header so compressed streams never fail JSON parsing.
   */
  public static InputStream openBodyStream(HttpsURLConnection connection, boolean error) throws IOException {
    InputStream raw = error ? connection.getErrorStream() : connection.getInputStream();
    if (raw == null) return null;
    BufferedInputStream buffered = (raw instanceof BufferedInputStream)
      ? (BufferedInputStream) raw
      : new BufferedInputStream(raw, 8192);
    buffered.mark(4);
    int b0 = buffered.read();
    int b1 = buffered.read();
    buffered.reset();
    if (b0 == 0x1f && b1 == 0x8b) {
      return new java.util.zip.GZIPInputStream(buffered);
    }
    return buffered;
  }

  private VerificationResult verifyGemini(String key, String requestedModel, ConnectionObserver observer) throws Exception {
    String candidateModel = requestedModel == null ? "" : requestedModel.trim().replaceFirst("^models/", "");
    boolean autoSwitched = false;
    if (!isGeminiModel(candidateModel)) {
      candidateModel = DEFAULT_GEMINI_MODEL;
      autoSwitched = true;
    }
    try {
      checkSingleGeminiModel(key, candidateModel, observer);
      return new VerificationResult(PROVIDER_GEMINI, candidateModel, autoSwitched, Collections.singletonList(candidateModel));
    } catch (Failure err) {
      if (err.status != 404 && !"MODEL_CHAT_UNSUPPORTED".equals(err.code)) throw err;
      // Model not found for this Gemini key: auto-detect from Google's full models list
      List<String> available = listGeminiModels(key, observer);
      String picked = pickBestGeminiModel(available);
      if (!picked.isEmpty()) {
        return new VerificationResult(PROVIDER_GEMINI, picked, true, available);
      }
      throw err;
    }
  }

  private void checkSingleGeminiModel(String key, String model, ConnectionObserver observer) throws Exception {
    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false); connection.setRequestMethod("GET");
      connection.setConnectTimeout(10000); connection.setReadTimeout(12000);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("x-goog-api-key", key);
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) throw failure(status, read(connection.getErrorStream(), 65536));
      JSONObject metadata = new JSONObject(read(connection.getInputStream(), 65536));
      JSONArray methods = metadata.optJSONArray("supportedGenerationMethods");
      boolean supported = false;
      if (methods != null) for (int i = 0; i < methods.length(); i++) if ("generateContent".equals(methods.optString(i))) supported = true;
      if (!supported) throw new Failure("MODEL_CHAT_UNSUPPORTED", 200, "This model does not support this app's text chat API. Choose a Gemini text model with generateContent support.");
    } finally { if (connection != null) connection.disconnect(); if (observer != null) observer.opened(null); }
  }

  public List<String> listGeminiModels(String key, ConnectionObserver observer) {
    HttpsURLConnection connection = null;
    List<String> out = new ArrayList<>();
    if (!isGeminiKey(key)) return out;
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false); connection.setRequestMethod("GET");
      connection.setConnectTimeout(10000); connection.setReadTimeout(14000);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("x-goog-api-key", sanitizeKey(key));
      if (connection.getResponseCode() != 200) return out;
      // Google's /v1beta/models response routinely exceeds 100 KB — allow up to 1 MB so discovery never silently truncates!
      JSONObject root = new JSONObject(read(connection.getInputStream(), 1048576));
      JSONArray models = root.optJSONArray("models");
      if (models == null) return out;
      for (int i = 0; i < models.length(); i++) {
        JSONObject m = models.optJSONObject(i);
        if (m == null) continue;
        JSONArray methods = m.optJSONArray("supportedGenerationMethods");
        boolean ok = false;
        if (methods != null) for (int j = 0; j < methods.length(); j++) if ("generateContent".equals(methods.optString(j))) ok = true;
        String name = m.optString("name", "").replaceFirst("^models/", "");
        String low = name.toLowerCase(Locale.ROOT);
        if (ok && low.startsWith("gemini-") && !low.contains("tts") && !low.contains("image")
            && !low.contains("audio") && !low.contains("embed") && !low.contains("robotics") && !low.contains("computer-use")) {
          out.add(name);
        }
      }
    } catch (Exception ignored) {
    } finally { if (connection != null) connection.disconnect(); if (observer != null) observer.opened(null); }
    return out;
  }

  /** Mint a single-use Live-only credential. The durable key never enters WebView. */
  public String createLiveToken(String key, ConnectionObserver observer) throws Exception {
    if (!isGeminiKey(key)) {
      throw new Failure("GEMINI_KEY_REQUIRED", 0, GEMINI_KEY_REQUIRED_MESSAGE);
    }
    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/auth_tokens"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false); connection.setRequestMethod("POST");
      connection.setConnectTimeout(10000); connection.setReadTimeout(12000); connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("x-goog-api-key", sanitizeKey(key));
      java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
      iso.setTimeZone(TimeZone.getTimeZone("UTC")); long now = System.currentTimeMillis();
      JSONObject body = new JSONObject().put("uses", 1).put("expireTime", iso.format(new Date(now + 30*60*1000)))
        .put("newSessionExpireTime", iso.format(new Date(now + 60*1000)));
      try (OutputStream out = connection.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) throw failure(status, read(connection.getErrorStream(), 65536));
      String token = new JSONObject(read(connection.getInputStream(), 65536)).optString("name");
      if (!token.startsWith("auth_tokens/") || token.length() > 8192) throw new IOException("Invalid Live token response.");
      return token;
    } finally { if (connection != null) connection.disconnect(); if (observer != null) observer.opened(null); }
  }

  /**
   * Transcribes a short 16kHz WAV speech clip with Gemini Flash audio
   * input. Returns "" (so callers fall back to on-device speech) when the
   * clip is empty or the saved key is not a Gemini key.
   */
  public String transcribeWavAudio(String key, byte[] wavBytes, String langHint, ConnectionObserver observer) throws Exception {
    String cleanKey = sanitizeKey(key);
    if (!isGeminiKey(cleanKey) || wavBytes == null || wavBytes.length <= 44) return "";
    String cleanLang = langHint == null ? "bn" : langHint.split("[-_]")[0].trim().toLowerCase(Locale.ROOT);
    if (cleanLang.length() != 2) cleanLang = "bn";

    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/models/" + DEFAULT_GEMINI_MODEL + ":generateContent"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(20000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("x-goog-api-key", cleanKey);
      String audioB64 = java.util.Base64.getEncoder().encodeToString(wavBytes);
      JSONArray parts = new JSONArray()
        .put(new JSONObject().put("inline_data", new JSONObject().put("mime_type", "audio/wav").put("data", audioB64)))
        .put(new JSONObject().put("text", "Transcribe the exact spoken words verbatim in their original language (expected language code: " + cleanLang + "; Bengali, Hindi, or English). Output ONLY the transcript text with no quotes or notes. If only silence or background noise, output an empty string."));
      JSONObject body = new JSONObject()
        .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", parts)))
        .put("generationConfig", new JSONObject().put("temperature", 0.0).put("maxOutputTokens", 180));
      try (OutputStream out = connection.getOutputStream()) {
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        throw failure(status, read(openBodyStream(connection, true), 65536));
      }
      JSONObject root = new JSONObject(read(openBodyStream(connection, false), 131072));
      JSONArray cands = root.optJSONArray("candidates");
      if (cands == null || cands.length() == 0) return "";
      JSONObject content = cands.optJSONObject(0) != null ? cands.optJSONObject(0).optJSONObject("content") : null;
      JSONArray outParts = content != null ? content.optJSONArray("parts") : null;
      if (outParts == null || outParts.length() == 0) return "";
      StringBuilder sb = new StringBuilder();
      for (int i = 0; i < outParts.length(); i++) {
        JSONObject p = outParts.optJSONObject(i);
        if (p != null && p.has("text")) sb.append(p.optString("text", ""));
      }
      return sb.toString().trim();
    } finally {
      if (connection != null) connection.disconnect();
      if (observer != null) observer.opened(null);
    }
  }

  private static String read(InputStream input, int limit) throws IOException {
    if (input == null) return "";
    try (InputStream source = input; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[4096]; int count;
      while ((count = source.read(buffer)) != -1) {
        if (out.size() + count > limit) throw new IOException("Response exceeds the size limit.");
        out.write(buffer, 0, count);
      }
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
  }
}
