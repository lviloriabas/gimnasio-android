package pa.gimnasio

import java.time.LocalDate
import java.time.YearMonth

internal fun LocalDate.startOfWeek(sundayFirst:Boolean):LocalDate =
    minusDays(((dayOfWeek.value-if(sundayFirst) 0 else 1)%7).toLong())

const val DEFAULT_FREQUENCY = 4
const val DAILY = 7

data class Streak(val first:LocalDate, val last:LocalDate, val periods:Int)
data class Attendance(
    val today:LocalDate,
    val frequency:Int,
    val visits:Set<LocalDate>,
    val thisWeek:Int,
    val current:Int,
    val best:List<Streak>,
    val manual:Set<LocalDate> = emptySet(),
    val sundayFirst:Boolean=false
) {
    val weekStart:LocalDate get() = today.startOfWeek(sundayFirst)
    val daily:Boolean get() = frequency==DAILY
    val met:Boolean get() = if(daily) today in visits else thisWeek>=frequency
}

// Work with dates rather than millis so sessions, split spreadsheet blocks and retries on
// the same day count once. Rest days are never written into the workout log.
fun attendance(days:Collection<LocalDate>, today:LocalDate, frequency:Int, marks:Set<Long> = emptySet(),sundayFirst:Boolean=false):Attendance {
    require(frequency in 1..DAILY)
    val visits=days.filterTo(sortedSetOf()) { it<=today }
    val manual=marks.mapNotNullTo(mutableSetOf()) { key ->
        LocalDate.ofEpochDay(key).takeIf { it<=today && it !in visits }
    }
    visits.addAll(manual)
    val weekStart=today.startOfWeek(sundayFirst)
    val weekly=visits.groupBy { it.startOfWeek(sundayFirst) }
    val daily=frequency==DAILY
    val period=if(daily) today else weekStart
    val stride=if(daily) 1L else 7L
    val completed=if(daily) visits.toList() else weekly.filterValues { it.size>=frequency }.keys.toList()
    val runs=mutableListOf<Streak>()
    var previous:LocalDate?=null
    for(key in completed) {
        val first=if(daily) key else weekly.getValue(key).first()
        val last=if(daily) key else weekly.getValue(key).last()
        if(previous?.plusDays(stride)==key) {
            val run=runs.last()
            runs[runs.lastIndex]=run.copy(last=last,periods=run.periods+1)
        } else runs.add(Streak(first,last,1))
        previous=key
    }
    // The open period can extend a streak immediately, but it cannot break it until it closes.
    val current=if(previous==period || previous==period.minusDays(stride)) runs.last().periods else 0
    val best=runs.sortedWith(compareByDescending<Streak> { it.periods }.thenByDescending { it.last }).take(3)
    return Attendance(today,frequency,visits,weekly[weekStart].orEmpty().size,current,best,manual,sundayFirst)
}

// Use blank cells at the edges so numbers never belong to another month.
fun calendarWeeks(month:YearMonth,sundayFirst:Boolean=false):List<List<LocalDate?>> {
    val first=month.atDay(1)
    val leading=(first.toEpochDay()-first.startOfWeek(sundayFirst).toEpochDay()).toInt()
    val cells=((leading+month.lengthOfMonth()+6)/7)*7
    return List(cells) { i ->
        val day=i-leading+1
        if(month.isValidDay(day)) month.atDay(day) else null
    }.chunked(7)
}

internal fun State.withVisit(day:LocalDate,marked:Boolean,today:LocalDate):State {
    if(day>today || history.any { it.day==day }) return this
    val key=day.toEpochDay()
    val visits=if(marked) local.manualVisits+key else local.manualVisits-key
    return copy(local=local.copy(manualVisits=visits))
}

internal fun Local.cancelWorkout()=copy(draft=null)
