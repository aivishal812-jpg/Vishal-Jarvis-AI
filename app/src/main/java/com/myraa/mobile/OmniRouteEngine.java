package com.myraa.mobile;

import android.content.Context;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * In-app OmniRoute Gateway Engine for Android:
 * <ul>
 *   <li>Multi-provider OpenAI-compatible routing (OpenRouter, OpenAI, DeepSeek, Mistral, and Custom OmniRoute HTTPS `/v1` gateways).</li>
 *   <li>Strict SSRF-safe validation for custom OmniRoute endpoint URLs (HTTPS-only, private/loopback/link-local hosts blocked).</li>
 *   <li>Quota-aware Combo Router &amp; Circuit Breaker cooldowns (auto-skips rate-limited 429 / failing 5xx models across turns).</li>
 *   <li>RTK / Caveman-style Token &amp; Context Compression (cuts redundant whitespace/noise &amp; bulky middle turns cleanly).</li>
 * </ul>
 */
public final class OmniRouteEngine {
  public static final long DEFAULT_COOLDOWN_MS = 45_000L;
  public static final long MODEL_MISSING_COOLDOWN_MS = 120_000L;
  public static final long CREDIT_COOLDOWN_MS = 600_000L;
  public static final String OPENROUTER_REFERER = "https://appassets.androidplatform.net";
  public static final String OPENROUTER_TITLE = "Vishal Jarvis";

  private static final ConcurrentHashMap<String, Long> COOLDOWNS = new ConcurrentHashMap<>();
  private static volatile long openRouterCreditLimitedUntilMs = 0L;
  private static final Pattern MULTI_BLANK_LINES = Pattern.compile("\\n{3,}");
  private static final Pattern TRAILING_LINE_WS = Pattern.compile("[ \\t]+(\\r?\\n)");
  private static final Pattern MULTI_INLINE_SPACES = Pattern.compile("(?<=\\S)[ \\t]{3,}(?=\\S)");

  public static final class CompressionResult {
    public final String text;
    public final int estimatedTokensSaved;

    public CompressionResult(String text, int estimatedTokensSaved) {
      this.text = text == null ? "" : text;
      this.estimatedTokensSaved = Math.max(0, estimatedTokensSaved);
    }
  }

  public static final class MessagesCompressionResult {
    public final JSONArray messages;
    public final int estimatedTokensSaved;

    public MessagesCompressionResult(JSONArray messages, int estimatedTokensSaved) {
      this.messages = messages;
      this.estimatedTokensSaved = Math.max(0, estimatedTokensSaved);
    }
  }

  private OmniRouteEngine() {}

  /**
   * Validates and normalizes a Custom OmniRoute / OpenAI-Compatible base URL (`/v1`).
   * Blank input clears the custom endpoint cleanly.
   * Rejects non-HTTPS URLs, embedded credentials, and loopback/private/link-local addresses (SSRF guard).
   */
  public static String validateCustomEndpoint(String rawUrl) {
    String trimmed = rawUrl == null ? "" : rawUrl.trim();
    if (trimmed.isEmpty()) return "";
    if (trimmed.length() > 512) {
      throw new IllegalArgumentException("Custom OmniRoute URL 512 অক্ষরের মধ্যে হতে হবে।");
    }
    URI uri;
    try {
      uri = new URI(trimmed);
    } catch (Exception e) {
      throw new IllegalArgumentException("অবৈধ Custom OmniRoute URL ফরম্যাট। সঠিক https://.../v1 লিঙ্ক দাও।");
    }
    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    if (!"https".equals(scheme)) {
      throw new IllegalArgumentException("নিরাপত্তার জন্য শুধুমাত্র https:// OmniRoute গেটওয়ে অনুমোদিত।");
    }
    String userInfo = uri.getUserInfo();
    if (userInfo != null && !userInfo.isEmpty()) {
      throw new IllegalArgumentException("URL-এর মধ্যে username বা password রাখা যাবে না।");
    }
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    while (host.endsWith(".")) {
      host = host.substring(0, host.length() - 1);
    }
    if (host.isEmpty() || McpClientManager.isBlockedHostName(host)) {
      throw new IllegalArgumentException("লোকাল বা প্রাইভেট নেটওয়ার্ক আইপি অনুমোদিত নয়। পাবলিক HTTPS গেটওয়ে URL দাও।");
    }
    String path = uri.getRawPath() == null ? "" : uri.getRawPath();
    while (path.endsWith("/")) {
      path = path.substring(0, path.length() - 1);
    }
    if (path.toLowerCase(Locale.ROOT).endsWith("/chat/completions")) {
      path = path.substring(0, path.length() - "/chat/completions".length());
    } else if (path.toLowerCase(Locale.ROOT).endsWith("/models")) {
      path = path.substring(0, path.length() - "/models".length());
    }
    while (path.endsWith("/")) {
      path = path.substring(0, path.length() - 1);
    }
    StringBuilder normalized = new StringBuilder();
    normalized.append("https://").append(host);
    if (uri.getPort() > 0 && uri.getPort() != 443) {
      normalized.append(':').append(uri.getPort());
    }
    if (!path.isEmpty()) {
      normalized.append(path);
    }
    return normalized.toString();
  }

