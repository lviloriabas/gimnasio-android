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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

import java.time.LocalDate

private val regions=mapOf(
    "chest" to "Pecho","abs" to "Abdomen","obliques" to "Abdomen","biceps" to "Bíceps",
    "triceps" to "Tríceps","front-deltoids" to "Deltoide anterior","back-deltoids" to "Deltoide posterior",
    "quadriceps" to "Cuádriceps","calves" to "Pantorrillas","adductors" to "Aductores",
    "forearm" to "Antebrazos","gluteal" to "Glúteos","upper-back" to "Espalda",
    "lower-back" to "Erectores espinales","trapezius" to "Trapecios","hamstring" to "Femorales"
)
private data class Region(val key:String,val path:Path)
@Volatile private var cachedRegions:List<Region>?=null
@Synchronized private fun loadRegions(assets:android.content.res.AssetManager):List<Region> =
    cachedRegions ?: assets.open("anatomy.txt").bufferedReader().useLines { lines ->
        lines.map { line ->
            val path=androidx.core.graphics.PathParser.createPathFromPathData(line.substringAfter(' '))
            Region(line.substringBefore(' '),path.asComposePath())
        }.toList()
    }.also { cachedRegions=it }

@Composable fun Anatomy(scores:Map<String,Double>,modifier:Modifier,volumeScale:Boolean=false) {
    val assets=LocalContext.current.assets
    val shapes by produceState(cachedRegions.orEmpty(),assets) {
        if(value.isEmpty()) value=withContext(Dispatchers.IO) { loadRegions(assets) }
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
            drawPath(region.path,when {
                v<=0 -> muted
                volumeScale -> active.copy(alpha=weeklyAlpha(v))
                v>=1 -> active
                else -> active.copy(alpha=.42f+.4f*v.toFloat())
            })
        }
        drawContext.canvas.restore()
    }
}

