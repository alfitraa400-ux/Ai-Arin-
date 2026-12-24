package com.example

import android.os.Bundle
import android.view.ActionMode
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.platform.TextToolbarStatus
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.cloud.ArinCloudRepository
import com.example.cloud.ArinCloudSyncViewModel
import com.example.cloud.authStateFlow
import com.example.cloud.configureAppCheck
import com.example.cloud.getOrCreateArinFirestore
import com.example.cloud.signOutGoogleWithCleanup
import com.example.data.ai.ArinInternetEngine
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import com.example.model.MessageSender
import com.example.ui.screens.AlfaStudioScreen
import com.example.ui.screens.ArinLiveScreen
import com.example.ui.screens.ArinVoiceTalkScreen
import com.example.ui.screens.BerandaScreen
import com.example.ui.screens.ChatScreen
import com.example.life.ArinVirtualLifeEngine
import com.example.life.ArinVirtualLifeStorage
import com.example.life.ArinVirtualLifeViewModel
import com.example.ui.screens.ArinVirtualLifeScreen
import com.example.ui.screens.CoreBrainScreen
import com.example.ui.screens.DuniaArinScreen
import com.example.ui.screens.FavoritesScreen
import com.example.ui.screens.FirebaseGoogleAuthScreen
import com.example.ui.screens.MemoryScreen
import com.example.ui.screens.PluginHubScreen
import com.example.ui.screens.ServerHubScreen
import com.example.ui.screens.SettingsScreen
import androidx.compose.runtime.CompositionLocalProvider
import com.example.server.LocalPerformanceProfile
import com.example.ui.avatar.ArinAvatarMemory
import com.example.ui.avatar.LocalLightweightAvatar
import com.example.ui.theme.ArinTheme
import com.example.ui.theme.ThemeMode
import com.example.viewmodel.ArinViewModel
import com.example.world.ArinWorldAiDirector
import com.example.world.ArinWorldStorage
import com.example.world.ArinWorldViewModel

const val ROUTE_SERVER_HUB = "server_hub"
const val ROUTE_CHAT = "chat"
const val ROUTE_VOICE_TALK = "voice_talk"
const val ROUTE_WORLD = "dunia_arin"
const val ROUTE_VIRTUAL_LIFE = "kehidupan_arin"
const val ROUTE_HOME = "home"
const val ROUTE_LIVE = "arin_live"
const val ROUTE_PLUGINS = "plugins"
const val ROUTE_FAVORITES = "favorites"
const val ROUTE_MEMORY = "memory"
const val ROUTE_BRAIN = "core_brain"
const val ROUTE_ALFA_STUDIO = "alfa_studio"
const val ROUTE_SETTINGS = "settings"

class MainActivity : ComponentActivity() {
    private var activeFloatingActionMode: ActionMode? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure App Check with launch intent before any UI, ViewModels, or Firebase operations.
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            ArinAuthGate(
                onDismissFloatingActionMode = ::dismissActiveFloatingActionMode
            )
        }
    }

    override fun onActionModeStarted(mode: ActionMode?) {
        super.onActionModeStarted(mode)
        if (mode?.type == ActionMode.TYPE_FLOATING) {
            activeFloatingActionMode = mode
        }
    }

    override fun onActionModeFinished(mode: ActionMode?) {
        if (mode === activeFloatingActionMode) {
            activeFloatingActionMode = null
        }
        super.onActionModeFinished(mode)
    }

    override fun onPause() {
        // Clear focus & finish any floating text toolbar before DecorView tears down windows.
        window?.currentFocus?.clearFocus()
        dismissActiveFloatingActionMode()
        super.onPause()
    }

    override fun onTrimMemory(level: Int) {
        ArinAvatarMemory.trimForPressure(level)
        super.onTrimMemory(level)
    }

    private fun dismissActiveFloatingActionMode() {
        val mode = activeFloatingActionMode ?: return
        activeFloatingActionMode = null
        runCatching { mode.finish() }
    }
}

@Composable
fun ArinAuthGate(
    onDismissFloatingActionMode: () -> Unit = {}
) {
    val auth = remember { Firebase.auth }
    val firebaseUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = firebaseUser
    if (user == null) {
        ArinTheme(themeMode = ThemeMode.DARK) {
            FirebaseGoogleAuthScreen(
                onAuthSuccess = { /* authStateFlow updates composition cleanly */ }
            )
        }
    } else {
        key(user.uid) {
            ArinRootApp(
                firebaseUser = user,
                onDismissFloatingActionMode = onDismissFloatingActionMode
            )
        }
    }
}

