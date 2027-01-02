package pa.gimnasio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.util.Locale

private fun hms(seconds:Long)=String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60)
private fun timeLabel(ms:Long)=hms((ms-date(ms).atMidnight())/1000)

@Composable internal fun TimeEditor(initial:Long,bounds:LongRange,begin:Long?=null,close:()->Unit,apply:(Long)->Unit) {
    val ui=LocalUi.current
    val duration=begin!=null
    val base=begin ?: date(initial).atMidnight()
    val values=hms((initial-base).coerceAtLeast(0)/1000).split(":")
    var h by rememberSaveable { mutableStateOf(values[0]) }
    var m by rememberSaveable { mutableStateOf(values[1]) }
    var s by rememberSaveable { mutableStateOf(values[2]) }
    var midnight by rememberSaveable { mutableLongStateOf(base) }
    var calendar by rememberSaveable { mutableStateOf(false) }
    val candidate=midnight+((h.toLongOrNull() ?: 0)*3600+(m.toLongOrNull() ?: 0)*60+(s.toLongOrNull() ?: 0))*1000
    val time=when {
        candidate==(initial-base)/1000*1000+base -> initial
        candidate<bounds.first && bounds.first-candidate<1000 -> bounds.first
        else -> candidate
    }
    val valid=time in bounds && h.isNotEmpty() && m.isNotEmpty() && s.isNotEmpty()
    Sheet(close) {
        Heading(if(duration) ui("Duración del entrenamiento","Workout duration") else ui("Hora de finalización","Finish time"))
        if(!duration && date(bounds.first)!=date(bounds.last)) SettingLink(ui.date(date(midnight))) { calendar=true }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            @Composable fun field(label:String,value:String,max:Int,change:(String)->Unit) {
                OutlinedTextField(value,{ if(it.isEmpty() || it.length<=max.toString().length && it.toIntOrNull() in 0..max) change(it) },
                    Modifier.weight(1f),singleLine=true,label={ Text(label) },keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
            }
            field(ui("Horas","Hours"),h,if(duration) 999 else 23) { h=it }
            field("Min",m,59) { m=it }
            field(ui("Seg","Sec"),s,59) { s=it }
        }
        if(duration) Caption(ui("Se ajustará la hora de la última serie.","This changes the last set’s finish time."))
        if(!valid) {
            fun label(t:Long)=if(duration) hms((t-base)/1000) else ui.date(date(t))+" "+timeLabel(t)
            Text(ui("Elige un valor entre ","Choose a value between ")+label(bounds.first)+ui(" y "," and ")+label(bounds.last),color=colors.error)
        }
        Action(ui("Aplicar","Apply"),valid) { apply(time) }
    }
    if(calendar) RecordCalendar(date(midnight),{calendar=false}) { midnight=it.atMidnight();calendar=false }
}

@Composable internal fun SaveTimeSheet(state:State,set:PendingSet,close:()->Unit,save:(Long,Timing)->Unit) {
    val ui=LocalUi.current
    var custom by rememberSaveable { mutableStateOf(false) }
    val at=rememberSaveable { now() }
    val lower=set.opened
    val typical=remember(set,state.local.reminders.detect) {
        if(state.local.reminders.detect) state.typicalTime(set) else null
    }
    val unusual=remember(set,at) { state.unusual(set,at) }
    if(custom) {
        TimeEditor(at,lower..at,close={custom=false}) { save(it,Timing.MANUAL) }
        return
    }
    Sheet(close) {
        Heading(if(unusual) ui("¿Terminaste antes?","Finished earlier?") else ui("¿Cuándo terminaste?","When did you finish?"))
        Caption(set.exercise+ui(", serie ",", set ")+(set.index+1))
        if(unusual) Text(ui("La serie lleva abierta ","The set has been open for ")+elapsed((at-set.opened)/1000)+".")
        val estimate=typical?.plus(set.opened)
        if(estimate!=null && estimate in lower until at && estimate>=state.alertBase(set)) {
            Caption(ui("Tiempo habitual entre abrir y guardar la serie","Typical time from opening to saving")+"  "+elapsed(typical/1000))
            Action(ui("Usar hora estimada","Use estimated time")+"  "+timeLabel(estimate)) { save(estimate,Timing.ESTIMATED) }
        }
        SettingLink(ui("Ahora","Now")+"  "+timeLabel(at)) { save(at,Timing.RECORDED) }
        for(seconds in listOf(30,60,120,300)) {
            val time=at-seconds*1000
            if(time<lower) continue
            val amount=if(seconds<60) "30 s" else "${seconds/60} min"
            SettingLink(ui("Hace $amount","$amount ago")+"  "+timeLabel(time)) { save(time,Timing.MANUAL) }
        }
        SettingLink(ui("Elegir hora","Choose time")) { custom=true }
    }
}

@Composable internal fun PendingDecision(state:State,db:Store,close:()->Unit,edit:()->Unit,canPause:Boolean=false,proceed:()->Unit) {
    val ui=LocalUi.current
    val set=state.local.draft?.pendingSet ?: return
    var choose by rememberSaveable(set.opened) { mutableStateOf(false) }
    fun confirm(time:Long,timing:Timing) {
        db.update { it.confirmSet(set,time,timing) }
        if(db.state.value.local.draft?.pendingSet==null) proceed()
    }
    if(choose) {
        SaveTimeSheet(state,set,{choose=false},::confirm)
        return
    }
    Sheet(close) {
        Heading(ui("Serie pendiente","Unsaved set"))
        Text(set.exercise+ui(", serie ",", set ")+(set.index+1))
        if(set.ready()) {
            Caption(ui.mass(set.kg!!)+"   "+set.reps+" reps")
            Action(ui("Guardar serie","Save set")) {
                val at=now()
                if(state.unusual(set,at)) choose=true else confirm(at,Timing.RECORDED)
            }
            TextButton({choose=true}) { Text(ui("Guardar con otra hora","Save at another time")) }
        }
        if(canPause) TextButton({
            db.edit { it.pauseSet(set) }
            proceed()
        }) { Text(ui("Continuar sin guardar","Continue without saving")) }
        TextButton(edit) { Text(ui("Volver a la serie","Return to set")) }
        TextButton({
            db.edit { it.changeSet(set,null) }
            proceed()
        }) { Text(ui("Descartar y continuar","Discard and continue"),color=colors.error) }
    }
}
