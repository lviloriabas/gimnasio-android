package pa.gimnasio

import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class CorrectionsTest {
    private val day=fromSerial(46010.0)
    private val start=day+12*3600000
    private val today=start+6*86400000L
    private val base=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
        .copy(weights=emptyList(),history=emptyList(),sessionTitles=emptyMap())
    private val a=Lift(65.0,12.0,start+2000,"C",openedAt=start)
    private val b=Lift(70.0,8.0,start+90000,"T",openedAt=start+20000)
    private val row=Entry("Squat",start,listOf(a,b))
    private val original=listOf(row)
    private val log=SessionLog(start,"Torso B",original.events())
    private val state=State(base.copy(history=original),Local(),mapOf(start to log))
    private val w=Weight(start,73.5)
    private val weightState=State(base.copy(weights=listOf(w)),Local())
    private fun grid(text:String)=codec.parseToJsonElement(text).jsonArray.map { it.jsonArray }
    private fun roundtrip(s:State)=readBackup(codec.encodeToString(s.snapshot()).byteInputStream()).restored()

    @Test fun calendarBackfillKeepsChronologicalHistoryAndRejectsDuplicateDay() {
        val older=w.copy(at=day-86400000,kg=72.1)
        val s=weightState.addWeight(older)
        assertEquals(listOf(older,w),s.weights)
        assertSame(s,s.addWeight(older.copy(at=older.at+60000)))
        assertEquals(s.weights,roundtrip(s).weights)
        assertEquals(72.8,s.weights.averageWeek(date(start))!!,1e-8)
    }

    @Test fun insertingBeforeLaterWeightsOnlySortsTheTwoInputColumns() {
        val values=grid("[[46008,71],[46011,74],[46013,72]]")
        val p=weightPlacement(values,w,emptyList())
        assertEquals(WeightPlacement(5,3,5),p)
        val req=weightBatch(Change(weight=w),Destination("Peso",547900608,5,1),p)
            .getValue("requests").jsonArray.last().jsonObject.getValue("sortRange").jsonObject
        val range=req.getValue("range").jsonObject
        assertEquals(0,range.getValue("startColumnIndex").jsonPrimitive.int)
        assertEquals(2,range.getValue("endColumnIndex").jsonPrimitive.int)
        assertEquals(2,range.getValue("startRowIndex").jsonPrimitive.int)
        assertEquals(5,range.getValue("endRowIndex").jsonPrimitive.int)
        assertEquals(WeightPlacement(3,3,3),weightPlacement(grid("[[46009,71],[],[46011,74]]"),w,emptyList()))
        assertThrows(Conflict::class.java) { weightPlacement(grid("""[[46008,"=1"]]"""),w,emptyList()) }
        assertThrows(Conflict::class.java) { weightPlacement(grid("[[46010,73.5]]"),w,emptyList()) }
    }

    @Test fun undoBeforePublishingRestoresHealthAndRemovesTheDelete() {
        val l=Local(health=true,healthOwned=mapOf(date(w.at).toEpochDay() to w))
        val deleted=weightState.copy(local=l).removeWeight(weightState.weights.selectWeight(0),today)
        assertEquals(1,deleted.local.healthDeletes.size)
        assertEquals(UNDO_MS,deleted.local.undoDelay(today))
        assertEquals(1L,deleted.local.undoDelay(today+UNDO_MS-1))
        assertEquals(0L,deleted.local.undoDelay(today+UNDO_MS))
        val recovered=deleted.restoreRecord(deleted.local.trash.single().id,today)
        assertEquals(l,recovered.local)
        assertEquals(weightState.weights,recovered.weights)
        assertSame(recovered,recovered.restoreRecord("unknown"))
    }

    @Test fun aNewerWeighInCannotBeOverwrittenFromTrash() {
        val deleted=weightState.removeWeight(weightState.weights.selectWeight(0),today)
        val replaced=deleted.addWeight(w.copy(kg=80.0))
        assertThrows(Conflict::class.java) { replaced.restoreRecord(deleted.local.trash.single().id) }
        assertEquals(80.0,replaced.weights.single().kg,0.0)
        val unsubmitted=State(base,Local()).addWeight(w)
        val localOnly=unsubmitted.removeWeight(unsubmitted.weights.selectWeight(0),today)
        assertTrue(localOnly.local.pending.isEmpty())
        val saved=roundtrip(localOnly)
        assertEquals(listOf(w),saved.restoreRecord(saved.local.trash.single().id).weights)
    }

    @Test fun duplicateRestoredAfterSyncChecksTheOtherOccurrence() {
        val s=State(base.copy(weights=listOf(w,w)),Local())
        val removed=s.removeWeight(s.weights.selectWeight(1),today)
        val synced=roundtrip(removed.copy(book=base.copy(weights=listOf(w)),local=removed.local.copy(pending=emptyList())))
        val recovered=synced.restoreRecord(synced.local.trash.single().id)
        assertEquals(listOf(w,w),recovered.weights)
        val c=recovered.local.pending.single()
        assertEquals(listOf(73.5),c.beside)
        assertEquals(3,weightPlacement(grid("[[46010,73.5]]"),w,c.beside).row)
        assertThrows(Conflict::class.java) { weightPlacement(grid("[[46010,71]]"),w,c.beside) }
    }

    @Test fun sparseSetsRemainInTheirOwnColumnsAndNewTimesAreUnknown() {
        val less=row.correctSet(1,null)
        assertEquals(listOf(2),less.slotNumbers())
        assertEquals(b,less.sets.single())
        val corrected=less.correctSet(2,72.5,9)
        assertEquals(listOf(null,null,72.5,9.0),corrected.cells.take(4))
        assertEquals(b.at,corrected.sets.single().at)
        assertThrows(IllegalArgumentException::class.java) { corrected.correctSet(2,null) }
        val more=corrected.correctSet(3,80.0,6)
        assertEquals(0L,more.sets.last().at)
        assertEquals(1,more.let { listOf(it).events() }.size)
        assertEquals(listOf(2,3),more.slotNumbers())
    }

    @Test fun dateCorrectionPreservesDurationsPlanAndVisitsAcrossBackup() {
        val shift=2*86400000L
        val shifted=original.onDay(date(start+shift))
        val edit=SessionRevision(original,shifted)
        val changed=state.correctSession(edit,today)
        val saved=roundtrip(changed)
        assertEquals(shifted,saved.history)
        val session=saved.workoutHistory().getValue(date(start+shift)).single()
        assertEquals(log.plan,session.title)
        assertEquals(90L,session.duration)
        assertEquals(a.at+shift,session.events.first().saved)
        assertEquals(start+shift,session.events.first().opened)
        assertFalse(saved.logs.containsKey(start))
        assertFalse(date(start) in saved.workoutHistory())
        saved.checkSessionResult(base.copy(history=shifted))
        assertThrows(Conflict::class.java) { saved.checkSessionResult(base.copy(history=original)) }
    }

    @Test fun editingOnlyRepsKeepsExactOrMissingLoads() {
        val sample=row.copy(sets=listOf(a.copy(kg=65.034),b.copy(kg=0.0,missingKg=true)))
        val edited=sample.correctSet(1,65.0,11).correctSet(2,0.0,9)
        assertEquals(65.034,edited.sets.first().kg,0.0)
        assertTrue(edited.sets.last().missingKg)
        assertNull(edited.cells[2])
        assertTrue(SessionRevision(listOf(sample),listOf(edited)).valid())
        val invalid=edited.copy(cells=edited.cells.toMutableList().apply { set(8,91.0) })
        assertFalse(SessionRevision(listOf(sample),listOf(invalid)).valid())
    }

    @Test fun rejectCollisionsStaleSelectionsAndFutureTimes() {
        val moved=original.onDay(date(today))
        val edit=SessionRevision(original,moved)
        assertThrows(Conflict::class.java) { state.correctSession(edit,today) }
        val both=state.copy(book=base.copy(history=original+moved))
        assertThrows(Conflict::class.java) { both.correctSession(edit,today+100000) }
        val changed=state.correctSession(SessionRevision(original,listOf(row.correctSet(2,75.0,9))),today)
        assertThrows(Conflict::class.java) { changed.correctSession(edit,today+100000) }
        assertThrows(IllegalArgumentException::class.java) {
            state.snapshot().copy(pending=listOf(Change(correction=edit.copy(after=emptyList())))).checked()
        }
    }

    @Test fun removingAndRestoringASetCancelsAnUnsentCorrection() {
        val removed=listOf(row.correctSet(2,null))
        val changed=roundtrip(state.correctSession(SessionRevision(original,removed),today))
        val id=changed.local.trash.single().id
        val restored=changed.restoreRecord(id,today)
        assertEquals(original,restored.history)
        assertEquals(state.logs,restored.logs)
        assertTrue(restored.local.pending.isEmpty())
        assertTrue(restored.local.trash.isEmpty())
        val later=changed.correctSession(SessionRevision(removed,listOf(removed.single().correctSet(1,60.0,8))),today)
        assertThrows(Conflict::class.java) { later.restoreRecord(id,today) }
        val confirmed=changed.copy(book=base.copy(history=removed),local=changed.local.copy(pending=emptyList()))
        val recovered=roundtrip(confirmed.restoreRecord(id,today))
        assertEquals(original,recovered.history)
        assertEquals(original,recovered.local.pending.single().correction!!.after)
    }

    @Test fun reusingARemovedSlotDoesNotInventItsOldTime() {
        val less=listOf(row.correctSet(2,null))
        val edited=state.correctSession(SessionRevision(original,less),today)
        val newSet=listOf(less.single().correctSet(2,72.5,6))
        val changed=edited.correctSession(SessionRevision(less,newSet),today)
        assertEquals(2,changed.local.pending.size)
        assertEquals(0L,roundtrip(changed).history.single().sets.last().at)
    }

    @Test fun correctionDuringUploadKeepsReceiptsAndFinalState() {
        val first=listOf(row.correctSet(2,71.0,10))
        val next=listOf(first.single().correctSet(1,60.0,11))
        val edited=state.correctSession(SessionRevision(original,first),today)
        val claimed=edited.copy(local=edited.local.copy(pending=edited.local.pending.map { it.copy(attempted=true) }))
        val second=claimed.correctSession(SessionRevision(first,next),today)
        assertEquals(2,second.local.pending.size)
        assertTrue(second.local.pending.first().attempted)
        assertEquals(next,roundtrip(second).history)
        assertEquals(1,edited.correctSession(SessionRevision(first,next),today).local.pending.size)
    }

    private val sheetRow by lazy {
        val w=Workout(Plan("Example","Torso B",mapOf(row.name to 2)),start,original)
        val cells=MutableList<JsonElement>(56) { JsonPrimitive("") }
        for((col,values) in blocks(Change(session=w)).single()) values.forEachIndexed { j,v ->
            cells[col+j]=if(v is Number) JsonPrimitive(v) else JsonPrimitive(v?.toString().orEmpty())
        }
        HistoryCellRow(120,JsonArray(cells),JsonArray(cells))
    }
    private fun writes(after:List<Entry>,sample:HistoryCellRow=sheetRow):Map<Int,JsonObject> {
        val change=Change(correction=SessionRevision(original,after))
        val requests=sessionPatch(change,listOf(sample)).getValue("requests").jsonArray
        assertTrue("createDeveloperMetadata" in requests.first().jsonObject)
        return requests.drop(1).associate { request ->
            val update=request.jsonObject.getValue("updateCells").jsonObject
            val pos=update.getValue("start").jsonObject
            assertEquals(119,pos.getValue("rowIndex").jsonPrimitive.int)
            assertEquals("userEnteredValue",update.getValue("fields").jsonPrimitive.content)
            pos.getValue("columnIndex").jsonPrimitive.int to update.getValue("rows").jsonArray.single()
                .jsonObject.getValue("values").jsonArray.single().jsonObject
        }
    }
    @Test fun sheetPatchesTouchOnlyTheChangedInputsAndAudit() {
        val change=listOf(row.correctSet(2,72.5,8))
        assertEquals(setOf(5,53,54),writes(change).keys)
        val removed=writes(listOf(row.correctSet(1,null)))
        assertEquals(setOf(3,4,36,44,53,54),removed.keys)
        assertTrue(removed.getValue(36).isEmpty())
        val moved=writes(original.onDay(date(today)))
        assertEquals(setOf(1,36,37,52,53,54,55),moved.keys)
        assertTrue(moved.getValue(52).toString().contains(date(today).toString()))
        val altered=JsonArray(sheetRow.values.toMutableList().apply { set(5,JsonPrimitive(91)) })
        assertThrows(Conflict::class.java) { writes(change,sheetRow.copy(values=altered)) }
        val formula=JsonArray(sheetRow.values.toMutableList().apply { set(5,JsonPrimitive("=1")) })
        assertThrows(Conflict::class.java) { writes(change,sheetRow.copy(formulas=formula)) }
    }
}
