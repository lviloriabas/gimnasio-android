package pa.gimnasio

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.util.UUID

internal const val SESSION_CHANGED="La sesión cambió. Revisa el historial antes de volver a intentarlo."
internal const val SESSION_CONFLICT="La sesión cambió en la hoja. La corrección sigue pendiente."
internal const val DATE_TAKEN="Ya hay una sesión a esa hora."
internal const val FUTURE_DATE="La hora registrada quedaría en el futuro. Elige una fecha anterior."
internal const val WEIGHT_TAKEN="Ya hay otro pesaje en esa fecha."
internal const val UNDO_MS=10000L

internal fun LocalDate.atMidnight()=atStartOfDay(zone).toInstant().toEpochMilli()
internal fun List<Entry>.onDay(day:LocalDate):List<Entry> {
    val delta=day.atMidnight()-first().day.atMidnight()
    if(delta==0L) return this
    fun shift(ms:Long)=if(ms>0) ms+delta else ms
    return map { row -> row.copy(start=shift(row.start),sets=row.sets.map {
        it.copy(at=shift(it.at),openedAt=shift(it.openedAt))
    }) }
}

// Old rows may have empty slots or unused suggested loads. Never compact those columns.
internal fun Entry.rawValues():List<Double?> = cells.ifEmpty {
    (0..7).flatMap { i ->
        val lift=sets.getOrNull(i)
        listOf(lift?.takeUnless { it.missingKg }?.kg,lift?.reps)
    }
}
internal fun Entry.addSlot():Int? {
    val values=rawValues()
    val last=slotNumbers().last()
    val free=(1..8).filter { values[2*it-1]==null && values[2*it-2]==null }
    return free.firstOrNull { it>last } ?: free.firstOrNull()
}

internal fun Entry.correctSet(slot:Int,kg:Double?,reps:Int?=null):Entry {
    require(slot in 1..8)
    val values=rawValues().toMutableList()
    val slots=slotNumbers().zip(sets).toMap().toSortedMap()
    val previous=slots[slot]
    if(kg==null) {
        require(previous!=null && slots.size>1)
        slots.remove(slot)
    } else {
        require(kg in 0.0..2000.0 && reps!=null && reps in 1..999)
        require(previous!=null || slot==addSlot())
        // A change to reps must not round an imported load or turn a blank into a zero.
        slots[slot]=when {
            previous==null -> Lift(kg,reps,0L)
            previous.kg==kg || previous.kg.fmt().toDouble()==kg -> previous.copy(reps=reps.toDouble())
            else -> previous.copy(kg=kg,reps=reps.toDouble(),missingKg=false)
        }
    }
    values[2*slot-2]=slots[slot]?.takeUnless { it.missingKg }?.kg
    values[2*slot-1]=if(kg==null) null else reps?.toDouble()
    return copy(sets=slots.values.toList(),cells=values)
}

internal fun Entry.sameData(row:Entry)=name==row.name && start==row.start && rawValues()==row.rawValues() &&
    slotNumbers()==row.slotNumbers() && sets.size==row.sets.size && sets.indices.all { i ->
        sets[i].copy(openedAt=0,timing=Timing.RECORDED)==row.sets[i].copy(openedAt=0,timing=Timing.RECORDED)
    }
internal fun List<Entry>.sameSession(rows:List<Entry>)=size==rows.size && indices.all { get(it).sameData(rows[it]) }

@Serializable data class SessionRevision(val before:List<Entry>,val after:List<Entry>) {
    val from get()=before.first().start
    val to get()=after.first().start
    val removesSets get()=before.indices.any { i -> !after[i].slotNumbers().containsAll(before[i].slotNumbers()) }

