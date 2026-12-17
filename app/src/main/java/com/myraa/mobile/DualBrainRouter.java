package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Dual-Brain Mixture-of-Agents (MoA) + RouteLLM Smart Router + Offline Local Fallback Engine.
 *
 * Connects the user's Primary AI Key (Gemini / Grok / Groq) with an official Secondary AI Brain
 * (GitHub Models at https://models.github.ai/inference — GPT-4o, DeepSeek-R1, Llama-3.3, Phi-4):
 * - RouteLLM Classifier routes trivial requests to the fast primary model and complex coding/reasoning
 *   tasks to Dual-Brain MoA collaboration (Builder + Critic/Upgrader).
 * - Automatic Failover seamlessly cascades to GitHub Models if Primary hits quota/rate-limit/5xx.
 * - Offline Local Brain answers math, time, semantic vector memory & vault queries even without internet.
 */
final class DualBrainRouter {
  enum Route { FAST_PRIMARY, DUAL_BRAIN_MOA, SECONDARY_GITHUB_ONLY, OFFLINE_LOCAL }

  private static final Pattern COMPLEX_REASONING = Pattern.compile(
    "(?iu)(\\b(architect|architecture|algorithm|compare|analyze|analyse|debug|refactor|optimize|proof|derive|theorem|system\\s+design|full[- ]?stack|3d|game|racing|strategy|business\\s+plan|deep\\s+dive|step\\s+by\\s+step|pros\\s+and\\s+cons|explain\\s+in\\s+detail)\\b|আর্কিটেকচার|অ্যালগরিদম|বিশ্লেষণ|বিস্তারিত|প্রমাণ\\s*করো|তুলনা\\s*করো|গেম\\s*বানা|থ্রিডি|ডিবাগ|অপ্টিমাইজ)");

  private DualBrainRouter() {}

  /** RouteLLM-inspired lightweight complexity & availability router (pure JVM testable). */
  static Route classifyRoute(String prompt, boolean hasPrimary, boolean hasSecondary, boolean moaEnabled) {
    if (!hasPrimary && !hasSecondary) return Route.OFFLINE_LOCAL;
    if (!hasPrimary) return Route.SECONDARY_GITHUB_ONLY;
    if (!hasSecondary || !moaEnabled) return Route.FAST_PRIMARY;
    String p = prompt == null ? "" : prompt.trim();
    boolean complex = p.length() >= 90
      || COMPLEX_REASONING.matcher(p).find()
      || AiAgent.isCodingRequest(p)
      || AiAgent.isMathRequest(p);
    return complex ? Route.DUAL_BRAIN_MOA : Route.FAST_PRIMARY;
  }

  static boolean hasSecondaryBrain(Context context) {
    if (context == null) return false;
    SharedPreferences prefs = JarvisPrefs.get(context);
    if (CredentialVault.hasGithubToken(prefs) && !GeminiAccess.sanitizeKey(CredentialVault.readGithubToken(prefs)).isEmpty()) {
      return true;
    }
    if (CredentialVault.hasOpenRouterToken(prefs) && !GeminiAccess.sanitizeKey(CredentialVault.readOpenRouterToken(prefs)).isEmpty()) {
      return true;
    }
    try {
      String primary = GeminiAccess.sanitizeKey(CredentialVault.read(prefs));
      String pProv = GeminiAccess.detectProvider(primary, "", JarvisPrefs.omniEndpoint(context));
      return !primary.isEmpty() && (GeminiAccess.PROVIDER_GITHUB.equals(pProv)
        || GeminiAccess.PROVIDER_GROQ.equals(pProv)
        || GeminiAccess.PROVIDER_GROK.equals(pProv)
        || GeminiAccess.PROVIDER_OPENROUTER.equals(pProv)
        || GeminiAccess.PROVIDER_OPENAI.equals(pProv)
        || GeminiAccess.PROVIDER_DEEPSEEK.equals(pProv)
        || GeminiAccess.PROVIDER_MISTRAL.equals(pProv)
        || GeminiAccess.PROVIDER_CUSTOM.equals(pProv));
    } catch (Exception ignored) {
      return false;
    }
  }

  /**
   * Builds a compact, high-signal system prompt (<= 2,200 chars / ~550 tokens) for GitHub Models chat
   * and failover so the 24,000-character Gemini tool manual never exceeds GitHub Models' 8K / 4K free-tier cap.
   * Preserves verified math, live research, vault, and semantic memory sections while keeping HTML blueprints intact.
   */
  static String buildCompactChatSystemPrompt(String rawInstruction) {
    if (rawInstruction == null || rawInstruction.trim().isEmpty()) {
      return "You are Vishal Jarvis, created by Vishal. Default to natural West Bengal Bengali unless the user writes in another language. Answer clearly, accurately, and concisely.";
    }
    String trimmed = rawInstruction.trim();
    // If this is a CodeArchitectEngine HTML blueprint, keep up to 3,600 chars directly
    if (trimmed.toLowerCase(Locale.ROOT).contains("<!doctype html>")) {
      return trimForGithubFreeTier(trimmed, 3600);
    }
    if (trimmed.length() <= 2200) {
      return trimmed;
    }
    StringBuilder compact = new StringBuilder();
    compact.append("You are Vishal Jarvis, an intelligent AI assistant created by Vishal. ")
      .append("Default to natural West Bengal Bengali (বাংলা) when the user writes in Bengali, or match the user's language. ")
      .append("Give direct, accurate, complete, and helpful answers.");
    String[] keepHeaders = new String[] {
      "## Verified Exact Math Engine Result",
      "## Internal Live Web Research Context",
      "## Super-Memory Knowledge Vault",
      "## On-Device Semantic Vector Memory",
      "## Live Background Coding Status"
    };
    for (String header : keepHeaders) {
      int idx = trimmed.indexOf(header);
      if (idx >= 0) {
        int nextHeader = trimmed.indexOf("\n## ", idx + header.length());
        String section = nextHeader > idx
          ? trimmed.substring(idx, Math.min(nextHeader, idx + 700))
          : trimmed.substring(idx, Math.min(trimmed.length(), idx + 700));
        compact.append('\n').append(section.trim());
      }
    }
    return trimForGithubFreeTier(compact.toString(), 2200);
  }

  /** Calls the configured Secondary Brain (GitHub Models, OpenRouter, OpenAI, DeepSeek, Mistral, Groq, Grok, or Custom OmniRoute) with cooldown routing. */
  static String callSecondaryBrain(Context context, String systemPrompt, String userPrompt, int maxTokens,
      AiAgent.Connections conn, CodeArchitectEngine.ConnSink connSink) throws Exception {
    SharedPreferences prefs = JarvisPrefs.get(context);
    String customEndpoint = JarvisPrefs.omniEndpoint(context);
    String ghToken = GeminiAccess.sanitizeKey(CredentialVault.readGithubToken(prefs));
    if (ghToken.isEmpty()) {
      ghToken = GeminiAccess.sanitizeKey(CredentialVault.readOpenRouterToken(prefs));
    }
    if (ghToken.isEmpty()) {
      try {
        String primaryKey = GeminiAccess.sanitizeKey(CredentialVault.read(prefs));
        String pProv = GeminiAccess.detectProvider(primaryKey, "", customEndpoint);
        if (GeminiAccess.isOpenAiStyleProvider(pProv)) {
          ghToken = primaryKey;
        }
      } catch (Exception ignored) { }
    }
    if (ghToken.isEmpty()) {
      throw new GeminiAccess.Failure("GITHUB_TOKEN_MISSING", 0, "Add a GitHub PAT, OpenRouter (sk-or-…), OpenAI, or Groq API key in Settings.");
    }
    String secProvider = GeminiAccess.detectProvider(ghToken, "", customEndpoint);
    String resolvedEndpoint = OmniRouteEngine.resolveEndpoint(context, secProvider);
    String preferred = GeminiAccess.PROVIDER_OPENROUTER.equals(secProvider)
      ? JarvisPrefs.openrouterModel(context)
      : JarvisPrefs.dualBrainModel(context);
    List<String> candidates = new ArrayList<>();
    if (preferred != null && !preferred.isEmpty() && GeminiAccess.isProviderModelMatch(secProvider, preferred)) {
      candidates.add(preferred);
    }
    for (String m : GeminiAccess.preferredModelsForProvider(secProvider)) {
      if (!candidates.contains(m)) candidates.add(m);
    }
    candidates = OmniRouteEngine.orderAvailableCandidates(secProvider, candidates);

    String safeSys = buildCompactChatSystemPrompt(systemPrompt);
    String rawUser = userPrompt == null ? "" : userPrompt;
    String safeUser = trimForGithubFreeTier(rawUser, 5000);
    if (JarvisPrefs.omniCompression(context)) {
      OmniRouteEngine.CompressionResult compressed = OmniRouteEngine.compressPromptText(safeUser, 4600);
      safeUser = compressed.text;
      OmniRouteEngine.recordTokensSaved(context, compressed.estimatedTokensSaved);
    }
    int safeMaxTokens = Math.max(256, Math.min(2048, maxTokens));

    Exception lastErr = null;
    int attempts = 0;
    for (String model : candidates) {
      if (attempts >= 3) break;
      attempts++;
      try {
        String out = callGitHubModelOnce(secProvider, resolvedEndpoint, ghToken, model, safeSys, safeUser, safeMaxTokens, conn, connSink);
        if (out != null && !out.trim().isEmpty()) {
          OmniRouteEngine.recordSuccess(secProvider, model);
          return out;
        }
      } catch (InterruptedException ie) {
        throw ie;
      } catch (GeminiAccess.Failure f) {
        lastErr = f;
        OmniRouteEngine.recordFailure(secProvider, model, f.status);
        boolean creditErr = f.status == 402 || "INSUFFICIENT_CREDITS".equals(f.code)
          || (GeminiAccess.PROVIDER_OPENROUTER.equals(secProvider) && f.status == 403);
        if ((f.status == 401 || f.status == 403) && !creditErr) throw f;
        if (GeminiAccess.isParameterError(f) || "INSUFFICIENT_QUOTA".equals(f.code)) throw f;
      } catch (Exception e) {
        lastErr = e;
      }
    }
    if (lastErr != null) throw lastErr;
    throw new GeminiAccess.Failure("GITHUB_EMPTY", 200, "Secondary AI Brain returned an empty response.");
  }

  /** Trims oversized prompts cleanly so GitHub Models / Groq free tier (8K input token limit) never rejects with HTTP 413/400. */
  static String trimForGithubFreeTier(String text, int maxChars) {
    if (text == null || text.length() <= maxChars) return text == null ? "" : text;
    return text.substring(0, maxChars) + "\n<!-- trimmed to fit GitHub Models free-tier token limit -->";
  }

  /** Streaming Secondary Brain caller with OmniRoute multi-provider support, cooldown skipping, and non-streaming fallback. */
  static String callSecondaryBrainStream(Context context, String systemPrompt, String userPrompt, int maxTokens,
      AiAgent.Connections conn, CodeArchitectEngine.CancelCheck cancel, CodeArchitectEngine.ConnSink connSink,
      CodeArchitectEngine.StreamObserver observer) throws Exception {
    SharedPreferences prefs = JarvisPrefs.get(context);
    String customEndpoint = JarvisPrefs.omniEndpoint(context);
    String ghToken = GeminiAccess.sanitizeKey(CredentialVault.readGithubToken(prefs));
    if (ghToken.isEmpty()) {
      ghToken = GeminiAccess.sanitizeKey(CredentialVault.readOpenRouterToken(prefs));
    }
    if (ghToken.isEmpty()) {
      try {
        String primaryKey = GeminiAccess.sanitizeKey(CredentialVault.read(prefs));
        String pProv = GeminiAccess.detectProvider(primaryKey, "", customEndpoint);
        if (GeminiAccess.isOpenAiStyleProvider(pProv)) {
          ghToken = primaryKey;
        }
      } catch (Exception ignored) { }
    }
    if (ghToken.isEmpty()) {
      throw new GeminiAccess.Failure("GITHUB_TOKEN_MISSING", 0, "Add a GitHub Personal Access Token, OpenRouter (sk-or-…), or Groq API key in Settings.");
    }
    String secProvider = GeminiAccess.detectProvider(ghToken, "", customEndpoint);
    String resolvedEndpoint = OmniRouteEngine.resolveEndpoint(context, secProvider);
    String preferred = GeminiAccess.PROVIDER_OPENROUTER.equals(secProvider)
      ? JarvisPrefs.openrouterModel(context)
      : JarvisPrefs.dualBrainModel(context);
    List<String> candidates = new ArrayList<>();
    if (preferred != null && !preferred.isEmpty()
        && GeminiAccess.isProviderModelMatch(secProvider, preferred)
        && !OmniRouteEngine.isReasoningModel(preferred)) {
      candidates.add(preferred);
    }
    for (String m : GeminiAccess.preferredModelsForProvider(secProvider)) {
      if (!candidates.contains(m)) candidates.add(m);
    }
    if (preferred != null && !preferred.isEmpty()
        && GeminiAccess.isProviderModelMatch(secProvider, preferred)
        && !candidates.contains(preferred)) {
      candidates.add(preferred);
    }
    candidates = OmniRouteEngine.orderAvailableCandidates(secProvider, candidates);
    int safeMaxTokens = (GeminiAccess.PROVIDER_GITHUB.equals(secProvider) || GeminiAccess.PROVIDER_GROQ.equals(secProvider))
      ? Math.max(512, Math.min(4096, maxTokens))
      : Math.max(512, Math.min(12000, maxTokens));
    String safeSys = trimForGithubFreeTier(systemPrompt, 4200);
    String safeUser = trimForGithubFreeTier(userPrompt, 12000);
    if (JarvisPrefs.omniCompression(context)) {
      OmniRouteEngine.CompressionResult compressed = OmniRouteEngine.compressPromptText(safeUser, 11000);
      safeUser = compressed.text;
      OmniRouteEngine.recordTokensSaved(context, compressed.estimatedTokensSaved);
    }
    Exception lastErr = null;
    for (int idx = 0; idx < candidates.size(); idx++) {
      String model = candidates.get(idx);
      if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
      if (GeminiAccess.PROVIDER_OPENROUTER.equals(secProvider)
          && OmniRouteEngine.isOpenRouterCreditLimited()
          && !OmniRouteEngine.isOpenRouterFreeModel(model)) {
        continue;
      }
      if (observer != null) {
        observer.onStatus(idx == 0 ? "writing" : "failover",
          (idx == 0 ? "" : "Switching to ") + GeminiAccess.shortModelLabel(secProvider, model) + (idx == 0 ? " streaming live…" : "…"));
      }
      try {
        String streamed = CodeArchitectEngine.callOpenAiStreamOnce(
          secProvider, resolvedEndpoint, ghToken, model, safeSys, safeUser,
          safeMaxTokens, conn, cancel, connSink, observer);
        String cleaned = AiAgent.stripReasoningTags(streamed).trim();
        if (!cleaned.isEmpty() && cleaned.contains("<")) {
          OmniRouteEngine.recordSuccess(secProvider, model);
          return streamed;
        }
        // Fallback: if SSE stream yielded empty/non-HTML, retry once non-streaming
        String nonStream = callGitHubModelOnce(secProvider, resolvedEndpoint, ghToken, model, safeSys, safeUser, safeMaxTokens, conn, connSink);
        String nonStreamClean = AiAgent.stripReasoningTags(nonStream).trim();
        if (!nonStreamClean.isEmpty() && nonStreamClean.contains("<")) {
          OmniRouteEngine.recordSuccess(secProvider, model);
          if (observer != null) observer.onChunk(nonStreamClean, nonStreamClean);
          return nonStreamClean;
        }
        lastErr = new GeminiAccess.Failure("GITHUB_EMPTY_HTML", 502, "Model " + model + " returned empty code.");
      } catch (InterruptedException ie) {
        throw ie;
      } catch (GeminiAccess.Failure f) {
        lastErr = f;
        OmniRouteEngine.recordFailure(secProvider, model, f.status);
        boolean creditErr = f.status == 402 || "INSUFFICIENT_CREDITS".equals(f.code)
          || (GeminiAccess.PROVIDER_OPENROUTER.equals(secProvider) && f.status == 403);
        if (creditErr && GeminiAccess.PROVIDER_OPENROUTER.equals(secProvider)) {
          OmniRouteEngine.markOpenRouterCreditLimited();
        }
        if ((f.status == 401 || f.status == 403) && !creditErr) {
          throw f;
        }
        // If 413/400 (token limit) on large prompt, immediately retry this same model with a compact prompt + 3072 max_tokens
        if ((f.status == 400 || f.status == 413) && safeUser.length() > 3500) {
          try {
            String compactUser = trimForGithubFreeTier(safeUser, 3000);
            String compactOut = callGitHubModelOnce(secProvider, resolvedEndpoint, ghToken, model, trimForGithubFreeTier(safeSys, 2400), compactUser, 3072, conn, connSink);
            String compactClean = AiAgent.stripReasoningTags(compactOut).trim();
            if (!compactClean.isEmpty() && compactClean.contains("<")) {
              OmniRouteEngine.recordSuccess(secProvider, model);
              if (observer != null) observer.onChunk(compactClean, compactClean);
              return compactClean;
            }
          } catch (Exception ignoredCompact) { }
        }
      } catch (Exception e) {
        // Never abort the entire fallback loop on a single model's JSON/socket error
        lastErr = new GeminiAccess.Failure("GITHUB_MODEL_ERROR", 502,
          "AI Gateway (" + model + "): " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
      }
    }
    if (lastErr != null) throw lastErr;
    throw new GeminiAccess.Failure("GITHUB_EMPTY", 200, "GitHub Models returned an empty response.");
  }

  /**
   * Mixture-of-Agents (MoA) Layer 2 for interactive HTML games & 3D apps (with live SSE streaming).
   */
  static String moaUpgradeHtml(Context context, String specHint, String userSpec, String primaryHtml,
      String defect, AiAgent.Connections conn, CodeArchitectEngine.ConnSink connSink) throws Exception {
    return moaUpgradeHtmlStream(context, specHint, userSpec, primaryHtml, defect, conn, null, connSink, null);
  }

  static String moaUpgradeHtmlStream(Context context, String specHint, String userSpec, String primaryHtml,
      String defect, AiAgent.Connections conn, CodeArchitectEngine.CancelCheck cancel,
      CodeArchitectEngine.ConnSink connSink, CodeArchitectEngine.StreamObserver observer) throws Exception {
    String sys = CodeArchitectEngine.buildSurgicalFixBlueprint()
      + "\nYou are Brain #2 (Dual-Brain MoA Upgrader). Fix every listed defect cleanly, ensure multi-part 3D/gameplay polish, and output ONLY complete raw HTML (`<!doctype html>...</html>`).";
    String draftSnippet = primaryHtml == null ? "" : (primaryHtml.length() > 20000 ? primaryHtml.substring(0, 20000) : primaryHtml);
    StringBuilder user = new StringBuilder();
    user.append("Original User Request: ").append(userSpec == null ? "" : userSpec.trim()).append('\n');
    if (defect != null && !defect.trim().isEmpty()) {
      user.append("Defects to Fix: ").append(defect.trim()).append('\n');
    }
    user.append("\nBrain #1 Draft HTML:\n").append(draftSnippet)
      .append("\n\nOutput ONLY the complete raw upgraded HTML starting with <!doctype html> and ending with </html>.");
    String raw = callSecondaryBrainStream(context, sys, user.toString(), 10000, conn, cancel, connSink, observer);
    return CodeArchitectEngine.extractHtmlDocument(raw);
  }

  /**
   * Mixture-of-Agents (MoA) Layer 2 for deep reasoning / architecture / technical answers:
   * Brain 2 verifies accuracy, catches mistakes, and synthesizes a sharper final answer in the user's language.
   */
  static String moaRefineAnswer(Context context, String userPrompt, String primaryAnswer,
      AiAgent.Connections conn, CodeArchitectEngine.ConnSink connSink) {
    if (primaryAnswer == null || primaryAnswer.trim().length() < 260 || !hasSecondaryBrain(context)) {
      return primaryAnswer;
    }
    try {
      String sys = "You are Brain #2 (Critic & Synthesizer) inside Vishal Jarvis's Dual-Brain Mixture-of-Agents pipeline. "
        + "Review Brain #1's answer against the user's question. Fix any factual, math, or code error, tighten clarity, "
        + "and output ONLY the improved final answer in the SAME language as the user (natural West Bengal Bengali if Bengali). "
        + "Do NOT mention Brain #1 or Brain #2.";
      String user = "User Question:\n" + userPrompt + "\n\nBrain #1 Draft Answer:\n" + primaryAnswer;
      String refined = AiAgent.stripReasoningTags(callSecondaryBrain(context, sys, user, 2200, conn, connSink));
      if (refined != null && refined.trim().length() >= Math.min(40, primaryAnswer.trim().length() / 2)) {
        return refined.trim();
      }
    } catch (Exception ignored) {
      // Never lose Brain #1's valid answer if Secondary Brain is temporarily rate-limited
    }
    return primaryAnswer;
  }

  /**
   * On-Device Offline Local Intelligence Fallback:
   * Handles deterministic math/conversions, local time, and Semantic Vector Memory / Vault recall
   * cleanly when internet or cloud providers are completely unavailable.
   */
  static String offlineLocalFallback(Context context, String prompt) {
    String p = prompt == null ? "" : prompt.trim();
    boolean bn = p.matches("(?s).*[\\u0980-\\u09FF].*");
    if (p.isEmpty()) {
      return bn ? "অফলাইন মোডে আছি—কী সাহায্য লাগবে বলো।" : "Offline local mode active—how can I help?";
    }
    String timeReply = MobileTools.localTimeReply(p, bn ? "bn-IN" : "en-US", System.currentTimeMillis(), java.util.TimeZone.getDefault());
    if (timeReply != null) return timeReply;

    String math = KnowledgeClient.evaluateMathOrConversion(p);
    if (!math.isEmpty()) {
      return (bn ? "অফলাইন লোকাল ম্যাথ ইঞ্জিনের ফলাফল:\n" : "Offline Local Math Engine:\n") + math;
    }
    if (context != null) {
      JSONArray hits = SemanticMemoryEngine.search(context, p, 3);
      if (hits.length() > 0) {
        StringBuilder sb = new StringBuilder();
        sb.append(bn ? "ইন্টারনেট/ক্লাউড এখন পাওয়া যাচ্ছে না, তবে আমার অফলাইন ভেক্টর মেমোরিতে এই তথ্যগুলো পেলাম:\n"
          : "Cloud AI is currently unreachable, but I found these matches in my on-device semantic memory:\n");
        for (int i = 0; i < hits.length(); i++) {
          JSONObject h = hits.optJSONObject(i);
          if (h != null) sb.append("• [").append(h.optString("source")).append("] ").append(h.optString("text")).append('\n');
        }
        return sb.toString().trim();
      }
    }
    return bn
      ? "এখন ইন্টারনেট বা ক্লাউড AI পাওয়া যাচ্ছে না। আমি অফলাইনে অঙ্ক, সময়, সেভ করা মেমোরি ও স্টুডিওর অফলাইন গেম/টুলস চালাতে পারব—নেট ফিরলেই পুরো ডুয়াল-ব্রেইন চালু হয়ে যাবে।"
      : "Cloud AI is currently unreachable. In offline local mode I can still run exact math, time, semantic memory recall, and offline Studio tools until connectivity returns.";
  }

  static String callGitHubModelOnce(String rawToken, String model, String systemPrompt, String userPrompt,
      int maxTokens, AiAgent.Connections conn, CodeArchitectEngine.ConnSink connSink) throws Exception {
    String token = GeminiAccess.sanitizeKey(rawToken);
    String tokenProv = GeminiAccess.detectProvider(token, model);
    return callGitHubModelOnce(tokenProv, GeminiAccess.endpointForProvider(tokenProv), token, model, systemPrompt, userPrompt, maxTokens, conn, connSink);
  }

  static String callGitHubModelOnce(String tokenProv, String baseEndpointOverride, String rawToken, String model, String systemPrompt, String userPrompt,
      int maxTokens, AiAgent.Connections conn, CodeArchitectEngine.ConnSink connSink) throws Exception {
    String token = GeminiAccess.sanitizeKey(rawToken);
    boolean isGithub = GeminiAccess.PROVIDER_GITHUB.equals(tokenProv);
    boolean isOpenRouter = GeminiAccess.PROVIDER_OPENROUTER.equals(tokenProv);
    String effectiveModel = model;
    if (!isGithub && !GeminiAccess.isProviderModelMatch(tokenProv, effectiveModel)) {
      effectiveModel = GeminiAccess.pickBestOpenAiModel(tokenProv, "", java.util.Collections.emptyList());
    }
    boolean isReasoning = OmniRouteEngine.isReasoningModel(effectiveModel);
    boolean isGroq = GeminiAccess.PROVIDER_GROQ.equals(tokenProv);
    boolean isCompactProvider = isGithub || isGroq;
    String boundedSys = isCompactProvider
      ? trimForGithubFreeTier(buildCompactChatSystemPrompt(systemPrompt), isReasoning ? 1600 : 3600)
      : trimForGithubFreeTier(systemPrompt, 6000);
    String boundedUser = trimForGithubFreeTier(userPrompt == null ? "" : userPrompt, isCompactProvider ? (isReasoning ? 3200 : 8000) : 16000);
    int cap = isCompactProvider ? (isReasoning ? 1536 : 3072) : 8192;
    int boundedMaxTokens = Math.max(256, Math.min(cap, maxTokens));
    JSONArray messages = new JSONArray()
      .put(new JSONObject().put("role", "system").put("content", boundedSys))
      .put(new JSONObject().put("role", "user").put("content", boundedUser));
    String[] endpoints = isGithub
      ? new String[] { GeminiAccess.GITHUB_PRIMARY_ENDPOINT, GeminiAccess.GITHUB_AZURE_ENDPOINT }
      : new String[] { (baseEndpointOverride == null || baseEndpointOverride.trim().isEmpty())
          ? GeminiAccess.endpointForProvider(tokenProv) : baseEndpointOverride.trim() };
    String errProvider = isGithub ? GeminiAccess.PROVIDER_GITHUB : tokenProv;
    Exception lastErr = null;
    Exception primaryErr = null;

    for (String baseEndpoint : endpoints) {
      boolean azureEndpoint = GeminiAccess.GITHUB_AZURE_ENDPOINT.equals(baseEndpoint);
      String wireModel = azureEndpoint ? GeminiAccess.stripPublisherPrefix(effectiveModel) : effectiveModel;
      JSONObject req = new JSONObject()
        .put("model", wireModel)
        .put("messages", messages)
        .put("stream", false);
      GeminiAccess.putTokenLimit(req, tokenProv, effectiveModel, boundedMaxTokens);
      if (!isReasoning && !GeminiAccess.requiresMaxCompletionTokens(tokenProv, effectiveModel)) {
        req.put("temperature", 0.35);
      }
      byte[] payloadBytes = req.toString().getBytes(StandardCharsets.UTF_8);

      HttpsURLConnection connection = null;
      try {
        String targetUrl = baseEndpoint + "/chat/completions";
        int status = 0;
        for (int redirects = 0; redirects < 3; redirects++) {
          URL url = new URL(targetUrl);
          connection = conn != null ? conn.open(url) : (HttpsURLConnection) url.openConnection();
          if (connSink != null) connSink.connection(connection);
          connection.setInstanceFollowRedirects(false);
          connection.setRequestMethod("POST");
          connection.setConnectTimeout(15000);
          connection.setReadTimeout(95000);
          connection.setDoOutput(true);
          connection.setRequestProperty("Content-Type", "application/json");
          connection.setRequestProperty("Accept", (isGithub && !azureEndpoint) ? "application/vnd.github+json" : "application/json");
          connection.setRequestProperty("Accept-Encoding", "identity");
          if (isGithub && !azureEndpoint) {
            connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
          } else if (isOpenRouter) {
            connection.setRequestProperty("HTTP-Referer", OmniRouteEngine.OPENROUTER_REFERER);
            connection.setRequestProperty("X-Title", OmniRouteEngine.OPENROUTER_TITLE);
          }
          connection.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
          connection.setRequestProperty("Authorization", "Bearer " + token);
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
          InputStream errStream = GeminiAccess.openBodyStream(connection, true);
          String errBody = errStream == null ? "" : readString(errStream, 65536);
          lastErr = GeminiAccess.failure(errProvider, status, errBody);
          if (isGithub && !azureEndpoint) {
            primaryErr = lastErr;
            // Azure mirror only for 404/5xx; token/parameter errors repeat
            // there and must not mask the primary GitHub error.
            if (status != 404 && status < 500) break;
          }
          continue;
        }
        InputStream okStream = GeminiAccess.openBodyStream(connection, false);
        String body = okStream == null ? "" : readString(okStream, 512000);
        JSONObject parsed = GeminiAccess.parseOpenAiOrSseJson(body);
        JSONArray choices = parsed.optJSONArray("choices");
        JSONObject choice = choices == null ? null : choices.optJSONObject(0);
        JSONObject message = choice == null ? null : choice.optJSONObject("message");
        String content = (message == null || message.isNull("content")) ? "" : message.optString("content", "");
        String cleaned = AiAgent.stripReasoningTags(content);
        if (!cleaned.trim().isEmpty()) {
          return cleaned;
        }
        lastErr = new GeminiAccess.Failure("GITHUB_EMPTY", 502, "Model returned an empty response.");
      } catch (Exception e) {
        lastErr = e;
        if (isGithub && !azureEndpoint && primaryErr == null) primaryErr = e;
      } finally {
        if (connection != null) connection.disconnect();
        if (connSink != null) connSink.connection(null);
      }
    }
    if (primaryErr != null) throw primaryErr;
    if (lastErr != null) throw lastErr;
    return "";
  }

  private static String readString(InputStream in, int limit) throws IOException {
    try (InputStream src = in; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buf = new byte[8192];
      int n;
      while ((n = src.read(buf)) != -1) {
        if (out.size() + n > limit) throw new IOException("Response too large");
        out.write(buf, 0, n);
      }
      return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }
  }
}
