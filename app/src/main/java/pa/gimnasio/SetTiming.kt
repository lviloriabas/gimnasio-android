package pa.gimnasio

import kotlinx.serialization.Serializable

enum class Timing { RECORDED, MANUAL, ESTIMATED }

@Serializable data class ReminderOptions(
    val enabled:Boolean=true,val first:Int=2,val second:Int=5,
    val vibrate:Boolean=true,val sound:Boolean=false,val lockScreen:Boolean=true,
    val detect:Boolean=true,val asked:Boolean=false
) {
    fun valid()=first in 1..10 && second in first+1..20
}

@Serializable data class PendingSet(
    val exercise:String,val index:Int,val opened:Long,val kg:Double?,val reps:Int?,
    val snooze:Long=0,val alerted:Int=0
) {
    fun validFor(w:Workout)=opened>0 && snooze>=0 && alerted in 0..2 && index in 0..7 &&
        w.rows.any { it.name==exercise && it.sets.size==index } &&
        (kg==null || kg in 0.0..2000.0) && (reps==null || reps in 1..999)
    fun ready()=kg!=null && reps!=null
    fun nextAlert(settings:ReminderOptions,base:Long):Long=when {
        !settings.enabled -> 0
        snooze>0 -> snooze
        alerted>=2 -> 0
        else -> base+(if(alerted==0) settings.first else settings.second)*60000L
    }
}

internal fun State.alertBase(set:PendingSet)=maxOf(set.opened,restEnd())

internal fun State.confirmSet(set:PendingSet,time:Long,timing:Timing,at:Long=now()):State {
    val w=local.draft ?: return this
    val ex=catalog[set.exercise] ?: return this
    if(w.pendingSet!=set || !set.validFor(w) || set.index>=ex.maxSets ||
        set.kg==null || set.reps==null || set.kg>(ex.limit ?: 2000.0) ||
        time !in set.opened..at || w.rows.first { it.name==set.exercise }.sets.any { it.at>time }) return this
    val lift=Lift(set.kg,set.reps.toDouble(),time,openedAt=set.opened,timing=timing)
    val changed=w.edit(set.exercise,set.index,lift).copy(pendingSet=null,restEdit=if(time<w.last) w.restEdit else null)
    return copy(local=local.copy(draft=changed))
}

internal fun Local.pauseSet(set:PendingSet):Local {
    val w=draft ?: return this
    if(w.pendingSet!=set) return this
    return copy(draft=w.copy(pendingSet=null,paused=w.paused+(set.exercise to set)))
}

internal fun Local.resumeSet(name:String):Local {
    val w=draft ?: return this
    val set=w.paused[name] ?: return this
    if(w.pendingSet!=null) return this
    return copy(draft=w.copy(pendingSet=set,paused=w.paused-name))
}

internal fun Local.changeSet(expected:PendingSet,next:PendingSet?):Local {
    val w=draft ?: return this
    return if(w.pendingSet==expected) copy(draft=w.copy(pendingSet=next)) else this
}

// Compare like intervals only. Automatic openings after a save include the rest.
internal fun State.typicalTime(set:PendingSet):Long? {
    val consecutive=local.draft?.rows?.firstOrNull { it.name==set.exercise }?.sets?.lastOrNull()?.at==set.opened
    val samples=history.asSequence().filter { it.name==set.exercise }.sortedBy { it.start }.flatMap { row ->
        row.sets.asSequence().mapIndexedNotNull { i,lift ->
            val event=logs[row.start]?.events?.find { it.exercise==row.name && it.index==i && it.saved==lift.at }
            val opened=event?.opened ?: lift.openedAt
            val follows=i>0 && row.sets[i-1].at==opened
            (lift.at-opened).takeIf { opened>0 && follows==consecutive &&
                (event?.timing ?: lift.timing)==Timing.RECORDED && it in 5000L..600000L }
        }
    }.toList().takeLast(21).sorted()
    if(samples.size<3) return null
    return (samples[(samples.size-1)/2]+samples[samples.size/2])/2
}

internal fun State.unusual(set:PendingSet,at:Long):Boolean {
    val opts=local.reminders
    if(!opts.detect || at-alertBase(set)<opts.first*60000L) return false
    val typical=typicalTime(set)
    return at-alertBase(set)>=opts.second*60000L || typical!=null && at-set.opened>=typical*3
}

internal fun List<Entry>.timeBounds(row:Entry,index:Int,at:Long):LongRange {
    val lift=row.sets[index]
    val events=events()
    val pos=events.indexOfFirst { it.exercise==row.name && it.index==index }
    val before=if(pos>=0) events.getOrNull(pos-1)?.saved else row.sets.take(index).lastOrNull { it.at>0 }?.at
    val after=if(pos>=0) events.getOrNull(pos+1)?.saved else row.sets.drop(index+1).firstOrNull { it.at>0 }?.at
    return maxOf(row.start,before ?: 0,lift.openedAt)..minOf(at,after ?: at)
}

internal fun List<Entry>.retime(row:Entry,index:Int,time:Long,at:Long=now()):List<Entry> {
    require(time in timeBounds(row,index,at))
    val old=row.sets[index]
    if(old.at==time) return this
    return map { entry ->
        entry.copy(sets=entry.sets.mapIndexed { i,lift ->
            when {
                entry.name==row.name && i==index -> lift.copy(at=time,timing=Timing.MANUAL)
                old.at>0 && lift.openedAt==old.at && lift.at>=time -> lift.copy(openedAt=time)
                lift.openedAt in 1 until time && lift.at>=time -> lift.copy(openedAt=time)
                else -> lift
            }
        })
    }
}
