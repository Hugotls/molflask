package com.hugoapps.labbench.domain.solutions

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.Volume
import com.hugoapps.labbench.domain.units.VolumeUnit
import kotlin.math.ceil

enum class DilutionField {
    C1,
    V1,
    C2,
    V2
}

data class DilutionInput(
    val c1: Concentration? = null,
    val v1: Volume? = null,
    val c2: Concentration? = null,
    val v2: Volume? = null,
    val molecularWeightGPerMol: Double? = null,
    val pipettingFloorUl: Double = 0.5,
    val targetC1Unit: ConcentrationUnit? = null,
    val targetV1Unit: VolumeUnit = VolumeUnit.UL,
    val targetC2Unit: ConcentrationUnit? = null,
    val targetV2Unit: VolumeUnit = VolumeUnit.ML
)

data class PipettingWarning(
    val stockVolumeUl: Double,
    val pipettingFloorUl: Double,
    val suggestedPreDilutionFactor: Int?,
    val message: String
)

sealed interface DilutionResult {
    data class Success(
        val solvedField: DilutionField,
        val c1: Concentration,
        val v1: Volume,
        val c2: Concentration,
        val v2: Volume,
        val diluentVolume: Volume,
        val warning: PipettingWarning? = null
    ) : DilutionResult

    data class Error(val message: String) : DilutionResult
}

object DilutionSolver {
    private val CANDIDATE_FACTORS = intArrayOf(2, 5, 10, 20, 50, 100, 200, 500, 1000)
    private const val EPS = 1e-9

