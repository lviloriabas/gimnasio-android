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
import androidx.compose.ui.platform.LocalUriHandler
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
                        FilterChip(selected==plan.day,{day=plan.day},{ Text(plan.title) })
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
                        Heading(ui("Consejo para ","Tip for ")+tip.day)
                        key(tip) { AdviceLine(tip,openExercise) }
                    }
                }
                item {
                    Gap(24)
                    Heading(ui("Cambio de repeticiones","Rep changes"))
                    val n=report.changes.count { it.delta!=null }
                    val total=report.changes.size
                    if(n>0) {
                        Gap(8)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Stat(ui("Más reps","More reps"),report.changes.count { (it.delta ?: 0)>0 }.toString(),Modifier.weight(1f),dataColors.gain)
                            Stat(ui("Igual","Same"),report.changes.count { it.delta==0 }.toString(),Modifier.weight(1f))
                            Stat(ui("Menos reps","Fewer reps"),report.changes.count { (it.delta ?: 0)<0 }.toString(),Modifier.weight(1f),dataColors.loss)
                        }
                        Gap(8)
                    }
                    Caption(ui("$n de $total comparables. Se contrastan las dos últimas sesiones de cada día con las mismas cargas y series.",
                        "$n of $total comparable. Each day’s last two workouts need matching loads and sets."))
                    Gap(6)
                }
                items(report.changes) { change ->
                    Row(Modifier.fillMaxWidth().clickable { openExercise(change.exercise.name) }
                        .heightIn(min=60.dp).padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(change.exercise.name,style=fonts.bodyLarge)
                            Caption(change.day+", "+ui.date(change.latest.day))
                        }
                        change.delta?.let {
                            Text(ui.totalReps(it.toDouble(),true),style=fonts.labelLarge,
                                color=dataColors.change(it.toDouble(),colors.onSurfaceVariant))
                        }
                        Icon(Icons.Rounded.ChevronRight,ui("Ver ejercicio","View exercise"),tint=colors.onSurfaceVariant)
                    }
                    HorizontalDivider(color=colors.outlineVariant.copy(alpha=.5f))
                }
            }
        }
    }
}

