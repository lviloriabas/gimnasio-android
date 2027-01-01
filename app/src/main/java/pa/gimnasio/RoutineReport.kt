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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.coroutines.*

private fun Ui.visitCount(n:Int)=if(n==1) this("1 sesión","1 workout") else this("$n sesiones","$n workouts")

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
    val report=remember(history,selected,state.catalog,plans,today,period,ui.sundayFirst) {
        history.summary(selected,state.catalog,plans,today,period,ui.sundayFirst)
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
                        else -> ui.date(recent.day)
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
                    Heading(ui("Aún no hay sesiones para esta selección","No workouts for this selection yet"))
                    Caption(ui("Aquí verás los entrenamientos guardados con su rutina. Puedes consultar los demás en Ejercicio.",
                        "Workouts saved with this routine appear here. Other records are available under Exercise."))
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
                    Caption(ui("Últimas dos sesiones con la misma carga y series.",
                        "Last two workouts with matching loads and sets."))
                    Gap(6)
                }
                items(comparable) { change ->
                    Row(Modifier.fillMaxWidth().clickable { openExercise(change.exercise.name) }
                        .heightIn(min=60.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(change.exercise.name,style=fonts.bodyLarge)
                            Caption(change.day.muscleLabel()+", "+ui.date(change.latest.day))
                        }
                        change.delta?.let {
                            Text(ui.totalReps(it.toDouble(),true),style=fonts.labelLarge,
                                color=dataColors.change(it.toDouble(),colors.onSurfaceVariant))
                        }
                        Icon(Icons.Rounded.ChevronRight,ui("Ver ejercicio","View exercise"),tint=colors.onSurfaceVariant)
                    }
                }
            }
        }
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
        Sheet({detail=null}) {
            Heading(ui("Trabajo por músculo","Work by muscle"))
            Caption(ui.interval(focus.from,minOf(today,focus.start.plusDays(6)))+", "+ui.visitCount(focus.sessions))
            Heading(ui.sets(focus.sets)+ui(" de trabajo"," of work"))
            if(focus.muscles.isEmpty()) Caption(ui("Sin series asignadas a músculos.","No sets assigned to muscles."))
            else {
                Caption(ui("Series directas y aportes parciales estimados según el catálogo. Una serie puede trabajar varios músculos.",
                    "Direct sets and estimated partial contributions from the catalog. A set can train several muscles."))
                val peakWork=focus.muscles.values.maxOfOrNull { it.total } ?: 1.0
                for((name,work) in focus.muscles.entries.sortedByDescending { it.value.total }) {
                    val number=work.total.fmt().let { ui.number(it) }
                    Column {
                        DataRow(ui.name(name),number)
                        Gap(4)
                        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh)) {
                            if(work.direct>0) Box(Modifier.weight(work.direct.toFloat()).fillMaxHeight().background(dataColors.plot))
                            if(work.indirect>0) Box(Modifier.weight(work.indirect.toFloat()).fillMaxHeight().background(dataColors.plot.copy(alpha=.40f)))
                            if(work.total<peakWork) Spacer(Modifier.weight((peakWork-work.total).toFloat()))
                        }
                        val partial=work.indirect.fmt().let { ui.number(it) }
                        Text(ui("Directas ${work.direct}, aporte indirecto $partial","Direct ${work.direct}, indirect contribution $partial"),
                            style=fonts.bodySmall,color=colors.onSurfaceVariant)
                    }
                }
                // Fractional volume, Pelland 2026, PMID 41343037.
            }
        }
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
                    val description=ui.interval(week.from,finish)+", "+ui.sets(week.sets)+", "+ui.visitCount(week.sessions)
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

