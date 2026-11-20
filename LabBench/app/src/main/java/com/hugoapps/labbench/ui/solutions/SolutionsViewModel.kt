package com.hugoapps.labbench.ui.solutions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hugoapps.labbench.data.SettingsRepository
import com.hugoapps.labbench.domain.solutions.DilutionInput
import com.hugoapps.labbench.domain.solutions.DilutionResult
import com.hugoapps.labbench.domain.solutions.DilutionSolver
import com.hugoapps.labbench.domain.solutions.SolutionInput
import com.hugoapps.labbench.domain.solutions.SolutionResult
import com.hugoapps.labbench.domain.solutions.SolutionSolver
import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.Mass
import com.hugoapps.labbench.domain.units.MassUnit
import com.hugoapps.labbench.domain.units.NumberParser
import com.hugoapps.labbench.domain.units.ParseResult
import com.hugoapps.labbench.domain.units.Volume
import com.hugoapps.labbench.domain.units.VolumeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

enum class SolutionsMode(val label: String) {
    POWDER("Powder"),
    DILUTE("Dilute (C₁V₁)")
}

data class PowderFormState(
    val massText: String = "",
    val massUnit: MassUnit = MassUnit.G,
    val concText: String = "",
    val concUnit: ConcentrationUnit = ConcentrationUnit.M,
    val volumeText: String = "",
    val volumeUnit: VolumeUnit = VolumeUnit.ML,
    val mwText: String = "",
    val purityText: String = "100"
)

data class DiluteFormState(
    val c1Text: String = "",
    val c1Unit: ConcentrationUnit = ConcentrationUnit.X,
    val v1Text: String = "",
    val v1Unit: VolumeUnit = VolumeUnit.ML,
    val c2Text: String = "",
    val c2Unit: ConcentrationUnit = ConcentrationUnit.X,
    val v2Text: String = "",
    val v2Unit: VolumeUnit = VolumeUnit.ML,
    val mwText: String = ""
)

data class SolutionsUiState(
    val mode: SolutionsMode = SolutionsMode.POWDER,
    val powderForm: PowderFormState = PowderFormState(),
    val powderResult: SolutionResult? = null,
    val powderInputError: String? = null,
    val diluteForm: DiluteFormState = DiluteFormState(),
    val diluteResult: DilutionResult? = null,
    val diluteInputError: String? = null,
    val pipettingFloorUl: Double = 0.5
)

