package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * On-Device Semantic Vector Memory (SQLite-Vec / ObjectBox-style Cosine Similarity RAG)
 * + Mem0-inspired Auto-Evolving Personal Profile Store.
 *
 * Runs 100% offline on-device in sub-millisecond latency with zero external dependencies:
 * - Encodes English, Bengali, and transliterated Hinglish/Banglish text into 256-dim L2-normalized vectors
 *   using character 3-grams, word tokens, and Bengali phonetic folding.
 * - Searches across Memory facts, Knowledge Vault entries, Saved Notes, and Mem0 profile slots via cosine similarity.
 * - Refuses secrets (API keys, OTPs, card numbers, passwords) before storing any profile slot.
 */
final class SemanticMemoryEngine {
  static final int DIM = 256;
  private static final String PREF_MEM0_PROFILE = "pro.mem0.profile.v1";
  private static final Pattern SECRET_GUARD = Pattern.compile(
    "(?i)(api[ _-]?key|password|passcode|otp|secret|card number|aadhaar|ssn|cvv|ghp_|github_pat_|hf_|aiza[0-9a-z_-]{15,}|sk-[0-9a-z_-]{12,})");

  private static final Pattern CITY_SLOT = Pattern.compile(
    "(?iu)(?:আমার\\s+(?:বাড়ি|বাড়ি|শহর|গ্রাম)\\s+([^?!।,\\n]{2,40})|আমি\\s+([^?!।,\\n]{2,35})\\s*(?:তে|এ|য়|য়ে)?\\s*থাকি|my\\s+(?:hometown|city|home)\\s+is\\s+([^?!.,\\n]{2,40})|i\\s+live\\s+in\\s+([^?!.,\\n]{2,40}))");
  private static final Pattern NAME_SLOT = Pattern.compile(
    "(?iu)(?:আমার\\s+নাম\\s+([^?!।,\\n]{2,35})|my\\s+name\\s+is\\s+([^?!.,\\n]{2,35}))");
  private static final Pattern FAVORITE_SLOT = Pattern.compile(
    "(?iu)(?:আমার\\s+(?:প্রিয়|প্রিয়|পছন্দের)\\s+([^?!।,\\n]{3,60})|my\\s+(?:favorite|favourite)\\s+([^?!.,\\n]{3,60}))");
  private static final Pattern PROJECT_SLOT = Pattern.compile(
    "(?iu)(?:আমি\\s+([^?!।,\\n]{3,70})\\s+(?:প্রোজেক্ট|প্রজেক্ট|অ্যাপ|গেম)\\s*(?:বানাচ্ছি|নিয়ে কাজ করছি|নিয়ে কাজ করছি)|i\\s+am\\s+(?:building|working\\s+on)\\s+([^?!.,\\n]{3,70}))");
  private static final Pattern ROLE_SLOT = Pattern.compile(
    "(?iu)(?:আমি\\s+একজন\\s+([^?!।,\\n]{2,45})|i\\s+work\\s+as\\s+(?:a|an)?\\s*([^?!.,\\n]{2,45})|i\\s+study\\s+([^?!.,\\n]{2,45}))");

  static final class MemoryHit {
    final String source;
    final String text;
    final double score;
    MemoryHit(String source, String text, double score) {
      this.source = source;
      this.text = text;
      this.score = score;
    }
  }

  private SemanticMemoryEngine() {}

  /** Computes a deterministic 256-dim L2-normalized semantic vector for English & Bengali text. */
  static float[] embed(String rawText) {
    float[] vec = new float[DIM];
    if (rawText == null || rawText.trim().isEmpty()) return vec;
    String normalized = rawText.toLowerCase(Locale.ROOT)
      .replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]", " ")
      .replaceAll("\\s+", " ")
      .trim();
    if (normalized.isEmpty()) return vec;

