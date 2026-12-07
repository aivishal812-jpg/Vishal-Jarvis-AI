package com.myraa.mobile;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Super-Memory & Personal Knowledge Vault ("Total Recall Brain").
 * Stores up to 500 structured personal records across finance, study, people, promises, dates,
 * preferences and general knowledge—with instant Bengali/English phonetic recall and automatic
 * financial tallying (lent, borrowed, spent, received).
 */
final class KnowledgeVaultStore {
  static final String KEY = "pro.knowledge_vault";
  static final int MAX_RECORDS = 500;
  static final int MAX_DETAIL = 2000;

  private static final Set<String> VALID_CATEGORIES = new HashSet<>(Arrays.asList(
    "finance", "study", "people", "promises", "dates", "preferences", "general"));

  private static final Pattern SECRET_PATTERN = Pattern.compile(
    "(?i)(AIza[0-9A-Za-z_-]{20,}|gsk_[0-9A-Za-z]{16,}|xai-[0-9A-Za-z]{16,}|sk-[0-9A-Za-z]{16,}|\\b\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}[\\s-]?\\d{4}\\b|\\b(?:cvv|pin|otp|password|passcode)\\s*[:=]?\\s*\\d{3,8}\\b)");

  static boolean looksSecret(String text) {
    if (text == null || text.isEmpty()) return false;
    return SECRET_PATTERN.matcher(text).find() || JarvisNotificationListener.looksSecret(text);
  }

  static String normalizeCategory(String raw) {
    if (raw == null) return "general";
    String c = raw.trim().toLowerCase(Locale.ROOT);
    if (VALID_CATEGORIES.contains(c)) return c;
    if (c.contains("money") || c.contains("expense") || c.contains("loan") || c.contains("lent") || c.contains("borrow") || c.contains("টাকা") || c.contains("ধার") || c.contains("খরচ")) return "finance";
    if (c.contains("exam") || c.contains("chapter") || c.contains("subject") || c.contains("physics") || c.contains("math") || c.contains("পড়া") || c.contains("চ্যাপ্টার")) return "study";
    if (c.contains("friend") || c.contains("family") || c.contains("person") || c.contains("contact") || c.contains("বন্ধু") || c.contains("মানুষ")) return "people";
    if (c.contains("promise") || c.contains("todo") || c.contains("task") || c.contains("commit") || c.contains("কথা দিয়েছি") || c.contains("বাকি")) return "promises";
    if (c.contains("birthday") || c.contains("date") || c.contains("anniversary") || c.contains("জন্মদিন") || c.contains("তারিখ")) return "dates";
    if (c.contains("pref") || c.contains("like") || c.contains("habit") || c.contains("পছন্দ")) return "preferences";
    return "general";
  }

  static synchronized JSONArray all(Context c) {
    try {
      return new JSONArray(JarvisPrefs.get(c).getString(KEY, "[]"));
    } catch (JSONException e) {
      return new JSONArray();
    }
  }

  static synchronized JSONObject save(Context c, JSONObject args) throws JSONException {
    String title = args.optString("title", "").trim();
    String detail = args.optString("detail", args.optString("text", "")).trim();
    if (title.isEmpty() && detail.isEmpty()) {
      throw new IllegalArgumentException("ভল্টে কী সেভ করতে হবে বলো।");
    }
    if (title.isEmpty()) title = detail.length() > 80 ? detail.substring(0, 80) : detail;
    if (detail.length() > MAX_DETAIL) detail = detail.substring(0, MAX_DETAIL);

    String person = args.optString("person", args.optString("recipient", "")).trim();
    String category = normalizeCategory(args.optString("category", inferCategory(title + " " + detail, args.has("amount"))));
    String direction = args.optString("direction", "").trim().toLowerCase(Locale.ROOT);
    if (!Arrays.asList("lent", "borrowed", "spent", "received", "").contains(direction)) direction = "";
    String status = args.optString("status", "open").trim().toLowerCase(Locale.ROOT);
    if (!Arrays.asList("open", "done", "settled").contains(status)) status = "open";
    String tags = args.optString("tags", "").trim();
    double amount = args.has("amount") ? args.optDouble("amount", Double.NaN) : Double.NaN;

    String combined = title + " " + detail + " " + person + " " + tags;
    if (looksSecret(combined)) {
      throw new IllegalArgumentException("নিরাপত্তার জন্য পাসওয়ার্ড, OTP, কার্ড নম্বর বা API key ভল্টে সেভ করা হয় না।");
    }

    JSONArray list = all(c);
    JSONArray next = new JSONArray();
    int start = Math.max(0, list.length() - (MAX_RECORDS - 1));
    for (int i = start; i < list.length(); i++) next.put(list.get(i));

    JSONObject rec = new JSONObject();
    rec.put("id", "v-" + UUID.randomUUID().toString().substring(0, 7));
    rec.put("category", category);
    rec.put("title", title);
    rec.put("detail", detail);
    if (!person.isEmpty()) rec.put("person", person);
    if (!Double.isNaN(amount) && amount >= 0 && amount < 1e12) rec.put("amount", amount);
    if (!direction.isEmpty()) rec.put("direction", direction);
    rec.put("status", status);
    if (!tags.isEmpty()) rec.put("tags", tags);
    rec.put("at", System.currentTimeMillis());

    next.put(rec);
    JarvisPrefs.get(c).edit().putString(KEY, next.toString()).apply();
    return rec;
  }

