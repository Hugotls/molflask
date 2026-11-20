package com.hugoapps.labbench.domain.units

enum class MassUnit(val symbol: String, val factorToGrams: Double) {
    G("g", 1.0),
    MG("mg", 1e-3),
    UG("µg", 1e-6),
    NG("ng", 1e-9);
}

enum class VolumeUnit(val symbol: String, val factorToLiters: Double) {
    L("L", 1.0),
    ML("mL", 1e-3),
    UL("µL", 1e-6),
    NL("nL", 1e-9);

    val factorToMicroliters: Double get() = factorToLiters * 1e6
}

enum class ConcentrationDimension {
    MOLAR,
    MASS_PER_VOLUME,
    FOLD_X,
    PERCENT_V_V
}

enum class ConcentrationUnit(
    val symbol: String,
    val dimension: ConcentrationDimension,
    val factorToCanonical: Double
) {
    // Canonical = M (mol/L)
    M("M", ConcentrationDimension.MOLAR, 1.0),
    MM("mM", ConcentrationDimension.MOLAR, 1e-3),
    UM("µM", ConcentrationDimension.MOLAR, 1e-6),
    NM("nM", ConcentrationDimension.MOLAR, 1e-9),
    PM("pM", ConcentrationDimension.MOLAR, 1e-12),

    // Canonical = g/L (note: 1 mg/mL = 1 g/L; 1 ng/µL = 1 µg/mL = 1e-3 g/L; 1% w/v = 10 g/L)
    G_PER_L("g/L", ConcentrationDimension.MASS_PER_VOLUME, 1.0),
    MG_PER_ML("mg/mL", ConcentrationDimension.MASS_PER_VOLUME, 1.0),
    UG_PER_ML("µg/mL", ConcentrationDimension.MASS_PER_VOLUME, 1e-3),
    NG_PER_UL("ng/µL", ConcentrationDimension.MASS_PER_VOLUME, 1e-3),
    PERCENT_W_V("% w/v", ConcentrationDimension.MASS_PER_VOLUME, 10.0),

    // Dimensionless (dilution only, same-unit to same-unit)
    X("X", ConcentrationDimension.FOLD_X, 1.0),
    PERCENT_V_V("% v/v", ConcentrationDimension.PERCENT_V_V, 1.0);

    val isMolar: Boolean get() = dimension == ConcentrationDimension.MOLAR
    val isMassPerVolume: Boolean get() = dimension == ConcentrationDimension.MASS_PER_VOLUME
    val isDimensionless: Boolean
        get() = dimension == ConcentrationDimension.FOLD_X ||
            dimension == ConcentrationDimension.PERCENT_V_V
}

data class Mass(val value: Double, val unit: MassUnit) {
    fun toGrams(): Double = value * unit.factorToGrams

    fun inUnit(target: MassUnit): Double = toGrams() / target.factorToGrams

    fun convertTo(target: MassUnit): Mass = Mass(inUnit(target), target)

    fun autoScale(): Mass {
        val g = toGrams()
        val absG = kotlin.math.abs(g)
        val bestUnit = when {
            absG == 0.0 -> unit
            absG >= 1.0 -> MassUnit.G
            absG >= 1e-3 -> MassUnit.MG
            absG >= 1e-6 -> MassUnit.UG
            else -> MassUnit.NG
        }
        return convertTo(bestUnit)
    }

    fun format(): String = DisplayFormatter.formatMass(this)

    companion object {
        fun fromGrams(grams: Double, unit: MassUnit = MassUnit.G): Mass =
            Mass(grams / unit.factorToGrams, unit)
    }
}

data class Volume(val value: Double, val unit: VolumeUnit) {
    fun toLiters(): Double = value * unit.factorToLiters

    fun toMicroliters(): Double = value * unit.factorToMicroliters

    fun inUnit(target: VolumeUnit): Double = toLiters() / target.factorToLiters

    fun convertTo(target: VolumeUnit): Volume = Volume(inUnit(target), target)

    fun autoScale(): Volume {
        val liters = toLiters()
        val absL = kotlin.math.abs(liters)
        val bestUnit = when {
            absL == 0.0 -> unit
            absL >= 1.0 -> VolumeUnit.L
            absL >= 1e-3 -> VolumeUnit.ML
            absL >= 1e-6 -> VolumeUnit.UL
            else -> VolumeUnit.NL
        }
        return convertTo(bestUnit)
    }

