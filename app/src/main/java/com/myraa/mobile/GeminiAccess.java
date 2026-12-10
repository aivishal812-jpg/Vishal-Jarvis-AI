package com.myraa.mobile;

import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Metadata-only credential checks, automatic provider/model detection (Gemini, xAI Grok, Groq Cloud), and safe errors. */
public final class GeminiAccess {
  public static final String PROVIDER_GEMINI = "gemini";
  public static final String PROVIDER_GROK = "grok";
  public static final String PROVIDER_GROQ = "groq";
  public static final String PROVIDER_GITHUB = "github";

  public static final String USER_AGENT = "VishalJarvis/2.1 (Android)";

  public static final String[] PREFERRED_GROK_MODELS = {
    "grok-3-mini", "grok-3-fast", "grok-3", "grok-2-latest", "grok-2-1212", "grok-2", "grok-beta"
  };
  public static final String[] PREFERRED_GROQ_MODELS = {
    "llama-3.3-70b-versatile",
    "meta-llama/llama-4-scout-17b-16e-instruct",
    "meta-llama/llama-4-maverick-17b-128e-instruct",
    "qwen/qwen3-32b",
    "openai/gpt-oss-120b",
    "openai/gpt-oss-20b",
    "llama-3.1-8b-instant"
  };
  private static final String[] GROQ_FALLBACK_ORDER = {
    "meta-llama/llama-4-scout-17b-16e-instruct",
    "llama-3.3-70b-versatile",
    "llama-3.1-8b-instant",
    "meta-llama/llama-4-maverick-17b-128e-instruct",
    "qwen/qwen3-32b",
    "openai/gpt-oss-120b"
  };
  public static final String DEFAULT_GEMINI_MODEL = "gemini-2.5-flash";
  public static final String[] PREFERRED_GEMINI_MODELS = {
    "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-3-flash-preview", "gemini-3.1-flash-lite",
    "gemini-2.0-flash", "gemini-2.5-pro", "gemini-2.0-flash-lite"
  };
  /** Curated selective GitHub Models lineup (ChatGPT GPT-4o / 4o-mini + DeepSeek V3 / R1). */
  public static final String[] PREFERRED_GITHUB_MODELS = {
    "openai/gpt-4o",
    "deepseek/DeepSeek-V3-0324",
    "openai/gpt-4o-mini",
    "deepseek/DeepSeek-R1"
  };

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
      if (PROVIDER_GROK.equals(provider)) return "xAI Grok";
      if (PROVIDER_GROQ.equals(provider)) return "Groq";
      if (PROVIDER_GITHUB.equals(provider)) return "GitHub Models";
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

  /** Ordered list of active Groq fallback models (prioritizing high-TPM tool-capable chat models). */
  public static List<String> groqFallbackCandidates(String currentModel) {
    List<String> out = new ArrayList<>();
    for (String candidate : GROQ_FALLBACK_ORDER) {
      if (currentModel == null || !candidate.equalsIgnoreCase(currentModel.trim())) {
        out.add(candidate);
      }
    }
    return out;
  }

  /** Ordered list of live Google Gemini fallback models for automatic 404/429/5xx recovery. */
  public static List<String> geminiFallbackCandidates(String currentModel) {
    List<String> out = new ArrayList<>();
    for (String candidate : PREFERRED_GEMINI_MODELS) {
      if (currentModel == null || !candidate.equalsIgnoreCase(currentModel.trim())) {
        out.add(candidate);
      }
    }
    return out;
  }

