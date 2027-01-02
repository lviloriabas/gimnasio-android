package pa.gimnasio

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.net.toUri
import kotlinx.coroutines.*

internal object SetAlarms {
    private const val ID=733
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
    private var job:Job?=null

    private fun action(ctx:Context,name:String,set:PendingSet,time:Long=0):PendingIntent {
        val intent=Intent(ctx,SetReceiver::class.java).setAction(name)
            .setData("gym://set/${set.opened}/${set.index}/${set.kg}/${set.reps}/$time".toUri())
            .putExtra("opened",set.opened).putExtra("time",time)
        return PendingIntent.getBroadcast(ctx,ID,intent,PendingIntent.FLAG_IMMUTABLE)
    }

    private fun State.next(set:PendingSet)=set.nextAlert(local.reminders,alertBase(set))

    fun update(db:Store,old:State?,state:State) {
        val set=state.local.draft?.pendingSet
        val prev=old?.local?.draft?.pendingSet
        val opts=state.local.reminders
        if(old!=null && set==prev && opts==old.local.reminders &&
            (set==null || state.next(set)==old.next(set) && state.local.displayUi()==old.local.displayUi())) return
        val ctx=db.context
        val manager=ctx.getSystemService(NotificationManager::class.java)
        val alarm=ctx.getSystemService(AlarmManager::class.java)
        job?.cancel()
        if(prev!=null) alarm.cancel(action(ctx,"alarm",prev,old.next(prev)))
        if(set==null || !ctx.notificationsAllowed() || !opts.enabled && !opts.lockScreen) {
            manager.cancel(ID)
            return
        }
        val due=state.next(set)
        if(due>0) {
            val pending=action(ctx,"alarm",set,due)
            job=scope.launch {
                delay((due-now()).coerceAtLeast(0))
                deliver(db,set.opened,due)
            }
            try {
                if(ctx.precise()) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,pending)
                else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,pending)
            } catch(_:SecurityException) {
                alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,due,pending)
            }
        }
        val alert=prev!=null && set.opened==prev.opened && set.snooze==0L &&
            (set.alerted>prev.alerted || prev.snooze>0)
        if(!opts.lockScreen && !alert) {
            manager.cancel(ID)
            return
        }
        val ui=state.local.displayUi()
        val channel=if(alert) "set_${opts.vibrate}_${opts.sound}" else "set_active"
        val label=if(alert) ui("Avisos de series","Set reminders") else ui("Serie en curso","Active set")
        manager.createNotificationChannel(NotificationChannel(channel,label,
            if(alert) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_LOW).apply {
            if(!alert || !opts.sound) setSound(null,null)
            enableVibration(alert && opts.vibrate)
        })
        val launch=PendingIntent.getActivity(ctx,ID,Intent(ctx,MainActivity::class.java)
            .setAction("pa.gimnasio.OPEN_SET").putExtra("opened",set.opened)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val details=listOfNotNull(set.kg?.let(ui::mass),set.reps?.let { "$it reps" }).joinToString("   ")
        val title=set.exercise+ui(", serie ",", set ")+(set.index+1)
        val notice=Notification.Builder(ctx,channel).setSmallIcon(R.drawable.ic_notification)
            .setVisibility(if(opts.lockScreen) Notification.VISIBILITY_PUBLIC else Notification.VISIBILITY_SECRET)
            .setOngoing(opts.lockScreen).setContentIntent(launch).setWhen(set.opened).setUsesChronometer(true)
            .setCategory(Notification.CATEGORY_REMINDER).setContentTitle(if(alert) ui("¿Terminaste la serie?","Finished your set?") else title)
            .setContentText(if(alert) "$title   $details" else details.ifBlank { ui("Completar datos","Enter details") })
        fun button(text:String,intent:PendingIntent) {
            notice.addAction(Notification.Action.Builder(null,text,intent).build())
        }
        if(set.ready()) {
            val save=if(alert) ui("Guardar ahora","Save now") else ui("Guardar serie","Save set")
            button(save,action(ctx,"save",set))
        }
        if(alert) {
            button(ui("En 1 min","In 1 min"),action(ctx,"snooze",set))
            button(ui("Descartar","Discard"),action(ctx,"discard",set))
        } else button(ui("Editar","Edit"),launch)
        if(alert) manager.cancel(ID)
        if(Build.VERSION.SDK_INT<33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
            manager.notify(ID,notice.build())
    }

    fun deliver(db:Store,opened:Long,due:Long) {
        db.update { s ->
            val set=s.local.draft?.pendingSet ?: return@update s
            if(opened!=set.opened || due<=0 || due!=s.next(set) || now()<due) return@update s
            val stage=if(now()>=s.alertBase(set)+s.local.reminders.second*60000L) 2 else 1
            s.copy(local=s.local.changeSet(set,set.copy(alerted=stage,snooze=0)))
        }
    }

    fun receive(db:Store,intent:Intent) {
        val opened=intent.getLongExtra("opened",0)
        if(intent.action=="alarm") return deliver(db,opened,intent.getLongExtra("time",0))
        db.update { s ->
            val set=s.local.draft?.pendingSet ?: return@update s
            if(set.opened!=opened || intent.data?.pathSegments!=listOf("$opened","${set.index}","${set.kg}","${set.reps}","0")) return@update s
            when(intent.action) {
                "save" -> s.confirmSet(set,now(),Timing.RECORDED)
                "discard" -> s.copy(local=s.local.changeSet(set,null))
                "snooze" -> s.copy(local=s.local.changeSet(set,set.copy(snooze=now()+60000)))
                else -> s
            }
        }
    }
}

class SetReceiver:BroadcastReceiver() {
    override fun onReceive(context:Context,intent:Intent) {
        val result=goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { SetAlarms.receive(Store.get(context),intent) }
            finally { result.finish() }
        }
    }
}