    fun format(): String = DisplayFormatter.formatVolume(this)

    companion object {
        fun fromLiters(liters: Double, unit: VolumeUnit = VolumeUnit.L): Volume =
            Volume(liters / unit.factorToLiters, unit)

        fun fromMicroliters(ul: Double, unit: VolumeUnit = VolumeUnit.UL): Volume =
            fromLiters(ul * 1e-6, unit)
    }
}

data class Concentration(val value: Double, val unit: ConcentrationUnit) {
    /**
     * Converts to molarity (mol/L).
     * If this concentration is mass/volume, [molecularWeightGPerMol] (> 0) is required.
     * Returns null if conversion is impossible (dimensionless or missing/invalid MW).
     */
    fun toMolar(molecularWeightGPerMol: Double? = null): Double? = when (unit.dimension) {
        ConcentrationDimension.MOLAR -> value * unit.factorToCanonical
        ConcentrationDimension.MASS_PER_VOLUME -> {
            if (molecularWeightGPerMol != null && molecularWeightGPerMol > 0.0) {
                (value * unit.factorToCanonical) / molecularWeightGPerMol
            } else {
                null
            }
        }
        else -> null
    }

    /**
     * Converts to mass concentration (g/L).
     * If this concentration is molar, [molecularWeightGPerMol] (> 0) is required.
     * Returns null if conversion is impossible (dimensionless or missing/invalid MW).
     */
    fun toGramsPerLiter(molecularWeightGPerMol: Double? = null): Double? = when (unit.dimension) {
        ConcentrationDimension.MASS_PER_VOLUME -> value * unit.factorToCanonical
        ConcentrationDimension.MOLAR -> {
            if (molecularWeightGPerMol != null && molecularWeightGPerMol > 0.0) {
                (value * unit.factorToCanonical) * molecularWeightGPerMol
            } else {
                null
            }
        }
        else -> null
    }

    /**
     * Converts this concentration to [target] unit, using [molecularWeightGPerMol] when crossing
     * between molar and mass/volume dimensions. Returns null if the dimensions are incompatible.
     */
    fun inUnit(target: ConcentrationUnit, molecularWeightGPerMol: Double? = null): Double? {
        if (unit.dimension == target.dimension) {
            return (value * unit.factorToCanonical) / target.factorToCanonical
        }
        return when (target.dimension) {
            ConcentrationDimension.MOLAR -> {
                val molar = toMolar(molecularWeightGPerMol) ?: return null
                molar / target.factorToCanonical
            }
            ConcentrationDimension.MASS_PER_VOLUME -> {
                val gPerL = toGramsPerLiter(molecularWeightGPerMol) ?: return null
                gPerL / target.factorToCanonical
            }
            else -> null
        }
    }

    fun autoScale(): Concentration {
        return when (unit.dimension) {
            ConcentrationDimension.MOLAR -> {
                val m = value * unit.factorToCanonical
                val absM = kotlin.math.abs(m)
                val best = when {
                    absM == 0.0 -> unit
                    absM >= 1.0 -> ConcentrationUnit.M
                    absM >= 1e-3 -> ConcentrationUnit.MM
                    absM >= 1e-6 -> ConcentrationUnit.UM
                    absM >= 1e-9 -> ConcentrationUnit.NM
                    else -> ConcentrationUnit.PM
                }
                Concentration(m / best.factorToCanonical, best)
            }
            ConcentrationDimension.MASS_PER_VOLUME -> {
                if (unit == ConcentrationUnit.PERCENT_W_V) return this
                val gPerL = value * unit.factorToCanonical
                val absG = kotlin.math.abs(gPerL)
                val best = when {
                    absG == 0.0 -> unit
                    absG >= 1.0 -> ConcentrationUnit.G_PER_L
                    else -> ConcentrationUnit.UG_PER_ML
                }
                Concentration(gPerL / best.factorToCanonical, best)
            }
            else -> this
        }
    }

    fun format(): String = DisplayFormatter.formatConcentration(this)
}
