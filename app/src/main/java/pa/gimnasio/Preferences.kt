package pa.gimnasio

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

private val accents=listOf(0xFF006B51,0xFF185AB4,0xFF6741AF,0xFFAA315D,0xFF974508,0xFF484B50)
fun accentScheme(index:Int,dark:Boolean):ColorScheme {
    val ink=Color(accents.getOrElse(index){ accents.first() })
    fun tone(n:Float)=lerp(ink,Color.White,n)
    fun shade(n:Float)=lerp(ink,Color.Black,n)
    val primary=if(dark) tone(.69f) else ink
    val on=if(dark) shade(.72f) else Color.White
    val container=if(dark) shade(.40f) else tone(.83f)
    val text=if(dark) tone(.92f) else shade(.58f)
    val base=if(dark) darkColorScheme() else lightColorScheme()
    return base.copy(primary=primary,onPrimary=on,secondary=primary,onSecondary=on,tertiary=primary,onTertiary=on,
        primaryContainer=container,onPrimaryContainer=text,secondaryContainer=container,onSecondaryContainer=text,
        tertiaryContainer=container,onTertiaryContainer=text,surfaceTint=primary,
        surface=if(dark) Color(0xFF111214) else Color(0xFFFAFAFC),
        background=if(dark) Color(0xFF111214) else Color(0xFFFAFAFC),
        surfaceContainer=if(dark) Color(0xFF202124) else Color(0xFFEFEFF2),
        surfaceContainerHigh=if(dark) Color(0xFF2C2D31) else Color(0xFFE5E6EB))
}

@Composable internal fun SettingSwitch(label:String,checked:Boolean,onChange:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked,role=Role.Switch,onValueChange=onChange)
        .heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Text(label,Modifier.weight(1f))
        Switch(checked,onCheckedChange=null)
    }
}

@Composable fun AccentPicker(l:Local,db:Store) {
    val ui=LocalUi.current
    val names=ui("Jade,Azul,Violeta,Rosa,Ámbar,Grafito","Jade,Blue,Violet,Rose,Amber,Graphite").split(',')
    val system=Build.VERSION.SDK_INT>=31
    if(system) SettingSwitch(ui("Usar colores del sistema","Use system colors"),l.dynamic) { value ->
        db.edit { it.copy(dynamic=value) }
    }
    Caption(ui("Color de acento","Accent color"))
    FlowRow(Modifier.fillMaxWidth().selectableGroup(),horizontalArrangement=Arrangement.SpaceBetween) {
        accents.forEachIndexed { i,hex ->
            val checked=(!system || !l.dynamic) && i==l.accent
            Box(Modifier.size(48.dp).clip(CircleShape)
                .selectable(checked,role=Role.RadioButton) { db.edit { it.copy(dynamic=false,accent=i) } }
                .semantics { contentDescription=names[i] },contentAlignment=Alignment.Center) {
                Box(Modifier.size(36.dp).background(Color(hex),CircleShape).border(1.dp,Color.White.copy(alpha=.42f),CircleShape),
                    contentAlignment=Alignment.Center) {
                    if(checked) Icon(Icons.Rounded.Check,null,tint=Color.White)
                }
            }
        }
    }
}

@Composable fun SettingLink(label:String,click:()->Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick=click).heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(label,Modifier.weight(1f),color=colors.onSurface,style=fonts.bodyLarge)
        Icon(Icons.Rounded.ChevronRight,null,tint=colors.onSurfaceVariant)
    }
}

