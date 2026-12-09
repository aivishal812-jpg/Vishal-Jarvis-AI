package com.myraa.mobile

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.request.header
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.SseClientTransport
import io.modelcontextprotocol.kotlin.sdk.client.StreamableHttpClientTransport
import io.modelcontextprotocol.kotlin.sdk.types.Implementation
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import java.util.Locale
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Official Model Context Protocol (MCP) Kotlin SDK Client + Hardware-Encrypted MCP Server Vault.
 *
 * Security boundaries:
 * - Enforces HTTPS-only MCP endpoints and blocks loopback/private/link-local addresses (SSRF guard).
 * - Encrypts server credentials (optional Bearer tokens) at rest via AndroidKeyStore AES-256-GCM.
 * - Plaintext Bearer tokens NEVER appear in metadata snapshots, logs, or cloud LLM tool responses.
 */
object McpClientManager {
    private const val KEY_ALIAS = "vishal.jarvis.mcp.v1"
    private const val PREF_CIPHER = "pro.mcp_vault.cipher"
    private const val PREF_IV = "pro.mcp_vault.iv"
    private const val MAX_SERVERS = 15
    private const val TIMEOUT_MS = 20_000L
    private const val MAX_OUTPUT_CHARS = 12_000

    const val GITHUB_OFFICIAL_MCP_NAME = "GitHub Official MCP"
    const val GITHUB_OFFICIAL_MCP_URL = "https://api.githubcopilot.com/mcp/"

    /** 1-Tap official GitHub MCP server preset (reuses encrypted GitHub PAT from CredentialVault if token is blank). */
    @JvmStatic
    fun connectGitHubOfficialPreset(context: Context, rawToken: String?): JSONObject {
        val supplied = (rawToken ?: "").trim()
        val effectiveToken = if (supplied.isNotEmpty()) supplied else CredentialVault.readGithubToken(JarvisPrefs.get(context))
        return saveServer(context, GITHUB_OFFICIAL_MCP_NAME, GITHUB_OFFICIAL_MCP_URL, effectiveToken)
    }

    data class McpServer(
        val id: String,
        val name: String,
        val url: String,
        val token: String,
        val updatedAt: Long
    ) {
        fun toSafeMetadata(): JSONObject = JSONObject()
            .put("id", id)
            .put("name", name)
            .put("url", url)
            .put("hasToken", token.isNotEmpty())
            .put("updatedAt", updatedAt)
    }

