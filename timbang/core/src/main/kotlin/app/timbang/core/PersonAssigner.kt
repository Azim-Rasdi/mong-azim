package app.timbang.core

/** How far from someone's latest weigh-in a new weight can be and still be guessed as theirs. */
const val MATCH_KG = 10.0

object PersonAssigner {
    /**
     * The only person whose latest weight ([latestKg], by person id) is within [MATCH_KG] of [weightKg];
     * null when nobody or several are. Someone with no weigh-ins yet is never guessed.
     */
    fun guess(weightKg: Double, people: List<Person>, latestKg: Map<String, Double>): Person? =
        people.filter { p -> latestKg[p.id]?.let { kotlin.math.abs(weightKg - it) <= MATCH_KG } == true }.singleOrNull()

    /** Each person's most recent weight. */
    fun latestWeights(readings: List<Reading>): Map<String, Double> =
        readings.filter { it.personId != null }
            .groupBy { it.personId!! }
            .mapValues { (_, rs) -> rs.maxBy { it.timeMillis }.weightKg }
}
