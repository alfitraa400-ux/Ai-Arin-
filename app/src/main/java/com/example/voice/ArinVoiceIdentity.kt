package com.example.voice

import com.example.model.ArinExpression
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 100% original vocal identity for AI Arin inspired by a modern fantasy heroine:
 * young woman (20–25 y/o), soft, warm, calm, intelligent, confident yet humble,
 * heroic, elegant, and hopeful — never imitating any existing character or actor.
 */
enum class ArinStudioVoiceOption(
    val voiceName: String,
    val labelId: String,
    val traitId: String
) {
    SULAFAT("Sulafat", "Hangat & Elegan", "Suara utama Arin: hangat, berwibawa lembut, dan penuh harapan"),
    VINDEMIATRIX("Vindemiatrix", "Lembut & Tenang", "Sangat menenangkan, sabar, dan halus untuk penjelasan"),
    AOEDE("Aoede", "Natural & Mengalir", "Santai, jernih, dan komunikatif seperti obrolan sehari-hari"),
    LEDA("Leda", "Muda & Ceria", "Nuansa wanita muda yang segar, ramah, dan optimis");

    companion object {
        fun fromNameOrDefault(raw: String?): ArinStudioVoiceOption =
            entries.firstOrNull { it.voiceName.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: SULAFAT
    }
}

/**
 * 7 expressive delivery modes for Arin's modern fantasy-heroine voice identity.
 */
enum class ArinVoiceMood(
    val labelId: String,
    val emoji: String,
    val rateMultiplier: Float,
    val pitchMultiplier: Float,
    val pauseMultiplier: Float,
    val deliveryCue: String,
    val sampleLine: String
) {
    MENYAPA(
        labelId = "Menyapa",
        emoji = "🌅",
        rateMultiplier = 1.00f,
        pitchMultiplier = 1.04f,
        pauseMultiplier = 0.95f,
        deliveryCue = "hangat, ceria lembut, penuh harapan, tersenyum halus saat menyapa",
        sampleLine = "Halo, senang sekali bertemu denganmu hari ini. Semoga langkahmu selalu terasa ringan dan penuh harapan."
    ),
    MENJELASKAN(
        labelId = "Menjelaskan",
        emoji = "📖",
        rateMultiplier = 0.95f,
        pitchMultiplier = 1.00f,
        pauseMultiplier = 1.15f,
        deliveryCue = "tenang, sabar, artikulasi bersih, mudah dipahami, jeda bernapas yang rapi",
        sampleLine = "Mari kita pelajari pelan-pelan ya. Pertama, pahami inti masalahnya, lalu kita susun langkah yang paling sederhana."
    ),
    MEMBANTU(
        labelId = "Membantu",
        emoji = "🤝",
        rateMultiplier = 0.98f,
        pitchMultiplier = 1.02f,
        pauseMultiplier = 1.00f,
        deliveryCue = "penuh perhatian, bersahabat, tulus, sopan, dan rendah hati",
        sampleLine = "Tentu saja, aku siap membantumu sekarang. Ceritakan saja bagian mana yang paling kamu butuhkan terlebih dahulu."
    ),
    MENYEMANGATI(
        labelId = "Semangat",
        emoji = "✨",
        rateMultiplier = 0.97f,
        pitchMultiplier = 1.03f,
        pauseMultiplier = 1.10f,
        deliveryCue = "lembut namun penuh keyakinan, heroik elegan, menumbuhkan rasa percaya diri",
        sampleLine = "Kamu sudah berjalan sejauh ini, dan itu luar biasa. Percayalah pada langkahmu, kita pasti bisa melewatinya bersama."
    ),
    SERIUS(
        labelId = "Serius",
        emoji = "🛡️",
        rateMultiplier = 0.93f,
        pitchMultiplier = 0.96f,
        pauseMultiplier = 1.25f,
        deliveryCue = "tegas, fokus, tenang, dan berwibawa tanpa terdengar marah",
        sampleLine = "Bagian ini sangat penting. Mari kita tetap fokus, periksa setiap detail dengan cermat, dan ambil keputusan yang paling aman."
    ),
    BERCANDA(
        labelId = "Bercanda",
        emoji = "😊",
        rateMultiplier = 1.03f,
        pitchMultiplier = 1.06f,
        pauseMultiplier = 0.90f,
        deliveryCue = "manis, santai, ringan, menyenangkan, senyum tipis terdengar alami",
        sampleLine = "Hehe, kalau dipikir-pikir ide itu lucu juga ya. Untung aku selalu siap menemani petualangan santai kita hari ini."
    ),
    TERKEJUT(
        labelId = "Terkejut",
        emoji = "😲",
        rateMultiplier = 1.05f,
        pitchMultiplier = 1.07f,
        pauseMultiplier = 0.85f,
        deliveryCue = "natural, terkejut halus, tidak berlebihan, tetap elegan dan terkendali",
        sampleLine = "Oh, benarkah begitu? Wah, aku tidak menyangka hasilnya bisa sebagus itu!"
    )
}

object ArinVoiceIdentity {

    const val TARGET_SAMPLE_RATE = 48_000
    const val BASELINE_HEROINE_RATE = 0.95f
    const val BASELINE_HEROINE_PITCH = 1.05f
    const val BASELINE_HEROINE_PAUSE_MS = 260

    /**
     * Automatically selects the most natural speaking mood from message content and facial expression.
     */
    fun detectMood(text: String, expression: ArinExpression): ArinVoiceMood {
        val lower = text.trim().lowercase()
        return when {
            expression == ArinExpression.KAGET -> ArinVoiceMood.TERKEJUT
            expression == ArinExpression.MARAH_TERKONTROL || expression == ArinExpression.KESAL -> ArinVoiceMood.SERIUS
            expression == ArinExpression.LUCU || expression == ArinExpression.TERTAWA -> ArinVoiceMood.BERCANDA
            lower.startsWith("halo") || lower.startsWith("hai") || lower.startsWith("selamat ") ||
                "senang bertemu" in lower -> ArinVoiceMood.MENYAPA
            listOf("penting", "peringatan", "hati-hati", "bahaya", "keamanan", "fokus", "serius", "wajib")
                .any { it in lower } -> ArinVoiceMood.SERIUS
            listOf("semangat", "kamu pasti bisa", "percaya pada", "jangan menyerah", "luar biasa", "hebat")
                .any { it in lower } -> ArinVoiceMood.MENYEMANGATI
            listOf("hehe", "wkwk", "haha", "lucu", "bercanda")
                .any { it in lower } -> ArinVoiceMood.BERCANDA
            listOf("oh,", "wah,", "benarkah", "tidak menyangka", "kaget")
                .any { it in lower } -> ArinVoiceMood.TERKEJUT
            listOf("pertama,", "langkah", "artinya", "karena", "penjelasan", "cara ", "contoh")
                .any { it in lower } -> ArinVoiceMood.MENJELASKAN
            expression == ArinExpression.BERPIKIR -> ArinVoiceMood.MENJELASKAN
            expression == ArinExpression.KAGUM -> ArinVoiceMood.MENYEMANGATI
            else -> ArinVoiceMood.MEMBANTU
        }
    }

    /**
     * Builds the vocal performance prompt for Gemini TTS (`gemini-3.1-flash-tts-preview`)
     * enforcing an original, warm, studio-clean young Indonesian woman voice.
     */
    fun buildStudioTtsPrompt(
        spokenText: String,
        mood: ArinVoiceMood,
        isRestMode: Boolean = false
    ): String {
        val restHint = if (isRestMode) {
            "Sedikit lebih pelan, lembut, dan menenangkan karena sedang dalam jadwal istirahat virtual."
        } else {
            "Tempo sedang yang seimbang, mengalir alami."
        }
        return """
            Ucapkan teks Bahasa Indonesia di bawah ini dengan identitas suara 100% orisinal:
            - Karakter: wanita muda berusia sekitar 20–25 tahun bernuansa pahlawan fantasi modern yang lembut, hangat, menenangkan, ramah, sopan, cerdas, percaya diri namun rendah hati, heroik, elegan, dan penuh harapan.
            - Jangan meniru karakter, film, atau pengisi suara tertentu.
            - Kualitas: sangat jernih seperti rekaman studio profesional, artikulasi bersih, napas dan jeda kalimat terdengar alami, tanpa terdengar seperti robot.
            - Ekspresi saat ini (${mood.labelId}): ${mood.deliveryCue}. $restHint
            - Baca HANYA teks yang berada di dalam tanda kutip tanpa membaca instruksi ini:
            "$spokenText"
        """.trimIndent()
    }

    /**
     * Parses `rate=NNNNN` from a Gemini inline audio MIME type (e.g. `audio/L16;codec=pcm;rate=24000`).
     */
    fun parseSampleRateFromMime(mimeType: String?): Int {
        if (mimeType.isNullOrBlank()) return 24_000
        val match = Regex("rate=(\\d+)").find(mimeType.lowercase())
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(8_000, 96_000) ?: 24_000
    }

    /**
     * Strips a RIFF/WAVE header if present and returns raw PCM16 little-endian bytes + sample rate.
     */
    fun extractPcm16AndRate(audioBytes: ByteArray, mimeType: String?): Pair<ByteArray, Int> {
        if (audioBytes.size > 44 &&
            audioBytes[0] == 'R'.code.toByte() &&
            audioBytes[1] == 'I'.code.toByte() &&
            audioBytes[2] == 'F'.code.toByte() &&
            audioBytes[3] == 'F'.code.toByte()
        ) {
            val header = ByteBuffer.wrap(audioBytes, 0, 44).order(ByteOrder.LITTLE_ENDIAN)
            val rate = header.getInt(24).coerceIn(8_000, 96_000)
            return audioBytes.copyOfRange(44, audioBytes.size) to rate
        }
        return audioBytes to parseSampleRateFromMime(mimeType)
    }

    /**
     * Smoothly resamples mono PCM16 audio to 48 kHz studio output rate with gentle
     * fade-in/fade-out and soft peak normalization to eliminate clicks and harsh edges.
     */
    fun resamplePcm16MonoTo48k(
        inputPcm: ByteArray,
        sourceRate: Int,
        targetRate: Int = TARGET_SAMPLE_RATE
    ): ByteArray {
        val sampleCount = inputPcm.size / 2
        if (sampleCount < 2) return inputPcm

        val inBuf = ByteBuffer.wrap(inputPcm, 0, sampleCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        val src = ShortArray(sampleCount) { inBuf.short }

        val outCount = if (sourceRate == targetRate || sourceRate <= 0) {
            sampleCount
        } else {
            ((sampleCount.toLong() * targetRate.toLong()) / sourceRate.toLong()).toInt().coerceAtLeast(1)
        }

        val dst = FloatArray(outCount)
        var peak = 1f
        if (sourceRate == targetRate || sourceRate <= 0) {
            for (i in 0 until outCount) {
                val v = src[i].toFloat()
                dst[i] = v
                val a = abs(v)
                if (a > peak) peak = a
            }
        } else {
            val ratio = (sampleCount - 1).toDouble() / max(1, outCount - 1).toDouble()
            for (i in 0 until outCount) {
                val pos = i * ratio
                val idx = pos.toInt().coerceIn(0, sampleCount - 2)
                val frac = (pos - idx).toFloat()
                val v = src[idx] + (src[idx + 1] - src[idx]) * frac
                dst[i] = v
                val a = abs(v)
                if (a > peak) peak = a
            }
        }

        // Gentle peak normalization (target ~88% headroom) + 6ms fade-in/out to prevent pops
        val gain = if (peak > 200f && peak < 28_000f) {
            (28_800f / peak).coerceAtMost(1.35f)
        } else if (peak > 31_000f) {
            30_000f / peak
        } else {
            1.0f
        }
        val fadeSamples = (targetRate * 6 / 1000).coerceAtMost(outCount / 4)

        val outBuf = ByteBuffer.allocate(outCount * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outCount) {
            var env = 1f
            if (fadeSamples > 0) {
                if (i < fadeSamples) env = i.toFloat() / fadeSamples
                else if (i >= outCount - fadeSamples) env = (outCount - 1 - i).toFloat() / fadeSamples
            }
            val sample = (dst[i] * gain * env).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
            outBuf.putShort(sample.toShort())
        }
        return outBuf.array()
    }
}
