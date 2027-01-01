package pa.gimnasio

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

@Composable internal fun ExerciseLibrarySetting(s:State,db:Store) {
    val ui=LocalUi.current
    var open by rememberSaveable { mutableStateOf(false) }
    SettingLink(ui("Ejercicios y notas","Exercises and notes")) { open=true }
    if(open) ExerciseChooser(s,db,emptySet(),{open=false},manage=true) {}
}

@Composable internal fun ExerciseChooser(s:State,db:Store,exclude:Set<String>,close:()->Unit,
    manage:Boolean=false,select:(Exercise)->Unit) {
    val ui=LocalUi.current
    var existing by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val choices=remember(s.catalog,exclude) { s.catalog.values.filterNot { it.name in exclude } }
    Catalog(if(manage) ui("Ejercicios","Exercises") else ui("Añadir ejercicio","Add exercise"),
        choices,close,editingArt=manage,create={query=it}) {
        if(manage) existing=it.name else select(it)
    }
    fun cancel() { existing=null;query=null }
    val original=s.catalog[existing]
    if(query!=null || original!=null) ExerciseEditor(s,db,original,query.orEmpty(),!manage,::cancel) {
        cancel()
        if(!manage) select(it)
    }
}

@Composable private fun NumberField(value:String,title:String,modifier:Modifier,decimal:Boolean=false,change:(String)->Unit) {
    TextField(value,{ if(it.length<=6 && it.all { c -> c.isDigit() || decimal && c in ".," }) change(it) },
        modifier,singleLine=true,label={ Text(title) },shape=RoundedCornerShape(18.dp),
        keyboardOptions=KeyboardOptions(keyboardType=if(decimal) KeyboardType.Decimal else KeyboardType.Number),
        colors=TextFieldDefaults.colors(focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
}

@Composable private fun ExerciseEditor(s:State,db:Store,original:Exercise?,query:String,add:Boolean,
    close:()->Unit,saved:(Exercise)->Unit) {
    val ui=LocalUi.current
    val editable=original==null || original.name in s.local.customExercises
    val groups=remember(s.catalog,ui) {
        ui.ordered(s.catalog.values.flatMap { it.muscles.keys+it.group }.filter { it.isNotBlank() }.distinct(),true) { ui.name(it) }
    }
    var name by rememberSaveable { mutableStateOf(original?.name ?: query.take(80)) }
    var note by rememberSaveable { mutableStateOf(s.local.exerciseNotes[name].orEmpty()) }
    var group by rememberSaveable { mutableStateOf(original?.group.orEmpty()) }
    var pick by rememberSaveable { mutableStateOf(false) }
    var low by rememberSaveable { mutableStateOf((original?.low ?: 8).toString()) }
    var high by rememberSaveable { mutableStateOf((original?.high ?: 12).toString()) }
    var step by rememberSaveable { mutableStateOf(ui.kg(original?.step ?: 0.0)) }
    var rest by rememberSaveable { mutableStateOf((original?.rest ?: 90).toString()) }
    val title=name.trim()
    val key=artKey(title)
    var art by rememberSaveable(key) { mutableStateOf(s.local.exerciseArt[key]) }
    var failed by remember { mutableStateOf(false) }
    val names=remember(s.catalog) { s.catalog.keys.mapTo(hashSetOf(),::exerciseKey) }
    val duplicate=original==null && exerciseKey(title) in names
    val exercise=if(editable) Exercise(title,group,low.toIntOrNull() ?: 0,high.toIntOrNull() ?: 0,
        (if(original!=null && step==ui.kg(original.step)) original.step else inputWeight(step,ui.pounds)) ?: -1.0,rest.toIntOrNull() ?: -1,"",mapOf(group to 1.0)) else requireNotNull(original)
    val valid=!duplicate && (!editable || key.isNotEmpty() && exercise.validPersonal())
    Sheet(close) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Heading(original?.name ?: ui("Nuevo ejercicio","New exercise"),Modifier.weight(1f))
            IconButton(close) { Icon(Icons.Rounded.Close,ui("Cancelar","Cancel")) }
        }
        if(original==null) NameField(name,ui("Nombre","Name"),80) {name=it}
        if(duplicate) Caption(ui("Ya hay un ejercicio con este nombre.","That exercise already exists."))
        if(key.isNotEmpty() && !duplicate) DraftIllustration(title,art) { art=it }
        if(editable) {
            OutlinedButton({pick=true},Modifier.fillMaxWidth().heightIn(min=50.dp)) {
                Text(if(group.isBlank()) ui("Elegir músculo principal","Choose primary muscle") else ui.name(group),Modifier.weight(1f))
                Icon(Icons.Rounded.ExpandMore,null)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                NumberField(low,ui("Reps mín.","Min reps"),Modifier.weight(1f)) {low=it}
                NumberField(high,ui("Reps máx.","Max reps"),Modifier.weight(1f)) {high=it}
            }
            if(validReps(low)==null || validReps(high)==null || (validReps(low) ?: 0)>(validReps(high) ?: 0))
                Caption(ui("Usa un rango de 1 a 999 repeticiones.","Use a range of 1 to 999 reps."))
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                NumberField(step,ui("Incremento","Step")+" ("+ui.unit+")",Modifier.weight(1f),true) {step=it}
                if(s.local.timer) NumberField(rest,ui("Descanso (s)","Rest (s)"),Modifier.weight(1f)) {rest=it}
            }
            if(exercise.step<0) Caption(ui("Usa hasta un decimal. Máximo ","Use up to one decimal. Maximum ")+ui.mass(2000.0))
            if(exercise.rest !in 0..3600) Caption(ui("De 0 a 3600 segundos.","From 0 to 3600 seconds."))
        }
        NameField(note,ui("Nota fija","Pinned note"),180) {note=it}
        if(editable) Caption(ui("Se guarda en la app y en las copias de seguridad.","Saved in the app and backups."))
        if(failed) Caption(ui("El catálogo cambió. Revisa el ejercicio.","The catalog changed. Review this exercise."))
        Action(if(add) ui("Guardar y añadir","Save and add") else ui("Guardar","Save"),valid) {
            var ok=false
            db.update { state ->
                if(original!=null && state.catalog[title]!=original) return@update state
                val updated=try { state.saveExercise(exercise,note,original==null) }
                    catch(_:IllegalArgumentException) { return@update state }
                val l=updated.local
                val drawings=art?.let { l.exerciseArt+(key to it) } ?: (l.exerciseArt-key)
                ok=true
                updated.copy(local=l.copy(exerciseArt=drawings))
            }
            if(ok) {
                if(db.state.value.local.drive) db.enqueue(backup=true)
                saved(exercise)
            } else failed=true
        }
    }
    if(pick) Sheet({pick=false}) {
        Heading(ui("Músculo principal","Primary muscle"))
        groups.forEach { g ->
            TextButton({group=g;pick=false},Modifier.fillMaxWidth()) {
                Text(ui.name(g),Modifier.weight(1f))
                if(group==g) Icon(Icons.Rounded.Check,null)
            }
        }
    }
}
