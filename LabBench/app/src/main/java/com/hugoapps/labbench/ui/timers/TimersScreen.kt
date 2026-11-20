package com.hugoapps.labbench.ui.timers

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hugoapps.labbench.R
import com.hugoapps.labbench.alarms.AlarmScheduler
import com.hugoapps.labbench.alarms.TimerCoordinator
import com.hugoapps.labbench.data.ActiveTimerInstance
import com.hugoapps.labbench.domain.timers.RunState
import com.hugoapps.labbench.domain.timers.TimerSequence
import com.hugoapps.labbench.ui.components.ErrorBanner
import com.hugoapps.labbench.ui.components.WarningBanner

@Composable
fun TimersScreen(
    viewModel: TimersViewModel,
    alarmScheduler: AlarmScheduler,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var showQuickTimerDialog by rememberSaveable { mutableStateOf(false) }
    var editingSequenceId by rememberSaveable { mutableStateOf<Long?>(null) }
    var deletingSequenceId by rememberSaveable { mutableStateOf<Long?>(null) }
    var creatingSequence by rememberSaveable { mutableStateOf(false) }
    var showExactAlarmDialog by rememberSaveable { mutableStateOf(false) }
    val editingSequence = editingSequenceId?.let { id -> state.sequences.firstOrNull { it.id == id } }
    val deletingSequence = deletingSequenceId?.let { id -> state.sequences.firstOrNull { it.id == id } }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    // Refresh permission status every time the user returns from system settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestNotificationsIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !state.notificationsAllowed) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Persistent red banner when SCHEDULE_EXACT_ALARM is denied (SPEC §5.3)
            if (!state.exactAlarmsAllowed) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showExactAlarmDialog = true },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_warning),
                            contentDescription = "Exact alarms disabled",
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Timers may be late by several minutes — tap to fix exact alarms.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (!state.notificationsAllowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { requestNotificationsIfNeeded() },
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.tertiary
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_warning),
                            contentDescription = "Notifications disabled",
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Notifications are off — tap to allow timer alerts.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            if (state.limitReachedWarning) {
                WarningBanner(
                    title = "Parallel timer limit (${TimerCoordinator.MAX_PARALLEL_TIMERS})",
                    message = "Stop a running timer before starting another."
                )
            }

            // Active timers section
            Text(
                text = "Active Timers (${state.activeTimers.size}/${TimerCoordinator.MAX_PARALLEL_TIMERS})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }
            )

            if (state.activeTimers.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Text(
                        text = "No active timers. Start a saved sequence below or tap Quick Timer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                state.activeTimers.forEach { timer ->
                    ActiveTimerCard(
                        timer = timer,
                        nowEpochMs = state.nowEpochMs,
                        onPause = { viewModel.pause(timer.instanceId) },
                        onResume = { viewModel.resume(timer.instanceId) },
                        onAddMinute = { viewModel.addOneMinute(timer.instanceId) },
                        onStartNext = { viewModel.startNextStep(timer.instanceId) },
                        onStop = { viewModel.stop(timer.instanceId) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Saved sequences header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Saved Sequences",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                TextButton(onClick = { creatingSequence = true }) {
                    Text("+ New Sequence")
                }
            }

            state.sequences.forEach { seq ->
                SequenceCard(
                    sequence = seq,
                    onStart = {
                        requestNotificationsIfNeeded()
                        viewModel.startSequence(seq)
                    },
                    onEdit = { editingSequenceId = seq.id },
                    onDelete = { deletingSequenceId = seq.id }
                )
            }

            Spacer(modifier = Modifier.height(88.dp))
        }

        ExtendedFloatingActionButton(
            onClick = {
                requestNotificationsIfNeeded()
                showQuickTimerDialog = true
            },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = null
                )
            },
            text = { Text("Quick Timer") },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
        )
    }

    if (showQuickTimerDialog) {
        QuickTimerDialog(
            onDismiss = { showQuickTimerDialog = false },
            onStart = { label, durationMs ->
                viewModel.startQuickTimer(label, durationMs)
                showQuickTimerDialog = false
            }
        )
    }

    if (creatingSequence) {
        SequenceEditorDialog(
            initial = null,
            onDismiss = { creatingSequence = false },
            onSave = { id, name, autoAdvance, steps ->
                viewModel.saveSequence(id, name, autoAdvance, steps)
                creatingSequence = false
            }
        )
    }

    editingSequence?.let { seq ->
        SequenceEditorDialog(
            initial = seq,
            onDismiss = { editingSequenceId = null },
            onSave = { id, name, autoAdvance, steps ->
                viewModel.saveSequence(id, name, autoAdvance, steps)
                editingSequenceId = null
            }
        )
    }

    if (showExactAlarmDialog) {
        ExactAlarmRationaleDialog(
            onOpenSettings = {
                showExactAlarmDialog = false
                alarmScheduler.buildRequestExactAlarmIntent()?.let { context.startActivity(it) }
            },
            onDismiss = { showExactAlarmDialog = false }
        )
    }

    deletingSequence?.let { seq ->
        AlertDialog(
            onDismissRequest = { deletingSequenceId = null },
            title = { Text("Delete Sequence?") },
            text = { Text("Remove '${seq.name}' permanently?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSequence(seq.id)
                        deletingSequenceId = null
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingSequenceId = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ActiveTimerCard(
    timer: ActiveTimerInstance,
    nowEpochMs: Long,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onAddMinute: () -> Unit,
    onStartNext: () -> Unit,
    onStop: () -> Unit
) {
    val isAwaiting = timer.state is RunState.AwaitingUser
    val containerColor = if (isAwaiting) {
        MaterialTheme.colorScheme.tertiaryContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val contentColor = if (isAwaiting) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor, contentColor = contentColor)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = timer.sequence.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val subtitle = when (val s = timer.state) {
                        is RunState.Running -> {
                            val step = timer.sequence.steps[s.stepIndex]
                            "Step ${s.stepIndex + 1}/${timer.sequence.steps.size} · ${step.label}"
                        }
                        is RunState.Paused -> {
                            val step = timer.sequence.steps[s.stepIndex]
                            "Paused · Step ${s.stepIndex + 1}/${timer.sequence.steps.size} · ${step.label}"
                        }
                        is RunState.AwaitingUser -> {
                            val nextStep = timer.sequence.steps[s.nextStepIndex]
                            "Ready for Step ${s.nextStepIndex + 1}/${timer.sequence.steps.size}: ${nextStep.label}"
                        }
                        RunState.Finished -> "Finished"
                    }
                    Text(text = subtitle, style = MaterialTheme.typography.bodyMedium)
                }
            }

            val clockText = when (val s = timer.state) {
                is RunState.Running -> formatDurationClock(s.endsAtEpochMs - nowEpochMs)
                is RunState.Paused -> formatDurationClock(s.remainingMs)
                is RunState.AwaitingUser -> "STEP DONE"
                RunState.Finished -> "00:00"
            }

            Text(
                text = clockText,
                style = MaterialTheme.typography.displaySmall
            )

            // Large glove-friendly controls (>= 56 dp height per SPEC §7) with TalkBack labels
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                when (timer.state) {
                    is RunState.Running -> {
                        Button(
                            onClick = onPause,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Pause ${timer.sequence.name}" }
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_pause), contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pause", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onAddMinute,
                            modifier = Modifier
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Add 1 minute to ${timer.sequence.name}" }
                        ) {
                            Text("+1m", maxLines = 1, softWrap = false)
                        }
                    }
                    is RunState.Paused -> {
                        Button(
                            onClick = onResume,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Resume ${timer.sequence.name}" }
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_play), contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Resume", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        FilledTonalButton(
                            onClick = onAddMinute,
                            modifier = Modifier
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Add 1 minute to ${timer.sequence.name}" }
                        ) {
                            Text("+1m", maxLines = 1, softWrap = false)
                        }
                    }
                    is RunState.AwaitingUser -> {
                        Button(
                            onClick = onStartNext,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 56.dp)
                                .semantics { contentDescription = "Start next step of ${timer.sequence.name}" }
                        ) {
                            Icon(painter = painterResource(R.drawable.ic_play), contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Start Next", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    RunState.Finished -> Unit
                }

                OutlinedButton(
                    onClick = onStop,
                    modifier = Modifier
                        .heightIn(min = 56.dp)
                        .semantics { contentDescription = "Stop ${timer.sequence.name}" }
                ) {
                    Icon(painter = painterResource(R.drawable.ic_stop), contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun SequenceCard(
    sequence: TimerSequence,
    onStart: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val totalMs = sequence.steps.sumOf { it.durationMs }
    val stepSummary = sequence.steps.joinToString(" → ") { step ->
        "${step.label} (${formatDurationClock(step.durationMs)})"
    }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(sequence.name, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "${sequence.steps.size} steps · Total ${formatDurationClock(totalMs)} · " +
                            if (sequence.autoAdvance) "Auto-advance" else "Wait per step",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(painter = painterResource(R.drawable.ic_edit), contentDescription = "Edit sequence")
                }
                IconButton(onClick = onDelete) {
                    Icon(painter = painterResource(R.drawable.ic_delete), contentDescription = "Delete sequence")
                }
            }
            Text(
                text = stepSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(painter = painterResource(R.drawable.ic_play), contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Start Sequence")
            }
        }
    }
}
