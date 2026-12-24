package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.cloud.CloudChatMessage
import com.example.cloud.CloudMemory
import com.example.cloud.CloudUiState
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.UserAccountEntity
import com.example.server.ArinClientConfig
import com.example.server.ArinPerformanceMode
import com.example.server.RemoteServerStatus
import com.example.server.ResolvedPerformanceProfile
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.ThemeMode
import com.example.voice.ArinStudioVoiceOption
import com.example.voice.ArinVoiceMood
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    user: UserAccountEntity,
    settings: CharacterSettingsEntity?,
    onBack: () -> Unit,
    onUpdateSettings: ((CharacterSettingsEntity) -> CharacterSettingsEntity) -> Unit,
    onTestVoice: () -> Unit,
    onSignOut: () -> Unit,
    clientConfig: ArinClientConfig = ArinClientConfig(),
    performanceProfile: ResolvedPerformanceProfile = ResolvedPerformanceProfile.DEFAULT_COOL_8GB,
    remoteServerStatus: RemoteServerStatus? = null,
    isCheckingRemote: Boolean = false,
    onUpdateClientConfig: ((ArinClientConfig) -> ArinClientConfig) -> Unit = {},
    onCheckRemoteConnection: () -> Unit = {},
    firebaseEmail: String? = null,
    cloudMessagesState: CloudUiState<List<CloudChatMessage>> = CloudUiState.Loading,
    cloudMemoriesState: CloudUiState<List<CloudMemory>> = CloudUiState.Loading,
    isCloudSyncing: Boolean = false,
    cloudSyncMessage: String? = null,
    isOnline: Boolean = true,
    hasPendingCloudSync: Boolean = false,
    onBackupToCloud: () -> Unit = {},
    onRestoreFromCloud: () -> Unit = {},
    onSignOutGoogle: () -> Unit = {},
    studioTtsEnabled: Boolean = true,
    selectedStudioVoice: ArinStudioVoiceOption = ArinStudioVoiceOption.SULAFAT,
    activeVoiceMood: ArinVoiceMood = ArinVoiceMood.MEMBANTU,
    activePlaybackSource: String = "Siaga",
    isSynthesizingStudioVoice: Boolean = false,
    onToggleStudioTts: (Boolean) -> Unit = {},
    onSelectStudioVoice: (ArinStudioVoiceOption) -> Unit = {},
    onPreviewVoiceMood: (ArinVoiceMood) -> Unit = {}
) {
    val active = settings ?: CharacterSettingsEntity(userId = user.userId)
    var developerName by remember(active.developerName) { mutableStateOf(active.developerName) }

    LaunchedEffect(active.developerName) {
        developerName = active.developerName
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Pengaturan Karakter & Sistem Arin") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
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
                    .widthIn(max = 680.dp)
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Cloud Firestore & Akun Google
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Cloud Firestore & Akun Google",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "Masuk sebagai: ${firebaseEmail ?: "Akun Google Aktif"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = StatusGreen
                        )
                        val msgStatus = when (cloudMessagesState) {
                            is CloudUiState.Loading -> "memuat..."
                            is CloudUiState.Success -> "${cloudMessagesState.data.size} chat"
                            is CloudUiState.Error -> "gagal"
                        }
                        val memStatus = when (cloudMemoriesState) {
                            is CloudUiState.Loading -> "memuat..."
                            is CloudUiState.Success -> "${cloudMemoriesState.data.size} memori"
                            is CloudUiState.Error -> "gagal"
                        }
                        Text(
                            text = "Data Cloud: $msgStatus • $memStatus",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = when {
                                !isOnline -> "Status: Offline (data disimpan lokal, akan sinkron otomatis saat online)"
                                hasPendingCloudSync -> "Status: Menunggu sinkronisasi otomatis ke Cloud…"
                                else -> "Status: Online • Auto-sync Firebase aktif"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isOnline) StatusGreen else NeonPink
                        )
                        if (!cloudSyncMessage.isNullOrBlank()) {
                            Text(
                                text = cloudSyncMessage,
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }
                        if (cloudMessagesState is CloudUiState.Error) {
                            Text(
                                text = "Error chat cloud: ${cloudMessagesState.message}",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonPink
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = onBackupToCloud,
                                enabled = !isCloudSyncing,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("cloud_backup_now_button")
                            ) {
                                Icon(Icons.Default.CloudUpload, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isCloudSyncing) "Menyimpan..." else "Backup Cloud")
                            }
                            OutlinedButton(
                                onClick = onRestoreFromCloud,
                                enabled = !isCloudSyncing &&
                                    (cloudMessagesState is CloudUiState.Success || cloudMemoriesState is CloudUiState.Success),
                                modifier = Modifier.testTag("cloud_restore_button")
                            ) {
                                Text("Pulihkan")
                            }
                        }
                        OutlinedButton(
                            onClick = onSignOutGoogle,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("cloud_sign_out_button")
                        ) {
                            Text("Keluar")
                        }
                    }
                }

                // 📱 APK Arin (HP) ↔ ☁️ Server AI Arin
                var serverUrlInput by remember(clientConfig.remoteServerUrl) {
                    mutableStateOf(clientConfig.remoteServerUrl)
                }
                var serverTokenInput by remember(clientConfig.remoteApiToken) {
                    mutableStateOf(clientConfig.remoteApiToken)
                }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "📱 APK Arin (HP) ↔ ☁️ Server AI Arin",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "HP fokus tampilan, pengaturan, avatar ringan, dan kirim/terima data. Server menjalankan Otak AI, Memori, Emosi, TTS suara, dan Koneksi TikTok.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Mode Pendingin CPU & Hemat RAM",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            ArinPerformanceMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = clientConfig.performanceMode == mode,
                                    onClick = {
                                        onUpdateClientConfig { it.copy(performanceMode = mode) }
                                    },
                                    label = { Text(mode.shortLabel) },
                                    modifier = Modifier.testTag("settings_perf_${mode.name.lowercase()}")
                                )
                            }
                        }
                        Text(
                            text = "Aktif: ${performanceProfile.deviceSummary} • Cache maks ${performanceProfile.spriteCacheMaxKb / 1024} MB",
                            style = MaterialTheme.typography.labelSmall,
                            color = StatusGreen
                        )
                        SettingsSwitchRow(
                            title = "Avatar Ringan (Hemat RAM & Baterai)",
                            subtitle = "Kurangi beban GPU/3D & partikel, tetap kedip mata, lip-sync, dan ekspresi.",
                            checked = clientConfig.lightweightAvatar,
                            onCheckedChange = { enabled ->
                                onUpdateClientConfig { it.copy(lightweightAvatar = enabled) }
                            },
                            testTag = "settings_lightweight_avatar_switch"
                        )
                        SettingsSwitchRow(
                            title = "Mode Klien HP → Server AI Arin",
                            subtitle = "Kirim chat & terima balasan/emosi dari server terpisah lewat HTTP.",
                            checked = clientConfig.isRemoteMode,
                            onCheckedChange = { enabled ->
                                onUpdateClientConfig { it.copy(isRemoteMode = enabled) }
                            },
                            testTag = "settings_remote_mode_switch"
                        )
                        if (clientConfig.isRemoteMode) {
                            OutlinedTextField(
                                value = serverUrlInput,
                                onValueChange = { serverUrlInput = it },
                                label = { Text("URL Server AI Arin") },
                                placeholder = { Text(ArinClientConfig.CUSTOM_DOMAIN_URL) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_remote_url_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { serverUrlInput = ArinClientConfig.CUSTOM_DOMAIN_URL },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_preset_arin_domain_button")
                                ) {
                                    Text("arin-ai.com")
                                }
                                OutlinedButton(
                                    onClick = { serverUrlInput = ArinClientConfig.DEFAULT_REMOTE_URL },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_preset_local_server_button")
                                ) {
                                    Text("Lokal HP")
                                }
                            }
                            OutlinedTextField(
                                value = serverTokenInput,
                                onValueChange = { serverTokenInput = it },
                                label = { Text("API Token (Opsional)") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("settings_remote_token_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = {
                                        onUpdateClientConfig {
                                            it.copy(
                                                remoteServerUrl = serverUrlInput,
                                                remoteApiToken = serverTokenInput
                                            )
                                        }
                                        onCheckRemoteConnection()
                                    },
                                    enabled = !isCheckingRemote,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_test_remote_button")
                                ) {
                                    Text(if (isCheckingRemote) "Menguji…" else "Simpan & Tes Server")
                                }
                            }
                            remoteServerStatus?.let { st ->
                                Text(
                                    text = if (st.online) {
                                        "✅ ONLINE (${st.latencyMs} ms) • ${st.activeModules} modul • ${st.memoriesCount} memori • Emosi: ${st.emotionLabel.ifBlank { "-" }} • TikTok: ${if (st.tikTokConnected) "Terhubung" else "Siaga"}"
                                    } else {
                                        "⚠️ Offline: ${st.errorMessage ?: "Tidak terjangkau"}"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (st.online) StatusGreen else NeonPink
                                )
                            }
                        } else {
                            Text(
                                text = "Mode Mandiri aktif: HP sekaligus menjalankan Server AI Arin lokal (port 8080).",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonCyan
                            )
                        }
                    }
                }

                // Identity Card
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Identitas Arin", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = developerName,
                            onValueChange = { developerName = it },
                            label = { Text("Nama Pengembang") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_developer_input")
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = {
                                val clean = developerName.trim().ifBlank { "Tim Pengembang Arin" }
                                onUpdateSettings { it.copy(developerName = clean) }
                            },
                            modifier = Modifier.testTag("settings_save_dev_button")
                        ) {
                            Text("Simpan Nama Pengembang")
                        }
                    }
                }

                // Voice & Lip-Sync Settings (including Jeda Bicara)
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            "Identitas Suara Arin • Pahlawan Fantasi Modern",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "100% orisinal • Wanita muda lembut, hangat, cerdas, heroik, dan penuh harapan • 48 kHz minim noise.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (activePlaybackSource.startsWith("Studio 48 kHz")) {
                                StatusGreen.copy(alpha = 0.16f)
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (isSynthesizingStudioVoice) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(14.dp),
                                        strokeWidth = 2.dp
                                    )
                                }
                                Text(
                                    text = if (isSynthesizingStudioVoice) {
                                        "Menyiapkan audio studio 48 kHz…"
                                    } else {
                                        "Output aktif: $activePlaybackSource • ${activeVoiceMood.emoji} ${activeVoiceMood.labelId}"
                                    },
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Suara Studio AI (48 kHz)", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Memakai Firebase AI Logic saat online; otomatis ke suara lokal alami saat offline.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = studioTtsEnabled,
                                onCheckedChange = onToggleStudioTts,
                                modifier = Modifier.testTag("settings_studio_tts_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Karakter Vokal Orisinal", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ArinStudioVoiceOption.entries.forEach { option ->
                                FilterChip(
                                    selected = selectedStudioVoice == option,
                                    onClick = { onSelectStudioVoice(option) },
                                    label = { Text(option.voiceName) },
                                    modifier = Modifier.testTag("voice_option_${option.voiceName.lowercase()}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "${selectedStudioVoice.labelId} — ${selectedStudioVoice.traitId}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Text("Uji 7 Ekspresi Suara Alami", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ArinVoiceMood.entries.forEach { mood ->
                                FilterChip(
                                    selected = activeVoiceMood == mood,
                                    onClick = { onPreviewVoiceMood(mood) },
                                    label = { Text("${mood.emoji} ${mood.labelId}") },
                                    modifier = Modifier.testTag("voice_mood_${mood.name.lowercase()}")
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Bicara Otomatis", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Arin langsung membacakan jawabannya dengan sinkronisasi mulut.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = active.autoSpeak,
                                onCheckedChange = { enabled ->
                                    onUpdateSettings { it.copy(autoSpeak = enabled) }
                                },
                                modifier = Modifier.testTag("settings_autospeak_switch")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            "Volume Suara: ${(active.voiceVolume * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = active.voiceVolume,
                            onValueChange = { vol ->
                                onUpdateSettings { it.copy(voiceVolume = vol) }
                            },
                            valueRange = 0.1f..1.0f
                        )

                        Text(
                            "Kecepatan Bicara: ${(active.speechRate * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = active.speechRate,
                            onValueChange = { rate ->
                                onUpdateSettings { it.copy(speechRate = rate) }
                            },
                            valueRange = 0.65f..1.35f
                        )

                        Text(
                            "Nada Suara (Intonasi): ${(active.speechPitch * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = active.speechPitch,
                            onValueChange = { pitch ->
                                onUpdateSettings { it.copy(speechPitch = pitch) }
                            },
                            valueRange = 0.75f..1.35f
                        )

                        Text(
                            "Jeda Antar Kalimat: ${active.speechPauseMs} ms",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = active.speechPauseMs.toFloat(),
                            onValueChange = { ms ->
                                onUpdateSettings { it.copy(speechPauseMs = ms.roundToInt()) }
                            },
                            valueRange = 0f..1000f
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedButton(
                            onClick = onTestVoice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_test_voice_button")
                        ) {
                            Icon(Icons.Default.VolumeUp, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Uji Suara Alami & Jeda Arin")
                        }
                    }
                }

                // Personality Engine
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Personality Engine", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Gaya Bahasa Santai & Hangat", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "Aktifkan agar Arin berbicara santai seperti teman.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = active.casualMode,
                                onCheckedChange = { casual ->
                                    onUpdateSettings { it.copy(casualMode = casual) }
                                }
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            "Tingkat Humor: ${(active.humorLevel * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = active.humorLevel,
                            onValueChange = { h -> onUpdateSettings { it.copy(humorLevel = h) } },
                            valueRange = 0f..1f
                        )

                        Text(
                            "Tingkat Kesopanan: ${(active.politenessLevel * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelLarge
                        )
                        Slider(
                            value = active.politenessLevel,
                            onValueChange = { p -> onUpdateSettings { it.copy(politenessLevel = p) } },
                            valueRange = 0.2f..1f
                        )

                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Tema Aplikasi", style = MaterialTheme.typography.labelLarge)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                val label = when (mode) {
                                    ThemeMode.SYSTEM -> "Sistem"
                                    ThemeMode.LIGHT -> "Terang"
                                    ThemeMode.DARK -> "Gelap"
                                }
                                FilterChip(
                                    selected = active.themeMode == mode.name,
                                    onClick = { onUpdateSettings { it.copy(themeMode = mode.name) } },
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                }

                // Internet, Backup & Security Engine
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Internet Brain & Security Engine", style = MaterialTheme.typography.titleMedium)

                        SettingsSwitchRow(
                            title = "AI Online untuk Pertanyaan Sulit & Vision",
                            subtitle = "Dipakai ketika Otak Lokal butuh penalaran mendalam atau pembacaan gambar/PDF.",
                            checked = active.useOnlineForHardQuestions,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(useOnlineForHardQuestions = enabled) }
                            },
                            testTag = "settings_online_hard_switch"
                        )

                        SettingsSwitchRow(
                            title = "Internet Brain (Pencarian Web)",
                            subtitle = "Mengizinkan pencarian web & perbandingan sumber berita terkini via Gemini.",
                            checked = active.internetSearchEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(internetSearchEnabled = enabled) }
                            }
                        )

                        SettingsSwitchRow(
                            title = "Auto Backup ke /ArinMemory/Backup",
                            subtitle = "Menyimpan cadangan otomatis berkala agar memori tidak hilang.",
                            checked = active.autoBackupEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoBackupEnabled = enabled) }
                            }
                        )

                        SettingsSwitchRow(
                            title = "Enkripsi Backup AES-256-GCM",
                            subtitle = "Melindungi file backup dengan enkripsi keamanan tingkat lanjut.",
                            checked = active.encryptBackups,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(encryptBackups = enabled) }
                            }
                        )
                    }
                }

                // Auto System Engine & Server Hub
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Auto System Engine & Server Hub", style = MaterialTheme.typography.titleMedium)

                        SettingsSwitchRow(
                            title = "Auto Diagnosis",
                            subtitle = "Memeriksa modul, folder 100GB, dan suara secara otomatis saat mulai.",
                            checked = active.autoDiagnosisEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoDiagnosisEnabled = enabled) }
                            }
                        )
                        SettingsSwitchRow(
                            title = "Auto Optimization",
                            subtitle = "Membersihkan cache & merapikan log sistem secara otomatis.",
                            checked = active.autoOptimizationEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoOptimizationEnabled = enabled) }
                            }
                        )
                        SettingsSwitchRow(
                            title = "Auto Update & Auto Evolution",
                            subtitle = "Memuat modul baru & pembaruan konfigurasi tanpa build ulang.",
                            checked = active.autoUpdateEnabled && active.autoEvolutionEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(autoUpdateEnabled = enabled, autoEvolutionEnabled = enabled) }
                            }
                        )
                        SettingsSwitchRow(
                            title = "Sinkronisasi Gudang Server (ArinServer/)",
                            subtitle = "Mencerminkan data ke 9 folder ArinServer Hub & MemoryStorage 100GB.",
                            checked = active.serverHubSyncEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSettings { it.copy(serverHubSyncEnabled = enabled) }
                            }
                        )
                    }
                }

                // Account Sign Out / Switch
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Status Admin & Restart Server", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Berjalan sebagai: ${user.displayName}. Semua memori 100GB, konfigurasi, dan modul terhubung ke Arin Server lokal.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_restart_server_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Muat Ulang Arin Server")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = if (testTag != null) Modifier.testTag(testTag) else Modifier
        )
    }
}
