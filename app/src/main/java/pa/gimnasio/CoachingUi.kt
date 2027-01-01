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
        Decision.MANUAL -> ui("Elige el peso en cada serie.","Choose the weight for each set.")
        Decision.NO_HISTORY -> ui("Sin sesiones anteriores.","No previous workouts.")
        Decision.DIFFERENT -> ui("Las series o los pesos no son comparables.","Sets or loads aren’t comparable.")
        Decision.STALE -> ui("Se requieren fechas distintas con un máximo de 28 días entre ellas y desde la última sesión.",
            "Use different dates with up to 28 days between workouts and since the last one.")
        Decision.REPS -> ui("Alguna serie quedó por debajo de ${ex.high} reps.","Some sets fell short of ${ex.high} reps.")
        Decision.WAIT -> ui("Completaste ${evidence.size} de $n.","You completed ${evidence.size} of $n.")
        Decision.LIMIT -> ui("Revisa el peso y el incremento del equipo.","Check the load and equipment step.")
        Decision.INCREASE -> ui("Meta alcanzada en $n.","Target met in $n.")+"\n"+
            ui.mass(evidence.last().work.first().kg)+(if(ex.assisted) " − " else " + ")+ui.mass(step)+" = "+ui.mass(requireNotNull(next))
    }
}

@Composable internal fun RuleButton(ex:Exercise,db:Store,context:TrainingContext) {
    val ui=LocalUi.current
    var show by rememberSaveable(ex.name) { mutableStateOf(false) }
    val current=context.suggestion.rule
    val next=context.suggestion.next.takeUnless { context.copied }
    TextButton({show=true},contentPadding=PaddingValues(horizontal=6.dp)) {
        Icon(Icons.Rounded.Tune,null,Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(when {
            context.copied -> ui("Sesión repetida","Repeated workout")
            next!=null -> ui("Por qué ","Why ")+ui.mass(next)
            current.sessions==0 -> ui("Manual","Manual")
            else -> ui("Progresión","Progression")
        })
    }
    if(!show) return
    var sessions by rememberSaveable { mutableIntStateOf(current.sessions) }
    val original=current.step?.displayWeight(ui.pounds)?.fmt()?.let(ui::number).orEmpty()
    var text by rememberSaveable { mutableStateOf(original) }
    val step=if(text==original) current.step else inputWeight(text,ui.pounds)
    val ok=sessions==0 || text.isEmpty() || (step!=null && step>0)
    Sheet({show=false}) {
        Column {
            Heading(ex.name)
            Caption(ui("Progresión en todas las rutinas","Progression across all routines"))
        }
        if(context.copied) Caption(ui("Usas las series de Historial.","Using sets from History."))
        else if(context.suggestion.reason!=Decision.NO_HISTORY && sessions==current.sessions && text==original) {
            Text(context.suggestion.explanation(ex,ui))
        }
        Caption(ui("Sesiones consecutivas","Consecutive workouts"))
        Choices(listOf(ui("Manual","Manual"),"1","2","3"),sessions,true) { sessions=it }
        if(sessions>0) {
            Caption(ui("Haz al menos ${ex.high} reps en cada serie con el mismo peso.",
                "Do at least ${ex.high} reps per set at the same weight."))
            val label=if(ex.assisted) ui("Reducir ayuda","Reduce assistance") else ui("Subir peso","Increase weight")
            OutlinedTextField(text,{ value ->
                if(value.length<=11 && value.all { it.isDigit() || it in ".," }) text=value
            },Modifier.fillMaxWidth(),label={Text("$label (${ui.unit})")},singleLine=true,isError=!ok,
                placeholder={Text(ui.number(ex.step.displayWeight(ui.pounds).fmt()))},
                keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Decimal))
            if(!ok) Text(ui("Usa un valor positivo de hasta un decimal.","Use a positive value with at most one decimal."),color=colors.error)
            var details by rememberSaveable { mutableStateOf(false) }
            TextButton({details=!details}) {
                Text(ui("Cómo se calcula","How it works"))
                Icon(if(details) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null)
            }
            if(details) {
                Caption(ui("Se compara el mismo entrenamiento en fechas distintas. Pueden pasar hasta 28 días entre sesiones y desde la última.",
                    "Only the same workout on different dates counts. Allow up to 28 days between workouts and since the last one."))
                if(text.isEmpty()) Caption(ui("Incremento predeterminado de ","Default step of ")+ui.mass(ex.step))
                if(!context.copied && sessions==current.sessions) context.suggestion.evidence.forEach { row ->
                    DataRow(ui.date(row.day),row.work.joinToString("  ") { it.reps.fmt() }+" reps")
                }
                context.sheet?.let { DataRow(ui("Referencia de la hoja","Spreadsheet reference"),ui.mass(it)) }
            }
        }
        Action(ui("Guardar regla","Save rule"),ok) {
            val value=ProgressRule(sessions,if(sessions==0) current.step else step)
            db.configure { it.copy(rules=if(value==ProgressRule()) it.rules-ex.name else it.rules+(ex.name to value)) }
            show=false
        }
    }
}

internal fun Ui.quantity(metric:Measure,value:Double)=if(metric==Measure.REPS) totalReps(value) else mass(value)

@Composable internal fun RecordNotice(records:List<Best>) {
    if(records.isEmpty()) return
    val ui=LocalUi.current
    val best=records.first()
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true) { liveRegion=LiveRegionMode.Polite },
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Rounded.EmojiEvents,null,Modifier.size(18.dp),tint=dataColors.gain)
        val metric=best.metric.title(ui,best.assisted).replaceFirstChar { it.lowercase() }
        val amount=ui.quantity(best.metric,best.amount)
        Text(ui("Nuevo récord de $metric con $amount","New $metric record of $amount"),
            style=fonts.labelLarge,color=dataColors.gain)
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
        Caption(ui("La tendencia aparece con 4 días de datos.",
            "Trends require 4 days of data."))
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
    Caption(if(stable) ui("Promediaste $first los primeros $n\u00a0días con datos y los últimos\u00a0$n.",
        "You averaged $first over both the first and last\u00a0$n recorded days.")
        else ui("Promediaste $first los primeros $n\u00a0días con datos y $last los últimos\u00a0$n.",
            "You averaged $first over the first\u00a0$n recorded days and $last over the last\u00a0$n."))
}
