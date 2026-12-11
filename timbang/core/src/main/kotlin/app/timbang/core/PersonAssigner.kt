package app.timbang.core

object PersonAssigner {
    /** The only person whose weight range holds [weightKg]; null when nobody or several do. */
    fun guess(weightKg: Double, people: List<Person>): Person? =
        people.filter { weightKg >= it.minKg && weightKg <= it.maxKg }.singleOrNull()
}
