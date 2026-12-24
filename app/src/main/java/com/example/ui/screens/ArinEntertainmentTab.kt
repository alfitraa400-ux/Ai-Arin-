package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.live.ArinEntertainmentOutput
import com.example.live.ArinLiveQuiz
import com.example.live.ArinVoiceStyle
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import com.example.ui.theme.StatusGreen

@Composable
internal fun ArinEntertainmentTab(
    voiceStyle: ArinVoiceStyle,
    activeQuiz: ArinLiveQuiz?,
    activeLyrics: List<String>,
    countdownSeconds: Int,
    savedJingles: List<String>,
    onSelectVoiceStyle: (ArinVoiceStyle) -> Unit,
    onPerformAction: (ArinEntertainmentOutput) -> Unit,
    onComposeJingle: (String) -> Unit,
    onComposeLyrics: (String) -> Unit,
    onStartQuiz: () -> Unit,
    onRevealQuizAnswer: () -> Unit,
    onStartCountdown: () -> Unit,
    onSpeakText: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var topicInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Voice Style Selector (6 gaya suara)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "🎙️ Gaya Suara Panggung (Voice Style)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeonCyan
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ArinVoiceStyle.entries.forEach { style ->
                            FilterChip(
                                selected = voiceStyle == style,
                                onClick = { onSelectVoiceStyle(style) },
                                label = { Text("${style.emoji} ${style.label}") },
                                modifier = Modifier.testTag("entertainment_style_${style.name.lowercase()}")
                            )
                        }
                    }
                    Text(
                        text = "Aktif: ${voiceStyle.label} • Tempo ${"%.2f".format(voiceStyle.rateFactor)}x • Nada ${"%.2f".format(voiceStyle.pitchFactor)}x",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 2. Music Engine & Voice Performance
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, NeonPink.copy(alpha = 0.35f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "🎵 Music Engine & Voice Performance",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NeonPink
                    )
                    OutlinedTextField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        label = { Text("Topik jingle / lagu orisinal Arin") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("entertainment_topic_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { onComposeJingle(topicInput) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entertainment_jingle_button")
                        ) {
                            Text("Buat Jingle")
                        }
                        OutlinedButton(
                            onClick = { onComposeLyrics(topicInput) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entertainment_lyrics_button")
                        ) {
                            Text("Lirik Orisinal")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.hum()) }) {
                            Text("♪ Bersenandung")
                        }
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.whistle()) }) {
                            Text("🎵 Bersiul")
                        }
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.laugh()) }) {
                            Text("😂 Tertawa")
                        }
                    }
                    if (activeLyrics.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = NeonViolet.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "🎤 Mode Karaoke / Lirik Aktif:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan,
                                    fontWeight = FontWeight.Bold
                                )
                                activeLyrics.forEach { line ->
                                    Text(line, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Entertainment Mode & Live Show
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "🎬 Live Show & Entertainment Mode",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = StatusGreen
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.openingGreeting()) }) {
                            Text("Salam Pembuka")
                        }
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.closingGreeting()) }) {
                            Text("Salam Penutup")
                        }
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.entertainQuietRoom()) }) {
                            Text("Hibur LIVE Sepi")
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.tellJoke()) }) {
                            Text("Bercanda")
                        }
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.tellShortStory()) }) {
                            Text("Bercerita")
                        }
                        OutlinedButton(onClick = { onPerformAction(com.example.live.ArinEntertainmentEngine.cheerUp()) }) {
                            Text("Semangat")
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onStartQuiz,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entertainment_quiz_button")
                        ) {
                            Text("Kuis Sederhana")
                        }
                        OutlinedButton(
                            onClick = onStartCountdown,
                            enabled = countdownSeconds <= 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("entertainment_countdown_button")
                        ) {
                            Text(if (countdownSeconds > 0) "⏳ $countdownSeconds..." else "Hitung Mundur 5..1")
                        }
                    }
                    activeQuiz?.let { quiz ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = StatusGreen.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("❓ Kuis LIVE: ${quiz.question}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                OutlinedButton(onClick = onRevealQuizAnswer) {
                                    Text("Umumkan Jawaban")
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Saved Jingles & Songs Memory
        if (savedJingles.isNotEmpty()) {
            item {
                Text(
                    text = "🧠 Lagu & Jingle Buatan Arin (${savedJingles.size})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = NeonViolet
                )
            }
            items(savedJingles.take(6)) { jingle ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = jingle,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(onClick = { onSpeakText(jingle) }) {
                            Text("Nyanyikan")
                        }
                    }
                }
            }
        }
    }
}
