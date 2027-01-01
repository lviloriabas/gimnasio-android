package pa.gimnasio

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable internal fun NotePreview(note:String) {
    if(note.isBlank()) return
    val ui=LocalUi.current
    val tint=if(colors.surface.luminance()<.5f) Color(0xFFF4D38C) else Color(0xFF79520C)
    Row(Modifier.padding(top=4.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(5.dp)) {
        Icon(Icons.Rounded.PushPin,ui("Nota","Note"),Modifier.size(15.dp).rotate(28f),tint=tint)
        Text(note,style=fonts.bodyMedium,color=tint,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}

@Composable internal fun ExerciseSummary(name:String,note:String,save:(String)->Unit,
    details:@Composable ()->Unit) {
    val ui=LocalUi.current
    var editing by rememberSaveable(name) { mutableStateOf(false) }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            FlowRow(Modifier.weight(1f),horizontalArrangement=Arrangement.spacedBy(12.dp)) { details() }
            if(note.isBlank()) TextButton({editing=true},contentPadding=PaddingValues(horizontal=8.dp)) {
                Icon(Icons.Rounded.PostAdd,null,Modifier.size(19.dp))
                Spacer(Modifier.width(4.dp))
                Text(ui("Nota","Note"))
            }
        }
        if(note.isNotBlank()) PinnedNote(note) { editing=true }
    }
    if(editing) NoteEditor(name,note,{editing=false}) { save(it);editing=false }
}

@Composable private fun PinnedNote(note:String,edit:()->Unit) {
    val ui=LocalUi.current
    val dark=colors.surface.luminance()<.5f
    val paper=if(dark) Color(0xFF42351F) else Color(0xFFFFF0C4)
    val ink=if(dark) Color(0xFFFFE6AA) else Color(0xFF493411)
    val fold=if(dark) Color(0xFF856537) else Color(0xFFE6C16C)
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clip(CutCornerShape(bottomEnd=14.dp))
        .background(paper).clickable(role=Role.Button,onClickLabel=ui("Editar nota","Edit note"),onClick=edit)) {
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).padding(start=12.dp,end=18.dp,top=8.dp,bottom=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.PushPin,ui("Nota","Note"),Modifier.size(18.dp).rotate(28f),tint=ink)
            Text(note,Modifier.weight(1f),style=fonts.bodyMedium,color=ink,maxLines=2,overflow=TextOverflow.Ellipsis)
            Icon(Icons.Rounded.Edit,null,Modifier.size(16.dp),tint=ink)
        }
        Spacer(Modifier.align(Alignment.BottomEnd).size(14.dp).background(fold,RoundedCornerShape(topStart=5.dp)))
    }
}

@Composable private fun NoteEditor(name:String,note:String,close:()->Unit,save:(String)->Unit) {
    val ui=LocalUi.current
    var draft by rememberSaveable(name) { mutableStateOf(note) }
    var deleting by rememberSaveable(name) { mutableStateOf(false) }
    val focus=remember { FocusRequester() }
    val tooLong=draft.length>EXERCISE_NOTE_LIMIT
    Sheet(close) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Heading(name,Modifier.weight(1f))
            if(note.isNotBlank()) IconButton({deleting=true}) {
                Icon(Icons.Rounded.DeleteOutline,ui("Eliminar nota","Delete note"),tint=colors.error)
            }
        }
        OutlinedTextField(draft,{draft=it},Modifier.fillMaxWidth().focusRequester(focus),
            label={Text(ui("Nota para próximas sesiones","Note for future workouts"))},
            placeholder={Text(ui("Asiento 3, agarre neutro","Seat 3, neutral grip"))},
            shape=RoundedCornerShape(16.dp),minLines=3,maxLines=6,isError=tooLong,
            keyboardOptions=KeyboardOptions(capitalization=KeyboardCapitalization.Sentences),
            supportingText={
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                    if(tooLong) Text(ui("Acorta la nota","Shorten the note"),Modifier.weight(1f))
                    Text("${draft.length} / $EXERCISE_NOTE_LIMIT")
                }
            })
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            TextButton(close,Modifier.weight(1f).heightIn(min=50.dp)) { Text(ui("Cancelar","Cancel")) }
            Button({save(draft)},Modifier.weight(1f).heightIn(min=50.dp),
                enabled=!tooLong && draft.isNotBlank() && draft.trim()!=note) { Text(ui("Guardar","Save")) }
        }
        if(note.isBlank()) LaunchedEffect(Unit) { focus.requestFocus() }
    }
    if(deleting) Confirm(ui("¿Eliminar la nota?","Delete note?"),name,ui("Eliminar","Delete"),
        {deleting=false}) { save("") }
}
