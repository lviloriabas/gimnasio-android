package pa.gimnasio

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.LocalDate

// Open and save are observations, not guesses about when a repetition began.
@Serializable data class SetEvent(val exercise:String,val index:Int,val opened:Long,val saved:Long,val timing:Timing=Timing.RECORDED)
@Serializable data class SessionLog(val start:Long,val plan:String,val events:List<SetEvent>,val prescription:Plan?=null)
fun List<Entry>.events()=flatMap { row ->
    row.sets.mapIndexedNotNull { i,lift ->
        if(lift.at<=0) null else SetEvent(row.name,i,lift.openedAt,lift.at,lift.timing)
    }
}.sortedBy { it.saved }

data class Interval(val previous:String,val seconds:Long,val untilOpen:Boolean)
data class HistorySession(val start:Long,val title:String?,val rows:List<Entry>,val events:List<SetEvent>) {
    val duration:Long? get() {
        val end=events.lastOrNull()?.saved ?: return null
        val begin=when {
            events.first().opened in 1..events.first().saved -> events.first().opened
            events.size>=2 -> events.first().saved
            else -> return null
        }
        return (end-begin).coerceAtLeast(0)/1000
    }
    fun interval(name:String,index:Int):Interval? =
        intervalAt(events.indexOfFirst { it.exercise==name && it.index==index })

    internal fun intervalAt(i:Int):Interval? {
        if(i<=0) return null
        val prev=events[i-1]
        val next=events[i]
        val known=prev.exercise!=next.exercise && next.opened in prev.saved..next.saved
        return Interval(prev.exercise,((if(known) next.opened else next.saved)-prev.saved)/1000,known)
    }
}
// A forgotten or stale BA cell must never rename an unrelated workout.
@Serializable internal data class CapturedDay(val version:Int,val ejercicio:String,val fecha:String,val dia:String?=null,
    val rutina:String?=null,val series:Int?=null,val objetivos:JsonElement?=null) {
    val title get()=dia?.trim()?.let(::planTitle)?.takeIf { it.isNotBlank() }
    fun prescription():Plan? {
        if(rutina.isNullOrBlank() || dia.isNullOrBlank() || series==null || series !in 1..8) return null
        val goals=linkedMapOf<String,Int>()
        for(element in objetivos as? JsonArray ?: return null) {
            val pair=element as? JsonArray ?: return null
            if(pair.size!=2) return null
            val name=(pair[0] as? JsonPrimitive)?.contentOrNull ?: return null
            val n=(pair[1] as? JsonPrimitive)?.intOrNull ?: return null
            if(name.isBlank() || n !in 1..8 || goals.put(name,n)!=null) return null
        }
        return if(goals[ejercicio]==series) Plan(rutina,dia,goals) else null
    }
}

internal fun capturedDay(raw:String?,exercise:String,start:Long):CapturedDay? {
    if(raw.isNullOrBlank() || raw.length>50000) return null
    val captured=try { codec.decodeFromString<CapturedDay>(raw) } catch(_:IllegalArgumentException) { return null }
    if(captured.version!=1 || captured.ejercicio!=exercise || captured.fecha!=date(start).toString()) return null
    return captured
}

internal fun capturedTitle(raw:String?,exercise:String,start:Long)=capturedDay(raw,exercise,start)?.title

// Extras don't replace the chosen name. A workout built entirely from extras is unplanned.
internal fun Workout.forHistory(original:Plan?):Workout {
    val workout=complete()
    return if(original!=null && workout.rows.none { it.name in original.goals })
        workout.copy(plan=plan.copy(day="")) else workout
}

internal fun State.workoutHistory():Map<LocalDate,List<HistorySession>> {
    val pendingTitles=local.pending.mapNotNull { it.session?.let { w -> w.start to w.plan.title } }
    return sessions(history,logs,book.sessionTitles+pendingTitles)
}

