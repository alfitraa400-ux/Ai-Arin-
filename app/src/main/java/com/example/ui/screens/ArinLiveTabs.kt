package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Webhook
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.live.LiveConnectionStatus
import com.example.live.LiveConnectorConfig
import com.example.live.LiveConnectorState
import com.example.live.LiveEventType
import com.example.live.LiveFeedEntry
import com.example.live.LiveViewerProfile
import com.example.server.HttpServerState
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen

private val GiftPink = Color(0xFFF472B6)
private val LikeRed = Color(0xFFFF2D55)

@Composable
internal fun LiveFeedTab(
    feed: List<LiveFeedEntry>,
    onSpeakText: (String) -> Unit,
    onOpenConnector: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (feed.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Default.ChatBubbleOutline,
                contentDescription = null,
                tint = NeonViolet,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "Belum ada event LIVE masuk",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Hubungkan TikFinity WebSocket atau kirim event via Webhook HTTP / tombol Tes Manual di tab Connector.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(14.dp))
            Button(
                onClick = onOpenConnector,
                modifier = Modifier.testTag("live_empty_open_connector_button")
            ) {
                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Buka Connector TikFinity")
            }
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(feed, key = { it.event.id }) { entry ->
            LiveFeedCard(entry = entry, onSpeakText = onSpeakText)
        }
    }
}

