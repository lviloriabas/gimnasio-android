package pa.gimnasio

internal data class IndexedLift(val source:Int,val number:Int,val lift:Lift)

internal fun List<Lift>.workingVolume(assisted:Boolean):Double? =
    if(assisted || isEmpty() || any { it.missingKg }) null else sumOf { it.kg*it.reps }

internal fun List<Lift>.estimatedMax(assisted:Boolean):Double? =
    if(assisted) null else filter { !it.missingKg && it.kg>0.0 }.maxOfOrNull { it.kg*(1+it.reps/30.0) }

internal fun List<Entry>.knownVolume(catalog:Map<String,Exercise>):Double? =
    filter { catalog[it.name]?.assisted!=true }.flatMap { it.work }.filterNot { it.missingKg }
        .takeIf { it.isNotEmpty() }?.sumOf { it.kg*it.reps }

internal data class ProgressSession(val start:Long,val sets:List<IndexedLift>) {
    val day get()=date(start)
    val work=sets.map { it.lift }.filter { it.type!="C" }
    val loaded=work.filter { !it.missingKg }
    fun top(assisted:Boolean,byReps:Boolean):Lift? {
        if(byReps) return work.maxByOrNull { it.reps }
        return loaded.maxWithOrNull(compareBy<Lift> { if(assisted) -it.kg else it.kg }.thenBy { it.reps })
    }
    fun measure(metric:Measure,assisted:Boolean):Double? {
        if(work.isEmpty()) return null
        return when(metric) {
            Measure.LOAD -> top(assisted,false)?.kg
            Measure.REPS -> work.sumOf { it.reps }
            Measure.VOLUME -> work.workingVolume(assisted)
            Measure.MAX -> work.estimatedMax(assisted)
        }
    }
}

internal enum class Measure { LOAD, REPS, VOLUME, MAX }

internal class ExerciseProgress(val sessions:List<ProgressSession>,val assisted:Boolean) {
    val byReps=sessions.none { it.loaded.isNotEmpty() }
    val measures=Measure.entries.filter { metric -> sessions.any { it.measure(metric,assisted)!=null } }
    val record by lazy { sessions.mapNotNull { session -> session.top(assisted,byReps)?.let { session to it } }
        .maxWithOrNull(compareBy<Pair<ProgressSession,Lift>> {
            when { byReps -> 0.0; assisted -> -it.second.kg; else -> it.second.kg }
        }.thenBy { it.second.reps }) }

    val repeatedDays=sessions.groupingBy { it.day }.eachCount().filterValues { it>1 }.keys

    // One set of eligible sessions feeds the summary, record and graph.
    fun summary(metric:Measure):MetricSummary? {
        val values=sessions.mapNotNull { session ->
            val lift=if(metric==Measure.LOAD) session.top(assisted,false) else null
            val amount=if(metric==Measure.LOAD) lift?.kg else session.measure(metric,assisted)
            amount?.let { MetricValue(session,it,lift) }
        }
        val latest=values.lastOrNull() ?: return null
        val best=if(metric==Measure.LOAD) {
            val bestStart=record!!.first.start
            values.first { it.session.start==bestStart }
        } else values.maxBy { it.amount }
        return MetricSummary(metric,latest,values.getOrNull(values.lastIndex-1),best,
            values.map { Sample(it.session.day,it.amount,it.session.start) })
    }

    fun points(metric:Measure)=summary(metric)?.points.orEmpty()
}

internal data class MetricValue(val session:ProgressSession,val amount:Double,val lift:Lift?)
internal data class MetricSummary(
    val metric:Measure,val latest:MetricValue,val previous:MetricValue?,val best:MetricValue,val timeline:List<Sample>
) {
    // Compact summaries retain the recent window. Date filters use the full timeline.
    val points get()=timeline.takeLast(20)
}

internal fun Ui.signed(value:Double,reps:Boolean=false):String {
    val n=if(reps) kotlin.math.abs(value).fmt().let { if(english) it else it.replace('.',',') }
        else kg(kotlin.math.abs(value))
    return when {
        value>=0.05 -> "+$n"
        value<=-0.05 -> "−$n"
        else -> n
    }
}

internal fun Ui.totalReps(value:Double,showSign:Boolean=false):String {
    val number=signed(value,true).let { if(showSign) it else it.removePrefix("+") }
    return number+if(kotlin.math.abs(value)==1.0) " rep" else " reps"
}
