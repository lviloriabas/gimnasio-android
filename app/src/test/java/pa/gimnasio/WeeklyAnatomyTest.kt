package pa.gimnasio

import org.junit.Assert.*
import org.junit.Test

class WeeklyAnatomyTest {
    private val press=Exercise("Press","Pecho",6,12,2.5,90,"",mapOf("Pecho" to 1.0,"Tríceps" to .5))
    private val catalog=mapOf(press.name to press)
    private val lift=Lift(20.0,8,1000)
    private val row=Entry(press.name,1000,listOf(lift,lift.copy(type="C"),lift))

    @Test fun combinesSessionsAndPartialContributions() {
        val totals=equivalentSets(listOf(row,row.copy(start=2000,sets=listOf(lift))),catalog)
        assertEquals(listOf("Pecho" to 3.0,"Tríceps" to 1.5),totals.toList())
    }

    @Test fun noMapForWarmupsOrUnassignedExercises() {
        assertTrue(equivalentSets(listOf(row.copy(sets=listOf(lift.copy(type="C"))),row.copy(name="Otro")),catalog).isEmpty())
    }

    @Test fun intensityIncreasesEvenAboveTypicalVolumes() {
        val levels=listOf(.25,1.0,3.0,6.0,12.0,20.0,40.0).map(::weeklyAlpha)
        assertTrue(levels.all { it in 0f..1f })
        assertTrue(levels.zipWithNext().all { (a,b) -> b>a })
    }
}
