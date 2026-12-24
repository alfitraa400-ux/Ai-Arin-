package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import com.example.R
import com.example.live.ArinCoreStage
import com.example.live.ArinCoreTrace
import com.example.live.ArinEntertainmentOutput
import com.example.live.ArinLiveQuiz
import com.example.live.ArinVoiceStyle
import com.example.live.LiveConnectionStatus
import com.example.live.LiveConnectorConfig
import com.example.live.LiveConnectorState
import com.example.live.LiveEventType
import com.example.live.LiveFeedEntry
import com.example.live.LiveSessionStats
import com.example.live.LiveViewerProfile
import com.example.model.ArinExpression
import com.example.server.HttpServerState
import com.example.ui.avatar.ArinAvatarCanvas
import com.example.ui.avatar.rememberHdDrawablePainter
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.launch

private val LiveCrimson = Color(0xFFFF2D55)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArinLiveScreen(
    connectorState: LiveConnectorState,
    config: LiveConnectorConfig,
    feed: List<LiveFeedEntry>,
    viewers: List<LiveViewerProfile>,
    stats: LiveSessionStats,
    httpServerState: HttpServerState,
    expression: ArinExpression,
    isSpeaking: Boolean,
    mouthOpenness: Float,
    onConnectTikFinity: (String) -> Unit,
    onDisconnectTikFinity: () -> Unit,
    onUpdateConfig: ((LiveConnectorConfig) -> LiveConnectorConfig) -> Unit,
    onSendManualEvent: (LiveEventType, String, String, Int) -> Unit,
    onSpeakText: (String) -> Unit,
    onStopSpeaking: () -> Unit,
    onClearFeed: () -> Unit,
    onBack: () -> Unit,
    latestCoreTrace: ArinCoreTrace? = null,
    voiceStyle: ArinVoiceStyle = ArinVoiceStyle.CERIA,
    activeQuiz: ArinLiveQuiz? = null,
    activeKaraokeLines: List<String> = emptyList(),
    countdownSeconds: Int = 0,
    savedJingles: List<String> = emptyList(),
    onSelectVoiceStyle: (ArinVoiceStyle) -> Unit = {},
    onPerformEntertainment: (ArinEntertainmentOutput) -> Unit = {},
    onComposeJingle: (String) -> Unit = {},
    onComposeLyrics: (String) -> Unit = {},
    onStartQuiz: () -> Unit = {},
    onRevealQuizAnswer: () -> Unit = {},
    onStartCountdown: () -> Unit = {}
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showCoreDetails by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val isWsConnected = connectorState.status == LiveConnectionStatus.CONNECTED
    val isWebhookReady = httpServerState.isRunning
    val badgeColor = when {
        isWsConnected -> LiveCrimson
        isWebhookReady -> StatusGreen
        else -> MaterialTheme.colorScheme.outline
    }
    val badgeText = when {
        isWsConnected -> "LIVE • TIKFINITY"
        isWebhookReady -> "WEBHOOK SIAP"
        else -> "SIAGA"
    }

    val copyText: (String, String) -> Unit = { value, label ->
        clipboard.setText(AnnotatedString(value))
        scope.launch { snackbarHostState.showSnackbar("$label disalin ke clipboard") }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("live_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "AI Arin LIVE",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = badgeColor.copy(alpha = 0.2f),
                                border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.7f))
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = badgeText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor
                                    )
                                }
                            }
                        }
                        Text(
                            text = "TikTok Integration → ARIN CORE → Voice → Avatar → LIVE",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (config.autoSpeakTts) onStopSpeaking()
                            onUpdateConfig { it.copy(autoSpeakTts = !it.autoSpeakTts) }
                        },
                        modifier = Modifier.testTag("live_toggle_tts_button")
                    ) {
                        Icon(
                            imageVector = if (config.autoSpeakTts) {
                                Icons.AutoMirrored.Filled.VolumeUp
                            } else {
                                Icons.AutoMirrored.Filled.VolumeOff
                            },
                            contentDescription = if (config.autoSpeakTts) "Matikan suara otomatis" else "Nyalakan suara otomatis",
                            tint = if (config.autoSpeakTts) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = onClearFeed,
                        modifier = Modifier.testTag("live_clear_feed_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Bersihkan feed LIVE")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
            ) {
                // Stage Hero Card with Animated Avatar AI + Subtitle
                LiveStageHeroCard(
                    connectorState = connectorState,
                    expression = expression,
                    isSpeaking = isSpeaking,
                    mouthOpenness = mouthOpenness,
                    isWsConnected = isWsConnected,
                    isWebhookReady = isWebhookReady,
                    onAvatarTap = {
                        val line = connectorState.activeReplyText.ifBlank {
                            "Halo semuanya! Arin sudah siap nemenin TikTok LIVE kamu lewat TikFinity!"
                        }
                        onSpeakText(line)
                    }
                )

                // Pipeline strip matching user diagram
                LivePipelineStrip(
                    isWsConnected = isWsConnected,
                    isWebhookReady = isWebhookReady,
                    isThinking = connectorState.isProcessingReply,
                    isSpeaking = isSpeaking,
                    ttsEnabled = config.autoSpeakTts
                )

                // Interactive 6-engine ARIN CORE bar (expandable details)
                ArinCoreCompactBar(
                    activeStage = connectorState.activeCoreStage,
                    latestTrace = latestCoreTrace,
                    expanded = showCoreDetails,
                    onToggleExpand = { showCoreDetails = !showCoreDetails }
                )

                // Compact live metrics row (all 5 TikTok LIVE event types)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LiveStatPill("Chat", stats.totalChats, Icons.Default.ChatBubbleOutline, NeonCyan, Modifier.weight(1f))
                    LiveStatPill("Gift", stats.totalGifts, Icons.Default.CardGiftcard, NeonPink, Modifier.weight(1f))
                    LiveStatPill("Follow", stats.totalFollows, Icons.Default.PersonAdd, StatusGreen, Modifier.weight(1f))
                    LiveStatPill("Like", stats.totalLikes, Icons.Default.Favorite, LiveCrimson, Modifier.weight(1f))
                    LiveStatPill("Masuk", stats.totalJoins, Icons.Default.PersonAdd, NeonViolet, Modifier.weight(1f))
                }

                // Tabs
                val tabs = listOf(
                    "Feed (${feed.size})",
                    "Connector",
                    "Penonton (${viewers.size})",
                    "Hiburan"
                )
                PrimaryTabRow(
                    selectedTabIndex = selectedTab,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
                            text = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("live_tab_$idx")
                        )
                    }
                }

                when (selectedTab) {
                    0 -> LiveFeedTab(
                        feed = feed,
                        onSpeakText = onSpeakText,
                        onOpenConnector = { selectedTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                    1 -> LiveConnectorTab(
                        connectorState = connectorState,
                        config = config,
                        httpServerState = httpServerState,
                        onConnect = onConnectTikFinity,
                        onDisconnect = onDisconnectTikFinity,
                        onUpdateConfig = onUpdateConfig,
                        onSendManualEvent = onSendManualEvent,
                        onCopy = copyText,
                        modifier = Modifier.weight(1f)
                    )
                    2 -> LiveViewersTab(
                        viewers = viewers,
                        modifier = Modifier.weight(1f)
                    )
                    else -> ArinEntertainmentTab(
                        voiceStyle = voiceStyle,
                        activeQuiz = activeQuiz,
                        activeLyrics = activeKaraokeLines,
                        countdownSeconds = countdownSeconds,
                        savedJingles = savedJingles,
                        onSelectVoiceStyle = onSelectVoiceStyle,
                        onPerformAction = onPerformEntertainment,
                        onComposeJingle = onComposeJingle,
                        onComposeLyrics = onComposeLyrics,
                        onStartQuiz = onStartQuiz,
                        onRevealQuizAnswer = onRevealQuizAnswer,
                        onStartCountdown = onStartCountdown,
                        onSpeakText = onSpeakText,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LiveStageHeroCard(
    connectorState: LiveConnectorState,
    expression: ArinExpression,
    isSpeaking: Boolean,
    mouthOpenness: Float,
    isWsConnected: Boolean,
    isWebhookReady: Boolean,
    onAvatarTap: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF0A061C)),
        border = BorderStroke(
            width = 1.4.dp,
            brush = Brush.horizontalGradient(
                if (isSpeaking || connectorState.isProcessingReply) {
                    listOf(LiveCrimson, NeonPink, NeonViolet)
                } else {
                    listOf(NeonViolet.copy(alpha = 0.65f), NeonCyan.copy(alpha = 0.55f))
                }
            )
        )
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // HD Cosmic VTuber Studio Backdrop
            Image(
                painter = rememberHdDrawablePainter(R.drawable.img_arin_live_stage_bg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            // Subtle dark scrim to keep subtitle crisp and readable
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                Color(0xFF0A051D).copy(alpha = 0.35f),
                                Color(0xFF0A051D).copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(124.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            Brush.radialGradient(
                                listOf(NeonViolet.copy(alpha = 0.35f), Color(0xFF0E0720))
                            )
                        )
                        .border(
                            width = if (isSpeaking) 2.2.dp else 1.4.dp,
                            color = if (isSpeaking) NeonPink else NeonCyan.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(18.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    ArinAvatarCanvas(
                        expression = expression,
                        isSpeaking = isSpeaking,
                        isListening = isWsConnected || isWebhookReady,
                        isThinking = connectorState.isProcessingReply,
                        mouthOpenness = mouthOpenness,
                        showAuraAndEffects = true,
                        showHeroUpperBody = true,
                        onAvatarTap = onAvatarTap,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val stageStatus = when {
                        connectorState.isProcessingReply -> "Otak Arin menyusun balasan…"
                        isSpeaking -> "Arin sedang berbicara di LIVE"
                        isWsConnected -> "Terhubung ke TikFinity • Siaga"
                        isWebhookReady -> "Webhook aktif • Menunggu event"
                        else -> "Hubungkan TikFinity atau kirim tes"
                    }
                    val moodColor = when (expression) {
                        ArinExpression.SAYANG -> Color(0xFFFF6B9D)
                        ArinExpression.MALU -> Color(0xFFFFB4C8)
                        ArinExpression.SALTING -> Color(0xFFFFB74D)
                        ArinExpression.KAGUM -> Color(0xFFFFD54F)
                        else -> NeonCyan
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = stageStatus,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = when {
                                connectorState.isProcessingReply -> NeonViolet
                                isSpeaking -> NeonPink
                                isWsConnected -> StatusGreen
                                else -> NeonCyan
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = moodColor.copy(alpha = 0.2f),
                            border = BorderStroke(1.dp, moodColor.copy(alpha = 0.7f)),
                            modifier = Modifier.testTag("live_emotion_badge")
                        ) {
                            Text(
                                text = "${expression.badgeEmoji} ${expression.labelId}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = moodColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (connectorState.activeViewerName.isNotBlank()) {
                        Text(
                            text = "Menyapa: ${connectorState.activeViewerName}",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFCBD5E1)
                        )
                    }
                    Text(
                        text = connectorState.activeReplyText.ifBlank {
                            "Balasan suara & avatar Arin akan tampil di sini secara real-time begitu chat, gift, atau follow masuk dari TikTok LIVE."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun LivePipelineStrip(
    isWsConnected: Boolean,
    isWebhookReady: Boolean,
    isThinking: Boolean,
    isSpeaking: Boolean,
    ttsEnabled: Boolean
) {
    val integrationActive = isWsConnected || isWebhookReady
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        PipelineNode("📱 TikTok LIVE", integrationActive, LiveCrimson)
        PipelineArrow()
        PipelineNode("🔗 TikTok Integration", integrationActive, NeonCyan)
        PipelineArrow()
        PipelineNode("🧠 ARIN CORE", isThinking || integrationActive, NeonViolet)
        PipelineArrow()
        PipelineNode("🎙️ ARIN VOICE", isSpeaking || ttsEnabled, StatusGreen)
        PipelineArrow()
        PipelineNode("🎭 ARIN AVATAR", true, NeonPink)
        PipelineArrow()
        PipelineNode("🔴 Tayang di LIVE", isWsConnected || isSpeaking, LiveCrimson)
    }
}

@Composable
private fun ArinCoreCompactBar(
    activeStage: ArinCoreStage?,
    latestTrace: ArinCoreTrace?,
    expanded: Boolean,
    onToggleExpand: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onToggleExpand)
            .testTag("live_arin_core_bar"),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.38f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ArinCoreStage.entries.forEach { stage ->
                        val isHighlighted = activeStage == stage || (activeStage == null && latestTrace != null)
                        val tint = when {
                            activeStage == stage -> NeonPink
                            isHighlighted -> NeonViolet
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (activeStage == stage) {
                                NeonPink.copy(alpha = 0.22f)
                            } else if (isHighlighted) {
                                NeonViolet.copy(alpha = 0.14f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                            }
                        ) {
                            Text(
                                text = "${stage.icon} ${stage.shortLabel}",
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                fontWeight = if (activeStage == stage) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Tutup detail Arin Core" else "Buka detail Arin Core",
                    tint = NeonCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val steps = latestTrace?.steps
                    if (steps.isNullOrEmpty()) {
                        ArinCoreStage.entries.forEach { stage ->
                            Text(
                                text = "${stage.icon} ${stage.title} — siaga",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        steps.forEach { step ->
                            Text(
                                text = "${step.stage.icon} ${step.stage.title}: ${step.detail}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = "🎙️ ARIN VOICE: ${latestTrace.voiceToneSummary}",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusGreen,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "🎭 ARIN AVATAR: ${latestTrace.avatarCue}",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonPink,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PipelineNode(label: String, active: Boolean, color: Color) {
    Surface(
        shape = RoundedCornerShape(99.dp),
        color = if (active) color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        border = BorderStroke(
            width = 1.dp,
            color = if (active) color.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
            color = if (active) color else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun PipelineArrow() {
    Icon(
        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
        modifier = Modifier.size(12.dp)
    )
}

@Composable
private fun LiveStatPill(
    label: String,
    value: Int,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, color.copy(alpha = 0.32f))
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(13.dp))
                Text(
                    text = value.toString(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
