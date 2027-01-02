package pa.gimnasio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.*

private fun Ui.visitCount(n:Int)=if(n==1) this("1 sesión","1 workout") else this("$n sesiones","$n workouts")

internal fun <T> Ui.musclesByName(groups:Map<String,T>)=ordered(groups.entries.toList(),true) { name(it.key) }

@Composable internal fun RoutineReport(state:State,today:LocalDate,openExercise:(String)->Unit) {
    val ui=LocalUi.current
    var choice by rememberSaveable { mutableStateOf<String?>(null) }
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    var picker by rememberSaveable { mutableStateOf(false) }
    val plans=remember(state.book.plans,state.local.programs) { state.plans() }
    val active=remember(plans,state.history,state.book.routine,state.local.selectedPlan,state.local.draft?.plan) {
        state.currentPlan().routine
    }
    // Compose keys are hashed. Avoid hashing the full set history during recomposition.
    val revision=remember(state.history,state.logs,state.book.sessionTitles,state.book.sessionPlans,plans,active,today) { Any() }
    val histories=key(revision) {
        produceState<List<RoutineHistory>?>(null) {
            value=withContext(Dispatchers.Default) { state.routineHistory(today) }
        }.value
    }
    if(histories==null) {
        LinearProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    val history=histories.find { it.routine==choice } ?: histories.firstOrNull() ?: return
    val selected=day?.takeIf { name -> history.days.any { it.day==name } }
    var period by rememberSaveable { mutableStateOf(ChartPeriod.MONTH) }
    val report=remember(history,selected,state.catalog,plans,today,period,ui.sundayFirst,state.local.rules) {
        history.summary(selected,state.catalog,plans,today,period,ui.sundayFirst,state.local.rules)
    }
    if(picker) Sheet({picker=false}) {
        Heading(ui("Elegir rutina","Choose routine"))
        histories.forEach { item ->
            Row(Modifier.fillMaxWidth().selectable(item==history,role=Role.RadioButton) {
                choice=item.routine
                day=null
                picker=false
            }.heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(state.local.routineName(item.routine,ui))
                    val recent=item.visits.lastOrNull()
                    Caption(when {
                        item.routine==active -> ui("En uso","Active routine")
                        recent==null -> ui("Sin sesiones","No workouts")
                        else -> ui.namedDate(recent.day)
                    })
                }
                RadioButton(item==history,null)
            }
        }
    }
    key(history.routine) {
        val list=rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(bottom=26.dp)) {
            item {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                    .clickable(role=Role.Button,onClickLabel=ui("Elegir rutina","Choose routine")) { picker=true }
                    .heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(state.local.routineName(history.routine,ui),Modifier.weight(1f),
                        style=fonts.headlineSmall,fontWeight=FontWeight.Bold)
                    Icon(Icons.Rounded.ExpandMore,null,tint=colors.primary)
                }
                LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(selected==null,{day=null},{ Text(ui("Todos","All days")) })
                    }
                    items(history.days) { plan ->
                        FilterChip(selected==plan.day,{day=plan.day},{ Text(plan.title.muscleLabel()) })
                    }
                }
                Gap(8)
            }
            if(report.weeks.isEmpty()) {
                item {
                    Caption(ui("No hay sesiones para esta selección.","No workouts for this selection."))
                }
            } else {
                item { key(selected) { WeeklyBars(report.weeks,today,period) { period=it } } }
                report.tips.firstOrNull()?.let { tip ->
                    item {
                        Gap(20)
                        key(tip) { AdviceLine(tip,openExercise) }
                    }
                }
                val comparable=report.changes.filter { it.delta!=null }
                if(comparable.isEmpty()) return@LazyColumn
                item {
                    Gap(20)
                    Heading(ui("Cambio de repeticiones","Rep changes"))
                    Caption(ui("Últimas dos sesiones con igual peso y número de series.",
                        "Last two workouts with matching loads and set counts."))
                    Gap(6)
                }
                items(comparable) { change ->
                    Row(Modifier.fillMaxWidth().clickable { openExercise(change.exercise.name) }
                        .heightIn(min=60.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(change.exercise.name,style=fonts.bodyLarge)
                            FlowRow(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                if(selected==null) Caption(change.day.muscleLabel())
                                Caption(ui.namedDate(change.latest.day))
                            }
                        }
                        change.delta?.let {
                            Text(if(it==0) ui("Sin cambios","No change") else ui.totalReps(it.toDouble(),true),style=fonts.labelLarge,
                                color=dataColors.change(it.toDouble(),colors.onSurfaceVariant))
                        }
                        Icon(Icons.Rounded.ChevronRight,ui("Ver ejercicio","View exercise"),tint=colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable private fun MuscleBreakdown(week:TrainingWeek,today:LocalDate) {
    val ui=LocalUi.current
    Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Text(ui("Trabajo por músculo","Work by muscle"),Modifier.semantics { heading() },
            style=fonts.titleLarge,fontWeight=FontWeight.Bold)
        Caption(ui.interval(week.from,minOf(today,week.start.plusDays(6))))
    }
    Text(ui.sets(week.sets)+ui(" en "," in ")+ui.visitCount(week.sessions),style=fonts.titleMedium)
    if(week.muscles.isEmpty()) {
        Caption(ui("Sin series asignadas a músculos.","No sets assigned to muscles."))
        return
    }
    // Fractional volume, Pelland 2026, PMID 41343037.
    if(week.muscles.values.any { it.indirect>0 }) {
        Caption(ui("Cada serie indirecta cuenta solo en parte.",
            "Indirect sets count as partial sets."))
    }
    val groups=remember(week.muscles,ui) { ui.musclesByName(week.muscles) }
    val peak=week.muscles.values.maxOf { it.total }
    val direct=dataColors.plot
    val indirect=direct.copy(alpha=.40f)
    val columns=if(narrowLayout) 1 else 2
    for((name,work) in groups) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true) {},
            verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Text(ui.name(name),Modifier.weight(1f),style=fonts.titleMedium,fontWeight=FontWeight.SemiBold)
                Text(ui.number(work.total.fmt()),style=fonts.titleMedium,fontWeight=FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh)) {
                if(work.direct>0) Spacer(Modifier.weight(work.direct.toFloat()).fillMaxHeight().background(direct))
                if(work.indirect>0) Spacer(Modifier.weight(work.indirect.toFloat()).fillMaxHeight().background(indirect))
                if(work.total<peak) Spacer(Modifier.weight((peak-work.total).toFloat()))
            }
            FlowRow(Modifier.fillMaxWidth(),maxItemsInEachRow=columns,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                SeriesCount(ui("Directas","Direct"),work.direct.toString(),direct,Modifier.weight(1f))
                SeriesCount(ui("Indirectas","Indirect"),ui.number(work.indirect.fmt()),indirect,Modifier.weight(1f))
            }
        }
    }
}