@Composable fun History(s:State,db:Store,dateFilter:Long?,selectDate:(Long?)->Unit,repeated:()->Unit,edit:(HistorySession)->Unit) {
    val ui=LocalUi.current
    var repeating by rememberSaveable { mutableStateOf<Long?>(null) }
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    detail?.let { name ->
        HistoryProgress(name,s,db) { detail=null }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val all=remember(s.history,s.logs,s.book.sessionTitles,s.local.pending) { s.workoutHistory() }
    repeating?.let { start ->
        val source=all[date(start)]?.firstOrNull { it.start==start }
        val copy=source?.let { s.repeatWorkout(it) }
        if(copy==null) Sheet({repeating=null}) {
            Heading(ui("No se puede repetir","Cannot repeat workout"))
            Caption(if(s.local.draft!=null) ui("Finaliza o cancela la sesión en curso.",
                "Finish or cancel your current workout.")
                else ui("Faltan ejercicios del catálogo, no hay series de trabajo o se supera el límite de series.",
                    "Exercises are missing, there are no working sets or the set limit was exceeded."))
            Action(ui("Cerrar","Close")) { repeating=null }
        } else Confirm(ui("¿Repetir entrenamiento?","Repeat workout?"),
            ui("Vas a repetir ","You’ll repeat ")+ui.sets(copy.rows.sumOf { it.target })+
                ui(" de "," across ")+ui.exercises(copy.rows.size)+
                ui(". Las series empezarán sin marcar.",". All sets will start unchecked."),
            ui("Empezar","Start"),{repeating=null}) {
            db.update { it.startRepeat(source) }
            if(db.state.value.local.draft?.repeatFrom==start) repeated()
        }
    }
    val today=historyToday()
    val visits=remember(all,today,s.local.frequency,s.local.manualVisits,ui.sundayFirst) {
        attendance(all.keys,today,s.local.frequency,s.local.manualVisits,ui.sundayFirst)
    }
    val selected=dateFilter?.let(LocalDate::ofEpochDay)?.takeIf { it in all }
    val index=remember(s.history) { lazy { ExerciseSearch(s.history.map { it.name }) } }
    val matches=remember(index,query) { if(query.isBlank()) null else index.value.matches(query) }
    val weeklyRows=remember(s.history,ui.sundayFirst) {
        s.history.groupBy { it.day.startOfWeek(ui.sundayFirst) }
    }
    val days=remember(all,matches,selected) {
        val byDay=if(selected==null) all else all.filterKeys { it==selected }
        if(matches==null) byDay else byDay.mapValues { (_,list) ->
            list.filter { w -> w.rows.any { it.name in matches } }
        }.filterValues { it.isNotEmpty() }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=6.dp)) {
        item(key="attendance") {
            AttendanceCard(visits,selected,mark=db::setVisit,change={ n -> db.edit { it.copy(frequency=n) } }) { day ->
                selectDate(if(day==selected) null else day.toEpochDay())
                query=""
            }
            Gap()
        }
        item(key="search") {
            if(selected!=null) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Heading(ui.namedDate(selected),Modifier.weight(1f))
                    TextButton({selectDate(null)}) { Text(ui("Ver todo","Show all")) }
                }
            } else SearchInput(query,ui("Buscar ejercicio","Search exercises")) { query=it }
            Gap(6)
            if(days.isEmpty()) Caption(if(query.isNotBlank()) ui("Sin sesiones que coincidan.","No matching workouts.") else ui("Aún no hay sesiones guardadas.","No saved workouts yet."))
        }
        var precedingWeek:LocalDate?=null
        days.forEach { (day,list) ->
            val week=day.startOfWeek(ui.sundayFirst)
            if(selected==null && week!=precedingWeek) {
                precedingWeek=week
                item(key="week-$week") {
                    Gap(28)
                    Text(ui.historyWeek(week),
                        Modifier.fillMaxWidth().semantics { heading() },
                        style=fonts.titleLarge.copy(lineBreak=LineBreak.Heading),
                        textAlign=TextAlign.Start,color=colors.primary,fontWeight=FontWeight.Bold)
                    if(matches==null) {
                        val rows=weeklyRows[week].orEmpty()
                        val totals=remember(rows,s.catalog) { equivalentSets(rows,s.catalog) }
                        if(totals.isNotEmpty()) WeeklyAnatomy(totals)
                    }
                }
            }
            if(selected==null) item(key=day.toString()) {
                Gap(16)
                Text(ui.namedDate(day),Modifier.semantics { heading() },
                    style=fonts.labelLarge,color=colors.onSurfaceVariant)
                Gap(8)
            }
            items(list,key={if(selected==null) it.start else "date-${it.start}"}) { session ->
                HistoryCard(session,s.catalog,query,matches,selected!=null,
                    repeat={repeating=session.start},showProgress={detail=it}) { edit(session) }
                Gap(8)
            }
        }
    }
}

// The editor, previous sets and the large-text history layout use labeled rows.
@Composable internal fun SetLine(set:HistorySet,stacked:Boolean,showTime:Boolean=false) {
    val gap=Arrangement.spacedBy(12.dp)
    val ink=colors.onSurfaceVariant
    val body=fonts.bodyMedium
    val line=Modifier.fillMaxWidth().semantics(mergeDescendants=true) {}.padding(vertical=3.dp)
    @Composable fun RowScope.values() {
        Text(set.load,Modifier.weight(1.15f),style=body,fontWeight=FontWeight.Medium,
            textAlign=if(stacked) TextAlign.Start else TextAlign.End)
        Text(set.reps,Modifier.weight(1.3f),style=body,textAlign=TextAlign.End)
    }
    if(stacked) Column(line) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=gap) {
            Text(set.label,Modifier.weight(1f),style=body,color=ink)
            if(showTime && set.time!=null) Text(set.time,style=body,color=ink)
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=gap) { values() }
    } else Row(line,horizontalArrangement=gap,verticalAlignment=Alignment.CenterVertically) {
        Text(set.label,Modifier.weight(.85f),style=body,color=ink)
        values()
    }
}