class SolutionsViewModel(
    settingsRepository: SettingsRepository
) : ViewModel() {

    private val _mode = MutableStateFlow(SolutionsMode.POWDER)
    private val _powder = MutableStateFlow(PowderFormState())
    private val _dilute = MutableStateFlow(DiluteFormState())

    val uiState: StateFlow<SolutionsUiState> = combine(
        _mode,
        _powder,
        _dilute,
        settingsRepository.settings
    ) { mode, powder, dilute, settings ->
        val (pRes, pErr) = evaluatePowder(powder)
        val (dRes, dErr) = evaluateDilute(dilute, settings.pipettingFloorUl)
        SolutionsUiState(
            mode = mode,
            powderForm = powder,
            powderResult = pRes,
            powderInputError = pErr,
            diluteForm = dilute,
            diluteResult = dRes,
            diluteInputError = dErr,
            pipettingFloorUl = settings.pipettingFloorUl
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SolutionsUiState()
    )

    fun setMode(mode: SolutionsMode) {
        _mode.value = mode
    }

    // Powder actions
    fun updatePowderMass(text: String) = _powder.update { it.copy(massText = text) }
    fun updatePowderMassUnit(unit: MassUnit) = _powder.update { it.copy(massUnit = unit) }
    fun updatePowderConc(text: String) = _powder.update { it.copy(concText = text) }
    fun updatePowderConcUnit(unit: ConcentrationUnit) = _powder.update { it.copy(concUnit = unit) }
    fun updatePowderVolume(text: String) = _powder.update { it.copy(volumeText = text) }
    fun updatePowderVolumeUnit(unit: VolumeUnit) = _powder.update { it.copy(volumeUnit = unit) }
    fun updatePowderMw(text: String) = _powder.update { it.copy(mwText = text) }
    fun updatePowderPurity(text: String) = _powder.update { it.copy(purityText = text) }
    fun clearPowder() {
        _powder.update {
            PowderFormState(
                massUnit = it.massUnit,
                concUnit = it.concUnit,
                volumeUnit = it.volumeUnit
            )
        }
    }

    // Dilute actions
    fun updateDiluteC1(text: String) = _dilute.update { it.copy(c1Text = text) }
    fun updateDiluteC1Unit(unit: ConcentrationUnit) = _dilute.update { it.copy(c1Unit = unit) }
    fun updateDiluteV1(text: String) = _dilute.update { it.copy(v1Text = text) }
    fun updateDiluteV1Unit(unit: VolumeUnit) = _dilute.update { it.copy(v1Unit = unit) }
    fun updateDiluteC2(text: String) = _dilute.update { it.copy(c2Text = text) }
    fun updateDiluteC2Unit(unit: ConcentrationUnit) = _dilute.update { it.copy(c2Unit = unit) }
    fun updateDiluteV2(text: String) = _dilute.update { it.copy(v2Text = text) }
    fun updateDiluteV2Unit(unit: VolumeUnit) = _dilute.update { it.copy(v2Unit = unit) }
    fun updateDiluteMw(text: String) = _dilute.update { it.copy(mwText = text) }
    fun clearDilute() {
        _dilute.update {
            DiluteFormState(
                c1Unit = it.c1Unit,
                v1Unit = it.v1Unit,
                c2Unit = it.c2Unit,
                v2Unit = it.v2Unit
            )
        }
    }

    private fun parseOptionalPositive(raw: String, fieldName: String): Pair<Double?, String?> {
        if (raw.isBlank()) return null to null
        return when (val r = NumberParser.parsePositiveDouble(raw, fieldName)) {
            is ParseResult.Success -> r.value to null
            is ParseResult.Error -> null to r.message
        }
    }

    private fun evaluatePowder(form: PowderFormState): Pair<SolutionResult?, String?> {
        val anyEntered = form.massText.isNotBlank() || form.concText.isNotBlank() ||
            form.volumeText.isNotBlank() || form.mwText.isNotBlank()
        if (!anyEntered) return null to null

        val (massVal, massErr) = parseOptionalPositive(form.massText, "Mass")
        if (massErr != null) return null to massErr
        val (concVal, concErr) = parseOptionalPositive(form.concText, "Concentration")
        if (concErr != null) return null to concErr
        val (volVal, volErr) = parseOptionalPositive(form.volumeText, "Volume")
        if (volErr != null) return null to volErr
        val (mwVal, mwErr) = parseOptionalPositive(form.mwText, "Molecular weight")
        if (mwErr != null) return null to mwErr

        val purityVal = if (form.purityText.isBlank()) {
            100.0
        } else {
            when (val p = NumberParser.parsePositiveDouble(form.purityText, "Purity")) {
                is ParseResult.Success -> p.value
                is ParseResult.Error -> return null to p.message
            }
        }

        val input = SolutionInput(
            mass = massVal?.let { Mass(it, form.massUnit) },
            concentration = concVal?.let { Concentration(it, form.concUnit) },
            volume = volVal?.let { Volume(it, form.volumeUnit) },
            molecularWeightGPerMol = mwVal,
            purityPercent = purityVal,
            targetMassUnit = form.massUnit,
            targetConcentrationUnit = form.concUnit,
            targetVolumeUnit = form.volumeUnit
        )
        return SolutionSolver.solve(input) to null
    }

    private fun evaluateDilute(
        form: DiluteFormState,
        pipettingFloorUl: Double
    ): Pair<DilutionResult?, String?> {
        val anyEntered = form.c1Text.isNotBlank() || form.v1Text.isNotBlank() ||
            form.c2Text.isNotBlank() || form.v2Text.isNotBlank()
        if (!anyEntered) return null to null

        val (c1Val, c1Err) = parseOptionalPositive(form.c1Text, "Stock concentration (C₁)")
        if (c1Err != null) return null to c1Err
        val (v1Val, v1Err) = parseOptionalPositive(form.v1Text, "Stock volume (V₁)")
        if (v1Err != null) return null to v1Err
        val (c2Val, c2Err) = parseOptionalPositive(form.c2Text, "Final concentration (C₂)")
        if (c2Err != null) return null to c2Err
        val (v2Val, v2Err) = parseOptionalPositive(form.v2Text, "Final volume (V₂)")
        if (v2Err != null) return null to v2Err
        val (mwVal, mwErr) = parseOptionalPositive(form.mwText, "Molecular weight")
        if (mwErr != null) return null to mwErr

        val input = DilutionInput(
            c1 = c1Val?.let { Concentration(it, form.c1Unit) },
            v1 = v1Val?.let { Volume(it, form.v1Unit) },
            c2 = c2Val?.let { Concentration(it, form.c2Unit) },
            v2 = v2Val?.let { Volume(it, form.v2Unit) },
            molecularWeightGPerMol = mwVal,
            pipettingFloorUl = pipettingFloorUl,
            targetC1Unit = form.c1Unit,
            targetV1Unit = form.v1Unit,
            targetC2Unit = form.c2Unit,
            targetV2Unit = form.v2Unit
        )
        return DilutionSolver.solve(input) to null
    }
}
