package com.hugoapps.labbench.alarms

import com.hugoapps.labbench.data.ActiveTimerInstance
import com.hugoapps.labbench.data.TimerRepository
import com.hugoapps.labbench.domain.timers.RunState
import com.hugoapps.labbench.domain.timers.TimerEffect
import com.hugoapps.labbench.domain.timers.TimerEngine
import com.hugoapps.labbench.domain.timers.TimerEvent
import com.hugoapps.labbench.domain.timers.TimerSequence
import com.hugoapps.labbench.domain.timers.TimerStep
import com.hugoapps.labbench.domain.timers.Transition
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class TimerCoordinator(
    private val repository: TimerRepository,
    val alarmScheduler: AlarmScheduler,
    val notificationManager: TimerNotificationManager
) {
    val sequences: StateFlow<List<TimerSequence>> = repository.sequences
    val activeTimers: StateFlow<List<ActiveTimerInstance>> = repository.activeTimers

    private val _exactAlarmsAllowed = MutableStateFlow(alarmScheduler.canScheduleExactAlarms())
    val exactAlarmsAllowed: StateFlow<Boolean> = _exactAlarmsAllowed.asStateFlow()

    private val _notificationsAllowed = MutableStateFlow(notificationManager.hasNotificationPermission())
    val notificationsAllowed: StateFlow<Boolean> = _notificationsAllowed.asStateFlow()

    fun refreshPermissionStates() {
        _exactAlarmsAllowed.value = alarmScheduler.canScheduleExactAlarms()
        _notificationsAllowed.value = notificationManager.hasNotificationPermission()
    }

    /**
     * Starts a quick 1-step timer. Returns false if the 6-timer parallel cap is already reached.
     */
    @Synchronized
    fun startQuickTimer(label: String, durationMs: Long): Boolean {
        val cleanLabel = label.trim().ifEmpty { "Quick Timer" }
        val quickSeq = TimerSequence(
            id = -System.currentTimeMillis(),
            name = cleanLabel,
            steps = listOf(TimerStep(label = cleanLabel, durationMs = durationMs)),
            autoAdvance = false
        )
        return startSequence(quickSeq)
    }

    /**
     * Starts a [TimerSequence]. Returns false if the 6-timer parallel cap (SPEC §5.1) is reached.
     */
    @Synchronized
    fun startSequence(sequence: TimerSequence): Boolean {
        if (repository.loadActiveTimersSync().size >= MAX_PARALLEL_TIMERS) {
            return false
        }
        val now = System.currentTimeMillis()
        val transition = TimerEngine.start(sequence, now)
        val instance = repository.insertActiveTimer(sequence, transition.state)
        executeTransitionSideEffects(instance.instanceId, sequence, transition)
        return true
    }

    @Synchronized
    fun pause(instanceId: Long) = dispatch(instanceId, TimerEvent.Pause)

    @Synchronized
    fun resume(instanceId: Long) = dispatch(instanceId, TimerEvent.Resume)

    @Synchronized
    fun addTime(instanceId: Long, deltaMs: Long) = dispatch(instanceId, TimerEvent.AddTime(deltaMs))

    @Synchronized
    fun stop(instanceId: Long) {
        notificationManager.cancelAlert(instanceId)
        dispatch(instanceId, TimerEvent.Stop)
    }

    @Synchronized
    fun userAdvance(instanceId: Long) {
        notificationManager.cancelAlert(instanceId)
        dispatch(instanceId, TimerEvent.UserAdvance)
    }

    @Synchronized
    fun dismissAlert(instanceId: Long) {
        notificationManager.cancelAlert(instanceId)
    }

    @Synchronized
    fun onPreAlertFired(instanceId: Long) = dispatch(instanceId, TimerEvent.PreAlertDue)

    @Synchronized
    fun onStepEndedFired(instanceId: Long) = dispatch(instanceId, TimerEvent.StepEnded)

    /**
     * Called on app startup, BOOT_COMPLETED, MY_PACKAGE_REPLACED, and exact-alarm permission changes.
     * Reconciles any alarms missed while off/asleep and reschedules active timers cleanly.
     */
    @Synchronized
    fun restoreAllTimers() {
        refreshPermissionStates()
        val now = System.currentTimeMillis()
        val persisted = repository.loadActiveTimersSync()
        for (timer in persisted) {
            val transition = TimerEngine.restore(timer.sequence, timer.state, now)
            persistAndExecute(timer.instanceId, timer.sequence, transition)
        }
    }

    private fun dispatch(instanceId: Long, event: TimerEvent) {
        val current = repository.getActiveTimer(instanceId) ?: return
        val now = System.currentTimeMillis()
        val transition = TimerEngine.reduce(current.sequence, current.state, event, now)
        persistAndExecute(instanceId, current.sequence, transition)
    }

    private fun persistAndExecute(
        instanceId: Long,
        sequence: TimerSequence,
        transition: Transition
    ) {
        if (transition.state == RunState.Finished) {
            repository.deleteActiveTimer(instanceId)
        } else {
            repository.updateActiveTimer(instanceId, sequence, transition.state)
        }
        executeTransitionSideEffects(instanceId, sequence, transition)
    }

    private fun executeTransitionSideEffects(
        instanceId: Long,
        sequence: TimerSequence,
        transition: Transition
    ) {
        for (effect in transition.effects) {
            when (effect) {
                TimerEffect.CancelAlarms -> alarmScheduler.cancelAll(instanceId)
                is TimerEffect.ScheduleAlarm -> alarmScheduler.schedule(
                    instanceId = instanceId,
                    atEpochMs = effect.atEpochMs,
                    kind = effect.kind,
                    stepIndex = effect.stepIndex
                )
                is TimerEffect.Notify -> {
                    val awaitingIndex = (transition.state as? RunState.AwaitingUser)?.nextStepIndex
                    notificationManager.showAlert(
                        instanceId = instanceId,
                        sequence = sequence,
                        kind = effect.kind,
                        stepIndex = effect.stepIndex,
                        stepLabel = effect.stepLabel,
                        lateByMs = effect.lateByMs,
                        awaitingNextStepIndex = awaitingIndex
                    )
                }
            }
        }

        // Synchronize the silent ongoing chronometer notification with the new state
        when (val state = transition.state) {
            is RunState.Running -> notificationManager.showRunningCountdown(instanceId, sequence, state)
            is RunState.Paused,
            is RunState.AwaitingUser,
            RunState.Finished -> notificationManager.cancelRunningCountdown(instanceId)
        }
    }

    companion object {
        const val MAX_PARALLEL_TIMERS = 6
    }
}
