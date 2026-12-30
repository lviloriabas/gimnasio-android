package pa.gimnasio

import kotlinx.serialization.Serializable

internal const val WEIGHT_CHANGED="El pesaje cambió. Revisa el registro antes de volver a intentarlo."
internal const val SHEET_WEIGHT_CHANGED="El pesaje cambió en la hoja. Se conservó tu cambio para revisión."
internal const val MISSING_ROWS="Faltan registros en Sheets. Se conservó la copia local. Revisa la hoja."

// A day can contain multiple imported weights, including two identical entries.
// Keep their order and compare the entire day before changing one occurrence.
@Serializable data class WeightRevision(
    val at:Long, val before:List<Double>, val index:Int, val replacement:Double?=null
) {
    val day get()=date(at)
    fun valid()=at>0 && before.size in 1..999 && index in before.indices &&
        before.all { it.isFinite() && it>0 } && (replacement==null || replacement in 1.0..600.0)
}

internal fun List<Weight>.selectWeight(position:Int):WeightRevision {
    val at=get(position).at
    val day=date(at)
    val positions=indices.filter { date(get(it).at)==day }
    return WeightRevision(at,positions.map { get(it).kg },positions.indexOf(position))
}

internal val Change.weightDay get()=weight?.let { date(it.at) } ?: revision?.day

internal fun List<Weight>.withWeightChanges(changes:List<Change>):List<Weight> {
    if(changes.none { it.weight!=null || it.revision!=null }) return this
    val result=toMutableList<Weight?>()
    val positionsByDay=mutableMapOf<java.time.LocalDate,MutableList<Int>>()
    if(changes.any { it.revision!=null || it.beside.isNotEmpty() }) {
        forEachIndexed { i,w -> positionsByDay.getOrPut(date(w.at)) { mutableListOf() }.add(i) }
    }
    for(change in changes) {
        change.weight?.let { weight ->
            val positions=positionsByDay.getOrPut(date(weight.at)) { mutableListOf() }
            if(change.beside.isNotEmpty()) require(positions.map { result[it]?.kg }==change.beside)
            positions.add(result.size)
            result.add(weight)
        }
        val edit=change.revision ?: continue
        require(edit.valid())
        val day=edit.day
        val positions=requireNotNull(positionsByDay[day])
        require(positions.map { result[it]?.kg }==edit.before)
        val position=positions[edit.index]
        val value=edit.replacement
        if(value==null) {
            // Keep other dates' positions stable until all changes have been applied.
            result[position]=null
            positions.removeAt(edit.index)
        } else result[position]=requireNotNull(result[position]).copy(kg=value)
    }
    return result.filterNotNull().sortedBy { it.at }
}

internal fun State.addWeight(weight:Weight):State {
    require(weight.kg in 1.0..600.0 && weight.at>0)
    val day=date(weight.at)
    if(weights.any { date(it.at)==day }) return this
    val added=local.copy(pending=local.pending+Change(weight=weight))
    return copy(local=if(added.health) added.queueHealthWeight(weight) else added)
}

// Once an upload is claimed, keep its ID and append the correction behind it.
// A local, unclaimed entry can instead be removed without ever publishing it.
internal fun State.reviseWeight(edit:WeightRevision):State {
    val day=edit.day
    if(!edit.valid() || weights.filter { date(it.at)==day }.map { it.kg }!=edit.before) return this
    if(edit.replacement==edit.before[edit.index]) return this
    val changes=local.pending.toMutableList()
    val last=changes.indexOfLast { it.weightDay==day }
    val prior=changes.getOrNull(last)?.takeUnless { it.attempted }
    val add=prior?.weight
    val previous=prior?.revision
    when {
        add!=null && edit.before.size==1 -> {
            if(edit.replacement==null) changes.removeAt(last)
            else changes[last]=Change(weight=add.copy(kg=edit.replacement))
        }
        previous?.replacement!=null && previous.index==edit.index -> {
            if(previous.before[previous.index]==edit.replacement) changes.removeAt(last)
            else changes[last]=Change(revision=previous.copy(replacement=edit.replacement))
        }
        else -> changes.add(Change(revision=edit))
    }
    return copy(local=local.copy(pending=changes).reviseHealthWeight(edit))
}

