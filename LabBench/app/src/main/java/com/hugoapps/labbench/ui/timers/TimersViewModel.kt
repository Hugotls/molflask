package com.hugoapps.labbench.ui.timers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hugoapps.labbench.alarms.TimerCoordinator
import com.hugoapps.labbench.data.ActiveTimerInstance
import com.hugoapps.labbench.data.TimerRepository
import com.hugoapps.labbench.domain.timers.RunState
import com.hugoapps.labbench.domain.timers.TimerSequence
import com.hugoapps.labbench.domain.timers.TimerStep
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

data class TimersUiState(
    val activeTimers: List<ActiveTimerInstance> = emptyList(),
    val sequences: List<TimerSequence> = emptyList(),
    val exactAlarmsAllowed: Boolean = true,
    val notificationsAllowed: Boolean = true,
    val nowEpochMs: Long = System.currentTimeMillis(),
    val limitReachedWarning: Boolean = false
)

class TimersViewModel(
    private val repository: TimerRepository,
    private val coordinator: TimerCoordinator
) : ViewModel() {

    private val _nowEpochMs = MutableStateFlow(System.currentTimeMillis())
    private val _limitReachedWarning = MutableStateFlow(false)

    val uiState: StateFlow<TimersUiState> = combine(
        coordinator.activeTimers,
        coordinator.sequences,
        coordinator.exactAlarmsAllowed,
        coordinator.notificationsAllowed,
        _nowEpochMs
    ) { active, sequences, exactAllowed, notifsAllowed, now ->
        TimersUiState(
            activeTimers = active,
            sequences = sequences,
            exactAlarmsAllowed = exactAllowed,
            notificationsAllowed = notifsAllowed,
            nowEpochMs = now,
            limitReachedWarning = _limitReachedWarning.value
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TimersUiState()
    )

    init {
        // Lightweight foreground-only ticker for smooth countdown display; background timing is handled strictly by AlarmManager.
        viewModelScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                _nowEpochMs.value = now
                // Safety net: if a running timer crossed endsAt while app is open in foreground, let coordinator reconcile cleanly
                val expired = coordinator.activeTimers.value.any { timer ->
                    val s = timer.state
                    s is RunState.Running && s.endsAtEpochMs <= now
                }
                if (expired) {
                    coordinator.restoreAllTimers()
                }
                delay(250L)
            }
        }
    }

    fun refreshPermissions() {
        coordinator.refreshPermissionStates()
    }

    fun clearLimitWarning() {
        _limitReachedWarning.value = false
    }

    fun startQuickTimer(label: String, durationMs: Long): Boolean {
        val started = coordinator.startQuickTimer(label, durationMs)
        _limitReachedWarning.value = !started
        return started
    }

    fun startSequence(sequence: TimerSequence): Boolean {
        val started = coordinator.startSequence(sequence)
        _limitReachedWarning.value = !started
        return started
    }

    fun pause(instanceId: Long) = coordinator.pause(instanceId)
    fun resume(instanceId: Long) = coordinator.resume(instanceId)
    fun addOneMinute(instanceId: Long) = coordinator.addTime(instanceId, 60_000L)
    fun stop(instanceId: Long) = coordinator.stop(instanceId)
    fun startNextStep(instanceId: Long) = coordinator.userAdvance(instanceId)

    fun saveSequence(id: Long?, name: String, autoAdvance: Boolean, steps: List<TimerStep>) {
        repository.saveSequence(id, name, autoAdvance, steps)
    }

    fun deleteSequence(id: Long) {
        repository.deleteSequence(id)
    }
}

fun formatDurationClock(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) + 999L) / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}