@Composable private fun ExerciseChanges(session:HistorySession) {
    val ui=LocalUi.current
    val changes=remember(session) { session.changesOfExercise() }
    if(changes.isEmpty()) return
    Gap(8)
    Heading(ui("Cambios de ejercicio","Exercise changes"))
    changes.forEach { (event,gap) ->
        Gap(12)
        val destination=event.exercise
        val description=if(gap.untilOpen)
            ui("De ${gap.previous} hasta abrir $destination","From ${gap.previous} until opening $destination")
        else ui("De ${gap.previous} a $destination","From ${gap.previous} to $destination")
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true) {},
            horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(description,style=fonts.bodyMedium)
                Caption(if(gap.untilOpen) ui("Desde la última serie","Since the last saved set")
                    else ui("Entre series","Between sets"))
            }
            Text(elapsed(gap.seconds),style=fonts.labelLarge)
        }
    }
    Gap(16)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun HistoryCard(session:HistorySession,catalog:Map<String,Exercise>,query:String,matches:Set<String>?,selectedDay:Boolean,repeat:()->Unit,showProgress:(String)->Unit,edit:()->Unit) {
    val ui=LocalUi.current
    val alpha=LocalAlpha.current
    var expanded by rememberSaveable(query,selectedDay) { mutableStateOf(selectedDay || query.isNotBlank()) }
    val rows=session.rows
    val shown=remember(session,matches,alpha,ui) { ui.ordered(if(matches==null) rows else rows.filter { it.name in matches },alpha) { it.name } }
    val title=remember(session,catalog,ui) { sessionName(session.title,rows,catalog,ui).muscleLabel() }
    Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainer) {
        Column {
            Row(Modifier.fillMaxWidth().clickable { expanded=!expanded }.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(title)
                    Gap(4)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(14.dp)) {
                        Caption(ui.exercises(rows.size))
                        Caption(ui.sets(rows.sumOf { it.sets.size }))
                        session.duration?.let { Caption(ui("Duración ","Duration ")+elapsed(it)) }
                    }
                    if(!expanded && query.isNotBlank()) Caption(shown.joinToString("\n") { it.name })
                }
                if(expanded) IconButton(edit) {
                    Icon(Icons.Rounded.Edit,ui("Editar sesión","Edit workout"),Modifier.size(20.dp),tint=colors.onSurfaceVariant)
                }
                Icon(if(expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    ui("Detalles de sesión","Workout details"))
            }
            AnimatedVisibility(expanded) {
                Column(Modifier.padding(horizontal=16.dp)) {
                    TextButton(repeat) {
                        Icon(Icons.Rounded.Replay,null,Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(ui("Repetir entrenamiento","Repeat workout"))
                    }
                    shown.forEach { row ->
                        Gap(8)
                        Column(Modifier.fillMaxWidth().padding(bottom=14.dp)) {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(
                                role=Role.Button,onClickLabel=ui("Ver progreso","View progress")) { showProgress(row.name) }
                                .heightIn(min=48.dp).padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically,
                                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Text(row.name,Modifier.weight(1f).semantics { heading() },fontWeight=FontWeight.SemiBold)
                                Icon(Icons.AutoMirrored.Rounded.ShowChart,null,Modifier.size(20.dp),tint=colors.primary)
                            }
                            HistoryTable(session,row)
                            val assisted=catalog[row.name]?.assisted==true
                            val volume=row.work.workingVolume(assisted)
                            val estimate=row.work.estimatedMax(assisted)
                            if(volume!=null || estimate!=null) {
                                HorizontalDivider(color=colors.outlineVariant)
                                Gap(10)
                                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(24.dp)) {
                                    if(volume!=null) Stat(ui("Volumen","Volume"),ui.mass(volume))
                                    if(estimate!=null) Stat(ui("1RM estimado","Estimated 1RM"),ui.mass(estimate))
                                }
                            }
                        }
                    }
                    if(matches==null) ExerciseChanges(session)
                }
            }
        }
    }
}

