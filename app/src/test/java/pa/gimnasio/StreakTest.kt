package pa.gimnasio

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class StreakTest {
    private val monday=LocalDate.of(2026,12,28)
    private fun dates(vararg offsets:Int)=offsets.map { monday.plusDays(it.toLong()) }

    @Test fun weeklyGoalCountsDistinctVisitsAndIgnoresFuture() {
        val summary=attendance(dates(0,0,0,1,3,4,5,6),monday.plusDays(4),4)
        assertEquals(4,summary.thisWeek)
        assertEquals(4,summary.visits.size)
        assertEquals(1,summary.current)
        assertTrue(summary.met)
        assertEquals(0,attendance(emptyList(),monday,1).current)
        assertTrue(attendance(emptyList(),monday,DAILY).best.isEmpty())
    }

    @Test fun openWeekAcrossNewYearDoesNotBreakOrInflateStreak() {
        val visits=dates(-14,-9,-6,-1,0,5)
        assertEquals(2,attendance(visits,monday,2).current)
        assertEquals(3,attendance(visits,monday.plusDays(5),2).current)
        assertEquals(3,attendance(visits,monday.plusDays(13),2).current)
        val missed=attendance(visits,monday.plusDays(14),2)
        assertEquals(0,missed.current)
        assertEquals(listOf(Streak(monday.minusDays(14),monday.plusDays(5),3)),missed.best)
    }

    @Test fun dailyGraceIsOnlyForToday() {
        val visits=dates(-4,-3,-1,0,1)
        assertEquals(2,attendance(visits,monday,DAILY).current)
        assertEquals(3,attendance(visits,monday.plusDays(2),DAILY).current)
        val missed=attendance(visits,monday.plusDays(3),DAILY)
        assertEquals(0,missed.current)
        assertEquals(listOf(3,2),missed.best.map { it.periods })
    }

    @Test fun changingGoalRecalculatesRunsWithoutChangingVisits() {
        val days=dates(-35,-21,-7,0,2,4)
        val one=attendance(days,monday.plusDays(6),1)
        val three=attendance(days,monday.plusDays(6),3)
        assertEquals(listOf(2,1,1),one.best.map { it.periods })
        assertEquals(monday.minusDays(21),one.best[1].first)
        assertEquals(1,three.current)
        assertEquals(one.visits,three.visits)
        for(goal in 1..6) assertEquals(if(goal<=3) 1 else 0,attendance(dates(0,2,4),monday.plusDays(5),goal).current)
    }

    @Test fun calendarAlignsMondaysAndHandlesLeapYears() {
        val leap=calendarWeeks(YearMonth.of(2024,2))
        assertNull(leap.first()[2])
        assertEquals(1,leap.first()[3]?.dayOfMonth)
        assertEquals(29,leap.last()[3]?.dayOfMonth)
        assertEquals(29,leap.flatten().filterNotNull().size)
        assertEquals(6,calendarWeeks(YearMonth.of(2026,3)).size)
        assertEquals(4,calendarWeeks(YearMonth.of(2021,2)).size)
    }

    @Test fun savedAndPendingDatesMergeWithoutDraftOrWeight() {
        val time=monday.atStartOfDay(zone).toInstant().toEpochMilli()
        val row=Entry("Squat",time,listOf(Lift(30.0,8,time)))
        val book=Book("","",emptyList(),emptyMap(),listOf(row),emptyList(),emptyList())
        val session=Workout(Plan("Normal","Torso",mapOf("Squat" to 1)),time,listOf(row))
        val tomorrow=time+86400000L
        val pending=listOf(Change(session=session),Change(weight=Weight(tomorrow,75.0)))
        val state=State(book,Local(pending=pending,draft=session.copy(start=tomorrow,rows=listOf(row.copy(start=tomorrow)))))
        val dates=sessions(state.history,state.logs).keys
        assertEquals(1,attendance(dates,monday.plusDays(1),2).thisWeek)
        val offline=State(book.copy(history=emptyList()),state.local)
        assertEquals(dates,sessions(offline.history,offline.logs).keys)
        assertEquals(dates,sessions(book.history,emptyMap()).keys)
    }

    @Test fun oldInstallAndBackupsKeepWorking() {
        assertEquals(4,codec.decodeFromString<Local>("{}").frequency)
        assertEquals(5,codec.decodeFromString<Local>(codec.encodeToString(Local(frequency=5))).frequency)
        val book=Book("","",emptyList(),emptyMap(),emptyList(),emptyList(),emptyList())
        val archive=Archive(book,emptyList(),null,frequency=2)
        val json=codec.encodeToString(archive)
        assertEquals(2,codec.decodeFromString<Archive>(json).frequency)
        assertNull(codec.decodeFromString<Archive>(json.replace(",\"frequency\":2","")).frequency)
    }
}
