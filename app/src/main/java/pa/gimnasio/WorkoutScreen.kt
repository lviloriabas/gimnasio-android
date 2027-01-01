package pa.gimnasio

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun SessionBar(w:Workout,s:State,db:Store,discard:()->Unit,finish:()->Unit) {
    val ui=LocalUi.current
    var tick by remember { mutableLongStateOf(now()) }
    val first=w.first
    val last=w.last
    LaunchedEffect(first) { if(first!=null) while(true) { tick=now();delay(1000) } }
    val end=remember(s) { s.restEnd() }
    val rest=restSeconds(end,tick)
    val fraction by animateFloatAsState(w.progress,label="Progress")
    val time=elapsed(if(first==null) 0 else ((if(w.progress>=1f) last else tick)-first)/1000)
    val percent=(w.progress*100).toInt().toString()+"%"
    @Composable fun Status() {
        if(rest>0) RestButton(end,rest,db) else Caption(ui.sets(w.count))
    }
    val narrow=narrowLayout
    Surface(color=colors.surfaceContainer) {
        Column {
            LinearProgressIndicator({fraction},Modifier.fillMaxWidth())
            if(narrow) Row(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=6.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Heading(time)
                Status()
                Heading(percent)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                if(!narrow) Column(Modifier.weight(1f)) {
                    Text("$time   $percent",style=fonts.titleMedium.copy(fontFeatureSettings="tnum"),fontWeight=FontWeight.Bold)
                    Status()
                }
                val button=if(narrow) Modifier.weight(1f) else Modifier
                TextButton(discard,button.heightIn(min=48.dp)) { Text(ui("Cancelar","Cancel"),color=colors.error) }
                Spacer(Modifier.width(6.dp))
                Button(finish,button,enabled=w.count>0) { Text(ui("Finalizar","Finish")) }
            }
        }
    }
}
@Composable fun Training(s:State,db:Store,active:Boolean,create:(String)->Unit) {
    val ui=LocalUi.current
    val b=s.visible
    val compact=narrowLayout
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableLongStateOf(0) }
    val w=s.local.draft
    val p=s.currentPlan()
    var choose by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    val manual=s.local.trainingOrders[p.key()]
    val rows=remember(w,p,manual) {
        w?.rows ?: p.goals.map { Entry(it.key,0,emptyList(),it.value) }.withOrder(manual.orEmpty())
    }
    val alphabetic=s.local.alpha && manual==null && w?.ordered!=true
    val historyByName=remember(s.history) { s.history.groupBy { it.name } }
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(w!=null,active) { if(active && w!=null && rows.isEmpty()) adding=true }
    var pendingOnly by rememberSaveable(w!=null) { mutableStateOf(false) }
    val doneCount=rows.count { it.sets.size>=it.target }
    val filter=w!=null && pendingOnly && doneCount in 1 until rows.size
    LaunchedEffect(doneCount,rows.size) { if(doneCount==0 || doneCount==rows.size) pendingOnly=false }
    val displayed=remember(rows,ui,alphabetic,filter) {
        ui.ordered(if(filter) rows.filter { it.sets.size<it.target } else rows,alphabetic) { it.name }
    }
    fun start(extra:Exercise?=null) {
        opened=now()
        db.edit { local->
            val active=local.draft ?: Workout(p,0,rows)
            local.copy(draft=if(extra==null) active else active.include(extra))
        }
    }
    if(adding) ExerciseChooser(s,db,rows.map { it.name }.toSet(),{adding=false}) {
        start(it)
        adding=false
        name=it.name
    }
    val muscles=remember(p,rows,b.catalog) {
        rows.flatMap { b.catalog[it.name]?.muscles.orEmpty().entries }.groupBy { it.key }.mapValues { it.value.maxOf { x->x.value } }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=20.dp)) {
        item {
            val shape=RoundedCornerShape(28.dp)
            Surface(edge.fillMaxWidth().then(if(w==null) Modifier.clip(shape).clickable(
                onClickLabel=ui("Elegir entrenamiento","Choose workout")) { choose=true } else Modifier),
                shape,color=colors.secondaryContainer) {
                Row(Modifier.padding(start=18.dp,top=14.dp,end=10.dp,bottom=14.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if(w==null) Row(verticalAlignment=Alignment.CenterVertically) {
                            Text(s.local.routineName(p.routine,ui),Modifier.weight(1f,fill=false),style=fonts.labelLarge)
                            Icon(Icons.Rounded.ExpandMore,null,Modifier.size(20.dp))
                        } else Text(ui("En curso","In progress"),color=colors.primary,style=fonts.labelLarge)
                        Gap(4)
                        Text(p.title.muscleLabel().ifBlank { ui("Entrenamiento libre","Free workout") },style=if(w==null) fonts.headlineMedium else fonts.titleLarge,fontWeight=FontWeight.Bold)
                        if(p.focus().isNotEmpty() && w==null) Text(ui.name(p.focus()),style=fonts.bodyMedium)
                        Gap(10)
                        if(w==null) {
                            Column {
                                Text(ui.exercises(rows.size),style=fonts.labelLarge)
                                Text(ui.sets(rows.sumOf { it.target }),style=fonts.bodyMedium)
                            }
                        } else if(rows.isNotEmpty()) Text("$doneCount"+ui(" de "," of ")+ui.exercises(rows.size),style=fonts.bodyMedium)
                    }
                    Anatomy(muscles,Modifier.fillMaxWidth(if(w==null) .43f else .30f).aspectRatio(1f))
                }
            }
            if(w==null) {
                Gap()
                Box(edge) { Action(ui("Empezar sesión","Start workout")) { start() } }
            }
            Gap(8)
            Row(edge.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Heading(ui("Ejercicios","Exercises"),Modifier.weight(1f))
                val fullOrder=ui.ordered(rows,alphabetic) { it.name }.map { it.name }
                OrderButton(fullOrder,w!=null) { order ->
                    if(w==null) db.configure { it.applyOrder(p,order,false) }
                    else db.edit { it.applyOrder(p,order,true) }
                }
                TextButton({adding=true}) {
                    Icon(Icons.Rounded.Add,null,Modifier.size(19.dp))
                    Text(ui("Añadir","Add"))
                }
            }
            if(w!=null && doneCount in 1 until rows.size) {
                Box(edge) {
                    Choices(listOf(ui("Todos","All"),ui("Pendientes","Remaining")+" ("+(rows.size-doneCount)+")"),
                        if(filter) 1 else 0) { pendingOnly=it==1 }
                }
            }
            Gap(4)
        }
        itemsIndexed(displayed,key={_,r->r.name}) { idx,r ->
            val ex=b.catalog[r.name] ?: return@itemsIndexed
            val done=r.sets.size>=r.target
            val count=if(w==null) ui.sets(r.target) else r.sets.size.toString()+ui(" de "," of ")+ui.sets(r.target)
            val partial=r.sets.isNotEmpty() && !done
            val shape=RoundedCornerShape(if(idx==0) 24.dp else 5.dp,if(idx==0) 24.dp else 5.dp,
                if(idx==displayed.lastIndex) 24.dp else 5.dp,if(idx==displayed.lastIndex) 24.dp else 5.dp)
            Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=1.dp).clip(shape)
                .background(if(partial) colors.secondaryContainer else colors.surfaceContainer)
                .clickable { opened=now();name=r.name }.padding(horizontal=14.dp,vertical=12.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(w==null) ExerciseThumbnail(ex.name)
                else if(done) Icon(Icons.Rounded.CheckCircle,ui("Completado","Completed"),Modifier.width(36.dp),tint=colors.primary)
                else if(partial) Box(Modifier.width(36.dp),contentAlignment=Alignment.Center) {
                    CircularProgressIndicator({r.sets.size.toFloat()/r.target},Modifier.size(21.dp),strokeWidth=3.dp)
                } else ExerciseThumbnail(ex.name)
                Column(Modifier.weight(1f)) {
                    Text(ex.name,style=fonts.bodyLarge,fontWeight=FontWeight.Medium)
                    Gap(3)
                    if(compact) {
                        Text(count,style=fonts.labelLarge,color=if(done) colors.primary else colors.onSurface)
                        if(w==null) Caption(ex.low.toString()+"–"+ex.high+" reps")
                    }
                    if(r.sets.isEmpty()) {
                        Caption(ui.name(ex.group))
                        if(s.local.timer) Caption(ui("Descanso ","Rest ")+elapsed(ex.rest.toLong()))
                    } else {
                        LoggedSets(r)
                        RecordNotice(remember(historyByName,r,ex.assisted) {
                            personalBests(historyByName[r.name].orEmpty(),r,ex.assisted)
                        })
                    }
                    s.local.exerciseNotes[r.name]?.let { NotePreview(it) }
                }
                if(!compact) Column(Modifier.padding(start=8.dp),horizontalAlignment=Alignment.End) {
                    Text(count,
                        style=fonts.labelLarge,color=if(done) colors.primary else colors.onSurface)
                    if(w==null) Caption(ex.low.toString()+"–"+ex.high+" reps")
                }
            }

        }
        if(w!=null && w.count>0) item {
            TextButton({reset=true},edge) { Text(ui("Borrar todas las series","Clear all sets"),color=colors.error) }
        }
    }
    if(reset) Confirm(ui("¿Borrar las series?","Clear all sets?"),
        ui("La lista de ejercicios se conservará y el cronómetro volverá a cero.","The exercise list will stay and the timer will reset."),
        ui("Borrar","Clear"),{reset=false}) { db.edit { it.copy(draft=it.draft?.clear()) } }
    remove?.let { key ->
        Confirm(ui("¿Quitar ejercicio?","Remove exercise?"),
            ui("Se quitará $key con sus series solo de esta sesión.","Remove $key and its sets from this workout only."),
            ui("Quitar","Remove"),{remove=null}) { db.edit { it.copy(draft=it.draft?.without(key)) } }
    }
    if(choose) ProgramPicker(s,db,{choose=false},{choose=false;create(it)})
    val r=rows.find { it.name==name } ?: return
    // Recalculate the sheet height when the preview turns into the set editor.
    key(r.name,w!=null) {
        val note=s.local.exerciseNotes[r.name].orEmpty()
        val height=with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        Sheet({name=null},compact=w!=null && height<730.dp) {
            val ex=b.catalog.getValue(r.name)
            val today=historyToday()
            val context=remember(s.history,s.logs,s.book,s.local.rules,p,r.name,r.target,today,w?.repeatFrom,ex) {
                s.trainingContext(p,ex,r.target,today)
            }
            val last=context.last
            fun saveNote(text:String) { db.configure { it.withExerciseNote(r.name,text) } }
            if(w!=null) {
                SetEditor(r,ex,context,s.history,s.restEnd(),db,w.first ?: opened,note,::saveNote,{ name=null;remove=r.name }) { index,set ->
                    val lift=set?.copy(openedAt=opened.takeIf { it in 1..set.at } ?: set.at)
                    val edited=w.edit(r.name,index,lift)
                    val changed=if(edited.count==0) edited.copy(start=0) else edited
                    opened=now()
                    db.edit { it.copy(draft=changed) }
                    if(set!=null && index==r.sets.size && index+1>=r.target) name=null
                }
            } else {
                Text(ex.name,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
                ExerciseSummary(ex.name,note,::saveNote) {
                    Caption(ui.sets(r.target))
                    Caption(ex.low.toString()+"–"+ex.high+" reps")
                }
                RuleButton(ex,db,s.local.rules[ex.name],context)
                MovementAndMuscles(ex)
                Heading(ui.name(ex.group))
                val other=ex.muscles.filterKeys { it!=ex.group }.keys
                if(other.isNotEmpty()) Caption(ui("También trabaja ","Also works ")+other.joinToString(", ") { ui.name(it) }.lowercase())
                if(last!=null) {
                    Heading(ui.date(last.day))
                    PreviousSets(last)
                }
                Action(ui("Empezar con este ejercicio","Start with this exercise")) { start() }
            }
        }
    }
}
@Composable private fun PreviousSets(row:Entry) {
    val ui=LocalUi.current
    val sets=remember(row,ui) { row.historySets(ui) }
    val stacked=narrowLayout || row.sets.any { it.type=="C" }
    Column { sets.forEach { SetLine(it,stacked) } }
}

