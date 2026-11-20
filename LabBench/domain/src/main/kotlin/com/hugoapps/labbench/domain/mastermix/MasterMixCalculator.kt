package com.hugoapps.labbench.domain.mastermix

import com.hugoapps.labbench.domain.units.DisplayFormatter

object MasterMixCalculator {
    private const val EPS = 1e-9

    fun calculate(
        template: MixTemplate,
        reactions: Int,
        overage: Overage = Overage.Percent(10.0),
        pipettingFloorUl: Double = 0.5
    ): MasterMixResult {
        if (!template.reactionVolumeUl.isFinite() || template.reactionVolumeUl <= 0.0) {
            return MasterMixResult.Error("Reaction volume must be greater than 0 µL.")
        }
        if (reactions < 1) {
            return MasterMixResult.Error("Number of reactions must be at least 1.")
        }
        if (!pipettingFloorUl.isFinite() || pipettingFloorUl <= 0.0) {
            return MasterMixResult.Error("Pipetting floor must be greater than 0 µL.")
        }

        val effectiveReactions = when (overage) {
            is Overage.Percent -> {
                if (!overage.p.isFinite() || overage.p < 0.0) {
                    return MasterMixResult.Error("Overage percentage cannot be negative.")
                }
                reactions * (1.0 + overage.p / 100.0)
            }
            is Overage.Extra -> {
                if (overage.k < 0) {
                    return MasterMixResult.Error("Extra reactions cannot be negative.")
                }
                (reactions + overage.k).toDouble()
            }
        }

        val perReactionVolumes = ArrayList<Double>(template.components.size)
        for (component in template.components) {
            val v = when (val spec = component.volume) {
                is VolumeSpec.Fixed -> {
                    if (!spec.perReactionUl.isFinite() || spec.perReactionUl < 0.0) {
                        return MasterMixResult.Error("Component '${component.name}' volume cannot be negative.")
                    }
                    spec.perReactionUl
                }
                is VolumeSpec.FromConcentration -> {
                    if (!spec.stock.value.isFinite() || spec.stock.value <= 0.0 ||
                        !spec.final.value.isFinite() || spec.final.value <= 0.0
                    ) {
                        return MasterMixResult.Error(
                            "Component '${component.name}' concentrations must be greater than 0."
                        )
                    }
                    val finalInStock = spec.final.inUnit(spec.stock.unit, spec.molecularWeightGPerMol)
                        ?: return MasterMixResult.Error(
                            "Component '${component.name}' has incompatible stock (${spec.stock.unit.symbol}) " +
                                "and final (${spec.final.unit.symbol}) units."
                        )
                    if (finalInStock > spec.stock.value) {
                        return MasterMixResult.Error(
                            "Component '${component.name}' final concentration exceeds stock concentration."
                        )
                    }
                    (finalInStock * template.reactionVolumeUl) / spec.stock.value
                }
            }
            perReactionVolumes.add(v)
        }

        val sumComponentsPerReaction = perReactionVolumes.sum()
        val rawWaterPerReaction = template.reactionVolumeUl - sumComponentsPerReaction
        if (rawWaterPerReaction < -EPS) {
            val excess = sumComponentsPerReaction - template.reactionVolumeUl
            return MasterMixResult.Error(
                message = "Components exceed the reaction volume by ${DisplayFormatter.formatNumber(excess, 2)} µL.",
                excessVolumeUl = excess
            )
        }

        val waterPerReactionUl = rawWaterPerReaction.coerceAtLeast(0.0)
        val waterTotalUl = waterPerReactionUl * effectiveReactions

        var remainingWaterTotalUl = waterTotalUl
        val componentRows = template.components.mapIndexed { index, component ->
            val v = perReactionVolumes[index]
            val totalUl = if (component.addedPerWell) null else v * effectiveReactions
            val warning = PipettingFloorAdvisor.evaluateComponent(
                component = component,
                perReactionUl = v,
                masterMixTotalUl = totalUl,
                availableWaterTotalUl = remainingWaterTotalUl,
                pipettingFloorUl = pipettingFloorUl
            )
            warning?.preDilutionSuggestion?.let { s2 ->
                remainingWaterTotalUl = (remainingWaterTotalUl - s2.waterReductionUl).coerceAtLeast(0.0)
            }
            MixRow(
                name = component.name,
                perReactionUl = v,
                masterMixTotalUl = totalUl,
                addedPerWell = component.addedPerWell,
                isWater = false,
                dilutable = component.dilutable,
                warning = warning
            )
        }

        val waterRow = MixRow(
            name = "Nuclease-free Water",
            perReactionUl = waterPerReactionUl,
            masterMixTotalUl = waterTotalUl,
            addedPerWell = false,
            isWater = true,
            dilutable = false,
            warning = null
        )

        val allRows = componentRows + waterRow
        val perWellTemplateTotalUl = componentRows.filter { it.addedPerWell }.sumOf { it.perReactionUl }
        val dispensePerWellUl = template.reactionVolumeUl - perWellTemplateTotalUl
        val totalMasterMixUl = dispensePerWellUl * effectiveReactions

        val footer = if (perWellTemplateTotalUl > 0.0) {
            "Dispense ${DisplayFormatter.formatNumber(dispensePerWellUl, 2)} µL of mix per well, " +
                "then add ${DisplayFormatter.formatNumber(perWellTemplateTotalUl, 2)} µL template."
        } else {
            "Dispense ${DisplayFormatter.formatNumber(dispensePerWellUl, 2)} µL of mix per well."
        }

        return MasterMixResult.Success(
            templateName = template.name,
            reactionVolumeUl = template.reactionVolumeUl,
            reactions = reactions,
            overage = overage,
            effectiveReactions = effectiveReactions,
            rows = allRows,
            waterRow = waterRow,
            dispensePerWellUl = dispensePerWellUl,
            perWellTemplateTotalUl = perWellTemplateTotalUl,
            totalMasterMixUl = totalMasterMixUl,
            footerInstruction = footer
        )
    }
}
