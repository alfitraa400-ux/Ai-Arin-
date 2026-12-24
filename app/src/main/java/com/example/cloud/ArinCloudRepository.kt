package com.example.cloud

import android.content.Context
import com.example.R
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UserMemoryEntity
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.PersistentCacheSettings
import com.google.firebase.firestore.WriteBatch
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val FIRESTORE_CACHE_BYTES = 40L * 1024L * 1024L

/**
 * Returns the named Arin Firestore instance configured with bounded persistent disk caching
 * so chat history and memories remain readable/writable offline on Android 10–16.
 */
fun getOrCreateArinFirestore(context: Context): FirebaseFirestore {
    val databaseId = context.applicationContext.getString(R.string.firestore_database_id)
    val db = FirebaseFirestore.getInstance(databaseId)
    runCatching {
        db.firestoreSettings = firestoreSettings {
            setLocalCacheSettings(
                PersistentCacheSettings.newBuilder()
                    .setSizeBytes(FIRESTORE_CACHE_BYTES)
                    .build()
            )
        }
    }
    return db
}

data class CloudBackupSummary(
    val messagesSynced: Int,
    val memoriesSynced: Int,
    val settingsSynced: Boolean,
    val syncedMessageFingerprints: Map<String, String> = emptyMap(),
    val syncedMemoryFingerprints: Map<String, String> = emptyMap(),
    val syncedSettingsFingerprint: String? = null
)

class ArinCloudRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(getOrCreateArinFirestore(context))

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            throw IllegalStateException("Pengguna harus masuk dengan akun Google sebelum mengakses Cloud Firestore.")
        }
        return uid
    }

    private fun safeDocId(raw: String, fallbackPrefix: String): String {
        val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(96)
        return if (cleaned.isNotBlank()) cleaned else "${fallbackPrefix}_1"
    }

    fun observeMessages(userId: String): Flow<List<CloudChatMessage>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akun aktif berubah; membatalkan listener pesan lama." }
        val path = "users/$uid/messages"
        emitAll(
            db.collection("users").document(uid).collection("messages")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudChatMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMemories(userId: String): Flow<List<CloudMemory>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Akun aktif berubah; membatalkan listener memori lama." }
        val path = "users/$uid/memories"
        emitAll(
            db.collection("users").document(uid).collection("memories")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudMemory::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(
        displayName: String,
        email: String?,
        photoUrl: String?
    ): Result<Unit> {
        var docPath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val safeUid = safeDocId(uid, "user")
            val docRef = db.collection("users").document(safeUid)
            docPath = docRef.path
            val safeName = displayName.trim().ifBlank { "Pengguna Arin" }.take(80)
            val safeEmail = email?.trim()?.take(160)?.takeIf { it.isNotEmpty() }
            val safePhoto = photoUrl?.trim()?.take(512)?.takeIf { it.isNotEmpty() }

            val existing = docRef.get().await()
            if (existing.exists()) {
                val updates = mutableMapOf<String, Any>(
                    "displayName" to safeName,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) updates["email"] = safeEmail
                if (safePhoto != null) updates["photoUrl"] = safePhoto
                docRef.update(updates).await()
            } else {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safeEmail != null) payload["email"] = safeEmail
                if (safePhoto != null) payload["photoUrl"] = safePhoto
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun backupAllToCloud(
        messages: List<ChatMessageEntity>,
        memories: List<UserMemoryEntity>,
        settings: CharacterSettingsEntity?,
        previousMessageFingerprints: Map<String, String> = emptyMap(),
        previousMemoryFingerprints: Map<String, String> = emptyMap(),
        previousSettingsFingerprint: String? = null,
        existingMessageIds: Set<String> = emptySet(),
        existingMemoryIds: Set<String> = emptySet()
    ): Result<CloudBackupSummary> {
        var activePath = "users/unauthenticated"
        return try {
            val uid = requireUserId()
            val userDoc = db.collection("users").document(uid)
            activePath = userDoc.path

            val newMsgFingerprints = previousMessageFingerprints.toMutableMap()
            val newMemFingerprints = previousMemoryFingerprints.toMutableMap()
            val knownMsgIds = if (existingMessageIds.isNotEmpty() || previousMessageFingerprints.isNotEmpty()) {
                existingMessageIds + previousMessageFingerprints.keys
            } else {
                userDoc.collection("messages").get().await().documents.map { it.id }.toSet()
            }
            val knownMemIds = if (existingMemoryIds.isNotEmpty() || previousMemoryFingerprints.isNotEmpty()) {
                existingMemoryIds + previousMemoryFingerprints.keys
            } else {
                userDoc.collection("memories").get().await().documents.map { it.id }.toSet()
            }
            val pendingOps = mutableListOf<(WriteBatch) -> Unit>()

            val boundedMessages = messages.takeLast(100)
            var syncedMsgs = 0
            for (msg in boundedMessages) {
                val text = msg.text.trim().take(8000)
                if (text.isEmpty()) continue
                val sender = if (msg.sender.equals("ARIN", ignoreCase = true)) "ARIN" else "USER"
                val expr = msg.expression.trim().ifBlank { "SENANG" }.take(40)
                val msgId = safeDocId("msg_${msg.id}_${msg.timestamp}", "msg")
                val fingerprint = "${text.hashCode()}_${expr.hashCode()}_${msg.isFavorite}"
                if (previousMessageFingerprints[msgId] == fingerprint) continue

                val ref = userDoc.collection("messages").document(msgId)
                val alreadyExists = msgId in knownMsgIds
                pendingOps += { batch ->
                    if (alreadyExists) {
                        batch.update(
                            ref,
                            mapOf(
                                "text" to text,
                                "expression" to expr,
                                "favorite" to msg.isFavorite,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "sender" to sender,
                                "text" to text,
                                "expression" to expr,
                                "favorite" to msg.isFavorite,
                                "inputSource" to "sync",
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                newMsgFingerprints[msgId] = fingerprint
                syncedMsgs++
            }

            val boundedMemories = memories.takeLast(100)
            var syncedMems = 0
            for (mem in boundedMemories) {
                val content = mem.content.trim().take(8000)
                if (content.isEmpty()) continue
                val category = mem.category.trim().ifBlank { "Catatan" }.take(80)
                val title = content.lineSequence().firstOrNull()?.take(120)?.ifBlank { category } ?: category
                val memId = safeDocId("mem_${mem.id}", "mem")
                val fingerprint = "${category.hashCode()}_${title.hashCode()}_${content.hashCode()}"
                if (previousMemoryFingerprints[memId] == fingerprint) continue

                val ref = userDoc.collection("memories").document(memId)
                val alreadyExists = memId in knownMemIds
                pendingOps += { batch ->
                    if (alreadyExists) {
                        batch.update(
                            ref,
                            mapOf(
                                "category" to category,
                                "title" to title,
                                "content" to content,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        batch.set(
                            ref,
                            mapOf(
                                "userId" to uid,
                                "category" to category,
                                "title" to title,
                                "content" to content,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                newMemFingerprints[memId] = fingerprint
                syncedMems++
            }

            var syncedSettings = false
            var newSettingsFingerprint = previousSettingsFingerprint
            if (settings != null) {
                val devName = settings.developerName.trim().ifBlank { "Alfa" }.take(80)
                val theme = when (settings.themeMode.uppercase()) {
                    "LIGHT", "SYSTEM", "DARK" -> settings.themeMode.uppercase()
                    else -> "DARK"
                }
                val rate = settings.speechRate.toDouble().coerceIn(0.5, 2.0)
                val pitch = settings.speechPitch.toDouble().coerceIn(0.5, 2.0)
                val settingsFp = "$devName|$theme|${settings.autoSpeak}|$rate|$pitch|${settings.encryptBackups}|${settings.serverHubSyncEnabled}"
                if (settingsFp != previousSettingsFingerprint) {
                    val ref = userDoc.collection("preferences").document("settings")
                    val alreadyExists = if (previousSettingsFingerprint != null) {
                        true
                    } else {
                        ref.get().await().exists()
                    }
                    pendingOps += { batch ->
                        if (alreadyExists) {
                            batch.update(
                                ref,
                                mapOf(
                                    "developerName" to devName,
                                    "themeMode" to theme,
                                    "autoSpeak" to settings.autoSpeak,
                                    "speechRate" to rate,
                                    "speechPitch" to pitch,
                                    "encryptBackups" to settings.encryptBackups,
                                    "serverHubSyncEnabled" to settings.serverHubSyncEnabled,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        } else {
                            batch.set(
                                ref,
                                mapOf(
                                    "userId" to uid,
                                    "developerName" to devName,
                                    "themeMode" to theme,
                                    "autoSpeak" to settings.autoSpeak,
                                    "speechRate" to rate,
                                    "speechPitch" to pitch,
                                    "encryptBackups" to settings.encryptBackups,
                                    "serverHubSyncEnabled" to settings.serverHubSyncEnabled,
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                    newSettingsFingerprint = settingsFp
                    syncedSettings = true
                }
            }

            // Commit in chunks of 400 ops (safely below Firestore's 500-op WriteBatch limit).
            pendingOps.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { op -> op(batch) }
                batch.commit().await()
            }

            Result.success(
                CloudBackupSummary(
                    messagesSynced = syncedMsgs,
                    memoriesSynced = syncedMems,
                    settingsSynced = syncedSettings,
                    syncedMessageFingerprints = newMsgFingerprints,
                    syncedMemoryFingerprints = newMemFingerprints,
                    syncedSettingsFingerprint = newSettingsFingerprint
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, activePath)
            Result.failure(e)
        }
    }

    suspend fun deleteCloudMemory(memoryId: String): Result<Unit> {
        var docPath = "users/unauthenticated/memories/$memoryId"
        return try {
            val uid = requireUserId()
            require(memoryId.isNotBlank()) { "ID memori tidak boleh kosong." }
            val ref = db.collection("users").document(uid).collection("memories").document(memoryId)
            docPath = ref.path
            ref.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
