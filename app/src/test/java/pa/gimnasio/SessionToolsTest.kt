package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class SessionToolsTest {
    private val ex=Exercise("Press","Pecho",8,12,2.5,90,"",mapOf("Pecho" to 1.0))
    private val plan=Plan("Torso","A",mapOf(ex.name to 1))
    private val start=1797383260000L
    private val row=Entry(ex.name,start,listOf(Lift(20.0,12,start+1000)),1)
    private val book=Book("","",listOf(plan),mapOf(ex.name to ex),listOf(row),emptyList(),emptyList())

    @Test fun sessionGroupsFollowGoalTimeAndReturnEditedRowsToTheirOriginalPosition() {
        fun entry(name:String,vararg times:Long)=Entry(name,start,times.map { Lift(20.0,10,start+it) },2)
        val rows=listOf(entry("Remo",10),entry("Aperturas",20,60),entry("Press",30,40,80),entry("Fondos"))
        val sections=rows.exerciseSections()
        assertEquals(listOf("Remo","Fondos"),sections.remaining.map { it.name })
        assertEquals(listOf("Press","Aperturas"),sections.completed.map { it.name })
        val revised=rows.map { if(it.name=="Press") entry("Press",30) else it }.exerciseSections()
        assertEquals(listOf("Remo","Press","Fondos"),revised.remaining.map { it.name })
        assertEquals("Aperturas",revised.completed.single().name)
        assertTrue(Workout(plan,start,rows).clear().rows.exerciseSections().completed.isEmpty())
        assertTrue(sections.completed.exerciseSections().remaining.isEmpty())
    }

    @Test fun repeatStartsBlankAndKeepsReference() {
        val state=State(book,Local())
        val session=state.workoutHistory().values.single().single()
        val next=state.startRepeat(session)
        assertEquals(start,next.local.draft?.repeatFrom)
        assertEquals(0,next.local.draft?.count)
        assertNull(next.repeatWorkout(session))
    }

    @Test fun manualExerciseOrderSurvivesLanguageAndSortChanges() {
        val day=plan.copy(goals=linkedMapOf(ex.name to 2,"Remo" to 3))
        val order=listOf("Remo",ex.name)
        val saved=Local(alpha=false).applyOrder(day,order,session=false)
        val restored=codec.decodeFromString<Local>(codec.encodeToString(saved)).copy(alpha=true,english=true)
        assertEquals(order,restored.orderedPlan(day).goals.keys.toList())
        assertEquals(day.goals,restored.orderedPlan(day).goals)
        val reset=restored.copy(trainingOrders=restored.trainingOrders-day.key())
        assertEquals(listOf(ex.name,"Remo"),reset.orderedPlan(day).goals.keys.toList())
    }

    @Test fun freeWorkoutProgressionOnlyUsesKnownFreeSessions() {
        val free=Plan("","",plan.goals)
        val local=Local(rules=mapOf(ex.name to ProgressRule(1)))
        fun suggestion(source:Plan?):Prescription {
            val plans=if(source==null) emptyMap() else mapOf(start to source)
            return State(book.copy(sessionPlans=plans),local).trainingContext(free,ex,1,row.day).suggestion
        }
        assertEquals(Decision.NO_HISTORY,suggestion(plan).reason)
        assertEquals(Decision.NO_HISTORY,suggestion(null).reason)
        assertEquals(22.5,suggestion(free).next)
    }

    @Test fun repeatingAMissingLoadKeepsRepsWithoutFillingFromAnotherSet() {
        val missing=Lift(0.0,9.0,start+2000,missingKg=true)
        val original=row.copy(sets=row.sets+missing,target=2)
        val state=State(book.copy(history=listOf(original)),Local())
        val next=state.startRepeat(state.workoutHistory().values.single().single())
        val context=next.trainingContext(requireNotNull(next.local.draft).plan,ex,2,row.day)
        val defaults=context.defaults(row,1,ex.limit)
        assertTrue(context.copied)
        assertEquals(missing,defaults.reference)
        assertNull(defaults.kg)
        assertEquals(9.0,defaults.reps)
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
