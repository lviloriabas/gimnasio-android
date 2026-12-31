package pa.gimnasio

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
                val scale=fonts.labelSmall.copy(color=colors.onSurfaceVariant,fontFeatureSettings="tnum")
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.height(150.dp).widthIn(max=62.dp),horizontalAlignment=Alignment.End,
                        verticalArrangement=if(high==low) Arrangement.Center else Arrangement.SpaceBetween) {
                        fun axis(n:Double)=n.fmt().let { if(ui.english) it else it.replace('.',',') }
                        FittedLabel(axis(high),scale)
                        if(high!=low) {
                            val mid=(low+high)/2
                            if(axis(mid)!=axis(low) && axis(mid)!=axis(high)) FittedLabel(axis(mid),scale)
                            FittedLabel(axis(low),scale)
                        }
                    }
                    Spacer(Modifier.width(6.dp))
                    Canvas(Modifier.weight(1f).height(150.dp).padding(vertical=11.dp,horizontal=8.dp)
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
                        }.pointerInput(points,title) {
                            detectHorizontalDragGestures { change,_ ->
                                selected=sampleAt(change.position.x/size.width.coerceAtLeast(1),points.size)
                                showValue=true
                            }
                        }) {
                        val pts=points.mapIndexed { i,p ->
                            Offset(i*size.width/points.lastIndex,size.height*(if(high==low) .5f else ((high-p.amount)/(high-low)).toFloat()))
                        }
                        for(i in 0..4) {
                            val y=size.height*i/4
                            drawLine(guide.copy(alpha=if(i%2==0) .8f else .4f),Offset(0f,y),Offset(size.width,y),
                                1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),4.dp.toPx())))
                        }
                        val path=Path().apply {
                            moveTo(0f,size.height)
                            pts.forEach { lineTo(it.x,it.y) }
                            lineTo(size.width,size.height)
                            close()
                        }
                        drawPath(path,Brush.verticalGradient(listOf(ink.copy(alpha=.24f),ink.copy(alpha=.015f))))
                        pts.zipWithNext { a,b->drawLine(ink,a,b,2.5.dp.toPx(),StrokeCap.Round) }
                        if(pts.size<=20) pts.forEach {
                            drawCircle(ink,3.2.dp.toPx(),it)
                            drawCircle(surface,1.5.dp.toPx(),it)
                        }
                        val p=pts[if(showValue) selected else pts.lastIndex]
                        if(showValue) drawLine(ink.copy(alpha=.55f),Offset(p.x,0f),Offset(p.x,size.height),1.dp.toPx())
                        drawCircle(ink.copy(alpha=.18f),10.dp.toPx(),p)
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
