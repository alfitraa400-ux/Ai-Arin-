package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.SentimentSatisfiedAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.local.ChatMessageEntity
import com.example.model.ArinExpression
import com.example.model.PendingChatAttachment
import com.example.ui.avatar.ArinAvatarCanvas
import com.example.ui.theme.CrownGold
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonPink
import com.example.ui.theme.NeonViolet
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ChatBubbleItem(
    message: ChatMessageEntity,
    isArin: Boolean,
    isCurrentlySpeaking: Boolean,
    mouthOpenness: Float,
    maxBubbleWidth: Dp = 280.dp,
    userName: String = "Kamu",
    onSpeakClick: () -> Unit,
    onToggleFavorite: () -> Unit = {}
) {
    val expr = ArinExpression.fromNameOrDefault(message.expression)
    val timeLabel = SimpleDateFormat("HH.mm", Locale.getDefault()).format(Date(message.timestamp))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(if (isArin) "arin_bubble_${message.id}" else "user_bubble_${message.id}"),
        horizontalArrangement = if (isArin) Arrangement.Start else Arrangement.End,
        verticalAlignment = Alignment.Top
    ) {
        if (isArin) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .border(
                        width = 1.2.dp,
                        brush = Brush.linearGradient(listOf(NeonPink, NeonViolet)),
                        shape = CircleShape
                    )
                    .padding(1.5.dp)
            ) {
                ArinAvatarCanvas(
                    expression = expr,
                    isSpeaking = isCurrentlySpeaking,
                    isListening = false,
                    isThinking = false,
                    mouthOpenness = mouthOpenness,
                    showAuraAndEffects = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CircleShape)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }

        val bubbleShape = RoundedCornerShape(
            topStart = if (isArin) 4.dp else 20.dp,
            topEnd = if (isArin) 20.dp else 4.dp,
            bottomStart = 20.dp,
            bottomEnd = 20.dp
        )

        val bubbleModifier = if (isArin) {
            Modifier
                .widthIn(min = 120.dp, max = maxBubbleWidth)
                .clip(bubbleShape)
                .background(Color(0xFF1A142D).copy(alpha = 0.90f))
                .border(
                    width = 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            NeonCyan.copy(alpha = 0.45f),
                            NeonViolet.copy(alpha = 0.65f)
                        )
                    ),
                    shape = bubbleShape
                )
        } else {
            Modifier
                .widthIn(min = 96.dp, max = (maxBubbleWidth * 0.94f).coerceAtLeast(160.dp))
                .clip(bubbleShape)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(Color(0xFF7E22CE), Color(0xFFA855F7), Color(0xFFC026D3))
                    )
                )
                .border(
                    width = 1.dp,
                    color = NeonPink.copy(alpha = 0.60f),
                    shape = bubbleShape
                )
        }

        Box(modifier = bubbleModifier) {
            Column(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 6.dp)) {
                if (isArin) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Arin ♡ • ${expr.badgeEmoji} ${expr.labelId}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (message.routeSource.isNotBlank()) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF2E1065).copy(alpha = 0.78f),
                                border = BorderStroke(0.8.dp, NeonViolet.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = message.routeSource.replace("🧠 ", "").replace("🌐 ", ""),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                    color = Color(0xFFE9D5FF),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = userName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = Color(0xFFF5D0FE),
                        modifier = Modifier.padding(bottom = 2.dp)
                    )
                }

                if (message.attachmentSummary.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        modifier = Modifier.padding(bottom = 5.dp)
                    ) {
                        Text(
                            text = message.attachmentSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp
                    ),
                    color = Color.White
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (isArin) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = onSpeakClick,
                                modifier = Modifier
                                    .size(32.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("bubble_speak_${message.id}")
                            ) {
                                Icon(
                                    imageVector = if (isCurrentlySpeaking) Icons.Default.Stop else Icons.Default.VolumeUp,
                                    contentDescription = if (isCurrentlySpeaking) stringResource(R.string.cd_stop_voice)
                                    else stringResource(R.string.cd_replay_voice),
                                    tint = NeonCyan,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = onToggleFavorite,
                                modifier = Modifier
                                    .size(32.dp)
                                    .minimumInteractiveComponentSize()
                                    .testTag("bubble_fav_${message.id}")
                            ) {
                                Icon(
                                    imageVector = if (message.isFavorite) Icons.Default.Star else Icons.Default.StarBorder,
                                    contentDescription = if (message.isFavorite) "Hapus favorit" else "Simpan favorit",
                                    tint = if (message.isFavorite) CrownGold else Color(0xFFCBD5E1),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.width(4.dp))
                    }

                    Text(
                        text = if (isArin) timeLabel else "$timeLabel ✓✓",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = Color.White.copy(alpha = 0.80f)
                    )
                }
            }
        }

        if (!isArin) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF2E1065))
                    .border(1.2.dp, Color.White.copy(alpha = 0.75f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Pengguna",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun ArinThinkingBubble(
    maxBubbleWidth: Dp = 280.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "arin_thinking_dots")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "thinking_pulse"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag("arin_thinking_bubble"),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .border(
                    width = 1.2.dp,
                    brush = Brush.linearGradient(listOf(NeonCyan, NeonViolet)),
                    shape = CircleShape
                )
                .padding(1.5.dp)
        ) {
            ArinAvatarCanvas(
                expression = ArinExpression.BERPIKIR,
                isSpeaking = false,
                isListening = false,
                isThinking = true,
                mouthOpenness = 0f,
                showAuraAndEffects = false,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Surface(
            shape = RoundedCornerShape(topStart = 4.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 20.dp),
            color = Color(0xFF1A142D).copy(alpha = 0.90f),
            border = BorderStroke(1.dp, Brush.linearGradient(listOf(NeonCyan.copy(alpha = 0.6f), NeonPink.copy(alpha = 0.5f)))),
            modifier = Modifier.widthIn(max = maxBubbleWidth)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "🤔",
                    fontSize = 15.sp,
                    modifier = Modifier.alpha(pulse)
                )
                Column {
                    Text(
                        text = stringResource(R.string.thinking_status),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonCyan,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Menyelaraskan memori & menyusun jawaban terbaik untukmu…",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFE9D5FF).copy(alpha = 0.85f)
                    )
                }
            }
        }
    }
}

