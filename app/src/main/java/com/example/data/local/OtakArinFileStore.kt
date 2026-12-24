package com.example.data.local

import android.content.Context
import com.example.model.ArinCoreCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class OtakArinFileStore(private val context: Context) {

    private fun fileForUser(userId: String): File {
        val safeId = userId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return File(context.filesDir, "otak_arin_$safeId.json")
    }

    suspend fun syncToJson(
        userId: String,
        displayName: String,
        settings: CharacterSettingsEntity,
        memories: List<UserMemoryEntity>,
        learned: List<LearnedKnowledgeEntity>,
        modules: List<BrainModuleEntity> = emptyList(),
        knowledgeEntries: List<KnowledgeEntryEntity> = emptyList()
    ): String = withContext(Dispatchers.IO) {
        val root = JSONObject()
        val ultimate = JSONObject().apply {
            put("nama", "Ai Arin")
            put("versi", ArinCoreCatalog.ARIN_VERSION)
            put("pengembang", settings.developerName)
            put("pengguna_aktif", displayName)

            val languageEngine = JSONObject()
            ArinCoreCatalog.languageEngines.forEach { (key, desc) ->
                languageEngine.put(key, JSONObject().apply {
                    put("fungsi", desc)
                    put("aktif", true)
                })
            }
            put("CORE_LANGUAGE_ENGINE", languageEngine)

            val coreModules = JSONObject()
            if (modules.isNotEmpty()) {
                modules.forEach { mod ->
                    coreModules.put(mod.moduleId.toString(), JSONObject().apply {
                        put("nama", mod.name)
                        put("kategori", mod.category)
                        put("aktif", mod.enabled)
                        put("custom", mod.isCustom)
                    })
                }
            } else {
                ArinCoreCatalog.initialCoreBrains.forEach { module ->
                    coreModules.put(module.id.toString(), module.name)
                }
            }
            put("CORE_BRAIN_MODULES", coreModules)

            val memoryArray = JSONArray()
            memories.forEach { mem ->
                memoryArray.put(JSONObject().apply {
                    put("kategori", mem.category)
                    put("isi", mem.content)
                    put("prioritas", mem.priority)
                    put("sumber", mem.sourceType)
                    put("terkompresi", mem.isCompressed)
                    put("diperbarui", mem.updatedAt)
                })
            }

            val learnedArray = JSONArray()
            learned.forEach { item ->
                learnedArray.put(JSONObject().apply {
                    put("kata_kunci", item.triggerPhrase)
                    put("jawaban", item.responseText)
                    put("sumber", item.sourceType)
                    put("dipakai", item.usageCount)
                })
            }

            val knowledgeArray = JSONArray()
            knowledgeEntries.forEach { k ->
                knowledgeArray.put(JSONObject().apply {
                    put("domain", k.domain)
                    put("judul", k.title)
                    put("isi", k.content)
                    put("sumber", k.source)
                })
            }

            put("MEMORY_SYSTEM", JSONObject().apply {
                put("target_kapasitas_bytes", ArinCoreCatalog.TARGET_MEMORY_QUOTA_BYTES)
                put("target_kapasitas_label", "100 GB")
                put("folder_memori", "/ArinMemory")
                put("folder_server", "/ArinServer/MemoryStorage_100GB")
                put("editable", true)
                put("auto_learn", settings.memoryConsent)
                put("auto_save", true)
                put("auto_backup", settings.autoBackupEnabled)
                put("database", "otak_arin.json + arin_ultimate_db")
                put("memori_pengguna", memoryArray)
                put("kosakata_dipelajari", learnedArray)
                put("pengetahuan", knowledgeArray)
            })
            put("VOICE_IDENTITY", JSONObject().apply {
                put("name", settings.voiceProfileName)
                put("rate", settings.speechRate)
                put("pitch", settings.speechPitch)
                put("pause_ms", settings.speechPauseMs)
                put("volume", settings.voiceVolume)
            })
            put("AUTO_SYSTEM_ENGINE", JSONObject().apply {
                put("auto_diagnosis", settings.autoDiagnosisEnabled)
                put("auto_update", settings.autoUpdateEnabled)
                put("auto_optimization", settings.autoOptimizationEnabled)
                put("auto_evolution", settings.autoEvolutionEnabled)
                put("server_hub_sync", settings.serverHubSyncEnabled)
            })
        }
        root.put("AI_ARIN_ULTIMATE", ultimate)

        val formatted = root.toString(2)
        fileForUser(userId).writeText(formatted, Charsets.UTF_8)
        File(context.filesDir, "otak_arin.json").writeText(formatted, Charsets.UTF_8)
        formatted
    }

    suspend fun readJson(userId: String): String = withContext(Dispatchers.IO) {
        val file = fileForUser(userId)
        if (file.exists()) file.readText(Charsets.UTF_8) else "{}"
    }
}
