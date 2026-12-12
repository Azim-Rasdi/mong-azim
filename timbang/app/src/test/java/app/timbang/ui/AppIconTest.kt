package app.timbang.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppIconTest {
    @get:Rule val compose = createComposeRule()

    @Test fun appIconDraws() {
        compose.setContent { AppIcon() }
        compose.onNodeWithContentDescription("Timbang").assertExists()
    }
}
