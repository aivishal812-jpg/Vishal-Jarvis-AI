package com.myraa.mobile;

import org.json.*;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Metadata-only credential checks, automatic provider/model detection (Gemini, OpenRouter, OpenAI, DeepSeek, Mistral, xAI Grok, Groq, GitHub Models, Custom OmniRoute), and safe errors. */
public final class GeminiAccess {
  public static final String PROVIDER_GEMINI = "gemini";
  public static final String PROVIDER_GROK = "grok";
  public static final String PROVIDER_GROQ = "groq";
  public static final String PROVIDER_GITHUB = "github";
  public static final String PROVIDER_OPENAI = "openai";
  public static final String PROVIDER_OPENROUTER = "openrouter";
  public static final String PROVIDER_DEEPSEEK = "deepseek";
  public static final String PROVIDER_MISTRAL = "mistral";
  public static final String PROVIDER_CUSTOM = "custom";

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
  /** Curated selective GitHub Models lineup (ChatGPT GPT-4o/4.1, xAI Grok 3, DeepSeek V3/R1 — all via 1 free GitHub PAT). */
  public static final String[] PREFERRED_GITHUB_MODELS = {
    "openai/gpt-4o",
    "openai/gpt-4.1",
    "xai/grok-3",
    "xai/grok-3-mini",
    "deepseek/DeepSeek-V3-0324",
    "deepseek/DeepSeek-R1",
    "openai/gpt-4o-mini"
  };
  public static final String[] PREFERRED_OPENAI_MODELS = {
    "gpt-4.1", "gpt-4o", "o4-mini", "gpt-4.1-mini", "gpt-4o-mini", "o3-mini"
  };
  /** All-in-one OpenRouter lineup (1 key unlocks Free Auto, Claude Sonnet 4/3.7/Haiku, Grok 3, DeepSeek, GPT-4.1, Gemini, Mistral). */
  public static final String[] PREFERRED_OPENROUTER_MODELS = {
    "openrouter/free",
    "anthropic/claude-sonnet-4",
    "anthropic/claude-3.7-sonnet",
    "anthropic/claude-3.5-haiku",
    "x-ai/grok-3",
    "x-ai/grok-3-mini",
    "deepseek/deepseek-chat-v3-0324:free",
    "deepseek/deepseek-r1:free",
    "openai/gpt-4.1",
    "google/gemini-2.5-flash",
    "mistralai/mistral-large-2411",
    "openai/gpt-4o-mini"
  };
  public static final String[] PREFERRED_DEEPSEEK_MODELS = {
    "deepseek-chat", "deepseek-reasoner"
  };
  public static final String[] PREFERRED_MISTRAL_MODELS = {
    "mistral-large-latest", "codestral-latest", "mistral-small-latest"
  };
  public static final String[] PREFERRED_CUSTOM_MODELS = {
    "anthropic/claude-sonnet-4",
    "claude-sonnet-4",
    "gpt-4.1",
    "gpt-4o",
    "deepseek-chat",
    "gemini-2.5-flash",
    "mistral-large-latest"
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
      if (PROVIDER_OPENROUTER.equals(provider)) return "OpenRouter (OmniRoute)";
      if (PROVIDER_OPENAI.equals(provider)) return "OpenAI";
      if (PROVIDER_DEEPSEEK.equals(provider)) return "DeepSeek";
      if (PROVIDER_MISTRAL.equals(provider)) return "Mistral AI";
      if (PROVIDER_CUSTOM.equals(provider)) return "Custom OmniRoute Gateway";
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
    return pickSmartGithubModel(prompt, null, coding, math, hasImage, htmlBuild);
  }

