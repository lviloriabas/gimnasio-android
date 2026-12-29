package pa.gimnasio

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable private fun NameField(value:String,label:String,set:(String)->Unit) {
    TextField(value,{ if(it.length<=56) set(it.replace("\n"," ")) },Modifier.fillMaxWidth(),
        label={ Text(label) },singleLine=true,shape=RoundedCornerShape(20.dp),
        colors=TextFieldDefaults.colors(focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent))
}

@Composable fun ProgramPicker(s:State,db:Store,close:()->Unit,create:()->Unit) {
    val ui=LocalUi.current
    val selected=s.currentPlan()
    val compact=narrowLayout
    var rename by rememberSaveable { mutableStateOf<String?>(null) }
    val groups=s.plans().groupBy { it.routine }
    Sheet(close) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(ui("Elegir entrenamiento","Choose workout"),Modifier.weight(1f).semantics { heading() },
                style=if(compact) fonts.titleMedium else fonts.titleLarge)
            if(compact) FilledTonalIconButton(create) {
                Icon(Icons.Rounded.Add,ui("Nueva rutina","New routine"))
            } else FilledTonalButton(create,contentPadding=PaddingValues(horizontal=16.dp)) {
                Icon(Icons.Rounded.Add,null,Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(ui("Rutina","Routine"))
            }
        }
        groups.forEach { (key,plans) ->
            val title=s.local.routineName(key,ui)
            val editing=rename==key
            if(editing) {
                var value by rememberSaveable(key) { mutableStateOf(title) }
                NameField(value,ui("Nombre de la rutina","Routine name")) { value=it }
                val duplicate=groups.keys.any { it!=key && s.local.routineName(it,ui).equals(value.trim(),true) }
                if(duplicate) Caption(ui("Elige otro nombre","Choose a different name"))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    TextButton({rename=null}) { Text(ui("Cancelar","Cancel")) }
                    Button({db.configure { it.copy(names=it.names+(key to value.trim())) };rename=null},
                        enabled=value.isNotBlank() && !duplicate) { Text(ui("Guardar","Save")) }
                }
            }
            Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainerHigh) {
                Column(Modifier.selectableGroup()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=16.dp).heightIn(min=52.dp),
                        verticalAlignment=Alignment.CenterVertically) {
                        Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically) {
                            Text(title,Modifier.weight(1f,fill=false).semantics { heading() },style=fonts.titleMedium)
                            if(!editing) IconButton({rename=key}) {
                                Icon(Icons.Rounded.Edit,ui("Renombrar ","Rename ")+title,Modifier.size(20.dp),
                                    tint=colors.onSurfaceVariant)
                            }
                        }
                        if(!compact) PlanCounts()
                    }
                    plans.forEach { plan ->
                        HorizontalDivider(Modifier.padding(horizontal=16.dp),color=colors.outlineVariant.copy(alpha=.5f))
                        PlanOption(plan,plan.key()==selected.key(),compact) {
                            db.edit { it.copy(selectedPlan=plan.key()) }
                            close()
                        }
                    }
                }
            }
        }
    }
}

// Headers and values share the same tracks, even when the selected workout changes.
@Composable private fun PlanCounts(plan:Plan?=null) {
    val ui=LocalUi.current
    val scale=LocalDensity.current.fontScale
    val style=if(plan==null) fonts.labelLarge else fonts.bodyLarge
    val ink=if(plan==null) colors.onSurfaceVariant else LocalContentColor.current
    val exercises=plan?.goals?.size
    val sets=plan?.goals?.values?.sum()
    val counts=if(exercises==null || sets==null) Modifier else Modifier.clearAndSetSemantics {
        contentDescription=ui.exercises(exercises)+"\n"+ui.sets(sets)
    }
    Row(counts,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Text(exercises?.toString() ?: ui("Ejercicios","Exercises"),
            Modifier.width((72*scale).dp),color=ink,style=style,textAlign=TextAlign.Center)
        Text(sets?.toString() ?: ui("Series","Sets"),
            Modifier.width((48*scale).dp),color=ink,style=style,textAlign=TextAlign.Center)
    }
}

@Composable private fun PlanOption(plan:Plan,active:Boolean,compact:Boolean,choose:()->Unit) {
    val ui=LocalUi.current
    val ink=if(active) colors.onPrimaryContainer else colors.onSurface
    val detail=if(active) ink else colors.onSurfaceVariant
    Surface(selected=active,onClick=choose,modifier=Modifier.semantics { role=Role.RadioButton },
        color=if(active) colors.primaryContainer else colors.surfaceContainerHigh,contentColor=ink) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).padding(horizontal=16.dp,vertical=10.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(ui.name(plan.title),Modifier.weight(1f,fill=false),style=fonts.bodyLarge,
                        fontWeight=if(active) FontWeight.Bold else FontWeight.Medium)
                    if(active) Icon(Icons.Rounded.CheckCircle,null,Modifier.padding(start=5.dp).size(18.dp))
                }
                val focus=plan.focus()
                if(focus.isNotEmpty()) Text(ui.name(focus),style=fonts.bodyMedium,color=detail)
                if(compact) FlowRow(horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                    Text(ui.exercises(plan.goals.size),style=fonts.bodyMedium,color=detail)
                    Text(ui.sets(plan.goals.values.sum()),style=fonts.bodyMedium,color=detail)
                }
            }
            if(!compact) PlanCounts(plan)
        }
    }
}

