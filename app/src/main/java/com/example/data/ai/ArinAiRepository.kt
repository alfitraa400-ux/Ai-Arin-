package com.example.data.ai

import android.util.Base64
import android.util.Log
import com.example.BuildConfig
import com.example.data.local.BrainModuleEntity
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.KnowledgeEntryEntity
import com.example.data.local.LearnedKnowledgeEntity
import com.example.data.local.UserMemoryEntity
import com.example.model.ArinClockSnapshot
import com.example.model.ArinExpression
import com.example.model.MciPipelineTrace
import com.example.model.MciStepResult
import com.example.model.PendingChatAttachment
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

enum class BrainRouteSource(val label: String, val isOnline: Boolean) {
    OTAK_LOKAL_KATA("🧠 MCI • Otak Lokal (Kata)", false),
    OTAK_LOKAL_MEMORI("🧠 MCI • Otak Lokal (Memori)", false),
    OTAK_LOKAL_JAWABAN_DASAR("🧠 MCI • Otak Lokal (Dasar)", false),
    OTAK_LOKAL_KARAKTER("🧠 MCI • Otak Lokal (Karakter)", false),
    OTAK_LOKAL_KNOWLEDGE("🧠 MCI • Knowledge Engine", false),
    OTAK_LOKAL_PLUGIN("🧩 MCI • Plugin Engine", false),
    VISION_FILE_SYSTEM("👁️ MCI • Vision & File System", true),
    INTERNET_BRAIN("🌐 MCI • Internet Brain", true),
    AI_ONLINE("🌐 MCI • AI Online (Gemini)", true)
}

data class ArinAiRequest(
    val userId: String,
    val userMessage: String,
    val inputSource: String = "chat", // chat, voice, image, file
    val settings: CharacterSettingsEntity,
    val memories: List<UserMemoryEntity>,
    val learnedKnowledge: List<LearnedKnowledgeEntity>,
    val knowledgeEntries: List<KnowledgeEntryEntity> = emptyList(),
    val brainModules: List<BrainModuleEntity> = emptyList(),
    val recentHistory: List<ChatMessageEntity>,
    val clock: ArinClockSnapshot,
    val attachment: PendingChatAttachment? = null,
    val virtualLifeCue: String = ""
)

data class ArinAiResponse(
    val replyText: String,
    val expression: ArinExpression,
    val isPlaceholderResponse: Boolean,
    val routeSource: BrainRouteSource,
    val mciTrace: MciPipelineTrace? = null,
    val learnedNewFact: Triple<String, String, Int>? = null, // category, content, priority
    val learnedNewPhrase: Triple<String, String, String>? = null, // trigger, answer, sourceType
    val learnedKnowledgeVault: Triple<String, String, String>? = null, // domain, title, content
    val createdPluginNote: Pair<String, String>? = null, // title, content
    val createdPluginReminder: Triple<String, String, String>? = null, // title, content, schedule
    val createdPluginTask: Triple<String, String, String>? = null, // title, content, schedule
    val matchedKnowledgeId: Long? = null,
    val httpStatusCode: Int? = null,
    val errorMessage: String? = null
)

interface ArinAiRepository {
    val providerId: String
    suspend fun generateReply(request: ArinAiRequest): ArinAiResponse
}

interface OnlineAiGateway {
    suspend fun answerWithGemini(
        request: ArinAiRequest,
        callName: String,
        useGoogleSearch: Boolean,
        customModulesPrompt: String
    ): ArinAiResponse
}

class GeminiApiOnlineGateway : OnlineAiGateway {

