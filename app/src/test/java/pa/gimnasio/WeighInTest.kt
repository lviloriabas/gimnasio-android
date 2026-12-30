package pa.gimnasio

import java.io.File
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class WeighInTest {
    private val at=fromSerial(46330.0)
    private val key=date(at).toEpochDay()
    private val w=Weight(at,70.0)
    private val other=Weight(fromSerial(46329.0),69.0)
    private val book=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
        .copy(weights=emptyList())
    private fun state(vararg weights:Weight,local:Local=Local())=State(book.copy(weights=weights.toList()),local)
    private fun State.change(i:Int,kg:Double?=null)=reviseWeight(weights.selectWeight(i).copy(replacement=kg))
    private fun row(raw:String)=codec.parseToJsonElement(raw).jsonArray

    @Test fun offlineAddEditDeleteAndLogAgain() {
        val start=state(local=Local(health=true))
        val added=start.addWeight(w)
        assertSame(added,added.addWeight(w.copy(at=at+1000)))
        val edited=added.change(0,72.1)
        assertEquals(w.copy(kg=72.1),edited.local.pending.single().weight)
        assertEquals(edited.weights,edited.local.healthQueue)
        val deleted=edited.change(0)
        assertEquals(start,deleted)
        assertTrue(deleted.visible.weights.isEmpty())
        assertEquals(listOf(w),deleted.addWeight(w).weights)
    }

    @Test fun staleOrInvalidSelectionsHaveNoEffect() {
        val s=state(w,w)
        val selection=s.weights.selectWeight(1)
        assertSame(s,s.change(1,70.0))
        for(edit in listOf(selection.copy(index=2),selection.copy(replacement=0.0),
            selection.copy(replacement=Double.NaN),selection.copy(before=listOf(71.0,70.0)))) {
            assertSame(s,s.reviseWeight(edit))
        }
        val one=s.reviseWeight(selection)
        assertEquals(listOf(w),one.weights)
        assertSame(one,one.reviseWeight(selection))
    }

    @Test fun editsCoalesceAndRevertingCancelsPending() {
        val s=state(w)
        val twice=s.change(0,71.0).change(0,72.0)
        assertEquals(72.0,twice.local.pending.single().revision!!.replacement)
        assertEquals(s,twice.change(0,70.0))
        val deleted=twice.change(0)
        assertEquals(s.weights.selectWeight(0),deleted.local.pending.single().revision)
        assertNull(deleted.weights.averageWeek(date(at)))
    }

    @Test fun attemptedAddAndLaterChangesStayOrderedAcrossRestart() {
        val inFlight=Change(weight=w,attempted=true)
        val s=state(other,local=Local(pending=listOf(inFlight)))
        val edited=s.change(1,78.0).change(1).addWeight(w.copy(at=at+321,kg=73.0))
        assertEquals(inFlight,edited.local.pending.first())
        assertEquals(3,edited.local.pending.size)
        val saved=readBackup(codec.encodeToString(edited.snapshot()).byteInputStream()).restored()
        assertEquals(edited.local.pending,saved.local.pending)
        assertEquals(listOf(69.0,73.0),saved.visible.weights.map { it.kg })
        assertEquals(71.0,saved.weights.averageWeek(date(at))!!,0.0)
        val remote=book.copy(weights=listOf(other,w.copy(kg=73.0)))
        saved.checkWeightResult(remote)
        assertThrows(Conflict::class.java) { saved.checkWeightResult(book.copy(weights=listOf(other,w))) }
    }

    @Test fun deletionRetryCannotMaskAnotherLostDate() {
        val s=state(other,w).change(1)
        val applied=book.copy(weights=listOf(other))
        s.checkPull(s.book)
        s.checkPull(applied)
        s.checkWeightResult(applied)
        assertThrows(Conflict::class.java) { s.checkPull(book.copy(weights=listOf(w))) }
        assertThrows(Conflict::class.java) { s.checkWeightResult(s.book) }
        assertThrows(Conflict::class.java) { state(other,w).change(1,71.0).checkPull(applied) }
    }

    @Test fun onlySelectedOccurrenceChangesEvenWithGapsAndEqualWeights() {
        val s=state(other,w,w)
        val edit=s.weights.selectWeight(2)
        val input=listOf(row("[46329,69]"),row("[]"),row("[46330,70]"),row("[46330,70]"))
        assertEquals(5,weightRevisionRow(input,edit))
        assertEquals(listOf(other,w),s.change(2).weights)
        assertEquals(listOf(other,w,w.copy(kg=71.5)),s.change(2,71.5).weights)
        assertThrows(Conflict::class.java) { weightRevisionRow(input.dropLast(1),edit) }
        assertThrows(Conflict::class.java) { weightRevisionRow(input.dropLast(1)+listOf(row("[46330,75]")),edit) }
        checkWeightRow(row("""[46330,70,"=a","=b"]"""),edit)
        for(raw in listOf("""[46329,70,"=a","=b"]""","""[46330,71,"=a","=b"]""",
            """[46330,"=7*10","=a","=b"]""","""[46330,70,"=a"]""")) {
            assertThrows(Conflict::class.java) { checkWeightRow(row(raw),edit) }
        }
    }

    @Test fun onlyInputCellsAreChangedAndOnlyAnOwnedReservationIsReleased() {
        val edit=state(w).weights.selectWeight(0)
        val d=Destination("Peso",547900608,9,1)
        fun requests(r:WeightRevision,release:Boolean=false)=batch(Change(revision=r),d,release).getValue("requests").jsonArray
        val clear=requests(edit)
        assertEquals(2,clear.size)
        val update=clear.last().jsonObject.getValue("updateCells").jsonObject
        assertEquals("userEnteredValue",update.getValue("fields").jsonPrimitive.content)
        assertEquals(0,update.getValue("start").jsonObject.getValue("columnIndex").jsonPrimitive.int)
        assertEquals(8,update.getValue("start").jsonObject.getValue("rowIndex").jsonPrimitive.int)
        assertEquals(row("[{},{}]"),update.getValue("rows").jsonArray.single().jsonObject.getValue("values"))
        val corrected=edit.copy(replacement=71.0)
        assertEquals(mapOf(1 to listOf(71.0)),blocks(Change(revision=corrected)).single())
        assertEquals(2,requests(corrected,true).size)
        val marker=batch(Change(weight=w),d).getValue("requests").jsonArray[1].jsonObject
            .getValue("createDeveloperMetadata").jsonObject.getValue("developerMetadata").jsonObject
        assertFalse(isWeightReservation(null,d.sheet,d.first))
        assertTrue(isWeightReservation(marker,d.sheet,d.first))
        assertThrows(Conflict::class.java) { isWeightReservation(marker,d.sheet,10) }
        assertThrows(Conflict::class.java) { isWeightReservation(marker,1,9) }
        assertTrue("deleteDeveloperMetadata" in requests(edit,true)[1].jsonObject)
        assertEquals(3,weightSlot(listOf(row("[46329,69]"),row("[]")),w))
    }

    @Test fun healthOnlyFollowsConfirmedManualMeasurements() {
        val imported=state(w,local=Local(health=true))
        assertEquals(0,imported.change(0).local.healthPending)
        assertEquals(0,imported.change(0,71.0).local.healthPending)
        val sent=w.copy(at=at+12345)
        val l=Local(health=true,healthOwned=mapOf(key to sent))
        val edited=state(w,local=l).change(0,71.0)
        assertEquals(sent.copy(kg=71.0),edited.local.healthQueue.single())
        val deleted=edited.change(0)
        assertEquals(setOf(key),deleted.local.healthDeletes)
        assertTrue(deleted.local.healthQueue.isEmpty())
        assertTrue(deleted.addWeight(w).local.healthDeletes.isEmpty())
        assertEquals(0,state(w,w,local=l).change(0).local.healthPending)
        assertEquals(0,state(w,local=l.copy(health=false)).change(0).local.healthPending)
        val restored=deleted.snapshot().restored()
        assertTrue(restored.local.healthDeletes.isEmpty())
        assertTrue(restored.local.healthOwned.isEmpty())
        assertTrue(restored.weights.isEmpty())
    }

    @Test fun reviewIsLimitedToTheConflictingDateAndRejectsAStaleDecision() {
        val l=Local(email="test@example.com",health=true,healthQueue=listOf(w,other))
        val s=state(other,w,local=l).change(0,67.5).change(1)
        val remote=listOf(other,w.copy(kg=74.0))
        val review=s.reviewWeight(date(at),remote)
        val blocked=s.copy(local=s.local.copy(status=SHEET_WEIGHT_CHANGED),weightReview=review)
        val kept=blocked.keepSheetWeights(review)
        assertEquals(listOf(67.5,74.0),kept.weights.map { it.kg })
        assertEquals(date(other.at),kept.local.pending.single().weightDay)
        assertEquals(67.5,kept.local.healthQueue.single().kg,0.0)
        assertNull(kept.weightReview)
        val newer=blocked.addWeight(w.copy(kg=75.5))
        assertSame(newer,newer.keepSheetWeights(review))
        assertSame(s,s.keepSheetWeights(review))
    }

    @Test fun aDeletionOnAnotherDeviceCanBeReviewedWithoutRewritingTheSheet() {
        val s=state(other,w,local=Local(email="test@example.com"))
        val remote=book.copy(weights=listOf(other))
        val err=assertThrows(Conflict::class.java) { s.checkPull(remote) }
        assertEquals(date(at),err.weightDay)
        val review=s.reviewWeight(requireNotNull(err.weightDay),remote.weights)
        val next=s.copy(local=s.local.copy(status=SHEET_WEIGHT_CHANGED),weightReview=review).keepSheetWeights(review)
        assertEquals(remote.weights,next.weights)
        assertTrue(next.local.pending.isEmpty())
        next.checkPull(remote)
    }

    @Test fun interleavedDeletionsKeepOriginalOccurrenceAndOtherDateIndexes() {
        val next=Weight(fromSerial(46331.0),80.0)
        val s=state(other,w,w.copy(kg=72.0),next).change(0).change(0).change(1,81.0).change(0,73.0)
        assertEquals(listOf(w.copy(kg=73.0),next.copy(kg=81.0)),s.weights)
        assertEquals(s.weights,s.snapshot().restored().weights)
        val empty=s.change(0).change(0)
        assertTrue(empty.weights.isEmpty())
        assertEquals(listOf(other),empty.addWeight(other).weights)
    }

    @Test fun legacyAndMalformedArchives() {
        val legacy=codec.decodeFromString<Change>("""{"id":"old","weight":{"at":$at,"kg":70.0}}""")
        assertEquals(w,legacy.weight)
        assertFalse(legacy.attempted)
        val edit=state(w).weights.selectWeight(0)
        assertThrows(IllegalArgumentException::class.java) { Change(weight=w,revision=edit) }
        assertThrows(IllegalArgumentException::class.java) { state(w).snapshot().copy(
            pending=listOf(Change(revision=edit.copy(index=1)))).checked() }
        assertThrows(IllegalArgumentException::class.java) { state(other).snapshot().copy(
            pending=listOf(Change(revision=edit))).checked() }
    }
}
