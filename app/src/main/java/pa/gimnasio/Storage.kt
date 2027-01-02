package pa.gimnasio

import android.app.Application
import android.content.Context
import androidx.core.database.sqlite.transaction
import android.database.sqlite.*
import androidx.work.*
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable data class Archive(val book:Book,val pending:List<Change>,val draft:Workout?,val logs:Map<Long,SessionLog> = emptyMap(),val frequency:Int?=null,
    val preferences:Local?=null,val created:Long=0,val version:Int=1)
@Serializable data class Local(
    val pending:List<Change> = emptyList(), val draft:Workout?=null,
    val trash:List<DeletedRecord> = emptyList(),
    val email:String="", val drive:Boolean=false, val theme:Int=0, val dynamic:Boolean=true,
    val timer:Boolean=false,val health:Boolean=false,val healthQueue:List<Weight> = emptyList(),
    val healthOwned:Map<Long,Weight> = emptyMap(),val healthDeletes:Set<Long> = emptySet(),
    val healthSent:Long=0,val healthIssue:String="",
    val english:Boolean=false, val monthFirst:Boolean=false, val alpha:Boolean=true,
    val backupDue:Boolean=false,val status:String="", val synced:Long=0, val backed:Long=0,
    val frequency:Int=DEFAULT_FREQUENCY,
    val accent:Int=0,val programs:List<Program> = emptyList(),val names:Map<String,String> = emptyMap(),
    val selectedPlan:String="", val manualVisits:Set<Long> = emptySet(),
    val progressExercise:String="",val sundayFirst:Boolean=false,
    val customExercises:Map<String,Exercise> = emptyMap(),
    val exerciseNotes:Map<String,String> = emptyMap(),
    val personalRows:List<Entry> = emptyList(),
    val exerciseArt:Map<String,String> = emptyMap(),
    val pounds:Boolean?=null,val decimalPoint:Boolean?=null,
    val rules:Map<String,ProgressRule> = emptyMap(),
    val goals:Map<String,Map<Measure,Double>> = emptyMap(),
    val trainingOrders:Map<String,List<String>> = emptyMap(),
    val reminders:ReminderOptions=ReminderOptions(),
    val restAlerts:Boolean=false, val restVibrate:Boolean=true,
    val muscleProfiles:Map<String,MuscleProfile> = emptyMap()
)
data class State(val book:Book,val local:Local,val logs:Map<Long,SessionLog> = emptyMap(),
    val weightReview:WeightReview?=null) {
    val history by lazy { visibleHistory() }
    val catalog by lazy {
        val base=book.reviewedCatalog
        if(local.customExercises.isEmpty() && local.muscleProfiles.isEmpty()) base
        else base.toMutableMap().apply {
            for((name,profile) in local.muscleProfiles) base[name]?.let { put(name,it.withProfile(profile)) }
            putAll(local.customExercises)
        }
    }
    val weights by lazy { book.weights.withWeightChanges(local.pending) }
    val visible by lazy { book.copy(history=history,weights=weights,catalog=catalog) }
}
class Store private constructor(val context:Application,onPreferences:(Local)->Unit):SQLiteOpenHelper(context,"gimnasio.db",null,2) {
    companion object {
        @Volatile private var cached:Store?=null
        fun get(context:Context,onPreferences:(Local)->Unit={}):Store=cached ?: synchronized(this) {
            cached ?: Store(context.applicationContext as Application,onPreferences).also { cached=it }
        }
    }
    override fun onCreate(db:SQLiteDatabase) {
        db.execSQL(DATA_SCHEMA)
        db.execSQL(SET_SCHEMA)
    }
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int) {
        if(oldVersion<2) db.execSQL(SET_SCHEMA)
    }
    private fun read(k:String)=readableDatabase.readValue(k)
    @Synchronized internal fun databaseCopy()=DatabaseCopy(state.value,read("before-import"),now())
    private fun write(k:String,v:String)=writableDatabase.execSQL("INSERT OR REPLACE INTO data VALUES (?,?)",arrayOf(k,v))
    // A bundled spreadsheet may change with the APK before the first sync.
    // Once a book has been saved, its rows and the index always commit together.
    private var sourceStamp="stored"
    private fun initial():Book {
        val path=if(context.assets.list("").orEmpty().contains("spreadsheet.json")) "spreadsheet.json" else "plan.json"
        val raw=context.assets.open(path).bufferedReader().use { it.readText() }
        sourceStamp=CopyDigest().apply { field(raw) }.finish()
        return parseBook(codec.parseToJsonElement(raw).jsonObject)
    }
    val state=MutableStateFlow(run {
        // The loading indicator needs the saved theme before the book and its index are ready.
        val local=read("local")?.let { codec.decodeFromString<Local>(it) } ?: Local()
        onPreferences(local)
        State(read("book")?.let { codec.decodeFromString<Book>(it) } ?: initial(),local,
            read("logs")?.let { codec.decodeFromString<Map<Long,SessionLog>>(it) } ?: emptyMap())
    })

    init {
        val rows=state.value.history
        val count=android.database.DatabaseUtils.queryNumEntries(readableDatabase,"progress_sets")
        if(read("progress-source")!=sourceStamp || count!=rows.sumOf { it.sets.size.toLong() }) {
            writableDatabase.transaction {
                indexSets(rows)
                write("progress-source",sourceStamp)
            }
        }
        RestAlarms.update(this,null,state.value)
        SetAlarms.update(this,null,state.value)
    }
    internal suspend fun progress(exercise:String)=withContext(Dispatchers.IO) {
        readableDatabase.readSets(exercise)
    }

    fun update(f:(State)->State)=persist(false,f)
    @Synchronized private fun persist(keepPrevious:Boolean,f:(State)->State) {
        val old=state.value
        val next=f(old)
        // The first offline revision depends on the exact bundled weights. Pin the
        // underlying book so an APK upgrade cannot swap the revision's baseline.
        val saveBook=next.book!==old.book ||
            (sourceStamp!="stored" && next.local.pending.any { it.revision!=null || it.correction!=null })
        val db=writableDatabase
        db.transaction {
            if(next.book.history!==old.book.history || next.local.personalRows!==old.local.personalRows ||
                (next.local.pending!==old.local.pending &&
                    next.local.pending.filter { it.session!=null || it.correction!=null }!=old.local.pending.filter { it.session!=null || it.correction!=null })) {
                indexSets(next.history,old.history)
            }
            if(keepPrevious) write("before-import",codec.encodeToString(old.snapshot()))
            if(next.logs!==old.logs) write("logs",codec.encodeToString(next.logs))
            if(saveBook) {
                write("book",codec.encodeToString(next.book))
                write("progress-source","stored")
            }
            write("local",codec.encodeToString(next.local))
        }
        if(saveBook) sourceStamp="stored"
        state.value=next
        RestAlarms.update(this,old,next)
        SetAlarms.update(this,old,next)
    }
    fun edit(f:(Local)->Local)=update { it.copy(local=f(it.local)) }
    fun configure(f:(Local)->Local) {
        edit(f)
        if(state.value.local.drive) enqueue(backup=true)
    }
    fun restoreFile(file:Archive,cloudAccount:String?=null) {
        persist(true) { old ->
            guard(old.local.email==cloudAccount.orEmpty() && old.local.pending.isEmpty() && old.local.draft==null,"Termina los registros locales antes de restaurar.")
            file.restored(old.local,connected=cloudAccount!=null)
        }
    }
    fun hasPrevious()=readableDatabase.rawQuery("SELECT 1 FROM data WHERE k='before-import'",null).use { it.moveToFirst() }
    fun previousBackup()=read("before-import")?.let { codec.decodeFromString<Archive>(it).checked() }
    fun message(s:String)=update { it.copy(local=it.local.copy(status=s),weightReview=null) }

    fun acceptSheet(review:WeightReview) {
        var accepted=false
        update { old -> old.keepSheetWeights(review).also { accepted=it!==old } }
        if(accepted) enqueue(backup=true,manual=true)
    }

    fun setVisit(day:java.time.LocalDate,marked:Boolean) {
        update { it.withVisit(day,marked,date()) }
        if(state.value.local.drive) enqueue(backup=true)
    }

    fun finish() {
        update { it.finishWorkout() }
        enqueue(backup=true)
    }
    fun enqueue(restore:Boolean=false,backup:Boolean=false,manual:Boolean=false) {
        if(state.value.local.email.isEmpty()) return
        val work=OneTimeWorkRequestBuilder<Sync>()
            .setInputData(workDataOf("restore" to restore,"backup" to backup))
            .setInitialDelay(state.value.local.undoDelay(),TimeUnit.MILLISECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        val scheduler=WorkManager.getInstance(context)
        if(manual) scheduler.enqueueUniqueWork("sync-now",ExistingWorkPolicy.KEEP,work)
        else scheduler.enqueueUniqueWork("sheets",ExistingWorkPolicy.APPEND_OR_REPLACE,work)
    }
    private fun revise(f:(State)->State):Boolean {
        var changed=false
        update { state ->
            val next=f(state)
            changed=next!==state
            next
        }
        if(changed) {
            enqueue(backup=true)
            scheduleHealth()
        }
        return changed
    }

    fun scheduleHealth() {
        val local=state.value.local
        if(local.health && local.healthPending>0) {
            val task=OneTimeWorkRequestBuilder<HealthWorker>()
                .setInitialDelay(local.undoDelay(),TimeUnit.MILLISECONDS).build()
            WorkManager.getInstance(context).enqueueUniqueWork("health-weight",ExistingWorkPolicy.APPEND_OR_REPLACE,task)
        }
    }
    fun saveWeight(kg:Double?,selection:WeightRevision?=null,day:java.time.LocalDate=date())=revise { state ->
        when {
            selection==null -> {
                guard(day<=date(),FUTURE_DATE)
                state.addWeight(Weight(if(day==date()) now() else day.atMidnight(),requireNotNull(kg)))
            }
            kg==null -> state.removeWeight(selection)
            else -> state.reviseWeight(selection.copy(replacement=kg))
        }
    }
    fun saveSession(edit:SessionRevision)=revise { it.correctSession(edit) }
    fun recover(id:String)=revise { it.restoreRecord(id) }
    fun emptyTrash() {
        configure { it.copy(trash=emptyList()) }
    }

    // Claim under the same transaction as UI changes, before sending anything.
    fun claimChange(change:Change,account:String):Boolean {
        var claimed=false
        edit { local ->
            val i=local.pending.indexOfFirst { it.id==change.id }
            if(local.email!=account || i<0) local else {
                claimed=true
                if(local.pending[i].attempted) local else local.copy(pending=local.pending.toMutableList().apply {
                    set(i,change.copy(attempted=true))
                })
            }
        }
        return claimed
    }
    fun connect(email:String,id:String,drive:Boolean) {
        update { s ->
            guard(s.book.id.isEmpty() || s.book.id==id)
            s.copy(book=s.book.copy(id=id),local=s.local.copy(email=email,drive=drive,status="Esperando conexión"))
        }
        enqueue()
    }
    fun disconnect() {
        WorkManager.getInstance(context).cancelUniqueWork("sheets")
        WorkManager.getInstance(context).cancelUniqueWork("sync-now")
        edit { it.copy(email="",drive=false,status="",backupDue=false) }
    }
}

