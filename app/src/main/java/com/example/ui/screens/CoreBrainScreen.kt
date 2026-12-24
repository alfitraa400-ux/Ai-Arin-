package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.BrainModuleEntity
import com.example.data.local.DiagnosisLogEntity
import com.example.model.ArinCoreCatalog
import com.example.model.DiagnosisReport

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CoreBrainScreen(
    otakJsonPreview: String,
    brainModules: List<BrainModuleEntity> = emptyList(),
    diagnosisReport: DiagnosisReport? = null,
    diagnosisLogs: List<DiagnosisLogEntity> = emptyList(),
    systemNotice: String? = null,
    onClearSystemNotice: () -> Unit = {},
    onToggleModule: (Int, Boolean) -> Unit = { _, _ -> },
    onEditModule: (Int, String, String, String, String) -> Unit = { _, _, _, _, _ -> },
    onAddCustomModule: (String, String, String, String) -> Unit = { _, _, _, _ -> },
    onDeleteCustomModule: (Int) -> Unit = {},
    onRunDiagnosis: () -> Unit = {},
    onRepairConfig: () -> Unit = {},
    onRefreshJson: () -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("171+ Modul Otak", "MCI & ArinAI/", "Self-Diagnosis")

    var searchQuery by remember { mutableStateOf("") }
    var showAddModuleDialog by remember { mutableStateOf(false) }
    var editingModule by remember { mutableStateOf<BrainModuleEntity?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(systemNotice) {
        if (!systemNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(systemNotice)
            onClearSystemNotice()
        }
    }

    val filteredBrains = remember(brainModules, searchQuery) {
        if (searchQuery.isBlank()) brainModules
        else brainModules.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.category.contains(searchQuery, ignoreCase = true) ||
                it.moduleId.toString() == searchQuery.trim()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Otak AI, Evolusi & Diagnosis") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("brain_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                actions = {
                    IconButton(onClick = { showAddModuleDialog = true }, modifier = Modifier.testTag("add_custom_module_button")) {
                        Icon(Icons.Default.Add, contentDescription = "Tambah Modul Evolusi")
                    }
                    IconButton(onClick = onRefreshJson, modifier = Modifier.testTag("refresh_otak_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Segarkan JSON")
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
                    .widthIn(max = 700.dp)
                    .fillMaxSize()
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = {
                                selectedTab = idx
                                if (idx == 2 && diagnosisReport == null) onRunDiagnosis()
                            },
                            text = { Text(title, maxLines = 1) }
                        )
                    }
                }

                when (selectedTab) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        val activeCount = brainModules.count { it.enabled }
                                        Text(
                                            text = "Evolution Engine • $activeCount/${brainModules.size} Modul Aktif",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Aktifkan, matikan, edit aturan, atau tambah modul baru secara langsung tanpa membuat ulang aplikasi.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Button(
                                            onClick = { showAddModuleDialog = true },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Tambah Modul Otak Baru (Evolution Engine)")
                                        }
                                    }
                                }
                            }

                            item {
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = { Text("Cari Modul (1–${brainModules.size})…") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("core_brain_search_input")
                                )
                            }

                            items(filteredBrains, key = { it.moduleId }) { brain ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "#${brain.moduleId} • ${brain.name}${if (brain.isCustom) " (Kustom)" else ""}",
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            Text(
                                                "${brain.category} • v${brain.version}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            if (brain.description.isNotBlank()) {
                                                Text(
                                                    brain.description,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (brain.customPromptRule.isNotBlank()) {
                                                Text(
                                                    "Aturan: ${brain.customPromptRule}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.secondary
                                                )
                                            }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(onClick = { editingModule = brain }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit modul")
                                            }
                                            if (brain.isCustom) {
                                                IconButton(onClick = { onDeleteCustomModule(brain.moduleId) }) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Hapus modul kustom")
                                                }
                                            }
                                            Switch(
                                                checked = brain.enabled,
                                                onCheckedChange = { onToggleModule(brain.moduleId, it) },
                                                modifier = Modifier.testTag("module_switch_${brain.moduleId}")
                                            )
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(20.dp)) }
                        }
                    }

                    1 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text("MCI (Main Core Intelligence) & Struktur ArinAI/", style = MaterialTheme.typography.titleMedium)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = """
                                                ArinAI/ (20 Folder Super Core)
                                                ├── Core/        (Workspace & Auto Start)
                                                ├── MCI/         (10 Tahap Alur Berpikir)
                                                ├── Brain/       (171+ Modul • Drama & Film)
                                                ├── Agent/       (Agent Brain & Eksekutor)
                                                ├── Tasks/       (Task Brain & Penjadwalan)
                                                ├── Memory/      (/ArinMemory Target 100GB)
                                                ├── Learning/    (Auto-Learning & Koreksi)
                                                ├── Knowledge/   (Umum, Tekno, Bahasa, Proyek)
                                                ├── Voice/       (Arin Voice, STT, TTS & Vol)
                                                ├── Vision/      (Gambar, OCR & Dokumen)
                                                ├── Internet/    (Google Search Grounding)
                                                ├── Plugins/     (8 Alat + Task Manager)
                                                ├── Security/    (AES-GCM & Kontrol Izin)
                                                ├── Config/      (mci_config & modules.json)
                                                ├── Database/    (SQLite Room v5 + JSON)
                                                ├── Cache/       (Auto Optimization Cache)
                                                ├── Logs/        (System & Diagnosis Logs)
                                                ├── Backup/      (Arsip GZIP Terenkripsi)
                                                ├── ServerHub/   (Sinkronisasi ArinServer/)
                                                └── AlfaStudio/  (Version Snapshot & Builder)
                                            """.trimIndent(),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                    }
                                }
                            }

                            item {
                                Text("Mesin Pemrosesan Hybrid", style = MaterialTheme.typography.titleMedium)
                            }
                            items(ArinCoreCatalog.providers) { provider ->
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Icon(
                                            imageVector = if (provider.requiresFirebase) Icons.Default.CloudOff else Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                        Column(modifier = Modifier.padding(start = 10.dp)) {
                                            Text(provider.name, style = MaterialTheme.typography.titleMedium)
                                            Text(provider.statusLabel, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(provider.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }

                            item {
                                Text("Core Language Engine (5 Modul Aktif)", style = MaterialTheme.typography.titleMedium)
                            }
                            items(ArinCoreCatalog.languageEngines) { (name, desc) ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(name, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                        Text(desc, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }

                            item {
                                Text("Snapshot Database otak_arin.json", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = otakJsonPreview.take(2800),
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier
                                            .padding(12.dp)
                                            .testTag("otak_json_preview")
                                    )
                                }
                                Spacer(modifier = Modifier.height(20.dp))
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.HealthAndSafety, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Self-Diagnosis & Auto-Repair", style = MaterialTheme.typography.titleMedium)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Memeriksa folder /ArinMemory, ArinAI & ArinServer, status 171+ modul otak (termasuk Drama & Karakter Film), koneksi AI Online, Arin Voice, enkripsi, dan kuota memori 100 GB.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = onRunDiagnosis,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("run_diagnosis_button")
                                            ) {
                                                Icon(Icons.Default.HealthAndSafety, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Cek Sistem")
                                            }
                                            OutlinedButton(
                                                onClick = onRepairConfig,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("repair_config_button")
                                            ) {
                                                Icon(Icons.Default.Build, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Perbaiki")
                                            }
                                        }
                                    }
                                }
                            }

                            diagnosisReport?.let { report ->
                                item {
                                    Text(
                                        text = if (report.overallHealthy) "Status Sistem: SEHAT & SIAP ✅" else "Status Sistem: PERLU PERHATIAN ⚠️",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (report.overallHealthy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    )
                                }
                                items(report.checks) { check ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(14.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(
                                                imageVector = if (check.ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                                contentDescription = null,
                                                tint = if (check.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(check.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                                Text(check.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }

                            if (diagnosisLogs.isNotEmpty()) {
                                item {
                                    Text("Riwayat Laporan Diagnosis (${diagnosisLogs.size})", style = MaterialTheme.typography.titleMedium)
                                }
                                items(diagnosisLogs, key = { it.id }) { log ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "${if (log.healthy) "✅" else "⚠️"} ${log.summary}",
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(20.dp)) }
                        }
                    }
                }
            }
        }
    }

    if (showAddModuleDialog) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Modul Kustom") }
        var desc by remember { mutableStateOf("") }
        var rule by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddModuleDialog = false },
            title = { Text("Tambah Modul Baru (Evolution Engine)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Modul") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi Fungsi") })
                    OutlinedTextField(value = rule, onValueChange = { rule = it }, label = { Text("Aturan / Instruksi MCI") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        onAddCustomModule(name, category, desc, rule)
                        showAddModuleDialog = false
                    }
                }) { Text("Tambahkan") }
            },
            dismissButton = {
                TextButton(onClick = { showAddModuleDialog = false }) { Text("Batal") }
            }
        )
    }

    editingModule?.let { mod ->
        var name by remember(mod.moduleId) { mutableStateOf(mod.name) }
        var category by remember(mod.moduleId) { mutableStateOf(mod.category) }
        var desc by remember(mod.moduleId) { mutableStateOf(mod.description) }
        var rule by remember(mod.moduleId) { mutableStateOf(mod.customPromptRule) }
        AlertDialog(
            onDismissRequest = { editingModule = null },
            title = { Text("Edit Modul #${mod.moduleId}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Modul") }, singleLine = true)
                    OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Kategori") }, singleLine = true)
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deskripsi") })
                    OutlinedTextField(value = rule, onValueChange = { rule = it }, label = { Text("Aturan / Prompt Kustom") })
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditModule(mod.moduleId, name, category, desc, rule)
                    editingModule = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { editingModule = null }) { Text("Batal") }
            }
        )
    }
}