    fun solve(input: DilutionInput): DilutionResult {
        if (input.c1 != null && (!input.c1.value.isFinite() || input.c1.value <= 0.0)) {
            return DilutionResult.Error("Stock concentration (C1) must be greater than 0.")
        }
        if (input.v1 != null && (!input.v1.value.isFinite() || input.v1.value <= 0.0)) {
            return DilutionResult.Error("Stock volume (V1) must be greater than 0.")
        }
        if (input.c2 != null && (!input.c2.value.isFinite() || input.c2.value <= 0.0)) {
            return DilutionResult.Error("Final concentration (C2) must be greater than 0.")
        }
        if (input.v2 != null && (!input.v2.value.isFinite() || input.v2.value <= 0.0)) {
            return DilutionResult.Error("Final volume (V2) must be greater than 0.")
        }
        if (input.molecularWeightGPerMol != null &&
            (!input.molecularWeightGPerMol.isFinite() || input.molecularWeightGPerMol <= 0.0)
        ) {
            return DilutionResult.Error("Molecular weight must be greater than 0.")
        }

        val filledCount = listOfNotNull(input.c1, input.v1, input.c2, input.v2).size
        if (filledCount == 4) {
            return DilutionResult.Error("Clear one field to solve it.")
        }
        if (filledCount < 3) {
            return DilutionResult.Error("Fill any three of C1, V1, C2, and V2 to solve the fourth.")
        }

        // Check volume constraint if both V1 and V2 are given
        if (input.v1 != null && input.v2 != null) {
            if (input.v1.toLiters() > input.v2.toLiters()) {
                return DilutionResult.Error("Stock volume is larger than the final volume.")
            }
        }

        // Check concentration compatibility and C2 <= C1 if both C1 and C2 are given
        if (input.c1 != null && input.c2 != null) {
            val c2InC1 = input.c2.inUnit(input.c1.unit, input.molecularWeightGPerMol)
                ?: return concentrationConversionError(input.c1.unit, input.c2.unit, input.molecularWeightGPerMol)
            if (c2InC1 > input.c1.value) {
                return DilutionResult.Error("Final concentration is higher than the stock — that's not a dilution.")
            }
        }

        val solvedField: DilutionField
        val finalC1: Concentration
        val finalV1: Volume
        val finalC2: Concentration
        val finalV2: Volume

        when {
            input.v1 == null -> {
                solvedField = DilutionField.V1
                finalC1 = input.c1!!
                finalC2 = input.c2!!
                finalV2 = input.v2!!
                val c2InC1 = finalC2.inUnit(finalC1.unit, input.molecularWeightGPerMol)!!
                val v1Liters = (c2InC1 * finalV2.toLiters()) / finalC1.value
                finalV1 = Volume.fromLiters(v1Liters, input.targetV1Unit)
            }
            input.v2 == null -> {
                solvedField = DilutionField.V2
                finalC1 = input.c1!!
                finalV1 = input.v1
                finalC2 = input.c2!!
                val c2InC1 = finalC2.inUnit(finalC1.unit, input.molecularWeightGPerMol)!!
                val v2Liters = (finalC1.value * finalV1.toLiters()) / c2InC1
                finalV2 = Volume.fromLiters(v2Liters, input.targetV2Unit)
            }
            input.c2 == null -> {
                solvedField = DilutionField.C2
                finalC1 = input.c1!!
                finalV1 = input.v1
                finalV2 = input.v2
                val targetUnit = input.targetC2Unit ?: finalC1.unit
                val c1InTarget = finalC1.inUnit(targetUnit, input.molecularWeightGPerMol)
                    ?: return concentrationConversionError(finalC1.unit, targetUnit, input.molecularWeightGPerMol)
                val c2Val = c1InTarget * (finalV1.toLiters() / finalV2.toLiters())
                finalC2 = Concentration(c2Val, targetUnit)
            }
            else -> {
                solvedField = DilutionField.C1
                finalV1 = input.v1
                finalC2 = input.c2
                finalV2 = input.v2
                val targetUnit = input.targetC1Unit ?: finalC2.unit
                val c2InTarget = finalC2.inUnit(targetUnit, input.molecularWeightGPerMol)
                    ?: return concentrationConversionError(finalC2.unit, targetUnit, input.molecularWeightGPerMol)
                val c1Val = c2InTarget * (finalV2.toLiters() / finalV1.toLiters())
                finalC1 = Concentration(c1Val, targetUnit)
            }
        }

        val diluentLiters = (finalV2.toLiters() - finalV1.toLiters()).coerceAtLeast(0.0)
        val diluentVolume = Volume.fromLiters(diluentLiters, finalV2.unit)

        val v1Ul = finalV1.toMicroliters()
        val v2Ul = finalV2.toMicroliters()
        val warning = if (v1Ul + EPS < input.pipettingFloorUl) {
            val rawMinFactor = ceil((input.pipettingFloorUl - EPS) / v1Ul)
            val minFactor = if (rawMinFactor.isFinite() && rawMinFactor <= Int.MAX_VALUE.toDouble()) {
                rawMinFactor.toInt().coerceAtLeast(2)
            } else {
                null
            }
            val chosenFactor = CANDIDATE_FACTORS.firstOrNull { f ->
                val newVolUl = v1Ul * f
                newVolUl + EPS >= input.pipettingFloorUl && newVolUl <= v2Ul + EPS
            } ?: minFactor?.takeIf { f ->
                val newVolUl = v1Ul * f
                newVolUl + EPS >= input.pipettingFloorUl && newVolUl <= v2Ul + EPS
            }
            val message = if (chosenFactor != null) {
                "Stock volume (${finalV1.format()}) is below the ${input.pipettingFloorUl} µL pipetting floor. " +
                    "Consider an intermediate 1:$chosenFactor pre-dilution first."
            } else {
                "Stock volume (${finalV1.format()}) is below the ${input.pipettingFloorUl} µL pipetting floor, " +
                    "and final volume (${finalV2.format()}) is too small for an intermediate pre-dilution. " +
                    "Consider preparing a larger final volume."
            }
            PipettingWarning(
                stockVolumeUl = v1Ul,
                pipettingFloorUl = input.pipettingFloorUl,
                suggestedPreDilutionFactor = chosenFactor,
                message = message
            )
        } else {
            null
        }

        return DilutionResult.Success(
            solvedField = solvedField,
            c1 = finalC1,
            v1 = finalV1,
            c2 = finalC2,
            v2 = finalV2,
            diluentVolume = diluentVolume,
            warning = warning
        )
    }

    private fun concentrationConversionError(
        from: ConcentrationUnit,
        to: ConcentrationUnit,
        mw: Double?
    ): DilutionResult.Error {
        val crossesMolarAndMass = (from.isMolar && to.isMassPerVolume) || (from.isMassPerVolume && to.isMolar)
        return if (crossesMolarAndMass && mw == null) {
            DilutionResult.Error("Molecular weight is required to convert between ${from.symbol} and ${to.symbol}.")
        } else {
            DilutionResult.Error("Cannot convert between ${from.symbol} and ${to.symbol}.")
        }
    }
}
