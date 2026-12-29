package com.ivanopulo.planner.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

object Weeks {
    const val PAGE_COUNT = 10_000
    const val ANCHOR_PAGE = PAGE_COUNT / 2

    fun startOfWeek(date: LocalDate, firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY): LocalDate =
        date.with(TemporalAdjusters.previousOrSame(firstDayOfWeek))

    fun weekStartForPage(page: Int, anchorWeekStart: LocalDate): LocalDate =
        anchorWeekStart.plusWeeks((page - ANCHOR_PAGE).toLong())

    fun pageFor(
        date: LocalDate,
        anchorWeekStart: LocalDate,
        firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    ): Int = ANCHOR_PAGE + ChronoUnit.WEEKS.between(anchorWeekStart, startOfWeek(date, firstDayOfWeek)).toInt()

    fun daysOf(weekStart: LocalDate): List<LocalDate> = (0L..6L).map(weekStart::plusDays)

    // The 4th day of a 7-day week always falls in the month that holds the majority of its days.
    fun representativeDay(weekStart: LocalDate): LocalDate = weekStart.plusDays(3)
}
