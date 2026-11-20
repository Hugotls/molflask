package com.hugoapps.labbench.domain.solutions

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.Mass
import com.hugoapps.labbench.domain.units.MassUnit
import com.hugoapps.labbench.domain.units.Volume
import com.hugoapps.labbench.domain.units.VolumeUnit

enum class SolutionField {
    MASS,
    CONCENTRATION,
    VOLUME,
    MOLECULAR_WEIGHT
}

data class SolutionInput(
    val mass: Mass? = null,
    val concentration: Concentration? = null,
    val volume: Volume? = null,
    val molecularWeightGPerMol: Double? = null,
    val purityPercent: Double = 100.0,
    val targetMassUnit: MassUnit = MassUnit.G,
    val targetConcentrationUnit: ConcentrationUnit = ConcentrationUnit.M,
    val targetVolumeUnit: VolumeUnit = VolumeUnit.ML
)

sealed interface SolutionResult {
    data class Success(
        val solvedField: SolutionField,
        val mass: Mass,
        val concentration: Concentration,
        val volume: Volume,
        val molecularWeightGPerMol: Double?,
        val purityPercent: Double,
        val mwIgnored: Boolean
    ) : SolutionResult

    data class Error(val message: String) : SolutionResult
}

object SolutionSolver {

    fun solve(input: SolutionInput): SolutionResult {
        if (!input.purityPercent.isFinite() || input.purityPercent <= 0.0 || input.purityPercent > 100.0) {
            return SolutionResult.Error("Purity must be between 0% (exclusive) and 100%.")
        }
        if (input.mass != null && (!input.mass.value.isFinite() || input.mass.value <= 0.0)) {
            return SolutionResult.Error("Mass must be greater than 0.")
        }
        if (input.concentration != null && (!input.concentration.value.isFinite() || input.concentration.value <= 0.0)) {
            return SolutionResult.Error("Concentration must be greater than 0.")
        }
        if (input.volume != null && (!input.volume.value.isFinite() || input.volume.value <= 0.0)) {
            return SolutionResult.Error("Volume must be greater than 0.")
        }
        if (input.molecularWeightGPerMol != null &&
            (!input.molecularWeightGPerMol.isFinite() || input.molecularWeightGPerMol <= 0.0)
        ) {
            return SolutionResult.Error("Molecular weight must be greater than 0.")
        }

        val activeConcUnit = input.concentration?.unit ?: input.targetConcentrationUnit
        if (activeConcUnit.isDimensionless) {
            return SolutionResult.Error(
                "Dimensionless units (${activeConcUnit.symbol}) are only for stock dilutions, not powder solutions."
            )
        }

        val purityFraction = input.purityPercent / 100.0

        // Case 1: Concentration is mass/volume (e.g. g/L, mg/mL, % w/v).
        // Equation: m_weigh [g] = (C [g/L] * V [L]) / P. MW is not needed and is ignored if supplied.
        if (activeConcUnit.isMassPerVolume) {
            val filledCount = listOfNotNull(input.mass, input.concentration, input.volume).size
            if (filledCount == 3) {
                return SolutionResult.Error("Clear one field to solve it.")
            }
            if (filledCount < 2) {
                return SolutionResult.Error("Fill any two of mass, concentration, and volume to solve the third.")
            }

            val mwIgnored = input.molecularWeightGPerMol != null
            return when {
                input.mass == null -> {
                    val cGPerL = input.concentration!!.toGramsPerLiter()!!
                    val vL = input.volume!!.toLiters()
                    val mGrams = (cGPerL * vL) / purityFraction
                    val solvedMass = Mass.fromGrams(mGrams, input.targetMassUnit)
                    SolutionResult.Success(
                        solvedField = SolutionField.MASS,
                        mass = solvedMass,
                        concentration = input.concentration,
                        volume = input.volume,
                        molecularWeightGPerMol = input.molecularWeightGPerMol,
                        purityPercent = input.purityPercent,
                        mwIgnored = mwIgnored
                    )
                }
                input.concentration == null -> {
                    val mGrams = input.mass.toGrams()
                    val vL = input.volume!!.toLiters()
                    val cGPerL = (mGrams * purityFraction) / vL
                    val solvedConc = Concentration(
                        value = cGPerL / input.targetConcentrationUnit.factorToCanonical,
                        unit = input.targetConcentrationUnit
                    )
                    SolutionResult.Success(
                        solvedField = SolutionField.CONCENTRATION,
                        mass = input.mass,
                        concentration = solvedConc,
                        volume = input.volume,
                        molecularWeightGPerMol = input.molecularWeightGPerMol,
                        purityPercent = input.purityPercent,
                        mwIgnored = mwIgnored
                    )
                }
                else -> {
                    val mGrams = input.mass.toGrams()
                    val cGPerL = input.concentration.toGramsPerLiter()!!
                    val vL = (mGrams * purityFraction) / cGPerL
                    val solvedVol = Volume.fromLiters(vL, input.targetVolumeUnit)
                    SolutionResult.Success(
                        solvedField = SolutionField.VOLUME,
                        mass = input.mass,
                        concentration = input.concentration,
                        volume = solvedVol,
                        molecularWeightGPerMol = input.molecularWeightGPerMol,
                        purityPercent = input.purityPercent,
                        mwIgnored = mwIgnored
                    )
                }
            }
        }

        // Case 2: Concentration is molar (M, mM, µM, nM, pM).
        // Equation: m_weigh [g] = (C [mol/L] * V [L] * MW [g/mol]) / P
        val filledCount = listOfNotNull(
            input.mass,
            input.concentration,
            input.volume,
            input.molecularWeightGPerMol
        ).size

        if (filledCount == 4) {
            return SolutionResult.Error("Clear one field to solve it.")
        }
        if (filledCount < 3) {
            return SolutionResult.Error(
                "Fill any three of mass, concentration, volume, and molecular weight to solve the fourth."
            )
        }

        return when {
            input.mass == null -> {
                val cMolar = input.concentration!!.toMolar()!!
                val vL = input.volume!!.toLiters()
                val mw = input.molecularWeightGPerMol!!
                val mGrams = (cMolar * vL * mw) / purityFraction
                val solvedMass = Mass.fromGrams(mGrams, input.targetMassUnit)
                SolutionResult.Success(
                    solvedField = SolutionField.MASS,
                    mass = solvedMass,
                    concentration = input.concentration,
                    volume = input.volume,
                    molecularWeightGPerMol = mw,
                    purityPercent = input.purityPercent,
                    mwIgnored = false
                )
            }
            input.concentration == null -> {
                val mGrams = input.mass.toGrams()
                val vL = input.volume!!.toLiters()
                val mw = input.molecularWeightGPerMol!!
                val cMolar = (mGrams * purityFraction) / (vL * mw)
                val solvedConc = Concentration(
                    value = cMolar / input.targetConcentrationUnit.factorToCanonical,
                    unit = input.targetConcentrationUnit
                )
                SolutionResult.Success(
                    solvedField = SolutionField.CONCENTRATION,
                    mass = input.mass,
                    concentration = solvedConc,
                    volume = input.volume,
                    molecularWeightGPerMol = mw,
                    purityPercent = input.purityPercent,
                    mwIgnored = false
                )
            }
            input.volume == null -> {
                val mGrams = input.mass.toGrams()
                val cMolar = input.concentration.toMolar()!!
                val mw = input.molecularWeightGPerMol!!
                val vL = (mGrams * purityFraction) / (cMolar * mw)
                val solvedVol = Volume.fromLiters(vL, input.targetVolumeUnit)
                SolutionResult.Success(
                    solvedField = SolutionField.VOLUME,
                    mass = input.mass,
                    concentration = input.concentration,
                    volume = solvedVol,
                    molecularWeightGPerMol = mw,
                    purityPercent = input.purityPercent,
                    mwIgnored = false
                )
            }
            else -> {
                val mGrams = input.mass.toGrams()
                val cMolar = input.concentration.toMolar()!!
                val vL = input.volume.toLiters()
                val solvedMw = (mGrams * purityFraction) / (cMolar * vL)
                SolutionResult.Success(
                    solvedField = SolutionField.MOLECULAR_WEIGHT,
                    mass = input.mass,
                    concentration = input.concentration,
                    volume = input.volume,
                    molecularWeightGPerMol = solvedMw,
                    purityPercent = input.purityPercent,
                    mwIgnored = false
                )
            }
        }
    }
}
