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
    val ui=LocalUi.current
    val description=scores.keys.joinToString(", ") { ui.name(it) }
    Canvas(modifier.semantics { contentDescription=ui("Músculos, $description","Muscles, $description") }) {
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
    val ui=LocalUi.current
    if(numbers.isEmpty()) { Caption(ui("Aún no hay datos para la gráfica.","No data for this chart yet."));return }
    val low=numbers.min()
    val top=numbers.max()
    val primary=colors.primary
    val guide=colors.outlineVariant
    val desc=ui("De ","From ")+ui.kg(numbers.first())+ui(" a "," to ")+ui.kg(numbers.last())+" $unit"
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
        Caption(ui("Mín. ","Min. ")+ui.kg(low)+" $unit")
        Caption(ui("Máx. ","Max. ")+ui.kg(top)+" $unit")
    }
}

@Composable fun History(s:State,db:Store) {
    val ui=LocalUi.current
    var query by rememberSaveable { mutableStateOf("") }
    val all=remember(s.history,s.logs) { sessions(s.history,s.logs) }
    val today=historyToday()
    val visits=remember(all,today,s.local.frequency,s.local.manualVisits) {
        attendance(all.keys,today,s.local.frequency,s.local.manualVisits)
    }
    var dateFilter by rememberSaveable { mutableStateOf<Long?>(null) }
    val selected=dateFilter?.let(LocalDate::ofEpochDay)?.takeIf { it in all }
    androidx.activity.compose.BackHandler(enabled=selected!=null) { dateFilter=null }
    val days=remember(all,query,ui,selected) {
        all.filterKeys { selected==null || it==selected }.mapValues { (_,list) -> list.filter { w->w.rows.any { ui.matches(it.name,query) } } }
            .filterValues { it.isNotEmpty() }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=6.dp)) {
        item(key="attendance") {
            AttendanceCard(visits,selected,mark=db::setVisit,change={ n -> db.edit { it.copy(frequency=n) } }) { day ->
                dateFilter=if(day==selected) null else day.toEpochDay()
                query=""
            }
            Gap()
        }
        item(key="search") {
            if(selected!=null) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Heading(ui.date(selected),Modifier.weight(1f))
                    TextButton({dateFilter=null}) { Text(ui("Ver todo","Show all")) }
                }
            } else SearchInput(query,ui("Buscar ejercicio","Search exercises")) { query=it }
            Gap(6)
            if(days.isEmpty()) Caption(ui("Sin sesiones que coincidan.","No matching workouts."))
        }
        days.forEach { (day,list) ->
            if(selected==null) item(key=day.toString()) {
                Gap(14)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(ui.date(day),style=fonts.titleMedium,color=colors.primary,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.width(12.dp))
                    HorizontalDivider(Modifier.weight(1f),color=colors.outlineVariant)
                }
                Gap(8)
            }
            items(list,key={if(selected==null) it.start else "date-${it.start}"}) { session ->
                HistoryCard(session,s.book.catalog,query,selected!=null || session.start==all.values.first().first().start)
                Gap(8)
            }
        }
    }
}