internal fun sessionName(title:String?,rows:List<Entry>,catalog:Map<String,Exercise>,ui:Ui):String {
    // Named days are user data, even when their title is also a muscle name.
    if(!title.isNullOrBlank()) return title
    val groups=rows.asSequence().mapNotNull { catalog[it.name]?.group?.trim()?.takeIf(String::isNotEmpty) }
        .map(ui::name).distinct().take(3).toList()
    return when(groups.size) {
        0 -> ui("Entrenamiento","Workout")
        1 -> groups.first()
        else -> groups.dropLast(1).joinToString(", ")+ui(" y "," and ")+groups.last()
    }
}

fun sessions(entries:List<Entry>,logs:Map<Long,SessionLog>,titles:Map<Long,String> = emptyMap()):Map<LocalDate,List<HistorySession>> =
    entries.groupBy { it.start }.toSortedMap(reverseOrder()).map { (start,rows) ->
        val log=logs[start]
        val recorded=log?.events.orEmpty().associateBy { it.exercise to it.index }
        val events=rows.events().map { event ->
            recorded[event.exercise to event.index]?.takeIf { it.saved==event.saved } ?: event
        }
        val timed=rows.map { row ->
            row.copy(sets=row.sets.mapIndexed { i,lift ->
                recorded[row.name to i]?.takeIf { it.saved==lift.at }?.let {
                    lift.copy(openedAt=it.opened,timing=it.timing)
                } ?: lift
            })
        }
        HistorySession(start,(log?.plan ?: titles[start])?.takeIf(String::isNotBlank),timed,events)
    }.groupBy { date(it.start) }

internal data class HistorySet(val label:String,val load:String,val reps:String,val time:String?)

internal fun Entry.slotNumbers():List<Int> {
    // Preserve original column numbers when a spreadsheet row skips a set.
    val slots=cells.chunked(2).mapIndexedNotNull { i,pair ->
        if((pair.getOrNull(1) ?: 0.0)>0) i+1 else null
    }.takeIf { it.size==sets.size }
    return slots ?: sets.indices.map { it+1 }
}

internal fun Lift.historySet(ui:Ui,number:Int,load:String=ui.load(this)):HistorySet {
    val label=ui("Serie $number","Set $number")+
        if(type=="C") ui(" (calentamiento)"," (warm-up)") else ""
    return HistorySet(label,load,ui.reps(this),at.takeIf { it>0 }?.let { (if(timing==Timing.ESTIMATED) "≈" else "")+clock(it) })
}

internal fun Entry.historySets(ui:Ui):List<HistorySet> {
    val numbers=slotNumbers()
    return sets.mapIndexed { i,lift -> lift.historySet(ui,numbers[i]) }
}

// Match a switch with the set that followed it, even for alternating exercises.
internal fun HistorySession.switchTime(row:Entry,index:Int):String? =
    interval(row.name,index)?.takeIf { it.previous!=row.name }?.let { elapsed(it.seconds) }

// A separator must belong to adjacent rows AND consecutive events. A correction
// without a timestamp or an intervening exercise breaks that connection.
internal fun HistorySession.withinExerciseIntervals(row:Entry):List<Long?> {
    if(row.sets.size<2) return emptyList()
    val gaps=MutableList<Long?>(row.sets.size-1) { null }
    for(i in 1 until events.size) {
        val a=events[i-1]
        val b=events[i]
        if(a.exercise!=row.name || b.exercise!=row.name || a.index !in gaps.indices || b.index!=a.index+1) continue
        if(row.sets[a.index].at==a.saved && row.sets[b.index].at==b.saved) {
            gaps[a.index]=intervalAt(i)?.seconds
        }
    }
    return if(gaps.any { it!=null }) gaps else emptyList()
}

// Keep the same minutes:seconds scale even when a gap crosses an hour.
internal fun intervalTime(seconds:Long) = "%02d:%02d min".format(seconds/60,seconds%60)

// The session timeline stays chronological even when exercise cards are sorted by name.
internal fun HistorySession.changesOfExercise()=events.mapIndexedNotNull { i,event ->
    intervalAt(i)?.takeIf { it.previous!=event.exercise }?.let { event to it }
}
