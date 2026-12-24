package com.example.life

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArinVirtualLifeTest {

    @Test
    fun restScheduleRespectsLocalOvernightWindow() {
        assertTrue(ArinVirtualLifeEngine.isWithinRestSchedule(23, 22, 6))
        assertTrue(ArinVirtualLifeEngine.isWithinRestSchedule(2, 22, 6))
        assertFalse(ArinVirtualLifeEngine.isWithinRestSchedule(10, 22, 6))
        assertFalse(ArinVirtualLifeEngine.isWithinRestSchedule(21, 22, 6))
        assertEquals(LocalDayCycle.PAGI, LocalDayCycle.fromHour(7))
        assertEquals(LocalDayCycle.SIANG, LocalDayCycle.fromHour(13))
        assertEquals(LocalDayCycle.SORE, LocalDayCycle.fromHour(16))
        assertEquals(LocalDayCycle.MALAM, LocalDayCycle.fromHour(22))
    }

    @Test
    fun elapsedTimeChangesNeedsGraduallyAndRestoresDuringSleep() {
        val start = 1_000_000L
        val awake = ArinVirtualLifeEngine.createInitialState("u1", localHour = 10, nowMs = start)
        val after4HoursAwake = ArinVirtualLifeEngine.applyElapsedTime(
            awake,
            localHour = 14,
            nowMs = start + 4L * 60L * 60L * 1000L
        )
        assertTrue(after4HoursAwake.energy < awake.energy)
        assertTrue(after4HoursAwake.hunger > awake.hunger)
        assertTrue(after4HoursAwake.thirst > awake.thirst)
        assertTrue(after4HoursAwake.sleepiness > awake.sleepiness)
        assertFalse(after4HoursAwake.isRestMode)

        val tiredAtNight = after4HoursAwake.copy(energy = 45, sleepiness = 78, stress = 40)
        val afterSleep = ArinVirtualLifeEngine.applyElapsedTime(
            tiredAtNight,
            localHour = 23,
            nowMs = after4HoursAwake.lastUpdatedAtMs + 3L * 60L * 60L * 1000L
        )
        assertTrue(afterSleep.isRestMode)
        assertTrue(afterSleep.energy > tiredAtNight.energy)
        assertTrue(afterSleep.sleepiness < tiredAtNight.sleepiness)
        assertTrue(afterSleep.stress < tiredAtNight.stress)
    }

    @Test
    fun interactionsUpdateEmotionsAndSavePositiveExperiences() {
        val base = ArinVirtualLifeEngine.createInitialState("u2", localHour = 11, nowMs = 2_000_000L)
        val (thankful, exp) = ArinVirtualLifeEngine.onUserInteraction(
            base,
            "Terima kasih banyak Arin, kamu keren sekali!",
            localHour = 11,
            nowMs = 2_005_000L
        )
        assertNotNull(exp)
        assertEquals(VirtualEmotion.BERSEMANGAT, thankful.emotion)
        assertTrue(thankful.motivation > base.motivation)
        assertTrue(thankful.happiness >= base.happiness)
        assertTrue(thankful.lastStatusExpression.contains("semangatku bertambah", ignoreCase = true))

        val (curious, exp2) = ArinVirtualLifeEngine.onUserInteraction(
            thankful,
            "Bagaimana cara bintang terbentuk?",
            localHour = 11,
            nowMs = 2_010_000L
        )
        assertNull(exp2)
        assertEquals(VirtualEmotion.PENASARAN, curious.emotion)

        val (mildSad, _) = ArinVirtualLifeEngine.onUserInteraction(
            curious,
            "Aku lagi agak sedih dan capek hari ini",
            localHour = 11,
            nowMs = 2_015_000L
        )
        assertEquals(VirtualEmotion.SEDIH_RINGAN, mildSad.emotion)
    }

    @Test
    fun careActionsImproveVirtualNeedsAndHealth() {
        val needy = ArinVirtualLifeState(
            ownerUid = "u3",
            energy = 40,
            hunger = 80,
            thirst = 80,
            sleepiness = 75,
            stress = 50,
            happiness = 55,
            motivation = 50,
            virtualHealth = 45
        )
        val fed = ArinVirtualLifeEngine.performCareAction(needy, LifeCareAction.EAT)
        assertTrue(fed.hunger < needy.hunger)
        assertTrue(fed.energy > needy.energy)

        val hydrated = ArinVirtualLifeEngine.performCareAction(fed, LifeCareAction.DRINK)
        assertTrue(hydrated.thirst < fed.thirst)

        val rested = ArinVirtualLifeEngine.performCareAction(hydrated, LifeCareAction.REST)
        assertTrue(rested.sleepiness < hydrated.sleepiness)
        assertTrue(rested.stress < hydrated.stress)

        val cheered = ArinVirtualLifeEngine.performCareAction(rested, LifeCareAction.ENCOURAGE)
        assertTrue(cheered.motivation > rested.motivation)
        assertTrue(cheered.virtualHealth > needy.virtualHealth)
    }

    @Test
    fun promptCueAlwaysForbidsRefusingHelp() {
        val tiredAndHungry = ArinVirtualLifeState(
            ownerUid = "u4",
            energy = 20,
            hunger = 90,
            thirst = 90,
            sleepiness = 90,
            emotion = VirtualEmotion.SEDIH_RINGAN,
            isRestMode = true,
            localHour = 23
        )
        val cue = ArinVirtualLifeEngine.buildAssistantPromptCue(tiredAndHungry)
        assertTrue(cue.contains("JANGAN pernah menolak"))
        assertTrue(cue.contains("mode istirahat virtual"))
    }

    @Test
    fun jsonRoundTripAndMergePreservePositiveExperiences() {
        val base = ArinVirtualLifeEngine.createInitialState("u5", localHour = 12, nowMs = 3_000_000L)
        val (local, _) = ArinVirtualLifeEngine.onUserInteraction(base, "Makasih ya!", 12, 3_001_000L)
        val (cloud, _) = ArinVirtualLifeEngine.onUserInteraction(
            base.copy(dataVersion = 5L),
            "Keren banget jawabannya!",
            12,
            3_002_000L
        )
        val restored = ArinVirtualLifeState.fromJsonString(local.toJsonString(), "u5")
        assertNotNull(restored)
        assertEquals(local.energy, restored!!.energy)
        assertEquals(local.emotion, restored.emotion)

        val merged = ArinVirtualLifeEngine.mergeLocalAndCloud(local, cloud)
        assertEquals(2, merged.positiveExperiences.size)
        assertEquals(6L, merged.dataVersion)
    }
}
