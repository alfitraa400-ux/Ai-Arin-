package com.example.ui.screens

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BrainModuleEntity
import com.example.data.local.CharacterSettingsEntity
import com.example.model.AlfaStudioVersionRecord
import com.example.model.DiagnosisReport
import com.example.ui.theme.ThemeMode
import kotlin.math.roundToInt

private enum class AlfaStudioTool(val label: String) {
    MODULE_EDITOR("Module & System Builder"),
    DB_CODE_EDITOR("DB & Config Editor"),
    VOICE_UI_STUDIO("Voice & UI Studio"),
    DEBUGGER("Debugger & Logs"),
    VERSION_CONTROL("Build & Version"),
    AI_ASSISTANT("AI Dev Assistant")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlfaStudioScreen(
    settings: CharacterSettingsEntity?,
    brainModules: List<BrainModuleEntity>,
    memoryCount: Int,
    learnedCount: Int,
    knowledgeCount: Int,
    mciConfigText: String,
    serverConfigText: String,
    otakJsonPreview: String,
    systemLogs: List<String>,
    diagnosisReport: DiagnosisReport?,
    alfaVersions: List<AlfaStudioVersionRecord>,
    assistantReply: String,
    isAssistantThinking: Boolean,
    systemNotice: String?,
    onClearSystemNotice: () -> Unit,
    onRefreshStudio: () -> Unit,
    onToggleModule: (Int, Boolean) -> Unit,
    onEditModule: (Int, String, String, String, String) -> Unit,
    onAddCustomModule: (String, String, String, String) -> Unit,
    onDeleteCustomModule: (Int) -> Unit,
    onSaveConfigFile: (String, String) -> Unit,
    onUpdateSettings: ((CharacterSettingsEntity) -> CharacterSettingsEntity) -> Unit,
    onTestCustomVoice: (String) -> Unit,
    onRunDiagnosis: () -> Unit,
    onRepairSystem: () -> Unit,
    onRunOptimization: () -> Unit,
    onClearLogs: () -> Unit,
    onCreateVersionSnapshot: (String, String) -> Unit,
    onRestoreVersionSnapshot: (AlfaStudioVersionRecord) -> Unit,
    onAskDevAssistant: (String) -> Unit,
    onBack: () -> Unit
) {
    val active = settings ?: CharacterSettingsEntity(userId = "default")
    var selectedTool by remember { mutableStateOf(AlfaStudioTool.MODULE_EDITOR) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        onRefreshStudio()
    }

    LaunchedEffect(systemNotice) {
        if (!systemNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(systemNotice)
            onClearSystemNotice()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Alfa.Studio Developer Platform") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("alfa_studio_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(onClick = onRefreshStudio, modifier = Modifier.testTag("alfa_studio_refresh_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Segarkan Studio")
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
                    .widthIn(max = 760.dp)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AlfaStudioTool.entries.forEach { tool ->
                        val icon = when (tool) {
                            AlfaStudioTool.MODULE_EDITOR -> Icons.Default.Psychology
                            AlfaStudioTool.DB_CODE_EDITOR -> Icons.Default.Code
                            AlfaStudioTool.VOICE_UI_STUDIO -> Icons.Default.RecordVoiceOver
                            AlfaStudioTool.DEBUGGER -> Icons.Default.BugReport
                            AlfaStudioTool.VERSION_CONTROL -> Icons.Default.History
                            AlfaStudioTool.AI_ASSISTANT -> Icons.Default.AutoAwesome
                        }
                        FilterChip(
                            selected = selectedTool == tool,
                            onClick = { selectedTool = tool },
                            leadingIcon = { Icon(icon, contentDescription = null) },
                            label = { Text(tool.label) },
                            modifier = Modifier.testTag("alfa_tool_${tool.name.lowercase()}")
                        )
                    }
                }

                when (selectedTool) {
                    AlfaStudioTool.MODULE_EDITOR -> AlfaModuleEditorTab(
                        brainModules = brainModules,
                        onToggleModule = onToggleModule,
                        onEditModule = onEditModule,
                        onAddCustomModule = onAddCustomModule,
                        onDeleteCustomModule = onDeleteCustomModule
                    )

                    AlfaStudioTool.DB_CODE_EDITOR -> AlfaDbAndConfigEditorTab(
                        memoryCount = memoryCount,
                        learnedCount = learnedCount,
                        knowledgeCount = knowledgeCount,
                        mciConfigText = mciConfigText,
                        serverConfigText = serverConfigText,
                        otakJsonPreview = otakJsonPreview,
                        onSaveConfigFile = onSaveConfigFile
                    )

                    AlfaStudioTool.VOICE_UI_STUDIO -> AlfaVoiceAndUiStudioTab(
                        settings = active,
                        onUpdateSettings = onUpdateSettings,
                        onTestCustomVoice = onTestCustomVoice
                    )

                    AlfaStudioTool.DEBUGGER -> AlfaDebuggerTab(
                        diagnosisReport = diagnosisReport,
                        systemLogs = systemLogs,
                        onRunDiagnosis = onRunDiagnosis,
                        onRepairSystem = onRepairSystem,
                        onRunOptimization = onRunOptimization,
                        onClearLogs = onClearLogs
                    )

                    AlfaStudioTool.VERSION_CONTROL -> AlfaVersionControlTab(
                        brainModules = brainModules,
                        versions = alfaVersions,
                        onCreateSnapshot = onCreateVersionSnapshot,
                        onRestoreSnapshot = onRestoreVersionSnapshot
                    )

                    AlfaStudioTool.AI_ASSISTANT -> AlfaDevAssistantTab(
                        reply = assistantReply,
                        isThinking = isAssistantThinking,
                        onAsk = onAskDevAssistant
                    )
                }
            }
        }
    }
}

