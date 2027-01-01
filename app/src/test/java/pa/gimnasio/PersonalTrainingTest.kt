package pa.gimnasio

import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class PersonalTrainingTest {
    private val base=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
    private val book=base.copy(weights=emptyList(),history=emptyList())
    private val ex=Exercise("Prensa de prueba","Cuádriceps",8,12,2.5,90,"",mapOf("Cuádriceps" to 1.0))
    private val start=1700000000000L
    private val personal=State(book,Local()).saveExercise(ex,"Asiento 3",true)
    private val plan=Plan("Rutina de prueba","B",mapOf(ex.name to 2,"Squat" to 1))
    private val training=Workout(plan,0,listOf(
        Entry(ex.name,0,listOf(Lift(20.0,9,start),Lift(22.5,8,start+60_000)),2),
        Entry("Squat",0,listOf(Lift(30.0,10,start+120_000)),1)))
    private fun complete(w:Workout)=personal.copy(local=personal.local.copy(draft=w)).finishWorkout()

    @Test fun mixedSessionSharesOnlyExistingExercisesAndKeepsFullTimeline() {
        val s=complete(training)
        val change=requireNotNull(s.local.pending.single().session)
        assertEquals(listOf("Squat"),change.rows.map { it.name })
        assertEquals(setOf("Squat"),change.plan.goals.keys)
        assertEquals(3,s.logs.getValue(start).events.size)
        assertEquals(2,s.workoutHistory().values.single().single().rows.size)
        val remote=book.copy(history=change.rows)
        s.checkSessionResult(remote)
        val pulled=s.copy(book=remote,local=s.local.copy(pending=emptyList()))
        assertEquals(s.history,pulled.history)
        assertEquals(ex,pulled.visible.catalog[ex.name])
        assertFalse(pulled.book.catalog.containsKey(ex.name))
    }
    @Test fun personalSessionSurvivesBackupAndUndoWithoutPublishing() {
        val s=complete(training.without("Squat"))
        assertTrue(s.local.pending.isEmpty())
        val r=s.history.single()
        val edited=s.correctSession(SessionRevision(listOf(r),listOf(r.correctSet(1,null))))
        assertTrue(edited.local.pending.isEmpty())
        assertEquals(1,edited.history.single().sets.size)
        val restored=codec.decodeFromString<Archive>(codec.encodeToString(edited.snapshot())).restored()
        assertEquals("Asiento 3",restored.local.exerciseNotes[ex.name])
        val recovered=restored.restoreRecord(restored.local.trash.single().id)
        assertTrue(recovered.history.sameSession(s.history))
        assertTrue(recovered.local.pending.isEmpty())
    }
    @Test fun mixedCorrectionOnlyQueuesChangesThatAffectTheSheet() {
        val s=complete(training)
        val a=s.correctSession(SessionRevision(s.history,s.history.map { if(it.name==ex.name) it.correctSet(1,30.0,8) else it }))
        assertEquals(s.local.pending,a.local.pending)
        val b=a.correctSession(SessionRevision(a.history,a.history.onDay(date(start).minusDays(1))))
        assertEquals("Squat",b.local.pending.last().correction!!.before.single().name)
        assertEquals(1,b.history.map { it.start }.distinct().size)
        b.checkSessionResult(book.copy(history=b.history.filterNot { it.name==ex.name }))
        assertEquals(b.history,b.snapshot().restored().history)
    }
    @Test fun draftsProgramsAndNotesStayLocal() {
        val config=personal.local.copy(programs=listOf(Program(plan.routine,listOf(plan))),draft=training)
        val checked=personal.copy(local=config).snapshot().restored()
        assertEquals(config,checked.local)
        assertTrue(checked.currentPlan().goals.containsKey(ex.name))
        val updated=checked.saveExercise(ex.copy(step=5.0),"",false)
        assertFalse(ex.name in updated.local.exerciseNotes)
        assertEquals(5.0,updated.catalog.getValue(ex.name).step,0.0)
        assertThrows(IllegalArgumentException::class.java) { updated.saveExercise(ex.copy(name="SQUÁT"),"",true) }
        assertThrows(IllegalArgumentException::class.java) { updated.saveExercise(ex.copy(high=7),"",false) }
        assertThrows(IllegalArgumentException::class.java) { updated.saveExercise(book.catalog.getValue("Squat").copy(low=1),"",false) }
    }
    @Test fun notesFollowTheExerciseAcrossWorkoutsAndBackups() {
        val text="Barra alta\nAgarre cerrado"
        val current=personal.local.copy(draft=training).withExerciseNote("Squat","  $text  ")
        assertSame(training,current.draft)
        val done=personal.copy(local=current).finishWorkout()
        assertEquals(complete(training).local.pending.single().session,done.local.pending.single().session)
        val restored=readBackup(codec.encodeToString(done.snapshot()).byteInputStream()).restored()
        val next=restored.local.copy(draft=training.copy(plan=plan.copy(day="C")).clear())
        assertEquals(text,next.exerciseNotes["Squat"])
        assertEquals("Asiento 3",next.exerciseNotes[ex.name])
        val edited=next.withExerciseNote(ex.name,"Asiento 5").copy(draft=null)
        assertEquals("Asiento 5",edited.exerciseNotes[ex.name])
        assertEquals(mapOf("Squat" to text),edited.withExerciseNote(ex.name,"   ").exerciseNotes)
        assertEquals(next.pending,edited.pending)
    }

    @Test fun notesUseTheSameLimitOnDeviceAndInBackups() {
        val full="a".repeat(180)
        val local=personal.local.withExerciseNote("Squat",full)
        assertEquals(full,personal.copy(local=local).snapshot().restored().local.exerciseNotes["Squat"])
        assertThrows(IllegalArgumentException::class.java) { local.withExerciseNote("Squat",full+"b") }
        assertThrows(IllegalArgumentException::class.java) { local.withExerciseNote(" ","test") }
        val invalid=local.copy(exerciseNotes=mapOf("Squat" to full+"b"))
        assertThrows(IllegalArgumentException::class.java) { personal.copy(local=invalid).snapshot().checked() }
    }

    @Test fun corruptPersonalArchiveIsRejected() {
        val loose=personal.local.copy(personalRows=training.rows)
        assertThrows(IllegalArgumentException::class.java) { State(book,loose).snapshot().checked() }
        val broken=personal.local.copy(customExercises=mapOf(ex.name to ex.copy(group="")))
        assertThrows(IllegalArgumentException::class.java) { State(book,broken).snapshot().checked() }
    }

    @Test fun backfillIsOptInOnePerDateAndSkipsAmbiguity() {
        val w=Weight(start,72.3)
        val one=Weight(start+86400000,71.8)
        val conflict=Weight(start+2*86400000,72.0)
        val s=State(book.copy(weights=listOf(w,w,one,conflict,conflict.copy(kg=73.0),
            Weight(now()+86400000,70.0),Weight(start-86400000,601.0))),Local())
        val preview=s.healthHistory()
        assertEquals(listOf(one,w),preview.records)
        assertEquals(5,preview.omitted)
        assertSame(s,s.queueHistory(preview))
        val enabled=s.copy(local=Local(health=true))
        assertTrue(enabled.local.healthQueue.isEmpty())
        val pending=enabled.queueHistory(preview).queueHistory(preview)
        assertEquals(preview.records,pending.local.healthQueue)
        val sent=pending.confirmHealth(listOf(one),now())
        assertEquals(listOf(w),sent.local.healthQueue)
        assertEquals(1,sent.local.healthOwned.size)
        val resend=sent.confirmHealth(listOf(w),now()).queueHistory(preview)
        assertEquals(preview.records,resend.local.healthQueue)
        assertEquals(2,resend.local.healthOwned.size)
        assertEquals(s.book,resend.book)
    }
    @Test fun verificationMatchesOwnValuesWithinThirtyDays() {
        val at=now()-60000
        val today=Weight(at,72.6)
        val other=Weight(at-86400000,71.8)
        val old=Weight(at-31L*86400000,74.3)
        val s=State(book.copy(weights=listOf(old,other,today)),Local())
        assertEquals(HealthCheck(0,0,2),s.healthCheck(emptyList(),now()))
        assertEquals(HealthCheck(3,1,2),s.healthCheck(listOf(today,today,other.copy(kg=71.7)),now()))
        assertEquals(HealthCheck(2,2,2),s.healthCheck(listOf(other,today),now()))
    }

    @Test fun stalePreviewDoesNotPublishAndConcurrentWritesRemainPending() {
        val w=Weight(start,73.0)
        val s=State(book.copy(weights=listOf(w)),Local(health=true))
        val preview=s.healthHistory()
        val updated=s.reviseWeight(s.weights.selectWeight(0).copy(replacement=74.0))
        assertSame(updated,updated.queueHistory(preview))
        val pending=s.queueHistory(preview)
        val correction=pending.reviseWeight(s.weights.selectWeight(0).copy(replacement=74.0))
        assertEquals(listOf(w.copy(kg=74.0)),correction.confirmHealth(listOf(w),now()).local.healthQueue)
        val deleted=pending.removeWeight(s.weights.selectWeight(0)).confirmHealth(listOf(w),now())
        assertEquals(setOf(date(start).toEpochDay()),deleted.local.healthDeletes)
        val restored=deleted.snapshot().restored()
        assertFalse(restored.local.health)
        assertEquals(0L,restored.local.healthSent)
        assertTrue(restored.local.healthOwned.isEmpty())
    }
}
