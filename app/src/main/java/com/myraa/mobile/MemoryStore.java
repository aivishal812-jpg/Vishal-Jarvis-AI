package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;

/** The same bounded, secret-refusing memory rule is used by UI and background jobs. */
final class MemoryStore {
  static boolean add(Context context, String raw) {
    String text = raw == null ? "" : raw.trim().replaceAll("\\s+", " ");
    if (text.length() < 3 || text.length() > 240) return false;
    if (text.matches("(?i).*(api[ _-]?key|password|passcode|otp|secret|card number|aadhaar|ssn|cvv).*")) return false;
    synchronized (AiTaskStore.LOCK) {
      SharedPreferences prefs = context.getSharedPreferences("myraa.mobile.v1", Context.MODE_PRIVATE);
      try {
        JSONArray memory = new JSONArray(prefs.getString("memory", "[]"));
        for (int i = 0; i < memory.length(); i++) {
          JSONObject fact = memory.optJSONObject(i);
          if (fact != null && fact.optString("text", "").equalsIgnoreCase(text)) return true;
        }
        while (memory.length() >= 30) memory.remove(0);
        memory.put(new JSONObject().put("id", UUID.randomUUID().toString()).put("text", text).put("at", System.currentTimeMillis()));
        return prefs.edit().putString("memory", memory.toString()).commit();
      } catch (Exception e) { return false; }
    }
  }
  static boolean remove(Context context, String id) {
    if (id == null || id.isEmpty()) return false;
    synchronized (AiTaskStore.LOCK) {
      SharedPreferences prefs = context.getSharedPreferences("myraa.mobile.v1", Context.MODE_PRIVATE);
      try {
        JSONArray memory = new JSONArray(prefs.getString("memory", "[]")), next = new JSONArray();
        for (int i = 0; i < memory.length(); i++) {
          JSONObject fact = memory.optJSONObject(i); if (fact != null && !id.equals(fact.optString("id", ""))) next.put(fact);
        }
        return prefs.edit().putString("memory", next.toString()).commit();
      } catch (Exception e) { return false; }
    }
  }
  static void clear(Context context) {
    synchronized (AiTaskStore.LOCK) { context.getSharedPreferences("myraa.mobile.v1", Context.MODE_PRIVATE).edit().putString("memory", "[]").commit(); }
  }

  /** Automatically detects durable personal facts (relationships, name, hometown, preferences, profession) from user turns. */
  static String extractPersonalFact(String prompt) {
    if (prompt == null) return null;
    String text = prompt.trim().replaceAll("\\s+", " ");
    if (text.length() < 5 || text.length() > 220) return null;
    if (text.endsWith("?") || text.matches("(?iu).*\\b(koto|kota|koyta|ke|ki|kothay|kokhon|keno|kivabe|who|what|where|when|why|how|কী|কি|কে|কোথায়|কোথায়|কখন|কেন|কীভাবে|কত)\\b.*")) {
      return null;
    }
    if (text.matches("(?i).*(api[ _-]?key|password|passcode|otp|secret|card number|aadhaar|ssn|cvv).*")) return null;

    boolean isPersonalFact =
        text.matches("(?iu).*(আমার\\s+(?:নাম|বাড়ি|বাড়ি|শহর|গ্রাম|অফিস|কলেজ|স্কুল|জন্মদিন|বয়স|বয়স|প্রিয়|প্রিয়|পছন্দের|স্ত্রী|স্বামী|বাবা|মা|ভাই|বোন|বন্ধু|বস|ডাক্তার)).*")
        || text.matches("(?iu).*(\\S+\\s+(?:হল|হলো|হচ্ছে)?\\s*আমার\\s+(?:বন্ধু|কলেজের বন্ধু|স্কুলের বন্ধু|অফিসের বন্ধু|ভাই|দাদা|দিদি|বোন|বাবা|মা|কাকা|মামা|মাসি|পিসি|বস|টিচার|স্যার|স্ত্রী|স্বামী|গার্লফ্রেন্ড|বয়ফ্রেন্ড)).*")
        || text.matches("(?iu).*(আমি\\s+[^?!।]{2,80}\\s*(?:ভালোবাসি|পছন্দ করি|খাই না|থাকি|কাজ করি|পড়ি|পড়ি)).*")
        || text.matches("(?iu).*\\b(amar\\s+(?:naam|name|bari|shohor|gram|office|college|school|birthday|priyo|pochonder|bondhu|bhai|bon|baba|maa|boss))\\b.*")
        || text.matches("(?iu).*\\b(is\\s+my\\s+(?:friend|best friend|college friend|brother|sister|father|mother|dad|mom|wife|husband|boss|doctor|teacher|colleague|cousin|uncle|aunt))\\b.*")
        || text.matches("(?iu).*\\b(my\\s+(?:name|hometown|city|home|birthday|favourite|favorite|wife|husband|best friend|friend|brother|sister|boss|profession|job)\\s+is)\\b.*")
        || text.matches("(?iu).*\\b(i\\s+(?:live in|work at|work as|study at|am allergic to|prefer|always like))\\b.*");

    return isPersonalFact ? text : null;
  }

  static boolean autoLearnFromTurn(Context context, String prompt) {
    String extracted = extractPersonalFact(prompt);
    if (extracted == null) return false;
    return add(context, extracted);
  }

  private MemoryStore() {}
}
