package pa.gimnasio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.roundToInt

internal data class Sample(val day:LocalDate,val amount:Double,val start:Long?=null)

internal fun sampleAt(fraction:Float,count:Int):Int {
    require(count>0)
    return (fraction.coerceIn(0f,1f)*(count-1)).roundToInt()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun Trend(title:String,points:List<Sample>,showLatest:Boolean=true,reps:Boolean=false) {
    val ui=LocalUi.current
    if(points.isEmpty()) {
        Caption(ui("No hay cargas registradas para la gráfica.","No recorded loads to plot."))
        return
    }
    val low=points.minOf { it.amount }
    val high=points.maxOf { it.amount }
    var selected by remember(points,title) { mutableIntStateOf(points.lastIndex) }
    var showValue by remember(points,title) { mutableStateOf(showLatest) }
    val focus=points[selected]
    val ink=colors.primary
    val guide=colors.outlineVariant
    val surface=colors.surfaceContainer
    fun format(n:Double)=if(reps) ui.totalReps(n) else ui.kg(n)+" kg"
    val value=format(focus.amount)
    val stamp=ui.date(focus.day)+if(focus.start!=null && points.count { it.day==focus.day }>1) "  "+clock(focus.start) else ""
    Surface(color=surface,shape=axContainer,border=androidx.compose.foundation.BorderStroke(1.dp,colors.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Heading(title)
            Gap(4)
            if(showValue && !showLatest && points.size>1) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    IconButton({ if(selected>0) selected-- },enabled=selected>0) {
                        Icon(Icons.Rounded.ChevronLeft,ui("Registro anterior","Previous record"))
                    }
                    Column(Modifier.weight(1f).semantics(mergeDescendants=true) {
                        liveRegion=LiveRegionMode.Polite
                    },horizontalAlignment=Alignment.CenterHorizontally) {
                        Text(value,color=ink,style=fonts.titleMedium)
                        Text(stamp,style=fonts.bodySmall,color=colors.onSurfaceVariant)
                    }
                    IconButton({ if(selected<points.lastIndex) selected++ },enabled=selected<points.lastIndex) {
                        Icon(Icons.Rounded.ChevronRight,ui("Registro siguiente","Next record"))
                    }
                }
            } else FlowRow(Modifier.fillMaxWidth().heightIn(min=if(showLatest) 34.dp else 48.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalArrangement=Arrangement.Center) {
                if(showValue) {
                    Text(value,Modifier.padding(end=8.dp).align(Alignment.CenterVertically),color=ink,
                        style=fonts.headlineSmall.copy(fontFeatureSettings="tnum"),fontWeight=FontWeight.Bold)
                    Caption(stamp,Modifier.align(Alignment.CenterVertically))
                } else {
                    Caption(ui("Mín. ","Min. ")+format(low))
                    Caption(ui("Máx. ","Max. ")+format(high))
                }
            }
            if(points.size>1) {
                Canvas(Modifier.fillMaxWidth().height(104.dp).padding(vertical=10.dp,horizontal=6.dp)
                    .semantics {
                        contentDescription="$title  $stamp  $value"
                        customActions=listOf(
                            CustomAccessibilityAction(ui("Registro anterior","Previous record")) {
                                if(selected==0) false else { showValue=true;selected--;true }
                            },
                            CustomAccessibilityAction(ui("Registro siguiente","Next record")) {
                                if(selected==points.lastIndex) false else { showValue=true;selected++;true }
                            })
                    }.pointerInput(points,title) {
                        detectTapGestures { tap ->
                            val next=sampleAt(tap.x/size.width.coerceAtLeast(1),points.size)
                            showValue=showLatest || next!=selected || !showValue
                            selected=next
                        }
                    }) {
                    val pts=points.mapIndexed { i,p ->
                        Offset(i*size.width/points.lastIndex,size.height*(if(high==low) .5f else ((high-p.amount)/(high-low)).toFloat()))
                    }
                    for(i in 0..2) drawLine(guide.copy(alpha=.6f),Offset(0f,size.height*i/2),Offset(size.width,size.height*i/2),1.dp.toPx())
                    pts.zipWithNext { a,b->drawLine(ink,a,b,2.5.dp.toPx(),StrokeCap.Round) }
                    pts.forEach { drawCircle(ink,2.5.dp.toPx(),it) }
                    if(showValue) {
                        val p=pts[selected]
                        drawLine(ink.copy(alpha=.6f),Offset(p.x,0f),Offset(p.x,size.height),1.dp.toPx())
                        drawCircle(surface,7.dp.toPx(),p)
                        drawCircle(ink,5.dp.toPx(),p)
                    }
                }
                FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                    Caption(ui.date(points.first().day))
                    Caption(ui.date(points.last().day))
                }

            }
        }
    }
}
