package com.example.live

import android.util.Log
import com.example.model.ArinExpression
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class LiveEventType(val label: String) {
    CHAT("Chat"),
    GIFT("Gift"),
    FOLLOW("Follow"),
    LIKE("Like"),
    SHARE("Share"),
    JOIN("Gabung")
}

enum class LiveConnectionStatus(val label: String) {
    DISCONNECTED("Terputus"),
    CONNECTING("Menghubungkan…"),
    CONNECTED("Terhubung"),
    ERROR("Gagal Terhubung")
}

data class LiveEvent(
    val id: String = "${System.currentTimeMillis()}_${(100..999).random()}",
    val type: LiveEventType,
    val uniqueId: String,
    val nickname: String,
    val message: String = "",
    val giftName: String = "",
    val repeatCount: Int = 1,
    val coinValue: Int = 0,
    val likeCount: Int = 1,
    val source: String = "tikfinity_ws",
    val timestampMs: Long = System.currentTimeMillis()
) {
    val displayName: String
        get() = nickname.ifBlank { uniqueId.ifBlank { "Penonton" } }
}

data class LiveViewerProfile(
    val uniqueId: String,
    val nickname: String,
    val chatCount: Int = 0,
    val giftCount: Int = 0,
    val totalCoins: Int = 0,
    val likeCount: Int = 0,
    val isFollower: Boolean = false,
    val lastMessage: String = "",
    val lastSeenMs: Long = System.currentTimeMillis()
)

enum class ArinCoreStage(val icon: String, val title: String, val shortLabel: String) {
    CHAT_UNDERSTANDING("💬", "Chat Understanding", "Chat"),
    MEMORY_ENGINE("🧠", "Memory Engine", "Memory"),
    REASONING_ENGINE("🤔", "Reasoning Engine", "Reasoning"),
    EMOTION_ENGINE("😊", "Emotion Engine", "Emotion"),
    DECISION_ENGINE("🎯", "Decision Engine", "Decision"),
    RESPONSE_ENGINE("✍️", "Response Engine", "Response")
}

data class ArinCoreStep(
    val stage: ArinCoreStage,
    val detail: String,
    val completed: Boolean = true
)

data class ArinCoreTrace(
    val steps: List<ArinCoreStep>,
    val voiceToneSummary: String,
    val avatarCue: String,
    val totalMs: Long
)

data class LiveFeedEntry(
    val event: LiveEvent,
    val arinReply: String = "",
    val arinExpression: ArinExpression = ArinExpression.SENANG,
    val repliedAtMs: Long = 0L,
    val routeLabel: String = "",
    val spokeViaTts: Boolean = false,
    val coreTrace: ArinCoreTrace? = null
)

data class LiveSessionStats(
    val totalChats: Int = 0,
    val totalGifts: Int = 0,
    val totalFollows: Int = 0,
    val totalLikes: Int = 0,
    val totalJoins: Int = 0,
    val totalCoins: Int = 0,
    val totalReplies: Int = 0
)

data class LiveConnectorConfig(
    val wsUrl: String = DEFAULT_TIKFINITY_WS_URL,
    val autoReconnect: Boolean = true,
    val autoSpeakTts: Boolean = true,
    val replyChat: Boolean = true,
    val replyGift: Boolean = true,
    val replyFollow: Boolean = true,
    val replyLike: Boolean = false,
    val replyJoin: Boolean = true,
    val rememberViewers: Boolean = true,
    val hostPersonaNote: String = "Ramah, ceria, seru seperti host TikTok LIVE Indonesia"
) {
    companion object {
        const val DEFAULT_TIKFINITY_WS_URL = "ws://127.0.0.1:21213/"
    }
}

data class LiveConnectorState(
    val status: LiveConnectionStatus = LiveConnectionStatus.DISCONNECTED,
    val wsUrl: String = LiveConnectorConfig.DEFAULT_TIKFINITY_WS_URL,
    val lastError: String? = null,
    val connectedAtMs: Long = 0L,
    val receivedCount: Int = 0,
    val lastEventAtMs: Long = 0L,
    val isProcessingReply: Boolean = false,
    val activeViewerName: String = "",
    val activeReplyText: String = "",
    val activeCoreStage: ArinCoreStage? = null
)

