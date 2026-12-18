package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.UUID;

/**
 * ChatGPT/Gemini-style previous chats, stored only on this device.
 *
 * Sessions live in the same private prefs file as everything else
 * ("chat_sessions" + "active_chat_id"). The legacy single "history" array is
 * kept as a mirror of the ACTIVE session's turns, because the agent context,
 * transcript export and the WebView state all read it. On first run after the
 * update, any existing history is migrated into one session so nothing the
 * user said before is lost.
 *
 * The "My Info" profile ("profile_info") is local display/storage only: it is
 * never added to prompts or sent anywhere.
 */
final class ChatSessions {
  private static final String PREFS = "myraa.mobile.v1";
  private static final int MAX_SESSIONS = 50;
  private static final int MAX_TURNS = 100;
  private ChatSessions() {}

  private static SharedPreferences prefs(Context c) {
    return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
  }

  private static JSONArray sessions(SharedPreferences p) {
    try { return new JSONArray(p.getString("chat_sessions", "[]")); }
    catch (Exception ignored) { return new JSONArray(); }
  }

  private static JSONArray history(SharedPreferences p) {
    try { return new JSONArray(p.getString("history", "[]")); }
    catch (Exception ignored) { return new JSONArray(); }
  }

  static String titleFor(JSONArray turns) {
    for (int i = 0; i < turns.length(); i++) {
      JSONObject t = turns.optJSONObject(i);
      if (t != null && "user".equals(t.optString("role"))) {
        String text = t.optString("text").trim().replaceAll("\\s+", " ");
        if (!text.isEmpty()) return text.length() > 48 ? text.substring(0, 48) + "…" : text;
      }
    }
    return "New chat";
  }

  private static JSONObject newSession(JSONArray turns) throws Exception {
    long now = System.currentTimeMillis();
    return new JSONObject()
      .put("id", UUID.randomUUID().toString())
      .put("title", titleFor(turns))
      .put("createdAt", now)
      .put("updatedAt", now)
      .put("turns", turns);
  }

  private static void save(SharedPreferences p, JSONArray sessions, String activeId, JSONArray activeTurns) {
    p.edit()
      .putString("chat_sessions", sessions.toString())
      .putString("active_chat_id", activeId)
      .putString("history", activeTurns == null ? "[]" : activeTurns.toString())
      .commit();
  }

  private static int indexOf(JSONArray sessions, String id) {
    for (int i = 0; i < sessions.length(); i++) {
      JSONObject s = sessions.optJSONObject(i);
      if (s != null && id != null && id.equals(s.optString("id"))) return i;
    }
    return -1;
  }

