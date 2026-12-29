package pa.gimnasio

import java.io.File
import java.time.LocalDate
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class TrackerTest {
    private val t=1797383260000L
    private val plan=Plan("Normal","Día 1 - Torso",mapOf("Squat" to 1,"Remo" to 2))
    private val draft=Workout(plan,0,plan.goals.map { Entry(it.key,0,emptyList(),it.value) })
    private val first=Lift(50.0,10,t+10000).copy(openedAt=t)
    private val second=Lift(40.0,7,t+30000).copy(openedAt=t+18000)
    @Test fun syncButtonKeepsStatusAccessibleAndOnlyShowsActionableText() {
        val connected=Local(email="test@example.org",synced=t)
        val queued=connected.copy(pending=listOf(Change(weight=Weight(t,70.0))))
        for(ui in listOf(Ui(),Ui(english=true))) {
            val done=connected.syncIndicator(ui)
            assertFalse(done.showText)
            assertEquals(ui("Al día","Up to date"),done.status)
            val local=Local().syncIndicator(ui)
            assertFalse(local.showText)
            assertNotEquals(done.icon,local.icon)
            val syncing=connected.copy(status="Sincronizando con Google").syncIndicator(ui)
            assertFalse(syncing.showText)
            assertNotEquals(done.icon,syncing.icon)
            val retry=connected.copy(status="Sheets sin acceso (403).").syncIndicator(ui)
            assertTrue(retry.showText)
            assertEquals(ui("Revisar","Review"),retry.status)
            assertTrue(queued.syncIndicator(ui).showText)
            assertEquals(ui("1 en cola","1 queued"),queued.copy(email="").syncIndicator(ui).status)
        }
    }
    @Test fun emptyLegacyDraftDoesNotRunClock() {
        val old=draft.copy(start=t)
        assertNull(old.first)
        val active=old.edit("Squat",0,first)
        assertEquals(t,active.first)
        assertNull(active.edit("Squat",0,null).first)
        assertEquals(t,active.complete().start)
    }
    @Test fun timelineSurvivesEditsAndPulls() {
        val workout=draft.edit("Squat",0,first).edit("Remo",0,second)
            .edit("Squat",1,Lift(42.0,6,t+40000)).edit("Remo",0,Lift(30.0,9,t+55000))
        val w=workout.complete()
        assertEquals(t,w.start)
        assertEquals(2f/3f,w.progress,0.001f)
        val log=SessionLog(t,plan.title,w.rows.events())
        val imported=w.rows.map { r->r.copy(sets=r.sets.map { it.copy(openedAt=0) }) }
        val session=sessions(imported,mapOf(t to log)).values.single().single()
        assertEquals(40L,session.duration)
        assertEquals(Interval("Squat",8,true),session.interval("Remo",0))
        assertEquals(Interval("Remo",10,false),session.interval("Squat",1))
        assertEquals(t+30000,w.rows.last().sets.single().at)
        assertEquals(0,workout.clear().count)
        assertNull(workout.clear().first)
        assertEquals(1f,workout.without("Remo").progress,0f)
        assertEquals(0f,workout.without("Remo").without("Squat").progress,0f)
        assertEquals(2,plan.goals.size)
    }
    @Test fun distinguishWorkoutsAndMissingTimes() {
        val entries=listOf(Entry("Squat",t,listOf(first)),Entry("Squat",t+50000,listOf(Lift(10.0,2,0))))
        val day=sessions(entries,emptyMap()).values.single()
        assertEquals(2,day.size)
        assertNull(day.first().duration)
        assertEquals(10L,day.last().duration)
        assertNull(day.last().interval("Squat",0))
    }
    @Test fun languageDatesAndKeys() {
        val b=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
        assertEquals(b.catalog.keys,exerciseNames.keys)
        val groups=setOf("Hombros","Pecho","Espalda","Brazos","Piernas","Pantorrillas","Abdomen","Antebrazos")
        assertTrue(b.catalog.values.all { it.weeklyGroup() in groups && it.group in it.muscles })
        assertTrue(b.plans.none { "Día" in it.title })
        val es=Ui()
        val en=Ui(true,true)
        assertTrue(es.matches("Squat","Sentadilla"))
        assertEquals("Squat",es.name("Squat"))
        assertTrue(en.matches("Curl de bíceps","biceps"))
        val keys=listOf("Squat","Peso muerto","Aductores")
        assertEquals("Aductores",es.ordered(keys,true) { it }.first())
        assertTrue(en.matches(keys[1],"Deadlift"))
        assertEquals("Peso muerto",en.name(keys[1]))
        for(ui in listOf(es,en)) {
            assertEquals(listOf("Lat pulldown","Pec Fly","Squat"),ui.ordered(listOf("Squat","Pec Fly","Lat pulldown"),true) { it })
            assertEquals("Pec Fly",ui.name("Pec Fly"))
        }
        assertEquals("Adductors",en.name("Aductores"))
        assertEquals("110,3 kg",es.load(Lift(110.3,12,t)))
        assertEquals("12 reps",es.reps(Lift(110.3,12,t)))
        assertEquals(keys,en.ordered(keys,false) { it })
        assertEquals("15/12/2026",es.date(LocalDate.of(2026,12,15)))
        assertEquals("12/15/2026",en.date(LocalDate.of(2026,12,15)))
        assertEquals("50.0",en.kg(50.0))
        assertTrue(codec.decodeFromString<Local>("{}").alpha)
    }
    @Test fun offlineRestartAndDrive() {
        val active=draft.edit("Squat",0,first)
        val restored=codec.decodeFromString<Local>(codec.encodeToString(Local(draft=active)))
        assertEquals(active,restored.draft)
        val change=Change(session=active.complete())
        val local=restored.copy(draft=null,pending=listOf(change))
        val b=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)
        val state=State(b,local)
        assertEquals("Squat",state.history.single().name)
        val archive=Archive(b,local.pending,null,mapOf(t to SessionLog(t,"Torso",active.rows.events())))
        assertEquals(archive,codec.decodeFromString<Archive>(codec.encodeToString(archive)))
        assertEquals("Squat",blocks(change).single().getValue(0).first())
    }
}
