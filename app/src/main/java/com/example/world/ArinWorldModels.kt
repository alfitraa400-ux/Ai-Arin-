package com.example.world

import org.json.JSONArray
import org.json.JSONObject

enum class WorldSeason(val labelId: String) {
    SEMI("Musim Semi"),
    PANAS("Musim Panas"),
    GUGUR("Musim Gugur"),
    HUJAN("Musim Hujan");

    companion object {
        fun fromName(raw: String): WorldSeason =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SEMI
    }
}

enum class WorldWeather(val labelId: String) {
    CERAH("Cerah"),
    BERAWAN("Berawan"),
    HUJAN("Hujan"),
    BADAI("Badai"),
    KABUT("Berkabut");

    companion object {
        fun fromName(raw: String): WorldWeather =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: CERAH
    }
}

enum class WorldTimeOfDay(val labelId: String) {
    PAGI("Pagi"),
    SIANG("Siang"),
    SORE("Sore"),
    MALAM("Malam");

    companion object {
        fun fromHour(hour: Int): WorldTimeOfDay = when (hour.mod(24)) {
            in 5..10 -> PAGI
            in 11..15 -> SIANG
            in 16..18 -> SORE
            else -> MALAM
        }
    }
}

enum class LocationType(val labelId: String) {
    DESA("Desa"),
    KOTA("Kota"),
    HUTAN("Hutan"),
    SUNGAI("Sungai"),
    GUNUNG("Gunung"),
    LAUT("Laut"),
    PELABUHAN("Pelabuhan"),
    JALAN("Jalan"),
    BANGUNAN("Bangunan");

    companion object {
        fun fromName(raw: String): LocationType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DESA
    }
}

enum class NpcLifeStage(val labelId: String) {
    ANAK("Anak"),
    REMAJA("Remaja"),
    DEWASA("Dewasa"),
    LANSIA("Lansia");

    companion object {
        fun fromAge(ageYears: Int): NpcLifeStage = when {
            ageYears < 13 -> ANAK
            ageYears < 20 -> REMAJA
            ageYears < 55 -> DEWASA
            else -> LANSIA
        }
    }
}

enum class NpcRelationType(val labelId: String) {
    TEMAN("Teman"),
    PASANGAN("Pasangan"),
    ORANG_TUA("Orang Tua"),
    ANAK("Anak"),
    SAUDARA("Saudara"),
    REKAN("Rekan Kerja");

    companion object {
        fun fromName(raw: String): NpcRelationType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TEMAN
    }
}

data class NpcRelation(
    val targetNpcId: String,
    val type: NpcRelationType,
    val affinity: Int = 50
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("targetNpcId", targetNpcId)
        put("type", type.name)
        put("affinity", affinity.coerceIn(0, 100))
    }

    companion object {
        fun fromJson(obj: JSONObject): NpcRelation = NpcRelation(
            targetNpcId = obj.optString("targetNpcId"),
            type = NpcRelationType.fromName(obj.optString("type")),
            affinity = obj.optInt("affinity", 50).coerceIn(0, 100)
        )
    }
}

