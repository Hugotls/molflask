package com.hugoapps.labbench.domain.mastermix

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MasterMixCalculatorTest {

    @Test
    fun `golden MM-1 PCR 25 uL N=10 overage 10 percent matches all expected volumes and has no warnings`() {
        val result = MasterMixCalculator.calculate(
            template = MixPresets.PCR_25_UL,
            reactions = 10,
            overage = Overage.Percent(10.0)
        )
        assertTrue(result is MasterMixResult.Success)
        val s = result as MasterMixResult.Success
        assertEquals(11.0, s.effectiveReactions, 1e-9)

        val byName = s.rows.associateBy { it.name }
        assertEquals(2.5, byName.getValue("10X PCR Buffer").perReactionUl, 1e-9)
        assertEquals(27.5, byName.getValue("10X PCR Buffer").masterMixTotalUl!!, 1e-9)

        assertEquals(0.5, byName.getValue("dNTPs").perReactionUl, 1e-9)
        assertEquals(5.5, byName.getValue("dNTPs").masterMixTotalUl!!, 1e-9)

        assertEquals(1.25, byName.getValue("Forward Primer").perReactionUl, 1e-9)
        assertEquals(13.75, byName.getValue("Forward Primer").masterMixTotalUl!!, 1e-9)

        assertEquals(1.25, byName.getValue("Reverse Primer").perReactionUl, 1e-9)
        assertEquals(13.75, byName.getValue("Reverse Primer").masterMixTotalUl!!, 1e-9)

        assertEquals(0.125, byName.getValue("Taq Polymerase").perReactionUl, 1e-9)
        assertEquals(1.375, byName.getValue("Taq Polymerase").masterMixTotalUl!!, 1e-9)

        assertEquals(1.0, byName.getValue("Template DNA").perReactionUl, 1e-9)
        assertNull(byName.getValue("Template DNA").masterMixTotalUl)

        assertEquals(18.375, s.waterRow.perReactionUl, 1e-9)
        assertEquals(202.125, s.waterRow.masterMixTotalUl!!, 1e-9)

        assertEquals(24.0, s.dispensePerWellUl, 1e-9)
        assertEquals(264.0, s.totalMasterMixUl, 1e-9)

        // Invariant: total master mix == sum of master-mix component totals (incl. water)
        val sumOfMasterMixTotals = s.rows.mapNotNull { it.masterMixTotalUl }.sum()
        assertEquals(s.totalMasterMixUl, sumOfMasterMixTotals, 1e-9)

        // No warnings
        assertTrue(s.rows.all { it.warning == null })
    }

    @Test
    fun `golden MM-2 PCR 25 uL N=1 overage 10 percent flags Taq W1 with S1=4 reactions and no S2`() {
        val result = MasterMixCalculator.calculate(
            template = MixPresets.PCR_25_UL,
            reactions = 1,
            overage = Overage.Percent(10.0)
        )
        assertTrue(result is MasterMixResult.Success)
        val s = result as MasterMixResult.Success
        val byName = s.rows.associateBy { it.name }

        val taq = byName.getValue("Taq Polymerase")
        assertEquals(0.1375, taq.masterMixTotalUl!!, 1e-9)
        assertNotNull(taq.warning)
        val taqWarning = taq.warning!!
        assertEquals(FloorWarningType.MASTER_MIX_TOTAL_BELOW_FLOOR, taqWarning.type)
        assertEquals(4, taqWarning.minReactionsSuggestion)
        assertNull(taqWarning.preDilutionSuggestion)

        // dNTP total is 0.55 uL >= 0.5 uL -> OK
        val dntp = byName.getValue("dNTPs")
        assertEquals(0.55, dntp.masterMixTotalUl!!, 1e-9)
        assertNull(dntp.warning)
    }

    @Test
    fun `golden MM-3 20 uL rxn with 100 uM primer to 0_2 uM N=2 Extra(0) flags W1 with S1=13 and S2 f=10`() {
        val template = MixTemplate(
            name = "Low-primer 20 µL",
            reactionVolumeUl = 20.0,
            components = listOf(
                MixComponent(
                    name = "Primer",
                    volume = VolumeSpec.FromConcentration(
                        stock = Concentration(100.0, ConcentrationUnit.UM),
                        final = Concentration(0.2, ConcentrationUnit.UM)
                    ),
                    dilutable = true
                )
            )
        )
        val result = MasterMixCalculator.calculate(
            template = template,
            reactions = 2,
            overage = Overage.Extra(0)
        )
        assertTrue(result is MasterMixResult.Success)
        val s = result as MasterMixResult.Success
        val primer = s.rows.first { it.name == "Primer" }

        assertEquals(0.04, primer.perReactionUl, 1e-9)
        assertEquals(0.08, primer.masterMixTotalUl!!, 1e-9)
        assertNotNull(primer.warning)

        val w = primer.warning!!
        assertEquals(13, w.minReactionsSuggestion)
        assertNotNull(w.preDilutionSuggestion)

        val s2 = w.preDilutionSuggestion!!
        assertEquals(10, s2.factor)
        val workingStock = s2.workingStockConcentration!!
        assertEquals(10.0, workingStock.value, 1e-9)
        assertEquals(ConcentrationUnit.UM, workingStock.unit)
        assertEquals(0.8, s2.newVolumeToAddUl, 1e-9)
        assertEquals(0.72, s2.waterReductionUl, 1e-9)
    }

    @Test
    fun `golden MM-4 components summing to 26 uL in a 25 uL rxn returns E1 exceeds by 1 uL`() {
        val template = MixTemplate(
            name = "Overflow 25 µL",
            reactionVolumeUl = 25.0,
            components = listOf(
                MixComponent("Reagent A", VolumeSpec.Fixed(15.0)),
                MixComponent("Reagent B", VolumeSpec.Fixed(11.0))
            )
        )
        val result = MasterMixCalculator.calculate(template, reactions = 1)
        assertTrue(result is MasterMixResult.Error)
        val err = result as MasterMixResult.Error
        assertEquals(1.0, err.excessVolumeUl!!, 1e-9)
        assertTrue(err.message.contains("exceed the reaction volume by 1 µL"))
    }

    @Test
    fun `golden MM-5 overage Extra(k=2) with N=10 gives N_eff = 12`() {
        val result = MasterMixCalculator.calculate(
            template = MixPresets.PCR_25_UL,
            reactions = 10,
            overage = Overage.Extra(2)
        )
        assertTrue(result is MasterMixResult.Success)
        val s = result as MasterMixResult.Success
        assertEquals(12.0, s.effectiveReactions, 1e-9)
    }
}
