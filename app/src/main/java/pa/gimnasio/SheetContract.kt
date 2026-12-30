package pa.gimnasio

import kotlinx.serialization.json.*
import kotlin.math.abs

class Conflict(message:String,val weightDay:java.time.LocalDate?=null):Exception(message)
fun guard(ok:Boolean, msg:String="La estructura de la hoja cambió. Revisa el archivo antes de sincronizar.") {
    if(!ok) throw Conflict(msg)
}
data class Destination(val tab:String,val sheet:Int,val first:Int,val count:Int)

fun weightSlot(rows:Grid,weight:Weight):Int {
    guard(weight.kg.isFinite() && weight.kg in 1.0..600.0)
    val day=serial(weight.at).toInt()
    if(rows.any { it.num(0)?.toInt()==day }) throw Conflict(SHEET_WEIGHT_CHANGED,date(weight.at))
    val position=rows.indexOfLast { it.str(0)!="" || it.str(1)!="" }
    guard(position<0 || (rows[position].num(0)?:Double.MAX_VALUE)<day,"Hay pesajes posteriores o incompletos en Sheets.")
    return (position+3).also { guard(it<=1000,"La pestaña Peso está llena.") }
}

// The sheet stores dates without the time captured by the phone.
internal fun weightRevisionRow(rows:Grid,edit:WeightRevision):Int {
    guard(edit.valid())
    val day=serial(edit.at).toInt()
    val matches=rows.withIndex().filter { it.value.num(0)?.toInt()==day }
    if(matches.map { it.value.num(1) }!=edit.before) throw Conflict(SHEET_WEIGHT_CHANGED,edit.day)
    return (matches[edit.index].index+2).also { guard(it in 2..1000) }
}

internal fun checkWeightRow(row:JsonArray,edit:WeightRevision) {
    if(row.num(0)?.toInt()!=serial(edit.at).toInt() || row.num(1)!=edit.before[edit.index])
        throw Conflict(SHEET_WEIGHT_CHANGED,edit.day)
    guard(row.str(2).startsWith("=") && row.str(3).startsWith("="))
}

// BH is the template's own readiness flag, including eight continuation rows.
fun historySlot(ab:Grid,flags:Grid,session:Workout):Int {
    val last=ab.indexOfLast { it.str(0).isNotBlank() || it.str(1).isNotBlank() }
    guard(last<0 || (ab[last].num(1)?:Double.MAX_VALUE)<=serial(session.start),
        "Comprueba si hay una sesión abierta o posterior en Historial.")
    val row=flags.indices.firstOrNull { it>last && flags[it].str(0)=="true" }
        ?: throw Conflict("No hay un bloque libre de nueve filas en Historial.")
    return (1714+row).also { guard(it<=2494) }
}

fun checkBlock(values:Grid, formulas:Grid) {
    val message="El bloque de Historial contiene datos o fórmulas distintas. No se escribió la sesión."
    guard(formulas.size==9, message)
    for((i,r) in formulas.withIndex()) {
        val v=values.getOrNull(i)
        val inputs=(0..1)+(3..18)+(36..53)+55
        guard(inputs.all { v?.str(it).isNullOrBlank() },message)
        guard(r.str(2).startsWith("=") && r.str(19).startsWith("=") && r.str(20).startsWith("="),message)
        guard(if(i==0) r.str(0)=="" else r.str(0).startsWith("=IF(A") && "Motor Historial" in r.str(0),message)
        guard(r.str(1).isEmpty() || r.str(1).startsWith("=IF(OR(A") && "Motor Historial" in r.str(1),message)
        guard((3..17 step 2).all { r.str(it).startsWith("=IF(A") && "Motor Historial" in r.str(it) },message)
        guard(((4..18 step 2)+(36..43)+53+55).all { r.str(it).isEmpty() },message)
        guard((44..52).all { r.str(it).startsWith("=IF(") && "Motor Historial" in r.str(it) },message)
        guard(r.str(54) in listOf("","Sin trazabilidad"),message)
    }
}

private fun planSnapshot(w:Workout,r:Entry)=buildJsonObject {
    put("version",1); put("soloTrabajo",true); put("ejercicio",r.name)
    put("fecha",r.day.toString()); put("rutina",w.plan.routine)
    // The spreadsheet only counts captured days with goals toward plan progression.
    if(w.plan.day.isBlank()) {
        put("maxSeries",r.target)
    } else {
        put("dia",w.plan.day)
        put("fase",if(w.plan.routine=="Torso/Pierna") 1 else 0)
        put("maxSeries",r.target); put("series",r.target)
        putJsonArray("objetivos") { w.plan.goals.forEach { (name,n) -> addJsonArray { add(name); add(n) } } }
    }
}.toString()

private fun audit(w:Workout,r:Entry)=buildJsonObject {
    put("v",1); put("e",r.name); put("f",r.start)
    putJsonArray("h") { repeat(8) { i -> r.sets.getOrNull(i)?.let { add(it.at) } ?: add("") } }
    putJsonArray("s") { repeat(8) { i -> r.sets.getOrNull(i)?.let { add(it.kg); add(it.reps) } ?: run { add(""); add("") } } }
    putJsonArray("c") { repeat(8) { add(false) } }
    put("m","")
    if(date(w.last)!=date(w.start)) putJsonObject("limites") { put("inicio",w.start); put("fin",w.last) }
}.toString()