  /** Resolves the safe outbound HTTPS base URL for any configured provider. */
  public static String resolveEndpoint(Context app, String provider) throws GeminiAccess.Failure {
    if (GeminiAccess.PROVIDER_CUSTOM.equals(provider)) {
      String raw = app == null ? "" : JarvisPrefs.omniEndpoint(app);
      try {
        String safe = validateCustomEndpoint(raw);
        if (safe.isEmpty()) {
          throw new GeminiAccess.Failure("OMNI_ENDPOINT_MISSING", 0,
            "Settings → Connection-এ Custom OmniRoute URL (https://.../v1) সেভ করো।");
        }
        return safe;
      } catch (IllegalArgumentException bad) {
        throw new GeminiAccess.Failure("OMNI_ENDPOINT_INVALID", 0, bad.getMessage());
      }
    }
    return GeminiAccess.endpointForProvider(provider);
  }

  /** True for reasoning models that forbid temperature or need capped/safe parameter handling. */
  public static boolean isReasoningModel(String model) {
    if (model == null) return false;
    String low = model.trim().toLowerCase(Locale.ROOT);
    if (low.isEmpty()) return false;
    String tail = low.contains("/") ? low.substring(low.lastIndexOf('/') + 1) : low;
    return tail.startsWith("o1")
      || tail.startsWith("o3")
      || tail.startsWith("o4")
      || tail.contains("deepseek-r1")
      || tail.contains("deepseek-reasoner")
      || tail.contains("qwq");
  }

  // --------------------------------------------------- Quota-Aware Circuit Breaker

  private static String circuitKey(String provider, String model) {
    String p = provider == null ? "" : provider.trim().toLowerCase(Locale.ROOT);
    String m = model == null ? "" : model.trim().toLowerCase(Locale.ROOT);
    return p + ":" + m;
  }

  public static boolean isOpenRouterFreeModel(String model) {
    if (model == null) return false;
    String low = model.trim().toLowerCase(Locale.ROOT);
    return "openrouter/free".equals(low) || low.endsWith(":free");
  }

  public static void markOpenRouterCreditLimited() {
    markOpenRouterCreditLimited(System.currentTimeMillis());
  }

  static void markOpenRouterCreditLimited(long nowMs) {
    openRouterCreditLimitedUntilMs = Math.max(openRouterCreditLimitedUntilMs, nowMs + CREDIT_COOLDOWN_MS);
  }

  public static boolean isOpenRouterCreditLimited() {
    return isOpenRouterCreditLimited(System.currentTimeMillis());
  }

  static boolean isOpenRouterCreditLimited(long nowMs) {
    long until = openRouterCreditLimitedUntilMs;
    if (until <= 0L) return false;
    if (nowMs >= until) {
      openRouterCreditLimitedUntilMs = 0L;
      return false;
    }
    return true;
  }

