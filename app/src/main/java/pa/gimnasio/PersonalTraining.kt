package pa.gimnasio

internal fun exerciseKey(name:String)=artKey(name)
internal fun Exercise.validPersonal()=exerciseKey(name).isNotEmpty() && name==name.trim() && name.length<=80 &&
    name.none(Char::isISOControl) && group.isNotBlank() && group.length<=80 &&
    low in 1..999 && high in low..999 && step in 0.0..2000.0 && rest in 0..3600 &&
    muscles[group]==1.0 && muscles.values.all { it in 0.0..1.0 } && maxSets in 1..8

// Stable names link notes, illustrations, plans and performed sets. The remote
// catalog stays unchanged, even when the user edits targets or instructions.
internal fun State.saveExercise(ex:Exercise,note:String,create:Boolean):State {
    require(note.length<=180)
    val key=ex.name
    val custom=key !in book.catalog
    if(create) require(catalog.keys.none { exerciseKey(it)==exerciseKey(key) })
    else require(key in catalog)
    if(custom) require(ex.validPersonal()) else require(ex==book.catalog[key])
    return copy(local=local.copy(
        customExercises=if(custom) local.customExercises+(key to ex) else local.customExercises,
        exerciseNotes=if(note.isBlank()) local.exerciseNotes-key else local.exerciseNotes+(key to note.trim())))
}

// Keep the same session key and full timing log for mixed sessions. Only the
// spreadsheet projection is sent to the existing row/receipt protocol.
internal fun State.finishWorkout():State {
    val draft=local.draft?.takeIf { it.count>0 } ?: return this
    val days=plans().filter { it.routine==draft.plan.routine }
    val index=days.indexOfFirst { it.key()==draft.plan.key() }
    val w=draft.forHistory(days.getOrNull(index))
    val log=SessionLog(w.start,w.plan.title,w.rows.events(),w.plan.takeIf { it.day.isNotBlank() })
    val next=if(w.plan.day.isBlank()) local.selectedPlan
        else if(index>=0 && local.selectedPlan.isNotBlank()) days[(index+1)%days.size].key() else ""
    val (privateRows,shared)=w.rows.partition { it.name in local.customExercises }
    val projection=w.copy(rows=shared,plan=w.plan.copy(goals=w.plan.goals-local.customExercises.keys))
    return copy(logs=logs+(w.start to log),local=local.copy(draft=null,selectedPlan=next,
        personalRows=if(privateRows.isEmpty()) local.personalRows else local.personalRows+privateRows,
        pending=if(shared.isEmpty()) local.pending else local.pending+Change(session=projection)))
}

internal fun State.visibleHistory():List<Entry> {
    val shared=book.history.withSessionChanges(local.pending)
    if(local.personalRows.isEmpty()) return shared
    return (shared+local.personalRows).sortedBy { it.start }
}
