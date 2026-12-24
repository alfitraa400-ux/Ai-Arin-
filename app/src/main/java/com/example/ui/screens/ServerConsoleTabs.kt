package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CharacterSettingsEntity
import com.example.server.HttpServerState
import com.example.ui.theme.CrownGold
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.StatusGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class EndpointSpec(
    val method: String,
    val path: String,
    val description: String,
    val sampleBody: String = ""
)

private val arinEndpoints = listOf(
    EndpointSpec("GET", "/status", "Status server, uptime, kuota 100GB & jumlah modul"),
    EndpointSpec("GET", "/health", "Cek kesehatan cepat (publik tanpa token)"),
    EndpointSpec("GET", "/folders", "Statistik folder ArinServer, ArinMemory, ArinAI"),
    EndpointSpec("GET", "/memories", "Ambil data memori tersimpan (?limit=50)"),
    EndpointSpec(
        "POST",
        "/memories",
        "Simpan memori baru ke SQLite & JSON",
        """{"category":"Catatan","content":"Halo dari klien API","priority":4}"""
    ),
    EndpointSpec("GET", "/knowledge", "Ambil daftar pengetahuan di KnowledgeDB"),
    EndpointSpec(
        "POST",
        "/knowledge",
        "Tambahkan pengetahuan baru ke KnowledgeDB",
        """{"domain":"Teknologi","title":"REST API","content":"Arin Server berjalan lokal di HTTP."}"""
    ),
    EndpointSpec("GET", "/modules", "Daftar seluruh 171+ modul otak"),
    EndpointSpec(
        "POST",
        "/modules/toggle",
        "Aktifkan/nonaktifkan modul berdasarkan moduleId",
        """{"moduleId":1,"enabled":true}"""
    ),
    EndpointSpec("GET", "/config", "Baca konfigurasi server & MCI (token disensor)"),
    EndpointSpec("GET", "/logs", "Baca log sistem terbaru (?limit=60)"),
    EndpointSpec("POST", "/backup", "Buat arsip backup baru di BackupServer"),
    EndpointSpec(
        "POST",
        "/chat",
        "Kirim prompt ke mesin MCI Arin via HTTP",
        """{"message":"Halo Arin, cek statusmu sekarang"}"""
    ),
    EndpointSpec("GET", "/emotion", "Ambil status emosi & parameter suara Arin saat ini"),
    EndpointSpec(
        "POST",
        "/emotion",
        "Ubah ekspresi/emosi Arin dari APK HP",
        """{"expression":"SAYANG"}"""
    ),
    EndpointSpec(
        "POST",
        "/tts",
        "Picu suara TTS Arin di perangkat Server",
        """{"text":"Halo semuanya, selamat datang di LIVE Arin!","expression":"KAGUM"}"""
    ),
    EndpointSpec("GET", "/live/status", "Status koneksi TikFinity, statistik LIVE & penonton diingat"),
    EndpointSpec(
        "POST",
        "/live/event",
        "Webhook TikFinity (Chat, Gift, Follow, Like) ke Otak AI Arin LIVE",
        """{"event":"chat","data":{"uniqueId":"raka","nickname":"Raka","comment":"Halo Arin, lagi bahas apa?"}}"""
    ),
    EndpointSpec(
        "POST",
        "/live/connect",
        "Hubungkan koneksi TikFinity WebSocket di Server",
        """{"wsUrl":"ws://127.0.0.1:21213/"}"""
    ),
    EndpointSpec("POST", "/live/disconnect", "Putus koneksi TikFinity WebSocket di Server")
)