@Composable
fun ArinRootApp(
    firebaseUser: FirebaseUser,
    viewModel: ArinViewModel = viewModel(),
    onDismissFloatingActionMode: () -> Unit = {}
) {
    val cloudContext = LocalContext.current
    val cloudScope = rememberCoroutineScope()
    val credentialManager = remember(cloudContext) { CredentialManager.create(cloudContext) }
    val internetEngine = remember(cloudContext) { ArinInternetEngine(cloudContext.applicationContext) }
    val networkStatus by remember(internetEngine) { internetEngine.observeConnectivity() }
        .collectAsStateWithLifecycle(initialValue = internetEngine.checkConnectivity())
    val cloudViewModel: ArinCloudSyncViewModel = viewModel(
        key = firebaseUser.uid,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = getOrCreateArinFirestore(app)
                ArinCloudSyncViewModel(
                    repository = ArinCloudRepository(db),
                    currentUserId = firebaseUser.uid,
                    appContext = app.applicationContext
                )
            }
        }
    )

    val worldViewModel: ArinWorldViewModel = viewModel(
        key = "world_${firebaseUser.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val storage = ArinWorldStorage(app.applicationContext)
                val director = ArinWorldAiDirector(
                    isOnlineProvider = { internetEngine.checkConnectivity().isOnline }
                )
                ArinWorldViewModel(
                    storage = storage,
                    aiDirector = director,
                    ownerUid = firebaseUser.uid
                )
            }
        }
    )

    val lifeViewModel: ArinVirtualLifeViewModel = viewModel(
        key = "life_${firebaseUser.uid}",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                ArinVirtualLifeViewModel(
                    storage = ArinVirtualLifeStorage(app.applicationContext),
                    ownerUid = firebaseUser.uid
                )
            }
        }
    )

    val lifeState by lifeViewModel.lifeState.collectAsStateWithLifecycle()
    val sharedWorldState by worldViewModel.worldState.collectAsStateWithLifecycle()

    LaunchedEffect(firebaseUser.uid) {
        cloudViewModel.ensureProfile(
            displayName = firebaseUser.displayName ?: "Pengguna Arin",
            email = firebaseUser.email,
            photoUrl = firebaseUser.photoUrl?.toString(),
            isOnline = networkStatus.isOnline
        )
        worldViewModel.initialize(isOnline = networkStatus.isOnline)
        lifeViewModel.initialize(isOnline = networkStatus.isOnline)
    }

    LaunchedEffect(networkStatus.isOnline) {
        worldViewModel.updateConnectivity(networkStatus.isOnline)
        lifeViewModel.updateConnectivity(networkStatus.isOnline)
    }

    LaunchedEffect(sharedWorldState?.worldDay, sharedWorldState?.weather, sharedWorldState?.worldName) {
        val w = sharedWorldState ?: return@LaunchedEffect
        lifeViewModel.syncWithWorldInfo(w.worldName, w.worldDay, w.weather.labelId)
    }

    LaunchedEffect(viewModel, lifeViewModel) {
        viewModel.setVirtualLifeBridge(
            cueProvider = { ArinVirtualLifeEngine.buildAssistantPromptCue(lifeViewModel.lifeState.value) },
            isRestModeProvider = { lifeViewModel.lifeState.value.isRestMode },
            voiceFactorProvider = {
                val emo = lifeViewModel.lifeState.value.emotion
                emo.voiceRateFactor to emo.voicePitchFactor
            },
            onUserInteraction = { msg, savePositive ->
                lifeViewModel.recordConversation(msg) { exp ->
                    savePositive("Pengalaman Positif", exp.summary)
                }
            }
        )
    }

    val cloudMessagesState by cloudViewModel.cloudMessages.collectAsStateWithLifecycle()
    val cloudMemoriesState by cloudViewModel.cloudMemories.collectAsStateWithLifecycle()
    val isCloudSyncing by cloudViewModel.isSyncing.collectAsStateWithLifecycle()
    val cloudSyncMessage by cloudViewModel.syncMessage.collectAsStateWithLifecycle()
    val hasPendingCloudSync by cloudViewModel.hasPendingSync.collectAsStateWithLifecycle()

    val activeUser by viewModel.activeUser.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    val themeMode = when (settings?.themeMode) {
        ThemeMode.LIGHT.name -> ThemeMode.LIGHT
        ThemeMode.SYSTEM.name -> ThemeMode.SYSTEM
        else -> ThemeMode.DARK
    }

    ArinTheme(themeMode = themeMode) {
        val currentUser = activeUser
        if (currentUser == null) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "Memulai Arin Server…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            key(currentUser.userId) {
                val navController = rememberNavController()
                val focusManager = LocalFocusManager.current
                val keyboardController = LocalSoftwareKeyboardController.current
                val textToolbar = LocalTextToolbar.current

                // Close any active floating text toolbar / focus before transitioning routes
                // to prevent DecorView from destroying an unexpected TYPE_FLOATING ActionMode.
                LaunchedEffect(navController, focusManager, keyboardController, textToolbar) {
                    navController.currentBackStackEntryFlow
                        .map { it.destination.route }
                        .distinctUntilChanged()
                        .drop(1)
                        .collect {
                            if (textToolbar.status == TextToolbarStatus.Shown) {
                                runCatching { textToolbar.hide() }
                            }
                            onDismissFloatingActionMode()
                            focusManager.clearFocus(force = true)
                            keyboardController?.hide()
                        }
                }

                val messages by viewModel.messages.collectAsStateWithLifecycle()
                val favorites by viewModel.favoriteMessages.collectAsStateWithLifecycle()
                val memories by viewModel.memories.collectAsStateWithLifecycle()
                val learnedKnowledge by viewModel.learnedKnowledge.collectAsStateWithLifecycle()
                val knowledgeEntries by viewModel.knowledgeEntries.collectAsStateWithLifecycle()
                val brainModules by viewModel.brainModules.collectAsStateWithLifecycle()
                val pluginItems by viewModel.pluginItems.collectAsStateWithLifecycle()
                val diagnosisLogs by viewModel.diagnosisLogs.collectAsStateWithLifecycle()
                val diagnosisReport by viewModel.diagnosisReport.collectAsStateWithLifecycle()
                val storageStats by viewModel.storageStats.collectAsStateWithLifecycle()
                val backupFiles by viewModel.backupFiles.collectAsStateWithLifecycle()
                val pendingAttachment by viewModel.pendingAttachment.collectAsStateWithLifecycle()
                val lastMciTrace by viewModel.lastMciTrace.collectAsStateWithLifecycle()
                val systemNotice by viewModel.systemNotice.collectAsStateWithLifecycle()
                val translatorResult by viewModel.translatorResult.collectAsStateWithLifecycle()
                val clock by viewModel.clockSnapshot.collectAsStateWithLifecycle()
                val expression by viewModel.currentExpression.collectAsStateWithLifecycle()
                val isSpeaking by viewModel.isSpeaking.collectAsStateWithLifecycle()
                val speakingMessageId by viewModel.speakingMessageId.collectAsStateWithLifecycle()
                val isListening by viewModel.isListening.collectAsStateWithLifecycle()
                val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
                val mouthOpenness by viewModel.mouthOpenness.collectAsStateWithLifecycle()
                val partialTranscript by viewModel.partialTranscript.collectAsStateWithLifecycle()
                val micLevel by viewModel.micLevel.collectAsStateWithLifecycle()
                val voiceError by viewModel.voiceError.collectAsStateWithLifecycle()
                val studioTtsEnabled by viewModel.studioTtsEnabled.collectAsStateWithLifecycle()
                val selectedStudioVoice by viewModel.selectedStudioVoice.collectAsStateWithLifecycle()
                val activeVoiceMood by viewModel.activeVoiceMood.collectAsStateWithLifecycle()
                val activePlaybackSource by viewModel.activePlaybackSource.collectAsStateWithLifecycle()
                val isSynthesizingStudioVoice by viewModel.isSynthesizingStudioVoice.collectAsStateWithLifecycle()
                val otakJsonPreview by viewModel.otakJsonPreview.collectAsStateWithLifecycle()
                val systemLogs by viewModel.systemLogs.collectAsStateWithLifecycle()
                val alfaVersions by viewModel.alfaVersions.collectAsStateWithLifecycle()
                val mciConfigText by viewModel.mciConfigText.collectAsStateWithLifecycle()
                val serverConfigText by viewModel.serverConfigText.collectAsStateWithLifecycle()
                val alfaAssistantReply by viewModel.alfaAssistantReply.collectAsStateWithLifecycle()
                val isAlfaAssistantThinking by viewModel.isAlfaAssistantThinking.collectAsStateWithLifecycle()
                val autoSystemStatus by viewModel.autoSystemStatus.collectAsStateWithLifecycle()
                val httpServerState by viewModel.httpServerState.collectAsStateWithLifecycle()
                val endpointTestResult by viewModel.endpointTestResult.collectAsStateWithLifecycle()
                val endpointTestStatusCode by viewModel.endpointTestStatusCode.collectAsStateWithLifecycle()
                val isTestingEndpoint by viewModel.isTestingEndpoint.collectAsStateWithLifecycle()
                val isLearningFromApi by viewModel.isLearningFromApi.collectAsStateWithLifecycle()
                val liveConnectorState by viewModel.liveConnectorState.collectAsStateWithLifecycle()
                val liveConfig by viewModel.liveConfig.collectAsStateWithLifecycle()
                val liveFeed by viewModel.liveFeed.collectAsStateWithLifecycle()

                val exportBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) viewModel.exportBackupToUri(uri)
                }
                val importBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) viewModel.importBackupFromUri(uri)
                }
                val launchExportBackup = {
                    val fileName = "arin_backup_${System.currentTimeMillis() / 1000}.json"
                    exportBackupLauncher.launch(fileName)
                }
                val launchImportBackup = {
                    importBackupLauncher.launch(arrayOf("application/json", "application/gzip", "application/octet-stream", "*/*"))
                }
                val liveViewers by viewModel.liveViewers.collectAsStateWithLifecycle()
                val liveStats by viewModel.liveStats.collectAsStateWithLifecycle()
                val liveCoreTrace by viewModel.liveCoreTrace.collectAsStateWithLifecycle()
                val voiceStyle by viewModel.voiceStyle.collectAsStateWithLifecycle()
                val activeQuiz by viewModel.activeQuiz.collectAsStateWithLifecycle()
                val activeKaraokeLines by viewModel.activeKaraokeLines.collectAsStateWithLifecycle()
                val countdownSeconds by viewModel.countdownSeconds.collectAsStateWithLifecycle()
                val clientConfig by viewModel.clientConfig.collectAsStateWithLifecycle()
                val performanceProfile by viewModel.performanceProfile.collectAsStateWithLifecycle()
                val systemTelemetry by viewModel.systemTelemetry.collectAsStateWithLifecycle()
                val availableUsers by viewModel.availableUsers.collectAsStateWithLifecycle()
                val remoteServerStatus by viewModel.remoteServerStatus.collectAsStateWithLifecycle()
                val isCheckingRemoteServer by viewModel.isCheckingRemoteServer.collectAsStateWithLifecycle()

                var wasOnline by remember { mutableStateOf(networkStatus.isOnline) }
                LaunchedEffect(networkStatus.isOnline, messages, memories, settings) {
                    if (networkStatus.isOnline && !wasOnline) {
                        cloudViewModel.onNetworkRestored(
                            messages = messages,
                            memories = memories,
                            settings = settings
                        )
                    } else if (messages.isNotEmpty() || memories.isNotEmpty() || settings != null) {
                        cloudViewModel.scheduleAutoSync(
                            messages = messages,
                            memories = memories,
                            settings = settings,
                            isOnline = networkStatus.isOnline
                        )
                    }
                    wasOnline = networkStatus.isOnline
                }

                CompositionLocalProvider(
                    LocalPerformanceProfile provides performanceProfile,
                    LocalLightweightAvatar provides (clientConfig.lightweightAvatar || performanceProfile.isUltraLight)
                ) {
                Box(modifier = Modifier.fillMaxSize()) {
                NavHost(
                    navController = navController,
                    startDestination = ROUTE_SERVER_HUB
                ) {
                    composable(ROUTE_SERVER_HUB) {
                        ServerHubScreen(
                            settings = settings,
                            storageStats = storageStats,
                            brainModules = brainModules,
                            backupFiles = backupFiles,
                            autoSystemStatus = autoSystemStatus,
                            httpServerState = httpServerState,
                            systemLogs = systemLogs,
                            endpointTestResult = endpointTestResult,
                            endpointTestStatusCode = endpointTestStatusCode,
                            isTestingEndpoint = isTestingEndpoint,
                            systemNotice = systemNotice,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onUpdateSettings = viewModel::updateSettings,
                            onStartServer = viewModel::startHttpServer,
                            onStopServer = viewModel::stopHttpServer,
                            onRestartServer = viewModel::restartHttpServer,
                            onSaveServerConfig = viewModel::saveServerNetworkConfig,
                            onGenerateToken = viewModel::generateRandomApiToken,
                            onTestEndpoint = viewModel::testHttpEndpoint,
                            onClearHttpLogs = viewModel::clearHttpRequestLogs,
                            onClearSystemLogs = viewModel::clearSystemLogs,
                            onRefreshLogs = viewModel::refreshDeveloperWorkspace,
                            onSyncServerNow = viewModel::syncServerHubNow,
                            onCreateBackup = viewModel::createBackupNow,
                            onExportBackup = launchExportBackup,
                            onImportBackup = launchImportBackup,
                            onRestoreBackup = viewModel::restoreBackupFile,
                            onRunOptimization = viewModel::runAutoOptimization,
                            onRepairSystem = viewModel::repairSystemConfig,
                            onOpenAiArin = {
                                viewModel.refreshStorageStats()
                                navController.navigate(ROUTE_CHAT)
                            },
                            onOpenVoiceTalk = {
                                navController.navigate(ROUTE_VOICE_TALK)
                            },
                            onOpenWorld = {
                                navController.navigate(ROUTE_WORLD)
                            },
                            onOpenVirtualLife = {
                                navController.navigate(ROUTE_VIRTUAL_LIFE)
                            },
                            onOpenAiArinHome = {
                                navController.navigate(ROUTE_HOME)
                            },
                            onOpenBrainModules = {
                                viewModel.refreshOtakJson()
                                navController.navigate(ROUTE_BRAIN)
                            },
                            onOpenMemory = {
                                viewModel.refreshStorageStats()
                                navController.navigate(ROUTE_MEMORY)
                            },
                            onOpenAlfaStudio = {
                                viewModel.refreshDeveloperWorkspace()
                                navController.navigate(ROUTE_ALFA_STUDIO)
                            },
                            onOpenSecuritySettings = {
                                navController.navigate(ROUTE_SETTINGS)
                            },
                            onOpenLive = {
                                navController.navigate(ROUTE_LIVE)
                            },
                            clientConfig = clientConfig,
                            systemTelemetry = systemTelemetry,
                            liveStats = liveStats,
                            liveViewerCount = liveViewers.size,
                            registeredUsersCount = availableUsers.size,
                            onRefreshTelemetry = viewModel::refreshSystemTelemetry
                        )
                    }
                    composable(ROUTE_CHAT) {
                        ChatScreen(
                            user = currentUser,
                            messages = messages,
                            clock = clock,
                            expression = expression,
                            isSpeaking = isSpeaking,
                            speakingMessageId = speakingMessageId,
                            isListening = isListening,
                            isThinking = isThinking,
                            mouthOpenness = mouthOpenness,
                            partialTranscript = partialTranscript,
                            micLevel = micLevel,
                            voiceError = voiceError,
                            pendingAttachment = pendingAttachment,
                            lastMciTrace = lastMciTrace,
                            storageStats = storageStats,
                            systemNotice = systemNotice,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onPickImageUri = viewModel::attachImageUri,
                            onPickDocumentUri = viewModel::attachDocumentUri,
                            onClearAttachment = viewModel::clearPendingAttachment,
                            onSendMessage = { msg -> viewModel.sendMessage(msg, inputSource = "chat") },
                            onSelectExpression = viewModel::setExpressionManual,
                            onAvatarTap = viewModel::onAvatarTapped,
                            onSpeakMessage = viewModel::speakMessage,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onStartVoiceInput = viewModel::startVoiceInput,
                            onStopVoiceInput = viewModel::stopVoiceInput,
                            onClearVoiceError = viewModel::clearVoiceError,
                            onNavigateMemory = {
                                viewModel.refreshStorageStats()
                                navController.navigate(ROUTE_MEMORY)
                            },
                            onNavigateBrain = {
                                viewModel.refreshOtakJson()
                                navController.navigate(ROUTE_BRAIN)
                            },
                            onNavigatePlugins = { navController.navigate(ROUTE_PLUGINS) },
                            onNavigateServerHub = {
                                navController.popBackStack(ROUTE_SERVER_HUB, inclusive = false)
                            },
                            onNavigateAlfaStudio = {
                                viewModel.refreshDeveloperWorkspace()
                                navController.navigate(ROUTE_ALFA_STUDIO)
                            },
                            onNavigateLive = { navController.navigate(ROUTE_LIVE) },
                            onNavigateVoiceTalk = { navController.navigate(ROUTE_VOICE_TALK) },
                            onNavigateWorld = { navController.navigate(ROUTE_WORLD) },
                            onNavigateVirtualLife = { navController.navigate(ROUTE_VIRTUAL_LIFE) },
                            onNavigateFavorites = { navController.navigate(ROUTE_FAVORITES) },
                            onNavigateSettings = { navController.navigate(ROUTE_SETTINGS) },
                            onToggleFavorite = viewModel::toggleFavorite,
                            onBack = { navController.popBackStack(ROUTE_SERVER_HUB, inclusive = false) }
                        )
                    }
                    composable(ROUTE_VOICE_TALK) {
                        ArinVoiceTalkScreen(
                            expression = expression,
                            isSpeaking = isSpeaking,
                            isListening = isListening,
                            isThinking = isThinking,
                            mouthOpenness = mouthOpenness,
                            partialTranscript = partialTranscript,
                            micLevel = micLevel,
                            voiceError = voiceError,
                            systemNotice = systemNotice,
                            messages = messages,
                            onSendMessage = { msg -> viewModel.sendMessage(msg, inputSource = "voice_talk") },
                            onSelectExpression = viewModel::setExpressionManual,
                            onAvatarTap = viewModel::onAvatarTapped,
                            onSpeakMessage = viewModel::speakMessage,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onStartVoiceInput = viewModel::startVoiceInput,
                            onStopVoiceInput = viewModel::stopVoiceInput,
                            onClearVoiceError = viewModel::clearVoiceError,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onBack = { navController.popBackStack() },
                            lifeVitality = lifeState.avatarVitality,
                            isVirtualResting = lifeState.isRestMode
                        )
                    }
                    composable(ROUTE_VIRTUAL_LIFE) {
                        val lifeSyncing by lifeViewModel.isSyncing.collectAsStateWithLifecycle()
                        val lifeSyncLabel by lifeViewModel.syncStatus.collectAsStateWithLifecycle()
                        val lifeNotice by lifeViewModel.notice.collectAsStateWithLifecycle()
                        ArinVirtualLifeScreen(
                            lifeState = lifeState,
                            isSpeaking = isSpeaking,
                            mouthOpenness = mouthOpenness,
                            isOnline = networkStatus.isOnline,
                            isSyncing = lifeSyncing,
                            syncStatus = lifeSyncLabel,
                            notice = lifeNotice,
                            onClearNotice = lifeViewModel::clearNotice,
                            onPerformCare = lifeViewModel::performCare,
                            onUpdateRestSchedule = lifeViewModel::updateRestSchedule,
                            onSyncNow = { lifeViewModel.syncNow(networkStatus.isOnline) },
                            onOpenWorld = { navController.navigate(ROUTE_WORLD) },
                            onAvatarTap = viewModel::onAvatarTapped,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_WORLD) {
                        val worldState by worldViewModel.worldState.collectAsStateWithLifecycle()
                        val worldLoading by worldViewModel.isLoading.collectAsStateWithLifecycle()
                        val worldGeneratingAi by worldViewModel.isGeneratingAi.collectAsStateWithLifecycle()
                        val worldSyncing by worldViewModel.isSyncing.collectAsStateWithLifecycle()
                        val worldPendingUpload by worldViewModel.hasPendingUpload.collectAsStateWithLifecycle()
                        val worldSyncLabel by worldViewModel.syncStatusLabel.collectAsStateWithLifecycle()
                        val worldNotice by worldViewModel.worldNotice.collectAsStateWithLifecycle()
                        val worldLastSync by worldViewModel.lastSyncedAtMs.collectAsStateWithLifecycle()
                        val worldLocalBackups by worldViewModel.localBackups.collectAsStateWithLifecycle()
                        val worldCloudBackups by worldViewModel.cloudBackups.collectAsStateWithLifecycle()

                        DuniaArinScreen(
                            worldState = worldState,
                            isLoading = worldLoading,
                            isGeneratingAi = worldGeneratingAi,
                            isSyncing = worldSyncing,
                            isOnline = networkStatus.isOnline,
                            hasPendingUpload = worldPendingUpload,
                            syncStatusLabel = worldSyncLabel,
                            worldNotice = worldNotice,
                            lastSyncedAtMs = worldLastSync,
                            localBackups = worldLocalBackups,
                            cloudBackups = worldCloudBackups,
                            onClearNotice = worldViewModel::clearNotice,
                            onAdvanceTime = { ticks -> worldViewModel.advanceTime(ticks, networkStatus.isOnline) },
                            onFoundNewLocation = { worldViewModel.foundNewLocation(networkStatus.isOnline) },
                            onGenerateAiQuest = { worldViewModel.generateAiQuest(networkStatus.isOnline) },
                            onAskAiDirector = { worldViewModel.askAiDirector(networkStatus.isOnline) },
                            onCompleteQuest = { id -> worldViewModel.completeQuest(id, networkStatus.isOnline) },
                            onSyncNow = { worldViewModel.syncNow(networkStatus.isOnline, createCloudBackup = false) },
                            onCreateBackupNow = { worldViewModel.createManualBackup(networkStatus.isOnline) },
                            onRefreshBackups = { worldViewModel.refreshBackups(networkStatus.isOnline) },
                            onRestoreLocalBackup = { id -> worldViewModel.restoreFromLocalBackup(id, networkStatus.isOnline) },
                            onRestoreCloudBackup = { id -> worldViewModel.restoreFromCloudBackup(id, networkStatus.isOnline) },
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_HOME) {
                        val lastArinMsg = messages.lastOrNull { it.sender == MessageSender.ARIN.name }?.text
                        BerandaScreen(
                            user = currentUser,
                            clock = clock,
                            expression = expression,
                            isSpeaking = isSpeaking,
                            isListening = isListening,
                            isThinking = isThinking,
                            mouthOpenness = mouthOpenness,
                            partialTranscript = partialTranscript,
                            micLevel = micLevel,
                            voiceError = voiceError,
                            systemNotice = systemNotice,
                            memoryCount = memories.size,
                            learnedCount = learnedKnowledge.size,
                            lastArinReply = lastArinMsg,
                            onAvatarTap = viewModel::onAvatarTapped,
                            onStartVoiceInput = viewModel::startVoiceInput,
                            onStopVoiceInput = viewModel::stopVoiceInput,
                            onClearVoiceError = viewModel::clearVoiceError,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onNavigateChat = { navController.navigate(ROUTE_CHAT) },
                            onNavigateMemory = {
                                viewModel.refreshStorageStats()
                                navController.navigate(ROUTE_MEMORY)
                            },
                            onNavigateSettings = { navController.navigate(ROUTE_SETTINGS) },
                            onNavigateBrain = {
                                viewModel.refreshOtakJson()
                                navController.navigate(ROUTE_BRAIN)
                            },
                            onNavigatePlugins = { navController.navigate(ROUTE_PLUGINS) },
                            onNavigateServerHub = {
                                navController.popBackStack(ROUTE_SERVER_HUB, inclusive = false)
                            },
                            onNavigateAlfaStudio = {
                                viewModel.refreshDeveloperWorkspace()
                                navController.navigate(ROUTE_ALFA_STUDIO)
                            },
                            onNavigateLive = { navController.navigate(ROUTE_LIVE) },
                            onNavigateFavorites = { navController.navigate(ROUTE_FAVORITES) },
                            onSignOut = {
                                navController.popBackStack(ROUTE_SERVER_HUB, inclusive = false)
                            }
                        )
                    }
                    composable(ROUTE_PLUGINS) {
                        PluginHubScreen(
                            clock = clock,
                            pluginItems = pluginItems,
                            translatorResult = translatorResult,
                            workspaceManager = viewModel.workspaceManager,
                            systemNotice = systemNotice,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onAddPluginItem = viewModel::addPluginItem,
                            onTogglePluginDone = viewModel::togglePluginDone,
                            onDeletePluginItem = viewModel::deletePluginItem,
                            onTranslate = viewModel::translateWithArin,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_FAVORITES) {
                        FavoritesScreen(
                            favorites = favorites,
                            onBack = { navController.popBackStack() },
                            onSpeakMessage = viewModel::speakMessage,
                            onRemoveFavorite = { msgId -> viewModel.toggleFavorite(msgId, false) }
                        )
                    }
                    composable(ROUTE_MEMORY) {
                        MemoryScreen(
                            memories = memories,
                            learnedKnowledge = learnedKnowledge,
                            knowledgeEntries = knowledgeEntries,
                            settings = settings,
                            storageStats = storageStats,
                            backupFiles = backupFiles,
                            systemNotice = systemNotice,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onBack = { navController.popBackStack() },
                            onToggleMemoryConsent = { consent ->
                                viewModel.updateSettings { it.copy(memoryConsent = consent) }
                            },
                            onAddMemory = viewModel::addOrUpdateMemory,
                            onEditMemory = viewModel::editMemory,
                            onDeleteMemory = viewModel::deleteMemory,
                            onTeachWord = viewModel::teachNewWord,
                            onDeleteWord = viewModel::deleteLearnedWord,
                            onAddKnowledge = viewModel::addKnowledgeEntry,
                            onLearnFromApi = viewModel::learnTopicFromApi,
                            isLearningFromApi = isLearningFromApi,
                            onDeleteKnowledge = viewModel::deleteKnowledgeEntry,
                            onCompressMemory = viewModel::compressMemoryNow,
                            onCleanupMemories = viewModel::cleanupAndMergeMemories,
                            onCreateBackup = viewModel::createBackupNow,
                            onExportBackup = launchExportBackup,
                            onImportBackup = launchImportBackup,
                            onRestoreBackup = viewModel::restoreBackupFile,
                            onRefreshStats = viewModel::refreshStorageStats,
                            onClearChat = viewModel::clearChatHistory,
                            onClearMemories = viewModel::clearAllMemories
                        )
                    }
                    composable(ROUTE_BRAIN) {
                        CoreBrainScreen(
                            otakJsonPreview = otakJsonPreview,
                            brainModules = brainModules,
                            diagnosisReport = diagnosisReport,
                            diagnosisLogs = diagnosisLogs,
                            systemNotice = systemNotice,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onToggleModule = viewModel::toggleBrainModule,
                            onEditModule = viewModel::editBrainModule,
                            onAddCustomModule = viewModel::addCustomBrainModule,
                            onDeleteCustomModule = viewModel::deleteCustomBrainModule,
                            onRunDiagnosis = viewModel::runSelfDiagnosis,
                            onRepairConfig = viewModel::repairSystemConfig,
                            onRefreshJson = viewModel::refreshOtakJson,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_ALFA_STUDIO) {
                        AlfaStudioScreen(
                            settings = settings,
                            brainModules = brainModules,
                            memoryCount = memories.size,
                            learnedCount = learnedKnowledge.size,
                            knowledgeCount = knowledgeEntries.size,
                            mciConfigText = mciConfigText,
                            serverConfigText = serverConfigText,
                            otakJsonPreview = otakJsonPreview,
                            systemLogs = systemLogs,
                            diagnosisReport = diagnosisReport,
                            alfaVersions = alfaVersions,
                            assistantReply = alfaAssistantReply,
                            isAssistantThinking = isAlfaAssistantThinking,
                            systemNotice = systemNotice,
                            onClearSystemNotice = viewModel::clearSystemNotice,
                            onRefreshStudio = viewModel::refreshDeveloperWorkspace,
                            onToggleModule = viewModel::toggleBrainModule,
                            onEditModule = viewModel::editBrainModule,
                            onAddCustomModule = viewModel::addCustomBrainModule,
                            onDeleteCustomModule = viewModel::deleteCustomBrainModule,
                            onSaveConfigFile = viewModel::saveConfigFile,
                            onUpdateSettings = viewModel::updateSettings,
                            onTestCustomVoice = viewModel::testCustomVoice,
                            onRunDiagnosis = viewModel::runSelfDiagnosis,
                            onRepairSystem = viewModel::repairSystemConfig,
                            onRunOptimization = viewModel::runAutoOptimization,
                            onClearLogs = viewModel::clearSystemLogs,
                            onCreateVersionSnapshot = viewModel::createAlfaVersionSnapshot,
                            onRestoreVersionSnapshot = viewModel::restoreAlfaVersionSnapshot,
                            onAskDevAssistant = viewModel::askAlfaDevAssistant,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable(ROUTE_LIVE) {
                        ArinLiveScreen(
                            connectorState = liveConnectorState,
                            config = liveConfig,
                            feed = liveFeed,
                            viewers = liveViewers,
                            stats = liveStats,
                            latestCoreTrace = liveCoreTrace,
                            httpServerState = httpServerState,
                            expression = expression,
                            isSpeaking = isSpeaking,
                            mouthOpenness = mouthOpenness,
                            onConnectTikFinity = viewModel::connectTikFinity,
                            onDisconnectTikFinity = viewModel::disconnectTikFinity,
                            onUpdateConfig = viewModel::updateLiveConfig,
                            onSendManualEvent = viewModel::sendManualLiveEvent,
                            onSpeakText = viewModel::speakLiveTextNow,
                            onStopSpeaking = viewModel::stopSpeaking,
                            onClearFeed = viewModel::clearLiveFeed,
                            onBack = { navController.popBackStack() },
                            voiceStyle = voiceStyle,
                            activeQuiz = activeQuiz,
                            activeKaraokeLines = activeKaraokeLines,
                            countdownSeconds = countdownSeconds,
                            savedJingles = memories
                                .filter { it.category.equals("Lagu & Jingle Arin", ignoreCase = true) }
                                .map { it.content },
                            onSelectVoiceStyle = viewModel::selectVoiceStyle,
                            onPerformEntertainment = viewModel::performEntertainment,
                            onComposeJingle = viewModel::composeOriginalJingle,
                            onComposeLyrics = viewModel::composeOriginalLyrics,
                            onStartQuiz = viewModel::startLiveQuiz,
                            onRevealQuizAnswer = viewModel::revealQuizAnswer,
                            onStartCountdown = viewModel::startLiveCountdown
                        )
                    }
                    composable(ROUTE_SETTINGS) {
                        var cloudRestoreNotice by remember { mutableStateOf<String?>(null) }
                        SettingsScreen(
                            user = currentUser,
                            settings = settings,
                            clientConfig = clientConfig,
                            performanceProfile = performanceProfile,
                            remoteServerStatus = remoteServerStatus,
                            isCheckingRemote = isCheckingRemoteServer,
                            onUpdateClientConfig = viewModel::updateClientConfig,
                            onCheckRemoteConnection = viewModel::checkRemoteServerConnection,
                            onBack = { navController.popBackStack() },
                            onUpdateSettings = viewModel::updateSettings,
                            onTestVoice = viewModel::testVoiceSettings,
                            onSignOut = viewModel::restartHttpServer,
                            firebaseEmail = firebaseUser.email,
                            cloudMessagesState = cloudMessagesState,
                            cloudMemoriesState = cloudMemoriesState,
                            isCloudSyncing = isCloudSyncing,
                            cloudSyncMessage = cloudRestoreNotice ?: cloudSyncMessage,
                            isOnline = networkStatus.isOnline,
                            hasPendingCloudSync = hasPendingCloudSync,
                            onBackupToCloud = {
                                cloudRestoreNotice = null
                                cloudViewModel.backupNow(
                                    messages = messages,
                                    memories = memories,
                                    settings = settings,
                                    isOnline = networkStatus.isOnline
                                )
                            },
                            onRestoreFromCloud = {
                                val msgs = (cloudMessagesState as? com.example.cloud.CloudUiState.Success)?.data.orEmpty()
                                val mems = (cloudMemoriesState as? com.example.cloud.CloudUiState.Success)?.data.orEmpty()
                                viewModel.restoreFromCloudData(msgs, mems) { summary ->
                                    cloudRestoreNotice = summary
                                }
                            },
                            onSignOutGoogle = {
                                signOutGoogleWithCleanup(
                                    credentialManager = credentialManager,
                                    scope = cloudScope
                                )
                            },
                            studioTtsEnabled = studioTtsEnabled,
                            selectedStudioVoice = selectedStudioVoice,
                            activeVoiceMood = activeVoiceMood,
                            activePlaybackSource = activePlaybackSource,
                            isSynthesizingStudioVoice = isSynthesizingStudioVoice,
                            onToggleStudioTts = viewModel::setStudioTtsEnabled,
                            onSelectStudioVoice = viewModel::selectStudioVoice,
                            onPreviewVoiceMood = viewModel::previewHeroineVoiceMood
                        )
                    }
                }

                AnimatedVisibility(
                    visible = !networkStatus.isOnline,
                    enter = slideInVertically { -it } + fadeIn(),
                    exit = slideOutVertically { -it } + fadeOut(),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 8.dp, start = 16.dp, end = 16.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        tonalElevation = 6.dp,
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WifiOff,
                                contentDescription = "Tidak ada koneksi internet",
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = ArinInternetEngine.OFFLINE_MESSAGE,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
                }
                }
            }
        }
    }
}
