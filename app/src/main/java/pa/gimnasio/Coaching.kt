package pa.gimnasio

import java.time.LocalDate
import kotlinx.serialization.Serializable

@Serializable data class ProgressRule(val sessions:Int=2,val step:Double?=null) {
    fun valid()=sessions in 0..3 && (step==null || (step>0 && step<=2000))
}

internal enum class Decision { MANUAL, NO_HISTORY, DIFFERENT, STALE, REPS, WAIT, LIMIT, INCREASE }

internal data class Prescription(
    val rule:ProgressRule,val step:Double,val reason:Decision,val evidence:List<Entry>,
    val next:Double?=null
)

// Work back through consecutive visits to this program day. Do not silently skip
// missed exercises or fill gaps using a different plan or an unknown prescription.
internal fun progression(ex:Exercise,visits:List<RoutineVisit>,target:Int?,today:LocalDate,
    rule:ProgressRule=ProgressRule()):Prescription {
    val evidence=mutableListOf<Entry>()
    val step=rule.step ?: ex.step
    fun result(reason:Decision,next:Double?=null)=Prescription(rule,step,reason,evidence.asReversed(),next)
    if(rule.sessions==0) return result(Decision.MANUAL)
    if(visits.isEmpty()) return result(Decision.NO_HISTORY)
    val day=visits.last().plan.key()
    var cutoff=today
    var load:Double?=null
    for(visit in visits.asReversed().take(rule.sessions)) {
        val row=visit.rows.singleOrNull { it.name==ex.name } ?: return result(Decision.DIFFERENT)
        if(visit.day>cutoff || visit.day<cutoff.minusDays(28) || (evidence.isNotEmpty() && visit.day==cutoff))
            return result(Decision.STALE)
        val work=row.work
        if(visit.plan.key()!=day || target==null || visit.plan.goals[ex.name]!=target ||
            work.isEmpty() || work.size!=target || !row.reliable()) return result(Decision.DIFFERENT)
        if(load==null) load=work.first().kg
        if(work.any { it.kg!=load }) return result(Decision.DIFFERENT)
        if(work.any { it.reps<ex.high }) return result(Decision.REPS)
        evidence.add(row)
        cutoff=visit.day
    }
    if(evidence.size<rule.sessions) return result(Decision.WAIT)
    val from=load ?: return result(Decision.NO_HISTORY)
    val next=ex.copy(step=step).nextLoad(from)
    val cap=ex.limit ?: 2000.0
    if(ex.low !in 1..999 || ex.high !in ex.low..999 || from<=0 || from>cap || step<=0 ||
        next==from || next !in 0.0..cap ||
        (step.fmt().toDouble()!=step && inputWeight(step.displayWeight(true).fmt(),true)!=step))
        return result(Decision.LIMIT)
    return result(Decision.INCREASE,next)
}

internal data class TrainingContext(val last:Entry?,val source:String?,val suggestion:Prescription,
    val copied:Boolean,val sheet:Double?)

// The reference and the progression rule are independent. A previous set may be
// useful for copying even when there is insufficient evidence to change load.
internal fun State.trainingContext(plan:Plan,ex:Exercise,target:Int,today:LocalDate):TrainingContext {
    val named=plan.day.isNotBlank()
    val visits=if(named) routineHistory(today).firstOrNull { it.routine==plan.routine }
        ?.visits.orEmpty().filter { it.plan.day==plan.day }
    else history.filter { it.name==ex.name && it.day<=today }.groupBy { it.start }.map { (start,rows) ->
        val known=logs[start]?.prescription ?: book.sessionPlans[start]
        val count=rows.singleOrNull()?.target ?: 0
        RoutineVisit(start,plan.copy(goals=mapOf(ex.name to (known?.goals?.get(ex.name) ?: count))),rows)
    }.sortedBy { it.start }
    val sourceTime=local.draft?.repeatFrom
    val copied=sourceTime?.let { t -> history.lastOrNull { it.start==t && it.name==ex.name } }
    val match=visits.asReversed().firstNotNullOfOrNull { v -> v.rows.lastOrNull { it.name==ex.name } }
    val last=copied ?: match ?: history.lastOrNull { it.name==ex.name }
    val source=last?.let { logs[it.start]?.plan ?: book.sessionTitles[it.start] }
    val decision=progression(ex,visits,target,today,local.rules[ex.name] ?: ProgressRule())
    return TrainingContext(last,source,decision,copied!=null,ex.sheetHint())
}

internal fun Measure.validGoal(value:Double)=when(this) {
    Measure.REPS -> value in 1.0..7992.0 && value%1==0.0
    Measure.LOAD -> value in 0.0..2000.0
    Measure.MAX,Measure.VOLUME -> value>0 && value<=16_000_000
}

internal fun Local.withGoal(name:String,metric:Measure,target:Double?):Local {
    require(target==null || metric.validGoal(target))
    val rest=goals[name].orEmpty()-metric
    val values=if(target==null) rest else rest+(metric to target)
    return copy(goals=if(values.isEmpty()) goals-name else goals+(name to values))
}

internal fun goalReached(value:Double,goal:Double,lower:Boolean)=if(lower) value<=goal else value>=goal

internal data class Best(val name:String,val metric:Measure,val amount:Double,val previous:Double,val assisted:Boolean)

// Keep the same working-set semantics as the exercise chart. Group duplicate
// historical rows into one session, including local exercises and unsynced edits.
internal fun personalBests(history:List<Entry>,row:Entry,assisted:Boolean):List<Best> {
    fun session(rows:List<Entry>)=ProgressSession(rows.first().start,rows.flatMapIndexed { i,r ->
        r.sets.mapIndexed { j,set -> IndexedLift(i,j+1,set) }
    })
    val past=history.filter { it.name==row.name }.groupBy { it.start }.values.map(::session)
    if(past.isEmpty()) return emptyList()
    val current=session(listOf(row))
    return Measure.entries.mapNotNull { metric ->
        val value=current.measure(metric,assisted) ?: return@mapNotNull null
        val values=past.mapNotNull { it.measure(metric,assisted) }
        val lower=metric==Measure.LOAD && assisted
        val best=(if(lower) values.minOrNull() else values.maxOrNull()) ?: return@mapNotNull null
        if(if(lower) value<best-1e-8 else value>best+1e-8) Best(row.name,metric,value,best,assisted) else null
    }
}

internal data class TrendComparison(val days:Int,val earlier:Double,val recent:Double) {
    val percent get()=if(earlier==0.0) null else (recent-earlier)*100/earlier
}

// Equal numbers of recorded days, not calendar days. Average duplicate dates
// first so logging twice on one day cannot dominate either window.
internal fun compareTrend(points:List<Sample>):TrendComparison? {
    val values=points.groupBy { it.day }.toSortedMap().values.map { group -> group.map { it.amount }.average() }
    val n=values.size/2
    if(n<2) return null
    return TrendComparison(n,values.take(n).average(),values.takeLast(n).average())
}
