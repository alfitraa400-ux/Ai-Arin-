package com.example.cloud

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.data.ai.ArinAiRequest
import com.example.data.ai.ArinAiResponse
import com.example.data.ai.ArinInternetEngine
import com.example.data.ai.BrainRouteSource
import com.example.data.ai.OnlineAiGateway
import com.example.model.ArinCoreCatalog
import com.example.model.ArinExpression
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import kotlin.math.max

/**
 * Gemini API gateway powered by Firebase AI Logic (`Firebase.ai`) and App Check.
 * Uses `gemini-4-hydrogen` (`ThinkingLevel.LOW`) as the primary model with automatic
 * split-timeout failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`).
 * No client-side API key is required or read.
 */
class ArinFirebaseAiGateway(
    private val isOnlineProvider: () -> Boolean = { true }
) : OnlineAiGateway {

    private val structuredSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "replyText" to Schema.string(description = "Jawaban natural Arin dalam Bahasa Indonesia"),
                "expression" to Schema.enumeration(
                    values = ArinExpression.entries.map { it.name },
                    description = "Ekspresi wajah Arin yang paling cocok"
                ),
                "learnedTopic" to Schema.string(description = "Judul singkat inti pengetahuan (2-6 kata)"),
                "learnedDomain" to Schema.enumeration(
                    values = LEARNED_DOMAINS,
                    description = "Domain pengetahuan untuk otak lokal Arin"
                ),
                "learnedFact" to Schema.string(description = "Ringkasan 1-3 kalimat fakta penting"),
                "learnedTrigger" to Schema.string(description = "Kata kunci pertanyaan huruf kecil (2-5 kata)"),
                "userFactCategory" to Schema.string(description = "Kategori fakta pribadi pengguna atau string kosong"),
                "userFactContent" to Schema.string(description = "Isi fakta pribadi pengguna atau string kosong")
            ),
            optionalProperties = listOf(
                "learnedTopic",
                "learnedDomain",
                "learnedFact",
                "learnedTrigger",
                "userFactCategory",
                "userFactContent"
            )
        )
    }

    private fun structuredConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = structuredSchema
        temperature = 0.7f
        maxOutputTokens = STRUCTURED_MAX_OUTPUT_TOKENS
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun plainConfig(level: ThinkingLevel, temp: Float) = generationConfig {
        temperature = temp
        maxOutputTokens = PLAIN_MAX_OUTPUT_TOKENS
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    // Lazily initialized so Firebase.ai is evaluated on first inference, never at class construction.
    private val primaryTranscriptionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = plainConfig(ThinkingLevel.LOW, temp = 0.1f)
        )
    }

    private val fallbackTranscriptionModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = plainConfig(ThinkingLevel.MINIMAL, temp = 0.1f)
        )
    }

    private fun createSharedInstructionModel(
        modelName: String,
        level: ThinkingLevel,
        systemPrompt: String,
        useStructuredJson: Boolean
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemPrompt) },
        generationConfig = if (useStructuredJson) {
            structuredConfig(level)
        } else {
            plainConfig(level, temp = 0.5f)
        }
    )

    override suspend fun answerWithGemini(
        request: ArinAiRequest,
        callName: String,
        useGoogleSearch: Boolean,
        customModulesPrompt: String
    ): ArinAiResponse {
        val route = when {
            request.attachment != null -> BrainRouteSource.VISION_FILE_SYSTEM
            useGoogleSearch -> BrainRouteSource.INTERNET_BRAIN
            else -> BrainRouteSource.AI_ONLINE
        }

        if (!isOnlineProvider()) {
            return ArinAiResponse(
                replyText = ArinInternetEngine.OFFLINE_MESSAGE,
                expression = ArinExpression.BERPIKIR,
                isPlaceholderResponse = true,
                routeSource = route,
                errorMessage = ArinInternetEngine.OFFLINE_MESSAGE
            )
        }

        return try {
            val systemPrompt = buildSystemInstruction(
                request = request,
                callName = callName,
                useGoogleSearch = useGoogleSearch,
                customModulesPrompt = customModulesPrompt
            )
            val historyContents = buildHistoryContents(request)
            val userContent = buildUserContent(request)

            // Share identical systemInstruction/schema/maxOutputTokens across primary and fallback.
            val primary = createSharedInstructionModel(
                modelName = PRIMARY_MODEL,
                level = ThinkingLevel.LOW,
                systemPrompt = systemPrompt,
                useStructuredJson = !useGoogleSearch
            )
            val fallback = createSharedInstructionModel(
                modelName = FALLBACK_MODEL,
                level = ThinkingLevel.MINIMAL,
                systemPrompt = systemPrompt,
                useStructuredJson = !useGoogleSearch
            )

            // Use unary generateContent/sendMessage instead of generateContentStream:
            // we need the full JSON payload before parsing, and firebase-ai-18.1.0's
            // line-by-line SSE decoder throws JsonDecodingException on multi-line `{` payloads.
            val outputText = runWithFallback(primary = primary, fallback = fallback) { model ->
                val response = if (historyContents.isEmpty()) {
                    model.generateContent(userContent)
                } else {
                    val chat = model.startChat(history = historyContents.toMutableList())
                    chat.sendMessage(userContent)
                }
                response.text.orEmpty()
            }

            if (outputText.isBlank()) {
                return ArinAiResponse(
                    replyText = "Maaf $callName, Gemini AI belum mengembalikan jawaban yang jelas. Coba ulangi pertanyaanmu ya.",
                    expression = ArinExpression.BERPIKIR,
                    isPlaceholderResponse = true,
                    routeSource = route,
                    errorMessage = "Respon kosong dari Firebase AI Logic"
                )
            }

            if (useGoogleSearch) {
                val topicTitle = request.userMessage.trim().take(64).ifBlank { "Hasil Pencarian Internet" }
                val factSummary = outputText.trim().take(650)
                ArinAiResponse(
                    replyText = outputText.trim(),
                    expression = ArinExpression.SENANG,
                    isPlaceholderResponse = false,
                    routeSource = route,
                    learnedNewPhrase = Triple(
                        request.userMessage.trim().lowercase().take(80),
                        factSummary,
                        "firebase_ai_internet"
                    ),
                    learnedKnowledgeVault = Triple("Internet", topicTitle, factSummary),
                    httpStatusCode = 200
                )
            } else {
                parseStructuredReply(
                    rawJson = outputText,
                    userMessage = request.userMessage,
                    route = route,
                    hasAttachment = request.attachment != null
                ).copy(httpStatusCode = 200)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase AI generation timed out after fallback attempt", e)
            ArinAiResponse(
                replyText = "Koneksi Gemini AI sedang lambat (timeout). Coba kirim ulang sebentar lagi ya.",
                expression = ArinExpression.BERPIKIR,
                isPlaceholderResponse = true,
                routeSource = route,
                httpStatusCode = 504,
                errorMessage = "Waktu tunggu koneksi ke Gemini AI habis (timeout)"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = describeFailure(e)
            Log.e(TAG, "Firebase AI generation failed: $detail", e)
            ArinAiResponse(
                replyText = "Koneksi Gemini AI gagal: $detail",
                expression = ArinExpression.SEDIH,
                isPlaceholderResponse = true,
                routeSource = route,
                errorMessage = detail
            )
        }
    }

    suspend fun transcribeWavAudio(wavBytes: ByteArray): Result<String> {
        if (wavBytes.isEmpty()) {
            return Result.failure(IllegalArgumentException("Data audio kosong."))
        }
        if (!isOnlineProvider()) {
            return Result.failure(IllegalStateException(ArinInternetEngine.OFFLINE_MESSAGE))
        }
        return try {
            val audioPrompt = content {
                inlineData(wavBytes, "audio/wav")
                text(
                    "Transkripsikan rekaman suara Bahasa Indonesia ini menjadi teks biasa yang akurat. " +
                        "Balas HANYA hasil teks ucapannya tanpa tanda kutip atau penjelasan tambahan. " +
                        "Jika hening atau tidak terdengar kata yang jelas, balas string kosong."
                )
            }
            val transcript = runWithFallback(
                primary = primaryTranscriptionModel,
                fallback = fallbackTranscriptionModel
            ) { model ->
                model.generateContent(audioPrompt).text.orEmpty()
            }.trim()
            Result.success(transcript)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Audio transcription timed out after fallback attempt", e)
            Result.failure(IllegalStateException("Transkripsi suara timeout. Coba ulangi sebentar lagi."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val detail = describeFailure(e)
            Log.e(TAG, "Audio transcription failed: $detail", e)
            Result.failure(IllegalStateException("Transkripsi suara gagal: $detail"))
        }
    }

    /**
     * Warm up lazy references without triggering network traffic.
     */
    fun getConfiguredModelPair(): Pair<String, String> = PRIMARY_MODEL to FALLBACK_MODEL

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $PRIMARY_MODEL timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model $PRIMARY_MODEL hit transient error; falling back to $FALLBACK_MODEL", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    internal fun isTransientAiFailure(e: Exception): Boolean = isTransientThrowable(e)

    internal fun buildHistoryContents(request: ArinAiRequest): List<Content> =
        sanitizeChatHistory(
            recentHistory = request.recentHistory,
            currentUserMessage = request.userMessage
        )

    private suspend fun buildUserContent(request: ArinAiRequest): Content {
        val promptBuilder = StringBuilder(request.userMessage.trim())
        request.attachment?.let { att ->
            promptBuilder.append("\n\n[Lampiran ${if (att.isImage) "Gambar/Vision" else "Dokumen"}: ${att.displayName}]\n")
            if (att.extractedText.isNotBlank()) {
                promptBuilder.append("Isi teks yang diekstrak:\n${att.extractedText.take(12_000)}")
            }
        }
        val bitmap = request.attachment?.imageBytes?.takeIf { it.isNotEmpty() }?.let { bytes ->
            withContext(Dispatchers.Default) { decodeSafeBitmap(bytes) }
        }
        if (promptBuilder.isBlank() && bitmap != null) {
            promptBuilder.append("Jelaskan isi gambar ini dalam Bahasa Indonesia.")
        }
        return content(role = "user") {
            if (bitmap != null) {
                image(bitmap)
            }
            text(promptBuilder.toString())
        }
    }

    private fun decodeSafeBitmap(rawBytes: ByteArray): Bitmap? {
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size) ?: return null
        val longestSide = max(decoded.width, decoded.height)
        val scaled = if (longestSide > MAX_IMAGE_DIMENSION) {
            val ratio = MAX_IMAGE_DIMENSION.toFloat() / longestSide.toFloat()
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else {
            decoded
        }
        // Ensure inline bitmap stays comfortably under the 20MB Firebase AI Logic limit.
        val probe = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 82, probe)
        return if (probe.size() <= MAX_INLINE_IMAGE_BYTES) scaled else null
    }

    private fun buildSystemInstruction(
        request: ArinAiRequest,
        callName: String,
        useGoogleSearch: Boolean,
        customModulesPrompt: String
    ): String {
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

        val outputFormatRule = if (!useGoogleSearch) {
            """
            Kembalikan JSON valid sesuai schema dengan field:
            - "replyText": jawaban Arin
            - "expression": salah satu dari ${ArinExpression.entries.joinToString(prefix = "[", postfix = "]") { "\"${it.name}\"" }}
            - "learnedTopic": judul singkat (2-6 kata)
            - "learnedDomain": salah satu dari ${LEARNED_DOMAINS.joinToString(prefix = "[", postfix = "]") { "\"$it\"" }}
            - "learnedFact": ringkasan 1-3 kalimat fakta penting
            - "learnedTrigger": kata kunci pertanyaan singkat huruf kecil (2-5 kata)
            - "userFactCategory": kategori fakta pribadi pengguna jika ada, atau ""
            - "userFactContent": isi fakta pribadi pengguna jika terdeteksi, atau ""
            """.trimIndent()
        } else {
            "Rangkum jawaban secara jelas, jujur, dan terstruktur dalam Bahasa Indonesia."
        }

        return """
            Kamu adalah Arin (${ArinCoreCatalog.ARIN_VERSION}), AI asisten pribadi dengan MCI Super Core (Main Core Intelligence), Memori 100GB (/ArinMemory & ArinServer), Auto System Engine, dan platform developer Alfa.Studio.
            Pengembangmu adalah ${request.settings.developerName}.
            Gunakan Bahasa Indonesia natural dengan kata ganti "aku" dan "kamu" (nama pengguna: $callName).
            $toneRule
            $cinemaRule
            Jangan pernah membocorkan kredensial atau data sensitif.
            Waktu perangkat sekarang: ${request.clock.dayOfWeek}, ${request.clock.formattedDate}, pukul ${request.clock.formattedTime} ${request.clock.zoneLabel}.
            Memori tentang pengguna: $memorySummary$knowledgeSummary
            ${if (customModulesPrompt.isNotBlank()) "Aturan modul otak aktif: $customModulesPrompt" else ""}
            Berpikirlah terstruktur: pahami maksud -> cek memori & pengetahuan -> susun jawaban jelas, kreatif, empatik, dan mudah dimengerti.
            $outputFormatRule
        """.trimIndent()
    }

    private fun parseStructuredReply(
        rawJson: String,
        userMessage: String,
        route: BrainRouteSource,
        hasAttachment: Boolean
    ): ArinAiResponse {
        // Parse directly with JSONObject; responseMimeType + responseSchema guarantees raw JSON.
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
            Triple(learnedTrigger.take(80), learnedFact.take(450), "firebase_ai_learn")
        } else if (userMessage.trim().length in 4..80 && reply.length in 25..420) {
            Triple(userMessage.trim().lowercase(), reply.take(420), "firebase_ai_learn")
        } else {
            null
        }
        val personalFactTriple = if (userFactCat.isNotBlank() && userFactContent.length >= 3) {
            Triple(userFactCat, userFactContent, 4)
        } else {
            null
        }

        return ArinAiResponse(
            replyText = reply,
            expression = expr,
            isPlaceholderResponse = false,
            routeSource = route,
            learnedNewFact = personalFactTriple,
            learnedNewPhrase = phraseTriple,
            learnedKnowledgeVault = knowledgeTriple
        )
    }

    companion object {
        private const val TAG = "ArinFirebaseAiGateway"
        const val PRIMARY_MODEL = "gemini-4-hydrogen"
        const val FALLBACK_MODEL = "gemini-3.5-flash-lite"

        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val STRUCTURED_MAX_OUTPUT_TOKENS = 4096
        private const val PLAIN_MAX_OUTPUT_TOKENS = 4096
        private const val MAX_IMAGE_DIMENSION = 1600
        private const val MAX_INLINE_IMAGE_BYTES = 18 * 1024 * 1024

        private val LEARNED_DOMAINS = listOf(
            "Umum",
            "Teknologi",
            "Bahasa",
            "Sains",
            "Drama & Film",
            "Data Pengguna",
            "Proyek Pengguna"
        )

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded",
        )
        private val TRANSIENT_STREAM_ERROR_PHRASES = listOf(
            "connection reset",
            "connection closed",
            "connection abort",
            "broken pipe",
            "unexpected end of stream",
            "software caused connection",
            "timed out",
            "timeout",
            "eof",
            "stream was reset",
            "unable to resolve host",
            "network is unreachable",
            "failed to connect",
            "ssl handshake"
        )

        /**
         * Attempts streaming first for fast TTFT, and falls back to a unary call once
         * if streaming fails with a transient or wrapper UnknownException (never on
         * App Check / HTTP 400 / 401 / 403 or coroutine cancellation).
         */
        internal suspend fun generateTextWithUnaryFallback(
            streamCall: suspend (onChunk: (String) -> Unit) -> Unit,
            unaryCall: suspend () -> String
        ): String {
            val buffer = StringBuilder()
            return try {
                streamCall { delta -> buffer.append(delta) }
                buffer.toString()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val retryPartialDecode = isStreamJsonDecodeFailure(e)
                if ((buffer.isNotEmpty() && !retryPartialDecode) || !shouldRetryStreamAsUnary(e)) {
                    throw e
                }
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Streaming failed (${describeFailure(e)}); retrying as unary generateContent", e)
                unaryCall()
            }
        }

        private fun isStreamJsonDecodeFailure(error: Throwable): Boolean =
            generateSequence(error) { it.cause }.take(6).any { t ->
                val name = t.javaClass.simpleName.lowercase()
                val msg = t.message.orEmpty().lowercase()
                "jsondecoding" in name || "serialization" in name || "json input:" in msg
            }

        internal fun shouldRetryStreamAsUnary(error: Throwable): Boolean {
            if (hasNonTransientMarker(error)) return false
            return error is UnknownException || isTransientThrowable(error)
        }

        internal fun isTransientThrowable(error: Throwable): Boolean {
            if (hasNonTransientMarker(error)) return false
            if (error is RequestTimeoutException || error is QuotaExceededException) {
                return true
            }
            val causeChain = generateSequence(error) { it.cause }.take(6).toList()
            for (t in causeChain) {
                if (t is IOException) return true
                val msg = t.message.orEmpty().lowercase()
                if (TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                    TRANSIENT_SERVER_ERROR_PHRASES.any { it in msg } ||
                    (t !== error && TRANSIENT_STREAM_ERROR_PHRASES.any { it in msg }) ||
                    (error is ServerException && TRANSIENT_STREAM_ERROR_PHRASES.any { it in msg })
                ) {
                    return true
                }
            }
            return false
        }

        private fun hasNonTransientMarker(error: Throwable): Boolean {
            val causeChain = generateSequence(error) { it.cause }.take(6)
            return causeChain.any { t ->
                val msg = t.message.orEmpty().lowercase()
                "app check" in msg ||
                    "appcheck" in msg ||
                    "api key" in msg ||
                    "permission_denied" in msg ||
                    "unauthenticated" in msg ||
                    NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)
            }
        }

        /**
         * Produces a human-readable error message by unwrapping generic Firebase AI
         * `UnknownException("Something unexpected happened.", cause)` wrappers.
         */
        internal fun describeFailure(error: Throwable): String {
            val root = generateSequence(error) { it.cause }
                .take(6)
                .lastOrNull { t ->
                    t !is UnknownException && !t.message.isNullOrBlank()
                }
            if (root != null) {
                val cleanMsg = root.message!!.trim()
                return if (error is UnknownException) {
                    "${root.javaClass.simpleName}: $cleanMsg"
                } else {
                    cleanMsg
                }
            }
            val cause = error.cause
            if (cause != null && error is UnknownException) {
                return cause.javaClass.simpleName
            }
            return error.localizedMessage?.trim().orEmpty()
                .ifBlank { "Kesalahan koneksi Firebase AI Logic" }
        }

        /**
         * Normalizes chat history from Room (`DESC` or `ASC`) into strictly alternating
         * `user` -> `model` turns ending with `model` before appending the new user message.
         */
        internal fun sanitizeChatHistory(
            recentHistory: List<com.example.data.local.ChatMessageEntity>,
            currentUserMessage: String,
            maxTurns: Int = 6
        ): List<Content> {
            if (recentHistory.isEmpty()) return emptyList()
            val chronological = recentHistory
                .sortedWith(compareBy({ it.timestamp }, { it.id }))
                .filter { it.text.isNotBlank() }
                .toMutableList()

            // Remove the newly saved copy of the current user prompt if already persisted.
            val currentTrimmed = currentUserMessage.trim()
            if (chronological.isNotEmpty() &&
                chronological.last().sender == "USER" &&
                chronological.last().text.trim() == currentTrimmed
            ) {
                chronological.removeAt(chronological.lastIndex)
            }

            val recentSlice = chronological.takeLast(maxTurns)
            val alternating = mutableListOf<Pair<String, String>>()
            for (msg in recentSlice) {
                val role = if (msg.sender == "USER") "user" else "model"
                val text = msg.text.trim()
                if (alternating.isEmpty()) {
                    if (role == "user") {
                        alternating.add(role to text)
                    }
                    continue
                }
                val last = alternating.last()
                if (last.first == role) {
                    alternating[alternating.lastIndex] = role to "${last.second}\n$text"
                } else {
                    alternating.add(role to text)
                }
            }
            // Chat history passed before sendMessage(userContent) must end with a "model" turn.
            while (alternating.isNotEmpty() && alternating.last().first != "model") {
                alternating.removeAt(alternating.lastIndex)
            }
            return alternating.map { (role, text) ->
                content(role = role) { text(text) }
            }
        }
    }
}
