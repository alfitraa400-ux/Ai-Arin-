package com.example.server

import android.content.Context
import com.example.model.ArinExpression
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Konfigurasi pembagian peran antara:
 * - APK Arin (HP): Tampilan Arin, tombol pengaturan, avatar ringan, kirim/terima data
 * - Server AI Arin: Otak AI, Memori, Emosi, TTS suara, Koneksi TikTok
 */
data class ArinClientConfig(
    val isRemoteMode: Boolean = false,
    val remoteServerUrl: String = DEFAULT_REMOTE_URL,
    val remoteApiToken: String = "",
    val lightweightAvatar: Boolean = false,
    val performanceMode: ArinPerformanceMode = ArinPerformanceMode.AUTO
) {
    val normalizedUrl: String
        get() {
            val raw = remoteServerUrl.trim().trimEnd('/')
            if (raw.isBlank()) return DEFAULT_REMOTE_URL
            return if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
                raw
            } else if (raw.startsWith("127.") || raw.startsWith("192.168.") || raw.startsWith("10.") || raw.startsWith("localhost")) {
                "http://$raw"
            } else {
                "https://$raw"
            }
        }

    companion object {
        const val DEFAULT_REMOTE_URL = "http://127.0.0.1:8080"
        const val CUSTOM_DOMAIN_URL = "https://arin-ai.com"
    }
}

data class RemoteServerStatus(
    val online: Boolean,
    val latencyMs: Long = 0L,
    val serverUrl: String = "",
    val activeModules: Int = 0,
    val memoriesCount: Int = 0,
    val emotionLabel: String = "",
    val tikTokConnected: Boolean = false,
    val errorMessage: String? = null
)

data class RemoteChatResponse(
    val replyText: String,
    val expression: ArinExpression,
    val routeLabel: String,
    val totalTimeMs: Long
)

class ArinClientConfigStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): ArinClientConfig = ArinClientConfig(
        isRemoteMode = prefs.getBoolean(KEY_REMOTE_MODE, false),
        remoteServerUrl = prefs.getString(KEY_REMOTE_URL, ArinClientConfig.DEFAULT_REMOTE_URL)
            ?: ArinClientConfig.DEFAULT_REMOTE_URL,
        remoteApiToken = prefs.getString(KEY_REMOTE_TOKEN, "") ?: "",
        lightweightAvatar = prefs.getBoolean(KEY_LIGHTWEIGHT_AVATAR, false),
        performanceMode = ArinPerformanceMode.fromNameOrDefault(
            prefs.getString(KEY_PERFORMANCE_MODE, ArinPerformanceMode.AUTO.name)
        )
    )

    fun save(config: ArinClientConfig) {
        prefs.edit()
            .putBoolean(KEY_REMOTE_MODE, config.isRemoteMode)
            .putString(KEY_REMOTE_URL, config.normalizedUrl)
            .putString(KEY_REMOTE_TOKEN, config.remoteApiToken.trim())
            .putBoolean(KEY_LIGHTWEIGHT_AVATAR, config.lightweightAvatar)
            .putString(KEY_PERFORMANCE_MODE, config.performanceMode.name)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "arin_client_config"
        private const val KEY_REMOTE_MODE = "is_remote_mode"
        private const val KEY_REMOTE_URL = "remote_server_url"
        private const val KEY_REMOTE_TOKEN = "remote_api_token"
        private const val KEY_LIGHTWEIGHT_AVATAR = "lightweight_avatar"
        private const val KEY_PERFORMANCE_MODE = "performance_mode"
    }
}

/**
 * Lightweight OkHttp client used by APK Arin (HP) to send & receive data
 * with an external Server AI Arin (Otak AI, Memori, Emosi, TTS, Koneksi TikTok).
 */
class ArinRemoteServerClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .callTimeout(22, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private fun Request.Builder.withOptionalAuth(token: String): Request.Builder {
        val clean = token.trim()
        if (clean.isNotEmpty()) {
            header("Authorization", "Bearer $clean")
        }
        return this
    }

    suspend fun checkServer(config: ArinClientConfig): RemoteServerStatus = withContext(Dispatchers.IO) {
        val base = config.normalizedUrl
        val start = System.currentTimeMillis()
        runCatching {
            val req = Request.Builder()
                .url("$base/status")
                .get()
                .withOptionalAuth(config.remoteApiToken)
                .build()
            client.newCall(req).execute().use { res ->
                val latency = (System.currentTimeMillis() - start).coerceAtLeast(1L)
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext RemoteServerStatus(
                        online = false,
                        latencyMs = latency,
                        serverUrl = base,
                        errorMessage = "HTTP ${res.code}"
                    )
                }
                val json = JSONObject(body)
                val counts = json.optJSONObject("counts")
                val services = json.optJSONObject("serverServices")
                RemoteServerStatus(
                    online = true,
                    latencyMs = latency,
                    serverUrl = base,
                    activeModules = counts?.optInt("activeModules", 0) ?: json.optInt("activeModules", 0),
                    memoriesCount = counts?.optInt("memories", 0) ?: json.optInt("memoriesCount", 0),
                    emotionLabel = services?.optString("emosi", "").orEmpty(),
                    tikTokConnected = services?.optBoolean("koneksiTikTok", false) == true
                )
            }
        }.getOrElse { err ->
            val msg = if (err is java.net.UnknownHostException) {
                "Domain $base belum terhubung ke server aktif (pastikan domain & DNS sudah diarahkan ke hosting/VPS)."
            } else {
                err.localizedMessage ?: "Server tidak dapat dijangkau"
            }
            RemoteServerStatus(
                online = false,
                latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                serverUrl = base,
                errorMessage = msg
            )
        }
    }

    suspend fun sendChat(config: ArinClientConfig, message: String): Result<RemoteChatResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bodyJson = JSONObject().put("message", message).toString()
                val req = Request.Builder()
                    .url("${config.normalizedUrl}/chat")
                    .post(bodyJson.toRequestBody(jsonMediaType))
                    .withOptionalAuth(config.remoteApiToken)
                    .build()
                client.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        error("Server AI Arin membalas HTTP ${res.code}")
                    }
                    val json = JSONObject(raw)
                    RemoteChatResponse(
                        replyText = json.optString("reply", ""),
                        expression = ArinExpression.fromNameOrDefault(json.optString("expression", "SENANG")),
                        routeLabel = json.optString("route", "☁️ Server AI Arin"),
                        totalTimeMs = json.optLong("totalTimeMs", 0L)
                    )
                }
            }
        }

    suspend fun setEmotion(config: ArinClientConfig, expression: ArinExpression): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bodyJson = JSONObject().put("expression", expression.name).toString()
                val req = Request.Builder()
                    .url("${config.normalizedUrl}/emotion")
                    .post(bodyJson.toRequestBody(jsonMediaType))
                    .withOptionalAuth(config.remoteApiToken)
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) error("HTTP ${res.code}")
                }
            }
        }

    suspend fun triggerServerTts(
        config: ArinClientConfig,
        text: String,
        expression: ArinExpression
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bodyJson = JSONObject()
                .put("text", text)
                .put("expression", expression.name)
                .toString()
            val req = Request.Builder()
                .url("${config.normalizedUrl}/tts")
                .post(bodyJson.toRequestBody(jsonMediaType))
                .withOptionalAuth(config.remoteApiToken)
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) error("HTTP ${res.code}")
            }
        }
    }
}
