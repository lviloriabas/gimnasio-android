package pa.gimnasio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

internal fun Local.withGoal(name:String,metric:Measure,target:Double?):Local {
    require(target==null || metric.validGoal(target))
    val current=goals[name].orEmpty()
    val updated=if(target==null) current-metric else current+(metric to target)
    return copy(goals=if(updated.isEmpty()) goals-name else goals+(name to updated))
}

internal fun parseGoal(text:String,metric:Measure,pounds:Boolean):Double? {
    if(metric==Measure.REPS) return text.toIntOrNull()?.toDouble()
    if(!Regex("""\d{1,8}([.,]\d)?""").matches(text)) return null
    val n=decimal(text) ?: return null
    return if(pounds) n.toBigDecimal().multiply(KG_PER_LB.toBigDecimal()).toDouble() else n
}

internal fun goalMetrics(assisted:Boolean)=if(assisted) listOf(Measure.LOAD,Measure.REPS) else Measure.entries

@Composable internal fun WorkoutGoals(row:Entry,ex:Exercise,goals:Map<Measure,Double>,db:Store) {
    val ui=LocalUi.current
    val metrics=goalMetrics(ex.assisted)
    var open by rememberSaveable(row.name) { mutableStateOf(false) }
    if(goals.isNotEmpty()) {
        val current=remember(row) { listOf(row).progressSession() }
        metrics.forEach { metric ->
            val goal=goals[metric] ?: return@forEach
            val value=current.measure(metric,ex.assisted)
            val target=ui.quantity(metric,goal)
            val reached=value!=null && goalReached(value,goal,metric==Measure.LOAD && ex.assisted)
            val label=metric.title(ui,ex.assisted)
            Column(Modifier.padding(vertical=4.dp)) {
                DataRow(label,ui("Meta de $target","Goal of $target"))
                if(value!=null) {
                    val amount=ui.quantity(metric,value)
                    if(reached) {
                        val result=if(amount==target) ui("Objetivo logrado","Goal reached")
                            else ui("Objetivo superado con $amount","Goal exceeded with $amount")
                        Text(result,style=fonts.labelLarge,color=dataColors.gain)
                    } else Caption(when(metric) {
                        Measure.LOAD -> if(ex.assisted) ui("Has usado $amount de ayuda.","You’ve used $amount of assistance.")
                            else ui("Has levantado hasta $amount.","Your heaviest lift is $amount.")
                        Measure.MAX -> ui("Tu 1RM estimado es de $amount.","Your estimated 1RM is $amount.")
                        else -> ui("Llevas $amount en esta sesión.","You’ve logged $amount this workout.")
                    })
                }
            }
        }
    }
    TextButton({ open=true },contentPadding=PaddingValues(horizontal=6.dp)) {
        Icon(Icons.Rounded.Flag,null,Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(if(goals.isEmpty()) ui("Fijar objetivo","Set goal") else ui("Editar objetivos","Edit goals"))
    }
    if(!open) return
    var selected by rememberSaveable(row.name) { mutableStateOf(metrics.firstOrNull { it in goals } ?: metrics.first()) }
    Sheet({open=false}) {
        Heading(ui("Objetivo por sesión","Workout goal"))
        Caption(ex.name)
        Column(Modifier.selectableGroup()) {
            metrics.forEach { metric ->
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp).selectable(selected==metric,role=Role.RadioButton) {
                    selected=metric
                },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    RadioButton(selected==metric,onClick=null)
                    Text(metric.title(ui,ex.assisted),Modifier.weight(1f))
                    goals[metric]?.let { Text(ui.quantity(metric,it),style=fonts.labelLarge) }
                }
            }
        }
        key(selected) {
            val reps=selected==Measure.REPS
            val lower=selected==Measure.LOAD && ex.assisted
            val current=goals[selected]
            val initial=current?.displayWeight(ui.pounds && !reps)?.fmt()?.let(ui::number).orEmpty()
            var text by rememberSaveable { mutableStateOf(initial) }
            val amount=if(text==initial) current else parseGoal(text,selected,ui.pounds)
            val valid=amount!=null && selected.validGoal(amount) && (lower || amount>0)
            val label=selected.title(ui,ex.assisted)
            OutlinedTextField(text,{ value ->
                if(value.length<=11 && value.all { it.isDigit() || !reps && it in ".," }) text=value
            },Modifier.fillMaxWidth(),label={Text(if(reps) label else "$label (${ui.unit})")},
                isError=text.isNotEmpty() && !valid,singleLine=true,
                keyboardOptions=KeyboardOptions(keyboardType=if(reps) KeyboardType.Number else KeyboardType.Decimal))
            if(text.isNotEmpty() && !valid) Text(ui("Revisa el objetivo.","Check your target."),color=colors.error)
            else if(lower) Caption(ui("Usa esa ayuda o menos.","Use this much assistance or less."))
            Action(ui("Guardar objetivo","Save goal"),valid) {
                db.configure { it.withGoal(row.name,selected,amount) }
                open=false
            }
            if(current!=null) TextButton({db.configure { it.withGoal(row.name,selected,null) };open=false}) {
                Text(ui("Quitar objetivo","Remove goal"),color=colors.error)
            }
        }
    }
}