  /** As above, but intersected with the discovered GitHub catalog when one is known. */
  public static String pickSmartGithubModel(String prompt, List<String> discovered, boolean coding, boolean math, boolean hasImage, boolean htmlBuild) {
    String p = prompt == null ? "" : prompt.trim();
    String low = p.toLowerCase(Locale.ROOT);
    boolean deepReasoning = math
      || low.contains("prove") || low.contains("derive") || low.contains("reason")
      || low.contains("step by step") || low.contains("প্রমাণ") || low.contains("বিশ্লেষণ");
    String[] order;
    if (hasImage || htmlBuild) {
      order = new String[] { "openai/gpt-4o", "openai/gpt-4.1", "xai/grok-3", "openai/gpt-4o-mini" };
    } else if (deepReasoning && !coding) {
      order = new String[] { "deepseek/DeepSeek-R1", "xai/grok-3", "openai/gpt-4.1", "openai/gpt-4o" };
    } else if (coding) {
      order = new String[] { "deepseek/DeepSeek-V3-0324", "openai/gpt-4.1", "xai/grok-3", "openai/gpt-4o" };
    } else if (p.length() > 0 && p.length() <= 55) {
      order = new String[] { "openai/gpt-4o-mini", "xai/grok-3-mini", "openai/gpt-4o", "deepseek/DeepSeek-V3-0324" };
    } else {
      order = PREFERRED_GITHUB_MODELS;
    }
    // Only offer models the token's catalog actually lists; a curated model the
    // account cannot access fails every task request while short pings on other
    // models succeed. Fall back to the curated order only when no catalog is known.
    List<String> catalog = new ArrayList<>();
    if (discovered != null) {
      for (String d : discovered) {
        if (d != null && isProviderModelMatch(PROVIDER_GITHUB, d.trim())) catalog.add(d.trim());
      }
    }
    if (!catalog.isEmpty()) {
      for (String cand : order) {
        for (String avail : catalog) {
          if (avail.equalsIgnoreCase(cand) && !OmniRouteEngine.isCoolingDown(PROVIDER_GITHUB, avail)) return avail;
        }
      }
      for (String avail : catalog) {
        if (!OmniRouteEngine.isCoolingDown(PROVIDER_GITHUB, avail)) return avail;
      }
      return catalog.get(0);
    }
    for (String cand : order) {
      if (!OmniRouteEngine.isCoolingDown(PROVIDER_GITHUB, cand)) return cand;
    }
    return order[0];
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

  public static String[] preferredModelsForProvider(String provider) {
    if (PROVIDER_OPENROUTER.equals(provider)) return PREFERRED_OPENROUTER_MODELS;
    if (PROVIDER_OPENAI.equals(provider)) return PREFERRED_OPENAI_MODELS;
    if (PROVIDER_DEEPSEEK.equals(provider)) return PREFERRED_DEEPSEEK_MODELS;
    if (PROVIDER_MISTRAL.equals(provider)) return PREFERRED_MISTRAL_MODELS;
    if (PROVIDER_CUSTOM.equals(provider)) return PREFERRED_CUSTOM_MODELS;
    if (PROVIDER_GROK.equals(provider)) return PREFERRED_GROK_MODELS;
    if (PROVIDER_GITHUB.equals(provider)) return PREFERRED_GITHUB_MODELS;
    if (PROVIDER_GROQ.equals(provider)) return PREFERRED_GROQ_MODELS;
    return PREFERRED_GEMINI_MODELS;
  }

  public static boolean isOpenAiStyleProvider(String provider) {
    return PROVIDER_GROK.equals(provider)
      || PROVIDER_GROQ.equals(provider)
      || PROVIDER_GITHUB.equals(provider)
      || PROVIDER_OPENAI.equals(provider)
      || PROVIDER_OPENROUTER.equals(provider)
      || PROVIDER_DEEPSEEK.equals(provider)
      || PROVIDER_MISTRAL.equals(provider)
      || PROVIDER_CUSTOM.equals(provider);
  }

  /** Smart OmniRoute task router across OpenRouter / Custom gateway models (including Free Auto & paid flagship models). */
  public static String pickSmartOpenRouterModel(String prompt, List<String> discovered, boolean coding, boolean math, boolean hasMedia) {
    List<String> pool = new ArrayList<>();
    if (discovered != null) {
      for (String d : discovered) {
        if (isProviderModelMatch(PROVIDER_OPENROUTER, d)) pool.add(d);
      }
    }
    if (pool.isEmpty()) pool.addAll(Arrays.asList(PREFERRED_OPENROUTER_MODELS));
    String p = prompt == null ? "" : prompt.trim();
    boolean freeOnly = OmniRouteEngine.isOpenRouterCreditLimited();
    String[] order;
    if (freeOnly) {
      order = math && !coding
        ? new String[] { "deepseek/deepseek-r1:free", "openrouter/free", "deepseek/deepseek-chat-v3-0324:free" }
        : new String[] { "deepseek/deepseek-chat-v3-0324:free", "openrouter/free", "deepseek/deepseek-r1:free" };
    } else if (hasMedia) {
      order = new String[] { "openai/gpt-4.1", "anthropic/claude-sonnet-4", "google/gemini-2.5-flash", "openai/gpt-4o", "openrouter/free" };
    } else if (coding) {
      order = new String[] {
        "anthropic/claude-sonnet-4", "openai/gpt-4.1", "deepseek/deepseek-chat-v3-0324:free",
        "anthropic/claude-3.7-sonnet", "x-ai/grok-3", "deepseek/deepseek-chat-v3-0324", "openrouter/free"
      };
    } else if (math) {
      order = new String[] { "deepseek/deepseek-r1:free", "deepseek/deepseek-r1", "openai/o4-mini", "anthropic/claude-sonnet-4", "openrouter/free" };
    } else if (p.length() <= 60) {
      order = new String[] { "openrouter/free", "google/gemini-2.5-flash", "anthropic/claude-3.5-haiku", "x-ai/grok-3-mini", "openai/gpt-4o-mini" };
    } else {
      order = PREFERRED_OPENROUTER_MODELS;
    }
    for (String pref : order) {
      for (String avail : pool) {
        if (avail.equalsIgnoreCase(pref) && !OmniRouteEngine.isCoolingDown(PROVIDER_OPENROUTER, avail)) {
          return avail;
        }
      }
    }
    if (freeOnly) {
      for (String avail : pool) {
        if (OmniRouteEngine.isOpenRouterFreeModel(avail)
            && !(coding && OmniRouteEngine.isReasoningModel(avail))
            && !OmniRouteEngine.isCoolingDown(PROVIDER_OPENROUTER, avail)) {
          return avail;
        }
      }
      for (String avail : pool) {
        if (OmniRouteEngine.isOpenRouterFreeModel(avail) && !OmniRouteEngine.isCoolingDown(PROVIDER_OPENROUTER, avail)) {
          return avail;
        }
      }
    }
    for (String avail : pool) {
      if (!OmniRouteEngine.isCoolingDown(PROVIDER_OPENROUTER, avail)) return avail;
    }
    return pickBestOpenAiModel(PROVIDER_OPENROUTER, "", pool);
  }

  /** Ordered combo fallback candidates for any OpenAI-compatible provider, respecting OmniRoute cooldowns. */
  public static List<String> providerFallbackCandidates(String provider, String currentModel) {
    List<String> out = new ArrayList<>();
    String[] pool = PROVIDER_GROQ.equals(provider) ? GROQ_FALLBACK_ORDER : preferredModelsForProvider(provider);
    for (String candidate : pool) {
      if (currentModel == null || !candidate.equalsIgnoreCase(currentModel.trim())) {
        out.add(candidate);
      }
    }
    List<String> ordered = OmniRouteEngine.orderAvailableCandidates(provider, out);
    // Cap same-provider rotation: a long cascade turns one failure into a
    // minutes-long stall and can end on a silently different model.
    return ordered.size() > 3 ? new ArrayList<>(ordered.subList(0, 3)) : ordered;
  }

  /**
   * Extracts a clean API key/token even if the user pasted an .env assignment (`GROQ_API_KEY=gsk_...`,
   * `OPENROUTER_API_KEY=sk-or-v1-...`, `Bearer ...`), surrounding quotes, or invisible whitespace.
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
      .compile("(sk-or-v1-[A-Za-z0-9._-]{16,260}|sk-or-[A-Za-z0-9._-]{16,260}|sk-proj-[A-Za-z0-9._-]{16,260}|sk-[A-Za-z0-9._-]{16,260}|gsk_[A-Za-z0-9._-]{16,260}|github_pat_[A-Za-z0-9._-]{16,260}|gh[po]_[A-Za-z0-9._-]{16,260}|xai-[A-Za-z0-9._-]{16,260}|AIza[A-Za-z0-9._-]{20,200})")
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
    if (low.equals("openrouter/free")) return "OpenRouter Free";
    if (low.contains("claude-sonnet-4") || low.contains("claude-4-sonnet")) return "Claude Sonnet 4";
    if (low.contains("claude-opus-4")) return "Claude Opus 4";
    if (low.contains("claude-3.7-sonnet") || low.contains("claude-3-7-sonnet")) return "Claude 3.7";
    if (low.contains("claude-3.5-sonnet") || low.contains("claude-3-5-sonnet")) return "Claude 3.5";
    if (low.contains("claude-3.5-haiku") || low.contains("claude-3-5-haiku") || low.contains("claude-haiku")) return "Claude Haiku";
    if (low.equals("xai/grok-3-mini") || low.equals("x-ai/grok-3-mini") || low.equals("grok-3-mini")) return "Grok 3 Mini";
    if (low.equals("xai/grok-3") || low.equals("x-ai/grok-3") || low.equals("grok-3")) return "Grok 3";
    if (low.equals("gpt-4.1") || low.equals("openai/gpt-4.1")) return "GPT-4.1";
    if (low.equals("gpt-4.1-mini") || low.equals("openai/gpt-4.1-mini")) return "GPT-4.1 Mini";
    if (low.equals("gpt-4o") || low.equals("openai/gpt-4o")) return "GPT-4o";
    if (low.equals("gpt-4o-mini") || low.equals("openai/gpt-4o-mini")) return "GPT-4o Mini";
    if (low.equals("o4-mini") || low.equals("openai/o4-mini")) return "o4-mini";
    if (low.equals("o3-mini") || low.equals("openai/o3-mini")) return "o3-mini";
    if (low.equals("deepseek-chat")) return "DeepSeek Chat";
    if (low.equals("deepseek-reasoner")) return "DeepSeek R1";
    if (low.contains("deepseek-v3")) return low.endsWith(":free") ? "DeepSeek V3 Free" : "DeepSeek V3";
    if (low.contains("deepseek-r1")) return low.endsWith(":free") ? "DeepSeek R1 Free" : "DeepSeek R1";
    if (low.contains("mistral-large")) return "Mistral Large";
    if (low.contains("codestral")) return "Codestral";
    if (low.contains("mistral-small")) return "Mistral Small";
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
      if (PROVIDER_OPENROUTER.equals(provider)) return "OpenRouter Free";
      if (PROVIDER_OPENAI.equals(provider)) return "GPT-4.1";
      if (PROVIDER_DEEPSEEK.equals(provider)) return "DeepSeek Chat";
      if (PROVIDER_MISTRAL.equals(provider)) return "Mistral Large";
      if (PROVIDER_CUSTOM.equals(provider)) return "OmniRoute Gateway";
      if (PROVIDER_GITHUB.equals(provider)) return "GPT-4o";
      if (PROVIDER_GROQ.equals(provider)) return "Llama 3.3 70B";
      if (PROVIDER_GROK.equals(provider)) return "Grok 3 Mini";
      return "Gemini 2.5 Flash";
    }
    return m;
  }

  /** Detect provider from the API key prefix or model name. */
  public static String detectProvider(String key, String model) {
    return detectProvider(key, model, "");
  }

  /** Detect provider from key prefix, optional Custom OmniRoute endpoint URL, and model name. */
  public static String detectProvider(String key, String model, String customEndpoint) {
    String k = sanitizeKey(key);
    if (k.startsWith("xai-")) return PROVIDER_GROK;
    if (k.startsWith("gsk_")) return PROVIDER_GROQ;
    if (k.startsWith("ghp_") || k.startsWith("github_pat_") || k.startsWith("gho_")) return PROVIDER_GITHUB;
    if (k.startsWith("AIza") || k.startsWith("AQ.") || k.startsWith("AQ")) return PROVIDER_GEMINI;
    if (k.startsWith("sk-or-")) return PROVIDER_OPENROUTER;
    // A recognisable vendor key prefix wins over a saved Custom OmniRoute URL:
    // otherwise a stale custom endpoint hijacks every OpenAI/DeepSeek key.
    // The custom gateway is only for keys with no known vendor prefix.
    if (k.startsWith("sk-proj-")) return PROVIDER_OPENAI;

    String custom = customEndpoint == null ? "" : customEndpoint.trim();
    String m = model == null ? "" : model.trim().toLowerCase(Locale.ROOT);
    if (k.startsWith("sk-")) {
      if (m.equals("deepseek-chat") || m.equals("deepseek-reasoner") || m.startsWith("deepseek-coder")) {
        return PROVIDER_DEEPSEEK;
      }
      return PROVIDER_OPENAI;
    }
    if (!custom.isEmpty() && !k.isEmpty()) {
      return PROVIDER_CUSTOM;
    }
    if (m.startsWith("grok-")) return PROVIDER_GROK;
    if (m.equals("openrouter/free") || m.endsWith(":free") || m.startsWith("anthropic/") || m.startsWith("google/") || m.startsWith("mistralai/") || m.startsWith("x-ai/") || m.startsWith("claude-")) {
      return !custom.isEmpty() ? PROVIDER_CUSTOM : PROVIDER_OPENROUTER;
    }
    if (m.equals("deepseek-chat") || m.equals("deepseek-reasoner")) return PROVIDER_DEEPSEEK;
    if (m.startsWith("mistral") || m.startsWith("codestral") || m.startsWith("pixtral")) return PROVIDER_MISTRAL;
    if (m.startsWith("gpt-4") || m.startsWith("gpt-5") || m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") || m.startsWith("chatgpt-")) return PROVIDER_OPENAI;
    if (m.startsWith("openai/gpt-4") || m.startsWith("xai/") || m.startsWith("deepseek/deepseek-v") || m.startsWith("deepseek/deepseek-r") || m.startsWith("meta/llama-") || m.startsWith("microsoft/phi-")) return PROVIDER_GITHUB;
    if (m.startsWith("llama-") || m.startsWith("meta-llama/") || m.startsWith("mixtral-")
        || m.startsWith("qwen") || m.startsWith("deepseek-") || m.startsWith("gemma2-")
        || m.startsWith("openai/gpt-oss")) return PROVIDER_GROQ;
    return !custom.isEmpty() ? PROVIDER_CUSTOM : PROVIDER_GEMINI;
  }

  public static boolean isProviderModelMatch(String provider, String model) {
    if (model == null || model.trim().isEmpty()) return false;
    String m = model.trim().toLowerCase(Locale.ROOT);
    if (PROVIDER_GEMINI.equals(provider)) return m.startsWith("gemini-");
    if (PROVIDER_GROK.equals(provider)) return m.startsWith("grok-");
    if (PROVIDER_OPENAI.equals(provider)) {
      if (m.contains("/")) return false;
      return (m.startsWith("gpt-") || m.startsWith("o1") || m.startsWith("o3") || m.startsWith("o4") || m.startsWith("chatgpt-"))
        && isSupportedOpenAiChatModel(m);
    }
    if (PROVIDER_DEEPSEEK.equals(provider)) {
      return m.startsWith("deepseek-") && !m.contains("/");
    }
    if (PROVIDER_MISTRAL.equals(provider)) {
      return (m.startsWith("mistral") || m.startsWith("codestral") || m.startsWith("pixtral") || m.startsWith("ministral"))
        && !m.contains("/");
    }
    if (PROVIDER_OPENROUTER.equals(provider) || PROVIDER_CUSTOM.equals(provider)) {
      return isSupportedOpenAiChatModel(m);
    }
    if (PROVIDER_GITHUB.equals(provider)) {
      if (m.startsWith("gemini-") || m.startsWith("grok-")
          || m.startsWith("x-ai/") || m.startsWith("anthropic/")
          || m.startsWith("google/") || m.startsWith("mistralai/")
          || m.startsWith("openrouter/") || m.endsWith(":free")) {
        return false;
      }
      return m.contains("/") && isSupportedOpenAiChatModel(m);
    }
    if (PROVIDER_GROQ.equals(provider)) {
      if (m.startsWith("gemini-") || m.startsWith("grok-") || m.startsWith("openai/gpt-4") || m.startsWith("deepseek/") || m.startsWith("xai/")) return false;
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
      || lower.contains("safeguard") || lower.contains("vision-preview") || lower.contains("distil-")
      || lower.contains("moderation") || lower.contains("dall-e") || lower.contains("sora"));
  }

  public static final String GITHUB_PRIMARY_ENDPOINT = "https://models.github.ai/inference";
  public static final String GITHUB_AZURE_ENDPOINT = "https://models.inference.ai.azure.com";

  public static String endpointForProvider(String provider) {
    if (PROVIDER_OPENROUTER.equals(provider)) return "https://openrouter.ai/api/v1";
    if (PROVIDER_OPENAI.equals(provider)) return "https://api.openai.com/v1";
    if (PROVIDER_DEEPSEEK.equals(provider)) return "https://api.deepseek.com";
    if (PROVIDER_MISTRAL.equals(provider)) return "https://api.mistral.ai/v1";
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
   * OpenAI o-series and GPT-5 models reject `max_tokens` (HTTP 400
   * "Unsupported parameter") and require `max_completion_tokens` instead.
   * Applies on direct OpenAI and on GitHub/Azure hosting of those models;
   * other OpenAI-compatible gateways keep the widely supported `max_tokens`.
   */
  public static boolean requiresMaxCompletionTokens(String provider, String model) {
    if (!PROVIDER_OPENAI.equals(provider) && !PROVIDER_GITHUB.equals(provider)) return false;
    if (model == null) return false;
    String tail = model.trim().toLowerCase(Locale.ROOT);
    if (tail.contains("/")) tail = tail.substring(tail.lastIndexOf('/') + 1);
    return tail.matches("o[134](-.*)?") || tail.matches("gpt-5([.-].*)?");
  }

  /** Puts the correct token-limit parameter for the provider/model on a request body. */
  public static JSONObject putTokenLimit(JSONObject request, String provider, String model, int maxTokens) throws JSONException {
    return request.put(requiresMaxCompletionTokens(provider, model) ? "max_completion_tokens" : "max_tokens", maxTokens);
  }

  /** True for HTTP 400s caused by a request parameter the model rejects; rotating models cannot fix these. */
  public static boolean isParameterError(Failure failure) {
    if (failure == null || failure.status != 400) return false;
    String msg = failure.getMessage() == null ? "" : failure.getMessage().toLowerCase(Locale.ROOT);
    return msg.contains("max_tokens") || msg.contains("max_completion_tokens")
      || msg.contains("unsupported parameter") || msg.contains("unknown parameter")
      || msg.contains("invalid parameter") || msg.contains("unrecognized request argument")
      || (msg.contains("temperature") && (msg.contains("unsupported") || msg.contains("does not support") || msg.contains("only the default")));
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
    String label = PROVIDER_OPENROUTER.equals(provider) ? "OpenRouter"
      : PROVIDER_OPENAI.equals(provider) ? "OpenAI"
      : PROVIDER_DEEPSEEK.equals(provider) ? "DeepSeek"
      : PROVIDER_MISTRAL.equals(provider) ? "Mistral AI"
      : PROVIDER_CUSTOM.equals(provider) ? "OmniRoute Gateway"
      : PROVIDER_GROK.equals(provider) ? "xAI Grok"
      : PROVIDER_GROQ.equals(provider) ? "Groq"
      : PROVIDER_GITHUB.equals(provider) ? "GitHub Models" : "Google";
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

    // insufficient_quota (HTTP 429) means the account has no remaining credit:
    // waiting or rotating models cannot fix it, unlike a transient rate limit.
    String quotaText = (providerCode + " " + reason + " " + message).toLowerCase(Locale.ROOT);
    if (quotaText.contains("insufficient_quota") || quotaText.contains("billing_not_active")
        || quotaText.contains("exceeded your current quota")) {
      return new Failure("INSUFFICIENT_QUOTA", status,
        label + " says this account has no remaining quota/credit (insufficient_quota). The key itself is recognised, but chat will fail until billing/credits are added on the " + label + " account, or you switch to another provider in Settings.",
        providerCode.isEmpty() ? "insufficient_quota" : providerCode, "");
    }
    if (status == 408 || status == 409) return new Failure("PROVIDER_BUSY", status, label + " was busy or the request timed out. Your key and conversation were kept. Try again.");
    if (status == 413) return new Failure("PAYLOAD_TOO_LARGE", status, label + " rejected the request because it exceeded the model's token limit. Try a shorter request or switch models in Settings.");
    if (status == 429) return new Failure("QUOTA_EXCEEDED", status, label + " is rate-limiting this key right now (quota or too many requests). Your key is still valid; wait a moment or try another model in Settings.");
    if (status >= 500) return new Failure("PROVIDER_UNAVAILABLE", status, label + " is temporarily unavailable. Your key and conversation were kept. Try again later.");

    if (!PROVIDER_GEMINI.equals(provider)) {
      String lower = message.toLowerCase(Locale.ROOT);
      if (status == 401 || lower.contains("invalid api key") || lower.contains("incorrect api key") || lower.contains("bad credentials")) {
        if (PROVIDER_GITHUB.equals(provider)) {
          return new Failure("API_KEY_INVALID", status, "GitHub Models rejected this token (HTTP 401). Check that your Personal Access Token (ghp_… or github_pat_…) is active and has no extra spaces.", providerCode, "");
        }
        return new Failure("API_KEY_INVALID", status, label + " says this API key is invalid. Check that you pasted the full key without extra spaces.", providerCode, "");
      }
      if (status == 402 || lower.contains("insufficient credit") || lower.contains("more credits") || lower.contains("requires more credits") || lower.contains("afford")) {
        return new Failure("INSUFFICIENT_CREDITS", 402, label + " requires credits for this paid model. Auto-switching to available free models.", providerCode, "");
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
   * Verifies the API key across Gemini, OpenRouter, OpenAI, DeepSeek, Mistral, Grok, Groq, GitHub Models,
   * or a custom HTTPS OmniRoute `/v1` gateway and auto-detects the best working model.
   */
  public VerificationResult verifyAndDetectModel(String rawKey, String requestedModel, ConnectionObserver observer) throws Exception {
    return verifyAndDetectModel(rawKey, requestedModel, "", observer);
  }

  public VerificationResult verifyAndDetectModel(String rawKey, String requestedModel, String customEndpoint, ConnectionObserver observer) throws Exception {
    String key = sanitizeKey(rawKey);
    if (key.isEmpty() || !key.matches("[A-Za-z0-9._-]{12,300}")) {
      throw new Failure("KEY_FORMAT_INVALID", 0, "Enter a complete Gemini, OpenRouter (sk-or-…), OpenAI (sk-…), DeepSeek, Mistral, Grok, Groq or GitHub token without spaces.");
    }
    String safeCustom = "";
    if (customEndpoint != null && !customEndpoint.trim().isEmpty()) {
      try {
        safeCustom = OmniRouteEngine.validateCustomEndpoint(customEndpoint);
      } catch (IllegalArgumentException bad) {
        throw new Failure("OMNI_ENDPOINT_INVALID", 0, bad.getMessage());
      }
    }
    String reqModel = requestedModel == null ? "" : requestedModel.trim();
    String provider = detectProvider(key, reqModel, safeCustom);

    if (PROVIDER_GITHUB.equals(provider)) {
      return verifyGitHubModels(key, reqModel, observer);
    }
    if (PROVIDER_CUSTOM.equals(provider)) {
      return verifyOpenAiCompatible(PROVIDER_CUSTOM, safeCustom, key, reqModel, observer);
    }
    if (PROVIDER_OPENROUTER.equals(provider) || PROVIDER_DEEPSEEK.equals(provider)
        || PROVIDER_MISTRAL.equals(provider) || PROVIDER_GROK.equals(provider) || PROVIDER_GROQ.equals(provider)) {
      return verifyOpenAiCompatible(provider, endpointForProvider(provider), key, reqModel, observer);
    }
    if (PROVIDER_OPENAI.equals(provider)) {
      try {
        return verifyOpenAiCompatible(PROVIDER_OPENAI, endpointForProvider(PROVIDER_OPENAI), key, reqModel, observer);
      } catch (Failure openAiErr) {
        // Both OpenAI and DeepSeek use `sk-...` keys; auto-probe DeepSeek cleanly if bare `sk-` fails auth.
        if (!key.startsWith("sk-proj-") && (openAiErr.status == 401 || openAiErr.status == 403 || openAiErr.status == 404)) {
          try {
            return verifyOpenAiCompatible(PROVIDER_DEEPSEEK, endpointForProvider(PROVIDER_DEEPSEEK), key, "", observer);
          } catch (Exception ignored) { }
        }
        throw openAiErr;
      }
    }

    // If the key doesn't have a Google prefix, probe OpenAI-compatible providers if Gemini fails.
    boolean knownGoogle = key.startsWith("AIza") || key.startsWith("AQ");
    try {
      return verifyGemini(key, reqModel, observer);
    } catch (Failure geminiErr) {
      if (!knownGoogle && (geminiErr.status == 400 || geminiErr.status == 401 || geminiErr.status == 403)) {
        try { return verifyOpenAiCompatible(PROVIDER_GROQ, endpointForProvider(PROVIDER_GROQ), key, reqModel, observer); } catch (Exception ignored) {}
        try { return verifyOpenAiCompatible(PROVIDER_MISTRAL, endpointForProvider(PROVIDER_MISTRAL), key, reqModel, observer); } catch (Exception ignored) {}
        try { return verifyOpenAiCompatible(PROVIDER_OPENROUTER, endpointForProvider(PROVIDER_OPENROUTER), key, reqModel, observer); } catch (Exception ignored) {}
        try { return verifyOpenAiCompatible(PROVIDER_GROK, endpointForProvider(PROVIDER_GROK), key, reqModel, observer); } catch (Exception ignored) {}
        try { return verifyOpenAiCompatible(PROVIDER_DEEPSEEK, endpointForProvider(PROVIDER_DEEPSEEK), key, reqModel, observer); } catch (Exception ignored) {}
      }
      throw geminiErr;
    }
  }

  /** Verifies an official GitHub Personal Access Token (or Groq/Grok/OpenRouter/OpenAI/Gemini key entered in Dual-Brain) against its provider API. */
  public VerificationResult verifyGitHubModels(String token, String requestedModel, ConnectionObserver observer) throws Exception {
    String trimmedToken = sanitizeKey(token);
    if (trimmedToken.isEmpty() || !trimmedToken.matches("[A-Za-z0-9._-]{12,300}")) {
      throw new Failure("KEY_FORMAT_INVALID", 0, "Enter a valid GitHub Personal Access Token (ghp_… or github_pat_…), OpenRouter (sk-or-…), OpenAI or Groq API key.");
    }
    String tokenProv = detectProvider(trimmedToken, "");
    if (PROVIDER_GROQ.equals(tokenProv) || PROVIDER_GROK.equals(tokenProv) || PROVIDER_OPENROUTER.equals(tokenProv)
        || PROVIDER_OPENAI.equals(tokenProv) || PROVIDER_DEEPSEEK.equals(tokenProv) || PROVIDER_MISTRAL.equals(tokenProv)) {
      String req = isProviderModelMatch(tokenProv, requestedModel) ? requestedModel : "";
      if (PROVIDER_OPENAI.equals(tokenProv) && !trimmedToken.startsWith("sk-proj-")) {
        try {
          return verifyOpenAiCompatible(PROVIDER_OPENAI, endpointForProvider(PROVIDER_OPENAI), trimmedToken, req, observer);
        } catch (Failure f) {
          if (f.status == 401 || f.status == 403) {
            return verifyOpenAiCompatible(PROVIDER_DEEPSEEK, endpointForProvider(PROVIDER_DEEPSEEK), trimmedToken, "", observer);
          }
          throw f;
        }
      }
      return verifyOpenAiCompatible(tokenProv, endpointForProvider(tokenProv), trimmedToken, req, observer);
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
    Failure primaryHttpFailure = null;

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
            .put("stream", false);
          putTokenLimit(ping, PROVIDER_GITHUB, chosen, 32);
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
            if (!azureEndpoint && (primaryHttpFailure == null || status == 401 || status == 403 || status == 429)) primaryHttpFailure = err;
            // Auth/permission/rate-limit failures are token-level: trying the
            // remaining models (or the Azure mirror) only repeats the same
            // rejection and masks the real error. Stop immediately.
            if (status == 401 || status == 403 || status == 429) {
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
          List<String> catalog = listGithubCatalogModels(trimmedToken, observer);
          if (catalog.isEmpty()) catalog = Arrays.asList(PREFERRED_GITHUB_MODELS);
          return new VerificationResult(PROVIDER_GITHUB, chosen, requestedModel == null || !requestedModel.trim().equalsIgnoreCase(chosen), catalog);
        } catch (JSONException badJson) {
          lastJsonFailure = new Failure("GITHUB_INVALID_JSON", 502, "GitHub Models returned a non-JSON response. Check your network or token permissions (models:read).");
        } finally {
          if (connection != null) connection.disconnect();
          if (observer != null) observer.opened(null);
        }
      }
      // Azure mirror is only a fallback for endpoint/model-availability
      // problems (404/5xx, or a non-JSON primary response). For token-level
      // errors it would just fail again and hide the primary error.
      if (!azureEndpoint && primaryHttpFailure != null
          && primaryHttpFailure.status != 404 && primaryHttpFailure.status < 500) {
        break;
      }
    }
    if (primaryHttpFailure != null) throw primaryHttpFailure;
    if (lastHttpFailure != null) throw lastHttpFailure;
    if (lastJsonFailure != null) throw lastJsonFailure;
    throw new Failure("GITHUB_VERIFY_FAILED", 502, "Could not verify GitHub Models token.");
  }

  /** Fetches the live GitHub Models catalog (`https://models.github.ai/catalog/models`) for selective multi-provider switching. */
  public List<String> listGithubCatalogModels(String token, ConnectionObserver observer) {
    List<String> out = new ArrayList<>();
    String trimmed = sanitizeKey(token);
    if (trimmed.isEmpty()) return out;
    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL("https://models.github.ai/catalog/models"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(9000);
      connection.setReadTimeout(12000);
      connection.setRequestProperty("Accept", "application/vnd.github+json");
      connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
      connection.setRequestProperty("Accept-Encoding", "identity");
      connection.setRequestProperty("User-Agent", USER_AGENT);
      connection.setRequestProperty("Authorization", "Bearer " + trimmed);
      if (connection.getResponseCode() != 200) return out;
      String raw = read(openBodyStream(connection, false), 2 * 1024 * 1024).trim();
      JSONArray arr = raw.startsWith("[") ? new JSONArray(raw) : new JSONObject(raw).optJSONArray("data");
      if (arr != null) {
        for (int i = 0; i < arr.length(); i++) {
          JSONObject obj = arr.optJSONObject(i);
          if (obj == null) continue;
          String id = obj.optString("id", "").trim();
          if (id.isEmpty() || !isSupportedOpenAiChatModel(id)) continue;
          String low = id.toLowerCase(Locale.ROOT);
          if (low.startsWith("openai/") || low.startsWith("xai/") || low.startsWith("deepseek/")
              || low.startsWith("mistral-ai/") || low.startsWith("meta/")) {
            if (!out.contains(id)) out.add(id);
          }
        }
      }
    } catch (Exception ignored) {
    } finally {
      if (connection != null) connection.disconnect();
      if (observer != null) observer.opened(null);
    }
    return out;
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

  private VerificationResult verifyOpenAiCompatible(String provider, String baseUrl, String rawKey, String requestedModel, ConnectionObserver observer) throws Exception {
    String key = sanitizeKey(rawKey);
    String effectiveBase = (baseUrl == null || baseUrl.trim().isEmpty()) ? endpointForProvider(provider) : baseUrl.trim();
    HttpsURLConnection connection = null;
    List<String> models = new ArrayList<>();
    try {
      connection = connections.open(new URL(effectiveBase + "/models"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("GET");
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(25000);
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("Accept-Encoding", "identity");
      connection.setRequestProperty("User-Agent", USER_AGENT);
      if (PROVIDER_OPENROUTER.equals(provider)) {
        connection.setRequestProperty("HTTP-Referer", OmniRouteEngine.OPENROUTER_REFERER);
        connection.setRequestProperty("X-Title", OmniRouteEngine.OPENROUTER_TITLE);
      }
      connection.setRequestProperty("Authorization", "Bearer " + key);
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        if (PROVIDER_CUSTOM.equals(provider) && (status == 404 || status == 405)) {
          // Some lightweight OmniRoute proxies skip GET /models; verify with a minimal chat ping instead.
          return verifyCustomPing(effectiveBase, key, requestedModel, observer);
        }
        throw failure(provider, status, read(openBodyStream(connection, true), 65536));
      }
      try {
        String rawBody = read(openBodyStream(connection, false), 6 * 1024 * 1024);
        JSONObject payload = parseOpenAiOrSseJson(rawBody);
        models = parseOpenAiModels(payload);
      } catch (IOException | JSONException catalogOverflowOrParse) {
        // Server already accepted auth with HTTP 200; fall back to curated provider models if catalog is huge.
        models = new ArrayList<>();
      }
    } finally {
      if (connection != null) connection.disconnect();
      if (observer != null) observer.opened(null);
    }

    if (models.isEmpty()) {
      models = new ArrayList<>(Arrays.asList(preferredModelsForProvider(provider)));
    }
    String chosen = pickBestOpenAiModel(provider, requestedModel, models);
    if (PROVIDER_OPENAI.equals(provider)) {
      // GET /models succeeds even when the account has no chat quota, so an
      // unverified "✓" here hid insufficient_quota until the first real task.
      // A tiny chat ping surfaces quota/auth/model errors at save time.
      chosen = verifyOpenAiChatPing(effectiveBase, key, chosen, models, observer);
    }
    boolean autoDetected = requestedModel == null || !requestedModel.trim().equalsIgnoreCase(chosen);
    return new VerificationResult(provider, chosen, autoDetected, models);
  }

  /** Small chat ping for OpenAI verification; tries up to 3 catalog models on model-availability errors. */
  private String verifyOpenAiChatPing(String baseUrl, String key, String chosen, List<String> models, ConnectionObserver observer) throws Exception {
    List<String> candidates = new ArrayList<>();
    if (chosen != null && !chosen.isEmpty()) candidates.add(chosen);
    for (String pref : PREFERRED_OPENAI_MODELS) {
      if (candidates.size() >= 3) break;
      for (String avail : models) {
        if (avail.equalsIgnoreCase(pref) && !candidates.contains(avail)) candidates.add(avail);
      }
    }
    Failure firstFailure = null;
    for (String candidate : candidates) {
      HttpsURLConnection connection = null;
      try {
        connection = connections.open(new URL(baseUrl + "/chat/completions"));
        if (observer != null) observer.opened(connection);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(20000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type", "application/json");
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("Accept-Encoding", "identity");
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Authorization", "Bearer " + key);
        JSONObject ping = new JSONObject()
          .put("model", candidate)
          .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", "OK")))
          .put("stream", false);
        putTokenLimit(ping, PROVIDER_OPENAI, candidate, 16);
        try (OutputStream out = connection.getOutputStream()) {
          out.write(ping.toString().getBytes(StandardCharsets.UTF_8));
        }
        int status = connection.getResponseCode();
        if (status >= 200 && status < 300) return candidate;
        Failure err = failure(PROVIDER_OPENAI, status, read(openBodyStream(connection, true), 65536));
        if (firstFailure == null) firstFailure = err;
        // Token/account-level errors will repeat on every model: surface now.
        if (status == 401 || status == 403 || status == 429 || "INSUFFICIENT_QUOTA".equals(err.code)) throw err;
      } finally {
        if (connection != null) connection.disconnect();
        if (observer != null) observer.opened(null);
      }
    }
    if (firstFailure != null) throw firstFailure;
    return chosen;
  }

  private VerificationResult verifyCustomPing(String baseUrl, String key, String requestedModel, ConnectionObserver observer) throws Exception {
    String chosen = (requestedModel != null && !requestedModel.trim().isEmpty())
      ? requestedModel.trim() : PREFERRED_CUSTOM_MODELS[0];
    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL(baseUrl + "/chat/completions"));
      if (observer != null) observer.opened(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(10000);
      connection.setReadTimeout(18000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("Accept-Encoding", "identity");
      connection.setRequestProperty("User-Agent", USER_AGENT);
      connection.setRequestProperty("Authorization", "Bearer " + key);
      byte[] ping = new JSONObject()
        .put("model", chosen)
        .put("messages", new JSONArray().put(new JSONObject().put("role", "user").put("content", "OK")))
        .put("stream", false)
        .put("max_tokens", 8)
        .toString().getBytes(StandardCharsets.UTF_8);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(ping);
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        throw failure(PROVIDER_CUSTOM, status, read(openBodyStream(connection, true), 65536));
      }
      return new VerificationResult(PROVIDER_CUSTOM, chosen, requestedModel == null || requestedModel.trim().isEmpty(), Arrays.asList(PREFERRED_CUSTOM_MODELS));
    } finally {
      if (connection != null) connection.disconnect();
      if (observer != null) observer.opened(null);
    }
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
    String[] preferred = preferredModelsForProvider(provider);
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

  /** Transcribes short 16kHz WAV speech clips via Groq Whisper, OpenAI Whisper, or Gemini Flash audio input. */
  public String transcribeWavAudio(String key, String provider, byte[] wavBytes, String langHint, ConnectionObserver observer) throws Exception {
    String cleanKey = sanitizeKey(key);
    if (cleanKey.isEmpty() || wavBytes == null || wavBytes.length <= 44) return "";
    String cleanLang = langHint == null ? "bn" : langHint.split("[-_]")[0].trim().toLowerCase(Locale.ROOT);
    if (cleanLang.length() != 2) cleanLang = "bn";

    if (PROVIDER_GROQ.equals(provider) || PROVIDER_OPENAI.equals(provider)) {
      String endpoint = PROVIDER_GROQ.equals(provider)
        ? "https://api.groq.com/openai/v1/audio/transcriptions"
        : "https://api.openai.com/v1/audio/transcriptions";
      String sttModel = PROVIDER_GROQ.equals(provider) ? "whisper-large-v3-turbo" : "whisper-1";
      String boundary = "----JarvisWav" + Long.toHexString(System.nanoTime());
      HttpsURLConnection connection = null;
      try {
        connection = connections.open(new URL(endpoint));
        if (observer != null) observer.opened(connection);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(20000);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + cleanKey);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        ByteArrayOutputStream form = new ByteArrayOutputStream();
        writeFormField(form, boundary, "model", sttModel);
        writeFormField(form, boundary, "language", cleanLang);
        writeFormField(form, boundary, "response_format", "json");
        form.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"speech.wav\"\r\nContent-Type: audio/wav\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        form.write(wavBytes);
        form.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        try (OutputStream out = connection.getOutputStream()) {
          out.write(form.toByteArray());
        }
        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
          throw failure(provider, status, read(openBodyStream(connection, true), 65536));
        }
        JSONObject root = new JSONObject(read(openBodyStream(connection, false), 65536));
        return root.optString("text", "").trim();
      } finally {
        if (connection != null) connection.disconnect();
        if (observer != null) observer.opened(null);
      }
    }

    // Gemini inline WAV transcription fallback
    HttpsURLConnection connection = null;
    try {
      connection = connections.open(new URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent"));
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
        .put(new JSONObject().put("text", "Transcribe the exact spoken words verbatim in their original language (Bengali, Hindi, or English). Output ONLY the transcript text with no quotes or notes. If only silence or background noise, output an empty string."));
      JSONObject body = new JSONObject()
        .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", parts)))
        .put("generationConfig", new JSONObject().put("temperature", 0.0).put("maxOutputTokens", 180));
      try (OutputStream out = connection.getOutputStream()) {
        out.write(body.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        throw failure(PROVIDER_GEMINI, status, read(openBodyStream(connection, true), 65536));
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

  private static void writeFormField(ByteArrayOutputStream out, String boundary, String name, String value) throws IOException {
    out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n").getBytes(StandardCharsets.UTF_8));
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
