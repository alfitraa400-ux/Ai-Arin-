package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.diagnosis.SelfDiagnosisEngine
import com.example.arinai.security.SecurityEngine
import com.example.arinai.vision.VisionAndFileProcessor
import com.example.data.ai.ArinAiRequest
import com.example.cloud.ArinFirebaseAiGateway
import com.example.data.ai.MciArinEngine
import com.example.data.ai.TimeCalendarBrain
import com.example.data.local.ArinDatabase
import com.example.data.local.ArinRepository
import com.example.data.local.BrainModuleEntity
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.DiagnosisLogEntity
import com.example.data.local.KnowledgeEntryEntity
import com.example.data.local.LearnedKnowledgeEntity
import com.example.data.local.OtakArinFileStore
import com.example.data.local.PluginItemEntity
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserMemoryEntity
import com.example.model.AlfaStudioVersionRecord
import com.example.model.ArinClockSnapshot
import com.example.model.ArinExpression
import com.example.model.AutoSystemStatus
import com.example.model.DiagnosisReport
import com.example.model.MciPipelineTrace
import com.example.model.MemoryStorageStats
import com.example.model.MessageSender
import com.example.model.PendingChatAttachment
import com.example.live.ArinCoreTrace
import com.example.live.ArinEntertainmentEngine
import com.example.live.ArinEntertainmentOutput
import com.example.live.ArinLiveConnector
import com.example.live.ArinLiveEngine
import com.example.live.ArinLiveQuiz
import com.example.live.ArinVoiceStyle
import com.example.live.LiveConnectorConfig
import com.example.live.LiveConnectorState
import com.example.live.LiveEvent
import com.example.live.LiveEventType
import com.example.live.LiveFeedEntry
import com.example.live.LiveSessionStats
import com.example.live.LiveViewerProfile
import com.example.server.ArinClientConfig
import com.example.server.ArinClientConfigStore
import com.example.server.ArinHttpRouter
import com.example.server.ArinLocalHttpServer
import com.example.server.ArinPerformanceManager
import com.example.server.ArinRemoteServerClient
import com.example.server.HttpServerState
import com.example.server.RemoteServerStatus
import com.example.server.ResolvedPerformanceProfile
import com.example.server.SystemTelemetry
import android.content.Context
import com.example.voice.ArinStudioTtsGateway
import com.example.voice.ArinStudioVoiceOption
import com.example.voice.ArinVoiceController
import com.example.voice.ArinVoiceIdentity
import com.example.voice.ArinVoiceMood
import kotlinx.coroutines.Job
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

@OptIn(ExperimentalCoroutinesApi::class)
class ArinViewModel(application: Application) : AndroidViewModel(application) {

    private val database = ArinDatabase.getInstance(application)
    private val otakStore = OtakArinFileStore(application)
    val workspaceManager = ArinWorkspaceManager(application)
    private val securityEngine = SecurityEngine(application)
    private val visionFileProcessor = VisionAndFileProcessor(application, workspaceManager)
    private val diagnosisEngine = SelfDiagnosisEngine(application, workspaceManager, securityEngine)
    private val repository = ArinRepository(database.arinDao(), otakStore, workspaceManager, securityEngine)
    private val internetEngine = com.example.data.ai.ArinInternetEngine(application)
    private val onlineGateway = ArinFirebaseAiGateway { internetEngine.checkConnectivity().isOnline }
    private val aiRepository = MciArinEngine(onlineGateway, internetEngine)
    private val voiceController = ArinVoiceController(application, viewModelScope)
    private val studioTtsGateway = ArinStudioTtsGateway { internetEngine.checkConnectivity().isOnline }
    private val voiceIdentityPrefs = application.getSharedPreferences(VOICE_IDENTITY_PREFS, Context.MODE_PRIVATE)
    private var studioTtsJob: Job? = null

