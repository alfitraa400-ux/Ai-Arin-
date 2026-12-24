package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UserAccountEntity
import com.example.model.ArinClockSnapshot
import com.example.model.ArinCoreCatalog
import com.example.model.ArinExpression
import com.example.model.MciPipelineTrace
import com.example.model.MemoryStorageStats
import com.example.model.MessageSender
import com.example.model.PendingChatAttachment
import com.example.ui.avatar.ArinAvatarCanvas
import com.example.ui.avatar.rememberHdDrawablePainter
import com.example.ui.components.ArinThinkingBubble
import com.example.ui.components.ChatBubbleItem
import com.example.ui.components.CosmicChatBottomArea
import com.example.ui.components.EmptyConversationState
import com.example.ui.theme.ArinTheme
import com.example.ui.theme.CrownGold
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.launch

@Composable
fun ChatScreen(
    user: UserAccountEntity,
    messages: List<ChatMessageEntity>,
    clock: ArinClockSnapshot,
    expression: ArinExpression,
    isSpeaking: Boolean,
    speakingMessageId: Long?,
    isListening: Boolean,
    isThinking: Boolean,
    mouthOpenness: Float,
    partialTranscript: String,
    micLevel: Float,
    voiceError: String?,
    pendingAttachment: PendingChatAttachment? = null,
    lastMciTrace: MciPipelineTrace? = null,
    storageStats: MemoryStorageStats? = null,
    systemNotice: String? = null,
    onClearSystemNotice: () -> Unit = {},
    onPickImageUri: (Uri) -> Unit = {},
    onPickDocumentUri: (Uri) -> Unit = {},
    onClearAttachment: () -> Unit = {},
    onSendMessage: (String) -> Unit,
    onSelectExpression: (ArinExpression) -> Unit,
    onAvatarTap: () -> Unit,
    onSpeakMessage: (ChatMessageEntity) -> Unit,
    onStopSpeaking: () -> Unit,
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onClearVoiceError: () -> Unit,
    onNavigateMemory: () -> Unit,
    onNavigateBrain: () -> Unit,
    onNavigatePlugins: () -> Unit = {},
    onNavigateServerHub: () -> Unit = {},
    onNavigateAlfaStudio: () -> Unit = {},
    onNavigateLive: () -> Unit = {},
    onNavigateVoiceTalk: () -> Unit = {},
    onNavigateWorld: () -> Unit = {},
    onNavigateVirtualLife: () -> Unit = {},
    onNavigateFavorites: () -> Unit = {},
    onNavigateSettings: () -> Unit,
    onToggleFavorite: (Long, Boolean) -> Unit = { _, _ -> },
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inputText by remember { mutableStateOf("") }
    var showExpressionStrip by remember { mutableStateOf(false) }
    var showMicPermissionDialog by remember { mutableStateOf(false) }
    var showMciTraceDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showHeaderMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceInput()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin mikrofon belum diberikan. Kamu tetap bisa mengetik pesan.")
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) onPickImageUri(uri)
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) onPickDocumentUri(uri)
    }

    fun triggerMicAction() {
        if (isListening) {
            onStopVoiceInput()
        } else {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) onStartVoiceInput() else showMicPermissionDialog = true
        }
    }

    LaunchedEffect(messages.size, isThinking) {
        val targetIndex = when {
            isThinking -> messages.size
            messages.isNotEmpty() -> messages.lastIndex
            else -> -1
        }
        if (targetIndex >= 0) {
            listState.animateScrollToItem(targetIndex)
        }
    }

    LaunchedEffect(voiceError) {
        if (!voiceError.isNullOrBlank()) {
            snackbarHostState.showSnackbar(voiceError)
            onClearVoiceError()
        }
    }

    LaunchedEffect(systemNotice) {
        if (!systemNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(systemNotice)
            onClearSystemNotice()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color(0xFF0C051D)
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val sidebarWidth: Dp = when {
                maxWidth >= 840.dp -> 200.dp
                maxWidth >= 600.dp -> 156.dp
                maxWidth < 360.dp -> 96.dp
                else -> 114.dp
            }

            Row(modifier = Modifier.fillMaxSize()) {
                // LEFT COSMIC SIDEBAR (matching reference UI)
                CosmicLeftSidebar(
                    width = sidebarWidth,
                    clock = clock,
                    expression = expression,
                    isSpeaking = isSpeaking,
                    isListening = isListening,
                    isThinking = isThinking,
                    mouthOpenness = mouthOpenness,
                    storageStats = storageStats,
                    onAvatarTap = onAvatarTap,
                    onBerandaClick = onBack,
                    onVoiceTalkClick = onNavigateVoiceTalk,
                    onVoiceClick = ::triggerMicAction,
                    onMemoryClick = onNavigateMemory,
                    onUpdateClick = onNavigateBrain,
                    onSettingsClick = onNavigateSettings,
                    onAboutClick = { showAboutDialog = true }
                )

                // Glowing vertical neon separator line
                Box(
                    modifier = Modifier
                        .width(1.6.dp)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                listOf(NeonPink, NeonViolet, NeonCyan, NeonPink)
                            )
                        )
                )

                // RIGHT MAIN CHAT AREA with full-bleed cosmic anime backdrop
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF150832), Color(0xFF0E0624), Color(0xFF1A0938))
                            )
                        )
                ) {
                    // Anime Arin HD Background Portrait
                    Image(
                        painter = rememberHdDrawablePainter(R.drawable.img_arin_hero),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(0.56f)
                    )

                    // Cosmic purple vignette & floating neon hearts accent
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFF12062B).copy(alpha = 0.62f),
                                    Color(0xFF1B093A).copy(alpha = 0.26f),
                                    Color(0xFF0D041E).copy(alpha = 0.84f)
                                )
                            )
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(NeonPink.copy(alpha = 0.22f), Color.Transparent),
                                center = Offset(size.width * 0.85f, size.height * 0.22f),
                                radius = size.width * 0.55f
                            ),
                            radius = size.width * 0.55f,
                            center = Offset(size.width * 0.85f, size.height * 0.22f)
                        )
                    }

                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                    ) {
                        val contentMaxWidth = minOf(maxWidth, 760.dp)
                        val maxBubbleWidth = (contentMaxWidth * 0.76f).coerceIn(186.dp, 460.dp)

                        Column(
                            modifier = Modifier
                                .widthIn(max = 760.dp)
                                .fillMaxSize()
                                .align(Alignment.Center)
                        ) {
                            // Top Translucent Header Bar
                            CosmicChatHeader(
                                userName = user.displayName,
                                expression = expression,
                                isSpeaking = isSpeaking,
                                isListening = isListening,
                                isThinking = isThinking,
                                mouthOpenness = mouthOpenness,
                                showHeaderMenu = showHeaderMenu,
                                onToggleHeaderMenu = { showHeaderMenu = !showHeaderMenu },
                                onDismissHeaderMenu = { showHeaderMenu = false },
                                onAvatarTap = onAvatarTap,
                                onCrownClick = {
                                    if (lastMciTrace != null) showMciTraceDialog = true else onNavigateBrain()
                                },
                                onStarClick = onNavigateFavorites,
                                onOpenPlugins = { showHeaderMenu = false; onNavigatePlugins() },
                                onOpenServerHub = { showHeaderMenu = false; onNavigateServerHub() },
                                onOpenAlfaStudio = { showHeaderMenu = false; onNavigateAlfaStudio() },
                                onOpenLive = { showHeaderMenu = false; onNavigateLive() },
                                onOpenVoiceTalk = { showHeaderMenu = false; onNavigateVoiceTalk() },
                                onOpenWorld = { showHeaderMenu = false; onNavigateWorld() },
                                onOpenVirtualLife = { showHeaderMenu = false; onNavigateVirtualLife() },
                                onOpenMciTrace = { showHeaderMenu = false; showMciTraceDialog = true },
                                onToggleExpressions = { showHeaderMenu = false; showExpressionStrip = !showExpressionStrip },
                                onOpenBrain = { showHeaderMenu = false; onNavigateBrain() }
                            )

                            // Conversation Bubbles (LazyColumn)
                            Box(modifier = Modifier.weight(1f)) {
                                if (messages.isEmpty() && !isThinking) {
                                    EmptyConversationState(modifier = Modifier.fillMaxSize())
                                } else {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .testTag("chat_messages_list")
                                    ) {
                                        items(messages, key = { it.id }) { msg ->
                                            val isArin = msg.sender == MessageSender.ARIN.name
                                            ChatBubbleItem(
                                                message = msg,
                                                isArin = isArin,
                                                isCurrentlySpeaking = isSpeaking && speakingMessageId == msg.id,
                                                mouthOpenness = if (speakingMessageId == msg.id) mouthOpenness else 0f,
                                                maxBubbleWidth = maxBubbleWidth,
                                                userName = user.displayName,
                                                onSpeakClick = {
                                                    if (isSpeaking && speakingMessageId == msg.id) {
                                                        onStopSpeaking()
                                                    } else {
                                                        onSpeakMessage(msg)
                                                    }
                                                },
                                                onToggleFavorite = {
                                                    onToggleFavorite(msg.id, !msg.isFavorite)
                                                }
                                            )
                                        }
                                        if (isThinking) {
                                            item(key = "arin_thinking_indicator") {
                                                ArinThinkingBubble(maxBubbleWidth = maxBubbleWidth)
                                            }
                                        }
                                    }
                                }
                            }

                            // Bottom Quick Action Pills + Glowing Material 3 TextField Bar
                        CosmicChatBottomArea(
                            inputText = inputText,
                            onInputChange = { inputText = it },
                            isListening = isListening,
                            isThinking = isThinking,
                            partialTranscript = partialTranscript,
                            micLevel = micLevel,
                            expression = expression,
                            showExpressionStrip = showExpressionStrip,
                            pendingAttachment = pendingAttachment,
                            onToggleExpressionStrip = { showExpressionStrip = !showExpressionStrip },
                            onSelectExpression = {
                                onSelectExpression(it)
                                showExpressionStrip = false
                            },
                            onMicClick = ::triggerMicAction,
                            onPickImageClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            onPickFileClick = {
                                documentPickerLauncher.launch(
                                    arrayOf(
                                        "application/pdf",
                                        "text/plain",
                                        "text/csv",
                                        "application/json",
                                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                        "image/*"
                                    )
                                )
                            },
                            onInternetClick = {
                                if (!inputText.startsWith("Cari di internet:", ignoreCase = true)) {
                                    inputText = if (inputText.isBlank()) "Cari di internet: " else "Cari di internet: $inputText"
                                }
                            },
                            onMenuClick = onNavigatePlugins,
                            onClearAttachment = onClearAttachment,
                            onSparkleClick = {
                                if (lastMciTrace != null) {
                                    showMciTraceDialog = true
                                } else {
                                    showExpressionStrip = !showExpressionStrip
                                }
                            },
                            onSendClick = {
                                if ((inputText.isNotBlank() || pendingAttachment != null) && !isThinking) {
                                    onSendMessage(inputText)
                                    inputText = ""
                                }
                            }
                        )
                        }
                    }
                }
            }
        }
    }

    if (showMicPermissionDialog) {
        AlertDialog(
            onDismissRequest = { showMicPermissionDialog = false },
            title = { Text(stringResource(R.string.mic_permission_title)) },
            text = { Text(stringResource(R.string.mic_permission_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showMicPermissionDialog = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("mic_permission_allow_button")
                ) {
                    Text(stringResource(R.string.mic_permission_allow))
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicPermissionDialog = false }) {
                    Text(stringResource(R.string.mic_permission_cancel))
                }
            }
        )
    }

    if (showMciTraceDialog) {
        AlertDialog(
            onDismissRequest = { showMciTraceDialog = false },
            title = {
                Text(
                    lastMciTrace?.let { "Alur MCI (10 Tahap) • ${it.totalTimeMs} ms" }
                        ?: "Alur MCI (Main Core Intelligence)"
                )
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (lastMciTrace != null) {
                        Text(
                            text = "Jalur Akhir: ${lastMciTrace.routeSourceLabel}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        lastMciTrace.steps.forEach { step ->
                            Column {
                                Text(
                                    text = "${step.stepNumber}. ${step.title}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = step.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        Text("Kirim pesan pertama untuk melihat jejak 10 tahap berpikir MCI secara langsung.")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMciTraceDialog = false }) { Text("Tutup") }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Tentang Ai Arin (${ArinCoreCatalog.ARIN_VERSION})") },
            text = {
                Text(
                    "Ai Arin adalah asisten pribadi pintar berbahasa Indonesia dengan 10 tahap MCI, 171+ modul otak (termasuk Drama & Karakter Film, Agent, Task, Analytics), Auto System Engine, Memori target 100 GB (/ArinMemory & ArinServer), Alfa.Studio Developer Platform, Vision OCR, pembaca dokumen, dan Internet Brain.\n\nSelalu di sini untukmu ♡"
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) { Text("Oke") }
            }
        )
    }
}

@Composable
private fun CosmicLeftSidebar(
    width: Dp,
    clock: ArinClockSnapshot,
    expression: ArinExpression,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    mouthOpenness: Float,
    storageStats: MemoryStorageStats?,
    onAvatarTap: () -> Unit,
    onBerandaClick: () -> Unit,
    onVoiceTalkClick: () -> Unit,
    onVoiceClick: () -> Unit,
    onMemoryClick: () -> Unit,
    onUpdateClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onAboutClick: () -> Unit
) {
    val usedBytes = storageStats?.usedBytes ?: 0L
    val quotaBytes = storageStats?.targetQuotaBytes ?: ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES
    val usedMb = usedBytes / (1024.0 * 1024.0)
    val percent = ((usedBytes.toDouble() / quotaBytes.toDouble()) * 100.0).coerceIn(0.0, 100.0)
    val barProgress = (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0.03f, 1f)

    Column(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0E0524), Color(0xFF190838), Color(0xFF0D041E))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = clock.formattedTime.take(5).replace(':', '.'),
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("chat_clock_text")
        )

        // Glowing Circular Avatar with Crown & Heart badge
        Box(
            modifier = Modifier
                .size(72.dp)
                .clickable(onClick = onAvatarTap),
            contentAlignment = Alignment.Center
        ) {
            ArinAvatarCanvas(
                expression = expression,
                isSpeaking = isSpeaking,
                isListening = isListening,
                isThinking = isThinking,
                mouthOpenness = mouthOpenness,
                showAuraAndEffects = true,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "👑",
                fontSize = 15.sp,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 2.dp)
            )
            Text(
                text = "💗",
                fontSize = 13.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 2.dp)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "AI Arin",
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "v8.0 Super",
                color = Color(0xFFE9D5FF),
                fontSize = 10.sp
            )
        }

        // Status & Memori 5 GB Card
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color(0xFF1A0B3B).copy(alpha = 0.9f),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(NeonViolet, NeonPink))),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(StatusGreen)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            isThinking -> "Berpikir"
                            isSpeaking -> "Bicara"
                            isListening -> "Dengar"
                            else -> "Status : Online"
                        },
                        color = Color(0xFF86EFAC),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Memori : 100 GB",
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = String.format("(%.1f MB)", usedMb),
                    color = Color(0xFFCBD5E1),
                    fontSize = 8.5.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    LinearProgressIndicator(
                        progress = { barProgress },
                        color = StatusGreen,
                        trackColor = Color(0xFF331B5E),
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(CircleShape)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${percent.toInt()}%",
                        color = Color.White,
                        fontSize = 8.5.sp
                    )
                }
            }
        }

        // 7 Navigation Pills
        SidebarNavPill(
            label = "Beranda",
            icon = Icons.Default.Home,
            selected = false,
            onClick = onBerandaClick,
            modifier = Modifier.testTag("chat_back_button")
        )
        SidebarNavPill(
            label = "Chat AI",
            icon = Icons.AutoMirrored.Filled.Chat,
            selected = true,
            onClick = {}
        )
        SidebarNavPill(
            label = "Wajah Bicara",
            icon = Icons.Default.RecordVoiceOver,
            selected = false,
            onClick = onVoiceTalkClick,
            modifier = Modifier.testTag("chat_open_voice_talk_button")
        )
        SidebarNavPill(
            label = if (isListening) "Mic ON (Off)" else "Suara Arin",
            icon = Icons.Default.Mic,
            selected = isListening,
            onClick = onVoiceClick
        )
        SidebarNavPill(
            label = "Memori",
            icon = Icons.Default.Psychology,
            selected = false,
            onClick = onMemoryClick,
            modifier = Modifier.testTag("nav_memory_button")
        )
        SidebarNavPill(
            label = "Update",
            icon = Icons.Default.Refresh,
            selected = false,
            onClick = onUpdateClick,
            modifier = Modifier.testTag("nav_brain_button")
        )
        SidebarNavPill(
            label = "Pengaturan",
            icon = Icons.Default.Settings,
            selected = false,
            onClick = onSettingsClick,
            modifier = Modifier.testTag("nav_settings_button")
        )
        SidebarNavPill(
            label = "Tentang Arin",
            icon = Icons.Default.Info,
            selected = false,
            onClick = onAboutClick
        )

        Spacer(modifier = Modifier.height(4.dp))

        // Bottom Chibi/Portrait Footer matching reference
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(top = 4.dp, bottom = 4.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .border(1.3.dp, Brush.linearGradient(listOf(NeonPink, NeonViolet)), CircleShape)
            ) {
                Image(
                    painter = rememberHdDrawablePainter(R.drawable.img_arin_hero),
                    contentDescription = "AI Arin Footer",
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "AI Arin",
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Selalu di sini untukmu ♡",
                color = Color(0xFFE9D5FF),
                fontSize = 8.5.sp,
                textAlign = TextAlign.Center,
                lineHeight = 11.sp
            )
        }
    }
}

