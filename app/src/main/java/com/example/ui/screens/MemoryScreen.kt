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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.KnowledgeEntryEntity
import com.example.data.local.LearnedKnowledgeEntity
import com.example.data.local.UserMemoryEntity
import com.example.model.MemoryStorageStats
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemoryScreen(
    memories: List<UserMemoryEntity>,
    learnedKnowledge: List<LearnedKnowledgeEntity>,
    knowledgeEntries: List<KnowledgeEntryEntity> = emptyList(),
    settings: CharacterSettingsEntity?,
    storageStats: MemoryStorageStats? = null,
    backupFiles: List<File> = emptyList(),
    systemNotice: String? = null,
    onClearSystemNotice: () -> Unit = {},
    onBack: () -> Unit,
    onToggleMemoryConsent: (Boolean) -> Unit,
    onAddMemory: (String, String, Int) -> Unit,
    onEditMemory: (Long, String, String, Int) -> Unit = { _, _, _, _ -> },
    onDeleteMemory: (Long) -> Unit,
    onTeachWord: (String, String) -> Unit,
    onDeleteWord: (Long) -> Unit,
    onAddKnowledge: (String, String, String) -> Unit = { _, _, _ -> },
    onLearnFromApi: (String, String) -> Unit = { _, _ -> },
    isLearningFromApi: Boolean = false,
    onDeleteKnowledge: (Long) -> Unit = {},
    onCompressMemory: () -> Unit = {},
    onCleanupMemories: () -> Unit = {},
    onCreateBackup: () -> Unit = {},
    onExportBackup: () -> Unit = {},
    onImportBackup: () -> Unit = {},
    onRestoreBackup: (File) -> Unit = {},
    onRefreshStats: () -> Unit = {},
    onClearChat: () -> Unit,
    onClearMemories: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Memori & Kata", "Knowledge Vault", "100GB & Backup")

    val categories = listOf("Nama", "Hobi", "Pekerjaan", "Kebiasaan", "Kesukaan", "Gaya Bicara", "Proyek", "Catatan")
    var selectedCategory by remember { mutableStateOf("Hobi") }
    var selectedPriority by remember { mutableIntStateOf(3) }
    var memoryContent by remember { mutableStateOf("") }
    var searchQuery by remember { mutableStateOf("") }
    var filterCategory by remember { mutableStateOf("Semua") }
    var highPriorityOnly by remember { mutableStateOf(false) }

    var editingMemory by remember { mutableStateOf<UserMemoryEntity?>(null) }

    var triggerPhrase by remember { mutableStateOf("") }
    var responsePhrase by remember { mutableStateOf("") }

    val knowledgeDomains = listOf("Umum", "Teknologi", "Bahasa", "Sains", "Drama & Film", "Data Pengguna", "Proyek Pengguna", "Internet")
    var selectedDomain by remember { mutableStateOf("Umum") }
    var knowledgeTitle by remember { mutableStateOf("") }
    var knowledgeBody by remember { mutableStateOf("") }
    var apiStudyTopic by remember { mutableStateOf("") }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        onRefreshStats()
    }

    LaunchedEffect(systemNotice) {
        if (!systemNotice.isNullOrBlank()) {
            snackbarHostState.showSnackbar(systemNotice)
            onClearSystemNotice()
        }
    }

    val filteredMemories = remember(memories, searchQuery, filterCategory, highPriorityOnly) {
        memories.filter { mem ->
            val matchQuery = searchQuery.isBlank() ||
                mem.content.contains(searchQuery, ignoreCase = true) ||
                mem.category.contains(searchQuery, ignoreCase = true)
            val matchCat = filterCategory == "Semua" || mem.category.equals(filterCategory, ignoreCase = true)
            val matchPrio = !highPriorityOnly || mem.priority >= 4
            matchQuery && matchCat && matchPrio
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Memory & Knowledge Engine") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("memory_back_button")) {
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
                    .widthIn(max = 700.dp)
                    .fillMaxSize()
            ) {
                PrimaryTabRow(selectedTabIndex = selectedTab) {
                    tabs.forEachIndexed { idx, title ->
                        Tab(
                            selected = selectedTab == idx,
                            onClick = { selectedTab = idx },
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
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Auto Learning & Izin Memori", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "Arin otomatis belajar dari chat, suara, gambar, file, dan koreksimu jika izin ini aktif.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Switch(
                                            checked = settings?.memoryConsent ?: true,
                                            onCheckedChange = onToggleMemoryConsent,
                                            modifier = Modifier.testTag("memory_consent_switch")
                                        )
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Psychology, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Tambah Memori Prioritas", style = MaterialTheme.typography.titleMedium)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            categories.forEach { cat ->
                                                FilterChip(
                                                    selected = selectedCategory == cat,
                                                    onClick = { selectedCategory = cat },
                                                    label = { Text(cat) }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("Prioritas:", style = MaterialTheme.typography.labelLarge)
                                            (1..5).forEach { p ->
                                                FilterChip(
                                                    selected = selectedPriority == p,
                                                    onClick = { selectedPriority = p },
                                                    label = { Text("$p⭐") }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = memoryContent,
                                            onValueChange = { memoryContent = it },
                                            label = { Text("Isi $selectedCategory") },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("memory_content_input")
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                if (memoryContent.isNotBlank()) {
                                                    onAddMemory(selectedCategory, memoryContent, selectedPriority)
                                                    memoryContent = ""
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("memory_save_button")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Simpan ke Memori Arin")
                                        }
                                    }
                                }
                            }

                            item {
                                Text("Cari & Filter Memori (${filteredMemories.size}/${memories.size})", style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    label = { Text("Search Memory…") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("memory_search_input")
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = highPriorityOnly,
                                        onClick = { highPriorityOnly = !highPriorityOnly },
                                        label = { Text("Prioritas Tinggi (4-5⭐)") }
                                    )
                                    (listOf("Semua") + categories).forEach { cat ->
                                        FilterChip(
                                            selected = filterCategory == cat,
                                            onClick = { filterCategory = cat },
                                            label = { Text(cat) }
                                        )
                                    }
                                }
                            }

                            if (filteredMemories.isEmpty()) {
                                item {
                                    Text(
                                        "Belum ada memori yang cocok dengan filter.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                items(filteredMemories, key = { "mem_${it.id}" }) { mem ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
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
                                                Text(
                                                    "${mem.category} • P${mem.priority}⭐ • ${mem.sourceType}${if (mem.isCompressed) " • Terarsip" else ""}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Text(mem.content, style = MaterialTheme.typography.bodyLarge)
                                            }
                                            IconButton(onClick = { editingMemory = mem }) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit memori")
                                            }
                                            IconButton(onClick = { onDeleteMemory(mem.id) }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Hapus memori")
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.School, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Ajari Kata / Koreksi (/ArinMemory/Words)", style = MaterialTheme.typography.titleMedium)
                                        }
                                        Spacer(modifier = Modifier.height(10.dp))
                                        OutlinedTextField(
                                            value = triggerPhrase,
                                            onValueChange = { triggerPhrase = it },
                                            label = { Text("Kata Kunci / Pertanyaan") },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("teach_trigger_input")
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = responsePhrase,
                                            onValueChange = { responsePhrase = it },
                                            label = { Text("Jawaban Arin") },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("teach_response_input")
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                if (triggerPhrase.isNotBlank() && responsePhrase.isNotBlank()) {
                                                    onTeachWord(triggerPhrase, responsePhrase)
                                                    triggerPhrase = ""
                                                    responsePhrase = ""
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("teach_save_button")
                                        ) {
                                            Text("Ajarkan ke Auto-Learning System")
                                        }
                                    }
                                }
                            }

                            items(learnedKnowledge, key = { "learn_${it.id}" }) { item ->
                                Card(
                                    shape = RoundedCornerShape(14.dp),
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
                                            Text("\"${item.triggerPhrase}\" (${item.sourceType})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                                            Text(item.responseText, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        IconButton(onClick = { onDeleteWord(item.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Hapus kosakata")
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
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f))
                                ) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            "Belajar Otomatis dari API Key",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "Setiap jawaban AI Online otomatis dirangkum dan disimpan ke SQLite, /ArinMemory/Knowledge, dan ArinServer/KnowledgeDB agar Arin makin pintar bahkan saat offline.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        OutlinedTextField(
                                            value = apiStudyTopic,
                                            onValueChange = { apiStudyTopic = it },
                                            label = { Text("Topik untuk dipelajari Arin (cth: Drama Film, Fisika)") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("api_study_topic_input")
                                        )
                                        Button(
                                            onClick = {
                                                if (apiStudyTopic.isNotBlank()) {
                                                    onLearnFromApi(selectedDomain, apiStudyTopic)
                                                    apiStudyTopic = ""
                                                }
                                            },
                                            enabled = !isLearningFromApi && apiStudyTopic.isNotBlank(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("api_study_button")
                                        ) {
                                            if (isLearningFromApi) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(18.dp),
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text("Arin sedang belajar dari API…")
                                            } else {
                                                Text("Pelajari dari API & Simpan ke Otak")
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text("Tambah ke Knowledge Engine", style = MaterialTheme.typography.titleMedium)
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            knowledgeDomains.forEach { d ->
                                                FilterChip(
                                                    selected = selectedDomain == d,
                                                    onClick = { selectedDomain = d },
                                                    label = { Text(d) }
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = knowledgeTitle,
                                            onValueChange = { knowledgeTitle = it },
                                            label = { Text("Judul Pengetahuan / Proyek") },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = knowledgeBody,
                                            onValueChange = { knowledgeBody = it },
                                            label = { Text("Isi Pengetahuan") },
                                            minLines = 3,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Button(
                                            onClick = {
                                                if (knowledgeTitle.isNotBlank() && knowledgeBody.isNotBlank()) {
                                                    onAddKnowledge(selectedDomain, knowledgeTitle, knowledgeBody)
                                                    knowledgeTitle = ""
                                                    knowledgeBody = ""
                                                }
                                            },
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text("Simpan ke /ArinMemory/Knowledge")
                                        }
                                    }
                                }
                            }

                            item {
                                Text("Basis Pengetahuan Tersimpan (${knowledgeEntries.size})", style = MaterialTheme.typography.titleMedium)
                            }

                            items(knowledgeEntries, key = { "know_${it.id}" }) { entry ->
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
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${entry.domain} • ${entry.source}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(entry.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(entry.content, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        IconButton(onClick = { onDeleteKnowledge(entry.id) }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Hapus pengetahuan")
                                        }
                                    }
                                }
                            }
                            item { Spacer(modifier = Modifier.height(20.dp)) }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Spacer(modifier = Modifier.height(6.dp))
                                val usedBytes = storageStats?.usedBytes ?: 0L
                                val quotaBytes = storageStats?.targetQuotaBytes ?: com.example.model.ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES
                                val usedMb = usedBytes / (1024.0 * 1024.0)
                                val progress = (usedBytes.toFloat() / quotaBytes.toFloat()).coerceIn(0.01f, 1f)

                                Card(
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Storage, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Memory Manager (Target 100 GB)", style = MaterialTheme.typography.titleMedium)
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = String.format("Terpakai: %.2f MB / 102.400 MB (100 GB)", usedMb),
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        LinearProgressIndicator(
                                            progress = { progress },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = "Item Terkompresi: ${storageStats?.compressedCount ?: 0} • Auto Save & Auto Backup Aktif",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        storageStats?.memoryBuckets?.let { b ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "☁️ Database Memori Arin (100 GB) • 🔗 Belajar Otomatis",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("Nama Penonton: ${b.namaPenontonCount}", style = MaterialTheme.typography.labelMedium)
                                                        Text("Riwayat Chat: ${b.riwayatChatCount}", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Text("Kebiasaan: ${b.kebiasaanPenggunaCount}", style = MaterialTheme.typography.labelMedium)
                                                        Text("Chat Penting: ${b.importantChatCount}", style = MaterialTheme.typography.labelMedium)
                                                    }
                                                    Text(
                                                        text = "Pola Belajar Otomatis: ${b.autoLearnedCount} tersimpan • Data LIVE: ${b.liveMemoryCount}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                        }
                                        OutlinedButton(
                                            onClick = onCleanupMemories,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("cleanup_memories_button")
                                        ) {
                                            Text("Hapus Spam & Gabungkan Memori Mirip")
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = onCompressMemory,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("compress_memory_button")
                                            ) {
                                                Icon(Icons.Default.Compress, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Kompres Memori")
                                            }
                                            Button(
                                                onClick = onCreateBackup,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("create_backup_button")
                                            ) {
                                                Icon(Icons.Default.Backup, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Backup Sekarang")
                                            }
                                        }
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedButton(
                                                onClick = onExportBackup,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("export_backup_button")
                                            ) {
                                                Icon(Icons.Default.Backup, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Simpan ke HP")
                                            }
                                            OutlinedButton(
                                                onClick = onImportBackup,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("import_backup_button")
                                            ) {
                                                Icon(Icons.Default.Restore, contentDescription = null)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Impor dari HP")
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Text("Folder /ArinMemory (${storageStats?.arinMemoryFolders?.size ?: 11} Direktori)", style = MaterialTheme.typography.titleMedium)
                            }

                            items(storageStats?.arinMemoryFolders.orEmpty()) { folder ->
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text(folder.path, style = MaterialTheme.typography.labelLarge)
                                                Text("${folder.fileCount} file", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Text("${folder.sizeBytes / 1024} KB", style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }

                            item {
                                Text("Arsip & Restore Backup (${backupFiles.size})", style = MaterialTheme.typography.titleMedium)
                            }

                            if (backupFiles.isEmpty()) {
                                item {
                                    Text(
                                        "Belum ada file backup. Ketuk \"Backup Sekarang\" untuk menyimpan snapshot terenkripsi.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                items(backupFiles, key = { it.name }) { file ->
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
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
                                                Text(file.name, style = MaterialTheme.typography.labelLarge)
                                                Text("${file.length() / 1024.coerceAtLeast(1)} KB • ${if (file.name.contains("arinbak")) "Terenkripsi AES-GCM" else "GZIP/JSON"}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            TextButton(onClick = { onRestoreBackup(file) }) {
                                                Icon(Icons.Default.Restore, contentDescription = null)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Restore")
                                            }
                                        }
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onClearChat,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("clear_chat_button")
                                    ) {
                                        Text("Hapus Riwayat Chat")
                                    }
                                    OutlinedButton(
                                        onClick = onClearMemories,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("clear_memories_button")
                                    ) {
                                        Text("Reset Memori")
                                    }
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    editingMemory?.let { mem ->
        var editCat by remember(mem.id) { mutableStateOf(mem.category) }
        var editText by remember(mem.id) { mutableStateOf(mem.content) }
        var editPrio by remember(mem.id) { mutableIntStateOf(mem.priority) }
        AlertDialog(
            onDismissRequest = { editingMemory = null },
            title = { Text("Edit Memori") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editCat,
                        onValueChange = { editCat = it },
                        label = { Text("Kategori") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = editText,
                        onValueChange = { editText = it },
                        label = { Text("Isi Memori") },
                        minLines = 2
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..5).forEach { p ->
                            FilterChip(
                                selected = editPrio == p,
                                onClick = { editPrio = p },
                                label = { Text("$p⭐") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = {
                    onEditMemory(mem.id, editCat, editText, editPrio)
                    editingMemory = null
                }) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingMemory = null }) {
                    Text("Batal")
                }
            }
        )
    }
}
