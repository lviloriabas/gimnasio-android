package pa.gimnasio

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Gap(6)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Anatomy(totals,Modifier.fillMaxWidth(.43f).aspectRatio(1f).align(Alignment.Top),volumeScale=true)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(ui("Series equivalentes","Equivalent sets"),style=fonts.labelLarge,color=colors.onSurfaceVariant)
            (if(expanded) groups else groups.take(3)).forEach { MuscleTotal(it.key,it.value) }
            if(groups.size>3) TextButton({expanded=!expanded},contentPadding=PaddingValues(horizontal=0.dp)) {
                Text(if(expanded) ui("Ver menos","Show less") else ui("Ver los ${groups.size} grupos","All ${groups.size} groups"))
            }
        }
    }
    Gap(6)
    HorizontalDivider()
}

@Composable private fun MuscleTotal(name:String,count:Double) {
    val ui=LocalUi.current
    Row(Modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically) {
        Spacer(Modifier.size(10.dp).background(colors.primary.copy(alpha=weeklyAlpha(count)),CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(ui.name(name),Modifier.weight(1f),style=fonts.bodyMedium)
        Spacer(Modifier.width(4.dp))
        Text(ui.number(count.fmt()),style=fonts.labelLarge)
    }
}
