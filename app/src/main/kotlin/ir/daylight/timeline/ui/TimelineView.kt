package ir.daylight.timeline.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import ir.daylight.timeline.R
import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.model.TimelineMath
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

/** Grid is drawn; every task and every accessible empty slot is a normal View. */
class TimelineView(
    context: Context,
    private val font: UiFont,
    private val onSlot: (Int) -> Unit,
    private val onTask: (PlanTask) -> Unit,
) : FrameLayout(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cards = linkedMapOf<PlanTask, LinearLayout>()
    private val slots = mutableListOf<View>()
    private var tasks: List<PlanTask> = emptyList()
    private var date = LocalDate.now()
    private var now = LocalDateTime.now()
    private var ready: (() -> Unit)? = null
    private var unlocked = false
    private val topSpace = context.dp(24).toFloat()
    private val bottomSpace = context.dp(28)
    private var rulerWidth = context.dp(64)
    private var minuteScale = context.dp(2.8f).toFloat()
    private val markerAccessibility = View(context).apply {
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES
        isFocusable = true
    }

    init {
        setWillNotDraw(false)
        setBackgroundColor(android.graphics.Color.BLACK)
        layoutDirection = LAYOUT_DIRECTION_LTR
        clipChildren = false
        isSaveEnabled = false // Activity restores a time anchor, not a stale pixel offset.
    }

    fun submit(newTasks: List<PlanTask>, selectedDate: LocalDate, onReady: () -> Unit) {
        tasks = newTasks.sortedBy { it.startMinute }
        date = selectedDate
        ready = onReady
        if (width > 0) rebuild()
    }

    fun setEditingAllowed(allowed: Boolean) {
        unlocked = allowed
        slots.forEach {
            it.isEnabled = allowed
            it.isFocusable = allowed
            it.importantForAccessibility = if (allowed) IMPORTANT_FOR_ACCESSIBILITY_YES else IMPORTANT_FOR_ACCESSIBILITY_NO
        }
    }

    fun updateClock(value: LocalDateTime = LocalDateTime.now()) {
        now = value
        val highlighted = if (date == now.toLocalDate()) TimelineMath.activeOrNext(tasks, now.hour * 60 + now.minute) else null
        cards.forEach { (task, card) ->
            card.background = rounded(context, if (task == highlighted) Palette.activeCard else Palette.card,
                if (task == highlighted) Palette.green else 0xFF42364F.toInt())
        }
        markerAccessibility.visibility = if (date == now.toLocalDate()) VISIBLE else GONE
        markerAccessibility.contentDescription = context.getString(R.string.now_label, timeLabel(now.hour * 60 + now.minute))
        (markerAccessibility.layoutParams as? LayoutParams)?.let {
            it.topMargin = (yForMinute(now.hour * 60f + now.minute) - context.dp(16)).roundToInt()
            markerAccessibility.layoutParams = it
        }
        invalidate()
    }

    fun yForMinute(minute: Float): Float = TimelineMath.yAtMinute(minute, minuteScale, topSpace)
    fun minuteAtScroll(scrollY: Int): Float = ((scrollY - topSpace) / minuteScale).coerceIn(0f, 1440f)

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw && w > 0) rebuild()
    }

    private fun rebuild() {
        removeAllViews()
        cards.clear()
        slots.clear()
        paint.typeface = font.regular
        paint.textSize = context.sp(12f)
        rulerWidth = max(context.dp(64), ceil(paint.measureText("۲۴:۰۰") + context.dp(18)).toInt())
        val left = context.dp(16)
        val cardWidth = (width - rulerWidth - left - context.dp(10)).coerceAtLeast(context.dp(80))
        minuteScale = context.resources.displayMetrics.density * 2.8f
        tasks.forEach { task ->
            val card = createCard(task)
            card.measure(MeasureSpec.makeMeasureSpec(cardWidth, MeasureSpec.EXACTLY), MeasureSpec.UNSPECIFIED)
            // Use one uniform scale for the entire day. Even a one-minute task keeps
            // its exact duration and all text remains readable, including large fonts.
            minuteScale = max(minuteScale, (max(card.measuredHeight, context.dp(48)) + context.dp(3)).toFloat() / task.durationMinutes)
            cards[task] = card
        }
        for (halfHour in 0 until 48) {
            val start = halfHour * 30
            var touchOffset: Float? = null
            val slot = View(context).apply {
                contentDescription = context.getString(R.string.add_at_time, timeLabel(start))
                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) touchOffset = event.y
                    if (event.actionMasked == MotionEvent.ACTION_CANCEL) touchOffset = null
                    false
                }
                setOnClickListener {
                    val offset = touchOffset
                    touchOffset = null
                    val minute = if (offset == null) start else TimelineMath.slotAtY(yForMinute(start.toFloat()) + offset, minuteScale, topSpace)
                    if (unlocked) onSlot(minute)
                }
            }
            addView(slot, LayoutParams(width - rulerWidth, ceil(30 * minuteScale).toInt(), Gravity.LEFT or Gravity.TOP).apply {
                topMargin = yForMinute(start.toFloat()).roundToInt()
            })
            slots += slot
        }
        cards.forEach { (task, card) ->
            addView(card, LayoutParams(cardWidth, ceil(TimelineMath.heightForDuration(task.durationMinutes, minuteScale)).toInt(), Gravity.LEFT or Gravity.TOP).apply {
                topMargin = yForMinute(task.startMinute.toFloat()).roundToInt()
                leftMargin = left
            })
        }
        (markerAccessibility.parent as? ViewGroup)?.removeView(markerAccessibility)
        addView(markerAccessibility, LayoutParams(rulerWidth, context.dp(32), Gravity.RIGHT or Gravity.TOP))
        layoutParams = (layoutParams ?: ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0)).apply {
            height = ceil(topSpace + 1440 * minuteScale + bottomSpace).toInt()
        }
        minimumHeight = layoutParams.height
        setEditingAllowed(unlocked)
        updateClock(now)
        requestLayout()
        val callback = ready
        ready = null
        if (callback != null) post { callback() }
    }

    private fun createCard(task: PlanTask): LinearLayout = LinearLayout(context).apply {
        tag = task.id
        orientation = LinearLayout.VERTICAL
        layoutDirection = LAYOUT_DIRECTION_RTL
        gravity = Gravity.TOP or Gravity.START
        setPadding(context.dp(12), context.dp(7), context.dp(12), context.dp(7))
        isFocusable = true
        isClickable = true
        foreground = ripple(context)
        contentDescription = taskDescription(task)
        setOnClickListener { onTask(task) }
        addView(font.text(context, 16f).apply {
            text = task.title
            typeface = font.medium
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        }, LinearLayout.LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(font.text(context, 11f, Palette.muted).apply {
            text = context.getString(R.string.task_time, timeLabel(task.startMinute), timeLabel(task.endMinute),
                context.getString(R.string.minute_count, persian(task.durationMinutes)))
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
        })
        // No chip View is created for a blank optional value.
        if (task.location.isNotBlank()) addView(chip(context.getString(R.string.location_tag, task.location)))
        if (task.requiredItems.isNotBlank()) addView(chip(context.getString(R.string.items_tag, task.requiredItems)))
    }

    private fun chip(value: String): TextView = font.text(context, 11f, Palette.text).apply {
        text = value
        setPadding(context.dp(7), context.dp(2), context.dp(7), context.dp(2))
        background = rounded(context, 0xFF2B2632.toInt(), radius = 6)
        layoutParams = LinearLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = context.dp(4)
        }
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun taskDescription(task: PlanTask): String = buildList {
        add(task.title)
        add(context.getString(R.string.task_time, timeLabel(task.startMinute), timeLabel(task.endMinute), context.getString(R.string.minute_count, persian(task.durationMinutes))))
        if (task.location.isNotBlank()) add(context.getString(R.string.location_tag, task.location))
        if (task.requiredItems.isNotBlank()) add(context.getString(R.string.items_tag, task.requiredItems))
    }.joinToString("، ")

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val right = width - rulerWidth.toFloat()
        val baselineOffset: Float
        paint.typeface = font.regular
        paint.textSize = context.sp(12f)
        baselineOffset = -(paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
        paint.textAlign = Paint.Align.CENTER
        for (halfHour in 0..48) {
            val minute = halfHour * 30
            val y = yForMinute(minute.toFloat())
            if (y < canvas.clipBounds.top - context.dp(20) || y > canvas.clipBounds.bottom + context.dp(20)) continue
            paint.strokeWidth = context.resources.displayMetrics.density
            paint.color = if (halfHour % 2 == 0) Palette.grid else Palette.halfGrid
            canvas.drawLine(context.dp(12).toFloat(), y, right, y, paint)
            canvas.drawLine(right, y, right + context.dp(if (halfHour % 2 == 0) 7 else 4), y, paint)
            paint.color = if (halfHour % 2 == 0) Palette.muted else 0xFF8B8494.toInt()
            if (halfHour % 2 == 0) canvas.drawText(timeLabel(minute), width - rulerWidth / 2f, y + baselineOffset, paint)
        }
    }

    override fun dispatchDraw(canvas: Canvas) {
        super.dispatchDraw(canvas)
        if (date != now.toLocalDate()) return
        val y = yForMinute(now.hour * 60f + now.minute)
        val right = width - rulerWidth.toFloat()
        paint.color = Palette.green
        paint.strokeWidth = context.dp(1).toFloat()
        canvas.drawLine(context.dp(12).toFloat(), y, right, y, paint)
        canvas.drawCircle(right, y, context.dp(3).toFloat(), paint)
        paint.color = 0xFF0D1811.toInt()
        canvas.drawRoundRect(RectF(right + context.dp(5), y - context.dp(13), width - context.dp(3).toFloat(), y + context.dp(13)), context.dp(5).toFloat(), context.dp(5).toFloat(), paint)
        paint.color = Palette.green
        paint.typeface = font.medium
        paint.textSize = context.sp(11f)
        paint.textAlign = Paint.Align.CENTER
        val baseline = y - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2
        canvas.drawText(timeLabel(now.hour * 60 + now.minute), right + rulerWidth / 2f, baseline, paint)
    }
}
