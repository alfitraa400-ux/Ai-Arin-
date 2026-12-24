package com.example.world

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Pure, deterministic-friendly autonomous simulation engine for "Dunia Arin".
 * Evolves time, seasons, weather, NPC life cycles (work, study, trade, build, marriage,
 * children, aging, natural passing), economy, technology, map expansion, and world memory.
 * Runs safely offline and computes bounded catch-up ticks when reopening the app.
 */
object ArinWorldEngine {

    const val MILLIS_PER_OFFLINE_TICK = 10L * 60L * 1000L // 10 real minutes = 1 world tick (6 world hours)
    const val HOURS_PER_TICK = 6
    const val DAYS_PER_SEASON = 12
    const val DAYS_PER_YEAR = DAYS_PER_SEASON * 4
    const val DAYS_PER_NPC_AGE_YEAR = 12
    const val MAX_OFFLINE_CATCHUP_TICKS = 72

    private val NPC_FIRST_NAMES = listOf(
        "Alya", "Bima", "Citra", "Darma", "Elena", "Fajar", "Gita", "Hadi",
        "Intan", "Jaya", "Kirana", "Lutfi", "Maya", "Naufal", "Oktav", "Putri",
        "Raka", "Sari", "Tegar", "Utami", "Vino", "Wulan", "Yusuf", "Zahra",
        "Arka", "Dinda", "Eko", "Farah", "Gilang", "Hana", "Irfan", "Laras"
    )
    private val NPC_LAST_NAMES = listOf(
        "Pratama", "Lestari", "Nugroho", "Ayu", "Santoso", "Kusuma",
        "Wijaya", "Purnama", "Surya", "Bintang", "Anggara", "Permata"
    )
    private val PERSONALITIES = listOf(
        "Hangat & Suka Menolong",
        "Teliti & Penuh Rasa Ingin Tahu",
        "Berani & Suka Berpetualang",
        "Tenang & Bijaksana",
        "Kreatif & Optimistis",
        "Cerdik & Pandai Berdagang"
    )
    private val ADULT_JOBS = listOf(
        "Petani", "Penebang Kayu", "Penambang", "Pedagang",
        "Arsitek", "Cendekiawan", "Nelayan", "Pengrajin"
    )
    private val LOCATION_NAMES_BY_TYPE = mapOf(
        LocationType.DESA to listOf("Desa Pelangi", "Desa Harmoni", "Desa Mentari", "Desa Embun", "Desa Lestari"),
        LocationType.KOTA to listOf("Kota Cakrawala", "Kota Aether", "Kota Gemilang", "Kota Lentera"),
        LocationType.HUTAN to listOf("Hutan Bisik", "Hutan Zamrud", "Hutan Pinusan", "Hutan Kunang"),
        LocationType.SUNGAI to listOf("Sungai Biru", "Sungai Jernih", "Sungai Permai", "Sungai Perak"),
        LocationType.GUNUNG to listOf("Gunung Awan", "Gunung Surya", "Gunung Kristal", "Gunung Kabut"),
        LocationType.LAUT to listOf("Laut Pirus", "Laut Bintang", "Laut Timur", "Laut Teduh"),
        LocationType.PELABUHAN to listOf("Pelabuhan Angin", "Pelabuhan Senja", "Pelabuhan Niaga", "Pelabuhan Samudra"),
        LocationType.JALAN to listOf("Jalan Kenanga", "Jalan Nusantara", "Jalan Bintang", "Jalan Niaga"),
        LocationType.BANGUNAN to listOf("Perpustakaan Arin", "Pasar Sentral", "Menara Observasi", "Balai Seni", "Bengkel Mekanik")
    )

    private val TECH_ERAS = listOf(
        1 to "Zaman Agraris",
        2 to "Zaman Kerajinan",
        3 to "Zaman Maritim",
        4 to "Zaman Mesin",
        5 to "Zaman Listrik",
        6 to "Zaman Kristal AI"
    )
    private val TECH_UNLOCK_LIST = listOf(
        "Irigasi Sungai",
        "Perdagangan Karavan",
        "Kapal Layar Kayu",
        "Arsitektur Batu",
        "Aksara & Perpustakaan",
        "Kincir Angin Mekanik",
        "Jaringan Listrik Surya",
        "Kristal Resonansi AI"
    )

