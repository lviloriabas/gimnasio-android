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

private fun Measure.title(ui:Ui,assisted:Boolean)=when(this) {
    Measure.LOAD -> if(assisted) ui("Menor asistencia","Least assistance") else ui("Carga máxima","Heaviest load")
    Measure.REPS -> ui("Repeticiones totales","Total reps")
    Measure.VOLUME -> ui("Volumen","Volume")
    Measure.MAX -> ui("1RM estimado","Estimated 1RM")
}

private fun Measure.explain(ui:Ui,assisted:Boolean)=when(this) {
    Measure.LOAD -> if(assisted) ui("Menos kilos de ayuda indican menos asistencia.","A lower value means less assistance.")
        else ui("El mayor peso registrado en una serie de trabajo.","The heaviest weight in a working set.")
    Measure.REPS -> ui("Suma de las repeticiones de trabajo de la sesión.","Total reps across working sets in a workout.")
    Measure.VOLUME -> ui("Peso por repeticiones, sumado en todas las series con carga conocida. Se omiten sesiones incompletas.",
        "Load times reps across working sets. Sessions with missing loads are skipped.")
    Measure.MAX -> ui("Estimación de la carga para una repetición a partir del peso y las repeticiones. No es un peso levantado.",
        "Estimated load for one rep based on weight and reps. This is a prediction.")
}

@Composable private fun Comparison(data:ExerciseProgress) {
    val ui=LocalUi.current
    val last=data.sessions.last()
    val previous=data.sessions.getOrNull(data.sessions.lastIndex-1)
    val recent=last.top(data.assisted,data.byReps)
    val before=previous?.top(data.assisted,data.byReps)
    val best=data.record?.first?.start
    val compact=narrowLayout
    val title=when {
        data.byReps -> ui("Más repeticiones en una serie","Most reps in a set")
        data.assisted -> ui("Menor asistencia","Least assistance")
        else -> ui("Serie más pesada","Heaviest set")
    }
    @Composable fun Line(label:String,session:ProgressSession,lift:Lift?,highlight:Boolean=false) {
        val sameDay=data.sessions.count { it.day==session.day }>1
        Row(Modifier.fillMaxWidth().padding(vertical=7.dp).semantics(mergeDescendants=true) {},
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1.5f)) {
                Text(label,style=fonts.labelLarge,color=if(highlight) colors.primary else colors.onSurface)
                if(best==session.start && (session==last || session==previous)) {
                    Text(ui("Récord","Record"),style=fonts.labelSmall,color=colors.primary)
                }
                Text(ui.date(session.day)+if(sameDay) "  "+clock(session.start) else "",style=fonts.bodySmall,color=colors.onSurfaceVariant)
            }
            if(lift==null) {
                Caption(if(session.work.isEmpty()) ui("Solo calentamiento","Warm-up only")
                    else ui("Sin peso anotado","No weight recorded"))
            } else {
                if(!data.byReps) Text(ui.load(lift),style=if(highlight && !compact) fonts.titleLarge else fonts.titleMedium,
                    fontWeight=FontWeight.SemiBold,color=if(highlight) colors.primary else colors.onSurface)
                Text(ui.reps(lift),style=fonts.bodyMedium,modifier=Modifier.widthIn(min=if(compact) 48.dp else 66.dp),
                    textAlign=androidx.compose.ui.text.style.TextAlign.End)
            }
        }
    }
    Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp)) {
            Heading(title)
            Gap(4)
            Line(ui("Última sesión","Latest"),last,recent,true)
            if(previous!=null) Line(ui("Anterior","Previous"),previous,before)
            data.record?.takeUnless { it.first.start==last.start || it.first.start==previous?.start }?.let { (session,lift) -> Line(ui("Récord","Record"),session,lift) }
            if(recent!=null && before!=null) {
                val kg=recent.kg-before.kg
                val reps=recent.reps-before.reps
                val changes=listOfNotNull(
                    if(!data.byReps && kotlin.math.abs(kg)>=.05) ui.signed(kg)+" kg" else null,
                    if(kotlin.math.abs(reps)>=.05) ui.signed(reps,true)+(if(kotlin.math.abs(reps)==1.0) " rep" else " reps") else null)
                HorizontalDivider(Modifier.padding(vertical=9.dp),color=colors.outlineVariant)
                if(changes.isEmpty()) Caption(ui("Igual que en la sesión anterior","Same as the previous workout"))
                else DataRow(ui("Cambio","Change"),changes.joinToString("    "))
            } else if(previous==null) Caption(ui("Podrás comparar tras otra sesión.","Log another workout to compare."))
        }
    }
}

@Composable private fun ExerciseTrend(data:ExerciseProgress) {
    val ui=LocalUi.current
    val options=data.measures
    if(options.isEmpty()) return
    var choice by rememberSaveable { mutableStateOf(options.first()) }
    var menu by rememberSaveable { mutableStateOf(false) }
    val active=choice.takeIf { it in options } ?: options.first()
    val points=remember(data,active) { data.points(active) }
    Gap(12)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Heading(ui("Evolución","Trend"),Modifier.weight(1f))
        TextButton({menu=true},modifier=Modifier.heightIn(min=48.dp)) {
            Text(active.title(ui,data.assisted))
            Icon(Icons.Rounded.ExpandMore,ui("Cambiar métrica","Change metric"),Modifier.size(20.dp))
        }
    }
    if(points.size>1) {
        Trend(ui("Últimas ${points.size} sesiones","Last ${points.size} workouts"),points,
            showLatest=false,reps=active==Measure.REPS)
    } else DataRow(ui.date(points.single().day),
        if(active==Measure.REPS) ui.signed(points.single().amount,true).removePrefix("+")+" reps" else ui.kg(points.single().amount)+" kg")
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

internal fun LazyListScope.exerciseReport(progress:ExerciseProgress?,ui:Ui) {
    if(progress==null) {
        item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        return
    }
    if(progress.sessions.isEmpty()) {
        item { Caption(ui("Registra este ejercicio para ver tu progreso.","Log this exercise to see your progress.")) }
        return
    }
    item {
        Comparison(progress)
        if(progress.sessions.size>1) ExerciseTrend(progress)
        Gap(20)
        Heading(ui("Series por sesión","Sets by workout"))
    }
    val repeats=progress.sessions.groupingBy { it.day }.eachCount()
    items(progress.sessions.asReversed(),key={it.start}) { session ->
        Gap(14)
        val stamp=ui.date(session.day)+if(repeats.getValue(session.day)>1) "  "+clock(session.start) else ""
        DataRow(stamp,ui.sets(session.sets.size))
        Gap(6)
        val multi=session.sets.first().source!=session.sets.last().source
        session.sets.forEachIndexed { i,item ->
            val lift=item.lift
            Row(Modifier.fillMaxWidth().padding(vertical=4.dp).semantics(mergeDescendants=true) {},
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                val number=if(multi) i+1 else item.number
                Caption(ui("Serie ","Set ")+number+if(lift.type=="C") ui(" (calentamiento)"," (warm-up)") else "",Modifier.weight(1f))
                Text(if(lift.missingKg) ui("Sin dato","No data") else ui.load(lift),style=fonts.titleSmall)
                Text(ui.reps(lift),style=fonts.bodyMedium,modifier=Modifier.widthIn(min=78.dp),
                    textAlign=androidx.compose.ui.text.style.TextAlign.End)
            }
        }
        Gap(10)
        HorizontalDivider(color=colors.outlineVariant)
    }
}
