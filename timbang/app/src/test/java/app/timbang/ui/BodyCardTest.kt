package app.timbang.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.timbang.core.Composition
import app.timbang.core.DashboardStats
import app.timbang.core.HcStatus
import app.timbang.core.Reading
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset

/** Invented numbers only. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BodyCardTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.of(2027, 3, 31)

    private fun r(daysAgo: Long, fat: Double?) = today.minusDays(daysAgo).let { d ->
        Reading("$d", d.atTime(7, 0).toInstant(ZoneOffset.ofHours(8)).toEpochMilli(), 8 * 3600, "me", 90.0, null,
            Composition(null, fat, fat?.let { 60.0 }, null, null, null, null), HcStatus.NOT_SENT)
    }

    @Test fun showsSevenDayAveragesWithWeekAndMonthMovementAndAChart() {
        val points = DashboardStats.morning((0L..40L).map { r(it, 30.0 + 0.1 * it) })
        compose.setContent { BodyCard(points, today, bodyChange = null) }
        compose.onNodeWithText("7-day avg").assertExists()
        compose.onNodeWithText("30.3%").assertExists()
        compose.onNodeWithText("−0.7").assertExists()
        compose.onNodeWithText("−3.0").assertExists()
        compose.onAllNodesWithText("Lean mass")[1].performClick()   // the chart chip (the table row comes first)
        compose.onNodeWithText("━ 7-day avg").assertExists()
    }

    @Test fun saysSoWhenThereIsNoRecentBarefootWeighIn() {
        compose.setContent { BodyCard(DashboardStats.morning(listOf(r(20, 30.0), r(0, null))), today, bodyChange = null) }
        compose.onNodeWithText("No barefoot weigh-in", substring = true).assertExists()
    }
}
