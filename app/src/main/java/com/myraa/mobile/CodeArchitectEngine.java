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

  private static final Pattern NON_HTML_CODING = Pattern.compile(
    "(?iu)(\\b(python|pyodide|java\\b|kotlin|c\\+\\+|cpp|csharp|sql|mermaid|flowchart|sequence\\s*diagram|katex|latex|whatsapp|telegram|sms|email|gmail|send\\s+(?:it|this|code)|explain\\s+(?:how|what)|what\\s+is)\\b|পাইথন|ডায়াগ্রাম|ডায়াগ্রাম|ফ্লোচার্ট|হোয়াটসঅ্যাপ|হোয়াটসঅ্যাপ|মেসেজ|পাঠাও|বোঝাও)");
  private static final Pattern HTML_BUILD_INTENT = Pattern.compile(
    "(?iu)(\\b(game|racing|racer|car\\s+game|bike\\s+game|fighter\\s+jet|mario|platformer|runner|shooter|snake|cricket|football|chess|ludo|tetris|flappy|arcade|website|web\\s*app|webpage|landing\\s*page|portfolio|dashboard|tracker|planner|calculator\\s+app|todo\\s+app|notes\\s+app|synth|synthesizer|beat\\s*maker|3d\\s+model|360\\s*(?:deg|°)?\\s*(?:studio|viewer|inspect)|inspection\\s+studio|hypercar|sports\\s*car|modify\\s+my\\s+existing\\s+canvas|fix\\s+the\\s+runtime\\s+javascript\\s+error|principal\\s+full-stack\\s+software\\s+architect)\\b|গেম|রেসিং|গাড়ির\\s*গেম|কার\\s*গেম|ওয়েবসাইট|ওয়েবসাইট|ওয়েব\\s*অ্যাপ|ওয়েব\\s*অ্যাপ|ড্যাশবোর্ড|ট্র্যাকার|প্ল্যানার|থ্রিডি\\s*মডেল|৩ডি\\s*মডেল|থ্রিডি\\s*গেম|৩ডি\\s*গেম|সিন্থ|বিট\\s*মেকার|गेम|वेबसाइट|डैशबोर्ड)");
  private static final Pattern MAKE_VERB = Pattern.compile(
    "(?iu)(\\b(build|create|make|generate|design|develop|code|write|modify|fix|upgrade|improve)\\b|বানাও|বানিয়ে|বানিয়ে|তৈরি|বানাতে|বানা|লিখে\\s*দাও|আপগ্রেড|ঠিক\\s*করো|बनाओ|बनाइए)");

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
    return HTML_BUILD_INTENT.matcher(p).find()
      && (MAKE_VERB.matcher(p).find() || CodeValidator.isGamePrompt(p) || AiAgent.is3dModelStudioRequest(p));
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

  /**
   * Builds a complete, verified, single-file HTML5 game, 3D studio, or web app using the user's configured
   * Gemini, Grok, or Groq text model in pure raw-HTML output mode (no JSON tool-call escaping overhead).
   */
  static String buildHtml(Context context, String title, String userSpec, String existingDraft,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink) throws Exception {
    Context app = context.getApplicationContext();
    SharedPreferences prefs = app.getSharedPreferences("myraa.mobile.v1", Context.MODE_PRIVATE);
    String key = CredentialVault.read(prefs);
    boolean hasGhBrain = DualBrainRouter.hasSecondaryBrain(app);
    if (key.isEmpty() && !hasGhBrain) {
      throw new GeminiAccess.Failure("KEY_MISSING", 0, "Add your Gemini, Grok, Groq API key or GitHub Models PAT in Settings.");
    }
    String model = prefs.getString("model", "gemini-3.5-flash").trim();
    String provider = GeminiAccess.detectProvider(key, model);
    if (!key.isEmpty() && !GeminiAccess.isProviderModelMatch(provider, model)) {
      if (GeminiAccess.PROVIDER_GEMINI.equals(provider)) {
        model = "gemini-3.5-flash";
      } else if (GeminiAccess.PROVIDER_GITHUB.equals(provider)) {
        model = GeminiAccess.PREFERRED_GITHUB_MODELS[0];
      } else {
        try {
          GeminiAccess.VerificationResult detected = new GeminiAccess(conn::open)
            .verifyAndDetectModel(key, "", connSink::connection);
          provider = detected.provider;
          model = detected.model;
        } catch (Exception ignored) {
          model = GeminiAccess.pickBestOpenAiModel(provider, "", java.util.Collections.emptyList());
        }
      }
      prefs.edit().putString("model", model).putString("provider", provider).apply();
    }

    String specHint = (title == null ? "" : title) + " " + (userSpec == null ? "" : userSpec);
    String systemPrompt = buildSystemBlueprint(specHint);
    StringBuilder userMsg = new StringBuilder();
    userMsg.append("Build a COMPLETE, self-contained single-file HTML5 document for:\n");
    if (title != null && !title.trim().isEmpty()) userMsg.append("Title: ").append(title.trim()).append('\n');
    userMsg.append("User Request: ").append(userSpec == null ? "" : userSpec.trim()).append('\n');
    if (existingDraft != null && existingDraft.trim().length() >= 80 && !userSpec.contains(existingDraft.substring(0, Math.min(80, existingDraft.length())))) {
      String snippet = existingDraft.length() > 16000 ? existingDraft.substring(0, 16000) : existingDraft;
      userMsg.append("\nExisting draft to upgrade/fix (keep working ideas, fix all defects, add all missing gameplay/details):\n")
        .append(snippet).append('\n');
    }
    userMsg.append("\nReturn ONLY the complete raw HTML starting with <!doctype html> and ending with </html>. No commentary before or after.");

    String raw = "";
    boolean usedSecondaryAsPrimary = false;
    if (!key.isEmpty()) {
      try {
        raw = generateRaw(provider, key, model, systemPrompt, userMsg.toString(), conn, cancel, connSink, app);
      } catch (Exception primaryErr) {
        if (hasGhBrain && JarvisPrefs.dualBrainFailover(app) && (cancel == null || !cancel.cancelled())) {
          raw = DualBrainRouter.callSecondaryBrain(app, systemPrompt, userMsg.toString(), 10000, conn, connSink);
          usedSecondaryAsPrimary = true;
        } else {
          throw primaryErr;
        }
      }
    } else {
      raw = DualBrainRouter.callSecondaryBrain(app, systemPrompt, userMsg.toString(), 10000, conn, connSink);
      usedSecondaryAsPrimary = true;
    }

    String html = extractHtmlDocument(raw);
    String defect = CodeValidator.auditForRequest(specHint, html);

    // Dual-Brain Mixture-of-Agents (MoA) Layer 2:
    // If Secondary GitHub Models brain is connected & MoA is enabled, Brain #2 audits/upgrades Brain #1's HTML!
    boolean moaReady = hasGhBrain && !usedSecondaryAsPrimary && JarvisPrefs.dualBrainMoa(app);
    if (!defect.isEmpty() && (cancel == null || !cancel.cancelled())) {
      if (moaReady) {
        try {
          String moaHtml = DualBrainRouter.moaUpgradeHtml(app, specHint, userSpec, html, defect, conn, connSink);
          String moaDefect = CodeValidator.auditForRequest(specHint, moaHtml);
          if (moaDefect.isEmpty() || moaHtml.length() > html.length()) {
            html = moaHtml;
            defect = moaDefect;
          }
        } catch (Exception ignored) { }
      }
      if (!defect.isEmpty() && !key.isEmpty() && (cancel == null || !cancel.cancelled())) {
        String repairPrompt = "Your previous HTML failed Jarvis's Pre-Delivery Quality Gate:\n"
          + "DEFECT: " + defect + "\n\n"
          + "Original request: " + (userSpec == null ? "" : userSpec.trim()) + "\n\n"
          + "Previous HTML:\n" + (html.length() > 22000 ? html.substring(0, 22000) : html) + "\n\n"
          + "Rewrite and output ONLY the COMPLETE, FIXED, PLAYABLE HTML document starting with <!doctype html> and ending with </html>. Fix every defect completely with zero placeholders.";
        String repairedRaw = generateRaw(provider, key, model, systemPrompt, repairPrompt, conn, cancel, connSink, app);
        String repairedHtml = extractHtmlDocument(repairedRaw);
        String defect2 = CodeValidator.auditForRequest(specHint, repairedHtml);
        if (defect2.isEmpty() || repairedHtml.length() > html.length()) {
          html = repairedHtml;
        }
      }
    } else if (moaReady && CodeValidator.isGamePrompt(specHint) && html.length() < 9000 && (cancel == null || !cancel.cancelled())) {
      try {
        String moaHtml = DualBrainRouter.moaUpgradeHtml(app, specHint, userSpec, html, "", conn, connSink);
        if (CodeValidator.auditForRequest(specHint, moaHtml).isEmpty() && moaHtml.length() >= html.length()) {
          html = moaHtml;
        }
      } catch (Exception ignored) { }
    }

    if (html.isEmpty() || !html.toLowerCase(Locale.ROOT).contains("<")) {
      throw new GeminiAccess.Failure("EMPTY_HTML", 200, "Could not generate a complete HTML preview. Please retry.");
    }
    return html;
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
        sb.append("\n## CONCRETE 3D CAR RACING GAME BLUEPRINT (FOLLOW EXACTLY!)\n");
        sb.append("- Include `<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script>` (provides `window.THREE`). Do NOT use `RAPIER.init()` or `EffectComposer` — use standard `THREE.WebGLRenderer({ antialias: true })` with `ACESFilmicToneMapping`, `setPixelRatio(Math.min(devicePixelRatio, 1.75))`, bright sky background (`0x1e3a6e` or sunset `0x1b2a4e` with matching `THREE.Fog`), `HemisphereLight(0xe0f2fe, 0x334155, 1.35)` + strong `DirectionalLight(0xfff7ed, 2.0)` so the car and wheels are bright, vivid, and crystal clear!\n");
        sb.append("- MANDATORY `createCar(colorHex, isPlayer)` MULTI-PART CAR BUILDER (NEVER A SINGLE BOX!):\n");
        sb.append("  Build a `THREE.Group()` resting cleanly on `y = 0` containing:\n");
        sb.append("  a) Sculpted lower body chassis (`BoxGeometry(1.9, 0.46, 4.2)` at `y = 0.50`) + front bumper/hood slope (`BoxGeometry(1.82, 0.24, 1.2)` at `y = 0.62, z = -1.45`) + rear diffuser\n");
        sb.append("  b) Cabin / cockpit (`BoxGeometry(1.52, 0.44, 1.95)` at `y = 0.94, z = 0.15`) + glossy tinted front windshield & rear window meshes\n");
        sb.append("  c) **4 REAL VISIBLE ROTATING WHEELS** at `[-0.98, 0.36, -1.30]`, `[0.98, 0.36, -1.30]`, `[-0.98, 0.36, 1.30]`, `[0.98, 0.36, 1.30]` — each wheel is a `THREE.Group` holding a black rubber tire (`CylinderGeometry(0.36, 0.36, 0.28, 20)` rotated `rotation.z = Math.PI / 2`) AND a bright metallic silver alloy rim hub (`CylinderGeometry(0.22, 0.22, 0.30, 12)` rotated `rotation.z = Math.PI / 2`). Save all 4 wheels in `car.userData.wheels` and SPIN them every frame (`w.rotation.x -= speed * dt * 2.6`)!\n");
        sb.append("  d) 2 glowing white headlights (`emissive: 0xfff5cc`), 2 glowing red taillights (`emissive: 0xff1e2d`), side mirrors, and a raised GT rear spoiler wing on twin struts (for player car)!\n");
        sb.append("- HIGHWAY & SCENERY: Procedural Canvas asphalt texture road (`width = 13.5`, 3 lanes at `x = -3.6, 0, +3.6`), scrolling white dashed lane dividers, red-and-white racing curbs on both edges, green/urban roadside terrain, scrolling streetlights & stylized pine trees/buildings on both sides.\n");
        sb.append("- REAL RACING GAMEPLAY: Chase camera behind player `(player.x * 0.45, 3.8, 7.6)` looking at `(player.x * 0.35, 0.9, -12)`. Spawn oncoming/slower AI traffic cars (using the SAME `createCar()` so enemy cars ALSO have 4 spinning wheels & lights!) across the 3 lanes with fair spacing (never an impossible 3-lane wall!), collectible spinning golden turbo coins, Nitro Boost button (increases speed, widens camera FOV smoothly, adds glowing orange exhaust flame), near-miss bonus popups, smooth car body roll when steering, real AABB collision detection, live HUD (`SCORE`, `KM/H`, `NITRO %`, `BEST`), and big bottom touch controls (`◀ LEFT`, `⚡ NITRO`, `RIGHT ▶`).\n");
      } else {
        sb.append("\n## VISUAL & ENGINE GUIDELINES\n");
        sb.append("- Choose the best engine for the game: for 3D games (fighter jet, 3D platformer/Mario, 3D runner, space combat) use `<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script>` with bright Hemisphere + Directional lighting, rich multi-part sculpted `THREE.Group` models (e.g., jet with fuselage/swept wings/tail fins/cockpit/afterburner; hero with head/cap/eyes/torso/animated swinging arms & legs; NEVER plain single cubes!), and fast arcade physics. For 2D arcade/board/sports games (Cricket, Football, Snake, Chess, Ludo, Flappy, Tetris, Brick Breaker) use crisp HiDPI 2D `<canvas>` with gradients, shadows, animations, particles, and smart AI/difficulty scaling.\n");
        sb.append("- Do NOT include external image/audio URLs or unused heavy libraries (`RAPIER.init()`, `EffectComposer`) unless explicitly requested — prioritize guaranteed 60 FPS, zero runtime errors, and awesome gameplay feel!\n");
      }
      return sb.toString();
    }

    if (is3dStudio) {
      return "You are a Principal WebGL/Three.js Industrial 3D Designer. Output ONLY one complete, self-contained HTML5 document (`<!doctype html>...</html>`).\n"
        + "- Use `<script src=\"https://appassets.androidplatform.net/assets/canvas-three.js\"></script>` (`window.THREE`, `THREE.OrbitControls`, `THREE.RoomEnvironment`, `THREE.GLTFLoader`, `THREE.DRACOLoader`).\n"
        + "- NEVER build a single box or incomplete shell! Decompose the 3D subject into rich, symmetrical, multi-part `THREE.Group` assemblies resting flush on `y = 0` (e.g., a car MUST have 4 detailed wheels with tires, multi-spoke rims & red brake calipers, lower chassis, sculpted body, tinted glass canopy, interior seats/dashboard, LED headlights & taillights, diffuser & spoiler; a watch MUST have case, bezel, dial, hands, crown, glass crystal, strap).\n"
        + "- Lighting: `ACESFilmicToneMapping`, `PMREMGenerator` + `new THREE.RoomEnvironment()` IBL, bright 3-point lighting + shadow-catcher ground + toggleable scale grid.\n"
        + "- Controls: Smooth damped `OrbitControls`, camera presets (`Hero`, `Front`, `Side`, `Top`, `Reset`), Auto-Spin toggle, Exploded View slider (`0–100%`), Color Swatches + Finish (`Metallic`, `Matte`, `Chrome`), Raycaster Part Inspector tooltip, and 1-Click HD PNG Screenshot (`window.parent.postMessage({type:'jarvis-canvas-screenshot', dataUrl, filename}, '*')`).\n"
        + "- Zero external image URLs (use procedural Canvas textures), zero TODOs, clean resize handler, mobile-friendly collapsible glassmorphic HUD.";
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

  private static String generateRaw(String provider, String key, String model, String systemPrompt,
      String userPrompt, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink, Context app) throws Exception {
    if (GeminiAccess.PROVIDER_GEMINI.equals(provider)) {
      try {
        return callGemini(key, model, systemPrompt, userPrompt, conn, cancel, connSink);
      } catch (GeminiAccess.Failure f) {
        String fallback = JarvisPrefs.fallbackModel(app);
        if (!fallback.isEmpty() && !fallback.equals(model) && GeminiAccess.isProviderModelMatch(provider, fallback)
            && (f.status == 404 || f.status == 429 || f.status >= 500)) {
          return callGemini(key, fallback, systemPrompt, userPrompt, conn, cancel, connSink);
        }
        throw f;
      }
    }
    return callOpenAi(provider, key, model, systemPrompt, userPrompt, conn, cancel, connSink);
  }

  private static String callGemini(String key, String model, String systemPrompt, String userPrompt,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink) throws Exception {
    String low = model == null ? "" : model.toLowerCase(Locale.ROOT);
    boolean tryThinking = low.contains("flash") || low.contains("2.5") || low.contains("3.");
    try {
      return callGeminiOnce(key, model, systemPrompt, userPrompt, tryThinking ? 3072 : -1, conn, cancel, connSink);
    } catch (GeminiAccess.Failure f) {
      if (tryThinking && f.status == 400) {
        return callGeminiOnce(key, model, systemPrompt, userPrompt, -1, conn, cancel, connSink);
      }
      throw f;
    }
  }

  private static String callGeminiOnce(String key, String model, String systemPrompt, String userPrompt,
      int thinkingBudget, AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink) throws Exception {
    if (cancel != null && cancel.cancelled()) throw new InterruptedException("Task stopped");
    JSONObject genCfg = new JSONObject().put("maxOutputTokens", 16384).put("temperature", 0.35);
    if (thinkingBudget >= 0) genCfg.put("thinkingConfig", new JSONObject().put("thinkingBudget", thinkingBudget));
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
      connection.setReadTimeout(120000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("x-goog-api-key", key);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(request.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        String body = connection.getErrorStream() == null ? "" : readString(connection.getErrorStream(), 65536);
        throw GeminiAccess.failure(status, body);
      }
      String body = readString(connection.getInputStream(), 512000);
      JSONObject parsed = new JSONObject(body);
      JSONArray cands = parsed.optJSONArray("candidates");
      JSONObject cand = cands == null ? null : cands.optJSONObject(0);
      JSONObject content = cand == null ? null : cand.optJSONObject("content");
      JSONArray parts = content == null ? null : content.optJSONArray("parts");
      StringBuilder out = new StringBuilder();
      if (parts != null) {
        for (int i = 0; i < parts.length(); i++) {
          JSONObject p = parts.optJSONObject(i);
          if (p == null || p.optBoolean("thought", false)) continue;
          out.append(p.optString("text", ""));
        }
      }
      return out.toString();
    } finally {
      if (connection != null) connection.disconnect();
      if (connSink != null) connSink.connection(null);
    }
  }

  private static String callOpenAi(String provider, String key, String model, String systemPrompt, String userPrompt,
      AiAgent.Connections conn, CancelCheck cancel, ConnSink connSink) throws Exception {
    boolean isGroq = GeminiAccess.PROVIDER_GROQ.equals(provider);
    List<String> candidates = new java.util.ArrayList<>();
    candidates.add(model);
    if (isGroq) {
      for (String fb : GeminiAccess.groqFallbackCandidates(model)) {
        if (!candidates.contains(fb)) candidates.add(fb);
      }
    }
    GeminiAccess.Failure lastErr = null;
    for (String candidateModel : candidates) {
      if (cancel != null && cancel.cancelled()) throw new InterruptedException("Task stopped");
      try {
        return callOpenAiOnce(provider, key, candidateModel, systemPrompt, userPrompt, isGroq ? 8000 : 12000, conn, connSink);
      } catch (GeminiAccess.Failure f) {
        lastErr = f;
        if (!isGroq || !(f.status == 400 || f.status == 404 || f.status == 413 || f.status == 429 || f.status == 503)) {
          throw f;
        }
      }
    }
    if (lastErr != null) throw lastErr;
    throw new GeminiAccess.Failure("EMPTY_RESPONSE", 200, "Could not generate HTML.");
  }

  private static String callOpenAiOnce(String provider, String key, String model, String systemPrompt, String userPrompt,
      int maxTokens, AiAgent.Connections conn, ConnSink connSink) throws Exception {
    JSONArray messages = new JSONArray()
      .put(new JSONObject().put("role", "system").put("content", systemPrompt))
      .put(new JSONObject().put("role", "user").put("content", userPrompt));
    JSONObject request = new JSONObject()
      .put("model", model)
      .put("messages", messages)
      .put("stream", false)
      .put("temperature", 0.35)
      .put("max_tokens", maxTokens);
    HttpsURLConnection connection = null;
    try {
      String url = GeminiAccess.endpointForProvider(provider) + "/chat/completions";
      connection = conn.open(new URL(url));
      if (connSink != null) connSink.connection(connection);
      connection.setInstanceFollowRedirects(false);
      connection.setRequestMethod("POST");
      connection.setConnectTimeout(15000);
      connection.setReadTimeout(120000);
      connection.setDoOutput(true);
      connection.setRequestProperty("Content-Type", "application/json");
      connection.setRequestProperty("Accept", "application/json");
      connection.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
      connection.setRequestProperty("Authorization", "Bearer " + key);
      try (OutputStream out = connection.getOutputStream()) {
        out.write(request.toString().getBytes(StandardCharsets.UTF_8));
      }
      int status = connection.getResponseCode();
      if (status < 200 || status >= 300) {
        String body = connection.getErrorStream() == null ? "" : readString(connection.getErrorStream(), 65536);
        throw GeminiAccess.failure(provider, status, body);
      }
      String body = readString(connection.getInputStream(), 512000);
      JSONObject parsed = new JSONObject(body);
      JSONArray choices = parsed.optJSONArray("choices");
      JSONObject choice = choices == null ? null : choices.optJSONObject(0);
      JSONObject message = choice == null ? null : choice.optJSONObject("message");
      return message == null ? "" : message.optString("content", "");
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
