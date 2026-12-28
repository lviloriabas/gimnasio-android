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
fun Weight.record():WeightRecord {
    val instant=Instant.ofEpochMilli(at)
    return WeightRecord(time=instant,zoneOffset=zone.rules.getOffset(instant),weight=Mass.kilograms(kg),
        metadata=Metadata.manualEntry(clientRecordId="gimnasio-peso-"+date(at),clientRecordVersion=at))
}

// Only new, manually entered body weights are eligible. Never copy imported Sheets data.
suspend fun syncWeights(db:Store)=withContext(Dispatchers.IO) {
    val local=db.state.value.local
    if(!local.health || local.healthQueue.isEmpty()) return@withContext
    try {
        val client=HealthConnectClient.getOrCreate(db.context)
        if(writeWeight !in client.permissionController.getGrantedPermissions()) {
            db.edit { it.copy(health=false) }
            return@withContext
        }
        if(!db.state.value.local.health) return@withContext
        client.insertRecords(local.healthQueue.map { it.record() })
        db.edit { it.copy(healthQueue=it.healthQueue-local.healthQueue.toSet()) }
    } catch(e:CancellationException) { throw e }
    catch(e:Exception) {
        // The durable, separate queue is retried on next launch or from Peso.
    }
}

@Composable fun HealthSetting(db:Store,s:State) {
    val ctx=LocalContext.current
    val scope=rememberCoroutineScope()
    var notice by remember { mutableStateOf("") }
    val request=rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { grants->
        val authorized=writeWeight in grants
        db.edit { it.copy(health=authorized) }
        if(authorized) scope.launch { syncWeights(db) } else notice="Permiso denegado. Tus pesajes se guardan en Gimnasio."
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Health Connect")
            Caption("Enviar los nuevos pesajes")
        }
        Switch(s.local.health,{enabled->
            notice=""
            if(!enabled) db.edit { it.copy(health=false,healthQueue=emptyList()) }
            else runCatching {
                when(HealthConnectClient.getSdkStatus(ctx)) {
                    HealthConnectClient.SDK_AVAILABLE -> request.launch(setOf(writeWeight))
                    HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> notice="Instala o actualiza Health Connect para usar esta opción."
                    else -> notice="Health Connect no está disponible en este dispositivo."
                }
            }.onFailure { notice="Revisa Health Connect en los ajustes de Android." }
        })
    }
    if(notice.isNotEmpty()) Caption(notice)
    if(s.local.healthQueue.isNotEmpty()) Caption("Pesajes pendientes de permiso o conexión, "+s.local.healthQueue.size)
}

class PrivacyActivity:ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme=if(isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement=Arrangement.spacedBy(18.dp)) {
                        Text("Privacidad del peso",style=fonts.headlineMedium)
                        Text("Con tu permiso, Gimnasio escribe en Health Connect los nuevos pesajes manuales, con fecha y hora. No lee datos de salud ni comparte las cargas de los ejercicios.")
                        Text("La app guarda tus registros en este dispositivo. Si conectas Google Sheets, los envía a tu hoja. Puedes activar por separado las copias privadas de Drive.")
                        Text("Puedes desactivar los envíos en Ajustes. Desde Health Connect puedes revocar el permiso y borrar los registros ya enviados.")
                        Action("Cerrar") { finish() }
                    }
                }
            }
        }
    }
}
