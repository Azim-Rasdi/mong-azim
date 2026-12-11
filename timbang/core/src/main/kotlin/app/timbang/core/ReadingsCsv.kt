package app.timbang.core

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Locale

/** History export: one row per reading, oldest first. */
object ReadingsCsv {
    private const val HEADER =
        "time,person,weight_kg,bmi,body_fat_pct,lean_mass_kg,bone_mass_kg,body_water_pct,visceral_fat,bmr_kcal,muscle_pct,health_connect"

    fun build(readings: List<Reading>, names: Map<String, String>): String = buildString {
        appendLine(HEADER)
        for (r in readings.sortedBy { it.timeMillis }) {
            val c = r.composition
            val time = OffsetDateTime.ofInstant(Instant.ofEpochMilli(r.timeMillis), ZoneOffset.ofTotalSeconds(r.zoneOffsetSeconds))
            val cells = listOf(
                time.toString(), quote(r.personId?.let { names[it] ?: it } ?: ""), num(r.weightKg),
                num(c.bmi), num(c.bodyFatPct), num(c.leanMassKg), num(c.boneMassKg), num(c.bodyWaterPct),
                num(c.visceralFat), num(c.bmrKcal), num(c.musclePct), r.hcStatus.name.lowercase(),
            )
            appendLine(cells.joinToString(","))
        }
    }

    private fun num(v: Double?) = v?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""

    private fun quote(s: String) =
        if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
}
