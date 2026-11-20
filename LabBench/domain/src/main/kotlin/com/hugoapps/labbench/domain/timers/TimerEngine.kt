package com.hugoapps.labbench.domain.timers

fun interface Clock {
    fun nowEpochMs(): Long
}

data class TimerStep(
    val label: String,
    val durationMs: Long,
    val preAlertMs: Long? = null
) {
    init {
        require(durationMs > 0L) { "Step duration must be > 0 ms." }
        require(preAlertMs == null || (preAlertMs in 1 until durationMs)) {
            "preAlertMs must be > 0 and less than durationMs."
        }
    }
}

data class TimerSequence(
    val id: Long,
    val name: String,
    val steps: List<TimerStep>,
    val autoAdvance: Boolean = false
) {
    init {
        require(steps.isNotEmpty()) { "TimerSequence must contain at least one step." }
    }
}

sealed interface RunState {
    data class Running(
        val stepIndex: Int,
        val endsAtEpochMs: Long,
        val preAlertFired: Boolean = false
    ) : RunState

    data class Paused(
        val stepIndex: Int,
        val remainingMs: Long,
        val preAlertFired: Boolean = false
    ) : RunState

    data class AwaitingUser(val nextStepIndex: Int) : RunState

    data object Finished : RunState
}

sealed interface TimerEvent {
    data object Start : TimerEvent
    data object Pause : TimerEvent
    data object Resume : TimerEvent
    data class AddTime(val deltaMs: Long) : TimerEvent
    data object Stop : TimerEvent
    data object PreAlertDue : TimerEvent
    data object StepEnded : TimerEvent
    data object UserAdvance : TimerEvent
    data object RestoreAfterBoot : TimerEvent
}

enum class AlarmKind {
    PRE_ALERT,
    STEP_END
}

enum class NotificationKind {
    PRE_ALERT,
    STEP_COMPLETED_AWAITING_USER,
    STEP_COMPLETED_AUTO_ADVANCED,
    SEQUENCE_FINISHED,
    MISSED_ALARM
}

sealed interface TimerEffect {
    data class ScheduleAlarm(
        val atEpochMs: Long,
        val kind: AlarmKind,
        val stepIndex: Int
    ) : TimerEffect

    data object CancelAlarms : TimerEffect

    data class Notify(
        val kind: NotificationKind,
        val stepIndex: Int,
        val stepLabel: String,
        val lateByMs: Long = 0L
    ) : TimerEffect
}

data class Transition(
    val state: RunState,
    val effects: List<TimerEffect>
)

/**
 * Monotonic clock anchor persisted alongside a running timer so wall-clock jumps
 * (NTP sync, manual clock edit, timezone change) do not prematurely expire or delay
 * an in-flight countdown during the same device boot session.
 *
 * After a reboot ([bootCount] changes) or when unavailable, reconciliation safely
 * falls back to wall-clock epoch time ([RunState.Running.endsAtEpochMs]).
 */
data class MonotonicAnchor(
    val endsAtElapsedMs: Long,
    val bootCount: Int
)

data class ClockReconciliation(
    val state: RunState,
    val adjustedForClockJump: Boolean,
    val refreshedAnchor: MonotonicAnchor?
)

object TimerEngine {

    const val DEFAULT_CLOCK_DRIFT_THRESHOLD_MS = 2_000L

    /**
     * Reconciles a persisted [state] against a monotonic [anchor] within the same boot session.
     *
     * - Non-running states are returned unchanged with a null anchor.
     * - Within the same boot session (`anchor.bootCount == currentBootCount`), if wall-clock
     *   remaining time diverges from monotonic remaining time by at least [driftThresholdMs],
     *   `endsAtEpochMs` is shifted to `nowEpochMs + (anchor.endsAtElapsedMs - nowElapsedMs)`.
     * - Across a reboot (`anchor.bootCount != currentBootCount`) or when no prior anchor exists,
     *   wall-clock `endsAtEpochMs` is preserved (protecting reboot recovery per T-6) and a fresh
     *   [MonotonicAnchor] is computed for the current boot when [currentBootCount] is available.
     */
    fun reconcileWallClock(
        state: RunState,
        anchor: MonotonicAnchor?,
        nowEpochMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int?,
        driftThresholdMs: Long = DEFAULT_CLOCK_DRIFT_THRESHOLD_MS
    ): ClockReconciliation {
        if (state !is RunState.Running) {
            return ClockReconciliation(
                state = state,
                adjustedForClockJump = false,
                refreshedAnchor = null
            )
        }

        if (anchor != null && currentBootCount != null && anchor.bootCount == currentBootCount) {
            val monotonicRemainingMs = anchor.endsAtElapsedMs - nowElapsedMs
            val wallRemainingMs = state.endsAtEpochMs - nowEpochMs
            val driftMs = kotlin.math.abs(monotonicRemainingMs - wallRemainingMs)
            return if (driftMs >= driftThresholdMs) {
                ClockReconciliation(
                    state = state.copy(endsAtEpochMs = nowEpochMs + monotonicRemainingMs),
                    adjustedForClockJump = true,
                    refreshedAnchor = anchor
                )
            } else {
                ClockReconciliation(
                    state = state,
                    adjustedForClockJump = false,
                    refreshedAnchor = anchor
                )
            }
        }

        val freshAnchor = computeAnchor(state, nowEpochMs, nowElapsedMs, currentBootCount)
        return ClockReconciliation(
            state = state,
            adjustedForClockJump = false,
            refreshedAnchor = freshAnchor
        )
    }

