package pa.gimnasio

import android.accounts.Account
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.common.api.Scope
import kotlinx.serialization.json.*
import java.io.IOException
import java.net.*
import javax.net.ssl.HttpsURLConnection

fun permissions(email:String,drive:Boolean):AuthorizationRequest = AuthorizationRequest.builder()
    .setAccount(Account(email,"com.google"))
    .setRequestedScopes(buildList {
        add(Scope("https://www.googleapis.com/auth/spreadsheets"))
        if(drive) add(Scope("https://www.googleapis.com/auth/drive.appdata"))
    }).build()

private fun escape(s:String)=URLEncoder.encode(s,"UTF-8")
class HttpIssue(val status:Int):IOException("HTTP $status")
class Google(private val token:String, val id:String) {
    init { require(id.matches(Regex("[A-Za-z0-9_-]{20,120}"))) }
    private val base="https://sheets.googleapis.com/v4/spreadsheets/$id"
    private val drive="https://www.googleapis.com/drive/v3/files"
    private fun call(url:String, payload:String?=null,type:String="application/json"):JsonObject {
        val c=URL(url).openConnection() as HttpsURLConnection
        try {
            c.instanceFollowRedirects=false
            c.connectTimeout=12000
            c.readTimeout=45000
            c.setRequestProperty("Authorization","Bearer $token")
            if(payload!=null) {
                c.doOutput=true
                c.requestMethod="POST"
                c.setRequestProperty("Content-Type",type)
                c.outputStream.use { it.write(payload.toByteArray()) }
            }
            if(c.responseCode !in 200..299) throw HttpIssue(c.responseCode)
            return codec.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() }).jsonObject
        } finally { c.disconnect() }
    }

    private fun read(vararg ranges:String,formula:Boolean=false):List<Grid> {
        val path=ranges.joinToString("&") { "ranges="+escape(it) }
        val format=if(formula) "FORMULA" else "UNFORMATTED_VALUE"
        return call("$base/values:batchGet?valueRenderOption=$format&$path")
            .getValue("valueRanges").jsonArray.map { range ->
                range.jsonObject["values"]?.jsonArray?.map { it.jsonArray }.orEmpty()
            }.also { guard(it.size==ranges.size) }
    }

    fun reviewWeights(day:java.time.LocalDate):List<Weight> =
        read("Peso!A2:B1000").single().mapNotNull { row ->
            val stamp=fromSerial(row.num(0) ?: return@mapNotNull null)
            if(date(stamp)!=day) return@mapNotNull null
            val kg=row.num(1)
            guard(kg!=null && kg>0)
            Weight(stamp,requireNotNull(kg))
        }

    fun pull():Book {
        val meta=call("$base?fields=properties(timeZone),sheets(properties(sheetId,title,gridProperties))")
        guard(meta["properties"]?.jsonObject?.get("timeZone")?.jsonPrimitive?.content=="America/Bogota")
        val tabs=meta.getValue("sheets").jsonArray.map { it.jsonObject.getValue("properties").jsonObject }
            .associateBy { it.getValue("title").jsonPrimitive.content }
        for((name,key) in mapOf("Historial" to 1400248448,"Peso" to 547900608,"Motor Historial" to 26121714)) {
            guard(tabs[name]?.get("sheetId")?.jsonPrimitive?.int==key,"La hoja no corresponde a Gimnasio (mejorado).")
        }
        val v=read("Historial!A2:BD2","Peso!A1:B1","Rutina!A1:B141","Ejercicios!A1:AJ299",
            "Historial!A3:S2502","Historial!AK3:BA2502","Peso!A2:B1000","Recordatorios!A1:A69")
        val h=v[0].first()
        guard(h.str(0)=="Ejercicio" && h.str(1)=="Fecha" && h.str(3)=="kg" && h.str(18)=="Reps" &&
            h.str(36)=="Hora serie 1" && h.str(52)=="Plan de trabajo capturado" &&
            h.str(55)=="Día auditado" && v[1].first().str(1)=="Peso (kg)")
        return parseBook(buildJsonObject {
            put("id",id)
            listOf("plan","ex","a","b","weight").forEachIndexed { i,s->put(s,JsonArray(v[i+2])) }
            put("tips",JsonArray(v[7].map { JsonPrimitive(it.str(0)) }))
        })
    }

    private fun metadata(key:Int):JsonObject?=try { call("$base/developerMetadata/$key") }
        catch(e:HttpIssue) { if(e.status==404) null else throw e }

    private fun receipt(c:Change, tab:String, sheet:Int, count:Int):Destination? {
        val m=metadata(markerId(c.id)) ?: return null
        guard(m["metadataValue"]?.jsonPrimitive?.content==c.id && m["metadataKey"]?.jsonPrimitive?.content=="pa.gimnasio")
        val pos=m.getValue("location").jsonObject.getValue("dimensionRange").jsonObject
        guard(pos.getValue("sheetId").jsonPrimitive.int==sheet)
        return Destination(tab,sheet,pos.getValue("startIndex").jsonPrimitive.int+1,count)
    }
    private fun publishCorrection(c:Change,edit:SessionRevision) {
        if(receipt(c,"Historial",1400248448,1)!=null) return
        val dates=read("Historial!A3:B2502").single()
        if(edit.from!=edit.to) guard(dates.none { it.num(1)?.let(::fromSerial)==edit.to && it.str(0).isNotBlank() },SESSION_CONFLICT)
        val numbers=dates.indices.filter { dates[it].num(1)?.let(::fromSerial)==edit.from && dates[it].str(0).isNotBlank() }
            .map { it+3 }
        guard(numbers.isNotEmpty(),SESSION_CONFLICT)
        val rows=numbers.chunked(25).flatMap { group ->
            val ranges=group.map { "Historial!A$it:BD$it" }.toTypedArray()
            val values=read(*ranges)
            val formulas=read(*ranges,formula=true)
            group.mapIndexedNotNull { i,n ->
                val row=values[i].firstOrNull() ?: throw Conflict(SESSION_CONFLICT)
                if(parsedEntry(row,JsonArray(row.drop(36)))==null) null
                else HistoryCellRow(n,row,formulas[i].firstOrNull() ?: throw Conflict(SESSION_CONFLICT))
            }
        }
        call("$base:batchUpdate",sessionPatch(c,rows).toString())
    }

    fun publish(c:Change,book:Book) {
        c.correction?.let { publishCorrection(c,it);return }
        val w=c.session
        val tab=if(w==null) "Peso" else "Historial"
        val sheet=if(w==null) 547900608 else 1400248448
        val n=w?.rows?.size ?: 1
        val previous=receipt(c,tab,sheet,n)
        // A later queued edit may have replaced a value whose receipt already exists.
        // The worker verifies the final values of each affected day after the batch.
        if(previous!=null) return
        val edit=c.revision
        if(edit!=null) {
            val pos=weightRevisionRow(read("Peso!A2:B1000",formula=true).single(),edit)
            val release=edit.replacement==null && isWeightReservation(metadata(weightMarker(pos)),sheet,pos)
            val row=read("Peso!A$pos:D$pos",formula=true).single().firstOrNull() ?: throw Conflict(SHEET_WEIGHT_CHANGED,edit.day)
            checkWeightRow(row,edit)
            call("$base:batchUpdate",batch(c,Destination(tab,sheet,pos,1),release).toString())
            return
        }
        if(w==null) {
            val p=weightPlacement(read("Peso!A2:B1000",formula=true).single(),requireNotNull(c.weight),c.beside)
            val pos=p.row
            val free=read("Peso!A$pos:D$pos",formula=true).single().first()
            guard(free.str(0)=="" && free.str(1)=="" && free.str(2).startsWith("=") && free.str(3).startsWith("="))
            call("$base:batchUpdate",weightBatch(c,Destination(tab,sheet,pos,1),p).toString())
            return
        }
        val d=run {
            val start=run {
                guard(w.rows.all { it.name in book.catalog },"Hay ejercicios que ya no existen en Sheets.")
                guard(book.history.none { it.day==date(w.start) && it.name in w.rows.map(Entry::name) },
                    "Ya hay ejercicios de esta sesión en Sheets. Revisa la posible duplicación.")
                val (ab,flags)=read("Historial!A1714:B2502","Historial!BH1714:BH2502")
                val pos=historySlot(ab,flags,w)
                val area="Historial!A$pos:BD"+(pos+8)
                checkBlock(read(area).single(),read(area,formula=true).single())
                pos
            }
            Destination(tab,sheet,start,n).also { call("$base:batchUpdate",batch(c,it).toString()) }
        }
        val end="BD"
        val rows=read("$tab!A"+d.first+":" + end + (d.first+n-1)).single()
        guard(verified(c,rows),"El envío necesita revisión. Se conservaron los datos locales sin repetirlo.")
    }

    // A full snapshot is independent from the Sheets queue. Keep the newest two.
    private fun copies():List<JsonObject> {
        val query=escape("name = 'gym-$id.json' and trashed = false")
        return call("$drive?spaces=appDataFolder&q=$query&orderBy=createdTime%20desc&fields=files(id,createdTime)")
            .getValue("files").jsonArray.map { it.jsonObject }
    }
    fun backup(data:Archive) {
        val boundary="gym"+java.util.UUID.randomUUID()
        val meta="""{"name":"gym-$id.json","parents":["appDataFolder"]}"""
        val body=listOf(meta,codec.encodeToString(data)).joinToString("") {
            "--$boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n$it\r\n"
        }+"--$boundary--\r\n"
        val created=call("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart",body,
            "multipart/related; boundary=$boundary").getValue("id").jsonPrimitive.content
        require(created.matches(Regex("[A-Za-z0-9_-]+")))
        // Do not rotate the two previous copies until the new file can be opened.
        val check=codec.decodeFromJsonElement<Archive>(call("$drive/$created?alt=media")).checked()
        if(check!=data) throw IOException("Drive verification failed")
        copies().drop(2).forEach { file ->
            val key=file.getValue("id").jsonPrimitive.content
            require(key.matches(Regex("[A-Za-z0-9_-]+")))
            val c=URL("$drive/$key").openConnection() as HttpsURLConnection
            try {
                c.requestMethod="DELETE"; c.instanceFollowRedirects=false
                c.setRequestProperty("Authorization","Bearer $token")
                c.connectTimeout=12000; c.readTimeout=20000
                if(c.responseCode !in 200..299) throw HttpIssue(c.responseCode)
            } finally { c.disconnect() }
        }
    }
    fun restore():Archive {
        val key=copies().firstOrNull()?.getValue("id")?.jsonPrimitive?.content ?: throw Conflict("No hay copias para esta hoja.")
        require(key.matches(Regex("[A-Za-z0-9_-]+")))
        val saved=codec.decodeFromJsonElement<Archive>(call("$drive/$key?alt=media"))
        guard(saved.book.id==id)
        return saved
    }
}
