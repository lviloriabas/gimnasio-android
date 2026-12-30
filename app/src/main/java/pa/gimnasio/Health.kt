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

// Serialize Health Connect writes, keeping the original timestamp when correcting a value.
suspend fun syncWeights(db:Store)=withContext(Dispatchers.IO) {
    healthSync.withLock {
        val local=db.state.value.local
        if(!local.health || local.healthPending==0 || local.undoDelay()>0) return@withLock
        try {
            val client=HealthConnectClient.getOrCreate(db.context)
            if(writeWeight !in client.permissionController.getGrantedPermissions()) {
                db.edit { it.copy(health=false) }
                return@withLock
            }
            for(day in local.healthDeletes) {
                val live=db.state.value.local
                if(!live.health || day !in live.healthDeletes || day !in live.healthOwned) continue
                try {
                    client.deleteRecords(WeightRecord::class,emptyList(),listOf(weightClientId(day)))
                } catch(e:CancellationException) { throw e }
                catch(e:Exception) { continue } // Keep this deletion pending without blocking later measurements.
                db.edit { it.copy(healthDeletes=it.healthDeletes-day,healthOwned=it.healthOwned-day) }
            }
            val fresh=db.state.value.local
            if(!fresh.health || fresh.healthQueue.isEmpty()) return@withLock
            val sent=fresh.healthQueue
            client.insertRecords(sent.map { it.record() })
            db.update { state ->
                val l=state.local
                if(!l.health) return@update state
                val owned=sent.associateBy { date(it.at).toEpochDay() }
                // A user may remove the weigh-in while insertRecords is in progress.
                val removed=owned.keys-state.weights.map { date(it.at).toEpochDay() }.toSet()
                state.copy(local=l.copy(healthQueue=l.healthQueue-sent.toSet(),
                    healthOwned=l.healthOwned+owned,healthDeletes=l.healthDeletes+removed))
            }
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) {
            // The independent queue is retried on launch or from Peso.
        }
    }
}

class HealthWorker(context:android.content.Context,params:androidx.work.WorkerParameters):
    androidx.work.CoroutineWorker(context,params) {
    override suspend fun doWork():Result {
        val db=Store.get(applicationContext)
        if(db.state.value.local.undoDelay()>0) return Result.retry()
        syncWeights(db)
        val l=db.state.value.local
        return if(l.health && l.healthPending>0 && runAttemptCount<3) Result.retry() else Result.success()
    }
}

@Composable fun HealthSetting(db:Store,s:State) {
    val ui=LocalUi.current
    val ctx=LocalContext.current
    val appName=stringResource(R.string.app_name)
    val scope=rememberCoroutineScope()
    var notice by remember { mutableStateOf("") }
    val request=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { grants->
        val authorized=writeWeight in grants
        db.edit { it.copy(health=authorized) }
        if(authorized) scope.launch { syncWeights(db) } else notice=ui("Permiso denegado. Tus pesajes se guardan en $appName.","Permission denied. Your weight is saved in $appName.")
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Health Connect")
            Caption(ui("Sincronizar mis pesajes manuales","Sync my manual weigh-ins"))
        }
        Switch(s.local.health,{enabled->
            notice=""
            if(!enabled) db.edit { it.copy(health=false,healthQueue=emptyList(),healthDeletes=emptySet()) }
            else runCatching {
                when(HealthConnectClient.getSdkStatus(ctx)) {
                    HealthConnectClient.SDK_AVAILABLE -> request.launch(setOf(writeWeight))
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> notice=ui("Instala o actualiza Health Connect para usar esta opción.","Install or update Health Connect to use this option.")
                    else -> notice=ui("Health Connect no está disponible en este dispositivo.","Health Connect is unavailable on this device.")
                }
            }.onFailure { notice=ui("Revisa Health Connect en los ajustes de Android.","Check Health Connect in Android settings.") }
        })
    }
    if(notice.isNotEmpty()) Caption(notice)
    if(s.local.healthPending>0) DataRow(ui("Cambios pendientes","Pending changes"),s.local.healthPending.toString())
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
                        Text(ui("Con tu permiso, ${stringResource(R.string.app_name)} escribe en Health Connect los nuevos pesajes manuales, con fecha y hora. No lee datos de salud ni comparte las cargas de los ejercicios.","With your permission, ${stringResource(R.string.app_name)} writes new manual weigh-ins with their date and time to Health Connect. It does not read health data or share exercise loads."))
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
