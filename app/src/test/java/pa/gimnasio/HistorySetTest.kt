package pa.gimnasio

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class HistorySetTest {
    private val start=1797383260000L
    private val plan=Plan("Torso/Pierna","Día 3 - Torso B (espalda y hombros)",mapOf("Lat pulldown" to 2))
    private val template by lazy {
        codec.parseToJsonElement(java.io.File("src/main/assets/plan.json").readText()).jsonObject
    }
    private fun row(name:String)=Entry(name,start,listOf(Lift(50.0,8,start+5000)))
    private fun snapshot(w:Workout)=blocks(Change(session=w)).first().getValue(36)[16].toString()

    private fun imported(vararg entries:Pair<String,String>):Book {
        val a=buildJsonArray {
            entries.forEach { (exercise,_) -> addJsonArray { add(exercise);add(serial(start));add("");add(50);add(8) } }
        }
        val b=buildJsonArray {
            entries.forEach { (_,plan) -> addJsonArray { repeat(16) { add("") };add(plan) } }
        }
        return parseBook(JsonObject(template+mapOf("a" to a,"b" to b)))
    }

    @Test fun capturedNameSurvivesExtraExercisesSyncAndBackup() {
        val session=Workout(plan,start,listOf(row("Lat pulldown"),row("Curl de martillo"))).forHistory(plan)
        val book=imported("Lat pulldown" to snapshot(session),"Curl de martillo" to "")
        val state=State(book,Local())
        val copy=readBackup(codec.encodeToString(state.snapshot()).byteInputStream()).restored()
        val day=copy.workoutHistory().values.single().single()
        assertEquals("Torso B",day.title)
        assertEquals("Torso B",sessionName(day.title,day.rows,book.catalog,Ui(english=true)))
        assertEquals("Torso B",sessionName(day.title,day.rows.takeLast(1),book.catalog,Ui()))
        val legacy=JsonObject(codec.encodeToJsonElement(book).jsonObject-"sessionTitles")
        assertTrue(codec.decodeFromJsonElement<Book>(legacy).sessionTitles.isEmpty())
    }

    @Test fun muscleLabelsKeepSheetKeysAndSearchableAliases() {
        assertEquals("Glúteos",Ui().name("Glúteo"))
        assertEquals("Glúteos y femorales",Ui().name("Glúteo y femoral"))
        assertEquals("Cuádriceps y femorales","Cuádriceps y femoral".muscleLabel())
        assertEquals("Deltoides laterales",Ui().name("Deltoide lateral"))
        assertEquals("Front delts",Ui(true).name("Deltoide anterior"))
        assertEquals(setOf("Glúteo"),ExerciseSearch(listOf("Glúteo")).matches("gluteos"))
    }

    @Test fun namedDaysStayOriginalButGeneratedMuscleLabelsFollowTheInterface() {
        val book=parseBook(template)
        val rows=listOf(row("Lat pulldown"))
        val en=Ui(english=true)
        for(ui in listOf(Ui(),en)) {
            for(day in book.plans) {
                assertEquals(day.title,sessionName(day.title,rows,book.catalog,ui))
            }
            for(custom in listOf("Espalda","Pecho y espalda","Lower A","Fuerza (B)")) {
                assertEquals(custom,sessionName(custom,rows,book.catalog,ui))
            }
        }
        assertEquals("Espalda",sessionName(null,rows,book.catalog,Ui()))
        assertEquals("Back",sessionName(null,rows,book.catalog,en))
        assertEquals("Back and shoulders",en.name(plan.focus()))
    }

    @Test fun logAndPendingNamesHavePriorityOverCurrentPlan() {
        val workout=Workout(plan.copy(day="Mi sesión"),start,listOf(row("Lat pulldown")))
        val book=parseBook(template).copy(sessionTitles=mapOf(start to "Otro plan"))
        val pending=State(book,Local(pending=listOf(Change(session=workout))))
        assertEquals("Mi sesión",pending.workoutHistory().values.single().single().title)
        val log=SessionLog(start,"Sesión original",workout.rows.events())
        assertEquals("Sesión original",pending.copy(logs=mapOf(start to log)).workoutHistory().values.single().single().title)
    }

    @Test fun individuallyAddedExercisesUseMusclesEvenAfterSync() {
        val free=Workout(plan,start,listOf(row("Curl de martillo"),row("Abdominales en máquina"))).forHistory(plan)
        val book=imported(free.rows.first().name to snapshot(free))
        assertTrue(free.plan.day.isBlank())
        val metadata=codec.parseToJsonElement(snapshot(free)).jsonObject
        assertFalse("dia" in metadata || "objetivos" in metadata || "fase" in metadata)
        assertEquals("Curl de martillo",metadata.getValue("ejercicio").jsonPrimitive.content)
        assertTrue(book.sessionTitles.isEmpty())
        assertEquals("Bíceps y Abdomen",sessionName(null,free.rows+free.rows.first(),book.catalog,Ui()))
        assertEquals("Workout",sessionName(null,free.rows,emptyMap(),Ui(true)))
    }

    @Test fun importedTargetIsIndependentOfPerformedSetCount() {
        val name="Lat pulldown"
        val raw=snapshot(Workout(plan,start,listOf(row(name).copy(target=2))))
        val book=imported(name to raw)
        assertEquals(1,book.history.single().sets.size)
        assertEquals(2,book.history.single().target)
        assertEquals(plan,book.sessionPlans[start])
        assertEquals(0,imported(name to "").history.single().target)
        val legacy=JsonObject(codec.encodeToJsonElement(book).jsonObject-"sessionPlans")
        assertTrue(codec.decodeFromJsonElement<Book>(legacy).sessionPlans.isEmpty())
        val other=plan.copy(goals=mapOf(name to 3))
        val mixed=imported(name to raw,name to snapshot(Workout(other,start,listOf(row(name).copy(target=3)))))
        assertTrue(mixed.sessionPlans.isEmpty())
        assertTrue(mixed.history.all { it.target==0 })
    }

    @Test fun noGuessingOnStaleMissingOrConflictingMetadata() {
        val exercise="Lat pulldown"
        val raw=snapshot(Workout(plan,start,listOf(row(exercise))))
        assertNull(capturedTitle(raw,exercise,start+86400000))
        assertNull(capturedTitle(raw,"Squat",start))
        assertNull(capturedTitle("{",exercise,start))
        val other=snapshot(Workout(plan.copy(day="Otro"),start,listOf(row("Squat"))))
        assertTrue(imported(exercise to raw,"Squat" to other).sessionTitles.isEmpty())
        assertTrue(imported(exercise to "").sessionTitles.isEmpty())
    }

    @Test fun keepsEverySetInRecordedOrder() {
        val lifts=listOf(40.0,75.4,60.0,60.0,40.0,20.0,30.0,15.0).map { Lift(it,10,0) }
        val rows=Entry("Press",0,lifts).historySets(Ui())
        assertEquals((1..8).map { "Serie $it" },rows.map { it.label })
        assertEquals(listOf("40,0 kg","75,4 kg","60,0 kg","60,0 kg","40,0 kg","20,0 kg","30,0 kg","15,0 kg"),rows.map { it.load })
        assertTrue(rows.all { it.reps=="10 reps" && it.time==null })
    }
    @Test fun sparseSheetAndMissingLoad() {
        val entry=Entry("Press",0,listOf(Lift(0.0,1.0,0,"C",true),Lift(0.0,12,777)),
            cells=listOf(null,1.0,null,null,0.0,12.0))
        val rows=entry.historySets(Ui(true))
        assertEquals(HistorySet("Set 1 (warm-up)","Unweighted","1 rep",null),rows.first())
        assertEquals(HistorySet("Set 3","0.0 kg","12 reps",clock(777)),rows.last())
    }
    @Test fun onlyShowRecordedIntervalsAndPreserveMissingPositions() {
        val row=Entry("Press",1000,listOf(1000L,61000L,91000L,121000L).map { Lift(50.0,8,it) })
        val session=HistorySession(1000,null,listOf(row),listOf(row).events())
        val gaps=session.withinExerciseIntervals(row)
        assertEquals(listOf(60L,30L,30L),gaps)
        assertEquals(listOf("01:00 min","00:30 min","00:30 min"),gaps.map { intervalTime(requireNotNull(it)) })
        assertTrue(session.copy(events=emptyList()).withinExerciseIntervals(row).isEmpty())
        val other=SetEvent("Curl",0,0,80000)
        val mixed=session.copy(events=(session.events+other).sortedBy { it.saved })
        assertEquals(listOf(60L,null,30L),mixed.withinExerciseIntervals(row))
        assertEquals("Curl",mixed.interval(row.name,2)?.previous)
    }
    @Test fun durationSeparatorsKeepMinutesAndSecondsDistinctFromClockTime() {
        assertEquals("00:00 min",intervalTime(0))
        assertEquals("02:15 min",intervalTime(135))
        assertEquals("59:59 min",intervalTime(3599))
        assertEquals("60:00 min",intervalTime(3600))
        assertEquals("62:15 min",intervalTime(3735))
        val late=java.time.LocalDate.of(2026,12,31).atMidnight()+86340000
        val row=Entry("Press",late,listOf(Lift(50.0,8,late),Lift(55.0,6,late+135000)))
        assertEquals(listOf("23:59","00:01"),row.historySets(Ui()).map { it.time })
        assertEquals(listOf(135L),HistorySession(late,null,listOf(row),listOf(row).events()).withinExerciseIntervals(row))
    }
    @Test fun noSeparatorBridgesAnUntimedOrOutOfOrderSet() {
        val row=Entry("Press",1000,listOf(1000L,0L,91000L,121000L).map { Lift(50.0,8,it) })
        val session=HistorySession(1000,null,listOf(row),listOf(row).events())
        assertEquals(listOf(null,null,30L),session.withinExerciseIntervals(row))
        val unordered=row.copy(sets=row.sets.reversed())
        val reversed=HistorySession(1000,null,listOf(unordered),listOf(unordered).events())
        assertTrue(reversed.withinExerciseIntervals(unordered).isEmpty())
        assertTrue(session.withinExerciseIntervals(row.copy(sets=row.sets.take(1))).isEmpty())
    }
}
