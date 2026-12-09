package com.myraa.mobile;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pre-delivery static code & HTML/3D-game auditor for Vishal Jarvis.
 * Enforces the Principal Architect Engineering Mind Map before opening Canvas Preview or sending code:
 * - Branch 2.2: Catches unfinished TODO / placeholder stubs.
 * - Branch 6.1 & 6.2: Catches unsafe `document.write()` and hardcoded private API keys.
 * - Branch 7.2 & 7.3: Catches truncated HTML tags, unbalanced JS/Java/C++/JSON brackets,
 *   unclosed code fences, and mismatched static `document.getElementById(...)` wiring.
 */
final class CodeValidator {
  private static final Pattern INLINE_SCRIPT = Pattern.compile("(?is)<script([^>]*)>(.*?)</script>");
  private static final Pattern STUB_MARKER = Pattern.compile(
    "(?i)(//\\s*(?:TODO\\b|FIXME\\b|add\\s+logic\\s+here|implement\\b[^\\n]{0,40}\\bhere|your\\s+code\\s+here|placeholder\\b|coming\\s+soon\\b|\\.\\.\\.\\s*(?:rest|more|remaining|implement)|rest\\s+of\\s+(?:the\\s+)?code)|/\\*\\s*(?:TODO\\b|FIXME\\b|\\.\\.\\.\\s*(?:rest|more|remaining)|add\\s+logic\\s+here)|<!--\\s*(?:TODO\\b|\\.\\.\\.\\s*(?:rest|more)))");
  private static final Pattern HARDCODED_SECRET = Pattern.compile(
    "\\b(AIza[0-9A-Za-z_-]{35}|gsk_[0-9A-Za-z]{20,}|xai-[0-9A-Za-z_-]{20,}|sk-[A-Za-z0-9_-]{24,}|ghp_[A-Za-z0-9]{30,})\\b");
  private static final Pattern GET_EL_BY_ID = Pattern.compile(
    "\\bdocument\\.getElementById\\s*\\(\\s*(['\"])([A-Za-z][A-Za-z0-9_:-]{1,64})\\1\\s*\\)");
  private static final Pattern DOC_WRITE = Pattern.compile("\\bdocument\\.write(?:ln)?\\s*\\(");

  private CodeValidator() {}

  /**
   * Audits generated HTML or source code.
   * Returns empty string when valid, or an actionable diagnostic message explaining the exact defect.
   */
  static String audit(String kind, String language, String rawCode) {
    if (rawCode == null || rawCode.trim().isEmpty()) {
      return "Empty code payload. Provide the complete, working implementation.";
    }
    String code = rawCode.trim();
    if ("html".equalsIgnoreCase(kind)) {
      return auditHtml(code);
    }
    return auditSourceCode(code);
  }

  static String auditHtml(String html) {
    String low = html.toLowerCase(Locale.ROOT);
    if (html.length() < 40 && !low.contains("<")) {
      return "HTML preview looks incomplete (no HTML markup found). Provide a complete self-contained HTML5 document.";
    }
    int scriptOpens = countTagOpens(low, "script");
    int scriptCloses = countOccurrences(low, "</script>");
    if (scriptOpens > scriptCloses) {
      return "HTML appears truncated: found " + scriptOpens + " <script> tag(s) but only " + scriptCloses
        + " </script> closing tag(s). Output the complete closing </script> and </html> cleanly.";
    }
    int styleOpens = countTagOpens(low, "style");
    int styleCloses = countOccurrences(low, "</style>");
    if (styleOpens > styleCloses) {
      return "HTML appears truncated: unclosed <style> tag. Close </style> and provide the complete document.";
    }
    if (STUB_MARKER.matcher(html).find()) {
      return "HTML contains unfinished TODO/placeholder stub comments (Branch 2.2 violation). Implement all logic completely so the app/game runs end-to-end.";
    }
    if (HARDCODED_SECRET.matcher(html).find()) {
      return "Security violation (Branch 6.2): Do not hardcode private API keys or secrets in client HTML/JS. Use a masked local input field instead.";
    }
    Matcher scriptM = INLINE_SCRIPT.matcher(html);
    int blockIndex = 0;
    while (scriptM.find()) {
      String attrs = scriptM.group(1) == null ? "" : scriptM.group(1).toLowerCase(Locale.ROOT);
      String body = scriptM.group(2) == null ? "" : scriptM.group(2);
      if (attrs.contains("src=") && body.trim().isEmpty()) continue;
      if (attrs.contains("application/json") || attrs.contains("importmap")) continue;
      blockIndex++;
      String err = checkBracketBalance(body);
      if (!err.isEmpty()) {
        return "JavaScript syntax error in <script> block #" + blockIndex + ": " + err
          + ". Fix the syntax/truncation issue and call open_canvas again with the complete working HTML.";
      }
      String uncommented = stripJsComments(body);
      if (DOC_WRITE.matcher(uncommented).find()) {
        return "Unsafe DOM pattern in <script> block #" + blockIndex + ": avoid document.write(). Build DOM elements safely with createElement/textContent.";
      }
      String wiringErr = checkStaticIdWiring(html, uncommented);
      if (!wiringErr.isEmpty()) {
        return "Wiring audit failed (Branch 7.2) in <script> block #" + blockIndex + ": " + wiringErr
          + ". Verify every HTML id matches JavaScript references and re-open Canvas.";
      }
    }
    return "";
  }

