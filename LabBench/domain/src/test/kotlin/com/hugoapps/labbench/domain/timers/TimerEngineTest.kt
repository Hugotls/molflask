package com.hugoapps.labbench.domain.timers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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

    @Test
    fun `reconcileWallClock shifts endsAt forward when wall clock jumps forward within same boot`() {
        // Started at t0 with 10 min duration (endsAt = t0 + 600s), elapsed0 = 100s -> anchor endsAtElapsed = 700s
        val running = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 600_000L)
        val anchor = MonotonicAnchor(endsAtElapsedMs = 700_000L, bootCount = 12)

        // 2 real minutes pass (elapsed = 220s, 8 min left), but wall clock jumps forward +1 hour
        val jumpedNowEpoch = t0 + 120_000L + 3_600_000L
        val rec = TimerEngine.reconcileWallClock(
            state = running,
            anchor = anchor,
            nowEpochMs = jumpedNowEpoch,
            nowElapsedMs = 220_000L,
            currentBootCount = 12
        )

        assertTrue(rec.adjustedForClockJump)
        val adjusted = rec.state as RunState.Running
        assertEquals(jumpedNowEpoch + 480_000L, adjusted.endsAtEpochMs)
        assertEquals(anchor, rec.refreshedAnchor)

        // Restoring with adjusted state does not falsely trigger missed alarm
        val seq = twoStepSequence(autoAdvance = false)
        val restored = TimerEngine.restore(seq, adjusted, nowEpochMs = jumpedNowEpoch)
        assertTrue(restored.state is RunState.Running)
        assertTrue(restored.effects.none { it is TimerEffect.Notify })
    }

    @Test
    fun `reconcileWallClock shifts endsAt backward when wall clock jumps backward within same boot`() {
        val running = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 600_000L)
        val anchor = MonotonicAnchor(endsAtElapsedMs = 700_000L, bootCount = 12)

        // 2 real minutes pass (8 min left), wall clock jumps backward -1 hour
        val jumpedNowEpoch = t0 + 120_000L - 3_600_000L
        val rec = TimerEngine.reconcileWallClock(
            state = running,
            anchor = anchor,
            nowEpochMs = jumpedNowEpoch,
            nowElapsedMs = 220_000L,
            currentBootCount = 12
        )

        assertTrue(rec.adjustedForClockJump)
        val adjusted = rec.state as RunState.Running
        assertEquals(jumpedNowEpoch + 480_000L, adjusted.endsAtEpochMs)
    }

    @Test
    fun `reconcileWallClock ignores sub-threshold jitter within same boot`() {
        val running = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 600_000L)
        val anchor = MonotonicAnchor(endsAtElapsedMs = 700_000L, bootCount = 12)

        // 500 ms drift (< 2000 ms default threshold) should not adjust endsAt
        val rec = TimerEngine.reconcileWallClock(
            state = running,
            anchor = anchor,
            nowEpochMs = t0 + 120_500L,
            nowElapsedMs = 220_000L,
            currentBootCount = 12
        )

        assertFalse(rec.adjustedForClockJump)
        assertEquals(running, rec.state)
    }

    @Test
    fun `reconcileWallClock detects real missed alarm even if wall clock jumped backward`() {
        // 10 min timer; 12 real minutes elapsed (2 min overdue), but wall clock jumped backward -1 hour
        val running = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 600_000L)
        val anchor = MonotonicAnchor(endsAtElapsedMs = 700_000L, bootCount = 12)
        val jumpedNowEpoch = t0 + 720_000L - 3_600_000L

        val rec = TimerEngine.reconcileWallClock(
            state = running,
            anchor = anchor,
            nowEpochMs = jumpedNowEpoch,
            nowElapsedMs = 820_000L,
            currentBootCount = 12
        )

        assertTrue(rec.adjustedForClockJump)
        val adjusted = rec.state as RunState.Running
        assertEquals(jumpedNowEpoch - 120_000L, adjusted.endsAtEpochMs)

        val seq = twoStepSequence(autoAdvance = false)
        val restored = TimerEngine.restore(seq, adjusted, nowEpochMs = jumpedNowEpoch)
        assertEquals(RunState.AwaitingUser(nextStepIndex = 1), restored.state)
        assertEquals(
            listOf(
                TimerEffect.Notify(
                    kind = NotificationKind.MISSED_ALARM,
                    stepIndex = 0,
                    stepLabel = "Denature",
                    lateByMs = 120_000L
                )
            ),
            restored.effects
        )
    }

    @Test
    fun `reconcileWallClock falls back to wall clock after reboot when boot count changes`() {
        val running = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 600_000L)
        val oldBootAnchor = MonotonicAnchor(endsAtElapsedMs = 700_000L, bootCount = 12)

        // After reboot: bootCount incremented to 13 and elapsedRealtime reset to 15s; 2 min wall time elapsed
        val nowEpoch = t0 + 120_000L
        val rec = TimerEngine.reconcileWallClock(
            state = running,
            anchor = oldBootAnchor,
            nowEpochMs = nowEpoch,
            nowElapsedMs = 15_000L,
            currentBootCount = 13
        )

        assertFalse(rec.adjustedForClockJump)
        assertEquals(running, rec.state)
        assertEquals(MonotonicAnchor(endsAtElapsedMs = 15_000L + 480_000L, bootCount = 13), rec.refreshedAnchor)
    }

    @Test
    fun `reconcileWallClock handles legacy null anchor and non-running states cleanly`() {
        val running = RunState.Running(stepIndex = 0, endsAtEpochMs = t0 + 60_000L)
        val recLegacy = TimerEngine.reconcileWallClock(
            state = running,
            anchor = null,
            nowEpochMs = t0 + 10_000L,
            nowElapsedMs = 5_000L,
            currentBootCount = 7
        )
        assertFalse(recLegacy.adjustedForClockJump)
        assertEquals(running, recLegacy.state)
        assertEquals(MonotonicAnchor(endsAtElapsedMs = 55_000L, bootCount = 7), recLegacy.refreshedAnchor)

        val paused = RunState.Paused(stepIndex = 0, remainingMs = 40_000L)
        val recPaused = TimerEngine.reconcileWallClock(
            state = paused,
            anchor = MonotonicAnchor(endsAtElapsedMs = 999_000L, bootCount = 7),
            nowEpochMs = t0 + 10_000L,
            nowElapsedMs = 5_000L,
            currentBootCount = 7
        )
        assertFalse(recPaused.adjustedForClockJump)
        assertEquals(paused, recPaused.state)
        assertNull(recPaused.refreshedAnchor)
    }
}
