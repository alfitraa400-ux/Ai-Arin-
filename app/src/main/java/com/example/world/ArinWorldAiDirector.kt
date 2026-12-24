package com.example.world

import android.util.Log
import com.example.data.ai.ArinInternetEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiWorldGenerationResult(
    val eventTitle: String,
    val eventDescription: String,
    val questTitle: String,
    val questSynopsis: String,
    val questObjective: String,
    val rewardGold: Int,
    val rewardTech: Int,
    val directorFocus: String,
    val aiDecisionNote: String,
    val newLocationName: String? = null,
    val newLocationType: LocationType? = null,
    val newLocationDescription: String? = null,
    val newNpcName: String? = null,
    val newNpcJob: String? = null,
    val newNpcPersonality: String? = null
)

/**
 * Dynamic AI storyteller and autonomous world director powered by Firebase AI Logic (`Firebase.ai`).
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with automatic failover to
 * `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`). Requires no client-side API key.
 */
class ArinWorldAiDirector(
    private val isOnlineProvider: () -> Boolean = { true }
) {
    private val worldOutputSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "eventTitle" to Schema.string(description = "Judul peristiwa dunia yang singkat & menarik"),
                "eventDescription" to Schema.string(description = "Deskripsi 2-3 kalimat kejadian dunia dalam Bahasa Indonesia"),
                "questTitle" to Schema.string(description = "Judul misi/petualangan baru"),
                "questSynopsis" to Schema.string(description = "Cerita singkat latar belakang misi"),
                "questObjective" to Schema.string(description = "Tujuan konkret misi bagi dunia"),
                "rewardGold" to Schema.integer(description = "Hadiah emas antara 40 sampai 180"),
                "rewardTech" to Schema.integer(description = "Hadiah riset teknologi antara 10 sampai 45"),
                "directorFocus" to Schema.string(description = "Keputusan strategis AI Arin selanjutnya"),
                "aiDecisionNote" to Schema.string(description = "Alasan AI mengambil keputusan berdasarkan kondisi dunia"),
                "newLocationName" to Schema.string(description = "Nama wilayah baru opsional, atau string kosong"),
                "newLocationType" to Schema.enumeration(
                    values = LocationType.entries.map { it.name },
                    description = "Tipe wilayah baru jika ada"
                ),
                "newLocationDescription" to Schema.string(description = "Deskripsi singkat wilayah baru atau string kosong"),
                "newNpcName" to Schema.string(description = "Nama penduduk baru opsional atau string kosong"),
                "newNpcJob" to Schema.string(description = "Pekerjaan penduduk baru opsional atau string kosong"),
                "newNpcPersonality" to Schema.string(description = "Kepribadian penduduk baru opsional atau string kosong")
            ),
            optionalProperties = listOf(
                "newLocationName",
                "newLocationType",
                "newLocationDescription",
                "newNpcName",
                "newNpcJob",
                "newNpcPersonality"
            )
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = worldOutputSchema
        temperature = 0.85f
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = buildConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = buildConfig(ThinkingLevel.MINIMAL)
        )
    }

    suspend fun generateStoryAndDecision(
        world: ArinWorldState,
        mode: String = "quest"
    ): Result<AiWorldGenerationResult> {
        if (!isOnlineProvider()) {
            return Result.failure(IllegalStateException(ArinInternetEngine.OFFLINE_MESSAGE))
        }
        val prompt = buildWorldPrompt(world, mode)
        return try {
            // Use unary generateContent because we parse the full JSON object and
            // firebase-ai-18.1.0's line-by-line SSE decoder can crash on multi-line `{` payloads.
            val rawJson = runWithFallback { model ->
                model.generateContent(prompt).text.orEmpty()
            }
            if (rawJson.isBlank()) {
                return Result.failure(IllegalStateException("AI Arin belum mengembalikan cerita dunia. Coba ulangi lagi."))
            }
            val json = JSONObject(rawJson)
            val locName = json.optString("newLocationName").trim().takeIf { it.isNotBlank() }
            val npcName = json.optString("newNpcName").trim().takeIf { it.isNotBlank() }
            Result.success(
                AiWorldGenerationResult(
                    eventTitle = json.optString("eventTitle", "Kisah Baru di ${world.worldName}").trim(),
                    eventDescription = json.optString("eventDescription", "").trim(),
                    questTitle = json.optString("questTitle", "Petualangan Baru").trim(),
                    questSynopsis = json.optString("questSynopsis", "").trim(),
                    questObjective = json.optString("questObjective", "").trim(),
                    rewardGold = json.optInt("rewardGold", 80).coerceIn(30, 220),
                    rewardTech = json.optInt("rewardTech", 20).coerceIn(10, 50),
                    directorFocus = json.optString("directorFocus", world.directorFocus).trim(),
                    aiDecisionNote = json.optString("aiDecisionNote", "").trim(),
                    newLocationName = locName,
                    newLocationType = if (locName != null) LocationType.fromName(json.optString("newLocationType")) else null,
                    newLocationDescription = json.optString("newLocationDescription").trim().takeIf { it.isNotBlank() },
                    newNpcName = npcName,
                    newNpcJob = json.optString("newNpcJob").trim().takeIf { it.isNotBlank() },
                    newNpcPersonality = json.optString("newNpcPersonality").trim().takeIf { it.isNotBlank() }
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "World AI generation timed out", e)
            Result.failure(IllegalStateException("Pembuatan cerita AI timeout. Silakan coba lagi sebentar lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = com.example.cloud.ArinFirebaseAiGateway.describeFailure(e)
            Log.e(TAG, "World AI generation failed: $detail", e)
            Result.failure(IllegalStateException(detail))
        }
    }

    private fun buildWorldPrompt(world: ArinWorldState, mode: String): String {
        val locSummary = world.locations.take(10)
            .joinToString("; ") { "${it.name} (${it.type.labelId}, kemakmuran ${it.prosperity})" }
        val npcSummary = world.aliveNpcs.take(10)
            .joinToString("; ") { "${it.name} (${it.job}, ${it.ageYears} th, ${it.personality})" }
        val eventSummary = world.events.takeLast(6)
            .joinToString(" | ") { "Hari ${it.day}: ${it.title}" }
        val goal = if (mode == "director") {
            "Ambil keputusan strategis otonom sebagai pengelola Dunia Arin. Boleh usulkan satu wilayah baru (newLocationName) atau penduduk baru (newNpcName) jika kondisi dunia mendukung."
        } else {
            "Ciptakan cerita, peristiwa, dan misi petualangan baru yang segar, konsisten dengan ingatan sejarah dunia, tanpa mengulang peristiwa lama."
        }
        return """
            Kamu adalah AI Arin yang mengelola dunia virtual "${world.worldName}".
            Status saat ini:
            - Tahun ${world.year}, Hari ${world.worldDay}, Pukul ${world.hourOfDay}:00 (${world.timeOfDay.labelId})
            - Musim: ${world.season.labelId}, Cuaca: ${world.weather.labelId}
            - Ekonomi: Emas ${world.economy.treasuryGold}, Pangan ${world.economy.foodStock}, Kayu ${world.economy.woodStock}, Batu ${world.economy.stoneStock}, Era "${world.economy.techEraName}" (Lv.${world.economy.techLevel})
            - Fokus saat ini: ${world.directorFocus}
            - Lokasi: $locSummary
            - Penduduk hidup (${world.aliveNpcs.size}): $npcSummary
            - Kejadian terakhir: $eventSummary
            Tugas: $goal
            Jawab dalam Bahasa Indonesia hangat dan imajinatif sesuai JSON schema.
        """.trimIndent()
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) return false
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    companion object {
        private const val TAG = "ArinWorldAiDirector"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
