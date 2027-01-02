package pa.gimnasio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth

@Composable internal fun RecordCalendar(
    initial:LocalDate,close:()->Unit,recorded:Set<LocalDate> = emptySet(),choose:(LocalDate)->Unit
) {
    val ui=LocalUi.current
    val today=historyToday()
    val last=YearMonth.from(today)
    var anchor by rememberSaveable { mutableLongStateOf(minOf(initial,today).toEpochDay()) }
    val month=YearMonth.from(LocalDate.ofEpochDay(anchor))
    val weeks=remember(month,ui.sundayFirst) { calendarWeeks(month,ui.sundayFirst) }
    Sheet(close) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Heading(ui("Elegir fecha","Choose date"),Modifier.weight(1f))
            TextButton({choose(today)}) { Text(ui("Hoy","Today")) }
        }
        Column {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                @Composable fun jump(n:Long,label:String) {
                    val to=minOf(last,month.plusMonths(n))
                    val icon=when(n) {
                        -12L -> Icons.Rounded.KeyboardDoubleArrowLeft
                        -1L -> Icons.Rounded.ChevronLeft
                        1L -> Icons.Rounded.ChevronRight
                        else -> Icons.Rounded.KeyboardDoubleArrowRight
                    }
                    IconButton({anchor=to.atDay(1).toEpochDay()},enabled=to!=month && to.year>=1970) {
                        Icon(icon,label)
                    }
                }
                jump(-12,ui("Año anterior","Previous year"))
                jump(-1,ui("Mes anterior","Previous month"))
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                    Heading(month.monthValue.toString().padStart(2,'0')+"/"+month.year)
                }
                jump(1,ui("Mes siguiente","Next month"))
                jump(12,ui("Año siguiente","Next year"))
            }
            WeekLabels()
            Gap(6)
            weeks.forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { d ->
                        if(d==null) Spacer(Modifier.weight(1f)) else {
                            val valid=d<=today
                            val picked=d==initial
                            val active=d in recorded
                            Box(Modifier.weight(1f).heightIn(min=48.dp).clip(CircleShape)
                                .clickable(enabled=valid,role=Role.Button) { choose(d) }
                                .semantics {
                                    selected=picked
                                    contentDescription=ui.date(d)+if(active) ui(" con pesaje"," with weigh-in") else ""
                                },contentAlignment=Alignment.Center) {
                                val style=when {
                                    picked -> Modifier.background(colors.primary,CircleShape)
                                    d==today -> Modifier.border(1.dp,colors.primary,CircleShape)
                                    else -> Modifier
                                }
                                Box(Modifier.size(38.dp).then(style),contentAlignment=Alignment.Center) {
                                    val ink=if(picked) colors.onPrimary else if(valid) colors.onSurface else colors.onSurface.copy(alpha=.34f)
                                    Text(d.dayOfMonth.toString(),Modifier.clearAndSetSemantics {},color=ink,style=fonts.labelLarge)
                                    if(active) Box(Modifier.align(Alignment.BottomCenter).padding(bottom=4.dp)
                                        .size(4.dp).background(if(picked) ink else colors.primary,CircleShape))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun SessionEditor(initial:String,s:State,db:Store,active:Boolean,close:(Boolean)->Unit) {
    val ui=LocalUi.current
    val original=remember(initial) { codec.decodeFromString<List<Entry>>(initial) }
    var content by rememberSaveable(initial) { mutableStateOf(initial) }
    val rows=remember(content) { codec.decodeFromString<List<Entry>>(content) }
    val start=original.first().start
    val title=s.logs[start]?.plan ?: s.book.sessionTitles[start]
    val name=sessionName(title,original,s.catalog,ui).muscleLabel()
    var picking by rememberSaveable { mutableStateOf(false) }
    var editIndex by rememberSaveable { mutableIntStateOf(-1) }
    var slot by rememberSaveable { mutableIntStateOf(0) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var failure by rememberSaveable { mutableStateOf("") }
    var timeRow by rememberSaveable { mutableIntStateOf(-1) }
    var timeIndex by rememberSaveable { mutableIntStateOf(-1) }
    var duration by rememberSaveable { mutableStateOf(false) }
    val events=remember(rows) { rows.events() }
    val begin=events.firstOrNull()?.let { if(it.opened in 1..it.saved) it.opened else it.saved }
    val changed=remember(rows) { !original.sameSession(rows) }
    fun leave() { if(changed) discard=true else close(false) }
    fun update(list:List<Entry>) { content=codec.encodeToString(list);failure="" }
    fun open(i:Int,n:Int) { editIndex=i;slot=n }
    BackHandler(enabled=active && changed) { leave() }
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically) {
            IconButton({leave()}) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,ui("Volver","Back")) }
            Text(ui("Editar sesión","Edit workout"),style=fonts.headlineSmall,fontWeight=FontWeight.Bold)
        }
        val alpha=LocalAlpha.current
        val order=remember(original,alpha,ui) { ui.ordered(original.indices.toList(),alpha) { original[it].name } }
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            item {
                Heading(name)
                if(begin!=null && (events.size>1 || events.first().opened>0)) {
                    val last=events.last()
                    SettingLink(ui("Duración","Duration")+"  "+elapsed((last.saved-begin)/1000)) {
                        duration=true
                        timeRow=rows.indexOfFirst { it.name==last.exercise }
                        timeIndex=last.index
                    }
                }
                TextButton({picking=true},contentPadding=PaddingValues(horizontal=0.dp)) {
                    Icon(Icons.Rounded.CalendarMonth,ui("Cambiar fecha","Change date"),Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(ui.date(rows.first().day),style=fonts.titleMedium)
                    Icon(Icons.Rounded.ExpandMore,null)
                }
            }
            items(order,key={it}) { i ->
                val row=rows[i]
                Surface(shape=RoundedCornerShape(22.dp),color=colors.surfaceContainer) {
                    Column(Modifier.padding(horizontal=16.dp,vertical=10.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min=46.dp),verticalAlignment=Alignment.CenterVertically) {
                            Heading(row.name,Modifier.weight(1f))
                            if(row.sets.size<(s.catalog[row.name]?.maxSets ?: 8)) row.addSlot()?.let { n ->
                                IconButton({open(i,n)}) { Icon(Icons.Rounded.Add,ui("Añadir serie","Add set"),tint=colors.primary) }
                            }
                        }
                        val numbers=row.slotNumbers()
                        row.historySets(ui).forEachIndexed { index,set ->
                            if(index>0) Gap(8)
                            Row(Modifier.fillMaxWidth().clickable(onClickLabel=ui("Editar serie","Edit set")) { open(i,numbers[index]) }
                                .heightIn(min=50.dp),verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.weight(1f)) { SetLine(set,true) }
                                TextButton({
                                    timeRow=i
                                    timeIndex=index
                                    duration=false
                                }) { Text(set.time ?: ui("Hora","Time")) }
                                Spacer(Modifier.width(12.dp))
                                Icon(Icons.Rounded.Edit,null,Modifier.size(17.dp),tint=colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
        if(failure.isNotBlank()) Text(ui.status(failure),color=colors.error)
        Gap(8)
        Action(ui("Guardar cambios","Save changes"),changed) {
            try {
                db.saveSession(SessionRevision(original,rows))
                close(true)
            } catch(e:Conflict) { failure=e.message.orEmpty() }
        }
        Gap(12)
    }
    if(timeRow in rows.indices) {
        val row=rows[timeRow]
        val bounds=rows.timeBounds(row,timeIndex,now())
        TimeEditor(row.sets[timeIndex].at.takeIf { it>0 } ?: bounds.first,bounds,
            if(duration) begin else null,{timeRow=-1}) { time ->
            update(rows.retime(row,timeIndex,time))
            timeRow=-1
        }
    }
    if(picking) RecordCalendar(rows.first().day,{picking=false}) { day ->
        update(rows.onDay(day))
        picking=false
    }
    if(discard) Confirm(ui("¿Descartar cambios?","Discard changes?"),
        ui("Se conservará la sesión original.","The original workout will be kept."),
        ui("Descartar","Discard"),{discard=false}) { close(false) }
    if(editIndex in rows.indices) {
        val row=rows[editIndex]
        val prior=row.sets.getOrNull(row.slotNumbers().indexOf(slot))
        val ex=s.catalog[row.name]
        fun set(kg:Double?,count:Int?) {
            val next=rows.toMutableList()
            val corrected=row.correctSet(slot,kg,count)
            val orig=original.onDay(row.day)[editIndex]
            val saved=orig.sets.getOrNull(orig.slotNumbers().indexOf(slot))
            next[editIndex]=if(prior==null && saved!=null && kg!=null) {
                // A set removed and re-added within this draft keeps its original timing.
                val lifts=corrected.sets.toMutableList()
                val index=corrected.slotNumbers().indexOf(slot)
                lifts[index]=lifts[index].copy(at=saved.at,openedAt=saved.openedAt,type=saved.type,timing=saved.timing)
                corrected.copy(sets=lifts)
            } else corrected
            update(next)
            editIndex=-1
        }
        Sheet({editIndex=-1}) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Heading(row.name)
                    Caption(ui("Serie $slot","Set $slot"))
                }
                if(prior!=null && row.sets.size>1) IconButton({set(null,null)}) {
                    Icon(Icons.Rounded.Delete,ui("Quitar serie","Remove set"),tint=colors.error)
                }
            }
            NumberPad((prior ?: row.sets.last()).kg,prior?.reps?.fmt().orEmpty(),
                step=ex?.step ?: 0.1,assisted=ex?.assisted==true,submit=ui("Aplicar","Apply")) { kg,reps ->
                if(prior!=null && prior.kg==kg && prior.reps==reps?.toDouble()) editIndex=-1
                else set(kg,reps)
            }
        }
    }
}

@Composable internal fun TrashScreen(s:State,db:Store,bars:SnackbarHostState) {
    val ui=LocalUi.current
    var empty by rememberSaveable { mutableStateOf(false) }
    var restoring by rememberSaveable { mutableStateOf<String?>(null) }
    var failure by rememberSaveable { mutableStateOf("") }
    val trash=s.local.trash
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(horizontal=20.dp,vertical=8.dp)) {
        if(trash.isEmpty()) item { Caption(ui("La papelera está vacía.","Trash is empty.")) }
        else {
            items(trash,key={it.id}) { item ->
                val session=item.session
                Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Heading(if(session!=null) sessionName(item.log?.plan,session.before,s.catalog,ui).muscleLabel()
                            else ui.mass(requireNotNull(item.weight).kg))
                        Caption(ui.date(item.day))
                        if(session!=null) Caption(ui("Versión anterior","Previous version"))
                    }
                    TextButton({restoring=item.id;failure=""}) { Text(ui("Restaurar","Restore")) }
                }
                Gap(8)
            }
            item {
                TextButton({empty=true}) { Text(ui("Vaciar papelera","Empty trash"),color=colors.error) }
            }
        }
    }
    val record=trash.find { it.id==restoring }
    if(record!=null) Sheet({restoring=null}) {
        Heading(if(record.weight!=null) ui("Restaurar pesaje","Restore weigh-in") else ui("Restaurar sesión","Restore workout"))
        val edit=record.session
        if(edit==null) DataRow(ui.date(record.day),ui.mass(requireNotNull(record.weight).kg))
        else {
            Caption(ui.date(record.day))
            edit.before.forEachIndexed { i,row ->
                if(!row.sameData(edit.after[i])) {
                    Heading(row.name)
                    row.historySets(ui).forEach { SetLine(it,narrowLayout) }
                }
            }
            Caption(ui("Se recuperará la sesión tal como estaba antes de quitar series.",
                "Restores the workout as it was before the sets were removed."))
        }
        if(failure.isNotEmpty()) Text(ui.status(failure),color=colors.error)
        Action(ui("Restaurar","Restore")) {
            try {
                db.recover(record.id)
                restoring=null
                bars.currentSnackbarData?.dismiss()
            } catch(e:Conflict) { failure=e.message.orEmpty() }
        }
    }
    if(empty) Confirm(ui("¿Vaciar papelera?","Empty trash?"),
        ui("Ya no podrás restaurar estos registros desde la app.","You won’t be able to restore these records from the app."),
        ui("Vaciar","Empty"),{empty=false}) { db.emptyTrash(); bars.currentSnackbarData?.dismiss() }
}
