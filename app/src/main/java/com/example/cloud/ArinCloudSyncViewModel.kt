package com.example.cloud

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ArinInternetEngine
import com.example.data.local.CharacterSettingsEntity
import com.example.data.local.ChatMessageEntity
import com.example.data.local.UserMemoryEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface CloudUiState<out T> {
    data object Loading : CloudUiState<Nothing>
    data class Success<T>(val data: T) : CloudUiState<T>
    data class Error(val message: String) : CloudUiState<Nothing>
}

class ArinCloudSyncViewModel(
    private val repository: ArinCloudRepository,
    private val currentUserId: String,
    appContext: Context? = null
) : ViewModel() {

    private val syncPrefs = appContext?.getSharedPreferences(
        "arin_cloud_sync_$currentUserId",
        Context.MODE_PRIVATE
    )

    private var syncedMessageFingerprints: Map<String, String> = emptyMap()
    private var syncedMemoryFingerprints: Map<String, String> = emptyMap()
    private var syncedSettingsFingerprint: String? = null
    private var profilePending = false
    private var lastProfileArgs: Triple<String, String?, String?>? = null
    private var pendingAutoSyncJob: Job? = null

    val cloudMessages: StateFlow<CloudUiState<List<CloudChatMessage>>> =
        repository.observeMessages(currentUserId)
            .map<List<CloudChatMessage>, CloudUiState<List<CloudChatMessage>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "Gagal memuat pesan Cloud Firestore"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    val cloudMemories: StateFlow<CloudUiState<List<CloudMemory>>> =
        repository.observeMemories(currentUserId)
            .map<List<CloudMemory>, CloudUiState<List<CloudMemory>>> { CloudUiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                emit(CloudUiState.Error(rootError.message ?: "Gagal memuat memori Cloud Firestore"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = CloudUiState.Loading
            )

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncMessage = MutableStateFlow<String?>(null)
    val syncMessage: StateFlow<String?> = _syncMessage.asStateFlow()

    private val _hasPendingSync = MutableStateFlow(syncPrefs?.getBoolean(KEY_PENDING_SYNC, false) == true)
    val hasPendingSync: StateFlow<Boolean> = _hasPendingSync.asStateFlow()

    private fun setPendingSync(pending: Boolean) {
        _hasPendingSync.value = pending
        syncPrefs?.edit()?.putBoolean(KEY_PENDING_SYNC, pending)?.apply()
    }

    fun ensureProfile(
        displayName: String,
        email: String?,
        photoUrl: String?,
        isOnline: Boolean = true
    ) {
        lastProfileArgs = Triple(displayName, email, photoUrl)
        if (!isOnline) {
            profilePending = true
            return
        }
        profilePending = false
        viewModelScope.launch {
            val result = repository.ensureUserProfile(displayName, email, photoUrl)
            if (result.isFailure) {
                profilePending = true
            }
        }
    }

    /**
     * Debounced background sync that saves changed chat history, memories, and settings
     * automatically when online, or marks them pending for retry once connectivity returns.
     */
    fun scheduleAutoSync(
        messages: List<ChatMessageEntity>,
        memories: List<UserMemoryEntity>,
        settings: CharacterSettingsEntity?,
        isOnline: Boolean,
        debounceMs: Long = AUTO_SYNC_DEBOUNCE_MS
    ) {
        if (!isOnline) {
            setPendingSync(true)
            return
        }
        pendingAutoSyncJob?.cancel()
        pendingAutoSyncJob = viewModelScope.launch {
            delay(debounceMs)
            if (profilePending) {
                lastProfileArgs?.let { (name, email, photo) ->
                    ensureProfile(name, email, photo, isOnline = true)
                }
            }
            performSync(
                messages = messages,
                memories = memories,
                settings = settings,
                isManual = false
            )
        }
    }

    /**
     * Triggered when network status transitions from offline -> online.
     * Flushes any profile update and queued local chat/memory/settings changes automatically.
     */
    fun onNetworkRestored(
        messages: List<ChatMessageEntity>,
        memories: List<UserMemoryEntity>,
        settings: CharacterSettingsEntity?
    ) {
        if (profilePending) {
            lastProfileArgs?.let { (name, email, photo) ->
                ensureProfile(name, email, photo, isOnline = true)
            }
        }
        scheduleAutoSync(
            messages = messages,
            memories = memories,
            settings = settings,
            isOnline = true,
            debounceMs = RECONNECT_DEBOUNCE_MS
        )
    }

    fun backupNow(
        messages: List<ChatMessageEntity>,
        memories: List<UserMemoryEntity>,
        settings: CharacterSettingsEntity?,
        isOnline: Boolean = true
    ) {
        if (_isSyncing.value) return
        if (!isOnline) {
            setPendingSync(true)
            _syncMessage.value = "${ArinInternetEngine.OFFLINE_MESSAGE} Data disimpan lokal dan akan disinkronkan otomatis saat online."
            return
        }
        viewModelScope.launch {
            performSync(
                messages = messages,
                memories = memories,
                settings = settings,
                isManual = true
            )
        }
    }

    private suspend fun performSync(
        messages: List<ChatMessageEntity>,
        memories: List<UserMemoryEntity>,
        settings: CharacterSettingsEntity?,
        isManual: Boolean
    ) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        if (isManual) {
            _syncMessage.value = "Menyinkronkan data ke Cloud Firestore…"
        }
        val existingMsgIds = (cloudMessages.value as? CloudUiState.Success)
            ?.data?.map { it.id }?.filter { it.isNotBlank() }?.toSet().orEmpty()
        val existingMemIds = (cloudMemories.value as? CloudUiState.Success)
            ?.data?.map { it.id }?.filter { it.isNotBlank() }?.toSet().orEmpty()
        val result = repository.backupAllToCloud(
            messages = messages,
            memories = memories,
            settings = settings,
            previousMessageFingerprints = syncedMessageFingerprints,
            previousMemoryFingerprints = syncedMemoryFingerprints,
            previousSettingsFingerprint = syncedSettingsFingerprint,
            existingMessageIds = existingMsgIds,
            existingMemoryIds = existingMemIds
        )
        result.fold(
            onSuccess = { summary ->
                syncedMessageFingerprints = summary.syncedMessageFingerprints
                syncedMemoryFingerprints = summary.syncedMemoryFingerprints
                syncedSettingsFingerprint = summary.syncedSettingsFingerprint
                setPendingSync(false)
                val changedCount = summary.messagesSynced + summary.memoriesSynced + if (summary.settingsSynced) 1 else 0
                if (isManual || changedCount > 0) {
                    _syncMessage.value = if (changedCount == 0) {
                        "Semua data sudah tersinkronisasi dengan Cloud Firestore."
                    } else {
                        "Sinkronisasi cloud berhasil: ${summary.messagesSynced} chat, ${summary.memoriesSynced} memori" +
                            if (summary.settingsSynced) " & pengaturan." else "."
                    }
                }
            },
            onFailure = { err ->
                setPendingSync(true)
                if (isManual) {
                    _syncMessage.value = "Backup cloud gagal: ${err.localizedMessage ?: ArinInternetEngine.OFFLINE_MESSAGE}"
                }
            }
        )
        _isSyncing.value = false
    }

    fun clearSyncMessage() {
        _syncMessage.value = null
    }

    companion object {
        private const val KEY_PENDING_SYNC = "pending_sync"
        private const val AUTO_SYNC_DEBOUNCE_MS = 5_000L
        private const val RECONNECT_DEBOUNCE_MS = 1_500L
    }
}