  /**
   * Smart real-time Gemini task router across models available to the user's API key:
   * picks Pro/strongest Flash for complex coding/math/reasoning, and fast Flash/Flash-Lite for quick chat.
   */
  public static String pickSmartGeminiModel(String prompt, List<String> discovered, boolean coding, boolean math, boolean hasMedia) {
    List<String> pool = (discovered != null && !discovered.isEmpty()) ? discovered : Arrays.asList(PREFERRED_GEMINI_MODELS);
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

  /**
   * Smart real-time GitHub Models task router strictly across selective ChatGPT + DeepSeek models:
   * - Vision/photo -> ChatGPT GPT-4o
   * - Deep math/proof/reasoning (non-HTML) -> DeepSeek R1
   * - Coding / complex analysis -> DeepSeek V3 (or GPT-4o for HTML builds)
   * - Quick short chat -> ChatGPT GPT-4o Mini
   */
  public static String pickSmartGithubModel(String prompt, boolean coding, boolean math, boolean hasImage, boolean htmlBuild) {
    if (hasImage) return "openai/gpt-4o";
    if (htmlBuild) return "openai/gpt-4o";
    String p = prompt == null ? "" : prompt.trim();
    String low = p.toLowerCase(Locale.ROOT);
    boolean deepReasoning = math
      || low.contains("prove") || low.contains("derive") || low.contains("reason")
      || low.contains("step by step") || low.contains("প্রমাণ") || low.contains("বিশ্লেষণ");
    if (deepReasoning && !coding) return "deepseek/DeepSeek-R1";
    if (coding) return "deepseek/DeepSeek-V3-0324";
    if (p.length() > 0 && p.length() <= 55) return "openai/gpt-4o-mini";
    return "openai/gpt-4o";
  }

  /**
   * Smart real-time Groq Cloud LPU task router across models available to the user's Groq API key:
   * - Vision/photo -> Llama 4 Scout / Maverick (multimodal)
   * - Coding / math / deep analysis -> Llama 3.3 70B Versatile / Qwen 3 32B / Llama 4 Maverick
   * - Fast everyday chat -> Llama 3.3 70B Versatile / Llama 4 Scout / Llama 3.1 8B Instant
   */
  public static String pickSmartGroqModel(String prompt, List<String> discovered, boolean coding, boolean math, boolean hasMedia) {
    List<String> pool = new ArrayList<>();
    if (discovered != null) {
      for (String d : discovered) {
        if (isProviderModelMatch(PROVIDER_GROQ, d)) pool.add(d);
      }
    }
    if (pool.isEmpty()) {
      pool.addAll(Arrays.asList(PREFERRED_GROQ_MODELS));
    }
    String p = prompt == null ? "" : prompt.trim();
    boolean heavy = coding || math || p.length() >= 110;
    String[] order;
    if (hasMedia) {
      order = new String[] {
        "meta-llama/llama-4-scout-17b-16e-instruct",
        "meta-llama/llama-4-maverick-17b-128e-instruct",
        "llama-3.3-70b-versatile"
      };
    } else if (heavy) {
      order = new String[] {
        "llama-3.3-70b-versatile",
        "meta-llama/llama-4-maverick-17b-128e-instruct",
        "qwen/qwen3-32b",
        "meta-llama/llama-4-scout-17b-16e-instruct",
        "openai/gpt-oss-120b",
        "llama-3.1-8b-instant"
      };
    } else {
      order = new String[] {
        "llama-3.3-70b-versatile",
        "meta-llama/llama-4-scout-17b-16e-instruct",
        "llama-3.1-8b-instant",
        "meta-llama/llama-4-maverick-17b-128e-instruct",
        "qwen/qwen3-32b"
      };
    }
    for (String pref : order) {
      for (String avail : pool) {
        if (avail.equalsIgnoreCase(pref)) return avail;
      }
    }
    return pickBestOpenAiModel(PROVIDER_GROQ, "", pool);
  }

  /**
   * Extracts a clean API key/token even if the user pasted an .env assignment (`GROQ_API_KEY=gsk_...`,
   * `API KEY = ...`, `Bearer gsk_...`), surrounding quotes, or invisible whitespace.
   */
  public static String sanitizeKey(String rawKey) {
    if (rawKey == null) return "";
    String s = rawKey.replaceAll("[\\u200B-\\u200D\\uFEFF]", "").trim();
    if (s.isEmpty()) return "";
    // Strip leading environment variable or label prefix such as "GROQ_API_KEY = " or "API_KEY:"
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
    // If there are still spaces around a known prefix token, extract the token directly
    java.util.regex.Matcher m = java.util.regex.Pattern
      .compile("(gsk_[A-Za-z0-9._-]{16,260}|github_pat_[A-Za-z0-9._-]{16,260}|gh[po]_[A-Za-z0-9._-]{16,260}|xai-[A-Za-z0-9._-]{16,260}|AIza[A-Za-z0-9._-]{20,200})")
      .matcher(s);
    if (m.find()) {
      return m.group(1);
    }
    return s.replaceAll("\\s+", "");
  }

  /** Concise human-friendly display badge for the active model (used in top bar & message badges). */
  public static String shortModelLabel(String provider, String model) {
    String m = model == null ? "" : model.trim();
    String low = m.toLowerCase(Locale.ROOT);
    if (low.equals("openai/gpt-4o")) return "GPT-4o";
    if (low.equals("openai/gpt-4o-mini")) return "GPT-4o Mini";
    if (low.contains("deepseek-v3")) return "DeepSeek V3";
    if (low.contains("deepseek-r1")) return "DeepSeek R1";
    if (low.equals("llama-3.3-70b-versatile")) return "Llama 3.3 70B";
    if (low.equals("llama-3.1-8b-instant")) return "Llama 3.1 8B";
    if (low.contains("llama-4-scout")) return "Llama 4 Scout";
    if (low.contains("llama-4-maverick")) return "Llama 4 Maverick";
    if (low.contains("qwen3-32b") || low.contains("qwen-qwq")) return "Qwen 3 32B";
    if (low.contains("gpt-oss-120b")) return "GPT-OSS 120B";
    if (low.contains("gpt-oss-20b")) return "GPT-OSS 20B";
    if (low.startsWith("grok-")) {
      return m.replaceFirst("(?i)^grok-", "Grok ").replace("-", " ");
    }
    if (low.startsWith("gemini-")) {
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
    if (m.contains("/")) return m.substring(m.indexOf('/') + 1);
    if (m.isEmpty()) {
      if (PROVIDER_GITHUB.equals(provider)) return "GPT-4o";
      if (PROVIDER_GROQ.equals(provider)) return "Llama 3.3 70B";
      if (PROVIDER_GROK.equals(provider)) return "Grok 3 Mini";
      return "Gemini 2.5 Flash";
    }
    return m;
  }

  /** Detect provider ("gemini", "grok", "groq", or "github") from the API key prefix or model name. */
  public static String detectProvider(String key, String model) {
    String k = sanitizeKey(key);
    if (k.startsWith("xai-")) return PROVIDER_GROK;
    if (k.startsWith("gsk_")) return PROVIDER_GROQ;
    if (k.startsWith("ghp_") || k.startsWith("github_pat_") || k.startsWith("gho_")) return PROVIDER_GITHUB;
    if (k.startsWith("AIza") || k.startsWith("AQ.") || k.startsWith("AQ")) return PROVIDER_GEMINI;
    String m = model == null ? "" : model.trim().toLowerCase(Locale.ROOT);
    if (m.startsWith("grok-")) return PROVIDER_GROK;
    if (m.startsWith("openai/gpt-4") || m.startsWith("deepseek/deepseek-") || m.startsWith("meta/llama-") || m.startsWith("microsoft/phi-")) return PROVIDER_GITHUB;
    if (m.startsWith("llama-") || m.startsWith("meta-llama/") || m.startsWith("mixtral-")
        || m.startsWith("qwen") || m.startsWith("deepseek-") || m.startsWith("gemma2-")
        || m.startsWith("openai/gpt-oss")) return PROVIDER_GROQ;
    return PROVIDER_GEMINI;
  }

  public static boolean isProviderModelMatch(String provider, String model) {
    if (model == null || model.trim().isEmpty()) return false;
    String m = model.trim().toLowerCase(Locale.ROOT);
    if (PROVIDER_GEMINI.equals(provider)) return m.startsWith("gemini-");
    if (PROVIDER_GROK.equals(provider)) return m.startsWith("grok-");
    if (PROVIDER_GITHUB.equals(provider)) {
      if (m.startsWith("gemini-") || m.startsWith("grok-")) return false;
      return isSupportedOpenAiChatModel(m);
    }
    if (PROVIDER_GROQ.equals(provider)) {
      if (m.startsWith("gemini-") || m.startsWith("grok-") || m.startsWith("openai/gpt-4") || m.startsWith("deepseek/")) return false;
      return isSupportedOpenAiChatModel(m);
    }
    return false;
  }

  public static boolean isSupportedOpenAiChatModel(String id) {
    if (id == null || id.trim().isEmpty()) return false;
    String lower = id.trim().toLowerCase(Locale.ROOT);
    return !(lower.contains("whisper") || lower.contains("tts") || lower.contains("embed")
      || lower.contains("guard") || lower.contains("playai") || lower.contains("image")
      || lower.contains("orpheus") || lower.contains("compound") || lower.contains("allam")
      || lower.contains("safeguard") || lower.contains("vision-preview") || lower.contains("distil-"));
  }

  public static final String GITHUB_PRIMARY_ENDPOINT = "https://models.github.ai/inference";
  public static final String GITHUB_AZURE_ENDPOINT = "https://models.inference.ai.azure.com";

  public static String endpointForProvider(String provider) {
    if (PROVIDER_GROK.equals(provider)) return "https://api.x.ai/v1";
    if (PROVIDER_GROQ.equals(provider)) return "https://api.groq.com/openai/v1";
    if (PROVIDER_GITHUB.equals(provider)) return GITHUB_PRIMARY_ENDPOINT;
    return "https://generativelanguage.googleapis.com/v1beta";
  }

  /** Strips publisher prefix ("openai/gpt-4o" -> "gpt-4o", "deepseek/DeepSeek-R1" -> "DeepSeek-R1") for Azure AI Inference endpoint compatibility. */
  public static String stripPublisherPrefix(String model) {
    if (model == null) return "gpt-4o";
    String m = model.trim();
    int slash = m.indexOf('/');
    return (slash > 0 && slash < m.length() - 1) ? m.substring(slash + 1) : m;
  }

  /**
   * Resilient parser for OpenAI / GitHub Models responses:
   * - Strips UTF-8 BOM (\uFEFF) and whitespace
   * - Parses standard JSON objects ({...}) and arrays ([{...}])
   * - Reconstructs a standard ChatCompletion JSONObject if the server returned SSE (`data: {...}`) even when `stream: false`
   * - Extracts embedded JSON object if wrapped in proxy/chunk framing
   * - Promotes `reasoning_content` to `content` when `content` is null/empty (e.g. DeepSeek-R1)
   */
  public static JSONObject parseOpenAiOrSseJson(String raw) throws JSONException {
    if (raw == null) throw new JSONException("Null response body");
    String s = raw;
    while (!s.isEmpty() && (s.charAt(0) == '\uFEFF' || s.charAt(0) <= ' ')) {
      s = s.substring(1);
    }
    s = s.trim();
    if (s.isEmpty()) throw new JSONException("Empty response body");

    // 1. Check if server returned SSE lines (`data: {...}`)
    if (s.startsWith("data:") || s.contains("\ndata:")) {
      StringBuilder contentAcc = new StringBuilder();
      StringBuilder reasoningAcc = new StringBuilder();
      JSONArray lastToolCalls = null;
      JSONObject lastObj = null;
      boolean sawChoiceChunk = false;
      String[] lines = s.split("\\r?\\n");
      for (String line : lines) {
        String t = line.trim();
        if (!t.startsWith("data:")) continue;
        String data = t.substring(5).trim();
        if (data.isEmpty() || "[DONE]".equals(data)) continue;
        try {
          JSONObject chunk = new JSONObject(data);
          lastObj = chunk;
          if (chunk.has("error") && !chunk.isNull("error")) {
            return chunk;
          }
          JSONArray choices = chunk.optJSONArray("choices");
          if (choices != null && choices.length() > 0) {
            sawChoiceChunk = true;
            JSONObject c0 = choices.optJSONObject(0);
            if (c0 != null) {
              JSONObject delta = c0.optJSONObject("delta");
              if (delta == null) delta = c0.optJSONObject("message");
              if (delta != null) {
                if (delta.has("content") && !delta.isNull("content")) {
                  contentAcc.append(delta.optString("content", ""));
                }
                if (delta.has("reasoning_content") && !delta.isNull("reasoning_content")) {
                  reasoningAcc.append(delta.optString("reasoning_content", ""));
                }
                JSONArray tc = delta.optJSONArray("tool_calls");
                if (tc != null && tc.length() > 0) lastToolCalls = tc;
              }
            }
          }
        } catch (JSONException ignored) { }
      }
      if (sawChoiceChunk) {
        String finalContent = contentAcc.length() > 0 ? contentAcc.toString() : reasoningAcc.toString();
        JSONObject msg = new JSONObject().put("role", "assistant").put("content", finalContent);
        if (lastToolCalls != null) msg.put("tool_calls", lastToolCalls);
        return new JSONObject().put("choices", new JSONArray().put(new JSONObject().put("message", msg)));
      }
      if (lastObj != null) return normalizeChatChoices(lastObj);
    }

    // 2. Standard JSON object
    if (s.startsWith("{")) {
      return normalizeChatChoices(new JSONObject(s));
    }

    // 3. JSON array wrapper
    if (s.startsWith("[")) {
      JSONArray arr = new JSONArray(s);
      if (arr.length() > 0 && arr.optJSONObject(0) != null) {
        return normalizeChatChoices(arr.optJSONObject(0));
      }
    }

    // 4. Embedded JSON object inside noise (only if not an HTML error page)
    String lower = s.toLowerCase(Locale.ROOT);
    if (!lower.startsWith("<!doctype") && !lower.startsWith("<html")) {
      int open = s.indexOf('{');
      int close = s.lastIndexOf('}');
      if (open >= 0 && close > open) {
        return normalizeChatChoices(new JSONObject(s.substring(open, close + 1)));
      }
    }
    throw new JSONException("Response is not valid JSON");
  }

  private static JSONObject normalizeChatChoices(JSONObject obj) throws JSONException {
    if (obj == null) return null;
    JSONArray choices = obj.optJSONArray("choices");
    if (choices != null && choices.length() > 0) {
      JSONObject c0 = choices.optJSONObject(0);
      if (c0 != null) {
        JSONObject msg = c0.optJSONObject("message");
        if (msg == null) msg = c0.optJSONObject("delta");
        if (msg != null) {
          String content = (msg.has("content") && !msg.isNull("content")) ? msg.optString("content", "") : "";
          String reasoning = (msg.has("reasoning_content") && !msg.isNull("reasoning_content")) ? msg.optString("reasoning_content", "") : "";
          if (content.isEmpty() && !reasoning.isEmpty()) {
            msg.put("content", reasoning);
          }
        }
      }
    }
    return obj;
  }

  public static Failure failure(int status, String payload) {
    return failure(PROVIDER_GEMINI, status, payload);
  }

  public static Failure failure(String provider, int status, String payload) {
    String label = PROVIDER_GROK.equals(provider) ? "xAI Grok"
      : PROVIDER_GROQ.equals(provider) ? "Groq"
      : PROVIDER_GITHUB.equals(provider) ? "GitHub Models" : "Google";
    if (status == 408 || status == 409) return new Failure("PROVIDER_BUSY", status, label + " was busy or the request timed out. Your key and conversation were kept. Try again.");
    if (status == 413) return new Failure("PAYLOAD_TOO_LARGE", status, label + " rejected the request because it exceeded the model's token limit. Try a shorter request or switch models in Settings.");
    if (status == 429) return new Failure("QUOTA_EXCEEDED", status, label + " is rate-limiting this key right now (quota or too many requests). Your key is still valid; wait a moment or try another model in Settings.");
    if (status >= 500) return new Failure("PROVIDER_UNAVAILABLE", status, label + " is temporarily unavailable. Your key and conversation were kept. Try again later.");
    String reason = "", message = "", providerCode = "", failedGeneration = "";
    try {
      JSONObject root = parseOpenAiOrSseJson(payload == null ? "" : payload);
      JSONObject error = root.optJSONObject("error");
      if (error != null) {
        providerCode = error.optString("code", "");
        failedGeneration = error.optString("failed_generation", "");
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

    if (!PROVIDER_GEMINI.equals(provider)) {
      String lower = message.toLowerCase(Locale.ROOT);
      if (status == 401 || lower.contains("invalid api key") || lower.contains("incorrect api key") || lower.contains("bad credentials")) {
        if (PROVIDER_GITHUB.equals(provider)) {
          return new Failure("API_KEY_INVALID", status, "GitHub Models rejected this token (HTTP 401). Check that your Personal Access Token (ghp_… or github_pat_…) is active and has no extra spaces.", providerCode, "");
        }
        return new Failure("API_KEY_INVALID", status, label + " says this API key is invalid. Check that you pasted the full key without extra spaces.", providerCode, "");
      }
      if (status == 403 || lower.contains("credit") || lower.contains("billing") || lower.contains("permission") || lower.contains("models")) {
        if (PROVIDER_GITHUB.equals(provider)) {
          return new Failure("PROVIDER_ACCESS_DENIED", status, "GitHub denied Models access for this token (HTTP 403). Enable Account permissions → Models: Read-only (models:read) on your GitHub token.", providerCode, "");
        }
        return new Failure("PROVIDER_ACCESS_DENIED", status, label + " denied access for this key (check account credits or key permissions).", providerCode, "");
      }
      if (status == 404 || (lower.contains("model") && (lower.contains("not found") || lower.contains("does not exist") || lower.contains("decommissioned") || lower.contains("unknown model")))) {
        return new Failure("MODEL_UNAVAILABLE", status, label + " could not find this model for your key. Tap Save settings to auto-detect an available model.", providerCode, "");
      }
      if (status == 400 && ("tool_use_failed".equalsIgnoreCase(providerCode) || lower.contains("failed to call a function") || lower.contains("tool_use_failed") || !failedGeneration.isEmpty())) {
        return new Failure("TOOL_USE_FAILED", status, label + " could not format a device action for this model.", "tool_use_failed", failedGeneration);
      }
      return new Failure("PROVIDER_HTTP_ERROR", status, label + " returned HTTP " + status + (message.isEmpty() ? "." : ": " + cutSafe(message)), providerCode, failedGeneration);
    }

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
    if (status == 404) return new Failure("MODEL_UNAVAILABLE", status, "Google could not find this model for your key. Check the model identifier in Settings or choose a model available to your project.");
    if (status == 401 || status == 403) return new Failure("GOOGLE_ACCESS_DENIED", status, "Google denied this key or project access. Check its project, linked service account and API restrictions in Google AI Studio or Google Cloud.");
    return new Failure("GOOGLE_HTTP_ERROR", status, "Google returned HTTP " + status + ". Your key and conversation were kept.");
  }

  private static String cutSafe(String msg) {
    String clean = msg.replaceAll("[\\r\\n]+", " ").trim();
    return clean.length() > 140 ? clean.substring(0, 140) + "…" : clean;
  }

  public void verify(String key, String model, ConnectionObserver observer) throws Exception {
    verifyAndDetectModel(key, model, observer);
  }

  /**
   * Verifies the API key (Gemini, xAI Grok, or Groq) and automatically detects the best working model
   * for the key whenever the model field is blank, belongs to another provider, or is unavailable.
   */
  public VerificationResult verifyAndDetectModel(String rawKey, String requestedModel, ConnectionObserver observer) throws Exception {
    String key = sanitizeKey(rawKey);
    if (key.isEmpty() || !key.matches("[A-Za-z0-9._-]{16,300}")) {
      throw new Failure("KEY_FORMAT_INVALID", 0, "Enter a complete Gemini, Grok (xai-…), Groq (gsk_…) or GitHub Models (ghp_…/github_pat_…) token without spaces.");
    }
    String reqModel = requestedModel == null ? "" : requestedModel.trim();
    String provider = detectProvider(key, reqModel);

    if (PROVIDER_GITHUB.equals(provider)) {
      return verifyGitHubModels(key, reqModel, observer);
    }
    // If the key doesn't have a standard prefix (not AIza/AQ/xai-/gsk_/ghp_), probe Grok & Groq if Gemini fails.
    boolean knownPrefix = key.startsWith("xai-") || key.startsWith("gsk_") || key.startsWith("AIza") || key.startsWith("AQ")
      || key.startsWith("ghp_") || key.startsWith("github_pat_") || key.startsWith("gho_");
    if (PROVIDER_GROK.equals(provider) || PROVIDER_GROQ.equals(provider)) {
      return verifyOpenAiCompatible(provider, key, reqModel, observer);
    }
    try {
      return verifyGemini(key, reqModel, observer);
    } catch (Failure geminiErr) {
      if (!knownPrefix && (geminiErr.status == 400 || geminiErr.status == 401 || geminiErr.status == 403)) {
        try { return verifyOpenAiCompatible(PROVIDER_GROQ, key, reqModel, observer); } catch (Exception ignored) {}
        try { return verifyOpenAiCompatible(PROVIDER_GROK, key, reqModel, observer); } catch (Exception ignored) {}
      }
      throw geminiErr;
    }
  }

  /** Verifies an official GitHub Personal Access Token (or Groq/Grok/Gemini key entered in Dual-Brain) against its provider API. */
  public VerificationResult verifyGitHubModels(String token, String requestedModel, ConnectionObserver observer) throws Exception {
    String trimmedToken = sanitizeKey(token);
    if (trimmedToken.isEmpty() || !trimmedToken.matches("[A-Za-z0-9._-]{16,300}")) {
      throw new Failure("KEY_FORMAT_INVALID", 0, "Enter a valid GitHub Personal Access Token (ghp_… or github_pat_…) or Groq API key (gsk_…).");
    }
    String tokenProv = detectProvider(trimmedToken, "");
    if (PROVIDER_GROQ.equals(tokenProv) || PROVIDER_GROK.equals(tokenProv)) {
      String req = isProviderModelMatch(tokenProv, requestedModel) ? requestedModel : "";
      return verifyOpenAiCompatible(tokenProv, trimmedToken, req, observer);
    }
    if (PROVIDER_GEMINI.equals(tokenProv) && (trimmedToken.startsWith("AIza") || trimmedToken.startsWith("AQ"))) {
      String req = isProviderModelMatch(PROVIDER_GEMINI, requestedModel) ? requestedModel : "";
      return verifyGemini(trimmedToken, req, observer);
    }
    String first = pickBestOpenAiModel(PROVIDER_GITHUB, requestedModel, Arrays.asList(PREFERRED_GITHUB_MODELS));
    List<String> candidates = new ArrayList<>();
    candidates.add(first);
    for (String m : PREFERRED_GITHUB_MODELS) {
      if (!candidates.contains(m)) candidates.add(m);
    }
    String[] baseEndpoints = new String[] { GITHUB_PRIMARY_ENDPOINT, GITHUB_AZURE_ENDPOINT };
    Failure lastHttpFailure = null;
    Failure lastJsonFailure = null;

    for (int pass = 0; pass < baseEndpoints.length; pass++) {
      String baseEndpoint = baseEndpoints[pass];
      boolean azureEndpoint = GITHUB_AZURE_ENDPOINT.equals(baseEndpoint);
      for (String chosen : candidates) {
        String wireModel = azureEndpoint ? stripPublisherPrefix(chosen) : chosen;
        HttpsURLConnection connection = null;
        try {
          String targetUrl = baseEndpoint + "/chat/completions";
          JSONObject ping = new JSONObject()
            .put("model", wireModel)
            .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", "Reply OK")))
            .put("stream", false)
            .put("max_tokens", 32);
          byte[] payloadBytes = ping.toString().getBytes(StandardCharsets.UTF_8);

          int status = 0;
          for (int redirects = 0; redirects < 3; redirects++) {
            connection = connections.open(new URL(targetUrl));
            if (observer != null) observer.opened(connection);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(20000);
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setRequestProperty("Accept", azureEndpoint ? "application/json" : "application/vnd.github+json");
            connection.setRequestProperty("Accept-Encoding", "identity");
            if (!azureEndpoint) {
              connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
            }
            connection.setRequestProperty("User-Agent", USER_AGENT);
            connection.setRequestProperty("Authorization", "Bearer " + trimmedToken);
            try (OutputStream out = connection.getOutputStream()) {
              out.write(payloadBytes);
            }
            status = connection.getResponseCode();
            if ((status == 301 || status == 302 || status == 307 || status == 308) && redirects < 2) {
              String loc = connection.getHeaderField("Location");
              if (loc != null && loc.startsWith("https://")) {
                connection.disconnect();
                targetUrl = loc;
                continue;
              }
            }
            break;
          }

          if (status < 200 || status >= 300) {
            Failure err = failure(PROVIDER_GITHUB, status, read(openBodyStream(connection, true), 65536));
            lastHttpFailure = err;
            if (status == 401 || status == 403) {
              break;
            }
            continue;
          }
          String raw = read(openBodyStream(connection, false), 65536);
          JSONObject parsed = parseOpenAiOrSseJson(raw);
          JSONArray choices = parsed.optJSONArray("choices");
          if (choices == null || choices.length() == 0) {
            if (lastHttpFailure == null) {
              lastJsonFailure = new Failure("GITHUB_INVALID_RESPONSE", 502, "GitHub Models returned an unexpected response without choices.");
            }
            continue;
          }
          return new VerificationResult(PROVIDER_GITHUB, chosen, requestedModel == null || !requestedModel.trim().equalsIgnoreCase(chosen), Arrays.asList(PREFERRED_GITHUB_MODELS));
        } catch (JSONException badJson) {
          lastJsonFailure = new Failure("GITHUB_INVALID_JSON", 502, "GitHub Models returned a non-JSON response. Check your network or token permissions (models:read).");
        } finally {
          if (connection != null) connection.disconnect();
          if (observer != null) observer.opened(null);
        }
      }
    }
    if (lastHttpFailure != null) throw lastHttpFailure;
    if (lastJsonFailure != null) throw lastJsonFailure;
    throw new Failure("GITHUB_VERIFY_FAILED", 502, "Could not verify GitHub Models token.");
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

  private VerificationResult verifyOpenAiCompatible(String provider, String rawKey, String requestedModel, ConnectionObserver observer) throws Exception {
    String key = sanitizeKey(rawKey);
    String baseUrl = endpointForProvider(provider);
    HttpsURLConnection connection = null;
    List<String> models = new ArrayList<>();
    try {
      connection = connections.open(new URL(baseUrl + "/models"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(14000);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("Accept-Encoding", "identity");
      connection.setRequestProperty("User-Agent", USER_AGENT);
      connection.setRequestProperty("Authorization", "Bearer " + key);
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        throw failure(provider, status, read(openBodyStream(connection, true), 65536));
      }
      String rawBody = read(openBodyStream(connection, false), 524288);
      JSONObject payload = parseOpenAiOrSseJson(rawBody);
      models = parseOpenAiModels(payload);
    } finally {
      if (connection != null) connection.disconnect();
      if (observer != null) observer.opened(null);
    }

    if (models.isEmpty()) {
      String[] defaults = PROVIDER_GROK.equals(provider) ? PREFERRED_GROK_MODELS : PREFERRED_GROQ_MODELS;
      models = new ArrayList<>(Arrays.asList(defaults));
    }
    String chosen = pickBestOpenAiModel(provider, requestedModel, models);
    boolean autoDetected = requestedModel == null || !requestedModel.trim().equalsIgnoreCase(chosen);
    return new VerificationResult(provider, chosen, autoDetected, models);
  }

  public static List<String> parseOpenAiModels(JSONObject payload) {
    List<String> list = new ArrayList<>();
    if (payload == null) return list;
    JSONArray data = payload.optJSONArray("data");
    if (data == null) return list;
    for (int i = 0; i < data.length(); i++) {
      JSONObject item = data.optJSONObject(i);
      if (item == null) continue;
      if (!item.optBoolean("active", true)) continue;
      String id = item.optString("id", "").trim();
      if (id.isEmpty() || !isSupportedOpenAiChatModel(id)) continue;
      list.add(id);
    }
    return list;
  }

  public static String pickBestOpenAiModel(String provider, String requestedModel, List<String> available) {
    String req = requestedModel == null ? "" : requestedModel.trim();
    if (!req.isEmpty() && isProviderModelMatch(provider, req)) {
      if (available == null || available.isEmpty()) return req;
      for (String m : available) {
        if (m.equalsIgnoreCase(req)) return m;
      }
    }
    String[] preferred = PROVIDER_GROK.equals(provider) ? PREFERRED_GROK_MODELS
      : PROVIDER_GITHUB.equals(provider) ? PREFERRED_GITHUB_MODELS : PREFERRED_GROQ_MODELS;
    if (available != null && !available.isEmpty()) {
      for (String pref : preferred) {
        for (String avail : available) {
          if (avail.equalsIgnoreCase(pref)) return avail;
        }
      }
      for (String pref : preferred) {
        for (String avail : available) {
          if (avail.toLowerCase(Locale.ROOT).startsWith(pref.toLowerCase(Locale.ROOT))) return avail;
        }
      }
      return available.get(0);
    }
    return preferred[0];
  }

  private VerificationResult verifyGemini(String key, String requestedModel, ConnectionObserver observer) throws Exception {
    String candidateModel = requestedModel == null ? "" : requestedModel.trim().replaceFirst("^models/", "");
    boolean autoSwitched = false;
    if (candidateModel.isEmpty() || !isProviderModelMatch(PROVIDER_GEMINI, candidateModel) || !candidateModel.matches("[A-Za-z0-9._-]{1,100}")) {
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

  public static String pickBestGeminiModel(List<String> available) {
    if (available == null || available.isEmpty()) return "";
    for (String pref : PREFERRED_GEMINI_MODELS) {
      for (String avail : available) {
        if (avail.equalsIgnoreCase(pref)) return avail;
      }
    }
    for (String pref : PREFERRED_GEMINI_MODELS) {
      for (String avail : available) {
        if (avail.toLowerCase(Locale.ROOT).startsWith(pref.toLowerCase(Locale.ROOT))) return avail;
      }
    }
    for (String avail : available) {
      if (avail.toLowerCase(Locale.ROOT).contains("flash")) return avail;
    }
    return available.get(0);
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
      if (status < 200 || status >= 300) throw failure(PROVIDER_GEMINI, status, read(connection.getErrorStream(), 65536));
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
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/models?pageSize=100"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false); connection.setRequestMethod("GET");
      connection.setConnectTimeout(10000); connection.setReadTimeout(14000);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("x-goog-api-key", key);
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
    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/auth_tokens"));
      observer.opened(connection);
      connection.setInstanceFollowRedirects(false); connection.setRequestMethod("POST");
      connection.setConnectTimeout(10000); connection.setReadTimeout(12000); connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json"); connection.setRequestProperty("x-goog-api-key", key);
      java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
      iso.setTimeZone(TimeZone.getTimeZone("UTC")); long now = System.currentTimeMillis();
      JSONObject body = new JSONObject().put("uses", 1).put("expireTime", iso.format(new Date(now + 30*60*1000)))
        .put("newSessionExpireTime", iso.format(new Date(now + 60*1000)));
      try (OutputStream out = connection.getOutputStream()) { out.write(body.toString().getBytes(StandardCharsets.UTF_8)); }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) throw failure(PROVIDER_GEMINI, status, read(connection.getErrorStream(), 65536));
      String token = new JSONObject(read(connection.getInputStream(), 65536)).optString("name");
      if (!token.startsWith("auth_tokens/") || token.length() > 8192) throw new IOException("Invalid Live token response.");
      return token;
    } finally { if (connection != null) connection.disconnect(); observer.opened(null); }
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