    /** Strict HTTPS + SSRF URL validation (pure JVM testable). */
    @JvmStatic
    fun validateServerUrl(rawUrl: String?): String {
        val trimmed = (rawUrl ?: "").trim()
        if (trimmed.isEmpty() || trimmed.length > 512) {
            throw IllegalArgumentException("সঠিক HTTPS MCP সার্ভার URL দাও (যেমন https://example.com/mcp)।")
        }
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            throw IllegalArgumentException("অবৈধ URL ফরম্যাট। সঠিক https:// লিঙ্ক দাও।")
        }
        val scheme = (uri.scheme ?: "").lowercase(Locale.ROOT)
        if (scheme != "https") {
            throw IllegalArgumentException("নিরাপত্তার জন্য শুধুমাত্র https:// MCP সার্ভার অনুমোদিত।")
        }
        if (!uri.userInfo.isNullOrEmpty()) {
            throw IllegalArgumentException("URL-এর মধ্যে username/password রাখা যাবে না।")
        }
        val host = (uri.host ?: "").lowercase(Locale.ROOT).trimEnd('.')
        if (host.isEmpty()) {
            throw IllegalArgumentException("সঠিক হোস্টনেম সহ HTTPS URL দাও।")
        }
        if (isBlockedHostName(host)) {
            throw IllegalArgumentException("লোকাল বা প্রাইভেট নেটওয়ার্ক অ্যাড্রেস অনুমোদিত নয়। পাবলিক HTTPS MCP সার্ভার দাও।")
        }
        return uri.toASCIIString()
    }

    @JvmStatic
    fun isBlockedHostName(rawHost: String): Boolean {
        val h = rawHost.trim().lowercase(Locale.ROOT).removePrefix("[").removeSuffix("]").trimEnd('.')
        if (h.isEmpty()) return true
        if (h == "localhost" || h.endsWith(".localhost") || h.endsWith(".local") || h.endsWith(".internal")) return true
        if (h == "::1" || h == "0:0:0:0:0:0:0:1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")) return true
        val ipv4 = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$").matchEntire(h)
        if (ipv4 != null) {
            val a = ipv4.groupValues[1].toIntOrNull() ?: return true
            val b = ipv4.groupValues[2].toIntOrNull() ?: return true
            if (a == 0 || a == 10 || a == 127) return true
            if (a == 169 && b == 254) return true
            if (a == 172 && b in 16..31) return true
            if (a == 192 && b == 168) return true
            if (a == 100 && b in 64..127) return true
        }
        return false
    }

    private fun verifyPublicDnsResolution(host: String) {
        val addresses = InetAddress.getAllByName(host)
        if (addresses.isEmpty()) throw IllegalArgumentException("MCP সার্ভারের ডোমেইন খুঁজে পাওয়া যায়নি।")
        for (addr in addresses) {
            if (addr.isAnyLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
                || addr.isSiteLocalAddress || addr.isMulticastAddress
                || isBlockedHostName(addr.hostAddress ?: "")
            ) {
                throw IllegalArgumentException("প্রাইভেট বা লোকাল আইপিতে কানেকশন নিরাপত্তার কারণে ব্লক করা হয়েছে।")
            }
        }
    }

    @JvmStatic
    fun validateAndBuild(existingId: String?, rawName: String?, rawUrl: String?, rawToken: String?): McpServer {
        val url = validateServerUrl(rawUrl)
        val cleanName = (rawName ?: "").replace(Regex("[\\p{Cntrl}]"), "").trim().take(48)
        val finalName = cleanName.ifEmpty {
            try { URI(url).host ?: "MCP Server" } catch (_: Exception) { "MCP Server" }
        }
        val cleanToken = (rawToken ?: "").replace(Regex("[\\r\\n\\p{Cntrl}]"), "").trim().take(512)
        val id = if (!existingId.isNullOrBlank()) existingId.trim() else "mcp-${UUID.randomUUID().toString().substring(0, 7)}"
        return McpServer(id, finalName, url, cleanToken, System.currentTimeMillis())
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore")
        store.load(null)
        if (store.containsAlias(KEY_ALIAS)) return store.getKey(KEY_ALIAS, null) as SecretKey
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    @Synchronized
    private fun loadRaw(context: Context): JSONArray {
        val prefs = JarvisPrefs.get(context)
        if (!prefs.contains(PREF_CIPHER) || !prefs.contains(PREF_IV)) return JSONArray()
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            val iv = Base64.decode(prefs.getString(PREF_IV, ""), Base64.NO_WRAP)
            val ct = Base64.decode(prefs.getString(PREF_CIPHER, ""), Base64.NO_WRAP)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            JSONArray(String(cipher.doFinal(ct), StandardCharsets.UTF_8))
        } catch (_: Exception) {
            JSONArray()
        }
    }

    @Synchronized
    private fun saveRaw(context: Context, arr: JSONArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val ct = cipher.doFinal(arr.toString().toByteArray(StandardCharsets.UTF_8))
        JarvisPrefs.get(context).edit()
            .putString(PREF_CIPHER, Base64.encodeToString(ct, Base64.NO_WRAP))
            .putString(PREF_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .commit()
    }

    private fun fromJson(o: JSONObject): McpServer = McpServer(
        id = o.optString("id", ""),
        name = o.optString("name", ""),
        url = o.optString("url", ""),
        token = o.optString("token", ""),
        updatedAt = o.optLong("updatedAt", 0L)
    )

    /** Safe public metadata only (NEVER includes plaintext Bearer tokens). */
    @JvmStatic
    @Synchronized
    fun listSafeMetadata(context: Context): JSONArray {
        val raw = loadRaw(context)
        val out = JSONArray()
        for (i in raw.length() - 1 downTo 0) {
            val o = raw.optJSONObject(i) ?: continue
            out.put(fromJson(o).toSafeMetadata())
        }
        return out
    }

    @JvmStatic
    @Synchronized
    fun saveServer(context: Context, rawName: String?, rawUrl: String?, rawToken: String?): JSONObject {
        val raw = loadRaw(context)
        val cleanUrl = validateServerUrl(rawUrl)
        var existingId: String? = null
        var existingIdx = -1
        for (i in 0 until raw.length()) {
            val o = raw.optJSONObject(i) ?: continue
            if (cleanUrl.equals(o.optString("url", ""), ignoreCase = true)) {
                existingId = o.optString("id", "")
                existingIdx = i
                break
            }
        }
        val entry = validateAndBuild(existingId, rawName, cleanUrl, rawToken)
        val stored = JSONObject()
            .put("id", entry.id)
            .put("name", entry.name)
            .put("url", entry.url)
            .put("token", entry.token)
            .put("updatedAt", entry.updatedAt)

        val next = JSONArray()
        for (i in 0 until raw.length()) {
            if (i == existingIdx) continue
            next.put(raw.get(i))
        }
        val trimmed = JSONArray()
        val start = if (next.length() >= MAX_SERVERS) next.length() - (MAX_SERVERS - 1) else 0
        for (i in start until next.length()) trimmed.put(next.get(i))
        trimmed.put(stored)
        saveRaw(context, trimmed)
        return entry.toSafeMetadata()
    }

    @JvmStatic
    @Synchronized
    fun removeServer(context: Context, idOrName: String?): Boolean {
        val needle = (idOrName ?: "").trim()
        if (needle.isEmpty()) return false
        val raw = loadRaw(context)
        val next = JSONArray()
        var removed = false
        for (i in 0 until raw.length()) {
            val o = raw.optJSONObject(i) ?: continue
            if (needle == o.optString("id") || needle.equals(o.optString("name"), ignoreCase = true)) {
                removed = true
            } else {
                next.put(o)
            }
        }
        if (removed) {
            try { saveRaw(context, next) } catch (_: Exception) {}
        }
        return removed
    }

    @Synchronized
    private fun findServer(context: Context, idOrQuery: String?): McpServer? {
        val raw = loadRaw(context)
        if (raw.length() == 0) return null
        val q = (idOrQuery ?: "").trim()
        if (q.isEmpty()) return fromJson(raw.getJSONObject(raw.length() - 1))
        val low = q.lowercase(Locale.ROOT)
        for (i in raw.length() - 1 downTo 0) {
            val o = raw.optJSONObject(i) ?: continue
            if (q == o.optString("id") || low == o.optString("name").lowercase(Locale.ROOT)
                || o.optString("name").lowercase(Locale.ROOT).contains(low)
                || o.optString("url").lowercase(Locale.ROOT).contains(low)
            ) {
                return fromJson(o)
            }
        }
        return if (raw.length() == 1) fromJson(raw.getJSONObject(0)) else null
    }

    private suspend fun <T> withMcpClient(server: McpServer, block: suspend (Client) -> T): T {
        val safeUrl = validateServerUrl(server.url)
        val host = URI(safeUrl).host ?: throw IllegalArgumentException("Invalid MCP host")
        verifyPublicDnsResolution(host)

        val httpClient = HttpClient(CIO) {
            install(SSE)
            followRedirects = false
        }
        val client = Client(
            clientInfo = Implementation(name = "vishal-jarvis-android", version = "2.1.1")
        )
        return try {
            try {
                val streamable = StreamableHttpClientTransport(
                    client = httpClient,
                    url = safeUrl,
                    requestBuilder = {
                        if (server.token.isNotEmpty()) header("Authorization", "Bearer ${server.token}")
                    }
                )
                client.connect(streamable)
            } catch (_: Exception) {
                // Automatic fallback to legacy SSE MCP transport if server uses /sse
                val sse = SseClientTransport(
                    client = httpClient,
                    urlString = safeUrl,
                    requestBuilder = {
                        if (server.token.isNotEmpty()) header("Authorization", "Bearer ${server.token}")
                    }
                )
                client.connect(sse)
            }
            block(client)
        } finally {
            try { client.close() } catch (_: Exception) {}
            try { httpClient.close() } catch (_: Exception) {}
        }
    }

    /** Discovers available tools on a saved MCP server via official MCP Kotlin SDK. */
    @JvmStatic
    fun discoverTools(context: Context, serverIdOrName: String?): JSONObject {
        val server = findServer(context, serverIdOrName)
            ?: return JSONObject().put("ok", false).put("status", "not_found")
                .put("message", "কোনো MCP সার্ভার সেভ করা নেই। আগে MCP Servers প্যানেলে একটি HTTPS MCP সার্ভার যোগ করো।")
        return try {
            runBlocking(Dispatchers.IO) {
                withTimeout(TIMEOUT_MS) {
                    withMcpClient(server) { client ->
                        val listed = client.listTools()
                        val toolsArr = JSONArray()
                        for (t in listed.tools) {
                            toolsArr.put(
                                JSONObject()
                                    .put("name", t.name)
                                    .put("description", t.description ?: "")
                            )
                        }
                        JSONObject()
                            .put("ok", true)
                            .put("status", "mcp_tools")
                            .put("server", server.name)
                            .put("count", toolsArr.length())
                            .put("tools", toolsArr)
                            .put("message", "“${server.name}” MCP সার্ভারে ${toolsArr.length()}টি টুল পাওয়া গেছে।")
                    }
                }
            }
        } catch (e: Exception) {
            JSONObject()
                .put("ok", false)
                .put("status", "failed")
                .put("message", "MCP সার্ভার “${server.name}”-এর সাথে কানেক্ট করা যায়নি: ${safeError(e)}")
        }
    }

    /** Calls a specific tool on a saved MCP server via official MCP Kotlin SDK. */
    @JvmStatic
    fun callTool(context: Context, serverIdOrName: String?, toolName: String?, argsJson: String?): JSONObject {
        val cleanTool = (toolName ?: "").trim()
        if (cleanTool.isEmpty()) {
            return JSONObject().put("ok", false).put("status", "invalid")
                .put("message", "কোন MCP টুলটি চালাতে হবে তার নাম দাও।")
        }
        val server = findServer(context, serverIdOrName)
            ?: return JSONObject().put("ok", false).put("status", "not_found")
                .put("message", "কোনো MCP সার্ভার সেভ করা নেই। আগে একটি HTTPS MCP সার্ভার যোগ করো।")
        val argsMap = parseArgsMap(argsJson)
        return try {
            runBlocking(Dispatchers.IO) {
                withTimeout(TIMEOUT_MS) {
                    withMcpClient(server) { client ->
                        val res = client.callTool(name = cleanTool, arguments = argsMap)
                        val sb = StringBuilder()
                        val contents = res?.content ?: emptyList()
                        for (item in contents) {
                            if (item is TextContent && !item.text.isNullOrEmpty()) {
                                if (sb.isNotEmpty()) sb.append("\n")
                                sb.append(item.text)
                            }
                        }
                        val output = sb.toString().trim().take(MAX_OUTPUT_CHARS)
                        JSONObject()
                            .put("ok", true)
                            .put("status", "mcp_result")
                            .put("server", server.name)
                            .put("tool", cleanTool)
                            .put("output", output)
                            .put("message", if (output.isEmpty()) "“$cleanTool” সম্পন্ন হয়েছে।" else output)
                    }
                }
            }
        } catch (e: Exception) {
            JSONObject()
                .put("ok", false)
                .put("status", "failed")
                .put("message", "MCP টুল “$cleanTool” চালানো যায়নি: ${safeError(e)}")
        }
    }

    private fun parseArgsMap(raw: String?): Map<String, Any?> {
        val trimmed = (raw ?: "").trim()
        if (trimmed.isEmpty()) return emptyMap()
        return try {
            val obj = JSONObject(trimmed)
            val map = LinkedHashMap<String, Any?>()
            val it = obj.keys()
            while (it.hasNext()) {
                val k = it.next()
                val v = obj.opt(k)
                map[k] = if (v == JSONObject.NULL) null else v
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun safeError(e: Exception): String {
        val msg = (e.message ?: e.javaClass.simpleName).replace(Regex("Bearer\\s+\\S+", RegexOption.IGNORE_CASE), "Bearer [REDACTED]")
        return msg.take(180)
    }
}
