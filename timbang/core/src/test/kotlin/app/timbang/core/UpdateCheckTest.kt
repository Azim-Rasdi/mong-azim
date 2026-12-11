package app.timbang.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UpdateCheckTest {
    private fun release(tag: String, apk: Boolean = true, draft: Boolean = false, pre: Boolean = false) = """
        {"tag_name":"$tag","draft":$draft,"prerelease":$pre,
         "html_url":"https://github.com/o/r/releases/tag/$tag",
         "assets":[${if (apk) """{"name":"timbang-$tag.apk","browser_download_url":"https://dl/$tag.apk"}""" else ""}]}
    """

    @Test fun newerTimbangReleaseIsOffered() {
        val json = "[${release("timbang-v0.1.5")},${release("timbang-v0.1.4")}]"
        val u = UpdateCheck.newer(json, "0.1.4")!!
        assertEquals("0.1.5", u.version)
        assertEquals("https://dl/timbang-v0.1.5.apk", u.url)
    }

    @Test fun sameOrOlderIsNotOffered() {
        assertNull(UpdateCheck.newer("[${release("timbang-v0.1.4")}]", "0.1.4"))
        assertNull(UpdateCheck.newer("[${release("timbang-v0.1.3")}]", "0.1.4"))
    }

    @Test fun comparesNumbersNotText() {
        assertEquals("0.1.10", UpdateCheck.newer("[${release("timbang-v0.1.10")}]", "0.1.9")?.version)
        assertTrue(UpdateCheck.isNewer("1.0", "0.9.9"))
    }

    @Test fun skipsDraftsPrereleasesAndOtherTags() {
        val json = "[${release("timbang-v0.2.0", draft = true)},${release("timbang-v0.1.9", pre = true)},${release("other-v9.0.0")}]"
        assertNull(UpdateCheck.newer(json, "0.1.4"))
    }

    @Test fun fallsBackToReleasePageWithoutApk() {
        assertEquals(
            "https://github.com/o/r/releases/tag/timbang-v0.1.5",
            UpdateCheck.newer("[${release("timbang-v0.1.5", apk = false)}]", "0.1.4")?.url,
        )
    }

    @Test fun badInputGivesNothing() {
        assertNull(UpdateCheck.newer("not json", "0.1.4"))
        assertNull(UpdateCheck.newer("{\"message\":\"rate limited\"}", "0.1.4"))
    }
}
