package ir.daylight.timeline.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import ir.daylight.timeline.R
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date
import java.util.Locale
import android.icu.text.DateFormat

object Palette {
    val text: Int = Color.rgb(240, 237, 244)
    val muted: Int = Color.rgb(172, 166, 179)
    val violet: Int = Color.rgb(183, 160, 228)
    val green: Int = Color.rgb(142, 186, 159)
    val card: Int = Color.rgb(24, 21, 30)
    val activeCard: Int = Color.rgb(18, 30, 23)
    val grid: Int = Color.rgb(42, 39, 47)
    val halfGrid: Int = Color.rgb(23, 21, 27)
}

fun Context.dp(value: Float): Int = (value * resources.displayMetrics.density + 0.5f).toInt()
fun Context.dp(value: Int): Int = dp(value.toFloat())
fun Context.sp(value: Float): Float = android.util.TypedValue.applyDimension(
    android.util.TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics
)

fun persian(value: Any): String = value.toString().map { character ->
    if (character in '0'..'9') ('۰'.code + character.digitToInt()).toChar() else character
}.joinToString("")

fun timeLabel(minute: Int): String = persian("%02d:%02d".format(Locale.ROOT, minute / 60, minute % 60))

fun dateLabel(date: LocalDate): String {
    val formatter = DateFormat.getInstanceForSkeleton("EEEE d MMMM y", Locale.forLanguageTag("fa-IR-u-ca-persian"))
    return formatter.format(Date.from(date.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant()))
}

fun rounded(context: Context, color: Int, stroke: Int? = null, radius: Int = 14): GradientDrawable =
    GradientDrawable().apply {
        setColor(color)
        cornerRadius = context.dp(radius).toFloat()
        if (stroke != null) setStroke(context.dp(1), stroke)
    }

fun ripple(context: Context): RippleDrawable = RippleDrawable(
    ColorStateList.valueOf(0x24B7A0E4), null, rounded(context, Color.WHITE, radius = 12)
)

class UiFont(context: Context) {
    val regular: Typeface = context.resources.getFont(R.font.vazirmatn_regular)
    val medium: Typeface = context.resources.getFont(R.font.vazirmatn_medium)

    fun text(context: Context, size: Float = 14f, color: Int = Palette.text): TextView = TextView(context).apply {
        typeface = regular
        textSize = size
        setTextColor(color)
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG_RTL
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        includeFontPadding = true
    }

    fun apply(view: View) {
        view.layoutDirection = View.LAYOUT_DIRECTION_RTL
        if (view is TextView) {
            view.typeface = regular
            view.textDirection = View.TEXT_DIRECTION_FIRST_STRONG_RTL
        }
        if (view is ViewGroup) for (index in 0 until view.childCount) apply(view.getChildAt(index))
    }

    fun apply(dialog: Dialog) {
        dialog.window?.decorView?.let(::apply)
    }
}
