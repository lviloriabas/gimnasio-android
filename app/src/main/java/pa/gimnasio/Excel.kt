package pa.gimnasio

import java.io.*
import java.util.zip.*

// The weekly report and data validation use eight broad buckets, unlike the detailed app map.
fun Exercise.weeklyGroup()=when(group) {
    "Deltoide anterior","Deltoide lateral","Deltoide posterior" -> "Hombros"
    "Trapecios","Erectores espinales" -> "Espalda"
    "Bíceps","Tríceps" -> "Brazos"
    "Cuádriceps","Femorales","Glúteos","Aductores" -> "Piernas"
    else -> group
}

private fun String.xmlText()=replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")

// Keep columns E:M, including the template's row-relative formulas, byte for byte.
internal fun catalogXml(book:Book,xml:String):String {
    val collator=java.text.Collator.getInstance(java.util.Locale.forLanguageTag("es"))
    val catalog=book.catalog.values.sortedWith { a,b -> collator.compare(a.name,b.name) }
    require(catalog.size in 1..299 && book.history.all { it.name in book.catalog })
    val out=StringBuilder(xml.length)
    var from=0
    for(i in 2..300) {
        val tag="<row r=\"$i\">"
        val row=xml.indexOf(tag,from)
        val formulas=xml.indexOf("<c r=\"E$i\"",row)
        check(row>=0 && formulas in row until xml.indexOf("</row>",row))
        out.append(xml,from,row+tag.length)
        val ex=catalog.getOrNull(i-2)
        if(ex!=null) {
            out.append("<c r=\"A$i\" t=\"inlineStr\"><is><t>${ex.name.xmlText()}</t></is></c>")
            out.append("<c r=\"B$i\" s=\"32\" t=\"inlineStr\"><is><t>${ex.weeklyGroup().xmlText()}</t></is></c>")
            out.append("<c r=\"C$i\" s=\"32\" t=\"n\"><v>${ex.low}</v></c>")
            out.append("<c r=\"D$i\" s=\"32\" t=\"n\"><v>${ex.step}</v></c>")
        } else for(col in 'B'..'D') out.append("<c r=\"$col$i\" s=\"32\" t=\"n\"></c>")
        from=formulas
    }
    return out.append(xml,from,xml.length).toString()
}

// The bundled, immutable openpyxl template has fixed styles and column order.
// Copy every calculation, relationship and chart as supplied, replacing input cells only.
fun exportExcel(book:Book,template:InputStream,out:OutputStream) {
    require(book.history.size<=2500 && book.weights.size<=999) { "La plantilla de la hoja de cálculo está llena." }
    ZipInputStream(template.buffered()).use { src->
        ZipOutputStream(out.buffered()).use { dest->
            var filled=0
            while(true) {
                val part=src.nextEntry ?: break
                dest.putNextEntry(ZipEntry(part.name))
                when(part.name) {
                    "xl/worksheets/sheet2.xml" -> {
                        val routine=src.readBytes().toString(Charsets.UTF_8)
                        val updated=if("Remo en máquina (discos, dos manos)" in book.catalog)
                            routine.replace("Remo en m&#225;quina (peso libre, dos manos)","Remo en m&#225;quina (discos, dos manos)")
                            else routine
                        dest.write(updated.toByteArray())
                    }
                    "xl/worksheets/sheet7.xml" ->
                        dest.write(catalogXml(book,src.readBytes().toString(Charsets.UTF_8)).toByteArray())
                    "xl/worksheets/sheet3.xml","xl/worksheets/sheet4.xml" -> {
                        val history=part.name.endsWith("3.xml")
                        val text=src.readBytes().toString(Charsets.UTF_8)
                        val writer=dest.bufferedWriter()
                        val first=if(history) 3 else 2
                        val last=if(history) 2502 else 1000
                        var at=0
                        for(i in first..last) {
                            val marker="<row r=\"$i\">"
                            val start=text.indexOf(marker,at)
                            check(start>=0)
                            writer.append(text,at,start+marker.length)
                            val c=text.indexOf("<c r=\"C$i\"",start)
                            val end=text.indexOf("</row>",start)
                            check(c in start until end)
                            fun number(col:Char,style:Int,n:Number?) {
                                writer.append("<c r=\"$col$i\" s=\"$style\" t=\"n\">")
                                if(n!=null) writer.append("<v>$n</v>")
                                writer.append("</c>")
                            }
                            if(history) {
                                val row=book.history.getOrNull(i-first)
                                if(row!=null) {
                                    val name=row.name.xmlText()
                                    writer.append("<c r=\"A$i\" t=\"inlineStr\"><is><t>$name</t></is></c>")
                                }
                                number('B',29,row?.let { serial(it.start).toInt() })
                                val d=text.indexOf("<c r=\"D$i\"",c)
                                at=text.indexOf("<c r=\"T$i\"",d)
                                check(d in c until end && at in d until end)
                                writer.append(text,c,d)
                                repeat(8) { j ->
                                    val set=row?.sets?.getOrNull(j)
                                    val raw=row?.cells.orEmpty()
                                    number('D'+2*j,30,if(raw.isEmpty()) set?.kg else raw[2*j])
                                    number('E'+2*j,31,if(raw.isEmpty()) set?.reps else raw[2*j+1])
                                }
                            } else {
                                val r=book.weights.getOrNull(i-first)
                                number('A',29,r?.let { serial(it.at).toInt() })
                                number('B',34,r?.kg)
                                at=c
                            }
                        }
                        writer.append(text,at,text.length)
                        writer.flush()
                        filled++
                    }
                    else -> src.copyTo(dest)
                }
                dest.closeEntry()
            }
            check(filled==2)
        }
    }
}
