package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Model Context Protocol (MCP) client + hardware-encrypted MCP server vault.
 *
 * <p>The MCP Streamable-HTTP transport is implemented directly on
 * {@link HttpURLConnection} (JSON-RPC 2.0 over HTTPS, with SSE response
 * support), so the app needs no third-party networking dependency.
 *
 * <p>Security boundaries:
 * <ul>
 *   <li>HTTPS-only MCP endpoints; loopback/private/link-local addresses are
 *       blocked (SSRF guard), including after DNS resolution.</li>
 *   <li>Server credentials (optional Bearer tokens) are encrypted at rest via
 *       AndroidKeyStore AES-256-GCM.</li>
 *   <li>Plaintext Bearer tokens NEVER appear in metadata snapshots, logs, or
 *       cloud LLM tool responses.</li>
 * </ul>
 */
final class McpClientManager {
  private static final String KEY_ALIAS = "vishal.jarvis.mcp.v1";
  private static final String PREF_CIPHER = "pro.mcp_vault.cipher";
  private static final String PREF_IV = "pro.mcp_vault.iv";
  private static final int MAX_SERVERS = 15;
  private static final int CONNECT_TIMEOUT_MS = 10000;
  private static final int READ_TIMEOUT_MS = 20000;
  private static final int MAX_OUTPUT_CHARS = 12000;
  private static final String PROTOCOL_VERSION = "2025-03-26";
  private static final Pattern IPV4_PATTERN =
      Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$");

  public static final String GITHUB_OFFICIAL_MCP_NAME = "GitHub Official MCP";
  public static final String GITHUB_OFFICIAL_MCP_URL = "https://api.githubcopilot.com/mcp/";

  /** One saved MCP server. The token is only ever held in memory / encrypted storage. */
  public static final class McpServer {
    public final String id;
    public final String name;
    public final String url;
    public final String token;
    public final long updatedAt;

    public McpServer(String id, String name, String url, String token, long updatedAt) {
      this.id = id;
      this.name = name;
      this.url = url;
      this.token = token;
      this.updatedAt = updatedAt;
    }

    /** Public metadata only — NEVER includes the plaintext Bearer token. */
    public JSONObject toSafeMetadata() {
      JSONObject out = new JSONObject();
      put(out, "id", id);
      put(out, "name", name);
      put(out, "url", url);
      put(out, "hasToken", Boolean.valueOf(token != null && !token.isEmpty()));
      put(out, "updatedAt", Long.valueOf(updatedAt));
      return out;
    }
  }

  // ------------------------------------------------------- JSON safety helpers
  // org.json.JSONException is a checked exception on Android but unchecked on
  // the desktop JDK, so every mutation is funneled through these helpers. That
  // keeps the same source compiling in both worlds.

  private static void put(JSONObject target, String key, Object value) {
    try {
      target.put(key, value);
    } catch (Exception ignored) {
    }
  }

  private static void add(JSONArray target, Object value) {
    try {
      target.put(value);
    } catch (Exception ignored) {
    }
  }

  private static JSONObject blank() {
    return new JSONObject();
  }

  private static JSONObject result(boolean ok, String status) {
    JSONObject out = blank();
    put(out, "ok", Boolean.valueOf(ok));
    put(out, "status", status);
    return out;
  }

  // ------------------------------------------------------------ GitHub preset

  /** 1-tap official GitHub MCP preset (reuses the encrypted GitHub PAT if the token is blank). */
  public static JSONObject connectGitHubOfficialPreset(Context context, String rawToken) {
    String supplied = rawToken == null ? "" : rawToken.trim();
    String effectiveToken = !supplied.isEmpty()
        ? supplied
        : CredentialVault.readGithubToken(JarvisPrefs.get(context));
    return saveServer(context, GITHUB_OFFICIAL_MCP_NAME, GITHUB_OFFICIAL_MCP_URL, effectiveToken);
  }

  // -------------------------------------------------------------- validation

