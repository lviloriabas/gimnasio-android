package pa.gimnasio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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

internal fun Measure.title(ui:Ui,assisted:Boolean)=when(this) {
    Measure.LOAD -> if(assisted) ui("Menor asistencia","Least assistance") else ui("Carga máxima","Heaviest load")
    Measure.REPS -> ui("Repeticiones totales","Total reps")
    Measure.VOLUME -> ui("Volumen","Volume")
    Measure.MAX -> ui("1RM estimado","Estimated 1RM")
}

private fun Measure.explain(ui:Ui,assisted:Boolean)=when(this) {
    Measure.LOAD -> if(assisted) ui("Menos peso de ayuda indica menos asistencia.","A lower value means less assistance.")
        else ui("El mayor peso registrado en una serie de trabajo.","The heaviest weight in a working set.")
    Measure.REPS -> ui("Suma de las repeticiones de trabajo de la sesión.","Total reps across working sets in a workout.")
    Measure.VOLUME -> ui("Peso por repeticiones, sumado en todas las series con carga conocida. Se omiten sesiones incompletas.",
        "Load times reps across working sets. Sessions with missing loads are skipped.")
    Measure.MAX -> ui("Para cada serie se calcula peso × (1 + repeticiones / 30). Se muestra el mayor resultado.",
        "Estimated load for one rep based on weight and reps. This is a prediction.")
}

@Composable private fun MetricLine(
    label:String,value:MetricValue,metric:Measure,sameDay:Boolean,highlight:Boolean,record:Boolean
) {
    val ui=LocalUi.current
    val lift=value.lift
    val stamp=ui.date(value.session.day)+if(sameDay) "  "+clock(value.session.start) else ""
    val amount=if(metric==Measure.REPS) ui.totalReps(value.amount) else ui.mass(value.amount)
    val ink=colors.onSurface
    val stacked=narrowLayout

    @Composable fun Label(modifier:Modifier) {
        Column(modifier) {
            Text(label,style=fonts.labelLarge,color=ink)
            if(record) Text(ui("Récord","Record"),style=fonts.labelMedium,color=colors.onSurfaceVariant)
            if(stacked) {
                val dateStyle=fonts.bodySmall.copy(color=colors.onSurfaceVariant)
                FittedLabel(ui.date(value.session.day),dateStyle)
                if(sameDay) Text(clock(value.session.start),style=dateStyle)
            } else Text(stamp,style=fonts.bodySmall,color=colors.onSurfaceVariant)
        }
    }
    @Composable fun Figures() {
        Text(amount,style=if(highlight && !stacked) fonts.titleLarge else fonts.titleMedium,
            fontWeight=FontWeight.SemiBold,color=ink,textAlign=androidx.compose.ui.text.style.TextAlign.End)
        if(lift!=null) Text(ui.reps(lift),style=fonts.bodyMedium,modifier=Modifier.widthIn(min=68.dp),
            textAlign=androidx.compose.ui.text.style.TextAlign.End)
    }
    val line=Modifier.fillMaxWidth().padding(vertical=6.dp).semantics(mergeDescendants=true) {}
    Row(line,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        Label(Modifier.weight(1f))
        if(stacked) Column(Modifier.weight(1.1f),horizontalAlignment=Alignment.End) { Figures() }
        else Figures()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FlowRowFigures(content:@Composable ()->Unit) {
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp,Alignment.End)) { content() }
}

@Composable private fun Change(summary:MetricSummary,assisted:Boolean) {
    val ui=LocalUi.current
    val previous=summary.previous ?: return
    val recent=summary.latest
    val reps=summary.metric==Measure.REPS
    // Match the displayed precision when subtracting two estimates.
    fun shown(n:Double)=n.displayWeight(ui.pounds && !reps).fmt().toDouble()
    val delta=shown(recent.amount)-shown(previous.amount)
    val repDelta=if(recent.lift!=null && previous.lift!=null) recent.lift.reps-previous.lift.reps else 0.0
    val changes=listOfNotNull(
        if(kotlin.math.abs(delta)<.05) null else (if(reps) ui.totalReps(delta,true) else ui.copy(pounds=false).signed(delta)+" "+ui.unit) to
            dataColors.change(delta,colors.onSurfaceVariant,assisted && summary.metric==Measure.LOAD),
        if(kotlin.math.abs(repDelta)>=.05) ui.totalReps(repDelta,true) to
            dataColors.change(repDelta,colors.onSurfaceVariant) else null)
    Gap(10)
    if(changes.isEmpty()) Caption(ui("Sin cambios","No change"))
    else Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Caption(ui("Cambio","Change"))
        Spacer(Modifier.width(12.dp))
        FlowRowFigures { changes.forEach { (label,ink) -> Text(label,style=fonts.labelLarge,color=ink) } }
    }
}