private fun MovementChange.message(ui:Ui):String {
    val low=exercise.low
    val high=exercise.high
    val work=latest.work
    val reps=work.sumOf { it.reps.toInt() }
    val current=work.first().kg
    val weight=ui.mass(current)+if(exercise.assisted) ui(" de ayuda"," assistance") else ""
    val hold=if(current==0.0) ui("Mantén la carga","Keep the load") else ui("Mantén $weight","Keep $weight")
    val load=next?.let { ui.mass(it) }
    return when(cue) {
        Cue.INCREASE -> if(exercise.assisted) ui("Si mantienes la técnica, prueba con $load de ayuda.",
            "If form holds, try $load of assistance.") else ui("Prueba $load si puedes mantener la técnica.",
            "Try $load if your form holds.")
        Cue.RANGE -> ui("Ajusta la carga para lograr $low reps con buena técnica.",
            "Adjust the load to reach $low reps with good form.")
        Cue.REPEAT -> {
            val short=work.indices.first { work[it].reps<low && prior!!.work[it].reps<low }+1
            ui("Intenta llegar a $low reps en la serie $short con buena técnica.",
                "Aim for $low reps with good form in set $short.")
        }
        Cue.REPS -> ui("$hold e intenta pasar de $reps a ${reps+1} reps en total.",
            "$hold and aim for ${reps+1} total reps, up from $reps.")
        Cue.CONFIRM -> ui("$hold. Confirma $high reps por serie con buena técnica.",
            "$hold. Confirm $high reps per set with good form.")
        null -> ""
    }
}

@Composable private fun AdviceLine(tip:MovementChange,openExercise:(String)->Unit) {
    val ui=LocalUi.current
    var explain by remember { mutableStateOf(false) }
    val ex=tip.exercise
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(
        role=Role.Button,onClickLabel=ui("Ver motivo","See why")) { explain=true }.padding(vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Caption(ui("Consejo para ","Tip for ")+tip.day.muscleLabel())
            Gap(4)
            Heading(ex.name)
            Gap(4)
            Text(tip.message(ui),style=fonts.bodyMedium)
        }
        Icon(Icons.Rounded.ChevronRight,null,tint=colors.onSurfaceVariant)
    }
    if(explain) Sheet({explain=false}) {
        var logic by remember { mutableStateOf(false) }
        Heading(ex.name)
        Text(tip.message(ui))
        val weight=ui.mass(tip.latest.work.first().kg)+if(ex.assisted) ui(" de ayuda"," assistance") else ""
        DataRow(ui("Carga","Load"),weight)
        DataRow(ui("Objetivo por serie","Target per set"),"${ex.low}–${ex.high} reps")
        listOfNotNull(tip.prior,tip.latest).forEach { row ->
            DataRow(ui.date(row.day),row.work.joinToString(", ") { it.reps.fmt() }+" reps")
        }
        TextButton({logic=!logic}) {
            Text(ui("Cómo se calcula","How it works"))
            Icon(if(logic) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null)
        }
        if(logic) {
            // ACSM 2026, PMID 41843416. Plotkin 2022, PMID 36199287.
            // The two-visit threshold and one-rep step are app heuristics.
            Caption(when(tip.cue) {
                Cue.INCREASE -> ui("Dos sesiones con al menos ${ex.high} reps en cada serie. ",
                    "Two sessions with at least ${ex.high} reps in every set. ")+weight+
                    (if(ex.assisted) " − " else " + ")+ui.mass(ex.step)+" = "+ui.mass(requireNotNull(tip.next))
                Cue.REPS -> ui("Mejoraste todas las series. Suma una repetición al total de la última sesión.",
                    "All sets improved. Add one rep to your last total.")
                Cue.RANGE -> ui("Todas las series quedaron por debajo de ${ex.low} reps en ambas sesiones.",
                    "All sets were below ${ex.low} reps in both workouts.")
                Cue.REPEAT -> ui("La misma serie quedó por debajo de ${ex.low} reps dos veces.",
                    "The same set fell below ${ex.low} reps twice.")
                else -> ui("Alcanzaste el máximo dos veces. Falta confirmar cuántas series estaban previstas.",
                    "You reached the top twice. The planned set count is unknown.")
            })
        }
        Action(ui("Ver progreso del ejercicio","View exercise progress")) { explain=false; openExercise(ex.name) }
    }
}
