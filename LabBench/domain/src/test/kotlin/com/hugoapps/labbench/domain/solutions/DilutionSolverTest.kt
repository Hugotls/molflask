package com.hugoapps.labbench.domain.solutions

import com.hugoapps.labbench.domain.units.Concentration
import com.hugoapps.labbench.domain.units.ConcentrationUnit
import com.hugoapps.labbench.domain.units.Volume
import com.hugoapps.labbench.domain.units.VolumeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DilutionSolverTest {

    @Test
    fun `golden D-1 10X to 1X in 500 mL gives V1 50 mL and diluent 450 mL`() {
        val result = DilutionSolver.solve(
            DilutionInput(
                c1 = Concentration(10.0, ConcentrationUnit.X),
                c2 = Concentration(1.0, ConcentrationUnit.X),
                v2 = Volume(500.0, VolumeUnit.ML),
                targetV1Unit = VolumeUnit.ML
            )
        )
        assertTrue(result is DilutionResult.Success)
        val success = result as DilutionResult.Success
        assertEquals(50.0, success.v1.inUnit(VolumeUnit.ML), 1e-6)
        assertEquals(450.0, success.diluentVolume.inUnit(VolumeUnit.ML), 1e-6)
        assertNull(success.warning)
    }

    @Test
    fun `golden D-2 100 uM primer to 10 uM in 100 uL gives V1 10 uL and diluent 90 uL`() {
        val result = DilutionSolver.solve(
            DilutionInput(
                c1 = Concentration(100.0, ConcentrationUnit.UM),
                c2 = Concentration(10.0, ConcentrationUnit.UM),
                v2 = Volume(100.0, VolumeUnit.UL),
                targetV1Unit = VolumeUnit.UL
            )
        )
        assertTrue(result is DilutionResult.Success)
        val success = result as DilutionResult.Success
        assertEquals(10.0, success.v1.inUnit(VolumeUnit.UL), 1e-6)
        assertEquals(90.0, success.diluentVolume.inUnit(VolumeUnit.UL), 1e-6)
        assertNull(success.warning)
    }

    @Test
    fun `golden D-3 final concentration higher than stock returns error`() {
        val result = DilutionSolver.solve(
            DilutionInput(
                c1 = Concentration(1.0, ConcentrationUnit.UM),
                c2 = Concentration(10.0, ConcentrationUnit.UM),
                v2 = Volume(100.0, VolumeUnit.UL)
            )
        )
        assertTrue(result is DilutionResult.Error)
        assertTrue((result as DilutionResult.Error).message.contains("not a dilution"))
    }

    @Test
    fun `golden D-5 1 M to 1 uM in 1 mL gives V1 1 nL with below-floor warning`() {
        val result = DilutionSolver.solve(
            DilutionInput(
                c1 = Concentration(1.0, ConcentrationUnit.M),
                c2 = Concentration(1.0, ConcentrationUnit.UM),
                v2 = Volume(1.0, VolumeUnit.ML),
                targetV1Unit = VolumeUnit.NL
            )
        )
        assertTrue(result is DilutionResult.Success)
        val success = result as DilutionResult.Success
        assertEquals(1.0, success.v1.inUnit(VolumeUnit.NL), 1e-6)
        assertEquals("1 nL", success.v1.format())
        assertNotNull(success.warning)
        val warning = success.warning!!
        assertEquals(0.001, warning.stockVolumeUl, 1e-9)
        assertEquals(500, warning.suggestedPreDilutionFactor)
    }

    @Test
    fun `golden D-6 2 mg per mL BSA to 1 mL at 0_5 mg per mL gives V1 250 uL and diluent 750 uL`() {
        val result = DilutionSolver.solve(
            DilutionInput(
                c1 = Concentration(2.0, ConcentrationUnit.MG_PER_ML),
                c2 = Concentration(0.5, ConcentrationUnit.MG_PER_ML),
                v2 = Volume(1.0, VolumeUnit.ML),
                targetV1Unit = VolumeUnit.UL
            )
        )
        assertTrue(result is DilutionResult.Success)
        val success = result as DilutionResult.Success
        assertEquals(250.0, success.v1.inUnit(VolumeUnit.UL), 1e-6)
        assertEquals(750.0, success.diluentVolume.inUnit(VolumeUnit.UL), 1e-6)
        assertEquals("250 µL", success.v1.format())
        assertEquals("750 µL", success.diluentVolume.format())
    }
}