  /** Migrate legacy history once; guarantee an active session exists. */
  static synchronized void ensure(Context c) {
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      String activeId = p.getString("active_chat_id", "");
      if (all.length() == 0) {
        JSONArray legacy = history(p);
        JSONObject first = newSession(legacy);
        all.put(first);
        save(p, all, first.optString("id"), legacy);
        return;
      }
      if (indexOf(all, activeId) < 0) {
        JSONObject first = all.optJSONObject(0);
        if (first != null) save(p, all, first.optString("id"), first.optJSONArray("turns"));
      }
    } catch (Exception ignored) { /* history mirror still works without sessions */ }
  }

  /** Drawer list: newest first, titles/dates only (turns stay native). */
  static synchronized String listJson(Context c) {
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      JSONArray out = new JSONArray();
      for (int i = all.length() - 1; i >= 0; i--) {
        JSONObject s = all.optJSONObject(i);
        if (s == null) continue;
        JSONArray turns = s.optJSONArray("turns");
        out.put(new JSONObject()
          .put("id", s.optString("id"))
          .put("title", s.optString("title", "New chat"))
          .put("updatedAt", s.optLong("updatedAt"))
          .put("count", turns == null ? 0 : turns.length()));
      }
      return new JSONObject()
        .put("activeId", p.getString("active_chat_id", ""))
        .put("chats", out)
        .toString();
    } catch (Exception e) {
      return "{\"activeId\":\"\",\"chats\":[]}";
    }
  }

  static synchronized String newChat(Context c) {
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      // Reuse an already-empty active chat instead of piling up blanks.
      int activeIdx = indexOf(all, p.getString("active_chat_id", ""));
      if (activeIdx >= 0) {
        JSONArray turns = all.optJSONObject(activeIdx).optJSONArray("turns");
        if (turns == null || turns.length() == 0) return listJson(c);
      }
      JSONObject fresh = newSession(new JSONArray());
      all.put(fresh);
      while (all.length() > MAX_SESSIONS) all.remove(0);
      save(p, all, fresh.optString("id"), new JSONArray());
    } catch (Exception ignored) {}
    return listJson(c);
  }

  static synchronized String openChat(Context c, String id) {
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      int idx = indexOf(all, id);
      if (idx >= 0) {
        JSONObject s = all.optJSONObject(idx);
        save(p, all, id, s.optJSONArray("turns"));
      }
    } catch (Exception ignored) {}
    return listJson(c);
  }

  static synchronized String deleteChat(Context c, String id) {
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      int idx = indexOf(all, id);
      if (idx < 0) return listJson(c);
      boolean wasActive = id.equals(p.getString("active_chat_id", ""));
      all.remove(idx);
      if (all.length() == 0) {
        JSONObject fresh = newSession(new JSONArray());
        all.put(fresh);
        save(p, all, fresh.optString("id"), new JSONArray());
      } else if (wasActive) {
        JSONObject next = all.optJSONObject(all.length() - 1);
        save(p, all, next.optString("id"), next.optJSONArray("turns"));
      } else {
        String activeId = p.getString("active_chat_id", "");
        int activeIdx = indexOf(all, activeId);
        JSONArray turns = activeIdx >= 0 ? all.optJSONObject(activeIdx).optJSONArray("turns") : history(p);
        save(p, all, activeId, turns);
      }
    } catch (Exception ignored) {}
    return listJson(c);
  }

  /** After a text reply lands in "history", mirror it into the active session. */
  static synchronized void syncActiveFromHistory(Context c) {
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      int idx = indexOf(all, p.getString("active_chat_id", ""));
      if (idx < 0) return;
      JSONArray turns = history(p);
      JSONObject s = all.optJSONObject(idx);
      s.put("turns", turns);
      s.put("title", titleFor(turns));
      s.put("updatedAt", System.currentTimeMillis());
      save(p, all, s.optString("id"), turns);
    } catch (Exception ignored) {}
  }

  /** Voice Live transcript turn -> active session + history mirror. */
  static synchronized void appendTurn(Context c, String role, String text) {
    if (text == null || text.trim().isEmpty()) return;
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray turns = history(p);
      turns.put(new JSONObject()
        .put("role", "user".equals(role) ? "user" : "model")
        .put("text", text.trim())
        .put("at", System.currentTimeMillis()));
      while (turns.length() > MAX_TURNS) turns.remove(0);
      p.edit().putString("history", turns.toString()).commit();
      syncActiveFromHistory(c);
    } catch (Exception ignored) {}
  }

  /** Settings "Clear history": empties the active chat, keeps the others. */
  static synchronized void clearActive(Context c) {
    ensure(c);
    try {
      SharedPreferences p = prefs(c);
      JSONArray all = sessions(p);
      int idx = indexOf(all, p.getString("active_chat_id", ""));
      if (idx < 0) { p.edit().putString("history", "[]").commit(); return; }
      JSONObject s = all.optJSONObject(idx);
      s.put("turns", new JSONArray());
      s.put("title", "New chat");
      s.put("updatedAt", System.currentTimeMillis());
      save(p, all, s.optString("id"), new JSONArray());
    } catch (Exception ignored) {}
  }

  // ---- My Info profile: local only, never sent to the model ----
  static JSONObject profile(Context c) {
    try { return new JSONObject(prefs(c).getString("profile_info", "{}")); }
    catch (Exception ignored) { return new JSONObject(); }
  }

  static synchronized void saveProfile(Context c, String rawJson) {
    try {
      JSONObject in = new JSONObject(rawJson == null ? "{}" : rawJson);
      JSONObject out = new JSONObject();
      for (String key : new String[]{"name", "email", "dob", "phone", "address", "notes"}) {
        String value = in.optString(key, "").trim();
        if (value.length() > 500) value = value.substring(0, 500);
        out.put(key, value);
      }
      prefs(c).edit().putString("profile_info", out.toString()).commit();
    } catch (Exception ignored) {}
  }
}
