package pa.gimnasio

import java.io.*
import java.util.zip.*

// The bundled, immutable openpyxl template has fixed styles and column order.
// Copy every calculation, relationship and chart as supplied, replacing input cells only.
fun exportExcel(book:Book,template:InputStream,out:OutputStream) {
    require(book.history.size<=2500 && book.weights.size<=999) { "La plantilla de Excel está llena." }
    ZipInputStream(template.buffered()).use { src->
        ZipOutputStream(out.buffered()).use { dest->
            var filled=0
            while(true) {
                val part=src.nextEntry ?: break
                dest.putNextEntry(ZipEntry(part.name))
                when(part.name) {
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
                                    val name=row.name.replace("&","&amp;").replace("<","&lt;").replace(">","&gt;")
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
