package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.ChatMessageEntity
import com.example.model.ArinExpression
import com.example.model.MessageSender
import com.example.server.LocalPerformanceProfile
import com.example.ui.avatar.ArinAvatarCanvas
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.launch

@Composable
fun ArinVoiceTalkScreen(
    expression: ArinExpression,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    mouthOpenness: Float,
    partialTranscript: String,
    micLevel: Float,
    voiceError: String?,
    systemNotice: String?,
    messages: List<ChatMessageEntity>,
    onSendMessage: (String) -> Unit,
    onSelectExpression: (ArinExpression) -> Unit,
    onAvatarTap: () -> Unit,
    onSpeakMessage: (ChatMessageEntity) -> Unit,
    onStopSpeaking: () -> Unit,
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onClearVoiceError: () -> Unit,
    onClearSystemNotice: () -> Unit,
    onBack: () -> Unit,
    lifeVitality: Float = 1f,
    isVirtualResting: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val perf = LocalPerformanceProfile.current
    val snackbarHostState = remember { SnackbarHostState() }

    var showEmotionStrip by remember { mutableStateOf(false) }
    var showKeyboardInput by remember { mutableStateOf(false) }
    var captionExpanded by remember { mutableStateOf(false) }
    var draftText by remember { mutableStateOf("") }
    var showMicPermissionDialog by remember { mutableStateOf(false) }

    val latestArinMessage = remember(messages) {
        messages.lastOrNull { it.sender == MessageSender.ARIN.name }
    }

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

    fun toggleMic() {
        if (isListening) {
            onStopVoiceInput()
        } else {
            if (isSpeaking) onStopSpeaking()
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) onStartVoiceInput() else showMicPermissionDialog = true
        }
    }

    fun sendDraft() {
        val trimmed = draftText.trim()
        if (trimmed.isNotEmpty()) {
            onSendMessage(trimmed)
            draftText = ""
            showKeyboardInput = false
            captionExpanded = false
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

    val activeAccent = when {
        isListening -> NeonCyan
        isSpeaking -> NeonPink
        isThinking -> NeonViolet
        else -> NeonPink.copy(alpha = 0.85f)
    }

    val statusLabel = when {
        isListening -> "Mendengarkan…"
        isThinking -> "Berpikir…"
        isSpeaking -> "Berbicara…"
        else -> "${expression.badgeEmoji} ${expression.labelId}"
    }

    val runPulse = !perf.isUltraLight && (isListening || isSpeaking || isThinking)
    val pulseScale: Float = if (runPulse) {
        val transition = rememberInfiniteTransition(label = "voice_talk_pulse")
        transition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.12f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mic_pulse_scale"
        ).value
    } else {
        1.0f
    }

    val animatedLevel by animateFloatAsState(
        targetValue = when {
            isListening -> micLevel.coerceIn(0f, 1f)
            isSpeaking -> mouthOpenness.coerceIn(0f, 1f)
            else -> 0f
        },
        animationSpec = spring(stiffness = 140f, dampingRatio = 0.82f),
        label = "voice_level"
    )
    val animatedAuraAlpha by animateFloatAsState(
        targetValue = if (isListening || isSpeaking) 0.26f else if (isThinking) 0.20f else 0.14f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "aura_alpha"
    )

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        containerColor = Color(0xFF080316)
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF0A041C),
                            Color(0xFF150830),
                            Color(0xFF090318)
                        )
                    )
                )
        ) {
            // Subtle reactive cosmic aura behind Arin's face
            Canvas(modifier = Modifier.fillMaxSize()) {
                val auraCenter = Offset(size.width * 0.5f, size.height * 0.40f)
                val baseRadius = size.minDimension * (0.58f + animatedLevel * 0.16f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeAccent.copy(alpha = animatedAuraAlpha),
                            NeonViolet.copy(alpha = 0.08f),
                            Color.Transparent
                        ),
                        center = auraCenter,
                        radius = baseRadius
                    ),
                    radius = baseRadius,
                    center = auraCenter
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top floating overlay bar
                Row(
                    modifier = Modifier
                        .widthIn(max = 720.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF1E0D3D).copy(alpha = 0.78f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("voice_talk_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = Color.White
                            )
                        }
                    }

                    // Live status & emotion pill
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = Color(0xFF1E0D3D).copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.65f)),
                        modifier = Modifier.clickable { showEmotionStrip = !showEmotionStrip }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            isListening -> NeonCyan
                                            isSpeaking -> NeonPink
                                            isThinking -> NeonViolet
                                            else -> StatusGreen
                                        }
                                    )
                            )
                            Text(
                                text = "Arin • $statusLabel",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = if (showEmotionStrip) {
                            NeonViolet.copy(alpha = 0.42f)
                        } else {
                            Color(0xFF1E0D3D).copy(alpha = 0.78f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (showEmotionStrip) NeonPink.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.14f)
                        )
                    ) {
                        IconButton(
                            onClick = { showEmotionStrip = !showEmotionStrip },
                            modifier = Modifier.testTag("voice_talk_emotion_toggle_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mood,
                                contentDescription = "Pilih Ekspresi Wajah Arin",
                                tint = if (showEmotionStrip) NeonPink else Color.White
                            )
                        }
                    }
                }

                // Collapsible 15-emotion strip
                AnimatedVisibility(
                    visible = showEmotionStrip,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
                ) {
                    LazyRow(
                        modifier = Modifier
                            .widthIn(max = 720.dp)
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(ArinExpression.entries, key = { it.name }) { expr ->
                            val selected = expr == expression
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectExpression(expr) },
                                label = {
                                    Text(
                                        text = "${expr.badgeEmoji} ${expr.labelId}",
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = Color(0xFF1C0C38).copy(alpha = 0.85f),
                                    labelColor = Color(0xFFE9D5FF),
                                    selectedContainerColor = NeonViolet.copy(alpha = 0.55f),
                                    selectedLabelColor = Color.White
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = Color.White.copy(alpha = 0.18f),
                                    selectedBorderColor = NeonPink
                                ),
                                modifier = Modifier.testTag("voice_talk_expr_${expr.name.lowercase()}")
                            )
                        }
                    }
                }

                // MAIN HERO: Arin's Living Speaking Face filling available vertical space
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    val containerRatio = if (maxHeight.value > 0f) maxWidth / maxHeight else 1f
                    val avatarModifier = if (containerRatio > 0.75f) {
                        Modifier
                            .fillMaxHeight()
                            .aspectRatio(0.75f)
                    } else {
                        Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.75f)
                    }

                    Box(
                        modifier = avatarModifier,
                        contentAlignment = Alignment.Center
                    ) {
                        // Outer reactive ring around Arin's portrait
                        if (isListening || isSpeaking || isThinking) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scale(1.015f + animatedLevel * 0.035f)
                                    .clip(RoundedCornerShape(30.dp))
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                activeAccent.copy(alpha = 0.24f)
                                            )
                                        )
                                    )
                            )
                        }

                        ArinAvatarCanvas(
                            expression = expression,
                            isSpeaking = isSpeaking,
                            isListening = isListening,
                            isThinking = isThinking,
                            mouthOpenness = mouthOpenness,
                            showAuraAndEffects = true,
                            showHeroUpperBody = true,
                            lifeVitality = lifeVitality,
                            isVirtualResting = isVirtualResting,
                            onAvatarTap = onAvatarTap,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("voice_talk_arin_face")
                        )

                        // Minimal floating voice wave indicator at bottom edge of portrait
                        if (isListening || isSpeaking) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = Color(0xFF0E0524).copy(alpha = 0.78f),
                                border = BorderStroke(1.dp, activeAccent.copy(alpha = 0.65f)),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.GraphicEq,
                                        contentDescription = null,
                                        tint = activeAccent,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isListening) "Suara kamu terdeteksi" else "Arin sedang bicara",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }

                // Subtle floating live caption card (never covers Arin's face)
                val captionText = when {
                    isListening -> if (partialTranscript.isNotBlank()) {
                        "\"$partialTranscript\""
                    } else {
                        "Silakan bicara, Arin mendengarkan…"
                    }
                    isThinking -> "Arin sedang menyiapkan jawaban…"
                    latestArinMessage != null -> latestArinMessage.text
                    else -> "Tekan tombol mikrofon di bawah untuk langsung bicara dengan Arin."
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF160832).copy(alpha = 0.86f),
                    border = BorderStroke(
                        1.dp,
                        when {
                            isListening -> NeonCyan.copy(alpha = 0.55f)
                            isSpeaking -> NeonPink.copy(alpha = 0.55f)
                            else -> Color.White.copy(alpha = 0.14f)
                        }
                    ),
                    modifier = Modifier
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable(enabled = !isListening && !isThinking && latestArinMessage != null) {
                            captionExpanded = !captionExpanded
                        }
                        .testTag("voice_talk_caption_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isThinking) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = NeonViolet
                            )
                        }
                        Text(
                            text = captionText,
                            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                            color = when {
                                isListening -> Color(0xFFCFFAFE)
                                isThinking -> Color(0xFFE9D5FF)
                                else -> Color.White.copy(alpha = 0.94f)
                            },
                            textAlign = if (latestArinMessage == null && !isListening) TextAlign.Center else TextAlign.Start,
                            maxLines = if (captionExpanded) 12 else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (latestArinMessage != null && !isListening && !isThinking) {
                            IconButton(
                                onClick = {
                                    if (isSpeaking) onStopSpeaking() else onSpeakMessage(latestArinMessage)
                                },
                                modifier = Modifier.testTag("voice_talk_caption_tts_button")
                            ) {
                                Icon(
                                    imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = if (isSpeaking) "Hentikan suara Arin" else "Putar ulang suara Arin",
                                    tint = if (isSpeaking) NeonPink else Color(0xFFE9D5FF)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                    }
                }

                // Optional inline keyboard input pill
                AnimatedVisibility(
                    visible = showKeyboardInput,
                    enter = fadeIn(tween(180)) + expandVertically(tween(200)),
                    exit = fadeOut(tween(140)) + shrinkVertically(tween(180))
                ) {
                    Row(
                        modifier = Modifier
                            .widthIn(max = 640.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draftText,
                            onValueChange = { draftText = it },
                            placeholder = {
                                Text(
                                    text = "Ketik pesan untuk Arin…",
                                    color = Color(0xFFBBAAD8)
                                )
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(26.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = NeonPink,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.24f),
                                focusedContainerColor = Color(0xFF1A0A3A).copy(alpha = 0.92f),
                                unfocusedContainerColor = Color(0xFF1A0A3A).copy(alpha = 0.85f),
                                cursorColor = NeonPink
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendDraft() }),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("voice_talk_text_input")
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (draftText.isNotBlank()) NeonPink else Color(0xFF2B1650)
                        ) {
                            IconButton(
                                onClick = ::sendDraft,
                                enabled = draftText.isNotBlank(),
                                modifier = Modifier.testTag("voice_talk_send_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Kirim pesan",
                                    tint = Color.White
                                )
                            }
                        }
                    }
                }

                // Bottom Voice Call Controls
                Row(
                    modifier = Modifier
                        .widthIn(max = 420.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    // Left: Replay / Stop TTS button
                    Surface(
                        shape = CircleShape,
                        color = if (isSpeaking) {
                            NeonPink.copy(alpha = 0.28f)
                        } else {
                            Color(0xFF1E0D3D).copy(alpha = 0.9f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSpeaking) NeonPink else Color.White.copy(alpha = 0.18f)
                        )
                    ) {
                        IconButton(
                            onClick = {
                                if (isSpeaking) {
                                    onStopSpeaking()
                                } else if (latestArinMessage != null) {
                                    onSpeakMessage(latestArinMessage)
                                } else {
                                    onAvatarTap()
                                }
                            },
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("voice_talk_tts_button")
                        ) {
                            Icon(
                                imageVector = if (isSpeaking) Icons.Default.Stop else Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Hentikan suara" else "Dengarkan ulang",
                                tint = if (isSpeaking) NeonPink else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }

                    // Center: Large Glowing Mic / Bicara Langsung Button
                    Box(contentAlignment = Alignment.Center) {
                        if (isListening || isSpeaking) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .scale(pulseScale + animatedLevel * 0.1f)
                                    .clip(CircleShape)
                                    .background(activeAccent.copy(alpha = 0.24f))
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = Color.Transparent,
                            border = BorderStroke(
                                width = if (isListening) 2.5.dp else 1.8.dp,
                                color = Color.White.copy(alpha = 0.72f)
                            ),
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        colors = when {
                                            isListening -> listOf(NeonCyan, Color(0xFF2563EB))
                                            isSpeaking -> listOf(NeonPink, NeonViolet)
                                            else -> listOf(NeonViolet, NeonPink)
                                        }
                                    )
                                )
                                .clickable { toggleMic() }
                                .testTag("voice_talk_mic_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isListening) Icons.Default.Stop else Icons.Default.Mic,
                                    contentDescription = if (isListening) "Berhenti mendengarkan dan kirim" else "Mulai bicara dengan Arin",
                                    tint = Color.White,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }

                    // Right: Keyboard toggle button
                    Surface(
                        shape = CircleShape,
                        color = if (showKeyboardInput) {
                            NeonViolet.copy(alpha = 0.42f)
                        } else {
                            Color(0xFF1E0D3D).copy(alpha = 0.9f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (showKeyboardInput) NeonPink else Color.White.copy(alpha = 0.18f)
                        )
                    ) {
                        IconButton(
                            onClick = { showKeyboardInput = !showKeyboardInput },
                            modifier = Modifier
                                .size(54.dp)
                                .testTag("voice_talk_keyboard_button")
                        ) {
                            Icon(
                                imageVector = if (showKeyboardInput) Icons.Default.Close else Icons.Default.Keyboard,
                                contentDescription = if (showKeyboardInput) "Tutup papan ketik" else "Ketik pesan",
                                tint = if (showKeyboardInput) NeonPink else Color.White,
                                modifier = Modifier.size(24.dp)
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
            title = { Text("Izin Mikrofon untuk Bicara Langsung") },
            text = {
                Text(
                    "Ai Arin membutuhkan izin mikrofon agar bisa mendengar suaramu langsung dan menjawab dengan ekspresi wajah serta suara secara real-time."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showMicPermissionDialog = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                ) {
                    Text("Izinkan")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMicPermissionDialog = false }) {
                    Text("Nanti")
                }
            }
        )
    }
}