// Only the entry lanes may be populated. Null clears a suggestion in a consumed slot.
fun blocks(change:Change):List<Map<Int,List<Any?>>> {
    change.weight?.let { return listOf(mapOf(0 to listOf(serial(it.at).toInt(),it.kg))) }
    change.revision?.let { edit ->
        guard(edit.valid())
        // Clear only the two inputs. In particular, never shift or delete a sheet row.
        return if(edit.replacement==null) listOf(mapOf(0 to listOf(null,null)))
            else listOf(mapOf(1 to listOf(edit.replacement)))
    }
    val w=requireNotNull(change.session)
    guard(w.rows.size in 1..9)
    return w.rows.map { row ->
        guard(row.sets.size in 1..8 && row.sets.all { it.at>=w.start && it.reps in 1.0..999.0 && it.reps%1==0.0 && it.kg in 0.0..2000.0 })
        val sets=List(8) { row.sets.getOrNull(it) }
        mapOf(
            0 to listOf(row.name,serial(w.start)),
            3 to sets.flatMap { listOf(it?.kg,it?.reps) },
            36 to sets.map { it?.let { s->serial(s.at) } } + sets.map { it?.type } +
                listOf(planSnapshot(w,row),audit(w,row),"Válida",serial(w.start).toInt())
        )
    }
}

fun verified(change:Change,rows:Grid):Boolean = blocks(change).withIndex().all { (i,parts) ->
    val row=rows.getOrNull(i) ?: return@all false
    parts.all { (start,items) -> items.withIndex().all { (j,v) ->
        when(v) {
            null -> row.str(start+j).isEmpty()
            is Number -> abs((row.num(start+j)?:Double.MAX_VALUE)-v.toDouble())<1e-8
            else -> row.str(start+j)==v
        }
    } }
}

fun markerId(id:String)=1+(id.hashCode() and 0x3fffffff)
internal fun weightMarker(row:Int)=1100010000+row

internal fun isWeightReservation(marker:JsonObject?,sheet:Int,row:Int):Boolean {
    if(marker==null) return false
    val pos=marker["location"]?.jsonObject?.get("dimensionRange")?.jsonObject
    guard(marker["metadataId"]?.jsonPrimitive?.int==weightMarker(row) &&
        marker["metadataKey"]?.jsonPrimitive?.content=="pa.gimnasio" &&
        pos?.get("sheetId")?.jsonPrimitive?.int==sheet &&
        pos["dimension"]?.jsonPrimitive?.content=="ROWS" &&
        pos["startIndex"]?.jsonPrimitive?.int==row-1 && pos["endIndex"]?.jsonPrimitive?.int==row,
        SHEET_WEIGHT_CHANGED)
    return true
}

fun batch(change:Change,d:Destination,releaseReservation:Boolean=false)=buildJsonObject {
    putJsonArray("requests") {
        // Unique metadata IDs reject replay after a timeout, including competing phones.
        val rowMarker=if(change.session==null) weightMarker(d.first) else 1100000000+d.first
        val markers=if(change.revision==null) listOf(markerId(change.id),rowMarker) else listOf(markerId(change.id))
        for(id in markers) {
            addJsonObject { putJsonObject("createDeveloperMetadata") { putJsonObject("developerMetadata") {
                put("metadataId",id); put("metadataKey","pa.gimnasio"); put("metadataValue",change.id)
                put("visibility","DOCUMENT")
                putJsonObject("location") { putJsonObject("dimensionRange") {
                    put("sheetId",d.sheet); put("dimension","ROWS")
                    put("startIndex",d.first-1); put("endIndex",d.first)
                } }
            } } }
        }
        if(releaseReservation && change.revision!=null && change.revision.replacement==null) {
            // Release only our row reservation so the last slot can be used again.
            addJsonObject { putJsonObject("deleteDeveloperMetadata") {
                putJsonObject("dataFilter") { putJsonObject("developerMetadataLookup") {
                    put("metadataId",rowMarker)
                    put("metadataKey","pa.gimnasio")
                    put("locationMatchingStrategy","EXACT_LOCATION")
                    putJsonObject("metadataLocation") { putJsonObject("dimensionRange") {
                        put("sheetId",d.sheet);put("dimension","ROWS")
                        put("startIndex",d.first-1);put("endIndex",d.first)
                    } }
                } }
            } }
        }
        fun write(i:Int,col:Int,values:List<Any?>) {
            addJsonObject { putJsonObject("updateCells") {
                putJsonObject("start") { put("sheetId",d.sheet);put("rowIndex",d.first-1+i);put("columnIndex",col) }
                put("fields","userEnteredValue")
                putJsonArray("rows") { addJsonObject { putJsonArray("values") {
                    values.forEach { v -> addJsonObject {
                        if(v!=null) putJsonObject("userEnteredValue") {
                            if(v is Number) put("numberValue",v) else put("stringValue",v.toString())
                        }
                    } }
                } } }
            } }
        }
        blocks(change).forEachIndexed { i,row -> row.forEach { (c,v)->write(i,c,v) } }
        // Stop automatic continuation after a shorter day, only in the checked template.
        if(change.session!=null && d.count<9) write(d.count,0,listOf(null))
    }
}