@Composable private fun Comparison(data:ExerciseProgress,name:String,s:State,db:Store) {
    val ui=LocalUi.current
    val options=data.measures
    if(options.isEmpty()) {
        Caption(ui("Solo hay series de calentamiento.","Only warm-up sets recorded."))
        return
    }
    var choice by rememberSaveable { mutableStateOf(options.first()) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val active=choice.takeIf { it in options } ?: options.first()
    val summary=remember(data,active) { data.summary(active) } ?: return
    val latest=summary.latest
    val previous=summary.previous
    val best=summary.best
    val title=active.title(ui,data.assisted)
    Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=6.dp,bottom=14.dp)) {
            if(options.size>1) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(
                    role=Role.Button,onClickLabel=ui("Cambiar métrica","Change metric")) { menu=true }
                    .heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                    Heading(title,Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore,null,tint=colors.primary)
                }
            } else Heading(title,Modifier.padding(vertical=10.dp))
            MetricLine(if(latest.session!=data.sessions.last()) ui("Último dato","Last recorded")
                else if(narrowLayout) ui("Última","Latest") else ui("Última sesión","Latest workout"),latest,active,latest.session.day in data.repeatedDays,true,
                latest==best && previous!=null)
            if(previous!=null) MetricLine(ui("Anterior","Previous"),previous,active,
                previous.session.day in data.repeatedDays,false,previous==best)
            if(best!=latest && best!=previous) MetricLine(ui("Récord","Record"),best,active,
                best.session.day in data.repeatedDays,false,false)
            Change(summary,data.assisted)
            Gap(6)
            GoalControl(name,active,s.local.goals[name]?.get(active),summary,data.assisted,db)
        }
    }
    Gap(12)
    Trend(title,summary.timeline,reps=active==Measure.REPS,lower=data.assisted && active==Measure.LOAD)
    if(menu) Sheet({menu=false}) {
        Heading(ui("Qué quieres comparar","Choose a metric"))
        Caption(ui("Solo se usan series de trabajo. Si hay empate en peso, se elige la serie con más repeticiones.",
            "Only working sets count. Ties in weight are resolved by reps."))
        options.forEach { metric ->
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable {
                choice=metric
                menu=false
            }.padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(metric.title(ui,data.assisted))
                    Caption(metric.explain(ui,data.assisted))
                }
                RadioButton(selected=metric==active,onClick=null)
            }
        }
    }
}

internal fun LazyListScope.exerciseReport(progress:ExerciseProgress?,ui:Ui,name:String,s:State,db:Store) {
    val ex=s.catalog[name]
    if(ex!=null) item(key="rule-$name") { RuleButton(ex,db,s.local.rules[name]) }
    if(progress==null) {
        item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        return
    }
    if(progress.sessions.isEmpty()) {
        item(key="goals-$name") {
            Caption(ui("Registra este ejercicio para ver tu progreso.","Log this exercise to see your progress."))
            Gap()
            val metrics=Measure.entries.filter { !progress.assisted || it==Measure.LOAD || it==Measure.REPS }
            var index by rememberSaveable(name) { mutableIntStateOf(0) }
            val metric=metrics.getOrElse(index) { metrics.first() }
            var open by remember { mutableStateOf(false) }
            TextButton({open=true}) {
                Text(metric.title(ui,progress.assisted))
                Icon(Icons.Rounded.ExpandMore,null)
            }
            if(open) Sheet({open=false}) {
                metrics.forEachIndexed { n,m ->
                    TextButton({index=n;open=false}) { Text(m.title(ui,progress.assisted)) }
                }
            }
            GoalControl(name,metric,s.local.goals[name]?.get(metric),null,progress.assisted,db)
        }
        return
    }
    item {
        key(name) { Comparison(progress,name,s,db) }
        Gap(20)
        Heading(ui("Series por sesión","Sets by workout"))
    }
    items(progress.sessions.asReversed(),key={it.start}) { session ->
        Gap(14)
        val stamp=ui.date(session.day)+if(session.day in progress.repeatedDays) "  "+clock(session.start) else ""
        DataRow(stamp,ui.sets(session.sets.size))
        Gap(6)
        val multi=session.sets.first().source!=session.sets.last().source
        val stacked=narrowLayout || session.sets.any { it.lift.type=="C" }
        session.sets.forEachIndexed { i,item ->
            val lift=item.lift
            val number=if(multi) i+1 else item.number
            val load=if(lift.missingKg) ui("Sin dato","No data") else ui.load(lift)
            SetLine(lift.historySet(ui,number,load),stacked)
        }
        Gap(10)
    }
}
