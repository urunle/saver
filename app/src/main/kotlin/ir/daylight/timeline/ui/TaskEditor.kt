package ir.daylight.timeline.ui

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import ir.daylight.timeline.R
import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.model.TaskRules
import ir.daylight.timeline.model.ValidationIssue
import java.time.LocalDate

data class TaskDraft(
    val id: Long,
    val date: LocalDate,
    val title: String,
    val time: String,
    val duration: String,
    val location: String,
    val items: String,
) {
    fun bundle(): Bundle = Bundle().apply {
        putLong("id", id)
        putString("date", date.toString())
        putString("title", title)
        putString("time", time)
        putString("duration", duration)
        putString("location", location)
        putString("items", items)
    }

    companion object {
        fun fromTask(task: PlanTask) = TaskDraft(task.id, task.date, task.title, timeLabel(task.startMinute), persian(task.durationMinutes), task.location, task.requiredItems)
        fun fromBundle(bundle: Bundle): TaskDraft = TaskDraft(
            bundle.getLong("id"), LocalDate.parse(requireNotNull(bundle.getString("date"))),
            bundle.getString("title", ""), bundle.getString("time", ""), bundle.getString("duration", ""),
            bundle.getString("location", ""), bundle.getString("items", ""),
        )
    }
}

class TaskEditor(
    private val activity: Activity,
    private val font: UiFont,
    private val initial: TaskDraft,
    private val onSave: (PlanTask, TaskEditor) -> Unit,
    private val onDelete: (Long) -> Unit,
    private val onDismiss: () -> Unit,
) {
    private val context = android.view.ContextThemeWrapper(activity, R.style.Theme_DailyTimeline_Dialog)
    private val form = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        setPadding(context.dp(20), context.dp(8), context.dp(20), context.dp(12))
    }
    private val title = field(R.string.task_title, initial.title, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, TaskRules.MAX_TITLE)
    private val time = field(R.string.start_time, initial.time, InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME, 5).apply {
        textDirection = View.TEXT_DIRECTION_LTR
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
    }
    private val duration = field(R.string.duration, initial.duration, InputType.TYPE_CLASS_NUMBER, 4)
    private val location = field(R.string.location, initial.location, InputType.TYPE_CLASS_TEXT, TaskRules.MAX_OPTIONAL)
    private val items = field(R.string.required_items, initial.items, InputType.TYPE_CLASS_TEXT, TaskRules.MAX_OPTIONAL)
    private val error = font.text(context, 13f, Palette.violet).apply {
        visibility = View.GONE
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val dialog: AlertDialog

    init {
        form.addView(error)
        val heading = font.text(context, 20f).apply {
            text = activity.getString(if (initial.id == 0L) R.string.new_task else R.string.edit_task)
            typeface = font.medium
            setPadding(context.dp(24), context.dp(20), context.dp(24), context.dp(6))
        }
        dialog = AlertDialog.Builder(context)
            .setCustomTitle(heading)
            .setView(ScrollView(context).apply { addView(form) })
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
            .apply {
                if (initial.id != 0L) setNeutralButton(R.string.delete) { _, _ -> onDelete(initial.id) }
            }
            .create()
        dialog.setOnDismissListener { onDismiss() }
    }

    private fun field(label: Int, value: String, type: Int, maxLength: Int): EditText {
        val caption = font.text(context, 12f, Palette.muted).apply {
            text = activity.getString(label)
            setPadding(0, context.dp(10), 0, 0)
        }
        form.addView(caption)
        val edit = EditText(context).apply {
            id = View.generateViewId()
            typeface = font.regular
            textSize = 16f
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG_RTL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            inputType = type
            filters = arrayOf(InputFilter.LengthFilter(maxLength))
            setSingleLine(true)
            minHeight = context.dp(48)
            setText(value)
            setTextColor(Palette.text)
            setHintTextColor(Palette.muted)
            contentDescription = activity.getString(label)
            setSelectAllOnFocus(true)
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        }
        caption.labelFor = edit.id
        form.addView(edit, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return edit
    }

    fun show() {
        dialog.show()
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        font.apply(dialog)
        for (which in listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_NEUTRAL)) {
            dialog.getButton(which)?.apply { minHeight = context.dp(48); isAllCaps = false }
        }
        // The time field is a numeric clock value, even inside the RTL form.
        time.textDirection = View.TEXT_DIRECTION_LTR
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { validateAndSave() }
    }

    private fun validateAndSave() {
        val start = TaskRules.parseTime(time.text.toString())
        if (start == null) { showError(R.string.time_error); time.requestFocus(); return }
        val minutes = TaskRules.parseDuration(duration.text.toString())
        if (minutes == null) { showError(R.string.duration_error); duration.requestFocus(); return }
        val task = PlanTask(initial.id, initial.date, start, minutes, title.text.toString().trim(), location.text.toString().trim(), items.text.toString().trim())
        when (TaskRules.validate(task)) {
            ValidationIssue.TITLE -> { showError(R.string.title_error); title.requestFocus() }
            ValidationIssue.START -> { showError(R.string.time_error); time.requestFocus() }
            ValidationIssue.DURATION -> { showError(R.string.duration_error); duration.requestFocus() }
            null -> { setBusy(true); onSave(task, this) }
        }
    }

    fun draft(): TaskDraft = TaskDraft(initial.id, initial.date, title.text.toString(), time.text.toString(), duration.text.toString(), location.text.toString(), items.text.toString())
    fun dismiss() = dialog.dismiss()

    fun showError(resource: Int) {
        setBusy(false)
        error.setText(resource)
        error.visibility = View.VISIBLE
    }

    private fun setBusy(busy: Boolean) {
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = !busy
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL)?.isEnabled = !busy
        listOf(title, time, duration, location, items).forEach { it.isEnabled = !busy }
    }
}
