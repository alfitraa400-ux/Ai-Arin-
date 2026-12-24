package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WbCloudy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.ui.theme.CrownGold
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonIndigo
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen
import com.example.world.ArinWorldState
import com.example.world.LocationType
import com.example.world.QuestStatus
import com.example.world.WorldBackupMeta
import com.example.world.WorldEventRecord
import com.example.world.WorldLocation
import com.example.world.WorldNpc
import com.example.world.WorldSeason
import com.example.world.WorldStoryQuest
import com.example.world.WorldTimeOfDay
import com.example.world.WorldWeather
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DuniaArinScreen(
    worldState: ArinWorldState?,
    isLoading: Boolean,
    isGeneratingAi: Boolean,
    isSyncing: Boolean,
    isOnline: Boolean,
    hasPendingUpload: Boolean,
    syncStatusLabel: String,
    worldNotice: String?,
    lastSyncedAtMs: Long,
    localBackups: List<WorldBackupMeta>,
    cloudBackups: List<WorldBackupMeta>,
    onClearNotice: () -> Unit,
    onAdvanceTime: (Int) -> Unit,
    onFoundNewLocation: () -> Unit,
    onGenerateAiQuest: () -> Unit,
    onAskAiDirector: () -> Unit,
    onCompleteQuest: (String) -> Unit,
    onSyncNow: () -> Unit,
    onCreateBackupNow: () -> Unit,
    onRefreshBackups: () -> Unit,
    onRestoreLocalBackup: (String) -> Unit,
    onRestoreCloudBackup: (String) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var showBackupDialog by remember { mutableStateOf(false) }

    val tabs = listOf("Peta", "Penduduk", "Ekonomi", "Misi", "Memori")

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = worldState?.worldName ?: "Dunia Arin",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (worldState != null) {
                            Text(
                                text = "Th ${worldState.year} • Hari ${worldState.worldDay} • %02d:00 (%s)".format(
                                    worldState.hourOfDay,
                                    worldState.timeOfDay.labelId
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("world_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Kembali"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            onRefreshBackups()
                            showBackupDialog = true
                        },
                        modifier = Modifier.testTag("world_backup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Backup,
                            contentDescription = "Backup dan Sinkronisasi",
                            tint = if (hasPendingUpload) CrownGold else NeonCyan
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
            if (isLoading || worldState == null) {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = NeonCyan)
                    Text(
                        text = syncStatusLabel,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                ) {
                    // Compact live status strip (season, weather, sync pill)
                    WorldStatusStrip(
                        state = worldState,
                        isOnline = isOnline,
                        isSyncing = isSyncing,
                        hasPendingUpload = hasPendingUpload,
                        syncStatusLabel = syncStatusLabel,
                        onOpenBackupSheet = {
                            onRefreshBackups()
                            showBackupDialog = true
                        }
                    )

                    // Dismissable notice banner (catch-up, recovery, conflicts, AI errors)
                    AnimatedVisibility(visible = !worldNotice.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = worldNotice.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onClearNotice,
                                    modifier = Modifier.testTag("world_notice_dismiss")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Tutup notifikasi",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    ScrollableTabRow(
                        selectedTabIndex = selectedTab,
                        edgePadding = 12.dp,
                        containerColor = Color.Transparent,
                        contentColor = NeonCyan
                    ) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                modifier = Modifier.testTag("world_tab_$idx"),
                                text = {
                                    Text(
                                        text = title,
                                        fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                                    )
                                }
                            )
                        }
                    }

                    when (selectedTab) {
                        0 -> WorldMapTab(
                            state = worldState,
                            isGeneratingAi = isGeneratingAi,
                            onAdvanceTime = onAdvanceTime,
                            onFoundNewLocation = onFoundNewLocation,
                            onGenerateAiQuest = onGenerateAiQuest,
                            onAskAiDirector = onAskAiDirector
                        )
                        1 -> WorldNpcsTab(state = worldState)
                        2 -> WorldEconomyTab(
                            state = worldState,
                            isGeneratingAi = isGeneratingAi,
                            onAskAiDirector = onAskAiDirector
                        )
                        3 -> WorldQuestsTab(
                            state = worldState,
                            isGeneratingAi = isGeneratingAi,
                            onCompleteQuest = onCompleteQuest,
                            onGenerateAiQuest = onGenerateAiQuest
                        )
                        4 -> WorldMemoryTab(state = worldState)
                    }
                }
            }
        }
    }

    if (showBackupDialog && worldState != null) {
        WorldBackupDialog(
            worldState = worldState,
            isOnline = isOnline,
            isSyncing = isSyncing,
            hasPendingUpload = hasPendingUpload,
            syncStatusLabel = syncStatusLabel,
            lastSyncedAtMs = lastSyncedAtMs,
            localBackups = localBackups,
            cloudBackups = cloudBackups,
            onSyncNow = onSyncNow,
            onCreateBackupNow = onCreateBackupNow,
            onRestoreLocalBackup = { id ->
                showBackupDialog = false
                onRestoreLocalBackup(id)
            },
            onRestoreCloudBackup = { id ->
                showBackupDialog = false
                onRestoreCloudBackup(id)
            },
            onDismiss = { showBackupDialog = false }
        )
    }
}

