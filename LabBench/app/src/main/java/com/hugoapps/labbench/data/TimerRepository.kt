package com.hugoapps.labbench.data

import android.content.ContentValues
import com.hugoapps.labbench.domain.timers.RunState
import com.hugoapps.labbench.domain.timers.TimerSequence
import com.hugoapps.labbench.domain.timers.TimerStep
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class ActiveTimerInstance(
    val instanceId: Long,
    val sequence: TimerSequence,
    val state: RunState,
    val anchorElapsedRealtimeMs: Long? = null,
    val anchorBootCount: Int? = null
)

class TimerRepository(private val database: LabBenchDatabase) {

    private val _sequences = MutableStateFlow<List<TimerSequence>>(emptyList())
    val sequences: StateFlow<List<TimerSequence>> = _sequences.asStateFlow()

    private val _activeTimers = MutableStateFlow<List<ActiveTimerInstance>>(emptyList())
    val activeTimers: StateFlow<List<ActiveTimerInstance>> = _activeTimers.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        _sequences.value = querySequences()
        _activeTimers.value = loadActiveTimersSync()
    }

    fun saveSequence(id: Long?, name: String, autoAdvance: Boolean, steps: List<TimerStep>): Long {
        val db = database.writableDatabase
        db.beginTransaction()
        return try {
            val savedId = if (id == null || id <= 0L) {
                LabBenchDatabase.insertSequenceInternal(db, name, autoAdvance, steps)
            } else {
                val sv = ContentValues().apply {
                    put("name", name)
                    put("auto_advance", if (autoAdvance) 1 else 0)
                }
                db.update("timer_sequences", sv, "id = ?", arrayOf(id.toString()))
                db.delete("timer_steps", "sequence_id = ?", arrayOf(id.toString()))
                steps.forEachIndexed { idx, step ->
                    val stepCv = ContentValues().apply {
                        put("sequence_id", id)
                        put("position", idx)
                        put("label", step.label)
                        put("duration_ms", step.durationMs)
                        if (step.preAlertMs != null) {
                            put("pre_alert_ms", step.preAlertMs)
                        }
                    }
                    db.insert("timer_steps", null, stepCv)
                }
                id
            }
            db.setTransactionSuccessful()
            savedId
        } finally {
            db.endTransaction()
            _sequences.value = querySequences()
        }
    }

    fun deleteSequence(id: Long) {
        database.writableDatabase.delete("timer_sequences", "id = ?", arrayOf(id.toString()))
        _sequences.value = querySequences()
    }

    fun insertActiveTimer(
        sequence: TimerSequence,
        state: RunState,
        anchorElapsedRealtimeMs: Long? = null,
        anchorBootCount: Int? = null
    ): ActiveTimerInstance {
        val db = database.writableDatabase
        val cv = buildActiveTimerValues(sequence, state, anchorElapsedRealtimeMs, anchorBootCount)
        val instanceId = db.insert("active_timers", null, cv)
        val instance = ActiveTimerInstance(
            instanceId = instanceId,
            sequence = sequence,
            state = state,
            anchorElapsedRealtimeMs = anchorElapsedRealtimeMs,
            anchorBootCount = anchorBootCount
        )
        _activeTimers.value = loadActiveTimersSync()
        return instance
    }

    fun updateActiveTimer(
        instanceId: Long,
        sequence: TimerSequence,
        state: RunState,
        anchorElapsedRealtimeMs: Long? = null,
        anchorBootCount: Int? = null
    ) {
        val db = database.writableDatabase
        val cv = buildActiveTimerValues(sequence, state, anchorElapsedRealtimeMs, anchorBootCount)
        db.update("active_timers", cv, "instance_id = ?", arrayOf(instanceId.toString()))
        _activeTimers.value = loadActiveTimersSync()
    }

    fun deleteActiveTimer(instanceId: Long) {
        database.writableDatabase.delete("active_timers", "instance_id = ?", arrayOf(instanceId.toString()))
        _activeTimers.value = loadActiveTimersSync()
    }

    fun getActiveTimer(instanceId: Long): ActiveTimerInstance? =
        loadActiveTimersSync().firstOrNull { it.instanceId == instanceId }

    fun loadActiveTimersSync(): List<ActiveTimerInstance> {
        val db = database.readableDatabase
        val list = mutableListOf<ActiveTimerInstance>()
        db.rawQuery(
            """
            SELECT instance_id, sequence_id, sequence_name, auto_advance, steps_json,
                   state_type, step_index, ends_at_epoch_ms, remaining_ms, pre_alert_fired,
                   anchor_elapsed_ms, anchor_boot_count
            FROM active_timers
            ORDER BY instance_id ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) {
                val instanceId = c.getLong(0)
                val seqId = c.getLong(1)
                val seqName = c.getString(2)
                val autoAdvance = c.getInt(3) == 1
                val steps = deserializeSteps(c.getString(4))
                if (steps.isEmpty()) continue
                val stateType = c.getString(5)
                val stepIndex = c.getInt(6).coerceIn(0, steps.lastIndex)
                val endsAt = c.getLong(7)
                val remaining = c.getLong(8)
                val preAlertFired = c.getInt(9) == 1
                val anchorElapsedMs = if (c.isNull(10)) null else c.getLong(10)
                val anchorBootCount = if (c.isNull(11)) null else c.getInt(11)

                val state: RunState = when (stateType) {
                    STATE_RUNNING -> RunState.Running(stepIndex, endsAt, preAlertFired)
                    STATE_PAUSED -> RunState.Paused(stepIndex, remaining, preAlertFired)
                    STATE_AWAITING -> RunState.AwaitingUser(stepIndex)
                    else -> RunState.Finished
                }
                if (state != RunState.Finished) {
                    list.add(
                        ActiveTimerInstance(
                            instanceId = instanceId,
                            sequence = TimerSequence(seqId, seqName, steps, autoAdvance),
                            state = state,
                            anchorElapsedRealtimeMs = anchorElapsedMs,
                            anchorBootCount = anchorBootCount
                        )
                    )
                }
            }
        }
        return list
    }

    private fun querySequences(): List<TimerSequence> {
        val db = database.readableDatabase
        val result = mutableListOf<TimerSequence>()
        db.rawQuery("SELECT id, name, auto_advance FROM timer_sequences ORDER BY id ASC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1)
                val autoAdvance = c.getInt(2) == 1
                val steps = querySteps(db, id)
                if (steps.isNotEmpty()) {
                    result.add(TimerSequence(id, name, steps, autoAdvance))
                }
            }
        }
        return result
    }

    private fun querySteps(db: android.database.sqlite.SQLiteDatabase, sequenceId: Long): List<TimerStep> {
        val steps = mutableListOf<TimerStep>()
        db.rawQuery(
            "SELECT label, duration_ms, pre_alert_ms FROM timer_steps WHERE sequence_id = ? ORDER BY position ASC",
            arrayOf(sequenceId.toString())
        ).use { c ->
            while (c.moveToNext()) {
                val label = c.getString(0)
                val durationMs = c.getLong(1)
                val preAlertMs = if (c.isNull(2)) null else c.getLong(2)
                val safePreAlert = preAlertMs?.takeIf { it in 1 until durationMs }
                if (durationMs > 0L) {
                    steps.add(TimerStep(label = label, durationMs = durationMs, preAlertMs = safePreAlert))
                }
            }
        }
        return steps
    }

    private fun buildActiveTimerValues(
        sequence: TimerSequence,
        state: RunState,
        anchorElapsedRealtimeMs: Long?,
        anchorBootCount: Int?
    ): ContentValues {
        val stateType: String
        var stepIndex = 0
        var endsAt = 0L
        var remaining = 0L
        var preAlertFired = false

        when (state) {
            is RunState.Running -> {
                stateType = STATE_RUNNING
                stepIndex = state.stepIndex
                endsAt = state.endsAtEpochMs
                preAlertFired = state.preAlertFired
            }
            is RunState.Paused -> {
                stateType = STATE_PAUSED
                stepIndex = state.stepIndex
                remaining = state.remainingMs
                preAlertFired = state.preAlertFired
            }
            is RunState.AwaitingUser -> {
                stateType = STATE_AWAITING
                stepIndex = state.nextStepIndex
            }
            RunState.Finished -> {
                stateType = STATE_FINISHED
            }
        }

        return ContentValues().apply {
            put("sequence_id", sequence.id)
            put("sequence_name", sequence.name)
            put("auto_advance", if (sequence.autoAdvance) 1 else 0)
            put("steps_json", serializeSteps(sequence.steps))
            put("state_type", stateType)
            put("step_index", stepIndex)
            put("ends_at_epoch_ms", endsAt)
            put("remaining_ms", remaining)
            put("pre_alert_fired", if (preAlertFired) 1 else 0)
            if (state is RunState.Running && anchorElapsedRealtimeMs != null && anchorBootCount != null) {
                put("anchor_elapsed_ms", anchorElapsedRealtimeMs)
                put("anchor_boot_count", anchorBootCount)
            } else {
                putNull("anchor_elapsed_ms")
                putNull("anchor_boot_count")
            }
        }
    }

    private fun serializeSteps(steps: List<TimerStep>): String {
        val arr = JSONArray()
        for (s in steps) {
            val obj = JSONObject()
            obj.put("label", s.label)
            obj.put("durationMs", s.durationMs)
            if (s.preAlertMs != null) {
                obj.put("preAlertMs", s.preAlertMs)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun deserializeSteps(json: String): List<TimerStep> {
        val arr = JSONArray(json)
        val out = mutableListOf<TimerStep>()
        for (i in 0 until arr.length()) {
            val obj = arr.getJSONObject(i)
            val label = obj.getString("label")
            val durationMs = obj.getLong("durationMs")
            val preAlertMs = if (obj.has("preAlertMs") && !obj.isNull("preAlertMs")) {
                obj.getLong("preAlertMs").takeIf { it in 1 until durationMs }
            } else {
                null
            }
            if (durationMs > 0L) {
                out.add(TimerStep(label, durationMs, preAlertMs))
            }
        }
        return out
    }

    companion object {
        private const val STATE_RUNNING = "RUNNING"
        private const val STATE_PAUSED = "PAUSED"
        private const val STATE_AWAITING = "AWAITING"
        private const val STATE_FINISHED = "FINISHED"
    }
}
