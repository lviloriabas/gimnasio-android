package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class ProgressTest {
    private fun session(at:Long,vararg sets:Lift)=ProgressSession(at,sets.mapIndexed { i,l->IndexedLift(0,i+1,l) })
    @Test fun warmupsAndMissingWeightsAreNotRecords() {
        val row=session(100,Lift(110.0,3.0,type="C"),Lift(45.0,9,0),Lift(45.0,11,0),Lift(0.0,20.0,missingKg=true))
        assertEquals(11.0,row.top(false,false)!!.reps,0.0)
        assertEquals(40.0,row.measure(Measure.REPS,false)!!,0.0)
        assertNull(row.measure(Measure.VOLUME,false))
        assertEquals(45.0,row.measure(Measure.LOAD,false)!!,0.0)
        assertTrue(ExerciseProgress(listOf(session(1,Lift(0.0,4.0,type="C"))),false).measures.isEmpty())
    }
    @Test fun assistedMovementPrefersLessHelpAndNeverEstimatesMax() {
        val first=session(1,Lift(30.0,10,0))
        val second=session(2,Lift(15.0,8,0),Lift(15.0,12,0))
        val data=ExerciseProgress(listOf(first,second),true)
        assertEquals(2,data.points(Measure.LOAD).size)
        assertEquals(12.0,data.record!!.second.reps,0.0)
        assertEquals(listOf(Measure.LOAD,Measure.REPS),data.measures)
    }
    @Test fun volumeUsesAllWorkAndMissingWeightsUseReps() {
        assertEquals(360.0,session(1,Lift(20.0,8,0),Lift(20.0,10,0)).measure(Measure.VOLUME,false)!!,0.0)
        val data=ExerciseProgress(listOf(session(1,Lift(0.0,17.0,missingKg=true))),false)
        assertTrue(data.byReps)
        assertEquals(listOf(Measure.REPS),data.measures)
        assertEquals(17.0,data.record!!.second.reps,0.0)
        assertEquals(listOf(1,3),Entry("Press",1,listOf(Lift(2.0,9,0),Lift(4.0,6,0)),
            cells=listOf(2.0,9.0,null,null,4.0,6.0)).slotNumbers())
    }
    @Test fun weeklyVolumeExcludesWarmupsAssistanceAndMissingLoads() {
        val rows=listOf(
            Entry("Fly",1,listOf(Lift(50.0,3.0,type="C"),Lift(20.0,10,0),Lift(0.0,15.0,missingKg=true))),
            Entry("Fondos asistidos",1,listOf(Lift(45.0,10,0)))
        )
        val catalog=mapOf("Fondos asistidos" to Exercise("Fondos asistidos","",1,10,1.0,30,"",emptyMap()))
        assertEquals(200.0,rows.knownVolume(catalog)!!,0.0)
        assertNull(rows.drop(1).knownVolume(catalog))
        assertNull(session(1,Lift(0.0,12,0)).measure(Measure.MAX,false))
        assertEquals(0.0,session(1,Lift(0.0,12,0)).measure(Measure.LOAD,true)!!,0.0)
    }
    @Test fun graphWindowKeepsFullRecordAndSkipsMissingValues() {
        val sessions=(1L..23L).map { t-> session(t,Lift(100.0-t,10,0)) }
        val data=ExerciseProgress(sessions+session(24L,Lift(0.0,10.0,missingKg=true)),false)
        assertEquals(99.0,data.record!!.second.kg,0.0)
        assertEquals((4L..23L).toList(),data.points(Measure.LOAD).map { it.start })
        assertEquals(24L,data.points(Measure.REPS).last().start)
    }
}