@Composable private fun SeriesCount(label:String,value:String,ink:Color,modifier:Modifier) {
    Row(modifier,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Spacer(Modifier.size(10.dp).background(ink,RoundedCornerShape(3.dp)))
        Text(label,Modifier.weight(1f,fill=false),style=fonts.bodyLarge,color=colors.onSurfaceVariant)
        Text(value,style=fonts.titleMedium,fontWeight=FontWeight.SemiBold)
    }
}

@Composable private fun WeeklyBars(weeks:List<TrainingWeek>,today:LocalDate,period:ChartPeriod,choose:(ChartPeriod)->Unit) {
    val ui=LocalUi.current
    val peak=weeks.maxOf { it.sets }.coerceAtLeast(1)
    val pageSize=if(narrowLayout) 4 else 6
    var page by remember(weeks,period,pageSize) { mutableIntStateOf(0) }
    val end=weeks.size-page*pageSize
    val first=(end-pageSize).coerceAtLeast(0)
    val visible=weeks.subList(first,end)
    val span=ui.interval(visible.first().from,minOf(today,visible.last().start.plusDays(6)))
    var detail by remember(weeks) { mutableStateOf<TrainingWeek?>(null) }
    detail?.let { focus ->
        Sheet({detail=null}) { MuscleBreakdown(focus,today) }
    }
    Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)) {
            ChartHeader(ui("Series de trabajo","Working sets"),period,choose)
            val paged=weeks.size>pageSize
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                if(paged) IconButton({page++},enabled=first>0) {
                    Icon(Icons.Rounded.ChevronLeft,ui("Semanas anteriores","Earlier weeks"))
                }
                Text(span,Modifier.weight(1f),style=fonts.bodyMedium,color=colors.onSurfaceVariant,
                    textAlign=if(paged) androidx.compose.ui.text.style.TextAlign.Center else null)
                if(paged) IconButton({page--},enabled=page>0) {
                    Icon(Icons.Rounded.ChevronRight,ui("Semanas siguientes","Later weeks"))
                }
            }
            Gap(12)
            Row(Modifier.fillMaxWidth().padding(bottom=8.dp)) {
                visible.forEach { week ->
                    val finish=minOf(week.start.plusDays(6),today)
                    val (days,month)=ui.weekLabel(week.from,finish)
                    val description=ui.interval(week.from,finish)+". "+ui.sets(week.sets)+ui(" en "," in ")+ui.visitCount(week.sessions)
                    val click=if(week.sessions==0) Modifier else Modifier.clickable(role=Role.Button,
                        onClickLabel=ui("Ver trabajo por músculo","Show work by muscle")) { detail=week }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).then(click)
                        .clearAndSetSemantics { contentDescription=description },
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        val height=(112f*week.sets/peak).dp
                        Spacer(Modifier.height(112.dp-height))
                        Text(week.sets.toString(),style=fonts.labelLarge,fontWeight=FontWeight.Bold)
                        Gap(5)
                        Box(Modifier.widthIn(max=54.dp).fillMaxWidth(.61f).height(height)
                            .clip(RoundedCornerShape(topStart=7.dp,topEnd=7.dp)).background(dataColors.plot))
                        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
                        Gap(6)
                        FittedLabel(days,fonts.labelMedium.copy(color=colors.onSurface))
                        FittedLabel(month,fonts.labelMedium.copy(color=colors.onSurfaceVariant))
                    }
                }
            }
        }
    }
}

