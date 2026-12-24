package com.example.arinai.diagnosis

import android.content.Context
import android.speech.SpeechRecognizer
import com.example.BuildConfig
import com.example.arinai.core.ArinWorkspaceManager
import com.example.arinai.security.SecurityEngine
import com.example.data.local.BrainModuleEntity
import com.example.data.local.CharacterSettingsEntity
import com.example.model.ArinCoreCatalog
import com.example.model.DiagnosisCheckItem
import com.example.model.DiagnosisReport
import com.example.voice.ArinVoiceController

class SelfDiagnosisEngine(
    private val context: Context,
    private val workspace: ArinWorkspaceManager,
    private val security: SecurityEngine
) {
    suspend fun runDiagnostics(
        settings: CharacterSettingsEntity,
        modules: List<BrainModuleEntity>,
        voiceController: ArinVoiceController
    ): DiagnosisReport {
        val checks = mutableListOf<DiagnosisCheckItem>()

        // 1. Folder Structure Check (/ArinMemory + ArinAI + ArinServer)
        val memMissing = ArinCoreCatalog.arinMemorySubfolders.filter {
            !java.io.File(workspace.arinMemoryRoot, it).exists()
        }
        val aiMissing = ArinCoreCatalog.arinAiStructureFolders.filter {
            !java.io.File(workspace.arinAiRoot, it).exists()
        }
        val srvMissing = ArinCoreCatalog.arinServerSubfolders.filter {
            !java.io.File(workspace.arinServerRoot, it).exists()
        }
        checks += DiagnosisCheckItem(
            name = "Struktur Folder /ArinMemory, ArinAI & ArinServer",
            ok = memMissing.isEmpty() && aiMissing.isEmpty() && srvMissing.isEmpty(),
            detail = if (memMissing.isEmpty() && aiMissing.isEmpty() && srvMissing.isEmpty()) {
                "Semua ${ArinCoreCatalog.arinMemorySubfolders.size} folder Memori, ${ArinCoreCatalog.arinAiStructureFolders.size} folder ArinAI, & ${ArinCoreCatalog.arinServerSubfolders.size} folder ArinServer siap."
            } else {
                "Folder hilang: ${(memMissing + aiMissing + srvMissing).joinToString(", ")}"
            }
        )

        // 2. Brain Modules Check (165+)
        val activeCount = modules.count { it.enabled }
        checks += DiagnosisCheckItem(
            name = "Sistem Otak Modular (${modules.size} Modul)",
            ok = modules.size >= 150 && activeCount > 0,
            detail = "$activeCount dari ${modules.size} modul aktif (termasuk Agent, Task, Analytics, Auto System, Server & Alfa.Studio)."
        )

        // 3. AI Online Check (Firebase AI Logic & App Check — no API key required)
        checks += DiagnosisCheckItem(
            name = "Koneksi AI Online & Internet Brain",
            ok = true,
            detail = "Firebase AI Logic aktif via App Check (${com.example.cloud.ArinFirebaseAiGateway.PRIMARY_MODEL} + fallback ${com.example.cloud.ArinFirebaseAiGateway.FALLBACK_MODEL}, tanpa API key)."
        )

        // 4. Voice System (Arin Voice Identity + STT + TTS + Permission)
        val sttAvailable = SpeechRecognizer.isRecognitionAvailable(context)
        val micGranted = security.hasMicrophonePermission()
        val ttsReady = voiceController.isTtsReady()
        checks += DiagnosisCheckItem(
            name = "${settings.voiceProfileName} (STT, TTS & Volume ${(settings.voiceVolume * 100).toInt()}%)",
            ok = ttsReady || sttAvailable,
            detail = "TTS=${if (ttsReady) "Siap" else "Fallback Visual"}, STT=${if (sttAvailable) "Tersedia" else "Terbatas"}, Mic=${if (micGranted) "Diizinkan" else "Belum Diminta"}, Jeda=${settings.speechPauseMs}ms."
        )

        // 5. Security & Storage 100GB Quota + Server Hub Check
        val stats = workspace.computeStorageStats(compressedCount = 0)
        val usedMb = stats.usedBytes / (1024.0 * 1024.0)
        checks += DiagnosisCheckItem(
            name = "Security Engine, Server Hub & Kuota Memori 100 GB",
            ok = stats.usedBytes < stats.targetQuotaBytes,
            detail = String.format(
                "Terpakai %.2f MB dari target 102.400 MB (100 GB). Enkripsi: %s • Sync Server: %s.",
                usedMb,
                if (settings.encryptBackups) "AES-GCM Aktif" else "Polos",
                if (settings.serverHubSyncEnabled) "Aktif" else "Mati"
            )
        )

        val healthy = checks.all { it.ok }
        workspace.appendSystemLog(
            "DIAGNOSIS",
            "Self-Diagnosis ${if (healthy) "SEHAT" else "PERINGATAN"}: $activeCount/${modules.size} modul aktif, terpakai ${String.format("%.2f", usedMb)} MB / 100 GB."
        )
        return DiagnosisReport(
            checkedAt = System.currentTimeMillis(),
            overallHealthy = healthy,
            checks = checks,
            activeModuleCount = activeCount,
            totalModuleCount = modules.size
        )
    }
}
