package pa.gimnasio

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class GymTest {
    val ts=1797383260295L
    val plan=Plan("Normal","Día 1",mapOf("Squat" to 2))
    val workout=Workout(plan,ts,listOf(Entry("Squat",ts,listOf(Lift(50.0,9,ts)),2)))
    @Test fun chooseAnyOrderAndAddExercises() {
        val extra=Exercise("Remo","Espalda",8,12,2.5,90,"",emptyMap())
        val free=workout.include(extra).include(extra).edit("Remo",0,Lift(25.0,10,ts-1000))
        assertEquals(2,free.rows.size)
        assertEquals(listOf("Remo","Squat"),free.complete().rows.map { it.name })
        assertEquals(1,plan.goals.size)
        assertEquals(3,free.plan.goals["Remo"])
    }
    @Test fun extraBlocksSurviveRetries() {
        val c=Change(session=workout.copy(rows=List(19){workout.rows.first().copy(name="Ex "+it)}))
        val parts=c.parts()
        assertEquals(listOf(9,9,1),parts.map { it.session!!.rows.size })
        assertEquals(3,parts.distinctBy { it.id }.size)
        assertEquals(parts,codec.decodeFromString<Change>(codec.encodeToString(c)).parts())
    }
    @Test fun keypadAndRestPreference() {
        assertEquals("50,0",50.0.kgText())
        assertEquals("50,5",50.5.kgText())
        assertEquals("50,3 kg, 10 reps",Lift(50.25,10,ts).label)
        assertEquals("50.2",digit("50.2","5",false,false))
        assertEquals("50.2",digit("50.","2",false,false))
        assertEquals("5",digit("82","5",true,false))
        assertEquals("12.",digit("12",",",false,false))
        assertEquals("12",digit("12",",",false,true))
        assertEquals("1",digit("12","erase",true,true))
        assertFalse(Local().timer)
        assertTrue(codec.decodeFromString<Local>(codec.encodeToString(Local(timer=true))).timer)
        assertFalse(Local().health)
    }
    @Test fun importedPartialSetsRemainExact() {
        val raw=codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject
        val book=parseBook(JsonObject(raw+("a" to codec.parseToJsonElement("""[["Squat",45624,"",8,7.5,42,"","",10]]"""))))
        val row=book.history.single()
        assertEquals(7.5,row.sets.first().reps,0.0)
        assertEquals(42.0,row.cells[2]!!,0.0)
        assertTrue(row.sets.last().missingKg)
    }
    fun grid(s:String)=codec.parseToJsonElement(s).jsonArray.map { it.jsonArray }
    @Test fun catalogAndPlans() {
        val b=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
        assertEquals(74,b.catalog.size)
        assertEquals(9,b.plans.size)
        assertEquals(4,b.plans.count { it.routine=="Torso/Pierna" })
        assertTrue(b.history.isEmpty() && b.weights.isEmpty() && b.id.isEmpty())
        assertEquals(15,b.plans.first { it.title=="Pierna A" }.goals.values.sum())
    }
    @Test fun numericValidation() {
        assertEquals(82.35,decimal("82,35")!!,0.0001)
        assertEquals(82.3,validKg("82,3")!!,0.0001)
        assertNull(validKg("82,35"))
        assertNull(validKg("82.35",true))
        assertEquals(0.0,validKg("0")!!,0.001)
        assertNull(validKg("0",true))
        for(bad in listOf("","-1","NaN","Infinity","1.001","1e10","2001")) assertNull(validKg(bad))
        for(bad in listOf("0","1000","2.5","-1")) assertNull(validReps(bad))
    }
    @Test fun correctionPreservesTimeAndSession() {
        val edited=workout.edit("Squat",0,Lift(50.0,10,ts+20000))
        assertEquals(ts,edited.last)
        assertEquals(500.0,edited.rows.first().volume,0.0)
        assertEquals(450.0,workout.rows.first().volume,0.0)
        assertThrows(IllegalArgumentException::class.java) { edited.edit("Squat",0,null).complete() }
    }
    @Test fun eightSetLimit() {
        var w=workout
        for(i in 1..7) w=w.edit("Squat",i,Lift(51.0,8,ts+i))
        assertEquals(8,w.count)
        val full=w
        assertThrows(IllegalArgumentException::class.java) { full.edit("Squat",8,Lift(30.0,3,ts+9)) }
    }
    @Test fun seriesTimesAndMidnight() {
        assertEquals(ts,fromSerial(serial(ts)))
        assertEquals("2026-12-15",date(ts).toString())
        val c=Change(session=workout.edit("Squat",1,Lift(50.0,8,ts+86400000)))
        val audit=blocks(c).single().getValue(36)[17].toString()
        assertTrue("limites" in audit)
        assertEquals(8,codec.parseToJsonElement(audit).jsonObject.getValue("h").jsonArray.size)
    }
    @Test fun weightRejectsDuplicatesAndFullSheet() {
        val weight=Weight(ts,80.0)
        val row=buildJsonArray { add(serial(ts).toInt());add(79.0) }
        assertThrows(Conflict::class.java) { weightSlot(listOf(row),weight) }
        assertEquals(3,weightSlot(listOf(row),weight.copy(at=ts+86400000)))
        assertThrows(Conflict::class.java) { weightSlot(List(999){row},weight.copy(at=ts+86400000)) }
        assertEquals(80.0,listOf(weight,weight.copy(at=ts-7*86400000L,kg=72.0)).averageWeek(date(ts))!!,0.0)
    }
    @Test fun onlyReadySlotsAfterLastUsed() {
        val r=grid("""[["Ejercicio",45000],["",""],["",""]]""")
        assertEquals(1716,historySlot(r,grid("[[true],[false],[true]]"),workout))
        assertThrows(Conflict::class.java) { historySlot(r,grid("[[true],[false]]"),workout) }
        assertThrows(Conflict::class.java) { historySlot(grid("""[["abierto"]]"""),grid("[[false],[true]]"),workout) }
    }
    @Test fun templatesAndStrayData() {
        val f=List(9) { i -> buildJsonArray {
            repeat(56) { j->add(when {
                j==0 && i>0 || j in 3..17 && j%2==1 -> "=IF(A Motor Historial"
                j in 44..52 -> "=IF( Motor Historial"
                j in listOf(2,19,20) -> "=ok"
                else -> ""
            }) }
        } }
        checkBlock(emptyList(),f)
        assertThrows(Conflict::class.java) { checkBlock(grid("""[["","","","",12]]"""),f) }
        assertThrows(Conflict::class.java) { checkBlock(emptyList(),f.drop(1)) }
    }
    @Test fun atomicAndRepeatable() {
        val c=Change(session=workout)
        val d=Destination("Historial",123,1714,1)
        val restored=codec.decodeFromString<Change>(codec.encodeToString(c))
        val requests=batch(c,d).getValue("requests").jsonArray
        assertEquals(batch(c,d),batch(restored,d))
        assertTrue(requests.take(2).all { "createDeveloperMetadata" in it.jsonObject })
        assertEquals(listOf(0,3,36,0),requests.drop(2).map {
            it.jsonObject.getValue("updateCells").jsonObject.getValue("start").jsonObject.getValue("columnIndex").jsonPrimitive.int
        })
        val row=MutableList<JsonElement>(56) { JsonPrimitive("") }
        for((k,values) in blocks(c).first()) values.forEachIndexed { i,value->
            row[k+i]=if(value is Number) JsonPrimitive(value) else JsonPrimitive(value?.toString().orEmpty())
        }
        assertTrue(verified(c,listOf(JsonArray(row))))
        row[4]=JsonPrimitive(10)
        assertFalse(verified(c,listOf(JsonArray(row))))
    }
}
