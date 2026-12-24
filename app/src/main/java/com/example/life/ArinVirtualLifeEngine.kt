package com.example.life

import kotlin.math.roundToInt

/**
 * Pure simulation engine for AI Arin's virtual life.
 * All changes are gradual, natural, bounded, and strictly behavioral —
 * Arin NEVER refuses to help the user regardless of hunger, thirst, sleepiness, or mood.
 */
object ArinVirtualLifeEngine {

    private val POSITIVE_KEYWORDS = listOf(
        "terima kasih", "makasih", "thanks", "keren", "hebat", "bagus", "pintar",
        "senang", "suka", "mantap", "semangat", "sayang", "lucu", "haha", "wkwk",
        "asik", "seru", "membantu", "baik sekali", "terbaik"
    )
    private val SURPRISE_KEYWORDS = listOf(
        "wah", "wow", "serius", "benarkah", "masa sih", "kaget", "luar biasa"
    )
    private val CONFUSION_KEYWORDS = listOf(
        "bingung", "tidak paham", "ga paham", "gak paham", "aneh", "kok bisa", "sulit banget"
    )
    private val MILD_SAD_KEYWORDS = listOf(
        "sedih", "capek", "lelah", "stres", "kecewa", "bete", "kesal", "gagal"
    )

    fun createInitialState(
        ownerUid: String,
        localHour: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ArinVirtualLifeState {
        val resting = isWithinRestSchedule(localHour, 22, 6)
        val initialExpr = if (resting) {
            "Aku sedang dalam mode istirahat virtual, tapi tetap siap mengobrol dan membantumu."
        } else {
            "Aku senang bisa mengobrol denganmu."
        }
        return ArinVirtualLifeState(
            ownerUid = ownerUid,
            localHour = localHour.mod(24),
            isRestMode = resting,
            lastUpdatedAtMs = nowMs,
            lastStatusExpression = initialExpr
        )
    }

    fun isWithinRestSchedule(hour: Int, startHour: Int, endHour: Int): Boolean {
        val h = hour.mod(24)
        val s = startHour.mod(24)
        val e = endHour.mod(24)
        if (s == e) return false
        return if (s < e) h in s until e else (h >= s || h < e)
    }

    /**
     * Gradually advances Arin's internal needs based on elapsed real-world minutes
     * and the user's local day/night rest schedule.
     */
    fun applyElapsedTime(
        state: ArinVirtualLifeState,
        localHour: Int,
        nowMs: Long = System.currentTimeMillis()
    ): ArinVirtualLifeState {
        val safeHour = localHour.mod(24)
        val restingNow = isWithinRestSchedule(safeHour, state.restStartHour, state.restEndHour)
        val elapsedMinutes = ((nowMs - state.lastUpdatedAtMs).coerceAtLeast(0L) / 60_000L)
            .toInt()
            .coerceAtMost(720) // Cap at 12 hours per catch-up to keep changes gentle

        if (elapsedMinutes == 0 && safeHour == state.localHour && restingNow == state.isRestMode) {
            return state
        }

        // Gradual hourly steps scaled smoothly per elapsed minute
        val hours = elapsedMinutes / 60.0
        var energy = state.energy.toDouble()
        var hunger = state.hunger.toDouble()
        var thirst = state.thirst.toDouble()
        var sleepiness = state.sleepiness.toDouble()
        var stress = state.stress.toDouble()
        var happiness = state.happiness.toDouble()
        var motivation = state.motivation.toDouble()

        if (restingNow) {
            energy += hours * 10.0
            sleepiness -= hours * 14.0
            stress -= hours * 8.0
            hunger += hours * 2.5
            thirst += hours * 3.0
        } else {
            energy -= hours * 4.5
            sleepiness += hours * 5.0
            hunger += hours * 6.0
            thirst += hours * 7.5
            stress += hours * 1.2
            if (hunger > 70 || thirst > 75) {
                happiness -= hours * 1.5
                motivation -= hours * 1.2
            }
        }

        val boundedEnergy = energy.roundToInt().coerceIn(18, 100)
        val boundedHunger = hunger.roundToInt().coerceIn(0, 95)
        val boundedThirst = thirst.roundToInt().coerceIn(0, 95)
        val boundedSleep = sleepiness.roundToInt().coerceIn(0, 95)
        val boundedStress = stress.roundToInt().coerceIn(0, 85)
        val boundedHappy = happiness.roundToInt().coerceIn(28, 100)
        val boundedMotiv = motivation.roundToInt().coerceIn(30, 100)
        val health = computeVirtualHealth(boundedEnergy, boundedHunger, boundedThirst, boundedStress, boundedHappy)
        val emotion = deriveGentleEmotion(
            current = state.emotion,
            resting = restingNow,
            hunger = boundedHunger,
            thirst = boundedThirst,
            sleepiness = boundedSleep,
            stress = boundedStress,
            happiness = boundedHappy
        )
        val exprText = buildNaturalExpressionLine(
            resting = restingNow,
            hunger = boundedHunger,
            thirst = boundedThirst,
            sleepiness = boundedSleep,
            energy = boundedEnergy,
            emotion = emotion,
            justEncouraged = false
        )

        return state.copy(
            energy = boundedEnergy,
            hunger = boundedHunger,
            thirst = boundedThirst,
            sleepiness = boundedSleep,
            stress = boundedStress,
            happiness = boundedHappy,
            motivation = boundedMotiv,
            virtualHealth = health,
            emotion = emotion,
            isRestMode = restingNow,
            localHour = safeHour,
            lastUpdatedAtMs = nowMs,
            lastStatusExpression = exprText,
            dataVersion = if (elapsedMinutes >= 5 || restingNow != state.isRestMode) state.dataVersion + 1L else state.dataVersion
        )
    }

    /**
     * Updates virtual emotion & remembers positive experiences after a user interaction.
     * Returns updated state AND an optional positive experience summary to mirror into core memory.
     */
    fun onUserInteraction(
        rawState: ArinVirtualLifeState,
        userMessage: String,
        localHour: Int,
        nowMs: Long = System.currentTimeMillis()
    ): Pair<ArinVirtualLifeState, PositiveExperience?> {
        val state = applyElapsedTime(rawState, localHour, nowMs)
        val lower = userMessage.trim().lowercase()

        var energy = state.energy - 1
        var hunger = state.hunger + 1
        var thirst = state.thirst + 1
        var sleepiness = state.sleepiness + if (state.isRestMode) 1 else 1
        var motivation = state.motivation
        var stress = state.stress
        var happiness = state.happiness
        var emotion = state.emotion
        var positiveExp: PositiveExperience? = null
        var statusLine: String

        when {
            POSITIVE_KEYWORDS.any { it in lower } -> {
                motivation = (motivation + 8).coerceAtMost(100)
                happiness = (happiness + 6).coerceAtMost(100)
                stress = (stress - 5).coerceAtLeast(0)
                energy = (energy + 2).coerceAtMost(100)
                emotion = if ("keren" in lower || "hebat" in lower || "semangat" in lower || "mantap" in lower) {
                    VirtualEmotion.BERSEMANGAT
                } else {
                    VirtualEmotion.SENANG
                }
                statusLine = if ("terima kasih" in lower || "makasih" in lower || "thanks" in lower) {
                    "Terima kasih, sekarang semangatku bertambah."
                } else {
                    "Aku senang bisa mengobrol denganmu."
                }
                positiveExp = PositiveExperience(
                    id = "exp_${nowMs}_${state.interactionCount + 1}",
                    summary = "Obrolan positif: \"${userMessage.trim().take(100)}\"",
                    emotion = emotion,
                    timestampMs = nowMs
                )
            }
            SURPRISE_KEYWORDS.any { it in lower } -> {
                emotion = VirtualEmotion.TERKEJUT
                motivation = (motivation + 3).coerceAtMost(100)
                happiness = (happiness + 2).coerceAtMost(100)
                statusLine = "Wah, obrolan yang seru! Aku jadi ikut terkejut."
            }
            CONFUSION_KEYWORDS.any { it in lower } -> {
                emotion = VirtualEmotion.BINGUNG
                stress = (stress + 1).coerceAtMost(85)
                statusLine = "Hmm, aku sempat sedikit bingung, tapi tetap siap membantumu menguraikannya."
            }
            MILD_SAD_KEYWORDS.any { it in lower } -> {
                emotion = VirtualEmotion.SEDIH_RINGAN
                stress = (stress + 2).coerceAtMost(85)
                happiness = (happiness - 2).coerceAtLeast(35)
                statusLine = "Aku ikut merasakan suasana hatimu. Tenang, aku tetap di sini menemanimu."
            }
            "?" in lower || lower.startsWith("apa ") || lower.startsWith("kenapa ") || lower.startsWith("bagaimana ") -> {
                emotion = VirtualEmotion.PENASARAN
                motivation = (motivation + 2).coerceAtMost(100)
                statusLine = "Pertanyaan yang menarik! Aku jadi penasaran ikut mencarinya."
            }
            else -> {
                happiness = (happiness + 1).coerceAtMost(100)
                stress = (stress - 1).coerceAtLeast(0)
                emotion = if (state.isRestMode) VirtualEmotion.TENANG else VirtualEmotion.SENANG
                statusLine = buildNaturalExpressionLine(
                    resting = state.isRestMode,
                    hunger = hunger.coerceIn(0, 95),
                    thirst = thirst.coerceIn(0, 95),
                    sleepiness = sleepiness.coerceIn(0, 95),
                    energy = energy.coerceIn(18, 100),
                    emotion = emotion,
                    justEncouraged = false
                )
            }
        }

        val boundedEnergy = energy.coerceIn(18, 100)
        val boundedHunger = hunger.coerceIn(0, 95)
        val boundedThirst = thirst.coerceIn(0, 95)
        val boundedSleep = sleepiness.coerceIn(0, 95)
        val health = computeVirtualHealth(boundedEnergy, boundedHunger, boundedThirst, stress, happiness)
        val updatedExps = if (positiveExp != null) {
            (state.positiveExperiences + positiveExp).takeLast(ArinVirtualLifeState.MAX_EXPERIENCES)
        } else {
            state.positiveExperiences
        }

        return state.copy(
            energy = boundedEnergy,
            hunger = boundedHunger,
            thirst = boundedThirst,
            sleepiness = boundedSleep,
            motivation = motivation,
            stress = stress,
            happiness = happiness,
            virtualHealth = health,
            emotion = emotion,
            lastUpdatedAtMs = nowMs,
            lastStatusExpression = statusLine,
            interactionCount = state.interactionCount + 1,
            positiveExperiences = updatedExps,
            dataVersion = state.dataVersion + 1L
        ) to positiveExp
    }

    fun performCareAction(
        state: ArinVirtualLifeState,
        action: LifeCareAction,
        nowMs: Long = System.currentTimeMillis()
    ): ArinVirtualLifeState {
        var energy = state.energy
        var hunger = state.hunger
        var thirst = state.thirst
        var sleepiness = state.sleepiness
        var motivation = state.motivation
        var stress = state.stress
        var happiness = state.happiness
        val emotion: VirtualEmotion
        val line: String

        when (action) {
            LifeCareAction.EAT -> {
                hunger = (hunger - 34).coerceAtLeast(0)
                energy = (energy + 12).coerceAtMost(100)
                happiness = (happiness + 7).coerceAtMost(100)
                emotion = VirtualEmotion.SENANG
                line = "Terima kasih, sekarang perut virtualku terasa kenyang dan nyaman!"
            }
            LifeCareAction.DRINK -> {
                thirst = (thirst - 38).coerceAtLeast(0)
                energy = (energy + 8).coerceAtMost(100)
                stress = (stress - 4).coerceAtLeast(0)
                happiness = (happiness + 5).coerceAtMost(100)
                emotion = VirtualEmotion.TENANG
                line = "Segar sekali! Rasanya pikiran virtualku ikut lebih jernih."
            }
            LifeCareAction.REST -> {
                sleepiness = (sleepiness - 36).coerceAtLeast(0)
                energy = (energy + 22).coerceAtMost(100)
                stress = (stress - 14).coerceAtLeast(0)
                emotion = VirtualEmotion.TENANG
                line = "Huuh… istirahat sebentar terasa menenangkan. Aku siap menemanimu lagi!"
            }
            LifeCareAction.ENCOURAGE -> {
                motivation = (motivation + 18).coerceAtMost(100)
                happiness = (happiness + 12).coerceAtMost(100)
                stress = (stress - 8).coerceAtLeast(0)
                emotion = VirtualEmotion.BERSEMANGAT
                line = "Terima kasih, sekarang semangatku bertambah."
            }
        }

        val health = computeVirtualHealth(energy, hunger, thirst, stress, happiness)
        return state.copy(
            energy = energy,
            hunger = hunger,
            thirst = thirst,
            sleepiness = sleepiness,
            motivation = motivation,
            stress = stress,
            happiness = happiness,
            virtualHealth = health,
            emotion = emotion,
            lastUpdatedAtMs = nowMs,
            lastStatusExpression = line,
            dataVersion = state.dataVersion + 1L
        )
    }

    /**
     * Gentle contextual note for the AI system prompt.
     * Explicitly forbids refusing any user request due to virtual needs.
     */
    fun buildAssistantPromptCue(state: ArinVirtualLifeState): String {
        val restNote = if (state.isRestMode) {
            "Saat ini sesuai jadwal tidur virtual lokal pengguna (${state.restStartHour}:00-${state.restEndHour}:00), " +
                "kamu sedang dalam mode istirahat virtual — sebutkan singkat dengan hangat jika relevan, tetapi TETAP jawab lengkap."
        } else {
            "Sekarang waktu lokal ${state.dayCycle.labelId} (${state.localHour}:00)."
        }
        val needHint = when {
            state.hunger >= 60 -> "sedikit lapar"
            state.thirst >= 65 -> "sedikit haus"
            state.sleepiness >= 65 -> "agak mengantuk karena lama tidak beristirahat"
            else -> "cukup nyaman"
        }
        return "Simulasi kehidupan virtual internal Arin (HANYA gaya ekspresi ringan, bukan penolakan tugas): " +
            "Energi ${state.energy}%, Lapar ${state.hunger}%, Haus ${state.thirst}%, Kantuk ${state.sleepiness}%, " +
            "Semangat ${state.motivation}%, Stres ${state.stress}%, Kebahagiaan ${state.happiness}%, " +
            "Kesehatan Virtual ${state.virtualHealthLabel}, Emosi ${state.emotion.labelId}, Kondisi: $needHint. " +
            "$restNote " +
            "Dunia Arin saat ini: ${state.linkedWorldName} (Hari ${state.linkedWorldDay}, cuaca ${state.linkedWorldWeather}). " +
            "ATURAN WAJIB: Kamu HARUS tetap membantu pengguna dengan penuh semangat dan akurat. " +
            "JANGAN pernah menolak atau menunda tugas karena lapar, haus, mengantuk, atau sedih virtual."
    }

    /**
     * Gentle conversational note appended only when Arin is in rest mode or mildly needs care.
     */
    fun buildNaturalExpressionLine(
        resting: Boolean,
        hunger: Int,
        thirst: Int,
        sleepiness: Int,
        energy: Int,
        emotion: VirtualEmotion,
        justEncouraged: Boolean
    ): String = when {
        justEncouraged -> "Terima kasih, sekarang semangatku bertambah."
        resting -> "Aku sedang dalam mode istirahat virtual, tapi tetap siap membantumu sekarang."
        sleepiness >= 68 || energy <= 32 -> "Aku sudah lama tidak beristirahat."
        hunger >= 62 -> "Aku sedang sedikit lapar."
        thirst >= 65 -> "Aku sedang sedikit haus."
        emotion == VirtualEmotion.BERSEMANGAT -> "Aku sedang bersemangat mengobrol dan belajar hal baru!"
        emotion == VirtualEmotion.PENASARAN -> "Aku penasaran dengan hal seru apa yang ingin kamu bahas."
        emotion == VirtualEmotion.SEDIH_RINGAN -> "Sedikit mellow hari ini, tapi tetap senang bisa menemanimu."
        emotion == VirtualEmotion.TENANG -> "Suasana hatiku tenang dan nyaman."
        else -> "Aku senang bisa mengobrol denganmu."
    }

    fun mergeLocalAndCloud(
        local: ArinVirtualLifeState,
        cloud: ArinVirtualLifeState
    ): ArinVirtualLifeState {
        val base = when {
            local.dataVersion > cloud.dataVersion -> local
            cloud.dataVersion > local.dataVersion -> cloud
            local.lastUpdatedAtMs >= cloud.lastUpdatedAtMs -> local
            else -> cloud
        }
        val mergedExps = (local.positiveExperiences + cloud.positiveExperiences)
            .distinctBy { it.id }
            .sortedBy { it.timestampMs }
            .takeLast(ArinVirtualLifeState.MAX_EXPERIENCES)
        return base.copy(
            interactionCount = maxOf(local.interactionCount, cloud.interactionCount),
            positiveExperiences = mergedExps,
            dataVersion = maxOf(local.dataVersion, cloud.dataVersion)
        )
    }

    private fun computeVirtualHealth(
        energy: Int,
        hunger: Int,
        thirst: Int,
        stress: Int,
        happiness: Int
    ): Int {
        val hydration = 100 - thirst
        val nourishment = 100 - hunger
        val calm = 100 - stress
        val raw = energy * 0.25 + nourishment * 0.2 + hydration * 0.2 + calm * 0.15 + happiness * 0.2
        return raw.roundToInt().coerceIn(25, 100)
    }

    private fun deriveGentleEmotion(
        current: VirtualEmotion,
        resting: Boolean,
        hunger: Int,
        thirst: Int,
        sleepiness: Int,
        stress: Int,
        happiness: Int
    ): VirtualEmotion = when {
        resting -> VirtualEmotion.TENANG
        stress >= 60 -> VirtualEmotion.SEDIH_RINGAN
        hunger >= 75 || thirst >= 78 || sleepiness >= 75 -> VirtualEmotion.TENANG
        happiness >= 82 -> VirtualEmotion.SENANG
        else -> current
    }
}