    fun valid():Boolean {
        if(before.isEmpty() || before.size!=after.size || from<=0 || to<=0) return false
        if(to-from!=date(to).atMidnight()-date(from).atMidnight()) return false
        return before.indices.all { i ->
            val old=before[i]
            val new=after[i]
            val unused=(1..8)-old.slotNumbers().toSet()-new.slotNumbers().toSet()
            old.name.isNotBlank() && old.name==new.name && old.start==from && new.start==to &&
                old.rawValues().size==16 && new.rawValues().size==16 && unused.all { slot ->
                    val n=2*slot-2
                    old.rawValues()[n]==new.rawValues()[n] && old.rawValues()[n+1]==new.rawValues()[n+1]
                } &&
                listOf(old,new).all { row ->
                    row.sets.size in 1..8 && row.rawValues().size==16 && row.sets.withIndex().all { (j,lift) ->
                        val n=row.slotNumbers()[j]-1
                        lift.kg.isFinite() && lift.reps>0 && lift.reps.isFinite() && lift.at>=0 &&
                            row.rawValues()[n*2]==lift.kg.takeUnless { lift.missingKg } && row.rawValues()[n*2+1]==lift.reps
                    }
                } && new.sets.withIndex().all { (j,lift) ->
                    val prior=old.sets.getOrNull(old.slotNumbers().indexOf(new.slotNumbers()[j]))
                    val unchanged=prior!=null && lift.kg==prior.kg && lift.reps==prior.reps && lift.missingKg==prior.missingKg
                    val expected=prior?.at?.let { if(it>0) it+(to-from) else 0L }
                    (expected==null || lift.type==prior.type && (lift.at==expected ||
                            lift.timing==Timing.MANUAL && lift.at>=to && lift.openedAt in 0..lift.at)) &&
                        (unchanged || lift.kg in 0.0..2000.0 && lift.reps in 1.0..999.0 && lift.reps%1==0.0)
                }
        }
    }
}

internal fun List<Entry>.withSessionChanges(changes:List<Change>):List<Entry> {
    if(changes.none { it.session!=null || it.correction!=null }) return this
    val result=toMutableList()
    for(change in changes) {
        change.session?.let { result.addAll(it.rows) }
        val edit=change.correction ?: continue
        val positions=result.indices.filter { result[it].start==edit.from }
        guard(positions.map { result[it] }.sameSession(edit.before),SESSION_CHANGED)
        guard(edit.from==edit.to || result.none { it.start==edit.to },DATE_TAKEN)
        positions.forEachIndexed { i,pos -> result[pos]=edit.after[i] }
    }
    return result.sortedBy { it.start }
}

internal fun State.correctSession(edit:SessionRevision,at:Long=now(),recovery:SessionLog?=null):State {
    guard(edit.valid() && history.filter { it.start==edit.from }.sameSession(edit.before),SESSION_CHANGED)
    if(edit.before.sameSession(edit.after)) return this
    val aligned=edit.before.onDay(date(edit.to))
    edit.after.forEachIndexed { i,row ->
        row.sets.forEachIndexed { j,lift ->
            val old=aligned[i].sets.getOrNull(aligned[i].slotNumbers().indexOf(row.slotNumbers()[j]))
            if(lift.at!=(old?.at ?: 0L)) guard(lift.at<=at,FUTURE_DATE)
        }
    }
    if(edit.to!=edit.from) {
        guard(history.none { it.start==edit.to },DATE_TAKEN)
        guard(edit.to<=at && edit.after.all { row -> row.sets.all { it.at<=at } },FUTURE_DATE)
    }
    val log=logs[edit.from]
    val title=log?.plan ?: book.sessionTitles[edit.from] ?: local.pending.lastOrNull { it.session?.start==edit.from }?.session?.plan?.title.orEmpty()
    val events=edit.after.events().map { event ->
        val original=log?.events?.find { it.exercise==event.exercise && it.saved==event.saved-(edit.to-edit.from) }
        if(original!=null && original.opened>0 && event.opened==0L)
            event.copy(opened=original.opened+edit.to-edit.from,timing=original.timing) else event
    }
    val prescription=log?.prescription ?: book.sessionPlans[edit.from] ?:
        local.pending.lastOrNull { it.session?.start==edit.from }?.session?.plan
    val saved=recovery ?: SessionLog(edit.to,title,events,prescription)
    val trash=if(edit.removesSets && recovery==null) listOf(DeletedRecord(removedAt=at,session=edit,
        log=log ?: SessionLog(edit.from,title,edit.before.events(),prescription)))+local.trash else local.trash
    val (owned,shared)=edit.after.partition { it.name in local.customExercises }
    val before=edit.before.filterNot { it.name in local.customExercises }
    val personal=if(owned.isEmpty()) local.personalRows else local.personalRows.filterNot { it.start==edit.from }+owned
    val changes=if(before.sameSession(shared)) local.pending else local.queueCorrection(SessionRevision(before,shared))
    return copy(logs=logs-edit.from+(edit.to to saved),
        local=local.copy(trash=trash,pending=changes,personalRows=personal))
}

