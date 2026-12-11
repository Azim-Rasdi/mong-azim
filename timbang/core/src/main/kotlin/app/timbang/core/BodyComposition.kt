package app.timbang.core

/**
 * Mi body composition formulas, ported from lolouk44/xiaomi_mi_scale
 * (src/Xiaomi_Scale_Body_Metrics.py, MIT licence; see THIRD_PARTY.md).
 * Skeletal muscle % follows Janssen et al., J Appl Physiol 89:465-471 (2000).
 */
object BodyComposition {

    fun compute(weightKg: Double, impedance: Int?, heightCm: Double?, age: Int?, sex: Sex?): Composition {
        if (heightCm == null || heightCm <= 0) return Composition(null, null, null, null, null, null, null, null)
        val bmi = clamp(weightKg / ((heightCm / 100) * (heightCm / 100)), 10.0, 90.0)
        if (impedance == null || age == null || sex == null) {
            return Composition(bmi, null, null, null, null, null, null, null)
        }
        val m = Metrics(weightKg, heightCm, age.toDouble(), sex == Sex.FEMALE, impedance.toDouble())
        val fat = m.fatPct()
        val bone = m.boneMass()
        return Composition(
            bmi = bmi,
            bodyFatPct = fat,
            leanMassKg = m.leanMass(fat, bone),
            boneMassKg = bone,
            bodyWaterPct = m.waterPct(fat),
            visceralFat = m.visceralFat(),
            bmrKcal = m.bmr(),
            musclePct = m.musclePct(),
        )
    }

    private fun clamp(v: Double, lo: Double, hi: Double) = v.coerceIn(lo, hi)

    private class Metrics(val w: Double, val h: Double, val age: Double, val female: Boolean, val imp: Double) {

        fun lbmCoefficient(): Double =
            (h * 9.058 / 100) * (h / 100) + w * 0.32 + 12.226 - imp * 0.0068 - age * 0.0542

        fun bmr(): Double {
            var bmr = if (female) 864.6 + w * 10.2036 - h * 0.39336 - age * 6.204
            else 877.8 + w * 14.916 - h * 0.726 - age * 8.976
            if (female && bmr > 2996) bmr = 5000.0 else if (!female && bmr > 2322) bmr = 5000.0
            return clamp(bmr, 500.0, 10000.0)
        }

        fun fatPct(): Double {
            val const = when {
                female && age <= 49 -> 9.25
                female -> 7.25
                else -> 0.8
            }
            val coefficient = when {
                !female && w < 61 -> 0.98
                female && w > 60 -> 0.96 * (if (h > 160) 1.03 else 1.0)
                female && w < 50 -> 1.02 * (if (h > 160) 1.03 else 1.0)
                else -> 1.0
            }
            var fat = (1.0 - ((lbmCoefficient() - const) * coefficient) / w) * 100
            if (fat > 63) fat = 75.0
            return clamp(fat, 5.0, 75.0)
        }

        /** Everything but fat and bone (what openScale and the Mi app call "muscle mass"). */
        fun leanMass(fat: Double, bone: Double): Double {
            var lean = w - fat / 100 * w - bone
            if (female && lean >= 84) lean = 120.0 else if (!female && lean >= 93.5) lean = 120.0
            return clamp(lean, 10.0, 120.0)
        }

        /** Skeletal muscle from height and impedance (Janssen 2000), as a share of body weight. */
        fun musclePct(): Double {
            val kg = 0.401 * h * h / imp + (if (female) 0.0 else 3.825) - 0.071 * age + 5.102
            return clamp(kg / w * 100, 10.0, 60.0)
        }

        fun waterPct(fat: Double): Double {
            var water = (100 - fat) * 0.7
            val coefficient = if (water <= 50) 1.02 else 0.98
            if (water * coefficient >= 65) water = 75.0
            return clamp(water * coefficient, 35.0, 75.0)
        }

        fun boneMass(): Double {
            val base = if (female) 0.245691014 else 0.18016894
            var bone = (base - lbmCoefficient() * 0.05158) * -1
            bone += if (bone > 2.2) 0.1 else -0.1
            if (female && bone > 5.1) bone = 8.0 else if (!female && bone > 5.2) bone = 8.0
            return clamp(bone, 0.5, 8.0)
        }

        fun visceralFat(): Double {
            val v = if (female) {
                if (w > (13 - h * 0.5) * -1) {
                    val subsub = (h * 1.45 + h * 0.1158 * h) - 120
                    (w * 500 / subsub - 6) + age * 0.07
                } else {
                    val sub = 0.691 + h * -0.0024 + h * -0.0024
                    ((h * 0.027 - sub * w) * -1) + age * 0.07 - age
                }
            } else {
                if (h < w * 1.6) {
                    val sub = (h * 0.4 - h * (h * 0.0826)) * -1
                    (w * 305) / (sub + 48) - 2.9 + age * 0.15
                } else {
                    val sub = 0.765 + h * -0.0015
                    ((h * 0.143 - w * sub) * -1) + age * 0.15 - 5.0
                }
            }
            return clamp(v, 1.0, 50.0)
        }
    }
}
