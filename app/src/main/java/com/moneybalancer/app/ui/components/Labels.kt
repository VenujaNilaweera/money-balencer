package com.moneybalancer.app.ui.components

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as TextStyleOf
import java.util.Locale

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH)
private val dayFormat = DateTimeFormatter.ofPattern("EEE, d MMM", Locale.ENGLISH)
private val fullDateFormat = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH)
private val shortDateFormat = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

fun timeLabel(time: LocalTime): String = time.format(timeFormat)

fun monthName(month: YearMonth): String = month.month.getDisplayName(TextStyleOf.FULL, Locale.ENGLISH)

fun monthLabel(month: YearMonth): String = month.format(monthFormat)

fun dayLabel(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(if (date.year == today.year) dayFormat else fullDateFormat)
}

fun shortDate(date: LocalDate): String = date.format(shortDateFormat)
