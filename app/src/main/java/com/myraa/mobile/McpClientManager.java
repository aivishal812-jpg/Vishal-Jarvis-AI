package com.myraa.mobile;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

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
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * MCP (Model Context Protocol) server manager.
 *
 * Security boundaries:
 * - Enforces HTTPS-only MCP endpoints and blocks loopback/private/link-local addresses (SSRF guard).
 * - Encrypts server credentials (optional Bearer tokens) at rest via AndroidKeyStore AES-256-GCM.
 * - Plaintext Bearer tokens NEVER appear in metadata snapshots, logs, or cloud LLM tool responses.
 *
 * Transport: plain JSON-RPC 2.0 over Streamable HTTP ({@code initialize}, {@code tools/list},
 * {@code tools/call}) using the platform HTTP stack, so no extra runtime dependencies are needed.
 */
final class McpClientManager {
    private static final String KEY_ALIAS = "vishal.jarvis.mcp.v1";
    private static final String PREF_CIPHER = "pro.mcp_vault.cipher";
    private static final String PREF_IV = "pro.mcp_vault.iv";
    private static final int MAX_SERVERS = 15;
    private static final int TIMEOUT_MS = 20_000;
    private static final int MAX_OUTPUT_CHARS = 12_000;

    static final String GITHUB_OFFICIAL_MCP_NAME = "GitHub Official MCP";
    static final String GITHUB_OFFICIAL_MCP_URL = "https://api.githubcopilot.com/mcp/";

    private McpClientManager() {}

    /** 1-Tap official GitHub MCP server preset (reuses encrypted GitHub PAT from CredentialVault if token is blank). */
    static JSONObject connectGitHubOfficialPreset(Context context, String rawToken) {
        String supplied = rawToken == null ? "" : rawToken.trim();
        String effectiveToken = !supplied.isEmpty()
                ? supplied
                : CredentialVault.readGithubToken(JarvisPrefs.get(context));
        return saveServer(context, GITHUB_OFFICIAL_MCP_NAME, GITHUB_OFFICIAL_MCP_URL, effectiveToken);
    }

    static final class McpServer {
        final String id;
        final String name;
        final String url;
        final String token;
        final long updatedAt;

        McpServer(String id, String name, String url, String token, long updatedAt) {
            this.id = id;
            this.name = name;
            this.url = url;
            this.token = token;
            this.updatedAt = updatedAt;
        }

        JSONObject toSafeMetadata() {
            try {
                return new JSONObject()
                        .put("id", id)
                        .put("name", name)
                        .put("url", url)
                        .put("hasToken", !token.isEmpty())
                        .put("updatedAt", updatedAt);
            } catch (Exception e) {
                return new JSONObject();
            }
        }
    }

