package pa.gimnasio

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

import java.time.LocalDate
import java.time.DayOfWeek

private val regions=mapOf(
    "chest" to "Pecho","abs" to "Abdomen","obliques" to "Abdomen","biceps" to "Bíceps",
    "triceps" to "Tríceps","front-deltoids" to "Deltoide anterior","back-deltoids" to "Deltoide posterior",
    "quadriceps" to "Cuádriceps","calves" to "Pantorrillas","adductors" to "Aductores",
    "forearm" to "Antebrazos","gluteal" to "Glúteos","upper-back" to "Espalda",
    "lower-back" to "Erectores espinales","trapezius" to "Trapecios","hamstring" to "Femorales"
)
private data class Region(val key:String,val path:Path)
@Composable fun Anatomy(scores:Map<String,Double>,modifier:Modifier) {
    val ctx=LocalContext.current
    val shapes=remember {
        ctx.assets.open("anatomia.txt").bufferedReader().readLines().map { line->
            val path=androidx.core.graphics.PathParser.createPathFromPathData(line.substringAfter(' '))
            Region(line.substringBefore(' '),path.asComposePath())
        }
    }
    val muted=colors.onSurface.copy(alpha=.24f)
    val active=colors.primary
    val description=scores.keys.joinToString(", ")
    Canvas(modifier.semantics { contentDescription="Músculos, $description" }) {
        val scale=size.minDimension/1448
        drawContext.canvas.save()
        drawContext.canvas.translate((size.width-1448*scale)/2,(size.height-1448*scale)/2)
        drawContext.canvas.scale(scale,scale)
        for(region in shapes) {
            val v=maxOf(scores[regions[region.key]]?:0.0,if(region.key.endsWith("deltoids")) scores["Deltoide lateral"]?:0.0 else 0.0)
            drawPath(region.path,when { v>=1 -> active;v>0 -> active.copy(alpha=.42f+.4f*v.toFloat());else -> muted })
        }
        drawContext.canvas.restore()
    }
}

@Composable fun Chart(numbers:List<Double>,unit:String) {
    if(numbers.isEmpty()) { Caption("Aún no hay datos para la gráfica.");return }
    val low=numbers.min()
    val top=numbers.max()
    val primary=colors.primary
    val guide=colors.outlineVariant
    val desc="De "+numbers.first().kgText()+" a "+numbers.last().kgText()+" $unit"
    Canvas(Modifier.fillMaxWidth().height(128.dp).padding(vertical=10.dp,horizontal=5.dp)
        .semantics { contentDescription=desc }) {
        for(i in 0..2) drawLine(guide,Offset(0f,size.height*i/2),Offset(size.width,size.height*i/2),1.dp.toPx())
        val pts=numbers.mapIndexed { i,n ->
            Offset(i*size.width/(numbers.size-1).coerceAtLeast(1),
                size.height*(if(top==low) .5f else ((top-n)/(top-low)).toFloat()))
        }
        pts.zipWithNext { a,b->drawLine(primary,a,b,2.5.dp.toPx(),StrokeCap.Round) }
        pts.forEach { drawCircle(primary,if(it==pts.last()) 4.dp.toPx() else 2.5.dp.toPx(),it) }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Caption("Mín. "+low.kgText()+" $unit")
        Caption("Máx. "+top.kgText()+" $unit")
    }
}

