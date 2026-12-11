package app.timbang.core

import java.time.LocalDateTime

/** A finished weigh-in: the final stable reading of one step on the scale. */
data class WeighIn(
    val weightKg: Double,
    val impedance: Int?,
    val scaleTime: LocalDateTime,
    val receivedAtMillis: Long,
)

/**
 * Turns the stream of scale advertisements into finished weigh-ins.
 * Emits at the first stable packet with impedance; without impedance, emits the
 * last stable packet when the weight is removed or [fallbackMillis] after it.
 * Each (scale time, weight) is emitted at most once.
 */
class WeighInAssembler(private val fallbackMillis: Long = 15_000) {
    private data class Key(val scaleTime: LocalDateTime, val weightKg: Double)

    private val emitted = mutableSetOf<Key>()
    private var pending: WeighIn? = null

    /** The latest weight the scale showed, for the live display. */
    var live: Double? = null
        private set

    fun onPacket(p: MiScalePacket, nowMillis: Long): WeighIn? {
        if (p.removed) {
            return pending?.let { emit(it) }
        }
        live = p.weightKg
        if (!p.stabilized) return null
        val candidate = WeighIn(p.weightKg, p.impedance, p.scaleTime, nowMillis)
        if (Key(p.scaleTime, p.weightKg) in emitted) return null
        if (p.impedance != null) return emit(candidate)
        pending = candidate
        return null
    }

    fun onTick(nowMillis: Long): WeighIn? {
        val w = pending ?: return null
        return if (nowMillis - w.receivedAtMillis >= fallbackMillis) emit(w) else null
    }

    private fun emit(w: WeighIn): WeighIn? {
        pending = null
        return if (emitted.add(Key(w.scaleTime, w.weightKg))) w else null
    }
}
