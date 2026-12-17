package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import javax.net.ssl.HttpsURLConnection;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dedicated full-power raw-HTML Game, 3D & Web App synthesis engine for Vishal Jarvis.
 * Solves two fundamental LLM limitations:
 * 1. Real-time voice models (Gemini Live) cannot write 400+ lines of playable 3D/2D game code inside a low-latency audio tool call.
 * 2. Even text LLMs truncate and cut corners when forced to JSON-escape hundreds of lines of HTML inside a function-call argument.
 *
 * By generating pure raw `<!doctype html>...</html>` directly with a 16K token budget, concrete genre-specific
 * blueprints (complete multi-part 3D cars with 4 spinning wheels, road/traffic/coins, mobile touch + keyboard controls,
 * Start/GameOver/Restart screens), and running an automatic `CodeValidator.auditForRequest` self-repair loop,
 * Jarvis delivers genuinely playable, meaningful, high-graphics games and production-grade web apps on Frame 1.
 */
final class CodeArchitectEngine {
  interface CancelCheck { boolean cancelled(); }
  interface ConnSink { void connection(HttpsURLConnection c); }
  interface StreamObserver {
    void onStatus(String stage, String message);
    void onChunk(String delta, String fullSoFar);
  }

  private static final Pattern NON_HTML_CODING = Pattern.compile(
    "(?iu)(\\b(python|pyodide|java\\b|kotlin|c\\+\\+|cpp|csharp|sql|mermaid|flowchart|sequence\\s*diagram|katex|latex|whatsapp|telegram|sms|email|gmail|send\\s+(?:it|this|code)|explain\\s+(?:how|what)|what\\s+is|who\\s+is|when\\s+is|where\\s+is|how\\s+much|how\\s+many|today'?s\\s+(?:live\\s+)?score|headline|install|download|uninstall|play\\s+on|call|dial|message)\\b|পাইথন|ডায়াগ্রাম|ডায়াগ্রাম|ফ্লোচার্ট|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|মেসেজ|পাঠাও|বোঝাও|ইনস্টল|ইন্সটল|ডাউনলোড|আজকের\\s*(?:লাইভ\\s*)?স্কোর|স্কোর\\s*কত|কি\\s*হয়েছে|কে\\s*জিতেছে|কল\\s*করো|ফোন\\s*করো)");
  private static final Pattern HTML_BUILD_INTENT = Pattern.compile(
    "(?iu)(\\b(game|games|racing|racer|car\\s+game|bike\\s+game|fighter\\s+jet|mario|platformer|runner|shooter|snake|cricket|football|chess|ludo|tetris|flappy|arcade|puzzle|pong|breakout|sudoku|2048|tic\\s*tac\\s*toe|website|web\\s*app|web\\s*page|webpage|landing\\s*page|portfolio|dashboard|tracker|planner|calculator|todo|to-do|clock|stopwatch|timer|weather\\s+app|notes\\s+app|quiz\\s+app|music\\s+player|synth|synthesizer|beat\\s*maker|3d\\s+model|360\\s*(?:deg|°)?\\s*(?:studio|viewer|inspect)|inspection\\s+studio|hypercar|sports\\s*car|html5?|ui\\s+design|modify\\s+my\\s+existing\\s+canvas|fix\\s+the\\s+runtime\\s+javascript\\s+error|principal\\s+full-stack\\s+software\\s+architect)\\b|গেম|গেমস|রেসিং|গাড়ির\\s*গেম|কার\\s*গেম|ওয়েবসাইট|ওয়েবসাইট|ওয়েবপেজ|ওয়েবপেজ|ওয়েব\\s*অ্যাপ|ওয়েব\\s*অ্যাপ|ড্যাশবোর্ড|ট্র্যাকার|প্ল্যানার|ক্যালকুলেটর|পোর্টফোলিও|থ্রিডি\\s*মডেল|৩ডি\\s*মডেল|থ্রিডি\\s*গেম|৩ডি\\s*গেম|সিন্থ|বিট\\s*মেকার|गेम|वेबसाइट|डैशबोर्ड)");
  private static final Pattern MAKE_VERB = Pattern.compile(
    "(?iu)(\\b(build|create|make|generate|design|develop|code|write|modify|fix|upgrade|improve|add|banao|baniye|toiri|koro|kor|banate|dao)\\b|বানাও|বানিয়ে|বানিয়ে|তৈরি|বানাতে|বানা|করো|দাও|লিখে\\s*দাও|করে\\s*দাও|আপগ্রেড|ঠিক\\s*করো|बनाओ|बनाइए)");

  private static final Pattern CODE_FENCE_HTML = Pattern.compile("(?is)```(?:html|htm)?\\s*(.*?)```");

  private CodeArchitectEngine() {}

  /** True when the user wants Jarvis to generate or upgrade a live runnable HTML game, 3D experience, or web app. */
  static boolean isInteractiveHtmlBuildRequest(String prompt) {
    if (prompt == null || prompt.trim().isEmpty()) return false;
    String p = prompt.trim();
    if (p.startsWith("Modify my existing Canvas project ") || p.startsWith("Fix the runtime JavaScript error in ")) {
      return true;
    }
    if (p.contains("[CENTRAL NODE] PROJECT SPECIFICATION")) return true;
    if (NON_HTML_CODING.matcher(p).find()) return false;
    return HTML_BUILD_INTENT.matcher(p).find() && MAKE_VERB.matcher(p).find();
  }

  /** Derives a concise, clean Canvas title from the user's request. */
  static String deriveTitle(String prompt, String explicitTitle) {
    if (explicitTitle != null && !explicitTitle.trim().isEmpty()) {
      String clean = explicitTitle.trim();
      if (clean.length() <= 60) return clean;
      return clean.substring(0, 60).trim();
    }
    if (prompt == null || prompt.trim().isEmpty()) return "Jarvis Interactive Studio";
    Matcher projM = Pattern.compile("(?im)^-\\s*Project\\s+Name:\\s*(.+)$").matcher(prompt);
    if (projM.find()) {
      String n = projM.group(1).trim();
      if (!n.isEmpty()) return n.length() > 60 ? n.substring(0, 60) : n;
    }
    String low = prompt.toLowerCase(Locale.ROOT);
    if (CodeValidator.isCarPrompt(prompt) && CodeValidator.isGamePrompt(prompt)) return "Turbo 3D Car Racing";
    if (low.contains("fighter") || low.contains("jet") || low.contains("ফাইটার") || low.contains("জেট")) return "3D Fighter Jet Combat";
    if (low.contains("mario") || low.contains("platformer") || low.contains("মারিও")) return "3D Hero Platformer";
    if (low.contains("snake") || low.contains("সাপ")) return "Neon Snake Arcade";
    if (low.contains("cricket") || low.contains("ক্রিকেট")) return "Pro Cricket Championship";
    if (low.contains("football") || low.contains("soccer") || low.contains("ফুটবল")) return "Pro Football Arena";
    if (low.contains("chess") || low.contains("দাবা")) return "Grandmaster Chess";
    if (low.contains("space") || low.contains("shooter") || low.contains("স্পেস")) return "Starfighter Arcade";
    if (AiAgent.is3dModelStudioRequest(prompt)) return "Pro 360° 3D Studio";
    if (low.contains("dashboard") || low.contains("ড্যাশবোর্ড")) return "Interactive Dashboard";
    if (low.contains("synth") || low.contains("beat") || low.contains("music") || low.contains("সিন্থ")) return "Tone.js Music Studio";
    if (CodeValidator.isGamePrompt(prompt)) return "Jarvis Interactive Game";
    return "Jarvis Live Web App";
  }

  /** Backward-compatible entry point without live streaming observer. */
  static String buildHtml(Context context, String title, String userSpec, String existingDraft,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink) throws Exception {
    return buildHtml(context, title, userSpec, existingDraft, "build", conn, cancel, connSink, null);
  }

