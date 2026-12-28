package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class HistorySetTest {
    @Test fun keepsEverySetInRecordedOrder() {
        val lifts=listOf(40.0,75.4,60.0,60.0,40.0,20.0,30.0,15.0).map { Lift(it,10,0) }
        val rows=Entry("Press",0,lifts).historySets(Ui())
        assertEquals((1..8).map { "Serie $it" },rows.map { it.label })
        assertEquals(listOf("40,0 kg","75,4 kg","60,0 kg","60,0 kg","40,0 kg","20,0 kg","30,0 kg","15,0 kg"),rows.map { it.load })
        assertTrue(rows.all { it.reps=="10 reps" && it.time==null })
    }
    @Test fun sparseSheetAndMissingLoad() {
        val entry=Entry("Press",0,listOf(Lift(0.0,1.0,0,"C",true),Lift(0.0,12,777)),
            cells=listOf(null,1.0,null,null,0.0,12.0))
        val rows=entry.historySets(Ui(true))
        assertEquals(HistorySet("Set 1 (warm-up)","Unweighted","1 rep",null),rows.first())
        assertEquals(HistorySet("Set 3","0.0 kg","12 reps",clock(777)),rows.last())
    }
    @Test fun onlyShowRecordedIntervalsAndPreserveMissingPositions() {
        val row=Entry("Press",1000,listOf(1000L,61000L,91000L,121000L).map { Lift(50.0,8,it) })
        val session=HistorySession(1000,null,listOf(row),listOf(row).events())
        assertEquals(listOf("01:00","00:30","00:30"),session.withinExerciseIntervals(row))
        assertTrue(session.copy(events=emptyList()).withinExerciseIntervals(row).isEmpty())
        val other=SetEvent("Curl",0,0,80000)
        val mixed=session.copy(events=(session.events+other).sortedBy { it.saved })
        assertEquals(listOf("01:00","—","00:30"),mixed.withinExerciseIntervals(row))
        assertEquals("Curl",mixed.interval(row.name,2)?.previous)
    }
}
