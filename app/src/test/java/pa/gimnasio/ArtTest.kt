package pa.gimnasio

import java.io.File
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.*
import org.junit.Test

class ArtTest {
    private val dir=File("src/main/assets/exercise-art")
    private val library=ArtLibrary(File(dir,"index.txt").readLines())
    private val book=parseBook(codec.parseToJsonElement(File("src/main/assets/plan.json").readText()).jsonObject)

    // AGP compiles Kotlin tests against Android stubs. The host JVM provides
    // ImageIO at test time, so use the JDK decoder without linking it to the APK.
    private fun checkPng(file:File) {
        val image=Class.forName("javax.imageio.ImageIO").getMethod("read",File::class.java).invoke(null,file)
        val width=image.javaClass.getMethod("getWidth").invoke(image) as Int
        val height=image.javaClass.getMethod("getHeight").invoke(image) as Int
        assertTrue(file.name,width in 1..256 && height in 1..256)
        val int=Int::class.javaPrimitiveType
        val pixels=image.javaClass.getMethod("getRGB",int,int,int,int,IntArray::class.java,int,int)
            .invoke(image,0,0,width,height,null,0,width) as IntArray
        assertTrue(file.name,pixels.count { (it ushr 24)>127 }>30 && pixels.count { (it ushr 24)==0 }>100)
    }

    @Test fun defaultsCoverCatalogueAndUseOnlyBoundedTransparentAssets() {
        val ids=library.items.map { it.id }
        assertEquals(ids.size,ids.distinct().size)
        assertTrue(ids.all { it.matches(Regex("[a-z0-9-]+")) })
        assertEquals(ids.toSet(),dir.listFiles()!!.filter { it.extension=="png" }.map { it.nameWithoutExtension }.toSet())
        book.catalog.keys.forEach { assertNotNull(it,library.defaultFor(it)) }
        var bytes=0L
        for(id in ids) {
            val file=File(dir,"$id.png")
            bytes+=file.length()
            checkPng(file)
        }
        assertTrue("Bundled art exceeds 1 MiB",bytes<=1024*1024)
    }
    @Test fun bilingualMatchingSuggestsVariantsAndRespectsExplicitChoices() {
        assertEquals("hammer-curl",library.defaultFor("  curl DE MARTILLO ")?.id)
        assertEquals("incline-dumbbell-press",library.defaultFor("Press de banca inclinado con mancuernas")?.id)
        assertEquals("machine-bicep-curl",library.defaultFor("Curl de biceps (maquina)")?.id)
        assertNull(library.defaultFor("Movimiento nuevo"))
        val targets=library.rank("Peso muerto rumano",null)
        assertEquals("romanian-deadlift",targets.first().id)
        assertTrue(targets.take(3).any { it.id=="dumbbell-romanian-deadlift" })
        assertEquals("dumbbell-romanian-deadlift",library.search(targets,"rumano mancuerna").first().id)
        assertEquals("dumbbell-romanian-deadlift",library.search(targets,"dumbbell romanian").first().id)
        val override=library.resolve("Peso muerto","sumo-deadlift")
        assertEquals("sumo-deadlift",library.rank("Peso muerto",override).first().id)
        assertNull(library.resolve("Peso muerto",NO_ART))
        assertEquals("deadlift",library.resolve("Peso muerto","unknown-future-id")?.id)
        assertNull(library.resolve("Test","../../not-art"))
    }
    @Test fun respectEquipmentAndSpanishOrEnglishNames() {
        val defaults=mapOf(
            "Abdominales en máquina" to "machine-abdominal-crunch",
            "Abdominales en polea" to "cable-crunch",
            "Remo en máquina (discos, dos manos)" to "plate-loaded-row",
            "Remo en máquina" to "machine-row",
            "Press de hombro en máquina (discos)" to "plate-loaded-shoulder-press",
            "Prensa de hombros máquina" to "machine-shoulder-press",
            "Preacher curl (agarre prono, sin discos)" to "unloaded-preacher-curl",
            "Prensa de cuádriceps (máquina de poleas)" to "horizontal-leg-press"
        )
        for((name,id) in defaults) {
            assertEquals(name,id,library.defaultFor(name)?.id)
            val english=if(name=="Abdominales en polea") "Cable crunch" else exerciseNames.getValue(name)
            assertEquals(english,id,library.defaultFor(english)?.id)
        }
        for(name in listOf("Remo con discos","plate loaded row","Remo de dos manos con discos")) {
            assertEquals(name,"plate-loaded-row",library.rank(name,null).first().id)
        }
        for(name in listOf("Press de hombros con discos","Shoulder press plate loaded","Press hombro discos")) {
            assertEquals(name,"plate-loaded-shoulder-press",library.rank(name,null).first().id)
        }
        val catalogue=ExerciseSearch(book.catalog.keys,library)
        assertEquals(setOf("Remo en máquina (discos, dos manos)"),catalogue.matches("plate loaded row"))
        assertEquals(catalogue.matches("plate loaded row"),catalogue.matches("remo con discos"))
        assertTrue("Press de hombro en máquina (discos)" in catalogue.matches("plate loaded"))
        val rows=library.rank("Remo en máquina (discos, dos manos)",null)
        assertTrue(rows.take(5).all { "row" in it.terms })
        val presses=library.rank("Press de hombro en máquina (discos)",null)
        assertTrue(presses.take(4).all { "press" in it.terms })
        assertTrue(library.search(library.items,"máquina abdominal").any { it.id=="machine-abdominal-crunch" })
        assertTrue(library.search(library.items,"plate loaded row").any { it.id=="plate-loaded-row" })
    }

