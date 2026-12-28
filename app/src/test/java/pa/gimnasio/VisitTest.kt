package pa.gimnasio

import java.io.File
import java.time.LocalDate
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class VisitTest {
    private val today=LocalDate.of(2026,12,28)
    private val book=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
    private val time=today.atStartOfDay(zone).toInstant().toEpochMilli()
    private val workout=Workout(book.plans.first(),time,listOf(Entry("Squat",time,listOf(Lift(50.0,8,time)))))
    private val base=State(book,Local())

    @Test fun manualVisitIsReversibleOfflineAndSurvivesBackup() {
        val past=today.minusDays(1)
        val marked=base.withVisit(past,true,today)
        assertEquals(setOf(past.toEpochDay()),marked.local.manualVisits)
        assertEquals(marked,marked.withVisit(past,true,today))
        assertEquals(base.history,marked.history)
        assertTrue(marked.local.pending.isEmpty())
        assertEquals(marked,readBackup(codec.encodeToString(marked.snapshot()).byteInputStream()).restored())
        assertEquals(base,marked.withVisit(past,false,today))
        assertEquals(base,base.withVisit(today.plusDays(1),true,today))
        assertTrue(codec.decodeFromString<Local>("{}").manualVisits.isEmpty())
    }

    @Test fun savedVisitsOverrideManualOnesWithoutDoubleCounting() {
        val manual=setOf(today.toEpochDay(),today.minusDays(1).toEpochDay())
        val result=attendance(listOf(today,today),today,DAILY,manual)
        assertEquals(2,result.current)
        assertEquals(1,result.thisWeek)
        assertEquals(setOf(today.minusDays(1)),result.manual)
        val queued=base.copy(local=Local(pending=listOf(Change(session=workout))))
        assertEquals(queued,queued.withVisit(today,true,today))
        val saved=base.copy(book=book.copy(history=workout.rows))
        assertEquals(saved,saved.withVisit(today,false,today))
        assertTrue(attendance(emptyList(),today,1,manual).met)
    }

    @Test fun cancelDropsOnlyDraftAndDoesNotMarkToday() {
        val state=base.withVisit(today.minusDays(1),true,today)
        val original=state.local.copy(pending=listOf(Change(weight=Weight(time,75.0))))
        assertEquals(original,original.copy(draft=workout).cancelWorkout())
        assertEquals(original,original.copy(draft=workout.clear()).cancelWorkout())
        assertFalse(today.toEpochDay() in original.manualVisits)
    }
}
