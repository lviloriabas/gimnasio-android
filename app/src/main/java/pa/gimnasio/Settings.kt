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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

import android.accounts.AccountManager
import android.content.Intent
import androidx.core.net.toUri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts.*
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.GoogleApiAvailability

@Composable fun Settings(s:State,db:Store) {
    val ui=LocalUi.current
    val ctx=LocalContext.current
    val l=s.local
    val scope=rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    var report by rememberSaveable { mutableStateOf("") }
    val excel=rememberLauncherForActivityResult(CreateDocument("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")) { uri->
        if(uri!=null) scope.launch {
            exporting=true
            report=try {
                withContext(Dispatchers.IO) {
                    ctx.assets.open("plantilla.xlsx").use { input->
                        requireNotNull(ctx.contentResolver.openOutputStream(uri,"wt")).use { out -> exportExcel(s.visible,input,out) }
                    }
                }
                "Hoja de cálculo guardada con historial y pesajes."
            } catch(e:Exception) { "No se pudo guardar la hoja de cálculo. Revisa el espacio y el destino." }
            exporting=false
        }
    }
    var url by rememberSaveable(s.book.id) { mutableStateOf(s.book.id) }
    val id=url.trim().substringAfter("/spreadsheets/d/").substringBefore('/').substringBefore('?')
    var drive by rememberSaveable(l.drive) { mutableStateOf(l.drive) }
    var mail by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var restore by remember { mutableStateOf(false) }
    var tips by remember { mutableStateOf(false) }
    val failure="No se pudo autorizar. Comprueba Google Play, la conexión y el cliente OAuth de Android."
    val resolution=rememberLauncherForActivityResult(StartIntentSenderForResult()) { answer ->
        val result=runCatching { Identity.getAuthorizationClient(ctx).getAuthorizationResultFromIntent(answer.data) }.getOrNull()
        if(result?.accessToken!=null) db.connect(mail,id,drive) else db.message(failure)
    }
    val picker=rememberLauncherForActivityResult(StartActivityForResult()) { answer->
        val email=answer.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
        if(email!=null && l.email.isNotEmpty() && l.email!=email) db.message(ui("Usa la cuenta conectada.","Use your connected account."))
        else if(email!=null) {
            mail=email
            Identity.getAuthorizationClient(ctx).authorize(permissions(email,drive)).addOnSuccessListener { auth ->
                val pending=auth.pendingIntent
                if(auth.hasResolution() && pending!=null) resolution.launch(IntentSenderRequest.Builder(pending).build())
                else if(auth.accessToken!=null) db.connect(email,id,drive) else db.message(failure)
            }.addOnFailureListener { db.message(failure) }
        }
    }
    Column(edge.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Heading(ui("Preferencias","Preferences"))
        Text(ui("Idioma","Language"))
        Options(listOf("Español","English"),l.english) { value -> db.edit { it.copy(english=value) } }
        Text(ui("Fecha","Date"))
        Options(listOf(ui("DD/MM/AAAA","DD/MM/YYYY"),ui("MM/DD/AAAA","MM/DD/YYYY")),l.monthFirst) { value ->
            db.edit { it.copy(monthFirst=value) }
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(ui("Ejercicios en orden alfabético","Alphabetical exercises"),Modifier.weight(1f))
            Switch(l.alpha,{ value -> db.edit { it.copy(alpha=value) } })
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(ui("Mostrar descanso","Show rest timer"),Modifier.weight(1f))
            Switch(l.timer,{ enabled -> db.edit { it.copy(timer=enabled) } })
        }
        HealthSetting(db,s)
        HorizontalDivider()
        Heading(ui("Apariencia","Appearance"))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf(ui("Sistema","System"),ui("Claro","Light"),ui("Oscuro","Dark")).forEachIndexed { i,t->
                FilterChip(l.theme==i,{db.edit { it.copy(theme=i) }},{Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {Text(t)}},modifier=Modifier.weight(1f),shape=CircleShape)
            }
        }
        AccentPicker(l,db)
        HorizontalDivider()
        Heading("Google Sheets")
        Caption(ui("Al finalizar una sesión o guardar un pesaje, se actualizan Historial y Peso en tu hoja original. Sin conexión, los cambios quedan en cola.",
            "Finished workouts and weigh-ins update History and Weight in the original spreadsheet. Offline changes are queued."))
        if(s.book.id.isBlank()) SearchInput(url,ui("Enlace de Gimnasio (mejorado)","Link to Gimnasio (mejorado)")) { url=it }
        else SettingLink(ui("Abrir Gimnasio (mejorado)","Open Gimnasio (mejorado)")) {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW,"https://docs.google.com/spreadsheets/d/$id/edit".toUri())) }
                .onFailure { db.message("Instala un navegador para abrir la hoja.") }
        }
        Caption(s.history.size.toString()+ui(" registros de ejercicio, "," exercise entries, ")+s.weights.size+ui(" pesajes en la copia local"," weigh-ins stored locally"))
        Text(if(l.email.isBlank()) ui("Guardado local","Saved locally") else l.email)
        if(l.synced>0) Caption(ui("Última sincronización, ","Last sync, ")+ui.date(date(l.synced))+", "+clock(l.synced))
        if(l.status.isNotBlank()) Text(ui.status(l.status),color=colors.primary)
        if(l.pending.isNotEmpty()) {
            Heading(ui("En cola, ","Queued, ")+l.pending.size)
            l.pending.forEach { change->
                change.session?.let { Caption(ui.date(date(it.start))+", "+ui.name(it.plan.title)+", "+ui.sets(it.count)) }
                change.weight?.let { Caption(ui.date(date(it.at))+", "+ui.kg(it.kg)+" kg") }
            }
        }
        if(l.email.isBlank()) {
            Caption(ui("Al conectar se enviarán los registros en cola y los nuevos entrenamientos y pesajes. Evita editar las mismas filas durante el envío.","Connecting sends queued entries, new workouts and weigh-ins. Avoid editing the same rows during sync."))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(ui("Copia privada en Google Drive","Private Google Drive backup"),Modifier.weight(1f));Switch(drive,{drive=it})
            }
            Action(ui("Conectar Google","Connect Google"),id.matches(Regex("[A-Za-z0-9_-]{20,120}"))) { confirm=true }
        } else {
            Action(ui("Sincronizar ahora","Sync now")) { db.message("Esperando conexión");db.enqueue(manual=true) }
            if(l.status=="Vuelve a autorizar la cuenta en Ajustes.") {
                SettingLink(ui("Volver a autorizar","Authorize again")) {drive=l.drive;confirm=true}
            }
            SettingLink(ui("Desconectar cuenta","Disconnect account")) {db.disconnect()}
            HorizontalDivider()
            Heading("Google Drive")
            if(!l.drive) {
                Caption(ui("Copia privada desactivada. Sheets sigue conectado.","Private backup off. Sheets remains connected."))
                SettingLink(ui("Activar copia privada","Enable private backup")) {drive=true;confirm=true}
            }
            if(l.drive) {
                Caption(ui("Guarda las dos últimas copias tras enviar registros o modificar rutinas. Crea una copia ahora para incluir el borrador actual.",
                    "Keeps the two latest backups after uploads or routine changes. Back up now to include the current draft."))
                Caption(if(l.backed>0 && !l.backupDue) ui("Copia de Drive, ","Drive backup, ")+ui.date(date(l.backed))+", "+clock(l.backed) else ui("Copia de Drive pendiente","Drive backup pending"))
                OutlinedButton({db.enqueue(backup=true)},Modifier.fillMaxWidth()) { Text(ui("Crear copia en Drive","Back up to Drive")) }
                OutlinedButton({restore=true},Modifier.fillMaxWidth(),enabled=l.pending.isEmpty() && l.draft==null) { Text(ui("Recuperar copia de Drive","Restore from Drive")) }
            }

        }
        HorizontalDivider()
        BackupControls(s,db)
        HorizontalDivider()
        if(remember { ctx.assets.list("").orEmpty().contains("plantilla.xlsx") }) {
            Heading(ui("Archivo independiente","Separate file"))
            Caption(ui("Crea una copia con el historial y los pesajes, incluidos los pendientes. Se conserva el diseño de la hoja original.","Save your history and weigh-ins, including pending entries, in the original spreadsheet layout."))
            OutlinedButton({ excel.launch("Gym Tracker-"+date()+".xlsx") },modifier=Modifier.fillMaxWidth(),enabled=!exporting) {
                Text(if(exporting) ui("Preparando archivo","Preparing file") else ui("Guardar hoja de cálculo","Save spreadsheet"))
            }
            if(report.isNotEmpty()) Caption(ui.status(report))
            HorizontalDivider()
        }
        if(s.book.tips.isNotEmpty()) SettingLink(ui("Recordatorios de la hoja","Spreadsheet reminders")) {tips=true}
        Caption(ui("Diagramas de Hicham Elabbassi, react-native-body-highlighter (MIT). Los tonos indican la participación aproximada de cada grupo.","Diagrams by Hicham Elabbassi, react-native-body-highlighter (MIT). Shading indicates approximate muscle involvement."))
        Gap()
    }
    if(confirm) Confirm(ui("Conectar la hoja","Connect spreadsheet"),ui("Google solicitará acceso a tus hojas de cálculo. ${stringResource(R.string.app_name)} usará el archivo seleccionado y enviará ","Google will request access to your spreadsheets. ${stringResource(R.string.app_name)} will use the selected file and send ")+l.pending.size+ui(" registros pendientes."," pending entries."),ui("Continuar","Continue"),{confirm=false}) {
        if(GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(ctx)!=0) db.message("Se necesita Google Play Services para conectar. Puedes seguir entrenando sin conexión.")
        else runCatching {
            picker.launch(AccountManager.newChooseAccountIntent(null,null,arrayOf("com.google"),null,null,null,null))
        }.onFailure { db.message(failure) }
    }
    if(restore) Confirm(ui("¿Recuperar copia?","Restore backup?"),ui("Se sustituirá la copia local por la de Drive. La hoja de Google permanecerá intacta.","The Drive backup will replace the local copy. Your Google spreadsheet will remain unchanged."),ui("Recuperar","Restore"),{restore=false}) { db.enqueue(true) }
    if(tips) Sheet({tips=false}) {
        val translations=remember { runCatching {
            ctx.assets.open("reminders.json").bufferedReader().use { codec.decodeFromString<Map<String,String>>(it.readText()) }
        }.getOrDefault(emptyMap()) }
        s.book.tips.forEach {
            val tip=if(ui.english) translations[it] ?: it else it
            if(tip.length<35) Heading(tip) else Text(tip)
        }
    }
}

@Composable private fun Options(labels:List<String>,second:Boolean,onSelect:(Boolean)->Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i,t-> FilterChip(second==(i==1),{onSelect(i==1)},{Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {Text(t)}},modifier=Modifier.weight(1f),shape=CircleShape) }
    }
}