data class WorldLocation(
    val id: String,
    val name: String,
    val type: LocationType,
    val gridX: Int,
    val gridY: Int,
    val description: String,
    val level: Int = 1,
    val prosperity: Int = 40,
    val populationCap: Int = 8,
    val discoveredDay: Int = 1,
    val connectedToIds: List<String> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("type", type.name)
        put("gridX", gridX)
        put("gridY", gridY)
        put("description", description)
        put("level", level)
        put("prosperity", prosperity.coerceIn(0, 100))
        put("populationCap", populationCap)
        put("discoveredDay", discoveredDay)
        put("connectedToIds", JSONArray(connectedToIds))
    }

    companion object {
        fun fromJson(obj: JSONObject): WorldLocation {
            val linksArr = obj.optJSONArray("connectedToIds")
            val links = buildList {
                if (linksArr != null) {
                    for (i in 0 until linksArr.length()) {
                        val v = linksArr.optString(i)
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
            return WorldLocation(
                id = obj.optString("id"),
                name = obj.optString("name", "Wilayah Baru"),
                type = LocationType.fromName(obj.optString("type")),
                gridX = obj.optInt("gridX", 0),
                gridY = obj.optInt("gridY", 0),
                description = obj.optString("description"),
                level = obj.optInt("level", 1).coerceAtLeast(1),
                prosperity = obj.optInt("prosperity", 40).coerceIn(0, 100),
                populationCap = obj.optInt("populationCap", 8).coerceAtLeast(2),
                discoveredDay = obj.optInt("discoveredDay", 1),
                connectedToIds = links
            )
        }
    }
}

data class WorldNpc(
    val id: String,
    val name: String,
    val job: String,
    val ageYears: Int,
    val personality: String,
    val homeLocationId: String,
    val currentActivity: String,
    val happiness: Int = 72,
    val wealth: Int = 25,
    val knowledge: Int = 15,
    val isAlive: Boolean = true,
    val spouseId: String? = null,
    val parentIds: List<String> = emptyList(),
    val childrenIds: List<String> = emptyList(),
    val relations: List<NpcRelation> = emptyList(),
    val bornDay: Int = 1,
    val diedDay: Int? = null,
    val lastEvent: String = ""
) {
    val lifeStage: NpcLifeStage
        get() = NpcLifeStage.fromAge(ageYears)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("job", job)
        put("ageYears", ageYears)
        put("personality", personality)
        put("homeLocationId", homeLocationId)
        put("currentActivity", currentActivity)
        put("happiness", happiness.coerceIn(0, 100))
        put("wealth", wealth.coerceAtLeast(0))
        put("knowledge", knowledge.coerceIn(0, 100))
        put("isAlive", isAlive)
        if (spouseId != null) put("spouseId", spouseId)
        put("parentIds", JSONArray(parentIds))
        put("childrenIds", JSONArray(childrenIds))
        put("relations", JSONArray(relations.map { it.toJson() }))
        put("bornDay", bornDay)
        if (diedDay != null) put("diedDay", diedDay)
        put("lastEvent", lastEvent)
    }

    companion object {
        private fun readStringList(arr: JSONArray?): List<String> = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }

        fun fromJson(obj: JSONObject): WorldNpc {
            val relArr = obj.optJSONArray("relations")
            val rels = buildList {
                if (relArr != null) {
                    for (i in 0 until relArr.length()) {
                        relArr.optJSONObject(i)?.let { add(NpcRelation.fromJson(it)) }
                    }
                }
            }
            return WorldNpc(
                id = obj.optString("id"),
                name = obj.optString("name", "Warga"),
                job = obj.optString("job", "Penjelajah"),
                ageYears = obj.optInt("ageYears", 20).coerceAtLeast(0),
                personality = obj.optString("personality", "Ramah"),
                homeLocationId = obj.optString("homeLocationId"),
                currentActivity = obj.optString("currentActivity", "Beristirahat"),
                happiness = obj.optInt("happiness", 70).coerceIn(0, 100),
                wealth = obj.optInt("wealth", 20).coerceAtLeast(0),
                knowledge = obj.optInt("knowledge", 10).coerceIn(0, 100),
                isAlive = obj.optBoolean("isAlive", true),
                spouseId = obj.optString("spouseId").takeIf { it.isNotBlank() },
                parentIds = readStringList(obj.optJSONArray("parentIds")),
                childrenIds = readStringList(obj.optJSONArray("childrenIds")),
                relations = rels,
                bornDay = obj.optInt("bornDay", 1),
                diedDay = if (obj.has("diedDay") && !obj.isNull("diedDay")) obj.optInt("diedDay") else null,
                lastEvent = obj.optString("lastEvent")
            )
        }
    }
}

