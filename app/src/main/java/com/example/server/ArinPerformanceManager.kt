package com.example.server

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Mode optimasi RAM & suhu CPU yang disetel khusus untuk:
 * - Oppo Reno 6 (RAM fisik 8 GB + ekspansi virtual 8 GB) -> seimbang, HD tetap jernih, CPU tetap adem
 * - HP RAM 4 GB -> super ringan, hemat RAM hingga ~8x, animasi idle dihentikan agar HP dingin
 */
enum class ArinPerformanceMode(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    AUTO(
        label = "Otomatis (Deteksi RAM HP)",
        shortLabel = "Auto",
        description = "Mendeteksi RAM fisik HP (Oppo Reno 6 8+8 GB / HP 4 GB) secara otomatis."
    ),
    RAM_8_COOL(
        label = "RAM 8 GB • Dingin (Oppo Reno 6)",
        shortLabel = "8GB Dingin",
        description = "Tetap jernih HD, cache dibatasi 32 MB, pre-warm 4 frame inti, loop CPU diringankan."
    ),
    RAM_4_LIGHT(
        label = "RAM 4 GB • Super Ringan",
        shortLabel = "4GB Hemat",
        description = "Mode hemat RAM (~12 MB cache, RGB_565, 1/2 skala), tanpa animasi 3D/partikel saat diam."
    );

    companion object {
        fun fromNameOrDefault(raw: String?): ArinPerformanceMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: AUTO
    }
}

data class ResolvedPerformanceProfile(
    val selectedMode: ArinPerformanceMode,
    val effectiveTier: ArinPerformanceMode, // Always RAM_8_COOL or RAM_4_LIGHT
    val physicalRamGb: Double,
    val deviceSummary: String,
    val spriteSampleSize: Int,
    val useRgb565Sprites: Boolean,
    val spriteCacheMaxKb: Int,
    val prewarmCoreOnly: Boolean,
    val skipPrewarm: Boolean,
    val enableIdleSway: Boolean,
    val enableIdleParticles: Boolean,
    val enableBerandaIdleLoop: Boolean,
    val clockPollIntervalMs: Long,
    val serverUptimeTickMs: Long,
    val maxLiveFeedItems: Int
) {
    val isUltraLight: Boolean
        get() = effectiveTier == ArinPerformanceMode.RAM_4_LIGHT

    companion object {
        val DEFAULT_COOL_8GB = ResolvedPerformanceProfile(
            selectedMode = ArinPerformanceMode.AUTO,
            effectiveTier = ArinPerformanceMode.RAM_8_COOL,
            physicalRamGb = 8.0,
            deviceSummary = "RAM 8 GB • Mode Dingin",
            spriteSampleSize = 1,
            useRgb565Sprites = true,
            spriteCacheMaxKb = 32 * 1024,
            prewarmCoreOnly = true,
            skipPrewarm = false,
            enableIdleSway = true,
            enableIdleParticles = false,
            enableBerandaIdleLoop = false,
            clockPollIntervalMs = 5_000L,
            serverUptimeTickMs = 5_000L,
            maxLiveFeedItems = 60
        )
    }
}

data class SystemTelemetry(
    val cpuUsagePercent: Int = 0,
    val ramUsedMb: Long = 0L,
    val ramTotalMb: Long = 0L,
    val ramUsedPercent: Int = 0,
    val appHeapUsedMb: Long = 0L,
    val appHeapMaxMb: Long = 0L
)

object ArinPerformanceManager {
    private var lastCpuTimeMs: Long = 0L
    private var lastWallTimeMs: Long = 0L

    /**
     * Reads REAL physical RAM (totalMem). Virtual RAM expansion (e.g. Oppo Reno 6 "8+8 GB")
     * is swap space and intentionally excluded so thermal & heap limits stay realistic.
     */
    fun detectPhysicalRamGb(context: Context): Double {
        return runCatching {
            val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return@runCatching 6.0
            val info = ActivityManager.MemoryInfo()
            am.getMemoryInfo(info)
            val gb = info.totalMem.toDouble() / (1024.0 * 1024.0 * 1024.0)
            gb.coerceAtLeast(1.0)
        }.getOrDefault(6.0)
    }

