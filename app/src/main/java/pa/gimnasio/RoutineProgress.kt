package pa.gimnasio

import java.time.temporal.ChronoUnit
import java.time.LocalDate

// These are observations, not estimates of muscle growth or recovery.
internal data class RoutineVisit(val start:Long,val plan:Plan,val rows:List<Entry>) {
    val day=date(start)
    val work=rows.sumOf { row -> row.sets.count { it.type=="T" } }
    val unclassified=rows.sumOf { row -> row.sets.count { it.type!="T" && it.type!="C" } }
}
internal data class RoutineHistory(val routine:String,val days:List<Plan>,val visits:List<RoutineVisit>)
internal data class MuscleWork(val direct:Int=0,val indirect:Double=0.0) {
    val total get()=direct+indirect
}
internal data class TrainingWeek(val start:LocalDate,val sets:Int,val sessions:Int,val unknown:Int,
    val muscles:Map<String,MuscleWork>,val from:LocalDate=start,val to:LocalDate=start.plusDays(6))
internal enum class Cue { INCREASE, RANGE, REPEAT, REPS, CONFIRM }
internal data class MovementChange(
    val exercise:Exercise,val day:String,val latest:Entry,val prior:Entry?,val target:Int?,
    val delta:Int?,val cue:Cue?,val next:Double?=null,val prescription:Prescription?=null
)
internal data class RoutineSummary(
    val weeks:List<TrainingWeek>,val changes:List<MovementChange>,val tips:List<MovementChange>,
    val hasEarlier:Boolean=false
)

// Keep the index local to Progress. O(history) once per revision, with no queries per exercise.
internal fun State.routineHistory(today:LocalDate):List<RoutineHistory> {
    val plans=plans()
    val byTitle=plans.groupBy { it.title }
    val pending=local.pending.mapNotNull { it.session?.let { w -> w.start to w.plan } }.toMap()
    val visits=history.groupBy { it.start }.mapNotNull { (start,rows) ->
        val log=logs[start]
        val title=log?.plan ?: book.sessionTitles[start]
        val known=log?.prescription ?: pending[start] ?: book.sessionPlans[start]
        // Older backups only retained the title. A unique match identifies the day,
        // never the old target. Free sessions and ambiguous names stay in History.
        val plan=known ?: byTitle[title]?.singleOrNull()?.copy(goals=emptyMap()) ?: return@mapNotNull null
        if(plan.day.isBlank() || plan.routine.isBlank() || date(start)>today) return@mapNotNull null
        RoutineVisit(start,plan,rows)
    }.sortedBy { it.start }.groupBy { it.plan.routine }
    val selected=currentPlan().routine
    return (plans.map { it.routine }+visits.keys).distinct().map { key ->
        val list=visits[key].orEmpty()
        val days=(plans.filter { it.routine==key }+list.asReversed().map { it.plan }).distinctBy { it.day }
        RoutineHistory(key,days,list)
    }.sortedWith(compareByDescending<RoutineHistory> { it.routine==selected }
        .thenByDescending { it.visits.lastOrNull()?.start ?: Long.MIN_VALUE })
}

internal fun Entry.reliable()=sets.all { it.type=="C" || it.type=="T" && !it.missingKg &&
    it.kg in 0.0..2000.0 && it.reps in 1.0..999.0 && it.reps%1.0==0.0 }

