package pa.gimnasio

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect

@Composable internal fun ReminderPermission(db:Store,l:Local) {
    val ctx=LocalContext.current
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if(it) SetAlarms.update(db,null,db.state.value)
    }
    val opts=l.reminders
    LaunchedEffect(l.draft?.pendingSet!=null) {
        if(l.draft?.pendingSet!=null && !opts.asked && (opts.enabled || opts.lockScreen) &&
            Build.VERSION.SDK_INT>=33 && !ctx.notificationsAllowed()) {
            db.edit { it.copy(reminders=it.reminders.copy(asked=true)) }
            request.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable internal fun ReminderSettings(l:Local,db:Store) {
    val ui=LocalUi.current
    val ctx=LocalContext.current
    val title=ui("Recordatorios de series","Set reminders")
    var open by rememberSaveable { mutableStateOf(false) }
    SettingLink(title) { open=true }
    if(!open) return
    val opts=l.reminders
    var allowed by remember { mutableStateOf(ctx.notificationsAllowed()) }
    var precise by remember { mutableStateOf(ctx.precise()) }
    LifecycleResumeEffect(Unit) {
        allowed=ctx.notificationsAllowed()
        precise=ctx.precise()
        SetAlarms.update(db,null,db.state.value)
        onPauseOrDispose {}
    }
    fun save(value:ReminderOptions)=db.configure { it.copy(reminders=value) }
    Sheet({open=false}) {
        Heading(title)
        SettingSwitch(ui("Avisar si olvido guardar","Remind me to save"),opts.enabled) { save(opts.copy(enabled=it)) }
        if(opts.enabled) {
            @Composable fun minutes(label:String,value:Int,range:IntRange,change:(Int)->Unit) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Text(label,Modifier.weight(1f))
                    TextButton({change(value-1)},enabled=value>range.first) { Text("−") }
                    Text("$value min")
                    TextButton({change(value+1)},enabled=value<range.last) { Text("+") }
                }
            }
            minutes(ui("Primer aviso","First reminder"),opts.first,1..minOf(10,opts.second-1)) { save(opts.copy(first=it)) }
            minutes(ui("Segundo aviso","Second reminder"),opts.second,opts.first+1..20) { save(opts.copy(second=it)) }
            Caption(ui("Los avisos cuentan desde que abres la serie o termina el descanso activo.",
                "Reminders start when you open a set or the active rest ends."))
            SettingSwitch(ui("Vibración","Vibration"),opts.vibrate) { save(opts.copy(vibrate=it)) }
            SettingSwitch(ui("Sonido","Sound"),opts.sound) { save(opts.copy(sound=it)) }
        }
        SettingSwitch(ui("Mostrar serie en pantalla de bloqueo","Show set on lock screen"),opts.lockScreen) { save(opts.copy(lockScreen=it)) }
        SettingSwitch(ui("Detectar tiempos inusuales","Detect unusual times"),opts.detect) { save(opts.copy(detect=it)) }
        if(!allowed && (opts.enabled || opts.lockScreen)) {
            SettingLink(ui("Permitir notificaciones en Android","Allow notifications in Android")) {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName))
            }
        } else if(opts.enabled && !precise && Build.VERSION.SDK_INT>=31) {
            Caption(ui("Android puede retrasar los avisos con la pantalla apagada.","Android may delay alerts while the screen is off."))
            val intent=Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,"package:${ctx.packageName}".toUri())
            if(intent.resolveActivity(ctx.packageManager)!=null)
                SettingLink(ui("Permitir alarmas exactas","Allow exact alarms")) { ctx.startActivity(intent) }
        }
    }
}
