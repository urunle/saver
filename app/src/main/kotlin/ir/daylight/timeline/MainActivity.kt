package ir.daylight.timeline

import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import ir.daylight.timeline.data.MissingTaskException
import ir.daylight.timeline.data.OverlapException
import ir.daylight.timeline.data.TaskRepository
import ir.daylight.timeline.model.EditSession
import ir.daylight.timeline.model.PlanTask
import ir.daylight.timeline.model.TimelineMath
import ir.daylight.timeline.ui.Palette
import ir.daylight.timeline.ui.TaskDraft
import ir.daylight.timeline.ui.TaskEditor
import ir.daylight.timeline.ui.TimelineView
import ir.daylight.timeline.ui.UiFont
import ir.daylight.timeline.ui.dateLabel
import ir.daylight.timeline.ui.dp
import ir.daylight.timeline.ui.persian
import ir.daylight.timeline.ui.ripple
import ir.daylight.timeline.ui.timeLabel
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val session = EditSession()
    private val worker = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var repository: TaskRepository
    private lateinit var font: UiFont
    private lateinit var timeline: TimelineView
    private lateinit var scroll: ScrollView
    private lateinit var dayTitle: TextView
    private lateinit var dayDate: TextView
    private lateinit var status: TextView
    private lateinit var lockButton: ImageButton
    private var selectedDate: LocalDate = LocalDate.now()
    private var clockDate: LocalDate = LocalDate.now()
    private var tasks = emptyList<PlanTask>()
    private var loading = false
    private var loadFailed = false
    private var requestId = 0
    private var editor: TaskEditor? = null
    private var auxiliaryDialog: AlertDialog? = null
    private var pendingDraft: TaskDraft? = null
    private var receiverRegistered = false

    private val ticker = object : Runnable {
        override fun run() {
            updateTime()
            handler.postDelayed(this, 60_000 - System.currentTimeMillis() % 60_000)
        }
    }
    private val timeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            handler.removeCallbacks(ticker)
            ticker.run()
        }
    }

    override fun attachBaseContext(newBase: Context) {
        val configuration = Configuration(newBase.resources.configuration).apply {
            setLocale(Locale.forLanguageTag("fa-IR"))
            setLayoutDirection(Locale.forLanguageTag("fa-IR"))
        }
        super.attachBaseContext(newBase.createConfigurationContext(configuration))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedDate = savedInstanceState?.getString("selected_date")?.let(LocalDate::parse) ?: LocalDate.now()
        pendingDraft = savedInstanceState?.getBundle("draft")?.let(TaskDraft::fromBundle)
        font = UiFont(this)
        repository = TaskRepository(this, session)
        createScreen()
        loadDay(savedInstanceState?.getFloat("scroll_minute") ?: initialMinute())
    }

    @Suppress("DEPRECATION") // Framework Activity + API 26 support; bars are transparent on API 35+.
    private fun createScreen() {
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK
        if (Build.VERSION.SDK_INT >= 29) window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.setSystemBarsAppearance(0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS)
        } else {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setBackgroundColor(Color.BLACK)
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= 30) {
                    val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    view.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, insets.systemWindowInsetBottom)
                }
                insets
            }
        }
        val heading = FrameLayout(this)
        dayTitle = font.text(this, 26f).apply {
            gravity = Gravity.CENTER
            typeface = font.medium
            isClickable = true
            isFocusable = true
            contentDescription = getString(R.string.return_today)
            background = ripple(this@MainActivity)
            setOnClickListener { navigateTo(LocalDate.now()) }
        }
        heading.addView(dayTitle, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(56)).apply {
            leftMargin = dp(64); rightMargin = dp(64)
        })
        lockButton = icon(R.drawable.ic_lock, R.string.unlock) { toggleLock() }
        heading.addView(lockButton, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply {
            rightMargin = dp(12)
        })
        root.addView(heading, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60)))

        val dateRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, dp(12), 0)
        }
        dateRow.addView(icon(R.drawable.ic_previous, R.string.previous_day) { navigateTo(selectedDate.minusDays(1)) }, LinearLayout.LayoutParams(dp(48), dp(48)))
        dayDate = font.text(this, 13f, Palette.muted).apply { gravity = Gravity.CENTER }
        dateRow.addView(dayDate, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dateRow.addView(icon(R.drawable.ic_next, R.string.next_day) { navigateTo(selectedDate.plusDays(1)) }, LinearLayout.LayoutParams(dp(48), dp(48)))
        root.addView(dateRow)
        status = font.text(this, 12f, Palette.muted).apply {
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(20), dp(6), dp(20), dp(10))
            setOnClickListener { if (loadFailed) loadDay(timeline.minuteAtScroll(scroll.scrollY)) }
        }
        root.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(View(this).apply { setBackgroundColor(Palette.halfGrid) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))

        timeline = TimelineView(this, font, ::emptySlotClicked, ::taskClicked)
        scroll = ScrollView(this).apply {
            isFillViewport = false
            isVerticalScrollBarEnabled = false
            isSaveEnabled = false
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(timeline, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4080)))
        }
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
        root.requestApplyInsets()
        updateLockUi()
    }

    private fun icon(drawable: Int, description: Int, action: () -> Unit) = ImageButton(this).apply {
        setImageResource(drawable)
        contentDescription = getString(description)
        background = ripple(this@MainActivity)
        setPadding(dp(12), dp(12), dp(12), dp(12))
        setOnClickListener { action() }
    }

    private fun toggleLock() {
        if (session.isUnlocked) {
            session.lock()
        } else {
            session.unlock()
            pendingDraft?.takeIf { it.date == selectedDate }?.let {
                pendingDraft = null
                openEditor(it)
            }
        }
        updateLockUi()
    }

    private fun updateLockUi() {
        lockButton.setImageResource(if (session.isUnlocked) R.drawable.ic_unlock else R.drawable.ic_lock)
        lockButton.contentDescription = getString(if (session.isUnlocked) R.string.lock else R.string.unlock)
        if (Build.VERSION.SDK_INT >= 30) lockButton.stateDescription = getString(if (session.isUnlocked) R.string.lock else R.string.unlock)
        timeline.setEditingAllowed(session.isUnlocked && !loading && !loadFailed)
        updateStatus()
    }

    private fun initialMinute(): Float {
        val now = LocalDateTime.now()
        return (now.hour * 60 + now.minute - 45).coerceAtLeast(0).toFloat()
    }

    private fun navigateTo(date: LocalDate) {
        if (date == selectedDate) {
            scroll.scrollTo(0, timeline.yForMinute(initialMinute()).toInt())
            return
        }
        selectedDate = date
        pendingDraft = null
        loadDay(initialMinute())
    }

    private fun loadDay(scrollMinute: Float) {
        val date = selectedDate
        val token = ++requestId
        loading = true
        loadFailed = false
        tasks = emptyList()
        dayTitle.setText(if (date == LocalDate.now()) R.string.today else R.string.selected_day)
        dayDate.text = dateLabel(date)
        dayTitle.contentDescription = getString(R.string.date_accessibility, dayDate.text)
        timeline.submit(emptyList(), date) { }
        updateLockUi()
        worker.execute {
            try {
                val result = repository.tasksFor(date)
                runOnUiThread {
                    if (isDestroyed || token != requestId) return@runOnUiThread
                    tasks = result
                    loading = false
                    timeline.submit(result, date) {
                        if (token == requestId) scroll.scrollTo(0, timeline.yForMinute(scrollMinute).toInt())
                    }
                    updateLockUi()
                }
            } catch (_: Exception) {
                runOnUiThread {
                    if (isDestroyed || token != requestId) return@runOnUiThread
                    loading = false
                    loadFailed = true
                    updateLockUi()
                }
            }
        }
    }

    private fun updateStatus() {
        status.isClickable = loadFailed
        status.isFocusable = loadFailed
        status.setTextColor(if (loadFailed) Palette.violet else Palette.muted)
        status.text = when {
            loading -> getString(R.string.loading)
            loadFailed -> getString(R.string.database_error) + " · " + getString(R.string.retry)
            pendingDraft != null && !session.isUnlocked -> getString(R.string.draft_hint)
            session.isUnlocked -> getString(R.string.unlocked_hint)
            tasks.isEmpty() -> getString(R.string.empty_locked_hint)
            selectedDate == LocalDate.now() -> {
                val now = LocalDateTime.now()
                val minute = now.hour * 60 + now.minute
                val next = TimelineMath.activeOrNext(tasks, minute)
                when {
                    next == null -> getString(R.string.locked_hint)
                    next.startMinute <= minute -> getString(R.string.current_task, next.title)
                    else -> getString(R.string.next_task, timeLabel(next.startMinute), next.title)
                }
            }
            else -> getString(R.string.locked_hint)
        }
    }

    private fun updateTime() {
        val today = LocalDate.now()
        if (today != clockDate) {
            val followedToday = selectedDate == clockDate
            clockDate = today
            if (followedToday) {
                selectedDate = today
                // Never change the scroll position or discard an open editor at midnight.
                loadDay(timeline.minuteAtScroll(scroll.scrollY))
            } else {
                dayTitle.setText(if (selectedDate == today) R.string.today else R.string.selected_day)
            }
        }
        timeline.updateClock()
        updateStatus()
    }

    private fun emptySlotClicked(minute: Int) {
        if (!session.isUnlocked || loading || loadFailed) return
        if (tasks.any { minute >= it.startMinute && minute < it.endMinute }) return
        openEditor(TaskDraft.fromTask(PlanTask(date = selectedDate, startMinute = minute,
            durationMinutes = TimelineMath.freeDuration(tasks, minute), title = "")))
    }

    private fun taskClicked(task: PlanTask) {
        if (loading || loadFailed) return
        if (session.isUnlocked) {
            openEditor(TaskDraft.fromTask(task))
            return
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(8), dp(24), dp(16))
            addView(font.text(this@MainActivity, 14f, Palette.muted).apply {
                text = getString(R.string.task_time, timeLabel(task.startMinute), timeLabel(task.endMinute), getString(R.string.minute_count, persian(task.durationMinutes)))
            })
            if (task.location.isNotBlank()) addView(font.text(this@MainActivity).apply { text = getString(R.string.location_tag, task.location) })
            if (task.requiredItems.isNotBlank()) addView(font.text(this@MainActivity).apply { text = getString(R.string.items_tag, task.requiredItems) })
            addView(font.text(this@MainActivity, 12f, Palette.muted).apply {
                setPadding(0, dp(16), 0, 0)
                setText(R.string.details_locked)
            })
        }
        showAuxiliary(AlertDialog.Builder(this, R.style.Theme_DailyTimeline_Dialog)
            .setTitle(task.title)
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton(R.string.close, null).create())
    }

    private fun openEditor(draft: TaskDraft) {
        if (!session.isUnlocked || editor != null) return
        lateinit var created: TaskEditor
        created = TaskEditor(this, font, draft, ::saveTask, { id -> confirmDelete(id, draft.title) }, {
            if (editor === created) editor = null
        })
        editor = created
        created.show()
    }

    private fun saveTask(task: PlanTask, source: TaskEditor) {
        if (!session.isUnlocked) { source.showError(R.string.locked_hint); return }
        val anchor = timeline.minuteAtScroll(scroll.scrollY)
        worker.execute {
            try {
                repository.save(task)
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    pendingDraft = null
                    source.dismiss()
                    loadDay(anchor)
                }
            } catch (exception: Exception) {
                runOnUiThread {
                    if (isDestroyed) return@runOnUiThread
                    source.showError(when {
                        exception is OverlapException -> R.string.overlap_error
                        exception is MissingTaskException -> R.string.missing_error
                        !session.isUnlocked -> R.string.locked_hint
                        else -> R.string.database_error
                    })
                }
            }
        }
    }

    private fun confirmDelete(id: Long, title: String) {
        if (!session.isUnlocked) return
        showAuxiliary(AlertDialog.Builder(this, R.style.Theme_DailyTimeline_Dialog)
            .setTitle(R.string.delete_title)
            .setMessage(getString(R.string.delete_message, title))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ -> deleteTask(id) }.create())
    }

    private fun deleteTask(id: Long) {
        if (!session.isUnlocked) return
        val anchor = timeline.minuteAtScroll(scroll.scrollY)
        worker.execute {
            try {
                repository.delete(id)
                runOnUiThread { if (!isDestroyed) loadDay(anchor) }
            } catch (_: Exception) {
                runOnUiThread {
                    if (!isDestroyed) showAuxiliary(AlertDialog.Builder(this, R.style.Theme_DailyTimeline_Dialog)
                        .setMessage(R.string.database_error).setPositiveButton(R.string.close, null).create())
                }
            }
        }
    }

    private fun showAuxiliary(dialog: AlertDialog) {
        auxiliaryDialog?.dismiss()
        auxiliaryDialog = dialog
        dialog.show()
        font.apply(dialog)
        listOf(AlertDialog.BUTTON_POSITIVE, AlertDialog.BUTTON_NEGATIVE).forEach {
            dialog.getButton(it)?.apply { minHeight = dp(48); isAllCaps = false }
        }
    }

    override fun onResume() {
        super.onResume()
        updateLockUi()
        handler.removeCallbacks(ticker)
        ticker.run()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
        }
        if (!receiverRegistered) {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(timeReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            else registerReceiver(timeReceiver, filter)
            receiverRegistered = true
        }
    }

    override fun onStop() {
        session.lock()
        handler.removeCallbacks(ticker)
        if (receiverRegistered) { unregisterReceiver(timeReceiver); receiverRegistered = false }
        editor?.let { pendingDraft = it.draft(); it.dismiss() }
        auxiliaryDialog?.dismiss()
        updateLockUi()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("selected_date", selectedDate.toString())
        outState.putFloat("scroll_minute", timeline.minuteAtScroll(scroll.scrollY))
        (editor?.draft() ?: pendingDraft)?.let { outState.putBundle("draft", it.bundle()) }
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        worker.execute { repository.close() }
        worker.shutdown()
        super.onDestroy()
    }
}
