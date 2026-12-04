package ir.daylight.timeline

import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.model.TimelineMath
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TimelineMathTest {
    private val date = LocalDate.of(2026, 12, 4)
    private fun task(start: Int, duration: Int) = PlanTask(date = date, startMinute = start, durationMinutes = duration, title = "کار")

    @Test fun noonAndCurrentTimeUseTheSameLinearScale() {
        assertEquals(2040f, TimelineMath.yAtMinute(720f, 2.8f, 24f), 0.01f)
        assertEquals(2112.8f, TimelineMath.yAtMinute(746f, 2.8f, 24f), 0.01f)
    }

    @Test fun heightIsExactlyProportionalToDuration() {
        assertEquals(3f, TimelineMath.heightForDuration(90, 2.8f) / TimelineMath.heightForDuration(30, 2.8f), 0.001f)
        assertEquals(2.8f, TimelineMath.heightForDuration(1, 2.8f), 0.001f)
    }

    @Test fun hitTestingClampsAndSnapsToFifteenMinutes() {
        assertEquals(0, TimelineMath.slotAtY(-40f, 3f, 24f))
        assertEquals(735, TimelineMath.slotAtY(24f + 746 * 3f, 3f, 24f))
        assertEquals(1425, TimelineMath.slotAtY(99999f, 3f, 24f))
    }

    @Test fun minuteRoundTripPreservesEveryMinute() {
        for (minute in 0..1439) {
            val y = TimelineMath.yAtMinute(minute.toFloat(), 3f, 24f)
            assertEquals(minute, TimelineMath.minuteAtY(y, 3f, 24f))
        }
    }

    @Test fun nextTaskTransitionsAtStartAndEnd() {
        val morning = task(480, 30)
        val midday = task(720, 60)
        val tasks = listOf(midday, morning)
        assertEquals(morning, TimelineMath.activeOrNext(tasks, 479))
        assertEquals(morning, TimelineMath.activeOrNext(tasks, 480))
        assertEquals(midday, TimelineMath.activeOrNext(tasks, 510))
        assertEquals(midday, TimelineMath.activeOrNext(tasks, 779))
        assertNull(TimelineMath.activeOrNext(tasks, 780))
        assertNull(TimelineMath.activeOrNext(emptyList(), 0))
    }

    @Test fun newTaskFitsBeforeNextTaskAndMidnight() {
        assertEquals(15, TimelineMath.freeDuration(listOf(task(615, 20)), 600))
        assertEquals(30, TimelineMath.freeDuration(emptyList(), 600))
        assertEquals(1, TimelineMath.freeDuration(emptyList(), 1439))
    }
}