@Composable
private fun AlfaModuleEditorTab(
    brainModules: List<BrainModuleEntity>,
    onToggleModule: (Int, Boolean) -> Unit,
    onEditModule: (Int, String, String, String, String) -> Unit,
    onAddCustomModule: (String, String, String, String) -> Unit,
    onDeleteCustomModule: (Int) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var showAdd by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<BrainModuleEntity?>(null) }

    val filtered = remember(brainModules, search) {
        if (search.isBlank()) brainModules
        else brainModules.filter {
            it.name.contains(search, ignoreCase = true) ||
                it.category.contains(search, ignoreCase = true) ||
                it.moduleId.toString() == search.trim()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "AI Module Editor & System Builder (${brainModules.count { it.enabled }}/${brainModules.size} Aktif)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Buat modul otak baru, edit aturan MCI, atau aktif/nonaktifkan modul secara langsung tanpa rebuild APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = { showAdd = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alfa_add_module_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Buat Modul Baru di System Builder")
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Cari modul (${brainModules.size} modul)…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filtered.take(60), key = { it.moduleId }) { mod ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("#${mod.moduleId} • ${mod.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${mod.category} • v${mod.version}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        if (mod.customPromptRule.isNotBlank()) {
                            Text("Rule: ${mod.customPromptRule}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    IconButton(onClick = { editing = mod }) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Modul")
                    }
                    if (mod.isCustom) {
                        IconButton(onClick = { onDeleteCustomModule(mod.moduleId) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Hapus Modul")
                        }
                    }
                    Switch(checked = mod.enabled, onCheckedChange = { onToggleModule(mod.moduleId, it) })
                }
            }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
    }

    if (showAdd) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("System Builder Custom") }
        var desc by remember { mutableStateOf("") }
        var rule by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("Tambah Modul System Builder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Modul") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi") })
                    OutlinedTextField(value = rule, onValueChange = { rule = it }, label = { Text("Instruksi / Aturan MCI") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddCustomModule(name, category, desc, rule)
                        showAdd = false
                    }
                }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Batal") } }
        )
    }

    editing?.let { mod ->
        var name by remember(mod.moduleId) { mutableStateOf(mod.name) }
        var category by remember(mod.moduleId) { mutableStateOf(mod.category) }
        var desc by remember(mod.moduleId) { mutableStateOf(mod.description) }
        var rule by remember(mod.moduleId) { mutableStateOf(mod.customPromptRule) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit Modul #${mod.moduleId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Modul") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi") })
                    OutlinedTextField(value = rule, onValueChange = { rule = it }, label = { Text("Aturan / Code Rule") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditModule(mod.moduleId, name, category, desc, rule)
                    editing = null
                }) { Text("Terapkan") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Batal") } }
        )
    }
}

