package com.myraa.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Intent routing + SEARCH/REPLACE patch application for edits to an
 * existing single-file HTML game/app.
 *
 * <p>Java mirror of src/mobile/studio/intent.ts and
 * src/mobile/studio/patch.ts — keep the pattern sets and application
 * rules in sync.
 *
 * <p>Why: while making/playing a game, any follow-up utterance used to
 * be treated as a fresh build request and the whole game was rebuilt.
 * Now casual talk classifies as "conversation" (game untouched), an
 * explicit change as "edit" (targeted patch, rest preserved), an
 * explicit new/another game as "new-build", and a broken game as "fix".
 *
 * <p>Patch block format:
 * <pre>
 * &lt;&lt;&lt;&lt;&lt;&lt;&lt; SEARCH
 * exact existing lines, copied verbatim
 * =======
 * replacement lines
 * &gt;&gt;&gt;&gt;&gt;&gt;&gt; REPLACE
 * </pre>
 * A block applies only on a unique match (exact first, then
 * whitespace-tolerant). Application is ALL-OR-NOTHING: if any block
 * fails, the original HTML is returned unchanged so a half-patched
 * game can never ship; the caller may fall back to a full rewrite.
 */
final class CodePatch {
  private CodePatch() {}

  static final String CONVERSATION = "conversation";
  static final String EDIT = "edit";
  static final String NEW_BUILD = "new-build";
  static final String FIX = "fix";

  // ---------------------------------------------------------------- intent

  // "don't change anything" / "বদলিও না" / "change koro na".
  private static final Pattern NEGATED_CHANGE = Pattern.compile(
    "(?iu)(\\b(don'?t|do not|never|no need to|not)\\b[^.?!]{0,24}\\b(change|touch|rebuild|modify|edit|alter)\\b"
      + "|\\b(change|rebuild|modify|edit)\\s+(koro|kor|kore)\\s+na\\b"
      + "|বদলিও\\s*না|পরিবর্তন\\s*(করো|কর)\\s*না|ছুঁয়ো\\s*না|হাত\\s*দিও\\s*না)");

  // Wh-questions ask for information ("how do I add friends?",
  // "কীভাবে speed বাড়াবো?"); polite imperatives ("can you add rain?")
  // are not matched and still classify as edit.
  private static final Pattern INFO_QUESTION = Pattern.compile(
    "(?iu)(^\\s*(how|why|what|when|where|who|whom|which|whose)\\b"
      + "|^\\s*(কীভাবে|কিভাবে|কেন|কী|কি|কখন|কোথায়|কে|কার|কেমন\\s+করে)"
      + "|কীভাবে|কিভাবে)");

  private static final Pattern[] FIX_PATTERNS = {
    Pattern.compile("(?iu)\\b(fix|repair|debug)\\b[^.?!]{0,40}\\b(error|bug|crash|glitch|it|this|the game|game)\\b"),
    Pattern.compile("(?iu)\\b(error|bug|crash(?:es|ed|ing)?|glitch|blank screen|black screen|white screen|not working|doesn'?t work|isn'?t working|stopped working)\\b"),
    Pattern.compile("(?iu)\\b(game|it|this|screen)\\s+(is\\s+|has\\s+|keeps\\s+)?(broken|not working|crashing|freezing|frozen|stuck|lagging)\\b"),
    Pattern.compile("এরর|বাগ|ক্র্যাশ|কাজ\\s*করছে\\s*না|কাজ\\s*করতেছে\\s*না|চলছে\\s*না|আটকে\\s*গেছে|ভেঙে\\s*গেছে|নষ্ট\\s*হয়ে\\s*গেছে|সাদা\\s*স্ক্রিন|কালো\\s*স্ক্রিন|হ্যাং\\s*হয়ে\\s*গেছে|ফ্রিজ\\s*হয়ে\\s*গেছে|ঠিক\\s*(করো|করে\\s*দাও|করে\\s*দে|কর)|মেরামত\\s*করো"),
    Pattern.compile("(?iu)(\\b(error|bug)\\b[^.?!]{0,24}\\b(thik|fix)\\b|\\bthik\\s+(koro|kore\\s*dao|kor)\\b|\\bkaj\\s+(korche|kortese|korchhe)\\s+na\\b|\\bcholche\\s+na\\b|\\bbhenge\\s+geche\\b|\\batke\\s+geche\\b)"),
  };

