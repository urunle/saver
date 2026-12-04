package ir.daylight.timeline.model

import kotlin.math.floor

object TimelineMath {
    fun yAtMinute(minute: Float, pixelsPerMinute: Float, topPadding: Float): Float =
        topPadding + minute.coerceIn(0f, 1440f) * pixelsPerMinute

    fun heightForDuration(duration: Int, pixelsPerMinute: Float): Float = duration * pixelsPerMinute

    fun minuteAtY(y: Float, pixelsPerMinute: Float, topPadding: Float): Int =
        floor((y - topPadding) / pixelsPerMinute).toInt().coerceIn(0, 1439)

    fun slotAtY(y: Float, pixelsPerMinute: Float, topPadding: Float): Int =
        (minuteAtY(y, pixelsPerMinute, topPadding) / 15) * 15

    fun activeOrNext(tasks: List<PlanTask>, minute: Int): PlanTask? =
        tasks.sortedBy { it.startMinute }.firstOrNull { it.endMinute > minute }

    fun freeDuration(tasks: List<PlanTask>, start: Int): Int {
        val nextStart = tasks.filter { it.startMinute >= start }.minOfOrNull { it.startMinute } ?: 1440
        return minOf(30, nextStart - start, 1440 - start).coerceAtLeast(1)
    }
}
