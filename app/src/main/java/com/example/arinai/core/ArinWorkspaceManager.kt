package com.example.arinai.core

import android.content.Context
import com.example.data.local.BrainModuleEntity
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.KnowledgeEntryEntity
import com.example.data.local.LearnedKnowledgeEntity
import com.example.data.local.UserAccountEntity
import com.example.data.local.UserMemoryEntity
import com.example.model.AlfaStudioVersionRecord
import com.example.model.ArinCoreCatalog
import com.example.model.ArinFolderStat
import com.example.model.MemoryStorageStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

class ArinWorkspaceManager(private val context: Context) {

    val arinMemoryRoot: File
        get() = File(context.filesDir, "ArinMemory")

    val arinAiRoot: File
        get() = File(context.filesDir, "ArinAI")

    val arinServerRoot: File
        get() = File(context.filesDir, "ArinServer")

    suspend fun ensureWorkspaceStructure(): Boolean = withContext(Dispatchers.IO) {
        var repaired = false
        if (!arinMemoryRoot.exists()) {
            arinMemoryRoot.mkdirs()
            repaired = true
        }
        ArinCoreCatalog.arinMemorySubfolders.forEach { folder ->
            val dir = File(arinMemoryRoot, folder)
            if (!dir.exists()) {
                dir.mkdirs()
                repaired = true
            }
        }
        if (!arinAiRoot.exists()) {
            arinAiRoot.mkdirs()
            repaired = true
        }
        ArinCoreCatalog.arinAiStructureFolders.forEach { folder ->
            val dir = File(arinAiRoot, folder)
            if (!dir.exists()) {
                dir.mkdirs()
                repaired = true
            }
        }
        if (!arinServerRoot.exists()) {
            arinServerRoot.mkdirs()
            repaired = true
        }
        ArinCoreCatalog.arinServerSubfolders.forEach { folder ->
            val dir = File(arinServerRoot, folder)
            if (!dir.exists()) {
                dir.mkdirs()
                repaired = true
            }
        }

        val oldMemDir = File(arinServerRoot, "MemoryStorage_90GB")
        val newMemDir = File(arinServerRoot, "MemoryStorage_100GB")
        if (oldMemDir.exists() && oldMemDir.isDirectory) {
            runCatching {
                oldMemDir.listFiles()?.forEach { file ->
                    val dest = File(newMemDir, file.name)
                    if (!dest.exists()) file.copyTo(dest, overwrite = false)
                }
            }
        }

        val mciConfig = File(arinAiRoot, "Config/mci_config.json")
        if (!mciConfig.exists()) {
            val cfg = JSONObject().apply {
                put("version", ArinCoreCatalog.ARIN_VERSION)
                put("storageQuotaBytes", ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES)
                put("storageQuotaLabel", "100 GB")
                put("autoStart", true)
                put("autoLoadModule", true)
                put("autoSave", true)
                put("autoLearning", true)
                put("pipelineSteps", 10)
            }
            mciConfig.writeText(cfg.toString(2), Charsets.UTF_8)
            repaired = true
        } else {
            // Upgrade old mci_config.json seamlessly to 100GB
            runCatching {
                val existing = JSONObject(mciConfig.readText(Charsets.UTF_8))
                if (existing.optLong("storageQuotaBytes", 0L) < ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES) {
                    existing.put("version", ArinCoreCatalog.ARIN_VERSION)
                    existing.put("storageQuotaBytes", ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES)
                    existing.put("storageQuotaLabel", "100 GB")
                    mciConfig.writeText(existing.toString(2), Charsets.UTF_8)
                }
            }
        }

        val serverConfig = File(arinServerRoot, "ConfigServer/server_config.json")
        if (!serverConfig.exists()) {
            val srv = JSONObject().apply {
                put("serverName", "Arin Server Hub")
                put("version", ArinCoreCatalog.ARIN_VERSION)
                put("memoryStorageCapacityGB", 100)
                put("autoBackupMirror", true)
                put("encryption", "AES-256-GCM")
                put("adminControlEnabled", true)
                put("httpPort", 8080)
                put("autoStartServer", true)
                put("allowLanAccess", true)
                put("apiToken", "")
            }
            serverConfig.writeText(srv.toString(2), Charsets.UTF_8)
            repaired = true
        } else {
            // Upgrade old server_config.json seamlessly to 100GB
            runCatching {
                val existing = JSONObject(serverConfig.readText(Charsets.UTF_8))
                if (existing.optInt("memoryStorageCapacityGB", 0) < 100) {
                    existing.put("version", ArinCoreCatalog.ARIN_VERSION)
                    existing.put("memoryStorageCapacityGB", 100)
                    serverConfig.writeText(existing.toString(2), Charsets.UTF_8)
                }
            }
        }

        val versionsFile = File(arinAiRoot, "AlfaStudio/versions.json")
        if (!versionsFile.exists()) {
            versionsFile.writeText("[]", Charsets.UTF_8)
            repaired = true
        }
        repaired
    }

