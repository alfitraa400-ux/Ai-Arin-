package com.example.voice

import android.util.Log
import com.example.data.ai.ArinInternetEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.InlineDataPart
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

data class StudioSpeechResult(
    val pcm48k: ByteArray,
    val sampleRate: Int,
    val mood: ArinVoiceMood,
    val voiceName: String
)

/**
 * Studio-quality neural TTS gateway powered by Firebase AI Logic (`gemini-3.1-flash-tts-preview`).
 * Synthesizes 100% original Indonesian young-woman fantasy-heroine speech with subtle emotion,
 * clean articulation, and natural breathing/pauses, resampled cleanly to 48 kHz PCM16.
 * Requires no client-side API key; attested via App Check.
 */
@OptIn(PublicPreviewAPI::class)
class ArinStudioTtsGateway(
    private val isOnlineProvider: () -> Boolean = { true }
) {
    private val modelCache = mutableMapOf<String, GenerativeModel>()

    private fun getOrCreateModel(voiceName: String): GenerativeModel {
        return synchronized(modelCache) {
            modelCache.getOrPut(voiceName) {
                Firebase.ai.generativeModel(
                    modelName = TTS_MODEL,
                    generationConfig = generationConfig {
                        responseModalities = listOf(ResponseModality.AUDIO)
                        speechConfig = SpeechConfig(
                            voice = Voice(voiceName),
                            languageCode = "id-ID"
                        )
                    }
                )
            }
        }
    }

    suspend fun synthesizeSpeech(
        text: String,
        mood: ArinVoiceMood,
        voiceOption: ArinStudioVoiceOption = ArinStudioVoiceOption.SULAFAT,
        isRestMode: Boolean = false
    ): Result<StudioSpeechResult> = withContext(Dispatchers.IO) {
        if (!isOnlineProvider()) {
            return@withContext Result.failure(IllegalStateException(ArinInternetEngine.OFFLINE_MESSAGE))
        }
        val cleanText = text
            .replace(Regex("[\\uD83C-\\uDBFF\\uDC00-\\uDFFF]+"), "")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_TTS_CHARS)
        if (cleanText.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Teks suara kosong."))
        }

        val prompt = ArinVoiceIdentity.buildStudioTtsPrompt(cleanText, mood, isRestMode)
        try {
            val response = withTimeout(TTS_TIMEOUT_MS) {
                getOrCreateModel(voiceOption.voiceName).generateContent(prompt)
            }
            val audioPart = response.candidates
                .asSequence()
                .flatMap { it.content.parts.asSequence() }
                .filterIsInstance<InlineDataPart>()
                .firstOrNull { it.inlineData.isNotEmpty() && it.mimeType.lowercase().startsWith("audio/") }
                ?: return@withContext Result.failure(IllegalStateException("Studio AI TTS belum mengembalikan audio."))

            val (rawPcm, srcRate) = ArinVoiceIdentity.extractPcm16AndRate(audioPart.inlineData, audioPart.mimeType)
            val pcm48k = ArinVoiceIdentity.resamplePcm16MonoTo48k(rawPcm, srcRate, ArinVoiceIdentity.TARGET_SAMPLE_RATE)
            Result.success(
                StudioSpeechResult(
                    pcm48k = pcm48k,
                    sampleRate = ArinVoiceIdentity.TARGET_SAMPLE_RATE,
                    mood = mood,
                    voiceName = voiceOption.voiceName
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Studio TTS timed out", e)
            Result.failure(IllegalStateException("Sintesis suara studio timeout."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Studio TTS failed for voice=${voiceOption.voiceName}", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal memproses suara studio AI."))
        }
    }

    companion object {
        private const val TAG = "ArinStudioTtsGateway"
        const val TTS_MODEL = "gemini-3.1-flash-tts-preview"
        private const val TTS_TIMEOUT_MS = 18_000L
        private const val MAX_TTS_CHARS = 520
    }
}
