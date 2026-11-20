package com.hugoapps.labbench.alarms

import android.os.SystemClock
import com.hugoapps.labbench.data.ActiveTimerInstance
import com.hugoapps.labbench.data.TimerRepository
import com.hugoapps.labbench.domain.timers.MonotonicAnchor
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
    val notificationManager: TimerNotificationManager,
    private val nowEpochMsProvider: () -> Long = { System.currentTimeMillis() },
    private val nowElapsedMsProvider: () -> Long = { SystemClock.elapsedRealtime() },
    private val bootCountProvider: () -> Int? = { null }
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
     * Called when the Activity resumes (e.g., returning from Android Settings after revoking or
     * granting Alarms & reminders, or after swiping away an ongoing countdown notification on Android 14+).
     * Refreshes permission state, reconciles exact/inexact alarms, and silently restores ongoing notifications.
     */
    @Synchronized
    fun onAppResumed() {
        restoreAllTimers()
    }

    /**
     * Starts a quick 1-step timer. Returns false if the 6-timer parallel cap is already reached.
     */
    @Synchronized
    fun startQuickTimer(label: String, durationMs: Long): Boolean {
        val cleanLabel = label.trim().ifEmpty { "Quick Timer" }
        val quickSeq = TimerSequence(
            id = -nowEpochMsProvider(),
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
        val nowEpoch = nowEpochMsProvider()
        val nowElapsed = nowElapsedMsProvider()
        val bootCount = bootCountProvider()
        val transition = TimerEngine.start(sequence, nowEpoch)
        val anchor = TimerEngine.computeAnchor(transition.state, nowEpoch, nowElapsed, bootCount)
        val instance = repository.insertActiveTimer(
            sequence = sequence,
            state = transition.state,
            anchorElapsedRealtimeMs = anchor?.endsAtElapsedMs,
            anchorBootCount = anchor?.bootCount
        )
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
    fun onPreAlertFired(instanceId: Long) {
        val current = repository.getActiveTimer(instanceId) ?: return
        val nowEpoch = nowEpochMsProvider()
        val nowElapsed = nowElapsedMsProvider()
        val bootCount = bootCountProvider()
        val rec = TimerEngine.reconcileWallClock(
            state = current.state,
            anchor = current.toMonotonicAnchor(),
            nowEpochMs = nowEpoch,
            nowElapsedMs = nowElapsed,
            currentBootCount = bootCount
        )
        val running = rec.state as? RunState.Running
        if (running != null) {
            val step = current.sequence.steps.getOrNull(running.stepIndex)
            val preAlertAt = step?.preAlertMs?.let { running.endsAtEpochMs - it }
            if (preAlertAt != null && preAlertAt > nowEpoch + EARLY_ALARM_TOLERANCE_MS) {
                reconcileRunningTimer(current, nowEpoch, nowElapsed, bootCount)
                return
            }
        }
        dispatchReconciled(current, rec.state, rec.refreshedAnchor, TimerEvent.PreAlertDue, nowEpoch, nowElapsed, bootCount)
    }

    @Synchronized
    fun onStepEndedFired(instanceId: Long) {
        val current = repository.getActiveTimer(instanceId) ?: return
        val nowEpoch = nowEpochMsProvider()
        val nowElapsed = nowElapsedMsProvider()
        val bootCount = bootCountProvider()
        val rec = TimerEngine.reconcileWallClock(
            state = current.state,
            anchor = current.toMonotonicAnchor(),
            nowEpochMs = nowEpoch,
            nowElapsedMs = nowElapsed,
            currentBootCount = bootCount
        )
        val running = rec.state as? RunState.Running
        if (running != null && running.endsAtEpochMs > nowEpoch + EARLY_ALARM_TOLERANCE_MS) {
            reconcileRunningTimer(current, nowEpoch, nowElapsed, bootCount)
            return
        }
        dispatchReconciled(current, rec.state, rec.refreshedAnchor, TimerEvent.StepEnded, nowEpoch, nowElapsed, bootCount)
    }

    /**
     * Called on app startup, app resume, BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET,
     * TIMEZONE_CHANGED, and exact-alarm permission changes.
     * Reconciles wall-clock jumps, handles missed alarms, swaps exact/inexact alarms when
     * permission state changes, and silently re-posts ongoing countdown notifications.
     */
    @Synchronized
    fun restoreAllTimers() {
        refreshPermissionStates()
        val nowEpoch = nowEpochMsProvider()
        val nowElapsed = nowElapsedMsProvider()
        val bootCount = bootCountProvider()
        val persisted = repository.loadActiveTimersSync()
        for (timer in persisted) {
            if (timer.state is RunState.Running) {
                reconcileRunningTimer(timer, nowEpoch, nowElapsed, bootCount)
            }
        }
    }

    private fun reconcileRunningTimer(
        timer: ActiveTimerInstance,
        nowEpoch: Long,
        nowElapsed: Long,
        bootCount: Int?
    ) {
        val rec = TimerEngine.reconcileWallClock(
            state = timer.state,
            anchor = timer.toMonotonicAnchor(),
            nowEpochMs = nowEpoch,
            nowElapsedMs = nowElapsed,
            currentBootCount = bootCount
        )
        val transition = TimerEngine.restore(timer.sequence, rec.state, nowEpoch)
        val nextAnchor = resolveNextAnchor(
            previousState = rec.state,
            previousAnchor = rec.refreshedAnchor,
            nextState = transition.state,
            nowEpoch = nowEpoch,
            nowElapsed = nowElapsed,
            bootCount = bootCount
        )
        alarmScheduler.cancelAll(timer.instanceId)
        persistAndExecute(timer.instanceId, timer.sequence, transition, nextAnchor)
    }

    private fun dispatch(instanceId: Long, event: TimerEvent) {
        val current = repository.getActiveTimer(instanceId) ?: return
        val nowEpoch = nowEpochMsProvider()
        val nowElapsed = nowElapsedMsProvider()
        val bootCount = bootCountProvider()
        val rec = TimerEngine.reconcileWallClock(
            state = current.state,
            anchor = current.toMonotonicAnchor(),
            nowEpochMs = nowEpoch,
            nowElapsedMs = nowElapsed,
            currentBootCount = bootCount
        )
        dispatchReconciled(current, rec.state, rec.refreshedAnchor, event, nowEpoch, nowElapsed, bootCount)
    }

    private fun dispatchReconciled(
        current: ActiveTimerInstance,
        reconciledState: RunState,
        reconciledAnchor: MonotonicAnchor?,
        event: TimerEvent,
        nowEpoch: Long,
        nowElapsed: Long,
        bootCount: Int?
    ) {
        val transition = TimerEngine.reduce(current.sequence, reconciledState, event, nowEpoch)
        val nextAnchor = if (event is TimerEvent.AddTime) {
            TimerEngine.computeAnchor(transition.state, nowEpoch, nowElapsed, bootCount)
        } else {
            resolveNextAnchor(
                previousState = reconciledState,
                previousAnchor = reconciledAnchor,
                nextState = transition.state,
                nowEpoch = nowEpoch,
                nowElapsed = nowElapsed,
                bootCount = bootCount
            )
        }
        persistAndExecute(current.instanceId, current.sequence, transition, nextAnchor)
    }

    private fun resolveNextAnchor(
        previousState: RunState,
        previousAnchor: MonotonicAnchor?,
        nextState: RunState,
        nowEpoch: Long,
        nowElapsed: Long,
        bootCount: Int?
    ): MonotonicAnchor? {
        if (nextState !is RunState.Running) return null
        if (previousState is RunState.Running &&
            previousState.stepIndex == nextState.stepIndex &&
            previousState.endsAtEpochMs == nextState.endsAtEpochMs &&
            previousAnchor != null
        ) {
            return previousAnchor
        }
        return TimerEngine.computeAnchor(nextState, nowEpoch, nowElapsed, bootCount)
    }

    private fun ActiveTimerInstance.toMonotonicAnchor(): MonotonicAnchor? {
        val elapsed = anchorElapsedRealtimeMs ?: return null
        val boot = anchorBootCount ?: return null
        return MonotonicAnchor(endsAtElapsedMs = elapsed, bootCount = boot)
    }

    private fun persistAndExecute(
        instanceId: Long,
        sequence: TimerSequence,
        transition: Transition,
        anchor: MonotonicAnchor?
    ) {
        if (transition.state == RunState.Finished) {
            repository.deleteActiveTimer(instanceId)
        } else {
            repository.updateActiveTimer(
                instanceId = instanceId,
                sequence = sequence,
                state = transition.state,
                anchorElapsedRealtimeMs = anchor?.endsAtElapsedMs,
                anchorBootCount = anchor?.bootCount
            )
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
        private const val EARLY_ALARM_TOLERANCE_MS = 2_000L
    }
}