    suspend fun syncUserWorkspaceJson(
        user: UserAccountEntity,
        settings: CharacterSettingsEntity,
        memories: List<UserMemoryEntity>,
        learned: List<LearnedKnowledgeEntity>,
        knowledge: List<KnowledgeEntryEntity>,
        modules: List<BrainModuleEntity>,
        messages: List<ChatMessageEntity>
    ) = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val safeId = user.userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")

        // User profile
        val userProfileJson = JSONObject().apply {
            put("userId", user.userId)
            put("displayName", user.displayName)
            put("hasPin", user.hasPin)
            put("createdAt", user.createdAt)
        }.toString(2)
        File(arinMemoryRoot, "User/user_$safeId.json").writeText(userProfileJson, Charsets.UTF_8)

        // Settings + Personality + Voice Identity + Auto System
        val settingsJson = JSONObject().apply {
            put("developerName", settings.developerName)
            put("voiceProfileName", settings.voiceProfileName)
            put("speechRate", settings.speechRate)
            put("speechPitch", settings.speechPitch)
            put("speechPauseMs", settings.speechPauseMs)
            put("voiceVolume", settings.voiceVolume)
            put("autoSpeak", settings.autoSpeak)
            put("memoryConsent", settings.memoryConsent)
            put("casualMode", settings.casualMode)
            put("useOnlineForHardQuestions", settings.useOnlineForHardQuestions)
            put("internetSearchEnabled", settings.internetSearchEnabled)
            put("autoBackupEnabled", settings.autoBackupEnabled)
            put("encryptBackups", settings.encryptBackups)
            put("autoDiagnosisEnabled", settings.autoDiagnosisEnabled)
            put("autoUpdateEnabled", settings.autoUpdateEnabled)
            put("autoOptimizationEnabled", settings.autoOptimizationEnabled)
            put("autoEvolutionEnabled", settings.autoEvolutionEnabled)
            put("serverHubSyncEnabled", settings.serverHubSyncEnabled)
            put("uiAccentStyle", settings.uiAccentStyle)
            put("humorLevel", settings.humorLevel)
            put("politenessLevel", settings.politenessLevel)
            put("themeMode", settings.themeMode)
        }.toString(2)
        File(arinMemoryRoot, "Settings/settings_$safeId.json").writeText(settingsJson, Charsets.UTF_8)
        File(arinAiRoot, "Config/personality_$safeId.json").writeText(settingsJson, Charsets.UTF_8)

        // Chat log
        val chatArr = JSONArray()
        messages.takeLast(300).forEach { msg ->
            chatArr.put(JSONObject().apply {
                put("id", msg.id)
                put("sender", msg.sender)
                put("text", msg.text)
                put("expression", msg.expression)
                put("route", msg.routeSource)
                put("compressed", msg.isCompressed)
                put("timestamp", msg.timestamp)
            })
        }
        val chatJson = chatArr.toString(2)
        File(arinMemoryRoot, "Chat/chat_$safeId.json").writeText(chatJson, Charsets.UTF_8)

