package pa.gimnasio

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.*

private fun Context.notificationsAllowed()=
    (Build.VERSION.SDK_INT<33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED) &&
        getSystemService(NotificationManager::class.java).areNotificationsEnabled()

private fun Context.precise()=Build.VERSION.SDK_INT<31 || getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

@Composable internal fun RestSettings(l:Local,db:Store) {
    val ui=LocalUi.current
    val ctx=LocalContext.current
    var allowed by remember { mutableStateOf(ctx.notificationsAllowed()) }
    var precise by remember { mutableStateOf(ctx.precise()) }
    LifecycleResumeEffect(Unit) {
        allowed=ctx.notificationsAllowed()
        precise=ctx.precise()
        onPauseOrDispose {}
    }
    val request=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        allowed=granted
        db.edit { it.copy(restAlerts=granted) }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(ui("Mostrar descanso","Show rest timer"),Modifier.weight(1f))
        Switch(l.timer,{ value -> db.edit { it.copy(timer=value) } })
    }
    if(!l.timer) return
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(ui("Avisar al terminar el descanso","Notify when rest ends"),Modifier.weight(1f))
        Switch(l.restAlerts && allowed,{ value ->
            if(value && !allowed && Build.VERSION.SDK_INT>=33) request.launch(Manifest.permission.POST_NOTIFICATIONS)
            else db.edit { it.copy(restAlerts=value) }
        })
    }
    if(!allowed) SettingLink(ui("Permitir notificaciones en Android","Allow notifications in Android")) {
        ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,ctx.packageName))
    }
    if(l.restAlerts && allowed) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text(ui("Vibrar con el aviso","Vibrate with notification"),Modifier.weight(1f))
            Switch(l.restVibrate,{ value -> db.edit { it.copy(restVibrate=value) } })
        }
        if(Build.VERSION.SDK_INT>=31 && !precise) {
            Caption(ui("Android puede retrasar el aviso con la pantalla apagada.",
                "Android may delay notifications when the screen is off."))
            val intent=Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+ctx.packageName))
            if(intent.resolveActivity(ctx.packageManager)!=null)
                SettingLink(ui("Permitir alarmas exactas","Allow exact alarms")) { ctx.startActivity(intent) }
        }
    }
}

@Composable internal fun RestButton(end:Long,seconds:Long,db:Store) {
    val ui=LocalUi.current
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton({open=true},contentPadding=PaddingValues(horizontal=4.dp)) {
        Text(ui("Descanso  ","Rest  ")+elapsed(seconds),style=fonts.labelLarge.copy(fontFeatureSettings="tnum"))
    }
    if(open) Sheet({open=false}) {
        Heading(ui("Descanso","Rest"))
        Text(elapsed(seconds),style=fonts.displaySmall.copy(fontFeatureSettings="tnum"))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            for(step in listOf(-15,15)) {
                FilledTonalButton({ db.update { it.adjustRest(end,step,now()) } },
                    Modifier.weight(1f).heightIn(min=48.dp),enabled=step<0 || seconds<3600) {
                    Text((if(step>0) "+" else "")+"$step s")
                }
            }
        }
        Action(ui("Saltar descanso","Skip rest")) {
            db.update { it.adjustRest(end,null,now()) }
            open=false
        }
    }
}

// The process timer is responsive while the app is alive. A system alarm also
// covers a sleeping device. Both paths verify the current draft before alerting.
internal object RestAlarms {
    private const val ID=732
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private var job:Job?=null
    private var delivered=0L
    private fun intent(ctx:Context,end:Long)=PendingIntent.getBroadcast(ctx,ID,
        Intent(ctx,RestReceiver::class.java).putExtra("end",end),PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun State.alertEnd()=if(local.restAlerts) restEnd() else 0L
    @Synchronized fun update(db:Store,old:State?,state:State) {
        val end=state.alertEnd()
        if(old?.alertEnd()==end || (old==null && end<=now())) return
        job?.cancel()
        val ctx=db.context
        val alarm=ctx.getSystemService(AlarmManager::class.java)
        val action=intent(ctx,end)
        alarm.cancel(action)
        ctx.getSystemService(NotificationManager::class.java).cancel(ID)
        if(end<=now() || !ctx.notificationsAllowed()) return
        job=scope.launch {
            delay((end-now()).coerceAtLeast(0))
            deliver(db,end)
        }
        try {
            if(ctx.precise()) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,end,action)
            else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,end,action)
        } catch(_:SecurityException) {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,end,action)
        }
    }

    @Synchronized fun deliver(db:Store,end:Long) {
        val ctx=db.context
        val state=db.state.value
        if(end<=0 || delivered==end || state.alertEnd()!=end || now()-end !in 0L..60000L || !ctx.notificationsAllowed()) return
        delivered=end
        ctx.getSystemService(AlarmManager::class.java).cancel(intent(ctx,end))
        val manager=ctx.getSystemService(NotificationManager::class.java)
        val ui=state.local.displayUi()
        val vibrate=state.local.restVibrate
        val channel=if(vibrate) "rest_vibration" else "rest_quiet"
        val label=if(vibrate) ui("Descanso con vibración","Rest with vibration") else ui("Descanso silencioso","Silent rest")
        manager.createNotificationChannel(NotificationChannel(channel,label,NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null,null)
            enableVibration(vibrate)
        })
        val launch=PendingIntent.getActivity(ctx,ID,Intent(ctx,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
        val notice=Notification.Builder(ctx,channel).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setVisibility(Notification.VISIBILITY_PUBLIC).setAutoCancel(true).setContentIntent(launch)
            .setCategory(Notification.CATEGORY_REMINDER).setTimeoutAfter(120_000)
            .setContentTitle(ui("Descanso terminado","Rest complete"))
            .setContentText(ui("Volver al entrenamiento","Return to workout")).build()
        if(Build.VERSION.SDK_INT<33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
            manager.notify(ID,notice)
    }
}

class RestReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val end=intent.getLongExtra("end",0)
        val pending=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { RestAlarms.deliver(Store.get(context),end) }
            finally { pending.finish() }
        }
    }
}