@Composable
private fun LiveFeedCard(
    entry: LiveFeedEntry,
    onSpeakText: (String) -> Unit
) {
    val ev = entry.event
    val accent = when (ev.type) {
        LiveEventType.GIFT -> GiftPink
        LiveEventType.CHAT -> NeonCyan
        LiveEventType.FOLLOW -> StatusGreen
        LiveEventType.LIKE -> LikeRed
        LiveEventType.SHARE -> NeonViolet
        LiveEventType.JOIN -> MaterialTheme.colorScheme.outline
    }
    val icon = when (ev.type) {
        LiveEventType.GIFT -> Icons.Default.CardGiftcard
        LiveEventType.CHAT -> Icons.Default.ChatBubbleOutline
        LiveEventType.FOLLOW -> Icons.Default.PersonAdd
        LiveEventType.LIKE -> Icons.Default.Favorite
        LiveEventType.SHARE -> Icons.Default.Share
        LiveEventType.JOIN -> Icons.Default.Person
    }
    val eventText = when (ev.type) {
        LiveEventType.CHAT -> ev.message
        LiveEventType.GIFT -> "Mengirim ${ev.repeatCount}x ${ev.giftName}" +
            if (ev.coinValue > 0) " (${ev.coinValue} koin)" else ""
        LiveEventType.FOLLOW -> "Mulai mengikuti kamu!"
        LiveEventType.LIKE -> "Memberi ${ev.likeCount} like!"
        LiveEventType.SHARE -> "Membagikan siaran LIVE!"
        LiveEventType.JOIN -> "Masuk ke ruangan LIVE"
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                    Text(
                        text = ev.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(99.dp),
                        color = accent.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = ev.type.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = if (ev.source == "manual_test") "TES" else if (ev.source == "tikfinity_webhook") "WEBHOOK" else "WS",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = eventText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (entry.arinReply.isNotBlank()) {
                var traceExpanded by remember(entry.event.id) { mutableStateOf(false) }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = NeonViolet.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.35f))
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Arin (${entry.arinExpression.labelId}) • ${entry.routeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonPink,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = entry.arinReply,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            IconButton(
                                onClick = { onSpeakText(entry.arinReply) },
                                modifier = Modifier.testTag("live_replay_tts_button")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Putar ulang suara Arin",
                                    tint = NeonCyan
                                )
                            }
                        }
                        entry.coreTrace?.let { trace ->
                            Surface(
                                shape = RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp),
                                color = Color.Black.copy(alpha = 0.16f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { traceExpanded = !traceExpanded }
                                    .testTag("live_feed_core_toggle")
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) {
                                    Text(
                                        text = if (traceExpanded) {
                                            "🧠 ARIN CORE (6 Tahap • ${trace.totalMs} ms) ▲"
                                        } else {
                                            "🧠 ARIN CORE (6 Tahap • ${trace.totalMs} ms) ▼"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NeonCyan,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    AnimatedVisibility(visible = traceExpanded) {
                                        Column(
                                            modifier = Modifier.padding(top = 4.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            trace.steps.forEach { step ->
                                                Text(
                                                    text = "${step.stage.icon} ${step.stage.title}: ${step.detail}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "🎙️ ${trace.voiceToneSummary}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = StatusGreen
                                            )
                                            Text(
                                                text = "🎭 ${trace.avatarCue}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = NeonPink
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveConnectorTab(
    connectorState: LiveConnectorState,
    config: LiveConnectorConfig,
    httpServerState: HttpServerState,
    onConnect: (String) -> Unit,
    onDisconnect: () -> Unit,
    onUpdateConfig: ((LiveConnectorConfig) -> LiveConnectorConfig) -> Unit,
    onSendManualEvent: (LiveEventType, String, String, Int) -> Unit,
    onCopy: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var wsUrlInput by remember(config.wsUrl) { mutableStateOf(config.wsUrl) }
    var testType by remember { mutableStateOf(LiveEventType.CHAT) }
    var testUser by remember { mutableStateOf("Raka") }
    var testText by remember { mutableStateOf("Halo Arin, lagi bahas apa nih?") }
    var testCount by remember { mutableStateOf("1") }

    val isConnected = connectorState.status == LiveConnectionStatus.CONNECTED
    val isConnecting = connectorState.status == LiveConnectionStatus.CONNECTING
    val webhookUrl = "${httpServerState.baseUrl.ifBlank { "http://127.0.0.1:8080" }}/live/event"
    val sampleWebhookJson = """{"event":"chat","data":{"uniqueId":"raka","nickname":"Raka","comment":"Halo Arin!"}}"""

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. TikFinity WebSocket Connector
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Link, contentDescription = null, tint = NeonPink)
                        Text("Arin Connector • TikFinity WebSocket", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Masukkan alamat WebSocket TikFinity Desktop (port default 21213). Gunakan IP PC/laptop jika satu Wi-Fi, contoh: ws://192.168.1.10:21213/",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = wsUrlInput,
                        onValueChange = { wsUrlInput = it },
                        label = { Text("URL WebSocket TikFinity") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_ws_url_input")
                    )
                    Text(
                        text = "Status: ${connectorState.status.label} • Event diterima: ${connectorState.receivedCount}",
                        style = MaterialTheme.typography.labelMedium,
                        color = when (connectorState.status) {
                            LiveConnectionStatus.CONNECTED -> StatusGreen
                            LiveConnectionStatus.ERROR -> LikeRed
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                    if (!connectorState.lastError.isNullOrBlank()) {
                        Text(
                            text = "Catatan: ${connectorState.lastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LikeRed
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onConnect(wsUrlInput) },
                            enabled = !isConnecting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("live_connect_button")
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isConnected) "Hubungkan Ulang" else "Hubungkan")
                        }
                        if (isConnected || isConnecting) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = LikeRed),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("live_disconnect_button")
                            ) {
                                Icon(Icons.Default.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Putus")
                            }
                        }
                    }
                }
            }
        }

        // 2. Webhook HTTP Bridge via Arin Server
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Webhook, contentDescription = null, tint = StatusGreen)
                        Text("Alternatif: Webhook HTTP Arin Server", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    }
                    Text(
                        text = "Kirim POST JSON dari TikFinity Actions/Webhook langsung ke URL ini:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "POST $webhookUrl",
                                style = MaterialTheme.typography.labelMedium,
                                fontFamily = FontFamily.Monospace,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onCopy(webhookUrl, "URL Webhook") },
                                modifier = Modifier.testTag("live_copy_webhook_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Salin URL Webhook", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Text(
                        text = "Contoh JSON: $sampleWebhookJson",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 3. Auto-reply & Memory Toggles
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pengaturan Otak & Suara LIVE", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    LiveSwitchRow("Suara Arin Otomatis (TTS)", "Bacakan balasan & gerakkan bibir Avatar AI.", config.autoSpeakTts) {
                        onUpdateConfig { c -> c.copy(autoSpeakTts = it) }
                    }
                    LiveSwitchRow("Balas Chat Penonton", "Kirim komentar ke Otak AI Arin.", config.replyChat) {
                        onUpdateConfig { c -> c.copy(replyChat = it) }
                    }
                    LiveSwitchRow("Balas Gift", "Prioritaskan ucapan terima kasih saat ada gift.", config.replyGift) {
                        onUpdateConfig { c -> c.copy(replyGift = it) }
                    }
                    LiveSwitchRow("Balas Follow & Share", "Sapa follower baru & ucapan share.", config.replyFollow) {
                        onUpdateConfig { c -> c.copy(replyFollow = it) }
                    }
                    LiveSwitchRow("Balas Like (Anti-Spam)", "Ucapkan terima kasih like berkala tiap 12 detik.", config.replyLike) {
                        onUpdateConfig { c -> c.copy(replyLike = it) }
                    }
                    LiveSwitchRow("Sapa Penonton Masuk", "Sambut penonton baru & setia (anti-spam 10 detik).", config.replyJoin) {
                        onUpdateConfig { c -> c.copy(replyJoin = it) }
                    }
                    LiveSwitchRow("Ingat Nama Penonton", "Simpan nama & riwayat gift di Memori Arin.", config.rememberViewers) {
                        onUpdateConfig { c -> c.copy(rememberViewers = it) }
                    }
                }
            }
        }

        // 4. Manual Test Event Sender
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Kirim Tes Event Manual (Uji Alur LIVE)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(LiveEventType.CHAT, LiveEventType.GIFT, LiveEventType.FOLLOW, LiveEventType.LIKE, LiveEventType.JOIN).forEach { type ->
                            FilterChip(
                                selected = testType == type,
                                onClick = {
                                    testType = type
                                    if (type == LiveEventType.GIFT) testText = "Mawar"
                                    if (type == LiveEventType.CHAT) testText = "Halo Arin, apa kabar?"
                                },
                                label = { Text(type.label) },
                                modifier = Modifier.testTag("live_test_type_${type.name.lowercase()}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = testUser,
                        onValueChange = { testUser = it },
                        label = { Text("Nama Penonton") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_test_user_input")
                    )
                    if (testType == LiveEventType.CHAT || testType == LiveEventType.GIFT) {
                        OutlinedTextField(
                            value = testText,
                            onValueChange = { testText = it },
                            label = { Text(if (testType == LiveEventType.GIFT) "Nama Gift" else "Komentar Penonton") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_test_message_input")
                        )
                    }
                    if (testType == LiveEventType.GIFT || testType == LiveEventType.LIKE) {
                        OutlinedTextField(
                            value = testCount,
                            onValueChange = { testCount = it.filter(Char::isDigit).take(3) },
                            label = { Text("Jumlah") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Button(
                        onClick = {
                            val qty = testCount.toIntOrNull()?.coerceIn(1, 999) ?: 1
                            onSendManualEvent(testType, testUser, testText, qty)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("live_send_test_event_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Kirim ke Otak AI Arin")
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveViewersTab(
    viewers: List<LiveViewerProfile>,
    modifier: Modifier = Modifier
) {
    if (viewers.isEmpty()) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(Icons.Default.Person, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(44.dp))
            Spacer(modifier = Modifier.height(10.dp))
            Text("Belum ada penonton diingat", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Setiap chat, gift, dan follow akan membuat Arin mengenali dan menyapa penonton dengan namanya.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(viewers, key = { it.uniqueId }) { viewer ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(viewer.nickname, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(
                                "@${viewer.uniqueId}",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (viewer.isFollower) {
                            Surface(
                                shape = RoundedCornerShape(99.dp),
                                color = StatusGreen.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    "Follower",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = StatusGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "Chat: ${viewer.chatCount} • Gift: ${viewer.giftCount} (${viewer.totalCoins} koin) • Like: ${viewer.likeCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonCyan
                    )
                    if (viewer.lastMessage.isNotBlank()) {
                        Text(
                            text = "Terakhir: \"${viewer.lastMessage}\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
