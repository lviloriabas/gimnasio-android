package pa.gimnasio

import kotlinx.serialization.Serializable
import java.io.InputStream

@Serializable data class Program(val name:String="",val days:List<Plan> = emptyList())
fun Plan.key()=routine+"\n"+day
fun Local.routineName(key:String,ui:Ui)=names[key] ?: ui.name(key)
fun State.plans()=book.plans+local.programs.flatMap { it.days }
fun State.currentPlan():Plan = local.draft?.plan ?: plans().find { it.key()==local.selectedPlan } ?: visible.nextPlan()
fun Program.valid(book:Book):Boolean = name.isNotBlank() && days.isNotEmpty() &&
    days.distinctBy { it.day.trim().lowercase() }.size==days.size && days.all { day ->
        day.routine==name && day.day.isNotBlank() && day.goals.isNotEmpty() &&
            day.goals.all { (k,n)-> k in book.catalog && n in 1..8 }
    }

fun State.snapshot()=Archive(book,local.pending,local.draft,logs,local.frequency,
    local.copy(pending=emptyList(),draft=null,email="",drive=false,health=false,
        status="",backed=0,synced=0,backupDue=false),now())

fun Archive.checked():Archive {
    require(version==1 && book.plans.isNotEmpty() && book.catalog.isNotEmpty())
    require(book.id.isBlank() || book.id.matches(Regex("[A-Za-z0-9_-]{20,120}")))
    require(book.catalog.all { (key,ex)->key==ex.name && key.isNotBlank() && ex.maxSets in 1..8 })
    require(book.plans.all { it.goals.isNotEmpty() && it.goals.all { (k,n)->k in book.catalog && n in 1..8 } })
    require(book.history.all { it.name.isNotBlank() && it.sets.all { lift->lift.kg.isFinite() && lift.reps.isFinite() } })
    require(book.weights.all { it.kg.isFinite() && it.kg>0 })
    require(book.history.all { it.sets.size in 1..8 && (it.cells.isEmpty() || it.cells.size==16) })
    require(frequency==null || frequency in 1..DAILY)
    require(book.plans.distinctBy { it.key() }.size==book.plans.size)
    require(pending.flatMap { it.parts() }.map { it.id }.let { it.size==it.toSet().size })
    require(pending.distinctBy { it.id }.size==pending.size)
    pending.forEach { change ->
        require(change.id.matches(Regex("[a-zA-Z0-9_-]{1,120}")))
        change.weight?.let { require(it.at>0 && it.kg in 1.0..600.0) }
        change.revision?.let { require(it.valid()) }
        change.session?.let { w ->
            require(w.start>0 && w.rows.all { it.name.isNotBlank() && it.target in 1..8 })
            require(w.rows.distinctBy { it.name }.size==w.rows.size)
        }
        val correction=change.correction
        if(correction!=null) require(correction.valid()) else change.parts().forEach { blocks(it) }
    }
    book.weights.withWeightChanges(pending)
    book.history.withSessionChanges(pending)
    val custom=preferences?.customExercises.orEmpty()
    require(custom.all { (key,ex) -> key==ex.name && ex.validPersonal() && key !in book.catalog })
    require(custom.keys.distinctBy(::exerciseKey).size==custom.size)
    val combined=book.copy(catalog=book.catalog+custom)
    draft?.let { w ->
        require(w.rows.distinctBy { it.name }.size==w.rows.size)
        require(w.pendingSet?.validFor(w)!=false)
        require(w.paused.all { (key,set) -> key==set.exercise && key!=w.pendingSet?.exercise && set.validFor(w) })
        require(w.repeatFrom==null || w.repeatFrom>0)
        require(w.restEdit==null || w.restEdit.valid())
        require(w.rows.all { it.name in combined.catalog && it.sets.size<=8 && it.target in 1..8 && it.sets.all { lift->lift.kg in 0.0..2000.0 && lift.reps in 1.0..999.0 && lift.reps%1==0.0 } })
    }
    preferences?.let { p ->
        require(p.reminders.valid())
        require(p.muscleProfiles.all { (name,profile) -> name.isNotBlank() && profile.valid() })
        require(p.rules.all { (key,rule) -> key.isNotBlank() && rule.valid() })
        require(p.goals.all { (key,values) -> key.isNotBlank() && values.all { (m,v) -> m.validGoal(v) } })
        require(p.trainingOrders.all { (key,order) ->
            key.isNotBlank() && order.all(String::isNotBlank) && order.distinct().size==order.size
        })
        require(p.exerciseNotes.all { (name,note) -> name.isNotBlank() && note.length<=EXERCISE_NOTE_LIMIT })
        require(p.personalRows.all { r -> r.name in custom && r.start>0 && r.target in 1..8 &&
            r.sets.size in 1..8 && (r.cells.isEmpty() || r.cells.size==16) &&
            r.sets.all { it.kg in 0.0..2000.0 && it.reps in 1.0..999.0 && it.reps%1==0.0 } &&
            SessionRevision(listOf(r),listOf(r)).valid() })
        require(p.personalRows.distinctBy { it.start to it.name }.size==p.personalRows.size)
        require(p.exerciseArt.all { (name,id) -> name.isNotBlank() && (id==NO_ART || id.matches(Regex("[a-z0-9][a-z0-9-]{0,99}"))) })
        require(p.manualVisits.all { java.time.LocalDate.ofEpochDay(it).year in 1..9999 })
        require(p.accent in 0..5 && p.healthQueue.all { it.at>0 && it.kg in 1.0..600.0 })
        require(p.healthOwned.all { (key,weight) -> weight.at>0 && weight.kg in 1.0..600.0 && date(weight.at).toEpochDay()==key })
        require(p.healthDeletes.all { it in p.healthOwned })
        require(p.trash.all { it.valid() } && p.trash.distinctBy { it.id }.size==p.trash.size)
        require(p.theme in 0..2 && p.frequency in 1..DAILY && p.programs.all { it.valid(combined) })
        require(p.programs.distinctBy { it.name.lowercase() }.size==p.programs.size && p.programs.none { x->book.plans.any { it.routine==x.name } })
    }
    return this
}

fun Archive.restored(previous:Local=Local(),connected:Boolean=false):State {
    checked()
    val prefs=preferences ?: previous.copy(trash=emptyList(),rules=emptyMap(),goals=emptyMap(),trainingOrders=emptyMap(),customExercises=emptyMap(),exerciseNotes=emptyMap(),personalRows=emptyList(),muscleProfiles=emptyMap())
    return State(book,prefs.copy(
        pending=pending,draft=draft,frequency=frequency?.takeIf { it in 1..DAILY } ?: previous.frequency,
        email=if(connected) previous.email else "",drive=connected && previous.drive,
        health=false,healthOwned=emptyMap(),healthDeletes=emptySet(),healthSent=0,healthIssue="",
        trash=prefs.trash.map { it.copy(healthWeight=null) },
        backupDue=false,status="",backed=0,synced=0),logs)
}

// Limit untrusted input before decoding. Never import connected accounts or permissions.
fun readBackup(input:InputStream):Archive {
    val bytes=java.io.ByteArrayOutputStream()
    val chunk=ByteArray(16384)
    while(true) {
        val n=input.read(chunk)
        if(n<0) break
        require(bytes.size()+n<=32*1024*1024)
        bytes.write(chunk,0,n)
    }
    val text=bytes.toByteArray().decodeToString(throwOnInvalidSequence=true).removePrefix("\uFEFF")
    require(text.trimStart().startsWith("{"))
    return codec.decodeFromString<Archive>(text).checked()
}
