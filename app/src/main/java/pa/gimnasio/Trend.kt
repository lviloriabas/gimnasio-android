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
import androidx.compose.runtime.saveable.rememberSaveable
import java.time.temporal.ChronoUnit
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

internal class TimeSeries(all:List<Sample>,period:ChartPeriod) {
    val last=all.last().day
    val first=period.start(last,all.first().day)
    val points=all.dropWhile { it.day<first }
    val low=points.minOf { it.amount }
    val high=points.maxOf { it.amount }
    val days=ChronoUnit.DAYS.between(first,last)
    val xs=FloatArray(points.size) { i ->
        if(days==0L) .5f else ChronoUnit.DAYS.between(first,points[i].day).toFloat()/days
    }
    // Match the tap to a date rather than a record number. The step buttons
    // remain available when two or more entries have exactly the same date.
    fun nearest(fraction:Float):Int {
        val x=fraction.coerceIn(0f,1f)
        val hit=xs.binarySearch(x)
        val i=if(hit>=0) hit else {
            val right=-hit-1
            when {
                right==0 -> 0
                right==xs.size -> xs.lastIndex
                x-xs[right-1]<xs[right]-x -> right-1
                else -> right
            }
        }
        var lastAtDate=i
        while(lastAtDate<xs.lastIndex && xs[lastAtDate+1]==xs[i]) lastAtDate++
        return lastAtDate
    }
}

@Composable internal fun Trend(title:String,points:List<Sample>,reps:Boolean=false) {
    if(points.isEmpty()) return
    val ui=LocalUi.current
    var period by rememberSaveable { mutableStateOf(ChartPeriod.MONTH) }
    val series=remember(points,period) { TimeSeries(points,period) }
    val data=series.points
    var selected by remember(series) { mutableIntStateOf(data.lastIndex) }
    val focus=data[selected]
    val ink=dataColors.plot
    val guide=colors.outlineVariant
    val surface=colors.surfaceContainer
    fun format(n:Double)=if(reps) ui.totalReps(n) else ui.kg(n)+" kg"
    val value=format(focus.amount)
    val sameDay=data.getOrNull(selected-1)?.day==focus.day || data.getOrNull(selected+1)?.day==focus.day
    val stamp=ui.date(focus.day)+if(sameDay && focus.start!=null) "  "+clock(focus.start) else ""
    Surface(color=surface,shape=axContainer,border=androidx.compose.foundation.BorderStroke(1.dp,colors.outlineVariant)) {
        Column(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)) {
            ChartHeader(title,period) { period=it }
            Text(ui.interval(series.first,series.last),style=fonts.bodyMedium)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton({ if(selected>0) selected-- },enabled=selected>0) {
                    Icon(Icons.Rounded.ChevronLeft,ui("Registro anterior","Previous record"))
                }
                Column(Modifier.weight(1f).semantics(mergeDescendants=true) { liveRegion=LiveRegionMode.Polite },
                    horizontalAlignment=Alignment.CenterHorizontally) {
                    Text(value,color=ink,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
                    Text(stamp,style=fonts.bodySmall,color=colors.onSurfaceVariant)
                }
                IconButton({ if(selected<data.lastIndex) selected++ },enabled=selected<data.lastIndex) {
                    Icon(Icons.Rounded.ChevronRight,ui("Registro siguiente","Next record"))
                }
            }
            if(data.size==1) {
                Caption(ui("Un registro en este período.","One record in this period."))
                Gap(6)
                return@Column
            }
            val low=series.low
            val high=series.high
            val scale=fonts.labelSmall.copy(color=colors.onSurfaceVariant,fontFeatureSettings="tnum")
            val compact=narrowLayout
            val middle=series.first.plusDays(series.days/2)
            val longRange=series.days>365
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.height(160.dp).widthIn(max=62.dp),horizontalAlignment=Alignment.End,
                    verticalArrangement=if(high==low) Arrangement.Center else Arrangement.SpaceBetween) {
                    fun axis(n:Double)=n.fmt().let { if(ui.english) it else it.replace('.',',') }
                    FittedLabel(axis(high),scale)
                    if(high!=low) {
                        val mid=(low+high)/2
                        if(axis(mid)!=axis(low) && axis(mid)!=axis(high)) FittedLabel(axis(mid),scale)
                        FittedLabel(axis(low),scale)
                    }
                }
                Spacer(Modifier.width(5.dp))
                Column(Modifier.weight(1f)) {
                    Canvas(Modifier.fillMaxWidth().height(160.dp).padding(vertical=11.dp,horizontal=8.dp)
                        .semantics {
                            contentDescription="$title  $stamp  $value"
                            customActions=listOf(
                                CustomAccessibilityAction(ui("Registro anterior","Previous record")) {
                                    if(selected==0) false else { selected--;true }
                                },
                                CustomAccessibilityAction(ui("Registro siguiente","Next record")) {
                                    if(selected==data.lastIndex) false else { selected++;true }
                                })
                        }.pointerInput(series) {
                            detectTapGestures { tap -> selected=series.nearest(tap.x/size.width.coerceAtLeast(1)) }
                        }.pointerInput(series) {
                            detectHorizontalDragGestures { change,_ ->
                                selected=series.nearest(change.position.x/size.width.coerceAtLeast(1))
                            }
                        }) {
                        fun position(i:Int)=Offset(series.xs[i]*size.width,
                            size.height*(if(high==low) .5f else ((high-data[i].amount)/(high-low)).toFloat()))
                        val dash=PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),4.dp.toPx()))
                        for(i in 0..4) {
                            val y=size.height*i/4
                            drawLine(guide.copy(alpha=if(i%2==0) .9f else .4f),Offset(0f,y),Offset(size.width,y),
                                1.dp.toPx(),pathEffect=dash)
                        }
                        val path=Path().apply {
                            moveTo(position(0).x,size.height)
                            data.indices.forEach { i -> val p=position(i); lineTo(p.x,p.y) }
                            lineTo(position(data.lastIndex).x,size.height)
                            close()
                        }
                        drawPath(path,Brush.verticalGradient(listOf(ink.copy(alpha=.23f),ink.copy(alpha=.01f))))
                        for(i in 1..data.lastIndex) drawLine(ink,position(i-1),position(i),2.3.dp.toPx(),StrokeCap.Round)
                        if(data.size<=32) data.indices.forEach {
                            drawCircle(ink,3.2.dp.toPx(),position(it))
                            drawCircle(surface,1.5.dp.toPx(),position(it))
                        }
                        val p=position(selected)
                        drawLine(ink.copy(alpha=.55f),Offset(p.x,0f),Offset(p.x,size.height),1.dp.toPx())
                        drawCircle(ink.copy(alpha=.18f),10.dp.toPx(),p)
                        drawCircle(surface,7.dp.toPx(),p)
                        drawCircle(ink,5.dp.toPx(),p)
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(series.days==0L) Arrangement.Center else Arrangement.SpaceBetween) {
                        Text(ui.shortDate(series.first,longRange),style=scale)
                        if(!compact && series.days>=6 && !longRange) Text(ui.shortDate(middle),style=scale)
                        if(series.days>0) Text(ui.shortDate(series.last,longRange),style=scale)
                    }
                }
            }
            Gap(10)
            FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(ui("Mín. ","Min. ")+format(low),style=fonts.labelMedium)
                Text(ui("Máx. ","Max. ")+format(high),style=fonts.labelMedium)
            }
            Gap(4)
        }
    }
}
