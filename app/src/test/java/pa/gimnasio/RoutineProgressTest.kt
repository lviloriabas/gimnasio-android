package pa.gimnasio

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import kotlinx.serialization.json.*

class RoutineProgressTest {
    private val today=LocalDate.of(2026,12,31)
    private val t=today.atMidnight()
    private val past=t-7*86400000L
    private val ex=Exercise("Press","Pecho",8,12,2.5,90,"",mapOf("Pecho" to 1.0))
    private val plan=Plan("Torso/Pierna","Día 1 - Torso A",mapOf(ex.name to 2))
    private val other=plan.copy(day="Día 3 - Torso B")
    private fun row(start:Long,n:Int=12,load:Double=20.0)=Entry(ex.name,start,List(2){Lift(load,n,start)},2)
    private fun state(rows:List<Entry>,days:List<Plan> = rows.map { plan },exercise:Exercise=ex):State {
        val book=Book("",plan.routine,listOf(plan,other),mapOf(ex.name to exercise),rows,emptyList(),emptyList(),
            sessionPlans=rows.zip(days).associate { (r,p)->r.start to p })
        return State(book,Local())
    }
    private fun State.report(day:String?=null)=routineHistory(today).first().summary(day,catalog,plans(),today)

    @Test fun keepsDaysDistinctAndCountsOnlyTypedWork() {
        val r=row(t).copy(sets=row(t).sets+Lift(50.0,2.0,type="C")+Lift(10.0,9.0,type=""))
        val s=state(listOf(row(past),row(t-1000,5),r),listOf(plan,other,plan))
        val week=s.report().weeks.last()
        assertEquals(2,week.sessions)
        assertEquals(4,week.sets)
        assertEquals(1,week.unknown)
        assertTrue(s.report().tips.isEmpty())
        assertEquals(1,s.report(plan.day).weeks.last().sessions)
        assertEquals(past,s.report(plan.day).changes.single().prior!!.start)
    }
    @Test fun fractionalMuscleWeightsDoNotInflatePhysicalSets() {
        val s=state(listOf(row(t)),exercise=ex.copy(muscles=mapOf("Pecho" to 1.0,"Tríceps" to .5)))
        val week=s.report().weeks.last()
        assertEquals(2,week.sets)
        assertEquals(MuscleWork(2,0.0),week.muscles["Pecho"])
        assertEquals(MuscleWork(0,1.0),week.muscles["Tríceps"])
        assertTrue(s.report().weeks.dropLast(1).all { it.sets==0 && it.muscles.isEmpty() })
    }
    @Test fun muscleBreakdownUsesDisplayedNamesAndKeepsBothTypesOfWork() {
        val work=mapOf("Pecho" to MuscleWork(7), "Espalda" to MuscleWork(4),
            "Bíceps" to MuscleWork(2,1.5), "Deltoide lateral" to MuscleWork(0,2.5))
        val es=Ui()
        val en=Ui(english=true)
        val spanish=es.musclesByName(work)
        assertEquals(listOf("Bíceps","Deltoides laterales","Espalda","Pecho"),spanish.map { es.name(it.key) })
        assertEquals(listOf("Back","Biceps","Chest","Side delts"),en.musclesByName(work).map { en.name(it.key) })
        assertEquals(MuscleWork(2,1.5),spanish.first().value)
        assertEquals("3,5",es.number(spanish.first().value.total.fmt()))
        assertEquals(7.0,spanish.maxOf { it.value.total },0.0)
    }
    @Test fun twoComparableSessionsRespectEquipmentAndAssistance() {
        fun check(x:Exercise)=state(listOf(row(past),row(t)),exercise=x).report()
        assertEquals(22.5,check(ex).tips.single().next!!,0.0)
        val assisted=ex.copy(name="Dominadas asistidas")
        val assistedDay=plan.copy(goals=mapOf(assisted.name to 2))
        val rows=listOf(row(past),row(t)).map { it.copy(name=assisted.name) }
        val s=state(rows,listOf(assistedDay,assistedDay))
        val aided=s.copy(book=s.book.copy(plans=listOf(assistedDay),catalog=mapOf(assisted.name to assisted)))
        assertEquals(17.5,aided.report().tips.single().next!!,0.0)
        assertTrue(check(ex.copy(limit=21.0)).tips.isEmpty())
        assertTrue(check(ex.copy(step=0.0)).tips.isEmpty())
        val improved=state(listOf(row(past,9),row(t,10))).report()
        assertEquals(2,improved.changes.single().delta)
        assertEquals(Cue.REPS,improved.tips.single().cue)
        assertEquals(Cue.RANGE,state(listOf(row(past,6),row(t,7))).report().tips.single().cue)
    }
    @Test fun adviceDistinguishesNextLoadFromPreviousWorkAndTotalsFromSets() {
        val increase=state(listOf(row(past),row(t))).report().tips.single()
        val (action,reason)=increase.advice(Ui())
        assertTrue(action.contains("22,5\u00a0kg"))
        assertTrue(reason.contains("20,0\u00a0kg"))
        assertTrue(reason.contains("12\u00a0reps por serie en 2\u00a0sesiones"))
        val assisted=increase.copy(exercise=ex.copy(name="Dominadas asistidas"),next=17.5)
        assertTrue(assisted.advice(Ui()).first.contains("17,5\u00a0kg de ayuda"))
        assertTrue(assisted.advice(Ui(english=true,pounds=true)).second.contains("lb assistance"))
        val improved=state(listOf(row(past,9),row(t,10))).report().tips.single()
        assertTrue(improved.advice(Ui()).first.contains("21\u00a0reps en total"))
        assertTrue(improved.advice(Ui()).second.contains("20\u00a0reps"))
    }
    @Test fun adviceMatchesHistoryNumbersEvenWithWarmupsAndSkippedSlots() {
        val entry=row(t).copy(sets=listOf(Lift(10.0,5.0,type="C"),Lift(20.0,10,t),Lift(20.0,6,t)),
            cells=listOf(10.0,5.0,null,null,20.0,10.0,20.0,6.0))
        val advice=state(listOf(entry.copy(start=past),entry)).report().tips.single()
        assertEquals(listOf(3,4),entry.workNumbers())
        assertTrue(advice.advice(Ui()).first.contains("serie\u00a04"))
    }
    @Test fun targetsChangedMissingWeightsAndStaleHistoryDoNotTriggerIncreases() {
        val r=row(t)
        for(bad in listOf(row(t,12,22.5),r.copy(sets=r.sets.take(1)),r.copy(sets=r.sets.map { it.copy(missingKg=true) }))) {
            val report=state(listOf(row(past),bad)).report()
            assertNull(report.changes.single().delta)
            assertTrue(report.tips.isEmpty())
        }
        assertTrue(state(listOf(row(past),r),listOf(plan,plan.copy(goals=mapOf(ex.name to 3)))).report().tips.isEmpty())
        assertTrue(state(listOf(row(past-35*86400000L),row(t-35*86400000L))).report().tips.isEmpty())
        val s=state(listOf(row(past),r))
        val old=s.copy(book=s.book.copy(sessionPlans=emptyMap(),sessionTitles=mapOf(t to plan.title,past to plan.title)))
        assertEquals(Cue.CONFIRM,old.report().tips.single().cue)
        assertTrue(old.copy(book=old.book.copy(plans=listOf(plan,plan.copy(routine="Otra")))).report().weeks.isEmpty())
    }
    @Test fun stablePerformanceOrOneBadSetDoesNotNeedAdvice() {
        val prior=row(past,10)
        val latest=row(t,10)
        assertTrue(state(listOf(prior,latest)).report().tips.isEmpty())
        assertTrue(state(listOf(prior,row(t,9))).report().tips.isEmpty())
        val missed=latest.copy(sets=listOf(Lift(20.0,10,t),Lift(20.0,6,t)))
        assertTrue(state(listOf(prior,missed)).report().tips.isEmpty())
        val earlier=missed.copy(start=past)
        assertEquals(Cue.REPEAT,state(listOf(earlier,missed)).report().tips.single().cue)
    }
    @Test fun prioritizeLoadIncreasesWhenSeveralExercisesQualify() {
        val second=ex.copy(name="Second")
        val days=plan.copy(goals=mapOf(ex.name to 2,second.name to 2))
        val visits=listOf(past,t).map { at ->
            RoutineVisit(at,days,listOf(row(at),row(at,6).copy(name=second.name)))
        }
        val report=RoutineHistory(plan.routine,listOf(days),visits).summary(null,
            listOf(ex,second).associateBy { it.name },listOf(days),today,ChartPeriod.MONTH)
        assertEquals(2,report.changes.size)
        assertEquals(listOf(Cue.INCREASE,Cue.RANGE),report.tips.map { it.cue })
    }
    @Test fun showAtMostFiveDistinctRelevantTips() {
        val exercises=(1..8).map { ex.copy(name="Press $it") }
        val day=plan.copy(goals=exercises.associate { it.name to 2 })
        val visits=listOf(past,t).map { at ->
            RoutineVisit(at,day,exercises.mapIndexed { i,e ->
                row(at,when(i) { 0 -> 9; 7 -> 12; else -> 6 }).copy(name=e.name)
            })
        }
        val report=RoutineHistory(plan.routine,listOf(day),visits).summary(null,
            exercises.associateBy { it.name },listOf(day),today,ChartPeriod.MONTH)
        assertEquals(5,report.tips.size)
        assertEquals(5,report.tips.map { it.exercise.name }.distinct().size)
        assertEquals("Press 8",report.tips.first().exercise.name)
        assertTrue(report.tips.drop(1).all { it.cue==Cue.RANGE })
    }
    @Test fun weekFilterHonorsCalendarAndCanExpandToOldRecords() {
        val sunday=today.minusDays(4)
        val monday=sunday.plusDays(1)
        val s=state(listOf(row(t-120*86400000L),row(sunday.atMidnight()),row(monday.atMidnight())))
        val routine=s.routineHistory(today).first()
        fun chart(period:ChartPeriod,sun:Boolean)=routine.summary(null,s.catalog,s.plans(),today,period,sun).weeks
        assertEquals(1,chart(ChartPeriod.WEEK,false).single().sessions)
        assertEquals(2,chart(ChartPeriod.WEEK,true).single().sessions)
        assertEquals(sunday,chart(ChartPeriod.MONTH,true).last().start)
        assertEquals(3,chart(ChartPeriod.ALL,true).sumOf { it.sessions })
        assertEquals(2,chart(ChartPeriod.MONTH,true).sumOf { it.sessions })
    }
    @Test fun monthTrimsTheFirstCalendarWeekWithoutInflatingCounts() {
        val start=LocalDate.of(2026,12,1)
        val s=state(listOf(row(start.minusDays(1).atMidnight()),row(start.atMidnight()),row(t)))
        val month=s.routineHistory(today).single().summary(null,s.catalog,s.plans(),today,ChartPeriod.MONTH)
        assertEquals(5,month.weeks.size)
        assertEquals(start,month.weeks.first().from)
        assertEquals(2,month.weeks.sumOf { it.sessions })
        assertEquals(2,month.weeks.first().sets)
    }
    @Test fun monthlyPagesSplitSharedWeeksWithoutLosingSessionsAfterFebruary() {
        val end=LocalDate.of(2026,3,31)
        val s=state(listOf(0L,1L,28L,29L,30L,31L,32L,58L).map { row(end.minusDays(it).atMidnight()) })
        val routine=s.routineHistory(end).single()
        fun page(back:Long)=routine.summary(null,s.catalog,s.plans(),end,ChartPeriod.MONTH,monthsBack=back)
        val march=page(0)
        val february=page(1)
        assertEquals(6,march.weeks.size)
        assertEquals(5,february.weeks.size)
        assertEquals(LocalDate.of(2026,2,1),february.weeks.first().from)
        assertEquals(march.weeks.first().from,february.weeks.last().to.plusDays(1))
        assertEquals(5,march.weeks.sumOf { it.sessions })
        assertEquals(3,february.weeks.sumOf { it.sessions })
        assertTrue(march.hasEarlier)
        assertFalse(february.hasEarlier)
    }
    @Test fun completedAndCorrectedSessionsKeepTheirOriginalPlan() {
        val s=state(listOf(row(past)))
        val drafted=s.copy(local=Local(draft=Workout(plan,t,listOf(row(t)))))
        assertEquals(1,drafted.report().weeks.sumOf { it.sessions })
        val saved=drafted.finishWorkout()
        assertEquals(Cue.INCREASE,saved.report().tips.single().cue)
        val revision=SessionRevision(listOf(row(t)),listOf(row(t).correctSet(2,null)))
        val corrected=saved.correctSession(revision,t+100)
        assertTrue(corrected.report().tips.isEmpty())
        val restored=codec.decodeFromString<Archive>(codec.encodeToString(corrected.snapshot())).restored()
        assertEquals(corrected.report(),restored.report())
    }
    @Test fun validatesCapturedGoalsAgainstTheExercise() {
        val full=CapturedDay(1,ex.name,today.toString(),plan.day,plan.routine,2,
            buildJsonArray { addJsonArray { add(ex.name);add(2) } })
        assertEquals(plan,full.prescription())
        assertNull(full.copy(series=3).prescription())
        assertNull(full.copy(objetivos=JsonNull).prescription())
        assertNull(full.copy(rutina="").prescription())
    }
}