@Composable
internal fun ServerApiTab(
    httpServerState: HttpServerState,
    endpointTestResult: String,
    endpointTestStatusCode: Int?,
    isTestingEndpoint: Boolean,
    onCopy: (String) -> Unit,
    onTestEndpoint: (method: String, path: String, bodyJson: String?) -> Unit
) {
    var selectedSpec by remember { mutableStateOf(arinEndpoints.first()) }
    var requestBody by remember { mutableStateOf(arinEndpoints.first().sampleBody) }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Uji Endpoint Langsung", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        arinEndpoints.forEach { spec ->
                            FilterChip(
                                selected = selectedSpec == spec,
                                onClick = {
                                    selectedSpec = spec
                                    requestBody = spec.sampleBody
                                },
                                label = {
                                    Text(
                                        "${spec.method} ${spec.path}",
                                        fontFamily = FontFamily.Monospace,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = "${selectedSpec.method} ${httpServerState.baseUrl}${selectedSpec.path}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = NeonCyan
                    )

                    if (selectedSpec.method == "POST") {
                        OutlinedTextField(
                            value = requestBody,
                            onValueChange = { requestBody = it },
                            label = { Text("JSON Request Body") },
                            minLines = 3,
                            maxLines = 6,
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("endpoint_body_input")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                onTestEndpoint(
                                    selectedSpec.method,
                                    selectedSpec.path,
                                    if (selectedSpec.method == "POST") requestBody else null
                                )
                            },
                            enabled = !isTestingEndpoint,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("test_endpoint_button")
                        ) {
                            if (isTestingEndpoint) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isTestingEndpoint) "Mengirim…" else "Kirim Request")
                        }
                        OutlinedButton(
                            onClick = {
                                val curl = buildString {
                                    append("curl -X ${selectedSpec.method} \"${httpServerState.baseUrl}${selectedSpec.path}\"")
                                    if (httpServerState.apiToken.isNotBlank()) {
                                        append(" -H \"Authorization: Bearer ${httpServerState.apiToken}\"")
                                    }
                                    if (selectedSpec.method == "POST" && requestBody.isNotBlank()) {
                                        append(" -H \"Content-Type: application/json\" -d '${requestBody}'")
                                    }
                                }
                                onCopy(curl)
                            },
                            modifier = Modifier.testTag("copy_curl_button")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("cURL")
                        }
                    }

                    if (endpointTestResult.isNotBlank()) {
                        val badgeColor = when (endpointTestStatusCode) {
                            in 200..299 -> StatusGreen
                            in 400..499 -> CrownGold
                            else -> NeonPink
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.background,
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "HTTP ${endpointTestStatusCode ?: 0}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = badgeColor
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = endpointTestResult.take(2500),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "Daftar REST Endpoint (${arinEndpoints.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
        }

        items(arinEndpoints, key = { "${it.method}_${it.path}" }) { spec ->
            val methodColor = if (spec.method == "GET") StatusGreen else NeonCyan
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = methodColor.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = spec.method,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            color = methodColor
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(spec.path, style = MaterialTheme.typography.labelLarge, fontFamily = FontFamily.Monospace)
                        Text(spec.description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onCopy("${httpServerState.baseUrl}${spec.path}") }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Salin ${spec.path}", modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = {
                            selectedSpec = spec
                            requestBody = spec.sampleBody
                            onTestEndpoint(spec.method, spec.path, if (spec.method == "POST") spec.sampleBody else null)
                        }
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Uji ${spec.path}")
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
internal fun ServerLogsTab(
    httpServerState: HttpServerState,
    systemLogs: List<String>,
    onRefreshLogs: () -> Unit,
    onClearHttpLogs: () -> Unit,
    onClearSystemLogs: () -> Unit
) {
    var mode by remember { mutableStateOf("HTTP") }
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.getDefault()) }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == "HTTP",
                        onClick = { mode = "HTTP" },
                        label = { Text("HTTP (${httpServerState.recentRequests.size})") }
                    )
                    FilterChip(
                        selected = mode == "SYSTEM",
                        onClick = {
                            mode = "SYSTEM"
                            onRefreshLogs()
                        },
                        label = { Text("Sistem (${systemLogs.size})") }
                    )
                }
                Row {
                    IconButton(onClick = onRefreshLogs, modifier = Modifier.testTag("refresh_logs_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Muat ulang log")
                    }
                    IconButton(
                        onClick = { if (mode == "HTTP") onClearHttpLogs() else onClearSystemLogs() },
                        modifier = Modifier.testTag("clear_logs_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Bersihkan log")
                    }
                }
            }
        }

        if (mode == "HTTP") {
            if (httpServerState.recentRequests.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Belum ada request HTTP masuk. Coba tab API lalu kirim request ke /status atau /health.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(httpServerState.recentRequests, key = { it.id }) { req ->
                    val statusColor = when (req.statusCode) {
                        in 200..299 -> StatusGreen
                        in 400..499 -> CrownGold
                        else -> NeonPink
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${req.method} ${req.path}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${timeFmt.format(Date(req.timestampMs))} • ${req.clientIp} • ${req.durationMs} ms",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = statusColor.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = "${req.statusCode}",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = statusColor
                                )
                            }
                        }
                    }
                }
            }
        } else {
            if (systemLogs.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            "Log sistem kosong.",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(systemLogs) { line ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = line,
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
internal fun ServerConfigTab(
    settings: CharacterSettingsEntity,
    httpServerState: HttpServerState,
    onSaveServerConfig: (port: Int, autoStart: Boolean, apiToken: String, allowLan: Boolean) -> Unit,
    onGenerateToken: () -> String,
    onCopyToken: (String) -> Unit,
    onUpdateSettings: ((CharacterSettingsEntity) -> CharacterSettingsEntity) -> Unit
) {
    var portText by remember(httpServerState.port) { mutableStateOf(httpServerState.port.toString()) }
    var apiToken by remember(httpServerState.apiToken) { mutableStateOf(httpServerState.apiToken) }
    var autoStart by remember(httpServerState.autoStart) { mutableStateOf(httpServerState.autoStart) }
    var allowLan by remember(httpServerState.allowLan) { mutableStateOf(httpServerState.allowLan) }

    LazyColumn(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Spacer(modifier = Modifier.height(4.dp))
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Konfigurasi Jaringan HTTP", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    OutlinedTextField(
                        value = portText,
                        onValueChange = { input -> portText = input.filter { it.isDigit() }.take(5) },
                        label = { Text("Port Server (1024 - 65535)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_port_input")
                    )

                    OutlinedTextField(
                        value = apiToken,
                        onValueChange = { apiToken = it },
                        label = { Text("API Token (Opsional, kosong = terbuka)") },
                        singleLine = true,
                        trailingIcon = {
                            if (apiToken.isNotBlank()) {
                                IconButton(onClick = { onCopyToken(apiToken) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Salin Token")
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_token_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { apiToken = onGenerateToken() },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("generate_token_button")
                        ) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buat Token")
                        }
                        TextButton(onClick = { apiToken = "" }) {
                            Text("Kosongkan")
                        }
                    }

                    ConfigPolicySwitch(
                        title = "Auto Start Saat Aplikasi Dibuka",
                        subtitle = "Otomatis menyalakan HTTP server begitu Arin Server dijalankan.",
                        checked = autoStart,
                        onCheckedChange = { autoStart = it }
                    )

                    ConfigPolicySwitch(
                        title = "Akses Jaringan Lokal (LAN / Wi-Fi)",
                        subtitle = "Bind ke 0.0.0.0 agar perangkat lain di jaringan yang sama dapat mengakses API.",
                        checked = allowLan,
                        onCheckedChange = { allowLan = it }
                    )

                    Button(
                        onClick = {
                            val parsedPort = portText.toIntOrNull()?.coerceIn(1024, 65535) ?: 8080
                            portText = parsedPort.toString()
                            onSaveServerConfig(parsedPort, autoStart, apiToken, allowLan)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_server_config_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan & Terapkan ke Server")
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Kebijakan Gudang & Keamanan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    ConfigPolicySwitch(
                        title = "Sinkronisasi Otomatis ArinServer/",
                        subtitle = "Cerminkan database, memori 100GB, dan konfigurasi ke gudang server.",
                        checked = settings.serverHubSyncEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(serverHubSyncEnabled = enabled) }
                        }
                    )
                    ConfigPolicySwitch(
                        title = "Enkripsi Backup AES-256-GCM",
                        subtitle = "Amankan file snapshot di ArinServer/BackupServer sebelum disimpan.",
                        checked = settings.encryptBackups,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(encryptBackups = enabled) }
                        }
                    )
                    ConfigPolicySwitch(
                        title = "Auto Diagnosis Saat Startup",
                        subtitle = "Periksa folder server, database, dan kuota 100GB otomatis.",
                        checked = settings.autoDiagnosisEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoDiagnosisEnabled = enabled) }
                        }
                    )
                    ConfigPolicySwitch(
                        title = "Auto Optimization Cache & Log",
                        subtitle = "Pangkas log dan cache lama agar server tetap ringan.",
                        checked = settings.autoOptimizationEnabled,
                        onCheckedChange = { enabled ->
                            onUpdateSettings { it.copy(autoOptimizationEnabled = enabled) }
                        }
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun ConfigPolicySwitch(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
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
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