  public static void recordFailure(String provider, String model, int status) {
    recordFailure(provider, model, status, System.currentTimeMillis());
  }

  static void recordFailure(String provider, String model, int status, long nowMs) {
    if (GeminiAccess.PROVIDER_OPENROUTER.equalsIgnoreCase(provider) && status == 402) {
      markOpenRouterCreditLimited(nowMs);
    }
    if (model == null || model.trim().isEmpty()) return;
    if (status == 402 || status == 429 || status >= 500 || status == 404 || status == 413) {
      long ttl = status == 402 ? CREDIT_COOLDOWN_MS
        : (status == 404 ? MODEL_MISSING_COOLDOWN_MS : DEFAULT_COOLDOWN_MS);
      COOLDOWNS.put(circuitKey(provider, model), Long.valueOf(nowMs + ttl));
    }
  }

  public static void recordSuccess(String provider, String model) {
    if (model == null || model.trim().isEmpty()) return;
    COOLDOWNS.remove(circuitKey(provider, model));
    if (GeminiAccess.PROVIDER_OPENROUTER.equalsIgnoreCase(provider) && !isOpenRouterFreeModel(model)) {
      openRouterCreditLimitedUntilMs = 0L;
    }
  }

  public static void clearCooldowns() {
    COOLDOWNS.clear();
    openRouterCreditLimitedUntilMs = 0L;
  }

  public static boolean isCoolingDown(String provider, String model) {
    return isCoolingDown(provider, model, System.currentTimeMillis());
  }

  static boolean isCoolingDown(String provider, String model, long nowMs) {
    if (model == null || model.trim().isEmpty()) return false;
    String key = circuitKey(provider, model);
    Long until = COOLDOWNS.get(key);
    if (until == null) return false;
    if (nowMs >= until.longValue()) {
      COOLDOWNS.remove(key, until);
      return false;
    }
    return true;
  }

  /**
   * Reorders candidate models so healthy (non-cooling) models always run before
   * rate-limited (`429`) or degraded (`5xx`) models, and automatically elevates `:free` models
   * ahead of paid models when OpenRouter reports HTTP 402 credit limits.
   */
  public static List<String> orderAvailableCandidates(String provider, List<String> candidates) {
    return orderAvailableCandidates(provider, candidates, System.currentTimeMillis());
  }

  static List<String> orderAvailableCandidates(String provider, List<String> candidates, long nowMs) {
    boolean preferFreeOnly = GeminiAccess.PROVIDER_OPENROUTER.equalsIgnoreCase(provider)
      && isOpenRouterCreditLimited(nowMs);
    List<String> healthyFree = new ArrayList<>();
    List<String> healthyPaid = new ArrayList<>();
    List<String> cooling = new ArrayList<>();
    if (candidates != null) {
      for (String c : candidates) {
        if (c == null || c.trim().isEmpty()) continue;
        String clean = c.trim();
        if (healthyFree.contains(clean) || healthyPaid.contains(clean) || cooling.contains(clean)) continue;
        if (isCoolingDown(provider, clean, nowMs)) {
          cooling.add(clean);
        } else if (preferFreeOnly && isOpenRouterFreeModel(clean)) {
          healthyFree.add(clean);
        } else {
          healthyPaid.add(clean);
        }
      }
    }
    List<String> ordered = new ArrayList<>(healthyFree.size() + healthyPaid.size() + cooling.size());
    ordered.addAll(healthyFree);
    ordered.addAll(healthyPaid);
    ordered.addAll(cooling);
    return ordered;
  }

  // ------------------------------------------------ RTK / Caveman Token Compression

