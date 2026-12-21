package com.gfs.iyango.data.update

import com.gfs.iyango.data.network.sharedOkHttpClientBuilder
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Dns
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * 面向应用更新链路的轻量加密 DNS（DoH）解析器：
 * - 主源使用阿里公共 DNS (`dns.alidns.com/resolve`)，备源使用腾讯 DNSPod (`doh.pub/resolve`)；
 * - DoH 端点域名本身通过官方固定引导 IP 直连，绕过运营商 DNS 污染且保持完整 TLS SNI 与证书校验；
 * - 命中缓存直接返回，所有 DoH 不可用或针对本机/内网/纯 IP 地址时无缝回退至系统 DNS。
 */
internal class UpdateDohDns(
    private val dohFetcher: (endpoint: String, hostname: String, recordType: String) -> String?,
    private val systemDns: Dns = Dns.SYSTEM,
    private val nowMillis: () -> Long = { System.currentTimeMillis() },
    private val endpoints: List<String> = DEFAULT_DOH_ENDPOINTS,
) : Dns {

    private data class CacheEntry(
        val addresses: List<InetAddress>,
        val expiresAtMillis: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    override fun lookup(hostname: String): List<InetAddress> {
        val clean = hostname.trim().lowercase(Locale.ROOT).trimEnd('.')
        if (clean.isEmpty()) throw UnknownHostException("Empty hostname")
        if (shouldBypassDoh(clean)) {
            return systemDns.lookup(hostname)
        }

        val now = nowMillis()
        cache[clean]?.takeIf { it.expiresAtMillis > now && it.addresses.isNotEmpty() }?.let {
            return it.addresses
        }

        val resolved = resolveViaDoh(clean)
        if (resolved != null && resolved.addresses.isNotEmpty()) {
            cache[clean] = CacheEntry(
                addresses = resolved.addresses,
                expiresAtMillis = now + resolved.ttlSeconds * 1_000L,
            )
            return resolved.addresses
        }

        return systemDns.lookup(hostname)
    }

    private fun resolveViaDoh(hostname: String): DohParsedAnswer? {
        for (recordType in RECORD_TYPES) {
            for (endpoint in endpoints) {
                val body = runCatching { dohFetcher(endpoint, hostname, recordType) }.getOrNull()
                    ?: continue
                val parsed = parseDohJsonAnswers(body, hostname)
                if (parsed != null && parsed.addresses.isNotEmpty()) {
                    return parsed
                }
            }
        }
        return null
    }

    internal companion object {
        private const val MIN_TTL_SECONDS = 30L
        private const val MAX_TTL_SECONDS = 600L
        private val RECORD_TYPES = listOf("A", "AAAA")

        val DEFAULT_DOH_ENDPOINTS = listOf(
            "https://dns.alidns.com/resolve",
            "https://doh.pub/resolve",
        )

        private val BOOTSTRAP_HOSTS = setOf("dns.alidns.com", "doh.pub")
        private val IPV4_LITERAL_REGEX = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")
        private val IPV6_CHARS_REGEX = Regex("^[0-9a-fA-F:]+$")
        private val DOH_JSON = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        val shared: UpdateDohDns by lazy {
            UpdateDohDns(dohFetcher = ::defaultDohFetch)
        }

        private val bootstrapDns: Dns = Dns { hostname ->
            when (hostname.trim().lowercase(Locale.ROOT)) {
                "dns.alidns.com" -> listOf(
                    InetAddress.getByAddress("dns.alidns.com", byteArrayOf(223.toByte(), 5, 5, 5)),
                    InetAddress.getByAddress("dns.alidns.com", byteArrayOf(223.toByte(), 6, 6, 6)),
                )

                "doh.pub" -> listOf(
                    InetAddress.getByAddress("doh.pub", byteArrayOf(119, 29, 29, 29)),
                    InetAddress.getByAddress("doh.pub", byteArrayOf(1, 12, 12, 12)),
                )

                else -> Dns.SYSTEM.lookup(hostname)
            }
        }

        private val bootstrapClient: OkHttpClient by lazy {
            sharedOkHttpClientBuilder()
                .dns(bootstrapDns)
                .connectTimeout(2_500, TimeUnit.MILLISECONDS)
                .readTimeout(2_500, TimeUnit.MILLISECONDS)
                .callTimeout(3_000, TimeUnit.MILLISECONDS)
                .followRedirects(false)
                .followSslRedirects(false)
                .build()
        }

        internal fun shouldBypassDoh(hostname: String): Boolean {
            val clean = hostname.trim().lowercase(Locale.ROOT).trimEnd('.')
            if (clean.isEmpty()) return true
            if (clean == "localhost" || clean.endsWith(".local") || clean.endsWith(".lan")) return true
            if (clean in BOOTSTRAP_HOSTS) return true
            if (IPV4_LITERAL_REGEX.matches(clean)) return true
            if (clean.contains(':') && IPV6_CHARS_REGEX.matches(clean)) return true
            return false
        }

        private fun defaultDohFetch(endpoint: String, hostname: String, recordType: String): String? {
            val url = endpoint.toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("name", hostname)
                ?.addQueryParameter("type", recordType)
                ?.build()
                ?: return null
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/dns-json, application/json")
                .get()
                .build()
            return bootstrapClient.newCall(request).execute().use { res ->
                if (!res.isSuccessful) return null
                res.body.string()
            }
        }

        internal fun parseDohJsonAnswers(jsonText: String, hostname: String): DohParsedAnswer? {
            if (jsonText.isBlank()) return null
            val root = runCatching { DOH_JSON.parseToJsonElement(jsonText) as? JsonObject }.getOrNull()
                ?: return null
            val status = root["Status"]?.jsonPrimitive?.intOrNull ?: 0
            if (status != 0) return null
            val answers = root["Answer"] as? JsonArray ?: return null

            val addresses = ArrayList<InetAddress>()
            val seenIps = LinkedHashSet<String>()
            var minTtl = MAX_TTL_SECONDS
            for (element in answers) {
                val obj = element as? JsonObject ?: continue
                val type = obj["type"]?.jsonPrimitive?.intOrNull ?: continue
                // 跳过 CNAME (type=5) 等中间记录，仅采纳 A (1) 与 AAAA (28) 地址记录。
                if (type != 1 && type != 28) continue
                val data = obj["data"]?.jsonPrimitive?.content?.trim().orEmpty()
                if (data.isEmpty() || !seenIps.add(data)) continue
                val addr = parseNumericInetAddress(hostname, data) ?: continue
                addresses += addr
                val ttl = obj["TTL"]?.jsonPrimitive?.longOrNull
                if (ttl != null && ttl > 0L && ttl < minTtl) {
                    minTtl = ttl
                }
            }
            if (addresses.isEmpty()) return null
            return DohParsedAnswer(
                addresses = addresses,
                ttlSeconds = minTtl.coerceIn(MIN_TTL_SECONDS, MAX_TTL_SECONDS),
            )
        }

        internal fun parseNumericInetAddress(hostname: String, literal: String): InetAddress? {
            val clean = literal.trim()
            if (IPV4_LITERAL_REGEX.matches(clean)) {
                val parts = clean.split('.')
                if (parts.size != 4) return null
                val bytes = ByteArray(4)
                for (i in 0 until 4) {
                    val v = parts[i].toIntOrNull() ?: return null
                    if (v !in 0..255) return null
                    bytes[i] = v.toByte()
                }
                return runCatching { InetAddress.getByAddress(hostname, bytes) }.getOrNull()
            }
            if (clean.contains(':') && IPV6_CHARS_REGEX.matches(clean)) {
                val raw = runCatching { InetAddress.getByName(clean).address }.getOrNull() ?: return null
                return runCatching { InetAddress.getByAddress(hostname, raw) }.getOrNull()
            }
            return null
        }
    }
}

internal data class DohParsedAnswer(
    val addresses: List<InetAddress>,
    val ttlSeconds: Long,
)
