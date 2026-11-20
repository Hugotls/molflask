package com.hugoapps.labbench.domain.mastermix

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit

sealed interface VolumeSpec {
    data class Fixed(val perReactionUl: Double) : VolumeSpec
    data class FromConcentration(
        val stock: Concentration,
        val final: Concentration,
        val molecularWeightGPerMol: Double? = null
    ) : VolumeSpec
}

data class MixComponent(
    val name: String,
    val volume: VolumeSpec,
    val dilutable: Boolean = true,
    val addedPerWell: Boolean = false
)

data class MixTemplate(
    val name: String,
    val reactionVolumeUl: Double,
    val components: List<MixComponent>
)

sealed interface Overage {
    data class Percent(val p: Double) : Overage
    data class Extra(val k: Int) : Overage
}

enum class FloorWarningType {
    /** W1: Master-mix component total volume is below the pipetting floor. */
    MASTER_MIX_TOTAL_BELOW_FLOOR,

    /** W2: Per-well component per-reaction volume is below the pipetting floor. */
    PER_WELL_BELOW_FLOOR
}

data class PreDilutionSuggestion(
    val factor: Int,
    val workingStockConcentration: Concentration?,
    val newVolumeToAddUl: Double,
    val waterReductionUl: Double,
    val message: String
)

data class FloorWarning(
    val type: FloorWarningType,
    val volumeUl: Double,
    val pipettingFloorUl: Double,
    val minReactionsSuggestion: Int?,
    val minReactionsMessage: String?,
    val preDilutionSuggestion: PreDilutionSuggestion?
)

data class MixRow(
    val name: String,
    val perReactionUl: Double,
    val masterMixTotalUl: Double?,
    val addedPerWell: Boolean,
    val isWater: Boolean,
    val dilutable: Boolean,
    val warning: FloorWarning? = null
)

sealed interface MasterMixResult {
    data class Success(
        val templateName: String,
        val reactionVolumeUl: Double,
        val reactions: Int,
        val overage: Overage,
        val effectiveReactions: Double,
        val rows: List<MixRow>,
        val waterRow: MixRow,
        val dispensePerWellUl: Double,
        val perWellTemplateTotalUl: Double,
        val totalMasterMixUl: Double,
        val footerInstruction: String
    ) : MasterMixResult

    data class Error(
        val message: String,
        val excessVolumeUl: Double? = null
    ) : MasterMixResult
}

object MixPresets {
    /**
     * Built-in preset 1: PCR 25 µL (Taq-style) — matches SPEC §4.5 and golden test MM-1.
     */
    val PCR_25_UL = MixTemplate(
        name = "PCR 25 µL (Taq-style)",
        reactionVolumeUl = 25.0,
        components = listOf(
            MixComponent(
                name = "10X PCR Buffer",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.X),
                    final = Concentration(1.0, ConcentrationUnit.X)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "dNTPs",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.MM),
                    final = Concentration(200.0, ConcentrationUnit.UM)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "Forward Primer",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.UM),
                    final = Concentration(0.5, ConcentrationUnit.UM)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "Reverse Primer",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.UM),
                    final = Concentration(0.5, ConcentrationUnit.UM)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "Taq Polymerase",
                volume = VolumeSpec.Fixed(0.125),
                dilutable = false
            ),
            MixComponent(
                name = "Template DNA",
                volume = VolumeSpec.Fixed(1.0),
                dilutable = true,
                addedPerWell = true
            )
        )
    )

    /**
     * Built-in preset 2: PCR 50 µL — PCR 25 µL scaled x2 per SPEC §4.5.
     */
    val PCR_50_UL = MixTemplate(
        name = "PCR 50 µL (Taq-style)",
        reactionVolumeUl = 50.0,
        components = listOf(
            MixComponent(
                name = "10X PCR Buffer",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.X),
                    final = Concentration(1.0, ConcentrationUnit.X)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "dNTPs",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.MM),
                    final = Concentration(200.0, ConcentrationUnit.UM)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "Forward Primer",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.UM),
                    final = Concentration(0.5, ConcentrationUnit.UM)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "Reverse Primer",
                volume = VolumeSpec.FromConcentration(
                    stock = Concentration(10.0, ConcentrationUnit.UM),
                    final = Concentration(0.5, ConcentrationUnit.UM)
                ),
                dilutable = true
            ),
            MixComponent(
                name = "Taq Polymerase",
                volume = VolumeSpec.Fixed(0.25),
                dilutable = false
            ),
            MixComponent(
                name = "Template DNA",
                volume = VolumeSpec.Fixed(2.0),
                dilutable = true,
                addedPerWell = true
            )
        )
    )

    val ALL = listOf(PCR_25_UL, PCR_50_UL)
}
