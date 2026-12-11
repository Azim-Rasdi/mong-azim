package app.timbang.core

/** How far either side of someone's first weigh-in their weight range reaches. */
const val AUTO_RANGE_KG = 15.0

object PersonAssigner {
    /** The only person whose weight range holds [weightKg]; null when nobody or several do. People without a range are skipped. */
    fun guess(weightKg: Double, people: List<Person>): Person? =
        people.filter { p -> p.minKg != null && p.maxKg != null && weightKg >= p.minKg && weightKg <= p.maxKg }.singleOrNull()
}

/** This person with a range of [AUTO_RANGE_KG] either side of [weightKg] if they have none yet; otherwise unchanged. */
fun Person.withRangeFrom(weightKg: Double): Person =
    if (minKg != null && maxKg != null) this
    else copy(minKg = (weightKg - AUTO_RANGE_KG).coerceAtLeast(0.0), maxKg = weightKg + AUTO_RANGE_KG)
