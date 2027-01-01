package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class CoachingTest {
    private val ex=Exercise("Press","Pecho",8,12,2.5,90,"",mapOf("Pecho" to 1.0))
    private val plan=Plan("Torso","A",mapOf(ex.name to 1))
    private val start=1797383260000L
    private val day=86_400_000L
    private fun row(time:Long=start,kg:Double=40.0,reps:Int=12)=
        Entry(ex.name,time,listOf(Lift(kg,reps,time+1000)),1)
    private fun visit(time:Long,kg:Double=40.0)=RoutineVisit(time,plan,listOf(row(time,kg)))
    private val book=Book("","",listOf(plan),mapOf(ex.name to ex),listOf(row()),emptyList(),emptyList())

    @Test fun threeVisitsRequireSameDayTargetWeightAndDistinctDates() {
        val visits=(0..2).map { visit(start+it*day) }
        fun decide(list:List<RoutineVisit>)=progression(ex,list,1,visits.last().day,ProgressRule(3,1.5))
        assertEquals(41.5,decide(visits).next)
        assertEquals(3,decide(visits).evidence.size)
        assertEquals(Decision.WAIT,decide(visits.drop(1)).reason)
        assertEquals(Decision.STALE,decide(visits.dropLast(1)+visit(start+day+60000)).reason)
        assertEquals(Decision.DIFFERENT,decide(visits.dropLast(1)+visit(start+2*day,42.5)).reason)
        assertEquals(Decision.DIFFERENT,decide(visits.dropLast(1)+visits.last().copy(plan=plan.copy(day="B"))).reason)
        assertEquals(Decision.DIFFERENT,decide(visits.dropLast(1)+visits.last().copy(rows=emptyList())).reason)
        assertNull(progression(ex,visits,2,visits.last().day,ProgressRule(3)).next)
    }

    @Test fun poundsAndManualModeSurviveBackupWithAllGoals() {
        val step=requireNotNull(inputWeight("2.5",true))
        val settings=Local(rules=mapOf(ex.name to ProgressRule(0,step)),pounds=true)
            .withGoal(ex.name,Measure.LOAD,parseGoal("125,5",Measure.LOAD,true))
            .withGoal(ex.name,Measure.REPS,parseGoal("15",Measure.REPS,true))
        val saved=State(book,settings).snapshot()
        val loaded=codec.decodeFromString<Archive>(codec.encodeToString(saved)).restored().local
        assertEquals(settings.rules,loaded.rules)
        assertEquals(settings.goals,loaded.goals)
        assertEquals(125.5,loaded.goals.getValue(ex.name).getValue(Measure.LOAD).displayWeight(true),1e-6)
        val remaining=loaded.withGoal(ex.name,Measure.LOAD,null)
        assertEquals(mapOf(Measure.REPS to 15.0),remaining.goals[ex.name])
        assertTrue(remaining.withGoal(ex.name,Measure.REPS,null).goals.isEmpty())
        assertEquals(40.0+step,progression(ex,listOf(visit(start)),1,date(start),ProgressRule(1,step)).next!!,1e-8)
    }

    @Test fun goalTypesStayAvailableWithoutHistoryOrKnownLoad() {
        assertEquals(Measure.entries,goalMetrics(false))
        assertEquals(listOf(Measure.LOAD,Measure.REPS),goalMetrics(true))
        assertFalse(Measure.REPS.validGoal(1.5))
        assertFalse(Measure.REPS.validGoal(7993.0))
        assertNull(parseGoal("1.5",Measure.REPS,false))
        assertNull(parseGoal("12.35",Measure.LOAD,false))
        assertTrue(Measure.LOAD.validGoal(0.0))
        assertTrue(goalReached(0.0,0.0,true))
        val entry=row().copy(sets=listOf(Lift(0.0,10.0,missingKg=true)))
        val session=listOf(entry).progressSession()
        assertNull(session.measure(Measure.LOAD,false))
        assertNull(session.measure(Measure.VOLUME,false))
        assertEquals(10.0,session.measure(Measure.REPS,false))
    }

    @Test fun recordsNeedAnImprovementOverTheEntireHistory() {
        val current=row(start+day,45.0,12)
        assertTrue(personalBests(emptyList(),current,false).isEmpty())
        assertTrue(personalBests(listOf(row(kg=45.0)),current,false).isEmpty())
        assertTrue(personalBests(listOf(row(kg=50.0),row()),current,false).isEmpty())
        val warmup=current.copy(sets=listOf(Lift(80.0,20.0,type="C")))
        assertTrue(personalBests(listOf(row()),warmup,false).isEmpty())
        val bests=personalBests(listOf(row()),current,false)
        assertEquals(setOf(Measure.LOAD,Measure.VOLUME,Measure.MAX),bests.map { it.metric }.toSet())
        assertEquals(40.0,bests.first().previous,0.0)
        assertEquals(45.0,bests.first().amount,0.0)
    }

    @Test fun duplicateExerciseRowsCountTogetherForRecordsAndRepeating() {
        val first=row().copy(sets=listOf(Lift(10.0,4.0,start,type="C"))+row().sets)
        val second=row(kg=35.0,reps=10)
        val original=listOf(first,second)
        assertTrue(personalBests(original,row(start+day),false).isEmpty())
        val state=State(book.copy(history=original),Local())
        val next=state.startRepeat(state.workoutHistory().values.single().single())
        val workout=requireNotNull(next.local.draft)
        assertEquals(2,workout.rows.single().target)
        val context=next.trainingContext(workout.plan,ex,2,date(start))
        assertEquals(40.0,context.defaults(workout.rows.single(),0,null).kg)
        assertEquals(35.0,context.defaults(row(),1,null).kg)
        assertEquals(10.0,context.defaults(row(),1,null).reps)
        assertNull(context.defaults(row(),1,30.0).kg)
    }

    @Test fun repeatUsesSelectedWorkoutEvenIfAnotherOneIsNewer() {
        val old=row(kg=30.0)
        val latest=row(start+day)
        val state=State(book.copy(history=listOf(old,latest),sessionPlans=mapOf(start to plan,latest.start to plan)),
            Local(rules=mapOf(ex.name to ProgressRule(1))))
        val next=state.startRepeat(state.workoutHistory().getValue(old.day).single())
        val context=next.trainingContext(plan,ex,1,latest.day)
        assertTrue(context.copied)
        assertEquals(42.5,context.suggestion.next)
        assertEquals(30.0,context.defaults(requireNotNull(next.local.draft).rows.single(),0,null).kg)
        assertEquals(37.5,context.defaults(row(kg=37.5),0,null).kg)
    }

    @Test fun draftOrderIsLocalAndModifiedCatalogPreservesExistingOrder() {
        val old=plan.copy(goals=linkedMapOf("Remo" to 2,ex.name to 1,"Curl" to 3))
        val order=listOf("Curl",ex.name,"Remo")
        val saved=Local().applyOrder(old,order,false)
        val updated=old.copy(goals=linkedMapOf("Nuevo" to 2,"Remo" to 3,ex.name to 1))
        assertEquals(listOf(ex.name,"Remo","Nuevo"),saved.orderedPlan(updated).goals.keys.toList())
        val entries=old.goals.map { Entry(it.key,0,emptyList(),it.value) }
        val active=saved.copy(draft=Workout(old,0,entries))
        assertSame(active,active.applyOrder(old,order+ex.name,true))
        val moved=active.applyOrder(old,order.reversed(),true)
        assertTrue(requireNotNull(moved.draft).ordered)
        assertEquals(order.reversed(),moved.draft?.rows?.map { it.name })
        assertEquals(order,moved.trainingOrders[old.key()])
    }

    @Test fun timerCancelsWhenShortenedPastNowAndResetsOnNextSet() {
        val state=State(book,Local(draft=Workout(plan,start,listOf(row())),timer=true))
        val end=state.restEnd()
        assertEquals(1L,restSeconds(end,end-1))
        assertEquals(0L,restSeconds(end,end+1))
        assertSame(state,state.adjustRest(end,15,end))
        val skipped=state.adjustRest(end,-15,end-8000)
        assertEquals(0L,skipped.restEnd())
        val next=requireNotNull(skipped.local.draft).edit(ex.name,1,Lift(42.5,9,end+1000))
        assertEquals(end+91000,skipped.copy(local=skipped.local.copy(draft=next)).restEnd())
        assertNull(next.complete().restEdit)
    }

    @Test fun oddTrendsIgnoreMiddleDayAndHandleZeroBaseline() {
        fun point(offset:Long,amount:Double)=Sample(date(start).plusDays(offset),amount)
        val points=listOf(point(0,0.0),point(1,0.0),point(2,300.0),point(3,12.0),point(4,18.0))
        assertNull(compareTrend(points.take(3)+points.first()))
        val value=requireNotNull(compareTrend(points.reversed()+point(4,22.0)))
        assertEquals(2,value.days)
        assertNull(value.percent)
        assertEquals(0.0,value.earlier,0.0)
        assertEquals(16.0,value.recent,0.0)
    }
}
