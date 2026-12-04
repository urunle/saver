package ir.daylight.timeline

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.database.sqlite.SQLiteConstraintException
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ImageButton
import android.widget.TextView
import ir.daylight.timeline.data.OverlapException
import ir.daylight.timeline.data.TaskRepository
import ir.daylight.timeline.model.EditSession
import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.ui.TimelineView
import ir.daylight.timeline.ui.UiFont
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.abs

/** Platform-only instrumented integration tests: no AndroidX or test runtime library. */
class PlannerTestRunner : Instrumentation() {
    override fun onCreate(arguments: Bundle?) { super.onCreate(arguments); start() }

    override fun onStart() {
        val tests = listOf(
            "sqlitePersistenceAndCrud" to ::sqlitePersistenceAndCrud,
            "lockedRepositoryRejectsEveryWrite" to ::lockedRepositoryRejectsEveryWrite,
            "overlapRejectedWithoutDataLoss" to ::overlapRejectedWithoutDataLoss,
            "cardsTagsRtlFontAndClock" to ::cardsTagsRtlFontAndClock,
            "activityStartsLockedAndEditorNeedsUnlock" to ::activityStartsLockedAndEditorNeedsUnlock,
        )
        var failures = 0
        val report = StringBuilder()
        tests.forEachIndexed { index, (name, test) ->
            val status = Bundle().apply {
                putString("class", javaClass.name); putString("test", name)
                putString("id", "PlannerTestRunner"); putInt("numtests", tests.size); putInt("current", index + 1)
            }
            sendStatus(1, status)
            try {
                test()
                report.append("PASS $name\n")
                status.putString("stream", ".")
                sendStatus(0, status)
            } catch (error: Throwable) {
                failures++
                status.putString("stack", error.stackTraceToString())
                status.putString("stream", "FAIL $name: $error\n")
                report.append("FAIL $name: ${error.stackTraceToString()}\n")
                sendStatus(-2, status)
            }
        }
        finish(if (failures == 0) Activity.RESULT_OK else Activity.RESULT_CANCELED, Bundle().apply {
            putString("stream", "\n$report\n${tests.size} tests, $failures failures\n")
            putInt("failures", failures)
        })
    }

    private val day = LocalDate.of(2026, 12, 4)
    private fun task(start: Int = 600) = PlanTask(date = day, startMinute = start, durationMinutes = 30, title = "مطالعه")

    private fun withDatabase(block: (EditSession, TaskRepository, String) -> Unit) {
        val name = "planner_qa_${System.nanoTime()}.db"
        val session = EditSession()
        val repo = TaskRepository(targetContext, session, name)
        try { block(session, repo, name) } finally { repo.close(); targetContext.deleteDatabase(name) }
    }

    private fun sqlitePersistenceAndCrud() = withDatabase { session, repo, name ->
        session.unlock()
        val id = repo.save(task().copy(location = "خانه", requiredItems = "کتاب"))
        repo.close()
        val reopened = TaskRepository(targetContext, session, name)
        try {
            val saved = reopened.tasksFor(day).single()
            check(saved.id == id && saved.location == "خانه" && saved.requiredItems == "کتاب")
            reopened.save(saved.copy(startMinute = 720, durationMinutes = 60, title = "استراحت"))
            check(reopened.tasksFor(day).single().startMinute == 720)
            check(reopened.tasksFor(day.plusDays(1)).isEmpty())
            reopened.delete(id)
            check(reopened.tasksFor(day).isEmpty())
        } finally { reopened.close() }
    }

    private fun lockedRepositoryRejectsEveryWrite() = withDatabase { session, repo, _ ->
        expect<IllegalStateException> { repo.save(task()) }
        session.unlock()
        val id = repo.save(task())
        session.lock()
        expect<IllegalStateException> { repo.save(task(720).copy(id = id)) }
        expect<IllegalStateException> { repo.delete(id) }
        check(repo.tasksFor(day).single().startMinute == 600)
    }

    private fun overlapRejectedWithoutDataLoss() = withDatabase { session, repo, _ ->
        session.unlock()
        repo.save(task())
        expect<OverlapException> { repo.save(task(615)) }
        check(repo.tasksFor(day).size == 1)
        repo.save(task(630)) // Adjacent boundary is allowed.
        expect<SQLiteConstraintException> {
            repo.writableDatabase.execSQL("INSERT INTO tasks(selected_date,start_minute,duration,title) VALUES(?,?,?,?)", arrayOf(day.toString(), 620, 30, "collision"))
        }
        check(repo.tasksFor(day).size == 2)
    }