internal fun MovementChange.advice(ui:Ui):Pair<String,String> {
    val low=exercise.low
    val high=exercise.high
    val work=latest.work
    val reps=work.sumOf { it.reps.toInt() }
    val current=work.first().kg
    fun String.together()=replace(' ','\u00a0')
    val weight=ui.mass(current).together()+if(exercise.assisted) ui(" de ayuda"," assistance") else ""
    val same=if(current==0.0) ui("con el mismo peso","at the same load") else ui("con $weight","at $weight")
    val minimum=ui.totalReps(low.toDouble()).together()
    val maximum=ui.totalReps(high.toDouble()).together()
    // ACSM 2026, PMID 41843416. Plotkin 2022, PMID 36199287.
    return when(requireNotNull(cue)) {
        Cue.INCREASE -> {
            val load=ui.mass(requireNotNull(next)).together()
            val count=ui.visitCount(requireNotNull(prescription).evidence.size).together()
            val action=if(exercise.assisted) ui("Prueba con $load de ayuda si mantienes la técnica.",
                "Try $load of assistance if your form holds.")
                else ui("Prueba con $load si mantienes la técnica.","Try $load if your form holds.")
            action to ui("Con $weight hiciste al menos $maximum por serie en $count.",
                "You did at least $maximum per set $same in $count.")
        }
        Cue.RANGE -> ui("Ajusta el peso para llegar a $minimum por serie.",
            "Adjust the load to reach $minimum per set.") to
            ui("Ninguna serie llegó al mínimo $same en las dos últimas sesiones.",
                "Every set fell short $same in your last two workouts.")
        Cue.REPEAT -> {
            val before=requireNotNull(prior).work
            val index=work.indices.first { work[it].reps<low && before[it].reps<low }
            val short=latest.workNumbers()[index]
            ui("Intenta $minimum en la serie\u00a0$short.","Aim for $minimum in set\u00a0$short.") to
                ui("Esa serie quedó por debajo del mínimo dos veces $same.",
                    "That set fell short twice $same.")
        }
        Cue.REPS -> ui("Intenta llegar a ${reps+1}\u00a0reps en total $same.","Aim for ${reps+1} total reps $same.") to
            ui("Mejoraste en cada serie y sumaste $reps\u00a0reps.",
                "You improved on every set for a total of $reps\u00a0reps.")
        Cue.CONFIRM -> ui("Repite $maximum por serie $same.","Repeat $maximum per set $same.") to
            ui("Alcanzaste la meta dos veces, pero falta el número de series previsto.",
                "You hit the target twice, but the planned set count is missing.")
    }
}

@Composable private fun AdviceLine(tip:MovementChange,openExercise:(String)->Unit) {
    val ui=LocalUi.current
    var explain by remember { mutableStateOf(false) }
    val ex=tip.exercise
    val (action,reason)=tip.advice(ui)
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(
        role=Role.Button,onClickLabel=ui("Ver motivo","See why")) { explain=true }.padding(vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Caption(ui("Consejo para ","Tip for ")+tip.day.muscleLabel())
            Gap(4)
            Heading(ex.name)
            Gap(4)
            Text(action,style=fonts.bodyMedium)
        }
        Icon(Icons.Rounded.ChevronRight,null,tint=colors.onSurfaceVariant)
    }
    if(explain) Sheet({explain=false}) {
        var details by rememberSaveable { mutableStateOf(false) }
        Heading(ex.name)
        Text(action)
        Caption(reason)
        TextButton({details=!details},contentPadding=PaddingValues(horizontal=4.dp)) {
            Text(if(details) ui("Ocultar series","Hide sets") else ui("Ver series","Show sets"))
            Icon(if(details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null)
        }
        if(details) {
            val target=if(ex.low==ex.high) ui.totalReps(ex.low.toDouble()) else "${ex.low}–${ex.high} reps"
            DataRow(ui("Objetivo por serie","Target per set"),target)
            tip.prescription?.let {
                DataRow(if(ex.assisted) ui("Reducción de ayuda","Assistance reduction")
                    else ui("Aumento de peso","Weight increase"),ui.mass(it.step))
            }
            (tip.prescription?.evidence ?: listOfNotNull(tip.prior,tip.latest)).asReversed().forEach { WorkSets(it) }
        }
        Action(ui("Ver ejercicio","View exercise")) { explain=false; openExercise(ex.name) }
    }
}
