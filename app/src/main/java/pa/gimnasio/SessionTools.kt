package pa.gimnasio

import kotlinx.serialization.Serializable

@Serializable data class RestEdit(val saved:Long,val end:Long) {
    fun valid()=saved>0 && (end==0L || end in saved..(saved+MAX_REST_MS))
}
private const val MAX_REST_MS=3_600_000L

internal fun State.restEnd():Long {
    if(!local.timer) return 0
    val w=local.draft ?: return 0
    val saved=w.last
    if(saved<=0 || w.count==0) return 0
    w.restEdit?.takeIf { it.saved==saved }?.let { return it.end }
    val last=w.rows.find { r -> r.sets.any { it.at==saved } } ?: return 0
    val seconds=catalog[last.name]?.rest?.coerceIn(0,3600) ?: 0
    return if(seconds==0) 0 else saved+seconds*1000L
}

internal fun State.adjustRest(expected:Long,seconds:Int?,at:Long):State {
    val w=local.draft ?: return this
    if(expected<=at || expected!=restEnd()) return this
    val next=if(seconds==null) 0L else (expected+seconds*1000L).coerceAtMost(w.last+MAX_REST_MS)
    val edit=RestEdit(w.last,next.takeIf { it>at } ?: 0L)
    return copy(local=local.copy(draft=w.copy(restEdit=edit)))
}

internal fun restSeconds(end:Long,at:Long)=((end-at).coerceAtLeast(0L)+999)/1000

internal fun <T> List<T>.moved(from:Int,to:Int):List<T> {
    if(from==to || from !in indices || to !in indices) return this
    return toMutableList().apply { add(to,removeAt(from)) }
}

private fun <T> Collection<T>.inExerciseOrder(order:List<String>,name:(T)->String):List<T> {
    val rank=order.withIndex().associate { it.value to it.index }
    return sortedBy { rank[name(it)] ?: Int.MAX_VALUE }
}

internal data class ExerciseSections(val remaining:List<Entry>,val completed:List<Entry>)

internal fun List<Entry>.exerciseSections():ExerciseSections {
    val (remaining,completed)=partition { it.sets.size<it.target }
    // Extra sets must not move an exercise that already reached its goal.
    return ExerciseSections(remaining,completed.sortedBy { it.sets[it.target-1].at })
}

internal fun List<Entry>.withOrder(order:List<String>)=inExerciseOrder(order) { it.name }

internal fun Local.orderedPlan(plan:Plan):Plan {
    val order=trainingOrders[plan.key()] ?: return plan
    val names=plan.goals.keys.inExerciseOrder(order) { it }
    return plan.copy(goals=names.associateWith { plan.goals.getValue(it) })
}

internal fun Local.applyOrder(plan:Plan,order:List<String>,session:Boolean):Local {
    if(order.distinct().size!=order.size) return this
    if(session) {
        val w=draft ?: return this
        if(plan.key()!=w.plan.key() || w.rows.map { it.name }.toSet()!=order.toSet()) return this
        return copy(draft=w.copy(rows=w.rows.withOrder(order),ordered=true))
    }
    if(draft!=null || order.toSet()!=plan.goals.keys) return this
    return copy(trainingOrders=trainingOrders+(plan.key() to order))
}

internal fun State.repeatWorkout(session:HistorySession):Workout? {
    if(local.draft!=null || session.start<=0) return null
    val order=session.events.map { it.exercise }.distinct()
    val rows=session.rows.withOrder(order).groupBy { it.name }.mapNotNull { (name,group) ->
        val count=group.sumOf { it.work.size }
        if(count==0) return@mapNotNull null
        val exercise=catalog[name] ?: return null
        if(count>exercise.maxSets || count>8) return null
        Entry(name,0,emptyList(),count)
    }
    if(rows.isEmpty()) return null
    val previous=logs[session.start]?.prescription ?: book.sessionPlans[session.start]
        ?: local.pending.firstOrNull { it.session?.start==session.start }?.session?.plan
        ?: plans().singleOrNull { it.title==session.title }
    val plan=(previous ?: Plan("","",emptyMap())).copy(goals=rows.associate { it.name to it.target })
    return Workout(plan,0,rows,ordered=true,repeatFrom=session.start)
}

internal fun State.startRepeat(session:HistorySession):State {
    val fresh=workoutHistory()[date(session.start)]?.firstOrNull { it.start==session.start } ?: return this
    val draft=repeatWorkout(fresh) ?: return this
    return copy(local=local.copy(draft=draft))
}
