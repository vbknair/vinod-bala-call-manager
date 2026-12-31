package com.vinodbala.callmanager.model

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

object DayMask {
    const val MONDAY = 1 shl 0
    const val TUESDAY = 1 shl 1
    const val WEDNESDAY = 1 shl 2
    const val THURSDAY = 1 shl 3
    const val FRIDAY = 1 shl 4
    const val SATURDAY = 1 shl 5
    const val SUNDAY = 1 shl 6

    const val ALL_DAYS = MONDAY or TUESDAY or WEDNESDAY or THURSDAY or FRIDAY or SATURDAY or SUNDAY
    const val WEEKDAYS = MONDAY or TUESDAY or WEDNESDAY or THURSDAY or FRIDAY
    const val WEEKENDS = SATURDAY or SUNDAY

    val orderedDays: List<DayOfWeek> = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY,
        DayOfWeek.SATURDAY,
        DayOfWeek.SUNDAY
    )

    fun bitFor(day: DayOfWeek): Int = when (day) {
        DayOfWeek.MONDAY -> MONDAY
        DayOfWeek.TUESDAY -> TUESDAY
        DayOfWeek.WEDNESDAY -> WEDNESDAY
        DayOfWeek.THURSDAY -> THURSDAY
        DayOfWeek.FRIDAY -> FRIDAY
        DayOfWeek.SATURDAY -> SATURDAY
        DayOfWeek.SUNDAY -> SUNDAY
    }

    fun contains(mask: Int, day: DayOfWeek): Boolean = (mask and bitFor(day)) != 0

    fun toggle(mask: Int, day: DayOfWeek): Int = mask xor bitFor(day)

    fun shortLabel(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Mon"
        DayOfWeek.TUESDAY -> "Tue"
        DayOfWeek.WEDNESDAY -> "Wed"
        DayOfWeek.THURSDAY -> "Thu"
        DayOfWeek.FRIDAY -> "Fri"
        DayOfWeek.SATURDAY -> "Sat"
        DayOfWeek.SUNDAY -> "Sun"
    }

    fun fullLabel(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Monday"
        DayOfWeek.TUESDAY -> "Tuesday"
        DayOfWeek.WEDNESDAY -> "Wednesday"
        DayOfWeek.THURSDAY -> "Thursday"
        DayOfWeek.FRIDAY -> "Friday"
        DayOfWeek.SATURDAY -> "Saturday"
        DayOfWeek.SUNDAY -> "Sunday"
    }

    fun formatMask(mask: Int): String {
        if (mask == ALL_DAYS) return "Every day"
        if (mask == WEEKDAYS) return "Mon–Fri"
        if (mask == WEEKENDS) return "Sat–Sun"
        if (mask == 0) return "No days"
        return orderedDays.filter { contains(mask, it) }.joinToString(", ") { shortLabel(it) }
    }
}

object TimeFormatters {
    private val time12h = DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())

    fun minutesToLocalTime(minutes: Int): LocalTime {
        val clamped = minutes.coerceIn(0, 23 * 60 + 59)
        return LocalTime.of(clamped / 60, clamped % 60)
    }

    fun localTimeToMinutes(time: LocalTime): Int = time.hour * 60 + time.minute

    fun formatMinutes(minutes: Int): String = minutesToLocalTime(minutes).format(time12h)

    fun formatWindow(startMinutes: Int, endMinutes: Int): String {
        return "${formatMinutes(startMinutes)} – ${formatMinutes(endMinutes)}"
    }

    fun formatDurationMs(durationMs: Long): String {
        val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
        val min = totalSec / 60L
        val sec = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d", min, sec)
    }
}