  private static final Pattern[] NEW_BUILD_PATTERNS = {
    Pattern.compile("(?iu)\\b(new|another|different|fresh|second)\\s+(\\w+\\s+){0,2}(game|app|website|web\\s*app|page|dashboard|calculator|tool|project)\\b"),
    Pattern.compile("(?iu)\\b(build|create|make|generate|design|develop|code)\\b[^.?!]{0,48}\\b(game|app|website|web\\s*app|webpage|landing\\s*page|dashboard|calculator|snake|tetris|chess|ludo|racing|platformer|shooter|puzzle|quiz|timer|clock|synth|beat\\s*maker)\\b"),
    Pattern.compile("(?iu)\\b(i\\s+want|give\\s+me|show\\s+me)\\b[^.?!]{0,32}\\b(game|app|website|dashboard|calculator)\\b"),
    Pattern.compile("(নতুন|আরেকটা|আরেকটি|অন্য\\s*একটা|অন্য\\s*একটি)\\s*(\\S+\\s*){0,2}(গেম|অ্যাপ|ওয়েবসাইট|ড্যাশবোর্ড|ক্যালকুলেটর)"),
    Pattern.compile("(গেম|অ্যাপ|ওয়েবসাইট|ওয়েব\\s*অ্যাপ|ড্যাশবোর্ড|ক্যালকুলেটর|রেসিং|স্নেক|দাবা|লুডো)[^.?!।]{0,32}(বানাও|বানিয়ে\\s*দাও|বানিয়ে\\s*দাও|তৈরি\\s*করো|বানাতে|বানা)"),
    Pattern.compile("(বানাও|বানিয়ে\\s*দাও|বানিয়ে\\s*দাও|তৈরি\\s*করো)[^.?!।]{0,32}(গেম|অ্যাপ|ওয়েবসাইট|ড্যাশবোর্ড|ক্যালকুলেটর)"),
    Pattern.compile("(একটা|একটি)\\s*(\\S+\\s*){0,3}(গেম|অ্যাপ|ওয়েবসাইট)\\s*(চাই|দাও|বানাও)"),
    Pattern.compile("(?iu)\\b(notun|arekta|arekti|onno\\s+ekta)\\s+(\\w+\\s+){0,2}(game|app|website)\\b"),
    Pattern.compile("(?iu)\\b(ekta|ekti)\\s+(\\w+\\s+){0,3}(game|app|website)\\s+(banao|baniye\\s*dao|toiri\\s*koro|chai|dao)\\b"),
    Pattern.compile("(?iu)\\b(game|app|website|snake|racing)\\s+(banao|baniye\\s*dao|baniye\\s*de|toiri\\s*koro)\\b"),
    Pattern.compile("(?iu)\\b(banao|baniye\\s*dao|toiri\\s*koro)\\b[^.?!]{0,32}\\b(game|app|website)\\b"),
  };

