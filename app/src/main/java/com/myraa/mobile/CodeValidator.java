package com.myraa.mobile;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pre-delivery static code & HTML/3D-game auditor for Vishal Jarvis.
 * Catches truncated HTML tags, unbalanced JavaScript/Java/C++/JSON brackets inside <script> blocks,
 * unclosed code fences, and unfinished TODO stubs BEFORE opening Canvas Preview or sending code,
 * letting the agent self-repair automatically.
 */
final class CodeValidator {
  private static final Pattern INLINE_SCRIPT = Pattern.compile("(?is)<script([^>]*)>(.*?)</script>");
  private static final Pattern STUB_MARKER = Pattern.compile(
    "(?i)(//\\s*TODO\\b|/\\*\\s*TODO\\b|//\\s*\\.\\.\\.\\s*(?:rest|more|remaining|implement)|<!--\\s*TODO\\b)");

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
      return "HTML contains unfinished TODO/placeholder stub comments. Implement all logic completely so the app/game runs end-to-end.";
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
    }
    return "";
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