  static String inferCategory(String text, boolean hasAmount) {
    if (hasAmount) return "finance";
    String low = text == null ? "" : text.toLowerCase(Locale.ROOT);
    if (low.matches(".*(?:₹|rs\\.?|টাকা|ধার|খরচ|lent|borrowed|paid|expense|spent|emi|bill).*")) return "finance";
    if (low.matches(".*(?:chapter|physics|chemistry|math|syllabus|exam|revision|চ্যাপ্টার|পড়া|পরীক্ষা|রিভিশন|ফিজিক্স).*")) return "study";
    if (low.matches(".*(?:promise|deliver|call back|submit|বাকি আছে|কথা দিয়েছি|করতে হবে).*")) return "promises";
    if (low.matches(".*(?:birthday|anniversary|জন্মদিন|তারিখ).*")) return "dates";
    return "general";
  }

  private static boolean matchesCrossScript(String haystack, String needle) {
    if (needle == null || needle.isEmpty()) return true;
    if (haystack == null || haystack.isEmpty()) return false;
    String hayLow = haystack.toLowerCase(Locale.ROOT);
    String needleLow = needle.toLowerCase(Locale.ROOT);
    if (hayLow.contains(needleLow)) return true;

    String needleKey = BengaliPhonetics.phoneticKey(needleLow);
    String hayKey = BengaliPhonetics.phoneticKey(hayLow);
    if (!needleKey.isEmpty() && !hayKey.isEmpty()) {
      if (hayKey.contains(needleKey)) return true;
      String trimmedNeedle = needleKey.length() > 3 && needleKey.endsWith("a")
        ? needleKey.substring(0, needleKey.length() - 1) : needleKey;
      if (trimmedNeedle.length() >= 3 && hayKey.contains(trimmedNeedle)) return true;
    }
    String needleCons = BengaliPhonetics.consonantKey(needleLow);
    if (needleCons.length() >= 3) {
      String hayCons = BengaliPhonetics.consonantKey(hayLow);
      if (hayCons.contains(needleCons)) return true;
    }
    return false;
  }

  /**
   * Pure search & aggregation logic so both runtime queries and unit tests share identical math.
   */
  static JSONObject queryList(JSONArray list, String query, String categoryFilter, String personFilter, String statusFilter) throws JSONException {
    String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
    String cat = (categoryFilter == null || categoryFilter.trim().isEmpty() || "all".equalsIgnoreCase(categoryFilter.trim()))
      ? "" : normalizeCategory(categoryFilter);
    String person = personFilter == null ? "" : personFilter.trim().toLowerCase(Locale.ROOT);
    String st = statusFilter == null ? "" : statusFilter.trim().toLowerCase(Locale.ROOT);

    JSONArray matches = new JSONArray();
    double totalAmount = 0, lentTotal = 0, borrowedTotal = 0, spentTotal = 0, receivedTotal = 0;
    int amountCount = 0;

    for (int i = list.length() - 1; i >= 0; i--) {
      JSONObject rec = list.optJSONObject(i);
      if (rec == null) continue;
      if (!cat.isEmpty() && !cat.equals(rec.optString("category", "general"))) continue;
      if (!st.isEmpty() && !"all".equals(st) && !st.equals(rec.optString("status", "open"))) continue;
      if (!person.isEmpty()) {
        String rp = rec.optString("person", "");
        String rt = rec.optString("title", "") + " " + rec.optString("detail", "");
        if (!matchesCrossScript(rp, person) && !matchesCrossScript(rt, person)) continue;
      }
      if (!q.isEmpty()) {
        String hay = rec.optString("title", "") + " " + rec.optString("detail", "") + " "
          + rec.optString("person", "") + " " + rec.optString("tags", "") + " " + rec.optString("category", "");
        boolean qMatch = matchesCrossScript(hay, q);
        if (!qMatch) {
          // Token-level match for multi-word queries like "রাহুল টাকা"
          String[] tokens = q.split("\\s+");
          int hits = 0, useful = 0;
          for (String tok : tokens) {
            if (tok.length() < 2) continue;
            useful++;
            if (matchesCrossScript(hay, tok)) hits++;
          }
          qMatch = useful > 0 && hits >= Math.max(1, (useful + 1) / 2);
        }
        if (!qMatch) continue;
      }
      matches.put(rec);
      if (rec.has("amount")) {
        double amt = rec.optDouble("amount", 0);
        if (!Double.isNaN(amt) && amt >= 0) {
          amountCount++;
          totalAmount += amt;
          String dir = rec.optString("direction", "");
          if ("lent".equals(dir)) lentTotal += amt;
          else if ("borrowed".equals(dir)) borrowedTotal += amt;
          else if ("spent".equals(dir)) spentTotal += amt;
          else if ("received".equals(dir)) receivedTotal += amt;
        }
      }
    }

    SimpleDateFormat df = new SimpleDateFormat("d MMM yyyy", Locale.US);
    StringBuilder summary = new StringBuilder();
    if (matches.length() == 0) {
      summary.append("ভল্টে এই বিষয়ে কোনো রেকর্ড পাওয়া যায়নি।");
    } else {
      summary.append("Found ").append(matches.length()).append(" record(s)");
      if (amountCount > 0) {
        summary.append(" | Total: ₹").append(formatNum(totalAmount));
        if (lentTotal > 0) summary.append(" (lent ₹").append(formatNum(lentTotal)).append(")");
        if (borrowedTotal > 0) summary.append(" (borrowed ₹").append(formatNum(borrowedTotal)).append(")");
        if (spentTotal > 0) summary.append(" (spent ₹").append(formatNum(spentTotal)).append(")");
        if (receivedTotal > 0) summary.append(" (received ₹").append(formatNum(receivedTotal)).append(")");
      }
      summary.append(": ");
      int cap = Math.min(matches.length(), 10);
      for (int i = 0; i < cap; i++) {
        JSONObject r = matches.getJSONObject(i);
        summary.append("[").append(r.optString("id")).append("] ");
        if (!r.optString("person").isEmpty()) summary.append(r.optString("person")).append(" - ");
        summary.append(r.optString("title"));
        if (r.has("amount")) summary.append(" (₹").append(formatNum(r.optDouble("amount"))).append(r.optString("direction").isEmpty() ? "" : " " + r.optString("direction")).append(")");
        if (!"open".equals(r.optString("status", "open"))) summary.append(" [").append(r.optString("status")).append("]");
        summary.append(" (").append(df.format(new Date(r.optLong("at")))).append("); ");
      }
    }

    JSONObject out = new JSONObject();
    out.put("count", matches.length());
    out.put("records", matches);
    out.put("summary", summary.toString().trim());
    if (amountCount > 0) {
      out.put("totalAmount", totalAmount);
      out.put("lentTotal", lentTotal);
      out.put("borrowedTotal", borrowedTotal);
      out.put("spentTotal", spentTotal);
      out.put("receivedTotal", receivedTotal);
    }
    return out;
  }