  private static final Pattern[] EDIT_PATTERNS = {
    Pattern.compile("(?iu)\\b(add|remove|delete|replace|swap|change\\s+(the|it|this|that|my)"
      + "|turn\\s+(the|it|this|that)\\b[^.?!]{0,24}\\b(red|blue|green|yellow|pink|purple|black|white|orange|golden|neon|night|day)"
      + "|make\\s+it\\s+(rain|snow|night|daytime|dark|bright)"
      + "|increase|decrease|reduce|raise|lower|speed\\s*up|slow\\s*down|turn\\s+(on|off)|enable|disable"
      + "|make\\s+(it|the|this|that)\\b[^.?!]{0,24}\\b(faster|slower|bigger|smaller|harder|easier|brighter|darker|louder|quieter|red|blue|green|yellow|pink|purple|black|white|orange|golden|neon))\\b"),
    Pattern.compile("(?iu)\\b(make|set)\\b[^.?!]{0,32}\\b(faster|slower|bigger|smaller|harder|easier|more|less)\\b"),
    Pattern.compile("(?iu)\\b(add|create|make)\\b[^.?!]{0,24}\\b(effect|feature|level|mode|button|sound|music|rain|snow|coins?|enemies|obstacles?)\\b"),
    Pattern.compile("(?iu)\\b(more|less|extra|double|half)\\s+(speed|coins?|enemies|traffic|levels?|lives|points?|rain|snow|stars?|obstacles?)\\b"),
    Pattern.compile("(?iu)\\b(colou?r|background|music|sound|speed|difficulty|controls?|button|score|level|rain|snow|night|day)\\b[^.?!]{0,24}\\b(change|add|remove|increase|decrease|faster|slower)\\b"),
    Pattern.compile("যোগ\\s*(করো|করে\\s*দাও|কর|দাও)|বদলাও|বদলে\\s*দাও|পরিবর্তন\\s*(করো|করে\\s*দাও)|সরাও|সরিয়ে\\s*দাও|মুছে\\s*(দাও|ফেলো)|হটাও|বাড়াও|বাড়াও|বাড়িয়ে\\s*দাও|কমাও|কমিয়ে\\s*দাও|দ্রুত\\s*(করো|করে\\s*দাও)|ধীরে\\s*(করো|করে\\s*দাও)|বড়\\s*(করো|করে\\s*দাও)|ছোট\\s*(করো|করে\\s*দাও)|রং\\s*(\\S+\\s*){0,2}(করো|করে\\s*দাও|বদলাও)|আরও\\s*(\\S+\\s*){0,2}(যোগ|দাও|বাড়াও)|আপডেট\\s*(করো|করে\\s*দাও)|আপগ্রেড\\s*(করো|করে\\s*দাও)"),
    Pattern.compile("(?iu)\\b(jog\\s+(koro|kore\\s*dao|dao)|bodlao|bodle\\s*dao|poriborton\\s+koro|sorao|soriye\\s*dao|muche\\s*dao|barao|bariye\\s*dao|komao|komiye\\s*dao|druto\\s+koro|dhire\\s+koro|boro\\s+koro|chhoto\\s+koro|rong\\s+(\\w+\\s+){0,2}(koro|bodlao)|update\\s+koro|upgrade\\s+koro)\\b"),
    Pattern.compile("(?iu)\\b(speed|colour|color|rong|background|music|sound)\\b[^.?!]{0,24}\\b(barao|komao|bodlao|change|increase|decrease|faster|slower)\\b"),
  };

  private static boolean anyMatch(Pattern[] patterns, String text) {
    for (Pattern p : patterns) if (p.matcher(text).find()) return true;
    return false;
  }

  /**
   * Classify one user utterance. Casual talk is the safe default while
   * a game is active; without a game only an explicit build request is
   * {@link #NEW_BUILD} and everything else is {@link #CONVERSATION}.
   */
  static String classifyIntent(String text, boolean gameActive) {
    String t = text == null ? "" : text.trim();
    if (t.isEmpty()) return CONVERSATION;
    if (NEGATED_CHANGE.matcher(t).find()) return CONVERSATION;
    boolean infoQuestion = INFO_QUESTION.matcher(t).find();
    if (!gameActive) {
      if (infoQuestion) return CONVERSATION;
      return anyMatch(NEW_BUILD_PATTERNS, t) ? NEW_BUILD : CONVERSATION;
    }
    // Internal prompts from the Canvas UI are unambiguous.
    if (t.startsWith("Fix the runtime JavaScript error in ")) return FIX;
    if (t.startsWith("Modify my existing Canvas project ")) return EDIT;
    if (infoQuestion) return CONVERSATION;
    if (anyMatch(FIX_PATTERNS, t)) return FIX;
    if (anyMatch(NEW_BUILD_PATTERNS, t)) return NEW_BUILD;
    if (anyMatch(EDIT_PATTERNS, t)) return EDIT;
    return CONVERSATION;
  }

  // ----------------------------------------------------------------- patch

  static final class Block {
    final String search;
    final String replace;
    Block(String search, String replace) { this.search = search; this.replace = replace; }
  }

  static final class Result {
    final boolean ok;
    /** Patched html when ok; the untouched original when not. */
    final String html;
    /** Blocks applied in the returned html (0 when not ok). */
    final int applied;
    /** "index:reason" entries, reason in empty-search|not-found|ambiguous. */
    final List<String> failed;
    Result(boolean ok, String html, int applied, List<String> failed) {
      this.ok = ok; this.html = html; this.applied = applied; this.failed = failed;
    }
  }

  private static final Pattern BLOCK_RE = Pattern.compile(
    "^<{7}[ \\t]*SEARCH[ \\t]*\\r?\\n(.*?)^={7}[ \\t]*\\r?\\n(.*?)^>{7}[ \\t]*REPLACE[ \\t]*$",
    Pattern.MULTILINE | Pattern.DOTALL);

