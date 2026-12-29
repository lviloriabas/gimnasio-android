package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class TrendTest {
    @Test fun selectNearestPointAndClampEdges() {
        assertEquals(0,sampleAt(-0.2f,5))
        assertEquals(3,sampleAt(0.7f,5))
        assertEquals(4,sampleAt(1.1f,5))
        assertEquals(0,sampleAt(0.8f,1))
        assertThrows(IllegalArgumentException::class.java) { sampleAt(0f,0) }
    }
    @Test fun keepLatestSessionsAndDistinguishLoadFromEstimatedMax() {
        val rows=(1..25).map { i -> Entry("Press",i*86400000L,listOf(Lift(i.toDouble(),6,0))) }.reversed()
        fun List<Entry>.samples(estimate:Boolean):List<Sample> {
            val data=sortedBy { it.start }.mapIndexed { i,row ->
                ProgressSession(row.start,row.sets.mapIndexed { j,l -> IndexedLift(i,j+1,l) })
            }
            return ExerciseProgress(data,false).points(if(estimate) Measure.MAX else Measure.LOAD)
        }
        val loads=rows.samples(false)
        assertEquals(20,loads.size)
        assertEquals(6.0,loads.first().amount,0.0)
        assertEquals(25.0,loads.last().amount,0.0)
        assertEquals(30.0,rows.samples(true).last().amount,0.001)
        assertEquals(date(25*86400000L),loads.last().day)
        val empty=Entry("Press",0,listOf(Lift(0.0,10.0,missingKg=true)))
        assertTrue(listOf(empty).samples(true).isEmpty())
        assertEquals(0.0,listOf(empty.copy(sets=listOf(Lift(0.0,2,0)))).samples(false).single().amount,0.0)
    }
}
