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

@Composable fun Settings(s:State,db:Store,panel:Int,open:(Int)->Unit) {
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
                    ctx.assets.open("template.xlsx").use { input->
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
    val weightReview=s.weightReview?.takeIf { review ->
        l.email.isNotBlank() && l.status==SHEET_WEIGHT_CHANGED && s.reviewWeight(review.day,review.remote)==review
    }
    var reviewing by remember(weightReview) { mutableStateOf(false) }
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
    val scroll=key(panel) { rememberScrollState() }
    Column(edge.fillMaxSize().verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(panel==1) {
            Surface(shape=RoundedCornerShape(24.dp),color=colors.surfaceContainer) {
                Column(Modifier.padding(horizontal=16.dp,vertical=4.dp)) {
                    SettingLink(ui("Sincronización","Sync")) {open(2)}
                    Gap(8)
                    SettingLink(ui("Copias y archivos","Backups and files")) {open(3)}
                    Gap(8)
                    SettingLink(ui("Papelera","Trash")) {open(4)}
                }
            }
            Heading(ui("Entrenamiento","Workout"))
            ExerciseLibrarySetting(s,db)
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(ui("Ejercicios en orden alfabético","Alphabetical exercises"),Modifier.weight(1f))
                Switch(l.alpha,{ value -> db.edit { it.copy(alpha=value) } })
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(ui("Mostrar descanso","Show rest timer"),Modifier.weight(1f))
                Switch(l.timer,{ enabled -> db.edit { it.copy(timer=enabled) } })
            }
            HealthSetting(db,s)
            Gap(8)
            Heading(ui("Apariencia","Appearance"))
            Choices(listOf(ui("Sistema","System"),ui("Claro","Light"),ui("Oscuro","Dark")),l.theme) { theme->db.edit { it.copy(theme=theme) } }
            AccentPicker(l,db)
            Gap(8)
            Heading(ui("Idioma y formatos","Language and formats"))
            Options(listOf("Español","English"),l.english) { value -> db.edit { it.copy(english=value) } }
            val auto=ui("Idioma","Language")
            Caption(ui("Separador decimal","Decimal separator"))
            Choices(listOf(auto,ui("Coma","Comma"),ui("Punto","Point")),listOf(null,false,true).indexOf(l.decimalPoint),true) { i ->
                db.configure { it.copy(decimalPoint=listOf(null,false,true)[i]) }
            }
            Caption(ui("Unidad de peso","Weight unit"))
            Choices(listOf(auto,"kg","lb"),listOf(null,false,true).indexOf(l.pounds),true) { i ->
                db.configure { it.copy(pounds=listOf(null,false,true)[i]) }
            }
            Caption(ui("Ejemplo","Example")+"   "+ui.mass(if(ui.pounds) 12.5*KG_PER_LB else 12.5))
            Caption(ui("Formato de fecha","Date format"))
            Options(listOf(ui("DD/MM/AAAA","DD/MM/YYYY"),ui("MM/DD/AAAA","MM/DD/YYYY")),l.monthFirst) { value ->
                db.edit { it.copy(monthFirst=value) }
            }
            Heading(ui("Inicio de la semana","Start of week"))
            Options(listOf(ui("Lunes","Monday"),ui("Domingo","Sunday")),l.sundayFirst) { sunday ->
                db.configure { it.copy(sundayFirst=sunday) }
            }
            Caption(ui("Se aplica al historial, los calendarios, las rachas y el progreso.",
                "Applies to history, calendars, streaks and progress."))
            Gap(8)
            if(s.book.tips.isNotEmpty()) SettingLink(ui("Recordatorios de la hoja","Spreadsheet reminders")) {tips=true}
            var credits by rememberSaveable { mutableStateOf(false) }
            SettingLink(ui("Ilustraciones y licencias","Artwork and licenses")) {credits=true}
            if(credits) Sheet({credits=false}) {
                Heading(ui("Dibujos de ejercicios","Exercise illustrations"))
                Caption("Open Exercise Art / Alex Mollard (CC BY-SA 4.0)")
                Caption(ui("Dibujos adicionales de máquinas de Gym Tracker.","Additional machine illustrations by Gym Tracker."))
                Caption(ui("Adaptamos el tamaño, el color y las etiquetas. Los dibujos son orientativos. Algunos agarres y máquinas pueden variar.",
                    "Size, color and labels adapted. Illustrations are approximate. Grips and equipment may vary."))
                val links=androidx.compose.ui.platform.LocalUriHandler.current
                TextButton({runCatching { links.openUri("https://github.com/AlexMollard/Open-Exercise-Art") }}) {
                    Text("Open Exercise Art")
                }
                TextButton({runCatching { links.openUri("https://creativecommons.org/licenses/by-sa/4.0/") }}) {
                    Text("CC BY-SA 4.0")
                }
                Heading(ui("Diagramas musculares","Muscle diagrams"))
                Caption("Hicham Elabbassi, react-native-body-highlighter (MIT)")
                Caption(ui("Los tonos indican la participación aproximada de cada grupo.","Shading indicates approximate muscle involvement."))
            }
            Gap()
        } else if(panel==2) {
            Heading("Google Sheets")
            Caption(ui("Los pesajes y ejercicios del catálogo original se sincronizan con la hoja. Los ejercicios personales y las notas se guardan en la app y en tus copias.",
                "Weigh-ins and original exercises sync with the spreadsheet. Personal exercises and notes stay in the app and backups."))
            if(s.book.id.isBlank()) SearchInput(url,ui("Enlace de la hoja","Spreadsheet link"),link=true) { url=it }
            else SettingLink(ui("Abrir Gimnasio (mejorado)","Open Gimnasio (mejorado)")) {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW,"https://docs.google.com/spreadsheets/d/$id/edit".toUri())) }
                    .onFailure { db.message("Instala un navegador para abrir la hoja.") }
            }
            Row(Modifier.fillMaxWidth()) {
                Stat(ui("Ejercicios guardados","Exercise entries"),s.history.size.toString(),Modifier.weight(1.2f))
                Stat(ui("Pesajes","Weigh-ins"),s.weights.size.toString(),Modifier.weight(1f))
            }
            Text(if(l.email.isBlank()) ui("Guardado local","Saved locally") else l.email)
            if(l.synced>0) DataRow(ui("Última sincronización","Last sync"),ui.date(date(l.synced))+"  "+clock(l.synced))
            if(weightReview!=null) {
                DataRow(ui.date(weightReview.day),ui("Pesajes distintos","Weigh-ins differ"))
                SettingLink(ui("Comparar pesajes","Compare weigh-ins")) { reviewing=true }
            } else if(l.status.isNotBlank()) Text(ui.status(l.status),color=colors.primary)
            if(l.email.isNotBlank()) Action(ui("Sincronizar ahora","Sync now")) { db.message("Esperando conexión");db.enqueue(manual=true) }
            if(l.pending.isNotEmpty()) {
                Heading(ui("En cola","Queued")+" ("+l.pending.size+")")
                l.pending.forEach { change->
                    change.session?.let { DataRow(ui.date(date(it.start))+"  "+sessionName(it.plan.title,it.rows,s.catalog,ui),ui.sets(it.count)) }
                    change.correction?.let { DataRow(ui.date(date(it.to)),ui("Corregir sesión","Edit workout")) }
                    change.weight?.let { DataRow(ui.date(date(it.at)),ui.mass(it.kg)) }
                    change.revision?.let { edit ->
                        DataRow(ui.date(edit.day),if(edit.replacement==null)
                            ui("Eliminar ","Delete ")+ui.mass(edit.before[edit.index])
                            else ui("Corregir a ","Update to ")+ui.mass(edit.replacement))
                    }
                }
            }
            if(l.email.isBlank()) {
                Caption(ui("Al conectar se enviarán los registros en cola y los nuevos entrenamientos y pesajes. Evita editar las mismas filas durante el envío.","Connecting sends queued entries, new workouts and weigh-ins. Avoid editing the same rows during sync."))
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(ui("Copia privada en Google Drive","Private Google Drive backup"),Modifier.weight(1f));Switch(drive,{drive=it})
                }
                Action(ui("Conectar Google","Connect Google"),id.matches(Regex("[A-Za-z0-9_-]{20,120}"))) { confirm=true }
            } else {
                if(l.status=="Vuelve a autorizar la cuenta en Ajustes.") {
                    SettingLink(ui("Volver a autorizar","Authorize again")) {drive=l.drive;confirm=true}
                }
                SettingLink(ui("Desconectar cuenta","Disconnect account")) {db.disconnect()}
                Gap(8)
                Heading("Google Drive")
                if(!l.drive) {
                    Caption(ui("Copia privada desactivada. Sheets sigue conectado.","Private backup off. Sheets remains connected."))
                    SettingLink(ui("Activar copia privada","Enable private backup")) {drive=true;confirm=true}
                }
                if(l.drive) {
                    Caption(ui("Guarda las dos últimas copias tras enviar registros o modificar rutinas. Crea una copia ahora para incluir el borrador actual.",
                        "Keeps the two latest backups after uploads or routine changes. Back up now to include the current draft."))
                    if(l.backed>0 && !l.backupDue) DataRow(ui("Última copia","Last backup"),ui.date(date(l.backed))+"  "+clock(l.backed))
                    else Caption(ui("Copia de Drive pendiente","Drive backup pending"))
                    OutlinedButton({db.enqueue(backup=true)},Modifier.fillMaxWidth()) { Text(ui("Crear copia en Drive","Back up to Drive")) }
                    OutlinedButton({restore=true},Modifier.fillMaxWidth(),enabled=l.pending.isEmpty() && l.draft==null) { Text(ui("Recuperar copia de Drive","Restore from Drive")) }
                }

            }
            Gap()
        } else if(panel==3) {
            BackupControls(s,db)
            Gap(8)
            if(remember { ctx.assets.list("").orEmpty().contains("template.xlsx") }) {
                Heading(ui("Archivo independiente","Separate file"))
                Caption(ui("Crea una copia con el historial y los pesajes, incluidos los pendientes. Se conserva el diseño de la hoja original.","Save your history and weigh-ins, including pending entries, in the original spreadsheet layout."))
                OutlinedButton({ excel.launch("gym-tracker-"+date()+".xlsx") },modifier=Modifier.fillMaxWidth(),enabled=!exporting) {
                    Text(if(exporting) ui("Preparando archivo","Preparing file") else ui("Guardar hoja de cálculo","Save spreadsheet"))
                }
                if(report.isNotEmpty()) Caption(ui.status(report))
                Gap(8)
            }
        }
        Gap()
    }
    if(reviewing && weightReview!=null) Sheet({reviewing=false}) {
        Heading(ui("Revisar pesajes","Review weigh-ins"))
        Text(ui.date(weightReview.day),style=fonts.titleLarge)
        fun readings(entries:List<Weight>)=entries.joinToString("\n") { ui.mass(it.kg) }
            .ifEmpty { ui("Sin pesaje","No weigh-in") }
        DataRow(ui("En el teléfono","On this phone"),readings(weightReview.device))
        DataRow(ui("En la hoja","In the spreadsheet"),readings(weightReview.remote))
        Caption(ui("Se sustituirán los pesajes de esta fecha en el teléfono y se descartarán sus cambios pendientes.",
            "This replaces this date’s weigh-ins on your phone and discards their pending changes."))
        Action(ui("Usar datos de la hoja","Use spreadsheet values")) {
            reviewing=false
            db.acceptSheet(weightReview)
        }
        TextButton({reviewing=false},Modifier.fillMaxWidth()) { Text(ui("Cancelar","Cancel")) }
    }
    if(confirm) Confirm(ui("Conectar la hoja","Connect spreadsheet"),ui("Google solicitará acceso a tus hojas de cálculo. ${stringResource(R.string.app_name)} usará el archivo seleccionado y enviará ","Google will request access to your spreadsheets. ${stringResource(R.string.app_name)} will use the selected file and send ")+l.pending.size+ui(" cambios pendientes."," pending changes."),ui("Continuar","Continue"),{confirm=false}) {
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
    Choices(labels,if(second) 1 else 0) { onSelect(it==1) }
}
