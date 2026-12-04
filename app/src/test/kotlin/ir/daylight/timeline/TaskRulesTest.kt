package ir.daylight.timeline

import ir.daylight.timeline.model.EditSession
import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.model.TaskRules
import ir.daylight.timeline.model.ValidationIssue
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class TaskRulesTest {
    private val day = LocalDate.of(2026, 12, 4)
    private fun task(start: Int = 600, duration: Int = 30, title: String = "مطالعه") =
        PlanTask(date = day, startMinute = start, durationMinutes = duration, title = title)

    @Test fun validTaskAndExactMidnightEndAreAccepted() {
        assertNull(TaskRules.validate(task()))
        assertNull(TaskRules.validate(task(1439, 1)))
        assertNull(TaskRules.validate(task(0, 1440)))
    }

    @Test fun blankAndOversizedTitlesAreRejected() {
        assertEquals(ValidationIssue.TITLE, TaskRules.validate(task(title = "  \n")))
        assertEquals(ValidationIssue.TITLE, TaskRules.validate(task(title = "x".repeat(121))))
    }

    @Test fun invalidStartTimesAreRejected() {
        for (start in listOf(-1, 1440, Int.MAX_VALUE)) {
            assertEquals(ValidationIssue.START, TaskRules.validate(task(start = start)))
        }
    }

    @Test fun nonpositiveCrossDayAndOverflowDurationsAreRejected() {
        for (duration in listOf(0, -30, 841, Int.MAX_VALUE)) {
            assertEquals(ValidationIssue.DURATION, TaskRules.validate(task(duration = duration)))
        }
    }

    @Test fun overlapsAreSymmetricAndIncludeContainment() {
        assertTrue(TaskRules.overlaps(task(), task(615, 60)))
        assertTrue(TaskRules.overlaps(task(615, 60), task()))
        assertTrue(TaskRules.overlaps(task(500, 200), task()))
    }

    @Test fun adjacentBlocksAndDifferentDatesDoNotConflict() {
        assertFalse(TaskRules.overlaps(task(), task(630)))
        assertFalse(TaskRules.overlaps(task(), task().copy(date = day.plusDays(1))))
    }

    @Test fun clockAcceptsPersianArabicAndAsciiDigits() {
        assertEquals(746, TaskRules.parseTime("۱۲:۲۶"))
        assertEquals(746, TaskRules.parseTime("١٢:٢٦"))
        assertEquals(5, TaskRules.parseTime(" 0:05 "))
        assertEquals(1439, TaskRules.parseTime("23:59"))
    }

    @Test fun malformedAndOutOfDayClocksAreRejected() {
        for (time in listOf("24:00", "12:60", "-1:00", "1:5", "12", "", "01:00:00", "x:00")) {
            assertNull(time, TaskRules.parseTime(time))
        }
    }

    @Test fun durationParsingIsLocalizedAndOverflowSafe() {
        assertEquals(90, TaskRules.parseDuration("۹۰"))
        assertEquals(30, TaskRules.parseDuration("٣٠"))
        assertNull(TaskRules.parseDuration("999999999999"))
        assertNull(TaskRules.parseDuration("1.5"))
    }

    @Test fun sessionStartsLockedAndRejectsMutation() {
        val session = EditSession()
        assertFalse(session.isUnlocked)
        assertThrows(IllegalStateException::class.java) { session.mutate { fail("Mutation ran") } }
    }

    @Test fun explicitUnlockAllowsWritesAndRelockRejectsQueuedWrites() {
        val session = EditSession()
        session.unlock()
        assertEquals(42, session.mutate { 42 })
        val queuedWrite = { session.mutate { 10 } }
        session.lock()
        assertThrows(IllegalStateException::class.java) { queuedWrite() }
    }
}