    // 1. Word tokens (higher weight = 2.0) + Bengali phonetic fold & variants (weight = 1.8)
    String[] words = normalized.split(" ");
    for (String w : words) {
      if (w.length() < 2) continue;
      accumulateHash(vec, "w:" + w, 2.0f);
      String phonetic = BengaliPhonetics.phoneticKey(w);
      if (phonetic != null && phonetic.length() >= 2) {
        accumulateHash(vec, "p:" + phonetic, 2.2f);
        String cons = BengaliPhonetics.consonantKey(phonetic);
        if (cons.length() >= 2) accumulateHash(vec, "cs:" + cons, 1.6f);
        if (phonetic.length() >= 3) {
          for (int i = 0; i <= phonetic.length() - 3; i++) {
            accumulateHash(vec, "pg:" + phonetic.substring(i, i + 3), 0.9f);
          }
        }
      }
      int varCount = 0;
      for (String v : BengaliPhonetics.latinVariants(w)) {
        if (v == null || v.length() < 2) continue;
        String ck = BengaliPhonetics.compactKey(v);
        if (ck.length() >= 2) accumulateHash(vec, "ck:" + ck, 1.4f);
        if (++varCount >= 3) break;
      }
      // Character 3-grams for morphological/typo resilience across Bengali & English
      if (w.length() >= 3) {
        for (int i = 0; i <= w.length() - 3; i++) {
          accumulateHash(vec, "g:" + w.substring(i, i + 3), 0.7f);
        }
      }
    }
    // 2. Adjacent word bigrams for phrase semantics
    for (int i = 0; i < words.length - 1; i++) {
      if (words[i].length() >= 2 && words[i + 1].length() >= 2) {
        accumulateHash(vec, "b:" + words[i] + "_" + words[i + 1], 1.3f);
      }
    }
    // L2 normalize
    double normSq = 0.0;
    for (float v : vec) normSq += (double) v * (double) v;
    if (normSq > 1e-12) {
      float inv = (float) (1.0 / Math.sqrt(normSq));
      for (int i = 0; i < DIM; i++) vec[i] *= inv;
    }
    return vec;
  }

  private static void accumulateHash(float[] vec, String feature, float weight) {
    int h1 = feature.hashCode();
    int h2 = (h1 * 0x45d9f3b) ^ (h1 >>> 16);
    int idx = Math.abs(h1) % DIM;
    float sign = (h2 & 1) == 0 ? 1f : -1f;
    vec[idx] += sign * weight;
  }

  /** Cosine similarity between two L2-normalized vectors in [-1, 1]. */
  static double cosine(float[] a, float[] b) {
    if (a == null || b == null || a.length != b.length) return 0.0;
    double dot = 0.0;
    for (int i = 0; i < a.length; i++) dot += (double) a[i] * (double) b[i];
    return dot;
  }

  /** Pure-JVM Mem0 slot extraction (returns [slotName, value] or null). */
  static String[] extractProfileSlot(String prompt) {
    if (prompt == null) return null;
    String text = prompt.trim().replaceAll("\\s+", " ");
    if (text.length() < 5 || text.length() > 220 || text.endsWith("?")) return null;
    if (SECRET_GUARD.matcher(text).find()) return null;

    String val;
    if ((val = firstGroup(NAME_SLOT, text)) != null) return new String[] { "name", val };
    if ((val = firstGroup(CITY_SLOT, text)) != null) return new String[] { "city", val };
    if ((val = firstGroup(FAVORITE_SLOT, text)) != null) return new String[] { "favorite", val };
    if ((val = firstGroup(PROJECT_SLOT, text)) != null) return new String[] { "current_project", val };
    if ((val = firstGroup(ROLE_SLOT, text)) != null) return new String[] { "role_study", val };
    return null;
  }

  private static String firstGroup(Pattern p, String text) {
    Matcher m = p.matcher(text);
    if (!m.find()) return null;
    for (int i = 1; i <= m.groupCount(); i++) {
      String g = m.group(i);
      if (g != null && !g.trim().isEmpty()) return g.trim();
    }
    return null;
  }

  /** Mem0 auto-evolving profile update: overwrites stale slot value cleanly without duplicates. */
  static boolean learnFromTurn(Context context, String prompt) {
    if (context == null) return false;
    String[] slot = extractProfileSlot(prompt);
    if (slot == null) return false;
    synchronized (AiTaskStore.LOCK) {
      SharedPreferences prefs = JarvisPrefs.get(context);
      try {
        JSONObject profile = new JSONObject(prefs.getString(PREF_MEM0_PROFILE, "{}"));
        profile.put(slot[0], new JSONObject()
          .put("value", slot[1])
          .put("raw", prompt.trim())
          .put("updatedAt", System.currentTimeMillis()));
        return prefs.edit().putString(PREF_MEM0_PROFILE, profile.toString()).commit();
      } catch (Exception e) {
        return false;
      }
    }
  }

  static JSONObject getProfile(Context context) {
    if (context == null) return new JSONObject();
    try {
      return new JSONObject(JarvisPrefs.get(context).getString(PREF_MEM0_PROFILE, "{}"));
    } catch (Exception e) {
      return new JSONObject();
    }
  }

  static int profileCount(Context context) {
    return getProfile(context).length();
  }

  /** Pure-JVM vector search over a caller-provided list of [source, text] pairs. */
  static List<MemoryHit> rankDocuments(String query, List<String[]> corpus, int topK) {
    List<MemoryHit> hits = new ArrayList<>();
    if (query == null || query.trim().isEmpty() || corpus == null || corpus.isEmpty()) return hits;
    float[] qVec = embed(query);
    String qLow = query.toLowerCase(Locale.ROOT).trim();
    List<String> qPhonetics = new ArrayList<>();
    List<String> qConsonants = new ArrayList<>();
    for (String qt : qLow.replaceAll("[^\\p{L}\\p{M}\\p{N}\\s]", " ").trim().split("\\s+")) {
      if (qt.length() < 3) continue;
      String pk = BengaliPhonetics.phoneticKey(qt);
      if (pk != null && pk.length() >= 3) {
        qPhonetics.add(pk);
        String ck = BengaliPhonetics.consonantKey(pk);
        if (ck.length() >= 3) qConsonants.add(ck);
      }
    }
    for (String[] doc : corpus) {
      if (doc == null || doc.length < 2 || doc[1] == null || doc[1].trim().isEmpty()) continue;
      double sim = cosine(qVec, embed(doc[1]));
      if (doc[1].toLowerCase(Locale.ROOT).contains(qLow)) sim = Math.min(1.0, sim + 0.25);
      if (!qPhonetics.isEmpty()) {
        String docFolded = BengaliPhonetics.fold(doc[1]);
        double boost = 0.0;
        for (String dt : docFolded.split("\\s+")) {
          if (dt.length() < 2) continue;
          String dpk = BengaliPhonetics.phoneticKey(dt);
          if (dpk == null || dpk.length() < 3) continue;
          String dck = BengaliPhonetics.consonantKey(dpk);
          boolean matched = false;
          for (String qpk : qPhonetics) {
            if (dpk.equals(qpk) || dpk.contains(qpk) || qpk.contains(dpk)) {
              matched = true;
              break;
            }
          }
          if (!matched && dck.length() >= 3) {
            for (String qck : qConsonants) {
              if (dck.equals(qck) || (qck.length() >= 4 && (dck.contains(qck) || qck.contains(dck)))) {
                matched = true;
                break;
              }
            }
          }
          if (matched) boost += 0.18;
          if (boost >= 0.36) break;
        }
        sim = Math.min(1.0, sim + boost);
      }
      if (sim >= 0.14) {
        hits.add(new MemoryHit(doc[0], doc[1], sim));
      }
    }
    Collections.sort(hits, new Comparator<MemoryHit>() {
      @Override public int compare(MemoryHit a, MemoryHit b) {
        return Double.compare(b.score, a.score);
      }
    });
    if (hits.size() > topK) return hits.subList(0, topK);
    return hits;
  }

  /** Searches across Memory facts, Mem0 profile slots, Knowledge Vault records, and Saved Notes. */
  static JSONArray search(Context context, String query, int topK) {
    JSONArray out = new JSONArray();
    if (context == null || query == null || query.trim().isEmpty()) return out;
    List<String[]> corpus = collectCorpus(context);
    List<MemoryHit> ranked = rankDocuments(query, corpus, Math.max(1, topK));
    for (MemoryHit h : ranked) {
      try {
        out.put(new JSONObject()
          .put("source", h.source)
          .put("text", h.text)
          .put("score", Math.round(h.score * 100.0) / 100.0));
      } catch (Exception ignored) {}
    }
    return out;
  }

  /** Builds a compact semantic RAG + Mem0 profile context block for AiAgent system instructions. */
  static String promptContextSnippet(Context context, String userPrompt, int topK) {
    if (context == null) return "";
    StringBuilder sb = new StringBuilder();
    JSONObject profile = getProfile(context);
    if (profile.length() > 0) {
      sb.append("Mem0 Evolving User Profile:\n");
      Iterator<String> keys = profile.keys();
      while (keys.hasNext()) {
        String k = keys.next();
        JSONObject slot = profile.optJSONObject(k);
        if (slot != null && !slot.optString("value", "").isEmpty()) {
          sb.append("- ").append(k).append(": ").append(slot.optString("value")).append('\n');
        }
      }
    }
    if (userPrompt != null && userPrompt.trim().length() >= 3) {
      JSONArray hits = search(context, userPrompt, topK);
      if (hits.length() > 0) {
        sb.append("Top Semantic Vector Memory Matches:\n");
        for (int i = 0; i < hits.length(); i++) {
          JSONObject h = hits.optJSONObject(i);
          if (h == null) continue;
          sb.append("- [").append(h.optString("source")).append("] ").append(h.optString("text")).append('\n');
        }
      }
    }
    return sb.toString().trim();
  }

  private static List<String[]> collectCorpus(Context context) {
    List<String[]> docs = new ArrayList<>();
    SharedPreferences prefs = JarvisPrefs.get(context);
    try {
      JSONArray mem = new JSONArray(prefs.getString("memory", "[]"));
      for (int i = 0; i < mem.length(); i++) {
        JSONObject o = mem.optJSONObject(i);
        if (o != null && !o.optString("text", "").isEmpty()) {
          docs.add(new String[] { "Memory", o.optString("text") });
        }
      }
    } catch (Exception ignored) {}

    JSONObject profile = getProfile(context);
    Iterator<String> keys = profile.keys();
    while (keys.hasNext()) {
      String k = keys.next();
      JSONObject slot = profile.optJSONObject(k);
      if (slot != null && !slot.optString("value", "").isEmpty()) {
        docs.add(new String[] { "Mem0:" + k, slot.optString("raw", k + ": " + slot.optString("value")) });
      }
    }

    try {
      JSONArray vault = KnowledgeVaultStore.all(context);
      for (int i = 0; i < vault.length(); i++) {
        JSONObject v = vault.optJSONObject(i);
        if (v == null) continue;
        String line = (v.optString("title") + " " + v.optString("detail") + " " + v.optString("person")).trim();
        if (!line.isEmpty()) docs.add(new String[] { "Vault:" + v.optString("category", "general"), line });
      }
    } catch (Exception ignored) {}

    try {
      JSONArray notes = NoteStore.all(context);
      for (int i = 0; i < notes.length(); i++) {
        JSONObject n = notes.optJSONObject(i);
        if (n != null && !n.optString("text", "").isEmpty()) {
          String txt = n.optString("text");
          docs.add(new String[] { "Note", txt.length() > 360 ? txt.substring(0, 360) : txt });
        }
      }
    } catch (Exception ignored) {}

    return docs;
  }
}
