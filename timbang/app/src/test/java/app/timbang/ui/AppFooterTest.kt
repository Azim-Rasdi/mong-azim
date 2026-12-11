package app.timbang.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.timbang.core.UpdateCheck
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppFooterTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun showsVersionAndNoUpdateWhenUpToDate() {
        compose.setContent { AppFooter("0.1.4", checkUpdate = { null }, openUrl = {}) }
        compose.onNodeWithText("Timbang 0.1.4").assertExists()
        compose.waitForIdle()
        compose.onNodeWithText("Update available", substring = true).assertDoesNotExist()
    }

    @Test
    fun newerReleaseShowsDownloadLink() {
        var opened: String? = null
        compose.setContent {
            AppFooter("0.1.4", checkUpdate = { UpdateCheck.Update("0.1.5", "https://dl/x.apk") }, openUrl = { opened = it })
        }
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText("Download 0.1.5", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Download 0.1.5", substring = true).performClick()
        assertEquals("https://dl/x.apk", opened)
    }

    @Test
    fun coffeeButtonShowsTheQr() {
        compose.setContent { AppFooter("0.1.4", checkUpdate = { null }, openUrl = {}) }
        compose.onNodeWithText("Buy me a coffee", substring = true).performClick()
        compose.onNodeWithText("DuitNow", substring = true).assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.onNodeWithText("DuitNow", substring = true).assertDoesNotExist()
    }
}
