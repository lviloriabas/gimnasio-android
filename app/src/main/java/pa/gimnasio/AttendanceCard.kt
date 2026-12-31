package pa.gimnasio

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable internal fun historyToday():LocalDate {
    var today by remember { mutableStateOf(date()) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { today=date() }
    LaunchedEffect(today) {
        val midnight=today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        delay((midnight-now()).coerceAtLeast(1L))
        today=date()
    }
    return today
}

private fun Ui.frequency(n:Int)=when(n) {
    DAILY -> this("Todos los días","Every day")
    1 -> this("1 día por semana","1 day a week")
    else -> this("$n días por semana","$n days a week")
}

private fun Ui.periods(n:Int,daily:Boolean)=when {
    daily && n==1 -> this("1 día","1 day")
    daily -> this("$n días","$n days")
    n==1 -> this("1 semana","1 week")
    else -> this("$n semanas","$n weeks")
}

@Composable fun AttendanceCard(
    data:Attendance, selected:LocalDate?, mark:(LocalDate,Boolean)->Unit, change:(Int)->Unit, select:(LocalDate)->Unit
) {
    val ui=LocalUi.current
    var frequencyOpen by rememberSaveable { mutableStateOf(false) }
    var calendarOpen by rememberSaveable { mutableStateOf(false) }
    var pick by rememberSaveable { mutableStateOf<Long?>(null) }
    val n=data.thisWeek
    val goal=data.frequency
    val best=data.best.firstOrNull()?.periods ?: 0
    Surface(shape=axContainer,border=androidx.compose.foundation.BorderStroke(1.dp,colors.outlineVariant),color=colors.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=8.dp)) {
            Row(Modifier.fillMaxWidth().padding(start=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(ui("Racha actual","Current streak"),Modifier.weight(1f),
                    style=fonts.titleSmall,color=colors.onSurfaceVariant)
                TextButton({frequencyOpen=true},contentPadding=PaddingValues(horizontal=6.dp)) {
                    Text(ui.frequency(goal))
                    Icon(Icons.Rounded.ExpandMore,ui("Cambiar frecuencia","Change frequency"),Modifier.size(20.dp))
                }
            }
            Row(Modifier.padding(start=4.dp,bottom=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Orbit(if(data.daily) n/7f else (n.toFloat()/goal).coerceAtMost(1f))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    AnimatedContent(ui.periods(data.current,data.daily),label="Streak") { value ->
                        Text(value,style=fonts.headlineMedium,fontWeight=FontWeight.Bold)
                    }
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                        Caption(ui("Mejor racha","Personal best"))
                        Text(ui.periods(best,data.daily),style=fonts.labelLarge)
                    }
                }
            }
            WeekLabels()
            DateRow(List(7) { data.weekStart.plusDays(it.toLong()) },data,selected) { day ->
                if(day in data.visits && day !in data.manual) select(day)
                else { pick=day.toEpochDay(); calendarOpen=true }
            }
            Row(Modifier.fillMaxWidth().padding(start=6.dp),verticalAlignment=Alignment.CenterVertically) {
                val progress=when {
                    data.daily -> if(data.met) ui("Hoy completado","Done today") else ui("Hoy pendiente","Today pending")
                    data.met -> ui("Meta cumplida","Goal reached")
                    else -> ui("$n de $goal esta semana","$n of $goal this week")
                }
                if(data.met) {
                    Icon(Icons.Rounded.CheckCircle,null,Modifier.size(18.dp),tint=dataColors.gain)
                    Spacer(Modifier.width(6.dp))
                }
                Text(progress,Modifier.weight(1f),style=fonts.bodyMedium,color=if(data.met) dataColors.gain else colors.onSurfaceVariant)
                TextButton({pick=null;calendarOpen=true},contentPadding=PaddingValues(horizontal=6.dp)) {
                    Icon(Icons.Rounded.CalendarMonth,null,Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(ui("Calendario","Calendar"))
                }
            }
        }
    }
    if(frequencyOpen) Sheet({frequencyOpen=false}) {
        Heading(ui("Frecuencia","Frequency"))
        Caption(ui("Cada día con entrenamiento o asistencia manual cuenta una vez. ",
            "Workouts and manual visits count once per day. ")+ui.weekSpan())
        Column(Modifier.selectableGroup()) {
            for(i in 1..DAILY) {
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .selectable(i==goal,role=Role.RadioButton,onClick={
                        if(i!=goal) change(i)
                        frequencyOpen=false
                    }).heightIn(min=54.dp).padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically) {
                    RadioButton(i==goal,onClick=null)
                    Spacer(Modifier.width(16.dp))
                    Text(ui.frequency(i))
                }
            }
        }
        Caption(ui("Al cambiar la frecuencia se recalculan las rachas de todo el historial.",
            "Changing the frequency recalculates streaks across your full history."))
    }
    if(calendarOpen) Sheet({calendarOpen=false}) {
        VisitCalendar(data,selected,pick?.let(LocalDate::ofEpochDay),mark,
            choose={ pick=it.toEpochDay() }) { day -> calendarOpen=false;select(day) }
    }
}

