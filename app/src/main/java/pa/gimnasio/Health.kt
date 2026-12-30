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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock


import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.units.Mass
import java.time.Instant

private val writeWeight=HealthPermission.getWritePermission(WeightRecord::class)
private val healthSync=Mutex()
private fun weightClientId(day:Long)="gimnasio-peso-"+java.time.LocalDate.ofEpochDay(day)

fun Weight.record():WeightRecord {
    val instant=Instant.ofEpochMilli(at)
    return WeightRecord(time=instant,zoneOffset=zone.rules.getOffset(instant),weight=Mass.kilograms(kg),
        metadata=Metadata.manualEntry(clientRecordId=weightClientId(date(at).toEpochDay()),clientRecordVersion=maxOf(at,now())))
}

private val readWeight=HealthPermission.getReadPermission(WeightRecord::class)
private const val PERMISSION="permission"
private const val FAILED="failed"

internal suspend fun syncWeights(db:Store)=withContext(Dispatchers.IO) {
    healthSync.withLock {
        val local=db.state.value.local
        if(!local.health) return@withLock
        fun issue(value:String) {
            if(db.state.value.local.healthIssue!=value)
                db.edit { if(it.health) it.copy(healthIssue=value) else it }
        }
        try {
            val client=HealthConnectClient.getOrCreate(db.context)
            if(writeWeight !in client.permissionController.getGrantedPermissions()) {
                issue(PERMISSION)
                return@withLock
            }
            if(local.healthIssue==PERMISSION || local.healthPending==0) issue("")
            if(local.undoDelay()>0 || local.healthPending==0) return@withLock
            var failed=false
            for(day in local.healthDeletes) {
                val live=db.state.value.local
                if(!live.health || day !in live.healthDeletes || day !in live.healthOwned) continue
                try {
                    client.deleteRecords(WeightRecord::class,emptyList(),listOf(weightClientId(day)))
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { failed=true; continue }
                db.edit { it.copy(healthDeletes=it.healthDeletes-day,healthOwned=it.healthOwned-day) }
            }
            for(batch in db.state.value.local.healthQueue.chunked(50)) {
                val live=db.state.value.local
                if(!live.health || live.undoDelay()>0) break
                val sent=batch.filter { it in live.healthQueue }
                if(sent.isEmpty()) continue
                val response=client.insertRecords(sent.map { it.record() })
                check(response.recordIdsList.size==sent.size)
                db.update { it.confirmHealth(sent,now()) }
            }
            issue(if(failed) FAILED else "")
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { issue(if(e is SecurityException) PERMISSION else FAILED) }
    }
}

// Read explicitly on request, in the foreground, filtered at source by this package.
private suspend fun countRecent(ctx:android.content.Context,s:State):HealthCheck=withContext(Dispatchers.IO) {
    val client=HealthConnectClient.getOrCreate(ctx)
    val end=Instant.now()
    val range=androidx.health.connect.client.time.TimeRangeFilter.between(end.minusSeconds(30L*86400),end)
    val origins=setOf(androidx.health.connect.client.records.metadata.DataOrigin(ctx.packageName))
    var token:String?=null
    val rows=mutableListOf<Weight>()
    do {
        val page=client.readRecords(androidx.health.connect.client.request.ReadRecordsRequest(
            recordType=WeightRecord::class,timeRangeFilter=range,dataOriginFilter=origins,pageToken=token))
        page.records.mapTo(rows) { Weight(it.time.toEpochMilli(),it.weight.inKilograms) }
        token=page.pageToken
    } while(token!=null)
    s.healthCheck(rows,end.toEpochMilli())
}

class HealthWorker(context:android.content.Context,params:androidx.work.WorkerParameters):
    androidx.work.CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val db=Store.get(applicationContext)
        if(db.state.value.local.undoDelay()>0) return Result.retry()
        syncWeights(db)
        val l=db.state.value.local
        return if(l.health && l.healthPending>0 && l.healthIssue!=PERMISSION && runAttemptCount<3) Result.retry() else Result.success()
    }
}

