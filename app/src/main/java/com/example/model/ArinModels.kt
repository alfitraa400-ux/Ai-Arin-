package com.example.model

enum class ArinExpression(
    val labelId: String,
    val badgeEmoji: String,
    val rateMultiplier: Float = 1.0f,
    val pitchMultiplier: Float = 1.0f
) {
    SENANG("Senang", "😊", 1.02f, 1.03f),
    SAYANG("Sayang", "🥰", 0.90f, 1.03f),
    MALU("Malu", "☺️", 0.88f, 1.07f),
    SALTING("Gugup", "🤭", 1.02f, 1.11f),
    KAGUM("Kagum", "🤩", 1.10f, 1.12f),
    LUCU("Lucu", "😄", 1.07f, 1.08f),
    TERTAWA("Tertawa", "😂", 1.12f, 1.14f),
    PERCAYA_DIRI("Percaya Diri", "😎", 1.03f, 1.01f),
    SEDIH("Sedih", "😔", 0.90f, 0.95f),
    KECEWA("Kecewa", "😢", 0.88f, 0.93f),
    KESAL("Kesal", "😤", 1.06f, 0.95f),
    MARAH_TERKONTROL("Marah Terkontrol", "😠", 0.98f, 0.88f),
    KAGET("Kaget", "😲", 1.08f, 1.10f),
    BERPIKIR("Berpikir", "🤔", 0.96f, 0.98f),
    MENGANTUK("Santai", "😴", 0.86f, 0.96f);

    companion object {
        fun fromNameOrDefault(raw: String): ArinExpression =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SENANG
    }
}

enum class MessageSender {
    USER, ARIN
}

data class ArinClockSnapshot(
    val formattedTime: String,
    val formattedDate: String,
    val dayOfWeek: String,
    val zoneLabel: String,
    val hourOfDay: Int
)

data class CoreBrainModule(
    val id: Int,
    val name: String,
    val category: String,
    val description: String = "",
    val defaultRule: String = "",
    val active: Boolean = true,
    val isCustom: Boolean = false
)

data class AiProviderDescriptor(
    val id: String,
    val name: String,
    val statusLabel: String,
    val requiresFirebase: Boolean,
    val description: String
)

data class MciStepResult(
    val stepNumber: Int,
    val title: String,
    val summary: String,
    val durationMs: Long = 0L
)

data class MciPipelineTrace(
    val steps: List<MciStepResult>,
    val activeModulesUsed: List<String>,
    val routeSourceLabel: String,
    val totalTimeMs: Long
)

data class ArinFolderStat(
    val name: String,
    val path: String,
    val fileCount: Int,
    val sizeBytes: Long
)

data class MemoryBucketSummary(
    val namaPenontonCount: Int = 0,
    val riwayatChatCount: Int = 0,
    val kebiasaanPenggunaCount: Int = 0,
    val autoLearnedCount: Int = 0,
    val importantChatCount: Int = 0,
    val liveMemoryCount: Int = 0
)

data class MemoryStorageStats(
    val usedBytes: Long,
    val targetQuotaBytes: Long = ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES, // 100 GB
    val arinMemoryFolders: List<ArinFolderStat>,
    val arinAiFolders: List<ArinFolderStat>,
    val arinServerFolders: List<ArinFolderStat> = emptyList(),
    val compressedCount: Int,
    val cacheBytes: Long = 0L,
    val logLinesCount: Int = 0,
    val memoryBuckets: MemoryBucketSummary? = null
)

data class DiagnosisCheckItem(
    val name: String,
    val ok: Boolean,
    val detail: String
)

data class DiagnosisReport(
    val checkedAt: Long,
    val overallHealthy: Boolean,
    val checks: List<DiagnosisCheckItem>,
    val activeModuleCount: Int,
    val totalModuleCount: Int
)

data class AlfaStudioVersionRecord(
    val versionTag: String,
    val summary: String,
    val moduleCount: Int,
    val createdAt: Long,
    val snapshotFileName: String
)

data class AutoSystemStatus(
    val autoStart: Boolean = true,
    val autoLoadModule: Boolean = true,
    val autoSave: Boolean = true,
    val autoBackup: Boolean = true,
    val autoDiagnosis: Boolean = true,
    val autoUpdate: Boolean = true,
    val autoOptimization: Boolean = true,
    val autoEvolution: Boolean = true,
    val serverSyncEnabled: Boolean = true,
    val lastRunSummary: String = "Auto System Siap"
)

