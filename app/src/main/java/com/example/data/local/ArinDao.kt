package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ArinDao {
    @Query("SELECT * FROM user_accounts ORDER BY createdAt ASC")
    fun observeAllUsers(): Flow<List<UserAccountEntity>>

    @Query("SELECT * FROM user_accounts WHERE userId = :userId LIMIT 1")
    suspend fun getUserById(userId: String): UserAccountEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertUser(user: UserAccountEntity)

    @Query("SELECT * FROM chat_messages WHERE userId = :userId ORDER BY timestamp ASC, id ASC")
    fun observeMessages(userId: String): Flow<List<ChatMessageEntity>>

    @Query("SELECT * FROM chat_messages WHERE userId = :userId ORDER BY timestamp ASC, id ASC")
    suspend fun getAllMessagesSnapshot(userId: String): List<ChatMessageEntity>

    @Query("SELECT * FROM chat_messages WHERE userId = :userId AND isFavorite = 1 ORDER BY timestamp DESC")
    fun observeFavoriteMessages(userId: String): Flow<List<ChatMessageEntity>>

    @Query("UPDATE chat_messages SET isFavorite = :isFavorite WHERE id = :id AND userId = :userId")
    suspend fun setMessageFavorite(id: Long, userId: String, isFavorite: Boolean)

    @Query("UPDATE chat_messages SET isCompressed = 1 WHERE userId = :userId AND id IN (:ids)")
    suspend fun markMessagesCompressed(userId: String, ids: List<Long>)

    @Query("SELECT * FROM chat_messages WHERE userId = :userId ORDER BY timestamp DESC, id DESC LIMIT :limit")
    suspend fun getRecentMessages(userId: String, limit: Int = 14): List<ChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: ChatMessageEntity): Long

    @Query("DELETE FROM chat_messages WHERE userId = :userId")
    suspend fun clearMessagesForUser(userId: String)

    @Query("SELECT * FROM user_memories WHERE userId = :userId ORDER BY priority DESC, updatedAt DESC")
    fun observeMemories(userId: String): Flow<List<UserMemoryEntity>>

    @Query("SELECT * FROM user_memories WHERE userId = :userId ORDER BY priority DESC, updatedAt DESC")
    suspend fun getMemoriesSnapshot(userId: String): List<UserMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMemory(memory: UserMemoryEntity)

    @Query("UPDATE user_memories SET isCompressed = 1 WHERE userId = :userId AND priority <= 2")
    suspend fun compressLowPriorityMemories(userId: String): Int

    @Query("DELETE FROM user_memories WHERE id = :id AND userId = :userId")
    suspend fun deleteMemory(id: Long, userId: String)

    @Query("DELETE FROM user_memories WHERE userId = :userId")
    suspend fun clearMemoriesForUser(userId: String)

    @Query("SELECT * FROM character_settings WHERE userId = :userId LIMIT 1")
    fun observeSettings(userId: String): Flow<CharacterSettingsEntity?>

    @Query("SELECT * FROM character_settings WHERE userId = :userId LIMIT 1")
    suspend fun getSettingsSnapshot(userId: String): CharacterSettingsEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettings(settings: CharacterSettingsEntity)

    @Query("SELECT * FROM learned_knowledge WHERE userId = :userId ORDER BY updatedAt DESC")
    fun observeLearnedKnowledge(userId: String): Flow<List<LearnedKnowledgeEntity>>

    @Query("SELECT * FROM learned_knowledge WHERE userId = :userId ORDER BY usageCount DESC, updatedAt DESC")
    suspend fun getLearnedKnowledgeSnapshot(userId: String): List<LearnedKnowledgeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLearnedKnowledge(item: LearnedKnowledgeEntity)

    @Query("UPDATE learned_knowledge SET usageCount = usageCount + 1 WHERE id = :id")
    suspend fun incrementKnowledgeUsage(id: Long)

    @Query("DELETE FROM learned_knowledge WHERE id = :id AND userId = :userId")
    suspend fun deleteLearnedKnowledge(id: Long, userId: String)

    @Query("DELETE FROM learned_knowledge WHERE userId = :userId")
    suspend fun clearLearnedKnowledgeForUser(userId: String)

    // --- 155+ Brain Modules (Evolution Engine) ---
    @Query("SELECT * FROM brain_modules WHERE userId = :userId ORDER BY moduleId ASC")
    fun observeBrainModules(userId: String): Flow<List<BrainModuleEntity>>

    @Query("SELECT * FROM brain_modules WHERE userId = :userId ORDER BY moduleId ASC")
    suspend fun getBrainModulesSnapshot(userId: String): List<BrainModuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBrainModules(modules: List<BrainModuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBrainModule(module: BrainModuleEntity)

    @Query("UPDATE brain_modules SET enabled = :enabled, updatedAt = :updatedAt WHERE userId = :userId AND moduleId = :moduleId")
    suspend fun setBrainModuleEnabled(userId: String, moduleId: Int, enabled: Boolean, updatedAt: Long = System.currentTimeMillis())

    @Query("DELETE FROM brain_modules WHERE userId = :userId AND moduleId = :moduleId AND isCustom = 1")
    suspend fun deleteCustomBrainModule(userId: String, moduleId: Int)

    // --- Knowledge Engine ---
    @Query("SELECT * FROM knowledge_entries WHERE userId = :userId ORDER BY updatedAt DESC")
    fun observeKnowledgeEntries(userId: String): Flow<List<KnowledgeEntryEntity>>

    @Query("SELECT * FROM knowledge_entries WHERE userId = :userId ORDER BY updatedAt DESC")
    suspend fun getKnowledgeEntriesSnapshot(userId: String): List<KnowledgeEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledgeEntry(entry: KnowledgeEntryEntity)

    @Query("DELETE FROM knowledge_entries WHERE id = :id AND userId = :userId")
    suspend fun deleteKnowledgeEntry(id: Long, userId: String)

    @Query("DELETE FROM knowledge_entries WHERE userId = :userId")
    suspend fun clearKnowledgeEntriesForUser(userId: String)

    // --- Plugin Engine (Notes & Reminders) ---
    @Query("SELECT * FROM plugin_items WHERE userId = :userId ORDER BY isDone ASC, createdAt DESC")
    fun observePluginItems(userId: String): Flow<List<PluginItemEntity>>

    @Query("SELECT * FROM plugin_items WHERE userId = :userId ORDER BY isDone ASC, createdAt DESC")
    suspend fun getPluginItemsSnapshot(userId: String): List<PluginItemEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPluginItem(item: PluginItemEntity)

    @Query("UPDATE plugin_items SET isDone = :isDone WHERE id = :id AND userId = :userId")
    suspend fun setPluginItemDone(userId: String, id: Long, isDone: Boolean)

    @Query("DELETE FROM plugin_items WHERE id = :id AND userId = :userId")
    suspend fun deletePluginItem(userId: String, id: Long)

    // --- Self Diagnosis Logs ---
    @Query("SELECT * FROM diagnosis_logs WHERE userId = :userId ORDER BY createdAt DESC LIMIT 10")
    fun observeDiagnosisLogs(userId: String): Flow<List<DiagnosisLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiagnosisLog(log: DiagnosisLogEntity)
}
