package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TaskAlt
import androidx.compose.material.icons.filled.Translate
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
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.example.arinai.core.ArinWorkspaceManager
import com.example.data.local.PluginItemEntity
import com.example.model.ArinClockSnapshot
import com.example.model.PluginType
import kotlinx.coroutines.launch
import java.io.File
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginHubScreen(
    clock: ArinClockSnapshot,
    pluginItems: List<PluginItemEntity>,
    translatorResult: String,
    workspaceManager: ArinWorkspaceManager,
    systemNotice: String? = null,
    onClearSystemNotice: () -> Unit = {},
    onAddPluginItem: (String, String, String, String) -> Unit,
    onTogglePluginDone: (Long, Boolean) -> Unit,
    onDeletePluginItem: (Long) -> Unit,
    onTranslate: (String, String) -> Unit,
    onBack: () -> Unit
) {
    var activePlugin by remember { mutableStateOf(PluginType.CALENDAR) }
    val snackbarHostState = remember { SnackbarHostState() }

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
                title = { Text("Plugin Engine Arin (8 Modul)") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("plugins_back_button")) {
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
                    .padding(horizontal = 16.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PluginType.entries.forEach { plugin ->
                        FilterChip(
                            selected = activePlugin == plugin,
                            onClick = { activePlugin = plugin },
                            leadingIcon = {
                                val icon = when (plugin) {
                                    PluginType.CALENDAR -> Icons.Default.CalendarToday
                                    PluginType.NOTES -> Icons.Default.Description
                                    PluginType.REMINDERS -> Icons.Default.NotificationsActive
                                    PluginType.TASK_MANAGER -> Icons.Default.TaskAlt
                                    PluginType.CALCULATOR -> Icons.Default.Calculate
                                    PluginType.TRANSLATOR -> Icons.Default.Translate
                                    PluginType.BROWSER -> Icons.Default.Language
                                    PluginType.FILE_MANAGER -> Icons.Default.Folder
                                }
                                Icon(icon, contentDescription = null)
                            },
                            label = { Text(plugin.title) },
                            modifier = Modifier.testTag("plugin_chip_${plugin.name.lowercase()}")
                        )
                    }
                }

                when (activePlugin) {
                    PluginType.CALENDAR -> CalendarPluginView(clock)
                    PluginType.NOTES -> NotesAndRemindersPluginView(
                        type = "NOTE",
                        items = pluginItems.filter { it.type == "NOTE" },
                        onAdd = { title, body, _ -> onAddPluginItem("NOTE", title, body, "") },
                        onToggleDone = onTogglePluginDone,
                        onDelete = onDeletePluginItem
                    )
                    PluginType.REMINDERS -> NotesAndRemindersPluginView(
                        type = "REMINDER",
                        items = pluginItems.filter { it.type == "REMINDER" },
                        onAdd = { title, body, schedule -> onAddPluginItem("REMINDER", title, body, schedule) },
                        onToggleDone = onTogglePluginDone,
                        onDelete = onDeletePluginItem
                    )
                    PluginType.TASK_MANAGER -> NotesAndRemindersPluginView(
                        type = "TASK",
                        items = pluginItems.filter { it.type == "TASK" },
                        onAdd = { title, body, schedule -> onAddPluginItem("TASK", title, body, schedule) },
                        onToggleDone = onTogglePluginDone,
                        onDelete = onDeletePluginItem
                    )
                    PluginType.CALCULATOR -> CalculatorPluginView()
                    PluginType.TRANSLATOR -> TranslatorPluginView(
                        translatorResult = translatorResult,
                        onTranslate = onTranslate
                    )
                    PluginType.BROWSER -> BrowserPluginView()
                    PluginType.FILE_MANAGER -> FileManagerPluginView(workspaceManager)
                }
            }
        }
    }
}

