package pa.gimnasio

import kotlinx.serialization.json.*
import kotlin.math.abs

internal data class WeightPlacement(val row:Int,val sortFrom:Int,val sortTo:Int)

// The template's calculated columns stay in place. Use the nearest empty A:B pair,
// then sort only the filled interval needed to insert this date chronologically.
internal fun weightPlacement(rows:Grid,weight:Weight,beside:List<Double>):WeightPlacement {
    guard(weight.kg in 1.0..600.0 && rows.size<=999)
    val day=serial(weight.at).toInt()
    val populated=rows.indices.filter { rows[it].str(0)!="" || rows[it].str(1)!="" }
    guard(populated.all { rows[it].num(0)!=null && rows[it].num(1)!=null },
        "Hay pesajes posteriores o incompletos en Sheets.")
    val ids=populated.filter { rows[it].num(0)!!.toInt()==day }
    if(ids.map { rows[it].num(1) }!=beside) throw Conflict(SHEET_WEIGHT_CHANGED,date(weight.at))
    val last=populated.lastOrNull { rows[it].num(0)!!.toInt()<=day } ?: -1
    val first=populated.firstOrNull { it>last } ?: 999
    val empty=(0..998).filter { rows.getOrNull(it)?.str(0).isNullOrEmpty() && rows.getOrNull(it)?.str(1).isNullOrEmpty() }
    val slot=(if(beside.isNotEmpty()) empty.firstOrNull { it>last } else null)
        ?: empty.minByOrNull { abs(it-last-1) } ?: throw Conflict("La pestaña Peso está llena.")
    val edge=when {
        slot<=last -> last
        slot>=first -> first
        else -> slot
    }
    return WeightPlacement(slot+2,minOf(edge,slot)+2,maxOf(edge,slot)+2)
}

internal fun weightBatch(c:Change,d:Destination,p:WeightPlacement):JsonObject {
    val plain=batch(c,d)
    if(p.sortFrom==p.sortTo) return plain
    val sort=buildJsonObject {
        putJsonObject("sortRange") {
            putJsonObject("range") {
                put("sheetId",d.sheet);put("startRowIndex",p.sortFrom-1);put("endRowIndex",p.sortTo)
                put("startColumnIndex",0);put("endColumnIndex",2)
            }
            putJsonArray("sortSpecs") { addJsonObject { put("dimensionIndex",0);put("sortOrder","ASCENDING") } }
        }
    }
    return buildJsonObject { put("requests",JsonArray(plain.getValue("requests").jsonArray+sort)) }
}

internal fun State.checkSessionResult(remote:Book) {
    val touched=local.pending.flatMap { change ->
        change.correction?.let { listOf(it.from,it.to) } ?: change.session?.let { listOf(it.start) }.orEmpty()
    }.toSet()
    if(touched.isEmpty()) return
    val expected=book.history.withSessionChanges(local.pending).groupBy { it.start }
    val found=remote.history.groupBy { it.start }
    guard(touched.all { found[it].orEmpty().sameSession(expected[it].orEmpty()) },SESSION_CONFLICT)
}

private fun Entry.lanes()=slotNumbers().zip(sets).toMap()

private fun revisedAudit(before:Entry,after:Entry,raw:String):String {
    val old=if(raw.isBlank()) emptyMap() else runCatching { codec.parseToJsonElement(raw).jsonObject }.getOrNull()
        ?: throw Conflict(SESSION_CONFLICT)
    val sets=after.lanes()
    val prior=before.lanes()
    val flags=old["c"] as? JsonArray
    val delta=after.start-before.start
    return buildJsonObject {
        old.forEach { (k,v) -> put(k,v) }
        put("v",1);put("e",after.name);put("f",after.start);put("r",true)
        if(raw.isBlank()) put("m",if(after.sets.any { it.at>0 }) "Registro previo sin trazabilidad" else "")
        if(after.sets.any { it.at==0L }) put("parcialManual",true)
        putJsonArray("h") { for(i in 1..8) {
            val at=sets[i]?.at ?: 0
            if(at>0) add(at) else add("")
        } }
        putJsonArray("s") { after.rawValues().forEach { if(it==null) add("") else add(it) } }
        putJsonArray("c") { for(i in 1..8) {
            val lift=sets[i]
            val prev=prior[i]
            add(lift!=null && (flags?.getOrNull(i-1)?.jsonPrimitive?.booleanOrNull==true ||
                lift.kg!=prev?.kg || lift.reps!=prev.reps || lift.missingKg!=prev.missingKg ||
                lift.at!=(if(prev.at>0) prev.at+delta else 0L)))
        } }
        (old["limites"] as? JsonObject)?.let { bounds ->
            putJsonObject("limites") { bounds.forEach { (key,value) ->
                if(key=="inicio" || key=="fin") put(key,value.jsonPrimitive.long+delta) else put(key,value)
            } }
        }
    }.toString()
}