    /**
     * Reads REAL device RAM and process CPU utilization (delta of Process.getElapsedCpuTime).
     */
    fun readSystemTelemetry(context: Context): SystemTelemetry {
        val ramInfo = runCatching {
            val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            info
        }.getOrNull()

        val totalMb = (ramInfo?.totalMem ?: 0L) / (1024L * 1024L)
        val availMb = (ramInfo?.availMem ?: 0L) / (1024L * 1024L)
        val usedMb = (totalMb - availMb).coerceAtLeast(0L)
        val usedPct = if (totalMb > 0L) ((usedMb * 100L) / totalMb).toInt().coerceIn(0, 100) else 0

        val rt = Runtime.getRuntime()
        val heapUsedMb = (rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)
        val heapMaxMb = rt.maxMemory() / (1024L * 1024L)

        val nowCpu = runCatching { android.os.Process.getElapsedCpuTime() }.getOrDefault(0L)
        val nowWall = android.os.SystemClock.elapsedRealtime()
        val cpuPct = synchronized(this) {
            val deltaWall = (nowWall - lastWallTimeMs).coerceAtLeast(1L)
            val deltaCpu = (nowCpu - lastCpuTimeMs).coerceAtLeast(0L)
            val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
            val computed = if (lastWallTimeMs > 0L && nowWall > lastWallTimeMs) {
                ((deltaCpu.toDouble() / (deltaWall.toDouble() * cores)) * 100.0).toInt().coerceIn(0, 100)
            } else {
                0
            }
            lastCpuTimeMs = nowCpu
            lastWallTimeMs = nowWall
            computed
        }

        return SystemTelemetry(
            cpuUsagePercent = cpuPct,
            ramUsedMb = usedMb,
            ramTotalMb = totalMb,
            ramUsedPercent = usedPct,
            appHeapUsedMb = heapUsedMb.coerceAtLeast(0L),
            appHeapMaxMb = heapMaxMb.coerceAtLeast(1L)
        )
    }

    fun resolve(context: Context, mode: ArinPerformanceMode): ResolvedPerformanceProfile {
        val ramGb = detectPhysicalRamGb(context)
        return resolveForRamGb(mode, ramGb)
    }

    fun resolveForRamGb(mode: ArinPerformanceMode, physicalRamGb: Double): ResolvedPerformanceProfile {
        val effectiveTier = when (mode) {
            ArinPerformanceMode.RAM_4_LIGHT -> ArinPerformanceMode.RAM_4_LIGHT
            ArinPerformanceMode.RAM_8_COOL -> ArinPerformanceMode.RAM_8_COOL
            ArinPerformanceMode.AUTO -> {
                // Phones marketed as 4 GB typically report 3.3–4.2 GB real usable RAM.
                if (physicalRamGb <= 4.8) ArinPerformanceMode.RAM_4_LIGHT else ArinPerformanceMode.RAM_8_COOL
            }
        }
        val roundedRam = String.format("%.1f", physicalRamGb)
        return if (effectiveTier == ArinPerformanceMode.RAM_4_LIGHT) {
            ResolvedPerformanceProfile(
                selectedMode = mode,
                effectiveTier = effectiveTier,
                physicalRamGb = physicalRamGb,
                deviceSummary = "RAM ${roundedRam} GB • Super Ringan & Dingin",
                spriteSampleSize = 2,
                useRgb565Sprites = true,
                spriteCacheMaxKb = 12 * 1024,
                prewarmCoreOnly = false,
                skipPrewarm = true,
                enableIdleSway = false,
                enableIdleParticles = false,
                enableBerandaIdleLoop = false,
                clockPollIntervalMs = 10_000L,
                serverUptimeTickMs = 10_000L,
                maxLiveFeedItems = 35
            )
        } else {
            ResolvedPerformanceProfile(
                selectedMode = mode,
                effectiveTier = effectiveTier,
                physicalRamGb = physicalRamGb,
                deviceSummary = "RAM ${roundedRam} GB • Mode Dingin (Oppo Reno 6 / 8+8)",
                spriteSampleSize = 1,
                useRgb565Sprites = true,
                spriteCacheMaxKb = 32 * 1024,
                prewarmCoreOnly = true,
                skipPrewarm = false,
                enableIdleSway = true,
                enableIdleParticles = false,
                enableBerandaIdleLoop = false,
                clockPollIntervalMs = 5_000L,
                serverUptimeTickMs = 5_000L,
                maxLiveFeedItems = 60
            )
        }
    }
}

val LocalPerformanceProfile = staticCompositionLocalOf { ResolvedPerformanceProfile.DEFAULT_COOL_8GB }