/**
 * Connects Arin directly to TikFinity Desktop WebSocket (e.g. ws://127.0.0.1:21213/)
 * and parses TikTok LIVE events (Chat, Gift, Follow, Like, Share, Join).
 */
class ArinLiveConnector(
    private val scope: CoroutineScope,
    private val onEventReceived: (LiveEvent) -> Unit
) {
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null
    private var reconnectJob: Job? = null
    private var manuallyDisconnected = true
    private var currentAutoReconnect = true
    private var currentUrl = LiveConnectorConfig.DEFAULT_TIKFINITY_WS_URL

    private val _state = MutableStateFlow(LiveConnectorState())
    val state: StateFlow<LiveConnectorState> = _state.asStateFlow()

    fun connect(wsUrl: String, autoReconnect: Boolean = true) {
        val trimmed = wsUrl.trim().ifBlank { LiveConnectorConfig.DEFAULT_TIKFINITY_WS_URL }
        if (!trimmed.startsWith("ws://") && !trimmed.startsWith("wss://")) {
            _state.value = _state.value.copy(
                status = LiveConnectionStatus.ERROR,
                wsUrl = trimmed,
                lastError = "URL WebSocket harus diawali ws:// atau wss:// (contoh: ws://192.168.1.10:21213/)"
            )
            return
        }

        manuallyDisconnected = false
        currentAutoReconnect = autoReconnect
        currentUrl = trimmed
        reconnectJob?.cancel()
        closeSocketSilently()

        _state.value = _state.value.copy(
            status = LiveConnectionStatus.CONNECTING,
            wsUrl = trimmed,
            lastError = null
        )

        val request = try {
            Request.Builder().url(trimmed).build()
        } catch (e: Exception) {
            _state.value = _state.value.copy(
                status = LiveConnectionStatus.ERROR,
                lastError = "Format URL tidak valid: ${e.message}"
            )
            return
        }

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _state.value = _state.value.copy(
                    status = LiveConnectionStatus.CONNECTED,
                    connectedAtMs = System.currentTimeMillis(),
                    lastError = null
                )
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val parsed = parseTikFinityEvent(text, source = "tikfinity_ws")
                if (parsed != null) {
                    _state.value = _state.value.copy(
                        receivedCount = _state.value.receivedCount + 1,
                        lastEventAtMs = parsed.timestampMs
                    )
                    onEventReceived(parsed)
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(1000, null)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (this@ArinLiveConnector.webSocket === webSocket) {
                    this@ArinLiveConnector.webSocket = null
                }
                _state.value = _state.value.copy(
                    status = LiveConnectionStatus.DISCONNECTED,
                    lastError = if (!manuallyDisconnected && reason.isNotBlank()) reason else null
                )
                scheduleReconnectIfNeeded()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (this@ArinLiveConnector.webSocket === webSocket) {
                    this@ArinLiveConnector.webSocket = null
                }
                val message = t.message?.takeIf { it.isNotBlank() }
                    ?: "Tidak bisa terhubung ke TikFinity di $currentUrl"
                Log.w(TAG, "TikFinity WebSocket failure: $message")
                _state.value = _state.value.copy(
                    status = LiveConnectionStatus.ERROR,
                    lastError = message
                )
                scheduleReconnectIfNeeded()
            }
        })
    }

    fun disconnect() {
        manuallyDisconnected = true
        reconnectJob?.cancel()
        reconnectJob = null
        closeSocketSilently()
        _state.value = _state.value.copy(
            status = LiveConnectionStatus.DISCONNECTED,
            lastError = null
        )
    }

    fun updateProcessingState(
        processing: Boolean,
        viewerName: String = "",
        replyText: String = "",
        activeStage: ArinCoreStage? = null
    ) {
        _state.value = _state.value.copy(
            isProcessingReply = processing,
            activeViewerName = viewerName.ifBlank { _state.value.activeViewerName },
            activeReplyText = replyText.ifBlank { _state.value.activeReplyText },
            activeCoreStage = activeStage
        )
    }

    fun markExternalEventReceived(event: LiveEvent) {
        _state.value = _state.value.copy(
            receivedCount = _state.value.receivedCount + 1,
            lastEventAtMs = event.timestampMs
        )
    }

    private fun scheduleReconnectIfNeeded() {
        if (manuallyDisconnected || !currentAutoReconnect) return
        reconnectJob?.cancel()
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(RECONNECT_DELAY_MS)
            if (!manuallyDisconnected) {
                connect(currentUrl, autoReconnect = currentAutoReconnect)
            }
        }
    }

    private fun closeSocketSilently() {
        val old = webSocket
        webSocket = null
        runCatching { old?.close(1000, "closed") }
    }

    fun release() {
        disconnect()
        runCatching { client.dispatcher.executorService.shutdown() }
    }

    companion object {
        private const val TAG = "ArinLiveConnector"
        private const val RECONNECT_DELAY_MS = 4500L

        /**
         * Parses both TikFinity Desktop WebSocket envelope:
         *   { "event": "chat"|"gift"|"follow"|"like"|"share"|"join", "data": { ... } }
         * and flat webhook payloads sent to POST /live/event.
         */
        fun parseTikFinityEvent(rawJson: String, source: String = "tikfinity_ws"): LiveEvent? {
            val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
            val rawType = root.optString("event")
                .ifBlank { root.optString("type") }
                .ifBlank { root.optString("eventType") }
                .trim()
                .lowercase()
            val payload = root.optJSONObject("data") ?: root

            val type = when (rawType) {
                "chat", "comment", "message", "msg" -> LiveEventType.CHAT
                "gift", "rose", "present" -> LiveEventType.GIFT
                "follow", "follower", "new_follower" -> LiveEventType.FOLLOW
                "like", "likes", "tap" -> LiveEventType.LIKE
                "share" -> LiveEventType.SHARE
                "join", "member", "enter" -> LiveEventType.JOIN
                else -> {
                    when {
                        payload.has("giftName") || payload.has("gift_name") -> LiveEventType.GIFT
                        payload.has("comment") || payload.has("message") -> LiveEventType.CHAT
                        payload.has("likeCount") -> LiveEventType.LIKE
                        else -> return null
                    }
                }
            }

            val userObj = payload.optJSONObject("user")
            val uniqueId = payload.optString("uniqueId")
                .ifBlank { payload.optString("username") }
                .ifBlank { payload.optString("user_id") }
                .ifBlank { userObj?.optString("uniqueId").orEmpty() }
                .trim()
                .removePrefix("@")

            val nickname = payload.optString("nickname")
                .ifBlank { payload.optString("displayName") }
                .ifBlank { payload.optString("name") }
                .ifBlank { userObj?.optString("nickname").orEmpty() }
                .ifBlank { uniqueId }
                .trim()

            val message = payload.optString("comment")
                .ifBlank { payload.optString("message") }
                .ifBlank { payload.optString("text") }
                .trim()

            val giftName = payload.optString("giftName")
                .ifBlank { payload.optString("gift_name") }
                .ifBlank { payload.optString("gift") }
                .ifBlank { if (type == LiveEventType.GIFT) "Gift" else "" }
                .trim()

            val repeatCount = payload.optInt("repeatCount", 0)
                .takeIf { it > 0 }
                ?: payload.optInt("count", 1).coerceAtLeast(1)

            val diamondCount = payload.optInt("diamondCount", 0)
                .takeIf { it > 0 }
                ?: payload.optInt("coins", 0)
                    .takeIf { it > 0 }
                ?: payload.optInt("coinValue", 0)

            val likeCount = payload.optInt("likeCount", 0)
                .takeIf { it > 0 }
                ?: payload.optInt("totalLikeCount", 0)
                    .takeIf { it > 0 }
                ?: payload.optInt("count", 1).coerceAtLeast(1)

            // Ignore empty chat messages
            if (type == LiveEventType.CHAT && message.isBlank()) return null

            return LiveEvent(
                type = type,
                uniqueId = uniqueId.ifBlank { nickname.lowercase().replace(Regex("\\s+"), "_") },
                nickname = nickname.ifBlank { "Penonton" },
                message = message,
                giftName = giftName,
                repeatCount = repeatCount,
                coinValue = diamondCount * repeatCount,
                likeCount = likeCount,
                source = source
            )
        }
    }
}
