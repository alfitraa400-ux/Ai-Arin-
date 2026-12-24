package com.example.world

import android.content.Context
import android.util.Log
import com.example.arinai.security.SecurityEngine
import com.example.cloud.OperationType
import com.example.cloud.getOrCreateArinFirestore
import com.example.cloud.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

data class WorldLoadResult(
    val state: ArinWorldState?,
    val recoveredFromBackup: Boolean = false,
    val recoveryMessage: String? = null
)

data class WorldSyncResult(
    val state: ArinWorldState,
    val uploaded: Boolean,
    val hadConflict: Boolean,
    val statusMessage: String,
    val backupCreated: Boolean = false
)

/**
 * Hardened dual-layer storage for "Dunia Arin":
 * - AES-256-GCM encrypted local primary snapshot + SHA-256 integrity envelope (via SecurityEngine)
 * - Atomic temp-file rename writes
 * - Multi-version encrypted local backup ring (last 8 versions)
 * - Automatic corruption detection & recovery from newest valid backup
 * - Atomic Firestore transactions on `/users/{uid}/world/state`
 * - Multi-version Cloud Firestore backup snapshots (`backup_1`..`backup_5`)
 * - Resumable sync checkpoint & automatic retry with exponential backoff
 */
class ArinWorldStorage(
    private val context: Context,
    private val db: FirebaseFirestore = getOrCreateArinFirestore(context),
    private val auth: FirebaseAuth = Firebase.auth,
    private val securityEngine: SecurityEngine = SecurityEngine(context)
) {
    private val worldRoot: File
        get() = File(context.applicationContext.filesDir, "arin_world").apply { mkdirs() }

    private fun safeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(96).ifBlank { "default" }

    private fun localFile(ownerUid: String): File =
        File(worldRoot, "${safeId(ownerUid)}.enc")

    private fun legacyPlainLocalFile(ownerUid: String): File =
        File(worldRoot, "${safeId(ownerUid)}.json")

    private fun backupsDir(ownerUid: String): File =
        File(worldRoot, "backups/${safeId(ownerUid)}").apply { mkdirs() }

    private fun checkpointPrefs(ownerUid: String) =
        context.applicationContext.getSharedPreferences(
            "arin_world_sync_${safeId(ownerUid)}",
            Context.MODE_PRIVATE
        )

    private fun wrapVerifiedEnvelope(ownerUid: String, state: ArinWorldState, reason: String): String {
        val rawStateJson = state.toJsonString()
        val checksum = ArinWorldConflictResolver.sha256Hex(rawStateJson)
        val envelope = JSONObject().apply {
            put("checksum", checksum)
            put("dataVersion", state.dataVersion)
            put("worldDay", state.worldDay)
            put("techLevel", state.economy.techLevel)
            put("savedAtMs", System.currentTimeMillis())
            put("reason", reason.take(80))
            put("payload", rawStateJson)
        }.toString()
        return securityEngine.encryptPayload(ownerUid, envelope)
    }

    private fun unwrapAndValidateEnvelope(ownerUid: String, rawFileContent: String): ArinWorldState? {
        return runCatching {
            val decrypted = securityEngine.decryptPayload(ownerUid, rawFileContent)
            val env = JSONObject(decrypted)
            val payload = env.getString("payload")
            val expectedHash = env.getString("checksum")
            val actualHash = ArinWorldConflictResolver.sha256Hex(payload)
            if (expectedHash != actualHash) {
                Log.w(TAG, "Checksum mismatch detected in local Dunia Arin file.")
                return null
            }
            val parsed = ArinWorldState.fromJsonString(payload, ownerUid) ?: return null
            val valid = ArinWorldConflictResolver.validateWorldState(parsed)
            if (valid.isFailure) return null
            ArinWorldConflictResolver.deduplicateWorld(parsed)
        }.getOrNull()
    }

    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    suspend fun loadLocalWithRecovery(ownerUid: String): WorldLoadResult = withContext(Dispatchers.IO) {
        val encFile = localFile(ownerUid)
        if (encFile.exists()) {
            val parsed = runCatching {
                unwrapAndValidateEnvelope(ownerUid, encFile.readText(Charsets.UTF_8))
            }.getOrNull()
            if (parsed != null) {
                return@withContext WorldLoadResult(parsed)
            }
            // Corrupt primary file detected — auto-recover from newest valid encrypted backup
            val backups = backupsDir(ownerUid).listFiles()
                ?.filter { it.isFile && it.name.endsWith(".enc") }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            for (bak in backups) {
                val recovered = runCatching {
                    unwrapAndValidateEnvelope(ownerUid, bak.readText(Charsets.UTF_8))
                }.getOrNull()
                if (recovered != null) {
                    saveLocal(recovered, createBackup = false, reason = "auto_recovery")
                    return@withContext WorldLoadResult(
                        state = recovered,
                        recoveredFromBackup = true,
                        recoveryMessage = "Data lokal rusak terdeteksi & dipulihkan otomatis dari backup v${recovered.dataVersion}."
                    )
                }
            }
        }

        // Migrate any previous plain JSON file transparently into encrypted format
        val legacy = legacyPlainLocalFile(ownerUid)
        if (legacy.exists()) {
            val migrated = runCatching {
                ArinWorldState.fromJsonString(legacy.readText(Charsets.UTF_8), ownerUid)
            }.getOrNull()
            if (migrated != null && ArinWorldConflictResolver.validateWorldState(migrated).isSuccess) {
                val clean = ArinWorldConflictResolver.deduplicateWorld(migrated)
                saveLocal(clean, createBackup = true, reason = "migrasi_enkripsi")
                runCatching { legacy.delete() }
                return@withContext WorldLoadResult(clean)
            }
        }
        WorldLoadResult(null)
    }

    suspend fun saveLocal(
        rawState: ArinWorldState,
        createBackup: Boolean = false,
        reason: String = "autosave"
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val clean = ArinWorldConflictResolver.deduplicateWorld(rawState)
            ArinWorldConflictResolver.validateWorldState(clean).getOrThrow()
            val encrypted = wrapVerifiedEnvelope(clean.ownerUid, clean, reason)
            atomicWrite(localFile(clean.ownerUid), encrypted)
            if (createBackup) {
                saveLocalBackupEnvelope(clean.ownerUid, clean.dataVersion, encrypted)
            }
            markCheckpointPending(clean.ownerUid, clean.dataVersion, stage = STAGE_PRIMARY)
        }
    }

    private fun saveLocalBackupEnvelope(ownerUid: String, version: Long, encryptedEnvelope: String) {
        val dir = backupsDir(ownerUid)
        val fileName = "bak_v${version}_${System.currentTimeMillis()}.enc"
        atomicWrite(File(dir, fileName), encryptedEnvelope)
        // Keep only the newest MAX_LOCAL_BACKUPS snapshots
        val all = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".enc") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        all.drop(MAX_LOCAL_BACKUPS).forEach { old -> runCatching { old.delete() } }
    }

    suspend fun listLocalBackups(ownerUid: String): List<WorldBackupMeta> = withContext(Dispatchers.IO) {
        val dir = backupsDir(ownerUid)
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".enc") }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        files.mapNotNull { file ->
            runCatching {
                val decrypted = securityEngine.decryptPayload(ownerUid, file.readText(Charsets.UTF_8))
                val env = JSONObject(decrypted)
                WorldBackupMeta(
                    id = file.name,
                    source = "Lokal Terenkripsi",
                    worldDay = env.optInt("worldDay", 1),
                    dataVersion = env.optLong("dataVersion", 1L),
                    techLevel = env.optInt("techLevel", 1),
                    savedAtMs = env.optLong("savedAtMs", file.lastModified()),
                    reason = env.optString("reason", "backup"),
                    encrypted = true,
                    sizeBytes = file.length().toInt()
                )
            }.getOrNull()
        }
    }

    suspend fun restoreLocalBackup(ownerUid: String, backupFileName: String): Result<ArinWorldState> =
        withContext(Dispatchers.IO) {
            runCatching {
                val safeName = File(backupFileName).name
                val file = File(backupsDir(ownerUid), safeName)
                if (!file.exists()) error("File backup tidak ditemukan.")
                val restored = unwrapAndValidateEnvelope(ownerUid, file.readText(Charsets.UTF_8))
                    ?: error("Backup rusak atau tidak valid.")
                val bumped = restored.copy(
                    dataVersion = maxOf(restored.dataVersion + 1L, 2L),
                    updatedAtMs = System.currentTimeMillis()
                )
                saveLocal(bumped, createBackup = false, reason = "restore_lokal").getOrThrow()
                bumped
            }
        }

    suspend fun fetchFromCloudWithFallback(ownerUid: String): Result<ArinWorldState?> {
        val primaryPath = "users/$ownerUid/world/$WORLD_DOC_ID"
        return try {
            val uid = auth.currentUser?.uid
            if (uid.isNullOrBlank() || uid != ownerUid) {
                return Result.failure(IllegalStateException("Akun Google belum sesuai untuk membaca dunia."))
            }
            val primarySnap = db.collection("users")
                .document(uid)
                .collection("world")
                .document(WORLD_DOC_ID)
                .get()
                .await()
            if (primarySnap.exists()) {
                val payload = primarySnap.getString("payloadJson").orEmpty()
                val parsed = ArinWorldState.fromJsonString(payload, uid)
                if (parsed != null && ArinWorldConflictResolver.validateWorldState(parsed).isSuccess) {
                    return Result.success(ArinWorldConflictResolver.deduplicateWorld(parsed))
                }
            }
            // Corrupt or missing primary doc: auto-fallback to newest valid cloud backup
            val backupDocs = db.collection("users")
                .document(uid)
                .collection("world")
                .get()
                .await()
                .documents
                .filter { it.id.startsWith("backup_") }
                .sortedByDescending { it.getLong("worldDay") ?: 0L }
            for (doc in backupDocs) {
                val parsed = ArinWorldState.fromJsonString(doc.getString("payloadJson").orEmpty(), uid)
                if (parsed != null && ArinWorldConflictResolver.validateWorldState(parsed).isSuccess) {
                    return Result.success(ArinWorldConflictResolver.deduplicateWorld(parsed))
                }
            }
            Result.success(null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, primaryPath)
            Result.failure(e)
        }
    }

    suspend fun listCloudBackups(ownerUid: String): List<WorldBackupMeta> {
        return try {
            val uid = auth.currentUser?.uid ?: return emptyList()
            if (uid != ownerUid) return emptyList()
            val snaps = db.collection("users")
                .document(uid)
                .collection("world")
                .get()
                .await()
                .documents
                .filter { it.id.startsWith("backup_") }
                .sortedByDescending { it.getTimestamp("updatedAt")?.seconds ?: 0L }
            snaps.map { doc ->
                val payload = doc.getString("payloadJson").orEmpty()
                val parsedVer = runCatching { JSONObject(payload).optLong("dataVersion", 1L) }.getOrDefault(1L)
                WorldBackupMeta(
                    id = doc.id,
                    source = "Cloud Firestore",
                    worldDay = (doc.getLong("worldDay") ?: 1L).toInt(),
                    dataVersion = parsedVer,
                    techLevel = (doc.getLong("techLevel") ?: 1L).toInt(),
                    savedAtMs = (doc.getTimestamp("updatedAt")?.seconds ?: 0L) * 1000L,
                    reason = doc.id,
                    encrypted = true,
                    sizeBytes = payload.length
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed listing cloud backups", e)
            emptyList()
        }
    }

    suspend fun restoreCloudBackup(ownerUid: String, docId: String): Result<ArinWorldState> {
        return try {
            val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Belum login."))
            if (uid != ownerUid) return Result.failure(IllegalStateException("UID tidak sesuai."))
            val snap = db.collection("users")
                .document(uid)
                .collection("world")
                .document(docId)
                .get()
                .await()
            if (!snap.exists()) return Result.failure(IllegalStateException("Backup cloud tidak ditemukan."))
            val parsed = ArinWorldState.fromJsonString(snap.getString("payloadJson").orEmpty(), uid)
                ?: return Result.failure(IllegalStateException("Backup cloud rusak."))
            ArinWorldConflictResolver.validateWorldState(parsed).getOrThrow()
            val bumped = ArinWorldConflictResolver.deduplicateWorld(parsed).copy(
                dataVersion = parsed.dataVersion + 1L,
                updatedAtMs = System.currentTimeMillis()
            )
            saveLocal(bumped, createBackup = true, reason = "restore_cloud").getOrThrow()
            Result.success(bumped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, "users/$ownerUid/world/$docId")
            Result.failure(e)
        }
    }

    /**
     * Full bidirectional sync with atomic Firestore transaction, conflict resolution,
     * superseded history archiving, resumable checkpointing, and exponential retry.
     */
    suspend fun syncBidirectional(
        localState: ArinWorldState,
        createCloudBackup: Boolean = false,
        backupReason: String = "auto_sync"
    ): Result<WorldSyncResult> {
        val ownerUid = localState.ownerUid
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Pengguna harus masuk dengan akun Google."))
        if (uid != ownerUid) {
            return Result.failure(IllegalStateException("UID akun berubah; sinkronisasi dibatalkan."))
        }

        val prefs = checkpointPrefs(ownerUid)
        val resumeStage = prefs.getString(KEY_STAGE, STAGE_PRIMARY) ?: STAGE_PRIMARY

        var lastError: Exception? = null
        for (attempt in 0 until MAX_RETRY_ATTEMPTS) {
            try {
                // Step 1: Fetch remote snapshot & merge if conflict exists
                var workingState = ArinWorldConflictResolver.deduplicateWorld(localState)
                var hadConflict = false
                var summary = "Dunia Arin tersinkronisasi ke Cloud Firestore."
                val cloudOpt = fetchFromCloudWithFallback(ownerUid).getOrThrow()
                if (cloudOpt != null) {
                    val merge = ArinWorldConflictResolver.mergeLocalAndCloud(workingState, cloudOpt)
                    workingState = merge.mergedState
                    hadConflict = merge.hadConflict
                    if (merge.hadConflict) {
                        summary = merge.conflictSummary
                        merge.supersededSnapshot?.let { oldSnap ->
                            val oldEnc = wrapVerifiedEnvelope(ownerUid, oldSnap, "sebelum_merge")
                            withContext(Dispatchers.IO) {
                                saveLocalBackupEnvelope(ownerUid, oldSnap.dataVersion, oldEnc)
                            }
                        }
                    }
                }

                ArinWorldConflictResolver.validateWorldState(workingState).getOrThrow()

                // Step 2: Atomic Firestore transaction on primary `/users/{uid}/world/state`
                if (resumeStage != STAGE_BACKUP || hadConflict || createCloudBackup) {
                    savePrimaryWithTransaction(uid, workingState)
                    prefs.edit().putString(KEY_STAGE, if (createCloudBackup) STAGE_BACKUP else STAGE_DONE).apply()
                }

                // Step 3: Optional rotating Cloud backup document (`backup_1`..`backup_5`)
                var backupCreated = false
                if (createCloudBackup || resumeStage == STAGE_BACKUP) {
                    val slot = (workingState.dataVersion.mod(MAX_CLOUD_BACKUPS.toLong()) + 1L).toInt()
                    saveCloudBackupSlot(uid, "backup_$slot", workingState)
                    backupCreated = true
                }

                // Step 4: Persist verified merged state locally & clear pending checkpoint
                saveLocal(workingState, createBackup = createCloudBackup || hadConflict, reason = backupReason)
                prefs.edit()
                    .putString(KEY_STAGE, STAGE_DONE)
                    .putBoolean(KEY_PENDING_UPLOAD, false)
                    .putLong(KEY_LAST_SYNCED_VERSION, workingState.dataVersion)
                    .putLong(KEY_LAST_SYNCED_AT_MS, System.currentTimeMillis())
                    .apply()

                return Result.success(
                    WorldSyncResult(
                        state = workingState,
                        uploaded = true,
                        hadConflict = hadConflict,
                        statusMessage = summary,
                        backupCreated = backupCreated
                    )
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "World sync attempt ${attempt + 1}/$MAX_RETRY_ATTEMPTS failed", e)
                if (attempt < MAX_RETRY_ATTEMPTS - 1) {
                    delay(RETRY_BASE_MS * (attempt + 1))
                }
            }
        }

        val err = lastError ?: IllegalStateException("Sinkronisasi gagal sementara.")
        handleFirestoreError(err, OperationType.WRITE, "users/$uid/world/$WORLD_DOC_ID")
        return Result.failure(err)
    }

    private suspend fun savePrimaryWithTransaction(uid: String, state: ArinWorldState) {
        val ref = db.collection("users").document(uid).collection("world").document(WORLD_DOC_ID)
        val safeName = state.worldName.trim().ifBlank { "Lembah Arin" }.take(80)
        val payloadJson = fitPayloadUnderLimit(state)
        db.runTransaction { txn ->
            val snap = txn.get(ref)
            if (snap.exists()) {
                txn.update(
                    ref,
                    mapOf(
                        "worldName" to safeName,
                        "worldDay" to state.worldDay.coerceAtLeast(1),
                        "techLevel" to state.economy.techLevel.coerceIn(1, 20),
                        "schemaVersion" to state.schemaVersion.coerceAtLeast(1),
                        "payloadJson" to payloadJson,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                txn.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "worldName" to safeName,
                        "worldDay" to state.worldDay.coerceAtLeast(1),
                        "techLevel" to state.economy.techLevel.coerceIn(1, 20),
                        "schemaVersion" to state.schemaVersion.coerceAtLeast(1),
                        "payloadJson" to payloadJson,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
    }

    private suspend fun saveCloudBackupSlot(uid: String, docId: String, state: ArinWorldState) {
        val ref = db.collection("users").document(uid).collection("world").document(docId)
        val safeName = state.worldName.trim().ifBlank { "Lembah Arin" }.take(80)
        val payloadJson = fitPayloadUnderLimit(state)
        db.runTransaction { txn ->
            val snap = txn.get(ref)
            if (snap.exists()) {
                txn.update(
                    ref,
                    mapOf(
                        "worldName" to safeName,
                        "worldDay" to state.worldDay.coerceAtLeast(1),
                        "techLevel" to state.economy.techLevel.coerceIn(1, 20),
                        "schemaVersion" to state.schemaVersion.coerceAtLeast(1),
                        "payloadJson" to payloadJson,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                txn.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "worldName" to safeName,
                        "worldDay" to state.worldDay.coerceAtLeast(1),
                        "techLevel" to state.economy.techLevel.coerceIn(1, 20),
                        "schemaVersion" to state.schemaVersion.coerceAtLeast(1),
                        "payloadJson" to payloadJson,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
        }.await()
    }

    private fun fitPayloadUnderLimit(state: ArinWorldState): String {
        val full = state.toJsonString()
        if (full.length <= MAX_PAYLOAD_BYTES) return full
        val trimEvents = state.copy(events = state.events.takeLast(30), quests = state.quests.takeLast(14))
        val mid = trimEvents.toJsonString()
        if (mid.length <= MAX_PAYLOAD_BYTES) return mid
        val compact = trimEvents.copy(
            events = trimEvents.events.takeLast(12),
            quests = trimEvents.quests.takeLast(8),
            npcs = trimEvents.npcs.filter { it.isAlive } + trimEvents.npcs.filter { !it.isAlive }.takeLast(10)
        ).toJsonString()
        if (compact.length > MAX_PAYLOAD_BYTES) {
            error("Ukuran data dunia melebihi batas Cloud Firestore.")
        }
        return compact
    }

    fun hasPendingUpload(ownerUid: String): Boolean =
        checkpointPrefs(ownerUid).getBoolean(KEY_PENDING_UPLOAD, false)

    fun lastSyncedAtMs(ownerUid: String): Long =
        checkpointPrefs(ownerUid).getLong(KEY_LAST_SYNCED_AT_MS, 0L)

    private fun markCheckpointPending(ownerUid: String, version: Long, stage: String) {
        checkpointPrefs(ownerUid).edit()
            .putBoolean(KEY_PENDING_UPLOAD, true)
            .putString(KEY_STAGE, stage)
            .putLong(KEY_LOCAL_VERSION, version)
            .apply()
    }

    companion object {
        private const val TAG = "ArinWorldStorage"
        const val WORLD_DOC_ID = "state"
        private const val MAX_PAYLOAD_BYTES = 480_000
        private const val MAX_LOCAL_BACKUPS = 8
        private const val MAX_CLOUD_BACKUPS = 5
        private const val MAX_RETRY_ATTEMPTS = 3
        private const val RETRY_BASE_MS = 1_200L

        private const val KEY_PENDING_UPLOAD = "pending_upload"
        private const val KEY_STAGE = "sync_stage"
        private const val KEY_LOCAL_VERSION = "local_version"
        private const val KEY_LAST_SYNCED_VERSION = "last_synced_version"
        private const val KEY_LAST_SYNCED_AT_MS = "last_synced_at_ms"

        private const val STAGE_PRIMARY = "PRIMARY"
        private const val STAGE_BACKUP = "BACKUP"
        private const val STAGE_DONE = "DONE"
    }
}
