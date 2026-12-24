package com.example.world

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ArinWorldSystemTest {

    @Test
    fun initialWorldIsValidAndPopulated() {
        val world = ArinWorldEngine.createInitialWorld("uid_tester", nowMs = 1_000_000L)
        assertEquals("uid_tester", world.ownerUid)
        assertTrue(world.locations.size >= 6)
        assertTrue(world.aliveNpcs.size >= 6)
        assertTrue(world.quests.isNotEmpty())
        assertTrue(world.events.isNotEmpty())
        assertTrue(ArinWorldConflictResolver.validateWorldState(world).isSuccess)
    }

    @Test
    fun offlineCatchUpAdvancesWorldAndCapsAtMaxTicks() {
        val base = ArinWorldEngine.createInitialWorld("uid_catchup", nowMs = 1_000_000L)
        val fiveDaysLater = 1_000_000L + (5L * 24L * 60L * 60L * 1000L)
        val (evolved, ticks) = ArinWorldEngine.simulateOfflineCatchUp(base, nowMs = fiveDaysLater)

        assertEquals(ArinWorldEngine.MAX_OFFLINE_CATCHUP_TICKS, ticks)
        assertTrue(evolved.worldDay > base.worldDay)
        assertTrue(evolved.totalSimTicks >= ticks.toLong())
        assertTrue(evolved.npcs.any { it.ageYears > 24 || !it.isAlive || it.bornDay > 1 })
    }

    @Test
    fun foundNewLocationAddsUniqueNonOverlappingNodeAndConnectsRoad() {
        val base = ArinWorldEngine.createInitialWorld("uid_map")
        val expanded = ArinWorldEngine.foundNewLocationNow(
            state = base,
            preferredType = LocationType.PELABUHAN,
            customName = "Pelabuhan Bintang",
            customDescription = "Gerbang maritim baru menuju timur."
        )
        assertEquals(base.locations.size + 1, expanded.locations.size)
        val coords = expanded.locations.map { it.gridX to it.gridY }
        assertEquals(coords.size, coords.toSet().size)
        val newest = expanded.locations.last()
        assertEquals("Pelabuhan Bintang", newest.name)
        assertTrue(newest.connectedToIds.isNotEmpty())
    }

    @Test
    fun jsonRoundTripPreservesMetadataAndNestedEntities() {
        val base = ArinWorldEngine.createInitialWorld("uid_json", nowMs = 2_500_000L)
            .copy(dataVersion = 7L, updatedAtMs = 2_600_000L)
        val evolved = ArinWorldEngine.advanceWorldTicks(base, ticks = 12, nowMs = 2_700_000L)
        val json = evolved.toJsonString()
        val parsed = ArinWorldState.fromJsonString(json, fallbackUid = "uid_json")

        assertNotNull(parsed)
        assertEquals(evolved.dataVersion, parsed!!.dataVersion)
        assertEquals(evolved.updatedAtMs, parsed.updatedAtMs)
        assertEquals(evolved.worldDay, parsed.worldDay)
        assertEquals(evolved.locations.size, parsed.locations.size)
        assertEquals(evolved.npcs.size, parsed.npcs.size)
        assertEquals(evolved.economy.techLevel, parsed.economy.techLevel)
        assertEquals(evolved.quests.size, parsed.quests.size)
    }

    @Test
    fun validateWorldStateRejectsCorruptOrNegativeData() {
        val valid = ArinWorldEngine.createInitialWorld("uid_valid")
        assertTrue(ArinWorldConflictResolver.validateWorldState(valid.copy(ownerUid = "")).isFailure)
        assertTrue(ArinWorldConflictResolver.validateWorldState(valid.copy(locations = emptyList())).isFailure)
        assertTrue(
            ArinWorldConflictResolver.validateWorldState(
                valid.copy(economy = valid.economy.copy(treasuryGold = -10))
            ).isFailure
        )
    }

    @Test
    fun deduplicateWorldRemovesDuplicateEntities() {
        val base = ArinWorldEngine.createInitialWorld("uid_dedup")
        val duplicated = base.copy(
            locations = base.locations + base.locations.first(),
            npcs = base.npcs + base.npcs.first(),
            events = base.events + base.events.first(),
            quests = base.quests + base.quests.first()
        )
        val clean = ArinWorldConflictResolver.deduplicateWorld(duplicated)
        assertEquals(base.locations.size, clean.locations.size)
        assertEquals(base.npcs.size, clean.npcs.size)
        assertEquals(base.events.size, clean.events.size)
        assertEquals(base.quests.size, clean.quests.size)
    }

    @Test
    fun mergeLocalAndCloudPreservesProgressAndArchivesSupersededSnapshot() {
        val origin = ArinWorldEngine.createInitialWorld("uid_merge", nowMs = 1_000_000L)

        // Device A (local): completes starter quest & expands map
        val localWithQuest = ArinWorldEngine.completeQuest(origin, origin.quests.first().id)
        val localBranch = ArinWorldEngine.foundNewLocationNow(
            state = localWithQuest,
            preferredType = LocationType.KOTA,
            customName = "Kota Aether"
        ).copy(dataVersion = 4L, updatedAtMs = 5_000_000L)

        // Device B (cloud): advances tech era & adds a new NPC
        val cloudWithNpc = ArinWorldEngine.addNewNpc(
            state = origin,
            name = "Zaki Surya",
            job = "Cendekiawan",
            ageYears = 28,
            personality = "Tenang & Bijaksana"
        )
        val cloudBranch = cloudWithNpc.copy(
            economy = cloudWithNpc.economy.copy(
                techLevel = 3,
                techEraName = "Zaman Maritim",
                unlockedTechs = cloudWithNpc.economy.unlockedTechs + "Kapal Layar Kayu"
            ),
            dataVersion = 3L,
            updatedAtMs = 4_500_000L
        )

        val merge = ArinWorldConflictResolver.mergeLocalAndCloud(localBranch, cloudBranch, nowMs = 6_000_000L)
        assertTrue(merge.hadConflict)
        assertNotNull(merge.supersededSnapshot)
        assertEquals(5L, merge.mergedState.dataVersion)

        // Both branches' progress survived without duplication
        assertTrue(merge.mergedState.locations.any { it.name == "Kota Aether" })
        assertTrue(merge.mergedState.npcs.any { it.name == "Zaki Surya" })
        assertEquals(3, merge.mergedState.economy.techLevel)
        assertTrue("Kapal Layar Kayu" in merge.mergedState.economy.unlockedTechs)
        assertEquals(QuestStatus.SELESAI, merge.mergedState.quests.first { it.id == origin.quests.first().id }.status)
    }

    @Test
    fun sha256DetectsPayloadCorruption() {
        val original = ArinWorldEngine.createInitialWorld("uid_hash").toJsonString()
        val tampered = original.replace("Lembah Arin", "Lembah Rusak")
        val h1 = ArinWorldConflictResolver.sha256Hex(original)
        val h2 = ArinWorldConflictResolver.sha256Hex(tampered)
        assertEquals(64, h1.length)
        assertNotEquals(h1, h2)
        assertFalse(h1 == h2)
    }
}