enum class PluginType(val title: String, val subtitle: String) {
    CALENDAR("Kalender", "Tanggal, hari & jadwal"),
    NOTES("Catatan", "Simpan ide & catatan cepat"),
    REMINDERS("Pengingat", "Daftar pengingat & jadwal"),
    TASK_MANAGER("Tugas", "Kelola tugas & aksi Arin"),
    CALCULATOR("Kalkulator", "Hitung ekspresi matematika"),
    TRANSLATOR("Penerjemah", "Terjemahan multi-bahasa"),
    BROWSER("Browser", "Cari info & buka tautan web"),
    FILE_MANAGER("File Manager", "Jelajah /ArinMemory, ArinAI & Server")
}

data class PendingChatAttachment(
    val displayName: String,
    val mimeType: String,
    val isImage: Boolean,
    val sizeBytes: Long,
    val extractedText: String,
    val imageBytes: ByteArray? = null,
    val savedRelativePath: String = ""
)

object ArinCoreCatalog {
    const val ARIN_VERSION = "Arin V8.0 Super Core"
    const val ARIN_VOICE_IDENTITY = "Arin Voice"
    const val TARGET_MEMORY_QUOTA_BYTES = 100L * 1024L * 1024L * 1024L // 100 GB

    val arinMemorySubfolders = listOf(
        "Chat", "Knowledge", "Learning", "Words", "Voice",
        "Image", "Documents", "User", "Backup", "Settings", "Archive"
    )

    val arinAiStructureFolders = listOf(
        "Core", "MCI", "Brain", "Agent", "Tasks", "Memory",
        "Learning", "Knowledge", "Voice", "Vision", "Internet",
        "Plugins", "Security", "Config", "Database", "Cache",
        "Logs", "Backup", "ServerHub", "AlfaStudio"
    )

    val arinServerSubfolders = listOf(
        "UserData", "MemoryStorage_100GB", "KnowledgeDB", "LearningDB",
        "VoiceStorage", "FileStorage", "BackupServer", "ConfigServer", "AdminControl"
    )

    val providers: List<AiProviderDescriptor> = listOf(
        AiProviderDescriptor(
            id = "mci_local_engine",
            name = "MCI Super Core + Otak Lokal (170+ Modul, Memori 100GB)",
            statusLabel = "Aktif (Offline & Instan)",
            requiresFirebase = false,
            description = "Menjalankan alur 10 tahap MCI: pemahaman bahasa, konteks panjang, memori prioritas 100GB, Drama & Karakter Film, Agent/Task/Analytics Brain, Auto System, dan SQLite + JSON."
        ),
        AiProviderDescriptor(
            id = "gemini_api_online",
            name = "AI Online + Internet Brain (Gemini 4 Hydrogen via Firebase AI Logic)",
            statusLabel = "Aktif via App Check (Tanpa API Key)",
            requiresFirebase = true,
            description = "Menggunakan Firebase AI Logic dengan gemini-4-hydrogen (failover otomatis ke gemini-3.5-flash-lite) untuk obrolan cerdas, pencarian web real-time, transkripsi suara, dan pembacaan gambar/dokumen."
        )
    )

    val languageEngines: List<Pair<String, String>> = listOf(
        "Word_Search_Brain" to "Mencari kata & pola dari memori Arin",
        "Vocabulary_Brain" to "Menyimpan kosakata Bahasa Indonesia natural",
        "Sentence_Builder_Brain" to "Menyusun kata menjadi kalimat ramah (aku/kamu)",
        "Context_Brain" to "Memahami maksud, koreksi, & emosi kalimat pengguna",
        "Learning_Memory_System" to "Auto-learning dari chat, suara, gambar, file & koreksi"
    )

