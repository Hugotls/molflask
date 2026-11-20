package com.hugoapps.labbench.ui.mastermix

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hugoapps.labbench.R
import com.hugoapps.labbench.domain.mastermix.MasterMixResult
import com.hugoapps.labbench.domain.mastermix.MixRow
import com.hugoapps.labbench.domain.units.DisplayFormatter
import com.hugoapps.labbench.ui.components.CopyButton
import com.hugoapps.labbench.ui.components.ErrorBanner
import com.hugoapps.labbench.ui.components.WarningBanner

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MasterMixScreen(
    viewModel: MasterMixViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var templateMenuExpanded by remember { mutableStateOf(false) }
    var editingExisting by rememberSaveable { mutableStateOf(false) }
    var creatingNew by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteTemplate by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Template picker + actions
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { templateMenuExpanded = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
            ) {
                val title = state.selectedTemplate?.template?.name ?: "Select Template"
                val rxnVol = state.selectedTemplate?.template?.reactionVolumeUl?.let {
                    " (${DisplayFormatter.formatNumber(it, 2)} µL)"
                } ?: ""
                Text(
                    text = "$title$rxnVol  ▾",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(
                expanded = templateMenuExpanded,
                onDismissRequest = { templateMenuExpanded = false }
            ) {
                state.templates.forEach { item ->
                    DropdownMenuItem(
                        text = { Text(item.template.name) },
                        onClick = {
                            viewModel.selectTemplate(item.id)
                            templateMenuExpanded = false
                        }
                    )
                }
            }
        }

        if (state.selectedTemplate?.isBuiltIn == true) {
            Text(
                text = "Example — check your kit's manual",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TextButton(onClick = { editingExisting = true }) { Text("Edit") }
            TextButton(onClick = viewModel::duplicateSelected) { Text("Duplicate") }
            TextButton(onClick = { creatingNew = true }) { Text("+ New") }
            if (state.templates.size > 1) {
                TextButton(onClick = { confirmDeleteTemplate = true }) { Text("Delete") }
            }
        }

        // N reactions stepper (large glove-friendly >= 56 dp touch targets)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilledTonalButton(
                onClick = { viewModel.incrementReactions(-1) },
                enabled = state.reactions > 1,
                modifier = Modifier
                    .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
                    .semantics { contentDescription = "Decrease reactions" }
            ) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }
            OutlinedTextField(
                value = state.reactions.toString(),
                onValueChange = { txt ->
                    txt.filter { it.isDigit() }.toIntOrNull()?.let { viewModel.setReactions(it) }
                },
                label = { Text("Reactions (N)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = { viewModel.incrementReactions(1) },
                modifier = Modifier
                    .sizeIn(minWidth = 56.dp, minHeight = 56.dp)
                    .semantics { contentDescription = "Increase reactions" }
            ) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        }

        // Overage chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OveragePreset.entries.forEach { preset ->
                FilterChip(
                    selected = state.overagePreset == preset,
                    onClick = { viewModel.setOveragePreset(preset) },
                    label = { Text(preset.label) }
                )
            }
        }

        // Results
        when (val res = state.result) {
            null -> Text("Select or create a template to calculate your master mix.")
            is MasterMixResult.Error -> ErrorBanner(message = res.message)
            is MasterMixResult.Success -> MasterMixResultSection(res)
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (editingExisting && state.selectedTemplate != null) {
        val current = state.selectedTemplate!!
        TemplateEditorDialog(
            initialTemplate = current.template,
            onDismiss = { editingExisting = false },
            onSave = { updated ->
                viewModel.updateTemplate(current.id, updated)
                editingExisting = false
            }
        )
    }

    if (creatingNew) {
        TemplateEditorDialog(
            initialTemplate = null,
            onDismiss = { creatingNew = false },
            onSave = { created ->
                viewModel.createTemplate(created)
                creatingNew = false
            }
        )
    }

    if (confirmDeleteTemplate && state.selectedTemplate != null) {
        val current = state.selectedTemplate!!
        AlertDialog(
            onDismissRequest = { confirmDeleteTemplate = false },
            title = { Text("Delete Template?") },
            text = { Text("Remove '${current.template.name}' permanently?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSelected()
                        confirmDeleteTemplate = false
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteTemplate = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun MasterMixResultSection(result: MasterMixResult.Success) {
    // Summary banner with copy button
    val copyText = buildString {
        appendLine("${result.templateName} — N=${result.reactions} (N_eff=${DisplayFormatter.formatNumber(result.effectiveReactions, 2)})")
        result.rows.forEach { row ->
            val totalStr = row.masterMixTotalUl?.let { "${DisplayFormatter.formatNumber(it, 2)} µL" } ?: "per well"
            appendLine("• ${row.name}: ${DisplayFormatter.formatNumber(row.perReactionUl, 2)} µL/rxn | $totalStr")
        }
        appendLine(result.footerInstruction)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Total Master Mix: ${DisplayFormatter.formatNumber(result.totalMasterMixUl, 2)} µL",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = result.footerInstruction,
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Effective reactions (with overage): ${DisplayFormatter.formatNumber(result.effectiveReactions, 2)}",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            CopyButton(textToCopy = copyText, label = "Master mix table")
        }
    }

    // Table card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Component",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1.8f)
                )
                Text(
                    text = "1× (µL)",
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(0.9f)
                )
                Text(
                    text = "Mix (µL)",
                    style = MaterialTheme.typography.labelLarge,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1.0f)
                )
                Spacer(modifier = Modifier.width(24.dp))
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

            result.rows.forEach { row ->
                MixTableRow(row)
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
            }
            Text(
                text = "Values rounded for display; totals use full precision.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    // Pipetting-floor warnings (W1 / W2 with S1 / S2 suggestions)
    val warnedRows = result.rows.filter { it.warning != null }
    warnedRows.forEach { row ->
        val w = row.warning!!
        val advice = buildString {
            w.minReactionsMessage?.let { append(it) }
            w.preDilutionSuggestion?.let { s2 ->
                if (isNotEmpty()) append("\n")
                append(s2.message)
            }
            if (!row.dilutable && !row.addedPerWell) {
                if (isNotEmpty()) append("\n")
                append("Marked non-dilutable (e.g. glycerol enzyme): do not pre-dilute.")
            }
        }
        WarningBanner(
            title = "${row.name}: ${DisplayFormatter.formatNumber(w.volumeUl, 2)} µL < ${DisplayFormatter.formatNumber(w.pipettingFloorUl, 2)} µL floor",
            message = advice
        )
    }
}

@Composable
private fun MixTableRow(row: MixRow) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1.8f)) {
            Text(
                text = row.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (row.isWater) FontWeight.SemiBold else FontWeight.Normal
            )
            if (row.addedPerWell) {
                Text(
                    text = "added per well",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = DisplayFormatter.formatNumber(row.perReactionUl, 2),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(0.9f)
        )
        Text(
            text = row.masterMixTotalUl?.let { DisplayFormatter.formatNumber(it, 2) } ?: "—",
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold
            ),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.0f)
        )
        Box(
            modifier = Modifier.width(24.dp),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (row.warning != null) {
                Icon(
                    painter = painterResource(R.drawable.ic_warning),
                    contentDescription = "Below pipetting floor",
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
