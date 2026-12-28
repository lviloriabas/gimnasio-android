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
    val rest=if(row==null || !s.local.timer) 0L else (s.book.catalog[row.name]?.rest?:0)-(tick-last)/1000
    val fraction by animateFloatAsState(w.progress,label="Progress")
    Surface(color=colors.surfaceContainer) {
        Column {
            LinearProgressIndicator({fraction},Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(elapsed(if(first==null) 0 else ((if(w.progress>=1f) last else tick)-first)/1000)+"   "+(w.progress*100).toInt()+"%",
                        style=fonts.titleMedium,fontWeight=FontWeight.Bold)
                    Caption(if(rest>0) ui("Descanso  ","Rest  ")+elapsed(rest) else ui.sets(w.count))
                }
                TextButton(discard,Modifier.heightIn(min=48.dp)) { Text(ui("Cancelar","Cancel"),color=colors.error) }
                Spacer(Modifier.width(6.dp))
                Button(finish,enabled=w.count>0) { Text(ui("Finalizar","Finish")) }
            }
        }
    }
}
@Composable fun Training(s:State,db:Store,create:()->Unit) {
    val ui=LocalUi.current
    val b=s.visible
    var remove by rememberSaveable { mutableStateOf<String?>(null) }
    var reset by rememberSaveable { mutableStateOf(false) }
    var opened by rememberSaveable { mutableLongStateOf(0) }
    val w=s.local.draft
    val p=s.currentPlan()
    var choose by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    val rows=w?.rows ?: p.goals.map { Entry(it.key,0,emptyList(),it.value) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val displayed=remember(rows,ui,s.local.alpha) { ui.ordered(rows,s.local.alpha) { it.name } }
    fun start(extra:Exercise?=null) {
        opened=now()
        db.edit { local->
            val active=local.draft ?: Workout(p,0,rows)
            local.copy(draft=if(extra==null) active else active.include(extra))
        }
    }
    if(adding) Catalog(ui("Añadir ejercicio","Add exercise"),b.catalog.values.filter { ex-> rows.none { it.name==ex.name } },{adding=false}) {
        start(it)
        adding=false
        name=it.name
    }
    val muscles=remember(p,b.catalog) {
        rows.flatMap { b.catalog[it.name]?.muscles.orEmpty().entries }.groupBy { it.key }.mapValues { it.value.maxOf { x->x.value } }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=20.dp)) {
        item {
            Surface(edge.fillMaxWidth().then(if(w==null) Modifier.clip(RoundedCornerShape(32.dp)).clickable { choose=true } else Modifier),RoundedCornerShape(32.dp),color=colors.secondaryContainer.copy(alpha=.63f)) {
                Row(Modifier.padding(start=20.dp,top=14.dp,end=10.dp,bottom=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if(w==null) Row(Modifier.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(s.local.routineName(p.routine,ui),color=colors.onSecondaryContainer,style=fonts.labelLarge)
                            Icon(Icons.Rounded.ExpandMore,ui("Elegir entrenamiento","Choose workout"),tint=colors.primary)
                        } else Text(ui("En curso","In progress"),color=colors.primary,style=fonts.labelLarge)
                        AnimatedContent(p,label="Día") { plan ->
                            Column {
                                Text(ui.name(plan.title),style=fonts.headlineMedium,fontWeight=FontWeight.Bold)
                                if(plan.focus().isNotEmpty()) Caption(ui.name(plan.focus()))
                                Gap()
                                Text(ui.exercises(plan.goals.size),style=fonts.bodyLarge)
                                Caption(ui.sets(plan.goals.values.sum()))
                            }
                        }
                    }
                    Anatomy(muscles,Modifier.fillMaxWidth(.43f).aspectRatio(1f))
                }
            }
            Gap()
            if(w==null) Box(edge) {
                Action(ui("Empezar sesión","Start workout")) { start() }
            }
            Gap(8)
            Row(edge.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Heading(ui("Ejercicios","Exercises"),Modifier.weight(1f))
                TextButton({adding=true}) {
                    Icon(Icons.Rounded.Add,null,Modifier.size(19.dp))
                    Text(ui("Añadir","Add"))
                }
            }
            Gap(4)
        }
        itemsIndexed(displayed,key={_,r->r.name}) { _,r ->
            val ex=b.catalog[r.name] ?: return@itemsIndexed
            val done=r.sets.size>=r.target
            Row(Modifier.fillMaxWidth().clickable { opened=now();name=r.name }.padding(horizontal=20.dp,vertical=13.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(done) Icon(Icons.Rounded.CheckCircle,ui("Completado","Completed"),Modifier.width(36.dp),tint=colors.primary)
                else if(w!=null) Icon(Icons.Rounded.RadioButtonUnchecked,null,Modifier.width(36.dp),tint=colors.outlineVariant)
                Column(Modifier.weight(1f)) {
                    Text(ex.name,style=fonts.bodyLarge,fontWeight=FontWeight.Medium)
                    Gap(3)
                    if(r.sets.isEmpty()) {
                        Caption(ui.name(ex.group))
                        if(s.local.timer) Caption(ui("Descanso ","Rest ")+elapsed(ex.rest.toLong()))
                    } else SetSummary(r,compact=true)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment=Alignment.End) {
                    Text(if(w==null) ui.sets(r.target) else r.sets.size.toString()+ui(" de "," of ")+ui.sets(r.target),
                        style=fonts.labelLarge,color=if(done) colors.primary else colors.onSurface)
                    if(w==null) Caption(ex.low.toString()+"–"+ex.high+" reps")
                }
            }
            HorizontalDivider(edge,color=colors.outlineVariant.copy(alpha=.55f))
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
    if(choose) ProgramPicker(s,db,{choose=false},{choose=false;create()})
    rows.find { it.name==name }?.let { r ->
        Sheet({name=null}) {
            val ex=b.catalog.getValue(r.name)
            val last=b.history.lastOrNull { it.name==r.name }
            val remote=last==null || last in s.book.history
            if(w!=null) {
                SetEditor(r,ex,last,remote,s.local.timer,w.first ?: opened,{ name=null;remove=r.name }) { index,set ->
                    val lift=set?.copy(openedAt=opened.takeIf { it in 1..set.at } ?: set.at)
                    val edited=w.edit(r.name,index,lift)
                    val changed=if(edited.count==0) edited.copy(start=0) else edited
                    opened=now()
                    db.edit { it.copy(draft=changed) }
                    if(set!=null && index==r.sets.size && index+1>=r.target) name=null
                }
            } else {
                Text(ex.name,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
                Caption(ui.sets(r.target)+", "+ex.low+"–"+ex.high+" reps")
                Anatomy(ex.muscles,Modifier.fillMaxWidth().height(220.dp))
                Heading(ui.name(ex.group))
                val other=ex.muscles.filterKeys { it!=ex.group }.keys
                if(other.isNotEmpty()) Caption(ui("También trabaja ","Also works ")+other.joinToString(", ") { ui.name(it) }.lowercase())
                if(last!=null) {
                    Heading(ui.date(last.day))
                    SetSummary(last)
                }
                if(remote && ex.hint.isNotBlank()) { Caption(ui.hint(ex.hint)) }
                Action(ui("Empezar con este ejercicio","Start with this exercise")) { start() }
            }
        }
    }
}
@Composable internal fun SetSummary(row:Entry,compact:Boolean=false) {
    val ui=LocalUi.current
    val lines=row.sets.map { ui.load(it) to ui.reps(it) }
    val displayed=if(compact && lines.distinct().size==1) lines.take(1) else lines
    Column {
        displayed.forEach { (load,reps) ->
            Row(Modifier.semantics(mergeDescendants=true) {},horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                Caption(load,Modifier.widthIn(min=74.dp))
                Caption(reps)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SetEditor(row:Entry,ex:Exercise,last:Entry?,remote:Boolean,timer:Boolean,started:Long,remove:()->Unit,save:(Int,Lift?)->Unit) {
    val ui=LocalUi.current
    var edit by remember(row.sets) { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf(false) }
    val index=edit ?: row.sets.size
    val previous=row.sets.getOrNull(index)
    val reference=last?.work?.getOrNull(index)
    val suggestion=previous?.kg ?: row.sets.lastOrNull()?.kg ?: ex.suggested(last,index,remote)
    var tick by remember { mutableLongStateOf(now()) }
    val lastTime=row.sets.lastOrNull()?.at ?: 0L
    val remaining=ex.rest-(tick-lastTime)/1000
    LaunchedEffect(started) { while(true) { tick=now();delay(1000) } }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Text(ex.name,Modifier.weight(1f),style=fonts.titleLarge,fontWeight=FontWeight.Bold)
        IconButton(remove) { Icon(Icons.Rounded.DeleteOutline,ui("Quitar ejercicio","Remove exercise")) }
        IconButton({info=!info}) { Icon(Icons.Rounded.Info,ui("Detalles del ejercicio","Exercise details")) }
    }
    val current=(index+1).coerceAtMost(ex.maxSets)
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(ui("Serie ","Set ")+current+ui(" de "," of ")+maxOf(row.target,current),style=fonts.labelLarge,color=colors.primary)
        VerticalDivider(Modifier.height(16.dp))
        Caption(ui("Objetivo ","Target ")+ex.low+"–"+ex.high+" reps",Modifier.weight(1f))
    }
    AnimatedVisibility(info) {
        Column {
            Anatomy(ex.muscles,Modifier.fillMaxWidth().height(170.dp))
            Heading(ui.name(ex.group))
            if(remote && ex.hint.isNotBlank()) { Caption(ui.hint(ex.hint)) }
            if(last!=null) { Heading(ui.date(last.day));SetSummary(last) }
        }
    }
    if(row.sets.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            row.sets.forEachIndexed { i,set ->
                FilterChip(edit==i,{edit=if(edit==i) null else i},{
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Text(ui("Serie ","Set ")+(i+1))
                        Text(ui.load(set))
                        Text(ui.reps(set))
                    }
                },shape=CircleShape)
            }
        }
    }
    if(index>=ex.maxSets) { Caption(ui("Toca una serie para corregirla.","Tap a set to edit it."));return }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        FlowRow(Modifier.weight(1f).padding(end=8.dp).semantics(mergeDescendants=true) {},
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if(reference==null) Caption(ui("Sin serie anterior","No previous set"))
            else {
                Caption(ui("Anterior","Previous"))
                Text(ui.load(reference),style=fonts.labelLarge)
                Text(ui.reps(reference),style=fonts.labelLarge)
            }
        }
        val time=if(timer && remaining>0) ui("Descanso  ","Rest  ")+elapsed(remaining)
            else elapsed((tick-started)/1000)
        Text(time,color=colors.primary,style=fonts.labelLarge)
    }
    key(index,row.sets.size) {
        val reps=previous?.reps ?: reference?.reps ?: row.sets.lastOrNull()?.reps
        NumberPad(suggestion?.fmt().orEmpty(),reps?.takeIf { it%1==0.0 }?.fmt().orEmpty(),ex.step,ex.limit,ex.assisted,
            if(edit==null) ui("Guardar serie","Save set") else ui("Corregir","Update")) { kg,n -> save(index,Lift(kg,n!!,now())) }
    }
    if(edit!=null) TextButton({save(index,null)}) { Text(ui("Eliminar esta serie","Delete this set"),color=colors.error) }
}