  /** Strict HTTPS + SSRF URL validation (pure JVM testable). */
  public static String validateServerUrl(String rawUrl) {
    String trimmed = rawUrl == null ? "" : rawUrl.trim();
    if (trimmed.isEmpty() || trimmed.length() > 512) {
      throw new IllegalArgumentException("সঠিক HTTPS MCP সার্ভার URL দাও (যেমন https://example.com/mcp)।");
    }
    URI uri;
    try {
      uri = new URI(trimmed);
    } catch (Exception e) {
      throw new IllegalArgumentException("অবৈধ URL ফরম্যাট। সঠিক https:// লিঙ্ক দাও।");
    }
    String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
    if (!"https".equals(scheme)) {
      throw new IllegalArgumentException("নিরাপত্তার জন্য শুধুমাত্র https:// MCP সার্ভার অনুমোদিত।");
    }
    String userInfo = uri.getUserInfo();
    if (userInfo != null && !userInfo.isEmpty()) {
      throw new IllegalArgumentException("URL-এর মধ্যে username/password রাখা যাবে না।");
    }
    String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
    while (host.endsWith(".")) {
      host = host.substring(0, host.length() - 1);
    }
    if (host.isEmpty()) {
      throw new IllegalArgumentException("সঠিক হোস্টনেম সহ HTTPS URL দাও।");
    }
    if (isBlockedHostName(host)) {
      throw new IllegalArgumentException("লোকাল বা প্রাইভেট নেটওয়ার্ক অ্যাড্রেস অনুমোদিত নয়। পাবলিক HTTPS MCP সার্ভার দাও।");
    }
    return uri.toASCIIString();
  }

  public static boolean isBlockedHostName(String rawHost) {
    if (rawHost == null) return true;
    String h = rawHost.trim().toLowerCase(Locale.ROOT);
    if (h.startsWith("[")) h = h.substring(1);
    if (h.endsWith("]")) h = h.substring(0, h.length() - 1);
    while (h.endsWith(".")) {
      h = h.substring(0, h.length() - 1);
    }
    if (h.isEmpty()) return true;
    if (h.equals("localhost") || h.endsWith(".localhost")) return true;
    if (h.endsWith(".local") || h.endsWith(".internal")) return true;
    if (h.equals("::1") || h.equals("0:0:0:0:0:0:0:1")) return true;
    if (h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")) return true;
    Matcher m = IPV4_PATTERN.matcher(h);
    if (m.matches()) {
      int a;
      int b;
      try {
        a = Integer.parseInt(m.group(1));
        b = Integer.parseInt(m.group(2));
      } catch (Exception e) {
        return true;
      }
      if (a == 0 || a == 10 || a == 127) return true;
      if (a == 169 && b == 254) return true;
      if (a == 172 && b >= 16 && b <= 31) return true;
      if (a == 192 && b == 168) return true;
      if (a == 100 && b >= 64 && b <= 127) return true;
    }
    return false;
  }

  private static void verifyPublicDnsResolution(String host) {
    InetAddress[] addresses;
    try {
      addresses = InetAddress.getAllByName(host);
    } catch (Exception e) {
      throw new IllegalArgumentException("MCP সার্ভারের ডোমেইন খুঁজে পাওয়া যায়নি।");
    }
    if (addresses == null || addresses.length == 0) {
      throw new IllegalArgumentException("MCP সার্ভারের ডোমেইন খুঁজে পাওয়া যায়নি।");
    }
    for (InetAddress addr : addresses) {
      String addrHost = addr.getHostAddress() == null ? "" : addr.getHostAddress();
      if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress()
          || addr.isSiteLocalAddress() || addr.isMulticastAddress() || isBlockedHostName(addrHost)) {
        throw new IllegalArgumentException("প্রাইভেট বা লোকাল আইপিতে কানেকশন নিরাপত্তার কারণে ব্লক করা হয়েছে।");
      }
    }
  }

  public static McpServer validateAndBuild(String existingId, String rawName, String rawUrl, String rawToken) {
    String url = validateServerUrl(rawUrl);
    String cleanName = (rawName == null ? "" : rawName).replaceAll("[\\p{Cntrl}]", "").trim();
    if (cleanName.length() > 48) cleanName = cleanName.substring(0, 48);
    String finalName = cleanName;
    if (finalName.isEmpty()) {
      String host = "";
      try {
        host = new URI(url).getHost();
      } catch (Exception ignored) {
      }
      finalName = (host == null || host.isEmpty()) ? "MCP Server" : host;
    }
    String cleanToken = (rawToken == null ? "" : rawToken).replaceAll("[\\r\\n\\p{Cntrl}]", "").trim();
    if (cleanToken.length() > 512) cleanToken = cleanToken.substring(0, 512);
    String id;
    if (existingId != null && !existingId.trim().isEmpty()) {
      id = existingId.trim();
    } else {
      id = "mcp-" + UUID.randomUUID().toString().substring(0, 7);
    }
    return new McpServer(id, finalName, url, cleanToken, System.currentTimeMillis());
  }

