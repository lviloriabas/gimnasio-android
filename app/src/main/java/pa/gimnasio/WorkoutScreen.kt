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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun SessionBar(w:Workout,s:State,discard:()->Unit,finish:()->Unit) {
    val ui=LocalUi.current
    var tick by remember { mutableLongStateOf(now()) }
    val first=w.first
    val last=w.last
    LaunchedEffect(first) { if(first!=null) while(true) { tick=now();delay(1000) } }
    val row=w.rows.find { r->r.sets.any { it.at==last } }
    val rest=if(row==null || !s.local.timer) 0L else (s.catalog[row.name]?.rest?:0)-(tick-last)/1000
    val fraction by animateFloatAsState(w.progress,label="Progress")
    val time=elapsed(if(first==null) 0 else ((if(w.progress>=1f) last else tick)-first)/1000)
    val percent=(w.progress*100).toInt().toString()+"%"
    val status=if(rest>0) ui("Descanso  ","Rest  ")+elapsed(rest) else ui.sets(w.count)
    val narrow=narrowLayout
    Surface(color=colors.surfaceContainer) {
        Column {
            LinearProgressIndicator({fraction},Modifier.fillMaxWidth())
            if(narrow) Row(Modifier.fillMaxWidth().padding(start=16.dp,end=16.dp,top=6.dp),
                horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                Heading(time)
                Caption(status)
                Heading(percent)
            }
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                if(!narrow) Column(Modifier.weight(1f)) {
                    Text("$time   $percent",style=fonts.titleMedium.copy(fontFeatureSettings="tnum"),fontWeight=FontWeight.Bold)
                    Caption(status)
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
    val rows=w?.rows ?: p.goals.map { Entry(it.key,0,emptyList(),it.value) }
    var adding by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(w!=null,active) { if(active && w!=null && rows.isEmpty()) adding=true }
    var pendingOnly by rememberSaveable(w!=null) { mutableStateOf(false) }
    val doneCount=rows.count { it.sets.size>=it.target }
    val filter=w!=null && pendingOnly && doneCount in 1 until rows.size
    LaunchedEffect(doneCount,rows.size) { if(doneCount==0 || doneCount==rows.size) pendingOnly=false }
    val displayed=remember(rows,ui,s.local.alpha,filter) {
        ui.ordered(if(filter) rows.filter { it.sets.size<it.target } else rows,s.local.alpha) { it.name }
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
                        Text(p.title.ifBlank { ui("Entrenamiento libre","Free workout") },style=if(w==null) fonts.headlineMedium else fonts.titleLarge,fontWeight=FontWeight.Bold)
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
                    } else LoggedSets(r)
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
    rows.find { it.name==name }?.let { r ->
        Sheet({name=null}) {
            val ex=b.catalog.getValue(r.name)
            val last=b.history.lastOrNull { it.name==r.name }
            val remote=last==null || last in s.book.history
            if(w!=null) {
                SetEditor(r,ex,last,remote,s.local.exerciseNotes[r.name],s.local.timer,w.first ?: opened,{ name=null;remove=r.name }) { index,set ->
                    val lift=set?.copy(openedAt=opened.takeIf { it in 1..set.at } ?: set.at)
                    val edited=w.edit(r.name,index,lift)
                    val changed=if(edited.count==0) edited.copy(start=0) else edited
                    opened=now()
                    db.edit { it.copy(draft=changed) }
                    if(set!=null && index==r.sets.size && index+1>=r.target) name=null
                }
            } else {
                Text(ex.name,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
                Row(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    Caption(ui.sets(r.target))
                    Caption(ex.low.toString()+"–"+ex.high+" reps")
                }
                s.local.exerciseNotes[ex.name]?.let { Caption(it) }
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
@Composable private fun SetClock(started:Long,lastTime:Long,rest:Int) {
    val ui=LocalUi.current
    var tick by remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) { while(true) { tick=now();delay(1000) } }
    val remaining=if(lastTime>0 && rest>0) rest-(tick-lastTime).coerceAtLeast(0)/1000 else 0L
    val time=if(remaining>0) ui("Descanso  ","Rest  ")+elapsed(remaining)
        else elapsed((tick-started).coerceAtLeast(0)/1000)
    Text(time,color=colors.primary,style=fonts.labelLarge.copy(fontFeatureSettings="tnum"))
}

@Composable fun SetEditor(row:Entry,ex:Exercise,last:Entry?,remote:Boolean,note:String?,timer:Boolean,started:Long,remove:()->Unit,save:(Int,Lift?)->Unit) {
    val ui=LocalUi.current
    var edit by rememberSaveable(row.sets) { mutableStateOf<Int?>(null) }
    var deleteSet by remember { mutableStateOf(false) }
    var info by remember { mutableStateOf(false) }
    val index=edit ?: row.sets.size
    val previous=row.sets.getOrNull(index)
    val reference=last?.work?.getOrNull(index)
    val suggestion=previous?.kg ?: row.sets.lastOrNull()?.kg ?: ex.suggested(last,index,remote)
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(ex.name,Modifier.weight(1f),style=fonts.titleLarge,fontWeight=FontWeight.Bold)
        IconButton(remove) { Icon(Icons.Rounded.DeleteOutline,ui("Quitar ejercicio","Remove exercise")) }
        IconButton({info=!info}) { Icon(Icons.Rounded.Info,ui("Detalles del ejercicio","Exercise details")) }
    }
    if(!note.isNullOrBlank()) Caption(note)
    val current=(index+1).coerceAtMost(ex.maxSets)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(ui("Serie ","Set ")+current+ui(" de "," of ")+maxOf(row.target,current),style=fonts.labelLarge,color=colors.primary)
        Caption(ui("Objetivo ","Target ")+ex.low+"–"+ex.high+" reps",Modifier.weight(1f))
    }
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
        val reps=previous?.reps ?: manual?.reps ?: reference?.reps
        val base=last?.work?.firstOrNull()?.kg
        val reason=when {
            previous!=null -> null
            manual!=null -> ui("Se repiten el peso y las repeticiones de la última serie que guardaste hoy.",
                "Uses the weight and reps from the last set you saved today.")
            remote -> ui("Se usa la carga indicada en la hoja o la última registrada para esta serie. Las repeticiones vienen de la sesión anterior.",
                "Uses the sheet load or the last logged weight for this set. Reps come from the previous workout.")
            base!=null && suggestion!=null && base!=suggestion && last.work.all { it.kg==base && it.reps>=ex.high } ->
                ui("Alcanzaste ${ex.high} reps en todas las series. ","You reached ${ex.high} reps in every set. ")+
                    ui.mass(base)+(if(ex.assisted) " − " else " + ")+ui.mass(ex.step)+" = "+ui.mass(ex.nextLoad(base))+
                    ui(". Se respeta el límite del equipo. Las reps se toman de la misma serie anterior.",
                        ". Equipment limits apply. Reps come from the same set last time.")
            suggestion!=null -> ui("Se parte de la última sesión. El peso cambia un incremento cuando completas todas las series previstas con la misma carga y al menos ${ex.high} reps.",
                "Uses your last workout. Weight changes by one step once every planned set reaches ${ex.high} reps with the same load.")
            else -> null
        }
        NumberPad(suggestion,reps?.takeIf { it%1==0.0 }?.fmt().orEmpty(),ex.step,ex.limit,ex.assisted,
            if(edit==null) ui("Guardar serie","Save set") else ui("Corregir","Update"),
            reason=reason,reference=reference,clock={ SetClock(started,row.sets.lastOrNull()?.at ?: 0L,if(timer) ex.rest else 0) }
        ) { kg,n -> save(index,Lift(kg,n!!,now())) }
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