  /**
   * Builds, fixes, or upgrades a complete, verified, single-file HTML5 game, 3D studio, or web app
   * with real-time SSE token-by-token streaming to `observer`, surgical fast-fix prompts, and
   * automatic secondary-brain failover so long builds/fixes never silently freeze or die.
   */
  static String buildHtml(Context context, String title, String userSpec, String existingDraft, String mode,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, StreamObserver observer) throws Exception {
    Context app = context.getApplicationContext();
    SharedPreferences prefs = app.getSharedPreferences("myraa.mobile.v1", Context.MODE_PRIVATE);
    String primaryKey = "";
    try { primaryKey = GeminiAccess.sanitizeKey(CredentialVault.read(prefs)); } catch (Exception ignored) { primaryKey = ""; }
    String openRouterKey = GeminiAccess.sanitizeKey(CredentialVault.readOpenRouterToken(prefs));
    String githubKey = GeminiAccess.sanitizeKey(CredentialVault.readGithubToken(prefs));
    String key = !primaryKey.isEmpty() ? primaryKey : (!openRouterKey.isEmpty() ? openRouterKey : githubKey);
    boolean hasGhBrain = DualBrainRouter.hasSecondaryBrain(app);
    if (key.isEmpty() && !hasGhBrain) {
      throw new GeminiAccess.Failure("KEY_MISSING", 0, "Add 1 free OpenRouter key, GitHub token, or Gemini/Groq API key in Settings.");
    }
    String activeSlot = JarvisPrefs.activeSlot(app);
    String customEndpoint = JarvisPrefs.omniEndpoint(app);
    boolean preferGithubSlot = GeminiAccess.PROVIDER_GITHUB.equals(activeSlot) && !githubKey.isEmpty();
    String model = prefs.getString("model", GeminiAccess.DEFAULT_GEMINI_MODEL).trim().replaceFirst("^models/", "");
    if ("gemini-3.5-flash".equalsIgnoreCase(model) || model.isEmpty()) {
      model = GeminiAccess.DEFAULT_GEMINI_MODEL;
      prefs.edit().putString("model", model).apply();
    }
    String provider = GeminiAccess.detectProvider(key, model, customEndpoint);
    List<OmniRouteEngine.RouteTarget> autoPlan = OmniRouteEngine.buildLiveAutoPlan(
      userSpec, true, false, false,
      primaryKey, customEndpoint, JarvisPrefs.geminiDiscoveredModels(app),
      openRouterKey, JarvisPrefs.openrouterDiscoveredModels(app),
      githubKey, JarvisPrefs.githubDiscoveredModels(app)
    );
    if (JarvisPrefs.SLOT_AUTO.equals(activeSlot)) {
      if (!autoPlan.isEmpty()) {
        OmniRouteEngine.RouteTarget best = autoPlan.get(0);
        key = best.apiKey;
        provider = best.provider;
        model = best.model;
        preferGithubSlot = GeminiAccess.PROVIDER_GITHUB.equals(provider);
      }
    } else if (GeminiAccess.PROVIDER_OPENROUTER.equals(activeSlot) && !openRouterKey.isEmpty()) {
      key = openRouterKey;
      provider = GeminiAccess.PROVIDER_OPENROUTER;
      preferGithubSlot = false;
      String savedOr = JarvisPrefs.openrouterModel(app);
      model = (JarvisPrefs.openrouterAutoSwitch(app) || !GeminiAccess.isProviderModelMatch(provider, savedOr))
        ? GeminiAccess.pickSmartOpenRouterModel(userSpec, JarvisPrefs.openrouterDiscoveredModels(app), true, false, false)
        : savedOr;
    } else if (GeminiAccess.PROVIDER_OPENAI.equals(activeSlot) && !githubKey.isEmpty()
        && GeminiAccess.PROVIDER_OPENAI.equals(GeminiAccess.detectProvider(githubKey, "", customEndpoint))
        && !GeminiAccess.PROVIDER_OPENAI.equals(GeminiAccess.detectProvider(primaryKey, "", customEndpoint))) {
      key = githubKey;
      provider = GeminiAccess.PROVIDER_OPENAI;
      preferGithubSlot = false;
      String savedSec = JarvisPrefs.dualBrainModel(app);
      model = GeminiAccess.isProviderModelMatch(provider, savedSec)
        ? savedSec
        : GeminiAccess.pickBestOpenAiModel(provider, "", JarvisPrefs.geminiDiscoveredModels(app));
    } else if (preferGithubSlot) {
      String secProv = GeminiAccess.detectProvider(githubKey, "", customEndpoint);
      if (GeminiAccess.isOpenAiStyleProvider(secProv) && !GeminiAccess.PROVIDER_GITHUB.equals(secProv)) {
        key = githubKey;
        provider = secProv;
        preferGithubSlot = false;
      } else {
        key = githubKey;
        provider = GeminiAccess.PROVIDER_GITHUB;
        String savedSec = JarvisPrefs.dualBrainModel(app);
        model = (JarvisPrefs.githubAutoSwitch(app) || !GeminiAccess.isProviderModelMatch(provider, savedSec))
          ? GeminiAccess.pickSmartGithubModel(userSpec, JarvisPrefs.githubDiscoveredModels(app), true, false, false, true)
          : savedSec;
      }
    } else if (!key.isEmpty()) {
      if (GeminiAccess.PROVIDER_GEMINI.equals(provider) && JarvisPrefs.geminiAutoSwitch(app)) {
        String smart = GeminiAccess.pickSmartGeminiModel(userSpec, JarvisPrefs.geminiDiscoveredModels(app), true, false, false);
        if (!smart.isEmpty()) model = smart;
      } else if (GeminiAccess.PROVIDER_GROQ.equals(provider) && JarvisPrefs.geminiAutoSwitch(app)) {
        String smart = GeminiAccess.pickSmartGroqModel(userSpec, JarvisPrefs.geminiDiscoveredModels(app), true, false, false);
        if (!smart.isEmpty()) model = smart;
      } else if ((GeminiAccess.PROVIDER_OPENROUTER.equals(provider) || GeminiAccess.PROVIDER_CUSTOM.equals(provider))
          && JarvisPrefs.geminiAutoSwitch(app)) {
        String smart = GeminiAccess.pickSmartOpenRouterModel(userSpec, JarvisPrefs.geminiDiscoveredModels(app), true, false, false);
        if (!smart.isEmpty()) model = smart;
      }
      if (!GeminiAccess.isProviderModelMatch(provider, model)) {
        OmniRouteEngine.RouteTarget cross = JarvisPrefs.SLOT_AUTO.equals(activeSlot)
          ? OmniRouteEngine.resolveTargetForModel(model, primaryKey, customEndpoint, openRouterKey, githubKey)
          : null;
        if (cross != null) {
          provider = cross.provider;
          key = cross.apiKey;
          model = cross.model;
          preferGithubSlot = GeminiAccess.PROVIDER_GITHUB.equals(provider);
        } else if (GeminiAccess.PROVIDER_GEMINI.equals(provider)) {
          model = GeminiAccess.DEFAULT_GEMINI_MODEL;
        } else if (GeminiAccess.PROVIDER_GITHUB.equals(provider)) {
          model = JarvisPrefs.dualBrainModel(app);
        } else {
          try {
            GeminiAccess.VerificationResult detected = new GeminiAccess(conn::open)
              .verifyAndDetectModel(key, "", customEndpoint, connSink::connection);
            provider = detected.provider;
            model = detected.model;
          } catch (Exception ignored) {
            model = GeminiAccess.pickBestOpenAiModel(provider, "", java.util.Collections.emptyList());
          }
        }
        prefs.edit().putString("model", model).putString("provider", provider).apply();
      }
    }

    boolean isFix = "fix".equalsIgnoreCase(mode)
      || (userSpec != null && userSpec.startsWith("Fix the runtime JavaScript error in "));
    boolean isModify = "modify".equalsIgnoreCase(mode)
      || (userSpec != null && userSpec.startsWith("Modify my existing Canvas project "));
    String specHint = (title == null ? "" : title) + " " + (userSpec == null ? "" : userSpec);
    String systemPrompt = isFix ? buildSurgicalFixBlueprint() : buildSystemBlueprint(specHint);

    StringBuilder userMsg = new StringBuilder();
    if (isFix) {
      userMsg.append("FIX the runtime error(s) in this single-file HTML5 app/game while keeping all working visuals, gameplay, and controls intact.\n");
      if (title != null && !title.trim().isEmpty()) userMsg.append("Title: ").append(title.trim()).append('\n');
      userMsg.append(userSpec == null ? "" : userSpec.trim()).append('\n');
    } else if (isModify) {
      userMsg.append("UPGRADE this existing single-file HTML5 project cleanly as requested.\n");
      if (title != null && !title.trim().isEmpty()) userMsg.append("Title: ").append(title.trim()).append('\n');
      userMsg.append(userSpec == null ? "" : userSpec.trim()).append('\n');
    } else {
      userMsg.append("Build a COMPLETE, self-contained single-file HTML5 document for:\n");
      if (title != null && !title.trim().isEmpty()) userMsg.append("Title: ").append(title.trim()).append('\n');
      userMsg.append("User Request: ").append(userSpec == null ? "" : userSpec.trim()).append('\n');
    }
    if (existingDraft != null && existingDraft.trim().length() >= 80
        && (userSpec == null || !userSpec.contains(existingDraft.substring(0, Math.min(80, existingDraft.length()))))) {
      String snippet = existingDraft.length() > 16000 ? existingDraft.substring(0, 16000) : existingDraft;
      userMsg.append("\nExisting HTML:\n").append(snippet).append('\n');
    }
    userMsg.append("\nReturn ONLY the complete raw HTML starting with <!doctype html> and ending with </html>. No markdown fences or prose.");

    String initialLabel = GeminiAccess.shortModelLabel(provider, model);
    if (observer != null) {
      observer.onStatus(isFix ? "fixing" : "writing",
        (isFix ? "Surgical Auto-Fix" : (isModify ? "Applying AI upgrade" : "Connecting")) + " · " + initialLabel + "…");
    }

    String raw = "";
    boolean usedSecondaryAsPrimary = preferGithubSlot;
    Exception lastFailure = null;
    int fastThinkingBudget = isFix ? 512 : 1024;
    boolean explicitNonGeminiSlot = GeminiAccess.PROVIDER_GITHUB.equals(activeSlot)
      || GeminiAccess.PROVIDER_OPENROUTER.equals(activeSlot)
      || GeminiAccess.PROVIDER_OPENAI.equals(activeSlot);
    boolean allowCrossFailover = JarvisPrefs.SLOT_AUTO.equals(activeSlot)
      || (!explicitNonGeminiSlot && JarvisPrefs.dualBrainFailover(app));

    // Execute primary chosen gateway first, then cascade across remaining unique gateways (Gemini <-> OpenRouter <-> GitHub) cleanly.
    List<OmniRouteEngine.RouteTarget> gateways = new java.util.ArrayList<>();
    java.util.HashSet<String> seenGateways = new java.util.HashSet<>();
    if (!key.isEmpty()) {
      seenGateways.add(provider + "|" + key);
      gateways.add(new OmniRouteEngine.RouteTarget(activeSlot, provider, key, model));
    }
    if (allowCrossFailover) {
      for (OmniRouteEngine.RouteTarget t : autoPlan) {
        if (t.apiKey.isEmpty() || t.model.isEmpty()) continue;
        String gk = t.provider + "|" + t.apiKey;
        if (seenGateways.add(gk)) {
          gateways.add(t);
        }
      }
    }

    for (int gIdx = 0; gIdx < gateways.size(); gIdx++) {
      if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
      OmniRouteEngine.RouteTarget gw = gateways.get(gIdx);
      if (gIdx > 0 && observer != null) {
        observer.onStatus("failover", "Switching gateway → " + GeminiAccess.shortModelLabel(gw.provider, gw.model) + "…");
      }
      try {
        String candidateRaw = generateRawStream(
          gw.provider, gw.apiKey, gw.model, systemPrompt, userMsg.toString(),
          fastThinkingBudget, conn, cancel, connSink, app, observer);
        String probe = extractHtmlDocument(candidateRaw);
        if (!probe.isEmpty() && probe.toLowerCase(Locale.ROOT).contains("<")) {
          raw = candidateRaw;
          provider = gw.provider;
          key = gw.apiKey;
          model = gw.model;
          usedSecondaryAsPrimary = GeminiAccess.PROVIDER_GITHUB.equals(gw.provider);
          break;
        }
        lastFailure = new GeminiAccess.Failure("EMPTY_HTML_STREAM", 502,
          GeminiAccess.shortModelLabel(gw.provider, gw.model) + " returned empty HTML.");
      } catch (Exception err) {
        if (err instanceof InterruptedException || (cancel != null && cancel.cancelled())) throw err;
        lastFailure = err;
      }
    }
    if (raw.isEmpty()) {
      if (lastFailure != null) throw lastFailure;
      throw new GeminiAccess.Failure("EMPTY_HTML", 502, "Could not generate HTML from any configured model.");
    }

    if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
    String html = extractHtmlDocument(raw);
    if (observer != null) observer.onStatus("auditing", "Running quality & syntax audit…");
    String defect = CodeValidator.auditForRequest(specHint, html);

    // Fast Single-Pass Repair Gate: ONLY run a repair pass if an actual defect was caught!
    // Never waste 30-60s re-writing already-valid, defect-free HTML.
    boolean moaReady = hasGhBrain && !usedSecondaryAsPrimary && JarvisPrefs.dualBrainMoa(app);
    if (!defect.isEmpty() && (cancel == null || !cancel.cancelled())) {
      if (observer != null) {
        observer.onStatus("repairing", "Fixing detected issue: " + (defect.length() > 90 ? defect.substring(0, 90) + "…" : defect));
      }
      if (moaReady) {
        try {
          String moaHtml = DualBrainRouter.moaUpgradeHtmlStream(app, specHint, userSpec, html, defect, conn, cancel, connSink, observer);
          String moaDefect = CodeValidator.auditForRequest(specHint, moaHtml);
          if (moaDefect.isEmpty() || moaHtml.length() > html.length()) {
            html = moaHtml;
            defect = moaDefect;
          }
        } catch (Exception ignored) { }
      }
      if (!defect.isEmpty() && !key.isEmpty() && (cancel == null || !cancel.cancelled())) {
        String repairPrompt = "Fix ONLY this defect cleanly and return the COMPLETE runnable HTML (`<!doctype html>...</html>`):\n"
          + "DEFECT: " + defect + "\n\n"
          + "Current HTML:\n" + (html.length() > 20000 ? html.substring(0, 20000) : html);
        try {
          String repairedRaw = generateRawStream(provider, key, model, buildSurgicalFixBlueprint(), repairPrompt, 512, conn, cancel, connSink, app, observer);
          String repairedHtml = extractHtmlDocument(repairedRaw);
          String defect2 = CodeValidator.auditForRequest(specHint, repairedHtml);
          if (defect2.isEmpty() || repairedHtml.length() > html.length()) {
            html = repairedHtml;
          }
        } catch (Exception ignoredRepair) {
          // Keep Pass 1 HTML if repair attempt encounters a transient error rather than failing completely
        }
      }
    }

    if (html.isEmpty() || !html.toLowerCase(Locale.ROOT).contains("<")) {
      if (lastFailure instanceof GeminiAccess.Failure) throw lastFailure;
      throw new GeminiAccess.Failure("EMPTY_HTML", 200, "Could not generate a complete HTML preview. Please retry.");
    }
    return html;
  }