@Composable
private fun CalendarPluginView(clock: ArinClockSnapshot) {
    val cal = remember { Calendar.getInstance() }
    val year = cal.get(Calendar.YEAR)
    val month = cal.get(Calendar.MONTH) + 1
    val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
    val today = cal.get(Calendar.DAY_OF_MONTH)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("${clock.dayOfWeek}, ${clock.formattedDate}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("Waktu Sekarang: ${clock.formattedTime} (${clock.zoneLabel})", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.height(12.dp))
                Text("Bulan $month / $year", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))

                val weeks = (1..daysInMonth).chunked(7)
                weeks.forEach { week ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        week.forEach { day ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (day == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        color = if (day == today) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        fontWeight = if (day == today) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            }
                        }
                        repeat(7 - week.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotesAndRemindersPluginView(
    type: String,
    items: List<PluginItemEntity>,
    onAdd: (String, String, String) -> Unit,
    onToggleDone: (Long, Boolean) -> Unit,
    onDelete: (Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var content by remember { mutableStateOf("") }
    var schedule by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        when (type) {
                            "NOTE" -> "Buat Catatan Baru"
                            "TASK" -> "Buat Tugas Baru (Task Manager)"
                            else -> "Buat Pengingat Baru"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Judul") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = {
                            Text(
                                when (type) {
                                    "NOTE" -> "Isi Catatan"
                                    "TASK" -> "Langkah / Detail Tugas"
                                    else -> "Detail Pengingat"
                                }
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (type == "REMINDER" || type == "TASK") {
                        OutlinedTextField(
                            value = schedule,
                            onValueChange = { schedule = it },
                            label = { Text("Waktu / Target (mis. Besok 08:00)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = {
                            if (title.isNotBlank() || content.isNotBlank()) {
                                onAdd(title, content, schedule)
                                title = ""
                                content = ""
                                schedule = ""
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            when (type) {
                                "NOTE" -> "Simpan Catatan"
                                "TASK" -> "Tambah Tugas"
                                else -> "Tambah Pengingat"
                            }
                        )
                    }
                }
            }
        }

        items(items, key = { it.id }) { item ->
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
                    if (type == "REMINDER" || type == "TASK") {
                        IconButton(onClick = { onToggleDone(item.id, !item.isDone) }) {
                            Icon(
                                imageVector = if (item.isDone) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = "Tandai selesai",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleMedium,
                            textDecoration = if (item.isDone) TextDecoration.LineThrough else TextDecoration.None
                        )
                        if (item.content.isNotBlank()) {
                            Text(item.content, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (item.scheduleText.isNotBlank()) {
                            Text("⏰ ${item.scheduleText}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    IconButton(onClick = { onDelete(item.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Hapus")
                    }
                }
            }
        }
        item { Spacer(modifier = Modifier.height(20.dp)) }
    }
}

@Composable
private fun CalculatorPluginView() {
    var expr by remember { mutableStateOf("") }
    var result by remember { mutableStateOf("0") }

    fun evaluate(raw: String): String {
        return runCatching {
            val sanitized = raw.replace("×", "*").replace("÷", "/").replace(" ", "")
            if (sanitized.isBlank()) return "0"
            val value = evalSimpleMath(sanitized)
            if (value % 1.0 == 0.0) value.toLong().toString() else String.format("%.4f", value).trimEnd('0').trimEnd('.')
        }.getOrElse { "Format belum valid" }
    }

    val rows = listOf(
        listOf("7", "8", "9", "÷"),
        listOf("4", "5", "6", "×"),
        listOf("1", "2", "3", "-"),
        listOf("C", "0", ".", "+")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Kalkulator Pintar Arin", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = expr,
                    onValueChange = {
                        expr = it
                        result = evaluate(it)
                    },
                    label = { Text("Ekspresi (mis. 125*4+50)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "= $result",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(12.dp))
                rows.forEach { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        r.forEach { btn ->
                            OutlinedButton(
                                onClick = {
                                    if (btn == "C") {
                                        expr = ""
                                        result = "0"
                                    } else {
                                        expr += btn
                                        result = evaluate(expr)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                            ) {
                                Text(btn, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { result = evaluate(expr) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Hitung (=)")
                }
            }
        }
    }
}

private fun evalSimpleMath(expr: String): Double {
    return object {
        var pos = -1
        var ch = 0

        fun nextChar() { ch = if (++pos < expr.length) expr[pos].code else -1 }

        fun eat(charToEat: Int): Boolean {
            while (ch == ' '.code) nextChar()
            if (ch == charToEat) {
                nextChar()
                return true
            }
            return false
        }

        fun parse(): Double {
            nextChar()
            val res = parseExpression()
            if (pos < expr.length) throw IllegalArgumentException("Trailing chars")
            return res
        }

        fun parseExpression(): Double {
            var x = parseTerm()
            while (true) {
                x = when {
                    eat('+'.code) -> x + parseTerm()
                    eat('-'.code) -> x - parseTerm()
                    else -> return x
                }
            }
        }

        fun parseTerm(): Double {
            var x = parseFactor()
            while (true) {
                x = when {
                    eat('*'.code) -> x * parseFactor()
                    eat('/'.code) -> x / parseFactor()
                    else -> return x
                }
            }
        }

        fun parseFactor(): Double {
            if (eat('+'.code)) return parseFactor()
            if (eat('-'.code)) return -parseFactor()
            val startPos = pos
            val x: Double
            if (eat('('.code)) {
                x = parseExpression()
                eat(')'.code)
            } else if ((ch in '0'.code..'9'.code) || ch == '.'.code) {
                while ((ch in '0'.code..'9'.code) || ch == '.'.code) nextChar()
                x = expr.substring(startPos, pos).toDouble()
            } else {
                throw IllegalArgumentException("Unexpected char")
            }
            return x
        }
    }.parse()
}

@Composable
private fun TranslatorPluginView(
    translatorResult: String,
    onTranslate: (String, String) -> Unit
) {
    var sourceText by remember { mutableStateOf("") }
    var targetLang by remember { mutableStateOf("Inggris") }
    val langs = listOf("Inggris", "Jepang", "Korea", "Arab", "Mandarin", "Jawa", "Sunda")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Penerjemah Multi-Bahasa Arin", style = MaterialTheme.typography.titleMedium)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    langs.forEach { lang ->
                        FilterChip(
                            selected = targetLang == lang,
                            onClick = { targetLang = lang },
                            label = { Text(lang) }
                        )
                    }
                }
                OutlinedTextField(
                    value = sourceText,
                    onValueChange = { sourceText = it },
                    label = { Text("Teks yang ingin diterjemahkan") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = { onTranslate(sourceText, targetLang) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Translate, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Terjemahkan ke $targetLang")
                }
                if (translatorResult.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = translatorResult,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserPluginView() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val internetEngine = remember(context) { com.example.data.ai.ArinInternetEngine(context.applicationContext) }
    var netStatus by remember { mutableStateOf(internetEngine.checkConnectivity()) }
    var queryOrUrl by remember { mutableStateOf("") }
    var isSearching by remember { mutableStateOf(false) }
    var liveResult by remember { mutableStateOf<com.example.data.ai.InternetSearchResult?>(null) }

    fun runInAppSearch(target: String) {
        val cleaned = target.trim()
        if (cleaned.isBlank() || isSearching) return
        isSearching = true
        netStatus = internetEngine.checkConnectivity()
        scope.launch {
            liveResult = internetEngine.searchLive(cleaned)
            isSearching = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Internet & Pencarian Web", style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (netStatus.isOnline) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ) {
                        Text(
                            text = if (netStatus.isOnline) "Online • ${netStatus.transportLabel}" else "Offline",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (netStatus.isOnline) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    netStatus.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = queryOrUrl,
                    onValueChange = { queryOrUrl = it },
                    label = { Text("Kata pencarian atau URL https://...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_query_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("Cuaca Jakarta", "Wikipedia Indonesia", "Berita teknologi").forEach { preset ->
                        FilterChip(
                            selected = queryOrUrl.equals(preset, ignoreCase = true),
                            onClick = {
                                queryOrUrl = preset
                                runInAppSearch(preset)
                            },
                            label = { Text(preset) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { runInAppSearch(queryOrUrl) },
                        enabled = queryOrUrl.isNotBlank() && !isSearching,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("browser_search_in_app_button")
                    ) {
                        if (isSearching) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSearching) "Mencari..." else "Cari via Arin")
                    }
                    OutlinedButton(
                        onClick = { netStatus = internetEngine.checkConnectivity() },
                        modifier = Modifier.testTag("browser_refresh_network_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Cek koneksi internet")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Cek")
                    }
                }
                OutlinedButton(
                    onClick = {
                        val trimmed = queryOrUrl.trim()
                        if (trimmed.isNotBlank()) {
                            val targetUri = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                                Uri.parse(trimmed)
                            } else {
                                Uri.parse("https://www.google.com/search?q=${Uri.encode(trimmed)}")
                            }
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, targetUri))
                            }
                        }
                    },
                    enabled = queryOrUrl.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("browser_open_external_button")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buka di Browser HP")
                }
            }
        }

        liveResult?.let { result ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (result.ok) "Hasil Internet (${result.providerUsed})" else "Status Pencarian",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (result.ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                    Text(
                        text = result.summary,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    result.sources.filter { it.url.startsWith("http") }.forEach { src ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url)))
                                    }
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = src.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    textDecoration = TextDecoration.Underline
                                )
                                if (src.snippet.isNotBlank()) {
                                    Text(
                                        text = src.snippet,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = src.provider,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FileManagerPluginView(workspaceManager: ArinWorkspaceManager) {
    val scope = rememberCoroutineScope()
    var currentDir by remember { mutableStateOf(workspaceManager.arinMemoryRoot) }
    var files by remember { mutableStateOf<List<File>>(emptyList()) }
    var previewFile by remember { mutableStateOf<Pair<String, String>?>(null) }

    LaunchedEffect(currentDir) {
        workspaceManager.ensureWorkspaceStructure()
        files = workspaceManager.listFilesInDirectory(currentDir)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = currentDir.absolutePath.startsWith(workspaceManager.arinMemoryRoot.absolutePath),
                onClick = { currentDir = workspaceManager.arinMemoryRoot },
                label = { Text("/ArinMemory") }
            )
            FilterChip(
                selected = currentDir.absolutePath.startsWith(workspaceManager.arinAiRoot.absolutePath),
                onClick = { currentDir = workspaceManager.arinAiRoot },
                label = { Text("ArinAI/") }
            )
            FilterChip(
                selected = currentDir.absolutePath.startsWith(workspaceManager.arinServerRoot.absolutePath),
                onClick = { currentDir = workspaceManager.arinServerRoot },
                label = { Text("ArinServer/") }
            )
            if (currentDir != workspaceManager.arinMemoryRoot &&
                currentDir != workspaceManager.arinAiRoot &&
                currentDir != workspaceManager.arinServerRoot
            ) {
                TextButton(onClick = { currentDir.parentFile?.let { currentDir = it } }) {
                    Text("⬆ Naik")
                }
            }
        }
        Text(
            text = "Lokasi: ${currentDir.name}",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(6.dp))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(files, key = { it.absolutePath }) { f ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (f.isDirectory) {
                                currentDir = f
                            } else {
                                scope.launch {
                                    val text = workspaceManager.readFilePreview(f)
                                    previewFile = f.name to text
                                }
                            }
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (f.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                contentDescription = null,
                                tint = if (f.isDirectory) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(f.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    if (f.isDirectory) "Folder (${f.listFiles()?.size ?: 0} item)" else "${f.length()} byte",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
            item { Spacer(modifier = Modifier.height(20.dp)) }
        }
    }

    previewFile?.let { (name, content) ->
        AlertDialog(
            onDismissRequest = { previewFile = null },
            title = { Text(name) },
            text = {
                Text(
                    text = content.ifBlank { "(File kosong)" },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { previewFile = null }) { Text("Tutup") }
            }
        )
    }
}