@Composable
private fun SidebarNavPill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val bgBrush = if (selected) {
        Brush.horizontalGradient(listOf(Color(0xFF7E22CE), Color(0xFFC026D3)))
    } else {
        Brush.horizontalGradient(listOf(Color(0xFF190A36), Color(0xFF1D0D3F)))
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(36.dp)
            .clip(shape)
            .background(bgBrush)
            .border(
                width = if (selected) 1.4.dp else 0.9.dp,
                color = if (selected) Color.White.copy(alpha = 0.85f) else NeonViolet.copy(alpha = 0.45f),
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = Color.White,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.5.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun CosmicChatHeader(
    userName: String,
    expression: ArinExpression,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    mouthOpenness: Float,
    showHeaderMenu: Boolean,
    onToggleHeaderMenu: () -> Unit,
    onDismissHeaderMenu: () -> Unit,
    onAvatarTap: () -> Unit,
    onCrownClick: () -> Unit,
    onStarClick: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenServerHub: () -> Unit,
    onOpenAlfaStudio: () -> Unit,
    onOpenLive: () -> Unit,
    onOpenVoiceTalk: () -> Unit,
    onOpenWorld: () -> Unit,
    onOpenVirtualLife: () -> Unit,
    onOpenMciTrace: () -> Unit,
    onToggleExpressions: () -> Unit,
    onOpenBrain: () -> Unit
) {
    Surface(
        color = Color(0xFF170836).copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                ArinAvatarCanvas(
                    expression = expression,
                    isSpeaking = isSpeaking,
                    isListening = isListening,
                    isThinking = isThinking,
                    mouthOpenness = mouthOpenness,
                    showAuraAndEffects = true,
                    onAvatarTap = onAvatarTap,
                    modifier = Modifier
                        .size(44.dp)
                        .testTag("arin_living_avatar")
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = "AI Arin ♡",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = when {
                            isThinking -> "MCI sedang berpikir..."
                            isListening -> "Mendengarkan $userName..."
                            isSpeaking -> "Arin berbicara..."
                            else -> "AI Asisten Pribadi • ${expression.badgeEmoji}"
                        },
                        color = Color(0xFFE9D5FF),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Crown | Star | Menu Pill
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color(0xFF281252).copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Brush.horizontalGradient(listOf(NeonViolet, NeonPink)))
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onCrownClick,
                        modifier = Modifier
                            .size(40.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.WorkspacePremium,
                            contentDescription = "Alur MCI & Otak AI",
                            tint = Color(0xFFE9D5FF),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onStarClick,
                        modifier = Modifier
                            .size(40.dp)
                            .minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = "Jawaban Favorit",
                            tint = CrownGold,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box {
                        IconButton(
                            onClick = onToggleHeaderMenu,
                            modifier = Modifier
                                .size(40.dp)
                                .minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.MoreVert,
                                contentDescription = "Menu Chat",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        DropdownMenu(
                            expanded = showHeaderMenu,
                            onDismissRequest = onDismissHeaderMenu
                        ) {
                            DropdownMenuItem(
                                text = { Text("Bicara Langsung (Wajah Arin)") },
                                onClick = onOpenVoiceTalk
                            )
                            DropdownMenuItem(
                                text = { Text("Dunia Arin (Simulasi AI)") },
                                onClick = onOpenWorld
                            )
                            DropdownMenuItem(
                                text = { Text("Kehidupan Virtual Arin (Status)") },
                                onClick = onOpenVirtualLife
                            )
                            DropdownMenuItem(
                                text = { Text("Plugin Engine (8 Alat & Tugas)") },
                                onClick = onOpenPlugins
                            )
                            DropdownMenuItem(
                                text = { Text("Arin Server Hub (100 GB)") },
                                onClick = onOpenServerHub
                            )
                            DropdownMenuItem(
                                text = { Text("AI Arin LIVE (TikFinity)") },
                                onClick = onOpenLive
                            )
                            DropdownMenuItem(
                                text = { Text("Alfa.Studio Developer") },
                                onClick = onOpenAlfaStudio
                            )
                            DropdownMenuItem(
                                text = { Text("Alur MCI (10 Tahap)") },
                                onClick = onOpenMciTrace
                            )
                            DropdownMenuItem(
                                text = { Text("Ekspresi Avatar Arin") },
                                onClick = onToggleExpressions
                            )
                            DropdownMenuItem(
                                text = { Text("171+ Modul & Drama Film") },
                                onClick = onOpenBrain
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ChatScreenPreview() {
    ArinTheme {
        ChatScreen(
            user = UserAccountEntity("u1", "Alfa", "", false),
            messages = listOf(
                ChatMessageEntity(
                    id = 1L,
                    userId = "u1",
                    sender = MessageSender.ARIN.name,
                    text = "Haii sayang 💕\nAku Arin, AI kesayanganmu ♡\nAda yang bisa aku bantu? 😊",
                    expression = ArinExpression.SENANG.name
                ),
                ChatMessageEntity(
                    id = 2L,
                    userId = "u1",
                    sender = MessageSender.USER.name,
                    text = "Halo Arin ♡",
                    expression = ArinExpression.SENANG.name
                )
            ),
            clock = ArinClockSnapshot("20:45:00", "21 November 2026", "Sabtu", "WIB (UTC+7)", 20),
            expression = ArinExpression.SENANG,
            isSpeaking = false,
            speakingMessageId = null,
            isListening = false,
            isThinking = false,
            mouthOpenness = 0f,
            partialTranscript = "",
            micLevel = 0f,
            voiceError = null,
            onSendMessage = {},
            onSelectExpression = {},
            onAvatarTap = {},
            onSpeakMessage = {},
            onStopSpeaking = {},
            onStartVoiceInput = {},
            onStopVoiceInput = {},
            onClearVoiceError = {},
            onNavigateMemory = {},
            onNavigateBrain = {},
            onNavigateSettings = {}
        )
    }
}