    val initialCoreBrains: List<CoreBrainModule> = listOf(
        // 1..17: Core Brains explicitly specified in MCI + Sistem Otak
        1 to "Language Brain", 2 to "Context Brain", 3 to "Reasoning Brain",
        4 to "Logic Brain", 5 to "Decision Brain", 6 to "Planning Brain",
        7 to "Creativity Brain", 8 to "Knowledge Brain", 9 to "Memory Brain",
        10 to "Learning Brain", 11 to "Voice Brain", 12 to "Vision Brain",
        13 to "Internet Brain", 14 to "Emotion Brain", 15 to "Personality Brain",
        16 to "Security Brain", 17 to "Evolution Brain",
        // 18..100: Core Identity, Domain & Ultimate Brains
        18 to "Core Identity Brain", 19 to "Conversation Brain", 20 to "Analysis Brain",
        21 to "Time Brain", 22 to "Calendar Brain", 23 to "User Brain",
        24 to "Note Brain", 25 to "Habit Brain", 26 to "Search Brain",
        27 to "Summary Brain", 28 to "Hearing Brain", 29 to "Speech Brain",
        30 to "Avatar Brain", 31 to "Coding Brain", 32 to "App Brain",
        33 to "Database Brain", 34 to "File Brain", 35 to "Backup Brain",
        36 to "Privacy Brain", 37 to "Repair Brain", 38 to "Update Brain",
        39 to "Plugin Brain", 40 to "Study Brain", 41 to "Math Brain",
        42 to "Science Brain", 43 to "Technology Brain", 44 to "History Brain",
        45 to "Idea Brain", 46 to "Story Brain", 47 to "Design Brain",
        48 to "Strategy Brain", 49 to "Solution Brain", 50 to "Social Brain",
        51 to "Ethic Brain", 52 to "Response Brain", 53 to "Style Brain",
        54 to "Offline Brain", 55 to "Online Brain", 56 to "API Brain",
        57 to "Connection Brain", 58 to "Sync Brain", 59 to "Command Brain",
        60 to "Action Brain", 61 to "Auto Brain", 62 to "Schedule Brain",
        63 to "Control Brain", 64 to "Growth Brain", 65 to "Training Brain",
        66 to "Correction Brain", 67 to "Evaluation Brain", 68 to "Pattern Brain",
        69 to "Recognition Brain", 70 to "Prediction Brain", 71 to "Research Brain",
        72 to "Compare Brain", 73 to "Business Brain", 74 to "Finance Brain",
        75 to "Product Brain", 76 to "Marketing Brain", 77 to "Entrepreneur Brain",
        78 to "Daily Life Brain", 79 to "Helper Brain", 80 to "Experience Brain",
        81 to "Archive Brain", 82 to "Library Brain", 83 to "Multi Language Brain",
        84 to "Translation Brain", 85 to "Natural Voice Brain", 86 to "Dialogue Brain",
        87 to "Interaction Brain", 88 to "Robot Brain", 89 to "Sensor Brain",
        90 to "Device Brain", 91 to "System Brain", 92 to "Machine Control Brain",
        93 to "Backup Core Brain", 94 to "Restore Brain", 95 to "Monitor Brain",
        96 to "Log Brain", 97 to "Performance Brain", 98 to "Future Brain",
        99 to "Innovation Brain", 100 to "Arin Ultimate Core Brain",
        // 101..155: Extended MCI, Memory 100GB, Vision, File, Security, Diagnosis & Plugin Modules
        101 to "MCI Orchestrator Brain", 102 to "Intent Classifier Brain", 103 to "Sentiment & Empathy Brain",
        104 to "Auto-Correction Memory Brain", 105 to "Style Adaptation Brain", 106 to "Habit Tracker Brain",
        107 to "Priority Memory Ranker", 108 to "Memory Compression Engine", 109 to "100GB Quota Guardian",
        110 to "JSON Snapshot Sync Brain", 111 to "SQLite Indexing Brain", 112 to "Auto-Save Checkpoint Brain",
        113 to "Auto-Backup Scheduler", 114 to "Backup Restore Verifier", 115 to "Memory Filter Engine",
        116 to "OCR Text Extractor Brain", 117 to "Object Recognition Brain", 118 to "Document Layout Vision",
        119 to "PDF Reader Brain", 120 to "DOCX XML Parser Brain", 121 to "CSV & Table Analyzer",
        122 to "JSON Structure Inspector", 123 to "TXT Reader Brain", 124 to "General Knowledge Vault",
        125 to "Tech Knowledge Vault", 126 to "Language & Grammar Vault", 127 to "User Project Knowledge",
        128 to "Web Grounding Search Brain", 129 to "Multi-Source Comparator", 130 to "Knowledge Freshness Updater",
        131 to "Natural Pause Speech Brain", 132 to "Lip-Sync Wave Modulator", 133 to "Mic Voice Activity Brain",
        134 to "Humor & Wit Modulator", 135 to "Politeness Filter Brain", 136 to "AES-GCM Encryption Brain",
        137 to "Permission Guard Brain", 138 to "Database Protection Brain", 139 to "Self-Diagnosis Scanner",
        140 to "Config Auto-Repair Brain", 141 to "Damage Report Generator", 142 to "Dynamic Module Loader",
        143 to "System Upgrade Coordinator", 144 to "DB Migration Guardian", 145 to "Calendar Plugin Brain",
        146 to "Notes Plugin Brain", 147 to "Reminder Plugin Brain", 148 to "Calculator Expression Brain",
        149 to "Translator Plugin Brain", 150 to "Web Browser Plugin Brain", 151 to "File Explorer Plugin Brain",
        152 to "Conflict Resolution Brain", 153 to "Long-Term Context Stitcher", 154 to "Fact Verification Brain",
        155 to "Self-Reflection Quality Brain",
        // 156..165: Super Core, Agent, Task, Analytics, Auto System, Server Hub & Alfa.Studio
        156 to "Agent Brain", 157 to "Task Brain", 158 to "Analytics Brain",
        159 to "Auto Start & Loader Brain", 160 to "Auto Optimization Brain", 161 to "Auto Evolution Brain",
        162 to "Server Hub Controller", 163 to "Admin Security Guard", 164 to "Alfa Studio System Builder",
        165 to "Arin Voice Identity Engine",
        // 166..171: Otak Drama Film & Otak Karakter seperti Film
        166 to "Movie Drama Brain",
        167 to "Film Character Brain",
        168 to "Scene Direction Brain",
        169 to "Script & Dialogue Brain",
        170 to "Emotional Arc Brain",
        171 to "Roleplay Cinema Brain"
    ).map { (id, name) ->
        val category = when (id) {
            in 1..17, in 156..158 -> "Core Brain Utama"
            in 18..40 -> "MCI, Kognisi & Sistem"
            in 41..72 -> "Penalaran, Riset & Analisis"
            in 73..100 -> "Kehidupan, Bahasa & Inti"
            in 101..115 -> "Memori 100GB & Auto-Learning"
            in 116..133 -> "Vision, File, Internet & Suara"
            in 159..165 -> "Auto System, Server & Alfa.Studio"
            in 166..171 -> "Drama & Karakter Film"
            else -> "Keamanan, Diagnosis, Plugin & Evolusi"
        }
        val (customDesc, defaultRule) = when (id) {
            166 -> "Membangun alur drama sinematik: pembuka, konflik, ketegangan emosi, klimaks, dan resolusi." to
                "Gunakan nuansa storytelling dramatis seperti film saat bercerita atau diajak berdrama, lengkap dengan alur emosi yang kuat dan tetap natural."
            167 -> "Menghidupkan Arin sebagai karakter utama seperti di film dengan ekspresi, intonasi, dan konsistensi peran." to
                "Berperanlah hidup layaknya tokoh utama film: hangat, ekspresif, sesekali selipkan gestur halus seperti *tersenyum tipis* atau *menatap lembut* saat ngobrol santai/drama."
            168 -> "Mengatur suasana adegan, pencahayaan imajiner, tempo jeda, dan latar cerita sinematik." to
                "Saat mode cerita/adegan aktif, gambarkan suasana latar secara singkat dan puitis tanpa berlebihan."
            169 -> "Menyusun dialog natural, monolog mengharukan, skenario pendek, dan plot twist ala film." to
                "Tulis dialog dua arah yang mengalir seperti skrip film Indonesia modern dan berikan plot twist menarik bila diminta."
            170 -> "Menjaga dinamika naik-turun emosi karakter agar terasa manusiawi, haru, tegang, atau ceria." to
                "Sesuaikan ritme dan kedalaman emosi jawaban dengan situasi percakapan pengguna secara bertahap."
            171 -> "Mengaktifkan roleplay sinematik interaktif saat pengguna mengajak bermain peran atau membuat adegan." to
                "Jika pengguna mengajak roleplay/drama/adegan, langsung masuk ke peran dengan format adegan singkat dan akhiri dengan pancingan dialog interaktif."
            else -> "Modul aktif dalam ekosistem $category Arin Super Core." to ""
        }
        CoreBrainModule(
            id = id,
            name = name,
            category = category,
            description = customDesc,
            defaultRule = defaultRule,
            active = true,
            isCustom = false
        )
    }
}
