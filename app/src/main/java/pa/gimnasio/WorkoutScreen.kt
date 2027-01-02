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
                Button(finish,button,enabled=w.count>0 || w.pendingSet!=null || w.paused.isNotEmpty()) { Text(ui("Finalizar","Finish")) }
            }
        }
    }
}
@Composable fun Training(s:State,db:Store,active:Boolean,reopen:Long,consume:()->Unit,create:(String)->Unit) {
    val ui=LocalUi.current
    val b=s.visible
    val compact=narrowLayout
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableLongStateOf(0) }
    var opening by rememberSaveable { mutableStateOf(false) }
    val w=s.local.draft
    val p=s.currentPlan()
    var choose by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    val pending=w?.pendingSet
    fun open(exercise:String) {
        if(pending!=null && pending.exercise!=exercise && db.state.value.local.draft?.pendingSet!=null) {
            destination=exercise
            return
        }
        val held=w?.paused?.get(exercise)
        if(held!=null) db.edit { it.resumeSet(exercise) }
        val current=held ?: pending?.takeIf { it.exercise==exercise }
        opening=current==null
        opened=current?.opened ?: now()
        name=exercise
    }
    LaunchedEffect(reopen,active) {
        if(active && reopen>0L) {
            if(pending!=null && pending.opened==reopen) {
                destination=null
                open(pending.exercise)
            }
            consume()
        }
    }
    destination?.let { next ->
        if(pending==null) LaunchedEffect(next) { destination=null;open(next) }
        else PendingDecision(s,db,{destination=null},{destination=null;open(pending.exercise)},canPause=true) {
            destination=null
            open(next)
        }
    }
    val manual=s.local.trainingOrders[p.key()]
    val rows=remember(w,p,manual) {
        w?.rows ?: s.local.orderedPlan(p).goals.map { Entry(it.key,0,emptyList(),it.value) }
    }
    val alphabetic=s.local.alpha && manual==null && w?.ordered!=true
    val historyByName=remember(s.history) { s.history.groupBy { it.name } }
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(w!=null,active) { if(active && w!=null && rows.isEmpty()) adding=true }
    val sections=remember(rows,ui,alphabetic) {
        ui.ordered(rows,alphabetic) { it.name }.exerciseSections()
    }
    val doneCount=sections.completed.size
    var expanded by rememberSaveable(w!=null,doneCount>0) { mutableStateOf(true) }
    fun start(extra:Exercise?=null) {
        opening=true
        opened=now()
        db.edit { local->
            val active=local.draft ?: Workout(p,0,rows)
            local.copy(draft=if(extra==null) active else active.include(extra))
        }
    }
    if(adding) ExerciseChooser(s,db,rows.map { it.name }.toSet(),{adding=false}) {
        start(it)
        adding=false
        open(it.name)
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
                val title=when {
                    w==null || rows.isEmpty() -> ui("Ejercicios","Exercises")
                    sections.remaining.isEmpty() -> ui("Completados","Completed")
                    else -> ui("Pendientes","Remaining")
                }
                Heading(title,Modifier.weight(1f).semantics { heading() })
                val remainingOrder=sections.remaining.map { it.name }
                val resetOrder:(()->Unit)?=if(w!=null || manual==null) null else ({
                    db.configure { it.copy(trainingOrders=it.trainingOrders-p.key()) }
                })
                OrderButton(remainingOrder,w!=null,resetOrder) { order ->
                    if(w==null) db.configure { it.applyOrder(p,order,false) }
                    else db.edit { local ->
                        val names=order.iterator()
                        val fullOrder=rows.map { if(it.sets.size<it.target) names.next() else it.name }
                        local.applyOrder(p,fullOrder,true)
                    }
                }
                TextButton({adding=true}) {
                    Icon(Icons.Rounded.Add,null,Modifier.size(19.dp))
                    Text(ui("Añadir","Add"))
                }
            }
            Gap(4)
        }
        fun LazyListScope.exercises(displayed:List<Entry>,underHeader:Boolean=false) {
            itemsIndexed(displayed,key={_,r->if(r.sets.size>=r.target) "done:"+r.name else "todo:"+r.name}) { idx,r ->
                val ex=b.catalog[r.name] ?: return@itemsIndexed
                val done=r.sets.size>=r.target
                val count=if(w==null) ui.sets(r.target) else r.sets.size.toString()+ui(" de "," of ")+ui.sets(r.target)
                val partial=r.sets.isNotEmpty() && !done
                val top=if(idx==0 && !underHeader) 24.dp else 5.dp
                val bottom=if(idx==displayed.lastIndex) 24.dp else 5.dp
                val shape=RoundedCornerShape(top,top,bottom,bottom)
                Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=1.dp).clip(shape)
                    .background(if(partial) colors.secondaryContainer else colors.surfaceContainer)
                    .clickable { open(r.name) }.padding(horizontal=14.dp,vertical=12.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    if(w==null) ExerciseThumbnail(ex.name)
                    else Row(Modifier.width(60.dp),verticalAlignment=Alignment.CenterVertically) {
                        if(partial) Box(Modifier.width(50.dp),contentAlignment=Alignment.Center) {
                            CircularProgressIndicator({r.sets.size.toFloat()/r.target},Modifier.size(21.dp),strokeWidth=3.dp)
                        } else ExerciseThumbnail(ex.name)
                    }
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
                        if(w!=null && (r.name in w.paused || r.name==pending?.exercise))
                            Caption(ui("Serie pendiente","Unsaved set"))
                        s.local.exerciseNotes[r.name]?.let { NotePreview(it) }
                    }
                    if(!compact) Column(Modifier.padding(start=8.dp),horizontalAlignment=Alignment.End) {
                        Text(count,
                            style=fonts.labelLarge,color=if(done) colors.primary else colors.onSurface)
                        if(w==null) Caption(ex.low.toString()+"–"+ex.high+" reps")
                    }
                }

            }
        }
        exercises(sections.remaining)
        if(doneCount>0) {
            val allDone=sections.remaining.isEmpty()
            if(!allDone) item {
                Gap(12)
                val bottom=if(expanded) 5.dp else 24.dp
                val action=if(expanded) ui("Ocultar completados","Hide completed") else ui("Ver completados","Show completed")
                Row(edge.fillMaxWidth().padding(vertical=1.dp).clip(RoundedCornerShape(24.dp,24.dp,bottom,bottom))
                    .background(colors.surfaceContainerHigh)
                    .clickable(role=Role.Button,onClickLabel=action) { expanded=!expanded }
                    .heightIn(min=52.dp).padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Heading(ui("Completados ($doneCount)","Completed ($doneCount)"),Modifier.weight(1f).semantics { heading() })
                    Icon(if(expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null,tint=colors.primary)
                }
            }
            if(allDone || expanded) exercises(sections.completed,underHeader=!allDone)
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
    val ex=b.catalog.getValue(r.name)
    val today=historyToday()
    val context=remember(s.history,s.logs,s.book,s.local.rules,p,r.name,r.target,today,w?.repeatFrom,ex) {
        s.trainingContext(p,ex,r.target,today)
    }
    // Only an explicit open or an in-app save starts another pending set.
    // A notification that saves or discards closes this editor instead.
    if(w!=null && r.sets.size<ex.maxSets) {
        if(pending==null || pending.opened!=opened) {
            LaunchedEffect(opened,r.sets.size) {
                if(pending==null && opening && opened>0L) {
                    opening=false
                    val (_,kg,reps)=context.defaults(r,r.sets.size,ex.limit)
                    val draft=PendingSet(r.name,r.sets.size,opened,kg?.takeIf { it in 0.0..(ex.limit ?: 2000.0) },
                        reps?.takeIf { it%1==0.0 && it in 1.0..999.0 }?.toInt())
                    db.edit { local ->
                        val current=local.draft
                        if(current==null || current.pendingSet!=null || !draft.validFor(current)) local
                        else local.copy(draft=current.copy(pendingSet=draft))
                    }
                } else name=null
            }
            return
        }
    }
    // Recalculate the sheet height when the preview turns into the set editor.
    key(r.name,w!=null) {
        val note=s.local.exerciseNotes[r.name].orEmpty()
        val height=with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        Sheet({name=null},compact=w!=null && height<730.dp) {
            val last=context.last
            fun saveNote(text:String) { db.configure { it.withExerciseNote(r.name,text) } }
            if(w!=null) {
                SetEditor(r,ex,context,s,s.history,s.local.goals[r.name].orEmpty(),s.restEnd(),db,w.first ?: opened,note,::saveNote,{ name=null;remove=r.name }) { index,set ->
                    if(set!=null && index==r.sets.size && pending!=null) {
                        var committed=false
                        db.update { state ->
                            val current=state.local.draft?.pendingSet
                            if(current==null || current.opened!=pending.opened || current.index!=index) return@update state
                            val input=current.copy(kg=set.kg,reps=set.reps.toInt())
                            val updated=state.copy(local=state.local.changeSet(current,input))
                            val saved=updated.confirmSet(input,set.at,set.timing)
                            committed=saved!==updated
                            saved
                        }
                        if(committed) {
                            if(index+1>=r.target) name=null else {
                                opening=true
                                opened=if(set.timing==Timing.RECORDED && now()-set.at<1000) set.at else now()
                            }
                        }
                    } else {
                        db.edit { local ->
                            val current=local.draft ?: return@edit local
                            val edited=current.edit(r.name,index,set)
                            local.copy(draft=edited.copy(start=if(edited.count==0) 0 else edited.start,
                                pendingSet=edited.pendingSet?.let { it.copy(index=if(set==null) it.index-1 else it.index) }))
                        }
                        if(set==null && pending==null) { opening=true;opened=now() }
                    }
                }
            } else {
                Text(ex.name,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
                ExerciseSummary(ex.name,note,::saveNote) {
                    Caption(ui.sets(r.target))
                    Caption(ex.low.toString()+"–"+ex.high+" reps")
                }
                RuleButton(ex,db,context)
                MovementAndMuscles(ex)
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
    val lines=row.sets.map { ui.load(it) to it.reps }
    val displayed=if(lines.distinct().size==1) lines.take(1) else lines
    // Scale both columns from the caption size, including Android's nonlinear font scaling.
    val em=with(LocalDensity.current) { fonts.bodyMedium.fontSize.toDp() }
    Column(Modifier.widthIn(max=em*9.75f)) {
        displayed.forEach { (load,reps) ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true) {}) {
                Caption(load,Modifier.weight(1f).padding(end=6.dp))
                Caption(ui.number(reps.fmt()))
                Spacer(Modifier.width(4.dp))
                Caption(ui.repUnit(reps),Modifier.width(em*2.4f))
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

@Composable internal fun SetEditor(row:Entry,ex:Exercise,context:TrainingContext,state:State,history:List<Entry>,
    goals:Map<Measure,Double>,end:Long,db:Store,started:Long,
    note:String,saveNote:(String)->Unit,remove:()->Unit,save:(Int,Lift?)->Unit) {
    val ui=LocalUi.current
    var edit by rememberSaveable(row.sets) { mutableStateOf<Int?>(null) }
    var deleteSet by remember { mutableStateOf(false) }
    var info by rememberSaveable(row.name) { mutableStateOf(false) }
    val index=edit ?: row.sets.size
    val previous=row.sets.getOrNull(index)
    val last=context.last
    val (reference,suggestion,reps)=context.defaults(row,index,ex.limit)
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
        RuleButton(ex,db,context)
        if(last!=null) Column(Modifier.weight(1f),horizontalAlignment=Alignment.End) {
            context.source?.takeIf { it.isNotBlank() }?.let { Caption(it.muscleLabel()) }
            Caption(ui.date(last.day))
        }
    }
    if(row.work.isNotEmpty()) RecordNotice(remember(row,history,ex.assisted) {
        personalBests(history,row,ex.assisted)
    })
    AnimatedVisibility(info) {
        Column {
            WorkoutGoals(row,ex,goals,db)
            MovementAndMuscles(ex)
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
    key(index,row.sets.size,context.suggestion.rule) {
        val draft=state.local.draft?.pendingSet?.takeIf { edit==null && it.exercise==ex.name && it.index==index }
        var timing by rememberSaveable { mutableStateOf(false) }
        fun submit(at:Long,source:Timing) {
            if(draft?.kg!=null && draft.reps!=null) save(index,Lift(draft.kg,draft.reps.toDouble(),at,timing=source))
        }
        if(timing && draft!=null) SaveTimeSheet(state,draft,{timing=false},::submit)
        val initialKg=if(draft==null) suggestion else draft.kg
        val initialReps=if(draft==null) reps else draft.reps?.toDouble()
        NumberPad(initialKg,initialReps?.takeIf { it%1==0.0 }?.fmt().orEmpty(),context.suggestion.step,ex.limit,ex.assisted,
            if(edit==null) ui("Guardar serie","Save set") else ui("Corregir","Update"),
            suggested=previous==null,reference=reference,hasNote=true,
            clock={
                Row(verticalAlignment=Alignment.CenterVertically) {
                    SetClock(started,end,db)
                    if(draft!=null) IconButton({timing=true},enabled=draft.ready()) {
                        Icon(Icons.Rounded.History,ui("Guardar con otra hora","Save at another time"),tint=if(draft.ready()) colors.primary else colors.outline)
                    }
                }
            },
            changed=if(draft==null) null else ({ kg,n ->
                if(draft.kg!=kg || draft.reps!=n) db.edit { local ->
                    val current=local.draft?.pendingSet
                    if(current?.opened!=draft.opened) local else local.changeSet(current,current.copy(kg=kg,reps=n))
                }
            })
        ) { kg,n ->
            val at=now()
            if(draft!=null && state.unusual(draft,at)) timing=true else save(index,Lift(kg,n!!,at))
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