private fun Local.queueCorrection(edit:SessionRevision):List<Change> {
    // Compose consecutive unsent corrections. An Undo before the first upload
    // should not submit a delete followed by an insert.
    val changes=pending.toMutableList()
    val pos=changes.indexOfLast { it.correction!=null || it.session!=null }
    val previous=changes.getOrNull(pos)?.takeUnless { it.attempted }?.correction
    if(previous!=null && previous.after.sameSession(edit.before)) {
        val combined=SessionRevision(previous.before,edit.after)
        if(previous.before.sameSession(edit.after)) changes.removeAt(pos)
        else if(combined.valid()) changes[pos]=Change(correction=combined)
        else changes.add(Change(correction=edit))
    } else changes.add(Change(correction=edit))
    return changes
}

@Serializable data class DeletedRecord(
    val id:String=UUID.randomUUID().toString(),val removedAt:Long,
    val weight:Weight?=null,val remaining:List<Double> = emptyList(),
    val healthWeight:Weight?=null,val session:SessionRevision?=null,val log:SessionLog?=null
) {
    val day get()=date(weight?.at ?: requireNotNull(session).from)
    fun valid()=removedAt>0 && id.isNotBlank() && when {
        weight!=null -> session==null && weight.at>0 && weight.kg in 1.0..600.0 &&
            remaining.size<999 && remaining.all { it.isFinite() && it>0 } &&
            (healthWeight==null || date(healthWeight.at)==day && healthWeight.kg==weight.kg)
        else -> session!=null && session.valid() && log?.start==session.from
    }
}

internal fun State.removeWeight(selection:WeightRevision,at:Long=now()):State {
    val next=reviseWeight(selection.copy(replacement=null))
    if(next===this) return this
    val day=selection.day
    val w=Weight(selection.at,selection.before[selection.index])
    val owned=(local.healthQueue.find { date(it.at)==day } ?: local.healthOwned[day.toEpochDay()])
        ?.takeIf { local.health && selection.before.size==1 && it.kg==w.kg }
    val record=DeletedRecord(removedAt=at,weight=w,remaining=selection.before.filterIndexed { i,_ -> i!=selection.index },healthWeight=owned)
    return next.copy(local=next.local.copy(trash=listOf(record)+local.trash))
}

internal fun State.restoreRecord(id:String,at:Long=now()):State {
    val item=local.trash.singleOrNull { it.id==id } ?: return this
    val w=item.weight
    val updated=if(w!=null) {
        val existing=weights.filter { date(it.at)==item.day }.map { it.kg }
        guard(existing==item.remaining,WEIGHT_TAKEN)
        val changes=local.pending.toMutableList()
        val i=changes.indexOfLast { it.weightDay==item.day }
        val remove=changes.getOrNull(i)?.takeUnless { it.attempted }?.revision
        if(remove!=null && remove.replacement==null &&
            remove.before.filterIndexed { j,_ -> j!=remove.index }==existing) {
            if(remove.before[remove.index]==w.kg) changes.removeAt(i)
            else changes[i]=Change(revision=remove.copy(replacement=w.kg))
        } else changes.add(Change(weight=w,beside=existing))
        val l=local.copy(pending=changes)
        val source=item.healthWeight
        val key=item.day.toEpochDay()
        copy(local=when {
            !l.health || source==null -> l
            l.healthOwned[key]==source && key in l.healthDeletes && at-item.removedAt in 0 until UNDO_MS -> l.copy(healthDeletes=l.healthDeletes-key)
            else -> l.queueHealthWeight(source)
        })
    } else {
        val prior=requireNotNull(item.session)
        correctSession(SessionRevision(prior.after,prior.before),at,requireNotNull(item.log))
    }
    return updated.copy(local=updated.local.copy(trash=updated.local.trash.filterNot { it.id==id }))
}

internal fun Local.undoDelay(at:Long=now()):Long {
    val elapsed=at-(trash.firstOrNull()?.removedAt ?: return 0L)
    return if(elapsed in 0 until UNDO_MS) UNDO_MS-elapsed else 0L
}