@Composable fun History(s:State) {
    var query by rememberSaveable { mutableStateOf("") }
    val days=remember(s,query) { s.history.asReversed().filter { it.name.contains(query,true) }.groupBy(Entry::day) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=6.dp)) {
        item {
            SearchInput(query,"Buscar ejercicio") { query=it }
            Gap()
            Caption(days.size.toString()+" días con registros")
            if(days.isEmpty()) Text("Sin registros que coincidan.")
        }
        days.forEach { (day,entries)->
            item(key=day.toString()) {
                Gap(20)
                Heading(day.label())
                val times=entries.flatMap { it.sets }.map { it.at }.filter { it>0 }
                val duration=if(times.size<2) "" else ", "+elapsed((times.max()-times.min())/1000)
                Caption(seriesLabel(entries.sumOf { it.sets.size })+", "+entries.sumOf { it.volume }.kgText()+" kg"+duration)
                Gap(8)
            }
            items(entries.reversed()) { row ->
                var open by rememberSaveable(row.name,row.start) { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clickable { open=!open }.padding(vertical=12.dp)) {
                    Text(row.name,style=fonts.bodyLarge,fontWeight=FontWeight.Medium)
                    Caption(row.summary)
                    AnimatedVisibility(open) {
                        Column {
                            Gap()
                            row.sets.forEachIndexed { i,l ->
                                val time=if(l.at==0L) "Sin hora" else clock(l.at)
                                Text("Serie "+(i+1)+", $time, "+l.label)
                            }
                            Caption("Volumen "+row.volume.kgText()+" kg, 1RM est. "+row.rm.kgText()+" kg")
                        }
                    }
                }
                HorizontalDivider(color=colors.outlineVariant)
            }
        }
    }
}
@Composable fun Progress(s:State) {
    val b=s.visible
    var selected by rememberSaveable { mutableStateOf(b.history.lastOrNull()?.name ?: b.catalog.keys.first()) }
    var picker by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var weeks by rememberSaveable { mutableIntStateOf(0) }
    val rows=remember(b,selected) { b.history.filter { it.name==selected } }
    val monday=date().with(DayOfWeek.MONDAY).minusWeeks(weeks.toLong())
    val week=remember(b,monday) { b.history.filter { it.day in monday..monday.plusDays(6) } }
    val muscles=remember(week) { week.flatMap { r ->
        b.catalog[r.name]?.muscles.orEmpty().map { it.key to it.value*r.work.size }
    }.groupBy({it.first},{it.second}).mapValues { it.value.sum() }.entries.sortedByDescending { it.value } }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=6.dp)) {
        item {
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("Ejercicio","Semana","Músculos").forEachIndexed { i,t->FilterChip(page==i,{page=i},{Text(t)}) }
            }
            Gap()
        }
        if(page==0) {
            item {
                Row(Modifier.fillMaxWidth().clickable { picker=true }.heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
                    Heading(selected,Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore,"Elegir ejercicio")
                }
                if(rows.isEmpty()) Caption("Este ejercicio aún no tiene registros.")
                else {
                    Text(rows.maxOf { it.max }.kgText()+" kg",style=fonts.displaySmall,fontWeight=FontWeight.Bold)
                    Caption("Récord de carga en "+rows.size+" registros")
                    Gap(20)
                    Heading("1RM estimado, últimas "+rows.size.coerceAtMost(20)+" sesiones")
                    Chart(rows.takeLast(20).map { it.rm },"kg")
                    Gap(18)
                }
            }
            items(rows.asReversed().take(20)) { row ->
                Gap();Heading(row.day.label());Caption(row.summary);Gap();HorizontalDivider()
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    IconButton({weeks++}) { Icon(Icons.Rounded.ChevronLeft,"Semana anterior") }
                    Heading("Desde el "+monday.label())
                    IconButton({weeks--},enabled=weeks>0) { Icon(Icons.Rounded.ChevronRight,"Semana siguiente") }
                }
                Text(week.map { it.day }.distinct().size.toString()+" días, "+week.sumOf { it.work.size }+" series de trabajo")
                Gap()
                if(week.isEmpty()) Caption("Sin registros esta semana.")
                else if(page==1) {
                    Heading("Volumen total, "+week.sumOf { it.volume }.kgText()+" kg")
                    Gap()
                    week.groupBy { it.day }.forEach { (day,list)->
                        Heading(day.label());Caption(list.size.toString()+" ejercicios, "+list.sumOf { it.volume }.kgText()+" kg");Gap()
                    }
                } else {
                    Anatomy(muscles.associate { it.key to it.value/muscles.first().value },Modifier.fillMaxWidth().height(206.dp))
                    Heading("Series equivalentes")
                    Caption("Incluyen el aporte parcial de cada músculo según Ejercicios.")
                    Gap()
                }
            }
            if(page==2) items(muscles) { group->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(group.key);Text(group.value.fmt())
                }
                LinearProgressIndicator({(group.value/muscles.first().value).toFloat()},Modifier.fillMaxWidth().padding(vertical=9.dp))
            }
        }
    }
    if(picker) Catalog("Ver progreso",b.catalog.values.toList(),{picker=false}) {
        selected=it.name
        picker=false
    }
}
@Composable fun BodyWeight(s:State,db:Store) {
    var weighing by rememberSaveable { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val weights=s.weights
    val recent=weights.lastOrNull()
    val today=date()
    val done=weights.any { date(it.at)==today }
    if(weighing) Sheet({weighing=false}) {
        Heading("Peso de hoy")
        NumberPad(recent?.kg?.fmt().orEmpty(),submit="Guardar") { value,_ ->
            db.logWeight(value)
            weighing=false
            scope.launch { syncWeights(db) }
        }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=8.dp)) {
        item {
            if(recent!=null) {
                val d=date(recent.at)
                Text(recent.kg.kgText()+" kg",style=fonts.displaySmall,fontWeight=FontWeight.Bold)
                Caption("Último pesaje, "+d.label())
                Gap()
                val avg=weights.averageWeek(d)!!
                val prev=weights.averageWeek(d.minusDays(7))
                Heading("Media de 7 días, "+avg.kgText()+" kg")
                if(prev!=null) Caption("Cambio semanal, "+(avg-prev).kgText()+" kg")
                Chart(weights.takeLast(30).map { it.kg },"kg")
                Caption("Últimos "+weights.size.coerceAtMost(30)+" pesajes")
                Gap(18)
            }
            if(!done) Action("Registrar peso") { weighing=true }
            else Text("Pesaje de hoy guardado",color=colors.primary)
            if(s.local.healthQueue.isNotEmpty()) TextButton({scope.launch { syncWeights(db) }}) {
                Text("Reintentar envío a Health Connect")
            }
            Gap(20)
            Heading("Registro de peso")
        }
        items(weights.asReversed()) { weight->
            Row(Modifier.fillMaxWidth().padding(vertical=13.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Caption(date(weight.at).label());Text(weight.kg.kgText()+" kg")
            }
            HorizontalDivider(color=colors.outlineVariant)
        }
    }
}