@Composable fun BackupControls(s:State,db:Store) {
    val ui=LocalUi.current
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<Archive?>(null) }
    var undo by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { undo=withContext(Dispatchers.IO) { db.hasPrevious() } }
    fun task(block:()->String) {
        message=""
        busy=true
        scope.launch {
            message=try { withContext(Dispatchers.IO) { block() } }
            catch(e:CancellationException) { throw e }
            catch(e:IllegalArgumentException) { ui("Archivo incompleto, dañado o incompatible.","Incomplete, damaged or incompatible file.") }
            catch(e:android.database.sqlite.SQLiteDatabaseCorruptException) { ui("La base de datos está dañada.","Database is corrupted.") }
            catch(e:Exception) { ui("No se pudo completar. Revisa el archivo y el espacio disponible.","Unable to complete. Check the file and available space.") }
            finally { busy=false }
        }
    }
    val save=rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if(uri!=null) task {
            val data=db.state.value.snapshot().checked()
            requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { it.write(codec.encodeToString(data)) }
            require(requireNotNull(ctx.contentResolver.openInputStream(uri)).use(::readBackup)==data)
            ui("Copia guardada","Backup saved")
        }
    }
    val saveDb=rememberLauncherForActivityResult(CreateDocument("application/octet-stream")) { uri ->
        if(uri!=null) task {
            ctx.saveDatabase(uri,db)
            ui("Base de datos guardada y verificada","Database saved and verified")
        }
    }
    val pick=rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if(uri!=null) task {
            preview=requireNotNull(ctx.contentResolver.openInputStream(uri)).use { ctx.openBackup(it) }
            ""
        }
    }
    Heading(ui("Copia completa","Full backup"))
    Caption(ui("Incluye rutinas, historial, peso, ajustes y sesión en curso. Ambos formatos están sin cifrar. SQLite incluye también el correo y la copia anterior si existen.",
        "Includes routines, history, weight, settings and your active workout. Both formats are unencrypted. SQLite also includes your email and previous backup when available."))
    OutlinedButton({save.launch("gym-tracker-"+date()+".json")},Modifier.fillMaxWidth(),enabled=!busy) {
        Text(ui("Exportar datos en JSON","Export data as JSON"))
    }
    OutlinedButton({saveDb.launch("gym-tracker-"+date()+".db")},Modifier.fillMaxWidth(),enabled=!busy) {
        Text(ui("Exportar base de datos (.db)","Export database (.db)"))
    }
    val safe=s.local.email.isBlank() && s.local.pending.isEmpty() && s.local.draft==null
    OutlinedButton({pick.launch(arrayOf("*/*"))},Modifier.fillMaxWidth(),enabled=!busy) {
        Text(ui("Importar copia (.json o .db)","Import backup (.json or .db)"))
    }
    if(undo && !busy) SettingLink(ui("Revisar copia anterior","Review previous backup")) {
        task { preview=db.previousBackup();"" }
    }
    if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if(message.isNotEmpty()) Caption(message)
    preview?.let { file ->
        Sheet({preview=null}) {
            Heading(ui("Revisar copia","Review backup"))
            if(file.created>0) Caption(ui.date(date(file.created))+", "+clock(file.created))
            val entries=file.book.history.withSessionChanges(file.pending).size+file.preferences?.personalRows.orEmpty().size
            val weights=file.book.weights.withWeightChanges(file.pending).size
            Text("$entries "+if(entries==1) ui("registro de ejercicio","exercise entry") else ui("registros de ejercicio","exercise entries"))
            Text("$weights "+if(weights==1) ui("pesaje","weigh-in") else ui("pesajes","weigh-ins"))
            if(file.pending.isNotEmpty()) Text("${file.pending.size} "+if(file.pending.size==1) ui("pendiente","queued") else ui("pendientes","queued"))
            val removals=file.pending.count { it.revision!=null && it.revision.replacement==null }
            if(removals>0) DataRow(ui("Pesajes por eliminar","Weigh-ins to delete"),removals.toString())
            Caption(if(safe) ui("Se reemplazarán los datos locales. Conservaremos una copia anterior. Vuelve a conectar Google y autoriza Salud por separado.",
                "Local data will be replaced. One previous copy will be kept. Reconnect Google and enable health permissions separately.")
                else ui("Finaliza la sesión, sincroniza los pendientes y desconecta Google antes de importar.",
                    "Finish your workout, sync pending entries and disconnect Google before importing."))
            Action(ui("Restaurar en este dispositivo","Restore on this device"),safe && !busy) {
                preview=null
                task { db.restoreFile(file);undo=true;ui("Datos restaurados","Data restored") }
            }
            SettingLink(ui("Cancelar","Cancel")) {preview=null}
        }
    }
}
