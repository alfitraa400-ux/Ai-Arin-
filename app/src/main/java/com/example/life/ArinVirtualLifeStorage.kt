package com.example.life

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
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Dual-layer encrypted persistence for AI Arin's virtual life state:
 * - Local: AES-256-GCM encrypted file with atomic temp-rename write.
 * - Cloud: Firestore `/users/{uid}/world/life_state`, reusing strict owner-only rules.
 */
class ArinVirtualLifeStorage(
    private val context: Context,
    private val db: FirebaseFirestore = getOrCreateArinFirestore(context),
    private val auth: FirebaseAuth = Firebase.auth,
    private val securityEngine: SecurityEngine = SecurityEngine(context)
) {
    private val lifeDir: File
        get() = File(context.applicationContext.filesDir, "arin_life").apply { mkdirs() }

    private fun safeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(96).ifBlank { "default" }

    private fun localFile(ownerUid: String): File =
        File(lifeDir, "${safeId(ownerUid)}.enc")

    private fun pendingPrefs(ownerUid: String) =
        context.applicationContext.getSharedPreferences(
            "arin_life_sync_${safeId(ownerUid)}",
            Context.MODE_PRIVATE
        )

    private fun atomicWrite(target: File, content: String) {
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.writeText(content, Charsets.UTF_8)
        if (!tmp.renameTo(target)) {
            target.writeText(content, Charsets.UTF_8)
            tmp.delete()
        }
    }

    suspend fun loadLocal(ownerUid: String): ArinVirtualLifeState? = withContext(Dispatchers.IO) {
        val f = localFile(ownerUid)
        if (!f.exists()) return@withContext null
        runCatching {
            val decrypted = securityEngine.decryptPayload(ownerUid, f.readText(Charsets.UTF_8))
            ArinVirtualLifeState.fromJsonString(decrypted, ownerUid)
        }.onFailure {
            Log.w(TAG, "Failed reading encrypted virtual life state", it)
        }.getOrNull()
    }

    suspend fun saveLocal(state: ArinVirtualLifeState): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val encrypted = securityEngine.encryptPayload(state.ownerUid, state.toJsonString())
            atomicWrite(localFile(state.ownerUid), encrypted)
            pendingPrefs(state.ownerUid).edit().putBoolean(KEY_PENDING, true).apply()
        }
    }

    suspend fun fetchFromCloud(ownerUid: String): Result<ArinVirtualLifeState?> {
        val path = "users/$ownerUid/world/$LIFE_DOC_ID"
        return try {
            val uid = auth.currentUser?.uid
                ?: return Result.failure(IllegalStateException("Pengguna belum masuk akun Google."))
            if (uid != ownerUid) return Result.failure(IllegalStateException("UID tidak sesuai."))
            val snap = db.collection("users")
                .document(uid)
                .collection("world")
                .document(LIFE_DOC_ID)
                .get()
                .await()
            if (!snap.exists()) return Result.success(null)
            val parsed = ArinVirtualLifeState.fromJsonString(snap.getString("payloadJson").orEmpty(), uid)
            Result.success(parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun syncBidirectional(localState: ArinVirtualLifeState): Result<ArinVirtualLifeState> {
        val ownerUid = localState.ownerUid
        val path = "users/$ownerUid/world/$LIFE_DOC_ID"
        return try {
            val uid = auth.currentUser?.uid
                ?: return Result.failure(IllegalStateException("Pengguna belum masuk akun Google."))
            if (uid != ownerUid) return Result.failure(IllegalStateException("UID tidak sesuai."))

            val remote = fetchFromCloud(ownerUid).getOrNull()
            val merged = if (remote != null) {
                ArinVirtualLifeEngine.mergeLocalAndCloud(localState, remote)
            } else {
                localState
            }

            val ref = db.collection("users").document(uid).collection("world").document(LIFE_DOC_ID)
            val payloadJson = merged.toJsonString()
            db.runTransaction { txn ->
                val snap = txn.get(ref)
                if (snap.exists()) {
                    txn.update(
                        ref,
                        mapOf(
                            "worldName" to "Kehidupan Arin",
                            "worldDay" to merged.linkedWorldDay.coerceAtLeast(1),
                            "techLevel" to (merged.virtualHealth / 20).coerceIn(1, 20),
                            "schemaVersion" to ArinVirtualLifeState.SCHEMA_VERSION,
                            "payloadJson" to payloadJson,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    txn.set(
                        ref,
                        mapOf(
                            "userId" to uid,
                            "worldName" to "Kehidupan Arin",
                            "worldDay" to merged.linkedWorldDay.coerceAtLeast(1),
                            "techLevel" to (merged.virtualHealth / 20).coerceIn(1, 20),
                            "schemaVersion" to ArinVirtualLifeState.SCHEMA_VERSION,
                            "payloadJson" to payloadJson,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            saveLocal(merged)
            pendingPrefs(ownerUid).edit().putBoolean(KEY_PENDING, false).apply()
            Result.success(merged)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun hasPendingSync(ownerUid: String): Boolean =
        pendingPrefs(ownerUid).getBoolean(KEY_PENDING, false)

    companion object {
        private const val TAG = "ArinVirtualLifeStorage"
        const val LIFE_DOC_ID = "life_state"
        private const val KEY_PENDING = "pending_sync"
    }
}
