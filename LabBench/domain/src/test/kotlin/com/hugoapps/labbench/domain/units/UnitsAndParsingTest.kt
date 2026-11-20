package com.hugoapps.labbench.domain.units

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnitsAndParsingTest {

    @Test
    fun `mass round-trip conversions and auto-scaling`() {
        val m = Mass(0.0294, MassUnit.G)
        assertEquals(29.4, m.inUnit(MassUnit.MG), 1e-9)
        assertEquals(29_400.0, m.inUnit(MassUnit.UG), 1e-6)
        assertEquals("29.4 mg", m.format())
    }

    @Test
    fun `volume round-trip conversions and auto-scaling`() {
        val v = Volume(0.0005, VolumeUnit.L)
        assertEquals(0.5, v.inUnit(VolumeUnit.ML), 1e-9)
        assertEquals(500.0, v.toMicroliters(), 1e-6)
        assertEquals("500 µL", v.format())

        // SPEC §3.4: never more than 2 decimals for µL values
        val subUl = Volume(18.375, VolumeUnit.UL)
        assertEquals("18.38 µL", subUl.format())
    }

    @Test
    fun `concentration molar to mass conversion with MW`() {
        // 1 M NaCl (MW = 58.44) = 58.44 g/L = 58.44 mg/mL = 5.844 % w/v
        val oneMolar = Concentration(1.0, ConcentrationUnit.M)
        assertEquals(58.44, oneMolar.toGramsPerLiter(58.44)!!, 1e-9)
        assertEquals(58.44, oneMolar.inUnit(ConcentrationUnit.MG_PER_ML, 58.44)!!, 1e-9)
        assertEquals(5.844, oneMolar.inUnit(ConcentrationUnit.PERCENT_W_V, 58.44)!!, 1e-9)

        // Without MW, crossing molar <-> mass returns null
        assertNull(oneMolar.inUnit(ConcentrationUnit.MG_PER_ML, null))
        assertNull(Concentration(10.0, ConcentrationUnit.X).toMolar(58.44))
    }

    @Test
    fun `golden D-4 input parser accepts both comma and dot decimal separators`() {
        val comma = NumberParser.parsePositiveDouble("0,5")
        val dot = NumberParser.parsePositiveDouble("0.5")

        assertTrue(comma is ParseResult.Success)
        assertTrue(dot is ParseResult.Success)
        assertEquals(0.5, comma.getOrNull()!!, 1e-12)
        assertEquals(0.5, dot.getOrNull()!!, 1e-12)
    }

    @Test
    fun `input parser rejects empty, negative, zero, and thousands separators`() {
        assertTrue(NumberParser.parsePositiveDouble("") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("   ") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("0") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("-2.5") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("1,000.0") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("1.000,0") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("1 000") is ParseResult.Error)
        assertTrue(NumberParser.parsePositiveDouble("NaN") is ParseResult.Error)
    }

    @Test
    fun `non-negative parser accepts zero and positive decimals with dot or comma`() {
        val zeroInt = NumberParser.parseNonNegativeDouble("0")
        val zeroDot = NumberParser.parseNonNegativeDouble("0.0")
        val zeroComma = NumberParser.parseNonNegativeDouble("0,0")
        val negZero = NumberParser.parseNonNegativeDouble("-0")
        val posComma = NumberParser.parseNonNegativeDouble("1,25")

        assertTrue(zeroInt is ParseResult.Success)
        assertTrue(zeroDot is ParseResult.Success)
        assertTrue(zeroComma is ParseResult.Success)
        assertTrue(negZero is ParseResult.Success)
        assertTrue(posComma is ParseResult.Success)

        assertEquals(0.0, zeroInt.getOrNull()!!, 1e-12)
        assertEquals(0.0, zeroDot.getOrNull()!!, 1e-12)
        assertEquals(0.0, zeroComma.getOrNull()!!, 1e-12)
        assertEquals(0.0, negZero.getOrNull()!!, 1e-12)
        assertEquals(1.25, posComma.getOrNull()!!, 1e-12)
    }

    @Test
    fun `non-negative parser rejects empty, negative, thousands separators, and NaN`() {
        assertTrue(NumberParser.parseNonNegativeDouble("") is ParseResult.Error)
        assertTrue(NumberParser.parseNonNegativeDouble("   ") is ParseResult.Error)
        assertTrue(NumberParser.parseNonNegativeDouble("-0.1") is ParseResult.Error)
        assertTrue(NumberParser.parseNonNegativeDouble("-2.5") is ParseResult.Error)
        assertTrue(NumberParser.parseNonNegativeDouble("1,000.0") is ParseResult.Error)
        assertTrue(NumberParser.parseNonNegativeDouble("1.000,0") is ParseResult.Error)
        assertTrue(NumberParser.parseNonNegativeDouble("NaN") is ParseResult.Error)
    }
}
