package com.example.life

import com.example.model.ArinExpression
import org.json.JSONArray
import org.json.JSONObject

/**
 * Virtual emotion spectrum for AI Arin. Strictly cosmetic/conversational
 * and never prevents Arin from helping the user.
 */
enum class VirtualEmotion(
    val labelId: String,
    val emoji: String,
    val avatarExpression: ArinExpression,
    val voiceRateFactor: Float,
    val voicePitchFactor: Float
) {
    SENANG("Senang", "😊", ArinExpression.SENANG, 1.02f, 1.03f),
    TENANG("Tenang", "😌", ArinExpression.PERCAYA_DIRI, 0.96f, 0.99f),
    PENASARAN("Penasaran", "🤔", ArinExpression.BERPIKIR, 1.00f, 1.02f),
    SEDIH_RINGAN("Sedih Ringan", "🥺", ArinExpression.SEDIH, 0.94f, 0.97f),
    TERKEJUT("Terkejut", "😲", ArinExpression.KAGET, 1.06f, 1.07f),
    BERSEMANGAT("Bersemangat", "🤩", ArinExpression.KAGUM, 1.05f, 1.06f),
    BINGUNG("Bingung", "😕", ArinExpression.SALTING, 0.97f, 1.01f);

    companion object {
        fun fromName(raw: String): VirtualEmotion =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SENANG
    }
}

enum class LocalDayCycle(val labelId: String) {
    PAGI("Pagi"),
    SIANG("Siang"),
    SORE("Sore"),
    MALAM("Malam");

    companion object {
        fun fromHour(hour: Int): LocalDayCycle = when (hour.mod(24)) {
            in 5..10 -> PAGI
            in 11..14 -> SIANG
            in 15..17 -> SORE
            else -> MALAM
        }
    }
}

enum class LifeCareAction(val labelId: String, val emoji: String) {
    EAT("Makan Virtual", "🍱"),
    DRINK("Minum Virtual", "💧"),
    REST("Istirahat Sejenak", "😴"),
    ENCOURAGE("Beri Semangat", "✨")
}

data class PositiveExperience(
    val id: String,
    val summary: String,
    val emotion: VirtualEmotion,
    val timestampMs: Long
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("summary", summary.take(180))
        put("emotion", emotion.name)
        put("timestampMs", timestampMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): PositiveExperience = PositiveExperience(
            id = obj.optString("id").ifBlank { "exp_${obj.optLong("timestampMs", 0L)}" },
            summary = obj.optString("summary", "Obrolan menyenangkan bersama pengguna."),
            emotion = VirtualEmotion.fromName(obj.optString("emotion")),
            timestampMs = obj.optLong("timestampMs", System.currentTimeMillis())
        )
    }
}