  // ---------------------------------------------------------- encrypted vault

  private static SecretKey key() throws Exception {
    KeyStore store = KeyStore.getInstance("AndroidKeyStore");
    store.load(null);
    if (store.containsAlias(KEY_ALIAS)) return (SecretKey) store.getKey(KEY_ALIAS, null);
    KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
    generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .build());
    return generator.generateKey();
  }

  private static JSONArray loadRaw(Context context) {
    SharedPreferences prefs = JarvisPrefs.get(context);
    if (!prefs.contains(PREF_CIPHER) || !prefs.contains(PREF_IV)) return new JSONArray();
    try {
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      byte[] iv = Base64.decode(prefs.getString(PREF_IV, ""), Base64.NO_WRAP);
      byte[] ct = Base64.decode(prefs.getString(PREF_CIPHER, ""), Base64.NO_WRAP);
      cipher.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
      return new JSONArray(new String(cipher.doFinal(ct), StandardCharsets.UTF_8));
    } catch (Exception e) {
      return new JSONArray();
    }
  }

  private static void saveRaw(Context context, JSONArray arr) throws Exception {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key());
    byte[] ct = cipher.doFinal(arr.toString().getBytes(StandardCharsets.UTF_8));
    JarvisPrefs.get(context).edit()
        .putString(PREF_CIPHER, Base64.encodeToString(ct, Base64.NO_WRAP))
        .putString(PREF_IV, Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP))
        .commit();
  }

  private static McpServer fromJson(JSONObject o) {
    return new McpServer(
        o.optString("id", ""),
        o.optString("name", ""),
        o.optString("url", ""),
        o.optString("token", ""),
        o.optLong("updatedAt", 0L));
  }

  /** Safe public metadata only (NEVER includes plaintext Bearer tokens). */
  public static synchronized JSONArray listSafeMetadata(Context context) {
    JSONArray raw = loadRaw(context);
    JSONArray out = new JSONArray();
    for (int i = raw.length() - 1; i >= 0; i--) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      add(out, fromJson(o).toSafeMetadata());
    }
    return out;
  }

  public static synchronized JSONObject saveServer(Context context, String rawName, String rawUrl, String rawToken) {
    String cleanUrl = validateServerUrl(rawUrl);
    JSONArray raw = loadRaw(context);
    String existingId = null;
    int existingIdx = -1;
    for (int i = 0; i < raw.length(); i++) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      if (cleanUrl.equalsIgnoreCase(o.optString("url", ""))) {
        existingId = o.optString("id", "");
        existingIdx = i;
        break;
      }
    }
    McpServer entry = validateAndBuild(existingId, rawName, cleanUrl, rawToken);
    JSONObject stored = blank();
    put(stored, "id", entry.id);
    put(stored, "name", entry.name);
    put(stored, "url", entry.url);
    put(stored, "token", entry.token);
    put(stored, "updatedAt", Long.valueOf(entry.updatedAt));

    JSONArray kept = new JSONArray();
    for (int i = 0; i < raw.length(); i++) {
      if (i == existingIdx) continue;
      add(kept, raw.opt(i));
    }
    JSONArray trimmed = new JSONArray();
    int start = kept.length() >= MAX_SERVERS ? kept.length() - (MAX_SERVERS - 1) : 0;
    for (int i = start; i < kept.length(); i++) {
      add(trimmed, kept.opt(i));
    }
    add(trimmed, stored);
    try {
      saveRaw(context, trimmed);
    } catch (Exception e) {
      throw new IllegalStateException("MCP সার্ভার এনক্রিপ্ট করে সেভ করা যায়নি।", e);
    }
    return entry.toSafeMetadata();
  }

  public static synchronized boolean removeServer(Context context, String idOrName) {
    String needle = idOrName == null ? "" : idOrName.trim();
    if (needle.isEmpty()) return false;
    JSONArray raw = loadRaw(context);
    JSONArray next = new JSONArray();
    boolean removed = false;
    for (int i = 0; i < raw.length(); i++) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      if (needle.equals(o.optString("id", "")) || needle.equalsIgnoreCase(o.optString("name", ""))) {
        removed = true;
      } else {
        add(next, o);
      }
    }
    if (removed) {
      try {
        saveRaw(context, next);
      } catch (Exception ignored) {
      }
    }
    return removed;
  }

  private static McpServer findServer(Context context, String idOrQuery) {
    JSONArray raw = loadRaw(context);
    if (raw.length() == 0) return null;
    String q = idOrQuery == null ? "" : idOrQuery.trim();
    if (q.isEmpty()) {
      JSONObject last = raw.optJSONObject(raw.length() - 1);
      return last == null ? null : fromJson(last);
    }
    String low = q.toLowerCase(Locale.ROOT);
    for (int i = raw.length() - 1; i >= 0; i--) {
      JSONObject o = raw.optJSONObject(i);
      if (o == null) continue;
      String id = o.optString("id", "");
      String name = o.optString("name", "");
      String url = o.optString("url", "");
      if (q.equals(id)
          || low.equals(name.toLowerCase(Locale.ROOT))
          || name.toLowerCase(Locale.ROOT).contains(low)
          || url.toLowerCase(Locale.ROOT).contains(low)) {
        return fromJson(o);
      }
    }
    if (raw.length() == 1) {
      JSONObject only = raw.optJSONObject(0);
      return only == null ? null : fromJson(only);
    }
    return null;
  }

  // --------------------------------------------------------------- MCP HTTP

  private static final class HttpResult {
    int status = -1;
    String sessionId = null;
    String contentType = "";
    String body = "";
  }

  private static final class McpSession {
    String sessionId = null;
  }

  private static HttpResult postRpc(String url, String token, String sessionId, JSONObject payload) throws Exception {
    HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
    try {
      conn.setRequestMethod("POST");
      conn.setDoOutput(true);
      conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
      conn.setReadTimeout(READ_TIMEOUT_MS);
      conn.setRequestProperty("Content-Type", "application/json");
      conn.setRequestProperty("Accept", "application/json, text/event-stream");
      conn.setRequestProperty("MCP-Protocol-Version", PROTOCOL_VERSION);
      conn.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
      if (token != null && !token.isEmpty()) {
        conn.setRequestProperty("Authorization", "Bearer " + token);
      }
      if (sessionId != null && !sessionId.isEmpty()) {
        conn.setRequestProperty("Mcp-Session-Id", sessionId);
      }
      byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
      conn.setFixedLengthStreamingMode(bytes.length);
      OutputStream out = conn.getOutputStream();
      try {
        out.write(bytes);
        out.flush();
      } finally {
        out.close();
      }
      HttpResult result = new HttpResult();
      result.status = conn.getResponseCode();
      String sid = conn.getHeaderField("Mcp-Session-Id");
      if (sid == null) sid = conn.getHeaderField("mcp-session-id");
      result.sessionId = sid;
      String ct = conn.getHeaderField("Content-Type");
      result.contentType = ct == null ? "" : ct;
      InputStream in = (result.status >= 200 && result.status < 300)
          ? conn.getInputStream()
          : conn.getErrorStream();
      if (in != null) {
        StringBuilder sb = new StringBuilder();
        BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = reader.readLine()) != null) {
          sb.append(line).append("\n");
        }
        reader.close();
        result.body = sb.toString();
      }
      return result;
    } finally {
      conn.disconnect();
    }
  }

  /** Parses a JSON-RPC response from either an application/json or an SSE body. */
  private static JSONObject extractRpcResponse(HttpResult result, long expectedId) throws Exception {
    String body = result.body == null ? "" : result.body.trim();
    if (body.isEmpty()) {
      throw new Exception("MCP সার্ভার খালি রেসপন্স দিয়েছে (HTTP " + result.status + ")।");
    }
    String ct = result.contentType == null ? "" : result.contentType.toLowerCase(Locale.ROOT);
    boolean isSse = ct.contains("text/event-stream")
        || body.startsWith("event:")
        || body.contains("\ndata:");
    if (!isSse) {
      return new JSONObject(body);
    }
    JSONObject found = null;
    StringBuilder data = new StringBuilder();
    String[] lines = body.split("\n");
    for (String rawLine : lines) {
      String line = rawLine.trim();
      if (line.startsWith("data:")) {
        String payload = line.substring(5).trim();
        if (!payload.isEmpty() && !payload.equals("[DONE]")) {
          data.append(payload);
        }
      } else if (line.isEmpty() && data.length() > 0) {
        JSONObject obj = tryParse(data.toString());
        if (obj != null && (obj.optLong("id", -1L) == expectedId || obj.has("result") || obj.has("error"))) {
          found = obj;
        }
        data.setLength(0);
      }
    }
    if (data.length() > 0) {
      JSONObject obj = tryParse(data.toString());
      if (obj != null && (obj.optLong("id", -1L) == expectedId || obj.has("result") || obj.has("error"))) {
        found = obj;
      }
    }
    if (found != null) return found;
    throw new Exception("MCP সার্ভার থেকে বৈধ রেসপন্স পাওয়া যায়নি।");
  }

  private static JSONObject tryParse(String text) {
    try {
      return new JSONObject(text);
    } catch (Exception e) {
      return null;
    }
  }

  private static String rpcErrorMessage(JSONObject resp) {
    JSONObject err = resp.optJSONObject("error");
    if (err == null) return "unknown";
    String msg = err.optString("message", "");
    return msg.isEmpty() ? "unknown" : msg;
  }

  private static void initializeSession(McpServer server, String url, McpSession session) throws Exception {
    JSONObject params = blank();
    put(params, "protocolVersion", PROTOCOL_VERSION);
    put(params, "capabilities", blank());
    JSONObject clientInfo = blank();
    put(clientInfo, "name", "vishal-jarvis-android");
    put(clientInfo, "version", BuildInfo.VERSION);
    put(params, "clientInfo", clientInfo);

    JSONObject init = blank();
    put(init, "jsonrpc", "2.0");
    put(init, "id", Integer.valueOf(1));
    put(init, "method", "initialize");
    put(init, "params", params);

    HttpResult r = postRpc(url, server.token, null, init);
    if (r.sessionId != null && !r.sessionId.isEmpty()) session.sessionId = r.sessionId;
    if (r.status < 200 || r.status >= 300) {
      throw new Exception("MCP initialize ব্যর্থ (HTTP " + r.status + ")।");
    }
    JSONObject resp = extractRpcResponse(r, 1);
    if (resp.has("error")) {
      throw new Exception("MCP initialize error: " + rpcErrorMessage(resp));
    }
    // Initialized notification (best effort: servers usually answer 202 with no body).
    JSONObject notif = blank();
    put(notif, "jsonrpc", "2.0");
    put(notif, "method", "notifications/initialized");
    try {
      HttpResult nr = postRpc(url, server.token, session.sessionId, notif);
      if (nr.sessionId != null && !nr.sessionId.isEmpty()) session.sessionId = nr.sessionId;
    } catch (Exception ignored) {
    }
  }

  private static String checkedUrlAndVerify(McpServer server) {
    String url = validateServerUrl(server.url);
    String host;
    try {
      host = new URI(url).getHost();
    } catch (Exception e) {
      throw new IllegalArgumentException("অবৈধ MCP হোস্ট।");
    }
    if (host == null || host.isEmpty()) {
      throw new IllegalArgumentException("অবৈধ MCP হোস্ট।");
    }
    verifyPublicDnsResolution(host);
    return url;
  }

  private static JSONArray safeTools(JSONObject resultObj) {
    JSONArray toolsArr = new JSONArray();
    if (resultObj == null) return toolsArr;
    JSONArray tools = resultObj.optJSONArray("tools");
    if (tools == null) return toolsArr;
    for (int i = 0; i < tools.length(); i++) {
      JSONObject t = tools.optJSONObject(i);
      if (t == null) continue;
      JSONObject safe = blank();
      put(safe, "name", t.optString("name", ""));
      put(safe, "description", t.optString("description", ""));
      add(toolsArr, safe);
    }
    return toolsArr;
  }

  private static String joinTextContent(JSONObject resultObj) {
    if (resultObj == null) return "";
    JSONArray content = resultObj.optJSONArray("content");
    if (content == null) return "";
    StringBuilder sb = new StringBuilder();
    for (int i = 0; i < content.length(); i++) {
      JSONObject item = content.optJSONObject(i);
      if (item == null) continue;
      if (!"text".equals(item.optString("type", ""))) continue;
      String text = item.optString("text", "");
      if (text.isEmpty()) continue;
      if (sb.length() > 0) sb.append("\n");
      sb.append(text);
    }
    String out = sb.toString().trim();
    return out.length() > MAX_OUTPUT_CHARS ? out.substring(0, MAX_OUTPUT_CHARS) : out;
  }

  /** Discovers available tools on a saved MCP server (Streamable HTTP). */
  public static JSONObject discoverTools(Context context, String serverIdOrName) {
    McpServer server = findServer(context, serverIdOrName);
    if (server == null) {
      JSONObject out = result(false, "not_found");
      put(out, "message", "কোনো MCP সার্ভার সেভ করা নেই। আগে MCP Servers প্যানেলে একটি HTTPS MCP সার্ভার যোগ করো।");
      return out;
    }
    try {
      String url = checkedUrlAndVerify(server);
      McpSession session = new McpSession();
      initializeSession(server, url, session);

      JSONObject listReq = blank();
      put(listReq, "jsonrpc", "2.0");
      put(listReq, "id", Integer.valueOf(2));
      put(listReq, "method", "tools/list");
      put(listReq, "params", blank());

      HttpResult r = postRpc(url, server.token, session.sessionId, listReq);
      if (r.status < 200 || r.status >= 300) {
        throw new Exception("MCP tools/list ব্যর্থ (HTTP " + r.status + ")।");
      }
      JSONObject resp = extractRpcResponse(r, 2);
      if (resp.has("error")) {
        throw new Exception("MCP error: " + rpcErrorMessage(resp));
      }
      JSONArray toolsArr = safeTools(resp.optJSONObject("result"));

      JSONObject out = result(true, "mcp_tools");
      put(out, "server", server.name);
      put(out, "count", Integer.valueOf(toolsArr.length()));
      put(out, "tools", toolsArr);
      put(out, "message", "“" + server.name + "” MCP সার্ভারে " + toolsArr.length() + "টি টুল পাওয়া গেছে।");
      return out;
    } catch (Exception e) {
      JSONObject out = result(false, "failed");
      put(out, "message", "MCP সার্ভার “" + server.name + "”-এর সাথে কানেক্ট করা যায়নি: " + safeError(e));
      return out;
    }
  }

  /** Calls a specific tool on a saved MCP server (Streamable HTTP). */
  public static JSONObject callTool(Context context, String serverIdOrName, String toolName, String argsJson) {
    String cleanTool = toolName == null ? "" : toolName.trim();
    if (cleanTool.isEmpty()) {
      JSONObject out = result(false, "invalid");
      put(out, "message", "কোন MCP টুলটি চালাতে হবে তার নাম দাও।");
      return out;
    }
    McpServer server = findServer(context, serverIdOrName);
    if (server == null) {
      JSONObject out = result(false, "not_found");
      put(out, "message", "কোনো MCP সার্ভার সেভ করা নেই। আগে একটি HTTPS MCP সার্ভার যোগ করো।");
      return out;
    }
    JSONObject argsObj = parseArgsObject(argsJson);
    try {
      String url = checkedUrlAndVerify(server);
      McpSession session = new McpSession();
      initializeSession(server, url, session);

      JSONObject callParams = blank();
      put(callParams, "name", cleanTool);
      put(callParams, "arguments", argsObj);

      JSONObject callReq = blank();
      put(callReq, "jsonrpc", "2.0");
      put(callReq, "id", Integer.valueOf(3));
      put(callReq, "method", "tools/call");
      put(callReq, "params", callParams);

      HttpResult r = postRpc(url, server.token, session.sessionId, callReq);
      if (r.status < 200 || r.status >= 300) {
        throw new Exception("MCP tools/call ব্যর্থ (HTTP " + r.status + ")।");
      }
      JSONObject resp = extractRpcResponse(r, 3);
      if (resp.has("error")) {
        throw new Exception("MCP error: " + rpcErrorMessage(resp));
      }
      String output = joinTextContent(resp.optJSONObject("result"));

      JSONObject out = result(true, "mcp_result");
      put(out, "server", server.name);
      put(out, "tool", cleanTool);
      put(out, "output", output);
      put(out, "message", output.isEmpty() ? "“" + cleanTool + "” সম্পন্ন হয়েছে।" : output);
      return out;
    } catch (Exception e) {
      JSONObject out = result(false, "failed");
      put(out, "message", "MCP টুল “" + cleanTool + "” চালানো যায়নি: " + safeError(e));
      return out;
    }
  }

  private static JSONObject parseArgsObject(String raw) {
    String trimmed = raw == null ? "" : raw.trim();
    if (trimmed.isEmpty()) return blank();
    try {
      return new JSONObject(trimmed);
    } catch (Exception e) {
      return blank();
    }
  }

  private static String safeError(Exception e) {
    String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    msg = msg.replaceAll("(?i)Bearer\\s+\\S+", "Bearer [REDACTED]");
    return msg.length() > 180 ? msg.substring(0, 180) : msg;
  }

  private McpClientManager() {
  }
}
