package pa.gimnasio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

private fun Ui.times(n:Int)=if(n==1) this("1 sesión","1 workout") else this("$n sesiones","$n workouts")

internal fun Prescription.explanation(ex:Exercise,ui:Ui):String {
    val n=ui.times(rule.sessions)
    return when(reason) {
        Decision.MANUAL -> ui("Modo manual. Tú decides cuándo cambiar el peso.","Manual mode. You decide when to change the weight.")
        Decision.NO_HISTORY -> ui("Falta un registro de este entrenamiento.","No history for this workout yet.")
        Decision.DIFFERENT -> ui("Han cambiado las series o la carga, o faltan datos del plan.",
            "Sets or loads differ, or the plan is missing details.")
        Decision.STALE -> ui("Se necesitan fechas distintas y un máximo de 28 días entre sesiones y desde la última.",
            "Use distinct dates with at most 28 days between workouts and since the last one.")
        Decision.REPS -> ui("Faltan series con al menos ${ex.high} reps.","Some sets are below ${ex.high} reps.")
        Decision.WAIT -> ui("Llevas ${evidence.size} de $n con todas las series en el objetivo.",
            "${evidence.size} of $n with all sets on target.")
        Decision.LIMIT -> ui("La carga o el incremento no se ajustan a los límites del equipo.",
            "The load or step is outside equipment limits.")
        Decision.INCREASE -> ui("Objetivo cumplido en $n. ","Target met in $n. ")+
            ui.mass(evidence.last().work.first().kg)+(if(ex.assisted) " − " else " + ")+ui.mass(step)+" = "+ui.mass(requireNotNull(next))
    }
}

@Composable private fun NumericInput(value:String,title:String,integer:Boolean=false,change:(String)->Unit) {
    OutlinedTextField(value,{ text ->
        if(text.length<=11 && text.all { it.isDigit() || !integer && it in ".," }) change(text)
    },Modifier.fillMaxWidth(),label={Text(title)},singleLine=true,
        keyboardOptions=KeyboardOptions(keyboardType=if(integer) KeyboardType.Number else KeyboardType.Decimal))
}