data class ArinVirtualLifeState(
    val ownerUid: String,
    val energy: Int = 84,
    val hunger: Int = 22,       // 0 = kenyang, 100 = sangat lapar
    val thirst: Int = 18,       // 0 = segar, 100 = sangat haus
    val sleepiness: Int = 26,   // 0 = segar, 100 = sangat mengantuk
    val motivation: Int = 82,   // Semangat (0..100)
    val stress: Int = 14,       // Tingkat stres (0..100)
    val happiness: Int = 84,    // Kebahagiaan (0..100)
    val virtualHealth: Int = 92,// Kesehatan virtual (0..100)
    val emotion: VirtualEmotion = VirtualEmotion.SENANG,
    val isRestMode: Boolean = false,
    val restStartHour: Int = 22,
    val restEndHour: Int = 6,
    val localHour: Int = 12,
    val lastUpdatedAtMs: Long = System.currentTimeMillis(),
    val lastStatusExpression: String = "Aku senang bisa mengobrol denganmu.",
    val interactionCount: Int = 0,
    val positiveExperiences: List<PositiveExperience> = emptyList(),
    val linkedWorldName: String = "Lembah Arin",
    val linkedWorldDay: Int = 1,
    val linkedWorldWeather: String = "Cerah",
    val dataVersion: Long = 1L
) {
    val dayCycle: LocalDayCycle
        get() = LocalDayCycle.fromHour(localHour)

    val moodLabel: String
        get() = emotion.labelId

    val virtualHealthLabel: String
        get() = when {
            virtualHealth >= 80 -> "Baik"
            virtualHealth >= 55 -> "Cukup"
            else -> "Perlu Istirahat"
        }

    /** Normalized 0.35..1.0 factor used to gently modulate avatar sway & brightness. */
    val avatarVitality: Float
        get() = ((energy * 0.5f + happiness * 0.3f + (100 - sleepiness) * 0.2f) / 100f)
            .coerceIn(0.35f, 1.0f)

    fun toJsonString(): String = toJson().toString()

    fun toJson(): JSONObject = JSONObject().apply {
        put("ownerUid", ownerUid)
        put("energy", energy.coerceIn(0, 100))
        put("hunger", hunger.coerceIn(0, 100))
        put("thirst", thirst.coerceIn(0, 100))
        put("sleepiness", sleepiness.coerceIn(0, 100))
        put("motivation", motivation.coerceIn(0, 100))
        put("stress", stress.coerceIn(0, 100))
        put("happiness", happiness.coerceIn(0, 100))
        put("virtualHealth", virtualHealth.coerceIn(0, 100))
        put("emotion", emotion.name)
        put("isRestMode", isRestMode)
        put("restStartHour", restStartHour.mod(24))
        put("restEndHour", restEndHour.mod(24))
        put("localHour", localHour.mod(24))
        put("lastUpdatedAtMs", lastUpdatedAtMs)
        put("lastStatusExpression", lastStatusExpression.take(220))
        put("interactionCount", interactionCount.coerceAtLeast(0))
        put("positiveExperiences", JSONArray(positiveExperiences.takeLast(MAX_EXPERIENCES).map { it.toJson() }))
        put("linkedWorldName", linkedWorldName.take(64))
        put("linkedWorldDay", linkedWorldDay.coerceAtLeast(1))
        put("linkedWorldWeather", linkedWorldWeather.take(32))
        put("dataVersion", dataVersion.coerceAtLeast(1L))
    }

    companion object {
        const val MAX_EXPERIENCES = 24
        const val SCHEMA_VERSION = 1

        fun fromJsonString(raw: String, fallbackUid: String): ArinVirtualLifeState? =
            runCatching { fromJson(JSONObject(raw), fallbackUid) }.getOrNull()

        fun fromJson(obj: JSONObject, fallbackUid: String): ArinVirtualLifeState {
            val expArr = obj.optJSONArray("positiveExperiences")
            val exps = buildList {
                if (expArr != null) {
                    for (i in 0 until expArr.length()) {
                        expArr.optJSONObject(i)?.let { add(PositiveExperience.fromJson(it)) }
                    }
                }
            }
            return ArinVirtualLifeState(
                ownerUid = obj.optString("ownerUid").ifBlank { fallbackUid },
                energy = obj.optInt("energy", 84).coerceIn(0, 100),
                hunger = obj.optInt("hunger", 22).coerceIn(0, 100),
                thirst = obj.optInt("thirst", 18).coerceIn(0, 100),
                sleepiness = obj.optInt("sleepiness", 26).coerceIn(0, 100),
                motivation = obj.optInt("motivation", 82).coerceIn(0, 100),
                stress = obj.optInt("stress", 14).coerceIn(0, 100),
                happiness = obj.optInt("happiness", 84).coerceIn(0, 100),
                virtualHealth = obj.optInt("virtualHealth", 92).coerceIn(0, 100),
                emotion = VirtualEmotion.fromName(obj.optString("emotion")),
                isRestMode = obj.optBoolean("isRestMode", false),
                restStartHour = obj.optInt("restStartHour", 22).mod(24),
                restEndHour = obj.optInt("restEndHour", 6).mod(24),
                localHour = obj.optInt("localHour", 12).mod(24),
                lastUpdatedAtMs = obj.optLong("lastUpdatedAtMs", System.currentTimeMillis()),
                lastStatusExpression = obj.optString("lastStatusExpression", "Aku senang bisa mengobrol denganmu."),
                interactionCount = obj.optInt("interactionCount", 0).coerceAtLeast(0),
                positiveExperiences = exps.takeLast(MAX_EXPERIENCES),
                linkedWorldName = obj.optString("linkedWorldName", "Lembah Arin"),
                linkedWorldDay = obj.optInt("linkedWorldDay", 1).coerceAtLeast(1),
                linkedWorldWeather = obj.optString("linkedWorldWeather", "Cerah"),
                dataVersion = obj.optLong("dataVersion", 1L).coerceAtLeast(1L)
            )
        }
    }
}
