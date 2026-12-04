package ir.daylight.timeline.model

import java.time.LocalDate

data class PlanTask(
    val id: Long = 0,
    val date: LocalDate,
    val startMinute: Int,
    val durationMinutes: Int,
    val title: String,
    val location: String = "",
    val requiredItems: String = "",
) {
    val endMinute: Int get() = startMinute + durationMinutes
}

enum class ValidationIssue { TITLE, START, DURATION }

object TaskRules {
    const val DAY_MINUTES = 1440
    const val MAX_TITLE = 120
    const val MAX_OPTIONAL = 160

    fun validate(task: PlanTask): ValidationIssue? = when {
        task.title.isBlank() || task.title.length > MAX_TITLE -> ValidationIssue.TITLE
        task.startMinute !in 0 until DAY_MINUTES -> ValidationIssue.START
        task.durationMinutes !in 1..DAY_MINUTES ||
            task.durationMinutes > DAY_MINUTES - task.startMinute -> ValidationIssue.DURATION
        else -> null
    }

    fun overlaps(first: PlanTask, second: PlanTask): Boolean =
        first.date == second.date && first.startMinute < second.endMinute &&
            second.startMinute < first.endMinute

    /** Accept Persian, Arabic-Indic and ASCII digits; never depend on device locale. */
    fun asciiDigits(value: String): String = buildString {
        value.forEach { character ->
            val digit = Character.digit(character, 10)
            append(if (digit >= 0) ('0'.code + digit).toChar() else character)
        }
    }

    fun parseTime(value: String): Int? {
        val normalized = asciiDigits(value.trim())
        if (!normalized.matches(Regex("[0-9]{1,2}:[0-9]{2}"))) return null
        val (hours, minutes) = normalized.split(":").map(String::toInt)
        return if (hours in 0..23 && minutes in 0..59) hours * 60 + minutes else null
    }

    fun parseDuration(value: String): Int? = asciiDigits(value.trim()).toIntOrNull()
}

/** Session state is deliberately never restored from disk or a saved Activity state. */
class EditSession {
    @Volatile private var unlocked = false
    val isUnlocked: Boolean get() = unlocked
    @Synchronized fun unlock() { unlocked = true }
    @Synchronized fun lock() { unlocked = false }

    // Mutation holds this monitor until the SQLite transaction completes. Once lock()
    // returns, no previously queued write can pass the guard.
    @Synchronized fun <T> mutate(action: () -> T): T {
        check(unlocked) { "Editing is locked" }
        return action()
    }
}
