package com.hugoapps.labbench.ui.timers

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hugoapps.labbench.R
import com.hugoapps.labbench.domain.timers.TimerSequence
import com.hugoapps.labbench.domain.timers.TimerStep
import com.hugoapps.labbench.ui.components.ErrorBanner

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickTimerDialog(
    onDismiss: () -> Unit,
    onStart: (label: String, durationMs: Long) -> Unit
) {
    var label by rememberSaveable { mutableStateOf("") }
    var minutesText by rememberSaveable { mutableStateOf("5") }
    var secondsText by rememberSaveable { mutableStateOf("0") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick Timer") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                error?.let { ErrorBanner(message = it) }

                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Label (optional)") },
                    placeholder = { Text("e.g. Incubation, Spin, Digest") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(1, 2, 5, 10, 15, 30, 60).forEach { mins ->
                        FilterChip(
                            selected = minutesText == mins.toString() && (secondsText == "0" || secondsText.isBlank()),
                            onClick = {
                                minutesText = mins.toString()
                                secondsText = "0"
                            },
                            label = { Text("${mins}m") }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minutesText,
                        onValueChange = { minutesText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Minutes") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = secondsText,
                        onValueChange = { secondsText = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Seconds") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val mins = minutesText.toLongOrNull() ?: 0L
                    val secs = secondsText.toLongOrNull() ?: 0L
                    val totalMs = (mins * 60L + secs) * 1000L
                    if (totalMs <= 0L) {
                        error = "Enter a duration greater than 0 seconds."
                        return@Button
                    }
                    onStart(label.ifBlank { "${mins}m ${if (secs > 0) "${secs}s " else ""}Timer".trim() }, totalMs)
                }
            ) {
                Text("Start")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private data class EditableStep(
    val id: Long,
    val label: String,
    val minutesText: String,
    val secondsText: String,
    val preAlertMinText: String
)

private val EditableStepsSaver = listSaver<SnapshotStateList<EditableStep>, Any>(
    save = { list ->
        buildList {
            list.forEach { s ->
                add(s.id)
                add(s.label)
                add(s.minutesText)
                add(s.secondsText)
                add(s.preAlertMinText)
            }
        }
    },
    restore = { flat ->
        mutableStateListOf<EditableStep>().apply {
            var i = 0
            while (i + 4 < flat.size) {
                add(
                    EditableStep(
                        id = flat[i] as Long,
                        label = flat[i + 1] as String,
                        minutesText = flat[i + 2] as String,
                        secondsText = flat[i + 3] as String,
                        preAlertMinText = flat[i + 4] as String
                    )
                )
                i += 5
            }
        }
    }
)

@Composable
fun SequenceEditorDialog(
    initial: TimerSequence?,
    onDismiss: () -> Unit,
    onSave: (id: Long?, name: String, autoAdvance: Boolean, steps: List<TimerStep>) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var autoAdvance by rememberSaveable { mutableStateOf(initial?.autoAdvance ?: false) }
    var nextId by rememberSaveable { mutableStateOf(100L) }
    val steps = rememberSaveable(saver = EditableStepsSaver) {
        mutableStateListOf<EditableStep>().apply {
            val source = initial?.steps ?: listOf(
                TimerStep("Step 1", 5 * 60_000L)
            )
            source.forEachIndexed { idx, s ->
                val totalSec = s.durationMs / 1000L
                val mins = totalSec / 60L
                val secs = totalSec % 60L
                val preMin = s.preAlertMs?.let { (it / 60_000L).toString() } ?: ""
                add(EditableStep(idx.toLong(), s.label, mins.toString(), secs.toString(), preMin))
            }
        }
    }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Timer Sequence" else "Edit Sequence") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                error?.let { ErrorBanner(message = it) }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Sequence Name") },
                    placeholder = { Text("e.g. Western Blot Blocking & Wash") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("When a step ends", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (autoAdvance) "Auto-start next step immediately" else "Wait for me (recommended at the bench)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoAdvance,
                        onCheckedChange = { autoAdvance = it }
                    )
                }

                steps.forEachIndexed { idx, item ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = item.label,
                                    onValueChange = { steps[idx] = item.copy(label = it) },
                                    label = { Text("Step ${idx + 1} Label") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                                if (steps.size > 1) {
                                    IconButton(onClick = { steps.removeAt(idx) }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_delete),
                                            contentDescription = "Delete step"
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedTextField(
                                    value = item.minutesText,
                                    onValueChange = { steps[idx] = item.copy(minutesText = it.filter(Char::isDigit)) },
                                    label = { Text("Min") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = item.secondsText,
                                    onValueChange = { steps[idx] = item.copy(secondsText = it.filter(Char::isDigit)) },
                                    label = { Text("Sec") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = item.preAlertMinText,
                                    onValueChange = { steps[idx] = item.copy(preAlertMinText = it.filter(Char::isDigit)) },
                                    label = { Text("Pre (m)") },
                                    placeholder = { Text("opt") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                OutlinedButton(
                    onClick = {
                        nextId += 1
                        steps.add(EditableStep(nextId, "Step ${steps.size + 1}", "5", "0", ""))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(6.dp))
                    Text("Add Step")
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim()
                    if (cleanName.isEmpty()) {
                        error = "Sequence name cannot be empty."
                        return@Button
                    }
                    val built = mutableListOf<TimerStep>()
                    for ((i, s) in steps.withIndex()) {
                        val mins = s.minutesText.toLongOrNull() ?: 0L
                        val secs = s.secondsText.toLongOrNull() ?: 0L
                        val durMs = (mins * 60L + secs) * 1000L
                        if (durMs <= 0L) {
                            error = "Step ${i + 1} must be longer than 0 seconds."
                            return@Button
                        }
                        val preMin = s.preAlertMinText.toLongOrNull()
                        val preMs = if (preMin != null && preMin > 0L) {
                            val candidate = preMin * 60_000L
                            if (candidate >= durMs) {
                                error = "Step ${i + 1} pre-alert must be shorter than the step duration."
                                return@Button
                            }
                            candidate
                        } else {
                            null
                        }
                        built.add(
                            TimerStep(
                                label = s.label.trim().ifEmpty { "Step ${i + 1}" },
                                durationMs = durMs,
                                preAlertMs = preMs
                            )
                        )
                    }
                    onSave(initial?.id, cleanName, autoAdvance, built)
                }
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun ExactAlarmRationaleDialog(
    onOpenSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Allow Exact Lab Alarms") },
        text = {
            Text(
                "Android 14+ pauses background timers during battery saving (Doze) unless " +
                    "Alarms & reminders is allowed for LabBench. Enabling it ensures incubations " +
                    "and spins alert you on the exact second even with the screen off."
            )
        },
        confirmButton = {
            Button(onClick = onOpenSettings) { Text("Open Settings") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Not now") }
        }
    )
}