  static synchronized JSONObject query(Context c, String query, String category, String person, String status) throws JSONException {
    return queryList(all(c), query, category, person, status);
  }

  static synchronized boolean updateStatus(Context c, String id, String newStatus) {
    if (id == null || id.trim().isEmpty()) return false;
    String st = newStatus == null ? "done" : newStatus.trim().toLowerCase(Locale.ROOT);
    if (!Arrays.asList("open", "done", "settled").contains(st)) st = "done";
    JSONArray list = all(c);
    boolean changed = false;
    for (int i = 0; i < list.length(); i++) {
      JSONObject o = list.optJSONObject(i);
      if (o != null && id.trim().equals(o.optString("id"))) {
        try { o.put("status", st); changed = true; } catch (JSONException ignored) {}
      }
    }
    if (changed) JarvisPrefs.get(c).edit().putString(KEY, list.toString()).apply();
    return changed;
  }

  static synchronized boolean remove(Context c, String id) {
    if (id == null || id.trim().isEmpty()) return false;
    JSONArray list = all(c), next = new JSONArray();
    boolean removed = false;
    for (int i = 0; i < list.length(); i++) {
      JSONObject o = list.optJSONObject(i);
      if (o == null) continue;
      if (id.trim().equals(o.optString("id"))) removed = true;
      else next.put(o);
    }
    if (removed) JarvisPrefs.get(c).edit().putString(KEY, next.toString()).apply();
    return removed;
  }

  /** Compact snapshot of the latest open vault items for the AI system prompt. */
  static String promptSnippet(Context c, int maxItems) {
    JSONArray list = all(c);
    if (list.length() == 0) return "";
    StringBuilder sb = new StringBuilder();
    int added = 0;
    for (int i = list.length() - 1; i >= 0 && added < maxItems; i--) {
      JSONObject r = list.optJSONObject(i);
      if (r == null) continue;
      sb.append("- [").append(r.optString("category", "general")).append("] ");
      if (!r.optString("person").isEmpty()) sb.append(r.optString("person")).append(": ");
      sb.append(r.optString("title"));
      if (r.has("amount")) sb.append(" (₹").append(formatNum(r.optDouble("amount"))).append(r.optString("direction").isEmpty() ? "" : " " + r.optString("direction")).append(")");
      if (!"open".equals(r.optString("status", "open"))) sb.append(" [").append(r.optString("status")).append("]");
      sb.append('\n');
      added++;
    }
    return sb.toString();
  }

  private static String formatNum(double v) {
    if (Math.abs(v - Math.rint(v)) < 0.005) return String.valueOf(Math.round(v));
    return String.format(Locale.US, "%.2f", v);
  }

  private KnowledgeVaultStore() {}
}