  /** Fast, laser-focused system prompt for surgical runtime bug fixes (cuts prompt tokens by ~80% for speed + precision). */
  static String buildSurgicalFixBlueprint() {
    return "You are a Principal HTML5/JavaScript/Three.js Debugging Engineer. Output ONLY one complete, error-free, self-contained HTML5 document (`<!doctype html>...</html>`).\n"
      + "- Identify the EXACT root cause of every listed runtime/syntax error and fix it completely.\n"
      + "- Preserve all existing graphics, gameplay, 3D parts, controls, and UI that already work.\n"
      + "- Verify every `getElementById`/`querySelector`, null guard, `try/catch` around `localStorage` & Web Audio, clamped `dt`, and balanced braces/tags.\n"
      + "- NEVER output explanations, markdown fences, or `// TODO` placeholders — start directly with `<!doctype html>` and end with `</html>`.";
  }

  /**
   * Selects ONE focused, concrete, zero-fluff engineering blueprint matching the exact user intent.
   * Separating Playable Game, 3D Model Showcase, and Web App prevents conflicting prompts and guarantees rich results.
   */
  static String buildSystemBlueprint(String specHint) {
    boolean isGame = CodeValidator.isGamePrompt(specHint);
    boolean isCar = CodeValidator.isCarPrompt(specHint);
    boolean is3dStudio = !isGame && AiAgent.is3dModelStudioRequest(specHint);

    if (isGame) {
      StringBuilder sb = new StringBuilder();
      sb.append("You are a Principal Indie & AAA HTML5/WebGL Game Developer. Output ONLY one complete, immediately playable, self-contained HTML5 document (`<!doctype html>...</html>`).\n");
      sb.append("NEVER output explanations, markdown prose, TODO comments, or half-baked static shapes.\n\n");
      sb.append("## NON-NEGOTIABLE GAMEPLAY RULES\n");
      sb.append("1. MEANINGFUL, FUN, COMPLETE GAME LOOP: Every game MUST have:\n");
      sb.append("   - A sleek Start Screen overlay with title, brief 1-line controls hint, and a large `▶ PLAY` button.\n");
      sb.append("   - Clear goal, escalating difficulty, real collision detection, scoring, combo/level progression, and persistent `localStorage` Best Score (wrapped in try/catch).\n");
      sb.append("   - Juicy audiovisual feedback: particle bursts, camera shake or FOV rush on boost/crash, and synthesized Web Audio API sound effects (created lazily on first user tap — zero external audio URLs!).\n");
      sb.append("   - Crisp top HUD (`Score`, `Best`, plus `Speed`/`Lives`/`Level` as relevant) and a clean `GAME OVER` overlay showing Final Score, Best Score, and a `↻ PLAY AGAIN` button that resets 100% of game entities & timers cleanly.\n");
      sb.append("2. MOBILE-FIRST TOUCH + DESKTOP CONTROLS: Always include large (`min 58x58px`), ergonomic semi-transparent bottom on-screen buttons wired to BOTH `pointerdown`/`pointerup`/`pointercancel` AND `touchstart`/`touchend` (`{ passive: false }`, `e.preventDefault()`, `touch-action: none`) PLUS full keyboard controls (`ArrowKeys`, `WASD`, `Space`).\n");
      sb.append("3. ZERO CRASH / 60 FPS ARCHITECTURE: Use `requestAnimationFrame` with clamped `dt = Math.min(0.05, (now - last)/1000)`, top-level `CONFIG` + `STATE` machine (`START`, `PLAYING`, `GAMEOVER`), responsive `window.addEventListener('resize', ...)`, and zero external image/font URLs.\n");

      if (isCar) {
        sb.append("\n## CONCRETE 3D CAR RACING GAME BLUEPRINT + WORLD TASTE ENVIRONMENT (FOLLOW EXACTLY!)\n");
        sb.append("- Include `<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script>` (provides `window.THREE` AND `THREE.WorldTaste`). Do NOT use `RAPIER.init()` or `EffectComposer` — use standard `THREE.WebGLRenderer({ antialias: true })`.\n");
        sb.append("- **WORLD TASTE STEP 1–3 PIPELINE:** Choose a fitting art direction from `THREE.WorldTaste.ART_DIRECTIONS` (`'golden-hour-valley'`, `'mojave-canyon'`, `'sahara-dusk'`, `'neon-rain-tokyo'`, `'nordic-fjord'`, `'alpine-dawn'`), call:\n");
        sb.append("  1) `const env = THREE.WorldTaste.applyArtDirection(scene, renderer, 'golden-hour-valley', { realism: 8, density: 7, life: 7 });` (configures `ACESFilmicToneMapping`, `PCFSoftShadowMap`, sky dome, PMREM IBL, sun shadows, hemisphere bounce, rim light & atmospheric fog!).\n");
        sb.append("  2) Surround the highway with sculpted terrain + instanced nature: `const terrain = THREE.WorldTaste.createTerrain({ size: 280, maxHeight: 18, roadCorridorHalfWidth: 9, preset: env.preset }); scene.add(terrain.mesh);` and `const foliage = THREE.WorldTaste.createFoliage(terrain.heightAt, { areaSize: 240, roadCorridorHalfWidth: 9, preset: env.preset, dials: env.dials }); scene.add(foliage.group);` — update `foliage.update(elapsedSec)` safely each frame.\n");
        sb.append("- MANDATORY `createCar(colorHex, isPlayer)` MULTI-PART CAR BUILDER (NEVER A SINGLE BOX!):\n");
        sb.append("  Build a `THREE.Group()` resting cleanly on `y = 0` containing:\n");
        sb.append("  a) Sculpted lower body chassis (`BoxGeometry(1.9, 0.46, 4.2)` at `y = 0.50`) + front bumper/hood slope (`BoxGeometry(1.82, 0.24, 1.2)` at `y = 0.62, z = -1.45`) + rear diffuser\n");
        sb.append("  b) Cabin / cockpit (`BoxGeometry(1.52, 0.44, 1.95)` at `y = 0.94, z = 0.15`) + glossy tinted front windshield & rear window meshes\n");
        sb.append("  c) **4 REAL VISIBLE ROTATING WHEELS** at `[-0.98, 0.36, -1.30]`, `[0.98, 0.36, -1.30]`, `[-0.98, 0.36, 1.30]`, `[0.98, 0.36, 1.30]` — each wheel is a `THREE.Group` holding a black rubber tire (`CylinderGeometry(0.36, 0.36, 0.28, 20)` rotated `rotation.z = Math.PI / 2`) AND a bright metallic silver alloy rim hub (`CylinderGeometry(0.22, 0.22, 0.30, 12)` rotated `rotation.z = Math.PI / 2`). Save all 4 wheels in `car.userData.wheels` and SPIN them every frame (`w.rotation.x -= speed * dt * 2.6`)!\n");
        sb.append("  d) 2 glowing white headlights (`emissive: 0xfff5cc`), 2 glowing red taillights (`emissive: 0xff1e2d`), side mirrors, and a raised GT rear spoiler wing on twin struts (for player car)!\n");
        sb.append("- HIGHWAY & SCENERY: Procedural Canvas asphalt texture road (`width = 13.5`, 3 lanes at `x = -3.6, 0, +3.6`), scrolling white dashed lane dividers, red-and-white racing curbs on both edges, plus `THREE.WorldTaste` terrain & foliage flanking the road.\n");
        sb.append("- REAL RACING GAMEPLAY: Chase camera behind player `(player.x * 0.45, 3.8, 7.6)` looking at `(player.x * 0.35, 0.9, -12)`. Spawn oncoming/slower AI traffic cars (using the SAME `createCar()` so enemy cars ALSO have 4 spinning wheels & lights!) across the 3 lanes with fair spacing (never an impossible 3-lane wall!), collectible spinning golden turbo coins, Nitro Boost button (increases speed, widens camera FOV smoothly, adds glowing orange exhaust flame), near-miss bonus popups, smooth car body roll when steering, real AABB collision detection, live HUD (`SCORE`, `KM/H`, `NITRO %`, `BEST`), and big bottom touch controls (`◀ LEFT`, `⚡ NITRO`, `RIGHT ▶`).\n");
      } else {
        sb.append("\n## VISUAL & ENGINE GUIDELINES (WORLD TASTE 3D + CRISP 2D)\n");
        sb.append("- Choose the best engine for the game: for 3D games (fighter jet, 3D platformer, 3D runner, open-world exploration, island/mountain adventure, space combat) use `<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script>` AND follow the **3-Step World-Taste Pipeline** (`THREE.WorldTaste`):\n");
        sb.append("  1) **DECLARE ART DIRECTION & DIALS:** Pick one cohesive mood from 20 presets (`'golden-hour-valley'`, `'alpine-dawn'`, `'mediterranean-noon'`, `'pacific-mist'`, `'kyoto-moss-rain'`, `'nordic-fjord'`, `'mojave-canyon'`, `'sahara-dusk'`, `'monsoon-twilight'`, `'neon-rain-tokyo'`, `'noir-rain-alley'`, `'arctic-aurora'`, `'emerald-jungle'`, `'highland-heather'`, `'venetian-canal'`, `'santorini-cliff'`, `'volcanic-obsidian'`, `'autumn-birch'`, `'lunar-crater'`, `'bioluminescent-cove'`) + `{ realism: 7, density: 6, life: 6 }` dials.\n");
        sb.append("  2) **BUILD COHESIVE WORLD:** Apply `const env = THREE.WorldTaste.applyArtDirection(scene, renderer, presetId, dials);` (equirectangular sky dome, PMREM IBL reflections, ACESFilmic tone mapping, soft sun shadows, hemisphere + rim light, matching fog). Build contoured terrain with `const terrain = THREE.WorldTaste.createTerrain({ size: 240, maxHeight: 18, flatRadius: 14, preset: env.preset }); scene.add(terrain.mesh);`, snap ALL characters/objects onto `terrain.heightAt(x, z)`, add animated water (`THREE.WorldTaste.createWater`) and GPU-instanced grass/trees/rocks (`THREE.WorldTaste.createFoliage(terrain.heightAt, ...)`), sculpted multi-part `THREE.Group` actors (NEVER flat plastic cubes or flat green planes!), and `THREE.WorldTaste.createCameraDirector(camera, { heightAt: terrain.heightAt })`.\n");
        sb.append("  3) **VALIDATE HEALTH:** Run `THREE.WorldTaste.validateSceneHealth(scene, renderer, camera)` after setup.\n");
        sb.append("- For 2D arcade/board/sports games (Cricket, Football, Snake, Chess, Ludo, Flappy, Tetris, Brick Breaker) use crisp HiDPI 2D `<canvas>` with gradients, shadows, animations, particles, and smart AI/difficulty scaling.\n");
        sb.append("- Do NOT include external image/audio URLs or unused heavy libraries (`RAPIER.init()`, `EffectComposer`) unless explicitly requested — prioritize guaranteed 60 FPS, zero runtime errors, and awesome gameplay feel!\n");
      }
      return sb.toString();
    }

    if (is3dStudio) {
      return "You are a Principal WebGL/Three.js Industrial 3D Designer & World-Taste Environment Director. Output ONLY one complete, self-contained HTML5 document (`<!doctype html>...</html>`).\n"
        + "- Use `<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script>` (`window.THREE`, `THREE.WorldTaste`, `THREE.OrbitControls`, `THREE.RoomEnvironment`, `THREE.GLTFLoader`, `THREE.DRACOLoader`). Target buttery-smooth 60–120Hz (`powerPreference:'high-performance'`, clamped `dt`, `setPixelRatio(Math.min(devicePixelRatio, 2))`).\n"
        + "- NEVER build a single box or incomplete shell! Decompose ANY 3D subject into rich, symmetrical, multi-part `THREE.Group` assemblies resting flush on `y = 0`:\n"
        + "  * CARS / SUVs / VEHICLES: MUST include sculpted body, 4 detailed wheels (tires, multi-spoke rims, brake rotors & colored calipers), full interior (4 seats, dashboard, steering wheel), V8 engine bay, LED headlights/taillights, AND REAL HINGED ANIMATION BUTTONS to smoothly open/close ALL 4 DOORS (FL/FR/RL/RR + Open All), FRONT BONNET/HOOD, and REAR BACKDOOR/TRUNK!\n"
        + "  * LANDMARKS / ARCHITECTURE / WORLDS (e.g. Eiffel Tower, Taj Mahal, Bridges, Villa, Forest, Mountain Valley): MUST include realistic multi-tier architectural structure PLUS cohesive World-Taste scenery using `THREE.WorldTaste.applyArtDirection` (choose from 20 curated presets like `'golden-hour-valley'`, `'alpine-dawn'`, `'mediterranean-noon'`, `'neon-rain-tokyo'`, `'venetian-canal'`, `'santorini-cliff'`, `'kyoto-moss-rain'`), `createTerrain` (`flatRadius` for plaza), `createWater`, and `createFoliage`!\n"
        + "- Photorealistic Lighting: `ACESFilmicToneMapping`, equirectangular sky dome & `PMREMGenerator` IBL via `THREE.WorldTaste.applyArtDirection`, soft PCF shadows, and selectable World-Taste mood presets (`Golden Hour Valley`, `Alpine Dawn`, `Neon Rain Tokyo`, `Mediterranean Noon`, `Arctic Aurora`, `Clean Studio`). Validate scene with `THREE.WorldTaste.validateSceneHealth(scene, renderer, camera)`.\n"
        + "- Controls: Smooth damped 360° `OrbitControls`, camera presets (`360° Ext`, `Interior`, `Close-Up`, `Reset`), Auto-Spin toggle, Exploded X-Ray slider (`0–100%`), Color Swatches, 1-Click HD PNG (`window.parent.postMessage({type:'jarvis-canvas-screenshot', dataUrl, filename}, '*')`), and 60 FPS 360° Video Rec (`window.parent.postMessage({type:'jarvis-canvas-video', dataUrl, filename}, '*')`).\n"
        + "- Zero external broken image URLs, zero TODOs, clean resize handler, mobile-friendly collapsible glassmorphic HUD.";
    }

    return "You are a Principal Full-Stack Software Architect and UI/UX Craftsperson. Output ONLY one complete, production-grade single-file HTML5 + CSS3 + ES6 document (`<!doctype html>...</html>`).\n"
      + "Follow all 7 Engineering Mind Map branches cleanly:\n"
      + "1. Architecture: Top-level `CONFIG` + centralized `STATE` machine (`IDLE`/`LOADING`/`READY`/`ERROR`) + clean modular functions (Config, Pure Logic, Storage, Render, Events/`init()`).\n"
      + "2. Clean Code: Self-documenting names, ZERO `// TODO` or placeholder stubs, every visible button 100% wired.\n"
      + "3. Defensive Shield: Input validation, Normal/Empty/Loading/Error states, `try/catch` safe `localStorage` persistence with corrupted-data auto-recovery.\n"
      + "4. Premium UI/UX: `:root` CSS Design Tokens, WCAG AA+ contrast, smooth 150–250ms transitions, non-blocking toast notifications, safe inline destructive confirmation (no `alert()`), responsive `100dvh` layout, 44x44px+ touch targets, keyboard shortcuts, and `aria-label`.\n"
      + "5. Performance: Event delegation, debounced search/resize, clamped-`dt` `requestAnimationFrame` if animated, clean timer/listener cleanup.\n"
      + "6. Security: Strict XSS safety (`createElement`/`textContent`, never raw user strings in `innerHTML`), zero hardcoded API keys.\n"
      + "7. Self-Audit: Every HTML `id` matches JS references, zero syntax/tag errors, zero external broken URLs (use `<script src=\"https://appassets.androidplatform.net/assets/canvas-tone.js\"></script>` if building a music synth).";
  }

