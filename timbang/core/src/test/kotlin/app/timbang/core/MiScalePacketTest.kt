package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

internal fun packet(
    weightRaw: Int,
    impedance: Int = 0,
    ctrl0: Int = 0x02,
    ctrl1: Int = 0x22,
    time: LocalDateTime = LocalDateTime.of(2027, 2, 15, 7, 1, 40),
): ByteArray = byteArrayOf(
    ctrl0.toByte(), ctrl1.toByte(),
    (time.year and 0xFF).toByte(), (time.year shr 8).toByte(),
    time.monthValue.toByte(), time.dayOfMonth.toByte(),
    time.hour.toByte(), time.minute.toByte(), time.second.toByte(),
    (impedance and 0xFF).toByte(), (impedance shr 8).toByte(),
    (weightRaw and 0xFF).toByte(), (weightRaw shr 8).toByte(),
)

class MiScalePacketTest {
    @Test
    fun parsesStableKgWithImpedance() {
        val p = MiScalePacket.parse(packet(weightRaw = 18860, impedance = 500))!!
        assertEquals(94.3, p.weightKg, 1e-9)
        assertEquals(500, p.impedance)
        assertTrue(p.stabilized)
        assertFalse(p.removed)
        assertEquals(LocalDateTime.of(2027, 2, 15, 7, 1, 40), p.scaleTime)
    }

    @Test
    fun noImpedanceWhenBitClear() {
        val p = MiScalePacket.parse(packet(weightRaw = 18860, impedance = 500, ctrl1 = 0x20))!!
        assertNull(p.impedance)
        assertTrue(p.stabilized)
    }

    @Test
    fun zeroOrHugeImpedanceIsNull() {
        assertNull(MiScalePacket.parse(packet(weightRaw = 18860, impedance = 0))!!.impedance)
        assertNull(MiScalePacket.parse(packet(weightRaw = 18860, impedance = 3000))!!.impedance)
    }

    @Test
    fun removedAndUnstableFlags() {
        val p = MiScalePacket.parse(packet(weightRaw = 18860, ctrl1 = 0x80))!!
        assertTrue(p.removed)
        assertFalse(p.stabilized)
    }

    @Test
    fun lbsConverted() {
        val p = MiScalePacket.parse(packet(weightRaw = 20800, ctrl0 = 0x03))!!
        assertEquals(94.347, p.weightKg, 0.001)
    }

    @Test
    fun jinConverted() {
        val p = MiScalePacket.parse(packet(weightRaw = 18860, ctrl1 = 0x62))!!
        assertEquals(94.3, p.weightKg, 1e-9)
    }

    @Test
    fun wrongLengthReturnsNull() {
        assertNull(MiScalePacket.parse(ByteArray(12)))
        assertNull(MiScalePacket.parse(ByteArray(14)))
    }
}
