package app.timbang.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

/** Reads the GitHub releases list and says whether a newer Timbang is out. */
object UpdateCheck {
    const val RELEASES_URL = "https://api.github.com/repos/azim-rasdi/mong-azim/releases?per_page=30"
    const val TAG_PREFIX = "timbang-v"

    data class Update(val version: String, val url: String)

    fun newer(releasesJson: String, current: String): Update? {
        val list = runCatching { Json.parseToJsonElement(releasesJson) as? JsonArray }.getOrNull() ?: return null
        return list.mapNotNull { it as? JsonObject }
            .filter { it.flag("draft") != true && it.flag("prerelease") != true }
            .mapNotNull { r ->
                val tag = r.text("tag_name") ?: return@mapNotNull null
                if (!tag.startsWith(TAG_PREFIX)) return@mapNotNull null
                val version = tag.removePrefix(TAG_PREFIX)
                val apk = runCatching { r["assets"]?.jsonArray }.getOrNull()
                    ?.mapNotNull { it as? JsonObject }
                    ?.firstOrNull { it.text("name")?.endsWith(".apk") == true }
                    ?.text("browser_download_url")
                val url = apk ?: r.text("html_url") ?: return@mapNotNull null
                Update(version, url)
            }
            .filter { isNewer(it.version, current) }
            .maxWithOrNull { a, b -> compare(a.version, b.version) }
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0

    private fun compare(a: String, b: String): Int {
        val x = parts(a); val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = (x.getOrElse(i) { 0 }).compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    private fun parts(v: String) = v.trim().split('.').map { p -> p.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    private fun JsonObject.text(key: String) = runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()
    private fun JsonObject.flag(key: String) = runCatching { this[key]?.jsonPrimitive?.booleanOrNull }.getOrNull()
}