@Composable fun HealthSetting(db:Store,s:State) {
    val ui=LocalUi.current
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    val l=s.local
    var notice by remember { mutableStateOf("") }
    var preview by remember { mutableStateOf<HealthHistory?>(null) }
    var verifying by remember { mutableStateOf(false) }
    var count by remember(l.healthSent,l.healthPending,l.health,s.weights) { mutableStateOf<HealthCheck?>(null) }
    val settingsError=ui("Revisa Health Connect en los ajustes de Android.","Check Health Connect in Android settings.")
    val denied=ui("Falta permiso para guardar peso.","Weight write permission required.")
    fun verify() {
        scope.launch {
            verifying=true
            notice=""
            count=null
            try { count=countRecent(ctx,db.state.value) }
            catch(e:CancellationException) { throw e }
            catch(e:Exception) { notice=ui("No se pudo comprobar el peso. Revisa el permiso de lectura.","Check weight read permission and try again.") }
            finally { verifying=false }
        }
    }
    val reader=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { grants ->
        if(readWeight in grants) verify()
        else notice=ui("Para comprobar los registros, permite leer el peso.","Allow weight read access to check records.")
    }
    val request=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { grants ->
        if(writeWeight in grants) {
            db.update { state ->
                // Restored queues can only contain weights still present on this device.
                val valid=state.healthHistory().records.associateBy { date(it.at) }
                state.copy(local=state.local.copy(health=true,healthIssue="",
                    healthQueue=state.local.healthQueue.filter { valid[date(it.at)]?.kg==it.kg }))
            }
            db.scheduleHealth()
        } else notice=denied
    }
    fun connect() {
        notice=""
        runCatching {
            when(HealthConnectClient.getSdkStatus(ctx)) {
                HealthConnectClient.SDK_AVAILABLE -> request.launch(setOf(writeWeight))
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> notice=ui("Instala o actualiza Health Connect.","Install or update Health Connect.")
                else -> notice=ui("Health Connect no está disponible en este dispositivo.","Health Connect is unavailable on this device.")
            }
        }.onFailure { notice=settingsError }
    }
    androidx.lifecycle.compose.LifecycleResumeEffect(l.health) {
        if(l.health) scope.launch { syncWeights(db) }
        onPauseOrDispose { count=null }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Health Connect")
            Caption(ui("Enviar pesajes nuevos","Send new weigh-ins"))
        }
        Switch(l.health,{ enabled ->
            notice=""
            if(enabled) connect()
            else db.edit { it.copy(health=false,healthQueue=emptyList(),healthDeletes=emptySet(),healthIssue="") }
        })
    }
    if(l.health) {
        if(l.healthPending>0) DataRow(ui("Cambios pendientes","Pending changes"),l.healthPending.toString())
        if(l.healthSent>0) DataRow(ui("Último envío","Last sent"),ui.date(date(l.healthSent))+"  "+clock(l.healthSent))
        if(l.healthIssue==PERMISSION) {
            Caption(denied)
            OutlinedButton({connect()}) { Text(ui("Conceder permiso","Grant permission")) }
        } else {
            if(l.healthIssue==FAILED) Caption(ui("Envío incompleto. Se reintentará.","Send incomplete. Will retry."))
            if(l.healthPending>0) {
                OutlinedButton({db.scheduleHealth()}) { Text(ui("Reintentar envío","Retry sending")) }
            } else if(s.weights.isNotEmpty()) {
                OutlinedButton({preview=s.healthHistory()}) { Text(ui("Enviar historial de peso","Send weight history")) }
            }
            count?.let {
                DataRow(ui("De Gym Tracker en 30 días","From Gym Tracker in 30 days"),it.total.toString())
                if(it.expected>0) DataRow(ui("Días con peso coincidente","Days with matching weight"),
                    it.matched.toString()+ui(" de "," of ")+it.expected)
            }
            TextButton({
                notice=""
                runCatching { reader.launch(setOf(readWeight)) }.onFailure { notice=settingsError }
            },enabled=!verifying) {
                Text(ui("Comprobar últimos 30 días","Check last 30 days"))
            }
        }
        TextButton({
            runCatching { ctx.startActivity(android.content.Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                .onFailure { notice=settingsError }
        }) { Text(ui("Abrir Health Connect","Open Health Connect")) }
    }
    if(notice.isNotEmpty()) Caption(notice)
    preview?.let { p ->
        Sheet({preview=null}) {
            Heading(ui("Enviar a Health Connect","Send to Health Connect"))
            DataRow(ui("Días con peso","Days with weight"),p.records.size.toString())
            if(p.omitted>0) Caption(ui("Se omiten duplicados, fechas con pesos distintos y datos no válidos (${p.omitted}).",
                "Duplicates, conflicting days and invalid values skipped (${p.omitted})."))
            Caption(ui("Incluye los pesajes de tu hoja. Confirma que son registros tuyos y que no vienen de otra app de salud.",
                "Includes spreadsheet weigh-ins. Confirm these are your own entries and did not come from another health app."))
            Caption(ui("Se actualizará un registro de Gym Tracker por día, incluso si lo borraste en Health Connect.",
                "Updates one Gym Tracker record per day, even if you deleted it in Health Connect."))
            Action(ui("Confirmar envío","Confirm send"),p.records.isNotEmpty()) {
                preview=null
                var queued=false
                db.update { state -> state.queueHistory(p).also { queued=it!==state } }
                if(queued) db.scheduleHealth()
                else notice=ui("El historial cambió. Revísalo de nuevo.","History changed. Please review again.")
            }
            TextButton({preview=null}) { Text(ui("Cancelar","Cancel")) }
        }
    }
}

class PrivacyActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val lang=Store.get(this).state.value.local.english
        setContent {
            val ui=Ui(lang)
            MaterialTheme(colorScheme=if(isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement=Arrangement.spacedBy(18.dp)) {
                        Text(ui("Privacidad del peso","Weight privacy"),style=fonts.headlineMedium)
                        Text(ui("Con tu permiso, Gym Tracker envía los pesajes nuevos y, si lo confirmas, tu historial con fecha y hora. Solo consulta sus propios registros de los últimos 30 días cuando pides comprobarlos. No comparte las cargas de los ejercicios.",
                            "With your permission, Gym Tracker sends new weigh-ins and, on confirmation, your dated weight history. Only when you request verification does it read its own entries from the last 30 days. It does not share exercise loads."))
                        Text(ui("La app guarda tus registros en este dispositivo. Si conectas Google Sheets, los envía a tu hoja. Puedes activar por separado las copias privadas de Drive.","Your entries are saved on this device. If you connect Google Sheets, they are sent to your spreadsheet. Private Drive backups are optional."))
                        Text(ui("Al corregir o borrar un pesaje, la app actualiza solo los registros que reconoce como propios. Puedes revocar el permiso desde Health Connect.",
                            "Edits and deletions apply only to records the app identifies as its own. Revoke access in Health Connect."))
                        Action(ui("Cerrar","Close")) { finish() }
                    }
                }
            }
        }
    }
}