    fun createInitialWorld(ownerUid: String, nowMs: Long = System.currentTimeMillis()): ArinWorldState {
        val starterLocations = listOf(
            WorldLocation(
                id = "loc_desa_cahaya",
                name = "Desa Cahaya",
                type = LocationType.DESA,
                gridX = 0,
                gridY = 0,
                description = "Permukiman pertama yang didirikan AI Arin di tengah lembah subur.",
                level = 2,
                prosperity = 62,
                populationCap = 14,
                discoveredDay = 1,
                connectedToIds = listOf("loc_sungai_bening", "loc_hutan_senja", "loc_jalan_utama")
            ),
            WorldLocation(
                id = "loc_sungai_bening",
                name = "Sungai Bening",
                type = LocationType.SUNGAI,
                gridX = -1,
                gridY = 0,
                description = "Aliran air jernih sumber irigasi ladang dan kehidupan warga.",
                level = 1,
                prosperity = 54,
                populationCap = 6,
                discoveredDay = 1,
                connectedToIds = listOf("loc_desa_cahaya", "loc_laut_selatan")
            ),
            WorldLocation(
                id = "loc_hutan_senja",
                name = "Hutan Senja",
                type = LocationType.HUTAN,
                gridX = 1,
                gridY = -1,
                description = "Hutan lebat kaya kayu berkualitas dan tanaman obat langka.",
                level = 1,
                prosperity = 48,
                populationCap = 6,
                discoveredDay = 1,
                connectedToIds = listOf("loc_desa_cahaya", "loc_gunung_utara")
            ),
            WorldLocation(
                id = "loc_jalan_utama",
                name = "Jalan Utama Lembah",
                type = LocationType.JALAN,
                gridX = 1,
                gridY = 0,
                description = "Jalur batu pertama yang menghubungkan desa menuju wilayah timur.",
                level = 1,
                prosperity = 50,
                populationCap = 4,
                discoveredDay = 1,
                connectedToIds = listOf("loc_desa_cahaya")
            ),
            WorldLocation(
                id = "loc_gunung_utara",
                name = "Gunung Utara",
                type = LocationType.GUNUNG,
                gridX = 0,
                gridY = -2,
                description = "Pegunungan megah tempat menambang batu dan bijih berkilau.",
                level = 1,
                prosperity = 45,
                populationCap = 6,
                discoveredDay = 1,
                connectedToIds = listOf("loc_hutan_senja")
            ),
            WorldLocation(
                id = "loc_laut_selatan",
                name = "Laut Selatan",
                type = LocationType.LAUT,
                gridX = 0,
                gridY = 2,
                description = "Hamparan samudra biru yang siap menjadi jalur pelabuhan masa depan.",
                level = 1,
                prosperity = 46,
                populationCap = 6,
                discoveredDay = 1,
                connectedToIds = listOf("loc_sungai_bening")
            )
        )

        val starterNpcs = listOf(
            WorldNpc(
                id = "npc_1",
                name = "Raka Pratama",
                job = "Petani",
                ageYears = 24,
                personality = "Hangat & Suka Menolong",
                homeLocationId = "loc_desa_cahaya",
                currentActivity = "Merawat ladang gandum",
                happiness = 78,
                wealth = 35,
                knowledge = 20,
                relations = listOf(NpcRelation("npc_2", NpcRelationType.TEMAN, 74)),
                lastEvent = "Menyambut fajar pertama di Desa Cahaya."
            ),
            WorldNpc(
                id = "npc_2",
                name = "Alya Lestari",
                job = "Cendekiawan",
                ageYears = 23,
                personality = "Teliti & Penuh Rasa Ingin Tahu",
                homeLocationId = "loc_desa_cahaya",
                currentActivity = "Mencatat bintang & iklim lembah",
                happiness = 82,
                wealth = 30,
                knowledge = 42,
                relations = listOf(NpcRelation("npc_1", NpcRelationType.TEMAN, 74)),
                lastEvent = "Membuka catatan sejarah Lembah Arin."
            ),
            WorldNpc(
                id = "npc_3",
                name = "Bima Nugroho",
                job = "Penebang Kayu",
                ageYears = 29,
                personality = "Berani & Suka Berpetualang",
                homeLocationId = "loc_hutan_senja",
                currentActivity = "Memilih kayu kokoh di Hutan Senja",
                happiness = 72,
                wealth = 28,
                knowledge = 18,
                lastEvent = "Menemukan pohon tua di tepi Hutan Senja."
            ),
            WorldNpc(
                id = "npc_4",
                name = "Citra Purnama",
                job = "Pedagang",
                ageYears = 27,
                personality = "Cerdik & Pandai Berdagang",
                homeLocationId = "loc_jalan_utama",
                currentActivity = "Menyiapkan lapak dagang pertama",
                happiness = 76,
                wealth = 54,
                knowledge = 26,
                lastEvent = "Membawa rempah dari jalur selatan."
            ),
            WorldNpc(
                id = "npc_5",
                name = "Hadi Santoso",
                job = "Arsitek",
                ageYears = 34,
                personality = "Tenang & Bijaksana",
                homeLocationId = "loc_desa_cahaya",
                currentActivity = "Merancang rumah warga baru",
                happiness = 75,
                wealth = 40,
                knowledge = 35,
                lastEvent = "Menyelesaikan cetak biru alun-alun."
            ),
            WorldNpc(
                id = "npc_6",
                name = "Kirana Ayu",
                job = "Nelayan",
                ageYears = 22,
                personality = "Kreatif & Optimistis",
                homeLocationId = "loc_sungai_bening",
                currentActivity = "Menangkap ikan segar di sungai",
                happiness = 80,
                wealth = 24,
                knowledge = 16,
                lastEvent = "Melihat kawanan ikan berkilau di hilir."
            )
        )

        val firstEvent = WorldEventRecord(
            id = "ev_1",
            day = 1,
            category = "Awal Dunia",
            title = "Berdirinya Lembah Arin",
            description = "AI Arin memulai peradaban di Desa Cahaya bersama 6 penduduk perintis di tepi Sungai Bening.",
            locationId = "loc_desa_cahaya",
            involvedNpcIds = starterNpcs.map { it.id }
        )
        val firstQuest = WorldStoryQuest(
            id = "q_1",
            title = "Jembatan Pertama di Sungai Bening",
            synopsis = "Penduduk Desa Cahaya ingin menyeberang ke sisi selatan dengan aman untuk memperluas perdagangan.",
            objective = "Kumpulkan cukup kayu & batu serta kembangkan Desa Cahaya hingga makmur.",
            status = QuestStatus.AKTIF,
            rewardGold = 75,
            rewardTech = 22,
            locationId = "loc_sungai_bening",
            createdDay = 1,
            aiGenerated = false,
            aiDecisionNote = "Fokus awal: memperkuat pangan, kayu, dan akses jalan."
        )

        return ArinWorldState(
            ownerUid = ownerUid,
            worldName = "Lembah Arin",
            seed = 42026L + ownerUid.hashCode().toLong(),
            worldDay = 1,
            hourOfDay = 8,
            year = 1,
            season = WorldSeason.SEMI,
            weather = WorldWeather.CERAH,
            mapRadius = 3,
            lastSimulatedAtMs = nowMs,
            totalSimTicks = 0L,
            directorFocus = "Menstabilkan pangan dan mempererat hubungan perintis",
            locations = starterLocations,
            npcs = starterNpcs,
            economy = WorldEconomy(),
            events = listOf(firstEvent),
            quests = listOf(firstQuest)
        )
    }

