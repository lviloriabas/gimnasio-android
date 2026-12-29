package pa.gimnasio

import kotlinx.serialization.Serializable
import java.time.LocalDate

// Open and save are observations, not guesses about when a repetition began.
@Serializable data class SetEvent(val exercise:String,val index:Int,val opened:Long,val saved:Long)
@Serializable data class SessionLog(val start:Long,val plan:String,val events:List<SetEvent>)
fun List<Entry>.events()=flatMap { row ->
    row.sets.mapIndexedNotNull { i,lift ->
        if(lift.at<=0) null else SetEvent(row.name,i,lift.openedAt,lift.at)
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
    fun interval(name:String,index:Int):Interval? {
        val i=events.indexOfFirst { it.exercise==name && it.index==index }
        if(i<=0) return null
        val prev=events[i-1]
        val next=events[i]
        val known=prev.exercise!=name && next.opened in prev.saved..next.saved
        return Interval(prev.exercise,((if(known) next.opened else next.saved)-prev.saved)/1000,known)
    }
}
fun sessions(entries:List<Entry>,logs:Map<Long,SessionLog>):Map<LocalDate,List<HistorySession>> =
    entries.groupBy { it.start }.toSortedMap(reverseOrder()).map { (start,rows) ->
        val log=logs[start]
        val recorded=log?.events.orEmpty().associateBy { it.exercise to it.index }
        val events=rows.events().map { event ->
            recorded[event.exercise to event.index]?.takeIf { it.saved==event.saved } ?: event
        }
        HistorySession(start,log?.plan,rows,events)
    }.groupBy { date(it.start) }

internal data class HistorySet(val label:String,val load:String,val reps:String,val time:String?)

internal fun Entry.slotNumbers():List<Int> {
    // Preserve original column numbers when a spreadsheet row skips a set.
    val slots=cells.chunked(2).mapIndexedNotNull { i,pair ->
        if((pair.getOrNull(1) ?: 0.0)>0) i+1 else null
    }.takeIf { it.size==sets.size }
    return slots ?: sets.indices.map { it+1 }
}

internal fun Entry.historySets(ui:Ui):List<HistorySet> {
    val numbers=slotNumbers()
    return sets.mapIndexed { i,lift ->
        val number=numbers[i]
        val label=ui("Serie $number","Set $number")+
            if(lift.type=="C") ui(" (calentamiento)"," (warm-up)") else ""
        val load=if(lift.missingKg) ui("Sin carga","Unweighted") else ui.kg(lift.kg)+" kg"
        val reps=lift.reps.fmt().let { if(ui.english) it else it.replace('.',',') }
        HistorySet(label,load,reps+if(lift.reps==1.0) " rep" else " reps",lift.at.takeIf { it>0 }?.let(::clock))
    }
}

// Match a switch with the set that followed it, even for alternating exercises.
internal fun HistorySession.switchTime(row:Entry,index:Int):String? =
    interval(row.name,index)?.takeIf { it.previous!=row.name }?.let { elapsed(it.seconds) }

internal fun HistorySession.withinExerciseIntervals(row:Entry):List<String> {
    val gaps=row.sets.indices.map { interval(row.name,it)?.takeIf { gap -> gap.previous==row.name } }
    if(gaps.none { it!=null }) return emptyList()
    return gaps.drop(1).map { gap -> gap?.let { elapsed(it.seconds) } ?: "—" }
}