  /** Parse every SEARCH/REPLACE block out of raw model output. */
  static List<Block> parsePatches(String raw) {
    List<Block> blocks = new ArrayList<>();
    if (raw == null || raw.isEmpty()) return blocks;
    Matcher m = BLOCK_RE.matcher(raw);
    while (m.find()) {
      blocks.add(new Block(stripOneNewline(m.group(1)), stripOneNewline(m.group(2))));
    }
    return blocks;
  }

  private static String stripOneNewline(String s) {
    String out = s.replace("\r\n", "\n");
    return out.endsWith("\n") ? out.substring(0, out.length() - 1) : out;
  }

  private static int countOccurrences(String haystack, String needle) {
    int count = 0;
    int from = 0;
    for (;;) {
      int i = haystack.indexOf(needle, from);
      if (i < 0) return count;
      count++;
      from = i + Math.max(1, needle.length());
    }
  }

  /**
   * Whitespace-tolerant matcher: same tokens, same order, any spacing.
   * Word tokens keep a boundary guard so {@code speed} never matches
   * inside {@code speedometer}.
   */
  private static Pattern whitespaceTolerantRe(String search) {
    // Word tokens plus single punctuation tokens, so spacing around
    // operators (`a=b` vs `a = b`) is tolerated too.
    List<String> tokenList = new ArrayList<>();
    Matcher tokenMatcher = Pattern.compile("[\\p{L}\\p{N}_$]+|[^\\s]").matcher(search);
    while (tokenMatcher.find()) tokenList.add(tokenMatcher.group());
    String[] tokens = tokenList.toArray(new String[0]);
    if (tokens.length == 0) return null;
    StringBuilder pattern = new StringBuilder();
    for (int i = 0; i < tokens.length; i++) {
      if (i > 0) {
        boolean prevEndsWord = isWordChar(tokens[i - 1].charAt(tokens[i - 1].length() - 1));
        boolean nextStartsWord = isWordChar(tokens[i].charAt(0));
        pattern.append(prevEndsWord && nextStartsWord ? "\\s+" : "\\s*");
      }
      pattern.append(Pattern.quote(tokens[i]));
    }
    String p = pattern.toString();
    if (isWordChar(tokens[0].charAt(0))) p = "(?<![\\w$])" + p;
    if (isWordChar(tokens[tokens.length - 1].charAt(tokens[tokens.length - 1].length() - 1))) {
      p = p + "(?![\\w$])";
    }
    return Pattern.compile(p);
  }

  private static boolean isWordChar(char c) {
    return Character.isLetterOrDigit(c) || c == '_' || c == '$';
  }

  /**
   * Apply patch blocks to {@code html}. All-or-nothing: later blocks
   * see earlier results, but any failure returns the original intact.
   */
  static Result applyPatches(String html, List<Block> patches) {
    String original = html == null ? "" : html;
    List<String> failed = new ArrayList<>();
    if (patches == null || patches.isEmpty()) {
      return new Result(false, original, 0, failed);
    }
    String work = original;
    for (int i = 0; i < patches.size(); i++) {
      Block block = patches.get(i);
      String search = block.search;
      if (search == null || search.trim().isEmpty()) {
        failed.add(i + ":empty-search");
        continue;
      }
      int exact = countOccurrences(work, search);
      if (exact == 1) {
        int at = work.indexOf(search);
        work = work.substring(0, at) + block.replace + work.substring(at + search.length());
        continue;
      }
      if (exact > 1) {
        failed.add(i + ":ambiguous");
        continue;
      }
      Pattern re = whitespaceTolerantRe(search);
      int matchStart = -1;
      int matchEnd = -1;
      int matches = 0;
      if (re != null) {
        Matcher m = re.matcher(work);
        while (m.find()) {
          matches++;
          if (matches == 1) { matchStart = m.start(); matchEnd = m.end(); }
          if (matches > 1) break;
        }
      }
      if (matches == 1) {
        work = work.substring(0, matchStart) + block.replace + work.substring(matchEnd);
      } else {
        failed.add(i + ":" + (matches == 0 ? "not-found" : "ambiguous"));
      }
    }
    if (!failed.isEmpty()) return new Result(false, original, 0, failed);
    return new Result(true, work, patches.size(), failed);
  }
}
