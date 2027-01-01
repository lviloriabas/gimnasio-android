package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class SessionToolsTest {
    private val ex=Exercise("Press","Pecho",8,12,2.5,90,"",mapOf("Pecho" to 1.0))
    private val plan=Plan("Torso","A",mapOf(ex.name to 1))
    private val start=1797383260000L
    private val row=Entry(ex.name,start,listOf(Lift(20.0,12,start+1000)),1)
    private val book=Book("","",listOf(plan),mapOf(ex.name to ex),listOf(row),emptyList(),emptyList())

    @Test fun repeatStartsBlankAndKeepsReference() {
        val state=State(book,Local())
        val session=state.workoutHistory().values.single().single()
        val next=state.startRepeat(session)
        assertEquals(start,next.local.draft?.repeatFrom)
        assertEquals(0,next.local.draft?.count)
        assertNull(next.repeatWorkout(session))
    }

    @Test fun restChangesApplyOnlyToCurrentSet() {
        val state=State(book,Local(draft=Workout(plan,start,listOf(row)),timer=true))
        val end=start+91000
        assertEquals(end,state.restEnd())
        val longer=state.adjustRest(end,15,start+2000)
        assertEquals(end+15000,longer.restEnd())
        assertSame(longer,longer.adjustRest(end,null,start+3000))
        assertEquals(0L,longer.adjustRest(end+15000,null,start+3000).restEnd())
    }

    @Test fun progressionUsesConfiguredVisitCountAndIncrement() {
        val visits=listOf(RoutineVisit(start,plan,listOf(row)))
        assertEquals(Decision.WAIT,progression(ex,visits,1,row.day).reason)
        assertEquals(21.0,progression(ex,visits,1,row.day,ProgressRule(1,1.0)).next)
        assertEquals(Decision.MANUAL,progression(ex,visits,1,row.day,ProgressRule(0)).reason)
    }

    @Test fun assistedRecordsAndGoalsRewardLowerLoads() {
        val next=row.copy(sets=listOf(Lift(15.0,12,start+2000)))
        assertTrue(personalBests(listOf(row),next,true).any { it.metric==Measure.LOAD })
        assertTrue(goalReached(15.0,20.0,true))
        assertFalse(goalReached(15.0,20.0,false))
    }

    @Test fun trendWeightsEachDayEqually() {
        val samples=(1..4).map { Sample(row.day.plusDays(it.toLong()),it.toDouble()) }
        val comparison=compareTrend(samples+samples.first())!!
        assertEquals(1.5,comparison.earlier,0.0)
        assertEquals(3.5,comparison.recent,0.0)
    }
}