@Composable
private fun WorldStatusStrip(
    state: ArinWorldState,
    isOnline: Boolean,
    isSyncing: Boolean,
    hasPendingUpload: Boolean,
    syncStatusLabel: String,
    onOpenBackupSheet: () -> Unit
) {
    val weatherIcon = when (state.weather) {
        WorldWeather.CERAH -> if (state.timeOfDay == WorldTimeOfDay.MALAM) Icons.Rounded.NightsStay else Icons.Rounded.WbSunny
        WorldWeather.BERAWAN, WorldWeather.KABUT -> Icons.Rounded.WbCloudy
        WorldWeather.HUJAN, WorldWeather.BADAI -> Icons.Rounded.WaterDrop
    }
    val syncTint = when {
        isSyncing -> NeonCyan
        !isOnline -> MaterialTheme.colorScheme.error
        hasPendingUpload -> CrownGold
        else -> StatusGreen
    }
    val syncIcon = when {
        isSyncing -> Icons.Rounded.CloudSync
        !isOnline -> Icons.Rounded.CloudOff
        hasPendingUpload -> Icons.Rounded.Sync
        else -> Icons.Rounded.CloudDone
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.weight(1f)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = weatherIcon,
                    contentDescription = state.weather.labelId,
                    tint = if (state.weather == WorldWeather.CERAH) CrownGold else NeonCyan,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "${state.season.labelId} • ${state.weather.labelId}",
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            onClick = onOpenBackupSheet,
            shape = RoundedCornerShape(10.dp),
            color = syncTint.copy(alpha = 0.14f),
            modifier = Modifier.testTag("world_sync_pill")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = syncIcon,
                    contentDescription = syncStatusLabel,
                    tint = syncTint,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isSyncing) "Sync…" else if (!isOnline) "Offline" else if (hasPendingUpload) "Pending" else "v${state.dataVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = syncTint,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorldMapTab(
    state: ArinWorldState,
    isGeneratingAi: Boolean,
    onAdvanceTime: (Int) -> Unit,
    onFoundNewLocation: () -> Unit,
    onGenerateAiQuest: () -> Unit,
    onAskAiDirector: () -> Unit
) {
    var selectedLocId by remember(state.ownerUid) {
        mutableStateOf(state.locations.firstOrNull()?.id)
    }
    LaunchedEffect(state.locations) {
        if (selectedLocId == null || state.locations.none { it.id == selectedLocId }) {
            selectedLocId = state.locations.firstOrNull()?.id
        }
    }
    val selectedLoc = state.locations.firstOrNull { it.id == selectedLocId }
    val residentsHere = remember(state.npcs, selectedLoc?.id) {
        state.aliveNpcs.filter { it.homeLocationId == selectedLoc?.id }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Interactive Canvas Map
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Map,
                                contentDescription = null,
                                tint = NeonCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Peta ${state.worldName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = "${state.locations.size}/${ArinWorldState.MAX_LOCATIONS} wilayah",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    InteractiveWorldCanvas(
                        state = state,
                        selectedLocId = selectedLocId,
                        onSelectLocation = { selectedLocId = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(270.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Ketuk node wilayah untuk melihat detail penduduk dan konektivitas jalan.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Quick Controls & AI Director triggers
        item {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                FilledTonalButton(
                    onClick = { onAdvanceTime(4) },
                    modifier = Modifier.testTag("world_advance_day_button")
                ) {
                    Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("+1 Hari")
                }
                FilledTonalButton(
                    onClick = { onAdvanceTime(28) },
                    modifier = Modifier.testTag("world_advance_week_button")
                ) {
                    Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("+1 Mgg")
                }
                OutlinedButton(
                    onClick = onFoundNewLocation,
                    enabled = state.locations.size < ArinWorldState.MAX_LOCATIONS,
                    modifier = Modifier.testTag("world_expand_map_button")
                ) {
                    Icon(Icons.Rounded.Explore, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Wilayah Baru")
                }
                Button(
                    onClick = onGenerateAiQuest,
                    enabled = !isGeneratingAi,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                    modifier = Modifier.testTag("world_ai_story_button")
                ) {
                    if (isGeneratingAi) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = Color.White
                        )
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text("Cerita AI")
                }
                Button(
                    onClick = onAskAiDirector,
                    enabled = !isGeneratingAi,
                    colors = ButtonDefaults.buttonColors(containerColor = NeonIndigo),
                    modifier = Modifier.testTag("world_ai_director_button")
                ) {
                    Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Keputusan AI")
                }
            }
        }

        // Selected Location Detail Card
        if (selectedLoc != null) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(biomeColor(selectedLoc.type))
                                )
                                Text(
                                    text = selectedLoc.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = biomeColor(selectedLoc.type).copy(alpha = 0.2f)
                            ) {
                                Text(
                                    text = selectedLoc.type.labelId,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = biomeColor(selectedLoc.type),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = selectedLoc.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MiniStat("Kemakmuran", "${selectedLoc.prosperity}%", NeonCyan)
                            MiniStat("Warga", "${residentsHere.size}/${selectedLoc.populationCap}", StatusGreen)
                            MiniStat("Ditemukan", "Hari ${selectedLoc.discoveredDay}", CrownGold)
                        }

                        if (residentsHere.isNotEmpty()) {
                            Text(
                                text = "Penghuni: ${residentsHere.joinToString { it.name }}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Compact AI Director Focus Banner
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = NeonViolet.copy(alpha = 0.14f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = null,
                        tint = NeonViolet,
                        modifier = Modifier.size(22.dp)
                    )
                    Column {
                        Text(
                            text = "Fokus Pengelola AI Arin",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonViolet,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = state.directorFocus,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveWorldCanvas(
    state: ArinWorldState,
    selectedLocId: String?,
    onSelectLocation: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val skyColors = when (state.timeOfDay) {
        WorldTimeOfDay.PAGI -> listOf(Color(0xFF15325B), Color(0xFF285C8A))
        WorldTimeOfDay.SIANG -> listOf(Color(0xFF113561), Color(0xFF1D4E7A))
        WorldTimeOfDay.SORE -> listOf(Color(0xFF2B214A), Color(0xFF5D2F5E))
        WorldTimeOfDay.MALAM -> listOf(Color(0xFF06091A), Color(0xFF131B3E))
    }
    val seasonTint = when (state.season) {
        WorldSeason.SEMI -> Color(0xFF22C55E).copy(alpha = 0.08f)
        WorldSeason.PANAS -> Color(0xFFFACC15).copy(alpha = 0.07f)
        WorldSeason.GUGUR -> Color(0xFFF97316).copy(alpha = 0.08f)
        WorldSeason.HUJAN -> Color(0xFF38BDF8).copy(alpha = 0.10f)
    }

    val maxExtent = remember(state.locations) {
        val m = state.locations.maxOfOrNull { max(kotlin.math.abs(it.gridX), kotlin.math.abs(it.gridY)) } ?: 2
        max(m, 2).toFloat() + 0.65f
    }

    fun toPoint(loc: WorldLocation, w: Float, h: Float): Offset {
        val pad = 28f
        val usableW = (w - pad * 2f).coerceAtLeast(1f)
        val usableH = (h - pad * 2f).coerceAtLeast(1f)
        val nx = (loc.gridX / maxExtent) * 0.5f + 0.5f
        val ny = (loc.gridY / maxExtent) * 0.5f + 0.5f
        return Offset(pad + nx * usableW, pad + ny * usableH)
    }

    Canvas(
        modifier = modifier
            .onSizeChanged { canvasSize = it }
            .pointerInput(state.locations, maxExtent, canvasSize) {
                detectTapGestures { tap ->
                    if (canvasSize.width <= 0 || canvasSize.height <= 0) return@detectTapGestures
                    val w = canvasSize.width.toFloat()
                    val h = canvasSize.height.toFloat()
                    val hit = state.locations.minByOrNull { loc ->
                        val p = toPoint(loc, w, h)
                        hypot(p.x - tap.x, p.y - tap.y)
                    }
                    if (hit != null) {
                        val p = toPoint(hit, w, h)
                        if (hypot(p.x - tap.x, p.y - tap.y) <= 56f) {
                            onSelectLocation(hit.id)
                        }
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height
        drawRect(brush = Brush.verticalGradient(skyColors))
        drawRect(color = seasonTint)

        // Subtle grid lines
        val step = 4
        for (i in 1 until step) {
            val gx = w * i / step
            val gy = h * i / step
            drawLine(Color.White.copy(alpha = 0.05f), Offset(gx, 0f), Offset(gx, h), strokeWidth = 1f)
            drawLine(Color.White.copy(alpha = 0.05f), Offset(0f, gy), Offset(w, gy), strokeWidth = 1f)
        }

        // Night stars or rain overlay
        if (state.timeOfDay == WorldTimeOfDay.MALAM) {
            for (s in 0 until 22) {
                val sx = ((s * 97 + 19) % 100) / 100f * w
                val sy = ((s * 53 + 11) % 60) / 100f * h
                drawCircle(Color.White.copy(alpha = 0.45f), radius = if (s % 3 == 0) 2.2f else 1.4f, center = Offset(sx, sy))
            }
        }
        if (state.weather == WorldWeather.HUJAN || state.weather == WorldWeather.BADAI) {
            val drops = if (state.weather == WorldWeather.BADAI) 28 else 14
            for (r in 0 until drops) {
                val rx = ((r * 71 + 13) % 100) / 100f * w
                val ry = ((r * 41 + 7) % 90) / 100f * h
                drawLine(
                    color = NeonCyan.copy(alpha = 0.25f),
                    start = Offset(rx, ry),
                    end = Offset(rx - 8f, ry + 18f),
                    strokeWidth = 1.6f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Road connections
        val byId = state.locations.associateBy { it.id }
        val drawnPairs = mutableSetOf<String>()
        for (loc in state.locations) {
            val p1 = toPoint(loc, w, h)
            for (targetId in loc.connectedToIds) {
                val target = byId[targetId] ?: continue
                val key = listOf(loc.id, target.id).sorted().joinToString("|")
                if (!drawnPairs.add(key)) continue
                val p2 = toPoint(target, w, h)
                drawLine(
                    color = Color.White.copy(alpha = 0.28f),
                    start = p1,
                    end = p2,
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Location nodes
        for (loc in state.locations) {
            val p = toPoint(loc, w, h)
            val color = biomeColor(loc.type)
            val isSelected = loc.id == selectedLocId
            val baseRadius = when (loc.type) {
                LocationType.KOTA -> 18f
                LocationType.DESA -> 15f
                LocationType.PELABUHAN -> 14f
                else -> 12f
            }
            if (isSelected) {
                drawCircle(color = color.copy(alpha = 0.28f), radius = baseRadius + 14f, center = p)
                drawCircle(color = Color.White, radius = baseRadius + 5f, center = p, style = Stroke(width = 2.5f))
            }
            drawCircle(color = color, radius = baseRadius, center = p)
            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 3.5f, center = Offset(p.x - 3f, p.y - 3f))
        }
    }
}

@Composable
private fun WorldNpcsTab(state: ArinWorldState) {
    val nameById = remember(state.npcs) { state.npcs.associate { it.id to it.name } }
    var showDeceased by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                    Text(
                        text = "Penduduk Hidup (${state.aliveNpcs.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (state.deceasedNpcs.isNotEmpty()) {
                    TextButton(
                        onClick = { showDeceased = !showDeceased },
                        modifier = Modifier.testTag("world_toggle_deceased")
                    ) {
                        Text("Arsip (${state.deceasedNpcs.size})")
                        Icon(
                            imageVector = if (showDeceased) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = null
                        )
                    }
                }
            }
        }

        items(state.aliveNpcs, key = { it.id }) { npc ->
            NpcCard(npc = npc, nameById = nameById, homeName = state.locations.firstOrNull { it.id == npc.homeLocationId }?.name)
        }

        if (showDeceased && state.deceasedNpcs.isNotEmpty()) {
            item {
                Text(
                    text = "Dikenang dalam Sejarah",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(state.deceasedNpcs, key = { it.id }) { npc ->
                NpcCard(npc = npc, nameById = nameById, homeName = state.locations.firstOrNull { it.id == npc.homeLocationId }?.name)
            }
        }
    }
}

@Composable
private fun NpcCard(
    npc: WorldNpc,
    nameById: Map<String, String>,
    homeName: String?
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (npc.isAlive) {
                MaterialTheme.colorScheme.surface
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            }
        )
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = npc.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${npc.job} • ${npc.ageYears} th (${npc.lifeStage.labelId})",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                }
                if (!npc.isAlive) {
                    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)) {
                        Text(
                            text = "Wafat H${npc.diedDay ?: 0}",
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Text(
                        text = homeName ?: "Lembah Arin",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = npc.personality,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Aktivitas: ${npc.currentActivity}",
                style = MaterialTheme.typography.bodySmall
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MiniStat("Bahagia", "${npc.happiness}%", StatusGreen)
                MiniStat("Harta", "${npc.wealth}", CrownGold)
                MiniStat("Ilmu", "${npc.knowledge}", NeonViolet)
            }

            val familyParts = buildList {
                npc.spouseId?.let { nameById[it] }?.let { add("Pasangan: $it") }
                if (npc.childrenIds.isNotEmpty()) {
                    add("Anak: ${npc.childrenIds.mapNotNull { nameById[it] }.joinToString()}")
                }
                if (npc.parentIds.isNotEmpty()) {
                    add("Ortu: ${npc.parentIds.mapNotNull { nameById[it] }.joinToString()}")
                }
            }
            if (familyParts.isNotEmpty()) {
                Text(
                    text = familyParts.joinToString(" • "),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonPink
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorldEconomyTab(
    state: ArinWorldState,
    isGeneratingAi: Boolean,
    onAskAiDirector: () -> Unit
) {
    val econ = state.economy
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Paid, contentDescription = null, tint = CrownGold)
                        Text(
                            text = "Sumber Daya & Perdagangan",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MiniStat("Emas Kas", "${econ.treasuryGold}", CrownGold)
                        MiniStat("Pangan", "${econ.foodStock}", StatusGreen)
                        MiniStat("Kayu", "${econ.woodStock}", Color(0xFFD97706))
                        MiniStat("Batu", "${econ.stoneStock}", Color(0xFF94A3B8))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        MiniStat("Volume Dagang", "${econ.tradeVolume}", NeonCyan)
                        MiniStat("Indeks Inflasi", "%.2fx".format(econ.inflationIndex), NeonPink)
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(18.dp)) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Science, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = "${econ.techEraName} (Lv.${econ.techLevel})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (econ.researchProgress / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = NeonCyan
                    )
                    Text(
                        text = "Kemajuan Riset: ${econ.researchProgress}/100",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        econ.unlockedTechs.forEach { tech ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = NeonCyan.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = tech,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = NeonIndigo.copy(alpha = 0.16f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Arah Kebijakan AI Arin",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeonCyan
                    )
                    Text(text = state.directorFocus, style = MaterialTheme.typography.bodySmall)
                    Button(
                        onClick = onAskAiDirector,
                        enabled = !isGeneratingAi,
                        modifier = Modifier.testTag("world_econ_director_button")
                    ) {
                        Icon(Icons.Rounded.Psychology, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isGeneratingAi) "Menganalisis…" else "Minta Keputusan Baru AI")
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldQuestsTab(
    state: ArinWorldState,
    isGeneratingAi: Boolean,
    onCompleteQuest: (String) -> Unit,
    onGenerateAiQuest: () -> Unit
) {
    val ordered = remember(state.quests) {
        state.quests.sortedWith(
            compareBy<WorldStoryQuest> { if (it.status == QuestStatus.AKTIF) 0 else 1 }
                .thenByDescending { it.createdDay }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Button(
                onClick = onGenerateAiQuest,
                enabled = !isGeneratingAi,
                colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("world_new_ai_quest_button")
            ) {
                if (isGeneratingAi) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                }
                Spacer(Modifier.width(8.dp))
                Text(if (isGeneratingAi) "AI Arin sedang menulis kisah…" else "Buat Misi & Petualangan AI Baru")
            }
        }

        items(ordered, key = { it.id }) { q ->
            Card(shape = RoundedCornerShape(16.dp)) {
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
                            text = q.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (q.status == QuestStatus.SELESAI) StatusGreen.copy(alpha = 0.2f) else CrownGold.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = q.status.labelId,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (q.status == QuestStatus.SELESAI) StatusGreen else CrownGold,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                    if (q.synopsis.isNotBlank()) {
                        Text(text = q.synopsis, style = MaterialTheme.typography.bodySmall)
                    }
                    Text(
                        text = "Target: ${q.objective}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                    if (q.aiDecisionNote.isNotBlank()) {
                        Text(
                            text = "Catatan AI: ${q.aiDecisionNote}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "+${q.rewardGold} Emas • +${q.rewardTech} Riset",
                            style = MaterialTheme.typography.labelSmall,
                            color = CrownGold,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (q.status == QuestStatus.AKTIF) {
                            FilledTonalButton(
                                onClick = { onCompleteQuest(q.id) },
                                modifier = Modifier.testTag("world_complete_quest_${q.id}")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Selesaikan")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldMemoryTab(state: ArinWorldState) {
    val eventsDesc = remember(state.events) { state.events.reversed() }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
                Text(
                    text = "Ingatan Sejarah (${eventsDesc.size} kejadian)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        items(eventsDesc, key = { it.id }) { ev ->
            EventRecordCard(ev)
        }
    }
}

@Composable
private fun EventRecordCard(ev: WorldEventRecord) {
    val badgeColor = when (ev.category) {
        "Kelahiran" -> NeonPink
        "Keluarga" -> Color(0xFFFB7185)
        "Teknologi" -> NeonCyan
        "Ekspansi" -> StatusGreen
        "Kisah AI" -> NeonViolet
        "Misi Selesai" -> CrownGold
        "Siklus Hidup" -> Color(0xFF94A3B8)
        else -> NeonIndigo
    }
    Card(shape = RoundedCornerShape(14.dp)) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(6.dp), color = badgeColor.copy(alpha = 0.2f)) {
                    Text(
                        text = ev.category,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = "Hari ${ev.day}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = ev.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = ev.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun WorldBackupDialog(
    worldState: ArinWorldState,
    isOnline: Boolean,
    isSyncing: Boolean,
    hasPendingUpload: Boolean,
    syncStatusLabel: String,
    lastSyncedAtMs: Long,
    localBackups: List<WorldBackupMeta>,
    cloudBackups: List<WorldBackupMeta>,
    onSyncNow: () -> Unit,
    onCreateBackupNow: () -> Unit,
    onRestoreLocalBackup: (String) -> Unit,
    onRestoreCloudBackup: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = NeonCyan)
                Text("Backup & Sinkronisasi")
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = syncStatusLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Versi aktif: v${worldState.dataVersion} • Hari ${worldState.worldDay}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                text = if (lastSyncedAtMs > 0L) {
                                    "Sinkron terakhir: ${dateFmt.format(Date(lastSyncedAtMs))}"
                                } else {
                                    "Belum pernah sinkron penuh"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (hasPendingUpload && !isOnline) {
                                Text(
                                    text = "Menunggu koneksi internet untuk sinkronisasi otomatis.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrownGold
                                )
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onCreateBackupNow,
                            enabled = !isSyncing,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("world_manual_backup_button")
                        ) {
                            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Backup", maxLines = 1)
                        }
                        FilledTonalButton(
                            onClick = onSyncNow,
                            enabled = !isSyncing && isOnline,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("world_manual_sync_button")
                        ) {
                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Sinkron", maxLines = 1)
                        }
                    }
                }

                item {
                    Text(
                        text = "Backup Lokal Terenkripsi AES-256 (${localBackups.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                if (localBackups.isEmpty()) {
                    item {
                        Text(
                            text = "Belum ada snapshot lokal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(localBackups, key = { "loc_${it.id}" }) { bak ->
                        BackupRow(
                            meta = bak,
                            dateLabel = dateFmt.format(Date(bak.savedAtMs)),
                            onRestore = { onRestoreLocalBackup(bak.id) }
                        )
                    }
                }

                item {
                    Text(
                        text = "Backup Cloud Firestore (${cloudBackups.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                if (cloudBackups.isEmpty()) {
                    item {
                        Text(
                            text = if (isOnline) "Belum ada snapshot Cloud." else "Hubungkan internet untuk melihat backup Cloud.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    items(cloudBackups, key = { "cld_${it.id}" }) { bak ->
                        BackupRow(
                            meta = bak,
                            dateLabel = if (bak.savedAtMs > 0L) dateFmt.format(Date(bak.savedAtMs)) else bak.id,
                            onRestore = { onRestoreCloudBackup(bak.id) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun BackupRow(
    meta: WorldBackupMeta,
    dateLabel: String,
    onRestore: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Hari ${meta.worldDay} • v${meta.dataVersion} • Era ${meta.techLevel}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = "$dateLabel • ${meta.sizeBytes / 1024 + 1} KB",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
            TextButton(
                onClick = onRestore,
                modifier = Modifier.testTag("world_restore_${meta.id}")
            ) {
                Icon(Icons.Rounded.Restore, contentDescription = "Pulihkan", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Pulihkan")
            }
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, tint: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = tint
        )
    }
}

private fun biomeColor(type: LocationType): Color = when (type) {
    LocationType.DESA -> Color(0xFF4ADE80)
    LocationType.KOTA -> Color(0xFFFACC15)
    LocationType.HUTAN -> Color(0xFF16A34A)
    LocationType.SUNGAI -> Color(0xFF38BDF8)
    LocationType.GUNUNG -> Color(0xFF94A3B8)
    LocationType.LAUT -> Color(0xFF2563EB)
    LocationType.PELABUHAN -> Color(0xFFF472B6)
    LocationType.JALAN -> Color(0xFFF59E0B)
    LocationType.BANGUNAN -> Color(0xFFA855F7)
}
