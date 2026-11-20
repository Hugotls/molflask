package com.hugoapps.labbench.domain.units

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

object DisplayFormatter {
    private val SIG_FIG_4 = MathContext(4, RoundingMode.HALF_UP)

    /**
     * Formats [value] to 4 significant figures (stripping trailing zeros after decimal point),
     * optionally capping the number of decimal places at [maxDecimals].
     */
    fun formatNumber(value: Double, maxDecimals: Int? = null): String {
        if (!value.isFinite()) return value.toString()
        if (value == 0.0) return "0"

        var bd = BigDecimal.valueOf(value).round(SIG_FIG_4)
        if (maxDecimals != null && bd.scale() > maxDecimals) {
            bd = bd.setScale(maxDecimals, RoundingMode.HALF_UP)
        }
        val stripped = bd.stripTrailingZeros()
        return stripped.toPlainString()
    }

    /**
     * Formats a [Volume]. Auto-scales first; for µL values, caps at 2 decimal places per SPEC §3.4.
     */
    fun formatVolume(volume: Volume, autoScale: Boolean = true): String {
        val target = if (autoScale) volume.autoScale() else volume
        val maxDecimals = if (target.unit == VolumeUnit.UL) 2 else null
        return "${formatNumber(target.value, maxDecimals)} ${target.unit.symbol}"
    }

    fun formatMass(mass: Mass, autoScale: Boolean = true): String {
        val target = if (autoScale) mass.autoScale() else mass
        return "${formatNumber(target.value)} ${target.unit.symbol}"
    }

    fun formatConcentration(concentration: Concentration, autoScale: Boolean = true): String {
        val target = if (autoScale) concentration.autoScale() else concentration
        return "${formatNumber(target.value)} ${target.unit.symbol}"
    }
}