    @Test fun chosenPicturesStayOutOfTheSheetAndSurviveBackupAndRestore() {
        val choices=mapOf("squat" to NO_ART,"peso muerto rumano" to "dumbbell-romanian-deadlift")
        val state=State(book,Local(exerciseArt=choices))
        val restored=readBackup(codec.encodeToString(state.snapshot()).byteInputStream()).restored()
        assertEquals(choices,restored.local.exerciseArt)
        assertEquals(book,restored.book)
        assertTrue(restored.local.pending.isEmpty())
        assertEquals(choices,DatabaseCopy(state,null,1).archive().restored().local.exerciseArt)
        assertEquals(emptyMap<String,String>(),codec.decodeFromString<Local>("{}").exerciseArt)
        assertThrows(IllegalArgumentException::class.java) {
            State(book,Local(exerciseArt=mapOf("squat" to "../invalid"))).snapshot().checked()
        }
    }
    @Test fun durationOnlyWhenChangingExerciseIncludingSupersets() {
        val a=Entry("Preacher curl (agarre supino)",1,listOf(Lift(12.0,10,1000),Lift(12.0,10,40000)))
        val b=Entry("Press",1,listOf(Lift(10.0,6.0,20000,openedAt=12000),Lift(12.0,5,27000)))
        val session=HistorySession(1,null,listOf(a,b),listOf(a,b).events())
        val changes=session.changesOfExercise()
        assertEquals(listOf(b.name,a.name),changes.map { it.first.exercise })
        assertEquals(listOf(true,false),changes.map { it.second.untilOpen })
        assertEquals(listOf(11L,13L),changes.map { it.second.seconds })
        assertTrue(session.copy(events=emptyList()).changesOfExercise().isEmpty())
        assertNull(session.switchTime(a,0))
        assertEquals("00:11",session.switchTime(b,0))
        assertNull(session.switchTime(b,1))
        assertEquals("00:13",session.switchTime(a,1))
        assertNull(session.copy(events=emptyList()).switchTime(a,1))
    }
    @Test fun indexedSearchProducesTheSameMatchesAsTheOriginalNames() {
        val keys=book.catalog.keys+book.catalog.values.map { it.group }
        val index=ExerciseSearch(keys)
        for(query in listOf("","bíceps","biceps","chest","predicador"," curl ","prono","lateral","press","xyz")) {
            assertEquals(keys.filter { Ui().matches(it,query) }.toSet(),index.matches(query))
        }
    }
}