    /**
     * Calculates how many world ticks passed while the user was away and evolves the world cleanly.
     */
    fun simulateOfflineCatchUp(
        state: ArinWorldState,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<ArinWorldState, Int> {
        val elapsedMs = (nowMs - state.lastSimulatedAtMs).coerceAtLeast(0L)
        val dueTicks = (elapsedMs / MILLIS_PER_OFFLINE_TICK).toInt().coerceIn(0, MAX_OFFLINE_CATCHUP_TICKS)
        if (dueTicks == 0) {
            return state to 0
        }
        val evolved = advanceWorldTicks(state, dueTicks, nowMs)
        return evolved to dueTicks
    }

    fun advanceWorldTicks(
        initialState: ArinWorldState,
        ticks: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ArinWorldState {
        if (ticks <= 0) return initialState
        var state = initialState
        val safeTicks = ticks.coerceAtMost(MAX_OFFLINE_CATCHUP_TICKS)
        for (step in 0 until safeTicks) {
            val rng = Random(state.seed + state.totalSimTicks * 9973L + step * 37L)
            state = stepSingleTick(state, rng, nowMs)
        }
        return state.copy(lastSimulatedAtMs = nowMs)
    }

    private fun stepSingleTick(state: ArinWorldState, rng: Random, nowMs: Long): ArinWorldState {
        val rawHour = state.hourOfDay + HOURS_PER_TICK
        val dayAdvanced = rawHour / 24
        val newHour = rawHour.mod(24)
        val newDay = state.worldDay + dayAdvanced
        val newYear = 1 + (newDay - 1) / DAYS_PER_YEAR
        val seasonIdx = ((newDay - 1) / DAYS_PER_SEASON).mod(WorldSeason.entries.size)
        val newSeason = WorldSeason.entries[seasonIdx]
        val newWeather = rollWeather(newSeason, rng)

        var gold = state.economy.treasuryGold
        var food = state.economy.foodStock
        var wood = state.economy.woodStock
        var stone = state.economy.stoneStock
        var trade = state.economy.tradeVolume
        var techLevel = state.economy.techLevel
        var research = state.economy.researchProgress
        val unlockedTechs = state.economy.unlockedTechs.toMutableList()

        val locations = state.locations.toMutableList()
        val npcs = state.npcs.toMutableList()
        val newEvents = mutableListOf<WorldEventRecord>()

        val weatherMult = when (newWeather) {
            WorldWeather.CERAH -> 1.15
            WorldWeather.BERAWAN -> 1.0
            WorldWeather.KABUT -> 0.9
            WorldWeather.HUJAN -> 0.85
            WorldWeather.BADAI -> 0.65
        }

        // 1. NPC daily activities (work, learn, trade, build)
        val isDaytime = newHour in 6..18
        var techGainThisTick = 0
        for (i in npcs.indices) {
            val npc = npcs[i]
            if (!npc.isAlive) continue
            val deltaHappy = when {
                newWeather == WorldWeather.BADAI -> -3
                food < 15 -> -5
                newWeather == WorldWeather.CERAH -> 2
                else -> 1
            }
            var knowledge = npc.knowledge
            var wealth = npc.wealth
            var activity = npc.currentActivity

            if (isDaytime) {
                when (npc.lifeStage) {
                    NpcLifeStage.ANAK -> {
                        activity = "Bermain & belajar dasar di desa"
                        knowledge = (knowledge + 1).coerceAtMost(100)
                    }
                    NpcLifeStage.REMAJA -> {
                        activity = "Belajar keterampilan bersama tetua"
                        knowledge = (knowledge + 2).coerceAtMost(100)
                        techGainThisTick += 1
                    }
                    NpcLifeStage.DEWASA, NpcLifeStage.LANSIA -> {
                        val prod = if (npc.lifeStage == NpcLifeStage.LANSIA) 1 else 2
                        when (npc.job) {
                            "Petani" -> {
                                val gained = (5 * prod * weatherMult).roundToInt().coerceAtLeast(2)
                                food += gained
                                wealth += 2
                                activity = "Memanen & mengolah ladang (${newSeason.labelId})"
                            }
                            "Nelayan" -> {
                                val gained = (4 * prod * weatherMult).roundToInt().coerceAtLeast(1)
                                food += gained
                                wealth += 2
                                activity = "Mencari ikan di perairan"
                            }
                            "Penebang Kayu" -> {
                                val gained = (4 * prod * weatherMult).roundToInt().coerceAtLeast(1)
                                wood += gained
                                wealth += 2
                                activity = "Mengumpulkan kayu bangunan"
                            }
                            "Penambang" -> {
                                val gained = (3 * prod * weatherMult).roundToInt().coerceAtLeast(1)
                                stone += gained
                                wealth += 3
                                activity = "Menambang batu & mineral"
                            }
                            "Pedagang" -> {
                                val profit = (6 * prod * weatherMult).roundToInt().coerceAtLeast(2)
                                gold += profit
                                trade += 3
                                wealth += 5
                                activity = "Berdagang hasil bumi antarwilayah"
                            }
                            "Arsitek" -> {
                                if (wood >= 12 && stone >= 6) {
                                    wood -= 6
                                    stone -= 3
                                    val locIdx = locations.indexOfFirst { it.id == npc.homeLocationId }
                                    if (locIdx >= 0) {
                                        val loc = locations[locIdx]
                                        locations[locIdx] = loc.copy(
                                            prosperity = (loc.prosperity + 2).coerceAtMost(100),
                                            populationCap = (loc.populationCap + if (rng.nextFloat() < 0.25f) 1 else 0).coerceAtMost(32)
                                        )
                                    }
                                    activity = "Membangun rumah & memperkuat desa"
                                } else {
                                    activity = "Merancang peta & tata kota baru"
                                }
                                wealth += 4
                            }
                            "Cendekiawan" -> {
                                val gain = 3 * prod
                                research += gain
                                techGainThisTick += gain
                                knowledge = (knowledge + 2).coerceAtMost(100)
                                wealth += 2
                                activity = "Meneliti teknologi & mengarsipkan memori"
                            }
                            else -> {
                                gold += (3 * prod)
                                trade += 1
                                wealth += 2
                                activity = "Membuat kerajinan tangan"
                            }
                        }
                    }
                }
            } else {
                activity = if (npc.spouseId != null) "Beristirahat bersama keluarga" else "Beristirahat di rumah"
            }

            // Aging & natural passing on day transitions
            var age = npc.ageYears
            var alive = npc.isAlive
            var diedDay = npc.diedDay
            var lastEvent = npc.lastEvent
            if (dayAdvanced > 0 && newDay % DAYS_PER_NPC_AGE_YEAR == 0) {
                age += 1
                if (age >= 68 && rng.nextFloat() < ((age - 64) * 0.08f).coerceAtMost(0.65f)) {
                    alive = false
                    diedDay = newDay
                    lastEvent = "Berpulang dengan tenang di usia $age tahun."
                    newEvents += WorldEventRecord(
                        id = "ev_die_${newDay}_${npc.id}",
                        day = newDay,
                        category = "Siklus Hidup",
                        title = "${npc.name} Berpulang",
                        description = "${npc.name} (${npc.job}) wafat secara alami pada usia $age tahun. Warga mengenang jasanya.",
                        locationId = npc.homeLocationId,
                        involvedNpcIds = listOf(npc.id)
                    )
                }
            }

            npcs[i] = npc.copy(
                ageYears = age,
                isAlive = alive,
                diedDay = diedDay,
                currentActivity = if (alive) activity else "Dikenang abadi",
                happiness = (npc.happiness + deltaHappy).coerceIn(10, 100),
                wealth = wealth,
                knowledge = knowledge,
                lastEvent = lastEvent
            )
        }

        // 2. Food consumption & economy balance
        val aliveCount = npcs.count { it.isAlive }
        food = (food - max(1, aliveCount / 2)).coerceAtLeast(0)
        if (dayAdvanced > 0 && food == 0) {
            gold = (gold - 4).coerceAtLeast(0)
        }

        // 3. Tech progression
        research += (techGainThisTick / 2).coerceAtLeast(1)
        if (research >= 100 && techLevel < TECH_ERAS.size) {
            techLevel += 1
            research -= 100
            val eraName = TECH_ERAS.firstOrNull { it.first == techLevel }?.second ?: "Era Baru $techLevel"
            val nextTech = TECH_UNLOCK_LIST.firstOrNull { it !in unlockedTechs } ?: "Inovasi Era $techLevel"
            unlockedTechs += nextTech
            newEvents += WorldEventRecord(
                id = "ev_tech_${newDay}_$techLevel",
                day = newDay,
                category = "Teknologi",
                title = "Masuk ke $eraName",
                description = "Para cendekiawan membuka teknologi \"$nextTech\" yang mendorong kemakmuran seluruh wilayah.",
                locationId = locations.firstOrNull()?.id
            )
        }

        // 4. Relationships, Marriage & Births (only on day advances to keep pace natural)
        if (dayAdvanced > 0) {
            val singleAdults = npcs.indices.filter {
                val n = npcs[it]
                n.isAlive && n.ageYears in 19..46 && n.spouseId == null
            }
            if (singleAdults.size >= 2 && rng.nextFloat() < 0.22f) {
                val idxA = singleAdults[0]
                val idxB = singleAdults[1]
                val a = npcs[idxA]
                val b = npcs[idxB]
                npcs[idxA] = a.copy(
                    spouseId = b.id,
                    happiness = (a.happiness + 14).coerceAtMost(100),
                    relations = upsertRelation(a.relations, b.id, NpcRelationType.PASANGAN, 90),
                    lastEvent = "Menikah dengan ${b.name}."
                )
                npcs[idxB] = b.copy(
                    spouseId = a.id,
                    happiness = (b.happiness + 14).coerceAtMost(100),
                    relations = upsertRelation(b.relations, a.id, NpcRelationType.PASANGAN, 90),
                    lastEvent = "Menikah dengan ${a.name}."
                )
                newEvents += WorldEventRecord(
                    id = "ev_mar_${newDay}_${a.id}_${b.id}",
                    day = newDay,
                    category = "Keluarga",
                    title = "Pernikahan ${a.name} & ${b.name}",
                    description = "Warga merayakan pernikahan ${a.name} dan ${b.name} di ${locationNameOf(locations, a.homeLocationId)}.",
                    locationId = a.homeLocationId,
                    involvedNpcIds = listOf(a.id, b.id)
                )
            }

            // Birth event if food is healthy and below RAM-friendly NPC cap
            val totalCap = locations.sumOf { it.populationCap }.coerceAtMost(ArinWorldState.MAX_ALIVE_NPCS)
            if (aliveCount < totalCap && npcs.size < ArinWorldState.MAX_TOTAL_NPCS && food >= 35 && rng.nextFloat() < 0.2f) {
                val marriedParents = npcs.filter { it.isAlive && it.spouseId != null && it.ageYears in 20..44 && it.childrenIds.size < 2 }
                if (marriedParents.isNotEmpty()) {
                    val p1 = marriedParents[rng.nextInt(marriedParents.size)]
                    val p2Idx = npcs.indexOfFirst { it.id == p1.spouseId && it.isAlive }
                    val p1Idx = npcs.indexOfFirst { it.id == p1.id }
                    if (p1Idx >= 0 && p2Idx >= 0) {
                        val p2 = npcs[p2Idx]
                        val childId = "npc_${npcs.size + 1}"
                        val childName = generateUniqueName(npcs, rng)
                        val child = WorldNpc(
                            id = childId,
                            name = childName,
                            job = "Pelajar",
                            ageYears = 0,
                            personality = PERSONALITIES[rng.nextInt(PERSONALITIES.size)],
                            homeLocationId = p1.homeLocationId,
                            currentActivity = "Dibesarkan oleh keluarga",
                            happiness = 86,
                            wealth = 5,
                            knowledge = 5,
                            parentIds = listOf(p1.id, p2.id),
                            relations = listOf(
                                NpcRelation(p1.id, NpcRelationType.ORANG_TUA, 95),
                                NpcRelation(p2.id, NpcRelationType.ORANG_TUA, 95)
                            ),
                            bornDay = newDay,
                            lastEvent = "Lahir di ${locationNameOf(locations, p1.homeLocationId)}."
                        )
                        npcs += child
                        npcs[p1Idx] = p1.copy(
                            childrenIds = p1.childrenIds + childId,
                            relations = upsertRelation(p1.relations, childId, NpcRelationType.ANAK, 95)
                        )
                        npcs[p2Idx] = p2.copy(
                            childrenIds = p2.childrenIds + childId,
                            relations = upsertRelation(p2.relations, childId, NpcRelationType.ANAK, 95)
                        )
                        newEvents += WorldEventRecord(
                            id = "ev_born_${newDay}_$childId",
                            day = newDay,
                            category = "Kelahiran",
                            title = "Lahirnya $childName",
                            description = "Pasangan ${p1.name} dan ${p2.name} menyambut kelahiran $childName di ${locationNameOf(locations, p1.homeLocationId)}.",
                            locationId = p1.homeLocationId,
                            involvedNpcIds = listOf(p1.id, p2.id, childId)
                        )
                    }
                }
            }
        }

        // 5. Autonomous Map Expansion & New Location Creation
        var mapRadius = state.mapRadius
        if (dayAdvanced > 0 && locations.size < ArinWorldState.MAX_LOCATIONS && wood >= 45 && gold >= 80 && rng.nextFloat() < 0.25f) {
            val newType = chooseNextLocationType(locations, techLevel, rng)
            val createdLoc = createExpandedLocation(locations, newType, mapRadius, newDay, rng)
            if (createdLoc != null) {
                wood -= 25
                gold -= 40
                locations += createdLoc
                val anchorIdx = locations.indexOfFirst { it.id == createdLoc.connectedToIds.firstOrNull() }
                if (anchorIdx >= 0) {
                    val anchor = locations[anchorIdx]
                    if (createdLoc.id !in anchor.connectedToIds) {
                        locations[anchorIdx] = anchor.copy(connectedToIds = anchor.connectedToIds + createdLoc.id)
                    }
                }
                val maxCoord = max(abs(createdLoc.gridX), abs(createdLoc.gridY))
                if (maxCoord >= mapRadius && mapRadius < 6) {
                    mapRadius = (maxCoord + 1).coerceAtMost(6)
                }
                newEvents += WorldEventRecord(
                    id = "ev_loc_${newDay}_${createdLoc.id}",
                    day = newDay,
                    category = "Ekspansi",
                    title = "Wilayah Baru: ${createdLoc.name}",
                    description = "AI Arin membuka ${createdLoc.type.labelId} baru bernama ${createdLoc.name} dan menghubungkannya ke jaringan jalan.",
                    locationId = createdLoc.id
                )
            }
        }

        // 6. Autonomous AI Director Focus decision
        val focus = decideDirectorFocus(food, wood, stone, gold, aliveCount, locations.size, techLevel)
        val inflation = (1.0 + ((trade / 250.0) - 0.15)).coerceIn(0.85, 1.85)
        val eraName = TECH_ERAS.firstOrNull { it.first == techLevel }?.second ?: state.economy.techEraName

        // Prune deceased archive softly if total NPC list grows large
        val prunedNpcs = if (npcs.size > ArinWorldState.MAX_TOTAL_NPCS) {
            val alive = npcs.filter { it.isAlive }
            val dead = npcs.filter { !it.isAlive }.sortedByDescending { it.diedDay ?: 0 }
                .take((ArinWorldState.MAX_TOTAL_NPCS - alive.size).coerceAtLeast(0))
            alive + dead
        } else {
            npcs
        }

        return state.copy(
            worldDay = newDay,
            hourOfDay = newHour,
            year = newYear,
            season = newSeason,
            weather = newWeather,
            mapRadius = mapRadius,
            lastSimulatedAtMs = nowMs,
            totalSimTicks = state.totalSimTicks + 1L,
            directorFocus = focus,
            locations = locations,
            npcs = prunedNpcs,
            economy = WorldEconomy(
                treasuryGold = gold,
                foodStock = food,
                woodStock = wood,
                stoneStock = stone,
                tradeVolume = trade,
                inflationIndex = inflation,
                techLevel = techLevel,
                techEraName = eraName,
                researchProgress = research.coerceIn(0, 100),
                unlockedTechs = unlockedTechs
            ),
            events = (state.events + newEvents).takeLast(ArinWorldState.MAX_EVENT_MEMORY)
        )
    }

    /**
     * Allows the user or AI Director to immediately found a new expanded location.
     */
    fun foundNewLocationNow(
        state: ArinWorldState,
        preferredType: LocationType? = null,
        customName: String? = null,
        customDescription: String? = null,
        aiGenerated: Boolean = false
    ): ArinWorldState {
        if (state.locations.size >= ArinWorldState.MAX_LOCATIONS) return state
        val rng = Random(state.seed + state.locations.size * 7919L + state.worldDay * 31L)
        val type = preferredType ?: chooseNextLocationType(state.locations, state.economy.techLevel, rng)
        val baseLoc = createExpandedLocation(state.locations, type, state.mapRadius, state.worldDay, rng) ?: return state
        val created = baseLoc.copy(
            name = customName?.trim()?.take(48)?.ifBlank { baseLoc.name } ?: baseLoc.name,
            description = customDescription?.trim()?.take(220)?.ifBlank { baseLoc.description } ?: baseLoc.description
        )
        val updatedLocs = state.locations.toMutableList()
        updatedLocs += created
        val anchorIdx = updatedLocs.indexOfFirst { it.id == created.connectedToIds.firstOrNull() }
        if (anchorIdx >= 0) {
            val anchor = updatedLocs[anchorIdx]
            if (created.id !in anchor.connectedToIds) {
                updatedLocs[anchorIdx] = anchor.copy(connectedToIds = anchor.connectedToIds + created.id)
            }
        }
        val maxCoord = max(abs(created.gridX), abs(created.gridY))
        val newRadius = if (maxCoord >= state.mapRadius && state.mapRadius < 6) {
            (maxCoord + 1).coerceAtMost(6)
        } else {
            state.mapRadius
        }
        val event = WorldEventRecord(
            id = "ev_loc_${state.worldDay}_${created.id}",
            day = state.worldDay,
            category = "Ekspansi",
            title = "Wilayah Baru: ${created.name}",
            description = created.description,
            locationId = created.id,
            aiGenerated = aiGenerated
        )
        return state.copy(
            mapRadius = newRadius,
            locations = updatedLocs,
            events = (state.events + event).takeLast(ArinWorldState.MAX_EVENT_MEMORY)
        )
    }

    fun addNewNpc(
        state: ArinWorldState,
        name: String,
        job: String,
        ageYears: Int,
        personality: String,
        homeLocationId: String? = null,
        note: String = "Tiba sebagai penduduk baru."
    ): ArinWorldState {
        if (state.aliveNpcs.size >= ArinWorldState.MAX_ALIVE_NPCS) return state
        val targetLoc = state.locations.firstOrNull { it.id == homeLocationId } ?: state.locations.firstOrNull()
        val id = "npc_${state.npcs.size + 1}_${state.worldDay}"
        val npc = WorldNpc(
            id = id,
            name = name.trim().take(48).ifBlank { "Warga Baru" },
            job = job.trim().take(36).ifBlank { "Penjelajah" },
            ageYears = ageYears.coerceIn(1, 65),
            personality = personality.trim().take(60).ifBlank { "Ramah" },
            homeLocationId = targetLoc?.id.orEmpty(),
            currentActivity = "Menjelajahi ${targetLoc?.name ?: "Lembah Arin"}",
            bornDay = state.worldDay - (ageYears * DAYS_PER_NPC_AGE_YEAR),
            lastEvent = note
        )
        val event = WorldEventRecord(
            id = "ev_npc_${state.worldDay}_$id",
            day = state.worldDay,
            category = "Penduduk",
            title = "Kedatangan ${npc.name}",
            description = "${npc.name} (${npc.job}, ${npc.ageYears} th) menetap di ${targetLoc?.name ?: "Lembah Arin"}. $note",
            locationId = targetLoc?.id,
            involvedNpcIds = listOf(id),
            aiGenerated = true
        )
        return state.copy(
            npcs = state.npcs + npc,
            events = (state.events + event).takeLast(ArinWorldState.MAX_EVENT_MEMORY)
        )
    }

    fun completeQuest(state: ArinWorldState, questId: String): ArinWorldState {
        val idx = state.quests.indexOfFirst { it.id == questId && it.status == QuestStatus.AKTIF }
        if (idx < 0) return state
        val q = state.quests[idx]
        val updatedQuests = state.quests.toMutableList()
        updatedQuests[idx] = q.copy(status = QuestStatus.SELESAI)
        val econ = state.economy.copy(
            treasuryGold = state.economy.treasuryGold + q.rewardGold,
            researchProgress = (state.economy.researchProgress + q.rewardTech).coerceAtMost(99)
        )
        val event = WorldEventRecord(
            id = "ev_qdone_${state.worldDay}_${q.id}",
            day = state.worldDay,
            category = "Misi Selesai",
            title = "Misi Tuntas: ${q.title}",
            description = "Hadiah +${q.rewardGold} emas dan +${q.rewardTech} riset diterima oleh kas ${state.worldName}.",
            locationId = q.locationId,
            aiGenerated = q.aiGenerated
        )
        return state.copy(
            quests = updatedQuests,
            economy = econ,
            events = (state.events + event).takeLast(ArinWorldState.MAX_EVENT_MEMORY)
        )
    }

    fun recordAiEventAndQuest(
        state: ArinWorldState,
        eventTitle: String,
        eventDescription: String,
        quest: WorldStoryQuest? = null,
        directorFocus: String? = null
    ): ArinWorldState {
        val ev = WorldEventRecord(
            id = "ev_ai_${state.worldDay}_${System.currentTimeMillis().mod(100000)}",
            day = state.worldDay,
            category = "Kisah AI",
            title = eventTitle.trim().take(72),
            description = eventDescription.trim().take(360),
            locationId = quest?.locationId ?: state.locations.firstOrNull()?.id,
            aiGenerated = true
        )
        val quests = if (quest != null) {
            (state.quests + quest).takeLast(ArinWorldState.MAX_QUESTS)
        } else {
            state.quests
        }
        return state.copy(
            directorFocus = directorFocus?.trim()?.take(120)?.ifBlank { state.directorFocus } ?: state.directorFocus,
            events = (state.events + ev).takeLast(ArinWorldState.MAX_EVENT_MEMORY),
            quests = quests
        )
    }

    private fun rollWeather(season: WorldSeason, rng: Random): WorldWeather {
        val r = rng.nextFloat()
        return when (season) {
            WorldSeason.PANAS -> when {
                r < 0.65f -> WorldWeather.CERAH
                r < 0.88f -> WorldWeather.BERAWAN
                else -> WorldWeather.HUJAN
            }
            WorldSeason.HUJAN -> when {
                r < 0.18f -> WorldWeather.CERAH
                r < 0.42f -> WorldWeather.BERAWAN
                r < 0.78f -> WorldWeather.HUJAN
                else -> WorldWeather.BADAI
            }
            WorldSeason.GUGUR -> when {
                r < 0.35f -> WorldWeather.CERAH
                r < 0.65f -> WorldWeather.BERAWAN
                r < 0.88f -> WorldWeather.KABUT
                else -> WorldWeather.HUJAN
            }
            WorldSeason.SEMI -> when {
                r < 0.50f -> WorldWeather.CERAH
                r < 0.78f -> WorldWeather.BERAWAN
                r < 0.92f -> WorldWeather.HUJAN
                else -> WorldWeather.KABUT
            }
        }
    }

    private fun chooseNextLocationType(
        existing: List<WorldLocation>,
        techLevel: Int,
        rng: Random
    ): LocationType {
        val hasPort = existing.any { it.type == LocationType.PELABUHAN }
        val hasCity = existing.any { it.type == LocationType.KOTA }
        if (!hasPort && techLevel >= 2 && existing.any { it.type == LocationType.LAUT }) {
            return LocationType.PELABUHAN
        }
        if (!hasCity && existing.size >= 8) {
            return LocationType.KOTA
        }
        val pool = listOf(
            LocationType.DESA,
            LocationType.BANGUNAN,
            LocationType.JALAN,
            LocationType.HUTAN,
            LocationType.SUNGAI,
            LocationType.GUNUNG,
            LocationType.KOTA,
            LocationType.PELABUHAN,
            LocationType.LAUT
        )
        return pool[rng.nextInt(pool.size)]
    }

    private fun createExpandedLocation(
        existing: List<WorldLocation>,
        type: LocationType,
        currentRadius: Int,
        day: Int,
        rng: Random
    ): WorldLocation? {
        val occupied = existing.map { it.gridX to it.gridY }.toSet()
        var chosen: Pair<Int, Int>? = null
        val maxSearch = (currentRadius + 1).coerceAtMost(5)
        for (r in 1..maxSearch) {
            for (dx in -r..r) {
                for (dy in -r..r) {
                    if (max(abs(dx), abs(dy)) != r) continue
                    val coord = dx to dy
                    if (coord !in occupied) {
                        chosen = coord
                        break
                    }
                }
                if (chosen != null) break
            }
            if (chosen != null) break
        }
        val (gx, gy) = chosen ?: return null
        val anchor = existing.minByOrNull { abs(it.gridX - gx) + abs(it.gridY - gy) }
        val usedNames = existing.map { it.name }.toSet()
        val candidates = LOCATION_NAMES_BY_TYPE[type].orEmpty()
        val name = candidates.firstOrNull { it !in usedNames }
            ?: "${type.labelId} #${existing.size + 1}"
        val id = "loc_${type.name.lowercase()}_${existing.size + 1}"
        return WorldLocation(
            id = id,
            name = name,
            type = type,
            gridX = gx,
            gridY = gy,
            description = "${type.labelId} yang baru dibuka AI Arin pada hari ke-$day.",
            level = 1,
            prosperity = 38 + rng.nextInt(18),
            populationCap = when (type) {
                LocationType.KOTA -> 18
                LocationType.DESA -> 12
                LocationType.PELABUHAN -> 10
                else -> 6
            },
            discoveredDay = day,
            connectedToIds = listOfNotNull(anchor?.id)
        )
    }

    private fun decideDirectorFocus(
        food: Int,
        wood: Int,
        stone: Int,
        gold: Int,
        aliveCount: Int,
        locCount: Int,
        techLevel: Int
    ): String = when {
        food < aliveCount * 4 -> "Menambah pasokan pangan & irigasi"
        wood < 35 || stone < 20 -> "Mempercepat produksi kayu & batu"
        gold >= 160 && locCount < 14 -> "Memperluas peta & mendirikan wilayah baru"
        techLevel < 4 -> "Mendorong riset teknologi cendekiawan"
        else -> "Mengembangkan perdagangan, budaya, & kisah warga"
    }

    private fun upsertRelation(
        list: List<NpcRelation>,
        targetId: String,
        type: NpcRelationType,
        affinity: Int
    ): List<NpcRelation> {
        val filtered = list.filterNot { it.targetNpcId == targetId }
        return (filtered + NpcRelation(targetId, type, affinity.coerceIn(0, 100))).takeLast(10)
    }

    private fun locationNameOf(locations: List<WorldLocation>, locId: String): String =
        locations.firstOrNull { it.id == locId }?.name ?: "Lembah Arin"

    private fun generateUniqueName(existing: List<WorldNpc>, rng: Random): String {
        val used = existing.map { it.name }.toSet()
        repeat(20) {
            val first = NPC_FIRST_NAMES[rng.nextInt(NPC_FIRST_NAMES.size)]
            val last = NPC_LAST_NAMES[rng.nextInt(NPC_LAST_NAMES.size)]
            val candidate = "$first $last"
            if (candidate !in used) return candidate
        }
        return "Warga ${existing.size + 1}"
    }
}