    private val _activeUser = MutableStateFlow<UserAccountEntity?>(null)
    val activeUser: StateFlow<UserAccountEntity?> = _activeUser.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    val availableUsers: StateFlow<List<UserAccountEntity>> = repository.observeAllUsers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val messages: StateFlow<List<ChatMessageEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeMessages(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val favoriteMessages: StateFlow<List<ChatMessageEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeFavoriteMessages(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val memories: StateFlow<List<UserMemoryEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeMemories(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val settings: StateFlow<CharacterSettingsEntity?> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(null) else repository.observeSettings(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val learnedKnowledge: StateFlow<List<LearnedKnowledgeEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeLearnedKnowledge(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val brainModules: StateFlow<List<BrainModuleEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeBrainModules(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val knowledgeEntries: StateFlow<List<KnowledgeEntryEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeKnowledgeEntries(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pluginItems: StateFlow<List<PluginItemEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observePluginItems(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val diagnosisLogs: StateFlow<List<DiagnosisLogEntity>> = _activeUser
        .flatMapLatest { user ->
            if (user == null) flowOf(emptyList()) else repository.observeDiagnosisLogs(user.userId)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _clockSnapshot = MutableStateFlow(TimeCalendarBrain.nowSnapshot())
    val clockSnapshot: StateFlow<ArinClockSnapshot> = _clockSnapshot.asStateFlow()

    private val _currentExpression = MutableStateFlow(ArinExpression.SENANG)
    val currentExpression: StateFlow<ArinExpression> = _currentExpression.asStateFlow()

    // Optional virtual life bridge (strictly cosmetic, never blocks assistant help)
    private var virtualLifeCueProvider: (() -> String)? = null
    private var virtualLifeRestModeProvider: (() -> Boolean)? = null
    private var virtualLifeVoiceFactorProvider: (() -> Pair<Float, Float>)? = null
    private var virtualLifeInteractionHandler: ((String, (String, String) -> Unit) -> Unit)? = null

    fun setVirtualLifeBridge(
        cueProvider: () -> String,
        isRestModeProvider: () -> Boolean,
        voiceFactorProvider: () -> Pair<Float, Float>,
        onUserInteraction: (userMessage: String, savePositiveMemory: (title: String, detail: String) -> Unit) -> Unit
    ) {
        virtualLifeCueProvider = cueProvider
        virtualLifeRestModeProvider = isRestModeProvider
        virtualLifeVoiceFactorProvider = voiceFactorProvider
        virtualLifeInteractionHandler = onUserInteraction
    }

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _otakJsonPreview = MutableStateFlow("{}")
    val otakJsonPreview: StateFlow<String> = _otakJsonPreview.asStateFlow()

    private val _lastMciTrace = MutableStateFlow<MciPipelineTrace?>(null)
    val lastMciTrace: StateFlow<MciPipelineTrace?> = _lastMciTrace.asStateFlow()

    private val _pendingAttachment = MutableStateFlow<PendingChatAttachment?>(null)
    val pendingAttachment: StateFlow<PendingChatAttachment?> = _pendingAttachment.asStateFlow()

    private val _storageStats = MutableStateFlow<MemoryStorageStats?>(null)
    val storageStats: StateFlow<MemoryStorageStats?> = _storageStats.asStateFlow()

    private val _backupFiles = MutableStateFlow<List<File>>(emptyList())
    val backupFiles: StateFlow<List<File>> = _backupFiles.asStateFlow()

    private val _diagnosisReport = MutableStateFlow<DiagnosisReport?>(null)
    val diagnosisReport: StateFlow<DiagnosisReport?> = _diagnosisReport.asStateFlow()

    private val _systemNotice = MutableStateFlow<String?>(null)
    val systemNotice: StateFlow<String?> = _systemNotice.asStateFlow()

    private val _translatorResult = MutableStateFlow("")
    val translatorResult: StateFlow<String> = _translatorResult.asStateFlow()

    private val _systemLogs = MutableStateFlow<List<String>>(emptyList())
    val systemLogs: StateFlow<List<String>> = _systemLogs.asStateFlow()

    private val _alfaVersions = MutableStateFlow<List<AlfaStudioVersionRecord>>(emptyList())
    val alfaVersions: StateFlow<List<AlfaStudioVersionRecord>> = _alfaVersions.asStateFlow()

    private val _mciConfigText = MutableStateFlow("{}")
    val mciConfigText: StateFlow<String> = _mciConfigText.asStateFlow()

    private val _serverConfigText = MutableStateFlow("{}")
    val serverConfigText: StateFlow<String> = _serverConfigText.asStateFlow()

    private val _alfaAssistantReply = MutableStateFlow("")
    val alfaAssistantReply: StateFlow<String> = _alfaAssistantReply.asStateFlow()

    private val _isAlfaAssistantThinking = MutableStateFlow(false)
    val isAlfaAssistantThinking: StateFlow<Boolean> = _isAlfaAssistantThinking.asStateFlow()

    private val _autoSystemStatus = MutableStateFlow(AutoSystemStatus())
    val autoSystemStatus: StateFlow<AutoSystemStatus> = _autoSystemStatus.asStateFlow()

    private val _endpointTestResult = MutableStateFlow("")
    val endpointTestResult: StateFlow<String> = _endpointTestResult.asStateFlow()

    private val _endpointTestStatusCode = MutableStateFlow<Int?>(null)
    val endpointTestStatusCode: StateFlow<Int?> = _endpointTestStatusCode.asStateFlow()

    private val _isTestingEndpoint = MutableStateFlow(false)
    val isTestingEndpoint: StateFlow<Boolean> = _isTestingEndpoint.asStateFlow()

    private val _isLearningFromApi = MutableStateFlow(false)
    val isLearningFromApi: StateFlow<Boolean> = _isLearningFromApi.asStateFlow()

    private val liveEngine = ArinLiveEngine(
        scope = viewModelScope,
        repository = repository,
        aiEngine = aiRepository,
        activeUserIdProvider = { _activeUser.value?.userId },
        onExpressionChanged = { expr -> _currentExpression.value = expr },
        onSpeakReply = { text ->
            val activeSettings = settings.value ?: CharacterSettingsEntity(userId = "default")
            speakWithExpression(text, null, _currentExpression.value, activeSettings)
        },
        onProcessingChanged = { processing, viewerName, replyText ->
            liveConnector.updateProcessingState(processing, viewerName, replyText)
        },
        onStageChanged = { stage ->
            liveConnector.updateProcessingState(
                processing = stage != null,
                activeStage = stage
            )
        },
        maxFeedItemsProvider = { _performanceProfile.value.maxLiveFeedItems }
    )

    private val liveConnector: ArinLiveConnector = ArinLiveConnector(
        scope = viewModelScope,
        onEventReceived = { event -> liveEngine.enqueueEvent(event) }
    )

    val liveConnectorState: StateFlow<LiveConnectorState> = liveConnector.state
    val liveConfig: StateFlow<LiveConnectorConfig> = liveEngine.config
    val liveFeed: StateFlow<List<LiveFeedEntry>> = liveEngine.feed
    val liveViewers: StateFlow<List<LiveViewerProfile>> = liveEngine.viewerList
    val liveStats: StateFlow<LiveSessionStats> = liveEngine.stats
    val liveCoreTrace: StateFlow<ArinCoreTrace?> = liveEngine.latestCoreTrace

    private val _voiceStyle = MutableStateFlow(ArinVoiceStyle.CERIA)
    val voiceStyle: StateFlow<ArinVoiceStyle> = _voiceStyle.asStateFlow()

    private val _activeQuiz = MutableStateFlow<ArinLiveQuiz?>(null)
    val activeQuiz: StateFlow<ArinLiveQuiz?> = _activeQuiz.asStateFlow()

    private val _activeKaraokeLines = MutableStateFlow<List<String>>(emptyList())
    val activeKaraokeLines: StateFlow<List<String>> = _activeKaraokeLines.asStateFlow()

    private val _countdownSeconds = MutableStateFlow(0)
    val countdownSeconds: StateFlow<Int> = _countdownSeconds.asStateFlow()

    private val clientConfigStore = ArinClientConfigStore(application)
    private val remoteServerClient = ArinRemoteServerClient()
    private val _clientConfig = MutableStateFlow(clientConfigStore.load())
    val clientConfig: StateFlow<ArinClientConfig> = _clientConfig.asStateFlow()

    private val _performanceProfile = MutableStateFlow(
        ArinPerformanceManager.resolve(application, _clientConfig.value.performanceMode)
    )
    val performanceProfile: StateFlow<ResolvedPerformanceProfile> = _performanceProfile.asStateFlow()

    private val _systemTelemetry = MutableStateFlow(ArinPerformanceManager.readSystemTelemetry(application))
    val systemTelemetry: StateFlow<SystemTelemetry> = _systemTelemetry.asStateFlow()

    fun refreshSystemTelemetry() {
        _systemTelemetry.value = ArinPerformanceManager.readSystemTelemetry(getApplication())
    }

    private val _remoteServerStatus = MutableStateFlow<RemoteServerStatus?>(null)
    val remoteServerStatus: StateFlow<RemoteServerStatus?> = _remoteServerStatus.asStateFlow()

    private val _isCheckingRemoteServer = MutableStateFlow(false)
    val isCheckingRemoteServer: StateFlow<Boolean> = _isCheckingRemoteServer.asStateFlow()

    private val httpRouter = ArinHttpRouter(
        repository = repository,
        aiEngine = aiRepository,
        activeUserIdProvider = { _activeUser.value?.userId },
        serverStateProvider = { httpServerState.value },
        onDataMutated = {
            viewModelScope.launch {
                refreshWorkspaceAndStats()
                _systemLogs.value = repository.readSystemLogs()
            }
        },
        liveConnector = liveConnector,
        liveEngine = liveEngine,
        currentExpressionProvider = { _currentExpression.value },
        onEmotionChanged = { expr -> _currentExpression.value = expr },
        onSpeakTtsRequested = { text, expr ->
            val activeSettings = settings.value ?: CharacterSettingsEntity(userId = "default")
            speakWithExpression(text, null, expr, activeSettings)
        },
        internetEngine = internetEngine
    )

    private val httpServer = ArinLocalHttpServer(
        scope = viewModelScope,
        onRequest = httpRouter::route,
        onServerEvent = { tag, msg ->
            viewModelScope.launch {
                repository.appendSystemLog(tag, msg)
                _systemLogs.value = repository.readSystemLogs()
            }
        }
    )
    val httpServerState: StateFlow<HttpServerState> = httpServer.state

    val isSpeaking: StateFlow<Boolean> = voiceController.isSpeaking
    val speakingMessageId: StateFlow<Long?> = voiceController.speakingMessageId
    val mouthOpenness: StateFlow<Float> = voiceController.mouthOpenness
    val isListening: StateFlow<Boolean> = voiceController.isListening
    val partialTranscript: StateFlow<String> = voiceController.partialTranscript
    val micLevel: StateFlow<Float> = voiceController.micLevel
    val voiceError: StateFlow<String?> = voiceController.voiceError
    val activePlaybackSource: StateFlow<String> = voiceController.activePlaybackSource

    private val _studioTtsEnabled = MutableStateFlow(
        voiceIdentityPrefs.getBoolean(KEY_STUDIO_TTS_ENABLED, true)
    )
    val studioTtsEnabled: StateFlow<Boolean> = _studioTtsEnabled.asStateFlow()

    private val _selectedStudioVoice = MutableStateFlow(
        ArinStudioVoiceOption.fromNameOrDefault(voiceIdentityPrefs.getString(KEY_STUDIO_VOICE_NAME, null))
    )
    val selectedStudioVoice: StateFlow<ArinStudioVoiceOption> = _selectedStudioVoice.asStateFlow()

    private val _activeVoiceMood = MutableStateFlow(ArinVoiceMood.MEMBANTU)
    val activeVoiceMood: StateFlow<ArinVoiceMood> = _activeVoiceMood.asStateFlow()

    private val _isSynthesizingStudioVoice = MutableStateFlow(false)
    val isSynthesizingStudioVoice: StateFlow<Boolean> = _isSynthesizingStudioVoice.asStateFlow()

    private var messageCounterForBackup = 0

    init {
        viewModelScope.launch {
            workspaceManager.ensureWorkspaceStructure()
            autoBootServerAccount()
            while (isActive) {
                val nextClock = TimeCalendarBrain.nowSnapshot()
                if (nextClock.formattedTime != _clockSnapshot.value.formattedTime ||
                    nextClock.formattedDate != _clockSnapshot.value.formattedDate
                ) {
                    _clockSnapshot.value = nextClock
                }
                delay(_performanceProfile.value.clockPollIntervalMs)
            }
        }
    }

    private suspend fun autoBootServerAccount() {
        val existingUsers = repository.observeAllUsers().first()
        val serverUser = existingUsers.firstOrNull()
            ?: repository.createAccount("Arin Server Admin", "")
        repository.ensureWorkspaceAndModules(serverUser.userId)
        _activeUser.value = serverUser
        runAutoSystemBoot(serverUser.userId)
        loadServerConfigAndMaybeStart()
    }

    private suspend fun loadServerConfigAndMaybeStart() {
        val raw = repository.readConfigJson("SERVER")
        _serverConfigText.value = raw
        val json = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val port = json.optInt("httpPort", 8080).coerceIn(1024, 65535)
        val autoStart = json.optBoolean("autoStartServer", true)
        val allowLan = json.optBoolean("allowLanAccess", true)
        val apiToken = json.optString("apiToken", "")
        httpServer.updateConfigPreview(port, autoStart, apiToken, allowLan)
        if (autoStart) {
            httpServer.start(port = port, apiToken = apiToken, autoStart = true, allowLan = allowLan)
        }
    }

    fun createUserAccount(displayName: String, pin: String) {
        if (displayName.isBlank()) {
            _authError.value = "Nama pengguna tidak boleh kosong."
            return
        }
        viewModelScope.launch {
            _authError.value = null
            val account = repository.createAccount(displayName, pin)
            _activeUser.value = account
            _currentExpression.value = ArinExpression.SENANG
            runAutoSystemBoot(account.userId)
        }
    }

    fun signInWithAccount(account: UserAccountEntity, rawPin: String) {
        viewModelScope.launch {
            if (repository.verifyPin(account, rawPin)) {
                _authError.value = null
                repository.ensureWorkspaceAndModules(account.userId)
                _activeUser.value = account
                _currentExpression.value = ArinExpression.SENANG
                runAutoSystemBoot(account.userId)
            } else {
                _authError.value = "PIN salah. Coba periksa kembali ya."
            }
        }
    }

    fun signOut() {
        voiceController.stopSpeaking()
        voiceController.stopListening()
        _activeUser.value = null
        _authError.value = null
        _pendingAttachment.value = null
        _lastMciTrace.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun clearSystemNotice() {
        _systemNotice.value = null
    }

    fun attachImageUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                visionFileProcessor.processImageUri(uri)
            }.onSuccess { att ->
                _pendingAttachment.value = att
                _systemNotice.value = "Gambar \"${att.displayName}\" siap dianalisis Vision System."
                refreshStorageStats()
            }.onFailure { err ->
                _systemNotice.value = "Gagal memproses gambar: ${err.localizedMessage}"
            }
        }
    }

    fun attachDocumentUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                visionFileProcessor.processDocumentUri(uri)
            }.onSuccess { att ->
                _pendingAttachment.value = att
                _systemNotice.value = "File \"${att.displayName}\" berhasil dibaca File System."
                refreshStorageStats()
            }.onFailure { err ->
                _systemNotice.value = "Gagal membaca dokumen: ${err.localizedMessage}"
            }
        }
    }

    fun clearPendingAttachment() {
        _pendingAttachment.value = null
    }

    fun sendMessage(text: String, inputSource: String = "chat") {
        val user = _activeUser.value ?: return
        val attachment = _pendingAttachment.value
        val clean = text.trim().ifBlank {
            if (attachment != null) "Tolong baca dan jelaskan isi lampiran ${attachment.displayName} ini ya." else ""
        }
        if (clean.isEmpty() || _isThinking.value) return

        _pendingAttachment.value = null

        viewModelScope.launch {
            if (inputSource == "voice") {
                repository.saveVoiceLog(user.userId, clean)
            }

            repository.addMessage(
                userId = user.userId,
                sender = MessageSender.USER,
                text = clean,
                expression = _currentExpression.value,
                attachmentSummary = attachment?.let { "📎 ${it.displayName}" } ?: ""
            )

            _isThinking.value = true
            _currentExpression.value = ArinExpression.BERPIKIR
            voiceController.notifyArinThinking(true)

            try {
                val activeSettings = repository.getSettingsSnapshot(user.userId)
                val cfg = _clientConfig.value
                // Mode Klien HP -> Server AI Arin (kirim & terima data lewat HTTP)
                if (cfg.isRemoteMode && attachment == null) {
                    val remoteResult = remoteServerClient.sendChat(cfg, clean)
                    remoteResult.onSuccess { remote ->
                        _currentExpression.value = remote.expression
                        repository.addMessage(
                            userId = user.userId,
                            sender = MessageSender.ARIN,
                            text = remote.replyText.ifBlank { "Server AI Arin tidak mengembalikan teks." },
                            expression = remote.expression,
                            routeSource = "☁️ Server AI Arin (${remote.totalTimeMs} ms)"
                        )
                        if (activeSettings.autoSpeak && remote.replyText.isNotBlank()) {
                            speakWithExpression(remote.replyText, null, remote.expression, activeSettings)
                        }
                    }.onFailure { err ->
                        val msg = "Gagal terhubung ke Server AI Arin (${cfg.normalizedUrl}): ${err.localizedMessage ?: "Periksa alamat server & token"}."
                        _currentExpression.value = ArinExpression.SEDIH
                        repository.addMessage(
                            userId = user.userId,
                            sender = MessageSender.ARIN,
                            text = msg,
                            expression = ArinExpression.SEDIH,
                            routeSource = "📱 APK HP • Koneksi Terputus"
                        )
                        _systemNotice.value = msg
                    }
                    refreshWorkspaceAndStats()
                    return@launch
                }

                val memoriesSnapshot = repository.getMemoriesSnapshot(user.userId)
                val learnedSnapshot = repository.getLearnedSnapshot(user.userId)
                val knowledgeSnapshot = repository.getKnowledgeEntriesSnapshot(user.userId)
                val modulesSnapshot = repository.getBrainModulesSnapshot(user.userId)
                val recent = repository.getRecentMessages(user.userId)
                val clock = TimeCalendarBrain.nowSnapshot()

                val effectiveSource = when {
                    attachment?.isImage == true -> "image"
                    attachment != null -> "file"
                    else -> inputSource
                }

                val response = aiRepository.generateReply(
                    ArinAiRequest(
                        userId = user.userId,
                        userMessage = clean,
                        inputSource = effectiveSource,
                        settings = activeSettings,
                        memories = memoriesSnapshot,
                        learnedKnowledge = learnedSnapshot,
                        knowledgeEntries = knowledgeSnapshot,
                        brainModules = modulesSnapshot,
                        recentHistory = recent,
                        clock = clock,
                        attachment = attachment,
                        virtualLifeCue = virtualLifeCueProvider?.invoke().orEmpty()
                    )
                )

                if (activeSettings.memoryConsent && !response.isPlaceholderResponse && !ArinRepository.isSpamMessage(clean)) {
                    val learnedLabels = mutableListOf<String>()
                    response.learnedNewFact?.let { (cat, content, priority) ->
                        val updatedOld = repository.upsertMemory(user.userId, cat, content, priority, effectiveSource)
                        learnedLabels += if (updatedOld) "perbarui $cat" else "memori $cat"
                    }
                    response.learnedNewPhrase?.let { (trigger, reply, src) ->
                        repository.teachKnowledge(user.userId, trigger, reply, src)
                        learnedLabels += "pola \"$trigger\""
                    }
                    response.learnedKnowledgeVault?.let { (domain, title, content) ->
                        repository.upsertKnowledgeEntry(user.userId, domain, title, content, response.routeSource.label)
                        learnedLabels += "pengetahuan \"$title\""
                    }
                    // Simpan Chat Penting secara otomatis untuk Memory Engine AI ARIN ULTIMATE
                    val isImportantChat = clean.length >= 28 ||
                        clean.contains("?") ||
                        listOf("ingat", "penting", "jadwal", "rencana", "target", "bantu", "proyek", "tolong", "suka", "kebiasaan")
                            .any { clean.contains(it, ignoreCase = true) }
                    if (isImportantChat && response.learnedNewFact == null) {
                        val updatedOld = repository.upsertMemory(
                            userId = user.userId,
                            category = "Chat Penting",
                            content = clean.take(180),
                            priority = if (clean.contains("penting", ignoreCase = true) || clean.contains("ingat", ignoreCase = true)) 4 else 3,
                            sourceType = effectiveSource
                        )
                        learnedLabels += if (updatedOld) "perbarui chat penting" else "simpan chat penting"
                    }
                    if (learnedLabels.isNotEmpty()) {
                        val tag = if (response.routeSource.isOnline) "API_LEARN" else "MEMORY_ENGINE"
                        repository.appendSystemLog(
                            tag,
                            "AI Arin Belajar Otomatis: ${learnedLabels.joinToString(", ")}"
                        )
                    }
                }
                response.createdPluginNote?.let { (title, content) ->
                    repository.addPluginItem(user.userId, "NOTE", title, content)
                }
                response.createdPluginReminder?.let { (title, content, schedule) ->
                    repository.addPluginItem(user.userId, "REMINDER", title, content, schedule)
                }
                response.createdPluginTask?.let { (title, content, schedule) ->
                    repository.addPluginItem(user.userId, "TASK", title, content, schedule)
                }
                response.matchedKnowledgeId?.let { id ->
                    repository.markKnowledgeUsed(id)
                }

                _lastMciTrace.value = response.mciTrace
                val traceSummary = response.mciTrace?.let {
                    "MCI 10 Tahap (${it.totalTimeMs} ms) • ${it.steps.size} langkah"
                } ?: ""

                val restingVirtual = virtualLifeRestModeProvider?.invoke() == true
                val finalReplyText = if (
                    restingVirtual &&
                    !response.replyText.contains("istirahat virtual", ignoreCase = true) &&
                    !response.replyText.contains("mode tidur", ignoreCase = true)
                ) {
                    "_(Aku sedang dalam mode istirahat virtual, tapi tetap siap membantumu sekarang.)_\n\n${response.replyText}"
                } else {
                    response.replyText
                }

                // Update virtual life emotion & save pleasant conversations to persistent memory
                virtualLifeInteractionHandler?.invoke(clean) { _, detail ->
                    if (activeSettings.memoryConsent && !ArinRepository.isSpamMessage(clean)) {
                        viewModelScope.launch {
                            runCatching {
                                repository.upsertMemory(
                                    userId = user.userId,
                                    category = "Pengalaman Positif",
                                    content = detail.take(180),
                                    priority = 4,
                                    sourceType = effectiveSource
                                )
                            }
                        }
                    }
                }

                _currentExpression.value = response.expression
                repository.addMessage(
                    userId = user.userId,
                    sender = MessageSender.ARIN,
                    text = finalReplyText,
                    expression = response.expression,
                    isPlaceholderAi = response.isPlaceholderResponse,
                    routeSource = response.routeSource.label,
                    mciTraceSummary = traceSummary
                )

                messageCounterForBackup++
                if (activeSettings.autoBackupEnabled && messageCounterForBackup % 8 == 0) {
                    runCatching { repository.createBackup(user.userId) }
                }

                refreshWorkspaceAndStats()

                if (activeSettings.autoSpeak) {
                    speakWithExpression(finalReplyText, null, response.expression, activeSettings)
                }
            } finally {
                _isThinking.value = false
                voiceController.notifyArinThinking(false)
            }
        }
    }

    private fun speakWithExpression(
        text: String,
        messageId: Long?,
        expression: ArinExpression,
        activeSettings: CharacterSettingsEntity,
        explicitMood: ArinVoiceMood? = null,
        announceFallbackNotice: Boolean = false
    ) {
        studioTtsJob?.cancel()
        _isSynthesizingStudioVoice.value = false

        val style = _voiceStyle.value
        val mood = explicitMood ?: ArinVoiceIdentity.detectMood(text, expression)
        _activeVoiceMood.value = mood

        val isRestMode = virtualLifeRestModeProvider?.invoke() == true
        val (lifeRate, lifePitch) = virtualLifeVoiceFactorProvider?.invoke() ?: (1.0f to 1.0f)

        val localRate = (
            activeSettings.speechRate *
                ArinVoiceIdentity.BASELINE_HEROINE_RATE *
                expression.rateMultiplier *
                style.rateFactor *
                mood.rateMultiplier *
                lifeRate
            ).coerceIn(0.65f, 1.45f)
        val localPitch = (
            activeSettings.speechPitch *
                ArinVoiceIdentity.BASELINE_HEROINE_PITCH *
                expression.pitchMultiplier *
                style.pitchFactor *
                mood.pitchMultiplier *
                lifePitch
            ).coerceIn(0.75f, 1.35f)
        val basePause = if (activeSettings.speechPauseMs > 0) {
            activeSettings.speechPauseMs
        } else {
            ArinVoiceIdentity.BASELINE_HEROINE_PAUSE_MS
        }
        val localPauseMs = (basePause * mood.pauseMultiplier).toInt().coerceIn(100, 1200)

        val useStudio = _studioTtsEnabled.value && internetEngine.checkConnectivity().isOnline
        if (!useStudio) {
            if (announceFallbackNotice && _studioTtsEnabled.value) {
                _systemNotice.value = "Offline — memutar suara lokal alami Arin (${mood.labelId})."
            }
            voiceController.speak(
                text = text,
                messageId = messageId,
                speechRate = localRate,
                speechPitch = localPitch,
                speechPauseMs = localPauseMs,
                voiceVolume = activeSettings.voiceVolume
            )
            return
        }

        val chosenVoice = _selectedStudioVoice.value
        _isSynthesizingStudioVoice.value = true
        studioTtsJob = viewModelScope.launch {
            try {
                val result = studioTtsGateway.synthesizeSpeech(
                    text = text,
                    mood = mood,
                    voiceOption = chosenVoice,
                    isRestMode = isRestMode
                )
                result.onSuccess { speech ->
                    voiceController.playStudioPcm48k(
                        pcmBytes = speech.pcm48k,
                        sampleRate = speech.sampleRate,
                        volume = activeSettings.voiceVolume,
                        messageId = messageId,
                        label = "Studio 48 kHz • ${speech.voiceName}"
                    )
                }.onFailure { err ->
                    if (announceFallbackNotice) {
                        _systemNotice.value = "Suara Studio AI belum tersedia (${err.localizedMessage ?: "fallback"}) — beralih ke suara lokal alami."
                    }
                    voiceController.speak(
                        text = text,
                        messageId = messageId,
                        speechRate = localRate,
                        speechPitch = localPitch,
                        speechPauseMs = localPauseMs,
                        voiceVolume = activeSettings.voiceVolume
                    )
                }
            } finally {
                _isSynthesizingStudioVoice.value = false
            }
        }
    }

    fun setStudioTtsEnabled(enabled: Boolean) {
        _studioTtsEnabled.value = enabled
        voiceIdentityPrefs.edit().putBoolean(KEY_STUDIO_TTS_ENABLED, enabled).apply()
        _systemNotice.value = if (enabled) {
            "Suara Studio AI 48 kHz diaktifkan (otomatis ke suara lokal saat offline)."
        } else {
            "Mode suara lokal alami diaktifkan."
        }
    }

    fun selectStudioVoice(option: ArinStudioVoiceOption) {
        _selectedStudioVoice.value = option
        voiceIdentityPrefs.edit().putString(KEY_STUDIO_VOICE_NAME, option.voiceName).apply()
        _systemNotice.value = "Karakter suara Arin dipilih: ${option.voiceName} (${option.labelId})."
    }

    fun previewHeroineVoiceMood(mood: ArinVoiceMood) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val s = repository.getSettingsSnapshot(user.userId)
            val expr = when (mood) {
                ArinVoiceMood.MENYAPA -> ArinExpression.SENANG
                ArinVoiceMood.MENJELASKAN -> ArinExpression.BERPIKIR
                ArinVoiceMood.MEMBANTU -> ArinExpression.SAYANG
                ArinVoiceMood.MENYEMANGATI -> ArinExpression.PERCAYA_DIRI
                ArinVoiceMood.SERIUS -> ArinExpression.MARAH_TERKONTROL
                ArinVoiceMood.BERCANDA -> ArinExpression.LUCU
                ArinVoiceMood.TERKEJUT -> ArinExpression.KAGET
            }
            _currentExpression.value = expr
            speakWithExpression(
                text = mood.sampleLine,
                messageId = null,
                expression = expr,
                activeSettings = s,
                explicitMood = mood,
                announceFallbackNotice = true
            )
        }
    }

    fun selectVoiceStyle(style: ArinVoiceStyle) {
        _voiceStyle.value = style
    }

    fun performEntertainment(output: ArinEntertainmentOutput) {
        _voiceStyle.value = output.recommendedStyle
        _currentExpression.value = output.expression
        _activeKaraokeLines.value = output.lyricsLines
        liveConnector.updateProcessingState(
            processing = false,
            viewerName = output.title,
            replyText = output.spokenText
        )
        viewModelScope.launch {
            val user = _activeUser.value
            val activeSettings = user?.let { repository.getSettingsSnapshot(it.userId) }
                ?: CharacterSettingsEntity(userId = "default")
            if (output.saveAsJingle && user != null && activeSettings.memoryConsent) {
                repository.upsertMemory(
                    userId = user.userId,
                    category = "Lagu & Jingle Arin",
                    content = "${output.title}: ${output.spokenText}",
                    priority = 4,
                    sourceType = "entertainment"
                )
                refreshWorkspaceAndStats()
            }
            speakWithExpression(output.spokenText, null, output.expression, activeSettings)
        }
    }

    fun composeOriginalJingle(topic: String) {
        performEntertainment(ArinEntertainmentEngine.composeOriginalJingle(topic))
    }

    fun composeOriginalLyrics(topic: String) {
        performEntertainment(ArinEntertainmentEngine.composeOriginalLyrics(topic))
    }

    fun startLiveQuiz() {
        val quiz = ArinEntertainmentEngine.nextQuiz()
        _activeQuiz.value = quiz
        performEntertainment(
            ArinEntertainmentOutput(
                title = "Kuis LIVE",
                spokenText = "Waktunya kuis kilat! ${quiz.question} Tulis jawaban kalian di komentar ya!",
                expression = ArinExpression.KAGUM,
                recommendedStyle = ArinVoiceStyle.SEMANGAT
            )
        )
    }

    fun revealQuizAnswer() {
        val quiz = _activeQuiz.value ?: return
        _activeQuiz.value = null
        performEntertainment(
            ArinEntertainmentOutput(
                title = "Jawaban Kuis",
                spokenText = "Waktunya pengumuman! Jawabannya adalah ${quiz.displayAnswer}! Keren banget buat kalian yang benar!",
                expression = ArinExpression.TERTAWA,
                recommendedStyle = ArinVoiceStyle.CERIA
            )
        )
    }

    fun startLiveCountdown() {
        if (_countdownSeconds.value > 0) return
        viewModelScope.launch {
            val user = _activeUser.value
            val activeSettings = user?.let { repository.getSettingsSnapshot(it.userId) }
                ?: CharacterSettingsEntity(userId = "default")
            for (sec in 5 downTo 1) {
                _countdownSeconds.value = sec
                liveConnector.updateProcessingState(false, "Hitung Mundur", "$sec...")
                speakWithExpression("$sec", null, ArinExpression.PERCAYA_DIRI, activeSettings)
                delay(1_100L)
            }
            _countdownSeconds.value = 0
            performEntertainment(
                ArinEntertainmentOutput(
                    title = "Event LIVE Dimulai!",
                    spokenText = "Mulai! Selamat menikmati keseruan bareng Arin!",
                    expression = ArinExpression.KAGUM,
                    recommendedStyle = ArinVoiceStyle.SEMANGAT
                )
            )
        }
    }

    fun setExpressionManual(expression: ArinExpression) {
        _currentExpression.value = expression
    }

    fun onAvatarTapped() {
        val user = _activeUser.value ?: return
        val nextExpr = when (_currentExpression.value) {
            ArinExpression.SENANG -> ArinExpression.SAYANG
            ArinExpression.SAYANG -> ArinExpression.MALU
            ArinExpression.MALU -> ArinExpression.SALTING
            ArinExpression.SALTING -> ArinExpression.KAGUM
            ArinExpression.KAGUM -> ArinExpression.LUCU
            ArinExpression.LUCU -> ArinExpression.TERTAWA
            ArinExpression.TERTAWA -> ArinExpression.PERCAYA_DIRI
            ArinExpression.PERCAYA_DIRI -> ArinExpression.KAGET
            ArinExpression.KAGET -> ArinExpression.BERPIKIR
            ArinExpression.BERPIKIR -> ArinExpression.MENGANTUK
            ArinExpression.MENGANTUK -> ArinExpression.SEDIH
            ArinExpression.SEDIH -> ArinExpression.KECEWA
            ArinExpression.KECEWA -> ArinExpression.KESAL
            ArinExpression.KESAL -> ArinExpression.MARAH_TERKONTROL
            ArinExpression.MARAH_TERKONTROL -> ArinExpression.SENANG
        }
        _currentExpression.value = nextExpr
        val line = when (nextExpr) {
            ArinExpression.SENANG -> "Aku senang sekali bisa ngobrol denganmu, ${user.displayName}!"
            ArinExpression.SAYANG -> "Senang sekali bertemu lagi dengan kamu, ${user.displayName}. Terima kasih sudah selalu mendukung Arin."
            ArinExpression.MALU -> "Hehe... Arin jadi malu dengarnya. Terima kasih, Arin senang bisa membuat kalian nyaman."
            ArinExpression.SALTING -> "Wah... Arin jadi bingung mau jawab apa 🤭 Hehe, pertanyaannya bikin Arin kaget."
            ArinExpression.KAGUM -> "Wah, itu ide yang keren! Arin jadi semangat melihat dukungan kalian."
            ArinExpression.LUCU -> "Haha lucu banget sih kamu, ${user.displayName}!"
            ArinExpression.TERTAWA -> "Wkwk Arin jadi ikut ketawa nih!"
            ArinExpression.PERCAYA_DIRI -> "Tenang saja ${user.displayName}, bareng Arin pasti beres!"
            ArinExpression.KAGET -> "Eh, kamu mengetukku! Ada hal seru apa nih?"
            ArinExpression.BERPIKIR -> "Hmm, MCI lagi memikirkan cara terbaik untuk membantumu hari ini."
            ArinExpression.MENGANTUK -> "Hoam… kalau sudah malam, santai dan jangan lupa istirahat ya."
            ArinExpression.SEDIH -> "Kalau kamu lagi sedih, ceritakan saja ke aku ya."
            ArinExpression.KECEWA -> "Kalau lagi kecewa, nggak apa-apa cerita pelan-pelan ke Arin ya."
            ArinExpression.KESAL -> "Huh, kalau ada yang bikin kesal tarik napas dulu ya."
            ArinExpression.MARAH_TERKONTROL -> "Arin tetap tenang dan terkontrol supaya bisa bantu cari solusi terbaik."
        }
        viewModelScope.launch {
            val activeSettings = repository.getSettingsSnapshot(user.userId)
            if (activeSettings.autoSpeak) {
                speakWithExpression(line, null, nextExpr, activeSettings)
            }
        }
    }

    fun speakMessage(message: ChatMessageEntity) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val activeSettings = repository.getSettingsSnapshot(user.userId)
            val expr = ArinExpression.fromNameOrDefault(message.expression)
            _currentExpression.value = expr
            speakWithExpression(message.text, message.id, expr, activeSettings)
        }
    }

