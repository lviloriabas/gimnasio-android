package pa.gimnasio

import androidx.compose.ui.graphics.luminance
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class ChartCalendarTest {
    private val sunday=LocalDate.of(2027,1,3)
    private val monday=sunday.plusDays(1)
    @Test fun historyWeekKeepsBothDatesTogetherAcrossNewYear() {
        val start=sunday.minusDays(6)
        assertEquals("Del 28 de dic. de 2026 al 3 de ene. de 2027",Ui().historyWeek(start).replace('\u00a0',' '))
        assertEquals("Dec 28, 2026 \u2013 Jan 3, 2027",Ui(true,true).historyWeek(start).replace('\u00a0',' '))
        assertEquals(1,Ui().historyWeek(start).count { it==' ' })
    }
    @Test fun historyWeekUsesCompactLocalizedDates() {
        val start=LocalDate.of(2026,12,21)
        assertEquals("21-27 de dic. de 2026",Ui().historyWeek(start).replace('\u00a0',' '))
        assertEquals("Dec 21\u201327, 2026",Ui(true,true).historyWeek(start).replace('\u00a0',' '))
        assertEquals("21\u201327 Dec 2026",Ui(true).historyWeek(start).replace('\u00a0',' '))
        val april=LocalDate.of(2026,4,27)
        assertEquals("Del 27 de abr. al 3 de may. de 2026",Ui().historyWeek(april).replace('\u00a0',' '))
        assertEquals("Apr 27 \u2013 May 3, 2026",Ui(true,true).historyWeek(april).replace('\u00a0',' '))
    }
    @Test fun monthNavigationNamesOnlyTheMonthsShown() {
        assertEquals("Dic. – Ene.",Ui().monthSpan(sunday.minusDays(30),sunday))
        assertEquals("Dec – Jan",Ui(true).monthSpan(sunday.minusDays(30),sunday))
        assertEquals("Ene.",Ui().monthSpan(monday.withDayOfMonth(1),monday.withDayOfMonth(31)))
    }
    @Test fun barLabelsUseIncludedDatesEvenAcrossNewYear() {
        assertEquals("28 dic." to "– 3 ene.",Ui().weekLabel(sunday.minusDays(6),sunday))
        assertEquals("4–10" to "ene.",Ui().weekLabel(monday,monday.plusDays(6)))
        assertEquals("4" to "Jan",Ui(true).weekLabel(monday,monday))
    }
    @Test fun spanishWeekdayHeadingsSpellOutTheDateWithoutChangingNumericFormats() {
        val thursday=LocalDate.of(2026,12,31)
        assertEquals("Jueves, 31 de dic. de 2026",Ui().namedDate(thursday))
        assertEquals("Domingo, 3 de ene. de 2027",Ui(monthFirst=true).namedDate(sunday))
        assertEquals("31/12/2026",Ui().date(thursday))
        assertEquals("12/31/2026",Ui(monthFirst=true).date(thursday))
        assertEquals("Thursday, 12/31/2026",Ui(english=true,monthFirst=true).namedDate(thursday))
    }
    @Test fun spanishAbbreviationsShareOnePeriodAcrossHeadingsRangesAndCharts() {
        val ui=Ui()
        val months=listOf("ene.","feb.","mar.","abr.","may.","jun.","jul.","ago.","sept.","oct.","nov.","dic.")
        months.forEachIndexed { index,month ->
            val day=LocalDate.of(2026,index+1,1)
            assertTrue(ui.namedDate(day).endsWith(", 1 de $month de 2026"))
            assertEquals("1 $month",ui.shortDate(day))
            assertEquals("1" to month,ui.weekLabel(day,day))
            assertEquals("1 – 7 $month 2026",ui.interval(day,day.plusDays(6)))
        }
        assertEquals("28 dic. 2026 – 3 ene. 2027",ui.interval(sunday.minusDays(6),sunday))
        assertEquals("ene. 3 2027",Ui(monthFirst=true).shortDate(sunday,true))
        assertEquals("Jan 3 2027",Ui(english=true,monthFirst=true).shortDate(sunday,true))
    }
    @Test fun displaySettingsDoNotChangeTheStoredWeight() {
        val prefs=codec.decodeFromString<Local>("{}")
        val kg=inputWeight("100",true)!!
        assertEquals(45.359237,kg,1e-10)
        assertEquals("45,4 kg",prefs.displayUi().mass(kg))
        assertEquals("100.0 lb",prefs.copy(english=true).displayUi().mass(kg))
        val custom=prefs.copy(decimalPoint=false,english=true,pounds=true)
        val ui=codec.decodeFromString<Local>(codec.encodeToString(custom)).displayUi()
        assertEquals("100,0 lb",ui.mass(kg))
        assertEquals("45.4 kg",prefs.copy(pounds=false,decimalPoint=true).displayUi().mass(kg))
        assertTrue(Lift(kg,10,0).canRepeat(kg))
        assertEquals(inputWeight("2,5",true),inputWeight("2.5",true))
        assertNull(inputWeight("1",true,true))
        assertNull(inputWeight("1323",true,true))
        assertNull(inputWeight("4410",true))
        assertNull(inputWeight("2.22",false))
        assertNull(inputWeight("12.",true))
    }
    @Test fun startIsAlwaysOnOrBeforeTheGivenDay() {
        for(offset in -370L..370L) for(first in listOf(true,false)) {
            val date=sunday.plusDays(offset)
            val week=date.startOfWeek(first)
            assertEquals(if(first) 7 else 1,week.dayOfWeek.value)
            assertTrue(date in week..week.plusDays(6))
        }
        assertEquals(LocalDate.of(2026,12,28),sunday.startOfWeek(false))
        assertEquals(sunday,monday.startOfWeek(true))
        assertEquals(sunday,sunday.startOfWeek(true))
    }
    @Test fun preferencesRoundTripAndOldCopiesStartMonday() {
        assertFalse(codec.decodeFromString<Local>("{}").sundayFirst)
        val prefs=Local(sundayFirst=true)
        assertTrue(codec.decodeFromString<Local>(codec.encodeToString(prefs)).sundayFirst)
        assertTrue(Ui().namedDate(sunday).startsWith("Domingo, "))
        assertTrue(Ui(true).namedDate(monday).startsWith("Monday, "))
        val range=Ui().interval(sunday.minusDays(6),sunday)
        assertTrue("2026" in range && "2027" in range)
    }
    @Test fun gridAndStreakMoveTogetherWithoutMovingDates() {
        val month=YearMonth.of(2026,3)
        assertEquals(5,calendarWeeks(month,true).size)
        assertEquals(month.atDay(1),calendarWeeks(month,true).first().first())
        assertEquals(month.atDay(1),calendarWeeks(month).first().last())
        val visits=listOf(sunday,monday)
        val a=attendance(visits,monday,2)
        val b=attendance(visits,monday,2,sundayFirst=true)
        assertEquals(a.visits,b.visits)
        assertEquals(1,a.thisWeek)
        assertEquals(2,b.thisWeek)
        assertEquals(0,a.current)
        assertEquals(1,b.current)
        assertEquals(2,attendance(visits,monday,DAILY,sundayFirst=true).current)
    }
    @Test fun filtersByCalendarAndCanReachPastTheOldCaps() {
        val last=LocalDate.of(2024,3,31)
        val data=(90L downTo 0L).map { Sample(last.minusDays(it),80.0) }
        val month=TimeSeries(data,ChartPeriod.MONTH)
        assertEquals(LocalDate.of(2024,3,1),month.first)
        assertEquals(31,month.points.size)
        assertEquals(7,TimeSeries(data,ChartPeriod.WEEK).points.size)
        assertEquals(data,TimeSeries(data,ChartPeriod.ALL).points)
        val lifts=data.mapIndexed { index,sample ->
            ProgressSession(sample.day.atMidnight(),listOf(IndexedLift(index,1,Lift(20.0,10,0))))
        }
        val summary=ExerciseProgress(lifts,false).summary(Measure.LOAD)!!
        assertEquals(91,summary.timeline.size)
        assertEquals(31,TimeSeries(summary.timeline,ChartPeriod.MONTH).points.size)
    }
    @Test fun nearestUsesElapsedDaysAndPreservesTiedReadings() {
        val data=listOf(0L,1L,1L,10L).mapIndexed { i,d -> Sample(monday.plusDays(d),i.toDouble()) }
        val series=TimeSeries(data,ChartPeriod.ALL)
        assertArrayEquals(floatArrayOf(0f,.1f,.1f,1f),series.xs,.001f)
        assertEquals(2,series.nearest(.1f))
        assertEquals(3,series.nearest(.61f))
        assertEquals(0,series.nearest(-1f))
        val tied=TimeSeries(data.subList(1,3),ChartPeriod.ALL)
        assertEquals(.5f,tied.xs.first(),.001f)
        assertEquals(1,tied.nearest(0f))
    }
    @Test fun semanticColorsStayReadableWithEveryAccentAndTheme() {
        for(i in 0..5) for(dark in listOf(false,true)) {
            val scheme=accentScheme(i,dark)
            val tones=dataPalette(scheme)
            assertEquals(scheme.primary,tones.plot)
            for(color in listOf(tones.plot,tones.attention,tones.loss,tones.gain)) {
                for(bg in listOf(scheme.surface,scheme.surfaceContainer)) {
                    val a=color.luminance()
                    val b=bg.luminance()
                    assertTrue((maxOf(a,b)+.05f)/(minOf(a,b)+.05f)>=4.5f)
                }
            }
            assertEquals(tones.gain,tones.change(-1.0,scheme.onSurface,true))
            assertEquals(tones.loss,tones.change(-1.0,scheme.onSurface))
        }
    }
}