    /**
     * Computes a [MonotonicAnchor] for a [RunState.Running] timer at ([nowEpochMs], [nowElapsedMs]).
     */
    fun computeAnchor(
        state: RunState,
        nowEpochMs: Long,
        nowElapsedMs: Long,
        currentBootCount: Int?
    ): MonotonicAnchor? {
        if (state !is RunState.Running || currentBootCount == null) return null
        val remainingMs = state.endsAtEpochMs - nowEpochMs
        return MonotonicAnchor(
            endsAtElapsedMs = nowElapsedMs + remainingMs,
            bootCount = currentBootCount
        )
    }

    /**
     * Starts a [sequence] at [nowEpochMs] from step 0.
     */
    fun start(sequence: TimerSequence, nowEpochMs: Long): Transition =
        startStep(sequence, stepIndex = 0, nowEpochMs = nowEpochMs)

    /**
     * Pure state transition function: `(sequence, currentState, event, nowEpochMs) -> Transition`.
     */
    fun reduce(
        sequence: TimerSequence,
        state: RunState,
        event: TimerEvent,
        nowEpochMs: Long
    ): Transition {
        return when (event) {
            TimerEvent.Start -> start(sequence, nowEpochMs)

            TimerEvent.Stop -> Transition(
                state = RunState.Finished,
                effects = listOf(TimerEffect.CancelAlarms)
            )

            TimerEvent.Pause -> {
                if (state !is RunState.Running) return Transition(state, emptyList())
                val remaining = (state.endsAtEpochMs - nowEpochMs).coerceAtLeast(0L)
                Transition(
                    state = RunState.Paused(
                        stepIndex = state.stepIndex,
                        remainingMs = remaining,
                        preAlertFired = state.preAlertFired
                    ),
                    effects = listOf(TimerEffect.CancelAlarms)
                )
            }

            TimerEvent.Resume -> {
                if (state !is RunState.Paused) return Transition(state, emptyList())
                val step = sequence.steps[state.stepIndex]
                val endsAt = nowEpochMs + state.remainingMs
                val running = RunState.Running(
                    stepIndex = state.stepIndex,
                    endsAtEpochMs = endsAt,
                    preAlertFired = state.preAlertFired
                )
                Transition(
                    state = running,
                    effects = buildScheduleEffects(step, state.stepIndex, endsAt, nowEpochMs, state.preAlertFired)
                )
            }

            is TimerEvent.AddTime -> {
                when (state) {
                    is RunState.Running -> {
                        val step = sequence.steps[state.stepIndex]
                        val newEndsAt = (state.endsAtEpochMs + event.deltaMs).coerceAtLeast(nowEpochMs + 1000L)
                        val newRunning = state.copy(endsAtEpochMs = newEndsAt)
                        val effects = buildList {
                            add(TimerEffect.CancelAlarms)
                            addAll(
                                buildScheduleEffects(
                                    step = step,
                                    stepIndex = state.stepIndex,
                                    endsAtEpochMs = newEndsAt,
                                    nowEpochMs = nowEpochMs,
                                    preAlertFired = state.preAlertFired
                                )
                            )
                        }
                        Transition(newRunning, effects)
                    }
                    is RunState.Paused -> {
                        val newRemaining = (state.remainingMs + event.deltaMs).coerceAtLeast(1000L)
                        Transition(state.copy(remainingMs = newRemaining), emptyList())
                    }
                    else -> Transition(state, emptyList())
                }
            }

            TimerEvent.PreAlertDue -> {
                if (state !is RunState.Running || state.preAlertFired) {
                    return Transition(state, emptyList())
                }
                val step = sequence.steps[state.stepIndex]
                Transition(
                    state = state.copy(preAlertFired = true),
                    effects = listOf(
                        TimerEffect.Notify(
                            kind = NotificationKind.PRE_ALERT,
                            stepIndex = state.stepIndex,
                            stepLabel = step.label
                        )
                    )
                )
            }

            TimerEvent.StepEnded -> {
                if (state !is RunState.Running) return Transition(state, emptyList())
                handleStepCompletion(
                    sequence = sequence,
                    completedStepIndex = state.stepIndex,
                    nowEpochMs = nowEpochMs,
                    missedByMs = null
                )
            }

            TimerEvent.UserAdvance -> {
                if (state !is RunState.AwaitingUser) return Transition(state, emptyList())
                startStep(sequence, stepIndex = state.nextStepIndex, nowEpochMs = nowEpochMs)
            }

            TimerEvent.RestoreAfterBoot -> restore(sequence, state, nowEpochMs)
        }
    }

