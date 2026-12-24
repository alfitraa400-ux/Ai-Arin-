package com.example.voice

import com.example.model.ArinExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sin

class ArinVoiceIdentityTest {

    @Test
    fun detectMood_matchesAllSevenExpressions() {
        assertEquals(
            ArinVoiceMood.MENYAPA,
            ArinVoiceIdentity.detectMood("Halo, selamat pagi teman!", ArinExpression.SENANG)
        )
        assertEquals(
            ArinVoiceMood.MENJELASKAN,
            ArinVoiceIdentity.detectMood("Pertama, pahami langkah dasarnya karena alurnya sangat rapi.", ArinExpression.BERPIKIR)
        )
        assertEquals(
            ArinVoiceMood.MEMBANTU,
            ArinVoiceIdentity.detectMood("Tentu, aku siap menolongmu mencari ide terbaik.", ArinExpression.SAYANG)
        )
        assertEquals(
            ArinVoiceMood.MENYEMANGATI,
            ArinVoiceIdentity.detectMood("Semangat ya, kamu pasti bisa menyelesaikan tantangan ini!", ArinExpression.PERCAYA_DIRI)
        )
        assertEquals(
            ArinVoiceMood.SERIUS,
            ArinVoiceIdentity.detectMood("Ini peringatan keamanan penting, harap fokus.", ArinExpression.MARAH_TERKONTROL)
        )
        assertEquals(
            ArinVoiceMood.BERCANDA,
            ArinVoiceIdentity.detectMood("Hehe lucu sekali rencananya!", ArinExpression.LUCU)
        )
        assertEquals(
            ArinVoiceMood.TERKEJUT,
            ArinVoiceIdentity.detectMood("Wah, tidak menyangka hasilnya secepat ini!", ArinExpression.KAGET)
        )
    }

    @Test
    fun buildStudioTtsPrompt_enforcesOriginalityAndRestCue() {
        val activePrompt = ArinVoiceIdentity.buildStudioTtsPrompt(
            spokenText = "Halo dunia.",
            mood = ArinVoiceMood.MENYAPA,
            isRestMode = false
        )
        assertTrue(activePrompt.contains("100% orisinal"))
        assertTrue(activePrompt.contains("Jangan meniru karakter"))
        assertTrue(activePrompt.contains(ArinVoiceMood.MENYAPA.labelId))
        assertTrue(activePrompt.contains("\"Halo dunia.\""))

        val restPrompt = ArinVoiceIdentity.buildStudioTtsPrompt(
            spokenText = "Aku tetap siap membantu.",
            mood = ArinVoiceMood.MEMBANTU,
            isRestMode = true
        )
        assertTrue(restPrompt.contains("istirahat virtual"))
    }

    @Test
    fun voiceOption_fromNameOrDefault_fallsBackToSulafat() {
        assertEquals(ArinStudioVoiceOption.VINDEMIATRIX, ArinStudioVoiceOption.fromNameOrDefault("vindemiatrix"))
        assertEquals(ArinStudioVoiceOption.AOEDE, ArinStudioVoiceOption.fromNameOrDefault("AOEDE"))
        assertEquals(ArinStudioVoiceOption.LEDA, ArinStudioVoiceOption.fromNameOrDefault("Leda"))
        assertEquals(ArinStudioVoiceOption.SULAFAT, ArinStudioVoiceOption.fromNameOrDefault("unknown"))
        assertEquals(ArinStudioVoiceOption.SULAFAT, ArinStudioVoiceOption.fromNameOrDefault(null))
    }

    @Test
    fun parseSampleRateFromMime_parsesAndClamps() {
        assertEquals(24_000, ArinVoiceIdentity.parseSampleRateFromMime("audio/L16;codec=pcm;rate=24000"))
        assertEquals(16_000, ArinVoiceIdentity.parseSampleRateFromMime("audio/pcm;rate=16000"))
        assertEquals(48_000, ArinVoiceIdentity.parseSampleRateFromMime("audio/L16;rate=48000"))
        assertEquals(24_000, ArinVoiceIdentity.parseSampleRateFromMime(null))
        assertEquals(96_000, ArinVoiceIdentity.parseSampleRateFromMime("audio/pcm;rate=200000"))
    }

    @Test
    fun extractPcm16AndRate_handlesRawAndRiffWav() {
        val raw = ByteArray(100) { (it % 120).toByte() }
        val (outRaw, rawRate) = ArinVoiceIdentity.extractPcm16AndRate(raw, "audio/L16;rate=24000")
        assertEquals(raw.size, outRaw.size)
        assertEquals(24_000, rawRate)

        val wav = ByteArray(44 + 80)
        val buf = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        wav[0] = 'R'.code.toByte()
        wav[1] = 'I'.code.toByte()
        wav[2] = 'F'.code.toByte()
        wav[3] = 'F'.code.toByte()
        buf.putInt(24, 32_000)
        val (outWavPcm, wavRate) = ArinVoiceIdentity.extractPcm16AndRate(wav, "audio/wav")
        assertEquals(80, outWavPcm.size)
        assertEquals(32_000, wavRate)
    }

    @Test
    fun resamplePcm16MonoTo48k_doubles24kLengthAndFadesEndpoints() {
        val sourceSamples = 2_400 // 100 ms at 24 kHz
        val inBuf = ByteBuffer.allocate(sourceSamples * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until sourceSamples) {
            val s = (sin(i * 0.08) * 14_000.0).toInt().toShort()
            inBuf.putShort(s)
        }

        val resampled = ArinVoiceIdentity.resamplePcm16MonoTo48k(
            inputPcm = inBuf.array(),
            sourceRate = 24_000,
            targetRate = ArinVoiceIdentity.TARGET_SAMPLE_RATE
        )
        val outSamples = resampled.size / 2
        assertEquals(4_800, outSamples)

        val outBuf = ByteBuffer.wrap(resampled).order(ByteOrder.LITTLE_ENDIAN)
        val firstSample = outBuf.getShort(0)
        val lastSample = outBuf.getShort((outSamples - 1) * 2)
        assertEquals(0, firstSample.toInt())
        assertEquals(0, lastSample.toInt())

        var maxAmp = 0
        for (i in 0 until outSamples) {
            val a = abs(outBuf.getShort(i * 2).toInt())
            if (a > maxAmp) maxAmp = a
        }
        assertTrue("Resampled signal should stay audible and normalized", maxAmp in 12_000..32_767)
    }
}