@Composable private fun WeeklyBars(weeks:List<TrainingWeek>,today:LocalDate,period:ChartPeriod,choose:(ChartPeriod)->Unit) {
    val ui=LocalUi.current
    val peak=weeks.maxOf { it.sets }.coerceAtLeast(1)
    val pageSize=6
    var page by remember(weeks,period) { mutableIntStateOf(0) }
    val end=weeks.size-page*pageSize
    val first=(end-pageSize).coerceAtLeast(0)
    val visible=weeks.subList(first,end).asReversed()
    val span=ui.interval(weeks.first().from,minOf(today,weeks.last().start.plusDays(6)))
    var detail by remember(weeks) { mutableStateOf<TrainingWeek?>(null) }
    detail?.let { focus ->
        Sheet({detail=null}) {
            Heading(ui("Trabajo por músculo","Work by muscle"))
            Caption(ui.interval(focus.from,minOf(today,focus.start.plusDays(6)))+", "+ui.visitCount(focus.sessions))
            Heading(ui.sets(focus.sets)+ui(" de trabajo"," of work"))
            if(focus.unknown>0) Text(ui("Sin clasificar y fuera del total, ","Unclassified and excluded, ")+
                ui.sets(focus.unknown),color=dataColors.attention)
            if(focus.muscles.isEmpty()) Caption(ui("Sin series asignadas a músculos.","No sets assigned to muscles."))
            else {
                Caption(ui("Series directas y aportes parciales estimados según el catálogo. Una serie puede trabajar varios músculos.",
                    "Direct sets and estimated partial contributions from the catalog. A set can train several muscles."))
                val peakWork=focus.muscles.values.maxOfOrNull { it.total } ?: 1.0
                for((name,work) in focus.muscles.entries.sortedByDescending { it.value.total }) {
                    val number=work.total.fmt().let { if(ui.english) it else it.replace('.',',') }
                    Column {
                        DataRow(ui.name(name),number)
                        Gap(4)
                        Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh)) {
                            if(work.direct>0) Box(Modifier.weight(work.direct.toFloat()).fillMaxHeight().background(dataColors.plot))
                            if(work.indirect>0) Box(Modifier.weight(work.indirect.toFloat()).fillMaxHeight().background(dataColors.plot.copy(alpha=.40f)))
                            if(work.total<peakWork) Spacer(Modifier.weight((peakWork-work.total).toFloat()))
                        }
                        val partial=work.indirect.fmt().let { if(ui.english) it else it.replace('.',',') }
                        Text(ui("Directas ${work.direct}, aporte indirecto $partial","Direct ${work.direct}, indirect contribution $partial"),
                            style=fonts.bodySmall,color=colors.onSurfaceVariant)
                    }
                }
                StudyLink("Pelland 2026","41343037")
            }
        }
    }
    Surface(shape=axContainer,border=androidx.compose.foundation.BorderStroke(1.dp,colors.outlineVariant),color=colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)) {
            ChartHeader(ui("Series de trabajo","Working sets"),period,choose)
            Text(span,style=fonts.bodyMedium)
            Text(ui.weekSpan(),style=fonts.bodySmall,color=colors.onSurfaceVariant)
            Gap(8)
            visible.forEach { week ->
                val finish=minOf(week.start.plusDays(6),today)
                val partial=finish<week.start.plusDays(6)
                val stamp=ui.interval(week.from,finish,week.from.year!=weeks.last().start.year)
                val ink=dataColors.plot
                val enabled=week.sessions>0
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .clickable(enabled=enabled,role=Role.Button,onClickLabel=ui("Ver trabajo por músculo","Show work by muscle")) { detail=week }
                    .heightIn(min=52.dp).padding(vertical=5.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stamp,style=fonts.labelLarge)
                        Gap(5)
                        Box(Modifier.fillMaxWidth().height(9.dp).background(ink.copy(alpha=.10f),RoundedCornerShape(5.dp))) {
                            if(week.sets>0) Box(Modifier.fillMaxWidth(week.sets.toFloat()/peak)
                                .fillMaxHeight().background(ink,RoundedCornerShape(5.dp)))
                        }
                        if(partial) Text(ui("En curso","In progress"),style=fonts.labelSmall,color=dataColors.attention)
                        if(week.from!=week.start) Text(ui("Semana parcial","Partial week"),
                            style=fonts.labelSmall,color=dataColors.attention)
                        if(week.unknown>0) Text(ui("Sin clasificar","Unclassified")+" (${week.unknown})",
                            style=fonts.labelSmall,color=dataColors.attention)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment=Alignment.End) {
                        Text(ui.sets(week.sets),style=fonts.labelLarge,color=if(enabled) ink else colors.onSurfaceVariant)
                        Text(ui.visitCount(week.sessions),style=fonts.bodySmall,color=colors.onSurfaceVariant)
                    }
                    if(enabled) Icon(Icons.Rounded.ChevronRight,null,Modifier.size(18.dp),tint=colors.onSurfaceVariant)
                    else Spacer(Modifier.width(18.dp))
                }
            }
            if(weeks.size>pageSize) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    IconButton({page++},enabled=first>0) {
                        Icon(Icons.Rounded.ChevronLeft,ui("Semanas anteriores","Earlier weeks"))
                    }
                    val n=weeks.size
                    Text(ui("Semanas ${n-end+1}–${n-first} de $n","Weeks ${n-end+1}–${n-first} of $n"),
                        style=fonts.labelMedium)
                    IconButton({page--},enabled=page>0) {
                        Icon(Icons.Rounded.ChevronRight,ui("Semanas siguientes","Later weeks"))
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
    val weight=ui.kg(current)+" kg"+if(exercise.assisted) ui(" de ayuda"," assistance") else ""
    val hold=if(current==0.0) ui("Mantén la carga","Keep the load") else ui("Mantén $weight","Keep $weight")
    val load=next?.let { ui.kg(it)+" kg" }
    return when(cue) {
        Cue.INCREASE -> if(exercise.assisted) ui("Si mantienes la técnica, prueba con $load de ayuda.",
            "If form holds, try $load of assistance.") else ui("Prueba $load si el equipo lo permite y mantienes la técnica.",
            "Try $load if available and your form holds.")
        Cue.RANGE -> ui("Dos sesiones por debajo de $low reps. Revisa la carga para llegar con buena técnica.",
            "Two workouts below $low reps. Review the load to reach that target with good form.")
        Cue.REPEAT -> {
            val short=work.indices.first { work[it].reps<low && prior!!.work[it].reps<low }+1
            ui("Revisa la serie $short. En ambas sesiones quedó por debajo de $low reps.",
                "Review set $short. It fell below $low reps in both workouts.")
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
    val ink=when(tip.cue) {
        Cue.INCREASE,Cue.REPS -> dataColors.gain
        Cue.RANGE,Cue.REPEAT -> dataColors.attention
        else -> dataColors.plot
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(
        role=Role.Button,onClickLabel=ui("Ver motivo","See why")) { explain=true }.padding(vertical=12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(ex.name,Modifier.weight(1f),style=fonts.titleSmall,color=ink)
            Icon(Icons.Rounded.Info,ui("Por qué","Why"),Modifier.size(20.dp),tint=ink)
        }
        Gap(3)
        Text(tip.message(ui),style=fonts.bodyLarge)
    }
    HorizontalDivider(color=colors.outlineVariant.copy(alpha=.55f))
    if(explain) Sheet({explain=false}) {
        Heading(ex.name)
        Text(tip.message(ui))
        Caption(tip.day+", "+ui("rango actual","current range")+" ${ex.low}–${ex.high} reps")
        listOfNotNull(tip.prior,tip.latest).forEach { row ->
            val work=row.work
            Column {
                Heading(ui.date(row.day))
                Text(ui.kg(work.first().kg)+" kg"+if(ex.assisted) ui(" de ayuda"," assistance") else "")
                Text(work.joinToString(", ") { it.reps.fmt() }+ui(" reps por serie"," reps per set"))
            }
        }
        if(tip.target==null) Caption(ui("Sin meta histórica confirmada. Se comparan las series anotadas.",
            "Historical target unknown. Only recorded sets are compared."))
        Caption(ui("Puedes progresar en repeticiones o carga. La app exige dos sesiones al máximo del rango antes de proponer un salto. Es una regla práctica y el salto depende de tu equipo.",
            "Reps and load can both progress. The app requires two workouts at the top of the range before suggesting an increase. This is a practical rule and the step depends on your equipment."))
        FlowRow {
            StudyLink("ACSM 2026","41843416")
            StudyLink("Plotkin 2022","36199287")
        }
        Action(ui("Ver progreso del ejercicio","View exercise progress")) { explain=false; openExercise(ex.name) }
    }
}

@Composable private fun StudyLink(label:String,id:String) {
    val uri=LocalUriHandler.current
    val view=androidx.compose.ui.platform.LocalContext.current
    TextButton({
        try { uri.openUri("https://pubmed.ncbi.nlm.nih.gov/$id/") }
        catch(_:IllegalArgumentException) {
            android.widget.Toast.makeText(view,"PubMed $id",android.widget.Toast.LENGTH_LONG).show()
        }
    }) { Text(label) }
}