@Composable
private fun AlfaDbAndConfigEditorTab(
    memoryCount: Int,
    learnedCount: Int,
    knowledgeCount: Int,
    mciConfigText: String,
    serverConfigText: String,
    otakJsonPreview: String,
    onSaveConfigFile: (String, String) -> Unit
) {
    var target by remember { mutableStateOf("MCI") }
    var editorText by remember(target, mciConfigText, serverConfigText) {
        mutableStateOf(if (target == "SERVER") serverConfigText else mciConfigText)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Database Editor (SQLite Room v5 + JSON)", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Memori Pengguna: $memoryCount • Kosakata Terlatih: $learnedCount • Knowledge Vault: $knowledgeCount",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Code & Config JSON Editor", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = target == "MCI",
                        onClick = {
                            target = "MCI"
                            editorText = mciConfigText
                        },
                        label = { Text("mci_config.json") }
                    )
                    FilterChip(
                        selected = target == "SERVER",
                        onClick = {
                            target = "SERVER"
                            editorText = serverConfigText
                        },
                        label = { Text("server_config.json") }
                    )
                }
                OutlinedTextField(
                    value = editorText,
                    onValueChange = { editorText = it },
                    label = { Text("JSON Konfigurasi $target") },
                    minLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onSaveConfigFile(target, editorText) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alfa_save_config_button")
                ) {
                    Icon(Icons.Default.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Validasi & Simpan Konfigurasi")
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Preview otak_arin.json", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Text(otakJsonPreview.take(1800), style = MaterialTheme.typography.labelSmall)
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun AlfaVoiceAndUiStudioTab(
    settings: CharacterSettingsEntity,
    onUpdateSettings: ((CharacterSettingsEntity) -> CharacterSettingsEntity) -> Unit,
    onTestCustomVoice: (String) -> Unit
) {
    var voiceLabel by remember(settings.voiceProfileName) { mutableStateOf(settings.voiceProfileName) }
    var testPhrase by remember { mutableStateOf("Halo, aku Arin Voice! Senang bisa membantumu dari Alfa.Studio.") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.RecordVoiceOver, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Voice Studio • ${settings.voiceProfileName}", style = MaterialTheme.typography.titleMedium)
                }
                Text("Karakter: Ramah • Natural • Lembut • Jelas", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                OutlinedTextField(
                    value = voiceLabel,
                    onValueChange = { voiceLabel = it },
                    label = { Text("Nama Voice Identity") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        onUpdateSettings { it.copy(voiceProfileName = voiceLabel.trim().ifBlank { "Arin Voice" }) }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Simpan Identitas Suara")
                }

                Text("Kecepatan: ${(settings.speechRate * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.speechRate,
                    onValueChange = { r -> onUpdateSettings { it.copy(speechRate = r) } },
                    valueRange = 0.65f..1.35f
                )

                Text("Intonasi (Pitch): ${(settings.speechPitch * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.speechPitch,
                    onValueChange = { p -> onUpdateSettings { it.copy(speechPitch = p) } },
                    valueRange = 0.75f..1.35f
                )

                Text("Volume Suara: ${(settings.voiceVolume * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.voiceVolume,
                    onValueChange = { v -> onUpdateSettings { it.copy(voiceVolume = v) } },
                    valueRange = 0.1f..1.0f
                )

                Text("Jeda Bicara: ${settings.speechPauseMs} ms", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = settings.speechPauseMs.toFloat(),
                    onValueChange = { ms -> onUpdateSettings { it.copy(speechPauseMs = ms.roundToInt()) } },
                    valueRange = 0f..1000f
                )

                OutlinedTextField(
                    value = testPhrase,
                    onValueChange = { testPhrase = it },
                    label = { Text("Teks Uji Suara") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { onTestCustomVoice(testPhrase) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.VolumeUp, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Putar Uji Suara Arin")
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Palette, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("UI Builder • Tema & Gaya Antarmuka", style = MaterialTheme.typography.titleMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode.name,
                            onClick = { onUpdateSettings { it.copy(themeMode = mode.name) } },
                            label = { Text(mode.name) }
                        )
                    }
                }
                Text("Gaya Aksen UI:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("COSMIC_NEON", "AURORA_CYAN", "SOFT_PASTEL").forEach { style ->
                        FilterChip(
                            selected = settings.uiAccentStyle == style,
                            onClick = { onUpdateSettings { it.copy(uiAccentStyle = style) } },
                            label = { Text(style.replace('_', ' ')) }
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun AlfaDebuggerTab(
    diagnosisReport: DiagnosisReport?,
    systemLogs: List<String>,
    onRunDiagnosis: () -> Unit,
    onRepairSystem: () -> Unit,
    onRunOptimization: () -> Unit,
    onClearLogs: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Debugger, Self-Diagnosis & Auto Optimization", style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = onRunDiagnosis, modifier = Modifier.weight(1f)) {
                            Text("Diagnosa")
                        }
                        OutlinedButton(onClick = onRepairSystem, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Build, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Perbaiki")
                        }
                        OutlinedButton(onClick = onRunOptimization, modifier = Modifier.weight(1f)) {
                            Text("Optimasi")
                        }
                    }
                }
            }
        }

        diagnosisReport?.let { report ->
            items(report.checks) { c ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 1.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("${if (c.ok) "✅" else "⚠️"} ${c.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(c.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("System Logs (${systemLogs.size})", style = MaterialTheme.typography.titleMedium)
                TextButton(onClick = onClearLogs) { Text("Bersihkan Log") }
            }
        }

        if (systemLogs.isEmpty()) {
            item {
                Text("Belum ada entri log.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            items(systemLogs) { line ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(line, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp))
                }
            }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun AlfaVersionControlTab(
    brainModules: List<BrainModuleEntity>,
    versions: List<AlfaStudioVersionRecord>,
    onCreateSnapshot: (String, String) -> Unit,
    onRestoreSnapshot: (AlfaStudioVersionRecord) -> Unit
) {
    var versionTag by remember { mutableStateOf("v8.0.${versions.size + 1}") }
    var summary by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Build System & Version Control", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Buat snapshot konfigurasi, voice identity, dan ${brainModules.size} modul otak kapan saja tanpa rebuild APK.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = versionTag,
                        onValueChange = { versionTag = it },
                        label = { Text("Tag Versi (mis. v8.0.1)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("Catatan Perubahan Build") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            onCreateSnapshot(versionTag, summary.ifBlank { "Snapshot Alfa.Studio" })
                            summary = ""
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("alfa_create_snapshot_button")
                    ) {
                        Text("Simpan Build Snapshot")
                    }
                }
            }
        }

        item {
            Text("Riwayat Versi (${versions.size})", style = MaterialTheme.typography.titleMedium)
        }

        items(versions, key = { it.snapshotFileName }) { rec ->
            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${rec.versionTag} • ${rec.moduleCount} modul", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(rec.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { onRestoreSnapshot(rec) }) {
                        Icon(Icons.Default.Restore, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Restore")
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun AlfaDevAssistantTab(
    reply: String,
    isThinking: Boolean,
    onAsk: (String) -> Unit
) {
    var prompt by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("AI Development Assistant", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tanyakan ide modul baru, aturan MCI, optimasi memori 100GB, atau arsitektur Arin langsung ke asisten pengembang.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Tulis pertanyaan developer…") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        if (prompt.isNotBlank()) {
                            onAsk(prompt)
                        }
                    },
                    enabled = !isThinking && prompt.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("alfa_ask_assistant_button")
                ) {
                    if (isThinking) {
                        CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(18.dp).width(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Menganalisis…")
                    } else {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tanya AI Dev Assistant")
                    }
                }
            }
        }

        if (reply.isNotBlank()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Text(
                    text = reply,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
    }
}
