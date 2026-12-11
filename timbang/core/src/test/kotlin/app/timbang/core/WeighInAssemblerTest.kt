package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class WeighInAssemblerTest {
    private val t0 = LocalDateTime.of(2027, 2, 15, 7, 1, 40)

    private fun p(raw: Int, ctrl1: Int, imp: Int = 0, time: LocalDateTime = t0) =
        MiScalePacket.parse(packet(weightRaw = raw, impedance = imp, ctrl1 = ctrl1, time = time))!!

    private val unstable = 0x00
    private val stable = 0x20
    private val stableImp = 0x22
    private val removed = 0xA0

    @Test
    fun emitsOnStableWithImpedance() {
        val a = WeighInAssembler()
        assertNull(a.onPacket(p(18000, unstable), 0))
        val w = a.onPacket(p(18860, stableImp, imp = 500), 1_000)
        assertNotNull(w)
        assertEquals(94.3, w!!.weightKg, 1e-9)
        assertEquals(500, w.impedance)
        assertEquals(1_000, w.receivedAtMillis)
        assertEquals(t0, w.scaleTime)
    }

    @Test
    fun liveShowsLatestWeight() {
        val a = WeighInAssembler()
        a.onPacket(p(18000, unstable), 0)
        assertEquals(90.0, a.live!!, 1e-9)
    }

    @Test
    fun ignoresUnstabilized() {
        val a = WeighInAssembler()
        assertNull(a.onPacket(p(18000, unstable), 0))
        assertNull(a.onTick(20_000))
        assertNull(a.onPacket(p(18000, unstable or 0x80), 21_000))
    }

    @Test
    fun fallbackAfter15sWithoutImpedance() {
        val a = WeighInAssembler()
        assertNull(a.onPacket(p(18860, stable), 1_000))
        assertNull(a.onTick(15_999))
        val w = a.onTick(16_000)
        assertNotNull(w)
        assertNull(w!!.impedance)
        assertEquals(1_000, w.receivedAtMillis)
    }

    @Test
    fun emitsOnRemovedWithoutImpedance() {
        val a = WeighInAssembler()
        a.onPacket(p(18860, stable), 1_000)
        val w = a.onPacket(p(0, removed), 3_000)
        assertNotNull(w)
        assertEquals(94.3, w!!.weightKg, 1e-9)
    }

    @Test
    fun repeatedPacketsEmitOnce() {
        val a = WeighInAssembler()
        val emitted = (0 until 5).mapNotNull { a.onPacket(p(18860, stableImp, imp = 500), it * 500L) }
        assertEquals(1, emitted.size)
        assertNull(a.onPacket(p(18860, stable), 3_000))
        assertNull(a.onPacket(p(0, removed), 4_000))
        assertNull(a.onTick(60_000))
    }

    @Test
    fun newWeighInAfterPreviousEmitted() {
        val a = WeighInAssembler()
        assertNotNull(a.onPacket(p(18860, stableImp, imp = 500), 0))
        val later = t0.plusMinutes(5)
        assertNotNull(a.onPacket(p(18840, stableImp, imp = 505, time = later), 300_000))
    }
}
