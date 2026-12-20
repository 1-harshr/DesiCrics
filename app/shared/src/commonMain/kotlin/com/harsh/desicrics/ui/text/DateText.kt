package com.harsh.desicrics.ui.text
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import com.harsh.desicrics.util.nowMillis
import com.harsh.desicrics.resources.*
import androidx.compose.runtime.Composable

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** A clock time on a 12-hour dial: 16:05 is hour 4, minute "05", pm. */
data class ClockTime(val hour: Int, val minute: String, val pm: Boolean)

/** [hour] (0-23) and [minute] as people read a clock: midnight is 12 am, noon is 12 pm. */
fun clockTime(hour: Int, minute: Int): ClockTime =
    ClockTime(hour = (hour % 12).let { if (it == 0) 12 else it }, minute = minute.toString().padStart(2, '0'), pm = hour >= 12)

/** "4:30 pm". */
@Composable
private fun clockLabel(local: LocalDateTime): String {
    val clock = clockTime(local.hour, local.minute)
    return stringResource(if (clock.pm) Res.string.time_clock_pm else Res.string.time_clock_am, clock.hour, clock.minute)
}

/**
 * The one way the app writes a moment: "5 Dec, 4:30 pm" in the phone's time zone, with the year when it
 * isn't this year ("5 Dec 2027, 4:30 pm"). Used for fixtures, deadlines and anything older than "Yesterday".
 */
@OptIn(ExperimentalTime::class)
@Composable
fun dayAndTime(epochMillis: Long, now: Long = nowMillis()): String {
    val local = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
    return stringResource(Res.string.time_date_time, dateLabel(epochMillis, now), clockLabel(local))
}

/**
 * A moment from a date picker's day (Material 3 gives UTC midnight) and a clock time, both meant in the
 * phone's time zone.
 */
@OptIn(ExperimentalTime::class)
fun epochMillisAt(dayUtcMillis: Long, hour: Int, minute: Int): Long {
    val day = Instant.fromEpochMilliseconds(dayUtcMillis).toLocalDateTime(TimeZone.UTC).date
    return LocalDateTime(day, LocalTime(hour, minute)).toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
}

/** A moment split back into a date picker's day (UTC midnight) and the clock time, in the phone's time zone. */
data class PickerMoment(val dayUtcMillis: Long, val hour: Int, val minute: Int)

/** The reverse of [epochMillisAt], to start the pickers on a time already set. */
@OptIn(ExperimentalTime::class)
fun pickerMoment(epochMillis: Long): PickerMoment {
    val local = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault())
    val day = LocalDateTime(local.date, LocalTime(0, 0)).toInstant(TimeZone.UTC).toEpochMilliseconds()
    return PickerMoment(day, local.hour, local.minute)
}

/**
 * When something happened, the way people say it: "Just now", "12 min ago", "3 h ago", "Yesterday", and the
 * day and time beyond that ("19 Nov, 9:37 am"). [now] is passed in so tests and previews stay stable.
 */
@Composable
fun relativeTime(epochMillis: Long, now: Long = nowMillis()): String {
    val minutes = (now - epochMillis) / 60_000
    return when {
        minutes < 1 -> stringResource(Res.string.time_just_now)
        minutes < 60 -> pluralStringResource(Res.plurals.time_minutes_ago, minutes.toInt(), minutes.toInt())
        minutes < 24 * 60 -> pluralStringResource(Res.plurals.time_hours_ago, (minutes / 60).toInt(), (minutes / 60).toInt())
        minutes < 48 * 60 -> stringResource(Res.string.time_yesterday)
        else -> dayAndTime(epochMillis, now)
    }
}

/** The day something happened: "Today", "Yesterday", or "16 Nov". */
@OptIn(ExperimentalTime::class)
@Composable
fun dayLabel(epochMillis: Long, now: Long = nowMillis()): String {
    val zone = TimeZone.currentSystemDefault()
    val day = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone).date
    val today = Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).date
    return when (today.toEpochDays() - day.toEpochDays()) {
        0L -> stringResource(Res.string.time_today)
        1L -> stringResource(Res.string.time_yesterday)
        else -> dateLabel(epochMillis, now)
    }
}

/** A day written out so it can't be misread: "5 Dec", with the year when it isn't this year ("5 Dec 2027"). */
@OptIn(ExperimentalTime::class)
@Composable
fun dateLabel(epochMillis: Long, now: Long = nowMillis()): String {
    val zone = TimeZone.currentSystemDefault()
    val day = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(zone).date
    val month = stringArrayResource(Res.array.poster_months)[day.month.number - 1]
    return if (day.year == Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).year) {
        stringResource(Res.string.date_day_month, day.day, month)
    } else {
        stringResource(Res.string.date_day_month_year, day.day, month, day.year)
    }
}
