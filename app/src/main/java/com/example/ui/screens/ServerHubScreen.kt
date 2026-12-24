package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.BrainModuleEntity
import com.example.data.local.CharacterSettingsEntity
import com.example.live.LiveSessionStats
import com.example.model.ArinCoreCatalog
import com.example.model.AutoSystemStatus
import com.example.model.MemoryStorageStats
import com.example.server.ArinClientConfig
import com.example.server.HttpServerState
import com.example.server.LocalPerformanceProfile
import com.example.server.SystemTelemetry
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private enum class ServerTab(val label: String, val icon: ImageVector, val testTag: String) {
    STATUS("Status", Icons.Default.Dns, "tab_server_status"),
    API("API", Icons.Default.Api, "tab_server_api"),
    STORAGE("Storage", Icons.Default.Storage, "tab_server_storage"),
    LOGS("Log", Icons.Default.Terminal, "tab_server_logs"),
    CONFIG("Config", Icons.Default.Settings, "tab_server_config")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerHubScreen(
    settings: CharacterSettingsEntity?,
    storageStats: MemoryStorageStats?,
    brainModules: List<BrainModuleEntity>,
    backupFiles: List<File>,
    autoSystemStatus: AutoSystemStatus,
    httpServerState: HttpServerState,
    systemLogs: List<String>,
    endpointTestResult: String,
    endpointTestStatusCode: Int?,
    isTestingEndpoint: Boolean,
    systemNotice: String?,
    onClearSystemNotice: () -> Unit,
    onUpdateSettings: ((CharacterSettingsEntity) -> CharacterSettingsEntity) -> Unit,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onRestartServer: () -> Unit,
    onSaveServerConfig: (port: Int, autoStart: Boolean, apiToken: String, allowLan: Boolean) -> Unit,
    onGenerateToken: () -> String,
    onTestEndpoint: (method: String, path: String, bodyJson: String?) -> Unit,
    onClearHttpLogs: () -> Unit,
    onClearSystemLogs: () -> Unit,
    onRefreshLogs: () -> Unit,
    onSyncServerNow: () -> Unit,
    onCreateBackup: () -> Unit,
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onRestoreBackup: (File) -> Unit,
    onRunOptimization: () -> Unit,
    onRepairSystem: () -> Unit,
    onOpenAiArin: () -> Unit,
    onOpenVoiceTalk: () -> Unit = {},
    onOpenWorld: () -> Unit = {},
    onOpenVirtualLife: () -> Unit = {},
    onOpenAiArinHome: () -> Unit,
    onOpenBrainModules: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenAlfaStudio: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onOpenLive: () -> Unit = {},
    clientConfig: ArinClientConfig = ArinClientConfig(),
    systemTelemetry: SystemTelemetry = SystemTelemetry(),
    liveStats: LiveSessionStats = LiveSessionStats(),
    liveViewerCount: Int = 0,
    registeredUsersCount: Int = 0,
    onRefreshTelemetry: () -> Unit = {}
) {
    val active = settings ?: CharacterSettingsEntity(userId = "default")
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    var nowMs by remember { mutableIntStateOf(0) }

    val perf = LocalPerformanceProfile.current
    LaunchedEffect(Unit) {
        onRefreshLogs()
        onRefreshTelemetry()
    }
    LaunchedEffect(httpServerState.isRunning, perf.serverUptimeTickMs) {
        if (!httpServerState.isRunning) return@LaunchedEffect
        while (true) {
            delay(perf.serverUptimeTickMs)
            nowMs++
            onRefreshTelemetry()
        }
    }

    LaunchedEffect(systemNotice) {
        if (!systemNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(systemNotice)
            onClearSystemNotice()
        }
    }

    val uptimeSeconds = remember(httpServerState.isRunning, httpServerState.startedAtMs, nowMs) {
        if (httpServerState.isRunning && httpServerState.startedAtMs > 0L) {
            ((System.currentTimeMillis() - httpServerState.startedAtMs) / 1000L).coerceAtLeast(0L)
        } else 0L
    }

    val usedBytes = storageStats?.usedBytes ?: 0L
    val quotaBytes = storageStats?.targetQuotaBytes ?: ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES
    val usedMb = usedBytes / (1024.0 * 1024.0)
    val storageProgress = (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0.01f, 1f)
    val activeModuleCount = brainModules.count { it.enabled }

    val copyWithNotice: (String, String) -> Unit = { value, label ->
        clipboard.setText(AnnotatedString(value))
        scope.launch {
            snackbarHostState.showSnackbar("$label disalin ke clipboard")
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (httpServerState.isRunning) StatusGreen else NeonPink)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Arin Server",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (httpServerState.isRunning) {
                                    "ONLINE • ${httpServerState.baseUrl}"
                                } else {
                                    "OFFLINE • Port ${httpServerState.port}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = if (httpServerState.isRunning) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    Surface(
                        onClick = onOpenAiArin,
                        shape = RoundedCornerShape(99.dp),
                        color = NeonViolet.copy(alpha = 0.22f),
                        border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .padding(end = 4.dp)
                            .testTag("topbar_open_ai_arin_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Chat,
                                contentDescription = "Buka Halaman 2: Ai Arin",
                                tint = NeonPink,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Ai Arin",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    IconButton(
                        onClick = onSyncServerNow,
                        modifier = Modifier.testTag("server_hub_sync_button")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Sinkronisasi Server")
                    }
                    IconButton(
                        onClick = onOpenSecuritySettings,
                        modifier = Modifier.testTag("server_hub_settings_button")
                    ) {
                        Icon(Icons.Default.Security, contentDescription = "Pengaturan Keamanan")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                ServerTab.entries.forEachIndexed { idx, tab ->
                    NavigationBarItem(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label, maxLines = 1) },
                        modifier = Modifier.testTag(tab.testTag)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (ServerTab.entries[selectedTab]) {
                ServerTab.STATUS -> ServerStatusTab(
                    httpServerState = httpServerState,
                    uptimeSeconds = uptimeSeconds,
                    storageStats = storageStats,
                    usedMb = usedMb,
                    storageProgress = storageProgress,
                    activeModuleCount = activeModuleCount,
                    totalModuleCount = brainModules.size,
                    autoSystemStatus = autoSystemStatus,
                    onStartServer = onStartServer,
                    onStopServer = onStopServer,
                    onRestartServer = onRestartServer,
                    onCopyUrl = { copyWithNotice(httpServerState.baseUrl, "URL Server") },
                    onSyncServerNow = onSyncServerNow,
                    onRunOptimization = onRunOptimization,
                    onCreateBackup = onCreateBackup,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onRepairSystem = onRepairSystem,
                    onOpenAiArin = onOpenAiArin,
                    onOpenVoiceTalk = onOpenVoiceTalk,
                    onOpenWorld = onOpenWorld,
                    onOpenVirtualLife = onOpenVirtualLife,
                    onOpenAiArinHome = onOpenAiArinHome,
                    onOpenMemory = onOpenMemory,
                    onOpenBrainModules = onOpenBrainModules,
                    onOpenAlfaStudio = onOpenAlfaStudio,
                    onOpenSecurity = onOpenSecuritySettings,
                    onOpenLive = onOpenLive,
                    clientConfig = clientConfig,
                    systemTelemetry = systemTelemetry,
                    liveStats = liveStats,
                    liveViewerCount = liveViewerCount,
                    registeredUsersCount = registeredUsersCount
                )

                ServerTab.API -> ServerApiTab(
                    httpServerState = httpServerState,
                    endpointTestResult = endpointTestResult,
                    endpointTestStatusCode = endpointTestStatusCode,
                    isTestingEndpoint = isTestingEndpoint,
                    onCopy = { text -> copyWithNotice(text, "Endpoint / cURL") },
                    onTestEndpoint = onTestEndpoint
                )

                ServerTab.STORAGE -> ServerStorageTab(
                    storageStats = storageStats,
                    usedMb = usedMb,
                    storageProgress = storageProgress,
                    backupFiles = backupFiles,
                    onCreateBackup = onCreateBackup,
                    onExportBackup = onExportBackup,
                    onImportBackup = onImportBackup,
                    onRestoreBackup = onRestoreBackup,
                    onSyncServerNow = onSyncServerNow,
                    onOpenMemory = onOpenMemory
                )

                ServerTab.LOGS -> ServerLogsTab(
                    httpServerState = httpServerState,
                    systemLogs = systemLogs,
                    onRefreshLogs = onRefreshLogs,
                    onClearHttpLogs = onClearHttpLogs,
                    onClearSystemLogs = onClearSystemLogs
                )

                ServerTab.CONFIG -> ServerConfigTab(
                    settings = active,
                    httpServerState = httpServerState,
                    onSaveServerConfig = onSaveServerConfig,
                    onGenerateToken = onGenerateToken,
                    onCopyToken = { token -> copyWithNotice(token, "API Token") },
                    onUpdateSettings = onUpdateSettings
                )
            }
        }
    }
}

@Composable
private fun ServerStatusTab(
    httpServerState: HttpServerState,
    uptimeSeconds: Long,
    storageStats: MemoryStorageStats?,
    usedMb: Double,
    storageProgress: Float,
    activeModuleCount: Int,
    totalModuleCount: Int,
    autoSystemStatus: AutoSystemStatus,
    onStartServer: () -> Unit,
    onStopServer: () -> Unit,
    onRestartServer: () -> Unit,
    onCopyUrl: () -> Unit,
    onSyncServerNow: () -> Unit,
    onRunOptimization: () -> Unit,
    onCreateBackup: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRepairSystem: () -> Unit,
    onOpenAiArin: () -> Unit,
    onOpenVoiceTalk: () -> Unit,
    onOpenWorld: () -> Unit,
    onOpenVirtualLife: () -> Unit,
    onOpenAiArinHome: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenBrainModules: () -> Unit,
    onOpenAlfaStudio: () -> Unit,
    onOpenSecurity: () -> Unit,
    onOpenLive: () -> Unit,
    clientConfig: ArinClientConfig,
    systemTelemetry: SystemTelemetry,
    liveStats: LiveSessionStats,
    liveViewerCount: Int,
    registeredUsersCount: Int
) {
    val accent = if (httpServerState.isRunning) StatusGreen else NeonPink
    val uptimeLabel = formatUptime(uptimeSeconds)

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                )
                            )
                        )
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ARIN HTTP SERVER",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (httpServerState.isRunning) "Server Berjalan" else "Server Dihentikan",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = if (httpServerState.isRunning) "● AKTIF" else "● STOP",
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = accent
                            )
                        }
                    }

                    // Address bar
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.background.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Endpoint Base URL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = httpServerState.baseUrl,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    color = NeonCyan,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = onCopyUrl,
                                modifier = Modifier.testTag("copy_server_url_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Salin URL Server")
                            }
                        }
                    }

                    httpServerState.lastError?.let { err ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = NeonPink.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = "Error: $err",
                                modifier = Modifier.padding(10.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = NeonPink
                            )
                        }
                    }

                    // Start/Stop + Restart controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (httpServerState.isRunning) {
                            Button(
                                onClick = onStopServer,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = NeonPink,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("stop_server_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Hentikan")
                            }
                            OutlinedButton(
                                onClick = onRestartServer,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("restart_server_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Restart")
                            }
                        } else {
                            Button(
                                onClick = onStartServer,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = StatusGreen,
                                    contentColor = Color(0xFF04140A)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("start_server_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Nyalakan Server", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Split Architecture Overview: APK Arin (HP) vs Server AI Arin
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_split_architecture_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "📱 APK Arin (HP)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeonCyan
                        )
                        Text("• Tampilan Arin", style = MaterialTheme.typography.labelSmall)
                        Text("• Tombol pengaturan", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = if (clientConfig.lightweightAvatar) "• Avatar ringan (AKTIF)" else "• Avatar HD (penuh)",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (clientConfig.lightweightAvatar) StatusGreen else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (clientConfig.isRemoteMode) "• Kirim/terima: Remote" else "• Kirim/terima: Lokal",
                            style = MaterialTheme.typography.labelSmall
                        )
                        val perfBadge = LocalPerformanceProfile.current
                        Text(
                            text = if (perfBadge.isUltraLight) "• Suhu: RAM 4GB Hemat" else "• Suhu: 8GB Dingin",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusGreen
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "☁️ Server AI Arin",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeonViolet
                        )
                        Text("• Otak AI ($activeModuleCount aktif)", style = MaterialTheme.typography.labelSmall)
                        Text("• Memori 100 GB", style = MaterialTheme.typography.labelSmall)
                        Text("• Emosi & Mode Positif", style = MaterialTheme.typography.labelSmall)
                        Text("• TTS suara", style = MaterialTheme.typography.labelSmall)
                        Text("• Koneksi TikTok LIVE", style = MaterialTheme.typography.labelSmall)
                        Text(
                            text = "• ${if (clientConfig.isRemoteMode) clientConfig.normalizedUrl else httpServerState.baseUrl}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Admin Panel & Online Server System Status Card (Real CPU, RAM, Internet, Latency, Firewall, 100GB Buckets, LIVE)
        item {
            val buckets = storageStats?.memoryBuckets
            val ctx = LocalContext.current
            val panelScope = rememberCoroutineScope()
            val panelInternet = remember(ctx) { com.example.data.ai.ArinInternetEngine(ctx.applicationContext) }
            var netStatus by remember { mutableStateOf(panelInternet.checkConnectivity()) }
            var latencyMs by remember { mutableStateOf<Long?>(null) }
            var isPinging by remember { mutableStateOf(false) }
            val aiOnlineReady = true

            DisposableEffect(panelInternet) {
                val unregister = panelInternet.registerConnectivityCallback(
                    onAvailable = { updated -> netStatus = updated },
                    onLost = { netStatus = panelInternet.checkConnectivity() }
                )
                onDispose { unregister() }
            }

            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("server_admin_panel_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "🌐 Online Server • Admin Panel",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = NeonPink
                        )
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (netStatus.isOnline) StatusGreen.copy(alpha = 0.16f) else NeonPink.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (netStatus.isOnline) "🟢 ${netStatus.transportLabel}" else "🔴 Offline",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (netStatus.isOnline) StatusGreen else NeonPink,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Server: ${if (httpServerState.isRunning) "AKTIF" else "STOP"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (httpServerState.isRunning) StatusGreen else NeonPink
                        )
                        Text(
                            text = "AI Online: ${if (aiOnlineReady) "SIAP (Firebase AI)" else "NONAKTIF"}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (aiOnlineReady) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "CPU: ${systemTelemetry.cpuUsagePercent}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan
                        )
                        Text(
                            text = "RAM: ${systemTelemetry.ramUsedMb}/${systemTelemetry.ramTotalMb} MB (${systemTelemetry.ramUsedPercent}%)",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonCyan
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "AI Core: $activeModuleCount/$totalModuleCount Modul",
                            style = MaterialTheme.typography.labelSmall
                        )
                        Text(
                            text = "Firewall: Aktif (${httpServerState.blockedRequestsCount} blokir)",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusGreen
                        )
                    }
                    Text(
                        text = String.format(
                            "Memori 100GB: %.2f MB • Penonton: %d • Chat: %d • Kebiasaan: %d",
                            usedMb,
                            buckets?.namaPenontonCount ?: liveViewerCount,
                            buckets?.riwayatChatCount ?: 0,
                            buckets?.kebiasaanPenggunaCount ?: 0
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "LIVE: ${liveStats.totalChats} Chat • ${liveStats.totalGifts} Gift • ${liveStats.totalFollows} Follow • ${liveStats.totalLikes} Like • ${liveStats.totalJoins} Masuk • Pengguna: $registeredUsersCount",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                isPinging -> "Mengukur latensi internet..."
                                latencyMs != null -> "Latensi Internet: ${latencyMs} ms • Auto Reconnect Aktif"
                                else -> "Latensi: belum diuji • Auto Reconnect Aktif"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(
                            onClick = {
                                if (!isPinging) {
                                    isPinging = true
                                    netStatus = panelInternet.checkConnectivity()
                                    panelScope.launch {
                                        latencyMs = panelInternet.measureLatencyMs()
                                        isPinging = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("server_ping_internet_button")
                        ) {
                            Text("Tes Latensi")
                        }
                    }
                }
            }
        }

        // Featured Page 2: Ai Arin Assistant
        item {
            Card(
                onClick = onOpenAiArin,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_page2_ai_arin_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NeonViolet.copy(alpha = 0.25f),
                                    NeonPink.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NeonViolet.copy(alpha = 0.28f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.Chat,
                                contentDescription = null,
                                tint = NeonPink
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "HALAMAN 2 • AI ARIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonPink,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Buka Chat & Suara Ai Arin",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Terhubung langsung ke memori & server lokal ini",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Buka Ai Arin",
                        tint = NeonPink
                    )
                }
            }
        }

        // Featured Voice Talk: Full-screen speaking face
        item {
            Card(
                onClick = onOpenVoiceTalk,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_voice_talk_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NeonCyan.copy(alpha = 0.18f),
                                    NeonViolet.copy(alpha = 0.24f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NeonCyan.copy(alpha = 0.20f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.RecordVoiceOver,
                                contentDescription = null,
                                tint = NeonCyan
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "BICARA LANGSUNG • WAJAH ARIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Bicara Langsung dengan Arin",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Wajah Arin penuh layar, gerak bibir & ekspresi live",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Buka Wajah Arin Bicara",
                        tint = NeonCyan
                    )
                }
            }
        }

        // Featured Dunia Arin: Persistent autonomous virtual world with cloud backup & conflict merge
        item {
            Card(
                onClick = onOpenWorld,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.6f)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_world_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NeonViolet.copy(alpha = 0.22f),
                                    NeonPink.copy(alpha = 0.16f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NeonViolet.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Public,
                                contentDescription = null,
                                tint = NeonViolet
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "SIMULASI OTONOM • CLOUD BACKUP",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonPink,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Dunia Arin",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Peradaban hidup, NPC, AI cerita & backup terenkripsi",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Buka Dunia Arin",
                        tint = NeonViolet
                    )
                }
            }
        }

        // Featured Virtual Life: Needs, emotions, rest schedule & positive memories
        item {
            Card(
                onClick = onOpenVirtualLife,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, NeonPink.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_virtual_life_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    NeonPink.copy(alpha = 0.18f),
                                    NeonCyan.copy(alpha = 0.14f)
                                )
                            )
                        )
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(NeonPink.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Favorite,
                                contentDescription = null,
                                tint = NeonPink
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "EMOSI • KEBUTUHAN • JADWAL TIDUR",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonPink,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Kehidupan Virtual Arin",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Energi, lapar, haus, mood & kenangan positif tersinkron",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "Buka Kehidupan Virtual Arin",
                        tint = NeonPink
                    )
                }
            }
        }

        // Key metrics grid
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniCard(
                    title = "Uptime",
                    value = uptimeLabel,
                    subtitle = if (httpServerState.apiToken.isNotBlank()) "Auth Token Aktif" else "Tanpa Token",
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCard(
                    title = "HTTP Request",
                    value = "${httpServerState.requestCount}",
                    subtitle = "Port ${httpServerState.port}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricMiniCard(
                    title = "Modul Aktif",
                    value = "$activeModuleCount/$totalModuleCount",
                    subtitle = "Otak Modular",
                    modifier = Modifier.weight(1f)
                )
                MetricMiniCard(
                    title = "Cache & Log",
                    value = "${(storageStats?.cacheBytes ?: 0L) / 1024} KB",
                    subtitle = "${storageStats?.logLinesCount ?: 0} baris log",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 100GB storage gauge
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kapasitas Gudang Server", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            String.format("%.2f MB / 100 GB", usedMb),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { storageProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Text(
                        text = "Auto System: ${autoSystemStatus.lastRunSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Admin maintenance actions
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Aksi Admin Server", style = MaterialTheme.typography.titleMedium)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onSyncServerNow,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_sync_now_button")
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sync")
                        }
                        OutlinedButton(
                            onClick = onRunOptimization,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_optimize_button")
                        ) {
                            Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Optimasi")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onCreateBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_backup_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup")
                        }
                        OutlinedButton(
                            onClick = onRepairSystem,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_repair_button")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Perbaiki")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_export_backup_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan ke HP")
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("server_import_backup_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Impor dari HP")
                        }
                    }
                }
            }
        }

        // Sub-module consoles
        item {
            Text(
                text = "Panel Sub-Sistem Server",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickModuleTile(
                        title = "Beranda Arin",
                        subtitle = "Avatar & Plugin",
                        icon = Icons.Default.Home,
                        onClick = onOpenAiArinHome,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_ai_arin_home_button")
                    )
                    QuickModuleTile(
                        title = "Database 100GB",
                        subtitle = "Memori & Arsip",
                        icon = Icons.Default.Memory,
                        onClick = onOpenMemory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_memory_manager_button")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickModuleTile(
                        title = "Modul Otak",
                        subtitle = "$totalModuleCount Modul",
                        icon = Icons.Default.Psychology,
                        onClick = onOpenBrainModules,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_brain_modules_button")
                    )
                    QuickModuleTile(
                        title = "Alfa.Studio",
                        subtitle = "Editor & Versi",
                        icon = Icons.Default.Code,
                        onClick = onOpenAlfaStudio,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_alfa_studio_button")
                    )
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QuickModuleTile(
                        title = "Keamanan",
                        subtitle = "Enkripsi & Sistem",
                        icon = Icons.Default.Security,
                        onClick = onOpenSecurity,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_security_settings_button")
                    )
                    QuickModuleTile(
                        title = "AI Arin LIVE",
                        subtitle = "TikFinity • TTS",
                        icon = Icons.Default.LiveTv,
                        onClick = onOpenLive,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("open_arin_live_button")
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ServerStorageTab(
    storageStats: MemoryStorageStats?,
    usedMb: Double,
    storageProgress: Float,
    backupFiles: List<File>,
    onCreateBackup: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onRestoreBackup: (File) -> Unit,
    onSyncServerNow: () -> Unit,
    onOpenMemory: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Gudang Penyimpanan 100 GB",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = String.format("%.2f MB terpakai dari 102.400 MB (100 GB)", usedMb),
                        style = MaterialTheme.typography.bodyMedium,
                        fontFamily = FontFamily.Monospace
                    )
                    LinearProgressIndicator(
                        progress = { storageProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(99.dp))
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onCreateBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("storage_create_backup_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup Baru")
                        }
                        OutlinedButton(
                            onClick = onOpenMemory,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Buka DB Manager")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("storage_export_backup_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan ke HP")
                        }
                        OutlinedButton(
                            onClick = onImportBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("storage_import_backup_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Impor dari HP")
                        }
                    }
                    TextButton(onClick = onSyncServerNow) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sinkronkan 9 Folder ArinServer/")
                    }
                }
            }
        }

        item {
            Text(
                text = "Struktur ArinServer/ (${storageStats?.arinServerFolders?.size ?: 9} Folder)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(storageStats?.arinServerFolders.orEmpty(), key = { it.path }) { folder ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(folder.path, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace)
                            Text(
                                "${folder.fileCount} file",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Text(
                        "${folder.sizeBytes / 1024} KB",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        item {
            Text(
                text = "Arsip BackupServer (${backupFiles.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (backupFiles.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Belum ada arsip backup. Ketuk \"Backup Baru\" untuk menyimpan snapshot ke BackupServer.",
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(backupFiles.take(12), key = { it.name }) { file ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(file.name, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${(file.length() / 1024).coerceAtLeast(1)} KB • BackupServer",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { onRestoreBackup(file) },
                            modifier = Modifier.testTag("restore_backup_${file.name}")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Restore")
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun MetricMiniCard(
    title: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace
            )
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun QuickModuleTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

private fun formatUptime(totalSeconds: Long): String {
    if (totalSeconds <= 0L) return "00:00:00"
    val h = totalSeconds / 3600
    val m = (totalSeconds % 3600) / 60
    val s = totalSeconds % 60
    return String.format("%02d:%02d:%02d", h, m, s)
}
