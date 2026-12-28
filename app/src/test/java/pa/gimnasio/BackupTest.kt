package pa.gimnasio

import java.io.File
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    val book=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
    val plan=Plan("Mi rutina","Fuerza",mapOf("Squat" to 2))
    val program=Program(plan.routine,listOf(plan))
    val draft=Workout(plan,100L,listOf(Entry("Squat",100L,listOf(Lift(60.0,9,100L)),2)))
    @Test fun portableRoundTrip() {
        val local=Local(programs=listOf(program),names=mapOf("Normal" to "Base"),selectedPlan=plan.key(),
            accent=3,english=true,theme=2,frequency=5,pending=listOf(Change(session=draft)),draft=draft,
            healthQueue=listOf(Weight(100L,70.0)),email="private@example.org",drive=true,health=true)
        val original=State(book,local,mapOf(100L to SessionLog(100L,"Fuerza",draft.rows.events())))
        val json=codec.encodeToString(original.snapshot())
        assertFalse(json.contains(local.email))
        val restored=readBackup(json.byteInputStream()).restored()
        assertEquals(original.logs,restored.logs)
        assertEquals(original.history,restored.history)
        assertEquals(local.copy(email="",drive=false,health=false),restored.local)
        assertEquals("Base",restored.local.routineName("Normal",Ui()))
        assertEquals(plan,restored.copy(local=restored.local.copy(draft=null)).currentPlan())
        assertEquals(book,restored.book)
    }
    @Test fun databaseImportKeepsOfflineWorkAndRequiresFreshAuthorization() {
        val local=Local(email="private@example.org",drive=true,health=true,backed=99,synced=88,
            draft=draft,pending=listOf(Change(session=draft)),programs=listOf(program),accent=4,
            healthQueue=listOf(Weight(100L,70.0)))
        val original=State(book,local,mapOf(100L to SessionLog(100L,"Fuerza",draft.rows.events())))
        val copy=DatabaseCopy(original,codec.encodeToString(original.snapshot()),123L)
        val archive=copy.archive()
        assertEquals(123L,archive.created)
        assertEquals(original.copy(local=local.copy(email="",drive=false,health=false,backed=0,synced=0)),archive.restored())
        assertEquals(local,copy.state.local)
        assertNotNull(copy.previous)
    }
    @Test fun detectCorruptionAndAmbiguousFields() {
        fun digest(vararg parts:String)=CopyDigest().apply { parts.forEach { field(it) } }.finish()
        assertEquals(digest("José","🏋"),digest("José","🏋"))
        assertNotEquals(digest("ab","c"),digest("a","bc"))
        assertNotEquals(digest("ab","c"),digest("ab","C"))
    }
    @Test fun rejectBrokenOrForeignFiles() {
        val json=codec.encodeToString(State(book,Local()).snapshot())
        assertEquals(book,readBackup(("\uFEFF"+json).byteInputStream()).book)
        for(raw in listOf("", "{}", "SQLite format 3", json.dropLast(1),json+"x")) {
            assertThrows(Exception::class.java) { readBackup(raw.byteInputStream()) }
        }
        assertThrows(Exception::class.java) { readBackup(byteArrayOf(-1).inputStream()) }
    }
    @Test fun rejectInvalidQueueAndSettings() {
        val item=Change(weight=Weight(100L,70.0))
        val original=State(book,Local()).snapshot()
        for(bad in listOf(
            original.copy(pending=listOf(item,item)),
            original.copy(pending=listOf(item.copy(weight=Weight(1L,-1.0)))),
            original.copy(draft=draft.copy(rows=draft.rows+draft.rows)),
            original.copy(preferences=Local(accent=-1)),
            original.copy(frequency=0),
            original.copy(book=book.copy(plans=book.plans+book.plans.first()))
        )) assertThrows(Exception::class.java) { bad.restored() }
    }
    @Test fun malformedFileCannotRestore() {
        assertThrows(Exception::class.java) { readBackup("{".byteInputStream()) }
        assertThrows(Exception::class.java) { Archive(book,emptyList(),null,version=200).restored() }
        assertThrows(Exception::class.java) { Archive(book.copy(plans=emptyList()),emptyList(),null).restored() }
        assertFalse(program.copy(days=listOf(plan,plan)).valid(book))
        assertFalse(program.copy(days=listOf(plan.copy(goals=emptyMap()))).valid(book))
        assertFalse(program.copy(days=listOf(plan.copy(goals=mapOf("Unknown" to 2)))).valid(book))
    }
    @Test fun oldCloudSnapshotPreservesNewPreferences() {
        val old=Archive(book,emptyList(),draft)
        val local=Local(accent=2,programs=listOf(program),email="old@example.org",drive=true)
        val state=old.restored(local,true)
        assertEquals(local.programs,state.local.programs)
        assertEquals(local.email,state.local.email)
        assertEquals(2,state.local.accent)
    }
}