private fun compareMovement(ex:Exercise,visits:List<RoutineVisit>,current:Plan?,today:LocalDate,rule:ProgressRule):MovementChange? {
    val recent=visits.last()
    val row=recent.rows.singleOrNull { it.name==ex.name } ?: return null
    val previous=visits.getOrNull(visits.lastIndex-1)
    val prior=previous?.rows?.singleOrNull { it.name==ex.name }
    val target=recent.plan.goals[ex.name]
    fun result(delta:Int?=null,cue:Cue?=null,next:Double?=null)=
        MovementChange(ex,recent.plan.title,row,prior,target,delta,cue,next)
    val decision=progression(ex,visits,current?.goals?.get(ex.name),today,rule)
    if(decision.next!=null) {
        val delta=prior?.takeIf { it.reliable() && it.work.map(Lift::kg)==row.work.map(Lift::kg) &&
            previous.plan.goals[ex.name]==target }?.let { before ->
            row.work.sumOf { it.reps.toInt() }-before.work.sumOf { it.reps.toInt() }
        }
        return result(delta,Cue.INCREASE,decision.next).copy(prescription=decision)
    }
    val work=row.work
    if(work.isEmpty() || prior==null || !row.reliable() || !prior.reliable()) return result()
    val before=prior.work
    if(work.size!=before.size || previous.plan.goals[ex.name]!=target ||
        work.indices.any { work[it].kg!=before[it].kg }) return result()
    val delta=work.sumOf { it.reps.toInt() }-before.sumOf { it.reps.toInt() }
    // The lookback, repeat count and one-rep step are product choices, not clinical cutoffs.
    val planned=current?.goals?.get(ex.name)
    if(planned!=work.size || (target!=null && target!=planned) ||
        row.day<today.minusDays(28) || prior.day<row.day.minusDays(28) || row.day==prior.day ||
        ex.low !in 1..999 || ex.high !in ex.low..999) return result(delta)
    val load=work.first().kg
    if(work.any { it.kg!=load } || load>(ex.limit ?: 2000.0)) return result(delta)
    if(rule.sessions==0) return result(delta)
    if(work.all { it.reps<ex.low } && before.all { it.reps<ex.low }) return result(delta,Cue.RANGE)
    if(work.all { it.reps>=ex.high }) {
        if(before.any { it.reps<ex.high }) return result(delta)
        if(target==null) return result(delta,Cue.CONFIRM)
        return result(delta)
    }
    // Ignore normal fluctuations. A single missed set or a flat session is not actionable.
    if(work.indices.any { work[it].reps<ex.low && before[it].reps<ex.low }) return result(delta,Cue.REPEAT)
    if(target!=null && delta>=2 && work.indices.all {
        work[it].reps>=ex.low && work[it].reps<=ex.high && work[it].reps>before[it].reps
    }) return result(delta,Cue.REPS)
    return result(delta)
}

internal fun RoutineHistory.summary(
    selected:String?,catalog:Map<String,Exercise>,plans:List<Plan>,today:LocalDate,
    period:ChartPeriod?=null,sundayFirst:Boolean=false,rules:Map<String,ProgressRule> = emptyMap(),
    monthsBack:Long=0
):RoutineSummary {
    val filtered=if(selected==null) visits else visits.filter { it.plan.day==selected }
    val latest=filtered.lastOrNull()?.day ?: return RoutineSummary(emptyList(),emptyList(),emptyList())
    val anchor=minOf(today,latest.startOfWeek(sundayFirst).plusDays(6))
    val end=anchor.minusMonths(monthsBack)
    val last=end.startOfWeek(sundayFirst)
    // Keep week boundaries stable while excluding days outside the selected window.
    val cutoff=when(period) {
        null -> last.minusWeeks(7)
        ChartPeriod.WEEK -> last
        ChartPeriod.ALL -> filtered.first().day.startOfWeek(sundayFirst)
        // Anchor both boundaries to the same date so short months never cause gaps.
        ChartPeriod.MONTH -> anchor.minusMonths(monthsBack+1).plusDays(1)
        else -> period.start(end,filtered.first().day)
    }
    val first=cutoff.startOfWeek(sundayFirst)
    val byWeek=filtered.filter { it.day in cutoff..end }.groupBy { it.day.startOfWeek(sundayFirst) }
    val weeks=(0L..ChronoUnit.WEEKS.between(first,last)).map { i ->
        val start=first.plusWeeks(i)
        val entries=byWeek[start].orEmpty()
        val muscles=mutableMapOf<String,MuscleWork>()
        for(visit in entries) for(row in visit.rows) {
            val n=row.sets.count { it.type=="T" }
            if(n==0) continue
            for((muscle,factor) in catalog[row.name]?.muscles.orEmpty()) {
                if(factor<=0 || factor>1) continue
                val prev=muscles[muscle] ?: MuscleWork()
                muscles[muscle]=if(factor==1.0) prev.copy(direct=prev.direct+n)
                    else prev.copy(indirect=prev.indirect+factor*n)
            }
        }
        TrainingWeek(start,entries.sumOf { it.work },entries.size,entries.sumOf { it.unclassified },muscles,maxOf(cutoff,start),minOf(end,start.plusDays(6)))
    }
    val active=plans.filter { it.routine==routine }.associateBy { it.day }
    val changes=filtered.groupBy { it.plan.day }.flatMap { (day,group) ->
        group.last().rows.distinctBy { it.name }.mapNotNull { row ->
            catalog[row.name]?.let { compareMovement(it,group,active[day],today,rules[it.name] ?: ProgressRule()) }
        }
    }.sortedByDescending { it.latest.start }
    val tips=changes.distinctBy { it.exercise.name }.filter { it.cue!=null }
        .sortedBy { it.cue!!.ordinal }.take(5)
    return RoutineSummary(weeks,changes,tips,filtered.first().day<cutoff)
}