    private fun cardsTagsRtlFontAndClock() {
        runOnMainSync {
            val font = UiFont(targetContext)
            val timeline = TimelineView(targetContext, font, {}, {})
            val first = task().copy(id = 1)
            val second = task(660).copy(id = 2, durationMinutes = 60, location = "خانه", requiredItems = "کتاب")
            timeline.layoutParams = ViewGroup.LayoutParams(1080, 1000)
            timeline.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY))
            timeline.layout(0, 0, 1080, 1000)
            timeline.submit(listOf(first, second), day) {}
            timeline.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(timeline.layoutParams.height, View.MeasureSpec.EXACTLY))
            timeline.layout(0, 0, 1080, timeline.layoutParams.height)
            val firstCard = timeline.findViewWithTag<LinearLayout>(1L)
            val secondCard = timeline.findViewWithTag<LinearLayout>(2L)
            check(firstCard.childCount == 2) // Both optional chip Views are absent.
            check(secondCard.childCount == 4)
            check(firstCard.layoutDirection == View.LAYOUT_DIRECTION_RTL)
            check(abs(firstCard.top - timeline.yForMinute(600f)) <= 1)
            check(abs(secondCard.height - firstCard.height * 2) <= 2)
            for (index in 0 until secondCard.childCount) {
                val text = secondCard.getChildAt(index) as TextView
                check(text.typeface == font.regular || text.typeface == font.medium)
            }
            timeline.updateClock(LocalDateTime.of(day, java.time.LocalTime.of(12, 26)))
            check((0 until timeline.childCount).map { timeline.getChildAt(it) }.any { it.contentDescription?.contains("۱۲:۲۶") == true && it.visibility == View.VISIBLE })
            val y1 = timeline.yForMinute(746f)
            timeline.updateClock(LocalDateTime.of(day, java.time.LocalTime.of(12, 27)))
            check(timeline.yForMinute(747f) > y1)
            check((0 until timeline.childCount).map { timeline.getChildAt(it) }.any { it.contentDescription?.contains("۱۲:۲۷") == true })
        }
        waitForIdleSync()
    }

    private fun activityStartsLockedAndEditorNeedsUnlock() {
        val activity = startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        try {
            waitForIdleSync()
            var loaded = false
            for (attempt in 0 until 100) {
                runOnMainSync {
                    val root = activity.findViewById<ViewGroup>(android.R.id.content)
                    loaded = descendants(root).filterIsInstance<TextView>().none { it.text.toString() == targetContext.getString(R.string.loading) }
                }
                if (loaded) break
                Thread.sleep(50)
            }
            check(loaded) { "Activity did not load its local day" }
            runOnMainSync {
                val root = activity.findViewById<ViewGroup>(android.R.id.content)
                val lock = descendants(root).filterIsInstance<ImageButton>().single { it.contentDescription == targetContext.getString(R.string.unlock) }
                val timeline = descendants(root).filterIsInstance<TimelineView>().single()
                val slots = descendants(timeline).filter { it.contentDescription?.startsWith("افزودن کار در") == true }
                check(slots.isNotEmpty() && slots.none { it.isEnabled })
                slots.first().performClick() // Even a synthetic click cannot bypass the guard.
                check(lock.contentDescription == targetContext.getString(R.string.unlock))
                lock.performClick()
                check(lock.contentDescription == targetContext.getString(R.string.lock))
                check(slots.all { it.isEnabled })
                slots.first().performClick()
            }
            waitForIdleSync()
            val root = uiAutomation.rootInActiveWindow
            check(root != null && root.findAccessibilityNodeInfosByText(targetContext.getString(R.string.save)).isNotEmpty()) {
                "Unlocked empty slot did not open the native editor"
            }
        } finally {
            runOnMainSync { activity.finish() }
            waitForIdleSync()
        }
    }

    private fun descendants(view: View): List<View> = buildList {
        add(view)
        if (view is ViewGroup) for (index in 0 until view.childCount) addAll(descendants(view.getChildAt(index)))
    }

    private inline fun <reified T : Throwable> expect(action: () -> Unit) {
        try { action() } catch (error: Throwable) { check(error is T) { "Expected ${T::class}, got $error" }; return }
        error("Expected ${T::class.simpleName}")
    }
}
