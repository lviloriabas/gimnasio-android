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
                "Excel guardado con el historial y los pesajes."
            } catch(e:Exception) { "No se pudo guardar el Excel. Revisa el espacio y el destino." }
            exporting=false
        }
    }
    var url by rememberSaveable { mutableStateOf(s.book.id) }
    val id=url.trim().substringAfter("/spreadsheets/d/").substringBefore('/').substringBefore('?')
    var drive by rememberSaveable { mutableStateOf(l.drive) }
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
        if(email!=null) {
            mail=email
            Identity.getAuthorizationClient(ctx).authorize(permissions(email,drive)).addOnSuccessListener { auth ->
                val pending=auth.pendingIntent
                if(auth.hasResolution() && pending!=null) resolution.launch(IntentSenderRequest.Builder(pending).build())
                else if(auth.accessToken!=null) db.connect(email,id,drive) else db.message(failure)
            }.addOnFailureListener { db.message(failure) }
        }
    }
    Column(edge.fillMaxSize().verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("Mostrar descanso",Modifier.weight(1f))
            Switch(l.timer,{ enabled -> db.edit { it.copy(timer=enabled) } })
        }
        HealthSetting(db,s)
        HorizontalDivider()
        Heading("Apariencia")
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            listOf("Sistema","Claro","Oscuro").forEachIndexed { i,t->
                FilterChip(l.theme==i,{db.edit { it.copy(theme=i) }},{Text(t)})
            }
        }
        if(Build.VERSION.SDK_INT>=31) Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("Colores del sistema",Modifier.weight(1f))
            Switch(l.dynamic,{ value -> db.edit { it.copy(dynamic=value) } })
        }
        HorizontalDivider()
        if(remember { ctx.assets.list("").orEmpty().contains("plantilla.xlsx") }) {
            Heading("Excel")
            Caption("Crea una copia con el historial y los pesajes, incluidos los pendientes. Se conserva el diseño del Excel original.")
            OutlinedButton({ excel.launch("Gimnasio-"+date()+".xlsx") },enabled=!exporting) {
                Text(if(exporting) "Preparando archivo" else "Guardar copia de Excel")
            }
            if(report.isNotEmpty()) Caption(report)
            HorizontalDivider()
        }
        Heading("Google Sheets")
        if(s.book.id.isBlank()) SearchInput(url,"Enlace de Gimnasio (mejorado)") { url=it }
        else TextButton({
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW,"https://docs.google.com/spreadsheets/d/$id/edit".toUri())) }
                .onFailure { db.message("Instala un navegador para abrir la hoja.") }
        }) { Text("Abrir Gimnasio (mejorado)") }
        Caption(s.book.history.size.toString()+" registros de ejercicio, "+s.book.weights.size+" pesajes en la copia local")
        Text(if(l.email.isBlank()) "Guardado local" else l.email)
        if(l.synced>0) Caption("Última sincronización, "+date(l.synced).label()+", "+clock(l.synced))
        if(l.status.isNotBlank()) Text(l.status,color=colors.primary)
        if(l.pending.isNotEmpty()) {
            Heading("En cola, "+l.pending.size)
            l.pending.forEach { change->
                change.session?.let { Caption(date(it.start).label()+", "+it.plan.title+", "+seriesLabel(it.count)) }
                change.weight?.let { Caption(date(it.at).label()+", "+it.kg.kgText()+" kg") }
            }
        }
        if(l.email.isBlank()) {
            Caption("Al conectar se enviarán los registros en cola y los nuevos entrenamientos y pesajes. Evita editar las mismas filas durante el envío.")
            Row(verticalAlignment=Alignment.CenterVertically) {
                Checkbox(drive,{drive=it});Text("Copia privada en Google Drive")
            }
            Action("Conectar Google",id.matches(Regex("[A-Za-z0-9_-]{20,120}"))) { confirm=true }
        } else {
            Action("Sincronizar ahora") { db.message("Esperando conexión");db.enqueue() }
            if(l.drive) {
                Caption(if(l.backed>0) "Copia de Drive, "+date(l.backed).label()+", "+clock(l.backed) else "Copia de Drive pendiente")
                OutlinedButton({db.enqueue(backup=true)}) { Text("Crear copia en Drive") }
                OutlinedButton({restore=true},enabled=l.pending.isEmpty() && l.draft==null) { Text("Recuperar copia de Drive") }
            }
            TextButton({db.disconnect()}) { Text("Desconectar cuenta") }
        }
        HorizontalDivider()
        if(s.book.tips.isNotEmpty()) TextButton({tips=true}) { Text("Recordatorios de la hoja") }
        Caption("Diagramas de Hicham Elabbassi, react-native-body-highlighter (MIT). Los tonos indican la participación aproximada de cada grupo.")
        Gap()
    }
    if(confirm) Confirm("Conectar la hoja","Google solicitará acceso a tus hojas de cálculo. Gimnasio usará el archivo seleccionado y enviará "+l.pending.size+" registros pendientes.","Continuar",{confirm=false}) {
        if(GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(ctx)!=0) db.message("Se necesita Google Play Services para conectar. Puedes seguir entrenando sin conexión.")
        else runCatching {
            picker.launch(AccountManager.newChooseAccountIntent(null,null,arrayOf("com.google"),null,null,null,null))
        }.onFailure { db.message(failure) }
    }
    if(restore) Confirm("¿Recuperar copia?","Se sustituirá la copia local por la de Drive. La hoja de Google permanecerá intacta.","Recuperar",{restore=false}) { db.enqueue(true) }
    if(tips) Sheet({tips=false}) { s.book.tips.forEach { if(it.length<35) Heading(it) else Text(it) } }
}