// The satellite travels along its orbit as visits accumulate through the week.
@Composable private fun Orbit(progress:Float) {
    val fraction by animateFloatAsState(progress,label="Visits")
    val planet=if(progress>=1f) dataColors.gain else dataColors.plot
    val gap=colors.surfaceContainer
    Canvas(Modifier.size(56.dp)) {
        val d=size.minDimension
        val top=Offset(.05f*d,.35f*d)
        val oval=Size(.90f*d,.30f*d)
        rotate(-32f) {
            drawOval(planet,top,oval,style=Stroke(.044f*d))
            drawCircle(gap,.36f*d)
            drawCircle(planet,.32f*d)
            drawArc(gap,0f,180f,false,top,oval,style=Stroke(.12f*d))
            drawArc(planet,0f,180f,false,top,oval,style=Stroke(.044f*d,cap=StrokeCap.Round))
        }
        rotate(250f*fraction) {
            drawCircle(gap,.093f*d,Offset(.5f*d,.065f*d))
            drawCircle(planet,.057f*d,Offset(.5f*d,.065f*d))
        }
    }
}

@Composable internal fun WeekLabels() {
    val ui=LocalUi.current
    Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        for(label in if(ui.sundayFirst) ui("DLMXJVS","SMTWTFS") else ui("LMXJVSD","MTWTFSS")) {
            Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                Text(label.toString(),style=fonts.labelMedium,color=colors.onSurfaceVariant)
            }
        }
    }
}

@Composable private fun DateRow(
    days:List<LocalDate?>,data:Attendance,selected:LocalDate?,select:(LocalDate)->Unit
) {
    val ui=LocalUi.current
    Row(Modifier.fillMaxWidth()) {
        for(day in days) {
            if(day==null) { Spacer(Modifier.weight(1f));continue }
            val visited=day in data.visits
            val today=day==data.today
            val chosen=day==selected
            val description=listOfNotNull(ui.namedDate(day),
                if(today) ui("Hoy","Today") else null,
                if(day in data.manual) ui("Asistencia manual","Manual visit") else if(visited) ui("Entrenamiento","Workout") else null).joinToString(", ")
            val label=when {
                day in data.manual -> ui("Editar asistencia","Edit visit")
                visited -> ui("Ver sesiones","View workouts")
                else -> ui("Marcar asistencia","Mark visit")
            }
            val action=if(day<=data.today) Modifier.clip(CircleShape).clickable(role=Role.Button,
                onClickLabel=label) { select(day) } else Modifier
            Box(Modifier.weight(1f).heightIn(min=48.dp).then(action).semantics(mergeDescendants=true) {
                contentDescription=description
                if(day<=data.today) this.selected=chosen
            },contentAlignment=Alignment.Center) {
                val ring=when {
                    chosen -> Modifier.border(2.dp,colors.tertiary,CircleShape)
                    today -> Modifier.border(1.5.dp,colors.primary,CircleShape)
                    else -> Modifier
                }
                Box(Modifier.size(40.dp).then(ring),contentAlignment=Alignment.Center) {
                    val fill=when {
                        day in data.manual -> Modifier.background(colors.primaryContainer,RoundedCornerShape(9.dp))
                        visited -> Modifier.background(colors.primary,CircleShape)
                        else -> Modifier
                    }
                    Box(Modifier.size(32.dp).then(fill),contentAlignment=Alignment.Center) {
                        Text(day.dayOfMonth.toString(),Modifier.clearAndSetSemantics {},
                            style=fonts.labelLarge,fontWeight=if(visited || today) FontWeight.Bold else FontWeight.Normal,
                            color=when {
                                day in data.manual -> colors.onPrimaryContainer
                                visited -> colors.onPrimary
                                today -> colors.primary
                                day>data.today -> colors.onSurfaceVariant.copy(alpha=.52f)
                                else -> colors.onSurfaceVariant
                            })
                    }
                }
            }
        }
    }
}

