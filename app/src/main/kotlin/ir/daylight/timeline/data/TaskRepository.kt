package ir.daylight.timeline.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ir.daylight.timeline.model.EditSession
import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.model.TaskRules
import java.time.LocalDate

class OverlapException : IllegalArgumentException("Overlapping task")
class MissingTaskException : IllegalStateException("Task no longer exists")

/** One small database. Call on a serial worker, never on the UI thread. */
class TaskRepository(
    context: Context,
    private val session: EditSession,
    databaseName: String = "daily_timeline.db",
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE tasks (
                _id INTEGER PRIMARY KEY AUTOINCREMENT,
                selected_date TEXT NOT NULL,
                start_minute INTEGER NOT NULL CHECK(start_minute >= 0 AND start_minute < 1440),
                duration INTEGER NOT NULL CHECK(duration > 0 AND duration <= 1440 AND start_minute + duration <= 1440),
                title TEXT NOT NULL CHECK(length(trim(title)) BETWEEN 1 AND 120),
                location TEXT NOT NULL DEFAULT '',
                required_items TEXT NOT NULL DEFAULT ''
            )""".trimIndent()
        )
        db.execSQL("CREATE INDEX tasks_date_start ON tasks(selected_date, start_minute)")
        for (operation in listOf("INSERT", "UPDATE")) {
            db.execSQL(
                """CREATE TRIGGER no_overlap_${operation.lowercase()} BEFORE $operation ON tasks
                WHEN EXISTS (SELECT 1 FROM tasks WHERE selected_date = NEW.selected_date
                    AND _id != NEW._id AND start_minute < NEW.start_minute + NEW.duration
                    AND start_minute + duration > NEW.start_minute)
                BEGIN SELECT RAISE(ABORT, 'task_overlap'); END""".trimIndent()
            )
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Never silently drop a user's schedule if a newer schema is introduced.
        error("No migration from $oldVersion to $newVersion")
    }

    fun tasksFor(date: LocalDate): List<PlanTask> = buildList {
        readableDatabase.query(
            "tasks", null, "selected_date = ?", arrayOf(date.toString()), null, null,
            "start_minute ASC, _id ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                add(
                    PlanTask(
                        id = cursor.getLong(cursor.getColumnIndexOrThrow("_id")),
                        date = LocalDate.parse(cursor.getString(cursor.getColumnIndexOrThrow("selected_date"))),
                        startMinute = cursor.getInt(cursor.getColumnIndexOrThrow("start_minute")),
                        durationMinutes = cursor.getInt(cursor.getColumnIndexOrThrow("duration")),
                        title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
                        location = cursor.getString(cursor.getColumnIndexOrThrow("location")),
                        requiredItems = cursor.getString(cursor.getColumnIndexOrThrow("required_items")),
                    )
                )
            }
        }
    }

    fun save(task: PlanTask): Long = session.mutate {
        require(TaskRules.validate(task) == null) { "Invalid task" }
        require(task.location.length <= TaskRules.MAX_OPTIONAL && task.requiredItems.length <= TaskRules.MAX_OPTIONAL)
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (tasksFor(task.date).any { it.id != task.id && TaskRules.overlaps(it, task) }) {
                throw OverlapException()
            }
            val values = ContentValues().apply {
                put("selected_date", task.date.toString())
                put("start_minute", task.startMinute)
                put("duration", task.durationMinutes)
                put("title", task.title.trim())
                put("location", task.location.trim())
                put("required_items", task.requiredItems.trim())
            }
            val id = if (task.id == 0L) {
                db.insertOrThrow("tasks", null, values)
            } else {
                if (db.update("tasks", values, "_id = ?", arrayOf(task.id.toString())) != 1) {
                    throw MissingTaskException()
                }
                task.id
            }
            db.setTransactionSuccessful()
            id
        } finally {
            db.endTransaction()
        }
    }

    fun delete(id: Long) = session.mutate {
        if (writableDatabase.delete("tasks", "_id = ?", arrayOf(id.toString())) != 1) {
            throw MissingTaskException()
        }
    }
}
