package pa.gimnasio

import java.io.File
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class MuscleProfileTest {
    private val book=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
    private val pull=book.catalog.getValue("Jalón de pecho")
    private val start=1700000000000L
    private val lift=Lift(35.0,10,start)
    private val row=Entry(pull.name,start,listOf(lift.copy(type="C"),lift,lift,lift))
    private val other=MuscleProfile("Espalda",mapOf("Espalda" to 1.0,"Bíceps" to 1.0,"Trapecios" to .5))

    @Test fun defaultProfilesAgreeWithUpgradesAndKeepTheOriginalBook() {
        assertTrue(book.catalog.values.all { it.profile.valid() })
        val legacy=book.copy(catalog=book.catalog.mapValues { (name,ex) ->
            muscleRevisions[name]?.first?.let { ex.withProfile(it) } ?: ex
        },history=listOf(row))
        assertEquals("Pecho",legacy.catalog.getValue(pull.name).group)
        val s=State(legacy,Local()).snapshot().restored()
        assertEquals(legacy,s.book)
        assertEquals(book.catalog,s.catalog)
        assertEquals(mapOf("Espalda" to 3.0,"Bíceps" to 1.5),equivalentSets(s.history,s.catalog))
        assertEquals("Deltoide anterior",s.catalog.getValue("Elevaciones frontales banco inclinado").group)
        assertEquals(s.catalog.getValue("Remo en máquina").profile,
            s.catalog.getValue("Jalón con mancuernas en banco inclinado").profile)
        assertEquals(mapOf("Cuádriceps" to 1.0,"Glúteos" to .5,"Aductores" to .5),
            s.catalog.getValue("Extensión de rodillas en prensa").muscles)
        assertEquals(mapOf("Cuádriceps" to 1.0),s.catalog.getValue("Extensión de rodillas").muscles)
    }

    @Test fun onlyExactOldProfilesAreRevised() {
        val changed=pull.withProfile(other)
        assertSame(changed,changed.reviewed())
        val custom=pull.copy(name="Mi jalón",group="Pecho",muscles=mapOf("Pecho" to 1.0))
        assertSame(custom,custom.reviewed())
        val original=pull.withProfile(muscleRevisions.getValue(pull.name).first)
        val modified=original.copy(muscles=original.muscles+("Tríceps" to .25))
        assertSame(modified,modified.reviewed())
    }

    @Test fun changingParticipationUpdatesHistoryAndRoutineWithoutDuplicatingSets() {
        val plan=Plan("Prueba","A",mapOf(pull.name to 3))
        val before=State(book.copy(history=listOf(row),sessionPlans=mapOf(start to plan)),Local())
        val edited=before.saveExercise(pull.withProfile(other),"",false)
        val s=readBackup(codec.encodeToString(edited.snapshot()).byteInputStream()).restored()
        assertEquals(before.book,s.book)
        assertEquals(before.history,s.history)
        assertTrue(s.local.pending.isEmpty())
        val totals=equivalentSets(s.history,s.visible.catalog)
        assertEquals(mapOf("Espalda" to 3.0,"Bíceps" to 3.0,"Trapecios" to 1.5),totals)
        val week=s.routineHistory(row.day).single { it.routine==plan.routine }
            .summary(null,s.catalog,s.plans(),row.day).weeks.last()
        assertEquals(3,week.sets)
        assertEquals(totals,week.muscles.mapValues { it.value.total })
        val refreshed=s.copy(book=book.copy(catalog=book.catalog+(pull.name to pull.copy(step=5.0))))
        assertEquals(pull.copy(step=5.0).withProfile(other),refreshed.catalog[pull.name])
        val reset=s.saveExercise(pull,"",false)
        assertTrue(reset.local.muscleProfiles.isEmpty())
        assertEquals(pull,reset.catalog[pull.name])
    }

    @Test fun personalExerciseRetainsAllFactorsAndCanBeFoundBySecondaryMuscle() {
        val custom=pull.withProfile(other).copy(name="Mi ejercicio")
        val edited=State(book,Local()).saveExercise(custom,"",true)
            .saveExercise(custom.copy(step=5.0),"",false)
        val s=readBackup(codec.encodeToString(edited.snapshot()).byteInputStream()).restored()
        val restored=s.catalog.getValue(custom.name)
        assertEquals(other,restored.profile)
        assertTrue(s.local.muscleProfiles.isEmpty())
        val index=ExerciseSearch(listOf(restored.name,restored.group)+restored.muscles.keys)
        assertTrue(restored.matchesCatalog(index.matches("trapecios")))
        assertTrue(restored.matchesCatalog(index.matches("traps")))
        assertFalse(restored.matchesCatalog(index.matches("Pecho")))
    }

    @Test fun primarySelectionSwapsRolesWithoutDoubleCounting() {
        val next=other.selectPrimary("Trapecios")
        assertEquals("Trapecios",next.primary)
        assertEquals(mapOf("Trapecios" to 1.0,"Bíceps" to 1.0,"Espalda" to .5),next.factors)
        assertEquals(next,next.selectPrimary("Trapecios"))
        assertEquals(other,next.selectPrimary("Espalda"))
        assertFalse("Espalda" in other.selectPrimary("Pecho").factors)
    }

    @Test fun malformedOverridesAreRejectedAndOldPreferencesRemainReadable() {
        assertTrue(codec.decodeFromString<Local>("{}").muscleProfiles.isEmpty())
        for(profile in listOf(other.copy(primary="Trapecios"),other.copy(factors=other.factors+(" " to .5)),
            other.copy(factors=other.factors+("Tríceps" to 1.5)))) {
            val s=State(book,Local())
            assertThrows(IllegalArgumentException::class.java) { s.saveExercise(pull.withProfile(profile),"",false) }
            val broken=Local(muscleProfiles=mapOf(pull.name to profile))
            assertThrows(IllegalArgumentException::class.java) { s.copy(local=broken).snapshot().checked() }
        }
    }
}