class Sync(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    // A manual attempt can bypass a delayed retry, but never race an upload.
    private companion object { val lock=Mutex() }
    override suspend fun doWork():Result=lock.withLock { sync() }
    private suspend fun sync():Result=withContext(Dispatchers.IO) {
        val store=Store.get(applicationContext)
        val start=store.state.value
        val account=start.local.email
        if(account.isBlank()) return@withContext Result.success()
        if(start.local.undoDelay()>0 && !inputData.getBoolean("restore",false)) {
            store.enqueue(backup=inputData.getBoolean("backup",false))
            return@withContext Result.success()
        }
        fun active()=store.state.value.local.email==account && !isStopped
        fun issue(msg:String,retry:Boolean=false):Result {
            if(active()) store.message(msg)
            return if(retry) Result.retry() else Result.success()
        }
        var backup=false
        var reviewApi:Google?=null
        try {
            store.message("Sincronizando con Google")
            val auth=Identity.getAuthorizationClient(applicationContext)
                .authorize(permissions(account,start.local.drive)).await()
            val api=Google(auth.accessToken ?: return@withContext issue("Vuelve a autorizar la cuenta en Ajustes."),start.book.id)
            if(inputData.getBoolean("restore",false)) {
                guard(start.local.drive)
                val saved=api.restore()
                if(active()) {
                    store.restoreFile(saved,account)
                    store.message("Copia restaurada. Revisa y sincroniza.")
                }
                return@withContext Result.success()
            }
            var remote=api.pull()
            reviewApi=api
            start.checkPull(remote)
            guard(remote.catalog.keys.none { it in start.local.customExercises },
                "Hay un ejercicio con el mismo nombre en la hoja y en tu catálogo personal.")
            guard((start.local.programs.flatMap { it.days }.flatMap { it.goals.keys } +
                start.local.draft?.rows.orEmpty().map { it.name }).all { it in remote.catalog || it in start.local.customExercises },
                "Hay ejercicios que ya no existen en Sheets.")
            val sent=mutableSetOf<String>()
            for(c in start.local.pending) {
                if(!active()) return@withContext Result.success()
                if(!store.claimChange(c,account)) return@withContext Result.success()
                for(part in c.parts()) api.publish(part,remote)
                sent.add(c.id)
            }
            if(sent.isNotEmpty()) {
                val prior=remote
                remote=api.pull()
                start.copy(book=prior).checkPull(remote)
                start.checkWeightResult(remote)
                start.checkSessionResult(remote)
            }
            if(active()) store.update { s ->
                guard(s.local.email==account)
                guard(remote.catalog.keys.none { it in s.local.customExercises && it !in s.book.catalog },
                    "Hay un ejercicio con el mismo nombre en la hoja y en tu catálogo personal.")
                s.copy(book=remote,local=s.local.copy(
                    backupDue=s.local.drive && (s.local.backupDue || sent.isNotEmpty() || inputData.getBoolean("backup",false)),
                    pending=s.local.pending.filterNot { it.id in sent },synced=now(),status="")).also { next ->
                    // Edits queued during the upload must still apply to the new snapshot.
                    guard(runCatching { next.weights }.isSuccess,SHEET_WEIGHT_CHANGED)
                    guard(runCatching { next.history }.isSuccess,SESSION_CONFLICT)
                }
            }
            if(start.local.drive && active() && store.state.value.local.backupDue) {
                backup=true
                val current=store.state.value
                api.backup(current.snapshot())
                if(active()) store.edit { it.copy(backed=now(),backupDue=false,status="") }
            }
            Result.success()
        } catch(e:CancellationException) { throw e }
        catch(e:com.google.android.gms.common.api.ApiException) {
            if(e.statusCode in setOf(7,8,14,15)) issue("No se pudo verificar el envío. Se reintentará.",true)
            else issue("Vuelve a autorizar la cuenta en Ajustes.")
        }
        catch(e:Conflict) {
            val day=e.weightDay
            val api=reviewApi
            if(day!=null && api!=null && active()) {
                val rows=try { api.reviewWeights(day) }
                    catch(cancel:CancellationException) { throw cancel }
                    catch(failure:Exception) { return@withContext issue(SHEET_WEIGHT_CHANGED,failure is IOException) }
                if(active()) store.update { s ->
                    if(s.local.email!=account) s else s.copy(local=s.local.copy(status=SHEET_WEIGHT_CHANGED),
                        weightReview=s.reviewWeight(day,rows))
                }
                Result.success()
            } else issue(e.message.orEmpty())
        }
        catch(e:HttpIssue) {
            val prefix=if(backup) "Sheets actualizado. Drive" else "Sheets"
            when(e.status) {
                401,403,404 -> issue("$prefix sin acceso ("+e.status+"). Revisa permisos, APIs y cuenta.")
                429,in 500..599 -> issue("$prefix no disponible. Se reintentará.",true)
                else -> issue("$prefix rechazó la operación ("+e.status+"). Revisa el archivo.")
            }
        }
        catch(e:IOException) { issue(if(backup) "Sheets actualizado. Copia pendiente." else "No se pudo verificar el envío. Se reintentará.",true) }
        catch(e:Exception) { issue("No se completó la sincronización. Revisa la cuenta y el formato de la hoja.") }
    }
}
