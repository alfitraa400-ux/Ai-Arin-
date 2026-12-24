package com.example.live

import com.example.model.ArinExpression
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArinEntertainmentTest {

    @Test
    fun `voice styles cover all 6 stage tones with valid TTS multipliers`() {
        assertEquals(6, ArinVoiceStyle.entries.size)
        ArinVoiceStyle.entries.forEach { style ->
            assertTrue(style.label.isNotBlank())
            assertTrue(style.rateFactor in 0.8f..1.25f)
            assertTrue(style.pitchFactor in 0.8f..1.25f)
        }
        assertEquals(ArinVoiceStyle.LEMBUT, ArinVoiceStyle.fromNameOrDefault("lembut"))
    }

    @Test
    fun `composes original jingles lyrics humming whistling jokes quiet room lines and quizzes`() {
        val jingle = ArinEntertainmentEngine.composeOriginalJingle("Malam Minggu")
        assertTrue(jingle.saveAsJingle)
        assertTrue(jingle.lyricsLines.size >= 4)
        assertTrue(jingle.spokenText.contains("Malam Minggu"))

        val lyrics = ArinEntertainmentEngine.composeOriginalLyrics("Harapan")
        assertTrue(lyrics.saveAsJingle)
        assertTrue(lyrics.lyricsLines.any { it.contains("Reff:") })

        assertEquals(ArinExpression.MENGANTUK, ArinEntertainmentEngine.hum().expression)
        assertEquals(ArinExpression.PERCAYA_DIRI, ArinEntertainmentEngine.whistle().expression)
        assertEquals(ArinExpression.TERTAWA, ArinEntertainmentEngine.laugh().expression)
        assertTrue(ArinEntertainmentEngine.tellJoke().spokenText.isNotBlank())
        assertTrue(ArinEntertainmentEngine.entertainQuietRoom().spokenText.isNotBlank())

        val quiz = ArinEntertainmentEngine.nextQuiz()
        assertTrue(ArinEntertainmentEngine.checkQuizAnswer(quiz, "Menurutku jawabannya ${quiz.answerKeyword}"))
        assertFalse(ArinEntertainmentEngine.checkQuizAnswer(quiz, "tidak tahu nih"))
    }
}