@Composable private fun LoggedSets(row:Entry) {
    val ui=LocalUi.current
    val lines=row.sets.map { ui.load(it) to ui.reps(it) }
    val displayed=if(lines.distinct().size==1) lines.take(1) else lines
    Column {
        displayed.forEach { (load,reps) ->
            Row(Modifier.semantics(mergeDescendants=true) {},horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                Caption(load,Modifier.widthIn(min=74.dp))
                Caption(reps)
            }
        }
    }
}

// Keep the one-second state read local to the timer, away from the keypad.
@Composable private fun SetClock(started:Long,end:Long,db:Store) {
    val ui=LocalUi.current
    var tick by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) { while(true) { tick=now();delay(1000) } }
    val remaining=restSeconds(end,tick)
    if(remaining>0) RestButton(end,remaining,db)
    else Text(elapsed((tick-started).coerceAtLeast(0)/1000),color=colors.primary,style=fonts.labelLarge.copy(fontFeatureSettings="tnum"))
}

@Composable internal fun SetEditor(row:Entry,ex:Exercise,context:TrainingContext,history:List<Entry>,end:Long,db:Store,started:Long,
    note:String,saveNote:(String)->Unit,remove:()->Unit,save:(Int,Lift?)->Unit) {
    val ui=LocalUi.current
    var edit by rememberSaveable(row.sets) { mutableStateOf<Int?>(null) }
    var deleteSet by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val index=edit ?: row.sets.size
    val previous=row.sets.getOrNull(index)
    val last=context.last
    val reference=last?.work?.getOrNull(index)
    val reuse=reference?.takeIf { it.canRepeat(ex.limit) && context.copied }
    val proposed=context.suggestion.next.takeUnless { context.copied }
    val suggestion=previous?.kg ?: reuse?.kg ?: row.sets.lastOrNull()?.kg ?: proposed
        ?: (reference ?: last?.work?.lastOrNull())?.takeIf { it.canRepeat(ex.limit) }?.kg
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(ex.name,Modifier.weight(1f),style=if(narrowLayout) fonts.titleMedium else fonts.titleLarge,fontWeight=FontWeight.Bold)
        IconButton(remove) { Icon(Icons.Rounded.DeleteOutline,ui("Quitar ejercicio","Remove exercise")) }
        IconButton({info=!info}) { Icon(Icons.Rounded.Info,ui("Detalles del ejercicio","Exercise details")) }
    }
    val current=(index+1).coerceAtMost(ex.maxSets)
    ExerciseSummary(ex.name,note,saveNote) {
        Text(ui("Serie ","Set ")+current+ui(" de "," of ")+maxOf(row.target,current),style=fonts.labelLarge,color=colors.primary)
        Caption(ui("Objetivo ","Target ")+ex.low+"–"+ex.high+" reps")
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        RuleButton(ex,db,context.suggestion.rule,context)
        val source=context.source?.takeIf { it.isNotBlank() }
        if(last!=null) Caption((source?.let { it+", " } ?: "")+ui.date(last.day),Modifier.weight(1f))
    }
    if(row.work.isNotEmpty()) RecordNotice(remember(row,history,ex.assisted) {
        personalBests(history,row,ex.assisted)
    })
    AnimatedVisibility(info) {
        Column {
            MovementAndMuscles(ex)
            Heading(ui.name(ex.group))
            if(last!=null) { Heading(ui.date(last.day));PreviousSets(last) }
        }
    }
    if(row.sets.isNotEmpty()) {
        val scroll=rememberScrollState()
        LaunchedEffect(row.sets.size,scroll.maxValue) {
            if(edit==null && scroll.maxValue<Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue)
        }
        Row(Modifier.horizontalScroll(scroll),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            row.sets.forEachIndexed { i,set ->
                FilterChip(edit==i,{edit=if(edit==i) null else i},{
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(ui("Serie ","Set ")+(i+1),color=colors.primary)
                        Text(ui.load(set))
                        Text(ui.reps(set))
                    }
                },shape=CircleShape)
            }
        }
    }
    if(index>=ex.maxSets) { Caption(ui("Toca una serie para corregirla.","Tap a set to edit it."));return }
    key(index,row.sets.size) {
        val manual=row.sets.lastOrNull()
        val reps=previous?.reps ?: reuse?.reps ?: manual?.reps ?: reference?.reps
        key(context.suggestion.rule) {
        NumberPad(suggestion,reps?.takeIf { it%1==0.0 }?.fmt().orEmpty(),context.suggestion.step,ex.limit,ex.assisted,
            if(edit==null) ui("Guardar serie","Save set") else ui("Corregir","Update"),
            suggested=previous==null,reference=reference,hasNote=true,
            clock={ SetClock(started,end,db) }
        ) { kg,n -> save(index,Lift(kg,n!!,now())) }
        }
    }
    if(edit!=null) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton({edit=null}) { Text(ui("Dejar de editar","Stop editing")) }
            TextButton({deleteSet=true}) { Text(ui("Eliminar serie","Delete set"),color=colors.error) }
        }
        if(deleteSet) Confirm(ui("¿Eliminar la serie ${index+1}?","Delete set ${index+1}?"),ex.name,
            ui("Eliminar","Delete"),{deleteSet=false}) { save(index,null) }
    }
}