data class WorldEconomy(
    val treasuryGold: Int = 180,
    val foodStock: Int = 120,
    val woodStock: Int = 90,
    val stoneStock: Int = 55,
    val tradeVolume: Int = 30,
    val inflationIndex: Double = 1.0,
    val techLevel: Int = 1,
    val techEraName: String = "Zaman Agraris",
    val researchProgress: Int = 15,
    val unlockedTechs: List<String> = listOf("Pertanian Dasar", "Pertukangan Kayu")
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("treasuryGold", treasuryGold)
        put("foodStock", foodStock)
        put("woodStock", woodStock)
        put("stoneStock", stoneStock)
        put("tradeVolume", tradeVolume)
        put("inflationIndex", inflationIndex)
        put("techLevel", techLevel)
        put("techEraName", techEraName)
        put("researchProgress", researchProgress.coerceIn(0, 100))
        put("unlockedTechs", JSONArray(unlockedTechs))
    }

    companion object {
        fun fromJson(obj: JSONObject): WorldEconomy {
            val techArr = obj.optJSONArray("unlockedTechs")
            val techs = buildList {
                if (techArr != null) {
                    for (i in 0 until techArr.length()) {
                        val v = techArr.optString(i)
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
            return WorldEconomy(
                treasuryGold = obj.optInt("treasuryGold", 180).coerceAtLeast(0),
                foodStock = obj.optInt("foodStock", 120).coerceAtLeast(0),
                woodStock = obj.optInt("woodStock", 90).coerceAtLeast(0),
                stoneStock = obj.optInt("stoneStock", 55).coerceAtLeast(0),
                tradeVolume = obj.optInt("tradeVolume", 30).coerceAtLeast(0),
                inflationIndex = obj.optDouble("inflationIndex", 1.0).coerceIn(0.6, 2.5),
                techLevel = obj.optInt("techLevel", 1).coerceAtLeast(1),
                techEraName = obj.optString("techEraName", "Zaman Agraris"),
                researchProgress = obj.optInt("researchProgress", 0).coerceIn(0, 100),
                unlockedTechs = if (techs.isNotEmpty()) techs else listOf("Pertanian Dasar")
            )
        }
    }
}

data class WorldEventRecord(
    val id: String,
    val day: Int,
    val category: String,
    val title: String,
    val description: String,
    val locationId: String? = null,
    val involvedNpcIds: List<String> = emptyList(),
    val aiGenerated: Boolean = false
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("day", day)
        put("category", category)
        put("title", title)
        put("description", description)
        if (locationId != null) put("locationId", locationId)
        put("involvedNpcIds", JSONArray(involvedNpcIds))
        put("aiGenerated", aiGenerated)
    }

    companion object {
        fun fromJson(obj: JSONObject): WorldEventRecord {
            val npcArr = obj.optJSONArray("involvedNpcIds")
            val npcIds = buildList {
                if (npcArr != null) {
                    for (i in 0 until npcArr.length()) {
                        val v = npcArr.optString(i)
                        if (v.isNotBlank()) add(v)
                    }
                }
            }
            return WorldEventRecord(
                id = obj.optString("id"),
                day = obj.optInt("day", 1),
                category = obj.optString("category", "Peristiwa"),
                title = obj.optString("title", "Kejadian Dunia"),
                description = obj.optString("description"),
                locationId = obj.optString("locationId").takeIf { it.isNotBlank() },
                involvedNpcIds = npcIds,
                aiGenerated = obj.optBoolean("aiGenerated", false)
            )
        }
    }
}

enum class QuestStatus(val labelId: String) {
    AKTIF("Aktif"),
    SELESAI("Selesai");

    companion object {
        fun fromName(raw: String): QuestStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AKTIF
    }
}

data class WorldStoryQuest(
    val id: String,
    val title: String,
    val synopsis: String,
    val objective: String,
    val status: QuestStatus = QuestStatus.AKTIF,
    val rewardGold: Int = 50,
    val rewardTech: Int = 15,
    val locationId: String? = null,
    val createdDay: Int = 1,
    val aiGenerated: Boolean = false,
    val aiDecisionNote: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("synopsis", synopsis)
        put("objective", objective)
        put("status", status.name)
        put("rewardGold", rewardGold)
        put("rewardTech", rewardTech)
        if (locationId != null) put("locationId", locationId)
        put("createdDay", createdDay)
        put("aiGenerated", aiGenerated)
        put("aiDecisionNote", aiDecisionNote)
    }

    companion object {
        fun fromJson(obj: JSONObject): WorldStoryQuest = WorldStoryQuest(
            id = obj.optString("id"),
            title = obj.optString("title", "Misi Baru"),
            synopsis = obj.optString("synopsis"),
            objective = obj.optString("objective"),
            status = QuestStatus.fromName(obj.optString("status")),
            rewardGold = obj.optInt("rewardGold", 50).coerceAtLeast(10),
            rewardTech = obj.optInt("rewardTech", 15).coerceAtLeast(0),
            locationId = obj.optString("locationId").takeIf { it.isNotBlank() },
            createdDay = obj.optInt("createdDay", 1),
            aiGenerated = obj.optBoolean("aiGenerated", false),
            aiDecisionNote = obj.optString("aiDecisionNote")
        )
    }
}