@Composable private fun exerciseData(name:String,s:State,db:Store):ExerciseProgress?=key(name) {
    val assisted=s.catalog[name]?.assisted==true
    val result by produceState<ExerciseProgress?>(null,name,s.history,assisted) {
        value=withContext(Dispatchers.Default) { ExerciseProgress(db.progress(name),assisted) }
    }
    result
}

// Keep the history query, scroll position and the main Progress tab independent.
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun HistoryProgress(name:String,s:State,db:Store,close:()->Unit) {
    val ui=LocalUi.current
    val progress=exerciseData(name,s,db)
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Row(Modifier.fillMaxWidth().padding(start=20.dp,end=8.dp,bottom=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Text(name,Modifier.weight(1f),style=fonts.titleLarge,fontWeight=FontWeight.Bold)
            IconButton(close) { Icon(Icons.Rounded.Close,ui("Cerrar","Close")) }
        }
        LazyColumn(Modifier.fillMaxWidth(),contentPadding=PaddingValues(start=20.dp,end=20.dp,bottom=24.dp)) {
            exerciseReport(progress,ui,name)
        }
    }
}

@Composable fun Progress(s:State,db:Store) {
    val ui=LocalUi.current
    val b=s.visible
    val selected=s.local.progressExercise.takeIf { key -> key in b.catalog || b.history.any { it.name==key } }
        ?: b.history.maxByOrNull { it.start }?.name ?: b.catalog.keys.first()
    var picker by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var weeks by rememberSaveable { mutableIntStateOf(0) }
    val progress=if(page==1) exerciseData(selected,s,db) else null
    var byMuscle by rememberSaveable { mutableStateOf(false) }
    val today=historyToday()
    val weekStart=today.startOfWeek(ui.sundayFirst).minusWeeks(weeks.toLong())
    val week=if(page==2) remember(b.history,weekStart) { b.history.filter { it.day in weekStart..weekStart.plusDays(6) } } else emptyList()
    val totals=remember(week,b.catalog) { equivalentSets(week,b.catalog) }
    val muscles=remember(totals,ui) { ui.musclesByName(totals) }
    val peak=totals.values.maxOrNull() ?: 1.0
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp)) {
        Gap(6)
        Choices(listOf(ui("Rutina","Routine"),ui("Ejercicio","Exercise"),ui("Semana","Week")),page,fitLabels=true) { page=it }
        Gap(8)
        if(page==0) RoutineReport(s,today) { key ->
            db.edit { it.copy(progressExercise=key) }
            page=1
        } else key(page) {
            LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=22.dp)) {
                if(page==1) {
                    item {
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { picker=true }.heightIn(min=52.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            val compact=narrowLayout
                            if(!compact) ExerciseThumbnail(selected)
                            Text(selected,Modifier.weight(1f),style=if(compact) fonts.titleMedium else fonts.titleLarge,fontWeight=FontWeight.Bold)
                            Icon(Icons.Rounded.ExpandMore,ui("Elegir ejercicio","Choose exercise"))
                        }
                        Gap(6)
                    }
                    exerciseReport(progress,ui,selected)
                } else {
                    item {
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                            IconButton({weeks++}) { Icon(Icons.Rounded.ChevronLeft,ui("Semana anterior","Previous week")) }
                            Text(ui.date(weekStart)+" – "+ui.date(weekStart.plusDays(6)),Modifier.weight(1f),
                                style=fonts.titleMedium,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                            IconButton({weeks--},enabled=weeks>0) { Icon(Icons.Rounded.ChevronRight,ui("Semana siguiente","Next week")) }
                        }
                        Gap()
                        Choices(listOf(ui("Resumen","Summary"),ui("Músculos","Muscles")),if(byMuscle) 1 else 0,true) { byMuscle=it==1 }
                        Gap()
                        if(week.isEmpty()) {
                            Caption(ui("Sin registros esta semana.","No entries this week."))
                            val previous=b.history.filter { it.day<weekStart }.maxOfOrNull { it.day }
                            if(previous!=null) TextButton({
                                weeks+=java.time.temporal.ChronoUnit.WEEKS.between(previous.startOfWeek(ui.sundayFirst),weekStart).toInt()
                            }) { Text(ui("Última semana con datos","Last week with data")) }
                        }
                        else {
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Stat(ui("Días de entrenamiento","Training days"),week.map { it.day }.distinct().size.toString(),Modifier.weight(1f))
                                Stat(ui("Series de trabajo","Working sets"),week.sumOf { it.work.size }.toString(),Modifier.weight(1f))
                            }
                            Gap()
                            if(!byMuscle) {
                                fun volume(rows:List<Entry>)=rows.knownVolume(b.catalog)?.let { ui.mass(it) }
                                    ?: ui("Sin datos","No data")
                                DataRow(ui("Volumen con carga","Loaded volume"),volume(week))
                                Gap(4)
                                Caption(ui("Solo series con peso y sin asistencia.",
                                    "Only unassisted sets with recorded weight."))
                                Gap(20)
                                week.groupBy { it.day }.toSortedMap(reverseOrder()).forEach { (day,list)->
                                    Gap(8)
                                    Row(Modifier.fillMaxWidth().padding(vertical=14.dp),verticalAlignment=Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) { Heading(ui.namedDate(day));Caption(ui.exercises(list.distinctBy { it.name }.size)) }
                                        Text(volume(list),fontWeight=FontWeight.Medium)
                                    }
                                }
                            } else if(muscles.isEmpty()) Caption(ui("Sin series de trabajo asignadas.","No assigned working sets."))
                            else {
                                Anatomy(totals.mapValues { it.value/peak },Modifier.fillMaxWidth().height(206.dp))
                                Heading(ui("Series equivalentes","Equivalent sets"))
                                Gap()
                            }
                        }
                    }
                    if(byMuscle) items(muscles) { group->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                            Text(ui.name(group.key),Modifier.weight(1f))
                            Text(ui.number(group.value.fmt()),fontWeight=FontWeight.SemiBold)
                        }
                        LinearProgressIndicator({(group.value/peak).toFloat()},Modifier.fillMaxWidth().padding(vertical=9.dp),color=dataColors.plot)
                    }
                }
            }
        }
    }
    if(picker) Catalog(ui("Ver progreso","View progress"),b.catalog.values.toList(),{picker=false}) {
        val key=it.name
        db.edit { local -> local.copy(progressExercise=key) }
        picker=false
    }
}
@Composable fun BodyWeight(s:State,db:Store,openTrash:()->Unit) {
    val ui=LocalUi.current
    val scope=rememberCoroutineScope()
    var weighing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    val selection=remember(editing) { editing?.let { codec.decodeFromString<WeightRevision>(it) } }
    val ordered=remember(s.weights) { s.weights.indices.sortedBy { s.weights[it].at } }
    val weights=remember(s.weights) { ordered.map { s.weights[it] } }
    val recent=weights.lastOrNull()
    val today=historyToday()
    val todays=remember(s.weights,today) { ordered.lastOrNull { date(s.weights[it].at)==today } }
    fun edit(position:Int) { editing=codec.encodeToString(s.weights.selectWeight(position)) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    var weighDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    var multiple by rememberSaveable { mutableStateOf(false) }
    val chosen=LocalDate.ofEpochDay(weighDay)
    if(calendar) RecordCalendar(today,{calendar=false},remember(weights) { weights.map { date(it.at) }.toSet() }) { day ->
        calendar=false
        weighDay=day.toEpochDay()
        val found=ordered.filter { date(s.weights[it].at)==day }
        when(found.size) {
            0 -> weighing=true
            1 -> edit(found.single())
            else -> multiple=true
        }
    }
    if(multiple) Sheet({multiple=false}) {
        Heading(ui.date(chosen))
        ordered.filter { date(s.weights[it].at)==chosen }.forEachIndexed { i,pos ->
            DataRow(ui("Registro ${i+1}","Entry ${i+1}"),ui.mass(s.weights[pos].kg),
                Modifier.clickable { multiple=false;edit(pos) }.padding(vertical=14.dp))
        }
    }
    if(weighing || selection!=null) {
        val original=selection?.let { it.before[it.index] }
        val pad=androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        var deleting by rememberSaveable { mutableStateOf(false) }
        var stale by rememberSaveable { mutableStateOf(false) }
        fun close() { editing=null;weighing=false }
        fun save(value:Double?) {
            if(original!=null && value==original) { close(); return }
            if(selection==null && chosen>date()) { stale=true;return }
            if(db.saveWeight(value,selection,chosen)) {
                close()
                scope.launch { syncWeights(db) }
            } else stale=true
        }
        if(stale) {
            Sheet({close()}) {
                Heading(ui("Revisar pesaje","Review weigh-in"))
                Text(ui.status(WEIGHT_CHANGED))
                Action(ui("Cerrar","Close")) { close() }
            }
        } else if(deleting && selection!=null) {
            Sheet({deleting=false}) {
                Heading(ui("¿Eliminar pesaje?","Delete weigh-in?"))
                DataRow(ui.date(selection.day),ui.mass(selection.before[selection.index]))
                if(selection.before.size>1) Caption(ui("Registro ${selection.index+1} de ${selection.before.size}",
                    "Entry ${selection.index+1} of ${selection.before.size}"))
                val pending=s.local.pending.lastOrNull { it.weightDay==selection.day }
                if(pending?.weight!=null && !pending.attempted)
                    Caption(ui("Este pesaje no se enviará a la hoja.","This weigh-in won’t be sent to the spreadsheet."))
                else Caption(ui("También se eliminará de la hoja al sincronizar.","It will also be removed from your spreadsheet on sync."))
                if(s.local.health && selection.day.toEpochDay() in s.local.reviseHealthWeight(selection).healthDeletes)
                    Caption(ui("También se eliminará de Health Connect.","It will also be removed from Health Connect."))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    TextButton({deleting=false},Modifier.weight(1f).heightIn(min=50.dp)) { Text(ui("Cancelar","Cancel")) }
                    Button({save(null)},Modifier.weight(1f).heightIn(min=50.dp),
                        colors=ButtonDefaults.buttonColors(containerColor=colors.error,contentColor=colors.onError)) {
                        Text(ui("Eliminar","Delete"))
                    }
                }
            }
        } else {
            Sheet({close()}) {
                if(selection==null) Heading(if(chosen==today) ui("Peso de hoy","Today’s weight") else ui.date(chosen))
                else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Heading(ui("Editar pesaje","Edit weigh-in"))
                        Caption(ui.date(selection.day))
                        if(selection.before.size>1) Caption(ui("Registro ${selection.index+1} de ${selection.before.size}",
                            "Entry ${selection.index+1} of ${selection.before.size}"))
                    }
                    IconButton({deleting=true}) {
                        Icon(Icons.Rounded.Delete,ui("Eliminar pesaje","Delete weigh-in"),tint=colors.error)
                    }
                }
                pad.SaveableStateProvider("weight") {
                    NumberPad(original ?: recent?.kg,submit=ui("Guardar","Save")) { value,_ -> save(value) }
                }
            }
        }
    }
    val newestFirst=ordered.asReversed()
    val recentCount=minOf(30,newestFirst.size)
    val list=rememberLazyListState()
    var showOlder by rememberSaveable(newestFirst.size>recentCount) { mutableStateOf(false) }
    @Composable fun WeightRow(position:Int) {
        val weight=s.weights[position]
        Row(Modifier.fillMaxWidth().clickable(onClickLabel=ui("Editar pesaje","Edit weigh-in")) { edit(position) }
            .heightIn(min=54.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(16.dp)) {
            Caption(ui.date(date(weight.at)),Modifier.weight(1f))
            Text(ui.mass(weight.kg),style=fonts.bodyLarge.copy(fontFeatureSettings="tnum"),fontWeight=FontWeight.Medium)
            Icon(Icons.Rounded.Edit,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
        }
        Gap(8)
    }
    LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(horizontal=20.dp,vertical=8.dp)) {
        item {
            if(recent!=null) {
                val d=date(recent.at)
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(ui.mass(recent.kg),Modifier.weight(1f),style=fonts.displaySmall,fontWeight=FontWeight.Bold)
                    Caption(ui.date(d))
                }
                Gap()
                val avg=weights.averageWeek(d) ?: recent.kg
                val prev=weights.averageWeek(d.minusDays(7))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Stat(ui("Media de 7 días","7-day average"),ui.mass(avg),Modifier.weight(1f))
                    if(prev!=null) Stat(ui("Cambio semanal","Weekly change"),
                        (if((avg-prev).displayWeight(ui.pounds)>=.05) "+" else "")+ui.mass(avg-prev),Modifier.weight(1f))
                }
                Gap(18)
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                if(todays==null) Button({weighDay=today.toEpochDay();weighing=true},Modifier.weight(1f).heightIn(min=54.dp)) {
                    Text(ui("Registrar peso","Log weight"),style=fonts.titleMedium)
                } else FilledTonalButton({edit(todays)},Modifier.weight(1f).heightIn(min=54.dp)) {
                    Icon(Icons.Rounded.Edit,null,Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(ui("Editar peso de hoy","Edit today’s weight"))
                }
                FilledTonalIconButton({calendar=true},Modifier.size(54.dp)) {
                    Icon(Icons.Rounded.CalendarMonth,ui("Elegir fecha de pesaje","Choose weigh-in date"))
                }
            }
            if(weights.isNotEmpty()) {
                Gap(16)
                Trend(ui("Peso corporal","Body weight"),remember(weights) { weights.map { Sample(date(it.at),it.kg,it.at) } })
            }
            if(s.local.health && s.local.healthPending>0) TextButton({scope.launch { syncWeights(db) }}) {
                Text(ui("Reintentar envío a Health Connect","Retry Health Connect"))
            }
            Gap(20)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                if(weights.isEmpty()) Caption(ui("Aún no hay pesajes.","No weigh-ins yet."),Modifier.weight(1f))
                else Heading(ui("Registro de peso","Weight history"),Modifier.weight(1f))
                if(s.local.trash.isNotEmpty()) TextButton(openTrash) { Text(ui("Papelera","Trash")) }
            }
        }
        items(recentCount) { WeightRow(newestFirst[it]) }
        if(newestFirst.size>recentCount) {
            item {
                TextButton({
                    showOlder=!showOlder
                    if(showOlder) scope.launch {
                        // Keep the last recent weigh-in and the toggle above the newly revealed rows.
                        withFrameNanos { }
                        list.animateScrollToItem(recentCount)
                    }
                },Modifier.fillMaxWidth().heightIn(min=48.dp)) {
                    Text(if(showOlder) ui("Ocultar pesajes anteriores","Hide older weigh-ins")
                        else ui("Ver pesajes anteriores","Show older weigh-ins"))
                    Icon(if(showOlder) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null)
                }
            }
            if(showOlder) items(newestFirst.size-recentCount) { WeightRow(newestFirst[recentCount+it]) }
        }
    }
}