  /**
   * Compacts redundant whitespace, trailing line padding, verbose HTML comments,
   * and bloated middle sections while preserving JSON blocks, code indentation, and
   * verified math/research context.
   */
  public static CompressionResult compressPromptText(String raw, int maxChars) {
    if (raw == null || raw.isEmpty()) return new CompressionResult("", 0);
    int origLen = raw.length();
    String out = raw;

    // Trim trailing spaces/tabs per line without altering leading code indentation
    out = TRAILING_LINE_WS.matcher(out).replaceAll("$1");
    // Collapse 3+ consecutive blank lines down to 2 newlines
    out = MULTI_BLANK_LINES.matcher(out).replaceAll("\n\n");
    // Collapse excessive internal horizontal spacing (3+ spaces/tabs mid-line)
    out = MULTI_INLINE_SPACES.matcher(out).replaceAll(" ");
    // Remove verbose non-essential HTML remarks except doctype / CDATA
    out = out.replaceAll("<!--(?!\\s*trimmed)(?!\\[if)[\\s\\S]{1,400}?-->", "");
    out = MULTI_BLANK_LINES.matcher(out).replaceAll("\n\n").trim();

    if (maxChars > 240 && out.length() > maxChars) {
      int head = (int) (maxChars * 0.62);
      int tail = Math.max(80, maxChars - head - 48);
      if (head + tail < out.length()) {
        out = out.substring(0, head).trim()
          + "\n... [compressed for token efficiency] ...\n"
          + out.substring(out.length() - tail).trim();
      } else {
        out = out.substring(0, maxChars).trim();
      }
    }
    int savedChars = Math.max(0, origLen - out.length());
    int savedTokens = savedChars == 0 ? 0 : Math.max(1, (savedChars + 3) / 4);
    return new CompressionResult(out, savedTokens);
  }

  /**
   * Compacts an OpenAI `messages` conversation array by trimming verbose intermediate
   * assistant/tool turns while keeping the system prompt and the latest 4 turns intact.
   */
  public static MessagesCompressionResult compressOpenAiMessages(JSONArray messages, int maxMiddleChars) {
    if (messages == null) return new MessagesCompressionResult(new JSONArray(), 0);
    int len = messages.length();
    if (len <= 5) {
      return new MessagesCompressionResult(messages, 0);
    }
    int savedChars = 0;
    int cap = Math.max(160, maxMiddleChars);
    int protectTailStart = Math.max(1, len - 4);
    JSONArray out = new JSONArray();
    for (int i = 0; i < len; i++) {
      JSONObject msg = messages.optJSONObject(i);
      if (msg == null) continue;
      if (i == 0 || i >= protectTailStart) {
        out.put(msg);
        continue;
      }
      try {
        JSONObject copy = new JSONObject(msg.toString());
        Object contentObj = copy.opt("content");
        if (contentObj instanceof String) {
          String text = (String) contentObj;
          CompressionResult cr = compressPromptText(text, cap);
          if (cr.text.length() < text.length()) {
            savedChars += (text.length() - cr.text.length());
            copy.put("content", cr.text);
          }
        }
        out.put(copy);
      } catch (Exception ignored) {
        out.put(msg);
      }
    }
    int savedTokens = savedChars == 0 ? 0 : Math.max(1, (savedChars + 3) / 4);
    return new MessagesCompressionResult(out, savedTokens);
  }

  /** Records cumulative estimated token savings into JarvisPrefs when running inside Android. */
  public static void recordTokensSaved(Context app, int estimatedTokens) {
    if (app == null || estimatedTokens <= 0) return;
    try {
      JarvisPrefs.addOmniTokensSaved(app, estimatedTokens);
    } catch (Exception ignored) { }
  }

  // ------------------------------------------------ Cross-Gateway Unified Routing

  public static final class RouteTarget {
    public final String slot;
    public final String provider;
    public final String apiKey;
    public final String model;

    public RouteTarget(String slot, String provider, String apiKey, String model) {
      this.slot = slot == null ? "" : slot;
      this.provider = provider == null ? "" : provider;
      this.apiKey = apiKey == null ? "" : apiKey;
      this.model = model == null ? "" : model;
    }
  }

