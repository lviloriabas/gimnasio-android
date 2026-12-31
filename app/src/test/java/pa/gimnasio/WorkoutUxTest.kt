package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class WorkoutUxTest {
    private fun at(start:Long,vararg lifts:Lift)=ProgressSession(start,
        lifts.mapIndexed { i,lift -> IndexedLift(0,i+1,lift) })

    @Test fun onlyCompleteRepresentableSetsCanFillBothFields() {
        val previous=Lift(110.3,12,0)
        assertTrue(previous.canRepeat(110.3))
        assertTrue(Lift(0.0,1,0).canRepeat(null))
        assertTrue(Lift(2000.0,999,0).canRepeat(null))
        assertFalse(previous.canRepeat(110.2))
        assertFalse(previous.copy(type="C").canRepeat(null))
        assertFalse(previous.copy(missingKg=true).canRepeat(null))
        for(kg in listOf(-1.0,0.01,2000.1,Double.NaN,Double.POSITIVE_INFINITY)) {
            assertFalse(previous.copy(kg=kg).canRepeat(null))
        }
        for(reps in listOf(0.0,1.2,1000.0,Double.NaN)) {
            assertFalse(previous.copy(reps=reps).canRepeat(null))
        }
    }

    @Test fun metricControlsBothComparisonAndRecord() {
        val first=at(100,Lift(80.0,3,0))
        val second=at(200,Lift(65.0,9,0),Lift(65.0,10,0))
        val third=at(300,Lift(30.0,20,0))
        val data=ExerciseProgress(listOf(first,second,third),false)
        val load=data.summary(Measure.LOAD)!!
        assertEquals(first,load.best.session)
        assertEquals(3.0,load.best.lift!!.reps,0.0)
        assertEquals(second,data.summary(Measure.VOLUME)!!.best.session)
        assertEquals(1235.0,data.summary(Measure.VOLUME)!!.previous!!.amount,0.0)
        assertEquals(third,data.summary(Measure.REPS)!!.best.session)
        for(metric in data.measures) {
            val result=data.summary(metric)!!
            assertEquals(result.latest.amount,result.points.last().amount,0.0)
            assertEquals(result.previous!!.amount,result.points.first { it.start==second.start }.amount,0.0)
            assertEquals(result.best.amount,result.points.maxOf { it.amount },0.0)
        }
        assertEquals(setOf(first.day),data.repeatedDays)
    }

    @Test fun compareOnlyUsableSessionsAndKeepFullHistory() {
        val history=(1L..24L).map { at(it,Lift(125.0-it,6,0)) }
        val noWeight=at(25,Lift(0.0,20.0,missingKg=true))
        val warmup=at(26,Lift(90.0,2.0,type="C"))
        val data=ExerciseProgress(history+noWeight+warmup,false)
        val loaded=data.summary(Measure.VOLUME)!!
        assertEquals(20,loaded.points.size)
        assertEquals(1L,loaded.best.session.start)
        assertEquals(24L,loaded.latest.session.start)
        assertEquals(23L,loaded.previous!!.session.start)
        assertEquals(25L,data.summary(Measure.REPS)!!.latest.session.start)
        val empty=ExerciseProgress(listOf(warmup),false)
        assertTrue(empty.measures.isEmpty())
        assertNull(empty.summary(Measure.REPS))
        val single=ExerciseProgress(listOf(noWeight),false)
        assertNull(single.summary(Measure.LOAD))
        assertNull(single.summary(Measure.REPS)!!.previous)
    }

    @Test fun assistedLoadsBreakTiesByReps() {
        val data=ExerciseProgress(listOf(at(1,Lift(20.0,12,0)),at(2,Lift(10.0,5,0)),at(3,Lift(10.0,8,0))),true)
        assertEquals(3L,data.summary(Measure.LOAD)!!.best.session.start)
        assertEquals(1L,data.summary(Measure.REPS)!!.best.session.start)
        assertNull(data.summary(Measure.MAX))
        assertNull(data.summary(Measure.VOLUME))
    }

    @Test fun singularAndSignedRepsRespectTheUiLocale() {
        assertEquals("1 rep",Ui().totalReps(1.0))
        assertEquals("+1 rep",Ui(true).totalReps(1.0,true))
        assertEquals("−1 rep",Ui().totalReps(-1.0,true))
        assertEquals("2,5 reps",Ui().totalReps(2.5))
        assertEquals("2.5 reps",Ui(true).totalReps(2.5))
    }
}