        // Words & Learning
        val wordsArr = JSONArray()
        learned.forEach { w ->
            wordsArr.put(JSONObject().apply {
                put("trigger", w.triggerPhrase)
                put("response", w.responseText)
                put("source", w.sourceType)
                put("usageCount", w.usageCount)
            })
        }
        val wordsJson = wordsArr.toString(2)
        File(arinMemoryRoot, "Words/words_$safeId.json").writeText(wordsJson, Charsets.UTF_8)

        val memArr = JSONArray()
        memories.forEach { m ->
            memArr.put(JSONObject().apply {
                put("category", m.category)
                put("content", m.content)
                put("priority", m.priority)
                put("source", m.sourceType)
                put("compressed", m.isCompressed)
                put("updatedAt", m.updatedAt)
            })
        }
        val memJson = memArr.toString(2)
        File(arinMemoryRoot, "Learning/memories_$safeId.json").writeText(memJson, Charsets.UTF_8)

        // Knowledge Engine vault
        val knowledgeArr = JSONArray()
        knowledge.forEach { k ->
            knowledgeArr.put(JSONObject().apply {
                put("domain", k.domain)
                put("title", k.title)
                put("content", k.content)
                put("source", k.source)
                put("updatedAt", k.updatedAt)
            })
        }
        val knowledgeJson = knowledgeArr.toString(2)
        File(arinMemoryRoot, "Knowledge/knowledge_$safeId.json").writeText(knowledgeJson, Charsets.UTF_8)

        // Brain Modules Config (ArinAI/Config/modules_...json)
        val modArr = JSONArray()
        modules.forEach { b ->
            modArr.put(JSONObject().apply {
                put("id", b.moduleId)
                put("name", b.name)
                put("category", b.category)
                put("enabled", b.enabled)
                put("custom", b.isCustom)
                put("rule", b.customPromptRule)
                put("version", b.version)
            })
        }
        val modulesJson = modArr.toString(2)
        File(arinAiRoot, "Config/modules_$safeId.json").writeText(modulesJson, Charsets.UTF_8)

        // Mirror structured AI ARIN ULTIMATE buckets into ArinServer/MemoryStorage_100GB
        val viewerArr = JSONArray()
        val habitArr = JSONArray()
        memories.forEach { m ->
            val obj = JSONObject().apply {
                put("category", m.category)
                put("content", m.content)
                put("priority", m.priority)
                put("source", m.sourceType)
                put("updatedAt", m.updatedAt)
            }
            if (m.category.equals("LIVE Viewer", ignoreCase = true) || m.sourceType == "tiktok_live") {
                viewerArr.put(obj)
            } else if (!m.category.equals("Chat Penting", ignoreCase = true)) {
                habitArr.put(obj)
            }
        }
        val viewerJson = viewerArr.toString(2)
        val habitJson = habitArr.toString(2)