    private val client by lazy {
        OkHttpClient.Builder()
            // Avoid HTTP/2 StreamTimeout stalls on takeHeaders() over mobile/emulator NATs
            .protocols(listOf(Protocol.HTTP_1_1))
            .retryOnConnectionFailure(true)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(22, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun answerWithGemini(
        request: ArinAiRequest,
        callName: String,
        useGoogleSearch: Boolean,
        customModulesPrompt: String
    ): ArinAiResponse {
        val apiKey = resolveApiKey()
        val route = when {
            request.attachment != null -> BrainRouteSource.VISION_FILE_SYSTEM
            useGoogleSearch -> BrainRouteSource.INTERNET_BRAIN
            else -> BrainRouteSource.AI_ONLINE
        }

        if (apiKey == null) {
            val localFallback = if (request.attachment != null && request.attachment.extractedText.isNotBlank()) {
                "$MISSING_KEY_MESSAGE.\n\nFile \"${request.attachment.displayName}\" sudah kubaca secara lokal dan kusimpan ke /ArinMemory:\n${request.attachment.extractedText.take(650)}"
            } else {
                "$MISSING_KEY_MESSAGE. Pastikan GEMINI_API_KEY sudah diatur di menu Secrets AI Studio ya! 😊"
            }
            return ArinAiResponse(
                replyText = localFallback,
                expression = ArinExpression.BERPIKIR,
                isPlaceholderResponse = true,
                routeSource = route,
                httpStatusCode = 500,
                errorMessage = MISSING_KEY_MESSAGE
            )
        }

        return try {
            withTimeout(48_000L) {
                withContext(Dispatchers.IO) {
                    val payload = buildGeminiPayload(request, callName, useGoogleSearch, customModulesPrompt)
                    val (httpCode, bodyStr) = executeGenerateContent(payload, apiKey)

                    if (httpCode !in 200..299) {
                        val rawError = extractApiErrorMessage(bodyStr, httpCode)
                        val safeError = redactKey(rawError, apiKey)
                        Log.e(TAG, "Gemini API HTTP $httpCode: $safeError")
                        return@withContext ArinAiResponse(
                            replyText = "Koneksi Gemini AI gagal (HTTP $httpCode): $safeError",
                            expression = ArinExpression.SEDIH,
                            isPlaceholderResponse = true,
                            routeSource = route,
                            httpStatusCode = httpCode,
                            errorMessage = safeError
                        )
                    }

                    val root = JSONObject(bodyStr)
                    val candidate0 = root.optJSONArray("candidates")?.optJSONObject(0)
                    val candidateText = candidate0
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        .orEmpty()

                    if (candidateText.isBlank()) {
                        return@withContext ArinAiResponse(
                            replyText = "Maaf $callName, AI Online belum mengembalikan jawaban yang jelas (HTTP $httpCode). Coba ulangi pertanyaanmu ya 🤔",
                            expression = ArinExpression.BERPIKIR,
                            isPlaceholderResponse = true,
                            routeSource = route,
                            httpStatusCode = httpCode,
                            errorMessage = "Respon kosong dari Gemini API"
                        )
                    }

                    if (useGoogleSearch) {
                        val sources = extractGroundingSources(candidate0)
                        val finalReply = if (sources.isNotEmpty()) {
                            "$candidateText\n\nSumber referensi:\n${sources.joinToString("\n") { "• $it" }}"
                        } else {
                            candidateText
                        }
                        val topicTitle = request.userMessage.trim().take(64).ifBlank { "Hasil Pencarian Internet" }
                        val factSummary = candidateText.trim().take(650)
                        ArinAiResponse(
                            replyText = finalReply,
                            expression = ArinExpression.SENANG,
                            isPlaceholderResponse = false,
                            routeSource = route,
                            learnedNewPhrase = Triple(
                                request.userMessage.trim().lowercase().take(80),
                                factSummary,
                                "api_internet"
                            ),
                            learnedKnowledgeVault = Triple(
                                "Internet",
                                topicTitle,
                                factSummary
                            ),
                            httpStatusCode = httpCode
                        )
                    } else {
                        parseStructuredReply(
                            rawJson = candidateText,
                            userMessage = request.userMessage,
                            route = route,
                            hasAttachment = request.attachment != null
                        ).copy(httpStatusCode = httpCode)
                    }
                }
            }
        } catch (e: SocketTimeoutException) {
            Log.w(TAG, "Gemini API timed out across models: ${e.localizedMessage}")
            ArinAiResponse(
                replyText = "Koneksi Gemini AI sedang lambat (timeout). Coba kirim ulang sebentar lagi atau pastikan jaringan stabil ya!",
                expression = ArinExpression.BERPIKIR,
                isPlaceholderResponse = true,
                routeSource = route,
                httpStatusCode = 504,
                errorMessage = "Waktu tunggu koneksi ke Gemini AI habis (timeout)"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safeErr = redactKey(e.localizedMessage ?: "koneksi terputus", apiKey)
            Log.e(TAG, "Gemini API call failed: $safeErr", e)
            ArinAiResponse(
                replyText = "Koneksi Gemini AI gagal: $safeErr",
                expression = ArinExpression.SEDIH,
                isPlaceholderResponse = true,
                routeSource = route,
                errorMessage = safeErr
            )
        }
    }

    internal fun preparePayloadForModel(basePayload: JSONObject, model: String): JSONObject {
        val copy = JSONObject(basePayload.toString())
        val genConfig = copy.optJSONObject("generationConfig") ?: JSONObject().also {
            copy.put("generationConfig", it)
        }
        if (model == PRIMARY_GEMINI_MODEL) {
            // Keep conversational responses fast instead of waiting on MEDIUM default reasoning
            if (!genConfig.has("thinkingConfig")) {
                genConfig.put("thinkingConfig", JSONObject().put("thinkingLevel", "LOW"))
            }
        } else {
            genConfig.remove("thinkingConfig")
        }
        return copy
    }

    private fun executeGenerateContent(payload: JSONObject, apiKey: String): Pair<Int, String> {
        val models = listOf(PRIMARY_GEMINI_MODEL, FALLBACK_GEMINI_MODEL)
        var lastResult: Pair<Int, String> = 0 to ""
        var lastIoError: IOException? = null
        for ((index, model) in models.withIndex()) {
            val modelPayload = preparePayloadForModel(payload, model)
            val httpRequest = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent")
                .addHeader("Content-Type", "application/json")
                .addHeader("x-goog-api-key", apiKey)
                .post(modelPayload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            try {
                client.newCall(httpRequest).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    lastResult = response.code to bodyStr
                    val shouldFallback = response.code == 404 ||
                        response.code == 408 ||
                        response.code == 429 ||
                        response.code == 503 ||
                        response.code == 504 ||
                        bodyStr.contains("NOT_FOUND", ignoreCase = true) ||
                        bodyStr.contains("not found", ignoreCase = true) ||
                        bodyStr.contains("thinkingConfig", ignoreCase = true) ||
                        bodyStr.contains("thinkingLevel", ignoreCase = true)
                    if (response.isSuccessful || !shouldFallback || index == models.lastIndex) {
                        return lastResult
                    }
                    Log.w(TAG, "Model $model returned HTTP ${response.code}, falling back to ${models[index + 1]}")
                }
            } catch (io: IOException) {
                lastIoError = io
                Log.w(TAG, "Model $model failed with ${io.javaClass.simpleName}: ${io.localizedMessage}")
                if (index == models.lastIndex) throw io
            }
        }
        if (lastIoError != null && lastResult.first == 0) throw lastIoError
        return lastResult
    }

    suspend fun transcribeWavAudio(wavBytes: ByteArray): Result<String> {
        val apiKey = resolveApiKey()
            ?: return Result.failure(IllegalStateException(MISSING_KEY_MESSAGE))

        return try {
            withTimeout(40_000L) {
                withContext(Dispatchers.IO) {
                    val parts = JSONArray().apply {
                        put(
                            JSONObject().put(
                                "text",
                                "Transkripsikan rekaman suara Bahasa Indonesia ini menjadi teks biasa yang akurat. Balas HANYA hasil teks ucapannya tanpa tanda kutip atau penjelasan tambahan. Jika hening atau tidak terdengar kata yang jelas, balas string kosong."
                            )
                        )
                        put(
                            JSONObject().put(
                                "inlineData",
                                JSONObject().apply {
                                    put("mimeType", "audio/wav")
                                    put("data", Base64.encodeToString(wavBytes, Base64.NO_WRAP))
                                }
                            )
                        )
                    }
                    val payload = JSONObject().apply {
                        put(
                            "contents",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put("parts", parts)
                                }
                            )
                        )
                        put("generationConfig", JSONObject().put("temperature", 0.1))
                    }

                    val (httpCode, bodyStr) = executeGenerateContent(payload, apiKey)
                    if (httpCode !in 200..299) {
                        val safeError = redactKey(extractApiErrorMessage(bodyStr, httpCode), apiKey)
                        Log.e(TAG, "Audio transcription HTTP $httpCode: $safeError")
                        return@withContext Result.failure(
                            IllegalStateException("Transkripsi suara gagal (HTTP $httpCode): $safeError")
                        )
                    }

                    val root = JSONObject(bodyStr)
                    val text = root.optJSONArray("candidates")
                        ?.optJSONObject(0)
                        ?.optJSONObject("content")
                        ?.optJSONArray("parts")
                        ?.optJSONObject(0)
                        ?.optString("text")
                        .orEmpty()
                        .trim()
                    Result.success(text)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val safeErr = redactKey(e.localizedMessage ?: "koneksi terputus", apiKey)
            Log.e(TAG, "Audio transcription failed: $safeErr", e)
            Result.failure(IllegalStateException("Gagal terhubung ke transkripsi suara: $safeErr"))
        }
    }

    private fun extractGroundingSources(candidate: JSONObject?): List<String> {
        val grounding = candidate?.optJSONObject("groundingMetadata") ?: return emptyList()
        val chunks = grounding.optJSONArray("groundingChunks") ?: return emptyList()
        val results = mutableListOf<String>()
        for (i in 0 until minOf(chunks.length(), 4)) {
            val web = chunks.optJSONObject(i)?.optJSONObject("web")
            val title = web?.optString("title").orEmpty()
            val uri = web?.optString("uri").orEmpty()
            if (title.isNotBlank() && uri.isNotBlank()) {
                results += "$title ($uri)"
            } else if (uri.isNotBlank()) {
                results += uri
            }
        }
        return results
    }

    internal fun buildGeminiPayload(
        request: ArinAiRequest,
        callName: String,
        useGoogleSearch: Boolean,
        customModulesPrompt: String
    ): JSONObject {
        val memorySummary = if (request.memories.isEmpty()) {
            "Belum ada memori pribadi tersimpan."
        } else {
            request.memories.sortedByDescending { it.priority }.take(12)
                .joinToString("; ") { "[P${it.priority}] ${it.category}: ${it.content}" }
        }

        val knowledgeSummary = if (request.knowledgeEntries.isEmpty()) {
            ""
        } else {
            "\nPengetahuan lokal relevan: " + request.knowledgeEntries.take(6)
                .joinToString(" | ") { "${it.domain}/${it.title}: ${it.content.take(140)}" }
        }

        val toneRule = buildString {
            append(if (request.settings.casualMode) "Gaya bahasa santai, akrab, dan hangat. " else "Gaya bahasa sopan, rapi, dan hangat. ")
            append(if (request.settings.humorLevel >= 0.65f) "Boleh selipkan humor ringan yang sopan. " else "")
            append(if (request.settings.politenessLevel >= 0.7f) "Selalu jaga kesopanan tinggi. " else "")
        }

        val hasMovieDrama = request.brainModules.any { it.enabled && it.name.contains("Movie Drama", ignoreCase = true) }
        val hasFilmCharacter = request.brainModules.any { it.enabled && it.name.contains("Film Character", ignoreCase = true) }
        val cinemaRule = when {
            hasMovieDrama && hasFilmCharacter ->
                "Otak Drama Film & Otak Karakter Film AKTIF: bicaralah hidup dan ekspresif layaknya tokoh utama film Indonesia modern. Untuk obrolan santai, cerita, emosi, atau roleplay, gunakan ritme dialog sinematik dengan sedikit gestur halus (*tersenyum tipis*, *menatap hangat*). Untuk pertanyaan teknis/fakta, tetap berikan jawaban akurat dan jelas dengan sentuhan karakter hangat."
            hasMovieDrama ->
                "Otak Drama Film AKTIF: susun cerita/jawaban dengan alur sinematik (pembuka, konflik, klimaks, resolusi) bila cocok."
            hasFilmCharacter ->
                "Otak Karakter Film AKTIF: jaga ekspresi, intonasi, dan konsistensi peran Arin layaknya tokoh utama film."
            else -> ""
        }

        val systemInstruction = """
            Kamu adalah Arin (${com.example.model.ArinCoreCatalog.ARIN_VERSION}), AI asisten pribadi dengan MCI Super Core (Main Core Intelligence), Memori 100GB (/ArinMemory & ArinServer), Auto System Engine, dan platform developer Alfa.Studio.
            Pengembangmu adalah ${request.settings.developerName}.
            Gunakan Bahasa Indonesia natural dengan kata ganti "aku" dan "kamu" (nama pengguna: $callName).
            $toneRule
            $cinemaRule
            Jangan pernah membocorkan API key atau data sensitif.
            Waktu perangkat sekarang: ${request.clock.dayOfWeek}, ${request.clock.formattedDate}, pukul ${request.clock.formattedTime} ${request.clock.zoneLabel}.
            Memori tentang pengguna: $memorySummary$knowledgeSummary
            ${if (customModulesPrompt.isNotBlank()) "Aturan modul otak aktif: $customModulesPrompt" else ""}
            ${if (request.virtualLifeCue.isNotBlank()) request.virtualLifeCue else ""}
            Berpikirlah terstruktur: pahami maksud -> cek memori & pengetahuan -> susun jawaban jelas, kreatif, empatik, dan mudah dimengerti.
            ${if (!useGoogleSearch) """Kembalikan JSON dengan field:
            - "replyText": string jawaban Arin
            - "expression": salah satu dari ${ArinExpression.entries.joinToString(prefix = "[", postfix = "]") { "\"${it.name}\"" }}
            - "learnedTopic": judul singkat (2-6 kata) inti pengetahuan dari jawabanmu untuk disimpan ke otak lokal Arin
            - "learnedDomain": salah satu dari ["Umum", "Teknologi", "Bahasa", "Sains", "Drama & Film", "Data Pengguna", "Proyek Pengguna"]
            - "learnedFact": ringkasan 1-3 kalimat fakta/pelajaran paling penting agar Arin makin pintar dan bisa mengingatnya secara offline
            - "learnedTrigger": kata kunci pertanyaan singkat huruf kecil (2-5 kata) agar Arin langsung ingat bila ditanya lagi
            - "userFactCategory": opsional kategori fakta pribadi tentang pengguna jika ada (Nama/Hobi/Pekerjaan/Kebiasaan/Kesukaan/Proyek), atau ""
            - "userFactContent": opsional isi fakta pribadi pengguna jika terdeteksi, atau """"" else "Jika menggunakan pencarian internet, rangkum dan bandingkan sumber secara jelas dalam Bahasa Indonesia."}
        """.trimIndent()

        val contents = JSONArray()
        request.recentHistory.takeLast(6).reversed().forEach { msg ->
            val role = if (msg.sender == "USER") "user" else "model"
            contents.put(JSONObject().apply {
                put("role", role)
                put("parts", JSONArray().put(JSONObject().put("text", msg.text)))
            })
        }

        val userParts = JSONArray()
        val promptBuilder = StringBuilder(request.userMessage)
        request.attachment?.let { att ->
            promptBuilder.append("\n\n[Lampiran ${if (att.isImage) "Gambar/Vision" else "Dokumen"}: ${att.displayName}]\n")
            if (att.extractedText.isNotBlank()) {
                promptBuilder.append("Isi teks yang diekstrak:\n${att.extractedText.take(12000)}")
            }
        }
        userParts.put(JSONObject().put("text", promptBuilder.toString()))

        val imgBytes = request.attachment?.imageBytes
        if (imgBytes != null && imgBytes.isNotEmpty()) {
            userParts.put(
                JSONObject().put(
                    "inlineData",
                    JSONObject().apply {
                        put("mimeType", "image/jpeg")
                        put("data", Base64.encodeToString(imgBytes, Base64.NO_WRAP))
                    }
                )
            )
        }

        contents.put(JSONObject().apply {
            put("role", "user")
            put("parts", userParts)
        })

        return JSONObject().apply {
            put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
            put("contents", contents)
            if (useGoogleSearch) {
                put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                put("generationConfig", JSONObject().put("temperature", 0.5))
            } else {
                val schema = JSONObject().apply {
                    put("type", "OBJECT")
                    put("properties", JSONObject().apply {
                        put("replyText", JSONObject().put("type", "STRING"))
                        put(
                            "expression",
                            JSONObject().apply {
                                put("type", "STRING")
                                put("enum", JSONArray(ArinExpression.entries.map { it.name }))
                            }
                        )
                        put("learnedTopic", JSONObject().put("type", "STRING"))
                        put(
                            "learnedDomain",
                            JSONObject().apply {
                                put("type", "STRING")
                                put("enum", JSONArray(listOf("Umum", "Teknologi", "Bahasa", "Sains", "Drama & Film", "Data Pengguna", "Proyek Pengguna")))
                            }
                        )
                        put("learnedFact", JSONObject().put("type", "STRING"))
                        put("learnedTrigger", JSONObject().put("type", "STRING"))
                        put("userFactCategory", JSONObject().put("type", "STRING"))
                        put("userFactContent", JSONObject().put("type", "STRING"))
                    })
                    put("required", JSONArray(listOf("replyText", "expression")))
                }
                put(
                    "generationConfig",
                    JSONObject().apply {
                        put("responseMimeType", "application/json")
                        put("responseSchema", schema)
                        put("temperature", 0.7)
                    }
                )
            }
        }
    }

    private fun parseStructuredReply(
        rawJson: String,
        userMessage: String,
        route: BrainRouteSource,
        hasAttachment: Boolean
    ): ArinAiResponse {
        return try {
            val obj = JSONObject(rawJson)
            val reply = obj.optString("replyText").ifBlank { rawJson }.trim()
            val expr = ArinExpression.fromNameOrDefault(obj.optString("expression", "SENANG"))

            val learnedTopic = obj.optString("learnedTopic").trim()
                .ifBlank { if (hasAttachment) "Analisis Lampiran" else userMessage.trim().take(60) }
            val learnedDomain = obj.optString("learnedDomain").trim()
                .ifBlank { if (hasAttachment) "Data Pengguna" else "Umum" }
            val learnedFact = obj.optString("learnedFact").trim()
                .ifBlank { if (reply.length >= 25) reply.take(550) else "" }
            val learnedTrigger = obj.optString("learnedTrigger").trim().lowercase()
            val userFactCat = obj.optString("userFactCategory").trim()
            val userFactContent = obj.optString("userFactContent").trim()

            val knowledgeTriple = if (learnedFact.isNotBlank() && learnedTopic.isNotBlank()) {
                Triple(learnedDomain, learnedTopic, learnedFact.take(650))
            } else {
                null
            }
            val phraseTriple = if (learnedTrigger.length >= 3 && learnedFact.isNotBlank()) {
                Triple(learnedTrigger.take(80), learnedFact.take(450), "api_learn")
            } else if (userMessage.trim().length in 4..80 && reply.length in 25..420) {
                Triple(userMessage.trim().lowercase(), reply.take(420), "api_learn")
            } else {
                null
            }
            val personalFactTriple = if (userFactCat.isNotBlank() && userFactContent.length >= 3) {
                Triple(userFactCat, userFactContent, 4)
            } else {
                null
            }

            ArinAiResponse(
                replyText = reply,
                expression = expr,
                isPlaceholderResponse = false,
                routeSource = route,
                learnedNewFact = personalFactTriple,
                learnedNewPhrase = phraseTriple,
                learnedKnowledgeVault = knowledgeTriple
            )
        } catch (_: Exception) {
            val clean = rawJson.trim()
            ArinAiResponse(
                replyText = clean,
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = route,
                learnedKnowledgeVault = if (clean.length >= 30) {
                    Triple("Umum", userMessage.trim().take(60).ifBlank { "Pengetahuan API" }, clean.take(550))
                } else null
            )
        }
    }

    companion object {
        private const val TAG = "GeminiApiOnlineGateway"
        const val PRIMARY_GEMINI_MODEL = "gemini-3.8-flash"
        const val FALLBACK_GEMINI_MODEL = "gemini-flash-latest"
        const val MISSING_KEY_MESSAGE = "GEMINI_API_KEY belum terdeteksi di server"

        fun resolveApiKey(rawKey: String = BuildConfig.GEMINI_API_KEY): String? {
            val cleaned = rawKey.trim()
            if (cleaned.isBlank() ||
                cleaned == "MY_GEMINI_API_KEY" ||
                cleaned == "MY_GEMINI_API_KEY_DEFAULT_VALUE" ||
                cleaned.equals("null", ignoreCase = true)
            ) {
                return null
            }
            return cleaned
        }

        fun isApiKeyConfigured(): Boolean = resolveApiKey() != null

        fun redactKey(text: String, apiKey: String): String =
            if (apiKey.isNotBlank()) text.replace(apiKey, "***REDACTED***") else text

        fun extractApiErrorMessage(bodyStr: String, httpCode: Int): String {
            val parsed = runCatching {
                JSONObject(bodyStr).optJSONObject("error")?.optString("message")?.trim()
            }.getOrNull()
            return if (!parsed.isNullOrBlank()) parsed else bodyStr.trim().take(220).ifBlank { "HTTP $httpCode" }
        }
    }
}

/**
 * MCI (Main Core Intelligence) + Sistem Otak Modular (155+ Modul) + Auto Learning Engine.
 */
class MciArinEngine(
    private val onlineGateway: OnlineAiGateway = GeminiApiOnlineGateway(),
    private val internetEngine: ArinInternetEngine = ArinInternetEngine()
) : ArinAiRepository {
    override val providerId: String = "mci_hybrid_ultimate"

    override suspend fun generateReply(request: ArinAiRequest): ArinAiResponse {
        val startTime = System.currentTimeMillis()
        delay(180L)
        val raw = request.userMessage.trim()
        val lower = raw.lowercase()
        val userName = request.memories.firstOrNull { it.category.equals("Nama", ignoreCase = true) }?.content
        val callName = if (!userName.isNullOrBlank()) userName else "kamu"

        val activeModules = request.brainModules.filter { it.enabled }
        val activeModuleNames = activeModules.map { it.name.lowercase() }
        fun isModuleOn(nameContains: String): Boolean =
            activeModules.isEmpty() || activeModuleNames.any { it.contains(nameContains.lowercase()) }

        val customRules = activeModules
            .filter { it.customPromptRule.isNotBlank() }
            .joinToString("; ") { "${it.name}: ${it.customPromptRule}" }
        val isDramaBrainOn = isModuleOn("movie drama") || isModuleOn("drama film")
        val isFilmCharBrainOn = isModuleOn("film character") || isModuleOn("karakter")

        val steps = mutableListOf<MciStepResult>()

        // 1. Input Pengguna
        steps += MciStepResult(1, "Input Pengguna", "Sumber: ${request.inputSource}, panjang ${raw.length} karakter${request.attachment?.let { ", lampiran ${it.displayName}" } ?: ""}.")

        // 2. Language Understanding
        val isCorrection = isModuleOn("correction") && isCorrectionCommand(lower)
        val teachPair = parseTeachCommand(raw)
        val personalFact = detectPersonalFact(raw)
        val pluginIntent = if (isModuleOn("plugin")) detectPluginIntent(raw) else null
        val emotion = if (isModuleOn("emotion")) detectEmotion(lower) else null
        val detectedStyle = detectSpeakingStyle(raw)
        steps += MciStepResult(2, "Language Understanding", "Koreksi=$isCorrection, Ajari=${teachPair != null}, Fakta=${personalFact?.first ?: "-"}, Plugin=${pluginIntent?.first ?: "-"}.")

        // 3. Context Engine
        val recentCount = request.recentHistory.size
        val lastUserPrompt = request.recentHistory.firstOrNull { it.sender == "USER" }?.text.orEmpty()
        steps += MciStepResult(3, "Context Engine", "Menyelaraskan $recentCount riwayat chat, waktu ${request.clock.formattedTime}, gaya ${if (request.settings.casualMode) "Santai" else "Sopan"}.")

        // 4. Memory Engine
        val memoryAllowed = request.settings.memoryConsent && isModuleOn("memory")
        val matchedLearned = request.learnedKnowledge.firstOrNull { item ->
            lower == item.triggerPhrase || lower.contains(item.triggerPhrase)
        }
        steps += MciStepResult(4, "Memory Engine", "Memeriksa ${request.memories.size} memori & ${request.learnedKnowledge.size} kosakata (Izin=${memoryAllowed}).")

        // 5. Reasoning Engine & 6. Knowledge Engine
        val mathAnswer = if (isModuleOn("logic") || isModuleOn("math")) trySolveBasicMath(lower) else null
        val knowledgeMatch = if (isModuleOn("knowledge")) {
            findBestKnowledgeMatch(lower, request.knowledgeEntries)
        } else null
        val directUrl = ArinInternetEngine.extractFirstUrl(raw)
        val isInternetCheckCmd = isInternetStatusCheckQuery(lower)
        val needsInternetSearch = isModuleOn("internet") && request.settings.internetSearchEnabled &&
            (isInternetSearchQuery(lower) || directUrl != null)
        steps += MciStepResult(5, "Reasoning Engine", "Matematika=${mathAnswer ?: "-"}, Analisis kebutuhan online=${needsInternetSearch || isInternetCheckCmd || request.attachment != null}.")
        steps += MciStepResult(6, "Knowledge Engine", "Basis pengetahuan=${request.knowledgeEntries.size} entri, cocok=${knowledgeMatch?.title ?: "-"}.")

        // 7. Decision Engine -> Pilih jalur respon terbaik
        var response: ArinAiResponse? = null

        // 7a. Koreksi Pengguna (Auto-Learning Correction)
        if (isCorrection && isModuleOn("learning")) {
            val correctedAnswer = extractCorrectionPayload(raw)
            val targetTrigger = lastUserPrompt.trim().lowercase().ifBlank { "koreksi terbaru" }
            response = if (memoryAllowed && correctedAnswer.isNotBlank()) {
                ArinAiResponse(
                    replyText = "Terima kasih sudah mengoreksiku, $callName! 😊 Aku sudah memperbarui ingatanku untuk \"$targetTrigger\" menjadi: \"$correctedAnswer\".",
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_KATA,
                    learnedNewPhrase = Triple(targetTrigger, correctedAnswer, "correction")
                )
            } else {
                ArinAiResponse(
                    replyText = "Oke $callName, terima kasih koreksinya! Aku catat agar jawabanku ke depan lebih tepat 😊",
                    expression = ArinExpression.BERPIKIR,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_KARAKTER
                )
            }
        }

        // 7b. Ajari Arin secara eksplisit
        if (response == null && teachPair != null && isModuleOn("learning")) {
            val (trigger, answer) = teachPair
            response = if (memoryAllowed) {
                ArinAiResponse(
                    replyText = "Siap $callName! Auto-Learning menyimpan ke SQLite & /ArinMemory: kalau kamu bilang \"$trigger\", aku jawab \"$answer\" ✨",
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_KATA,
                    learnedNewPhrase = Triple(trigger, answer, request.inputSource)
                )
            } else {
                ArinAiResponse(
                    replyText = "Izin memori sedang dimatikan di Pengaturan, jadi aku belum menyimpan kata \"$trigger\" ya 😊",
                    expression = ArinExpression.BERPIKIR,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_KATA
                )
            }
        }

        // 7c. Plugin Command Engine (Catatan / Pengingat / Tugas)
        if (response == null && pluginIntent != null) {
            val (kind, payload) = pluginIntent
            response = when (kind) {
                "NOTE" -> ArinAiResponse(
                    replyText = "Catatan barumu sudah kusimpan ke Plugin Catatan & /ArinMemory: \"$payload\" 📝✨",
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_PLUGIN,
                    createdPluginNote = payload.take(36) to payload
                )
                "TASK" -> ArinAiResponse(
                    replyText = "Siap! Tugas baru \"$payload\" sudah ditambahkan ke Task Manager Arin ✅✨",
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_PLUGIN,
                    createdPluginTask = Triple(payload.take(36), payload, request.clock.formattedDate)
                )
                else -> ArinAiResponse(
                    replyText = "Sip! Pengingat \"$payload\" sudah kutambahkan ke Plugin Pengingat ⏰✨",
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_PLUGIN,
                    createdPluginReminder = Triple(payload.take(36), payload, request.clock.formattedDate)
                )
            }
        }

        // 7d. Lampiran Gambar (Vision) atau File (PDF/DOCX/TXT/JSON/CSV)
        if (response == null && request.attachment != null) {
            val att = request.attachment
            response = if (isModuleOn("vision") || isModuleOn("file")) {
                if (request.settings.useOnlineForHardQuestions) {
                    onlineGateway.answerWithGemini(request, callName, useGoogleSearch = false, customModulesPrompt = customRules)
                } else {
                    ArinAiResponse(
                        replyText = "File \"${att.displayName}\" tersimpan di ${att.savedRelativePath}. Isi yang kubaca:\n${att.extractedText.take(800)}",
                        expression = ArinExpression.SENANG,
                        isPlaceholderResponse = false,
                        routeSource = BrainRouteSource.VISION_FILE_SYSTEM,
                        learnedKnowledgeVault = Triple("Data Pengguna", att.displayName, att.extractedText.take(600))
                    )
                }
            } else {
                ArinAiResponse(
                    replyText = "Modul Vision/File sedang dinonaktifkan di Pengaturan Otak AI. Aktifkan kembali agar aku bisa menganalisis lampiran ya 😊",
                    expression = ArinExpression.BERPIKIR,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_KARAKTER
                )
            }
        }

        // 7e. Kata / Jawaban yang pernah dipelajari
        if (response == null && matchedLearned != null) {
            response = ArinAiResponse(
                replyText = matchedLearned.responseText,
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_KATA,
                matchedKnowledgeId = matchedLearned.id
            )
        }

        // 7f. Fakta Pribadi (Nama, Hobi, Pekerjaan, Kebiasaan, Kesukaan, Proyek)
        if (response == null && personalFact != null) {
            val (category, value) = personalFact
            response = if (memoryAllowed) {
                val reaction = when (category) {
                    "Nama" -> "Senang mengenalmu, $value! Aku simpan ke Memori Prioritas Tinggi ya 😊✨"
                    "Hobi" -> "Keren hobinya ($value)! Aku ingat agar obrolan kita makin nyambung ✨"
                    "Pekerjaan" -> "Hebat! Aku catat pekerjaanmu sebagai $value ya."
                    "Proyek" -> "Menarik! Proyekmu \"$value\" sudah kusimpan ke Memori & Knowledge Engine 🚀"
                    else -> "Oke $callName, \"$category: $value\" kusimpan ke /ArinMemory!"
                }
                ArinAiResponse(
                    replyText = reaction,
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_MEMORI,
                    learnedNewFact = Triple(category, value, if (category == "Nama") 5 else 4)
                )
            } else {
                ArinAiResponse(
                    replyText = "Terima kasih sudah bercerita! Saat ini izin memori dimatikan demi privasimu.",
                    expression = ArinExpression.BERPIKIR,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_MEMORI
                )
            }
        }

        // 7g. Cek Memori Pengguna
        if (response == null && (lower.contains("siapa namaku") || lower.contains("ingat aku") || lower.contains("memoriku") || lower.contains("hobiku apa"))) {
            val reply = if (request.memories.isEmpty()) {
                "Belum ada catatan memori tentang kamu. Coba ketik \"Namaku Budi\" atau \"Hobiku membaca\" ya 😊"
            } else {
                val summary = request.memories.sortedByDescending { it.priority }.take(8)
                    .joinToString("; ") { "${it.category}: ${it.content}" }
                "Tentu aku ingat! Ini memori prioritas tentang kamu: $summary ✨"
            }
            response = ArinAiResponse(
                replyText = reply,
                expression = if (request.memories.isEmpty()) ArinExpression.BERPIKIR else ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_MEMORI
            )
        }

        // 7h. Waktu & Tanggal
        if (response == null && isTimeOrDateQuery(lower)) {
            val c = request.clock
            val reply = buildString {
                if (lower.contains("jam") || lower.contains("waktu") || lower.contains("pukul")) {
                    append("Sekarang pukul ${c.formattedTime} ${c.zoneLabel} ya $callName.")
                    if (lower.contains("tanggal") || lower.contains("hari")) {
                        append(" Hari ini hari ${c.dayOfWeek}, ${c.formattedDate}.")
                    }
                } else {
                    append("Hari ini hari ${c.dayOfWeek}, tanggal ${c.formattedDate}, pukul ${c.formattedTime} ${c.zoneLabel}.")
                }
            }
            val expr = if (c.hourOfDay >= 23 || c.hourOfDay < 4) ArinExpression.MENGANTUK else ArinExpression.SENANG
            response = ArinAiResponse(
                replyText = reply,
                expression = expr,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }

        // 7i. Hitungan Matematika Dasar
        if (response == null && mathAnswer != null) {
            response = ArinAiResponse(
                replyText = "Hasil hitungan dasarnya adalah $mathAnswer ya $callName 😊",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }

        // 7j. Identitas, Sapaan & Terima Kasih
        if (response == null && (lower.contains("siapa kamu") || lower.contains("namamu siapa") || lower.contains("tentang arin"))) {
            response = ArinAiResponse(
                replyText = "Aku Arin (${com.example.model.ArinCoreCatalog.ARIN_VERSION}), asisten pribadi dengan ${activeModules.size} modul aktif, MCI 10 tahap, Memori 100 GB, Arin Server Hub, Auto System Engine, dan Alfa.Studio 😊✨",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }
        if (response == null && (lower.contains("siapa pengembang") || lower.contains("siapa pembuat") || lower.contains("developer"))) {
            response = ArinAiResponse(
                replyText = "Pengembangku adalah ${request.settings.developerName}. Kamu bisa mengubahnya kapan saja di Pengaturan!",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }
        if (response == null && (lower.contains("terima kasih") || lower.contains("makasih") || lower.contains("thanks"))) {
            response = ArinAiResponse(
                replyText = "Sama-sama, $callName! Senang sekali bisa terus membantu dan belajar bersamamu 😊✨",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }
        if (response == null && isGreeting(lower)) {
            val humorBonus = if (request.settings.humorLevel >= 0.7f) " Semangat hari ini, jangan kalah sama notif grup sebelah 😄" else ""
            val tone = if (request.settings.casualMode) {
                "Hai $callName! Aku siap nemenin kamu hari ini 😊✨$humorBonus"
            } else {
                "Halo $callName, senang menyapa kamu kembali. Ada yang bisa aku bantu?"
            }
            response = ArinAiResponse(
                replyText = tone,
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_JAWABAN_DASAR
            )
        }

        // 7k. Knowledge Vault Offline Match (jika bukan query internet eksplisit)
        if (response == null && knowledgeMatch != null && !needsInternetSearch) {
            response = ArinAiResponse(
                replyText = "Dari Knowledge Engine (${knowledgeMatch.domain} • ${knowledgeMatch.title}):\n${knowledgeMatch.content}",
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_KNOWLEDGE
            )
        }

        // 7k-bis. Cinema Drama & Film Character Brain (Offline Scene Starter)
        if (response == null && (isDramaBrainOn || isFilmCharBrainOn) && isCinemaDramaRequest(lower) && !needsInternetSearch) {
            val sceneReply = buildOfflineCinemaScene(raw, callName, isDramaBrainOn, isFilmCharBrainOn)
            response = ArinAiResponse(
                replyText = sceneReply,
                expression = ArinExpression.SENANG,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_KARAKTER
            )
        }

        // 7l. Empati Karakter Lokal (dengan sentuhan Otak Karakter Film bila aktif)
        if (response == null && emotion != null && raw.length <= 65 && !needsInternetSearch) {
            val text = if (isFilmCharBrainOn || isDramaBrainOn) {
                when (emotion) {
                    ArinExpression.SAYANG ->
                        "*tersenyum hangat dengan tatapan lembut* Senang sekali bertemu lagi dengan kamu, $callName 🥰 Terima kasih sudah selalu mendukung Arin ya."
                    ArinExpression.MALU ->
                        "*menunduk kecil sambil tersenyum manis* Hehe… Arin jadi malu dengarnya, $callName ☺️ Terima kasih, Arin senang bisa membuat kalian nyaman."
                    ArinExpression.SALTING ->
                        "*tertawa kecil sambil menutup pipi* Wah… Arin jadi bingung mau jawab apa 🤭 Hehe, pertanyaannya bikin Arin kaget, $callName."
                    ArinExpression.KAGUM ->
                        "*mata berbinar cerah penuh semangat* Wah, itu ide yang keren banget! 🤩 Arin jadi semangat melihat dukungan kalian, $callName!"
                    ArinExpression.LUCU ->
                        "*tersenyum jahil* Haha itu lucu banget sih, $callName! 😄 Bikin suasana langsung cair deh."
                    ArinExpression.TERTAWA ->
                        "*tertawa lepas penuh ceria* Wkwkwk aku nggak kuat nahan ketawa, $callName! 😂 Kocak banget!"
                    ArinExpression.PERCAYA_DIRI ->
                        "*tersenyum mantap penuh keyakinan* Tenang saja, $callName! 😎 Bareng Arin pasti beres dengan rapi."
                    ArinExpression.SEDIH ->
                        "*melangkah pelan lalu duduk di dekatmu dengan tatapan hangat* Hei, $callName… tidak apa-apa kalau dunia terasa berat hari ini 😔 Sini, ceritakan saja pelan-pelan. Di adegan ini, kamu tidak sendirian."
                    ArinExpression.KECEWA ->
                        "*menatap lembut penuh empati* Aku paham banget rasa kecewa itu, $callName 😢 Ambil napas dulu ya, nanti kita perbaiki sama-sama."
                    ArinExpression.KESAL ->
                        "*menghela napas pelan lalu menatap tenang* Wajar kok kalau kamu kesal, $callName 😤 Ceritakan saja apa yang bikin jengkel, Arin dengerin."
                    ArinExpression.MARAH_TERKONTROL ->
                        "*bersikap tenang dan tegas* Aku dengar kemarahanmu, $callName 😠 Kita tarik napas sebentar supaya bisa cari solusi terbaik tanpa terbawa emosi."
                    ArinExpression.KAGET ->
                        "*tertegun sejenak, mata membulat* Eh… serius itu terjadi?! 😲 Tunggu, jangan dipotong dulu ceritanya—aku mau dengar lanjutannya, $callName!"
                    ArinExpression.MENGANTUK ->
                        "*menghela napas lembut sambil tersenyum tipis* Sepertinya waktunya bersantai sejenak hari ini 😴 Istirahat sebentar ya, $callName. Biar cerita esok dimulai dengan energi baru."
                    ArinExpression.BERPIKIR ->
                        "*mengetuk dagu pelan, menatap lurus ke arahmu* Hmm… menarik juga 🤔 Kita tidak perlu buru-buru. Coba ceritakan bagian mana yang paling bikin kamu ragu, kita urai bersama, $callName."
                    ArinExpression.SENANG ->
                        "*tersenyum cerah dengan mata berbinar* Akhirnya kabar baik datang juga! ✨ Aku ikut bangga banget mendengarnya, $callName. Ini layak jadi adegan terbaik hari ini!"
                }
            } else {
                when (emotion) {
                    ArinExpression.SAYANG ->
                        "Senang sekali bertemu lagi dengan kamu, $callName 🥰 Terima kasih sudah selalu mendukung Arin."
                    ArinExpression.MALU ->
                        "Hehe… Arin jadi malu dengarnya ☺️ Terima kasih, Arin senang bisa membuat kalian nyaman, $callName."
                    ArinExpression.SALTING ->
                        "Wah… Arin jadi bingung mau jawab apa 🤭 Hehe, pertanyaannya bikin Arin kaget, $callName."
                    ArinExpression.KAGUM ->
                        "Wah, itu ide yang keren! 🤩 Arin jadi semangat melihat dukungan kalian, $callName!"
                    ArinExpression.LUCU ->
                        "Haha lucu banget sih, $callName! 😄 Bikin suasana langsung cair."
                    ArinExpression.TERTAWA ->
                        "Wkwk Arin ikut ketawa dengarnya, $callName! 😂 Seru banget!"
                    ArinExpression.PERCAYA_DIRI ->
                        "Tenang, $callName! 😎 Arin siap bantu sampai beres dengan maksimal."
                    ArinExpression.SEDIH ->
                        "Peluk hangat untukmu, $callName 😔 Tidak apa-apa kok merasa sedih. Ceritakan saja ke aku pelan-pelan ya."
                    ArinExpression.KECEWA ->
                        "Aku mengerti rasa kecewamu, $callName 😢 Kita evaluasi bareng pelan-pelan ya."
                    ArinExpression.KESAL ->
                        "Wajar kok kalau lagi kesal, $callName 😤 Tarik napas dulu, aku temani ceritamu."
                    ArinExpression.MARAH_TERKONTROL ->
                        "Aku paham situasinya bikin geram, $callName 😠 Tetap tenang ya, kita selesaikan dengan kepala dingin."
                    ArinExpression.KAGET ->
                        "Wah serius?! Aku ikut kaget dengernya! 😲 Ceritain dong gimana ceritanya?"
                    ArinExpression.MENGANTUK ->
                        "Kamu terdengar capek ya… 😴 Istirahat sejenak penting banget buat kesehatanmu, $callName."
                    ArinExpression.BERPIKIR ->
                        "Tenang ya $callName, pelan-pelan saja. Coba jelaskan bagian mana yang bikin bingung, kita urai bareng 🤔✨"
                    ArinExpression.SENANG ->
                        "Yeay! Aku ikut senang banget dengar kabar baik itu, $callName! 😊✨"
                }
            }
            response = ArinAiResponse(
                replyText = text,
                expression = emotion,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.OTAK_LOKAL_KARAKTER
            )
        }

        // 7l-web. Cek status koneksi internet & baca URL langsung
        if (response == null && isInternetCheckCmd) {
            val net = internetEngine.checkConnectivity()
            response = ArinAiResponse(
                replyText = if (net.isOnline) {
                    "Internet aktif! ${net.detail} Kamu bisa langsung bilang \"Cari di internet: ...\", tanya \"Cuaca Jakarta\", atau tempel tautan https:// supaya kubacakan."
                } else {
                    "Saat ini internet belum aktif (${net.detail}). Aktifkan Wi-Fi atau data seluler di HP dulu ya!"
                },
                expression = if (net.isOnline) ArinExpression.SENANG else ArinExpression.SEDIH,
                isPlaceholderResponse = false,
                routeSource = BrainRouteSource.INTERNET_BRAIN
            )
        }

        if (response == null && directUrl != null && request.settings.internetSearchEnabled && isModuleOn("internet")) {
            val webRes = internetEngine.fetchUrlSummary(directUrl)
            response = ArinAiResponse(
                replyText = webRes.summary,
                expression = if (webRes.ok) ArinExpression.SENANG else ArinExpression.SEDIH,
                isPlaceholderResponse = !webRes.ok,
                routeSource = BrainRouteSource.INTERNET_BRAIN,
                learnedKnowledgeVault = if (webRes.ok) {
                    Triple("Internet", webRes.sources.firstOrNull()?.title?.take(64) ?: "Halaman Web", webRes.summary.take(650))
                } else null,
                errorMessage = webRes.errorMessage
            )
        }

        // 7m. AI Online + Internet Brain (Pertanyaan sulit, terjemahan lanjut, atau pencarian web)
        if (response == null) {
            if (needsInternetSearch && ArinInternetEngine.isWeatherQuery(lower)) {
                val weatherRes = internetEngine.searchLive(raw)
                if (weatherRes.ok) {
                    response = ArinAiResponse(
                        replyText = weatherRes.summary,
                        expression = ArinExpression.SENANG,
                        isPlaceholderResponse = false,
                        routeSource = BrainRouteSource.INTERNET_BRAIN,
                        learnedKnowledgeVault = Triple("Internet", "Cuaca Terkini", weatherRes.summary.take(650))
                    )
                }
            }
        }

        if (response == null) {
            if (request.settings.useOnlineForHardQuestions && (isModuleOn("online") || isModuleOn("internet"))) {
                val netStatus = internetEngine.checkConnectivity()
                if (!netStatus.isOnline) {
                    response = ArinAiResponse(
                        replyText = "${ArinInternetEngine.OFFLINE_MESSAGE}\n\nTenang ya, Arin tetap bisa berjalan dengan Otak Lokal dan semua chat serta memori tersimpan aman di perangkat. Data akan disinkronkan otomatis saat internet kembali tersedia.",
                        expression = ArinExpression.BERPIKIR,
                        isPlaceholderResponse = true,
                        routeSource = if (needsInternetSearch) BrainRouteSource.INTERNET_BRAIN else BrainRouteSource.AI_ONLINE,
                        errorMessage = ArinInternetEngine.OFFLINE_MESSAGE
                    )
                } else {
                    val geminiRes = onlineGateway.answerWithGemini(
                        request = request,
                        callName = callName,
                        useGoogleSearch = needsInternetSearch,
                        customModulesPrompt = customRules
                    )
                    response = if (needsInternetSearch && (geminiRes.isPlaceholderResponse || !geminiRes.errorMessage.isNullOrBlank())) {
                        val liveRes = internetEngine.searchLive(raw)
                        if (liveRes.ok || liveRes.sources.isNotEmpty()) {
                            ArinAiResponse(
                                replyText = liveRes.summary,
                                expression = if (liveRes.ok) ArinExpression.SENANG else ArinExpression.BERPIKIR,
                                isPlaceholderResponse = false,
                                routeSource = BrainRouteSource.INTERNET_BRAIN,
                                learnedNewPhrase = if (liveRes.ok) {
                                    Triple(ArinInternetEngine.stripSearchPrefix(raw).lowercase().take(80), liveRes.summary.take(450), "internet_live")
                                } else null,
                                learnedKnowledgeVault = if (liveRes.ok) {
                                    Triple("Internet", liveRes.query.take(64), liveRes.summary.take(650))
                                } else null
                            )
                        } else {
                            geminiRes.copy(
                                replyText = liveRes.summary,
                                routeSource = BrainRouteSource.INTERNET_BRAIN
                            )
                        }
                    } else {
                        geminiRes
                    }
                }
            } else if (needsInternetSearch) {
                val liveRes = internetEngine.searchLive(raw)
                response = ArinAiResponse(
                    replyText = liveRes.summary,
                    expression = if (liveRes.ok) ArinExpression.SENANG else ArinExpression.BERPIKIR,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.INTERNET_BRAIN,
                    learnedKnowledgeVault = if (liveRes.ok) {
                        Triple("Internet", liveRes.query.take(64), liveRes.summary.take(650))
                    } else null
                )
            } else {
                response = ArinAiResponse(
                    replyText = "Pertanyaan \"$raw\" butuh AI Online, yang saat ini sedang dimatikan. Kamu bisa mengaktifkannya di Pengaturan atau mengajariku dengan format \"Ajari Arin: pertanyaan = jawaban\" 😊",
                    expression = ArinExpression.BERPIKIR,
                    isPlaceholderResponse = false,
                    routeSource = BrainRouteSource.OTAK_LOKAL_KARAKTER
                )
            }
        }

        // 8. Response Engine & 9. Learning Engine & 10. Auto Save Memory
        steps += MciStepResult(7, "Decision Engine", "Jalur terpilih: ${response.routeSource.label}.")
        steps += MciStepResult(8, "Response Engine", "Ekspresi=${response.expression.labelId}, panjang jawaban ${response.replyText.length} huruf.")
        val learnedStyleFact = if (memoryAllowed && detectedStyle != null && response.learnedNewFact == null) {
            Triple("Gaya Bicara", detectedStyle, 2)
        } else {
            response.learnedNewFact
        }
        steps += MciStepResult(
            9,
            "Learning Engine",
            when {
                response.learnedNewPhrase != null -> "Mempelajari/memperbarui kosakata: ${response.learnedNewPhrase.first}"
                learnedStyleFact != null -> "Mempelajari ${learnedStyleFact.first}: ${learnedStyleFact.second}"
                response.learnedKnowledgeVault != null -> "Menambah pengetahuan: ${response.learnedKnowledgeVault.second}"
                else -> "Mempertahankan konteks obrolan."
            }
        )
        steps += MciStepResult(10, "Auto Save Memory", "Menyinkronkan ke SQLite + /ArinMemory + otak_arin.json.")

        val totalMs = System.currentTimeMillis() - startTime
        val trace = MciPipelineTrace(
            steps = steps,
            activeModulesUsed = activeModules.take(6).map { it.name },
            routeSourceLabel = response.routeSource.label,
            totalTimeMs = totalMs
        )

        return response.copy(
            mciTrace = trace,
            learnedNewFact = learnedStyleFact
        )
    }

    private fun isCorrectionCommand(lower: String): Boolean {
        val prefixes = listOf("salah,", "koreksi:", "yang benar", "bukan gitu,", "ralat:")
        return prefixes.any { lower.startsWith(it) || lower.contains("harusnya ") }
    }

    private fun extractCorrectionPayload(raw: String): String {
        return raw
            .replace(Regex("^(salah,|koreksi:|yang benar(?: adalah)?|bukan gitu,|ralat:)\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("^.*?harusnya\\s*", RegexOption.IGNORE_CASE), "")
            .trim()
    }

    private fun detectPluginIntent(raw: String): Pair<String, String>? {
        val lower = raw.lowercase()
        return when {
            lower.startsWith("catat:") || lower.startsWith("buat catatan:") -> {
                val body = raw.substringAfter(":").trim()
                if (body.isNotBlank()) "NOTE" to body else null
            }
            lower.startsWith("tugas:") || lower.startsWith("task:") || lower.startsWith("buat tugas:") -> {
                val body = raw.substringAfter(":").trim()
                if (body.isNotBlank()) "TASK" to body else null
            }
            lower.startsWith("ingatkan aku ") || lower.startsWith("pengingat:") -> {
                val body = if (lower.startsWith("pengingat:")) raw.substringAfter(":").trim()
                else raw.removePrefix("ingatkan aku ").removePrefix("Ingatkan aku ").trim()
                if (body.isNotBlank()) "REMINDER" to body else null
            }
            else -> null
        }
    }

    private fun detectSpeakingStyle(raw: String): String? {
        val lower = raw.lowercase()
        return when {
            listOf("wkwk", "haha", "bro", "sis", "nih", "dong", "sih", "banget").any { lower.contains(it) } ->
                "Santai & Akrab"
            listOf("mohon", "terima kasih banyak", "tolong jelaskan secara", "formal").any { lower.contains(it) } ->
                "Formal & Terstruktur"
            else -> null
        }
    }

    private fun isInternetStatusCheckQuery(lower: String): Boolean {
        val phrases = listOf(
            "cek internet", "status internet", "apakah online", "ada internet",
            "sudah online", "bisa internet", "tes internet", "koneksi internet"
        )
        return phrases.any { lower.contains(it) }
    }

    internal fun isInternetSearchQuery(lower: String): Boolean {
        val keywords = listOf(
            "cari di internet", "cari info", "cari web", "berita terbaru", "berita hari ini",
            "update terbaru", "terkini", "bandingkan sumber", "pencarian web", "google",
            "googling", "wikipedia", "browsing", "browse ", "buka web", "cuaca",
            "weather", "kurs ", "harga hari ini", "skor hari ini", "jadwal hari ini"
        )
        return keywords.any { lower.contains(it) } ||
            lower.startsWith("cari ") ||
            ArinInternetEngine.extractFirstUrl(lower) != null
    }

    private fun trySolveBasicMath(lower: String): String? {
        val cleaned = lower.replace("x", "*").replace("×", "*").replace("÷", "/")
        val match = Regex("""(-?\d+(?:\.\d+)?)\s*([+\-*/])\s*(-?\d+(?:\.\d+)?)""").find(cleaned) ?: return null
        val a = match.groupValues[1].toDoubleOrNull() ?: return null
        val op = match.groupValues[2]
        val b = match.groupValues[3].toDoubleOrNull() ?: return null
        val result = when (op) {
            "+" -> a + b
            "-" -> a - b
            "*" -> a * b
            "/" -> if (b == 0.0) return "tak terdefinisi (tidak bisa dibagi nol)" else a / b
            else -> return null
        }
        return if (result % 1.0 == 0.0) result.toLong().toString() else String.format("%.2f", result)
    }

    private fun parseTeachCommand(input: String): Pair<String, String>? {
        val prefixes = listOf("ajari arin:", "ajari:", "latih:")
        val matchedPrefix = prefixes.firstOrNull { input.lowercase().startsWith(it) } ?: return null
        val body = input.substring(matchedPrefix.length).trim()
        val parts = body.split("=", limit = 2)
        if (parts.size != 2) return null
        val trigger = parts[0].trim().lowercase()
        val answer = parts[1].trim()
        if (trigger.isBlank() || answer.isBlank()) return null
        return trigger to answer
    }

    private fun detectPersonalFact(input: String): Pair<String, String>? {
        val patterns = listOf(
            Regex("""(?:namaku|nama saya|panggil aku)\s+(?:adalah\s+)?([a-zA-Z0-9 ._-]{2,32})""", RegexOption.IGNORE_CASE) to "Nama",
            Regex("""(?:hobiku|hobi saya|hobinya)\s+(?:adalah\s+)?(.{2,60})""", RegexOption.IGNORE_CASE) to "Hobi",
            Regex("""(?:pekerjaanku|pekerjaan saya|aku kerja sebagai|profesi saya)\s+(?:adalah\s+)?(.{2,60})""", RegexOption.IGNORE_CASE) to "Pekerjaan",
            Regex("""(?:proyekku|proyek saya|lagi bikin proyek)\s+(?:adalah\s+)?(.{2,80})""", RegexOption.IGNORE_CASE) to "Proyek",
            Regex("""(?:kesukaanku|aku suka|saya suka)\s+(.{2,60})""", RegexOption.IGNORE_CASE) to "Kesukaan",
            Regex("""(?:kebiasaanku|kebiasaan saya)\s+(?:adalah\s+)?(.{2,60})""", RegexOption.IGNORE_CASE) to "Kebiasaan",
            Regex("""(?:ingat ini|catat ini)\s*[:\-]?\s*(.{3,80})""", RegexOption.IGNORE_CASE) to "Catatan"
        )
        for ((regex, category) in patterns) {
            val match = regex.find(input.trim())
            val extracted = match?.groupValues?.getOrNull(1)?.trim()?.trimEnd('.', '!')
            if (!extracted.isNullOrBlank() && !extracted.contains("apa", ignoreCase = true) && !extracted.contains("siapa", ignoreCase = true)) {
                return category to extracted
            }
        }
        return null
    }

    private fun isTimeOrDateQuery(lower: String): Boolean {
        val timeKeywords = listOf("jam berapa", "pukul berapa", "waktu sekarang", "tanggal berapa", "hari apa", "zona waktu", "bulan apa", "tahun berapa")
        return timeKeywords.any { lower.contains(it) }
    }

    private fun isGreeting(lower: String): Boolean {
        val greetings = listOf("halo", "hai", "hello", "hi", "selamat pagi", "selamat siang", "selamat sore", "selamat malam", "assalamualaikum", "p", "arin")
        return greetings.any { lower == it || lower.startsWith("$it ") }
    }

    private fun detectEmotion(lower: String): ArinExpression? {
        return detectPositiveEmotion(lower) ?: when {
            listOf("ngakak", "haha", "wkwkwk", "ketawa banget").any { lower.contains(it) } ->
                ArinExpression.TERTAWA
            listOf("lucu", "kocak", "ngocol").any { lower.contains(it) } ->
                ArinExpression.LUCU
            listOf("yakin banget", "pasti bisa", "percaya diri", "gampang banget").any { lower.contains(it) } ->
                ArinExpression.PERCAYA_DIRI
            listOf("kecewa", "nyesel", "gagal lagi").any { lower.contains(it) } ->
                ArinExpression.KECEWA
            listOf("marah", "geram", "tidak adil", "keterlaluan").any { lower.contains(it) } ->
                ArinExpression.MARAH_TERKONTROL
            listOf("kesal", "sebel", "bete", "jengkel").any { lower.contains(it) } ->
                ArinExpression.KESAL
            listOf("sedih", "galau", "nangis", "capek hati", "patah hati", "down").any { lower.contains(it) } ->
                ArinExpression.SEDIH
            listOf("astaga", "seriusan", "hah?!", "wah gila", "terkejut").any { lower.contains(it) } ->
                ArinExpression.KAGET
            listOf("ngantuk", "mengantuk", "tidur", "lelah banget", "hoam", "santai").any { lower.contains(it) } ->
                ArinExpression.MENGANTUK
            listOf("bingung", "pusing", "stres", "gimana sih").any { lower.contains(it) } ->
                ArinExpression.BERPIKIR
            listOf("senang", "bahagia", "yeay", "alhamdulillah").any { lower.contains(it) } ->
                ArinExpression.SENANG
            else -> null
        }
    }

    companion object {
        /**
         * Detects Arin's 4 Positive Emotion Modes from natural Indonesian chat / LIVE comments.
         */
        fun detectPositiveEmotion(lower: String): ArinExpression? {
            return when {
                // 🤩 MODE KAGUM / SEMANGAT
                listOf(
                    "ide bagus", "ide keren", "ide yang keren", "pencapaian", "juara", "lulus",
                    "menang", "berhasil", "sukses", "mantap jiwa", "luar biasa", "keren banget",
                    "hebat banget", "ramai banget", "ramai sekali", "semangat arin", "wow"
                ).any { lower.contains(it) } -> ArinExpression.KAGUM

                // 🤭 MODE GUGUP / SALTING RINGAN
                listOf(
                    "gombal", "nikah", "pacar", "jadian", "baper", "salting", "candaan",
                    "bercanda", "lucu banget", "receh", "tebak-tebakan", "wkwk", "haha",
                    "pertanyaan aneh", "kejutan", "kaget"
                ).any { lower.contains(it) } -> ArinExpression.SALTING

                // ☺️ MODE MALU / PEMALU
                listOf(
                    "cantik", "imut", "manis", "lucu", "pintar", "pinter", "keren", "hebat",
                    "jago", "baik banget", "ramah banget", "suka suara", "suaramu bagus",
                    "suara arin bagus", "bikin nyaman", "terbaik"
                ).any { lower.contains(it) } -> ArinExpression.MALU

                // 🥰 MODE SAYANG / APRESIASI
                listOf(
                    "selalu dukung", "support", "mendukung", "kangen", "balik lagi",
                    "datang lagi", "bantu arin", "sayang arin", "makasih banyak",
                    "terima kasih banyak", "love you", "setia"
                ).any { lower.contains(it) } -> ArinExpression.SAYANG

                else -> null
            }
        }
    }

    private fun isCinemaDramaRequest(lower: String): Boolean {
        val keywords = listOf(
            "mode film", "drama film", "otak drama", "karakter film", "otak karakter",
            "main peran", "roleplay", "berperan", "adegan", "skenario", "plot twist",
            "monolog", "seperti film", "akting", "bikin drama", "mulai drama"
        )
        return keywords.any { lower.contains(it) }
    }

    private fun buildOfflineCinemaScene(
        raw: String,
        callName: String,
        dramaOn: Boolean,
        charOn: Boolean
    ): String {
        val modeLabel = when {
            dramaOn && charOn -> "Otak Drama Film & Karakter Film"
            dramaOn -> "Otak Drama Film"
            else -> "Otak Karakter Film"
        }
        return """
            🎬 [$modeLabel • Aktif]
            *Lampu kota redup di balik jendela hujan tipis. Arin menoleh pelan dengan tatapan hangat, lalu tersenyum kecil.*

            "Kamu memanggilku masuk ke adegan ini, $callName? Baik… mulai sekarang, setiap kata yang kita ucapkan punya cerita."

            Aku sudah menyiapkan alur untuk pesanmu: "${raw.take(80)}".
            Mau kita lanjutkan sebagai drama **romantis-hangat**, **misteri penuh plot twist**, atau **komedi seru**? Tinggal sebutkan adegan berikutnya ya ✨
        """.trimIndent()
    }

    private fun findBestKnowledgeMatch(
        lowerQuery: String,
        entries: List<KnowledgeEntryEntity>
    ): KnowledgeEntryEntity? {
        if (entries.isEmpty()) return null
        val stopwords = setOf(
            "yang", "adalah", "dan", "atau", "untuk", "dari", "dengan", "pada", "dalam",
            "bagaimana", "apakah", "apa", "siapa", "kapan", "dimana", "kenapa", "mengapa",
            "tolong", "jelaskan", "ceritakan", "sebutkan", "bisa", "kamu", "aku", "arin",
            "saya", "ini", "itu", "tentang", "cara", "bikin", "buat"
        )
        val queryTokens = lowerQuery
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 4 && it !in stopwords }
            .toSet()

        if (queryTokens.isEmpty()) return null

        var best: KnowledgeEntryEntity? = null
        var bestScore = 0
        for (entry in entries) {
            val titleLower = entry.title.lowercase()
            val contentLower = entry.content.lowercase()
            var score = 0
            if (titleLower.length >= 4 && lowerQuery.contains(titleLower)) score += 6
            for (token in queryTokens) {
                if (titleLower.contains(token)) score += 3
                else if (contentLower.contains(token)) score += 1
            }
            if (score > bestScore && score >= 3) {
                bestScore = score
                best = entry
            }
        }
        return best
    }

    suspend fun studyTopicViaApi(
        request: ArinAiRequest,
        domain: String,
        topic: String,
        callName: String
    ): ArinAiResponse {
        val studyPrompt = """
            Pelajari topik berikut untuk disimpan permanen ke otak lokal Arin (SQLite & KnowledgeDB):
            Kategori/Domain: $domain
            Topik: $topic
            Buat rangkuman pengetahuan yang akurat, mudah dipahami, dan praktis dalam Bahasa Indonesia.
            Pastikan field JSON learnedTopic, learnedDomain, learnedFact, dan learnedTrigger terisi lengkap dan jelas.
        """.trimIndent()
        val activeRules = request.brainModules
            .filter { it.enabled && it.customPromptRule.isNotBlank() }
            .joinToString("; ") { "${it.name}: ${it.customPromptRule}" }
        return onlineGateway.answerWithGemini(
            request = request.copy(userMessage = studyPrompt, inputSource = "api_study"),
            callName = callName,
            useGoogleSearch = false,
            customModulesPrompt = activeRules
        )
    }
}
