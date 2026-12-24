package com.example.ui.avatar

import com.example.R
import com.example.model.ArinExpression
import org.junit.Assert.assertEquals
import org.junit.Test

class ArinAvatarAnimationTest {

    @Test
    fun `selects blink, lip-sync talk frames, and all nine expression faces`() {
        // Idle open vs blink
        assertEquals(R.drawable.arin_face_open, selectArinFaceFrame(ArinExpression.SENANG, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_happy, selectArinFaceFrame(ArinExpression.SENANG, false, false, 0f, true))
        assertEquals(R.drawable.arin_face_blink, selectArinFaceFrame(ArinExpression.SENANG, true, false, 0f, false))

        // Active real-time lip-sync mouth states
        assertEquals(R.drawable.arin_face_talk_mid, selectArinFaceFrame(ArinExpression.SENANG, false, true, 0.35f, false))
        assertEquals(R.drawable.arin_face_talk, selectArinFaceFrame(ArinExpression.SENANG, false, true, 0.65f, false))
        assertEquals(R.drawable.arin_face_happy, selectArinFaceFrame(ArinExpression.SENANG, false, true, 0.85f, false))
        assertEquals(R.drawable.arin_face_kagum, selectArinFaceFrame(ArinExpression.KAGUM, false, true, 0.70f, false))

        // Every expression maps to its own distinct pixel-aligned anime sprite
        assertEquals(R.drawable.arin_face_sayang, selectArinFaceFrame(ArinExpression.SAYANG, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_malu, selectArinFaceFrame(ArinExpression.MALU, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_salting, selectArinFaceFrame(ArinExpression.SALTING, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_kagum, selectArinFaceFrame(ArinExpression.KAGUM, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_sedih, selectArinFaceFrame(ArinExpression.SEDIH, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_kaget, selectArinFaceFrame(ArinExpression.KAGET, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_berpikir, selectArinFaceFrame(ArinExpression.BERPIKIR, false, false, 0f, false))
        assertEquals(R.drawable.arin_face_mengantuk, selectArinFaceFrame(ArinExpression.MENGANTUK, false, false, 0f, false))
    }

    @Test
    fun `lip sync hysteresis prevents jitter near threshold boundaries`() {
        // From closed (0): opens at >= 0.24
        assertEquals(0, resolveMouthTierWithHysteresis(0, 0.20f))
        assertEquals(1, resolveMouthTierWithHysteresis(0, 0.28f))
        // From mid (1): stays open down to 0.16, opens wide at >= 0.60
        assertEquals(1, resolveMouthTierWithHysteresis(1, 0.19f))
        assertEquals(0, resolveMouthTierWithHysteresis(1, 0.12f))
        assertEquals(1, resolveMouthTierWithHysteresis(1, 0.55f))
        assertEquals(2, resolveMouthTierWithHysteresis(1, 0.64f))
        // From wide (2): stays wide down to 0.46 to avoid flicker
        assertEquals(2, resolveMouthTierWithHysteresis(2, 0.50f))
        assertEquals(1, resolveMouthTierWithHysteresis(2, 0.40f))
        assertEquals(0, resolveMouthTierWithHysteresis(2, 0.08f))
    }
}
