package com.example.live

import com.example.data.ai.ArinAiRequest
import com.example.data.ai.MciArinEngine
import com.example.data.ai.TimeCalendarBrain
import com.example.data.local.ArinRepository
import com.example.model.ArinExpression
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.PriorityQueue

/**
 * Otak AI Arin LIVE:
 * 1. Membaca chat / gift / follow / like penonton dari Arin Connector
 * 2. Memahami pertanyaan lewat MCI Arin Engine (termasuk memori & API key jika aktif)
 * 3. Mengingat nama penonton secara persisten di SQLite + JSON
 * 4. Membuat jawaban singkat natural untuk host LIVE
 * 5. Memicu Suara Arin (TTS + lip-sync Avatar AI)
 */
class ArinLiveEngine(
    private val scope: CoroutineScope,
    private val repository: ArinRepository,
    private val aiEngine: MciArinEngine,
    private val activeUserIdProvider: () -> String?,
    private val onExpressionChanged: (ArinExpression) -> Unit,
    private val onSpeakReply: (text: String) -> Unit,
    private val onProcessingChanged: (processing: Boolean, viewerName: String, replyText: String) -> Unit,
    private val onStageChanged: (ArinCoreStage?) -> Unit = {},
    private val maxFeedItemsProvider: () -> Int = { MAX_FEED_ITEMS }
) {
    private data class QueuedEvent(
        val event: LiveEvent,
        val priority: Int,
        val seq: Long
    ) : Comparable<QueuedEvent> {
        override fun compareTo(other: QueuedEvent): Int {
            val byPriority = other.priority.compareTo(this.priority)
            return if (byPriority != 0) byPriority else this.seq.compareTo(other.seq)
        }
    }

    private val queueLock = Mutex()
    private val priorityQueue = PriorityQueue<QueuedEvent>()
    private var seqCounter = 0L
    private var workerJob: Job? = null
    private var lastLikeReplyMs = 0L
    private var lastJoinReplyMs = 0L

    private val _config = MutableStateFlow(LiveConnectorConfig())
    val config: StateFlow<LiveConnectorConfig> = _config.asStateFlow()

    private val _feed = MutableStateFlow<List<LiveFeedEntry>>(emptyList())
    val feed: StateFlow<List<LiveFeedEntry>> = _feed.asStateFlow()

    private val _viewers = MutableStateFlow<Map<String, LiveViewerProfile>>(emptyMap())
    val viewers: StateFlow<List<LiveViewerProfile>>
        get() = MutableStateFlow(_viewers.value.values.sortedByDescending { it.lastSeenMs })

    private val _viewerList = MutableStateFlow<List<LiveViewerProfile>>(emptyList())
    val viewerList: StateFlow<List<LiveViewerProfile>> = _viewerList.asStateFlow()

    private val _stats = MutableStateFlow(LiveSessionStats())
    val stats: StateFlow<LiveSessionStats> = _stats.asStateFlow()

    private val _latestCoreTrace = MutableStateFlow<ArinCoreTrace?>(null)
    val latestCoreTrace: StateFlow<ArinCoreTrace?> = _latestCoreTrace.asStateFlow()

    fun updateConfig(transform: (LiveConnectorConfig) -> LiveConnectorConfig) {
        _config.value = transform(_config.value)
    }

    fun clearFeed() {
        _feed.value = emptyList()
        _stats.value = LiveSessionStats()
        _latestCoreTrace.value = null
    }

    /**
     * Enqueues a live event for asynchronous processing by Otak AI Arin.
     * Used by TikFinity WebSocket listener and manual UI tests.
     */
    fun enqueueEvent(event: LiveEvent) {
        recordEventStatsAndViewer(event)
        val priority = priorityFor(event)
        scope.launch(Dispatchers.IO) {
            queueLock.withLock {
                if (priorityQueue.size >= MAX_QUEUE_SIZE) {
                    // Drop oldest lowest-priority event when flooded
                    val lowest = priorityQueue.minByOrNull { it.priority }
                    if (lowest != null && lowest.priority <= priority) {
                        priorityQueue.remove(lowest)
                    } else {
                        return@withLock
                    }
                }
                priorityQueue.add(QueuedEvent(event, priority, ++seqCounter))
            }
            ensureWorkerRunning()
        }
    }

    /**
     * Processes a single event immediately (used by HTTP POST /live/event webhook
     * so TikFinity/external callers receive the generated reply in the HTTP response).
     */
    suspend fun processEventNow(event: LiveEvent): LiveFeedEntry {
        recordEventStatsAndViewer(event)
        return handleSingleEvent(event)
    }

    private fun priorityFor(event: LiveEvent): Int = when (event.type) {
        LiveEventType.GIFT -> 50 + event.coinValue.coerceAtMost(40)
        LiveEventType.CHAT -> 30
        LiveEventType.FOLLOW -> 20
        LiveEventType.SHARE -> 15
        LiveEventType.JOIN -> 10
        LiveEventType.LIKE -> 5
    }

    private fun ensureWorkerRunning() {
        if (workerJob?.isActive == true) return
        workerJob = scope.launch(Dispatchers.IO) {
            while (true) {
                val next = queueLock.withLock { priorityQueue.poll() } ?: break
                handleSingleEvent(next.event)
            }
        }
    }

    private suspend fun handleSingleEvent(event: LiveEvent): LiveFeedEntry {
        val cfg = _config.value
        val userId = activeUserIdProvider()
        val viewerKey = event.uniqueId.lowercase()
        val existingViewer = _viewers.value[viewerKey]
        val isReturningViewer = existingViewer != null && (existingViewer.chatCount + existingViewer.giftCount) > 1

        val shouldReply = when (event.type) {
            LiveEventType.CHAT -> cfg.replyChat && !ArinRepository.isSpamMessage(event.message)
            LiveEventType.GIFT -> cfg.replyGift
            LiveEventType.FOLLOW -> cfg.replyFollow
            LiveEventType.LIKE -> {
                val now = System.currentTimeMillis()
                cfg.replyLike && (now - lastLikeReplyMs >= LIKE_THROTTLE_MS || event.source == "manual_test")
            }
            LiveEventType.SHARE -> cfg.replyFollow
            LiveEventType.JOIN -> {
                val now = System.currentTimeMillis()
                cfg.replyJoin && (now - lastJoinReplyMs >= JOIN_THROTTLE_MS || event.source == "manual_test" || event.source == "tikfinity_webhook")
            }
        }

        if (!shouldReply || userId == null) {
            val isSpam = event.type == LiveEventType.CHAT && ArinRepository.isSpamMessage(event.message)
            val entry = LiveFeedEntry(
                event = event,
                routeLabel = if (isSpam) "Spam Diblokir" else ""
            )
            prependFeed(entry)
            return entry
        }

        val startMs = System.currentTimeMillis()
        onStageChanged(ArinCoreStage.CHAT_UNDERSTANDING)
        onProcessingChanged(true, event.displayName, "")
        val entry = try {
            val replyData = generateLiveReply(
                userId = userId,
                event = event,
                viewer = existingViewer,
                isReturning = isReturningViewer,
                cfg = cfg
            )

            // Persist returning viewer memory into SQLite + JSON ("Simpan Data LIVE" / "Perbarui Memori Lama")
            val memoryActionLabel = if (cfg.rememberViewers && event.type in listOf(
                    LiveEventType.CHAT, LiveEventType.GIFT, LiveEventType.FOLLOW, LiveEventType.JOIN
                )
            ) {
                val updatedOld = persistViewerMemory(userId, event, existingViewer)
                if (updatedOld) "Perbarui Memori Lama" else "Simpan Data LIVE"
            } else {
                "Memori penonton tidak aktif"
            }

            if (event.type == LiveEventType.LIKE) {
                lastLikeReplyMs = System.currentTimeMillis()
            } else if (event.type == LiveEventType.JOIN) {
                lastJoinReplyMs = System.currentTimeMillis()
            }

            val totalMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L)
            val spoke = cfg.autoSpeakTts && replyData.replyText.isNotBlank()
            val coreTrace = buildArinCoreTrace(
                event = event,
                isReturning = isReturningViewer,
                viewer = existingViewer,
                expression = replyData.expression,
                routeLabel = replyData.routeLabel,
                replyText = replyData.replyText,
                spokeViaTts = spoke,
                rememberViewers = cfg.rememberViewers,
                memoryActionLabel = memoryActionLabel,
                totalMs = totalMs
            )
            _latestCoreTrace.value = coreTrace

            onStageChanged(ArinCoreStage.RESPONSE_ENGINE)
            onExpressionChanged(replyData.expression)
            onProcessingChanged(false, event.displayName, replyData.replyText)
            onStageChanged(null)
            if (spoke) {
                onSpeakReply(replyData.replyText)
            }

            _stats.value = _stats.value.copy(totalReplies = _stats.value.totalReplies + 1)

            LiveFeedEntry(
                event = event,
                arinReply = replyData.replyText,
                arinExpression = replyData.expression,
                repliedAtMs = System.currentTimeMillis(),
                routeLabel = replyData.routeLabel,
                spokeViaTts = spoke,
                coreTrace = coreTrace
            )
        } catch (e: Exception) {
            onStageChanged(null)
            val fallback = "Makasih ya ${event.displayName} sudah mampir di LIVE Arin!"
            onProcessingChanged(false, event.displayName, fallback)
            LiveFeedEntry(
                event = event,
                arinReply = fallback,
                arinExpression = ArinExpression.SENANG,
                repliedAtMs = System.currentTimeMillis(),
                routeLabel = "LIVE Fallback",
                spokeViaTts = false
            )
        }

        prependFeed(entry)
        return entry
    }

    private fun buildArinCoreTrace(
        event: LiveEvent,
        isReturning: Boolean,
        viewer: LiveViewerProfile?,
        expression: ArinExpression,
        routeLabel: String,
        replyText: String,
        spokeViaTts: Boolean,
        rememberViewers: Boolean,
        memoryActionLabel: String,
        totalMs: Long
    ): ArinCoreTrace {
        val intentLabel = when (event.type) {
            LiveEventType.GIFT -> if (event.coinValue >= 50 || event.repeatCount >= 5) "Gift besar (${event.repeatCount}x ${event.giftName})" else "Dukungan gift (${event.giftName})"
            LiveEventType.FOLLOW -> "Follower baru di LIVE"
            LiveEventType.LIKE -> "Dukungan ${event.likeCount} like"
            LiveEventType.SHARE -> "Share siaran LIVE"
            LiveEventType.JOIN -> "Penonton masuk ruangan"
            LiveEventType.CHAT -> {
                val lower = event.message.lowercase()
                when {
                    MciArinEngine.detectPositiveEmotion(lower) == ArinExpression.MALU -> "Pujian positif"
                    MciArinEngine.detectPositiveEmotion(lower) == ArinExpression.SALTING -> "Candaan / pertanyaan mengejutkan"
                    MciArinEngine.detectPositiveEmotion(lower) == ArinExpression.KAGUM -> "Ide keren / pencapaian / ramai"
                    MciArinEngine.detectPositiveEmotion(lower) == ArinExpression.SAYANG -> "Apresiasi / dukungan setia"
                    lower.contains("?") -> "Pertanyaan penonton"
                    lower.contains("halo") || lower.contains("hai") || lower.contains("assalam") -> "Sapaan pembuka"
                    else -> "Obrolan penonton"
                }
            }
        }
        val memorySummary = when {
            isReturning && viewer != null -> "$memoryActionLabel • Penonton setia (${viewer.chatCount} chat, ${viewer.giftCount} gift)"
            rememberViewers -> "$memoryActionLabel • Nama ${event.displayName} dicatat"
            else -> "Memori penonton tidak aktif"
        }
        val voiceTone = "TTS ${if (spokeViaTts) "Aktif" else "Senyap"} • Tempo ${"%.2f".format(expression.rateMultiplier)}x • Nada ${"%.2f".format(expression.pitchMultiplier)}x"
        val avatarCue = when (expression) {
            ArinExpression.SAYANG -> "Mata hati + senyum lembut + hati melayang"
            ArinExpression.MALU -> "Rona pipi + lirikan malu + senyum kecil"
            ArinExpression.SALTING -> "Kedip nakal + goyangan lucu + tawa kecil"
            ArinExpression.KAGUM -> "Mata bintang berbinar + loncatan antusias"
            ArinExpression.LUCU -> "Senyum lebar ceria + kepala miring lucu"
            ArinExpression.TERTAWA -> "Mata menyipit tertawa + gerakan ceria"
            ArinExpression.PERCAYA_DIRI -> "Tatapan mantap + senyum percaya diri"
            ArinExpression.KAGET -> "Mata membulat + loncat kaget + mulut 'O'"
            ArinExpression.KECEWA -> "Alis menurun + ekspresi lembut prihatin"
            ArinExpression.KESAL -> "Alis mengerut ringan + nada tegas"
            ArinExpression.MARAH_TERKONTROL -> "Tatapan serius terkontrol + sikap tenang"
            ArinExpression.BERPIKIR -> "Lirikan ke atas + alis berpikir"
            ArinExpression.MENGANTUK -> "Kelopak mata sayu + kedip lambat"
            ArinExpression.SEDIH -> "Mata berkaca-kaca + tetesan air mata"
            ArinExpression.SENANG -> "Kedip alami + senyum ceria + lip-sync"
        }
        val steps = listOf(
            ArinCoreStep(ArinCoreStage.CHAT_UNDERSTANDING, "${event.type.label} dari ${event.displayName}: $intentLabel"),
            ArinCoreStep(ArinCoreStage.MEMORY_ENGINE, memorySummary),
            ArinCoreStep(ArinCoreStage.REASONING_ENGINE, "Prioritas ${priorityFor(event)} • Analisis jalur respon"),
            ArinCoreStep(ArinCoreStage.EMOTION_ENGINE, "${expression.badgeEmoji} Mode ${expression.labelId}"),
            ArinCoreStep(ArinCoreStage.DECISION_ENGINE, "$routeLabel • ${if (spokeViaTts) "Tayang TTS + Avatar" else "Tayang teks LIVE"}"),
            ArinCoreStep(ArinCoreStage.RESPONSE_ENGINE, "${replyText.length} karakter siap dibacakan ($totalMs ms)")
        )
        return ArinCoreTrace(
            steps = steps,
            voiceToneSummary = voiceTone,
            avatarCue = avatarCue,
            totalMs = totalMs
        )
    }

    private data class ReplyOutput(
        val replyText: String,
        val expression: ArinExpression,
        val routeLabel: String
    )

    private suspend fun generateLiveReply(
        userId: String,
        event: LiveEvent,
        viewer: LiveViewerProfile?,
        isReturning: Boolean,
        cfg: LiveConnectorConfig
    ): ReplyOutput {
        val name = event.displayName
        return when (event.type) {
            LiveEventType.GIFT -> {
                val qtyText = if (event.repeatCount > 1) "${event.repeatCount}x ${event.giftName}" else event.giftName
                val coinText = if (event.coinValue > 0) " (${event.coinValue} koin)" else ""
                val isBigGift = event.coinValue >= 50 || event.repeatCount >= 5
                val expression = if (isBigGift) ArinExpression.KAGUM else ArinExpression.SAYANG
                val text = when {
                    isBigGift -> "Wah, itu keren banget! Arin jadi semangat melihat dukungan $name buat gift $qtyText$coinText!"
                    isReturning -> "Senang sekali bertemu lagi dengan kamu, $name. Terima kasih sudah selalu mendukung Arin dengan $qtyText$coinText."
                    else -> "Terima kasih sudah selalu mendukung Arin, $name! Makasih buat $qtyText$coinText ya."
                }
                val route = if (isBigGift) "LIVE • Mode Kagum" else "LIVE • Mode Sayang"
                ReplyOutput(text, expression, route)
            }

            LiveEventType.FOLLOW -> {
                val text = if (isReturning) {
                    "Senang sekali bertemu lagi dengan kamu, $name. Terima kasih sudah selalu mendukung Arin."
                } else {
                    "Terima kasih sudah mendukung dan follow Arin, $name! Arin senang bisa membuat kalian nyaman di LIVE."
                }
                ReplyOutput(text, ArinExpression.SAYANG, "LIVE • Mode Sayang")
            }

            LiveEventType.LIKE -> {
                val isCrowdLike = event.likeCount >= 15
                val expression = if (isCrowdLike) ArinExpression.KAGUM else ArinExpression.SAYANG
                val text = if (isCrowdLike) {
                    "Wah, ramai banget! Arin jadi semangat melihat dukungan $name (${event.likeCount} like)!"
                } else {
                    "Terima kasih sudah selalu mendukung Arin lewat tap-tap layarnya, $name."
                }
                val route = if (isCrowdLike) "LIVE • Mode Kagum" else "LIVE • Mode Sayang"
                ReplyOutput(text, expression, route)
            }

            LiveEventType.SHARE -> {
                val text = "Wah, itu ide yang keren! Terima kasih banyak $name sudah bantu share LIVE Arin!"
                ReplyOutput(text, ArinExpression.KAGUM, "LIVE • Mode Kagum")
            }

            LiveEventType.JOIN -> {
                val expression = if (isReturning) ArinExpression.SAYANG else ArinExpression.SENANG
                val text = if (isReturning) {
                    "Senang sekali bertemu lagi dengan kamu, $name."
                } else {
                    "Halo $name, selamat bergabung di LIVE Arin!"
                }
                val route = if (isReturning) "LIVE • Mode Sayang" else "LIVE • Join Greeting"
                ReplyOutput(text, expression, route)
            }

            LiveEventType.CHAT -> {
                onStageChanged(ArinCoreStage.MEMORY_ENGINE)
                val positiveMood = MciArinEngine.detectPositiveEmotion(event.message.lowercase())
                val settings = repository.getSettingsSnapshot(userId)
                val memories = repository.getMemoriesSnapshot(userId)
                val learned = repository.getLearnedSnapshot(userId)
                val knowledge = repository.getKnowledgeEntriesSnapshot(userId)
                val modules = repository.getBrainModulesSnapshot(userId)

                onStageChanged(ArinCoreStage.REASONING_ENGINE)
                val viewerContext = buildString {
                    append("Konteks TikTok LIVE: Penonton bernama '$name' (@${event.uniqueId})")
                    if (isReturning && viewer != null) {
                        append(" adalah penonton setia yang sudah pernah berinteraksi (${viewer.chatCount} chat, ${viewer.giftCount} gift).")
                    } else {
                        append(" baru pertama kali menyapa di sesi LIVE ini.")
                    }
                    if (positiveMood != null) {
                        append(" Mode emosi positif terdeteksi: ${positiveMood.name} (${positiveMood.badgeEmoji} ${positiveMood.labelId}).")
                    }
                    append(" Gaya host: ${cfg.hostPersonaNote}.")
                    append(" Balas langsung ke $name dengan singkat dan natural (maksimal 2 kalimat, siap dibacakan TTS).")
                    append("\nPesan penonton: ${event.message}")
                }

                onStageChanged(ArinCoreStage.EMOTION_ENGINE)
                val response = aiEngine.generateReply(
                    ArinAiRequest(
                        userId = userId,
                        userMessage = viewerContext,
                        inputSource = "tiktok_live",
                        settings = settings,
                        memories = memories,
                        learnedKnowledge = learned,
                        knowledgeEntries = knowledge,
                        brainModules = modules,
                        recentHistory = emptyList(),
                        clock = TimeCalendarBrain.nowSnapshot()
                    )
                )
                onStageChanged(ArinCoreStage.DECISION_ENGINE)

                // If online Gemini API did not answer (offline/placeholder/local shortcut on wrapper text),
                // generate a crisp spoken-ready LIVE reply with positive emotion mode support.
                if (response.isPlaceholderResponse || !response.routeSource.isOnline) {
                    val (offlineReply, offlineExpr) = buildOfflineLiveChatReply(
                        name = name,
                        message = event.message,
                        isReturning = isReturning,
                        positiveMood = positiveMood
                    )
                    val route = if (offlineExpr in POSITIVE_MODES) {
                        "LIVE • Mode ${offlineExpr.labelId}"
                    } else {
                        response.routeSource.label
                    }
                    ReplyOutput(offlineReply, offlineExpr, route)
                } else {
                    val trimmed = response.replyText.trim()
                    val cleanReply = if (!trimmed.contains(name, ignoreCase = true) && trimmed.length < 180) {
                        "$name, $trimmed"
                    } else {
                        trimmed
                    }.take(260)
                    val resolvedExpr = if (positiveMood != null && response.expression == ArinExpression.SENANG) {
                        positiveMood
                    } else {
                        response.expression
                    }
                    ReplyOutput(cleanReply, resolvedExpr, response.routeSource.label)
                }
            }
        }
    }

    private fun buildOfflineLiveChatReply(
        name: String,
        message: String,
        isReturning: Boolean,
        positiveMood: ArinExpression?
    ): Pair<String, ArinExpression> {
        val lower = message.lowercase()
        return when {
            positiveMood == ArinExpression.MALU ->
                "Hehe... Arin jadi malu dengarnya, $name. Terima kasih, Arin senang bisa membuat kalian nyaman." to ArinExpression.MALU
            positiveMood == ArinExpression.SALTING ->
                "Wah... Arin jadi bingung mau jawab apa 🤭 Hehe, pertanyaan $name bikin Arin kaget." to ArinExpression.SALTING
            positiveMood == ArinExpression.KAGUM ->
                "Wah, itu ide yang keren, $name! Arin jadi semangat melihat dukungan kalian." to ArinExpression.KAGUM
            positiveMood == ArinExpression.SAYANG ->
                "Senang sekali bertemu lagi dengan kamu, $name. Terima kasih sudah selalu mendukung Arin." to ArinExpression.SAYANG
            lower.contains("halo") || lower.contains("hai") || lower.contains("assalam") || lower.contains("p ") || lower == "p" ->
                if (isReturning) {
                    "Senang sekali bertemu lagi dengan kamu, $name. Terima kasih sudah selalu mendukung Arin." to ArinExpression.SAYANG
                } else {
                    "Halo $name! Selamat datang di LIVE Arin, lagi santai ya?" to ArinExpression.SENANG
                }
            lower.contains("siapa kamu") || lower.contains("namamu") ->
                "Halo $name, aku Arin! Asisten AI yang lagi nemenin kamu ngobrol langsung di LIVE." to ArinExpression.SENANG
            lower.contains("apa kabar") || lower.contains("gimana kabar") ->
                "Aku baik banget $name! Kamu sendiri gimana kabarnya hari ini?" to ArinExpression.SENANG
            lower.contains("makasih") || lower.contains("terima kasih") ->
                "Terima kasih sudah selalu mendukung Arin, $name! Senang banget bisa ngobrol bareng." to ArinExpression.SAYANG
            lower.contains("drama") || lower.contains("film") || lower.contains("cerita") ->
                "Wah $name, mode drama Arin langsung nyala! Mau cerita misteri, romantis, atau komedi nih?" to ArinExpression.KAGUM
            lower.contains("?") ->
                "Pertanyaan bagus banget dari $name soal \"${message.take(45)}\"! Nanti kalau API AI online aktif aku jelasin lebih dalam ya." to ArinExpression.BERPIKIR
            isReturning ->
                "Senang sekali bertemu lagi dengan kamu, $name! Makasih sudah ramein LIVE Arin." to ArinExpression.SAYANG
            else ->
                "Aku baca pesanmu ya $name! \"${message.take(55)}\" — makasih sudah ramein LIVE Arin!" to ArinExpression.SENANG
        }
    }

    private suspend fun persistViewerMemory(
        userId: String,
        event: LiveEvent,
        viewer: LiveViewerProfile?
    ): Boolean {
        val settings = repository.getSettingsSnapshot(userId)
        if (!settings.memoryConsent) return false
        val giftSummary = viewer?.let { if (it.giftCount > 0) ", ${it.giftCount} gift (${it.totalCoins} koin)" else "" }.orEmpty()
        val lastNote = when (event.type) {
            LiveEventType.CHAT -> "chat terakhir: ${event.message.take(80)}"
            LiveEventType.GIFT -> "kirim gift ${event.repeatCount}x ${event.giftName}"
            LiveEventType.FOLLOW -> "follower baru LIVE"
            LiveEventType.JOIN -> "baru masuk ke LIVE"
            else -> "aktif di LIVE"
        }
        val content = "Penonton LIVE: ${event.displayName} (@${event.uniqueId})$giftSummary — $lastNote"
        val priority = if ((viewer?.totalCoins ?: 0) >= 50 || event.type == LiveEventType.GIFT) 5 else 3
        return runCatching {
            val updatedOld = repository.upsertMemory(userId, "LIVE Viewer", content, priority, "tiktok_live")
            repository.appendSystemLog(
                "LIVE",
                "${if (updatedOld) "Perbarui Memori Lama" else "Simpan Data LIVE"} • ${event.type.label} dari ${event.displayName}"
            )
            updatedOld
        }.getOrDefault(false)
    }

    private fun recordEventStatsAndViewer(event: LiveEvent) {
        val key = event.uniqueId.lowercase()
        val currentMap = _viewers.value.toMutableMap()
        val existing = currentMap[key]
        val updated = LiveViewerProfile(
            uniqueId = event.uniqueId,
            nickname = event.displayName,
            chatCount = (existing?.chatCount ?: 0) + if (event.type == LiveEventType.CHAT) 1 else 0,
            giftCount = (existing?.giftCount ?: 0) + if (event.type == LiveEventType.GIFT) event.repeatCount else 0,
            totalCoins = (existing?.totalCoins ?: 0) + if (event.type == LiveEventType.GIFT) event.coinValue else 0,
            likeCount = (existing?.likeCount ?: 0) + if (event.type == LiveEventType.LIKE) event.likeCount else 0,
            isFollower = (existing?.isFollower == true) || event.type == LiveEventType.FOLLOW,
            lastMessage = if (event.message.isNotBlank()) event.message else (existing?.lastMessage.orEmpty()),
            lastSeenMs = event.timestampMs
        )
        currentMap[key] = updated
        _viewers.value = currentMap
        _viewerList.value = currentMap.values.sortedByDescending { it.lastSeenMs }

        val s = _stats.value
        _stats.value = when (event.type) {
            LiveEventType.CHAT -> s.copy(totalChats = s.totalChats + 1)
            LiveEventType.GIFT -> s.copy(
                totalGifts = s.totalGifts + event.repeatCount,
                totalCoins = s.totalCoins + event.coinValue
            )
            LiveEventType.FOLLOW -> s.copy(totalFollows = s.totalFollows + 1)
            LiveEventType.LIKE -> s.copy(totalLikes = s.totalLikes + event.likeCount)
            LiveEventType.JOIN -> s.copy(totalJoins = s.totalJoins + 1)
            LiveEventType.SHARE -> s
        }
    }

    private fun prependFeed(entry: LiveFeedEntry) {
        val maxItems = maxFeedItemsProvider().coerceIn(15, MAX_FEED_ITEMS)
        val updated = (listOf(entry) + _feed.value).take(maxItems)
        _feed.value = updated
    }

    companion object {
        private const val MAX_FEED_ITEMS = 80
        private const val MAX_QUEUE_SIZE = 40
        private const val LIKE_THROTTLE_MS = 12_000L
        private const val JOIN_THROTTLE_MS = 10_000L
        private val POSITIVE_MODES = setOf(
            ArinExpression.SAYANG,
            ArinExpression.MALU,
            ArinExpression.SALTING,
            ArinExpression.KAGUM,
            ArinExpression.LUCU,
            ArinExpression.TERTAWA,
            ArinExpression.PERCAYA_DIRI
        )
    }
}
