package com.hugoapps.labbench.domain.timers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerEngineTest {

    private val t0 = 1_700_000_000_000L

    private fun twoStepSequence(autoAdvance: Boolean) = TimerSequence(
        id = 1L,
        name = "Two-step protocol",
        steps = listOf(
            TimerStep(label = "Denature", durationMs = 60_000L),
            TimerStep(label = "Chill", durationMs = 30_000L)
        ),
        autoAdvance = autoAdvance
    )

    @Test
    fun `golden T-1 2-step sequence with autoAdvance=false transitions to AwaitingUser(1) after 60 s`() {
        val seq = twoStepSequence(autoAdvance = false)
        val started = TimerEngine.start(seq, nowEpochMs = t0)
        assertEquals(RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 60_000L), started.state)

        val afterStep1 = TimerEngine.reduce(
            sequence = seq,
            state = started.state,
            event = TimerEvent.StepEnded,
            nowEpochMs = t0 + 60_000L
        )
        assertEquals(RunState.AwaitingUser(nextStepIndex = 1), afterStep1.state)
        assertEquals(
            listOf(
                TimerEffect.Notify(
                    kind = NotificationKind.STEP_COMPLETED_AWAITING_USER,
                    stepIndex = 0,
                    stepLabel = "Denature"
                )
            ),
            afterStep1.effects
        )
    }

    @Test
    fun `golden T-2 2-step sequence with autoAdvance=true transitions to Running(1, t0+90s) and schedules alarm`() {
        val seq = twoStepSequence(autoAdvance = true)
        val started = TimerEngine.start(seq, nowEpochMs = t0)

        val afterStep1 = TimerEngine.reduce(
            sequence = seq,
            state = started.state,
            event = TimerEvent.StepEnded,
            nowEpochMs = t0 + 60_000L
        )
        assertEquals(RunState.Running(stepIndex = 1, endsAtEpochMs = t0 + 90_000L), afterStep1.state)
        assertTrue(
            afterStep1.effects.contains(
                TimerEffect.ScheduleAlarm(
                    atEpochMs = t0 + 90_000L,
                    kind = AlarmKind.STEP_END,
                    stepIndex = 1
                )
            )
        )
    }

    @Test
    fun `golden T-3 pause at 20 s, wait 100 s, resume preserves remaining 40 s and sets new endsAt = now + 40 s`() {
        val seq = twoStepSequence(autoAdvance = false)
        val started = TimerEngine.start(seq, nowEpochMs = t0)

        val paused = TimerEngine.reduce(
            sequence = seq,
            state = started.state,
            event = TimerEvent.Pause,
            nowEpochMs = t0 + 20_000L
        )
        assertEquals(RunState.Paused(stepIndex = 0, remainingMs = 40_000L), paused.state)
        assertEquals(listOf(TimerEffect.CancelAlarms), paused.effects)

        val resumeTime = t0 + 120_000L
        val resumed = TimerEngine.reduce(
            sequence = seq,
            state = paused.state,
            event = TimerEvent.Resume,
            nowEpochMs = resumeTime
        )
        assertEquals(RunState.Running(stepIndex = 0, endsAtEpochMs = resumeTime + 40_000L), resumed.state)
        assertEquals(
            listOf(
                TimerEffect.ScheduleAlarm(
                    atEpochMs = resumeTime + 40_000L,
                    kind = AlarmKind.STEP_END,
                    stepIndex = 0
                )
            ),
            resumed.effects
        )
    }

    @Test
    fun `golden T-4 step 5 min with pre-alert 2 min schedules alarms at t0+3 min and t0+5 min`() {
        val seq = TimerSequence(
            id = 2L,
            name = "Transfer",
            steps = listOf(
                TimerStep(
                    label = "Transfer blot",
                    durationMs = 5 * 60_000L,
                    preAlertMs = 2 * 60_000L
                )
            )
        )
        val started = TimerEngine.start(seq, nowEpochMs = t0)
        assertEquals(
            listOf(
                TimerEffect.ScheduleAlarm(
                    atEpochMs = t0 + 3 * 60_000L,
                    kind = AlarmKind.PRE_ALERT,
                    stepIndex = 0
                ),
                TimerEffect.ScheduleAlarm(
                    atEpochMs = t0 + 5 * 60_000L,
                    kind = AlarmKind.STEP_END,
                    stepIndex = 0
                )
            ),
            started.effects
        )
    }

    @Test
    fun `golden T-5 AddTime(+60 s) while running adds 60 s to endsAt and reschedules alarm`() {
        val seq = twoStepSequence(autoAdvance = false)
        val started = TimerEngine.start(seq, nowEpochMs = t0)

        val added = TimerEngine.reduce(
            sequence = seq,
            state = started.state,
            event = TimerEvent.AddTime(60_000L),
            nowEpochMs = t0 + 10_000L
        )
        assertEquals(RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 120_000L), added.state)
        assertEquals(
            listOf(
                TimerEffect.CancelAlarms,
                TimerEffect.ScheduleAlarm(
                    atEpochMs = t0 + 120_000L,
                    kind = AlarmKind.STEP_END,
                    stepIndex = 0
                )
            ),
            added.effects
        )
    }

    @Test
    fun `golden T-6 restore from persisted Running after reboot where endsAt is in the past notifies missed alarm and advances`() {
        val seqWait = twoStepSequence(autoAdvance = false)
        val persistedRunning = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 60_000L)

        // Reboot finishes at t0 + 75_000L (15 seconds late)
        val restoredWait = TimerEngine.restore(
            sequence = seqWait,
            state = persistedRunning,
            nowEpochMs = t0 + 75_000L
        )
        assertEquals(RunState.AwaitingUser(nextStepIndex = 1), restoredWait.state)
        assertEquals(
            listOf(
                TimerEffect.Notify(
                    kind = NotificationKind.MISSED_ALARM,
                    stepIndex = 0,
                    stepLabel = "Denature",
                    lateByMs = 15_000L
                )
            ),
            restoredWait.effects
        )

        // Also verify autoAdvance=true case on restore
        val seqAuto = twoStepSequence(autoAdvance = true)
        val restoredAuto = TimerEngine.restore(
            sequence = seqAuto,
            state = persistedRunning,
            nowEpochMs = t0 + 75_000L
        )
        assertEquals(RunState.Running(stepIndex = 1, endsAtEpochMs = t0 + 105_000L), restoredAuto.state)
        assertTrue(
            restoredAuto.effects.contains(
                TimerEffect.Notify(
                    kind = NotificationKind.MISSED_ALARM,
                    stepIndex = 0,
                    stepLabel = "Denature",
                    lateByMs = 15_000L
                )
            )
        )
    }
}