@Composable private fun VisitCalendar(data:Attendance,selected:LocalDate?,pick:LocalDate?,
    mark:(LocalDate,Boolean)->Unit,choose:(LocalDate)->Unit,select:(LocalDate)->Unit) {
    val ui=LocalUi.current
    val current=YearMonth.from(data.today)
    val oldest=YearMonth.of(1,1)
    val months=ChronoUnit.MONTHS.between(oldest,current).toInt()
    val initial=YearMonth.from(pick ?: selected ?: data.today)
    val pager=rememberPagerState(
        initialPage=ChronoUnit.MONTHS.between(oldest,initial).toInt().coerceIn(0,months),
        pageCount={months+1}
    )
    val scope=rememberCoroutineScope()
    val index=pager.currentPage
    val month=oldest.plusMonths(index.toLong())
    val editing=pick?.takeIf { it<=data.today && YearMonth.from(it)==month && (it !in data.visits || it in data.manual) }
    val count=data.visits.count { YearMonth.from(it)==month }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Heading(ui("Calendario","Calendar"),Modifier.weight(1f))
        TextButton({scope.launch { pager.animateScrollToPage(months) }},enabled=index!=months) {
            Text(ui("Este mes","This month"))
        }
    }
    Column {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
            verticalAlignment=Alignment.CenterVertically) {
            IconButton({scope.launch { pager.animateScrollToPage(index-1) }},enabled=index>0) {
                Icon(Icons.Rounded.ChevronLeft,ui("Mes anterior","Previous month"))
            }
            Text(month.monthValue.toString().padStart(2,'0')+"/"+month.year,
                style=fonts.titleLarge,fontWeight=FontWeight.Bold)
            IconButton({scope.launch { pager.animateScrollToPage(index+1) }},enabled=index<months) {
                Icon(Icons.Rounded.ChevronRight,ui("Mes siguiente","Next month"))
            }
        }
        WeekLabels()
        HorizontalPager(pager,Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) { page ->
            val weeks=remember(oldest,page,ui.sundayFirst) { calendarWeeks(oldest.plusMonths(page.toLong()),ui.sundayFirst) }
            // Reserve six weeks so month navigation stays under the same fingertip.
            Column(Modifier.heightIn(min=288.dp),verticalArrangement=Arrangement.SpaceEvenly) {
                for(week in weeks) DateRow(week,data,editing ?: selected) { day ->
                    if(day in data.visits && day !in data.manual) select(day) else choose(day)
                }
            }
        }
    }
    if(editing!=null) {
        val marked=editing in data.manual
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading(ui.date(editing))
                Caption(if(marked) ui("Asistencia manual","Manual visit") else ui("Sin sesión","No workout"))
            }
            FilledTonalButton({mark(editing,!marked)}) {
                Text(if(marked) ui("Quitar marca","Remove visit") else ui("Marcar asistencia","Mark visit"))
            }
        }
    } else {
        Caption(ui("Toca un día para marcar asistencia o ver sus entrenamientos.",
            "Tap a day to mark a visit or see its workouts."))
    }
    Caption(when(count) {
        0 -> ui("Sin visitas este mes","No visits this month")
        1 -> ui("1 visita este mes","1 visit this month")
        else -> ui("$count visitas este mes","$count visits this month")
    })
    if(data.best.isNotEmpty()) {
        HorizontalDivider()
        Heading(ui("Mejores rachas","Best streaks"))
        data.best.forEach { run ->
            Column {
                val range=if(run.first==run.last) ui.date(run.first)
                    else ui.date(run.first)+" – "+ui.date(run.last)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Caption(range,Modifier.weight(1f))
                    Text(ui.periods(run.periods,data.daily),style=fonts.labelLarge,color=colors.primary)
                }
                Gap(6)
                LinearProgressIndicator({run.periods.toFloat()/data.best.first().periods},Modifier.fillMaxWidth())
            }
        }
    }
}
