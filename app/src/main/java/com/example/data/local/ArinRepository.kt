package com.example.data.local

import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.security.SecurityEngine
import com.example.model.AlfaStudioVersionRecord
import com.example.model.ArinCoreCatalog
import com.example.model.ArinExpression
import com.example.model.MemoryBucketSummary
import com.example.model.MemoryStorageStats
import com.example.model.MessageSender
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

class ArinRepository(
    private val dao: ArinDao,
    private val otakStore: OtakArinFileStore,
    private val workspace: ArinWorkspaceManager,
    private val security: SecurityEngine
) {
    fun observeAllUsers(): Flow<List<UserAccountEntity>> = dao.observeAllUsers()
    fun observeMessages(userId: String): Flow<List<ChatMessageEntity>> = dao.observeMessages(userId)
    fun observeFavoriteMessages(userId: String): Flow<List<ChatMessageEntity>> = dao.observeFavoriteMessages(userId)
    fun observeMemories(userId: String): Flow<List<UserMemoryEntity>> = dao.observeMemories(userId)
    fun observeSettings(userId: String): Flow<CharacterSettingsEntity?> = dao.observeSettings(userId)
    fun observeLearnedKnowledge(userId: String): Flow<List<LearnedKnowledgeEntity>> = dao.observeLearnedKnowledge(userId)
    fun observeBrainModules(userId: String): Flow<List<BrainModuleEntity>> = dao.observeBrainModules(userId)
    fun observeKnowledgeEntries(userId: String): Flow<List<KnowledgeEntryEntity>> = dao.observeKnowledgeEntries(userId)
    fun observePluginItems(userId: String): Flow<List<PluginItemEntity>> = dao.observePluginItems(userId)
    fun observeDiagnosisLogs(userId: String): Flow<List<DiagnosisLogEntity>> = dao.observeDiagnosisLogs(userId)

    suspend fun setMessageFavorite(userId: String, messageId: Long, isFavorite: Boolean) =
        dao.setMessageFavorite(messageId, userId, isFavorite)

    suspend fun ensureWorkspaceAndModules(userId: String) {
        workspace.ensureWorkspaceStructure()
        val existing = dao.getBrainModulesSnapshot(userId)
        if (existing.isEmpty()) {
            val seeded = ArinCoreCatalog.initialCoreBrains.map { m ->
                BrainModuleEntity(
                    userId = userId,
                    moduleId = m.id,
                    name = m.name,
                    category = m.category,
                    description = m.description,
                    customPromptRule = m.defaultRule,
                    enabled = m.active,
                    isCustom = false
                )
            }
            dao.upsertBrainModules(seeded)
        } else if (existing.size < ArinCoreCatalog.initialCoreBrains.size) {
            val existingIds = existing.map { it.moduleId }.toSet()
            val missing = ArinCoreCatalog.initialCoreBrains
                .filter { it.id !in existingIds }
                .map { m ->
                    BrainModuleEntity(
                        userId = userId,
                        moduleId = m.id,
                        name = m.name,
                        category = m.category,
                        description = m.description,
                        customPromptRule = m.defaultRule,
                        enabled = m.active,
                        isCustom = false
                    )
                }
            if (missing.isNotEmpty()) dao.upsertBrainModules(missing)
        }
        val knowledge = dao.getKnowledgeEntriesSnapshot(userId)
        if (knowledge.isEmpty()) {
            seedDefaultKnowledge(userId)
        }
    }

    private suspend fun seedDefaultKnowledge(userId: String) {
        val defaults = listOf(
            KnowledgeEntryEntity(
                userId = userId,
                domain = "Umum",
                title = "Identitas Ai Arin Super Core",
                content = "Arin adalah AI asisten pribadi berbahasa Indonesia dengan alur berpikir MCI 10 tahap, 171+ modul otak (termasuk Drama & Karakter Film, Agent, Task, Analytics), Arin Server Hub, Alfa.Studio, dan memori adaptif hingga target 100 GB.",
                source = "Core Identity Brain"
            ),
            KnowledgeEntryEntity(
                userId = userId,
                domain = "Teknologi",
                title = "Arsitektur Hybrid MCI + Gemini",
                content = "MCI memprioritaskan Otak Lokal offline untuk memori, bahasa, dan plugin, lalu memakai AI Online & Internet Brain saat dibutuhkan.",
                source = "Technology Brain"
            ),
            KnowledgeEntryEntity(
                userId = userId,
                domain = "Bahasa",
                title = "Gaya Bahasa Natural Aku-Kamu",
                content = "Arin menggunakan bahasa Indonesia yang hangat, sopan, sabar, dan menyesuaikan gaya bicara pengguna.",
                source = "Language Brain"
            )
        )
        defaults.forEach { dao.upsertKnowledgeEntry(it) }
    }

    suspend fun createAccount(displayName: String, rawPin: String): UserAccountEntity {
        val cleanName = displayName.trim().ifBlank { "Sahabat Arin" }
        val userId = "usr_${UUID.randomUUID().toString().take(8)}"
        val hasPin = rawPin.isNotBlank()
        val account = UserAccountEntity(
            userId = userId,
            displayName = cleanName,
            pinHash = if (hasPin) sha256(rawPin.trim()) else "",
            hasPin = hasPin
        )
        dao.upsertUser(account)
        val defaultSettings = CharacterSettingsEntity(userId = userId)
        dao.upsertSettings(defaultSettings)
        ensureWorkspaceAndModules(userId)
        dao.upsertMemory(
            UserMemoryEntity(
                userId = userId,
                category = "Nama",
                content = cleanName,
                priority = 5,
                sourceType = "manual"
            )
        )
        dao.insertMessage(
            ChatMessageEntity(
                userId = userId,
                sender = MessageSender.ARIN.name,
                text = "Hai $cleanName! Aku Arin dengan MCI Ultimate aktif 😊✨ Aku siap ngobrol, belajar otomatis dari kamu, membaca gambar atau dokumen, dan membantu tugas harianmu. Ada yang bisa aku bantu?",
                expression = ArinExpression.SENANG.name,
                isPlaceholderAi = false,
                routeSource = "🧠 MCI • Otak Lokal"
            )
        )
        syncOtakJson(userId)
        return account
    }

    suspend fun verifyPin(account: UserAccountEntity, rawPin: String): Boolean {
        if (!account.hasPin) return true
        return account.pinHash == sha256(rawPin.trim())
    }

    suspend fun addMessage(
        userId: String,
        sender: MessageSender,
        text: String,
        expression: ArinExpression,
        isPlaceholderAi: Boolean = false,
        routeSource: String = "🧠 Otak Lokal • Karakter Arin",
        attachmentSummary: String = "",
        mciTraceSummary: String = ""
    ) {
        dao.insertMessage(
            ChatMessageEntity(
                userId = userId,
                sender = sender.name,
                text = text,
                expression = expression.name,
                isPlaceholderAi = isPlaceholderAi,
                routeSource = routeSource,
                attachmentSummary = attachmentSummary,
                mciTraceSummary = mciTraceSummary
            )
        )
    }

    suspend fun getRecentMessages(userId: String, limit: Int = 14): List<ChatMessageEntity> =
        dao.getRecentMessages(userId, limit)

    suspend fun getMemoriesSnapshot(userId: String): List<UserMemoryEntity> =
        dao.getMemoriesSnapshot(userId)

    /**
     * Inserts a new memory or updates an existing memory ("Perbarui Memori Lama").
     * Returns true when an existing record was updated, false when a new record was saved.
     */
    suspend fun upsertMemory(
        userId: String,
        category: String,
        content: String,
        priority: Int = 3,
        sourceType: String = "chat"
    ): Boolean {
        val cleanContent = content.trim()
        if (cleanContent.isBlank()) return false
        val snapshot = dao.getMemoriesSnapshot(userId)
        val existing = when {
            category.equals("LIVE Viewer", ignoreCase = true) -> {
                val handle = Regex("@([A-Za-z0-9._-]+)").find(cleanContent)?.value
                if (handle != null) {
                    snapshot.firstOrNull {
                        it.category.equals("LIVE Viewer", ignoreCase = true) &&
                            it.content.contains(handle, ignoreCase = true)
                    }
                } else null
            }
            category in listOf("Catatan", "Proyek", "Dokumen", "Chat Penting") -> null
            else -> snapshot.firstOrNull { it.category.equals(category, ignoreCase = true) }
        }
        val entity = if (existing != null) {
            existing.copy(
                content = cleanContent,
                priority = maxOf(existing.priority, priority.coerceIn(1, 5)),
                sourceType = sourceType,
                isCompressed = false,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            UserMemoryEntity(
                userId = userId,
                category = category,
                content = cleanContent,
                priority = priority.coerceIn(1, 5),
                sourceType = sourceType
            )
        }
        dao.upsertMemory(entity)
        syncOtakJson(userId)
        return existing != null
    }

    suspend fun updateMemoryById(userId: String, id: Long, category: String, content: String, priority: Int) {
        val existing = dao.getMemoriesSnapshot(userId).firstOrNull { it.id == id } ?: return
        dao.upsertMemory(
            existing.copy(
                category = category,
                content = content.trim(),
                priority = priority.coerceIn(1, 5),
                isCompressed = false,
                updatedAt = System.currentTimeMillis()
            )
        )
        syncOtakJson(userId)
    }

    suspend fun deleteMemory(userId: String, id: Long) {
        dao.deleteMemory(id, userId)
        syncOtakJson(userId)
    }

    suspend fun clearMemories(userId: String) {
        dao.clearMemoriesForUser(userId)
        syncOtakJson(userId)
    }

    suspend fun clearMessages(userId: String) {
        dao.clearMessagesForUser(userId)
        syncOtakJson(userId)
    }

    suspend fun getSettingsSnapshot(userId: String): CharacterSettingsEntity {
        return dao.getSettingsSnapshot(userId) ?: CharacterSettingsEntity(userId = userId).also {
            dao.upsertSettings(it)
        }
    }

    suspend fun updateSettings(settings: CharacterSettingsEntity) {
        dao.upsertSettings(settings)
        syncOtakJson(settings.userId)
    }

    suspend fun getLearnedSnapshot(userId: String): List<LearnedKnowledgeEntity> =
        dao.getLearnedKnowledgeSnapshot(userId)

    suspend fun teachKnowledge(
        userId: String,
        trigger: String,
        response: String,
        sourceType: String = "chat"
    ): Boolean {
        val cleanTrigger = trigger.trim().lowercase()
        val cleanResponse = response.trim()
        if (cleanTrigger.isBlank() || cleanResponse.isBlank()) return false

        // Auto Learning rule: Cek data lama -> Jika baru simpan, jika lama perbarui
        val existing = dao.getLearnedKnowledgeSnapshot(userId)
            .firstOrNull { it.triggerPhrase == cleanTrigger }
        val updated = if (existing != null) {
            existing.copy(
                responseText = cleanResponse,
                sourceType = sourceType,
                updatedAt = System.currentTimeMillis()
            )
        } else {
            LearnedKnowledgeEntity(
                userId = userId,
                triggerPhrase = cleanTrigger,
                responseText = cleanResponse,
                sourceType = sourceType
            )
        }
        dao.insertLearnedKnowledge(updated)
        syncOtakJson(userId)
        return existing != null
    }

    suspend fun markKnowledgeUsed(id: Long) {
        dao.incrementKnowledgeUsage(id)
    }

    suspend fun deleteLearnedKnowledge(userId: String, id: Long) {
        dao.deleteLearnedKnowledge(id, userId)
        syncOtakJson(userId)
    }

    // --- 155+ Brain Modules & Evolution Engine ---
    suspend fun getBrainModulesSnapshot(userId: String): List<BrainModuleEntity> {
        ensureWorkspaceAndModules(userId)
        return dao.getBrainModulesSnapshot(userId)
    }

    suspend fun setBrainModuleEnabled(userId: String, moduleId: Int, enabled: Boolean) {
        dao.setBrainModuleEnabled(userId, moduleId, enabled)
        syncOtakJson(userId)
    }

    suspend fun updateBrainModule(
        userId: String,
        moduleId: Int,
        name: String,
        category: String,
        description: String,
        customRule: String
    ) {
        val current = dao.getBrainModulesSnapshot(userId).firstOrNull { it.moduleId == moduleId } ?: return
        dao.upsertBrainModule(
            current.copy(
                name = name.trim().ifBlank { current.name },
                category = category.trim().ifBlank { current.category },
                description = description.trim(),
                customPromptRule = customRule.trim(),
                version = current.version + 1,
                updatedAt = System.currentTimeMillis()
            )
        )
        syncOtakJson(userId)
    }

    suspend fun addCustomBrainModule(
        userId: String,
        name: String,
        category: String,
        description: String,
        customRule: String
    ) {
        val existing = dao.getBrainModulesSnapshot(userId)
        val nextId = (existing.maxOfOrNull { it.moduleId } ?: 155) + 1
        dao.upsertBrainModule(
            BrainModuleEntity(
                userId = userId,
                moduleId = nextId,
                name = name.trim(),
                category = category.trim().ifBlank { "Modul Kustom" },
                description = description.trim().ifBlank { "Modul evolusi yang ditambahkan pengguna." },
                customPromptRule = customRule.trim(),
                enabled = true,
                isCustom = true,
                version = 1
            )
        )
        syncOtakJson(userId)
    }

    suspend fun deleteCustomBrainModule(userId: String, moduleId: Int) {
        dao.deleteCustomBrainModule(userId, moduleId)
        syncOtakJson(userId)
    }

    // --- Knowledge Engine ---
    suspend fun getKnowledgeEntriesSnapshot(userId: String): List<KnowledgeEntryEntity> =
        dao.getKnowledgeEntriesSnapshot(userId)

    suspend fun upsertKnowledgeEntry(userId: String, domain: String, title: String, content: String, source: String) {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        if (cleanTitle.isBlank() || cleanContent.isBlank()) return
        val existing = dao.getKnowledgeEntriesSnapshot(userId).firstOrNull {
            it.title.equals(cleanTitle, ignoreCase = true) && it.domain.equals(domain, ignoreCase = true)
        }
        val entry = if (existing != null) {
            existing.copy(content = cleanContent, source = source, updatedAt = System.currentTimeMillis())
        } else {
            KnowledgeEntryEntity(
                userId = userId,
                domain = domain,
                title = cleanTitle,
                content = cleanContent,
                source = source
            )
        }
        dao.upsertKnowledgeEntry(entry)
        syncOtakJson(userId)
    }

    suspend fun deleteKnowledgeEntry(userId: String, id: Long) {
        dao.deleteKnowledgeEntry(id, userId)
        syncOtakJson(userId)
    }

    // --- Plugin Engine (Notes & Reminders) ---
    suspend fun addPluginItem(userId: String, type: String, title: String, content: String, scheduleText: String = "") {
        dao.upsertPluginItem(
            PluginItemEntity(
                userId = userId,
                type = type,
                title = title.trim(),
                content = content.trim(),
                scheduleText = scheduleText.trim()
            )
        )
    }

    suspend fun togglePluginItemDone(userId: String, id: Long, done: Boolean) {
        dao.setPluginItemDone(userId, id, done)
    }

    suspend fun deletePluginItem(userId: String, id: Long) {
        dao.deletePluginItem(userId, id)
    }

    suspend fun getPluginItemsSnapshot(userId: String): List<PluginItemEntity> =
        dao.getPluginItemsSnapshot(userId)

    // --- Memory Compression, Backup & Restore ---
    suspend fun compressMemory(userId: String): Pair<Int, File?> {
        val allMsgs = dao.getAllMessagesSnapshot(userId)
        val oldMsgs = if (allMsgs.size > 20) allMsgs.dropLast(20).filter { !it.isCompressed } else emptyList()
        val compressedMemCount = dao.compressLowPriorityMemories(userId)

        var archiveFile: File? = null
        if (oldMsgs.isNotEmpty()) {
            val archiveArr = JSONArray()
            oldMsgs.forEach { msg ->
                archiveArr.put(JSONObject().apply {
                    put("sender", msg.sender)
                    put("text", msg.text)
                    put("timestamp", msg.timestamp)
                })
            }
            archiveFile = workspace.writeCompressedArchive(
                "compressed_chat_${userId}_${System.currentTimeMillis()}.json.gz",
                archiveArr.toString()
            )
            dao.markMessagesCompressed(userId, oldMsgs.map { it.id })
        }
        syncOtakJson(userId)
        return (oldMsgs.size + compressedMemCount) to archiveFile
    }

    suspend fun createBackup(userId: String): File {
        val settings = getSettingsSnapshot(userId)
        val json = buildFullBackupJson(userId)
        val stamp = System.currentTimeMillis()
        return if (settings.encryptBackups) {
            val encrypted = security.encryptPayload(userId, json)
            workspace.writeCompressedArchive("backup_${userId}_$stamp.arinbak.gz", encrypted)
        } else {
            workspace.writePlainBackup("backup_${userId}_$stamp.json", json)
        }
    }

    suspend fun listBackupFiles(): List<File> = workspace.listBackupFiles()

    suspend fun exportPlainBackupJson(userId: String): String = buildFullBackupJson(userId)

    suspend fun restoreFromBackupFile(userId: String, file: File): String {
        val raw = if (file.name.endsWith(".gz")) {
            workspace.readCompressedArchive(file)
        } else {
            file.readText(Charsets.UTF_8)
        }
        return restoreFromExternalContent(userId, raw, file.name)
    }

    suspend fun restoreFromExternalContent(userId: String, rawContent: String, sourceLabel: String): String {
        val plainJson = runCatching { security.decryptPayload(userId, rawContent) }.getOrDefault(rawContent)
        val root = JSONObject(plainJson)

        var memoryCount = 0
        root.optJSONArray("memories")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val content = obj.optString("content").trim()
                if (content.isNotBlank()) {
                    upsertMemory(
                        userId = userId,
                        category = obj.optString("category", "Catatan"),
                        content = content,
                        priority = obj.optInt("priority", 3),
                        sourceType = obj.optString("sourceType", "restore")
                    )
                    memoryCount++
                }
            }
        }
        var learnedCount = 0
        root.optJSONArray("learned")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val trigger = obj.optString("trigger").trim()
                val resp = obj.optString("response").trim()
                if (trigger.isNotBlank() && resp.isNotBlank()) {
                    teachKnowledge(
                        userId = userId,
                        trigger = trigger,
                        response = resp,
                        sourceType = obj.optString("sourceType", "restore")
                    )
                    learnedCount++
                }
            }
        }
        var knowledgeCount = 0
        root.optJSONArray("knowledge")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val title = obj.optString("title").trim()
                val content = obj.optString("content").trim()
                if (title.isNotBlank() && content.isNotBlank()) {
                    upsertKnowledgeEntry(
                        userId = userId,
                        domain = obj.optString("domain", "Umum"),
                        title = title,
                        content = content,
                        source = obj.optString("source", "Restore Backup")
                    )
                    knowledgeCount++
                }
            }
        }
        var chatRestored = 0
        root.optJSONArray("messages")?.let { arr ->
            val existingKeys = dao.getAllMessagesSnapshot(userId)
                .map { "${it.sender}|${it.text.trim()}" }
                .toMutableSet()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val text = obj.optString("text").trim()
                val senderRaw = obj.optString("sender", "ARIN")
                val key = "$senderRaw|$text"
                if (text.isNotBlank() && existingKeys.add(key)) {
                    val sender = if (senderRaw.equals("USER", ignoreCase = true)) {
                        MessageSender.USER
                    } else {
                        MessageSender.ARIN
                    }
                    val expr = ArinExpression.fromNameOrDefault(obj.optString("expression", "SENANG"))
                    addMessage(
                        userId = userId,
                        sender = sender,
                        text = text,
                        expression = expr,
                        isPlaceholderAi = obj.optBoolean("isPlaceholderAi", false),
                        routeSource = obj.optString("routeSource", "Restore Backup")
                    )
                    chatRestored++
                }
            }
        }
        root.optJSONObject("settings")?.let { s ->
            val current = getSettingsSnapshot(userId)
            updateSettings(
                current.copy(
                    developerName = s.optString("developerName", current.developerName),
                    casualMode = s.optBoolean("casualMode", current.casualMode),
                    humorLevel = s.optDouble("humorLevel", current.humorLevel.toDouble()).toFloat(),
                    politenessLevel = s.optDouble("politenessLevel", current.politenessLevel.toDouble()).toFloat(),
                    memoryConsent = s.optBoolean("memoryConsent", current.memoryConsent),
                    internetSearchEnabled = s.optBoolean("internetSearchEnabled", current.internetSearchEnabled),
                    useOnlineForHardQuestions = s.optBoolean("useOnlineForHardQuestions", current.useOnlineForHardQuestions),
                    autoBackupEnabled = s.optBoolean("autoBackupEnabled", current.autoBackupEnabled),
                    encryptBackups = s.optBoolean("encryptBackups", current.encryptBackups),
                    autoSpeak = s.optBoolean("autoSpeak", current.autoSpeak),
                    speechRate = s.optDouble("speechRate", current.speechRate.toDouble()).toFloat(),
                    speechPitch = s.optDouble("speechPitch", current.speechPitch.toDouble()).toFloat(),
                    serverHubSyncEnabled = s.optBoolean("serverHubSyncEnabled", current.serverHubSyncEnabled),
                    themeMode = s.optString("themeMode", current.themeMode)
                )
            )
        }
        syncOtakJson(userId)
        return "Backup $sourceLabel dipulihkan ($memoryCount memori, $learnedCount kata, $knowledgeCount info, $chatRestored chat)."
    }

    private suspend fun buildFullBackupJson(userId: String): String {
        val settings = getSettingsSnapshot(userId)
        val memories = dao.getMemoriesSnapshot(userId)
        val learned = dao.getLearnedKnowledgeSnapshot(userId)
        val knowledge = dao.getKnowledgeEntriesSnapshot(userId)
        val modules = dao.getBrainModulesSnapshot(userId)
        val plugins = dao.getPluginItemsSnapshot(userId)
        val messages = dao.getAllMessagesSnapshot(userId).takeLast(500)

        return JSONObject().apply {
            put("version", ArinCoreCatalog.ARIN_VERSION)
            put("exportedAt", System.currentTimeMillis())
            put("developerName", settings.developerName)
            put("settings", JSONObject().apply {
                put("developerName", settings.developerName)
                put("casualMode", settings.casualMode)
                put("humorLevel", settings.humorLevel.toDouble())
                put("politenessLevel", settings.politenessLevel.toDouble())
                put("memoryConsent", settings.memoryConsent)
                put("internetSearchEnabled", settings.internetSearchEnabled)
                put("useOnlineForHardQuestions", settings.useOnlineForHardQuestions)
                put("autoBackupEnabled", settings.autoBackupEnabled)
                put("encryptBackups", settings.encryptBackups)
                put("autoSpeak", settings.autoSpeak)
                put("speechRate", settings.speechRate.toDouble())
                put("speechPitch", settings.speechPitch.toDouble())
                put("serverHubSyncEnabled", settings.serverHubSyncEnabled)
                put("themeMode", settings.themeMode)
            })
            put("memories", JSONArray().apply {
                memories.forEach { m ->
                    put(JSONObject().apply {
                        put("category", m.category)
                        put("content", m.content)
                        put("priority", m.priority)
                        put("sourceType", m.sourceType)
                    })
                }
            })
            put("learned", JSONArray().apply {
                learned.forEach { l ->
                    put(JSONObject().apply {
                        put("trigger", l.triggerPhrase)
                        put("response", l.responseText)
                        put("sourceType", l.sourceType)
                    })
                }
            })
            put("knowledge", JSONArray().apply {
                knowledge.forEach { k ->
                    put(JSONObject().apply {
                        put("domain", k.domain)
                        put("title", k.title)
                        put("content", k.content)
                        put("source", k.source)
                    })
                }
            })
            put("messages", JSONArray().apply {
                messages.forEach { msg ->
                    put(JSONObject().apply {
                        put("sender", msg.sender)
                        put("text", msg.text)
                        put("expression", msg.expression)
                        put("isPlaceholderAi", msg.isPlaceholderAi)
                        put("routeSource", msg.routeSource)
                    })
                }
            })
            put("customModules", JSONArray().apply {
                modules.filter { it.isCustom }.forEach { b ->
                    put(JSONObject().apply {
                        put("name", b.name)
                        put("category", b.category)
                        put("description", b.description)
                        put("rule", b.customPromptRule)
                    })
                }
            })
            put("plugins", JSONArray().apply {
                plugins.forEach { p ->
                    put(JSONObject().apply {
                        put("type", p.type)
                        put("title", p.title)
                        put("content", p.content)
                        put("scheduleText", p.scheduleText)
                    })
                }
            })
        }.toString(2)
    }

    suspend fun computeMemoryBuckets(userId: String): MemoryBucketSummary {
        val allMemories = dao.getMemoriesSnapshot(userId)
        val allMessages = dao.getAllMessagesSnapshot(userId)
        val learnedCount = dao.getLearnedKnowledgeSnapshot(userId).size
        val liveMemories = allMemories.filter {
            it.category.equals("LIVE Viewer", ignoreCase = true) || it.sourceType == "tiktok_live"
        }
        val importantChats = allMemories.filter {
            it.category.equals("Chat Penting", ignoreCase = true)
        }
        val habitMemories = allMemories.filter { m ->
            !m.category.equals("LIVE Viewer", ignoreCase = true) &&
                m.sourceType != "tiktok_live" &&
                !m.category.equals("Chat Penting", ignoreCase = true)
        }
        return MemoryBucketSummary(
            namaPenontonCount = liveMemories.size,
            riwayatChatCount = allMessages.size,
            kebiasaanPenggunaCount = habitMemories.size,
            autoLearnedCount = learnedCount,
            importantChatCount = importantChats.size,
            liveMemoryCount = liveMemories.size
        )
    }

    suspend fun computeStorageStats(userId: String): MemoryStorageStats {
        val allMemories = dao.getMemoriesSnapshot(userId)
        val allMessages = dao.getAllMessagesSnapshot(userId)
        val compressedCount = allMemories.count { it.isCompressed } +
            allMessages.count { it.isCompressed }
        val base = workspace.computeStorageStats(compressedCount)
        return base.copy(memoryBuckets = computeMemoryBuckets(userId))
    }

    suspend fun saveDiagnosisLog(userId: String, summary: String, healthy: Boolean, detailsJson: String) {
        dao.insertDiagnosisLog(
            DiagnosisLogEntity(
                userId = userId,
                summary = summary,
                healthy = healthy,
                detailsJson = detailsJson
            )
        )
    }

    suspend fun saveVoiceLog(userId: String, transcript: String) {
        workspace.saveVoiceTranscriptLog(userId, transcript)
    }

    suspend fun syncOtakJson(userId: String): String {
        val user = dao.getUserById(userId) ?: return "{}"
        val settings = getSettingsSnapshot(userId)
        val memories = dao.getMemoriesSnapshot(userId)
        val learned = dao.getLearnedKnowledgeSnapshot(userId)
        val knowledge = dao.getKnowledgeEntriesSnapshot(userId)
        val modules = dao.getBrainModulesSnapshot(userId)
        val messages = dao.getAllMessagesSnapshot(userId)

        workspace.syncUserWorkspaceJson(
            user = user,
            settings = settings,
            memories = memories,
            learned = learned,
            knowledge = knowledge,
            modules = modules,
            messages = messages
        )
        return otakStore.syncToJson(
            userId = user.userId,
            displayName = user.displayName,
            settings = settings,
            memories = memories,
            learned = learned,
            modules = modules,
            knowledgeEntries = knowledge
        )
    }

    suspend fun readOtakJson(userId: String): String = otakStore.readJson(userId)

    suspend fun runAutoOptimization(userId: String): Long {
        val reclaimed = workspace.optimizeCacheAndLogs()
        syncOtakJson(userId)
        return reclaimed
    }

    suspend fun readSystemLogs(maxLines: Int = 80): List<String> = workspace.readSystemLogs(maxLines)

    suspend fun clearSystemLogs() = workspace.clearSystemLogs()

    suspend fun appendSystemLog(tag: String, message: String) = workspace.appendSystemLog(tag, message)

    suspend fun readConfigJson(target: String): String = workspace.readConfigJson(target)

    suspend fun saveConfigJson(target: String, rawJson: String): Result<String> = workspace.saveConfigJson(target, rawJson)

    suspend fun createAlfaVersionSnapshot(
        userId: String,
        versionTag: String,
        summary: String
    ): AlfaStudioVersionRecord {
        val modules = dao.getBrainModulesSnapshot(userId)
        val settings = getSettingsSnapshot(userId)
        val payload = JSONObject().apply {
            put("versionTag", versionTag)
            put("summary", summary)
            put("createdAt", System.currentTimeMillis())
            put("activeModules", modules.count { it.enabled })
            put("totalModules", modules.size)
            put("developerName", settings.developerName)
            put("voiceProfileName", settings.voiceProfileName)
            put("speechRate", settings.speechRate)
            put("speechPitch", settings.speechPitch)
            put("speechPauseMs", settings.speechPauseMs)
            put("voiceVolume", settings.voiceVolume)
            put("uiAccentStyle", settings.uiAccentStyle)
            put("customModules", JSONArray().apply {
                modules.filter { it.isCustom }.forEach { m ->
                    put(JSONObject().apply {
                        put("name", m.name)
                        put("category", m.category)
                        put("description", m.description)
                        put("rule", m.customPromptRule)
                        put("enabled", m.enabled)
                    })
                }
            })
        }.toString(2)
        return workspace.saveAlfaVersionSnapshot(versionTag, summary, modules.size, payload)
    }

    suspend fun listAlfaVersions(): List<AlfaStudioVersionRecord> = workspace.listAlfaVersionSnapshots()

    suspend fun restoreAlfaVersionSnapshot(userId: String, record: AlfaStudioVersionRecord): String {
        val raw = workspace.readAlfaVersionSnapshot(record.snapshotFileName)
        val obj = JSONObject(raw)
        val current = getSettingsSnapshot(userId)
        val updatedSettings = current.copy(
            developerName = obj.optString("developerName", current.developerName),
            voiceProfileName = obj.optString("voiceProfileName", current.voiceProfileName),
            speechRate = obj.optDouble("speechRate", current.speechRate.toDouble()).toFloat(),
            speechPitch = obj.optDouble("speechPitch", current.speechPitch.toDouble()).toFloat(),
            speechPauseMs = obj.optInt("speechPauseMs", current.speechPauseMs),
            voiceVolume = obj.optDouble("voiceVolume", current.voiceVolume.toDouble()).toFloat(),
            uiAccentStyle = obj.optString("uiAccentStyle", current.uiAccentStyle)
        )
        updateSettings(updatedSettings)
        workspace.appendSystemLog("ALFA_STUDIO", "Snapshot versi ${record.versionTag} dipulihkan.")
        return "Snapshot ${record.versionTag} berhasil dipulihkan!"
    }

    /**
     * Menghapus memori spam otomatis & menggabungkan memori yang mirip
     * (mengambil prioritas tertinggi dan isi terbaru).
     * Returns Pair(spamRemoved, mergedCount).
     */
    suspend fun deduplicateAndCleanMemories(userId: String): Pair<Int, Int> {
        val all = dao.getMemoriesSnapshot(userId)
        var spamRemoved = 0
        var mergedCount = 0

        val nonSpam = mutableListOf<UserMemoryEntity>()
        for (mem in all) {
            if (isSpamMessage(mem.content)) {
                dao.deleteMemory(mem.id, userId)
                spamRemoved++
            } else {
                nonSpam.add(mem)
            }
        }

        val kept = mutableListOf<UserMemoryEntity>()
        for (candidate in nonSpam.sortedByDescending { it.priority * 10_000L + (it.updatedAt / 1_000L) }) {
            val similarIdx = kept.indexOfFirst { existing ->
                existing.category.equals(candidate.category, ignoreCase = true) &&
                    !existing.category.equals("LIVE Viewer", ignoreCase = true) &&
                    textSimilarity(existing.content, candidate.content) >= 0.72
            }
            if (similarIdx >= 0) {
                val base = kept[similarIdx]
                val merged = base.copy(
                    priority = maxOf(base.priority, candidate.priority),
                    content = if (candidate.content.length > base.content.length && candidate.updatedAt > base.updatedAt) {
                        candidate.content
                    } else {
                        base.content
                    },
                    updatedAt = maxOf(base.updatedAt, candidate.updatedAt)
                )
                dao.upsertMemory(merged)
                dao.deleteMemory(candidate.id, userId)
                kept[similarIdx] = merged
                mergedCount++
            } else {
                kept.add(candidate)
            }
        }

        if (spamRemoved > 0 || mergedCount > 0) {
            workspace.appendSystemLog(
                "MEMORY_ENGINE",
                "Pembersihan otomatis: $spamRemoved spam dihapus, $mergedCount memori mirip digabungkan."
            )
            syncOtakJson(userId)
        }
        return spamRemoved to mergedCount
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private val SPAM_LINK_REGEX = Regex("(https?://|t\\.me/|wa\\.me/|bit\\.ly/|judi|slot gacor|pinjol|klik link)", RegexOption.IGNORE_CASE)
        private val REPEAT_CHAR_REGEX = Regex("(.)\\1{6,}")

        fun isSpamMessage(raw: String): Boolean {
            val text = raw.trim()
            if (text.length < 2) return false
            if (SPAM_LINK_REGEX.containsMatchIn(text)) return true
            if (REPEAT_CHAR_REGEX.containsMatchIn(text)) return true
            val words = text.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (words.size >= 6 && words.toSet().size <= 2) return true
            return false
        }

        fun textSimilarity(a: String, b: String): Double {
            val normA = a.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").split(Regex("\\s+")).filter { it.length > 1 }.toSet()
            val normB = b.lowercase().replace(Regex("[^a-z0-9\\s]"), " ").split(Regex("\\s+")).filter { it.length > 1 }.toSet()
            if (normA.isEmpty() || normB.isEmpty()) return 0.0
            val intersection = normA.intersect(normB).size.toDouble()
            val union = normA.union(normB).size.toDouble()
            return if (union == 0.0) 0.0 else intersection / union
        }
    }
}
