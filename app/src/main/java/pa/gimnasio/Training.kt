package pa.gimnasio

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.*

val codec = Json { ignoreUnknownKeys = true; encodeDefaults = true }
val zone: ZoneId = ZoneId.of("America/Bogota")
fun seriesLabel(n:Int)=if(n==1) "1 serie" else "$n series"
fun now() = System.currentTimeMillis()
fun date(ms: Long = now()): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
fun serial(ms: Long) = (ms + zone.rules.getOffset(Instant.ofEpochMilli(ms)).totalSeconds * 1000L) / 86400000.0 + 25569
fun fromSerial(v: Double): Long = LocalDateTime.ofInstant(Instant.ofEpochMilli(((v-25569)*86400000).roundToLong()), ZoneOffset.UTC)
    .atZone(zone).toInstant().toEpochMilli()
fun LocalDate.label() = format(DateTimeFormatter.ofPattern("dd/MM/yyyy",Locale.ROOT))
fun clock(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"))
fun elapsed(seconds: Long): String {
    val n = seconds.coerceAtLeast(0)
    return (if(n >= 3600) "%d:".format(n/3600) else "") + "%02d:%02d".format(n/60%60,n%60)
}
fun Double.kgText() = "%.1f".format(Locale.US,this).replace('.',',')
fun Double.fmt() = "%.1f".format(Locale.US,this).trimEnd('0').trimEnd('.')
fun decimal(v: String) = v.trim().replace(',','.').toDoubleOrNull()?.takeIf { it.isFinite() }
fun validKg(v: String, body: Boolean = false) = decimal(v)?.takeIf { it in (if(body) 1.0 else 0.0)..(if(body) 600.0 else 2000.0) &&
    Regex("""\d{1,4}([.,]\d{1})?""").matches(v.trim()) }
fun validReps(v: String) = v.toIntOrNull()?.takeIf { it in 1..999 }

@Serializable data class Lift(val kg: Double, val reps: Double, val at: Long = 0, val type: String = "T", val missingKg:Boolean=false, val openedAt:Long=0,val timing:Timing=Timing.RECORDED) {
    constructor(kg:Double,reps:Int,at:Long):this(kg,reps.toDouble(),at)
    val label get()=(if(missingKg) "Sin carga" else kg.kgText()+" kg")+", "+reps.fmt().replace('.',',')+" reps"
}
@Serializable data class Entry(val name: String, val start: Long, val sets: List<Lift>, val target: Int = 3, val cells:List<Double?> = emptyList()) {
    val day get() = date(start)
    val volume get() = sets.sumOf { it.kg * it.reps }
    val max get() = sets.maxOfOrNull { it.kg } ?: 0.0
    val rm get() = sets.maxOfOrNull { it.kg * (1 + it.reps / 30.0) } ?: 0.0
    val work get() = sets.filter { it.type != "C" }
    val summary get() = sets.joinToString("\n") { it.label }
}
@Serializable data class Exercise(
    val name: String, val group: String, val low: Int, val high: Int, val step: Double,
    val rest: Int, val hint: String, val muscles: Map<String,Double>,
    val limit: Double? = null, val maxSets: Int = 8
) {
    val assisted get() = name.contains("asistid",true)
    fun nextLoad(value:Double)=java.math.BigDecimal.valueOf(value)
        .add(java.math.BigDecimal.valueOf(if(assisted) -step else step)).toDouble()
    fun sheetHint():Double? =
        Regex("""(?i)(?:sube a|baja a|reduce a|prueba con|empieza con)\s+(\d+(?:[.,]\d+)?)\s*kg""")
            .find(hint)?.let { decimal(it.groupValues[1])?.takeIf { kg -> kg in 0.0..(limit ?: 2000.0) } }
}
internal fun planTitle(day:String) = if(!day.startsWith("Día ")) day else day.substringAfter(" - ").substringBefore(" (")
@Serializable data class Plan(val routine:String, val day:String, val goals:Map<String,Int>) {
    val title get() = planTitle(day)
}
@Serializable data class Weight(val at:Long,val kg:Double)
@Serializable data class Workout(val plan:Plan, val start:Long, val rows:List<Entry>,
    val ordered:Boolean=false, val repeatFrom:Long?=null, val restEdit:RestEdit?=null,
    val pendingSet:PendingSet?=null,val paused:Map<String,PendingSet> = emptyMap()) {
    val first get() = rows.flatMap { it.sets }.minOfOrNull { if(it.openedAt in 1..it.at) it.openedAt else it.at }
    val progress:Float get() {
        val goal=rows.sumOf { it.target }
        return if(goal==0) 0f else rows.sumOf { minOf(it.sets.size,it.target) }.toFloat()/goal
    }
    fun without(name:String):Workout {
        val keep=rows.filterNot { it.name==name }
        return copy(paused=paused-name,pendingSet=pendingSet?.takeUnless { it.exercise==name },start=if(keep.all { it.sets.isEmpty() }) 0 else start,plan=plan.copy(goals=plan.goals-name),rows=keep)
    }
    fun clear()=copy(paused=emptyMap(),pendingSet=null,start=0,restEdit=null,rows=rows.map { it.copy(start=0,sets=emptyList()) })
    val count get() = rows.sumOf { it.sets.size }
    val last get() = rows.flatMap { it.sets }.maxOfOrNull { it.at } ?: start
    fun include(exercise:Exercise):Workout {
        if(rows.any { it.name==exercise.name }) return this
        val n=minOf(3,exercise.maxSets)
        return copy(plan=plan.copy(goals=plan.goals+(exercise.name to n)),
            rows=rows+Entry(exercise.name,start,emptyList(),n))
    }
    fun edit(name:String, index:Int, lift:Lift?):Workout {
        require(lift == null || (lift.kg.isFinite() && lift.kg in 0.0..2000.0 && lift.reps in 1.0..999.0 && lift.reps%1==0.0))
        val row = rows.first { it.name == name }
        require(index in 0..row.sets.size && index < 8)
        val sets = row.sets.toMutableList()
        when {
            lift == null -> sets.removeAt(index)
            index == sets.size -> sets.add(lift)
            else -> sets[index] = sets[index].copy(kg=lift.kg,reps=lift.reps,missingKg=false)
        }
        return copy(rows = rows.map { if(it == row) row.copy(sets=sets) else it })
    }
    fun complete():Workout {
        require(count>0)
        val first = requireNotNull(first)
        return copy(start=first,paused=emptyMap(),pendingSet=null,restEdit=null,repeatFrom=null,ordered=false,rows=rows.filter { it.sets.isNotEmpty() }.sortedBy { it.sets.first().at }.map { it.copy(start=first) })
    }
}
@Serializable data class Change(val id:String=UUID.randomUUID().toString(),val session:Workout?=null,val weight:Weight?=null,
    val revision:WeightRevision?=null,val attempted:Boolean=false,val correction:SessionRevision?=null,
    val beside:List<Double> = emptyList()) {
    init {
        require(listOfNotNull(session,weight,revision,correction).size==1)
        require(beside.isEmpty() || weight!=null && beside.size<999 && beside.all { it>0 && it.isFinite() })
    }
    // Keep a single workout locally. Each Sheets template block has its own stable receipt.
    fun parts():List<Change> {
        if(session==null || session.rows.size<=9) return listOf(this)
        return session.rows.chunked(9).mapIndexed { i,rows ->
            copy(id="$id-$i",session=session.copy(rows=rows))
        }
    }
}
@Serializable data class Book(
    val id:String, val routine:String, val plans:List<Plan>, val catalog:Map<String,Exercise>,
    val history:List<Entry>, val weights:List<Weight>, val tips:List<String>,
    val sessionTitles:Map<Long,String> = emptyMap(),
    val sessionPlans:Map<Long,Plan> = emptyMap()
) {
    internal val reviewedCatalog by lazy { catalog.mapValues { it.value.reviewed() } }

    fun nextPlan():Plan {
        val days = plans.filter { it.routine==routine }.ifEmpty { plans }
        val last = history.lastOrNull()?.day ?: return days.first()
        val names = history.takeLastWhile { it.day==last }.map { it.name }.toSet()
        val best = days.maxBy { it.goals.keys.intersect(names).size }
        return if(best.goals.keys.none { it in names }) days.first() else days[(days.indexOf(best)+1)%days.size]
    }
}

typealias Grid = List<JsonArray>
fun JsonArray.str(i:Int) = getOrNull(i)?.jsonPrimitive?.contentOrNull.orEmpty()
fun JsonArray.num(i:Int) = decimal(str(i))
fun JsonObject.grid(key:String):Grid = getValue(key).jsonArray.map { it.jsonArray }
internal fun parsedEntry(row:JsonArray,t:JsonArray?):Entry? {
    val start=row.num(1)?.let(::fromSerial) ?: return null
    val sets=(0..7).mapNotNull { j ->
        val reps=row.num(4+2*j)?.takeIf { it>0 } ?: return@mapNotNull null
        Lift(row.num(3+2*j)?:0.0,reps,t?.num(j)?.takeIf { it>25000 }?.let(::fromSerial)?:0,t?.str(j+8).orEmpty(),row.num(3+2*j)==null)
    }
    if(sets.isEmpty() || row.str(0).isBlank()) return null
    // A missing historical prescription is unknown, even when all entered sets have reps.
    return Entry(row.str(0),start,sets,0,(3..18).map { row.num(it) })
}

fun parseBook(json:JsonObject):Book {
    val plan=json.grid("plan")
    val ex=json.grid("ex")
    val catalog=ex.drop(1).filter { it.str(0).isNotBlank() }.associate { r ->
        val hint=r.str(13)
        val cap=if(r.str(34)=="true") Regex("""Límite: ([0-9.]+) kg""").find(hint)?.groupValues?.get(1)?.toDoubleOrNull() else null
        val scores=(15..30).associate { ex.first().str(it) to (r.num(it)?:0.0) }.filterValues { it>0 }
        val group=r.str(1).trim().ifEmpty { scores.maxByOrNull { it.value }?.key.orEmpty() }
        r.str(0) to Exercise(r.str(0),group,r.num(2)?.toInt()?:8,r.num(3)?.toInt()?:12,r.num(4)?:0.0,
            ((r.num(5)?:2.0)*60).roundToInt(),hint,scores.ifEmpty { if(group.isBlank()) emptyMap() else mapOf(group to 1.0) },cap,r.num(33)?.toInt()?.coerceIn(1,8)?:8)
    }
    var routine=""
    val plans=mutableListOf<Plan>()
    for((i,row) in plan.withIndex()) {
        val label=row.str(0)
        if(label in listOf("Normal","Torso/Pierna")) routine=label
        if(!label.startsWith("Día ") || routine.isEmpty()) continue
        val goals=linkedMapOf<String,Int>()
        for(r in plan.drop(i+2).takeWhile { it.str(0).isNotBlank() && it.num(1)!=null }) {
            require(r.str(0) in catalog && r.num(1)!!.toInt() in 1..8)
            goals[r.str(0)]=r.num(1)!!.toInt()
        }
        if(goals.isNotEmpty()) plans.add(Plan(routine,label,goals))
    }
    require(plans.isNotEmpty() && plans.any { it.routine == plan[1].str(1) })
    val times=json.grid("b")
    val titles=mutableMapOf<Long,String>()
    val snapshots=mutableMapOf<Long,Plan>()
    val disputed=mutableSetOf<Long>()
    val entries=json.grid("a").mapIndexedNotNull { index,row ->
        val t=times.getOrNull(index)
        val entry=parsedEntry(row,t) ?: return@mapIndexedNotNull null
        val start=entry.start
        val captured=capturedDay(t?.str(16),row.str(0),start)
        captured?.title?.let { title ->
            // Additional exercises may have no plan. Conflicting names are ambiguous.
            val previous=titles[start]
            titles[start]=if(previous==null || previous==title) title else ""
        }
        captured?.prescription()?.let { plan ->
            if(snapshots.put(start,plan)?.let { it!=plan }==true) disputed.add(start)
        }
        entry
    }
    val verified=snapshots.filter { (start,plan) -> start !in disputed && titles[start]==plan.title }
    val history=entries.sortedBy { it.start }.map { row ->
        verified[row.start]?.goals?.get(row.name)?.let { row.copy(target=it) } ?: row
    }
    val weights=json.grid("weight").mapNotNull { r ->
        val day=r.num(0) ?: return@mapNotNull null
        Weight(fromSerial(day),r.num(1) ?: return@mapNotNull null)
    }
    return Book(json.getValue("id").jsonPrimitive.content,plan[1].str(1),plans,catalog,history,weights,
        json.getValue("tips").jsonArray.map { it.jsonPrimitive.content }.filter(String::isNotBlank),
        titles.filterValues(String::isNotBlank),verified)
}
fun List<Weight>.averageWeek(day:LocalDate):Double? = filter { date(it.at) in day.minusDays(6)..day }
    .map { it.kg }.takeIf { it.isNotEmpty() }?.average()
