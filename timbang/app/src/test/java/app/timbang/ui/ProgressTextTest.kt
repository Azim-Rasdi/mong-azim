package app.timbang.ui

import app.timbang.core.BodyChange
import app.timbang.core.Forecast
import app.timbang.core.Milestones
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class ProgressTextTest {
    @Test fun forecastWording() {
        assertEquals("At this pace: 85 kg around 14 Aug 2027", forecastText(Forecast(LocalDate.of(2027, 8, 14), -0.7, false), 85.0))
        assertEquals("At this pace: more than 6 months to 85 kg", forecastText(Forecast(null, -0.1, true), 85.0))
        assertEquals("Not heading to 85 kg yet (+0.2 kg/week)", forecastText(Forecast(null, 0.2, false), 85.0))
        assertEquals("Goal date estimate after 2 weeks of weigh-ins", forecastText(null, 85.0))
    }

    @Test fun milestoneWording() {
        assertEquals("Milestone 3 of 10 · next 94.0 kg", milestoneText(Milestones(3, 10, 94.0)))
        assertEquals("All 10 milestones done 🎉", milestoneText(Milestones(10, 10, null)))
    }

    @Test fun bodyChangeWording() {
        assertEquals(
            "Last 29 days: −2.0 kg = fat −1.5 kg, lean −0.2 kg · ✓ lean holding",
            bodyChangeText(BodyChange(29, -2.0, -1.5, -0.2, true)),
        )
        assertEquals(
            "Last 20 days: −2.0 kg = fat −0.9 kg, lean −1.0 kg · ⚠ lean dropping",
            bodyChangeText(BodyChange(20, -2.0, -0.9, -1.0, false)),
        )
    }
}
