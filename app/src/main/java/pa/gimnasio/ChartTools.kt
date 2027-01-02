package pa.gimnasio

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

internal data class DataColors(val plot:Color,val gain:Color,val loss:Color,val attention:Color) {
    fun change(delta:Double,neutral:Color,inverted:Boolean=false):Color {
        val direction=if(inverted) -delta else delta
        return when {
            direction>.049 -> gain
            direction<-.049 -> loss
            else -> neutral
        }
    }
}

// Retain the meaning of each hue even with a graphite accent. Limit tinting to
// preserve text contrast on both the page and chart surfaces.
internal fun dataPalette(scheme:ColorScheme):DataColors {
    val dark=scheme.surface.luminance()<.35f
    fun tone(light:Long,night:Long):Color {
        val base=Color(if(dark) night else light)
        val mixed=lerp(base,scheme.primary,.12f)
        fun readable(on:Color):Boolean {
            val a=on.luminance()
            val b=mixed.luminance()
            return (maxOf(a,b)+.05f)/(minOf(a,b)+.05f)>=4.5f
        }
        return if(readable(scheme.surface) && readable(scheme.surfaceContainer)) mixed else base
    }
    return DataColors(scheme.primary,tone(0xFF00643F,0xFF6FE0AB),
        tone(0xFFAD283B,0xFFFF9BA2),tone(0xFF854800,0xFFFFCA68))
}
internal val dataColors:DataColors
    @Composable get() {
        val scheme=colors
        return remember(scheme) { dataPalette(scheme) }
    }

private val spanish=Locale.forLanguageTag("es")
private val Ui.locale get()=if(english) Locale.US else spanish
private fun Ui.shortMonth(day:LocalDate):String {
    // Android and the JVM may supply the abbreviation with or without a period.
    val month=day.month.getDisplayName(TextStyle.SHORT,locale).trimEnd('.')
    return if(english) month else "$month."
}

internal fun Ui.namedDate(day:LocalDate):String {
    val weekday=day.dayOfWeek.getDisplayName(TextStyle.FULL,locale).replaceFirstChar { it.uppercaseChar() }
    val text=if(english) date(day) else "${day.dayOfMonth} de ${shortMonth(day)} de ${day.year}"
    return "$weekday, $text"
}
internal fun Ui.weekSpan()=if(sundayFirst) this("De domingo a sábado","Sunday to Saturday")
    else this("De lunes a domingo","Monday to Sunday")

internal fun Ui.monthSpan(from:LocalDate,to:LocalDate):String {
    fun label(day:LocalDate)=shortMonth(day).replaceFirstChar { it.uppercaseChar() }
    return if(from.month==to.month) label(from) else "${label(from)} – ${label(to)}"
}

internal fun Ui.weekLabel(from:LocalDate,to:LocalDate):Pair<String,String> {
    if(from.month!=to.month || from.year!=to.year) return shortDate(from) to ("– "+shortDate(to))
    val days=if(from==to) from.dayOfMonth.toString() else "${from.dayOfMonth}–${to.dayOfMonth}"
    return days to shortMonth(from)
}

internal fun Ui.shortDate(day:LocalDate,year:Boolean=false):String {
    val month=shortMonth(day)
    val text=if(monthFirst) "$month ${day.dayOfMonth}" else "${day.dayOfMonth} $month"
    return if(year) "$text ${day.year}" else text
}
internal fun Ui.interval(a:LocalDate,b:LocalDate,year:Boolean=true):String {
    if(a==b) return shortDate(a,year)
    val (first,second)=intervalParts(a,b,year)
    return "$first – $second"
}

private fun Ui.intervalParts(a:LocalDate,b:LocalDate,year:Boolean):Pair<String,String> {
    val first=if(a.month==b.month && a.year==b.year && !monthFirst) a.dayOfMonth.toString()
        else shortDate(a,a.year!=b.year)
    val second=if(a.month==b.month && a.year==b.year && monthFirst)
        b.dayOfMonth.toString()+if(year) " ${b.year}" else "" else shortDate(b,year || a.year!=b.year)
    return first to second
}

internal fun Ui.historyWeek(start:LocalDate):String {
    val end=start.plusDays(6)
    val sameMonth=start.month==end.month
    val separator=this("-","\u2013")
    fun date(day:LocalDate,includeYear:Boolean):String {
        val days=if(sameMonth) "${start.dayOfMonth}$separator${end.dayOfMonth}" else day.dayOfMonth.toString()
        val month=shortMonth(day)
        val text=when {
            !english -> "$days de $month" + if(includeYear) " de ${day.year}" else ""
            monthFirst -> "$month $days" + if(includeYear) ", ${day.year}" else ""
            else -> "$days $month" + if(includeYear) " ${day.year}" else ""
        }
        return text.replace(' ','\u00a0')
    }
    val last=date(end,true)
    if(sameMonth) return last
    val first=date(start,start.year!=end.year)
    return this("Del\u00a0$first al\u00a0$last","$first \u2013 $last")
}

internal enum class ChartPeriod {
    WEEK, MONTH, THREE, SIX, YEAR, ALL;
    fun start(end:LocalDate,oldest:LocalDate):LocalDate = when(this) {
        WEEK -> end.minusDays(6)
        MONTH -> end.minusMonths(1).plusDays(1)
        THREE -> end.minusMonths(3).plusDays(1)
        SIX -> end.minusMonths(6).plusDays(1)
        YEAR -> end.minusYears(1).plusDays(1)
        ALL -> oldest
    }
    fun label(ui:Ui)=when(this) {
        WEEK -> ui("1 semana","1 week")
        MONTH -> ui("1 mes","1 month")
        THREE -> ui("3 meses","3 months")
        SIX -> ui("6 meses","6 months")
        YEAR -> ui("1 año","1 year")
        ALL -> ui("Todo","All time")
    }
}

@Composable internal fun ChartHeader(title:String,period:ChartPeriod,onPeriod:(ChartPeriod)->Unit) {
    val ui=LocalUi.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Heading(title,Modifier.weight(1f))
        Box {
            TextButton({ menu=true },contentPadding=PaddingValues(horizontal=5.dp),
                modifier=Modifier.semantics { contentDescription=ui("Período de la gráfica","Chart period") }) {
                Text(period.label(ui))
                Icon(Icons.Rounded.ExpandMore,null,Modifier.size(19.dp))
            }
            DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                ChartPeriod.entries.forEach { p ->
                    DropdownMenuItem(text={Text(p.label(ui))},trailingIcon={ RadioButton(p==period,null) },
                        modifier=Modifier.semantics { selected=p==period },
                        onClick={ menu=false;onPeriod(p) })
                }
            }
        }
    }
}
