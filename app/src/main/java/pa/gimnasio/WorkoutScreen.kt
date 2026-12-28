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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun SessionBar(w:Workout,s:State,finish:()->Unit) {
    var tick by remember { mutableLongStateOf(now()) }
    LaunchedEffect(w.last) { while(true) { tick=now();delay(500) } }
    val row=w.rows.find { r->r.sets.any { it.at==w.last } }
    val rest=if(row==null || !s.local.timer) 0L else (s.book.catalog[row.name]?.rest?:0)-(tick-w.last)/1000
    Surface(color=colors.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if(rest>0) "Descanso  "+elapsed(rest) else "Tiempo  "+elapsed((tick-w.start)/1000),style=fonts.titleMedium)
                Caption(seriesLabel(w.count))
            }
            Button(finish,enabled=w.count>0) { Text("Finalizar") }
        }
    }
}
@Composable fun Training(s:State,db:Store) {
    val b=s.visible
    val w=s.local.draft
    var day by rememberSaveable { mutableStateOf<String?>(null) }
    val p=w?.plan ?: b.plans.find { it.day==day } ?: b.nextPlan()
    var choose by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf<String?>(null) }
    val rows=w?.rows ?: p.goals.map { Entry(it.key,0,emptyList(),it.value) }
    var adding by rememberSaveable { mutableStateOf(false) }
    fun start(extra:Exercise?=null) {
        val t=now()
        db.edit { local->
            val active=local.draft ?: Workout(p,t,rows.map { row->row.copy(start=t) })
            local.copy(draft=if(extra==null) active else active.include(extra))
        }
    }
    if(adding) Catalog("Añadir ejercicio",b.catalog.values.filter { ex-> rows.none { it.name==ex.name } },{adding=false}) {
        start(it)
        adding=false
        name=it.name
    }
    val muscles=remember(p,b.catalog) {
        rows.flatMap { b.catalog[it.name]?.muscles.orEmpty().entries }.groupBy { it.key }.mapValues { it.value.maxOf { x->x.value } }
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(bottom=20.dp)) {
        item {
            Surface(edge.fillMaxWidth(),RoundedCornerShape(32.dp),color=colors.secondaryContainer.copy(alpha=.63f)) {
                Row(Modifier.padding(start=20.dp,top=14.dp,end=10.dp,bottom=16.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        if(w==null) Row(Modifier.clickable { choose=true }.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                            Text(p.routine,color=colors.onSecondaryContainer,style=fonts.labelLarge)
                            Icon(Icons.Rounded.ExpandMore,"Cambiar rutina y día",tint=colors.primary)
                        } else Text("En curso",color=colors.primary,style=fonts.labelLarge)
                        AnimatedContent(p,label="Día") { plan ->
                            Column {
                                Text(plan.title,style=fonts.headlineMedium,fontWeight=FontWeight.Bold)
                                if(plan.day.contains("(")) Caption(plan.day.substringAfter("(").removeSuffix(")").replaceFirstChar { it.uppercase() })
                                Gap()
                                Text(plan.goals.size.toString()+" ejercicios",style=fonts.bodyLarge)
                                Caption(plan.goals.values.sum().toString()+" series de trabajo")
                            }
                        }
                    }
                    Anatomy(muscles,Modifier.fillMaxWidth(.43f).aspectRatio(1f))
                }
            }
            Gap()
            if(w==null) Column(edge) {
                val days=b.plans.filter { it.routine==p.routine }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    days.forEachIndexed { i,d ->
                        val selected=d==p
                        Surface(selected=selected,onClick={day=d.day},modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=CircleShape,
                            color=if(selected) colors.primary else colors.surfaceContainer) {
                            Box(contentAlignment=Alignment.Center) {
                                Text("Día "+(i+1),style=fonts.labelLarge,color=if(selected) colors.onPrimary else colors.onSurface)
                            }
                        }
                    }
                }
                Gap()
                Action("Empezar sesión") { start() }
            } else {
                val fraction by animateFloatAsState((w.count.toFloat()/p.goals.values.sum()).coerceAtMost(1f),label="Series")
                LinearProgressIndicator({fraction},edge.fillMaxWidth())
            }
            Gap(20)
            Row(edge.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Heading("Ejercicios",Modifier.weight(1f))
                TextButton({adding=true}) {
                    Icon(Icons.Rounded.Add,null,Modifier.size(19.dp))
                    Text("Añadir")
                }
            }
            Gap(4)
        }
        itemsIndexed(rows,key={_,r->r.name}) { _,r ->
            val ex=b.catalog[r.name] ?: return@itemsIndexed
            val done=r.sets.size>=r.target
            Row(Modifier.fillMaxWidth().clickable { name=r.name }.padding(horizontal=20.dp,vertical=13.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(done) Icon(Icons.Rounded.CheckCircle,"Completado",Modifier.width(36.dp),tint=colors.primary)
                else if(w!=null) Icon(Icons.Rounded.RadioButtonUnchecked,null,Modifier.width(36.dp),tint=colors.outlineVariant)
                Column(Modifier.weight(1f)) {
                    Text(ex.name,style=fonts.bodyLarge,fontWeight=FontWeight.Medium)
                    Gap(3)
                    val details=if(r.sets.isEmpty()) ex.group else r.summary
                    Caption(if(s.local.timer && r.sets.isEmpty()) details+", descanso "+elapsed(ex.rest.toLong()) else details)
                }
                Spacer(Modifier.width(10.dp))
                Column(horizontalAlignment=Alignment.End) {
                    Text(if(w==null) seriesLabel(r.target) else r.sets.size.toString()+" de "+seriesLabel(r.target),
                        style=fonts.labelLarge,color=if(done) colors.primary else colors.onSurface)
                    if(w==null) Caption(ex.low.toString()+"–"+ex.high+" reps")
                }
            }
            HorizontalDivider(edge,color=colors.outlineVariant.copy(alpha=.55f))
        }
    }
    if(choose) Sheet({choose=false}) {
        Heading("Rutina y día")
        b.plans.groupBy { it.routine }.forEach { (routine,plans)->
            Text(routine,color=colors.primary)
            plans.forEach { plan->
                Row(Modifier.fillMaxWidth().clickable { day=plan.day;choose=false }.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text(plan.day,Modifier.weight(1f))
                    if(plan==p) Icon(Icons.Rounded.Check,"Seleccionado",tint=colors.primary)
                }
            }
        }
    }
    rows.find { it.name==name }?.let { r ->
        Sheet({name=null}) {
            val ex=b.catalog.getValue(r.name)
            val last=b.history.lastOrNull { it.name==r.name }
            val remote=last==null || last in s.book.history
            if(w!=null) {
                SetEditor(r,ex,last,remote,s.local.timer) { index,set ->
                    val changed=w.edit(r.name,index,set)
                    db.edit { it.copy(draft=changed) }
                    if(index==r.sets.size && index+1>=r.target) name=null
                }
            } else {
                Text(ex.name,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
                Caption(r.target.toString()+" series de "+ex.low+" a "+ex.high+" reps")
                Anatomy(ex.muscles,Modifier.fillMaxWidth().height(220.dp))
                Heading(ex.group)
                val other=ex.muscles.filterKeys { it!=ex.group }.keys
                if(other.isNotEmpty()) Caption("También trabaja "+other.joinToString(", ").lowercase())
                if(last!=null) {
                    Heading("Última vez, "+last.day.label())
                    Text(last.summary)
                }
                if(remote && ex.hint.isNotBlank()) { Caption(ex.hint) }
                Action("Empezar con este ejercicio") { start() }
            }
        }
    }
}
@Composable fun SetEditor(row:Entry,ex:Exercise,last:Entry?,remote:Boolean,timer:Boolean,save:(Int,Lift?)->Unit) {
    var edit by remember(row.sets) { mutableStateOf<Int?>(null) }
    var info by remember { mutableStateOf(false) }
    val index=edit ?: row.sets.size
    val previous=row.sets.getOrNull(index)
    val reference=last?.work?.getOrNull(index)
    val suggestion=previous?.kg ?: row.sets.lastOrNull()?.kg ?: ex.suggested(last,index,remote)
    var tick by remember { mutableLongStateOf(now()) }
    val lastTime=row.sets.lastOrNull()?.at ?: 0L
    val remaining=ex.rest-(tick-lastTime)/1000
    LaunchedEffect(timer,lastTime) {
        if(timer && lastTime>0) while(now()-lastTime<ex.rest*1000L) { tick=now();delay(500) }
        tick=now()
    }
    Row(verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(ex.name,style=fonts.titleLarge,fontWeight=FontWeight.Bold)
            Caption("Serie "+(index+1).coerceAtMost(ex.maxSets)+" de "+maxOf(row.target,(index+1).coerceAtMost(ex.maxSets))+
                ", objetivo "+ex.low+"–"+ex.high+" reps")
        }
        IconButton({info=!info}) { Icon(Icons.Rounded.Info,"Detalles del ejercicio") }
    }
    AnimatedVisibility(info) {
        Column {
            Anatomy(ex.muscles,Modifier.fillMaxWidth().height(170.dp))
            Heading(ex.group)
            if(remote && ex.hint.isNotBlank()) { Caption(ex.hint) }
            if(last!=null) Caption(last.day.label()+", "+last.summary)
        }
    }
    if(row.sets.isNotEmpty()) {
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            row.sets.forEachIndexed { i,set ->
                FilterChip(edit==i,{edit=if(edit==i) null else i},{Text(set.label)},shape=CircleShape)
            }
        }
    }
    if(index>=ex.maxSets) { Caption("Toca una serie para corregirla.");return }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
        Caption(if(reference!=null) "Anterior  "+reference.label else "Sin serie anterior")
        if(timer && remaining>0) Text("Descanso  "+elapsed(remaining),color=colors.primary,style=fonts.labelLarge)
    }
    key(index,row.sets.size) {
        val reps=previous?.reps ?: reference?.reps ?: row.sets.lastOrNull()?.reps
        NumberPad(suggestion?.fmt().orEmpty(),reps?.takeIf { it%1==0.0 }?.fmt().orEmpty(),ex.step,ex.limit,ex.assisted,
            if(edit==null) "Guardar serie" else "Corregir") { kg,n -> save(index,Lift(kg,n!!,now())) }
    }
    if(edit!=null) TextButton({save(index,null)}) { Text("Eliminar esta serie",color=colors.error) }
}
