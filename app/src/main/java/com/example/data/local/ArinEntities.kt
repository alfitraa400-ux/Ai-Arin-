package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_accounts")
data class UserAccountEntity(
    @PrimaryKey val userId: String,
    val displayName: String,
    val pinHash: String,
    val hasPin: Boolean,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "chat_messages")
data class ChatMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val sender: String, // "USER" or "ARIN"
    val text: String,
    val expression: String, // ArinExpression.name
    val isPlaceholderAi: Boolean = false,
    val isFavorite: Boolean = false,
    val routeSource: String = "🧠 Otak Lokal • Karakter Arin",
    val attachmentSummary: String = "",
    val mciTraceSummary: String = "",
    val isCompressed: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "user_memories")
data class UserMemoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val category: String, // Nama, Hobi, Pekerjaan, Kebiasaan, Kesukaan, Gaya Bicara, Proyek, Catatan
    val content: String,
    val priority: Int = 3, // 1..5 (5 = Prioritas Tertinggi)
    val sourceType: String = "chat", // chat, voice, image, file, correction, manual
    val isCompressed: Boolean = false,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "character_settings")
data class CharacterSettingsEntity(
    @PrimaryKey val userId: String,
    val developerName: String = "Tim Pengembang Arin",
    val speechRate: Float = 0.95f,
    val speechPitch: Float = 1.06f,
    val speechPauseMs: Int = 220,
    val voiceVolume: Float = 1.0f,
    val voiceProfileName: String = "Arin Voice",
    val autoSpeak: Boolean = true,
    val memoryConsent: Boolean = true,
    val casualMode: Boolean = true,
    val useOnlineForHardQuestions: Boolean = true,
    val internetSearchEnabled: Boolean = true,
    val autoBackupEnabled: Boolean = true,
    val encryptBackups: Boolean = true,
    val autoDiagnosisEnabled: Boolean = true,
    val autoUpdateEnabled: Boolean = true,
    val autoOptimizationEnabled: Boolean = true,
    val autoEvolutionEnabled: Boolean = true,
    val serverHubSyncEnabled: Boolean = true,
    val uiAccentStyle: String = "COSMIC_NEON",
    val humorLevel: Float = 0.55f,
    val politenessLevel: Float = 0.85f,
    val themeMode: String = "DARK",
    val activeProviderId: String = "hybrid_local_plus_online"
)

@Entity(tableName = "learned_knowledge")
data class LearnedKnowledgeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val triggerPhrase: String,
    val responseText: String,
    val sourceType: String = "chat", // chat, voice, image, file, correction, manual
    val usageCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "brain_modules", primaryKeys = ["userId", "moduleId"])
data class BrainModuleEntity(
    val userId: String,
    val moduleId: Int,
    val name: String,
    val category: String,
    val description: String,
    val customPromptRule: String = "",
    val enabled: Boolean = true,
    val isCustom: Boolean = false,
    val version: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "knowledge_entries")
data class KnowledgeEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val domain: String, // Umum, Teknologi, Bahasa, Data Pengguna, Proyek Pengguna, Internet
    val title: String,
    val content: String,
    val source: String = "Otak Lokal",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "plugin_items")
data class PluginItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val type: String, // "NOTE" or "REMINDER"
    val title: String,
    val content: String,
    val scheduleText: String = "",
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "diagnosis_logs")
data class DiagnosisLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val userId: String,
    val summary: String,
    val healthy: Boolean,
    val detailsJson: String,
    val createdAt: Long = System.currentTimeMillis()
)
