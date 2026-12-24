package com.example.life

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
import java.util.Calendar

/**
 * Manages AI Arin's persistent virtual life state, local day/night rest schedule,
 * gradual need changes, positive experience memories, Dunia Arin link, and Firestore sync.
 */
class ArinVirtualLifeViewModel(
    private val storage: ArinVirtualLifeStorage,
    private val ownerUid: String
) : ViewModel() {

    private val _lifeState = MutableStateFlow(
        ArinVirtualLifeEngine.createInitialState(ownerUid, currentLocalHour())
    )
    val lifeState: StateFlow<ArinVirtualLifeState> = _lifeState.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _syncStatus = MutableStateFlow("Menyiapkan status…")
    val syncStatus: StateFlow<String> = _syncStatus.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = _notice.asStateFlow()

    private var initialized = false
    @Volatile
    private var latestOnline = false
    private var tickJob: Job? = null
    private var syncDebounceJob: Job? = null

    fun clearNotice() {
        _notice.value = null
    }

    fun initialize(isOnline: Boolean) {
        latestOnline = isOnline
        if (initialized) return
        initialized = true

        viewModelScope.launch {
            val local = storage.loadLocal(ownerUid)
            var state = local ?: ArinVirtualLifeEngine.createInitialState(ownerUid, currentLocalHour())

            if (local == null && latestOnline) {
                storage.fetchFromCloud(ownerUid).getOrNull()?.let { cloud ->
                    state = cloud
                }
            }

            state = ArinVirtualLifeEngine.applyElapsedTime(state, currentLocalHour())
            _lifeState.value = state
            storage.saveLocal(state)

            if (latestOnline) {
                syncInternal(state, quiet = true)
            } else {
                _syncStatus.value = "Offline • Tersimpan lokal"
            }

            startTicker()
        }
    }

    fun updateConnectivity(isOnline: Boolean) {
        val wasOnline = latestOnline
        latestOnline = isOnline
        if (!initialized) return
        if (isOnline && !wasOnline && storage.hasPendingSync(ownerUid)) {
            viewModelScope.launch { syncInternal(_lifeState.value, quiet = true) }
        } else if (!isOnline) {
            _syncStatus.value = "Offline • Tersimpan lokal"
        }
    }

    fun recordConversation(
        userMessage: String,
        onPositiveExperience: (PositiveExperience) -> Unit = {}
    ): ArinVirtualLifeState {
        val (updated, positive) = ArinVirtualLifeEngine.onUserInteraction(
            rawState = _lifeState.value,
            userMessage = userMessage,
            localHour = currentLocalHour()
        )
        _lifeState.value = updated
        if (positive != null) {
            onPositiveExperience(positive)
        }
        persistAndScheduleSync(updated)
        return updated
    }

    fun performCare(action: LifeCareAction) {
        val updated = ArinVirtualLifeEngine.performCareAction(_lifeState.value, action)
        _lifeState.value = updated
        _notice.value = updated.lastStatusExpression
        persistAndScheduleSync(updated)
    }

    fun updateRestSchedule(startHour: Int, endHour: Int) {
        val current = _lifeState.value
        val s = startHour.mod(24)
        val e = endHour.mod(24)
        val localHour = currentLocalHour()
        val resting = ArinVirtualLifeEngine.isWithinRestSchedule(localHour, s, e)
        val updated = current.copy(
            restStartHour = s,
            restEndHour = e,
            localHour = localHour,
            isRestMode = resting,
            dataVersion = current.dataVersion + 1L,
            lastUpdatedAtMs = System.currentTimeMillis(),
            lastStatusExpression = if (resting) {
                "Aku sedang dalam mode istirahat virtual, tapi tetap siap membantumu sekarang."
            } else {
                "Jadwal istirahat virtual diperbarui (${"%02d:00–%02d:00".format(s, e)})."
            }
        )
        _lifeState.value = updated
        _notice.value = "Jadwal tidur virtual disimpan: %02d:00 – %02d:00.".format(s, e)
        persistAndScheduleSync(updated)
    }

    fun syncWithWorldInfo(worldName: String, worldDay: Int, weatherLabel: String) {
        val current = _lifeState.value
        if (current.linkedWorldName == worldName &&
            current.linkedWorldDay == worldDay &&
            current.linkedWorldWeather == weatherLabel
        ) return
        val updated = current.copy(
            linkedWorldName = worldName.take(64),
            linkedWorldDay = worldDay.coerceAtLeast(1),
            linkedWorldWeather = weatherLabel.take(32)
        )
        _lifeState.value = updated
        viewModelScope.launch { storage.saveLocal(updated) }
    }

    fun syncNow(isOnline: Boolean) {
        latestOnline = isOnline
        if (!isOnline) {
            _notice.value = ArinInternetEngine.OFFLINE_MESSAGE
            _syncStatus.value = "Offline • Tersimpan lokal"
            return
        }
        viewModelScope.launch { syncInternal(_lifeState.value, quiet = false) }
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            while (isActive) {
                delay(TICK_INTERVAL_MS)
                val evolved = ArinVirtualLifeEngine.applyElapsedTime(_lifeState.value, currentLocalHour())
                if (evolved != _lifeState.value) {
                    _lifeState.value = evolved
                    storage.saveLocal(evolved)
                }
            }
        }
    }

    private fun persistAndScheduleSync(state: ArinVirtualLifeState) {
        viewModelScope.launch {
            storage.saveLocal(state)
        }
        if (!latestOnline) {
            _syncStatus.value = "Offline • Tersimpan lokal"
            return
        }
        syncDebounceJob?.cancel()
        syncDebounceJob = viewModelScope.launch {
            delay(SYNC_DEBOUNCE_MS)
            if (latestOnline) {
                syncInternal(state, quiet = true)
            }
        }
    }

    private suspend fun syncInternal(target: ArinVirtualLifeState, quiet: Boolean) {
        if (_isSyncing.value) return
        _isSyncing.value = true
        _syncStatus.value = "Menyinkronkan…"
        try {
            val res = storage.syncBidirectional(target)
            res.onSuccess { merged ->
                _lifeState.value = merged
                _syncStatus.value = "Online • Sinkron"
                if (!quiet) _notice.value = "Status kehidupan virtual tersinkron ke Firebase."
            }.onFailure { err ->
                _syncStatus.value = "Gagal sync • Lokal aman"
                if (!quiet) _notice.value = "Sinkronisasi ditunda: ${err.localizedMessage ?: "coba lagi nanti"}."
            }
        } finally {
            _isSyncing.value = false
        }
    }

    private fun currentLocalHour(): Int =
        Calendar.getInstance().get(Calendar.HOUR_OF_DAY)

    override fun onCleared() {
        tickJob?.cancel()
        syncDebounceJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val TICK_INTERVAL_MS = 60_000L
        private const val SYNC_DEBOUNCE_MS = 3_500L
    }
}