@Composable internal fun RuleButton(ex:Exercise,db:Store,rule:ProgressRule?,context:TrainingContext?=null) {
    val ui=LocalUi.current
    var show by rememberSaveable(ex.name) { mutableStateOf(false) }
    val next=context?.suggestion?.next?.takeUnless { context.copied }
    TextButton({show=true},contentPadding=PaddingValues(horizontal=6.dp)) {
        Icon(Icons.Rounded.Tune,null,Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(when {
            context?.copied==true -> ui("Sesión repetida","Repeated workout")
            next!=null -> ui("Por qué ","Why ")+ui.mass(next)
            rule?.sessions==0 -> ui("Manual","Manual")
            else -> ui("Progresión","Progression")
        })
    }
    if(!show) return
    val current=rule ?: ProgressRule()
    var sessions by rememberSaveable { mutableIntStateOf(current.sessions) }
    val original=current.step?.displayWeight(ui.pounds)?.fmt()?.let(ui::number).orEmpty()
    var text by rememberSaveable { mutableStateOf(original) }
    val step=if(text==original) current.step else inputWeight(text,ui.pounds)
    val ok=sessions==0 || text.isEmpty() || (step!=null && step>0)
    Sheet({show=false}) {
        Heading(ui("Regla de progresión","Progression rule"))
        Text(ex.name)
        if(context!=null) {
            context.last?.let { row ->
                val origin=context.source?.takeIf { it.isNotBlank() } ?: ui("Sin rutina","No routine")
                Caption(ui("Referencia de ","Reference from ")+origin+", "+ui.date(row.day))
            }
            if(context.copied) Caption(ui("Se usan las series que elegiste en Historial.","Using the sets selected in History."))
            else {
                Text(context.suggestion.explanation(ex,ui))
                context.suggestion.evidence.forEach { row ->
                    DataRow(ui.date(row.day),row.work.joinToString(", ") { it.reps.fmt() }+" reps")
                }
            }
            context.sheet?.let { Caption(ui("Sugerencia de la hoja, solo como referencia. ",
                "Spreadsheet suggestion for reference only. ")+ui.mass(it)) }
            HorizontalDivider()
        }
        Caption(ui("Sesiones consecutivas para cambiar la carga","Consecutive workouts before changing load"))
        Choices(listOf(ui("Manual","Manual"),"1","2","3"),sessions,true) { sessions=it }
        if(sessions>0) {
            Text(ui("Completa todas las series previstas con al menos ${ex.high} reps y el mismo peso. Se compara el mismo día de rutina en fechas distintas, con un máximo de 28 días entre sesiones y desde la última.",
                "Complete every planned set with at least ${ex.high} reps at the same weight. Use the same routine day on distinct dates, at most 28 days apart and since the last workout."))
            val label=if(ex.assisted) ui("Reducir ayuda","Reduce assistance") else ui("Subir peso","Increase weight")
            NumericInput(text,"$label (${ui.unit})") { text=it }
            if(!ok) Text(ui("Usa un valor positivo con un decimal como máximo.","Use a positive value with at most one decimal."),color=colors.error)
            else Caption(ui("En blanco se usa el salto del ejercicio, ","Leave blank to use the exercise step, ")+ui.mass(ex.step)+".")
        }
        Caption(ui("Se aplica a este ejercicio en todas tus rutinas. Puedes ajustar el peso antes de guardar.",
            "Applies to this exercise in all routines. You can edit the weight before saving."))
        Action(ui("Guardar regla","Save rule"),ok) {
            val value=ProgressRule(sessions,if(sessions==0) current.step else step)
            db.configure { it.copy(rules=if(value==ProgressRule()) it.rules-ex.name else it.rules+(ex.name to value)) }
            show=false
        }
    }
}

internal fun Ui.quantity(metric:Measure,value:Double)=if(metric==Measure.REPS) totalReps(value) else mass(value)

@Composable internal fun GoalControl(name:String,metric:Measure,goal:Double?,summary:MetricSummary?,assisted:Boolean,db:Store) {
    val ui=LocalUi.current
    var editing by rememberSaveable(name,metric) { mutableStateOf(false) }
    val lower=metric==Measure.LOAD && assisted
    val reps=metric==Measure.REPS
    val title=metric.title(ui,assisted)
    val latest=summary?.latest?.amount
    if(goal!=null) {
        val best=summary?.best
        val achieved=best!=null && goalReached(best.amount,goal,lower)
        val label=if(achieved) ui("Objetivo logrado","Goal reached") else ui("Objetivo","Goal")
        DataRow(label,ui.quantity(metric,goal))
        if(achieved) Caption(ui("Marca del ","Best on ")+ui.date(requireNotNull(best).session.day))
        else if(latest!=null) Caption(ui("Faltan ","Remaining ")+ui.quantity(metric,kotlin.math.abs(goal-latest))+
            if(lower) ui(" menos de ayuda"," less assistance") else "")
    }
    TextButton({ editing=true },contentPadding=PaddingValues(horizontal=4.dp)) {
        Icon(Icons.Rounded.Flag,null,Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if(goal==null) ui("Fijar objetivo","Set goal") else ui("Editar objetivo","Edit goal"))
    }
    if(editing) Sheet({editing=false}) {
        Heading(ui("Objetivo por sesión","Workout goal"))
        Text(name)
        val initial=goal?.displayWeight(ui.pounds && !reps)?.fmt()?.let(ui::number).orEmpty()
        var value by rememberSaveable { mutableStateOf(initial) }
        val input=if(value==initial) goal else parseGoal(value,metric,ui.pounds)
        val valid=input!=null && metric.validGoal(input) && (lower || input>0)
        NumericInput(value,if(reps) title else "$title (${ui.unit})",reps) { value=it }
        if(!valid && value.isNotEmpty()) Text(ui("Revisa la meta y el formato del número.","Check the target and number format."),color=colors.error)
        Caption(if(lower) ui("El objetivo se cumple con esa ayuda o menos.","Reach the target with this much assistance or less.")
            else ui("Se usa tu mejor resultado de trabajo de todo el historial.","Uses your best working result across all workouts."))
        Action(ui("Guardar objetivo","Save goal"),valid) {
            db.configure { it.withGoal(name,metric,input) }
            editing=false
        }
        if(goal!=null) TextButton({db.configure { it.withGoal(name,metric,null) };editing=false}) {
            Text(ui("Quitar objetivo","Remove goal"),color=colors.error)
        }
    }
}

internal fun parseGoal(text:String,metric:Measure,pounds:Boolean):Double? {
    if(metric==Measure.REPS) return text.toIntOrNull()?.toDouble()
    if(!Regex("""\d{1,8}([.,]\d)?""").matches(text)) return null
    val n=decimal(text) ?: return null
    return if(pounds) n.toBigDecimal().multiply(KG_PER_LB.toBigDecimal()).toDouble() else n
}

@Composable internal fun RecordNotice(records:List<Best>) {
    if(records.isEmpty()) return
    val ui=LocalUi.current
    val best=records.first()
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true) { liveRegion=LiveRegionMode.Polite },
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.EmojiEvents,null,Modifier.size(18.dp),tint=dataColors.gain)
        Text(ui("Nuevo récord de ","New record for ")+best.metric.title(ui,best.assisted).lowercase()+
            ", "+ui.quantity(best.metric,best.amount),style=fonts.labelLarge,color=dataColors.gain)
    }
}

internal fun List<Best>.recordSummary(ui:Ui)=groupBy { it.name }.entries.joinToString("\n\n") { (name,records) ->
    name+"\n"+records.joinToString("\n") { r ->
        r.metric.title(ui,r.assisted)+"  "+ui.quantity(r.metric,r.amount)+ui(" (antes "," (was ")+ui.quantity(r.metric,r.previous)+")"
    }
}

@Composable internal fun TrendAnalysis(points:List<Sample>,reps:Boolean,lower:Boolean?) {
    val ui=LocalUi.current
    val stats=remember(points) { compareTrend(points) }
    Gap(8)
    if(stats==null) {
        Caption(ui("Para comparar tendencias se necesitan cuatro días con datos en este período.",
            "Trend comparison needs four recorded days in this period."))
        return
    }
    val (n,a,b)=stats
    fun amount(value:Double)=(if(reps) ui.totalReps(value) else ui.mass(value)).replace(' ','\u00a0')
    val first=amount(a)
    val last=amount(b)
    val stable=first==last
    val delta=b-a
    val label=when {
        stable -> ui("Estable","Stable")
        delta>0 -> ui("En aumento","Rising")
        else -> ui("En descenso","Falling")
    }
    val percent=stats.percent?.takeUnless { stable }?.let { "  "+(if(it>0) "+" else "")+ui.number(it.fmt())+" %" }.orEmpty()
    Text(label+percent,style=fonts.titleMedium,color=if(lower==null || stable) colors.onSurface
        else dataColors.change(delta,colors.onSurfaceVariant,lower))
    Caption(if(stable) ui("El promedio fue de $first tanto en los primeros $n\u00a0días con datos como en los últimos\u00a0$n.",
        "You averaged $first over both the first and last\u00a0$n recorded days.")
        else ui("El promedio fue de $first en los primeros $n\u00a0días con datos y de $last en los últimos\u00a0$n.",
            "You averaged $first over the first\u00a0$n recorded days and $last over the last\u00a0$n."))
}