  /** Verifies static `document.getElementById('foo')` calls match an existing id definition in markup or dynamic creation. */
  static String checkStaticIdWiring(String fullHtml, String uncommentedScript) {
    Matcher m = GET_EL_BY_ID.matcher(uncommentedScript);
    while (m.find()) {
      String id = m.group(2);
      if (id == null || id.isEmpty()) continue;
      if (!isIdDeclared(fullHtml, id)) {
        return "document.getElementById('" + id + "') references missing id=\"" + id + "\"";
      }
    }
    return "";
  }

  private static boolean isIdDeclared(String html, String id) {
    String q = Pattern.quote(id);
    if (html.contains("id=\"" + id + "\"") || html.contains("id='" + id + "'")
        || html.contains("id=\\\"" + id + "\\\"") || html.contains("id=\\'" + id + "\\'")) {
      return true;
    }
    return Pattern.compile(
      "(?:\\bid\\s*=\\s*['\"]?" + q + "(?:['\"\\s>]|$)|\\.id\\s*=\\s*['\"]" + q + "['\"]|setAttribute\\s*\\(\\s*['\"]id['\"]\\s*,\\s*['\"]" + q + "['\"]\\s*\\))")
      .matcher(html).find();
  }

  private static String stripJsComments(String js) {
    StringBuilder out = new StringBuilder(js.length());
    boolean inSingle = false, inDouble = false, inBacktick = false, inLine = false, inBlock = false;
    for (int i = 0; i < js.length(); i++) {
      char c = js.charAt(i);
      char next = i + 1 < js.length() ? js.charAt(i + 1) : '\0';
      if (inLine) {
        if (c == '\n') { inLine = false; out.append(c); }
        continue;
      }
      if (inBlock) {
        if (c == '*' && next == '/') { inBlock = false; i++; }
        continue;
      }
      if (inSingle) {
        out.append(c);
        if (c == '\\' && i + 1 < js.length()) { out.append(next); i++; continue; }
        if (c == '\'' || c == '\n') inSingle = false;
        continue;
      }
      if (inDouble) {
        out.append(c);
        if (c == '\\' && i + 1 < js.length()) { out.append(next); i++; continue; }
        if (c == '"' || c == '\n') inDouble = false;
        continue;
      }
      if (inBacktick) {
        out.append(c);
        if (c == '\\' && i + 1 < js.length()) { out.append(next); i++; continue; }
        if (c == '`') inBacktick = false;
        continue;
      }
      if (c == '/' && next == '/') { inLine = true; i++; continue; }
      if (c == '/' && next == '*') { inBlock = true; i++; continue; }
      if (c == '\'') inSingle = true;
      else if (c == '"') inDouble = true;
      else if (c == '`') inBacktick = true;
      out.append(c);
    }
    return out.toString();
  }

  private static final Pattern GAME_PROMPT = Pattern.compile(
    "(?iu)(\\b(game|racing|racer|drive|driving|shooter|fighter|jet|mario|platformer|runner|snake|arcade|cricket|football|soccer|chess|ludo|puzzle|tetris|flappy|breakout|brick|pong|space\\s+invader|zombie|battle|fight|car\\s+game|bike\\s+game)\\b|গেম|রেসিং|গাড়ির\\s*গেম|কার\\s*গেম|খেলা|गेम|रेसिंग)");
  private static final Pattern CAR_PROMPT = Pattern.compile(
    "(?iu)(\\b(car|racing|racer|hypercar|supercar|sports\\s*car|truck|jeep|taxi|f1|formula|drift|highway|driving|vehicle)\\b|কার|গাড়ি|গাড়ি|রেসিং|कार|गाड़ी)");

