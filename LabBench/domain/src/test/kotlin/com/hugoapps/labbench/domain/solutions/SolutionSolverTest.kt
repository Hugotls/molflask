package com.hugoapps.labbench.domain.solutions

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.Mass
import com.hugoapps.labbench.domain.units.MassUnit
import com.hugoapps.labbench.domain.units.Volume
import com.hugoapps.labbench.domain.units.VolumeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolutionSolverTest {

    @Test
    fun `golden S-1 NaCl MW 58_44 at 1 M in 500 mL gives 29_22 g`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                concentration = Concentration(1.0, ConcentrationUnit.M),
                volume = Volume(500.0, VolumeUnit.ML),
                molecularWeightGPerMol = 58.44
            )
        )
        assertTrue(result is SolutionResult.Success)
        val success = result as SolutionResult.Success
        assertEquals(SolutionField.MASS, success.solvedField)
        assertEquals(29.22, success.mass.inUnit(MassUnit.G), 1e-6)
        assertEquals("29.22 g", success.mass.format())
    }

    @Test
    fun `golden S-2 NaCl MW 58_44 at 1 M in 500 mL with 99 percent purity gives 29_52 g`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                concentration = Concentration(1.0, ConcentrationUnit.M),
                volume = Volume(500.0, VolumeUnit.ML),
                molecularWeightGPerMol = 58.44,
                purityPercent = 99.0
            )
        )
        assertTrue(result is SolutionResult.Success)
        val success = result as SolutionResult.Success
        assertEquals(29.5151515, success.mass.inUnit(MassUnit.G), 1e-5)
        assertEquals("29.52 g", success.mass.format())
    }

    @Test
    fun `golden S-3 Tris base MW 121_14 at 50 mM in 250 mL gives 1_514 g`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                concentration = Concentration(50.0, ConcentrationUnit.MM),
                volume = Volume(250.0, VolumeUnit.ML),
                molecularWeightGPerMol = 121.14
            )
        )
        assertTrue(result is SolutionResult.Success)
        val success = result as SolutionResult.Success
        assertEquals(1.51425, success.mass.inUnit(MassUnit.G), 1e-6)
        assertEquals("1.514 g", success.mass.format())
    }

    @Test
    fun `golden S-4 5_844 g NaCl in 100 mL with MW 58_44 solves C = 1_000 M`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                mass = Mass(5.844, MassUnit.G),
                volume = Volume(100.0, VolumeUnit.ML),
                molecularWeightGPerMol = 58.44,
                targetConcentrationUnit = ConcentrationUnit.M
            )
        )
        assertTrue(result is SolutionResult.Success)
        val success = result as SolutionResult.Success
        assertEquals(SolutionField.CONCENTRATION, success.solvedField)
        assertEquals(1.0, success.concentration.value, 1e-6)
        assertEquals(ConcentrationUnit.M, success.concentration.unit)
    }

    @Test
    fun `mass concentration ignores MW and flags mwIgnored when MW is provided`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                concentration = Concentration(2.0, ConcentrationUnit.MG_PER_ML),
                volume = Volume(10.0, VolumeUnit.ML),
                molecularWeightGPerMol = 66_430.0,
                targetMassUnit = MassUnit.MG
            )
        )
        assertTrue(result is SolutionResult.Success)
        val success = result as SolutionResult.Success
        assertEquals(20.0, success.mass.inUnit(MassUnit.MG), 1e-6)
        assertTrue(success.mwIgnored)
    }

    @Test
    fun `all four fields filled returns clear-one-field error`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                mass = Mass(29.22, MassUnit.G),
                concentration = Concentration(1.0, ConcentrationUnit.M),
                volume = Volume(500.0, VolumeUnit.ML),
                molecularWeightGPerMol = 58.44
            )
        )
        assertTrue(result is SolutionResult.Error)
        assertFalse((result as SolutionResult.Error).message.isEmpty())
    }

    @Test
    fun `purity 100 percent is valid`() {
        val result = SolutionSolver.solve(
            SolutionInput(
                concentration = Concentration(1.0, ConcentrationUnit.M),
                volume = Volume(500.0, VolumeUnit.ML),
                molecularWeightGPerMol = 58.44,
                purityPercent = 100.0
            )
        )
        assertTrue(result is SolutionResult.Success)
        val success = result as SolutionResult.Success
        assertEquals(100.0, success.purityPercent, 1e-9)
        assertEquals(29.22, success.mass.inUnit(MassUnit.G), 1e-6)
    }

    @Test
    fun `purity above 100 percent is rejected`() {
        for (invalidPurity in listOf(100.1, 105.0, Double.POSITIVE_INFINITY)) {
            val result = SolutionSolver.solve(
                SolutionInput(
                    concentration = Concentration(1.0, ConcentrationUnit.M),
                    volume = Volume(500.0, VolumeUnit.ML),
                    molecularWeightGPerMol = 58.44,
                    purityPercent = invalidPurity
                )
            )
            assertTrue("Expected error for purity=$invalidPurity", result is SolutionResult.Error)
            assertTrue((result as SolutionResult.Error).message.contains("100%"))
        }
    }

    @Test
    fun `purity at or below 0 percent is rejected`() {
        for (invalidPurity in listOf(0.0, -5.0, Double.NaN)) {
            val result = SolutionSolver.solve(
                SolutionInput(
                    concentration = Concentration(1.0, ConcentrationUnit.M),
                    volume = Volume(500.0, VolumeUnit.ML),
                    molecularWeightGPerMol = 58.44,
                    purityPercent = invalidPurity
                )
            )
            assertTrue("Expected error for purity=$invalidPurity", result is SolutionResult.Error)
            assertFalse((result as SolutionResult.Error).message.isEmpty())
        }
    }
}