data class ArinWorldState(
    val ownerUid: String,
    val worldName: String = "Lembah Arin",
    val seed: Long = 42026L,
    val worldDay: Int = 1,
    val hourOfDay: Int = 8,
    val year: Int = 1,
    val season: WorldSeason = WorldSeason.SEMI,
    val weather: WorldWeather = WorldWeather.CERAH,
    val mapRadius: Int = 3,
    val lastSimulatedAtMs: Long = System.currentTimeMillis(),
    val totalSimTicks: Long = 0L,
    val directorFocus: String = "Menstabilkan pangan dan membangun hubungan warga",
    val locations: List<WorldLocation> = emptyList(),
    val npcs: List<WorldNpc> = emptyList(),
    val economy: WorldEconomy = WorldEconomy(),
    val events: List<WorldEventRecord> = emptyList(),
    val quests: List<WorldStoryQuest> = emptyList(),
    val dataVersion: Long = 1L,
    val updatedAtMs: Long = lastSimulatedAtMs,
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION
) {
    val timeOfDay: WorldTimeOfDay
        get() = WorldTimeOfDay.fromHour(hourOfDay)

    val aliveNpcs: List<WorldNpc>
        get() = npcs.filter { it.isAlive }

    val deceasedNpcs: List<WorldNpc>
        get() = npcs.filter { !it.isAlive }

    fun toJsonString(): String = toJson().toString()

    fun toJson(): JSONObject = JSONObject().apply {
        put("ownerUid", ownerUid)
        put("worldName", worldName)
        put("seed", seed)
        put("worldDay", worldDay)
        put("hourOfDay", hourOfDay)
        put("year", year)
        put("season", season.name)
        put("weather", weather.name)
        put("mapRadius", mapRadius)
        put("lastSimulatedAtMs", lastSimulatedAtMs)
        put("totalSimTicks", totalSimTicks)
        put("directorFocus", directorFocus)
        put("locations", JSONArray(locations.map { it.toJson() }))
        put("npcs", JSONArray(npcs.map { it.toJson() }))
        put("economy", economy.toJson())
        put("events", JSONArray(events.takeLast(MAX_EVENT_MEMORY).map { it.toJson() }))
        put("quests", JSONArray(quests.takeLast(MAX_QUESTS).map { it.toJson() }))
        put("dataVersion", dataVersion)
        put("updatedAtMs", updatedAtMs)
        put("schemaVersion", schemaVersion)
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAX_EVENT_MEMORY = 80
        const val MAX_QUESTS = 24
        const val MAX_ALIVE_NPCS = 48
        const val MAX_TOTAL_NPCS = 90
        const val MAX_LOCATIONS = 32

        fun fromJsonString(raw: String, fallbackUid: String): ArinWorldState? =
            runCatching { fromJson(JSONObject(raw), fallbackUid) }.getOrNull()

        fun fromJson(obj: JSONObject, fallbackUid: String): ArinWorldState {
            val locArr = obj.optJSONArray("locations")
            val locs = buildList {
                if (locArr != null) {
                    for (i in 0 until locArr.length()) {
                        locArr.optJSONObject(i)?.let { add(WorldLocation.fromJson(it)) }
                    }
                }
            }
            val npcArr = obj.optJSONArray("npcs")
            val npcList = buildList {
                if (npcArr != null) {
                    for (i in 0 until npcArr.length()) {
                        npcArr.optJSONObject(i)?.let { add(WorldNpc.fromJson(it)) }
                    }
                }
            }
            val evArr = obj.optJSONArray("events")
            val evList = buildList {
                if (evArr != null) {
                    for (i in 0 until evArr.length()) {
                        evArr.optJSONObject(i)?.let { add(WorldEventRecord.fromJson(it)) }
                    }
                }
            }
            val qArr = obj.optJSONArray("quests")
            val qList = buildList {
                if (qArr != null) {
                    for (i in 0 until qArr.length()) {
                        qArr.optJSONObject(i)?.let { add(WorldStoryQuest.fromJson(it)) }
                    }
                }
            }
            val econObj = obj.optJSONObject("economy")
            return ArinWorldState(
                ownerUid = obj.optString("ownerUid").ifBlank { fallbackUid },
                worldName = obj.optString("worldName", "Lembah Arin").ifBlank { "Lembah Arin" },
                seed = obj.optLong("seed", 42026L),
                worldDay = obj.optInt("worldDay", 1).coerceAtLeast(1),
                hourOfDay = obj.optInt("hourOfDay", 8).mod(24),
                year = obj.optInt("year", 1).coerceAtLeast(1),
                season = WorldSeason.fromName(obj.optString("season")),
                weather = WorldWeather.fromName(obj.optString("weather")),
                mapRadius = obj.optInt("mapRadius", 3).coerceIn(3, 6),
                lastSimulatedAtMs = obj.optLong("lastSimulatedAtMs", System.currentTimeMillis()),
                totalSimTicks = obj.optLong("totalSimTicks", 0L).coerceAtLeast(0L),
                directorFocus = obj.optString("directorFocus", "Menjaga keseimbangan dunia"),
                locations = locs,
                npcs = npcList,
                economy = if (econObj != null) WorldEconomy.fromJson(econObj) else WorldEconomy(),
                events = evList.takeLast(MAX_EVENT_MEMORY),
                quests = qList.takeLast(MAX_QUESTS),
                dataVersion = obj.optLong("dataVersion", 1L).coerceAtLeast(1L),
                updatedAtMs = obj.optLong("updatedAtMs", obj.optLong("lastSimulatedAtMs", System.currentTimeMillis())),
                schemaVersion = obj.optInt("schemaVersion", CURRENT_SCHEMA_VERSION)
            )
        }
    }
}

data class WorldBackupMeta(
    val id: String,
    val source: String, // "Lokal Terenkripsi" or "Cloud Firestore"
    val worldDay: Int,
    val dataVersion: Long,
    val techLevel: Int,
    val savedAtMs: Long,
    val reason: String,
    val encrypted: Boolean,
    val sizeBytes: Int
)