internal data class HistoryCellRow(val number:Int,val values:JsonArray,val formulas:JsonArray)

// Compare the actual entries including sparse slots and timestamps. Do not replace
// calculation columns, other exercises, or an unexpected input formula.
internal fun sessionPatch(c:Change,rows:List<HistoryCellRow>):JsonObject {
    val edit=requireNotNull(c.correction)
    guard(edit.valid() && rows.isNotEmpty() && rows.size==edit.before.size,SESSION_CONFLICT)
    val sheet=1400248448
    val requests=buildJsonArray {
        addJsonObject { putJsonObject("createDeveloperMetadata") { putJsonObject("developerMetadata") {
            put("metadataId",markerId(c.id));put("metadataKey","pa.gimnasio");put("metadataValue",c.id)
            put("visibility","DOCUMENT")
            putJsonObject("location") { putJsonObject("dimensionRange") {
                put("sheetId",sheet);put("dimension","ROWS")
                put("startIndex",rows.first().number-1);put("endIndex",rows.first().number)
            } }
        } } }
        for((i,row) in rows.withIndex()) {
            val old=edit.before[i]
            val next=edit.after[i]
            val raw=row.values
            val actual=parsedEntry(raw,JsonArray(raw.drop(36)))
            guard(row.number in 3..2502 && actual!=null && actual.sameData(old),SESSION_CONFLICT)
            if(old.sameData(next)) continue
            fun cell(col:Int,value:Any?) {
                guard(!row.formulas.str(col).startsWith("="),SESSION_CONFLICT)
                addJsonObject { putJsonObject("updateCells") {
                    putJsonObject("start") { put("sheetId",sheet);put("rowIndex",row.number-1);put("columnIndex",col) }
                    put("fields","userEnteredValue")
                    putJsonArray("rows") { addJsonObject { putJsonArray("values") { addJsonObject {
                        if(value!=null) putJsonObject("userEnteredValue") {
                            if(value is Number) put("numberValue",value) else put("stringValue",value.toString())
                        }
                    } } } }
                } }
            }
            if(old.start!=next.start) {
                cell(1,serial(next.start))
                if(raw.str(52).isNotBlank()) {
                    val plan=runCatching { codec.parseToJsonElement(raw.str(52)).jsonObject }.getOrNull()
                    guard(plan?.get("ejercicio")?.jsonPrimitive?.content==old.name &&
                        plan["fecha"]?.jsonPrimitive?.content==old.day.toString(),SESSION_CONFLICT)
                    cell(52,JsonObject(requireNotNull(plan)+("fecha" to JsonPrimitive(next.day.toString()))).toString())
                }
                cell(55,serial(next.start).toInt())
            }
            val oldValues=old.rawValues()
            next.rawValues().forEachIndexed { k,v -> if(v!=oldValues[k]) cell(3+k,v) }
            val prior=old.lanes()
            val current=next.lanes()
            for(slot in 1..8) {
                val a=prior[slot]
                val b=current[slot]
                if(a?.at!=b?.at) {
                    if(a==null) guard(raw.str(35+slot).isBlank(),SESSION_CONFLICT)
                    if(a!=null || (b?.at ?: 0)>0) cell(35+slot,b?.at?.takeIf { it>0 }?.let(::serial))
                }
                if(a?.type!=b?.type && !row.formulas.str(43+slot).startsWith("=")) cell(43+slot,b?.type)
            }
            cell(53,revisedAudit(old,next,raw.str(53)))
            val status=when {
                next.sets.none { it.at>0 } -> "Sin horas"
                raw.str(53).isBlank() -> "Sin trazabilidad"
                raw.str(54) !in listOf("","Válida","Datos corregidos","Sin horas") -> raw.str(54)
                else -> "Datos corregidos"
            }
            if(raw.str(54)!=status) cell(54,status)
        }
    }
    return buildJsonObject { put("requests",requests) }
}