    /**
     * Restores a persisted [state] at [nowEpochMs] (e.g. after device reboot or process recovery).
     * If a [RunState.Running] timer's target timestamp has already passed, fires a [NotificationKind.MISSED_ALARM]
     * notification immediately and advances the state per SPEC §5.3 & T-6.
     */
    fun restore(
        sequence: TimerSequence,
        state: RunState,
        nowEpochMs: Long
    ): Transition {
        if (state !is RunState.Running) {
            return Transition(state, emptyList())
        }
        return if (state.endsAtEpochMs <= nowEpochMs) {
            val lateByMs = nowEpochMs - state.endsAtEpochMs
            handleStepCompletion(
                sequence = sequence,
                completedStepIndex = state.stepIndex,
                nowEpochMs = nowEpochMs,
                missedByMs = lateByMs
            )
        } else {
            val step = sequence.steps[state.stepIndex]
            val preAlertAlreadyPast = step.preAlertMs?.let { preMs ->
                (state.endsAtEpochMs - preMs) <= nowEpochMs
            } ?: true
            val effectivePreAlertFired = state.preAlertFired || preAlertAlreadyPast
            val updatedState = state.copy(preAlertFired = effectivePreAlertFired)
            val effects = buildScheduleEffects(
                step = step,
                stepIndex = state.stepIndex,
                endsAtEpochMs = state.endsAtEpochMs,
                nowEpochMs = nowEpochMs,
                preAlertFired = effectivePreAlertFired
            )
            Transition(updatedState, effects)
        }
    }

    private fun startStep(
        sequence: TimerSequence,
        stepIndex: Int,
        nowEpochMs: Long
    ): Transition {
        val step = sequence.steps[stepIndex]
        val endsAt = nowEpochMs + step.durationMs
        val running = RunState.Running(
            stepIndex = stepIndex,
            endsAtEpochMs = endsAt,
            preAlertFired = false
        )
        val effects = buildScheduleEffects(
            step = step,
            stepIndex = stepIndex,
            endsAtEpochMs = endsAt,
            nowEpochMs = nowEpochMs,
            preAlertFired = false
        )
        return Transition(running, effects)
    }

    private fun handleStepCompletion(
        sequence: TimerSequence,
        completedStepIndex: Int,
        nowEpochMs: Long,
        missedByMs: Long?
    ): Transition {
        val completedStep = sequence.steps[completedStepIndex]
        val isLastStep = completedStepIndex >= sequence.steps.lastIndex

        if (isLastStep) {
            val notifKind = if (missedByMs != null) {
                NotificationKind.MISSED_ALARM
            } else {
                NotificationKind.SEQUENCE_FINISHED
            }
            return Transition(
                state = RunState.Finished,
                effects = listOf(
                    TimerEffect.CancelAlarms,
                    TimerEffect.Notify(
                        kind = notifKind,
                        stepIndex = completedStepIndex,
                        stepLabel = completedStep.label,
                        lateByMs = missedByMs ?: 0L
                    )
                )
            )
        }

        val nextIndex = completedStepIndex + 1
        return if (!sequence.autoAdvance) {
            val notifKind = if (missedByMs != null) {
                NotificationKind.MISSED_ALARM
            } else {
                NotificationKind.STEP_COMPLETED_AWAITING_USER
            }
            Transition(
                state = RunState.AwaitingUser(nextStepIndex = nextIndex),
                effects = listOf(
                    TimerEffect.Notify(
                        kind = notifKind,
                        stepIndex = completedStepIndex,
                        stepLabel = completedStep.label,
                        lateByMs = missedByMs ?: 0L
                    )
                )
            )
        } else {
            val nextStepTransition = startStep(sequence, stepIndex = nextIndex, nowEpochMs = nowEpochMs)
            val notifKind = if (missedByMs != null) {
                NotificationKind.MISSED_ALARM
            } else {
                NotificationKind.STEP_COMPLETED_AUTO_ADVANCED
            }
            val effects = buildList {
                add(
                    TimerEffect.Notify(
                        kind = notifKind,
                        stepIndex = completedStepIndex,
                        stepLabel = completedStep.label,
                        lateByMs = missedByMs ?: 0L
                    )
                )
                addAll(nextStepTransition.effects)
            }
            Transition(
                state = nextStepTransition.state,
                effects = effects
            )
        }
    }

    private fun buildScheduleEffects(
        step: TimerStep,
        stepIndex: Int,
        endsAtEpochMs: Long,
        nowEpochMs: Long,
        preAlertFired: Boolean
    ): List<TimerEffect> = buildList {
        val preAlertMs = step.preAlertMs
        if (preAlertMs != null && !preAlertFired) {
            val preAlertAt = endsAtEpochMs - preAlertMs
            if (preAlertAt > nowEpochMs) {
                add(
                    TimerEffect.ScheduleAlarm(
                        atEpochMs = preAlertAt,
                        kind = AlarmKind.PRE_ALERT,
                        stepIndex = stepIndex
                    )
                )
            }
        }
        add(
            TimerEffect.ScheduleAlarm(
                atEpochMs = endsAtEpochMs,
                kind = AlarmKind.STEP_END,
                stepIndex = stepIndex
            )
        )
    }
}
