package pa.gimnasio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

internal fun equivalentSets(rows:List<Entry>,catalog:Map<String,Exercise>):Map<String,Double> {
    val totals=mutableMapOf<String,Double>()
    for(row in rows) {
        val count=row.work.size
        if(count==0) continue
        for((muscle,factor) in catalog[row.name]?.muscles.orEmpty()) {
            if(factor>0) totals[muscle]=totals.getOrDefault(muscle,0.0)+count*factor
        }
    }
    return totals.entries.sortedByDescending { it.value }.associate { it.toPair() }
}

// Same scale across weeks. Keep small contributions visible and soften the increase at high volumes.
internal fun weeklyAlpha(sets:Double)=(.26+.74*sets/(sets+6)).toFloat()

@Composable internal fun WeeklyAnatomy(totals:Map<String,Double>) {
    val ui=LocalUi.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    val groups=totals.entries.toList()
    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
        Gap(8)
        Anatomy(totals,Modifier.fillMaxWidth().height(184.dp),volumeScale=true)
        Gap(6)
        Text(ui("Series equivalentes","Equivalent sets"),style=fonts.titleSmall)
        Gap(6)
        BoxWithConstraints(Modifier.widthIn(max=if(groups.size==1) 240.dp else 540.dp).fillMaxWidth()) {
            val columns=if(maxWidth.value/LocalDensity.current.fontScale>=310 && groups.size>1) 2 else 1
            Column {
                for(pair in (if(expanded) groups else groups.take(4)).chunked(columns)) {
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(24.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        for((name,count) in pair) MuscleTotal(name,count,Modifier.weight(1f))
                        if(pair.size<columns) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        if(groups.size>4) {
            TextButton({expanded=!expanded}) {
                Text(if(expanded) ui("Ver menos","Show less") else ui("Ver los ${groups.size} grupos","All ${groups.size} groups"))
            }
        }
    }
}

@Composable private fun MuscleTotal(name:String,count:Double,modifier:Modifier) {
    val ui=LocalUi.current
    Row(modifier.semantics(mergeDescendants=true) {}.padding(vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
        Spacer(Modifier.size(10.dp).background(colors.primary.copy(alpha=weeklyAlpha(count)),CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(ui.name(name),Modifier.weight(1f),style=fonts.bodyMedium)
        Spacer(Modifier.width(4.dp))
        Text(ui.number(count.fmt()),style=fonts.labelLarge)
    }
}
