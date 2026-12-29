package com.ivanopulo.planner.domain

import com.ivanopulo.planner.data.FirstDayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.util.Locale

class WeeksTest {
    private val anchorMonday = LocalDate.of(2026, 10, 26)
    private val anchorSunday = LocalDate.of(2026, 10, 25)

    @Test
    fun startOfWeekReturnsSameDayForFirstDay() {
        assertEquals(anchorMonday, Weeks.startOfWeek(anchorMonday, DayOfWeek.MONDAY))
        assertEquals(anchorSunday, Weeks.startOfWeek(anchorSunday, DayOfWeek.SUNDAY))
    }

    @Test
    fun startOfWeekFindsPreviousFirstDay() {
        // 2026-11-01 is Sunday: under Monday-first it belongs to Oct 26; under Sunday-first it starts a new week.
        val sunday = LocalDate.of(2026, 11, 1)
        assertEquals(anchorMonday, Weeks.startOfWeek(sunday, DayOfWeek.MONDAY))
        assertEquals(sunday, Weeks.startOfWeek(sunday, DayOfWeek.SUNDAY))

        // 2026-10-31 is Saturday: under Sunday-first it belongs to Oct 25.
        val saturday = LocalDate.of(2026, 10, 31)
        assertEquals(anchorSunday, Weeks.startOfWeek(saturday, DayOfWeek.SUNDAY))
    }

    @Test
    fun pageAndWeekStartAreInverse() {
        val date = LocalDate.of(2027, 3, 17)
        val monPage = Weeks.pageFor(date, anchorMonday, DayOfWeek.MONDAY)
        assertEquals(Weeks.startOfWeek(date, DayOfWeek.MONDAY), Weeks.weekStartForPage(monPage, anchorMonday))

        val sunPage = Weeks.pageFor(date, anchorSunday, DayOfWeek.SUNDAY)
        assertEquals(Weeks.startOfWeek(date, DayOfWeek.SUNDAY), Weeks.weekStartForPage(sunPage, anchorSunday))
    }

    @Test
    fun anchorWeekIsAnchorPage() {
        assertEquals(Weeks.ANCHOR_PAGE, Weeks.pageFor(LocalDate.of(2026, 10, 31), anchorMonday, DayOfWeek.MONDAY))
        assertEquals(Weeks.ANCHOR_PAGE - 1, Weeks.pageFor(LocalDate.of(2026, 10, 25), anchorMonday, DayOfWeek.MONDAY))

        assertEquals(Weeks.ANCHOR_PAGE, Weeks.pageFor(LocalDate.of(2026, 10, 25), anchorSunday, DayOfWeek.SUNDAY))
        assertEquals(Weeks.ANCHOR_PAGE + 1, Weeks.pageFor(LocalDate.of(2026, 11, 1), anchorSunday, DayOfWeek.SUNDAY))
    }

    @Test
    fun daysOfReturnsSevenConsecutiveDays() {
        val days = Weeks.daysOf(anchorSunday)
        assertEquals(7, days.size)
        assertEquals(DayOfWeek.SUNDAY, days.first().dayOfWeek)
        assertEquals(DayOfWeek.SATURDAY, days.last().dayOfWeek)
    }

    @Test
    fun weekSpanningMonthsBelongsToMajorityMonth() {
        assertEquals(10, Weeks.representativeDay(anchorMonday).monthValue)
        assertEquals(12, Weeks.representativeDay(LocalDate.of(2026, 11, 30)).monthValue)
        // Sunday Nov 29 -> Wed Dec 2 (4 days in December)
        assertEquals(12, Weeks.representativeDay(LocalDate.of(2026, 11, 29)).monthValue)
    }

    @Test
    fun firstDayOfWeekResolvesExplicitAndSystemLocales() {
        assertEquals(DayOfWeek.MONDAY, FirstDayOfWeek.MONDAY.resolve(Locale.US))
        assertEquals(DayOfWeek.SUNDAY, FirstDayOfWeek.SUNDAY.resolve(Locale.FRANCE))
        assertEquals(DayOfWeek.SUNDAY, FirstDayOfWeek.SYSTEM.resolve(Locale.US))
        assertEquals(DayOfWeek.MONDAY, FirstDayOfWeek.SYSTEM.resolve(Locale.FRANCE))
    }
}