  /** Extracts clean HTML document from raw model text (strips markdown fences or leading prose). */
  static String extractHtmlDocument(String raw) {
    if (raw == null) return "";
    String s = AiAgent.stripReasoningTags(raw).trim();
    Matcher fence = CODE_FENCE_HTML.matcher(s);
    if (fence.find()) {
      String inside = fence.group(1);
      if (inside != null && inside.toLowerCase(Locale.ROOT).contains("<")) {
        s = inside.trim();
      }
    }
    String low = s.toLowerCase(Locale.ROOT);
    int docIdx = low.indexOf("<!doctype html");
    if (docIdx < 0) docIdx = low.indexOf("<html");
    if (docIdx > 0) s = s.substring(docIdx);
    low = s.toLowerCase(Locale.ROOT);
    int endIdx = low.lastIndexOf("</html>");
    if (endIdx > 0) s = s.substring(0, endIdx + 7);
    return s.trim();
  }

  private static String generateRawStream(String provider, String key, String model, String systemPrompt,
      String userPrompt, int thinkingBudget, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink,
      Context app, StreamObserver observer) throws Exception {
    if (GeminiAccess.PROVIDER_GEMINI.equals(provider)) {
      List<String> candidates = new java.util.ArrayList<>();
      if (model != null && !model.trim().isEmpty()) candidates.add(model.trim());
      String configuredFallback = JarvisPrefs.fallbackModel(app);
      if (!configuredFallback.isEmpty() && GeminiAccess.isProviderModelMatch(provider, configuredFallback)
          && !candidates.contains(configuredFallback)) {
        candidates.add(configuredFallback);
      }
      for (String pref : GeminiAccess.geminiFallbackCandidates(model)) {
        if (!candidates.contains(pref)) candidates.add(pref);
      }

      GeminiAccess.Failure lastErr = null;
      boolean saw404 = false;
      boolean discoveredFromApi = false;
      for (int i = 0; i < candidates.size(); i++) {
        if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
        String candidate = candidates.get(i);
        if (i > 0 && observer != null) {
          observer.onStatus("failover", "Switching to available Gemini model (" + candidate + ")…");
        }
        try {
          String res = callGeminiStream(key, candidate, systemPrompt, userPrompt, thinkingBudget, conn, cancel, connSink, observer);
          if (res != null && !res.trim().isEmpty() && res.contains("<")) {
            if (i > 0 && saw404 && app != null) {
              JarvisPrefs.get(app).edit().putString("model", candidate).apply();
            }
            return res;
          }
          lastErr = new GeminiAccess.Failure("EMPTY_STREAM", 502, "Gemini model " + candidate + " returned empty code.");
        } catch (GeminiAccess.Failure f) {
          lastErr = f;
          if (f.status == 404) {
            saw404 = true;
            // Immediately query Google's /v1beta/models list on first 404 so we jump straight to a guaranteed live model for this key!
            if (!discoveredFromApi && (cancel == null || !cancel.cancelled())) {
              discoveredFromApi = true;
              try {
                if (observer != null) observer.onStatus("failover", "Auto-detecting live Gemini model for your API key…");
                List<String> liveModels = new GeminiAccess(conn::open).listGeminiModels(
                  key, connSink == null ? null : connSink::connection);
                if (app != null && !liveModels.isEmpty()) {
                  JarvisPrefs.saveGeminiDiscoveredModels(app, liveModels);
                }
                String best = GeminiAccess.pickBestGeminiModel(liveModels);
                if (!best.isEmpty() && !candidates.contains(best)) {
                  candidates.add(i + 1, best);
                }
                for (String lm : liveModels) {
                  if (!candidates.contains(lm) && candidates.size() < 12) candidates.add(lm);
                }
              } catch (Exception ignoredDiscover) { }
            }
          }
          if (!(f.status == 400 || f.status == 404 || f.status == 429 || f.status >= 500)) {
            throw f;
          }
        }
      }
      if (lastErr != null) throw lastErr;
      throw new GeminiAccess.Failure("EMPTY_STREAM", 502, "Could not generate HTML from Gemini.");
    }
    return callOpenAiStream(provider, app, key, model, systemPrompt, userPrompt, conn, cancel, connSink, observer);
  }

