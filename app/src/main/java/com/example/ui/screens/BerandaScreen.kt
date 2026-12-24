package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.UserAccountEntity
import com.example.model.ArinClockSnapshot
import com.example.model.ArinExpression
import com.example.ui.avatar.ArinAvatarCanvas
import com.example.ui.theme.CosmicBackground
import com.example.ui.theme.CrownGold
import com.example.ui.theme.NeonBlue
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun BerandaScreen(
    user: UserAccountEntity,
    clock: ArinClockSnapshot,
    expression: ArinExpression,
    isSpeaking: Boolean,
    isListening: Boolean,
    isThinking: Boolean,
    mouthOpenness: Float,
    partialTranscript: String,
    micLevel: Float,
    voiceError: String? = null,
    systemNotice: String? = null,
    memoryCount: Int,
    learnedCount: Int,
    lastArinReply: String?,
    onAvatarTap: () -> Unit,
    onStartVoiceInput: () -> Unit,
    onStopVoiceInput: () -> Unit,
    onClearVoiceError: () -> Unit = {},
    onClearSystemNotice: () -> Unit = {},
    onNavigateChat: () -> Unit,
    onNavigateMemory: () -> Unit,
    onNavigateSettings: () -> Unit,
    onNavigateBrain: () -> Unit,
    onNavigatePlugins: () -> Unit = {},
    onNavigateServerHub: () -> Unit = {},
    onNavigateAlfaStudio: () -> Unit = {},
    onNavigateLive: () -> Unit = {},
    onNavigateFavorites: () -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var showMenu by remember { mutableStateOf(false) }
    var showMicPermissionDialog by remember { mutableStateOf(false) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            onStartVoiceInput()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Izin mikrofon ditolak. Aktifkan izin mic di Pengaturan atau gunakan ketik Chat.")
            }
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

    val hasActiveVoiceLoop = isSpeaking || isListening || isThinking
    val eqPhase: Float
    val micPulse: Float
    if (hasActiveVoiceLoop) {
        val infiniteTransition = rememberInfiniteTransition(label = "beranda_anim")
        eqPhase = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 6.28318f,
            animationSpec = infiniteRepeatable(
                animation = tween(1100, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "eq_phase"
        ).value
        micPulse = infiniteTransition.animateFloat(
            initialValue = 0.92f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(1200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "mic_pulse"
        ).value
    } else {
        eqPhase = 0f
        micPulse = 1.0f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF070B1E),
                        Color(0xFF0D1136),
                        Color(0xFF090822)
                    )
                )
            )
    ) {
        // Cosmic ambient glows & floating hearts/stars background
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(NeonCyan.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(size.width * 0.28f, size.height * 0.25f),
                    radius = size.width * 0.6f
                ),
                radius = size.width * 0.6f,
                center = Offset(size.width * 0.28f, size.height * 0.25f)
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(NeonViolet.copy(alpha = 0.18f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.42f),
                    radius = size.width * 0.55f
                ),
                radius = size.width * 0.55f,
                center = Offset(size.width * 0.85f, size.height * 0.42f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. Top Header Bar: Hamburger Menu (left) + AI Arin Crown Branding (right)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF0F173D).copy(alpha = 0.85f),
                            border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(NeonCyan, NeonViolet))),
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_menu_button")
                                .clickable { showMenu = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Menu,
                                    contentDescription = "Menu Utama",
                                    tint = Color.White
                                )
                            }
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Chat dengan Arin") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Chat, null) },
                                onClick = { showMenu = false; onNavigateChat() }
                            )
                            DropdownMenuItem(
                                text = { Text("Memori & Pengetahuan") },
                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.MenuBook, null) },
                                onClick = { showMenu = false; onNavigateMemory() }
                            )
                            DropdownMenuItem(
                                text = { Text("Otak AI (171+ Modul & Drama Film)") },
                                leadingIcon = { Icon(Icons.Default.Psychology, null) },
                                onClick = { showMenu = false; onNavigateBrain() }
                            )
                            DropdownMenuItem(
                                text = { Text("Plugin Engine (8 Alat & Tugas)") },
                                leadingIcon = { Icon(Icons.Default.Extension, null) },
                                onClick = { showMenu = false; onNavigatePlugins() }
                            )
                            DropdownMenuItem(
                                text = { Text("Arin Server Hub (100 GB)") },
                                leadingIcon = { Icon(Icons.Default.Dns, null) },
                                onClick = { showMenu = false; onNavigateServerHub() }
                            )
                            DropdownMenuItem(
                                text = { Text("AI Arin LIVE (TikFinity)") },
                                leadingIcon = { Icon(Icons.Default.LiveTv, null) },
                                onClick = { showMenu = false; onNavigateLive() }
                            )
                            DropdownMenuItem(
                                text = { Text("Alfa.Studio Developer") },
                                leadingIcon = { Icon(Icons.Default.DeveloperBoard, null) },
                                onClick = { showMenu = false; onNavigateAlfaStudio() }
                            )
                            DropdownMenuItem(
                                text = { Text("Jawaban Favorit") },
                                leadingIcon = { Icon(Icons.Default.Star, null) },
                                onClick = { showMenu = false; onNavigateFavorites() }
                            )
                            DropdownMenuItem(
                                text = { Text("Pengaturan") },
                                leadingIcon = { Icon(Icons.Default.Settings, null) },
                                onClick = { showMenu = false; onNavigateSettings() }
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Ai Arin",
                                style = MaterialTheme.typography.displaySmall.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontStyle = FontStyle.Italic,
                                    fontSize = 30.sp
                                ),
                                color = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(text = "👑", fontSize = 22.sp)
                        }
                        Text(
                            text = "Asisten Pribadi Pintar 💜  •  ${clock.formattedTime}",
                            style = MaterialTheme.typography.labelLarge.copy(fontStyle = FontStyle.Italic),
                            color = Color(0xFFE9D5FF)
                        )
                    }
                }

                // 2. Hero Section: Left Anime Arin + Right Speech Bubble, Status Arin, Memori Aktif
                Box(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top
                    ) {
                        // Left: Hero Anime Character Arin
                        Box(
                            modifier = Modifier
                                .weight(0.50f)
                                .height(276.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            ArinAvatarCanvas(
                                expression = expression,
                                isSpeaking = isSpeaking,
                                isListening = isListening,
                                isThinking = isThinking,
                                mouthOpenness = mouthOpenness,
                                showAuraAndEffects = true,
                                showHeroUpperBody = true,
                                onAvatarTap = onAvatarTap,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .testTag("home_hero_arin_avatar")
                            )
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        // Right: Speech Bubble + Status Arin Card + Memori Aktif Card
                        Column(
                            modifier = Modifier.weight(0.50f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Speech Bubble
                            Surface(
                                shape = RoundedCornerShape(
                                    topStart = 20.dp,
                                    topEnd = 20.dp,
                                    bottomEnd = 20.dp,
                                    bottomStart = 6.dp
                                ),
                                color = Color(0xFF151C44).copy(alpha = 0.88f),
                                border = BorderStroke(1.2.dp, Brush.linearGradient(listOf(NeonCyan, NeonViolet)))
                            ) {
                                Text(
                                    text = if (!lastArinReply.isNullOrBlank()) {
                                        lastArinReply.take(78) + if (lastArinReply.length > 78) "…" else ""
                                    } else {
                                        "Halo, aku Arin 💕\nAda yang bisa aku bantu? 😊"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }

                            // Status Arin Card
                            NeonGlassCard(
                                borderColors = listOf(NeonCyan, NeonBlue),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Status Arin",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(12.dp)
                                                .clip(CircleShape)
                                                .background(StatusGreen)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Online",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFA7F3D0)
                                        )
                                    }
                                    Text(
                                        text = "Versi : Arin V8.0 Super 🚀",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFFE2E8F0)
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "MCI • Otak Lokal + AI Online",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonCyan,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }

                            // Memori Aktif Card
                            NeonGlassCard(
                                borderColors = listOf(NeonViolet, NeonBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onNavigateMemory() }
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Default.Psychology,
                                            contentDescription = null,
                                            tint = Color(0xFFD8B4FE),
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Column {
                                            Text(
                                                text = "Memori Aktif",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color(0xFFE9D5FF)
                                            )
                                            Text(
                                                text = "${memoryCount + learnedCount} Data",
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = "Belajar • Mengingat • Berkembang",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    // 3. Floating Voice Equalizer Pill overlapping bottom of Hero
                    Surface(
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0xFF0E163B).copy(alpha = 0.92f),
                        border = BorderStroke(1.3.dp, Brush.horizontalGradient(listOf(NeonCyan, NeonViolet))),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.94f)
                            .padding(top = 8.dp)
                            .clickable {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (isListening) {
                                    onStopVoiceInput()
                                } else if (granted) {
                                    onStartVoiceInput()
                                } else {
                                    showMicPermissionDialog = true
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Equalizer bars
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                for (i in 0 until 9) {
                                    val barRatio = if (isListening || isSpeaking) {
                                        (0.35f + 0.65f * abs(sin(eqPhase + i * 0.65f)) * (0.5f + micLevel * 0.5f))
                                    } else {
                                        0.25f + (i % 3) * 0.18f
                                    }
                                    Box(
                                        modifier = Modifier
                                            .width(4.dp)
                                            .fillMaxHeight(barRatio.coerceIn(0.2f, 1f))
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(NeonCyan)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        isListening && partialTranscript.isNotBlank() -> "\"$partialTranscript\""
                                        isListening -> "Mendengarkan suara kamu..."
                                        isSpeaking -> "Arin sedang berbicara..."
                                        else -> "Siap mendengarkan suaramu"
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isListening) "Mic ON terus • Ketuk lagi untuk matikan"
                                    else "Ketuk 1x untuk Mic ON terus • ${clock.dayOfWeek}, ${clock.formattedDate}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (isListening) {
                                IconButton(
                                    onClick = onStopVoiceInput
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Matikan Mic",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // 4. Action Grid Row 1: Chat | Memori | Pengaturan
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BerandaMenuTile(
                        title = "Chat",
                        subtitle = "Mulai ngobrol dengan Arin",
                        icon = Icons.AutoMirrored.Filled.Chat,
                        iconTint = NeonCyan,
                        borderColors = listOf(NeonCyan, NeonViolet),
                        onClick = onNavigateChat,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_tile_chat")
                    )
                    BerandaMenuTile(
                        title = "Memori",
                        subtitle = "Lihat & edit pengetahuan",
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        iconTint = Color(0xFF60A5FA),
                        borderColors = listOf(NeonBlue, NeonCyan),
                        onClick = onNavigateMemory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_tile_memory")
                    )
                    BerandaMenuTile(
                        title = "Pengaturan",
                        subtitle = "Tema, API & Fitur lainnya",
                        icon = Icons.Default.Settings,
                        iconTint = Color(0xFFC084FC),
                        borderColors = listOf(NeonViolet, NeonBlue),
                        onClick = onNavigateSettings,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_tile_settings")
                    )
                }

                // 5. Action Grid Row 2: Otak AI | Giant Center Mic Orb | Favorit
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    BerandaMenuTile(
                        title = "Otak AI",
                        subtitle = "Logika & Analisis Super Cerdas",
                        icon = Icons.Default.Psychology,
                        iconTint = Color(0xFFD8B4FE),
                        borderColors = listOf(NeonViolet, NeonCyan),
                        onClick = onNavigateBrain,
                        verticalLayout = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(128.dp)
                            .testTag("home_tile_brain")
                    )

                    // Center Giant Glowing Mic Orb
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size((102 * if (isListening) micPulse else 1f).dp)
                                .clickable {
                                    if (isListening) {
                                        onStopVoiceInput()
                                    } else {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.RECORD_AUDIO
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) {
                                            onStartVoiceInput()
                                        } else {
                                            showMicPermissionDialog = true
                                        }
                                    }
                                }
                                .testTag("home_center_mic_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val r = size.minDimension / 2f
                                val c = Offset(size.width / 2f, size.height / 2f)
                                // Outer soundwave arcs
                                drawArc(
                                    color = NeonCyan.copy(alpha = 0.55f),
                                    startAngle = 140f,
                                    sweepAngle = 80f,
                                    useCenter = false,
                                    style = Stroke(width = 3f)
                                )
                                drawArc(
                                    color = NeonCyan.copy(alpha = 0.55f),
                                    startAngle = -40f,
                                    sweepAngle = 80f,
                                    useCenter = false,
                                    style = Stroke(width = 3f)
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(
                                            if (isListening) NeonViolet else NeonBlue,
                                            Color(0xFF1E1B4B)
                                        )
                                    ),
                                    radius = r * 0.80f,
                                    center = c
                                )
                                drawCircle(
                                    brush = Brush.linearGradient(listOf(NeonCyan, NeonViolet)),
                                    radius = r * 0.82f,
                                    center = c,
                                    style = Stroke(width = 6f)
                                )
                            }
                            Icon(
                                imageVector = if (isListening) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = stringResource(R.string.cd_mic_button),
                                tint = Color.White,
                                modifier = Modifier.size(40.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF0F173D).copy(alpha = 0.85f),
                            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
                        ) {
                            Text(
                                text = if (isListening) "Mic ON • Ketuk Off" else if (isSpeaking) "Berbicara..." else "Mic ON",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                        }
                    }

                    BerandaMenuTile(
                        title = "Favorit",
                        subtitle = "Simpan jawaban favorit kamu",
                        icon = Icons.Default.Star,
                        iconTint = Color(0xFFC4B5FD),
                        borderColors = listOf(NeonViolet, NeonCyan),
                        onClick = onNavigateFavorites,
                        verticalLayout = true,
                        modifier = Modifier
                            .weight(1f)
                            .height(128.dp)
                            .testTag("home_tile_favorites")
                    )
                }
            }

            // 6. Bottom Bar: Beranda | "Arin Selalu di Sisi Kamu" | Keluar
            Row(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1D4ED8).copy(alpha = 0.88f),
                    border = BorderStroke(1.5.dp, NeonCyan),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("bottom_beranda_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Home, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Beranda", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }

                Text(
                    text = "💜 Arin Selalu di Sisi Kamu 💜",
                    style = MaterialTheme.typography.labelMedium.copy(fontStyle = FontStyle.Italic),
                    color = Color(0xFFE9D5FF),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF1E1B4B).copy(alpha = 0.90f),
                    border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(NeonViolet, NeonCyan))),
                    modifier = Modifier
                        .height(48.dp)
                        .clickable { onSignOut() }
                        .testTag("bottom_keluar_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Keluar", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 68.dp)
        )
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
                    }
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
}

@Composable
private fun NeonGlassCard(
    borderColors: List<Color>,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF12183E).copy(alpha = 0.82f),
        border = BorderStroke(1.3.dp, Brush.linearGradient(borderColors)),
        modifier = modifier
    ) {
        content()
    }
}

@Composable
private fun BerandaMenuTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    borderColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    verticalLayout: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF151C47).copy(alpha = 0.85f),
        border = BorderStroke(1.4.dp, Brush.linearGradient(borderColors)),
        modifier = modifier
            .shadow(4.dp, RoundedCornerShape(20.dp))
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
    ) {
        if (verticalLayout) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(32.dp))
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(28.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color(0xFFCBD5E1),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