  static boolean isGamePrompt(String prompt) {
    return prompt != null && GAME_PROMPT.matcher(prompt).find();
  }

  static boolean isCarPrompt(String prompt) {
    return prompt != null && CAR_PROMPT.matcher(prompt).find();
  }

  /**
   * Full request-aware audit for generated HTML apps & games.
   * Enforces syntax/tags/secrets/ID-wiring PLUS semantic completeness:
   * - Playable games MUST have an animation loop, interactive touch/key controls, scoring/game-over/restart, and substantial code.
   * - 3D cars MUST have visible wheels/tires (CylinderGeometry/TorusGeometry/wheel meshes) and 3D car games MUST have a road/track & gameplay obstacles.
   */
  static String auditForRequest(String requestHint, String rawHtml) {
    String base = audit("html", "html", rawHtml);
    if (!base.isEmpty()) return base;
    String html = rawHtml == null ? "" : rawHtml.trim();
    String low = html.toLowerCase(Locale.ROOT);
    boolean isGame = isGamePrompt(requestHint);
    boolean isCar = isCarPrompt(requestHint);
    boolean usesThree = low.contains("three.") || low.contains("canvas-three");

    if (isGame) {
      if (html.length() < 2000) {
        return "Generated game is too short/incomplete (" + html.length() + " chars). Build a complete, playable game with full visuals, controls, scoring, and Game Over/Restart screens.";
      }
      boolean hasLoop = low.contains("requestanimationframe") || low.contains("setinterval");
      if (!hasLoop) {
        return "Game is missing a real-time game loop (requestAnimationFrame). Implement a smooth 60fps clamped-dt game loop.";
      }
      boolean hasControls = low.contains("pointerdown") || low.contains("touchstart") || low.contains("keydown")
        || low.contains("mousedown") || low.contains("onclick") || low.contains("addeventlistener");
      if (!hasControls) {
        return "Game is missing player controls. Wire responsive mobile touch buttons (pointerdown/touchstart) AND desktop keyboard controls.";
      }
      boolean hasMechanics = (low.contains("score") || low.contains("point") || low.contains("lap") || low.contains("win") || low.contains("level"))
        && (low.contains("gameover") || low.contains("game over") || low.contains("restart") || low.contains("reset") || low.contains("retry") || low.contains("play again"));
      if (!hasMechanics) {
        return "Game lacks real gameplay loop mechanics (score/progress + collision/Game Over + Restart button). Add complete playable game rules, HUD, and Start/Game Over screens.";
      }
    }

    if (isCar && usesThree) {
      boolean hasWheels = low.contains("cylindergeometry") || low.contains("torusgeometry")
        || low.contains("wheel") || low.contains("tire") || low.contains("tyre");
      if (!hasWheels) {
        return "3D car is missing wheels! Build a complete multi-part car THREE.Group with 4 visible rotating wheels (CylinderGeometry rotated rotation.z = Math.PI/2 at all 4 corners), chassis, cabin, windshield, headlights, and taillights resting on y = 0.";
      }
      if (isGame) {
        boolean hasRoad = low.contains("road") || low.contains("track") || low.contains("lane")
          || low.contains("asphalt") || low.contains("highway") || low.contains("ground");
        if (!hasRoad) {
          return "3D car racing game is missing a visible road/track environment. Add a wide multi-lane road with scrolling lane markings, curbs, roadside scenery, oncoming traffic cars, and collectible coins.";
        }
      }
    }
    return "";
  }

  /** Computes a 0-100 Engineering Mind Map compliance score across Branches 1-7 for HTML apps. */
  static int auditEngineeringScore(String html) {
    if (html == null || html.trim().isEmpty()) return 0;
    if (!auditHtml(html).isEmpty()) return 0;
    int score = 0;
    // Branch 1: Centralized CONFIG & State
    if (Pattern.compile("\\b(?:CONFIG|STATE|state)\\b").matcher(html).find()) score += 15;
    // Branch 2: Zero placeholders (already passed auditHtml)
    score += 15;
    // Branch 3: Defensive error handling / try-catch
    if (html.contains("try") && html.contains("catch")) score += 15;
    // Branch 4: Design tokens (:root CSS variables) & accessibility (aria-label)
    if (html.contains(":root") && html.contains("--")) score += 10;
    if (html.contains("aria-label") || html.contains("role=")) score += 5;
    // Branch 5: Responsive / 60fps / resize handling
    if (html.contains("resize") || html.contains("requestAnimationFrame") || html.contains("@media")) score += 15;
    // Branch 6: Safe text rendering & zero secrets (secrets already checked)
    if (html.contains("textContent") || !html.contains(".innerHTML")) score += 15;
    // Branch 7: Passed syntax, tag balance & id wiring checks
    score += 10;
    return Math.min(100, score);
  }