    fun stopSpeaking() {
        studioTtsJob?.cancel()
        _isSynthesizingStudioVoice.value = false
        voiceController.stopSpeaking()
    }

    fun startVoiceInput() {
        voiceController.startListening(
            onFinalResult = { recognizedText ->
                sendMessage(recognizedText, inputSource = "voice")
            },
            onAudioRecordedFallback = { wavBytes ->
                viewModelScope.launch {
                    _systemNotice.value = "Mengenali rekaman suara..."
                    onlineGateway.transcribeWavAudio(wavBytes)
                        .onSuccess { transcript ->
                            if (transcript.isNotBlank()) {
                                sendMessage(transcript, inputSource = "voice")
                            }
                        }
                        .onFailure { err ->
                            voiceController.reportError(
                                err.localizedMessage ?: "Gagal mengenali suara. Pastikan koneksi internet & Firebase AI Logic aktif."
                            )
                        }
                }
            }
        )
    }

    fun stopVoiceInput() {
        voiceController.stopListening()
    }

    fun clearVoiceError() {
        voiceController.clearError()
    }

    fun toggleFavorite(messageId: Long, isFavorite: Boolean) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.setMessageFavorite(user.userId, messageId, isFavorite)
        }
    }

    // --- Memory Manager (5GB, Priority, Edit, Filter, Compress, Backup, Restore) ---
    fun addOrUpdateMemory(category: String, content: String, priority: Int = 3) {
        val user = _activeUser.value ?: return
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.upsertMemory(user.userId, category, content, priority, "manual")
            refreshWorkspaceAndStats()
        }
    }

    fun editMemory(id: Long, category: String, content: String, priority: Int) {
        val user = _activeUser.value ?: return
        if (content.isBlank()) return
        viewModelScope.launch {
            repository.updateMemoryById(user.userId, id, category, content, priority)
            _systemNotice.value = "Memori berhasil diperbarui."
            refreshWorkspaceAndStats()
        }
    }

    fun deleteMemory(id: Long) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.deleteMemory(user.userId, id)
            refreshWorkspaceAndStats()
        }
    }

    fun teachNewWord(trigger: String, reply: String) {
        val user = _activeUser.value ?: return
        if (trigger.isBlank() || reply.isBlank()) return
        viewModelScope.launch {
            val updated = repository.teachKnowledge(user.userId, trigger, reply, "manual")
            _systemNotice.value = if (updated) "Kosakata \"$trigger\" diperbarui!" else "Kosakata \"$trigger\" disimpan!"
            refreshWorkspaceAndStats()
        }
    }

    fun deleteLearnedWord(id: Long) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.deleteLearnedKnowledge(user.userId, id)
            refreshWorkspaceAndStats()
        }
    }

    fun cleanupAndMergeMemories() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val (spamRemoved, merged) = repository.deduplicateAndCleanMemories(user.userId)
            refreshWorkspaceAndStats()
            _systemNotice.value = if (spamRemoved > 0 || merged > 0) {
                "Pembersihan selesai: $spamRemoved spam dihapus, $merged memori mirip digabungkan."
            } else {
                "Memori sudah bersih — tidak ada spam atau duplikat."
            }
        }
    }

    fun compressMemoryNow() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val (count, archive) = repository.compressMemory(user.userId)
            refreshWorkspaceAndStats()
            _systemNotice.value = if (count > 0 || archive != null) {
                "Kompresi selesai: $count item diarsipkan${archive?.let { " ke ${it.name}" } ?: ""}."
            } else {
                "Belum ada memori prioritas rendah atau riwayat lama yang perlu dikompresi."
            }
        }
    }

    fun createBackupNow() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            runCatching {
                repository.createBackup(user.userId)
            }.onSuccess { file ->
                refreshWorkspaceAndStats()
                _systemNotice.value = "Backup tersimpan: ${file.name}"
            }.onFailure { err ->
                _systemNotice.value = "Gagal membuat backup: ${err.localizedMessage}"
            }
        }
    }

    fun restoreBackupFile(file: File) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            runCatching {
                repository.restoreFromBackupFile(user.userId, file)
            }.onSuccess { msg ->
                refreshWorkspaceAndStats()
                _systemNotice.value = msg
            }.onFailure { err ->
                _systemNotice.value = "Gagal memulihkan backup: ${err.localizedMessage}"
            }
        }
    }

    fun exportBackupToUri(uri: Uri) {
        val user = _activeUser.value ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                val json = repository.exportPlainBackupJson(user.userId)
                // Save an internal copy inside BackupServer as well
                runCatching { repository.createBackup(user.userId) }
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write(json)
                    } ?: error("Tidak bisa membuka lokasi penyimpanan HP")
                }
                json.length
            }.onSuccess { bytes ->
                refreshWorkspaceAndStats()
                _systemNotice.value = "Cadangan berhasil disimpan ke HP (${(bytes / 1024).coerceAtLeast(1)} KB). Aman walau aplikasi dihapus!"
            }.onFailure { err ->
                _systemNotice.value = "Gagal menyimpan cadangan ke HP: ${err.localizedMessage}"
            }
        }
    }

    fun importBackupFromUri(uri: Uri) {
        val user = _activeUser.value ?: return
        val app = getApplication<Application>()
        viewModelScope.launch {
            runCatching {
                val rawText = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    app.contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        if (bytes.size >= 2 && bytes[0] == 0x1f.toByte() && bytes[1] == 0x8b.toByte()) {
                            java.util.zip.GZIPInputStream(bytes.inputStream())
                                .bufferedReader(Charsets.UTF_8).readText()
                        } else {
                            String(bytes, Charsets.UTF_8)
                        }
                    } ?: error("File cadangan tidak dapat dibaca")
                }
                repository.restoreFromExternalContent(user.userId, rawText, "File HP")
            }.onSuccess { msg ->
                refreshWorkspaceAndStats()
                _systemNotice.value = msg
            }.onFailure { err ->
                _systemNotice.value = "Gagal memulihkan file dari HP: ${err.localizedMessage}"
            }
        }
    }

    fun clearChatHistory() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.clearMessages(user.userId)
            refreshWorkspaceAndStats()
        }
    }

    fun clearAllMemories() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.clearMemories(user.userId)
            refreshWorkspaceAndStats()
        }
    }

    // --- Knowledge Engine & Internet Brain ---
    fun addKnowledgeEntry(domain: String, title: String, content: String) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.upsertKnowledgeEntry(user.userId, domain, title, content, "Input Pengguna")
            refreshWorkspaceAndStats()
            _systemNotice.value = "Pengetahuan \"$title\" ditambahkan ke Knowledge Engine."
        }
    }

    fun learnTopicFromApi(domain: String, topic: String) {
        val user = _activeUser.value ?: return
        val cleanTopic = topic.trim()
        if (cleanTopic.isBlank() || _isLearningFromApi.value) return
        viewModelScope.launch {
            _isLearningFromApi.value = true
            try {
                val activeSettings = repository.getSettingsSnapshot(user.userId)
                val response = aiRepository.studyTopicViaApi(
                    request = ArinAiRequest(
                        userId = user.userId,
                        userMessage = cleanTopic,
                        inputSource = "api_study",
                        settings = activeSettings,
                        memories = repository.getMemoriesSnapshot(user.userId),
                        learnedKnowledge = repository.getLearnedSnapshot(user.userId),
                        knowledgeEntries = repository.getKnowledgeEntriesSnapshot(user.userId),
                        brainModules = repository.getBrainModulesSnapshot(user.userId),
                        recentHistory = emptyList(),
                        clock = TimeCalendarBrain.nowSnapshot()
                    ),
                    domain = domain,
                    topic = cleanTopic,
                    callName = user.displayName
                )
                if (response.isPlaceholderResponse) {
                    _systemNotice.value = response.replyText.take(140)
                } else {
                    val savedTitle = response.learnedKnowledgeVault?.second ?: cleanTopic
                    val savedBody = response.learnedKnowledgeVault?.third ?: response.replyText.take(650)
                    val savedDomain = response.learnedKnowledgeVault?.first?.ifBlank { domain } ?: domain
                    repository.upsertKnowledgeEntry(user.userId, savedDomain, savedTitle, savedBody, "API Key • Auto-Learn")
                    val trigger = response.learnedNewPhrase?.first ?: cleanTopic.lowercase()
                    repository.teachKnowledge(user.userId, trigger, savedBody.take(420), "api_study")
                    repository.appendSystemLog("API_LEARN", "Belajar mandiri dari API: [$savedDomain] $savedTitle")
                    _systemLogs.value = repository.readSystemLogs()
                    refreshWorkspaceAndStats()
                    _systemNotice.value = "Arin berhasil belajar \"$savedTitle\" dari API & menyimpan ke otak lokal!"
                }
            } finally {
                _isLearningFromApi.value = false
            }
        }
    }

    fun deleteKnowledgeEntry(id: Long) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.deleteKnowledgeEntry(user.userId, id)
            refreshWorkspaceAndStats()
        }
    }

    // --- Brain Modules & Evolution Engine ---
    fun toggleBrainModule(moduleId: Int, enabled: Boolean) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.setBrainModuleEnabled(user.userId, moduleId, enabled)
            refreshOtakJson()
        }
    }

    fun editBrainModule(moduleId: Int, name: String, category: String, description: String, customRule: String) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.updateBrainModule(user.userId, moduleId, name, category, description, customRule)
            refreshOtakJson()
            _systemNotice.value = "Modul \"$name\" diperbarui tanpa build ulang!"
        }
    }

    fun addCustomBrainModule(name: String, category: String, description: String, customRule: String) {
        val user = _activeUser.value ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.addCustomBrainModule(user.userId, name, category, description, customRule)
            refreshOtakJson()
            _systemNotice.value = "Modul baru \"$name\" ditambahkan oleh Evolution Engine!"
        }
    }

    fun deleteCustomBrainModule(moduleId: Int) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.deleteCustomBrainModule(user.userId, moduleId)
            refreshOtakJson()
        }
    }

    // --- Plugin Engine (Notes, Reminders, Translator) ---
    fun addPluginItem(type: String, title: String, content: String, scheduleText: String = "") {
        val user = _activeUser.value ?: return
        if (title.isBlank() && content.isBlank()) return
        viewModelScope.launch {
            repository.addPluginItem(
                userId = user.userId,
                type = type,
                title = title.ifBlank { content.take(28) },
                content = content.ifBlank { title },
                scheduleText = scheduleText
            )
            _systemNotice.value = when (type) {
                "NOTE" -> "Catatan ditambahkan."
                "TASK" -> "Tugas ditambahkan ke Task Manager."
                else -> "Pengingat ditambahkan."
            }
        }
    }

    fun togglePluginDone(id: Long, done: Boolean) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.togglePluginItemDone(user.userId, id, done)
        }
    }

    fun deletePluginItem(id: Long) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.deletePluginItem(user.userId, id)
        }
    }

    fun translateWithArin(text: String, targetLanguage: String) {
        val user = _activeUser.value ?: return
        if (text.isBlank()) return
        viewModelScope.launch {
            _translatorResult.value = "Menerjemahkan ke $targetLanguage…"
            val activeSettings = repository.getSettingsSnapshot(user.userId)
            val response = aiRepository.generateReply(
                ArinAiRequest(
                    userId = user.userId,
                    userMessage = "Terjemahkan teks berikut ke bahasa $targetLanguage secara natural dan tampilkan hasilnya langsung:\n$text",
                    inputSource = "plugin_translator",
                    settings = activeSettings,
                    memories = repository.getMemoriesSnapshot(user.userId),
                    learnedKnowledge = repository.getLearnedSnapshot(user.userId),
                    knowledgeEntries = repository.getKnowledgeEntriesSnapshot(user.userId),
                    brainModules = repository.getBrainModulesSnapshot(user.userId),
                    recentHistory = emptyList(),
                    clock = TimeCalendarBrain.nowSnapshot()
                )
            )
            _translatorResult.value = response.replyText
        }
    }

    // --- Self Diagnosis & Auto Repair ---
    fun runSelfDiagnosis() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val s = repository.getSettingsSnapshot(user.userId)
            val mods = repository.getBrainModulesSnapshot(user.userId)
            val report = diagnosisEngine.runDiagnostics(s, mods, voiceController)
            _diagnosisReport.value = report

            val detailsArr = JSONArray()
            report.checks.forEach { c ->
                detailsArr.put(JSONObject().apply {
                    put("name", c.name)
                    put("ok", c.ok)
                    put("detail", c.detail)
                })
            }
            val summary = "${report.checks.count { it.ok }}/${report.checks.size} komponen sehat • ${report.activeModuleCount}/${report.totalModuleCount} modul aktif"
            repository.saveDiagnosisLog(user.userId, summary, report.overallHealthy, detailsArr.toString())
            refreshStorageStats()
        }
    }

    fun repairSystemConfig() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            workspaceManager.ensureWorkspaceStructure()
            repository.ensureWorkspaceAndModules(user.userId)
            refreshWorkspaceAndStats()
            runSelfDiagnosis()
            _systemNotice.value = "Konfigurasi, folder /ArinMemory, ArinAI, ArinServer, serta 165+ modul berhasil diperiksa & diperbaiki."
        }
    }

    fun updateSettings(transform: (CharacterSettingsEntity) -> CharacterSettingsEntity) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val current = repository.getSettingsSnapshot(user.userId)
            val updated = transform(current)
            repository.updateSettings(updated)
            refreshOtakJson()
            refreshAutoStatus(updated)
        }
    }

    fun testVoiceSettings() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val s = repository.getSettingsSnapshot(user.userId)
            _currentExpression.value = ArinExpression.SENANG
            speakWithExpression(
                text = "Halo ${user.displayName}, ini suara orisinal Arin yang hangat, lembut, dan siap menemani perjalananmu hari ini. Semoga nyaman didengar ya!",
                messageId = null,
                expression = ArinExpression.SENANG,
                activeSettings = s,
                explicitMood = ArinVoiceMood.MENYAPA,
                announceFallbackNotice = true
            )
        }
    }

    fun testCustomVoice(sampleText: String) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val s = repository.getSettingsSnapshot(user.userId)
            val text = sampleText.trim().ifBlank {
                "Halo ${user.displayName}, ini uji suara orisinal Arin bernuansa pahlawan fantasi modern!"
            }
            speakWithExpression(
                text = text,
                messageId = null,
                expression = _currentExpression.value,
                activeSettings = s,
                announceFallbackNotice = true
            )
        }
    }

    // --- Auto System Engine, Server Hub & Alfa.Studio ---
    private suspend fun runAutoSystemBoot(userId: String) {
        val s = repository.getSettingsSnapshot(userId)
        repository.appendSystemLog("AUTO_START", "Auto Start & Auto Load Module dimulai untuk user $userId.")
        if (s.autoOptimizationEnabled) {
            repository.runAutoOptimization(userId)
        }
        if (s.autoDiagnosisEnabled) {
            val mods = repository.getBrainModulesSnapshot(userId)
            val report = diagnosisEngine.runDiagnostics(s, mods, voiceController)
            _diagnosisReport.value = report
        }
        refreshWorkspaceAndStats()
        refreshDeveloperWorkspace()
        refreshAutoStatus(s, "Auto Start, Load Module & Diagnosis selesai")
    }

    private fun refreshAutoStatus(s: CharacterSettingsEntity, summary: String = _autoSystemStatus.value.lastRunSummary) {
        _autoSystemStatus.value = AutoSystemStatus(
            autoStart = true,
            autoLoadModule = true,
            autoSave = s.memoryConsent,
            autoBackup = s.autoBackupEnabled,
            autoDiagnosis = s.autoDiagnosisEnabled,
            autoUpdate = s.autoUpdateEnabled,
            autoOptimization = s.autoOptimizationEnabled,
            autoEvolution = s.autoEvolutionEnabled,
            serverSyncEnabled = s.serverHubSyncEnabled,
            lastRunSummary = summary
        )
    }

    fun syncServerHubNow() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            repository.appendSystemLog("SERVER_HUB", "Sinkronisasi ArinServer Hub dijalankan manual.")
            refreshWorkspaceAndStats()
            refreshDeveloperWorkspace()
            _systemNotice.value = "ArinServer Hub (9 folder & MemoryStorage 100GB) berhasil disinkronkan!"
        }
    }

    fun runAutoOptimization() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val reclaimed = repository.runAutoOptimization(user.userId)
            refreshWorkspaceAndStats()
            refreshDeveloperWorkspace()
            _systemNotice.value = "Auto Optimization selesai ($reclaimed byte cache/log dibersihkan)."
        }
    }

    fun clearSystemLogs() {
        viewModelScope.launch {
            repository.clearSystemLogs()
            _systemLogs.value = emptyList()
            _systemNotice.value = "Log sistem ArinAI/Logs dibersihkan."
        }
    }

    fun refreshDeveloperWorkspace() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            _systemLogs.value = repository.readSystemLogs()
            _alfaVersions.value = repository.listAlfaVersions()
            _mciConfigText.value = repository.readConfigJson("MCI")
            _serverConfigText.value = repository.readConfigJson("SERVER")
            _otakJsonPreview.value = repository.syncOtakJson(user.userId)
        }
    }

    fun saveConfigFile(target: String, rawJson: String) {
        viewModelScope.launch {
            repository.saveConfigJson(target, rawJson)
                .onSuccess { formatted ->
                    if (target == "SERVER") _serverConfigText.value = formatted else _mciConfigText.value = formatted
                    _systemLogs.value = repository.readSystemLogs()
                    _systemNotice.value = "Konfigurasi $target berhasil disimpan!"
                }
                .onFailure { err ->
                    _systemNotice.value = "JSON belum valid: ${err.localizedMessage}"
                }
        }
    }

    fun createAlfaVersionSnapshot(versionTag: String, summary: String) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            val rec = repository.createAlfaVersionSnapshot(user.userId, versionTag, summary)
            _alfaVersions.value = repository.listAlfaVersions()
            _systemLogs.value = repository.readSystemLogs()
            refreshStorageStats()
            _systemNotice.value = "Snapshot build ${rec.versionTag} tersimpan di ArinAI/AlfaStudio."
        }
    }

    fun restoreAlfaVersionSnapshot(record: AlfaStudioVersionRecord) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            runCatching {
                repository.restoreAlfaVersionSnapshot(user.userId, record)
            }.onSuccess { msg ->
                refreshWorkspaceAndStats()
                refreshDeveloperWorkspace()
                _systemNotice.value = msg
            }.onFailure { err ->
                _systemNotice.value = "Gagal memulihkan snapshot: ${err.localizedMessage}"
            }
        }
    }

    fun askAlfaDevAssistant(prompt: String) {
        val user = _activeUser.value ?: return
        if (prompt.isBlank() || _isAlfaAssistantThinking.value) return
        viewModelScope.launch {
            _isAlfaAssistantThinking.value = true
            try {
                val activeSettings = repository.getSettingsSnapshot(user.userId)
                val response = aiRepository.generateReply(
                    ArinAiRequest(
                        userId = user.userId,
                        userMessage = "Sebagai AI Development Assistant di Alfa.Studio untuk proyek Ai Arin Super Core (MCI 10 tahap, 171+ modul, Memori 100GB, ArinServer), bantu pertanyaan teknis ini secara ringkas dan praktis:\n$prompt",
                        inputSource = "alfa_studio_dev",
                        settings = activeSettings,
                        memories = repository.getMemoriesSnapshot(user.userId),
                        learnedKnowledge = repository.getLearnedSnapshot(user.userId),
                        knowledgeEntries = repository.getKnowledgeEntriesSnapshot(user.userId),
                        brainModules = repository.getBrainModulesSnapshot(user.userId),
                        recentHistory = emptyList(),
                        clock = TimeCalendarBrain.nowSnapshot()
                    )
                )
                _alfaAssistantReply.value = response.replyText
                repository.appendSystemLog("ALFA_ASSISTANT", "Dev prompt dijawab via ${response.routeSource.label}.")
                _systemLogs.value = repository.readSystemLogs()
            } finally {
                _isAlfaAssistantThinking.value = false
            }
        }
    }

    fun refreshOtakJson() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            _otakJsonPreview.value = repository.syncOtakJson(user.userId)
        }
    }

    fun refreshStorageStats() {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            _storageStats.value = repository.computeStorageStats(user.userId)
            _backupFiles.value = repository.listBackupFiles()
        }
    }

    private suspend fun refreshWorkspaceAndStats() {
        val user = _activeUser.value ?: return
        _otakJsonPreview.value = repository.syncOtakJson(user.userId)
        _storageStats.value = repository.computeStorageStats(user.userId)
        _backupFiles.value = repository.listBackupFiles()
    }

    // --- Embedded HTTP Server Controls ---
    fun startHttpServer() {
        val current = httpServerState.value
        httpServer.start(
            port = current.port,
            apiToken = current.apiToken,
            autoStart = current.autoStart,
            allowLan = current.allowLan
        )
        _systemNotice.value = "Menyalakan Arin Server di port ${current.port}…"
    }

    fun stopHttpServer() {
        httpServer.stop()
        _systemNotice.value = "Arin Server dihentikan."
    }

    fun restartHttpServer() {
        val current = httpServerState.value
        httpServer.start(
            port = current.port,
            apiToken = current.apiToken,
            autoStart = current.autoStart,
            allowLan = current.allowLan
        )
        _systemNotice.value = "Arin Server dimuat ulang di port ${current.port}."
    }

    fun saveServerNetworkConfig(port: Int, autoStart: Boolean, apiToken: String, allowLan: Boolean) {
        val safePort = port.coerceIn(1024, 65535)
        val cleanToken = apiToken.trim()
        viewModelScope.launch {
            val existingRaw = repository.readConfigJson("SERVER")
            val obj = runCatching { JSONObject(existingRaw) }.getOrElse { JSONObject() }
            obj.put("serverName", "Arin Server Hub")
            obj.put("httpPort", safePort)
            obj.put("autoStartServer", autoStart)
            obj.put("allowLanAccess", allowLan)
            obj.put("apiToken", cleanToken)
            repository.saveConfigJson("SERVER", obj.toString(2))
                .onSuccess { formatted ->
                    _serverConfigText.value = formatted
                    val wasRunning = httpServerState.value.isRunning
                    httpServer.updateConfigPreview(safePort, autoStart, cleanToken, allowLan)
                    if (wasRunning || autoStart) {
                        httpServer.start(safePort, cleanToken, autoStart, allowLan)
                    }
                    _systemLogs.value = repository.readSystemLogs()
                    _systemNotice.value = "Konfigurasi jaringan server disimpan (Port $safePort)."
                }
                .onFailure { err ->
                    _systemNotice.value = "Gagal menyimpan konfigurasi server: ${err.localizedMessage}"
                }
        }
    }

    fun generateRandomApiToken(): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val rnd = SecureRandom()
        return "arin_" + (1..24).map { chars[rnd.nextInt(chars.length)] }.joinToString("")
    }

    fun clearHttpRequestLogs() {
        httpServer.clearRequestLogs()
        _systemNotice.value = "Riwayat request HTTP dibersihkan."
    }

    fun testHttpEndpoint(method: String, path: String, bodyJson: String? = null) {
        if (_isTestingEndpoint.value) return
        viewModelScope.launch {
            _isTestingEndpoint.value = true
            _endpointTestStatusCode.value = null
            try {
                httpServer.performLoopbackTest(method, path, bodyJson)
                    .onSuccess { (code, responseBody) ->
                        _endpointTestStatusCode.value = code
                        _endpointTestResult.value = responseBody
                    }
                    .onFailure { err ->
                        _endpointTestStatusCode.value = 0
                        _endpointTestResult.value = JSONObject()
                            .put("ok", false)
                            .put("error", err.localizedMessage ?: "Gagal menghubungi server lokal")
                            .toString(2)
                    }
            } finally {
                _isTestingEndpoint.value = false
            }
        }
    }

    fun connectTikFinity(wsUrl: String) {
        val cleaned = wsUrl.trim().ifBlank { LiveConnectorConfig.DEFAULT_TIKFINITY_WS_URL }
        liveEngine.updateConfig { it.copy(wsUrl = cleaned) }
        liveConnector.connect(cleaned, autoReconnect = liveEngine.config.value.autoReconnect)
        viewModelScope.launch {
            repository.appendSystemLog("LIVE", "Menghubungkan TikFinity WebSocket: $cleaned")
        }
    }

    fun disconnectTikFinity() {
        liveConnector.disconnect()
        viewModelScope.launch {
            repository.appendSystemLog("LIVE", "Koneksi TikFinity WebSocket diputus manual.")
        }
    }

    fun updateLiveConfig(transform: (LiveConnectorConfig) -> LiveConnectorConfig) {
        liveEngine.updateConfig(transform)
    }

    fun sendManualLiveEvent(
        type: LiveEventType,
        username: String,
        messageOrGift: String,
        count: Int
    ) {
        val cleanName = username.trim().ifBlank { "PenontonTes" }
        val cleanId = cleanName.lowercase().replace(Regex("[^a-z0-9_]+"), "_").ifBlank { "penonton_tes" }
        val safeCount = count.coerceIn(1, 999)
        val event = when (type) {
            LiveEventType.GIFT -> LiveEvent(
                type = LiveEventType.GIFT,
                uniqueId = cleanId,
                nickname = cleanName,
                giftName = messageOrGift.trim().ifBlank { "Mawar" },
                repeatCount = safeCount,
                coinValue = safeCount * 10,
                source = "manual_test"
            )
            LiveEventType.LIKE -> LiveEvent(
                type = LiveEventType.LIKE,
                uniqueId = cleanId,
                nickname = cleanName,
                likeCount = safeCount,
                source = "manual_test"
            )
            LiveEventType.FOLLOW, LiveEventType.SHARE, LiveEventType.JOIN -> LiveEvent(
                type = type,
                uniqueId = cleanId,
                nickname = cleanName,
                source = "manual_test"
            )
            LiveEventType.CHAT -> LiveEvent(
                type = LiveEventType.CHAT,
                uniqueId = cleanId,
                nickname = cleanName,
                message = messageOrGift.trim().ifBlank { "Halo Arin, apa kabar?" },
                source = "manual_test"
            )
        }
        liveConnector.markExternalEventReceived(event)
        liveEngine.enqueueEvent(event)
    }

    fun speakLiveTextNow(text: String) {
        val activeSettings = settings.value ?: CharacterSettingsEntity(userId = "default")
        speakWithExpression(text, null, _currentExpression.value, activeSettings)
    }

    fun updateClientConfig(transform: (ArinClientConfig) -> ArinClientConfig) {
        val updated = transform(_clientConfig.value)
        _clientConfig.value = updated
        clientConfigStore.save(updated)
        _performanceProfile.value = ArinPerformanceManager.resolve(getApplication(), updated.performanceMode)
    }

    fun checkRemoteServerConnection() {
        if (_isCheckingRemoteServer.value) return
        viewModelScope.launch {
            _isCheckingRemoteServer.value = true
            try {
                val status = remoteServerClient.checkServer(_clientConfig.value)
                _remoteServerStatus.value = status
                _systemNotice.value = if (status.online) {
                    "Terhubung ke Server AI Arin (${status.latencyMs} ms • ${status.activeModules} modul aktif)"
                } else {
                    "Server AI Arin belum terjangkau: ${status.errorMessage ?: "Offline"}"
                }
            } finally {
                _isCheckingRemoteServer.value = false
            }
        }
    }

    fun clearLiveFeed() {
        liveEngine.clearFeed()
    }

    fun restoreFromCloudData(
        cloudMessages: List<com.example.cloud.CloudChatMessage>,
        cloudMemories: List<com.example.cloud.CloudMemory>,
        onComplete: (String) -> Unit = {}
    ) {
        val user = _activeUser.value ?: return
        viewModelScope.launch {
            var restoredMems = 0
            var restoredMsgs = 0

            val existingMemories = repository.getMemoriesSnapshot(user.userId)
            val existingMemKeys = existingMemories
                .map { "${it.category.trim().lowercase()}|${it.content.trim().lowercase()}" }
                .toMutableSet()

            for (mem in cloudMemories) {
                val category = mem.category.trim().ifBlank { "Catatan" }
                val content = mem.content.trim()
                if (content.isEmpty()) continue
                val key = "${category.lowercase()}|${content.lowercase()}"
                if (existingMemKeys.add(key)) {
                    repository.upsertMemory(
                        userId = user.userId,
                        category = category,
                        content = content,
                        priority = 3,
                        sourceType = "cloud_sync"
                    )
                    restoredMems++
                }
            }

            val existingMsgs = repository.getRecentMessages(user.userId, limit = 200)
            val existingMsgKeys = existingMsgs
                .map { "${it.sender.uppercase()}|${it.text.trim()}" }
                .toMutableSet()

            val orderedCloudMsgs = cloudMessages.sortedBy { it.createdAt?.seconds ?: 0L }
            for (msg in orderedCloudMsgs) {
                val text = msg.text.trim()
                if (text.isEmpty()) continue
                val sender = if (msg.sender.equals("ARIN", ignoreCase = true)) {
                    com.example.model.MessageSender.ARIN
                } else {
                    com.example.model.MessageSender.USER
                }
                val key = "${sender.name}|$text"
                if (existingMsgKeys.add(key)) {
                    repository.addMessage(
                        userId = user.userId,
                        sender = sender,
                        text = text,
                        expression = ArinExpression.fromNameOrDefault(msg.expression),
                        routeSource = "☁️ Cloud Firestore"
                    )
                    restoredMsgs++
                }
            }

            val summary = if (restoredMems == 0 && restoredMsgs == 0) {
                "Data lokal sudah lengkap — tidak ada memori atau chat baru dari Cloud."
            } else {
                "Berhasil memulihkan $restoredMsgs chat & $restoredMems memori dari Cloud Firestore."
            }
            _systemNotice.value = summary
            onComplete(summary)
        }
    }

    override fun onCleared() {
        super.onCleared()
        studioTtsJob?.cancel()
        liveConnector.release()
        httpServer.stop()
        voiceController.release()
    }

    companion object {
        private const val VOICE_IDENTITY_PREFS = "arin_voice_identity_prefs"
        private const val KEY_STUDIO_TTS_ENABLED = "studio_tts_enabled"
        private const val KEY_STUDIO_VOICE_NAME = "studio_voice_name"
    }
}