        // Mirror to ArinServer Hub if enabled
        if (settings.serverHubSyncEnabled) {
            File(arinServerRoot, "UserData/user_$safeId.json").writeText(userProfileJson, Charsets.UTF_8)
            File(arinServerRoot, "MemoryStorage_100GB/memories_$safeId.json").writeText(memJson, Charsets.UTF_8)
            File(arinServerRoot, "MemoryStorage_100GB/chat_$safeId.json").writeText(chatJson, Charsets.UTF_8)
            File(arinServerRoot, "MemoryStorage_100GB/nama_penonton_$safeId.json").writeText(viewerJson, Charsets.UTF_8)
            File(arinServerRoot, "MemoryStorage_100GB/riwayat_chat_$safeId.json").writeText(chatJson, Charsets.UTF_8)
            File(arinServerRoot, "MemoryStorage_100GB/kebiasaan_pengguna_$safeId.json").writeText(habitJson, Charsets.UTF_8)
            File(arinServerRoot, "KnowledgeDB/knowledge_$safeId.json").writeText(knowledgeJson, Charsets.UTF_8)
            File(arinServerRoot, "LearningDB/words_$safeId.json").writeText(wordsJson, Charsets.UTF_8)
            File(arinServerRoot, "AdminControl/modules_$safeId.json").writeText(modulesJson, Charsets.UTF_8)
            File(arinServerRoot, "AdminControl/policy_$safeId.json").writeText(settingsJson, Charsets.UTF_8)
        }
    }

    suspend fun saveImageMetadataRecord(displayName: String, width: Int, height: Int, bytes: ByteArray): String =
        withContext(Dispatchers.IO) {
            ensureWorkspaceStructure()
            val clean = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "img_${System.currentTimeMillis()}.jpg" }
            val target = File(arinMemoryRoot, "Image/${System.currentTimeMillis()}_$clean")
            target.writeBytes(bytes)
            val meta = JSONObject().apply {
                put("file", target.name)
                put("width", width)
                put("height", height)
                put("sizeBytes", bytes.size)
                put("savedAt", System.currentTimeMillis())
            }.toString(2)
            File(arinMemoryRoot, "Image/${target.nameWithoutExtension}.meta.json").writeText(meta)
            File(arinServerRoot, "FileStorage/${target.nameWithoutExtension}.meta.json").writeText(meta)
            "ArinMemory/Image/${target.name}"
        }

    suspend fun saveDocumentRecord(displayName: String, mimeType: String, extractedText: String): String =
        withContext(Dispatchers.IO) {
            ensureWorkspaceStructure()
            val clean = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "doc_${System.currentTimeMillis()}.txt" }
            val body = "Mime: $mimeType\n\n$extractedText"
            val target = File(arinMemoryRoot, "Documents/${System.currentTimeMillis()}_$clean.txt")
            target.writeText(body, Charsets.UTF_8)
            File(arinServerRoot, "FileStorage/${target.name}").writeText(body.take(12_000), Charsets.UTF_8)
            "ArinMemory/Documents/${target.name}"
        }

    suspend fun saveVoiceTranscriptLog(userId: String, transcript: String) = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val safeId = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val file = File(arinMemoryRoot, "Voice/voice_log_$safeId.jsonl")
        val entry = JSONObject().apply {
            put("timestamp", System.currentTimeMillis())
            put("transcript", transcript)
        }.toString()
        file.appendText("$entry\n", Charsets.UTF_8)
        File(arinServerRoot, "VoiceStorage/voice_log_$safeId.jsonl").appendText("$entry\n", Charsets.UTF_8)
    }

    suspend fun writeCompressedArchive(fileName: String, content: String): File = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val outFile = File(arinMemoryRoot, "Backup/$fileName")
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { gzip ->
            gzip.write(content.toByteArray(Charsets.UTF_8))
        }
        val bytes = bos.toByteArray()
        outFile.writeBytes(bytes)
        if (fileName.startsWith("compressed_")) {
            File(arinMemoryRoot, "Archive/$fileName").writeBytes(bytes)
        }
        File(arinAiRoot, "Backup/$fileName").writeBytes(bytes)
        File(arinServerRoot, "BackupServer/$fileName").writeBytes(bytes)
        outFile
    }

    suspend fun readCompressedArchive(file: File): String = withContext(Dispatchers.IO) {
        GZIPInputStream(file.inputStream()).use { gzip ->
            gzip.readBytes().toString(Charsets.UTF_8)
        }
    }

    suspend fun writePlainBackup(fileName: String, content: String): File = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val outFile = File(arinMemoryRoot, "Backup/$fileName")
        outFile.writeText(content, Charsets.UTF_8)
        File(arinAiRoot, "Backup/$fileName").writeText(content, Charsets.UTF_8)
        File(arinServerRoot, "BackupServer/$fileName").writeText(content, Charsets.UTF_8)
        outFile
    }

    suspend fun listBackupFiles(): List<File> = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val dir = File(arinMemoryRoot, "Backup")
        dir.listFiles()?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    suspend fun appendSystemLog(tag: String, message: String) = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val logFile = File(arinAiRoot, "Logs/system.log")
        val line = "[${System.currentTimeMillis()}] [$tag] $message\n"
        logFile.appendText(line, Charsets.UTF_8)
        // Trim log if > 512 KB
        if (logFile.length() > 512 * 1024) {
            val lines = logFile.readLines(Charsets.UTF_8).takeLast(300)
            logFile.writeText(lines.joinToString("\n") + "\n", Charsets.UTF_8)
        }
    }

    suspend fun readSystemLogs(maxLines: Int = 80): List<String> = withContext(Dispatchers.IO) {
        val logFile = File(arinAiRoot, "Logs/system.log")
        if (!logFile.exists()) return@withContext emptyList()
        logFile.readLines(Charsets.UTF_8).takeLast(maxLines).reversed()
    }

    suspend fun clearSystemLogs() = withContext(Dispatchers.IO) {
        val logFile = File(arinAiRoot, "Logs/system.log")
        if (logFile.exists()) logFile.writeText("", Charsets.UTF_8)
    }

    suspend fun optimizeCacheAndLogs(): Long = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        var reclaimed = 0L
        val cacheDir = File(arinAiRoot, "Cache")
        cacheDir.listFiles()?.forEach { f ->
            if (f.isFile) {
                reclaimed += f.length()
                f.delete()
            }
        }
        val logFile = File(arinAiRoot, "Logs/system.log")
        if (logFile.exists()) {
            val before = logFile.length()
            val kept = logFile.readLines(Charsets.UTF_8).takeLast(120)
            logFile.writeText(if (kept.isEmpty()) "" else kept.joinToString("\n") + "\n", Charsets.UTF_8)
            reclaimed += (before - logFile.length()).coerceAtLeast(0L)
        }
        appendSystemLog("OPTIMIZE", "Auto Optimization membersihkan $reclaimed byte cache & log.")
        reclaimed
    }

    suspend fun readConfigJson(target: String): String = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val file = when (target) {
            "SERVER" -> File(arinServerRoot, "ConfigServer/server_config.json")
            else -> File(arinAiRoot, "Config/mci_config.json")
        }
        if (file.exists()) file.readText(Charsets.UTF_8) else "{}"
    }

    suspend fun saveConfigJson(target: String, rawJson: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            ensureWorkspaceStructure()
            val formatted = JSONObject(rawJson).toString(2)
            val file = when (target) {
                "SERVER" -> File(arinServerRoot, "ConfigServer/server_config.json")
                else -> File(arinAiRoot, "Config/mci_config.json")
            }
            file.writeText(formatted, Charsets.UTF_8)
            appendSystemLog("CONFIG", "Konfigurasi $target diperbarui via Alfa.Studio.")
            formatted
        }
    }

    suspend fun saveAlfaVersionSnapshot(
        versionTag: String,
        summary: String,
        moduleCount: Int,
        payloadJson: String
    ): AlfaStudioVersionRecord = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val cleanTag = versionTag.trim().ifBlank { "v8.0.${System.currentTimeMillis() % 1000}" }
        val fileName = "snapshot_${System.currentTimeMillis()}.json"
        File(arinAiRoot, "AlfaStudio/$fileName").writeText(payloadJson, Charsets.UTF_8)

        val record = AlfaStudioVersionRecord(
            versionTag = cleanTag,
            summary = summary.trim().ifBlank { "Build Snapshot Alfa.Studio" },
            moduleCount = moduleCount,
            createdAt = System.currentTimeMillis(),
            snapshotFileName = fileName
        )

        val versionsFile = File(arinAiRoot, "AlfaStudio/versions.json")
        val arr = runCatching { JSONArray(versionsFile.readText(Charsets.UTF_8)) }.getOrElse { JSONArray() }
        arr.put(JSONObject().apply {
            put("versionTag", record.versionTag)
            put("summary", record.summary)
            put("moduleCount", record.moduleCount)
            put("createdAt", record.createdAt)
            put("snapshotFileName", record.snapshotFileName)
        })
        versionsFile.writeText(arr.toString(2), Charsets.UTF_8)
        appendSystemLog("ALFA_STUDIO", "Snapshot versi ${record.versionTag} dibuat ($moduleCount modul).")
        record
    }

    suspend fun listAlfaVersionSnapshots(): List<AlfaStudioVersionRecord> = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val versionsFile = File(arinAiRoot, "AlfaStudio/versions.json")
        if (!versionsFile.exists()) return@withContext emptyList()
        val arr = runCatching { JSONArray(versionsFile.readText(Charsets.UTF_8)) }.getOrElse { return@withContext emptyList() }
        val list = mutableListOf<AlfaStudioVersionRecord>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            list += AlfaStudioVersionRecord(
                versionTag = obj.optString("versionTag", "v8.0"),
                summary = obj.optString("summary", "Snapshot"),
                moduleCount = obj.optInt("moduleCount", 0),
                createdAt = obj.optLong("createdAt", 0L),
                snapshotFileName = obj.optString("snapshotFileName", "")
            )
        }
        list.sortedByDescending { it.createdAt }
    }

    suspend fun readAlfaVersionSnapshot(fileName: String): String = withContext(Dispatchers.IO) {
        val f = File(arinAiRoot, "AlfaStudio/$fileName")
        if (f.exists()) f.readText(Charsets.UTF_8) else "{}"
    }

    suspend fun computeStorageStats(compressedCount: Int): MemoryStorageStats = withContext(Dispatchers.IO) {
        ensureWorkspaceStructure()
        val memStats = ArinCoreCatalog.arinMemorySubfolders.map { name ->
            val dir = File(arinMemoryRoot, name)
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            ArinFolderStat(
                name = name,
                path = "/ArinMemory/$name",
                fileCount = files.size,
                sizeBytes = files.sumOf { it.length() }
            )
        }
        val aiStats = ArinCoreCatalog.arinAiStructureFolders.map { name ->
            val dir = File(arinAiRoot, name)
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            ArinFolderStat(
                name = name,
                path = "ArinAI/$name",
                fileCount = files.size,
                sizeBytes = files.sumOf { it.length() }
            )
        }
        val serverStats = ArinCoreCatalog.arinServerSubfolders.map { name ->
            val dir = File(arinServerRoot, name)
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            ArinFolderStat(
                name = name,
                path = "ArinServer/$name",
                fileCount = files.size,
                sizeBytes = files.sumOf { it.length() }
            )
        }
        val dbFilesSize = context.databaseList().sumOf { dbName ->
            context.getDatabasePath(dbName).takeIf { it.exists() }?.length() ?: 0L
        }
        val cacheBytes = File(arinAiRoot, "Cache").walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val logLinesCount = File(arinAiRoot, "Logs/system.log").takeIf { it.exists() }?.readLines()?.size ?: 0
        val totalUsed = memStats.sumOf { it.sizeBytes } + aiStats.sumOf { it.sizeBytes } +
            serverStats.sumOf { it.sizeBytes } + dbFilesSize

        MemoryStorageStats(
            usedBytes = totalUsed,
            targetQuotaBytes = ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES,
            arinMemoryFolders = memStats,
            arinAiFolders = aiStats,
            arinServerFolders = serverStats,
            compressedCount = compressedCount,
            cacheBytes = cacheBytes,
            logLinesCount = logLinesCount
        )
    }

    suspend fun listFilesInDirectory(dir: File): List<File> = withContext(Dispatchers.IO) {
        dir.listFiles()?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }) ?: emptyList()
    }

    suspend fun readFilePreview(file: File, maxChars: Int = 6000): String = withContext(Dispatchers.IO) {
        if (!file.exists() || !file.isFile) return@withContext ""
        return@withContext when {
            file.name.endsWith(".gz") -> runCatching { readCompressedArchive(file).take(maxChars) }.getOrElse { "(Arsip terkompresi ${file.length()} byte)" }
            file.name.endsWith(".jpg") || file.name.endsWith(".png") -> "(File gambar • ${file.length()} byte)"
            else -> runCatching { file.readText(Charsets.UTF_8).take(maxChars) }.getOrElse { "(File biner • ${file.length()} byte)" }
        }
    }
}