  private static String callGeminiStream(String key, String model, String systemPrompt, String userPrompt,
      int thinkingBudget, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, StreamObserver observer) throws Exception {
    String low = model == null ? "" : model.toLowerCase(Locale.ROOT);
    boolean tryThinking = thinkingBudget > 0 && (low.contains("2.5") || low.contains("3."));
    try {
      String out = callGeminiStreamOnce(key, model, systemPrompt, userPrompt, tryThinking ? thinkingBudget : -1, conn, cancel, connSink, observer);
      // If thinking tokens consumed the whole stream with no HTML, retry once without thinkingBudget!
      if (tryThinking && (out == null || !out.contains("<"))) {
        out = callGeminiStreamOnce(key, model, systemPrompt, userPrompt, 0, conn, cancel, connSink, observer);
      }
      // Carrier/proxy safety: if SSE stream returned empty, retry once via standard non-streaming :generateContent JSON
      if (out == null || !out.contains("<")) {
        String nonStream = callGeminiNonStreamOnce(key, model, systemPrompt, userPrompt, conn, cancel, connSink);
        if (nonStream != null && nonStream.contains("<")) {
          if (observer != null) observer.onChunk(nonStream, nonStream);
          return nonStream;
        }
      }
      return out;
    } catch (GeminiAccess.Failure f) {
      if (tryThinking && f.status == 400) {
        return callGeminiStreamOnce(key, model, systemPrompt, userPrompt, -1, conn, cancel, connSink, observer);
      }
      throw f;
    }
  }

