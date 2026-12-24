package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SentimentSatisfiedAlt
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.life.ArinVirtualLifeState
import com.example.life.LifeCareAction
import com.example.life.LocalDayCycle
import com.example.life.PositiveExperience
import com.example.life.VirtualEmotion
import com.example.ui.avatar.ArinAvatarCanvas
import com.example.ui.theme.CrownGold
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonIndigo
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ArinVirtualLifeScreen(
    lifeState: ArinVirtualLifeState,
    isSpeaking: Boolean,
    mouthOpenness: Float,
    isOnline: Boolean,
    isSyncing: Boolean,
    syncStatus: String,
    notice: String?,
    onClearNotice: () -> Unit,
    onPerformCare: (LifeCareAction) -> Unit,
    onUpdateRestSchedule: (Int, Int) -> Unit,
    onSyncNow: () -> Unit,
    onOpenWorld: () -> Unit,
    onAvatarTap: () -> Unit,
    onBack: () -> Unit
) {
    val skyColors = when (lifeState.dayCycle) {
        LocalDayCycle.PAGI -> listOf(Color(0xFF193C6E), Color(0xFF2D6CA2))
        LocalDayCycle.SIANG -> listOf(Color(0xFF124170), Color(0xFF23648F))
        LocalDayCycle.SORE -> listOf(Color(0xFF3A2352), Color(0xFF7B3867))
        LocalDayCycle.MALAM -> listOf(Color(0xFF06091A), Color(0xFF191F46))
    }
    val cycleIcon = if (lifeState.dayCycle == LocalDayCycle.MALAM) Icons.Rounded.NightsStay else Icons.Rounded.WbSunny
    val syncTint = when {
        isSyncing -> NeonCyan
        !isOnline -> MaterialTheme.colorScheme.error
        else -> StatusGreen
    }
    val syncIcon = when {
        isSyncing -> Icons.Rounded.CloudSync
        !isOnline -> Icons.Rounded.CloudOff
        else -> Icons.Rounded.CloudDone
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Kehidupan Virtual Arin",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${lifeState.dayCycle.labelId} • %02d:00 • %s".format(
                                lifeState.localHour,
                                if (lifeState.isRestMode) "Mode Istirahat Virtual" else "Aktif"
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("life_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onSyncNow,
                        enabled = !isSyncing,
                        modifier = Modifier.testTag("life_sync_button")
                    ) {
                        Icon(
                            imageVector = syncIcon,
                            contentDescription = syncStatus,
                            tint = syncTint
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Hero Avatar Card responding live to emotion, energy & local day/night cycle
                item {
                    Card(
                        shape = RoundedCornerShape(24.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f)),
                        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Brush.verticalGradient(skyColors))
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.Black.copy(alpha = 0.28f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(cycleIcon, contentDescription = null, tint = CrownGold, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = "${lifeState.dayCycle.labelId} • %02d:00".format(lifeState.localHour),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (lifeState.isRestMode) NeonViolet.copy(alpha = 0.4f) else StatusGreen.copy(alpha = 0.28f)
                                ) {
                                    Text(
                                        text = if (lifeState.isRestMode) "Istirahat Virtual" else "Kesehatan: ${lifeState.virtualHealthLabel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }

                            ArinAvatarCanvas(
                                expression = lifeState.emotion.avatarExpression,
                                isSpeaking = isSpeaking,
                                isListening = false,
                                isThinking = false,
                                mouthOpenness = mouthOpenness,
                                showAuraAndEffects = true,
                                lifeVitality = lifeState.avatarVitality,
                                isVirtualResting = lifeState.isRestMode,
                                onAvatarTap = onAvatarTap,
                                modifier = Modifier
                                    .size(156.dp)
                                    .testTag("life_avatar_portrait")
                            )

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.Black.copy(alpha = 0.30f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "“${lifeState.lastStatusExpression}”",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontStyle = FontStyle.Italic,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                )
                            }

                            // Reassurance pill
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.Shield, contentDescription = null, tint = StatusGreen, modifier = Modifier.size(14.dp))
                                Text(
                                    text = "Simulasi ini tidak pernah menghambat Arin membantumu.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }
                    }
                }

                // Dismissable notice banner
                item {
                    AnimatedVisibility(visible = !notice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.9f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = notice.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onClearNotice,
                                    modifier = Modifier.testTag("life_notice_dismiss")
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Tutup", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                // Interactive Care Controls
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Rawat & Sapa Arin",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                CareButton(
                                    label = "Makan",
                                    icon = Icons.Rounded.Restaurant,
                                    tint = CrownGold,
                                    tag = "life_care_eat",
                                    onClick = { onPerformCare(LifeCareAction.EAT) }
                                )
                                CareButton(
                                    label = "Minum",
                                    icon = Icons.Rounded.LocalCafe,
                                    tint = NeonCyan,
                                    tag = "life_care_drink",
                                    onClick = { onPerformCare(LifeCareAction.DRINK) }
                                )
                                CareButton(
                                    label = "Istirahat",
                                    icon = Icons.Rounded.Bedtime,
                                    tint = NeonViolet,
                                    tag = "life_care_rest",
                                    onClick = { onPerformCare(LifeCareAction.REST) }
                                )
                                CareButton(
                                    label = "Semangati",
                                    icon = Icons.Rounded.Favorite,
                                    tint = NeonPink,
                                    tag = "life_care_encourage",
                                    onClick = { onPerformCare(LifeCareAction.ENCOURAGE) }
                                )
                            }
                        }
                    }
                }

                // All 9 Internal Needs & Statuses
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Status Internal Arin",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${lifeState.emotion.emoji} Mood: ${lifeState.moodLabel}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeonCyan,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            StatusBarRow("Energi", lifeState.energy, StatusGreen, Icons.Rounded.Bolt)
                            StatusBarRow("Lapar", lifeState.hunger, CrownGold, Icons.Rounded.Restaurant)
                            StatusBarRow("Haus", lifeState.thirst, NeonCyan, Icons.Rounded.WaterDrop)
                            StatusBarRow("Kantuk", lifeState.sleepiness, NeonViolet, Icons.Rounded.Bedtime)
                            StatusBarRow("Semangat", lifeState.motivation, NeonPink, Icons.Rounded.AutoAwesome)
                            StatusBarRow("Tingkat Stres", lifeState.stress, Color(0xFFFB7185), Icons.Rounded.SentimentSatisfiedAlt)
                            StatusBarRow("Kebahagiaan", lifeState.happiness, Color(0xFF4ADE80), Icons.Rounded.Favorite)
                            StatusBarRow(
                                label = "Kesehatan Virtual (${lifeState.virtualHealthLabel})",
                                value = lifeState.virtualHealth,
                                tint = if (lifeState.virtualHealth >= 80) StatusGreen else if (lifeState.virtualHealth >= 55) CrownGold else NeonPink,
                                icon = Icons.Rounded.Shield
                            )
                        }
                    }
                }

                // 7 Virtual Emotions Strip
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Emosi Virtual Saat Ini",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                VirtualEmotion.entries.forEach { emo ->
                                    val active = emo == lifeState.emotion
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (active) NeonViolet.copy(alpha = 0.28f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                        border = if (active) BorderStroke(1.dp, NeonViolet) else null
                                    ) {
                                        Text(
                                            text = "${emo.emoji} ${emo.labelId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                            color = if (active) NeonCyan else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Rest Schedule + Dunia Arin Link + Sync Status
                item {
                    Card(shape = RoundedCornerShape(18.dp)) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Jadwal Istirahat Virtual (Waktu Lokal)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                HourStepper(
                                    label = "Mulai Tidur",
                                    hour = lifeState.restStartHour,
                                    testTagPrefix = "life_rest_start",
                                    onChange = { onUpdateRestSchedule(it, lifeState.restEndHour) }
                                )
                                HourStepper(
                                    label = "Bangun",
                                    hour = lifeState.restEndHour,
                                    testTagPrefix = "life_rest_end",
                                    onChange = { onUpdateRestSchedule(lifeState.restStartHour, it) }
                                )
                            }

                            Surface(
                                onClick = onOpenWorld,
                                shape = RoundedCornerShape(12.dp),
                                color = NeonIndigo.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("life_open_world_link")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(Icons.Rounded.Public, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                                        Column {
                                            Text(
                                                text = "Terhubung ke ${lifeState.linkedWorldName}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = "Hari ${lifeState.linkedWorldDay} • Cuaca ${lifeState.linkedWorldWeather}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Icon(Icons.Rounded.Sync, contentDescription = "Buka Dunia Arin", tint = NeonCyan, modifier = Modifier.size(18.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$syncStatus • v${lifeState.dataVersion}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = syncTint
                                )
                                Button(
                                    onClick = onSyncNow,
                                    enabled = !isSyncing && isOnline,
                                    colors = ButtonDefaults.buttonColors(containerColor = NeonIndigo),
                                    modifier = Modifier.testTag("life_sync_cta")
                                ) {
                                    Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Sinkron")
                                }
                            }
                        }
                    }
                }

                // Positive Experiences Memory Section
                item {
                    Text(
                        text = "Kenangan Percakapan Positif (${lifeState.positiveExperiences.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                if (lifeState.positiveExperiences.isEmpty()) {
                    item {
                        Card(shape = RoundedCornerShape(14.dp)) {
                            Text(
                                text = "Belum ada kenangan positif tercatat. Ucapkan terima kasih atau ngobrol seru dengan Arin untuk menambah koleksinya!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(14.dp)
                            )
                        }
                    }
                } else {
                    items(lifeState.positiveExperiences.reversed(), key = { it.id }) { exp ->
                        PositiveExperienceRow(exp)
                    }
                }
            }
        }
    }
}

