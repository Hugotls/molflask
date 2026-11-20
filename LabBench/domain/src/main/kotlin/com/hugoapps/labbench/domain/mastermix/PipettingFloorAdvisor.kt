package com.hugoapps.labbench.domain.mastermix

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.DisplayFormatter
import kotlin.math.ceil

object PipettingFloorAdvisor {
    private val CANDIDATE_FACTORS = intArrayOf(2, 5, 10, 20, 50, 100)
    private const val EPS = 1e-9

    /**
     * Evaluates a component against [pipettingFloorUl] per SPEC §4.4:
     * - W1: master-mix component total volume < floor -> always suggest S1 (min reactions = ceil(floor / v)),
     *   and if [component.dilutable] is true, suggest S2 (smallest f in {2, 5, 10, 20, 50, 100} where
     *   v_total * f >= floor and waterTotalUl - v_total * (f - 1) >= 0).
     * - W2: per-well component volume < floor -> flag row.
     */
    fun evaluateComponent(
        component: MixComponent,
        perReactionUl: Double,
        masterMixTotalUl: Double?,
        availableWaterTotalUl: Double,
        pipettingFloorUl: Double = 0.5
    ): FloorWarning? {
        if (perReactionUl <= EPS) {
            return null
        }

        if (component.addedPerWell) {
            if (perReactionUl + EPS < pipettingFloorUl) {
                return FloorWarning(
                    type = FloorWarningType.PER_WELL_BELOW_FLOOR,
                    volumeUl = perReactionUl,
                    pipettingFloorUl = pipettingFloorUl,
                    minReactionsSuggestion = null,
                    minReactionsMessage = "Per-well volume (${DisplayFormatter.formatNumber(perReactionUl, 2)} µL) is below the ${DisplayFormatter.formatNumber(pipettingFloorUl, 2)} µL pipetting floor.",
                    preDilutionSuggestion = null
                )
            }
            return null
        }

        val totalUl = masterMixTotalUl ?: return null
        if (totalUl + EPS >= pipettingFloorUl) {
            return null
        }

        // S1: "Prepare mix for at least ceil(floor / v) reactions."
        val minReactions = ceil((pipettingFloorUl - EPS) / perReactionUl).toInt().coerceAtLeast(1)
        val s1Message = "Prepare mix for at least $minReactions reactions."

        // S2: Only if component.dilutable is true
        val s2Suggestion = if (component.dilutable) {
            val chosenFactor = CANDIDATE_FACTORS.firstOrNull { f ->
                val newVol = totalUl * f
                val waterReduction = totalUl * (f - 1)
                newVol + EPS >= pipettingFloorUl && availableWaterTotalUl - waterReduction >= -EPS
            }
            if (chosenFactor != null) {
                val newVolumeToAdd = totalUl * chosenFactor
                val waterReduction = totalUl * (chosenFactor - 1)
                val workingStock = (component.volume as? VolumeSpec.FromConcentration)?.let { spec ->
                    Concentration(spec.stock.value / chosenFactor, spec.stock.unit)
                }
                val stockDesc = if (workingStock != null) {
                    " of the ${workingStock.format()} working stock"
                } else {
                    ""
                }
                val msg = "Pre-dilute 1:$chosenFactor (e.g. 1 µL stock + ${chosenFactor - 1} µL water) and add " +
                    "${DisplayFormatter.formatNumber(newVolumeToAdd, 2)} µL$stockDesc; " +
                    "water is reduced by ${DisplayFormatter.formatNumber(waterReduction, 2)} µL."
                PreDilutionSuggestion(
                    factor = chosenFactor,
                    workingStockConcentration = workingStock,
                    newVolumeToAddUl = newVolumeToAdd,
                    waterReductionUl = waterReduction,
                    message = msg
                )
            } else {
                null
            }
        } else {
            null
        }

        return FloorWarning(
            type = FloorWarningType.MASTER_MIX_TOTAL_BELOW_FLOOR,
            volumeUl = totalUl,
            pipettingFloorUl = pipettingFloorUl,
            minReactionsSuggestion = minReactions,
            minReactionsMessage = s1Message,
            preDilutionSuggestion = s2Suggestion
        )
    }
}
