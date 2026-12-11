package app.timbang.core

import java.time.LocalDateTime

/** One Mi Body Composition Scale 2 advertisement (service data UUID 0x181B). */
data class MiScalePacket(
    val weightKg: Double,
    val impedance: Int?,
    val stabilized: Boolean,
    val removed: Boolean,
    val scaleTime: LocalDateTime,
) {
    companion object {
        private const val LB_TO_KG = 0.45359237
        private const val JIN_TO_KG = 0.5

        /** Parses the 13-byte service data; null if it is not that shape. */
        fun parse(data: ByteArray): MiScalePacket? {
            if (data.size != 13) return null
            fun u8(i: Int) = data[i].toInt() and 0xFF
            fun u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
            fun bit(b: Int, n: Int) = (b shr n) and 1 == 1

            val ctrl0 = u8(0)
            val ctrl1 = u8(1)
            val lbs = bit(ctrl0, 0)
            val jin = bit(ctrl1, 6)
            val raw = u16(11)
            val weightKg = when {
                lbs -> raw / 100.0 * LB_TO_KG
                jin -> raw / 100.0 * JIN_TO_KG
                else -> raw / 200.0
            }
            val rawImpedance = u16(9)
            val impedance = rawImpedance.takeIf { bit(ctrl1, 1) && it in 1 until 3000 }
            val time = runCatching {
                LocalDateTime.of(u16(2), u8(4), u8(5), u8(6), u8(7), u8(8))
            }.getOrElse { LocalDateTime.of(2000, 1, 1, 0, 0) }

            return MiScalePacket(
                weightKg = weightKg,
                impedance = impedance,
                stabilized = bit(ctrl1, 5),
                removed = bit(ctrl1, 7),
                scaleTime = time,
            )
        }
    }
}
