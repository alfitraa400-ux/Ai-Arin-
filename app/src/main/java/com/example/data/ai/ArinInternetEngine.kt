package com.example.data.ai

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.InetAddress
import java.net.URI
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class NetworkConnectivityStatus(
    val isOnline: Boolean,
    val transportLabel: String,
    val detail: String
)

data class InternetSourceItem(
    val title: String,
    val snippet: String,
    val url: String,
    val provider: String
)

data class InternetSearchResult(
    val ok: Boolean,
    val query: String,
    val summary: String,
    val sources: List<InternetSourceItem> = emptyList(),
    val providerUsed: String = "",
    val errorMessage: String? = null
)

open class ArinInternetEngine(
    private val context: Context? = null,
    private val client: OkHttpClient = defaultClient()
) {

    open fun checkConnectivity(): NetworkConnectivityStatus {
        val ctx = context ?: return NetworkConnectivityStatus(
            isOnline = true,
            transportLabel = "Jaringan",
            detail = "Mode server aktif (status jaringan perangkat tidak diperiksa)."
        )
        return runCatching {
            val cm = ctx.getSystemService(ConnectivityManager::class.java)
                ?: return@runCatching NetworkConnectivityStatus(false, "Offline", OFFLINE_MESSAGE)
            val network = cm.activeNetwork
                ?: return@runCatching NetworkConnectivityStatus(false, "Offline", OFFLINE_MESSAGE)
            val caps = cm.getNetworkCapabilities(network)
                ?: return@runCatching NetworkConnectivityStatus(false, "Offline", OFFLINE_MESSAGE)
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
            if (!hasInternet || (!isValidated && !isVpn)) {
                return@runCatching NetworkConnectivityStatus(false, "Offline", OFFLINE_MESSAGE)
            }
            val transport = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Seluler"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                isVpn -> "VPN"
                else -> "Internet"
            }
            NetworkConnectivityStatus(
                isOnline = true,
                transportLabel = transport,
                detail = "Terhubung ke internet ($transport)."
            )
        }.getOrElse {
            NetworkConnectivityStatus(false, "Offline", OFFLINE_MESSAGE)
        }
    }

    open suspend fun measureLatencyMs(): Long? = withContext(Dispatchers.IO) {
        val status = checkConnectivity()
        if (!status.isOnline) return@withContext null
        val targets = listOf(
            "https://clients3.google.com/generate_204",
            "https://id.wikipedia.org/w/api.php?action=query&meta=siteinfo&format=json"
        )
        for (target in targets) {
            val measured = runCatching {
                val start = System.currentTimeMillis()
                val req = Request.Builder()
                    .url(target)
                    .header("User-Agent", USER_AGENT)
                    .head()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code in 200..399) (System.currentTimeMillis() - start).coerceAtLeast(1L) else null
                }
            }.getOrNull()
            if (measured != null) return@withContext measured
        }
        null
    }

    fun registerConnectivityCallback(
        onAvailable: (NetworkConnectivityStatus) -> Unit,
        onLost: () -> Unit
    ): () -> Unit {
        val ctx = context ?: return {}
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: android.net.Network) {
                val status = checkConnectivity()
                if (status.isOnline) onAvailable(status) else onLost()
            }

            override fun onCapabilitiesChanged(
                network: android.net.Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val status = checkConnectivity()
                if (status.isOnline) onAvailable(status) else onLost()
            }

            override fun onLost(network: android.net.Network) {
                onLost()
            }

            override fun onUnavailable() {
                onLost()
            }
        }
        return try {
            cm.registerDefaultNetworkCallback(callback)
            val unregister: () -> Unit = { runCatching { cm.unregisterNetworkCallback(callback) } }
            unregister
        } catch (_: Exception) {
            {}
        }
    }

    fun observeConnectivity(): Flow<NetworkConnectivityStatus> = callbackFlow {
        trySend(checkConnectivity())
        val unregister = registerConnectivityCallback(
            onAvailable = { status -> trySend(status) },
            onLost = { trySend(checkConnectivity()) }
        )
        awaitClose { unregister() }
    }.distinctUntilChanged()

    open suspend fun searchLive(rawQuery: String): InternetSearchResult = withContext(Dispatchers.IO) {
        val trimmed = rawQuery.trim()
        if (trimmed.isBlank()) {
            return@withContext InternetSearchResult(
                ok = false,
                query = "",
                summary = "Kata kunci pencarian kosong.",
                errorMessage = "Kata kunci pencarian wajib diisi."
            )
        }

        val url = extractFirstUrl(trimmed)
        if (url != null) {
            return@withContext fetchUrlSummary(url)
        }

        val cleanedQuery = stripSearchPrefix(trimmed)
        if (cleanedQuery.isBlank()) {
            return@withContext InternetSearchResult(
                ok = false,
                query = trimmed,
                summary = "Silakan tulis topik atau URL yang ingin dicari di internet.",
                errorMessage = "Topik pencarian kosong."
            )
        }

        val status = checkConnectivity()
        if (!status.isOnline) {
            return@withContext InternetSearchResult(
                ok = false,
                query = cleanedQuery,
                summary = OFFLINE_MESSAGE,
                errorMessage = OFFLINE_MESSAGE
            )
        }

        // 1. Live weather query via Open-Meteo (free, real-time, no API key)
        if (isWeatherQuery(cleanedQuery)) {
            val weatherResult = fetchOpenMeteoWeather(cleanedQuery)
            if (weatherResult != null && weatherResult.ok) {
                return@withContext weatherResult
            }
        }

        // 2. Real web search via Wikipedia (ID -> EN) + DuckDuckGo Instant Answer
        val sources = mutableListOf<InternetSourceItem>()
        val wikiId = runCatching { searchWikipedia(cleanedQuery, "id") }.getOrNull().orEmpty()
        sources.addAll(wikiId)
        val ddg = runCatching { searchDuckDuckGo(cleanedQuery) }.getOrNull().orEmpty()
        sources.addAll(ddg)
        if (sources.isEmpty()) {
            val wikiEn = runCatching { searchWikipedia(cleanedQuery, "en") }.getOrNull().orEmpty()
            sources.addAll(wikiEn)
        }

        if (sources.isEmpty()) {
            val googleLink = "https://www.google.com/search?q=${encode(cleanedQuery)}"
            return@withContext InternetSearchResult(
                ok = false,
                query = cleanedQuery,
                summary = "Aku sudah mencoba mencari \"$cleanedQuery\" di internet (Wikipedia & DuckDuckGo), namun belum menemukan ringkasan langsung. Kamu bisa buka tautan pencarian berikut di browser:\n$googleLink",
                sources = listOf(
                    InternetSourceItem(
                        title = "Cari \"$cleanedQuery\" di Google",
                        snippet = "Buka hasil web lengkap di browser perangkat.",
                        url = googleLink,
                        provider = "Web Link"
                    )
                ),
                providerUsed = "Wikipedia/DuckDuckGo",
                errorMessage = "Ringkasan langsung tidak ditemukan"
            )
        }

        val uniqueSources = sources.distinctBy { it.url.ifBlank { it.title } }.take(4)
        val summaryBuilder = StringBuilder()
        summaryBuilder.append("Hasil pencarian internet untuk \"$cleanedQuery\":\n\n")
        uniqueSources.forEachIndexed { idx, src ->
            summaryBuilder.append("${idx + 1}. ${src.title} (${src.provider})\n")
            if (src.snippet.isNotBlank()) {
                summaryBuilder.append("${src.snippet}\n")
            }
            if (src.url.isNotBlank()) {
                summaryBuilder.append("${src.url}\n")
            }
            if (idx != uniqueSources.lastIndex) summaryBuilder.append("\n")
        }

        InternetSearchResult(
            ok = true,
            query = cleanedQuery,
            summary = summaryBuilder.toString().trim(),
            sources = uniqueSources,
            providerUsed = uniqueSources.map { it.provider }.distinct().joinToString(" + ")
        )
    }

    open suspend fun fetchUrlSummary(rawUrl: String): InternetSearchResult = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!isSafePublicHttpUrl(url)) {
            return@withContext InternetSearchResult(
                ok = false,
                query = url,
                summary = "URL \"$url\" tidak diizinkan. Gunakan tautan web publik berawalan https:// atau http://.",
                errorMessage = "URL tidak aman atau tidak valid"
            )
        }

        val status = checkConnectivity()
        if (!status.isOnline) {
            return@withContext InternetSearchResult(
                ok = false,
                query = url,
                summary = OFFLINE_MESSAGE,
                errorMessage = OFFLINE_MESSAGE
            )
        }

        return@withContext runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use InternetSearchResult(
                        ok = false,
                        query = url,
                        summary = "Gagal membuka halaman (HTTP ${response.code}): $url",
                        errorMessage = "HTTP ${response.code}"
                    )
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                val rawBody = readLimitedBody(response, MAX_BODY_BYTES)
                val (title, snippet) = if (contentType.contains("json")) {
                    url to rawBody.replace(Regex("\\s+"), " ").trim().take(750)
                } else {
                    extractHtmlTitleAndText(rawBody, fallbackTitle = url)
                }
                val finalSummary = if (snippet.isBlank()) {
                    "Halaman \"$title\" berhasil diakses dari internet, tetapi teks utamanya minimal atau membutuhkan JavaScript.\n$url"
                } else {
                    "Ringkasan dari \"$title\":\n\n$snippet\n\nSumber: $url"
                }
                InternetSearchResult(
                    ok = true,
                    query = url,
                    summary = finalSummary,
                    sources = listOf(
                        InternetSourceItem(
                            title = title,
                            snippet = snippet.take(280),
                            url = url,
                            provider = "Web Reader"
                        )
                    ),
                    providerUsed = "Web Reader"
                )
            }
        }.getOrElse { err ->
            InternetSearchResult(
                ok = false,
                query = url,
                summary = "Gagal mengakses internet untuk \"$url\": ${err.localizedMessage ?: "koneksi terputus"}.",
                errorMessage = err.localizedMessage ?: "koneksi terputus"
            )
        }
    }

    private fun searchWikipedia(query: String, lang: String): List<InternetSourceItem> {
        val searchUrl = "https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=${encode(query)}&srlimit=3&utf8=1&format=json"
        val req = Request.Builder().url(searchUrl).header("User-Agent", USER_AGENT).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = readLimitedBody(resp, MAX_BODY_BYTES)
            val arr = JSONObject(body).optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            val results = mutableListOf<InternetSourceItem>()
            for (i in 0 until minOf(arr.length(), 3)) {
                val item = arr.optJSONObject(i) ?: continue
                val title = item.optString("title").trim()
                val rawSnippet = item.optString("snippet")
                val cleanSnippet = stripHtml(rawSnippet).take(320)
                if (title.isNotBlank()) {
                    val wikiUrl = "https://$lang.wikipedia.org/wiki/${encode(title.replace(" ", "_"))}"
                    results += InternetSourceItem(
                        title = title,
                        snippet = cleanSnippet,
                        url = wikiUrl,
                        provider = "Wikipedia ${lang.uppercase()}"
                    )
                }
            }
            return results
        }
    }

    private fun searchDuckDuckGo(query: String): List<InternetSourceItem> {
        val url = "https://api.duckduckgo.com/?q=${encode(query)}&format=json&no_html=1&skip_disambig=1"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = readLimitedBody(resp, MAX_BODY_BYTES)
            val json = JSONObject(body)
            val results = mutableListOf<InternetSourceItem>()

            val abstractText = json.optString("AbstractText").trim()
            val abstractUrl = json.optString("AbstractURL").trim()
            val heading = json.optString("Heading").trim().ifBlank { query }
            if (abstractText.isNotBlank()) {
                results += InternetSourceItem(
                    title = heading,
                    snippet = abstractText.take(360),
                    url = abstractUrl,
                    provider = "DuckDuckGo"
                )
            }

            val topics = json.optJSONArray("RelatedTopics")
            if (topics != null) {
                for (i in 0 until minOf(topics.length(), 5)) {
                    if (results.size >= 3) break
                    val t = topics.optJSONObject(i) ?: continue
                    val text = t.optString("Text").trim()
                    val firstUrl = t.optString("FirstURL").trim()
                    if (text.isNotBlank() && firstUrl.isNotBlank()) {
                        results += InternetSourceItem(
                            title = text.substringBefore(" - ").take(64).ifBlank { query },
                            snippet = text.take(280),
                            url = firstUrl,
                            provider = "DuckDuckGo"
                        )
                    }
                }
            }
            return results
        }
    }

    private fun fetchOpenMeteoWeather(query: String): InternetSearchResult? {
        val city = extractWeatherCity(query)
        return runCatching {
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=${encode(city)}&count=1&language=id&format=json"
            val geoReq = Request.Builder().url(geoUrl).header("User-Agent", USER_AGENT).get().build()
            val (lat, lon, resolvedName) = client.newCall(geoReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = readLimitedBody(resp, MAX_BODY_BYTES)
                val first = JSONObject(body).optJSONArray("results")?.optJSONObject(0) ?: return null
                val name = first.optString("name", city)
                val country = first.optString("country", "")
                Triple(
                    first.getDouble("latitude"),
                    first.getDouble("longitude"),
                    if (country.isNotBlank()) "$name, $country" else name
                )
            }

            val weatherUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
            val weatherReq = Request.Builder().url(weatherUrl).header("User-Agent", USER_AGENT).get().build()
            client.newCall(weatherReq).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = readLimitedBody(resp, MAX_BODY_BYTES)
                val current = JSONObject(body).optJSONObject("current") ?: return null
                val temp = current.optDouble("temperature_2m")
                val humidity = current.optInt("relative_humidity_2m")
                val wind = current.optDouble("wind_speed_10m")
                val code = current.optInt("weather_code", -1)
                val condition = describeWmoCode(code)

                val summary = "Cuaca terkini di $resolvedName:\n" +
                    "• Kondisi: $condition\n" +
                    "• Suhu: $temp °C\n" +
                    "• Kelembapan: $humidity%\n" +
                    "• Angin: $wind km/jam"
                InternetSearchResult(
                    ok = true,
                    query = query,
                    summary = summary,
                    sources = listOf(
                        InternetSourceItem(
                            title = "Cuaca $resolvedName",
                            snippet = "$condition, $temp °C, kelembapan $humidity%, angin $wind km/jam",
                            url = "https://open-meteo.com/",
                            provider = "Open-Meteo"
                        )
                    ),
                    providerUsed = "Open-Meteo"
                )
            }
        }.getOrNull()
    }

    private fun readLimitedBody(response: okhttp3.Response, maxBytes: Int): String {
        val stream = response.body?.byteStream() ?: return ""
        val buffer = ByteArray(4096)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (total < maxBytes) {
            val read = stream.read(buffer, 0, minOf(buffer.size, maxBytes - total))
            if (read <= 0) break
            out.write(buffer, 0, read)
            total += read
        }
        return out.toString(Charsets.UTF_8.name())
    }

    companion object {
        const val OFFLINE_MESSAGE = "Tidak ada koneksi internet. Silakan periksa jaringan Anda."
        private const val USER_AGENT = "ArinAI/1.0 (Android; Internet Engine)"
        private const val MAX_BODY_BYTES = 128 * 1024

        private val URL_REGEX = Regex("""https?://[^\s<>"'()]+""", RegexOption.IGNORE_CASE)

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .callTimeout(18, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .build()

        fun extractFirstUrl(text: String): String? =
            URL_REGEX.find(text)?.value?.trimEnd('.', ',', ';', ')', ']')

        fun stripSearchPrefix(input: String): String =
            input.replace(
                Regex("""^(cari di internet|cari info|cari web|cari|browsing|browse|buka web|cek internet|googling|google)\s*[:\-]?\s*""", RegexOption.IGNORE_CASE),
                ""
            ).trim()

        fun isWeatherQuery(lowerInput: String): Boolean {
            val lower = lowerInput.lowercase()
            return lower.contains("cuaca") || lower.contains("weather") || lower.contains("prakiraan cuaca")
        }

        fun extractWeatherCity(input: String): String {
            val cleaned = input
                .replace(
                    Regex("""\b(cek|bagaimana|gimana|info|prakiraan|cuaca|weather|di|kota|hari ini|sekarang|terkini|dong|ya)\b""", RegexOption.IGNORE_CASE),
                    " "
                )
                .replace("?", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            return cleaned.ifBlank { "Jakarta" }
        }

        fun isSafePublicHttpUrl(rawUrl: String): Boolean {
            val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "http" && scheme != "https") return false
            val host = uri.host?.lowercase()?.trim() ?: return false
            if (host.isBlank()) return false
            if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) return false
            if (host == "0.0.0.0" || host == "::1" || host.startsWith("127.")) return false
            if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("169.254.")) return false
            if (Regex("""^172\.(1[6-9]|2\d|3[0-1])\.""").containsMatchIn(host)) return false

            // If literal IPv4/IPv6, verify via InetAddress without triggering unexpected DNS crashes
            if (Regex("""^[0-9.:]+$""").matches(host)) {
                val addr = runCatching { InetAddress.getByName(host) }.getOrNull() ?: return false
                if (addr.isLoopbackAddress || addr.isLinkLocalAddress || addr.isSiteLocalAddress || addr.isAnyLocalAddress) {
                    return false
                }
            }
            return true
        }

        fun extractHtmlTitleAndText(html: String, fallbackTitle: String = "Halaman Web"): Pair<String, String> {
            val titleMatch = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)
            val title = titleMatch?.groupValues?.get(1)?.let { stripHtml(it) }?.ifBlank { fallbackTitle } ?: fallbackTitle

            val withoutNoise = html
                .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("""<noscript[^>]*>.*?</noscript>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("""<svg[^>]*>.*?</svg>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), " ")
                .replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), " ")
            val text = stripHtml(withoutNoise).take(750)
            return title.take(120) to text
        }

        fun stripHtml(input: String): String =
            input
                .replace(Regex("<[^>]+>"), " ")
                .replace("&amp;", "&")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&nbsp;", " ")
                .replace(Regex("\\s+"), " ")
                .trim()

        private fun encode(value: String): String =
            URLEncoder.encode(value, Charsets.UTF_8.name())

        private fun describeWmoCode(code: Int): String = when (code) {
            0 -> "Cerah"
            1 -> "Sebagian cerah"
            2 -> "Berawan sebagian"
            3 -> "Berawan"
            45, 48 -> "Berkabut"
            51, 53, 55 -> "Gerimis"
            61, 63, 65 -> "Hujan"
            66, 67 -> "Hujan dingin"
            71, 73, 75, 77 -> "Salju"
            80, 81, 82 -> "Hujan deras singkat"
            95, 96, 99 -> "Badai petir"
            else -> "Kondisi umum"
        }
    }
}
