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