  /**
   * Resolves the best available credential + wire model ID for a requested model across
   * Primary key, dedicated OpenRouter Hub key, and GitHub Models PAT so users never need
   * separate API keys for Grok, DeepSeek, Claude Sonnet, or GPT-4.1.
   */
  public static RouteTarget resolveTargetForModel(
      String requestedModel,
      String primaryKey,
      String customEndpoint,
      String openRouterToken,
      String githubToken) {
    String cleanModel = requestedModel == null ? "" : requestedModel.trim();
    String pKey = GeminiAccess.sanitizeKey(primaryKey);
    String orKey = GeminiAccess.sanitizeKey(openRouterToken);
    String ghKey = GeminiAccess.sanitizeKey(githubToken);
    String pProv = pKey.isEmpty() ? "" : GeminiAccess.detectProvider(pKey, cleanModel, customEndpoint);
    String low = cleanModel.toLowerCase(Locale.ROOT);

    // 1. Direct match on Primary key if it owns this model family
    if (!pKey.isEmpty() && !cleanModel.isEmpty() && GeminiAccess.isProviderModelMatch(pProv, cleanModel)) {
      String slot = GeminiAccess.PROVIDER_GITHUB.equals(pProv) ? GeminiAccess.PROVIDER_GITHUB
        : GeminiAccess.PROVIDER_OPENROUTER.equals(pProv) ? GeminiAccess.PROVIDER_OPENROUTER
        : GeminiAccess.PROVIDER_OPENAI.equals(pProv) ? GeminiAccess.PROVIDER_OPENAI
        : GeminiAccess.PROVIDER_GEMINI;
      return new RouteTarget(slot, pProv, pKey, cleanModel);
    }

    // 2. GitHub Models PAT (1 free token -> GPT-4o / GPT-4.1 / xAI Grok 3 / DeepSeek V3 & R1)
    if (!ghKey.isEmpty()) {
      String ghModel = "";
      if (GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_GITHUB, cleanModel)) {
        ghModel = cleanModel;
      } else if (low.equals("grok-3") || low.equals("x-ai/grok-3")) {
        ghModel = "xai/grok-3";
      } else if (low.equals("grok-3-mini") || low.equals("x-ai/grok-3-mini")) {
        ghModel = "xai/grok-3-mini";
      } else if (low.equals("deepseek-reasoner") || low.equals("deepseek/deepseek-r1") || low.equals("deepseek/deepseek-r1:free")) {
        ghModel = "deepseek/DeepSeek-R1";
      } else if (low.equals("deepseek-chat") || low.contains("deepseek-v3")) {
        ghModel = "deepseek/DeepSeek-V3-0324";
      } else if (low.equals("gpt-4.1") || low.equals("gpt-4o") || low.equals("gpt-4o-mini")) {
        ghModel = "openai/" + cleanModel;
      }
      if (!ghModel.isEmpty()) {
        // Prefer dedicated OpenRouter when user explicitly picked a :free or openrouter/ model
        if (!orKey.isEmpty() && (low.endsWith(":free") || low.startsWith("x-ai/"))) {
          return new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, orKey, cleanModel);
        }
        return new RouteTarget(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.PROVIDER_GITHUB, ghKey, ghModel);
      }
    }

    // 3. Dedicated OpenRouter Hub key (1 key -> Claude Sonnet 4/3.7/Haiku, Grok 3, DeepSeek, GPT-4.1, Gemini, Mistral, Free Auto)
    if (!orKey.isEmpty()) {
      String orModel = "";
      if (cleanModel.contains("/")
          && !low.startsWith("xai/")
          && GeminiAccess.isProviderModelMatch(GeminiAccess.PROVIDER_OPENROUTER, cleanModel)) {
        orModel = cleanModel;
      } else if (low.equals("claude-sonnet-4") || low.equals("claude-4-sonnet")) {
        orModel = "anthropic/claude-sonnet-4";
      } else if (low.equals("claude-3.7-sonnet")) {
        orModel = "anthropic/claude-3.7-sonnet";
      } else if (low.equals("claude-3.5-haiku")) {
        orModel = "anthropic/claude-3.5-haiku";
      } else if (low.startsWith("xai/")) {
        orModel = "x-ai/" + cleanModel.substring(4);
      } else if (low.startsWith("grok-")) {
        orModel = "x-ai/" + cleanModel;
      } else if (low.equals("deepseek-chat")) {
        orModel = "deepseek/deepseek-chat-v3-0324:free";
      } else if (low.equals("deepseek-reasoner")) {
        orModel = "deepseek/deepseek-r1:free";
      } else if (low.startsWith("gpt-") || low.startsWith("o4-") || low.startsWith("o3-")) {
        orModel = "openai/" + cleanModel;
      } else if (low.startsWith("gemini-")) {
        orModel = "google/" + cleanModel;
      } else if (low.startsWith("mistral")) {
        orModel = "mistralai/" + cleanModel;
      }
      if (!orModel.isEmpty()) {
        return new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, orKey, orModel);
      }
    }

    return null;
  }

  /**
   * Builds a live cross-server Auto-Route candidate list across all currently configured keys
   * (Primary Gemini/Groq/etc., OpenRouter Hub, GitHub Models) filtered so healthy non-cooling
   * live server targets always run first.
   */
  public static List<RouteTarget> buildLiveAutoPlan(
      String prompt,
      boolean coding,
      boolean math,
      boolean hasMedia,
      String primaryKey,
      String customEndpoint,
      List<String> discoveredPrimary,
      String openRouterToken,
      List<String> discoveredOpenRouter,
      String githubToken,
      List<String> discoveredGithub) {
    List<RouteTarget> raw = new ArrayList<>();
    String pKey = GeminiAccess.sanitizeKey(primaryKey);
    String orKey = GeminiAccess.sanitizeKey(openRouterToken);
    String ghKey = GeminiAccess.sanitizeKey(githubToken);

    if (!pKey.isEmpty()) {
      String pProv = GeminiAccess.detectProvider(pKey, "", customEndpoint);
      if (GeminiAccess.PROVIDER_GEMINI.equals(pProv)) {
        String smart = GeminiAccess.pickSmartGeminiModel(prompt, discoveredPrimary, coding, math, hasMedia);
        if (!smart.isEmpty()) raw.add(new RouteTarget(GeminiAccess.PROVIDER_GEMINI, pProv, pKey, smart));
        for (String m : GeminiAccess.PREFERRED_GEMINI_MODELS) {
          raw.add(new RouteTarget(GeminiAccess.PROVIDER_GEMINI, pProv, pKey, m));
        }
      } else if (GeminiAccess.PROVIDER_GROQ.equals(pProv)) {
        String smart = GeminiAccess.pickSmartGroqModel(prompt, discoveredPrimary, coding, math, hasMedia);
        if (!smart.isEmpty()) raw.add(new RouteTarget(GeminiAccess.PROVIDER_GEMINI, pProv, pKey, smart));
        for (String m : GeminiAccess.PREFERRED_GROQ_MODELS) {
          raw.add(new RouteTarget(GeminiAccess.PROVIDER_GEMINI, pProv, pKey, m));
        }
      } else if (GeminiAccess.PROVIDER_OPENROUTER.equals(pProv) || GeminiAccess.PROVIDER_CUSTOM.equals(pProv)) {
        String smart = GeminiAccess.pickSmartOpenRouterModel(prompt, discoveredPrimary, coding, math, hasMedia);
        if (!smart.isEmpty()) raw.add(new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, pProv, pKey, smart));
        for (String m : GeminiAccess.preferredModelsForProvider(pProv)) {
          raw.add(new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, pProv, pKey, m));
        }
      } else {
        String primarySlot = GeminiAccess.PROVIDER_OPENAI.equals(pProv)
          ? GeminiAccess.PROVIDER_OPENAI : GeminiAccess.PROVIDER_GEMINI;
        for (String m : GeminiAccess.preferredModelsForProvider(pProv)) {
          raw.add(new RouteTarget(primarySlot, pProv, pKey, m));
        }
      }
    }

    if (!orKey.isEmpty()) {
      String smartOr = GeminiAccess.pickSmartOpenRouterModel(prompt, discoveredOpenRouter, coding, math, hasMedia);
      if (!smartOr.isEmpty()) raw.add(new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, orKey, smartOr));
      if (coding) {
        raw.add(new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, orKey, "deepseek/deepseek-chat-v3-0324:free"));
      }
      raw.add(new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, orKey, "openrouter/free"));
      for (String m : GeminiAccess.PREFERRED_OPENROUTER_MODELS) {
        raw.add(new RouteTarget(GeminiAccess.PROVIDER_OPENROUTER, GeminiAccess.PROVIDER_OPENROUTER, orKey, m));
      }
    }

    String ghProv = ghKey.isEmpty() ? "" : GeminiAccess.detectProvider(ghKey, "", customEndpoint);
    if (!ghKey.isEmpty() && !GeminiAccess.PROVIDER_GITHUB.equals(ghProv)
        && GeminiAccess.isOpenAiStyleProvider(ghProv)) {
      String secSlot = GeminiAccess.PROVIDER_OPENAI.equals(ghProv)
        ? GeminiAccess.PROVIDER_OPENAI
        : GeminiAccess.PROVIDER_OPENROUTER.equals(ghProv) ? GeminiAccess.PROVIDER_OPENROUTER
        : GeminiAccess.PROVIDER_GEMINI;
      for (String m : GeminiAccess.preferredModelsForProvider(ghProv)) {
        raw.add(new RouteTarget(secSlot, ghProv, ghKey, m));
      }
    } else if (!ghKey.isEmpty()) {
      String smartGh = GeminiAccess.pickSmartGithubModel(prompt, discoveredGithub, coding, math, hasMedia, false);
      if (!smartGh.isEmpty()) raw.add(new RouteTarget(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.PROVIDER_GITHUB, ghKey, smartGh));
      List<String> ghPool = (discoveredGithub != null && !discoveredGithub.isEmpty()) ? discoveredGithub : java.util.Arrays.asList(GeminiAccess.PREFERRED_GITHUB_MODELS);
      for (String m : ghPool) {
        raw.add(new RouteTarget(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.PROVIDER_GITHUB, ghKey, m));
      }
      for (String m : GeminiAccess.PREFERRED_GITHUB_MODELS) {
        raw.add(new RouteTarget(GeminiAccess.PROVIDER_GITHUB, GeminiAccess.PROVIDER_GITHUB, ghKey, m));
      }
    }

    boolean orCreditLimited = isOpenRouterCreditLimited();
    List<RouteTarget> healthy = new ArrayList<>();
    List<RouteTarget> deferredPaidOr = new ArrayList<>();
    List<RouteTarget> cooling = new ArrayList<>();
    java.util.HashSet<String> seen = new java.util.HashSet<>();
    for (RouteTarget t : raw) {
      if (t.model.isEmpty() || t.apiKey.isEmpty()) continue;
      String k = t.provider + "|" + t.model.toLowerCase(Locale.ROOT);
      if (!seen.add(k)) continue;
      if (isCoolingDown(t.provider, t.model)) {
        cooling.add(t);
      } else if (orCreditLimited && GeminiAccess.PROVIDER_OPENROUTER.equals(t.provider) && !isOpenRouterFreeModel(t.model)) {
        deferredPaidOr.add(t);
      } else {
        healthy.add(t);
      }
    }
    healthy.addAll(deferredPaidOr);
    healthy.addAll(cooling);
    return healthy;
  }

  /**
   * Determines whether Live Voice must use the native STT -> AiAgent -> TTS loop instead of
   * Gemini Live WebSocket. Keeps AUTO-route synchronized with buildLiveAutoPlan's top server.
   */
  public static boolean shouldUseNativeVoice(
      String activeSlot,
      String activeProvider,
      boolean hasPrimaryKey,
      boolean forceNative,
      List<RouteTarget> liveAutoPlan) {
    if (forceNative || !hasPrimaryKey) return true;
    String slot = activeSlot == null ? "" : activeSlot.trim().toLowerCase(Locale.ROOT);
    String prov = activeProvider == null ? "" : activeProvider.trim().toLowerCase(Locale.ROOT);
    if (GeminiAccess.PROVIDER_GITHUB.equals(slot) || GeminiAccess.PROVIDER_OPENROUTER.equals(slot)
        || GeminiAccess.PROVIDER_OPENAI.equals(slot)) {
      return true;
    }
    if (JarvisPrefs.SLOT_AUTO.equals(slot)) {
      if (liveAutoPlan != null && !liveAutoPlan.isEmpty()) {
        return !GeminiAccess.PROVIDER_GEMINI.equals(liveAutoPlan.get(0).provider);
      }
      return !GeminiAccess.PROVIDER_GEMINI.equals(prov);
    }
    return !GeminiAccess.PROVIDER_GEMINI.equals(prov);
  }

  /** Steps SpeechRecognizer language across bn-IN -> en-IN -> en-US on language/service errors. */
  public static String nextNativeSpeechLanguage(String currentLang, String configuredLang, int errorCode) {
    boolean langSensitive = errorCode == 12 || errorCode == 13 || errorCode == 5 || errorCode == 11 || errorCode == 2;
    String cur = currentLang != null && !currentLang.isEmpty()
      ? currentLang
      : (configuredLang == null || configuredLang.trim().isEmpty() ? "bn-IN" : configuredLang.trim());
    if (!langSensitive) return cur;
    if (cur.toLowerCase(Locale.ROOT).startsWith("bn")) return "en-IN";
    if (!"en-US".equalsIgnoreCase(cur)) return "en-US";
    return "en-US";
  }

  /** Encodes 16-bit mono PCM audio into a standard 44-byte RIFF/WAVE container. */
  public static byte[] encodePcm16ToWav(byte[] pcm16, int sampleRate) {
    if (pcm16 == null) pcm16 = new byte[0];
    int rate = sampleRate > 0 ? sampleRate : 16000;
    int dataLen = pcm16.length;
    int totalDataLen = dataLen + 36;
    int byteRate = rate * 2;
    byte[] out = new byte[44 + dataLen];
    out[0] = 'R'; out[1] = 'I'; out[2] = 'F'; out[3] = 'F';
    out[4] = (byte) (totalDataLen & 0xff);
    out[5] = (byte) ((totalDataLen >> 8) & 0xff);
    out[6] = (byte) ((totalDataLen >> 16) & 0xff);
    out[7] = (byte) ((totalDataLen >> 24) & 0xff);
    out[8] = 'W'; out[9] = 'A'; out[10] = 'V'; out[11] = 'E';
    out[12] = 'f'; out[13] = 'm'; out[14] = 't'; out[15] = ' ';
    out[16] = 16; out[17] = 0; out[18] = 0; out[19] = 0;
    out[20] = 1; out[21] = 0;
    out[22] = 1; out[23] = 0;
    out[24] = (byte) (rate & 0xff);
    out[25] = (byte) ((rate >> 8) & 0xff);
    out[26] = (byte) ((rate >> 16) & 0xff);
    out[27] = (byte) ((rate >> 24) & 0xff);
    out[28] = (byte) (byteRate & 0xff);
    out[29] = (byte) ((byteRate >> 8) & 0xff);
    out[30] = (byte) ((byteRate >> 16) & 0xff);
    out[31] = (byte) ((byteRate >> 24) & 0xff);
    out[32] = 2; out[33] = 0;
    out[34] = 16; out[35] = 0;
    out[36] = 'd'; out[37] = 'a'; out[38] = 't'; out[39] = 'a';
    out[40] = (byte) (dataLen & 0xff);
    out[41] = (byte) ((dataLen >> 8) & 0xff);
    out[42] = (byte) ((dataLen >> 16) & 0xff);
    out[43] = (byte) ((dataLen >> 24) & 0xff);
    if (dataLen > 0) System.arraycopy(pcm16, 0, out, 44, dataLen);
    return out;
  }
}