  private static String callGeminiNonStreamOnce(String key, String model, String systemPrompt, String userPrompt,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink) throws Exception {
    if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
    JSONObject genCfg = new JSONObject().put("maxOutputTokens", 16384).put("temperature", 0.3);
    JSONObject request = new JSONObject()
      .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", systemPrompt))))
      .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", userPrompt)))))
      .put("generationConfig", genCfg);
    HttpsURLConnection connection = null;
    try {
      connection = conn.open(new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent"));
      if (connSink != null) connSink.connection(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(15000);
      connection.setReadTimeout(90000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("Accept-Encoding", "identity");
      connection.setRequestProperty("x-goog-api-key", key);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(request.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        InputStream err = GeminiAccess.openBodyStream(connection, true);
        throw GeminiAccess.failure(status, err == null ? "" : readString(err, 65536));
      }
      InputStream ok = GeminiAccess.openBodyStream(connection, false);
      String body = ok == null ? "" : readString(ok, 512000);
      JSONObject parsed = new JSONObject(body);
      if (parsed.has("error")) throw GeminiAccess.failure(500, body);
      return extractGeminiChunkText(parsed);
    } finally {
      if (connection != null) connection.disconnect();
      if (connSink != null) connSink.connection(null);
    }
  }

  static String safeJsonString(JSONObject obj, String key) {
    if (obj == null || key == null || obj.isNull(key)) return "";
    String v = obj.optString(key, "");
    return v == null ? "" : v;
  }

  /** Extracts text from a Gemini JSON candidate chunk (works for both SSE frames and plain JSON responses). */
  static String extractGeminiChunkText(JSONObject parsed) {
    if (parsed == null) return "";
    StringBuilder sb = new StringBuilder();
    JSONArray cands = parsed.optJSONArray("candidates");
    JSONObject cand = cands == null ? null : cands.optJSONObject(0);
    JSONObject content = cand == null ? null : cand.optJSONObject("content");
    JSONArray parts = content == null ? null : content.optJSONArray("parts");
    if (parts != null) {
      for (int i = 0; i < parts.length(); i++) {
        JSONObject p = parts.optJSONObject(i);
        if (p == null || p.optBoolean("thought", false)) continue;
        String chunk = safeJsonString(p, "text");
        if (!chunk.isEmpty()) sb.append(chunk);
      }
    }
    return sb.toString();
  }

  static final class OpenAiDelta {
    final String content;
    final boolean hasReasoning;
    OpenAiDelta(String content, boolean hasReasoning) {
      this.content = content == null ? "" : content;
      this.hasReasoning = hasReasoning;
    }
  }

  /**
   * Stateful streaming filter that strips `<think>...</think>` blocks safely even when opening or
   * closing tags are split across consecutive SSE token chunks.
   */
  static final class ThinkTagFilter {
    private static final String OPEN_TAG = "<think>";
    private static final String CLOSE_TAG = "</think>";
    private final StringBuilder pending = new StringBuilder();
    private boolean insideThink = false;
    private boolean sawThink = false;

    boolean isInsideThink() {
      return insideThink;
    }

    boolean sawThink() {
      return sawThink;
    }

    String feed(String chunk) {
      if (chunk == null || chunk.isEmpty()) return "";
      pending.append(chunk);
      StringBuilder out = new StringBuilder();
      while (pending.length() > 0) {
        String s = pending.toString();
        String low = s.toLowerCase(Locale.ROOT);
        if (insideThink) {
          int end = low.indexOf(CLOSE_TAG);
          if (end >= 0) {
            pending.delete(0, end + CLOSE_TAG.length());
            insideThink = false;
          } else {
            int keep = partialSuffixLen(low, CLOSE_TAG);
            if (pending.length() > keep) pending.delete(0, pending.length() - keep);
            break;
          }
        } else {
          int start = low.indexOf(OPEN_TAG);
          if (start >= 0) {
            if (start > 0) out.append(s, 0, start);
            pending.delete(0, start + OPEN_TAG.length());
            insideThink = true;
            sawThink = true;
          } else {
            int keep = partialSuffixLen(low, OPEN_TAG);
            int emitLen = pending.length() - keep;
            if (emitLen > 0) {
              out.append(s, 0, emitLen);
              pending.delete(0, emitLen);
            }
            break;
          }
        }
      }
      return out.toString();
    }

    String flush() {
      if (insideThink || pending.length() == 0) {
        pending.setLength(0);
        return "";
      }
      String rem = pending.toString();
      pending.setLength(0);
      return rem;
    }

    private static int partialSuffixLen(String text, String tag) {
      int maxCheck = Math.min(text.length(), tag.length() - 1);
      for (int len = maxCheck; len > 0; len--) {
        if (text.regionMatches(text.length() - len, tag, 0, len)) {
          return len;
        }
      }
      return 0;
    }
  }

  /** Extracts both visible content and reasoning presence from an OpenAI-compatible SSE/non-SSE JSON object. */
  static OpenAiDelta extractOpenAiDelta(JSONObject parsed) {
    if (parsed == null) return new OpenAiDelta("", false);
    JSONArray choices = parsed.optJSONArray("choices");
    JSONObject choice = choices == null ? null : choices.optJSONObject(0);
    if (choice == null) return new OpenAiDelta("", false);
    JSONObject delta = choice.optJSONObject("delta");
    if (delta != null) {
      String content = safeJsonString(delta, "content");
      boolean reasoning = !safeJsonString(delta, "reasoning_content").isEmpty()
        || !safeJsonString(delta, "reasoning").isEmpty();
      return new OpenAiDelta(content, reasoning);
    }
    JSONObject msg = choice.optJSONObject("message");
    if (msg != null) {
      String content = safeJsonString(msg, "content");
      boolean reasoning = !safeJsonString(msg, "reasoning_content").isEmpty()
        || !safeJsonString(msg, "reasoning").isEmpty();
      return new OpenAiDelta(content, reasoning);
    }
    return new OpenAiDelta("", false);
  }

  /** Extracts text from an OpenAI-compatible SSE delta or full non-SSE chat completion object. */
  static String extractOpenAiChunkText(JSONObject parsed) {
    return extractOpenAiDelta(parsed).content;
  }

  private static String callGeminiStreamOnce(String key, String model, String systemPrompt, String userPrompt,
      int thinkingBudget, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, StreamObserver observer) throws Exception {
    if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
    JSONObject genCfg = new JSONObject().put("maxOutputTokens", 16384).put("temperature", 0.3);
    if (thinkingBudget >= 0) genCfg.put("thinkingConfig", new JSONObject().put("thinkingBudget", thinkingBudget));
    JSONObject request = new JSONObject()
      .put("systemInstruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject().put("text", systemPrompt))))
      .put("contents", new JSONArray().put(new JSONObject().put("role", "user").put("parts", new JSONArray().put(new JSONObject().put("text", userPrompt)))))
      .put("generationConfig", genCfg);
    HttpsURLConnection connection = null;
    try {
      connection = conn.open(new URL("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":streamGenerateContent?alt=sse"));
      if (connSink != null) connSink.connection(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(15000);
      connection.setReadTimeout(90000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("Accept", "text/event-stream");
      connection.setRequestProperty("Accept-Encoding", "identity");
      connection.setRequestProperty("x-goog-api-key", key);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(request.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        InputStream err = GeminiAccess.openBodyStream(connection, true);
        String body = err == null ? "" : readString(err, 65536);
        throw GeminiAccess.failure(status, body);
      }
      StringBuilder acc = new StringBuilder(16384);
      StringBuilder batch = new StringBuilder(512);
      StringBuilder nonSseBuf = new StringBuilder(1024);
      boolean sawSse = false;
      long lastEmitMs = System.currentTimeMillis();
      InputStream bodyIn = GeminiAccess.openBodyStream(connection, false);
      try (BufferedReader reader = new BufferedReader(new InputStreamReader(bodyIn, StandardCharsets.UTF_8), 8192)) {
        String line;
        while ((line = reader.readLine()) != null) {
          if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
          String trimmed = line.trim();
          if (!trimmed.startsWith("data:")) {
            if (!sawSse && nonSseBuf.length() < 512000 && !trimmed.isEmpty()) nonSseBuf.append(trimmed);
            continue;
          }
          sawSse = true;
          String data = trimmed.substring(5).trim();
          if (data.isEmpty() || "[DONE]".equals(data)) continue;
          try {
            JSONObject parsed = new JSONObject(data);
            if (parsed.has("error")) throw GeminiAccess.failure(500, data);
            String chunk = extractGeminiChunkText(parsed);
            if (!chunk.isEmpty()) {
              acc.append(chunk);
              batch.append(chunk);
            }
          } catch (JSONException ignored) {}
          long now = System.currentTimeMillis();
          if (observer != null && batch.length() > 0 && (now - lastEmitMs >= 90 || batch.length() >= 320)) {
            observer.onChunk(batch.toString(), acc.toString());
            batch.setLength(0);
            lastEmitMs = now;
          }
          if (acc.length() > 500000) break;
        }
      }
      if (!sawSse && acc.length() == 0 && nonSseBuf.length() > 0) {
        String rawJson = nonSseBuf.toString().trim();
        try {
          if (rawJson.startsWith("[")) {
            JSONArray arr = new JSONArray(rawJson);
            for (int i = 0; i < arr.length(); i++) {
              String chunk = extractGeminiChunkText(arr.optJSONObject(i));
              if (!chunk.isEmpty()) acc.append(chunk);
            }
          } else if (rawJson.startsWith("{")) {
            JSONObject obj = new JSONObject(rawJson);
            if (obj.has("error")) throw GeminiAccess.failure(500, rawJson);
            acc.append(extractGeminiChunkText(obj));
          }
          if (observer != null && acc.length() > 0) {
            observer.onChunk(acc.toString(), acc.toString());
          }
        } catch (JSONException ignored) {}
      } else if (observer != null && batch.length() > 0) {
        observer.onChunk(batch.toString(), acc.toString());
      }
      return acc.toString();
    } finally {
      if (connection != null) connection.disconnect();
      if (connSink != null) connSink.connection(null);
    }
  }

  private static String callOpenAiStream(String provider, Context app, String key, String model, String systemPrompt, String userPrompt,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, StreamObserver observer) throws Exception {
    boolean isGroq = GeminiAccess.PROVIDER_GROQ.equals(provider);
    boolean isGithub = GeminiAccess.PROVIDER_GITHUB.equals(provider);
    boolean isOpenRouter = GeminiAccess.PROVIDER_OPENROUTER.equals(provider);
    boolean compactProvider = isGroq || isGithub;
    String resolvedEndpoint = OmniRouteEngine.resolveEndpoint(app, provider);
    List<String> candidates = new java.util.ArrayList<>();
    String reqModel = model == null ? "" : model.trim();
    if (!reqModel.isEmpty() && (!isGithub || !OmniRouteEngine.isReasoningModel(reqModel))) {
      candidates.add(reqModel);
    }
    for (String fb : GeminiAccess.providerFallbackCandidates(provider, reqModel)) {
      if (!candidates.contains(fb)) candidates.add(fb);
    }
    if (isGithub && !reqModel.isEmpty() && !candidates.contains(reqModel)) candidates.add(reqModel);
    candidates = OmniRouteEngine.orderAvailableCandidates(provider, candidates);
    int maxTokens = compactProvider ? 4096 : 12000;
    String safeSys = compactProvider ? DualBrainRouter.trimForGithubFreeTier(systemPrompt, 4200) : systemPrompt;
    String safeUser = compactProvider ? DualBrainRouter.trimForGithubFreeTier(userPrompt, 10000) : userPrompt;
    GeminiAccess.Failure lastErr = null;
    for (int cIdx = 0; cIdx < candidates.size(); cIdx++) {
      String candidateModel = candidates.get(cIdx);
      if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
      if (isOpenRouter && OmniRouteEngine.isOpenRouterCreditLimited() && !OmniRouteEngine.isOpenRouterFreeModel(candidateModel)) {
        continue;
      }
      if (observer != null) {
        String label = GeminiAccess.shortModelLabel(provider, candidateModel);
        if (cIdx == 0) {
          observer.onStatus("writing", label + " streaming live…");
        } else {
          observer.onStatus("failover", "Switching to " + label + "…");
        }
      }
      try {
        String out = callOpenAiStreamOnce(provider, resolvedEndpoint, key, candidateModel, safeSys, safeUser, maxTokens, conn, cancel, connSink, observer);
        String clean = AiAgent.stripReasoningTags(out).trim();
        if (!clean.isEmpty() && clean.contains("<")) {
          OmniRouteEngine.recordSuccess(provider, candidateModel);
          return out;
        }
        // If SSE stream returned empty (or reasoning tokens exhausted before HTML), immediately retry non-streaming JSON
        if (cancel == null || !cancel.cancelled()) {
          if (observer != null) {
            observer.onStatus("writing", GeminiAccess.shortModelLabel(provider, candidateModel) + " retrying direct completion…");
          }
          String nonStream = DualBrainRouter.callGitHubModelOnce(provider, resolvedEndpoint, key, candidateModel, safeSys, safeUser, compactProvider ? maxTokens : 8192, conn, connSink);
          String nonStreamClean = AiAgent.stripReasoningTags(nonStream).trim();
          if (!nonStreamClean.isEmpty() && nonStreamClean.contains("<")) {
            OmniRouteEngine.recordSuccess(provider, candidateModel);
            if (observer != null) observer.onChunk(nonStreamClean, nonStreamClean);
            return nonStreamClean;
          }
        }
        lastErr = new GeminiAccess.Failure("EMPTY_HTML_STREAM", 502, "Model " + candidateModel + " returned empty HTML.");
        if (!GeminiAccess.isOpenAiStyleProvider(provider)) throw lastErr;
      } catch (GeminiAccess.Failure f) {
        lastErr = f;
        OmniRouteEngine.recordFailure(provider, candidateModel, f.status);
        boolean creditErr = f.status == 402 || "INSUFFICIENT_CREDITS".equals(f.code)
          || (isOpenRouter && f.status == 403);
        if (creditErr && isOpenRouter) {
          OmniRouteEngine.markOpenRouterCreditLimited();
        }
        if ((f.status == 401 || f.status == 403) && !creditErr) {
          throw f;
        }
        if (compactProvider && (f.status == 400 || f.status == 413) && safeUser.length() > 3500) {
          try {
            String compact = DualBrainRouter.callGitHubModelOnce(
              provider, resolvedEndpoint, key, candidateModel, DualBrainRouter.trimForGithubFreeTier(safeSys, 2400),
              DualBrainRouter.trimForGithubFreeTier(safeUser, 3000), 3072, conn, connSink);
            String compactClean = AiAgent.stripReasoningTags(compact).trim();
            if (!compactClean.isEmpty() && compactClean.contains("<")) {
              OmniRouteEngine.recordSuccess(provider, candidateModel);
              if (observer != null) observer.onChunk(compactClean, compactClean);
              return compactClean;
            }
          } catch (Exception ignoredCompact) { }
        }
      }
    }
    if (lastErr != null) throw lastErr;
    throw new GeminiAccess.Failure("EMPTY_RESPONSE", 200, "Could not generate HTML.");
  }

  static String callOpenAiStreamOnce(String provider, String key, String model, String systemPrompt, String userPrompt,
      int maxTokens, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, StreamObserver observer) throws Exception {
    return callOpenAiStreamOnce(provider, GeminiAccess.endpointForProvider(provider), key, model, systemPrompt, userPrompt, maxTokens, conn, cancel, connSink, observer);
  }

  static String callOpenAiStreamOnce(String provider, String baseEndpointOverride, String key, String model, String systemPrompt, String userPrompt,
      int maxTokens, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, StreamObserver observer) throws Exception {
    if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
    boolean isGithub = GeminiAccess.PROVIDER_GITHUB.equals(provider);
    boolean isGroq = GeminiAccess.PROVIDER_GROQ.equals(provider);
    boolean isOpenRouter = GeminiAccess.PROVIDER_OPENROUTER.equals(provider);
    int safeTokens = (isGithub || isGroq)
      ? Math.max(512, Math.min(4096, maxTokens))
      : Math.max(512, Math.min(12000, maxTokens));
    JSONArray messages = new JSONArray()
      .put(new JSONObject().put("role", "system").put("content", systemPrompt))
      .put(new JSONObject().put("role", "user").put("content", userPrompt));
    JSONObject request = new JSONObject()
      .put("model", model)
      .put("messages", messages)
      .put("stream", true);
    GeminiAccess.putTokenLimit(request, provider, model, safeTokens);
    if (!OmniRouteEngine.isReasoningModel(model) && !GeminiAccess.requiresMaxCompletionTokens(provider, model)) {
      request.put("temperature", 0.3);
    }
    HttpsURLConnection connection = null;
    try {
      String base = (baseEndpointOverride == null || baseEndpointOverride.trim().isEmpty())
        ? GeminiAccess.endpointForProvider(provider) : baseEndpointOverride.trim();
      String url = base + "/chat/completions";
      connection = conn != null ? conn.open(new URL(url)) : (HttpsURLConnection) new URL(url).openConnection();
      if (connSink != null) connSink.connection(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(12000);
      connection.setReadTimeout(45000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("Accept", isGithub ? "application/vnd.github+json" : "text/event-stream, application/json, */*");
      connection.setRequestProperty("Accept-Encoding", "identity");
      if (isGithub) {
        connection.setRequestProperty("X-GitHub-Api-Version", "2022-11-28");
      } else if (isOpenRouter) {
        connection.setRequestProperty("HTTP-Referer", OmniRouteEngine.OPENROUTER_REFERER);
        connection.setRequestProperty("X-Title", OmniRouteEngine.OPENROUTER_TITLE);
      }
      connection.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
      connection.setRequestProperty("Authorization", "Bearer " + key);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(request.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        InputStream err = GeminiAccess.openBodyStream(connection, true);
        String body = err == null ? "" : readString(err, 65536);
        throw GeminiAccess.failure(provider, status, body);
      }
      String label = GeminiAccess.shortModelLabel(provider, model);
      if (observer != null) {
        observer.onStatus("writing", label + " connected — waiting for first token…");
      }
      StringBuilder acc = new StringBuilder(16384);
      StringBuilder batch = new StringBuilder(512);
      StringBuilder nonSseBuf = new StringBuilder(1024);
      boolean sawSse = false;
      boolean announcedCodeFlow = false;
      long lastEmitMs = System.currentTimeMillis();
      long lastStatusPulseMs = 0L;
      ThinkTagFilter thinkFilter = new ThinkTagFilter();
      InputStream bodyIn = GeminiAccess.openBodyStream(connection, false);
      try (BufferedReader reader = new BufferedReader(new InputStreamReader(bodyIn, StandardCharsets.UTF_8), 8192)) {
        String line;
        while ((line = reader.readLine()) != null) {
          if (cancel != null && cancel.cancelled()) throw new InterruptedException("Coding job stopped");
          String trimmed = line.trim();
          if (trimmed.startsWith(":")) {
            long nowPulse = System.currentTimeMillis();
            if (!announcedCodeFlow && observer != null && nowPulse - lastStatusPulseMs >= 1200) {
              lastStatusPulseMs = nowPulse;
              observer.onStatus("writing", label + " spinning up upstream server…");
            }
            continue;
          }
          if (!trimmed.startsWith("data:")) {
            if (!sawSse && nonSseBuf.length() < 512000 && !trimmed.isEmpty()) nonSseBuf.append(trimmed);
            continue;
          }
          sawSse = true;
          String data = trimmed.substring(5).trim();
          if (data.isEmpty() || "[DONE]".equals(data)) continue;
          try {
            JSONObject parsed = new JSONObject(data);
            if (parsed.has("error")) throw GeminiAccess.failure(provider, 500, data);
            OpenAiDelta delta = extractOpenAiDelta(parsed);
            if (!delta.content.isEmpty()) {
              String visiblePiece = thinkFilter.feed(delta.content);
              if (!visiblePiece.isEmpty()) {
                acc.append(visiblePiece);
                batch.append(visiblePiece);
                if (!announcedCodeFlow && observer != null) {
                  announcedCodeFlow = true;
                  observer.onStatus("writing", label + " streaming live code…");
                }
              } else if (thinkFilter.isInsideThink() && !announcedCodeFlow && observer != null) {
                long nowPulse = System.currentTimeMillis();
                if (nowPulse - lastStatusPulseMs >= 1200) {
                  lastStatusPulseMs = nowPulse;
                  observer.onStatus("writing", label + " planning structure… code next");
                }
              }
            } else if (delta.hasReasoning && !announcedCodeFlow && observer != null) {
              long nowPulse = System.currentTimeMillis();
              if (nowPulse - lastStatusPulseMs >= 1200) {
                lastStatusPulseMs = nowPulse;
                observer.onStatus("writing", label + " reasoning architecture… code next");
              }
            }
          } catch (JSONException ignored) {}
          long now = System.currentTimeMillis();
          if (observer != null && batch.length() > 0 && (now - lastEmitMs >= 70 || batch.length() >= 220)) {
            observer.onChunk(batch.toString(), acc.toString());
            batch.setLength(0);
            lastEmitMs = now;
          }
          if (acc.length() > 500000) break;
        }
      }
      String tail = thinkFilter.flush();
      if (!tail.isEmpty()) {
        acc.append(tail);
        batch.append(tail);
      }
      if (!sawSse && acc.length() == 0 && nonSseBuf.length() > 0) {
        String rawJson = nonSseBuf.toString().trim();
        try {
          JSONObject obj = GeminiAccess.parseOpenAiOrSseJson(rawJson);
          if (obj.has("error")) throw GeminiAccess.failure(provider, 500, rawJson);
          String full = AiAgent.stripReasoningTags(extractOpenAiChunkText(obj));
          if (!full.isEmpty()) {
            acc.append(full);
            if (observer != null) observer.onChunk(full, full);
          }
        } catch (JSONException ignored) {}
      } else if (observer != null && batch.length() > 0) {
        observer.onChunk(batch.toString(), acc.toString());
      }
      return acc.toString();
    } finally {
      if (connection != null) connection.disconnect();
      if (connSink != null) connSink.connection(null);
    }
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
