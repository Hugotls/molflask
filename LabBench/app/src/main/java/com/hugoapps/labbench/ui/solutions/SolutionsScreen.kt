package com.hugoapps.labbench.ui.solutions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hugoapps.labbench.domain.solutions.DilutionField
import com.hugoapps.labbench.domain.solutions.DilutionResult
import com.hugoapps.labbench.domain.solutions.SolutionField
import com.hugoapps.labbench.domain.solutions.SolutionResult
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.DisplayFormatter
import com.hugoapps.labbench.domain.units.MassUnit
import com.hugoapps.labbench.domain.units.VolumeUnit
import com.hugoapps.labbench.ui.components.CopyButton
import com.hugoapps.labbench.ui.components.ErrorBanner
import com.hugoapps.labbench.ui.components.NumberWithUnitField
import com.hugoapps.labbench.ui.components.WarningBanner

private val POWDER_CONC_UNITS = ConcentrationUnit.entries.filter { !it.isDimensionless }
private val ALL_CONC_UNITS = ConcentrationUnit.entries

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SolutionsScreen(
    viewModel: SolutionsViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SolutionsMode.entries.forEachIndexed { index, mode ->
                SegmentedButton(
                    selected = state.mode == mode,
                    onClick = { viewModel.setMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index, SolutionsMode.entries.size)
                ) {
                    Text(
                        text = mode.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        when (state.mode) {
            SolutionsMode.POWDER -> PowderSolverSection(
                form = state.powderForm,
                result = state.powderResult,
                inputError = state.powderInputError,
                viewModel = viewModel
            )
            SolutionsMode.DILUTE -> DiluteSolverSection(
                form = state.diluteForm,
                result = state.diluteResult,
                inputError = state.diluteInputError,
                viewModel = viewModel
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun PowderSolverSection(
    form: PowderFormState,
    result: SolutionResult?,
    inputError: String?,
    viewModel: SolutionsViewModel
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "Fill any 3 fields to solve the 4th",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = viewModel::clearPowder) {
            Text("Clear all")
        }
    }

    // Live result card at top so user doesn't have to scroll past keyboard to see answer
    if (inputError != null) {
        ErrorBanner(message = inputError)
    } else if (result is SolutionResult.Error) {
        ErrorBanner(message = result.message)
    } else if (result is SolutionResult.Success) {
        PowderResultCard(result)
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Text(
                text = "Example: NaCl (MW 58.44), 1 M, 500 mL → weigh 29.22 g.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    NumberWithUnitField(
        label = "Mass (m)",
        value = form.massText,
        onValueChange = viewModel::updatePowderMass,
        selectedUnit = form.massUnit,
        units = MassUnit.entries,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updatePowderMassUnit
    )

    NumberWithUnitField(
        label = "Concentration (C)",
        value = form.concText,
        onValueChange = viewModel::updatePowderConc,
        selectedUnit = form.concUnit,
        units = POWDER_CONC_UNITS,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updatePowderConcUnit
    )

    NumberWithUnitField(
        label = "Final Volume (V)",
        value = form.volumeText,
        onValueChange = viewModel::updatePowderVolume,
        selectedUnit = form.volumeUnit,
        units = VolumeUnit.entries,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updatePowderVolumeUnit
    )

    val mwOptionalForMassConc = form.concUnit.isMassPerVolume
    OutlinedTextField(
        value = form.mwText,
        onValueChange = viewModel::updatePowderMw,
        label = {
            Text(
                if (mwOptionalForMassConc) "Molecular Weight — g/mol (ignored for mass conc.)"
                else "Molecular Weight (g/mol)"
            )
        },
        placeholder = { Text("e.g. 58.44 for NaCl") },
        supportingText = {
            Text("Enter the MW of the form on the bottle (e.g. CaCl₂·2H₂O = 147.01).")
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = form.purityText,
        onValueChange = viewModel::updatePowderPurity,
        label = { Text("Reagent Purity (%)") },
        placeholder = { Text("100") },
        supportingText = { Text("Default 100%. Adjusts weigh mass upward as m / (purity/100).") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
private fun PowderResultCard(result: SolutionResult.Success) {
    val (label, formatted) = when (result.solvedField) {
        SolutionField.MASS -> "Weigh out (Mass)" to result.mass.format()
        SolutionField.CONCENTRATION -> "Resulting Concentration" to result.concentration.format()
        SolutionField.VOLUME -> "Target Final Volume" to result.volume.format()
        SolutionField.MOLECULAR_WEIGHT -> {
            val mw = result.molecularWeightGPerMol ?: 0.0
            "Molecular Weight" to "${DisplayFormatter.formatNumber(mw)} g/mol"
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = formatted,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                CopyButton(textToCopy = formatted, label = label)
            }
            Text(
                text = "Dissolve ${result.mass.format()} and bring to final volume ${result.volume.format()} (q.s.).",
                style = MaterialTheme.typography.bodyMedium
            )
            if (result.mwIgnored) {
                Text(
                    text = "Note: Molecular weight is not required for mass/volume concentrations and was ignored.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (result.purityPercent < 100.0) {
                Text(
                    text = "Corrected for ${DisplayFormatter.formatNumber(result.purityPercent)}% purity.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
}

@Composable
private fun DiluteSolverSection(
    form: DiluteFormState,
    result: DilutionResult?,
    inputError: String?,
    viewModel: SolutionsViewModel
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "C₁V₁ = C₂V₂ — fill any 3 fields",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = viewModel::clearDilute) {
            Text("Clear all")
        }
    }

    if (inputError != null) {
        ErrorBanner(message = inputError)
    } else if (result is DilutionResult.Error) {
        ErrorBanner(message = result.message)
    } else if (result is DilutionResult.Success) {
        DiluteResultCard(result)
        result.warning?.let { warn ->
            WarningBanner(
                title = "Sub-pipettable volume (< ${DisplayFormatter.formatNumber(warn.pipettingFloorUl, 2)} µL)",
                message = warn.message
            )
        }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Text(
                text = "Example: 10X → 1X in 500 mL → 50 mL stock + 450 mL diluent.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(12.dp)
            )
        }
    }

    NumberWithUnitField(
        label = "Stock Concentration (C₁)",
        value = form.c1Text,
        onValueChange = viewModel::updateDiluteC1,
        selectedUnit = form.c1Unit,
        units = ALL_CONC_UNITS,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updateDiluteC1Unit
    )

    NumberWithUnitField(
        label = "Stock Volume to take (V₁)",
        value = form.v1Text,
        onValueChange = viewModel::updateDiluteV1,
        selectedUnit = form.v1Unit,
        units = VolumeUnit.entries,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updateDiluteV1Unit
    )

    NumberWithUnitField(
        label = "Final Concentration (C₂)",
        value = form.c2Text,
        onValueChange = viewModel::updateDiluteC2,
        selectedUnit = form.c2Unit,
        units = ALL_CONC_UNITS,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updateDiluteC2Unit
    )

    NumberWithUnitField(
        label = "Final Total Volume (V₂)",
        value = form.v2Text,
        onValueChange = viewModel::updateDiluteV2,
        selectedUnit = form.v2Unit,
        units = VolumeUnit.entries,
        unitLabel = { it.symbol },
        onUnitSelected = viewModel::updateDiluteV2Unit
    )

    val crossesMolarAndMass = (form.c1Unit.isMolar && form.c2Unit.isMassPerVolume) ||
        (form.c1Unit.isMassPerVolume && form.c2Unit.isMolar)
    if (crossesMolarAndMass || form.mwText.isNotEmpty()) {
        OutlinedTextField(
            value = form.mwText,
            onValueChange = viewModel::updateDiluteMw,
            label = { Text("Molecular Weight (g/mol) — required to convert molar ↔ mass") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DiluteResultCard(result: DilutionResult.Success) {
    val (solvedLabel, solvedValue) = when (result.solvedField) {
        DilutionField.V1 -> "Take Stock (V₁)" to result.v1.format()
        DilutionField.V2 -> "Final Volume (V₂)" to result.v2.format()
        DilutionField.C1 -> "Required Stock (C₁)" to result.c1.format()
        DilutionField.C2 -> "Final Concentration (C₂)" to result.c2.format()
    }
    val diluentFormatted = result.diluentVolume.format()
    val copySummary = "Take ${result.v1.format()} stock + $diluentFormatted diluent (total ${result.v2.format()})"

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(solvedLabel, style = MaterialTheme.typography.labelLarge)
                    Text(
                        text = solvedValue,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                CopyButton(textToCopy = copySummary, label = "Dilution recipe")
            }
            Text(
                text = "Add Diluent (V₂ − V₁): $diluentFormatted",
                style = MaterialTheme.typography.titleMedium
            )
        }
    }
}