@Composable private fun HistoryCard(session:HistorySession,catalog:Map<String,Exercise>,query:String,latest:Boolean) {
    val ui=LocalUi.current
    val alpha=LocalAlpha.current
    var expanded by rememberSaveable(query,latest) { mutableStateOf(latest || query.isNotBlank()) }
    val rows=session.rows
    val shown=remember(session,query,alpha,ui) { ui.ordered(rows.filter { ui.matches(it.name,query) },alpha) { it.name } }
    val title=session.title?.let(ui::name) ?: rows.mapNotNull { row ->
        // Imported dates can have no time or recorded plan.
        catalog[row.name]?.group?.let(ui::name)
    }.distinct().take(3).joinToString(", ").ifEmpty { ui("Entrenamiento","Workout") }
    Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainer) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { expanded=!expanded }.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(title)
                    Gap(4)
                    Caption(listOfNotNull(ui.exercises(rows.size),ui.sets(rows.sumOf { it.sets.size }),
                        session.duration?.let { elapsed(it) }).joinToString(", "))
                    if(!expanded && query.isNotBlank()) Caption(shown.joinToString("\n") { it.name })
                }
                Icon(if(expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    ui("Detalles de sesión","Workout details"))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(horizontal=16.dp)) {
                    shown.forEach { row ->
                        HorizontalDivider(color=colors.outlineVariant)
                        Column(Modifier.fillMaxWidth().padding(vertical=14.dp)) {
                            Text(row.name,Modifier.semantics { heading() },fontWeight=FontWeight.SemiBold)
                            Gap(4)
                            val sets=row.historySets(ui)
                            val timed=sets.any { it.time!=null }
                            sets.forEachIndexed { i,set ->
                                val gap=session.interval(row.name,i)
                                if(gap!=null && gap.previous!=row.name) {
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                        Caption((if(gap.untilOpen) ui("Cambio desde ","Switch from ") else ui("Desde la serie de ","Since set of "))+
                                            gap.previous,Modifier.weight(1f))
                                        Caption(elapsed(gap.seconds))
                                    }
                                }
                                Row(Modifier.fillMaxWidth().padding(vertical=3.dp).semantics(mergeDescendants=true) {},
                                    verticalAlignment=Alignment.CenterVertically) {
                                    Text(set.label,Modifier.weight(1f),style=fonts.bodyMedium,color=colors.onSurfaceVariant)
                                    Text(set.load,Modifier.weight(1.2f),style=fonts.bodyMedium,fontWeight=FontWeight.Medium)
                                    Text(set.reps,Modifier.weight(1f),style=fonts.bodyMedium)
                                    if(timed) Text(set.time.orEmpty(),Modifier.weight(.75f),style=fonts.bodyMedium,
                                        color=colors.onSurfaceVariant,textAlign=androidx.compose.ui.text.style.TextAlign.End)
                                }
                            }
                            Gap(6)
                            val intervals=session.withinExerciseIntervals(row)
                            if(intervals.isNotEmpty()) {
                                Caption(ui("Entre registros, ","Between entries, ")+intervals.joinToString(", "))
                                Gap(4)
                            }
                            if(row.sets.any { !it.missingKg }) {
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                    val space="\u00a0"
                                    Caption(ui("Volumen ","Volume ")+ui.kg(row.volume)+space+"kg",Modifier.weight(1.1f))
                                    Text(ui("1RM est. ","Est. 1RM ")+ui.kg(row.rm)+space+"kg",Modifier.weight(1f),
                                        color=colors.onSurfaceVariant,style=fonts.bodyMedium,
                                        textAlign=androidx.compose.ui.text.style.TextAlign.End)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable fun Progress(s:State) {
    val ui=LocalUi.current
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
                listOf(ui("Ejercicio","Exercise"),ui("Semana","Week"),ui("Músculos","Muscles")).forEachIndexed { i,t->FilterChip(page==i,{page=i},{Text(t)}) }
            }
            Gap()
        }
        if(page==0) {
            item {
                Row(Modifier.fillMaxWidth().clickable { picker=true }.heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
                    Heading(selected,Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore,ui("Elegir ejercicio","Choose exercise"))
                }
                if(rows.isEmpty()) Caption(ui("Este ejercicio aún no tiene registros.","No entries for this exercise yet."))
                else {
                    Text(ui.kg(rows.maxOf { it.max })+" kg",style=fonts.displaySmall,fontWeight=FontWeight.Bold)
                    Caption(ui("Récord de carga en ","Max weight across ")+rows.size+ui(" registros"," entries"))
                    Gap(20)
                    Heading(ui("1RM estimado, últimas ","Estimated 1RM, last ")+rows.size.coerceAtMost(20)+ui(" sesiones"," workouts"))
                    Chart(rows.takeLast(20).map { it.rm },"kg")
                    Gap(18)
                }
            }
            items(rows.asReversed().take(20)) { row ->
                Gap();Heading(ui.date(row.day));SetSummary(row);Gap();HorizontalDivider()
            }
        } else {
            item {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                    IconButton({weeks++}) { Icon(Icons.Rounded.ChevronLeft,ui("Semana anterior","Previous week")) }
                    Heading(ui("Desde el ","From ")+ui.date(monday))
                    IconButton({weeks--},enabled=weeks>0) { Icon(Icons.Rounded.ChevronRight,ui("Semana siguiente","Next week")) }
                }
                Text(week.map { it.day }.distinct().size.toString()+ui(" días, "," days, ")+week.sumOf { it.work.size }+ui(" series de trabajo"," working sets"))
                Gap()
                if(week.isEmpty()) Caption(ui("Sin registros esta semana.","No entries this week."))
                else if(page==1) {
                    Heading(ui("Volumen total, ","Total volume, ")+ui.kg(week.sumOf { it.volume })+" kg")
                    Gap()
                    week.groupBy { it.day }.toSortedMap(reverseOrder()).forEach { (day,list)->
                        Heading(ui.date(day));Caption(list.size.toString()+ui(" ejercicios, "," exercises, ")+ui.kg(list.sumOf { it.volume })+" kg");Gap()
                    }
                } else {
                    Anatomy(muscles.associate { it.key to it.value/muscles.first().value },Modifier.fillMaxWidth().height(206.dp))
                    Heading(ui("Series equivalentes","Equivalent sets"))
                    Caption(ui("Incluyen el aporte parcial de cada músculo según Ejercicios.","Includes partial contributions from each muscle."))
                    Gap()
                }
            }
            if(page==2) items(muscles) { group->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Text(ui.name(group.key));Text(group.value.fmt())
                }
                LinearProgressIndicator({(group.value/muscles.first().value).toFloat()},Modifier.fillMaxWidth().padding(vertical=9.dp))
            }
        }
    }
    if(picker) Catalog(ui("Ver progreso","View progress"),b.catalog.values.toList(),{picker=false}) {
        selected=it.name
        picker=false
    }
}
@Composable fun BodyWeight(s:State,db:Store) {
    val ui=LocalUi.current
    var weighing by rememberSaveable { mutableStateOf(false) }
    val scope=rememberCoroutineScope()
    val weights=s.weights
    val recent=weights.lastOrNull()
    val today=date()
    val done=weights.any { date(it.at)==today }
    if(weighing) Sheet({weighing=false}) {
        Heading(ui("Peso de hoy","Today’s weight"))
        NumberPad(recent?.kg?.fmt().orEmpty(),submit=ui("Guardar","Save")) { value,_ ->
            db.logWeight(value)
            weighing=false
            scope.launch { syncWeights(db) }
        }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=8.dp)) {
        item {
            if(recent!=null) {
                val d=date(recent.at)
                Text(ui.kg(recent.kg)+" kg",style=fonts.displaySmall,fontWeight=FontWeight.Bold)
                Caption(ui("Último pesaje, ","Last weigh-in, ")+ui.date(d))
                Gap()
                val avg=weights.averageWeek(d)!!
                val prev=weights.averageWeek(d.minusDays(7))
                Heading(ui("Media de 7 días, ","7-day average, ")+ui.kg(avg)+" kg")
                if(prev!=null) Caption(ui("Cambio semanal, ","Weekly change, ")+ui.kg((avg-prev))+" kg")
                Chart(weights.takeLast(30).map { it.kg },"kg")
                Caption(ui("Últimos ","Last ")+weights.size.coerceAtMost(30)+ui(" pesajes"," weigh-ins"))
                Gap(18)
            }
            if(!done) Action(ui("Registrar peso","Log weight")) { weighing=true }
            else Text(ui("Pesaje de hoy guardado","Today’s weight saved"),color=colors.primary)
            if(s.local.healthQueue.isNotEmpty()) TextButton({scope.launch { syncWeights(db) }}) {
                Text(ui("Reintentar envío a Health Connect","Retry Health Connect"))
            }
            Gap(20)
            Heading(ui("Registro de peso","Weight history"))
        }
        items(weights.asReversed()) { weight->
            Row(Modifier.fillMaxWidth().padding(vertical=13.dp),horizontalArrangement=Arrangement.SpaceBetween) {
                Caption(ui.date(date(weight.at)));Text(ui.kg(weight.kg)+" kg")
            }
            HorizontalDivider(color=colors.outlineVariant)
        }
    }
}
