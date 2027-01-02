package pa.gimnasio

import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable internal fun HistoryTable(session:HistorySession,row:Entry) {
    val ui=LocalUi.current
    val numbers=remember(row) { row.slotNumbers() }
    val timed=row.sets.any { it.at>0 }
    val intervals=remember(session,row) { session.withinExerciseIntervals(row) }
    Text(ui("Series","Sets"),Modifier.semantics { heading() },style=fonts.titleSmall,
        color=colors.primary,fontWeight=FontWeight.SemiBold)
    if(row.sets.any { it.timing==Timing.ESTIMATED }) Caption(ui("≈ Hora estimada","≈ Estimated time"))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Keep labels with their values when enlarged type no longer fits the columns.
        val stacked=maxWidth.value/LocalDensity.current.fontScale < (if(timed) 225 else 175)
        Column {
            if(!stacked) {
                SetColumns(ui("N.º","No."),ui("Peso","Weight")+" (${ui.unit})",ui("Reps.","Reps"),
                    if(timed) ui("Hora","Time") else null,header=true)
                HorizontalDivider(color=colors.outlineVariant)
            }
            row.sets.forEachIndexed { index,lift ->
                val number=numbers[index]
                val set=lift.historySet(ui,number)
                if(stacked) {
                    SetLine(set,stacked=true,showTime=timed)
                } else {
                    val description=listOfNotNull(set.label,set.load,set.reps,
                        set.time?.let { ui("Hora de registro $it","Logged at $it") }).joinToString(", ")
                    Column(Modifier.clearAndSetSemantics { contentDescription=description }) {
                        SetColumns(number.toString(),if(lift.missingKg) set.load else ui.kg(lift.kg),
                            ui.number(lift.reps.fmt()),
                            if(timed) set.time ?: "—" else null)
                        if(lift.type=="C") Text(ui("Calentamiento","Warm-up"),Modifier.padding(bottom=4.dp),
                            style=fonts.bodySmall,color=colors.onSurfaceVariant)
                    }
                }
                intervals.getOrNull(index)?.let { seconds ->
                    SetInterval(seconds,number,numbers[index+1])
                }
            }
        }
    }
}

// Center the headers and short values on the same axes, regardless of digit count.
@Composable private fun SetColumns(number:String,load:String,reps:String,time:String?,header:Boolean=false) {
    val style=(if(header) fonts.labelMedium else fonts.bodyMedium).copy(textAlign=TextAlign.Center)
    val muted=colors.onSurfaceVariant
    val ink=if(header) muted else colors.onSurface
    Row(Modifier.fillMaxWidth().padding(vertical=if(header) 6.dp else 8.dp),
        horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(number,Modifier.weight(.6f),style=style,color=muted)
        Text(load,Modifier.weight(1.4f),style=style,color=ink,fontWeight=FontWeight.Medium)
        Text(reps,Modifier.weight(1f),style=style,color=ink)
        if(time!=null) Text(time,Modifier.weight(1f),style=style,color=ink)
    }
}

@Composable private fun SetInterval(seconds:Long,from:Int,to:Int) {
    val ui=LocalUi.current
    val label=ui("Entre las series $from y $to","Between sets $from and $to")+
        ", ${seconds/60} min ${seconds%60} s"
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription=label },
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        HorizontalDivider(Modifier.weight(1f),color=colors.outlineVariant)
        Text(intervalTime(seconds),style=fonts.labelMedium,color=colors.primary)
        HorizontalDivider(Modifier.weight(1f),color=colors.outlineVariant)
    }
}