@Composable
fun CosmicChatBottomArea(
    inputText: String,
    onInputChange: (String) -> Unit,
    isListening: Boolean,
    isThinking: Boolean,
    partialTranscript: String,
    micLevel: Float,
    expression: ArinExpression,
    showExpressionStrip: Boolean,
    pendingAttachment: PendingChatAttachment? = null,
    onToggleExpressionStrip: () -> Unit,
    onSelectExpression: (ArinExpression) -> Unit,
    onMicClick: () -> Unit,
    onPickImageClick: () -> Unit,
    onPickFileClick: () -> Unit,
    onInternetClick: () -> Unit,
    onMenuClick: () -> Unit,
    onClearAttachment: () -> Unit,
    onSparkleClick: () -> Unit,
    onSendClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        // Optional Expression Selector Strip
        AnimatedVisibility(visible = showExpressionStrip) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ArinExpression.entries.forEach { expr ->
                    FilterChip(
                        selected = expression == expr && !isThinking,
                        onClick = { onSelectExpression(expr) },
                        label = { Text("${expr.badgeEmoji} ${expr.labelId}", fontSize = 11.sp) },
                        modifier = Modifier.testTag("expr_chip_${expr.name.lowercase()}")
                    )
                }
            }
        }

        // Attachment Preview Pill
        AnimatedVisibility(visible = pendingAttachment != null) {
            pendingAttachment?.let { att ->
                Surface(
                    color = Color(0xFF1F113E).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.7f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${if (att.isImage) "📷 Vision" else "📁 File"}: ${att.displayName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Tersimpan di ${att.savedRelativePath}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = onClearAttachment, modifier = Modifier.size(36.dp).minimumInteractiveComponentSize()) {
                            Icon(Icons.Default.Close, contentDescription = "Hapus lampiran", tint = Color.White)
                        }
                    }
                }
            }
        }

        // Live Voice Waveform Banner
        AnimatedVisibility(visible = isListening) {
            Surface(
                color = Color(0xFF281252).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, NeonPink),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = NeonPink)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (partialTranscript.isBlank()) stringResource(R.string.listening_status)
                            else "\"$partialTranscript\"",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.height(5.dp))
                    LinearProgressIndicator(
                        progress = { micLevel.coerceIn(0.15f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }

        // 5 Quick Tool Pills: Voice | Gambar | File | Internet | Menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CosmicQuickPill(
                label = if (isListening) "Mic ON (Off)" else "Voice",
                icon = if (isListening) Icons.Default.GraphicEq else Icons.Default.Mic,
                highlighted = isListening,
                onClick = onMicClick,
                modifier = Modifier.testTag("chat_mic_button")
            )
            CosmicQuickPill(
                label = "Gambar",
                icon = Icons.Default.PhotoCamera,
                onClick = onPickImageClick,
                modifier = Modifier.testTag("chat_pick_image_button")
            )
            CosmicQuickPill(
                label = "File",
                icon = Icons.Default.Folder,
                onClick = onPickFileClick,
                modifier = Modifier.testTag("chat_pick_file_button")
            )
            CosmicQuickPill(
                label = "Internet",
                icon = Icons.Default.Language,
                onClick = onInternetClick,
                modifier = Modifier.testTag("chat_internet_button")
            )
            CosmicQuickPill(
                label = "Menu",
                icon = Icons.Default.Settings,
                onClick = onMenuClick,
                modifier = Modifier.testTag("nav_plugins_button")
            )
        }

        // Glowing Input Pill (Material 3 TextField) + Circular Magenta Send Button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                color = Color(0xFF160B30).copy(alpha = 0.94f),
                border = BorderStroke(
                    width = 1.6.dp,
                    brush = Brush.horizontalGradient(listOf(NeonViolet, NeonPink, NeonCyan))
                ),
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
            ) {
                TextField(
                    value = inputText,
                    onValueChange = onInputChange,
                    minLines = 1,
                    maxLines = 4,
                    textStyle = TextStyle(
                        color = Color.White,
                        fontSize = 14.sp,
                        lineHeight = 19.sp
                    ),
                    placeholder = {
                        Text(
                            text = "Ketik pesan kamu di sini...",
                            color = Color(0xFFB8A9D9),
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        IconButton(
                            onClick = onSparkleClick,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Alur MCI & Prompt Cepat",
                                tint = Color(0xFFD8B4FE),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    },
                    trailingIcon = {
                        IconButton(
                            onClick = onToggleExpressionStrip,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(
                                imageVector = Icons.Default.SentimentSatisfiedAlt,
                                contentDescription = "Pilih Ekspresi Arin",
                                tint = Color(0xFFD8B4FE),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Send
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if ((inputText.isNotBlank() || pendingAttachment != null) && !isThinking) {
                                onSendClick()
                            }
                        }
                    ),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        disabledContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                        disabledIndicatorColor = Color.Transparent,
                        cursorColor = NeonPink,
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("chat_message_input")
                )
            }

            Spacer(modifier = Modifier.width(7.dp))

            val canSend = (inputText.isNotBlank() || pendingAttachment != null) && !isThinking
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = if (canSend) listOf(NeonPink, NeonViolet)
                            else listOf(Color(0xFF581C87), Color(0xFF701A75))
                        )
                    )
                    .border(1.2.dp, Color.White.copy(alpha = 0.6f), CircleShape)
                    .clickable(enabled = canSend, onClick = onSendClick)
                    .testTag("chat_send_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = stringResource(R.string.cd_send_message),
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

@Composable
private fun CosmicQuickPill(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (highlighted) Color(0xFF581C87).copy(alpha = 0.92f) else Color(0xFF1A0E38).copy(alpha = 0.86f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                if (highlighted) listOf(NeonPink, NeonCyan) else listOf(NeonViolet.copy(alpha = 0.7f), NeonPink.copy(alpha = 0.5f))
            )
        ),
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
fun EmptyConversationState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Default.ChatBubbleOutline,
            contentDescription = null,
            tint = NeonPink.copy(alpha = 0.85f),
            modifier = Modifier.size(40.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Hai! Aku Arin, siap menemani kamu 💕",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Ketik pesan, ketuk Voice, atau kirim Gambar/File di bawah.",
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFFE2E8F0),
            textAlign = TextAlign.Center
        )
    }
}