@Composable
private fun CareButton(
    label: String,
    icon: ImageVector,
    tint: Color,
    tag: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.testTag(tag)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label)
    }
}

@Composable
private fun StatusBarRow(
    label: String,
    value: Int,
    tint: Color,
    icon: ImageVector
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Text(text = label, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = "${value.coerceIn(0, 100)}%",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = tint
            )
        }
        LinearProgressIndicator(
            progress = { (value / 100f).coerceIn(0f, 1f) },
            color = tint,
            trackColor = tint.copy(alpha = 0.16f),
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun HourStepper(
    label: String,
    hour: Int,
    testTagPrefix: String,
    onChange: (Int) -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(
                onClick = { onChange((hour - 1).mod(24)) },
                modifier = Modifier.testTag("${testTagPrefix}_minus")
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Kurangi $label")
            }
            Text(
                text = "%02d:00".format(hour.mod(24)),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = { onChange((hour + 1).mod(24)) },
                modifier = Modifier.testTag("${testTagPrefix}_plus")
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah $label")
            }
        }
    }
}

@Composable
private fun PositiveExperienceRow(exp: PositiveExperience) {
    val fmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }
    Card(shape = RoundedCornerShape(14.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = exp.emotion.emoji, style = MaterialTheme.typography.titleMedium)
            Column(modifier = Modifier.weight(1f)) {
                Text(text = exp.summary, style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "${exp.emotion.labelId} • ${fmt.format(Date(exp.timestampMs))}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
