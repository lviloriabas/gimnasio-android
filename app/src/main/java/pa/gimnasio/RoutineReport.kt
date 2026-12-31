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
    val report=remember(history,selected,state.catalog,plans,today) {
        history.summary(selected,state.catalog,plans,today)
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
                item { key(selected) { WeeklyBars(report.weeks,today) } }
                item {
                    Gap(20)
                    Heading(ui("Consejos","Tips"))
                    if(report.tips.isEmpty()) {
                        Gap(6)
                        Caption(ui("Para sugerir cambios hacen falta dos sesiones recientes del mismo día de rutina con series y cargas comparables.",
                            "Tips need two recent workouts on the same routine day with comparable sets and loads."))
                    }
                }
                items(report.tips) { tip -> key(tip) { AdviceLine(tip,openExercise) } }
                item {
                    Gap(24)
                    Heading(ui("Cambio de repeticiones","Rep changes"))
                    val n=report.changes.count { it.delta!=null }
                    val total=report.changes.size
                    if(n>0) {
                        Gap(8)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Stat(ui("Más reps","More reps"),report.changes.count { (it.delta ?: 0)>0 }.toString(),Modifier.weight(1f))
                            Stat(ui("Igual","Same"),report.changes.count { it.delta==0 }.toString(),Modifier.weight(1f))
                            Stat(ui("Menos reps","Fewer reps"),report.changes.count { (it.delta ?: 0)<0 }.toString(),Modifier.weight(1f))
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
                                color=if(it>0) colors.primary else colors.onSurfaceVariant)
                        }
                        Icon(Icons.Rounded.ChevronRight,ui("Ver ejercicio","View exercise"),tint=colors.onSurfaceVariant)
                    }
                    HorizontalDivider(color=colors.outlineVariant.copy(alpha=.5f))
                }
            }
        }
    }
}

@Composable private fun WeeklyBars(weeks:List<TrainingWeek>,today:LocalDate) {
    val ui=LocalUi.current
    var index by remember(weeks) { mutableIntStateOf(weeks.lastIndex) }
    val focus=weeks[index]
    val peak=weeks.maxOf { it.sets }.coerceAtLeast(1)
    val end=minOf(today,focus.monday.plusDays(6))
    var detail by remember { mutableStateOf(false) }
    if(detail) Sheet({detail=false}) {
        Heading(ui("Trabajo por músculo","Work by muscle"))
        Caption(ui.date(focus.monday)+" – "+ui.date(end))
        Caption(ui("Series directas y aportes parciales estimados según el catálogo. Una serie puede trabajar varios músculos.",
            "Direct sets and estimated partial contributions from the catalog. A set can train several muscles."))
        val peakWork=focus.muscles.values.maxOfOrNull { it.total } ?: 1.0
        for((name,work) in focus.muscles.entries.sortedByDescending { it.value.total }) {
            val number=work.total.fmt().let { if(ui.english) it else it.replace('.',',') }
            Column {
                DataRow(ui.name(name),number)
                Gap(4)
                Row(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(colors.surfaceContainerHigh)) {
                    if(work.direct>0) Box(Modifier.weight(work.direct.toFloat()).fillMaxHeight().background(colors.primary))
                    if(work.indirect>0) Box(Modifier.weight(work.indirect.toFloat()).fillMaxHeight().background(colors.primary.copy(alpha=.4f)))
                    if(work.total<peakWork) Spacer(Modifier.weight((peakWork-work.total).toFloat()))
                }
                val partial=work.indirect.fmt().let { if(ui.english) it else it.replace('.',',') }
                Text(ui("Directas ${work.direct}, aporte indirecto $partial","Direct ${work.direct}, indirect contribution $partial"),
                    style=fonts.bodySmall,color=colors.onSurfaceVariant)
            }
        }
        StudyLink("Pelland 2026","41343037")
    }
    Surface(shape=axContainer,border=BorderStroke(1.dp,colors.outlineVariant),color=colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=16.dp,bottom=6.dp)) {
            Heading(ui("Series de trabajo por semana","Weekly working sets"))
            Gap(4)
            Column(Modifier.semantics(mergeDescendants=true) { liveRegion=LiveRegionMode.Polite }) {
                Text(ui.date(focus.monday)+" – "+ui.date(end),style=fonts.bodyMedium,color=colors.onSurfaceVariant)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(ui.sets(focus.sets),style=fonts.headlineSmall,fontWeight=FontWeight.Bold,color=colors.primary)
                    Spacer(Modifier.width(14.dp))
                    Text(ui.visitCount(focus.sessions),style=fonts.bodyMedium,modifier=Modifier.weight(1f))
                }
            }
            Gap(6)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                weeks.forEachIndexed { i,week ->
                    val on=index==i
                    val color=if(on) colors.primary else colors.primary.copy(alpha=.38f)
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                        .selectable(on,role=Role.RadioButton) { index=i }
                        .clearAndSetSemantics {
                            contentDescription=ui.date(week.monday)+", "+ui.sets(week.sets)+", "+ui.visitCount(week.sessions)
                            selected=on
                            onClick { index=i; true }
                        },horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.height(114.dp),contentAlignment=Alignment.BottomCenter) {
                            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                                FittedLabel(week.sets.toString(),fonts.labelMedium.copy(
                                    color=if(on) colors.primary else colors.onSurfaceVariant,fontWeight=FontWeight.SemiBold))
                                Gap(4)
                                Box(Modifier.fillMaxWidth(.74f).height((80f*week.sets/peak).dp)
                                    .background(color,RoundedCornerShape(topStart=7.dp,topEnd=7.dp)))
                            }
                        }
                        HorizontalDivider(color=if(on) colors.primary else colors.outlineVariant)
                    }
                }
            }
            Gap(6)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(ui.date(weeks.first().monday),style=fonts.labelSmall,color=colors.onSurfaceVariant)
                Text(ui.date(weeks.last().monday),style=fonts.labelSmall,color=colors.onSurfaceVariant)
            }
            if(focus.unknown>0) {
                Gap(6)
                Caption(ui("Se excluyen ${ui.sets(focus.unknown)} sin clasificar.",
                    "Excluded ${ui.sets(focus.unknown)} without a set type."))
            }
            if(focus.muscles.isNotEmpty()) {
                TextButton({detail=true},Modifier.fillMaxWidth()) {
                    Text(ui("Trabajo por músculo","Work by muscle"))
                    Icon(Icons.Rounded.ChevronRight,null,Modifier.size(18.dp))
                }
            } else Gap(10)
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
            val short=work.indexOfFirst { it.reps<low }+1
            if(short>0) ui("$hold e intenta alcanzar $low reps en la serie $short.",
                "$hold and aim for $low reps on set $short.")
            else ui("$hold. Intenta recuperar una repetición sin superar $high por serie.",
                "$hold. Try to regain one rep without exceeding $high per set.")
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(
        role=Role.Button,onClickLabel=ui("Ver motivo","See why")) { explain=true }.padding(vertical=12.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(ex.name,Modifier.weight(1f),style=fonts.titleSmall,color=colors.primary)
            Icon(Icons.Rounded.Info,ui("Por qué","Why"),Modifier.size(20.dp),tint=colors.primary)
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