fun Plan.focus()=if(day.startsWith("Día ") && day.contains("("))
    day.substringAfter("(").removeSuffix(")").replaceFirstChar { it.uppercase() } else ""

@Composable fun ProgramEditor(s:State,db:Store,close:()->Unit) {
    val ui=LocalUi.current
    var json by rememberSaveable { mutableStateOf(codec.encodeToString(Program(days=listOf(Plan("","",emptyMap()))))) }
    val program=remember(json) { codec.decodeFromString<Program>(json) }
    var adding by rememberSaveable { mutableIntStateOf(-1) }
    var discard by rememberSaveable { mutableStateOf(false) }
    fun update(p:Program) { json=codec.encodeToString(p) }
    fun change(index:Int,day:Plan) { update(program.copy(days=program.days.mapIndexed { i,d -> if(i==index) day else d })) }
    val name=program.name.trim()
    val duplicate=s.plans().any { it.routine.equals(name,true) || s.local.routineName(it.routine,ui).equals(name,true) }
    val ready=Program(name,program.days.map { it.copy(day=it.day.trim(),routine=name) })
    val repeated=ready.days.distinctBy { it.day.lowercase() }.size!=ready.days.size
    fun leave() { if(program.name.isEmpty() && program.days==listOf(Plan("","",emptyMap()))) close() else discard=true }
    BackHandler { leave() }
    Column(Modifier.fillMaxSize().padding(horizontal=20.dp).imePadding()) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text(ui("Nueva rutina","New routine"),Modifier.weight(1f),style=fonts.headlineSmall,fontWeight=FontWeight.Bold)
            IconButton({leave()}) { Icon(Icons.Rounded.Close,ui("Cancelar","Cancel")) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            NameField(program.name,ui("Nombre de la rutina","Routine name")) { update(program.copy(name=it)) }
            if(duplicate) Caption(ui("Ya existe una rutina con ese nombre.","That routine already exists."))
            program.days.forEachIndexed { i,d ->
                HorizontalDivider()
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) {
                        NameField(d.day,ui("Entrenamiento, por ejemplo Torso","Workout, e.g. Upper body")) { change(i,d.copy(day=it)) }
                    }
                    if(program.days.size>1) IconButton({update(program.copy(days=program.days.filterIndexed { j,_->j!=i }))}) {
                        Icon(Icons.Rounded.DeleteOutline,ui("Quitar entrenamiento","Remove workout"))
                    }
                }
                d.goals.forEach { (key,n) ->
                    val max=s.book.catalog.getValue(key).maxSets
                    Column {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            ExerciseThumbnail(key,editable=true)
                            Text(key,fontWeight=FontWeight.Medium)
                        }
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            IconButton({change(i,d.copy(goals=d.goals+(key to n-1)))},enabled=n>1) { Icon(Icons.Rounded.Remove,ui("Menos","Less")) }
                            Text(ui.sets(n))
                            IconButton({change(i,d.copy(goals=d.goals+(key to n+1)))},enabled=n<max) { Icon(Icons.Rounded.Add,ui("Más","More")) }
                            Spacer(Modifier.weight(1f))
                            IconButton({change(i,d.copy(goals=d.goals-key))}) { Icon(Icons.Rounded.Close,ui("Quitar","Remove")) }
                        }
                    }
                }
                OutlinedButton({adding=i},Modifier.fillMaxWidth()) { Text(ui("Añadir ejercicio","Add exercise")) }
            }
            if(repeated) Caption(ui("Usa nombres distintos para los entrenamientos.","Use different workout names."))
            FilledTonalButton({update(program.copy(days=program.days+Plan("","",emptyMap())))},Modifier.fillMaxWidth()) {
                Text(ui("Añadir entrenamiento","Add workout"))
            }
            Caption(ui("Pon nombre a cada entrenamiento y añade al menos un ejercicio.","Name each workout and add at least one exercise."))
            Gap()
        }
        Action(ui("Guardar rutina","Save routine"),!duplicate && ready.valid(s.book)) {
            db.configure { it.copy(programs=it.programs+ready,selectedPlan=ready.days.first().key()) }
            close()
        }
        Gap()
    }
    if(adding in program.days.indices) {
        val day=program.days[adding]
        Catalog(ui("Añadir ejercicio","Add exercise"),s.book.catalog.values.filter { it.name !in day.goals },{adding=-1}) {
            change(adding,day.copy(goals=day.goals+(it.name to minOf(3,it.maxSets))))
            adding=-1
        }
    }
    if(discard) Confirm(ui("¿Salir sin guardar?","Leave without saving?"),ui("Se descartará esta rutina.","This routine will be discarded."),
        ui("Descartar","Discard"),{discard=false},yes=close)
}
