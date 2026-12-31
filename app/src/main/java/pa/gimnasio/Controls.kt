package pa.gimnasio

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Fit short, fixed labels only when the scaled Material style would break a word.
@Composable internal fun FittedLabel(text:String,style:androidx.compose.ui.text.TextStyle) {
    androidx.compose.foundation.text.BasicText(text,maxLines=1,style=style,
        autoSize=androidx.compose.foundation.text.TextAutoSize.StepBased(8.sp,style.fontSize,.5.sp))
}

@Composable internal fun Choices(labels:List<String>,active:Int,fitLabels:Boolean=false,onSelect:(Int)->Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact=!fitLabels && maxWidth.value/LocalDensity.current.fontScale < labels.size*70
        val strip=if(compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier
        Row(Modifier.fillMaxWidth().selectableGroup().then(strip),horizontalArrangement=Arrangement.spacedBy(3.dp)) {
            labels.forEachIndexed { i,label ->
                val checked=i==active
                val fill by animateColorAsState(if(checked) colors.primaryContainer else colors.surfaceContainerHigh,label="Choice")
                val start=if(i==0 || checked) 26.dp else 6.dp
                val end=if(i==labels.lastIndex || checked) 26.dp else 6.dp
                val size=if(compact) Modifier.widthIn(min=88.dp) else Modifier.weight(1f)
                Box(size.clip(RoundedCornerShape(start,end,end,start)).background(fill)
                    .selectable(checked,role=Role.RadioButton) { if(!checked) onSelect(i) }
                    .heightIn(min=48.dp).padding(horizontal=if(compact) 12.dp else 3.dp,vertical=6.dp),
                    contentAlignment=Alignment.Center) {
                    val style=fonts.labelLarge.copy(textAlign=TextAlign.Center,
                        fontWeight=if(checked) FontWeight.Bold else FontWeight.Medium,
                        color=if(checked) colors.onPrimaryContainer else colors.onSurfaceVariant)
                    if(fitLabels) FittedLabel(label,style) else Text(label,style=style)
                }
            }
        }
    }
}

@Composable internal fun Stat(label:String,value:String,modifier:Modifier=Modifier,ink:androidx.compose.ui.graphics.Color=colors.onSurface) {
    Column(modifier.semantics(mergeDescendants=true) {}) {
        Caption(label)
        Text(value,style=fonts.titleMedium.copy(fontFeatureSettings="tnum"),fontWeight=FontWeight.SemiBold,color=ink)
    }
}

@Composable internal fun DataRow(label:String,value:String,modifier:Modifier=Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants=true) {},
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Caption(label,Modifier.weight(1f))
        Text(value,style=fonts.bodyMedium.copy(fontFeatureSettings="tnum"),fontWeight=FontWeight.Medium)
    }
}

internal val narrowLayout:Boolean
    @Composable get() {
        val windowWidth=LocalWindowInfo.current.containerSize.width
        return with(LocalDensity.current) { windowWidth.toDp().value / fontScale < 340f }
    }