// An acknowledged delete may already be visible on a retry after a lost response.
// A missing weigh-in on a different date must still stop the sync.
internal fun State.checkPull(remote:Book) {
    guard(remote.history.size>=book.history.size,MISSING_ROWS)
    val available=remote.weights.groupingBy { date(it.at) }.eachCount()
    val deletes=local.pending.mapNotNull { it.revision?.takeIf { r->r.replacement==null }?.day }
        .groupingBy { it }.eachCount()
    for((day,n) in book.weights.groupingBy { date(it.at) }.eachCount()) {
        if((available[day] ?: 0)+(deletes[day] ?: 0)<n) throw Conflict(SHEET_WEIGHT_CHANGED,day)
    }
}

internal fun State.checkWeightResult(remote:Book) {
    val changed=local.pending.mapNotNull { it.weightDay }.toSet()
    if(changed.isEmpty()) return
    fun snapshot(list:List<Weight>)=list.groupBy({date(it.at)},{it.kg})
    val expected=snapshot(weights)
    val received=snapshot(remote.weights)
    changed.firstOrNull { received[it]!=expected[it] }?.let { throw Conflict(SHEET_WEIGHT_CHANGED,it) }
}

// Only send corrections for this app's own manually logged weigh-ins.
// Never infer Health Connect ownership from imported dates.
internal fun Local.queueHealthWeight(weight:Weight):Local {
    val day=date(weight.at)
    return copy(healthQueue=healthQueue.filterNot { date(it.at)==day }+weight,
        healthDeletes=healthDeletes-day.toEpochDay())
}

internal fun Local.reviseHealthWeight(edit:WeightRevision):Local {
    if(edit.before.size!=1) return this
    val day=edit.day
    val key=day.toEpochDay()
    val queued=healthQueue.find { date(it.at)==day }
    val known=healthOwned[key]
    val source=queued ?: known ?: return this
    if(source.kg!=edit.before.single()) return this
    if(!health && queued==null) return copy(healthOwned=healthOwned-key,healthDeletes=healthDeletes-key)
    if(edit.replacement!=null)
        return queueHealthWeight(source.copy(kg=edit.replacement))
    return copy(healthQueue=healthQueue.filterNot { date(it.at)==day },
        healthDeletes=if(health && known!=null) healthDeletes+key else healthDeletes)
}

internal val Local.healthPending get()=healthQueue.size+healthDeletes.size

// This preview belongs to one failed sync. Never serialize it into a backup.
data class WeightReview(
    val day:java.time.LocalDate,
    val remote:List<Weight>,
    val device:List<Weight>,
    val pendingIds:List<String>
)

internal fun State.reviewWeight(day:java.time.LocalDate,remote:List<Weight>)=WeightReview(
    day,remote.filter { date(it.at)==day },weights.filter { date(it.at)==day },
    local.pending.filter { it.weightDay==day }.map { it.id }
)

// Explicitly keep the sheet for one date only. A newer local edit invalidates the preview.
internal fun State.keepSheetWeights(review:WeightReview):State {
    val day=review.day
    if(weightReview!=review || local.status!=SHEET_WEIGHT_CHANGED || local.email.isBlank() ||
        reviewWeight(day,review.remote)!=review) return this
    val combined=(book.weights.filterNot { date(it.at)==day }+review.remote).sortedBy { it.at }
    val key=day.toEpochDay()
    return copy(book=book.copy(weights=combined),weightReview=null,local=local.copy(
        pending=local.pending.filterNot { it.weightDay==day },status="",
        healthQueue=local.healthQueue.filterNot { date(it.at)==day },healthDeletes=local.healthDeletes-key,
        healthOwned=local.healthOwned-key))
}
