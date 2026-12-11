package app.timbang.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DateFieldTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun tappingTheFieldOpensACalendarAndOkKeepsTheDate() {
        var picked: LocalDate? = LocalDate.of(2027, 6, 1)
        compose.setContent {
            var v by remember { mutableStateOf(picked) }
            DateField("Goal date", v, { v = it; picked = it })
        }
        compose.onNodeWithText("1 Jun 2027").performClick()
        compose.onNodeWithText("OK").performClick()
        assertEquals(LocalDate.of(2027, 6, 1), picked)
        compose.onNodeWithText("OK").assertDoesNotExist()
    }

    @Test
    fun clearEmptiesAnOptionalDate() {
        var picked: LocalDate? = LocalDate.of(1990, 1, 15)
        compose.setContent {
            var v by remember { mutableStateOf(picked) }
            DateField("Birth date", v, { v = it; picked = it }, clearable = true)
        }
        compose.onNodeWithText("15 Jan 1990").performClick()
        compose.onNodeWithText("Clear").performClick()
        assertNull(picked)
        compose.onNodeWithText("Tap to choose").assertExists()
    }
}