  static String auditSourceCode(String text) {
    int fenceCount = countOccurrences(text, "```");
    if (fenceCount % 2 != 0) {
      return "Unclosed markdown code fence (```). Complete the code block cleanly.";
    }
    String sample = text;
    if (fenceCount >= 2) {
      StringBuilder extracted = new StringBuilder();
      int start = 0;
      while (true) {
        int open = text.indexOf("```", start);
        if (open < 0) break;
        int lineEnd = text.indexOf('\n', open + 3);
        int close = text.indexOf("```", open + 3);
        if (close < 0) return "Unclosed markdown code fence.";
        int bodyStart = (lineEnd >= 0 && lineEnd < close) ? lineEnd + 1 : open + 3;
        extracted.append(text, bodyStart, close).append('\n');
        start = close + 3;
      }
      sample = extracted.toString();
    } else if (!looksLikeCode(text)) {
      return "";
    }
    return checkBracketBalance(sample);
  }

  private static boolean looksLikeCode(String code) {
    return code.contains("{") || code.contains("def ") || code.contains("function ")
      || code.contains("class ") || code.contains("import ") || code.contains("#include")
      || code.contains("<html") || code.contains("SELECT ");
  }

  /**
   * Tracks `{}`, `()`, `[]` balance while respecting `'...'`, `"..."`, template literals `` `...` ``,
   * `//` line comments, and `/* ... *\/` block comments.
   */
  static String checkBracketBalance(String code) {
    int curly = 0, paren = 0, square = 0;
    int line = 1;
    boolean inSingle = false, inDouble = false, inBacktick = false, inLineComment = false, inBlockComment = false;
    for (int i = 0; i < code.length(); i++) {
      char c = code.charAt(i);
      char next = i + 1 < code.length() ? code.charAt(i + 1) : '\0';
      if (c == '\n') line++;
      if (inLineComment) {
        if (c == '\n') inLineComment = false;
        continue;
      }
      if (inBlockComment) {
        if (c == '*' && next == '/') { inBlockComment = false; i++; }
        continue;
      }
      if (inSingle) {
        if (c == '\\') { i++; continue; }
        if (c == '\'' || c == '\n') inSingle = false;
        continue;
      }
      if (inDouble) {
        if (c == '\\') { i++; continue; }
        if (c == '"' || c == '\n') inDouble = false;
        continue;
      }
      if (inBacktick) {
        if (c == '\\') { i++; continue; }
        if (c == '`') inBacktick = false;
        continue;
      }
      if (c == '/' && next == '/') { inLineComment = true; i++; continue; }
      if (c == '/' && next == '*') { inBlockComment = true; i++; continue; }
      if (c == '\'') { inSingle = true; continue; }
      if (c == '"') { inDouble = true; continue; }
      if (c == '`') { inBacktick = true; continue; }

      if (c == '{') curly++;
      else if (c == '}') {
        curly--;
        if (curly < 0) return "Unexpected closing '}' near line " + line;
      } else if (c == '(') paren++;
      else if (c == ')') {
        paren--;
        if (paren < 0) return "Unexpected closing ')' near line " + line;
      } else if (c == '[') square++;
      else if (c == ']') {
        square--;
        if (square < 0) return "Unexpected closing ']' near line " + line;
      }
    }
    if (inBacktick) return "Unclosed template string (`)";
    if (curly != 0) return "Unclosed '{' (" + curly + " missing '}')";
    if (paren != 0) return "Unclosed '(' (" + paren + " missing ')')";
    if (square != 0) return "Unclosed '[' (" + square + " missing ']')";
    return "";
  }

  private static int countTagOpens(String lowerHtml, String tag) {
    Matcher m = Pattern.compile("<" + tag + "(?:\\s|>)").matcher(lowerHtml);
    int n = 0;
    while (m.find()) n++;
    return n;
  }

  private static int countOccurrences(String haystack, String needle) {
    int count = 0, pos = 0;
    while ((pos = haystack.indexOf(needle, pos)) != -1) {
      count++;
      pos += needle.length();
    }
    return count;
  }
}