    /** Strict HTTPS + SSRF URL validation. */
    static String validateServerUrl(String rawUrl) {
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
        if (uri.getUserInfo() != null && !uri.getUserInfo().isEmpty()) {
            throw new IllegalArgumentException("URL-এর মধ্যে username/password রাখা যাবে না।");
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        while (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        if (host.isEmpty()) {
            throw new IllegalArgumentException("সঠিক হোস্টনেম সহ HTTPS URL দাও।");
        }
        if (isBlockedHostName(host)) {
            throw new IllegalArgumentException("লোকাল বা প্রাইভেট নেটওয়ার্ক অ্যাড্রেস অনুমোদিত নয়। পাবলিক HTTPS MCP সার্ভার দাও।");
        }
        return uri.toASCIIString();
    }

    static boolean isBlockedHostName(String rawHost) {
        String h = normalizeHost(rawHost);
        if (h.isEmpty()) return true;
        if (h.equals("localhost") || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) return true;
        if (h.equals("::1") || h.equals("0:0:0:0:0:0:0:1") || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")) return true;
        String[] parts = h.split("\\.");
        if (parts.length == 4) {
            Integer a = toOctet(parts[0]);
            Integer b = toOctet(parts[1]);
            Integer c = toOctet(parts[2]);
            Integer d = toOctet(parts[3]);
            if (a == null || b == null || c == null || d == null) return true;
            if (a == 0 || a == 10 || a == 127) return true;
            if (a == 169 && b == 254) return true;
            if (a == 172 && b >= 16 && b <= 31) return true;
            if (a == 192 && b == 168) return true;
            if (a == 100 && b >= 64 && b <= 127) return true;
        }
        return false;
    }

    private static String normalizeHost(String rawHost) {
        if (rawHost == null) return "";
        String h = rawHost.trim().toLowerCase(Locale.ROOT);
        while (h.startsWith("[")) h = h.substring(1);
        while (h.endsWith("]") || h.endsWith(".")) h = h.substring(0, h.length() - 1);
        return h;
    }

    private static Integer toOctet(String part) {
        if (part.isEmpty() || part.length() > 3) return null;
        for (int i = 0; i < part.length(); i++) {
            if (!Character.isDigit(part.charAt(i))) return null;
        }
        int v = Integer.parseInt(part);
        return (v >= 0 && v <= 255) ? v : null;
    }

    private static void verifyPublicDnsResolution(String host) {
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                throw new IllegalArgumentException("MCP সার্ভারের ডোমেইন খুঁজে পাওয়া যায়নি।");
            }
            for (InetAddress addr : addresses) {
                if (addr.isAnyLocalAddress() || addr.isLoopbackAddress() || addr.isLinkLocalAddress()
                        || addr.isSiteLocalAddress() || addr.isMulticastAddress()
                        || isBlockedHostName(addr.getHostAddress())) {
                    throw new IllegalArgumentException("প্রাইভেট বা লোকাল আইপিতে কানেকশন নিরাপত্তার কারণে ব্লক করা হয়েছে।");
                }
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("MCP সার্ভারের ডোমেইন যাচাই করা যায়নি।");
        }
    }

    static McpServer validateAndBuild(String existingId, String rawName, String rawUrl, String rawToken) {
        String url = validateServerUrl(rawUrl);
        String cleanName = rawName == null ? "" : rawName.replaceAll("[\\p{Cntrl}]", "").trim();
        if (cleanName.length() > 48) cleanName = cleanName.substring(0, 48);
        if (cleanName.isEmpty()) {
            try {
                String host = new URI(url).getHost();
                cleanName = host == null ? "MCP Server" : host;
            } catch (Exception e) {
                cleanName = "MCP Server";
            }
        }
        String cleanToken = rawToken == null ? "" : rawToken.replaceAll("[\\r\\n\\p{Cntrl}]", "").trim();
        if (cleanToken.length() > 512) cleanToken = cleanToken.substring(0, 512);
        String id = (existingId != null && !existingId.trim().isEmpty())
                ? existingId.trim()
                : "mcp-" + UUID.randomUUID().toString().substring(0, 7);
        return new McpServer(id, cleanName, url, cleanToken, System.currentTimeMillis());
    }

    private static SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(KEY_ALIAS)) return (SecretKey) store.getKey(KEY_ALIAS, null);
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build());
        return gen.generateKey();
    }

    private static synchronized JSONArray loadRaw(Context context) {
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

    private static synchronized void saveRaw(Context context, JSONArray arr) throws Exception {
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
    static synchronized JSONArray listSafeMetadata(Context context) {
        JSONArray raw = loadRaw(context);
        JSONArray out = new JSONArray();
        for (int i = raw.length() - 1; i >= 0; i--) {
            JSONObject o = raw.optJSONObject(i);
            if (o == null) continue;
            out.put(fromJson(o).toSafeMetadata());
        }
        return out;
    }

    /**
     * Saves (or replaces) an MCP server in the encrypted vault.
     * Throws {@link IllegalArgumentException} for invalid/blocked URLs so callers can report it.
     */
    static synchronized JSONObject saveServer(Context context, String rawName, String rawUrl, String rawToken) {
        JSONArray raw = loadRaw(context);
        String cleanUrl = validateServerUrl(rawUrl);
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
        JSONObject stored;
        try {
            stored = new JSONObject()
                    .put("id", entry.id)
                    .put("name", entry.name)
                    .put("url", entry.url)
                    .put("token", entry.token)
                    .put("updatedAt", entry.updatedAt);
        } catch (Exception e) {
            throw new IllegalStateException("MCP সার্ভার সেভ করা যায়নি।");
        }

        try {
            JSONArray next = new JSONArray();
            for (int i = 0; i < raw.length(); i++) {
                if (i == existingIdx) continue;
                next.put(raw.get(i));
            }
            JSONArray trimmed = new JSONArray();
            int start = next.length() >= MAX_SERVERS ? next.length() - (MAX_SERVERS - 1) : 0;
            for (int i = start; i < next.length(); i++) trimmed.put(next.get(i));
            trimmed.put(stored);
            saveRaw(context, trimmed);
        } catch (Exception e) {
            throw new IllegalStateException("MCP সার্ভার এনক্রিপ্ট করে সেভ করা যায়নি।");
        }
        return entry.toSafeMetadata();
    }

    static synchronized boolean removeServer(Context context, String idOrName) {
        String needle = idOrName == null ? "" : idOrName.trim();
        if (needle.isEmpty()) return false;
        JSONArray raw = loadRaw(context);
        JSONArray next = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < raw.length(); i++) {
            JSONObject o = raw.optJSONObject(i);
            if (o == null) continue;
            if (needle.equals(o.optString("id")) || needle.equalsIgnoreCase(o.optString("name"))) {
                removed = true;
            } else {
                next.put(o);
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

    private static synchronized McpServer findServer(Context context, String idOrQuery) {
        JSONArray raw = loadRaw(context);
        if (raw.length() == 0) return null;
        String q = idOrQuery == null ? "" : idOrQuery.trim();
        try {
            if (q.isEmpty()) return fromJson(raw.getJSONObject(raw.length() - 1));
            String low = q.toLowerCase(Locale.ROOT);
            for (int i = raw.length() - 1; i >= 0; i--) {
                JSONObject o = raw.optJSONObject(i);
                if (o == null) continue;
                if (q.equals(o.optString("id"))
                        || low.equals(o.optString("name").toLowerCase(Locale.ROOT))
                        || o.optString("name").toLowerCase(Locale.ROOT).contains(low)
                        || o.optString("url").toLowerCase(Locale.ROOT).contains(low)) {
                    return fromJson(o);
                }
            }
            return raw.length() == 1 ? fromJson(raw.getJSONObject(0)) : null;
        } catch (Exception e) {
            return null;
        }
    }

    /** Minimal Streamable-HTTP JSON-RPC MCP session. */
    private static final class Session {
        final String url;
        final String token;
        String sessionId;
        int nextId = 1;

        Session(String url, String token) {
            this.url = url;
            this.token = token;
        }

        JSONObject rpc(String method, JSONObject params, boolean notification) throws Exception {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(TIMEOUT_MS);
                conn.setReadTimeout(TIMEOUT_MS);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "application/json, text/event-stream");
                conn.setRequestProperty("User-Agent", GeminiAccess.USER_AGENT);
                if (!token.isEmpty()) conn.setRequestProperty("Authorization", "Bearer " + token);
                if (sessionId != null && !sessionId.isEmpty()) {
                    conn.setRequestProperty("Mcp-Session-Id", sessionId);
                }
                JSONObject payload = new JSONObject().put("jsonrpc", "2.0").put("method", method);
                if (!notification) payload.put("id", nextId++);
                if (params != null) payload.put("params", params);

                OutputStream os = conn.getOutputStream();
                os.write(payload.toString().getBytes(StandardCharsets.UTF_8));
                os.flush();
                os.close();

                String newSession = conn.getHeaderField("Mcp-Session-Id");
                if (newSession != null && !newSession.isEmpty()) sessionId = newSession;
                if (notification) {
                    drain(conn);
                    return null;
                }
                int code = conn.getResponseCode();
                InputStream is = (code >= 200 && code < 300) ? conn.getInputStream() : conn.getErrorStream();
                String body = readAll(is);
                if (code < 200 || code >= 300) {
                    throw new IllegalStateException("HTTP " + code);
                }
                return parseRpcBody(body);
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
    }

    private static void drain(HttpURLConnection conn) {
        try {
            InputStream is = conn.getInputStream();
            byte[] buf = new byte[1024];
            while (is.read(buf) != -1) { /* discard */ }
            is.close();
        } catch (Exception ignored) {
        }
    }

    private static String readAll(InputStream is) throws Exception {
        if (is == null) return "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) sb.append(line).append('\n');
        reader.close();
        return sb.toString();
    }

    private static JSONObject parseRpcBody(String body) throws Exception {
        if (body == null) throw new IllegalStateException("Empty MCP response");
        String trimmed = body.trim();
        if (trimmed.isEmpty()) throw new IllegalStateException("Empty MCP response");
        if (trimmed.startsWith("{")) {
            JSONObject obj = new JSONObject(trimmed);
            checkRpcError(obj);
            return obj;
        }
        // Server-sent events: take the last data: line carrying JSON.
        JSONObject last = null;
        for (String line : trimmed.split("\n")) {
            String l = line.trim();
            if (!l.startsWith("data:")) continue;
            String data = l.substring(5).trim();
            if (!data.startsWith("{")) continue;
            try {
                JSONObject obj = new JSONObject(data);
                checkRpcError(obj);
                if (obj.has("result") || obj.has("error")) last = obj;
            } catch (Exception ignored) {
            }
        }
        if (last == null) throw new IllegalStateException("No JSON-RPC payload in MCP response");
        return last;
    }

    private static void checkRpcError(JSONObject obj) {
        JSONObject err = obj.optJSONObject("error");
        if (err != null) {
            String msg = err.optString("message", "MCP error");
            throw new IllegalStateException(msg);
        }
    }

    private static Session openSession(McpServer server) throws Exception {
        String safeUrl = validateServerUrl(server.url);
        String host = new URI(safeUrl).getHost();
        if (host == null) throw new IllegalArgumentException("Invalid MCP host");
        verifyPublicDnsResolution(host);
        Session session = new Session(safeUrl, server.token);
        JSONObject clientInfo = new JSONObject()
                .put("name", "vishal-jarvis-android")
                .put("version", "2.1.1");
        JSONObject params = new JSONObject()
                .put("protocolVersion", "2025-06-18")
                .put("capabilities", new JSONObject())
                .put("clientInfo", clientInfo);
        session.rpc("initialize", params, false);
        try {
            session.rpc("notifications/initialized", new JSONObject(), true);
        } catch (Exception ignored) {
        }
        return session;
    }

    /** Discovers available tools on a saved MCP server. */
    static JSONObject discoverTools(Context context, String serverIdOrName) {
        McpServer server = findServer(context, serverIdOrName);
        if (server == null) {
            return jsonResult(false, "not_found",
                    "কোনো MCP সার্ভার সেভ করা নেই। আগে MCP Servers প্যানেলে একটি HTTPS MCP সার্ভার যোগ করো।");
        }
        try {
            Session session = openSession(server);
            JSONObject response = session.rpc("tools/list", new JSONObject(), false);
            JSONObject result = response.optJSONObject("result");
            JSONArray tools = result == null ? new JSONArray() : result.optJSONArray("tools");
            if (tools == null) tools = new JSONArray();
            JSONArray toolsArr = new JSONArray();
            for (int i = 0; i < tools.length(); i++) {
                JSONObject t = tools.optJSONObject(i);
                if (t == null) continue;
                toolsArr.put(new JSONObject()
                        .put("name", t.optString("name", ""))
                        .put("description", t.optString("description", "")));
            }
            return new JSONObject()
                    .put("ok", true)
                    .put("status", "mcp_tools")
                    .put("server", server.name)
                    .put("count", toolsArr.length())
                    .put("tools", toolsArr)
                    .put("message", "“" + server.name + "” MCP সার্ভারে " + toolsArr.length() + "টি টুল পাওয়া গেছে।");
        } catch (Exception e) {
            return jsonResult(false, "failed",
                    "MCP সার্ভার “" + server.name + "”-এর সাথে কানেক্ট করা যায়নি: " + safeError(e));
        }
    }

    /** Calls a specific tool on a saved MCP server. */
    static JSONObject callTool(Context context, String serverIdOrName, String toolName, String argsJson) {
        String cleanTool = toolName == null ? "" : toolName.trim();
        if (cleanTool.isEmpty()) {
            return jsonResult(false, "invalid", "কোন MCP টুলটি চালাতে হবে তার নাম দাও।");
        }
        McpServer server = findServer(context, serverIdOrName);
        if (server == null) {
            return jsonResult(false, "not_found",
                    "কোনো MCP সার্ভার সেভ করা নেই। আগে একটি HTTPS MCP সার্ভার যোগ করো।");
        }
        try {
            Map<String, Object> argsMap = parseArgsMap(argsJson);
            Session session = openSession(server);
            JSONObject params = new JSONObject()
                    .put("name", cleanTool)
                    .put("arguments", new JSONObject(argsMap));
            JSONObject response = session.rpc("tools/call", params, false);
            JSONObject result = response.optJSONObject("result");
            StringBuilder sb = new StringBuilder();
            JSONArray contents = result == null ? null : result.optJSONArray("content");
            if (contents != null) {
                for (int i = 0; i < contents.length(); i++) {
                    JSONObject item = contents.optJSONObject(i);
                    if (item == null) continue;
                    if ("text".equals(item.optString("type")) && !item.optString("text").isEmpty()) {
                        if (sb.length() > 0) sb.append('\n');
                        sb.append(item.optString("text"));
                    }
                }
            }
            String output = sb.toString().trim();
            if (output.length() > MAX_OUTPUT_CHARS) output = output.substring(0, MAX_OUTPUT_CHARS);
            return new JSONObject()
                    .put("ok", true)
                    .put("status", "mcp_result")
                    .put("server", server.name)
                    .put("tool", cleanTool)
                    .put("output", output)
                    .put("message", output.isEmpty() ? "“" + cleanTool + "” সম্পন্ন হয়েছে।" : output);
        } catch (Exception e) {
            return jsonResult(false, "failed",
                    "MCP টুল “" + cleanTool + "” চালানো যায়নি: " + safeError(e));
        }
    }

    private static JSONObject jsonResult(boolean ok, String status, String message) {
        try {
            return new JSONObject().put("ok", ok).put("status", status).put("message", message);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static Map<String, Object> parseArgsMap(String raw) {
        Map<String, Object> map = new LinkedHashMap<>();
        String trimmed = raw == null ? "" : raw.trim();
        if (trimmed.isEmpty()) return map;
        try {
            JSONObject obj = new JSONObject(trimmed);
            java.util.Iterator<String> keys = obj.keys();
            while (keys.hasNext()) {
                String k = keys.next();
                Object v = obj.opt(k);
                map.put(k, v == JSONObject.NULL ? null : v);
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    private static String safeError(Exception e) {
        String msg = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        msg = msg.replaceAll("(?i)Bearer\\s+\\S+", "Bearer [REDACTED]");
        return msg.length() > 180 ? msg.substring(0, 180) : msg;
    }
}
