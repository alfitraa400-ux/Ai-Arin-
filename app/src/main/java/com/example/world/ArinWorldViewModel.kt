package com.example.world

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ArinInternetEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates the persistent "Dunia Arin" simulation, offline catch-up,
 * dynamic Gemini (Firebase AI Logic) storytelling, encrypted multi-version backups,
 * bidirectional Firebase sync, conflict resolution, and corruption recovery.
 */
class ArinWorldViewModel(
    private val storage: ArinWorldStorage,
    private val aiDirector: ArinWorldAiDirector,
    private val ownerUid: String
) : ViewModel() {

    private val _worldState = MutableStateFlow<ArinWorldState?>(null)
    val worldState: StateFlow<ArinWorldState?> = _worldState.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isGeneratingAi = MutableStateFlow(false)
    val isGeneratingAi: StateFlow<Boolean> = _isGeneratingAi.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatusLabel = MutableStateFlow("Memuat dunia…")
    val syncStatusLabel: StateFlow<String> = _syncStatusLabel.asStateFlow()

    private val _worldNotice = MutableStateFlow<String?>(null)
    val worldNotice: StateFlow<String?> = _worldNotice.asStateFlow()

    private val _hasPendingUpload = MutableStateFlow(false)
    val hasPendingUpload: StateFlow<Boolean> = _hasPendingUpload.asStateFlow()

    private val _localBackups = MutableStateFlow<List<WorldBackupMeta>>(emptyList())
    val localBackups: StateFlow<List<WorldBackupMeta>> = _localBackups.asStateFlow()

    private val _cloudBackups = MutableStateFlow<List<WorldBackupMeta>>(emptyList())
    val cloudBackups: StateFlow<List<WorldBackupMeta>> = _cloudBackups.asStateFlow()

    private val _lastSyncedAtMs = MutableStateFlow(0L)
    val lastSyncedAtMs: StateFlow<Long> = _lastSyncedAtMs.asStateFlow()

    private var initialized = false
    @Volatile
    private var latestOnline = false
    private var syncDebounceJob: Job? = null
    private var liveTickJob: Job? = null
    private var periodicBackupJob: Job? = null

    fun clearNotice() {
        _worldNotice.value = null
    }

    fun updateConnectivity(isOnline: Boolean) {
        val wasOnline = latestOnline
        latestOnline = isOnline
        if (isOnline && !wasOnline && initialized) {
            onNetworkRestored()
        } else if (!isOnline && initialized) {
            _syncStatusLabel.value = if (_hasPendingUpload.value) {
                "Offline • Perubahan menunggu sync"
            } else {
                "Offline • Tersimpan lokal"
            }
        }
    }

    fun initialize(isOnline: Boolean) {
        latestOnline = isOnline
        if (initialized) return
        initialized = true

        viewModelScope.launch {
            _isLoading.value = true
            _syncStatusLabel.value = "Memeriksa data lokal…"
            _hasPendingUpload.value = storage.hasPendingUpload(ownerUid)
            _lastSyncedAtMs.value = storage.lastSyncedAtMs(ownerUid)

            val loadResult = storage.loadLocalWithRecovery(ownerUid)
            var state = loadResult.state
            var needsBackup = loadResult.recoveredFromBackup
            val notices = mutableListOf<String>()
            if (loadResult.recoveryMessage != null) {
                notices += loadResult.recoveryMessage
            }

            // Reinstall / new phone auto-restore from Cloud Firestore
            if (state == null && latestOnline) {
                _syncStatusLabel.value = "Memulihkan dunia dari Cloud…"
                val cloudFetch = storage.fetchFromCloudWithFallback(ownerUid)
                val restored = cloudFetch.getOrNull()
                if (restored != null) {
                    state = restored
                    needsBackup = true
                    notices += "Dunia Arin berhasil dipulihkan otomatis dari Cloud Firestore!"
                }
            }

            if (state == null) {
                state = ArinWorldEngine.createInitialWorld(ownerUid)
                needsBackup = true
                notices += "Selamat datang! Lembah Arin baru saja dimulai."
            }

            // Simulate offline world progression since last close
            val (caughtUp, ticks) = ArinWorldEngine.simulateOfflineCatchUp(state)
            if (ticks > 0) {
                state = bumpVersion(caughtUp)
                needsBackup = true
                notices += "Dunia berkembang $ticks fase saat kamu tidak membuka aplikasi!"
            }

            _worldState.value = state
            storage.saveLocal(state, createBackup = needsBackup, reason = "inisialisasi")
            _hasPendingUpload.value = storage.hasPendingUpload(ownerUid)
            refreshBackups(latestOnline)
            _isLoading.value = false

            if (notices.isNotEmpty()) {
                _worldNotice.value = notices.joinToString("\n")
            }

            if (latestOnline) {
                syncNowInternal(
                    targetState = state,
                    createCloudBackup = needsBackup || _cloudBackups.value.isEmpty(),
                    backupReason = if (needsBackup) "startup_backup" else "startup_sync",
                    quietIfNoConflict = true
                )
            } else {
                _syncStatusLabel.value = if (_hasPendingUpload.value) {
                    "Offline • Perubahan menunggu sync"
                } else {
                    "Offline • Tersimpan lokal"
                }
            }

            startBackgroundLoops()
        }
    }

    private fun startBackgroundLoops() {
        liveTickJob?.cancel()
        liveTickJob = viewModelScope.launch {
            while (isActive) {
                delay(LIVE_TICK_INTERVAL_MS)
                val current = _worldState.value ?: continue
                if (_isGeneratingAi.value || _isSyncing.value) continue
                val evolved = bumpVersion(ArinWorldEngine.advanceWorldTicks(current, 1))
                _worldState.value = evolved
                storage.saveLocal(evolved, createBackup = false, reason = "live_tick")
                _hasPendingUpload.value = storage.hasPendingUpload(ownerUid)
            }
        }

        periodicBackupJob?.cancel()
        periodicBackupJob = viewModelScope.launch {
            while (isActive) {
                delay(AUTO_BACKUP_INTERVAL_MS)
                val current = _worldState.value ?: continue
                if (_isSyncing.value) continue
                storage.saveLocal(current, createBackup = true, reason = "auto_backup")
                _localBackups.value = storage.listLocalBackups(ownerUid)
                if (latestOnline) {
                    syncNowInternal(
                        targetState = current,
                        createCloudBackup = true,
                        backupReason = "periodic_backup",
                        quietIfNoConflict = true
                    )
                }
            }
        }
    }

    fun advanceTime(ticks: Int, isOnline: Boolean) {
        latestOnline = isOnline
        val current = _worldState.value ?: return
        val evolved = bumpVersion(ArinWorldEngine.advanceWorldTicks(current, ticks))
        applyMutation(evolved, reason = "maju_waktu")
        _worldNotice.value = "Waktu maju: Tahun ${evolved.year}, Hari ${evolved.worldDay} (${evolved.timeOfDay.labelId})."
    }

    fun completeQuest(questId: String, isOnline: Boolean) {
        latestOnline = isOnline
        val current = _worldState.value ?: return
        val updated = ArinWorldEngine.completeQuest(current, questId)
        if (updated === current || updated == current) return
        val bumped = bumpVersion(updated)
        applyMutation(bumped, reason = "misi_selesai", createBackup = true)
        _worldNotice.value = "Misi selesai! Hadiah masuk ke kas ${bumped.worldName}."
    }

    fun foundNewLocation(isOnline: Boolean) {
        latestOnline = isOnline
        val current = _worldState.value ?: return
        if (current.locations.size >= ArinWorldState.MAX_LOCATIONS) {
            _worldNotice.value = "Peta sudah mencapai batas maksimal ${ArinWorldState.MAX_LOCATIONS} wilayah untuk efisiensi RAM."
            return
        }
        val expanded = ArinWorldEngine.foundNewLocationNow(current)
        if (expanded == current) {
            _worldNotice.value = "Belum ada ruang peta kosong di sekitar wilayah saat ini."
            return
        }
        val newest = expanded.locations.last()
        val bumped = bumpVersion(expanded)
        applyMutation(bumped, reason = "wilayah_baru", createBackup = true)
        _worldNotice.value = "Wilayah baru dibuka: ${newest.name} (${newest.type.labelId})."
    }

    fun generateAiQuest(isOnline: Boolean) {
        runAiDirector(mode = "quest", isOnline = isOnline)
    }

    fun askAiDirector(isOnline: Boolean) {
        runAiDirector(mode = "director", isOnline = isOnline)
    }

    private fun runAiDirector(mode: String, isOnline: Boolean) {
        latestOnline = isOnline
        val current = _worldState.value ?: return
        if (_isGeneratingAi.value) return
        if (!isOnline) {
            _worldNotice.value = ArinInternetEngine.OFFLINE_MESSAGE
            return
        }
        viewModelScope.launch {
            _isGeneratingAi.value = true
            try {
                val res = aiDirector.generateStoryAndDecision(current, mode)
                res.onSuccess { ai ->
                    val now = System.currentTimeMillis()
                    var next = current
                    val newLocName = ai.newLocationName
                    var targetLocId = next.locations.firstOrNull()?.id
                    if (!newLocName.isNullOrBlank() && next.locations.size < ArinWorldState.MAX_LOCATIONS) {
                        val beforeCount = next.locations.size
                        next = ArinWorldEngine.foundNewLocationNow(
                            state = next,
                            preferredType = ai.newLocationType,
                            customName = newLocName,
                            customDescription = ai.newLocationDescription,
                            aiGenerated = true
                        )
                        if (next.locations.size > beforeCount) {
                            targetLocId = next.locations.last().id
                        }
                    }
                    if (!ai.newNpcName.isNullOrBlank() && next.aliveNpcs.size < ArinWorldState.MAX_ALIVE_NPCS) {
                        next = ArinWorldEngine.addNewNpc(
                            state = next,
                            name = ai.newNpcName,
                            job = ai.newNpcJob ?: "Penjelajah",
                            ageYears = 24,
                            personality = ai.newNpcPersonality ?: "Kreatif & Optimistis",
                            homeLocationId = targetLocId,
                            note = "Hadir atas arahan AI Arin."
                        )
                    }
                    val quest = WorldStoryQuest(
                        id = "q_ai_${next.worldDay}_${now.mod(100000)}",
                        title = ai.questTitle.ifBlank { "Petualangan Baru" },
                        synopsis = ai.questSynopsis,
                        objective = ai.questObjective,
                        status = QuestStatus.AKTIF,
                        rewardGold = ai.rewardGold,
                        rewardTech = ai.rewardTech,
                        locationId = targetLocId,
                        createdDay = next.worldDay,
                        aiGenerated = true,
                        aiDecisionNote = ai.aiDecisionNote
                    )
                    next = ArinWorldEngine.recordAiEventAndQuest(
                        state = next,
                        eventTitle = ai.eventTitle,
                        eventDescription = ai.eventDescription,
                        quest = quest,
                        directorFocus = ai.directorFocus
                    )
                    val bumped = bumpVersion(next, now)
                    applyMutation(bumped, reason = "ai_$mode", createBackup = true)
                    _worldNotice.value = if (mode == "director") {
                        "Keputusan AI Arin: ${ai.directorFocus}"
                    } else {
                        "Cerita & misi AI baru: ${quest.title}"
                    }
                }.onFailure { err ->
                    _worldNotice.value = err.localizedMessage ?: "Gagal menghubungi AI Arin untuk membuat cerita."
                }
            } finally {
                _isGeneratingAi.value = false
            }
        }
    }

    fun syncNow(isOnline: Boolean, createCloudBackup: Boolean = false) {
        latestOnline = isOnline
        val current = _worldState.value ?: return
        if (!isOnline) {
            _worldNotice.value = ArinInternetEngine.OFFLINE_MESSAGE
            _syncStatusLabel.value = "Offline • Tersimpan lokal"
            return
        }
        viewModelScope.launch {
            syncNowInternal(
                targetState = current,
                createCloudBackup = createCloudBackup,
                backupReason = if (createCloudBackup) "manual_backup" else "manual_sync",
                quietIfNoConflict = false
            )
        }
    }

    fun createManualBackup(isOnline: Boolean) {
        latestOnline = isOnline
        val current = _worldState.value ?: return
        viewModelScope.launch {
            val localSave = storage.saveLocal(current, createBackup = true, reason = "backup_manual")
            _localBackups.value = storage.listLocalBackups(ownerUid)
            if (localSave.isFailure) {
                _worldNotice.value = "Gagal membuat backup lokal: ${localSave.exceptionOrNull()?.localizedMessage}"
                return@launch
            }
            if (isOnline) {
                syncNowInternal(
                    targetState = current,
                    createCloudBackup = true,
                    backupReason = "backup_manual",
                    quietIfNoConflict = false
                )
            } else {
                _hasPendingUpload.value = true
                _syncStatusLabel.value = "Offline • Backup lokal siap"
                _worldNotice.value = "Backup lokal terenkripsi tersimpan. Akan disinkronkan ke Cloud saat online."
            }
        }
    }

    fun refreshBackups(isOnline: Boolean) {
        latestOnline = isOnline
        viewModelScope.launch {
            _localBackups.value = storage.listLocalBackups(ownerUid)
            if (isOnline) {
                _cloudBackups.value = storage.listCloudBackups(ownerUid)
            }
        }
    }

    fun restoreFromLocalBackup(backupId: String, isOnline: Boolean) {
        latestOnline = isOnline
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val res = storage.restoreLocalBackup(ownerUid, backupId)
                res.onSuccess { restored ->
                    _worldState.value = restored
                    _hasPendingUpload.value = storage.hasPendingUpload(ownerUid)
                    _worldNotice.value = "Dipulihkan dari backup lokal (Hari ${restored.worldDay}, v${restored.dataVersion})."
                    refreshBackups(isOnline)
                    if (isOnline) {
                        scheduleBackgroundSync(restored)
                    }
                }.onFailure { err ->
                    _worldNotice.value = err.localizedMessage ?: "Gagal memulihkan backup lokal."
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun restoreFromCloudBackup(docId: String, isOnline: Boolean) {
        latestOnline = isOnline
        if (!isOnline) {
            _worldNotice.value = ArinInternetEngine.OFFLINE_MESSAGE
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            _syncStatusLabel.value = "Memulihkan dari Cloud…"
            try {
                val res = storage.restoreCloudBackup(ownerUid, docId)
                res.onSuccess { restored ->
                    _worldState.value = restored
                    _worldNotice.value = "Dipulihkan dari Cloud ($docId, Hari ${restored.worldDay})."
                    syncNowInternal(
                        targetState = restored,
                        createCloudBackup = false,
                        backupReason = "restore_cloud",
                        quietIfNoConflict = true
                    )
                }.onFailure { err ->
                    _worldNotice.value = err.localizedMessage ?: "Gagal memulihkan backup Cloud."
                    _syncStatusLabel.value = "Gagal memulihkan Cloud"
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    fun onNetworkRestored() {
        val current = _worldState.value ?: return
        if (!_hasPendingUpload.value && storage.lastSyncedAtMs(ownerUid) > 0L) {
            _syncStatusLabel.value = "Online • Sinkron"
            return
        }
        viewModelScope.launch {
            syncNowInternal(
                targetState = current,
                createCloudBackup = false,
                backupReason = "reconnect_sync",
                quietIfNoConflict = true
            )
        }
    }

    private fun applyMutation(
        newState: ArinWorldState,
        reason: String,
        createBackup: Boolean = false
    ) {
        _worldState.value = newState
        viewModelScope.launch {
            val saved = storage.saveLocal(newState, createBackup = createBackup, reason = reason)
            if (saved.isFailure) {
                _worldNotice.value = "Validasi gagal saat menyimpan lokal: ${saved.exceptionOrNull()?.localizedMessage}"
                return@launch
            }
            _hasPendingUpload.value = storage.hasPendingUpload(ownerUid)
            if (createBackup) {
                _localBackups.value = storage.listLocalBackups(ownerUid)
            }
            if (latestOnline) {
                scheduleBackgroundSync(newState)
            } else {
                _syncStatusLabel.value = "Offline • Perubahan menunggu sync"
            }
        }
    }

    private fun scheduleBackgroundSync(state: ArinWorldState) {
        syncDebounceJob?.cancel()
        syncDebounceJob = viewModelScope.launch {
            delay(SYNC_DEBOUNCE_MS)
            if (!latestOnline) {
                _syncStatusLabel.value = "Offline • Perubahan menunggu sync"
                return@launch
            }
            syncNowInternal(
                targetState = state,
                createCloudBackup = false,
                backupReason = "auto_sync",
                quietIfNoConflict = true
            )
        }
    }

    private suspend fun syncNowInternal(
        targetState: ArinWorldState,
        createCloudBackup: Boolean,
        backupReason: String,
        quietIfNoConflict: Boolean
    ) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        _syncStatusLabel.value = if (createCloudBackup) "Mencadangkan ke Cloud…" else "Menyinkronkan…"
        try {
            val result = storage.syncBidirectional(
                localState = targetState,
                createCloudBackup = createCloudBackup,
                backupReason = backupReason
            )
            result.onSuccess { sync ->
                _worldState.value = sync.state
                _hasPendingUpload.value = false
                _lastSyncedAtMs.value = storage.lastSyncedAtMs(ownerUid)
                _syncStatusLabel.value = if (sync.hadConflict) {
                    "Online • Konflik digabung"
                } else {
                    "Online • Sinkron"
                }
                _localBackups.value = storage.listLocalBackups(ownerUid)
                _cloudBackups.value = storage.listCloudBackups(ownerUid)
                if (!quietIfNoConflict || sync.hadConflict) {
                    _worldNotice.value = buildString {
                        append(sync.statusMessage)
                        if (sync.backupCreated) append(" Backup Cloud diperbarui.")
                    }
                }
            }.onFailure { err ->
                _hasPendingUpload.value = true
                _syncStatusLabel.value = "Gagal sync • Tersimpan lokal"
                if (!quietIfNoConflict) {
                    _worldNotice.value = "Sinkronisasi ditunda: ${err.localizedMessage ?: "coba lagi nanti"}. Data lama tetap aman."
                }
            }
        } finally {
            _isSyncing.value = false
        }
    }

    private fun bumpVersion(state: ArinWorldState, nowMs: Long = System.currentTimeMillis()): ArinWorldState =
        state.copy(
            dataVersion = state.dataVersion + 1L,
            updatedAtMs = nowMs
        )

    override fun onCleared() {
        syncDebounceJob?.cancel()
        liveTickJob?.cancel()
        periodicBackupJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val SYNC_DEBOUNCE_MS = 2_800L
        private const val LIVE_TICK_INTERVAL_MS = 60_000L
        private const val AUTO_BACKUP_INTERVAL_MS = 5L * 60_000L
    }
}
