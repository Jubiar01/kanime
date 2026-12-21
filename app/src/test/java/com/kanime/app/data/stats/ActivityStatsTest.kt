package com.kanime.app.data.stats

import java.util.*
import org.junit.Assert.*
import org.junit.Test

class ActivityStatsTest {
    @Test fun springForwardDayHasOnlyTwentyThreeHours() {
        val zone = TimeZone.getTimeZone("America/New_York")
        val clock = GregorianCalendar(zone).apply {
            clear()
            set(2026,Calendar.MARCH,8,0,0,0)
        }
        val days = mutableMapOf<String,Long>()
        splitDays(clock.timeInMillis, 86400000L, zone) { day, ms -> days[day] = ms }
        assertEquals(mapOf("2026-03-08" to 82800000L, "2026-03-09" to 3600000L), days)
    }

    @Test fun midnightUsesObservedZoneAndElapsedTime() {
        val zone = TimeZone.getTimeZone("Asia/Kathmandu")
        val clock = GregorianCalendar(zone).apply {
            clear()
            set(2025,Calendar.DECEMBER,31,23,59,50)
        }
        val days = mutableMapOf<String,Long>()
        splitDays(clock.timeInMillis,30000,zone) { day, ms -> days[day] = ms }
        assertEquals(mapOf("2025-12-31" to 10000L,"2026-01-01" to 20000L),days)
    }

    @Test fun activeStreakMayEndYesterdayAndCrossYears() {
        val days = setOf("2025-12-31","2026-01-01","2026-01-02")
        assertEquals(3,streak("2026-01-03",days))
        assertEquals(0,streak("2026-01-04",days))
        assertEquals(2,streak("2026-12-31",days,2026))
    }
}
