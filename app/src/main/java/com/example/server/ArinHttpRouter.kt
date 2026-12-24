package com.example.server

import com.example.data.ai.ArinAiRequest
import com.example.data.ai.MciArinEngine
import com.example.data.ai.TimeCalendarBrain
import com.example.data.local.ArinRepository
import com.example.live.ArinLiveConnector
import com.example.live.ArinLiveEngine
import com.example.model.ArinCoreCatalog
import com.example.model.ArinExpression
import com.example.model.MessageSender
import org.json.JSONArray
import org.json.JSONObject

class ArinHttpRouter(
    private val repository: ArinRepository,
    private val aiEngine: MciArinEngine,
    private val activeUserIdProvider: () -> String?,
    private val serverStateProvider: () -> HttpServerState,
    private val onDataMutated: () -> Unit,
    private val liveConnector: ArinLiveConnector? = null,
    private val liveEngine: ArinLiveEngine? = null,
    private val currentExpressionProvider: () -> ArinExpression = { ArinExpression.SENANG },
    private val onEmotionChanged: (ArinExpression) -> Unit = {},
    private val onSpeakTtsRequested: (text: String, expression: ArinExpression) -> Unit = { _, _ -> },
    private val internetEngine: com.example.data.ai.ArinInternetEngine = com.example.data.ai.ArinInternetEngine()
) {
    suspend fun route(req: ArinHttpRequest): ArinHttpResponse {
        val userId = activeUserIdProvider()
            ?: return ArinHttpResponse(503, ArinLocalHttpServer.jsonError("Workspace server belum siap"))

        return when (req.path) {
            "/", "/status" -> if (req.method == "GET") handleStatus(userId) else methodNotAllowed()
            "/health" -> if (req.method == "GET") handleHealth(userId) else methodNotAllowed()
            "/folders" -> if (req.method == "GET") handleFolders(userId) else methodNotAllowed()
            "/memories" -> when (req.method) {
                "GET" -> handleGetMemories(userId, req.queryParams)
                "POST" -> handlePostMemory(userId, req.body)
                else -> methodNotAllowed()
            }
            "/memories/cleanup" -> if (req.method == "POST") handleCleanupMemories(userId) else methodNotAllowed()
            "/knowledge" -> when (req.method) {
                "GET" -> handleGetKnowledge(userId)
                "POST" -> handlePostKnowledge(userId, req.body)
                else -> methodNotAllowed()
            }
            "/modules" -> if (req.method == "GET") handleGetModules(userId) else methodNotAllowed()
            "/modules/toggle" -> if (req.method == "POST") handleToggleModule(userId, req.body) else methodNotAllowed()
            "/config" -> if (req.method == "GET") handleGetConfig() else methodNotAllowed()
            "/logs" -> if (req.method == "GET") handleGetLogs(req.queryParams) else methodNotAllowed()
            "/backup" -> if (req.method == "POST") handleCreateBackup(userId) else methodNotAllowed()
            "/chat", "/api/chat" -> if (req.method == "POST") handleChat(userId, req.body) else methodNotAllowed()
            "/emotion" -> when (req.method) {
                "GET" -> handleGetEmotion()
                "POST" -> handlePostEmotion(req.body)
                else -> methodNotAllowed()
            }
            "/tts" -> if (req.method == "POST") handlePostTts(req.body) else methodNotAllowed()
            "/live/status" -> if (req.method == "GET") handleLiveStatus() else methodNotAllowed()
            "/live/event" -> if (req.method == "POST") handleLiveEvent(req.body) else methodNotAllowed()
            "/live/connect" -> if (req.method == "POST") handleLiveConnect(req.body) else methodNotAllowed()
            "/live/disconnect" -> if (req.method == "POST") handleLiveDisconnect() else methodNotAllowed()
            "/internet/status" -> if (req.method == "GET") handleInternetStatus(req.queryParams) else methodNotAllowed()
            "/internet/search" -> if (req.method == "POST") handleInternetSearch(req.body) else methodNotAllowed()
            else -> ArinHttpResponse(
                404,
                JSONObject()
                    .put("ok", false)
                    .put("error", "Endpoint '${req.path}' tidak ditemukan")
                    .put("availableEndpoints", JSONArray(SUPPORTED_ENDPOINT_PATHS))
                    .toString(2)
            )
        }
    }

    private suspend fun handleStatus(userId: String): ArinHttpResponse {
        val state = serverStateProvider()
        val stats = repository.computeStorageStats(userId)
        val modules = repository.getBrainModulesSnapshot(userId)
        val memories = repository.getMemoriesSnapshot(userId)
        val knowledge = repository.getKnowledgeEntriesSnapshot(userId)
        val uptimeSec = if (state.isRunning && state.startedAtMs > 0L) {
            (System.currentTimeMillis() - state.startedAtMs) / 1000L
        } else 0L

        val json = JSONObject().apply {
            put("ok", true)
            put("serverName", "Arin Server Hub")
            put("version", ArinCoreCatalog.ARIN_VERSION)
            put("running", state.isRunning)
            put("baseUrl", state.baseUrl)
            put("port", state.port)
            put("allowLan", state.allowLan)
            put("authRequired", state.apiToken.isNotBlank())
            put("uptimeSeconds", uptimeSec)
            put("totalRequests", state.requestCount)
            put("storage", JSONObject().apply {
                put("usedBytes", stats.usedBytes)
                put("usedMB", String.format("%.2f", stats.usedBytes / (1024.0 * 1024.0)))
                put("quotaBytes", stats.targetQuotaBytes)
                put("quotaLabel", "100 GB")
                put("cacheBytes", stats.cacheBytes)
                put("logLines", stats.logLinesCount)
                put("serverFolderCount", stats.arinServerFolders.size)
            })
            put("counts", JSONObject().apply {
                put("activeModules", modules.count { it.enabled })
                put("totalModules", modules.size)
                put("memories", memories.size)
                put("knowledge", knowledge.size)
            })
            put("ultimateMemory", JSONObject().apply {
                val b = stats.memoryBuckets
                put("quotaLabel", "100 GB")
                put("namaPenonton", b?.namaPenontonCount ?: 0)
                put("riwayatChat", b?.riwayatChatCount ?: 0)
                put("kebiasaanPengguna", b?.kebiasaanPenggunaCount ?: 0)
                put("autoLearned", b?.autoLearnedCount ?: 0)
                put("importantChats", b?.importantChatCount ?: 0)
                put("autoLearningActive", true)
            })
            put("serverServices", JSONObject().apply {
                put("otakAi", true)
                put("memori", true)
                put("emosi", currentExpressionProvider().labelId)
                put("ttsSuara", true)
                put("koneksiTikTok", liveConnector?.state?.value?.status == com.example.live.LiveConnectionStatus.CONNECTED)
                val net = internetEngine.checkConnectivity()
                put("geminiKeyDetected", com.example.data.ai.GeminiApiOnlineGateway.isApiKeyConfigured())
                put("geminiModel", com.example.data.ai.GeminiApiOnlineGateway.PRIMARY_GEMINI_MODEL)
                put("firebaseAiLogicEnabled", true)
                put("firebaseAiPrimaryModel", com.example.cloud.ArinFirebaseAiGateway.PRIMARY_MODEL)
                put("firebaseAiFallbackModel", com.example.cloud.ArinFirebaseAiGateway.FALLBACK_MODEL)
                put("internetOnline", net.isOnline)
                put("internetTransport", net.transportLabel)
                put("firewallActive", true)
                put("blockedSpamRequests", state.blockedRequestsCount)
            })
            put("endpoints", JSONArray(SUPPORTED_ENDPOINT_PATHS))
        }
        return ArinHttpResponse(200, json.toString(2))
    }

    private suspend fun handleHealth(userId: String): ArinHttpResponse {
        val stats = repository.computeStorageStats(userId)
        val modules = repository.getBrainModulesSnapshot(userId)
        val ok = stats.arinServerFolders.size >= ArinCoreCatalog.arinServerSubfolders.size && modules.isNotEmpty()
        val json = JSONObject().apply {
            put("ok", ok)
            put("status", if (ok) "healthy" else "degraded")
            put("database", "online")
            put("serverFolders", stats.arinServerFolders.size)
            put("modulesLoaded", modules.size)
            put("timestamp", System.currentTimeMillis())
        }
        return ArinHttpResponse(200, json.toString(2))
    }

    private suspend fun handleFolders(userId: String): ArinHttpResponse {
        val stats = repository.computeStorageStats(userId)
        fun toArr(list: List<com.example.model.ArinFolderStat>): JSONArray {
            val arr = JSONArray()
            list.forEach { f ->
                arr.put(JSONObject().apply {
                    put("name", f.name)
                    put("path", f.path)
                    put("fileCount", f.fileCount)
                    put("sizeBytes", f.sizeBytes)
                })
            }
            return arr
        }
        val json = JSONObject().apply {
            put("ok", true)
            put("arinServer", toArr(stats.arinServerFolders))
            put("arinMemory", toArr(stats.arinMemoryFolders))
            put("arinAi", toArr(stats.arinAiFolders))
        }
        return ArinHttpResponse(200, json.toString(2))
    }

    private suspend fun handleGetMemories(userId: String, query: Map<String, String>): ArinHttpResponse {
        val limit = query["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 50
        val list = repository.getMemoriesSnapshot(userId).take(limit)
        val arr = JSONArray()
        list.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("category", m.category)
                put("content", m.content)
                put("priority", m.priority)
                put("source", m.sourceType)
                put("compressed", m.isCompressed)
                put("updatedAt", m.updatedAt)
            })
        }
        return ArinHttpResponse(200, JSONObject().put("ok", true).put("count", list.size).put("items", arr).toString(2))
    }

    private suspend fun handlePostMemory(userId: String, body: String): ArinHttpResponse {
        val obj = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Body JSON tidak valid"))
        val content = obj.optString("content").trim()
        if (content.isBlank()) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'content' wajib diisi"))
        }
        val category = obj.optString("category", "Catatan").ifBlank { "Catatan" }
        val priority = obj.optInt("priority", 3).coerceIn(1, 5)
        val updated = repository.upsertMemory(userId, category, content, priority, "http_api")
        val actionLabel = if (updated) "Perbarui Memori Lama" else "Simpan Memori Baru"
        repository.appendSystemLog("HTTP_API", "POST /memories ($actionLabel) kategori '$category'.")
        onDataMutated()
        return ArinHttpResponse(
            201,
            JSONObject()
                .put("ok", true)
                .put("message", "Memori berhasil disimpan ke server")
                .put("action", actionLabel)
                .put("updatedExisting", updated)
                .put("category", category)
                .put("priority", priority)
                .toString(2)
        )
    }

    private suspend fun handleCleanupMemories(userId: String): ArinHttpResponse {
        val (spamRemoved, mergedCount) = repository.deduplicateAndCleanMemories(userId)
        onDataMutated()
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("spamRemoved", spamRemoved)
                .put("mergedCount", mergedCount)
                .toString(2)
        )
    }

    private suspend fun handleGetKnowledge(userId: String): ArinHttpResponse {
        val list = repository.getKnowledgeEntriesSnapshot(userId)
        val arr = JSONArray()
        list.forEach { k ->
            arr.put(JSONObject().apply {
                put("id", k.id)
                put("domain", k.domain)
                put("title", k.title)
                put("content", k.content)
                put("source", k.source)
                put("updatedAt", k.updatedAt)
            })
        }
        return ArinHttpResponse(200, JSONObject().put("ok", true).put("count", list.size).put("items", arr).toString(2))
    }

    private suspend fun handlePostKnowledge(userId: String, body: String): ArinHttpResponse {
        val obj = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Body JSON tidak valid"))
        val title = obj.optString("title").trim()
        val content = obj.optString("content").trim()
        if (title.isBlank() || content.isBlank()) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'title' dan 'content' wajib diisi"))
        }
        val domain = obj.optString("domain", "Umum").ifBlank { "Umum" }
        val source = obj.optString("source", "HTTP API").ifBlank { "HTTP API" }
        repository.upsertKnowledgeEntry(userId, domain, title, content, source)
        repository.appendSystemLog("HTTP_API", "POST /knowledge menyimpan '$title'.")
        onDataMutated()
        return ArinHttpResponse(
            201,
            JSONObject()
                .put("ok", true)
                .put("message", "Pengetahuan berhasil disimpan ke KnowledgeDB")
                .put("title", title)
                .toString(2)
        )
    }

    private suspend fun handleGetModules(userId: String): ArinHttpResponse {
        val modules = repository.getBrainModulesSnapshot(userId)
        val arr = JSONArray()
        modules.forEach { m ->
            arr.put(JSONObject().apply {
                put("moduleId", m.moduleId)
                put("name", m.name)
                put("category", m.category)
                put("enabled", m.enabled)
                put("custom", m.isCustom)
                put("version", m.version)
            })
        }
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("active", modules.count { it.enabled })
                .put("total", modules.size)
                .put("modules", arr)
                .toString(2)
        )
    }

    private suspend fun handleToggleModule(userId: String, body: String): ArinHttpResponse {
        val obj = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Body JSON tidak valid"))
        if (!obj.has("moduleId") || !obj.has("enabled")) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'moduleId' dan 'enabled' wajib diisi"))
        }
        val moduleId = obj.optInt("moduleId")
        val enabled = obj.optBoolean("enabled")
        repository.setBrainModuleEnabled(userId, moduleId, enabled)
        repository.appendSystemLog("HTTP_API", "POST /modules/toggle id=$moduleId enabled=$enabled")
        onDataMutated()
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("moduleId", moduleId)
                .put("enabled", enabled)
                .toString(2)
        )
    }

    private suspend fun handleGetConfig(): ArinHttpResponse {
        val serverCfg = runCatching { JSONObject(repository.readConfigJson("SERVER")) }.getOrElse { JSONObject() }
        val sanitizedServerCfg = JSONObject(serverCfg.toString()).apply {
            if (optString("apiToken").isNotBlank()) put("apiToken", "***HIDDEN***")
        }
        val mciCfg = runCatching { JSONObject(repository.readConfigJson("MCI")) }.getOrElse { JSONObject() }
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("serverConfig", sanitizedServerCfg)
                .put("mciConfig", mciCfg)
                .toString(2)
        )
    }

    private suspend fun handleGetLogs(query: Map<String, String>): ArinHttpResponse {
        val limit = query["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 60
        val lines = repository.readSystemLogs(limit)
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("count", lines.size)
                .put("lines", JSONArray(lines))
                .toString(2)
        )
    }

    private suspend fun handleCreateBackup(userId: String): ArinHttpResponse {
        val file = repository.createBackup(userId)
        repository.appendSystemLog("HTTP_API", "POST /backup membuat arsip ${file.name}")
        onDataMutated()
        return ArinHttpResponse(
            201,
            JSONObject()
                .put("ok", true)
                .put("fileName", file.name)
                .put("sizeBytes", file.length())
                .put("location", "ArinServer/BackupServer/${file.name}")
                .toString(2)
        )
    }

    private suspend fun handleChat(userId: String, body: String): ArinHttpResponse {
        val obj = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Body JSON tidak valid"))
        val message = obj.optString("message").trim()
        if (message.isBlank()) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'message' wajib diisi"))
        }
        val activeSettings = repository.getSettingsSnapshot(userId)
        repository.addMessage(userId, MessageSender.USER, message, ArinExpression.BERPIKIR)
        val response = aiEngine.generateReply(
            ArinAiRequest(
                userId = userId,
                userMessage = message,
                inputSource = "http_api",
                settings = activeSettings,
                memories = repository.getMemoriesSnapshot(userId),
                learnedKnowledge = repository.getLearnedSnapshot(userId),
                knowledgeEntries = repository.getKnowledgeEntriesSnapshot(userId),
                brainModules = repository.getBrainModulesSnapshot(userId),
                recentHistory = repository.getRecentMessages(userId),
                clock = TimeCalendarBrain.nowSnapshot()
            )
        )
        repository.addMessage(
            userId = userId,
            sender = MessageSender.ARIN,
            text = response.replyText,
            expression = response.expression,
            isPlaceholderAi = response.isPlaceholderResponse,
            routeSource = response.routeSource.label
        )
        repository.appendSystemLog("HTTP_API", "POST /chat diproses via ${response.routeSource.label}")
        onDataMutated()
        val statusCode = if (!response.errorMessage.isNullOrBlank()) {
            (response.httpStatusCode ?: 502).takeIf { it in 400..599 } ?: 502
        } else {
            200
        }
        val payload = JSONObject()
            .put("ok", response.errorMessage.isNullOrBlank())
            .put("reply", response.replyText)
            .put("route", response.routeSource.label)
            .put("expression", response.expression.name)
            .put("emotionLabel", response.expression.labelId)
            .put("rateMultiplier", response.expression.rateMultiplier.toDouble())
            .put("pitchMultiplier", response.expression.pitchMultiplier.toDouble())
            .put("totalTimeMs", response.mciTrace?.totalTimeMs ?: 0L)
        if (!response.errorMessage.isNullOrBlank()) {
            payload.put("error", response.errorMessage)
            payload.put("statusCode", response.httpStatusCode ?: statusCode)
        }
        return ArinHttpResponse(statusCode, payload.toString(2))
    }

    private fun handleGetEmotion(): ArinHttpResponse {
        val expr = currentExpressionProvider()
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("expression", expr.name)
                .put("label", expr.labelId)
                .put("emoji", expr.badgeEmoji)
                .put("rateMultiplier", expr.rateMultiplier.toDouble())
                .put("pitchMultiplier", expr.pitchMultiplier.toDouble())
                .toString(2)
        )
    }

    private fun handlePostEmotion(body: String): ArinHttpResponse {
        val json = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("JSON tidak valid"))
        val rawExpr = json.optString("expression", "").trim()
        if (rawExpr.isBlank()) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'expression' wajib diisi"))
        }
        val expr = ArinExpression.fromNameOrDefault(rawExpr)
        onEmotionChanged(expr)
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("expression", expr.name)
                .put("label", expr.labelId)
                .put("emoji", expr.badgeEmoji)
                .toString(2)
        )
    }

    private fun handlePostTts(body: String): ArinHttpResponse {
        val json = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("JSON tidak valid"))
        val text = json.optString("text", "").trim()
        if (text.isBlank()) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'text' wajib diisi"))
        }
        val expr = json.optString("expression", "").takeIf { it.isNotBlank() }
            ?.let { ArinExpression.fromNameOrDefault(it) }
            ?: currentExpressionProvider()
        onEmotionChanged(expr)
        onSpeakTtsRequested(text, expr)
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("spoken", true)
                .put("expression", expr.name)
                .put("rateMultiplier", expr.rateMultiplier.toDouble())
                .put("pitchMultiplier", expr.pitchMultiplier.toDouble())
                .toString(2)
        )
    }

    private fun handleLiveConnect(body: String): ArinHttpResponse {
        val connector = liveConnector
            ?: return ArinHttpResponse(503, ArinLocalHttpServer.jsonError("Koneksi TikTok belum tersedia"))
        val json = parseJsonBody(body) ?: JSONObject()
        val wsUrl = json.optString("wsUrl", com.example.live.LiveConnectorConfig.DEFAULT_TIKFINITY_WS_URL)
            .trim()
            .ifBlank { com.example.live.LiveConnectorConfig.DEFAULT_TIKFINITY_WS_URL }
        val autoReconnect = json.optBoolean("autoReconnect", true)
        connector.connect(wsUrl, autoReconnect = autoReconnect)
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("status", connector.state.value.status.name)
                .put("wsUrl", wsUrl)
                .toString(2)
        )
    }

    private fun handleLiveDisconnect(): ArinHttpResponse {
        val connector = liveConnector
            ?: return ArinHttpResponse(503, ArinLocalHttpServer.jsonError("Koneksi TikTok belum tersedia"))
        connector.disconnect()
        return ArinHttpResponse(
            200,
            JSONObject()
                .put("ok", true)
                .put("status", connector.state.value.status.name)
                .toString(2)
        )
    }

    private fun handleLiveStatus(): ArinHttpResponse {
        val connState = liveConnector?.state?.value
        val stats = liveEngine?.stats?.value
        val viewersCount = liveEngine?.viewerList?.value?.size ?: 0
        val json = JSONObject().apply {
            put("ok", true)
            put("connectorReady", liveEngine != null)
            put("tikFinityStatus", connState?.status?.name ?: "UNAVAILABLE")
            put("wsUrl", connState?.wsUrl.orEmpty())
            put("receivedCount", connState?.receivedCount ?: 0)
            put("rememberedViewers", viewersCount)
            put("stats", JSONObject().apply {
                put("chats", stats?.totalChats ?: 0)
                put("gifts", stats?.totalGifts ?: 0)
                put("follows", stats?.totalFollows ?: 0)
                put("likes", stats?.totalLikes ?: 0)
                put("joins", stats?.totalJoins ?: 0)
                put("coins", stats?.totalCoins ?: 0)
                put("replies", stats?.totalReplies ?: 0)
            })
        }
        return ArinHttpResponse(200, json.toString(2))
    }

    private suspend fun handleLiveEvent(body: String): ArinHttpResponse {
        val engine = liveEngine
            ?: return ArinHttpResponse(503, ArinLocalHttpServer.jsonError("AI Arin LIVE engine belum aktif"))
        val event = ArinLiveConnector.parseTikFinityEvent(body, source = "tikfinity_webhook")
            ?: return ArinHttpResponse(
                400,
                ArinLocalHttpServer.jsonError("Payload event TikTok LIVE tidak valid (contoh: {\"event\":\"chat\",\"data\":{\"uniqueId\":\"budi\",\"comment\":\"Halo Arin!\"}})")
            )
        liveConnector?.markExternalEventReceived(event)
        val entry = engine.processEventNow(event)
        onDataMutated()
        val coreJson = entry.coreTrace?.let { trace ->
            JSONObject()
                .put("stages", JSONArray(trace.steps.map { "${it.stage.title}: ${it.detail}" }))
                .put("voiceTone", trace.voiceToneSummary)
                .put("avatarCue", trace.avatarCue)
                .put("totalMs", trace.totalMs)
        }
        val payload = JSONObject()
            .put("ok", true)
            .put("eventType", event.type.name)
            .put("viewer", event.displayName)
            .put("reply", entry.arinReply)
            .put("expression", entry.arinExpression.name)
            .put("spokeViaTts", entry.spokeViaTts)
            .put("route", entry.routeLabel)
        if (coreJson != null) payload.put("arinCore", coreJson)
        return ArinHttpResponse(200, payload.toString(2))
    }

    private suspend fun handleInternetStatus(query: Map<String, String>): ArinHttpResponse {
        val net = internetEngine.checkConnectivity()
        val doPing = query["ping"]?.equals("true", ignoreCase = true) == true
        val latencyMs = if (doPing) internetEngine.measureLatencyMs() else null
        val serverState = serverStateProvider()
        val json = JSONObject()
            .put("ok", true)
            .put("online", net.isOnline)
            .put("transport", net.transportLabel)
            .put("detail", net.detail)
            .put("firewallActive", true)
            .put("blockedSpamRequests", serverState.blockedRequestsCount)
            .put("providers", JSONArray(listOf("Wikipedia ID/EN", "DuckDuckGo", "Open-Meteo", "Web Reader")))
        if (latencyMs != null) {
            json.put("latencyMs", latencyMs)
        }
        return ArinHttpResponse(200, json.toString(2))
    }

    private suspend fun handleInternetSearch(body: String): ArinHttpResponse {
        val obj = parseJsonBody(body)
            ?: return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Body JSON tidak valid"))
        val query = obj.optString("query").trim().ifBlank { obj.optString("url").trim() }
        if (query.isBlank()) {
            return ArinHttpResponse(400, ArinLocalHttpServer.jsonError("Field 'query' atau 'url' wajib diisi"))
        }
        val result = internetEngine.searchLive(query)
        val sourcesArr = JSONArray()
        result.sources.forEach { s ->
            sourcesArr.put(
                JSONObject()
                    .put("title", s.title)
                    .put("snippet", s.snippet)
                    .put("url", s.url)
                    .put("provider", s.provider)
            )
        }
        val payload = JSONObject()
            .put("ok", result.ok)
            .put("query", result.query)
            .put("provider", result.providerUsed)
            .put("summary", result.summary)
            .put("sources", sourcesArr)
        if (!result.errorMessage.isNullOrBlank()) {
            payload.put("error", result.errorMessage)
        }
        return ArinHttpResponse(if (result.ok) 200 else 502, payload.toString(2))
    }

    private fun parseJsonBody(body: String): JSONObject? =
        runCatching { JSONObject(body.ifBlank { "{}" }) }.getOrNull()

    private fun methodNotAllowed(): ArinHttpResponse =
        ArinHttpResponse(405, ArinLocalHttpServer.jsonError("Metode HTTP tidak diizinkan untuk endpoint ini"))

    companion object {
        val SUPPORTED_ENDPOINT_PATHS = listOf(
            "GET /status",
            "GET /health",
            "GET /folders",
            "GET /memories",
            "POST /memories",
            "POST /memories/cleanup",
            "GET /knowledge",
            "POST /knowledge",
            "GET /modules",
            "POST /modules/toggle",
            "GET /config",
            "GET /logs",
            "POST /backup",
            "POST /chat",
            "POST /api/chat",
            "GET /emotion",
            "POST /emotion",
            "POST /tts",
            "GET /live/status",
            "POST /live/event",
            "POST /live/connect",
            "POST /live/disconnect",
            "GET /internet/status",
            "POST /internet/search"
        )
    }
}
