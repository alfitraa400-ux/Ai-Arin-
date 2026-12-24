package com.example.world

import java.security.MessageDigest
import kotlin.math.max

data class WorldMergeResult(
    val mergedState: ArinWorldState,
    val hadConflict: Boolean,
    val conflictSummary: String,
    val supersededSnapshot: ArinWorldState? = null
)

/**
 * Validates integrity, deduplicates entities, calculates SHA-256 checksums,
 * and performs deterministic bidirectional merges between local and Firebase world states.
 */
object ArinWorldConflictResolver {

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                append(String.format("%02x", b))
            }
        }
    }

    fun validateWorldState(state: ArinWorldState): Result<Unit> {
        if (state.ownerUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Owner UID dunia kosong."))
        }
        if (state.worldName.isBlank()) {
            return Result.failure(IllegalArgumentException("Nama dunia tidak boleh kosong."))
        }
        if (state.worldDay < 1 || state.year < 1 || state.hourOfDay !in 0..23) {
            return Result.failure(IllegalArgumentException("Waktu dunia tidak valid."))
        }
        if (state.economy.treasuryGold < 0 || state.economy.foodStock < 0 ||
            state.economy.woodStock < 0 || state.economy.stoneStock < 0
        ) {
            return Result.failure(IllegalArgumentException("Nilai ekonomi negatif tidak valid."))
        }
        if (state.locations.isEmpty()) {
            return Result.failure(IllegalArgumentException("Dunia harus memiliki minimal satu lokasi."))
        }
        if (state.locations.any { it.id.isBlank() || it.name.isBlank() }) {
            return Result.failure(IllegalArgumentException("Ditemukan data lokasi rusak."))
        }
        if (state.npcs.any { it.id.isBlank() || it.name.isBlank() }) {
            return Result.failure(IllegalArgumentException("Ditemukan data NPC rusak."))
        }
        return Result.success(Unit)
    }

    /**
     * Ensures zero duplicate locations, NPCs, events, or quests.
     */
    fun deduplicateWorld(state: ArinWorldState): ArinWorldState {
        val seenLocIds = mutableSetOf<String>()
        val seenLocNames = mutableSetOf<String>()
        val uniqueLocs = state.locations.filter { loc ->
            val nameKey = "${loc.type.name}|${loc.name.trim().lowercase()}"
            seenLocIds.add(loc.id) && seenLocNames.add(nameKey)
        }

        val seenNpcIds = mutableSetOf<String>()
        val seenNpcKeys = mutableSetOf<String>()
        val uniqueNpcs = state.npcs.filter { npc ->
            val npcKey = "${npc.name.trim().lowercase()}|${npc.bornDay}"
            seenNpcIds.add(npc.id) && seenNpcKeys.add(npcKey)
        }

        val seenEvIds = mutableSetOf<String>()
        val seenEvKeys = mutableSetOf<String>()
        val uniqueEvents = state.events.filter { ev ->
            val evKey = "${ev.day}|${ev.title.trim().lowercase()}"
            seenEvIds.add(ev.id) && seenEvKeys.add(evKey)
        }.sortedBy { it.day }.takeLast(ArinWorldState.MAX_EVENT_MEMORY)

        val seenQuestIds = mutableSetOf<String>()
        val seenQuestTitles = mutableSetOf<String>()
        val uniqueQuests = state.quests.filter { q ->
            val qKey = q.title.trim().lowercase()
            seenQuestIds.add(q.id) && seenQuestTitles.add(qKey)
        }.takeLast(ArinWorldState.MAX_QUESTS)

        return state.copy(
            locations = uniqueLocs,
            npcs = uniqueNpcs,
            events = uniqueEvents,
            quests = uniqueQuests
        )
    }

    /**
     * Bidirectionally merges local and cloud states without losing valid progress.
     * Returns the superseded older snapshot so it can be archived as backup history.
     */
    fun mergeLocalAndCloud(
        localRaw: ArinWorldState,
        cloudRaw: ArinWorldState,
        nowMs: Long = System.currentTimeMillis()
    ): WorldMergeResult {
        val local = deduplicateWorld(localRaw)
        val cloud = deduplicateWorld(cloudRaw)

        val identical = local.dataVersion == cloud.dataVersion &&
            local.totalSimTicks == cloud.totalSimTicks &&
            local.locations.size == cloud.locations.size &&
            local.npcs.size == cloud.npcs.size &&
            local.events.size == cloud.events.size &&
            local.quests.size == cloud.quests.size &&
            local.economy == cloud.economy

        if (identical) {
            return WorldMergeResult(
                mergedState = local,
                hadConflict = false,
                conflictSummary = "Data lokal dan Cloud sudah identik."
            )
        }

        val localWinsPrimary = when {
            local.dataVersion != cloud.dataVersion -> local.dataVersion > cloud.dataVersion
            local.totalSimTicks != cloud.totalSimTicks -> local.totalSimTicks > cloud.totalSimTicks
            else -> local.updatedAtMs >= cloud.updatedAtMs
        }
        val primary = if (localWinsPrimary) local else cloud
        val secondary = if (localWinsPrimary) cloud else local

        // Merge Locations (union without duplicates; keep higher level/prosperity)
        val locById = LinkedHashMap<String, WorldLocation>()
        val locNameKeys = mutableSetOf<String>()
        for (loc in (primary.locations + secondary.locations)) {
            val existing = locById[loc.id]
            val nameKey = "${loc.type.name}|${loc.name.trim().lowercase()}"
            if (existing != null) {
                val mergedLinks = (existing.connectedToIds + loc.connectedToIds).distinct()
                locById[loc.id] = existing.copy(
                    level = max(existing.level, loc.level),
                    prosperity = max(existing.prosperity, loc.prosperity),
                    populationCap = max(existing.populationCap, loc.populationCap),
                    connectedToIds = mergedLinks
                )
            } else if (locNameKeys.add(nameKey)) {
                locById[loc.id] = loc
            }
        }

        // Merge NPCs (union without duplicates; preserve passing, family ties, and best stats)
        val npcById = LinkedHashMap<String, WorldNpc>()
        val npcNameKeys = mutableSetOf<String>()
        for (npc in (primary.npcs + secondary.npcs)) {
            val existing = npcById[npc.id]
            val npcKey = "${npc.name.trim().lowercase()}|${npc.bornDay}"
            if (existing != null) {
                val isAlive = existing.isAlive && npc.isAlive
                val diedDay = when {
                    !isAlive -> listOfNotNull(existing.diedDay, npc.diedDay).minOrNull()
                    else -> null
                }
                val mergedRelations = (existing.relations + npc.relations)
                    .groupBy { it.targetNpcId }
                    .map { (_, list) -> list.maxBy { it.affinity } }
                    .takeLast(12)
                npcById[npc.id] = existing.copy(
                    ageYears = max(existing.ageYears, npc.ageYears),
                    knowledge = max(existing.knowledge, npc.knowledge),
                    wealth = max(existing.wealth, npc.wealth),
                    isAlive = isAlive,
                    diedDay = diedDay,
                    spouseId = existing.spouseId ?: npc.spouseId,
                    parentIds = (existing.parentIds + npc.parentIds).distinct(),
                    childrenIds = (existing.childrenIds + npc.childrenIds).distinct(),
                    relations = mergedRelations
                )
            } else if (npcNameKeys.add(npcKey)) {
                npcById[npc.id] = npc
            }
        }

        // Merge Events (union chronologically by day)
        val evKeys = mutableSetOf<String>()
        val mergedEvents = (primary.events + secondary.events)
            .filter { ev ->
                val idOk = evKeys.add("id:${ev.id}")
                val contentKey = "k:${ev.day}|${ev.title.trim().lowercase()}"
                val contentOk = evKeys.add(contentKey)
                idOk && contentOk
            }
            .sortedBy { it.day }
            .takeLast(ArinWorldState.MAX_EVENT_MEMORY)

        // Merge Quests (union; prefer SELESAI so completed quests never revert)
        val questById = LinkedHashMap<String, WorldStoryQuest>()
        val questTitles = mutableSetOf<String>()
        for (q in (primary.quests + secondary.quests)) {
            val existing = questById[q.id]
            val titleKey = q.title.trim().lowercase()
            if (existing != null) {
                questById[q.id] = if (q.status == QuestStatus.SELESAI && existing.status != QuestStatus.SELESAI) {
                    q
                } else {
                    existing
                }
            } else if (questTitles.add(titleKey)) {
                questById[q.id] = q
            }
        }

        // Merge Economy (never regress tech era or unlocked technologies)
        val mergedUnlockedTechs = (primary.economy.unlockedTechs + secondary.economy.unlockedTechs).distinct()
        val highestTechLevel = max(primary.economy.techLevel, secondary.economy.techLevel)
        val bestEraName = if (primary.economy.techLevel >= secondary.economy.techLevel) {
            primary.economy.techEraName
        } else {
            secondary.economy.techEraName
        }
        val mergedEcon = primary.economy.copy(
            techLevel = highestTechLevel,
            techEraName = bestEraName,
            unlockedTechs = mergedUnlockedTechs
        )

        val merged = deduplicateWorld(
            primary.copy(
                worldDay = max(local.worldDay, cloud.worldDay),
                year = max(local.year, cloud.year),
                mapRadius = max(local.mapRadius, cloud.mapRadius),
                totalSimTicks = max(local.totalSimTicks, cloud.totalSimTicks),
                locations = locById.values.toList(),
                npcs = npcById.values.toList(),
                economy = mergedEcon,
                events = mergedEvents,
                quests = questById.values.toList().takeLast(ArinWorldState.MAX_QUESTS),
                dataVersion = max(local.dataVersion, cloud.dataVersion) + 1L,
                updatedAtMs = nowMs
            )
        )

        val sourceLabel = if (localWinsPrimary) "lokal" else "Cloud"
        val summary = "Konflik terdeteksi & digabung otomatis (basis $sourceLabel, v${merged.dataVersion}): " +
            "${merged.locations.size} wilayah, ${merged.aliveNpcs.size} NPC hidup, ${merged.events.size} memori."
        return WorldMergeResult(
            mergedState = merged,
            hadConflict = true,
            conflictSummary = summary,
            supersededSnapshot = secondary
        )
    }
}
