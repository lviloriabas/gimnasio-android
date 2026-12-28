package pa.gimnasio

import android.app.Application
import android.content.Context
import androidx.core.database.sqlite.transaction
import android.database.sqlite.*
import androidx.work.*
import com.google.android.gms.auth.api.identity.Identity
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.jsonObject
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable data class Archive(val book:Book,val pending:List<Change>,val draft:Workout?)
@Serializable data class Local(
    val pending:List<Change> = emptyList(), val draft:Workout?=null,
    val email:String="", val drive:Boolean=false, val theme:Int=0, val dynamic:Boolean=true,
    val timer:Boolean=false,val health:Boolean=false,val healthQueue:List<Weight> = emptyList(),
    val status:String="", val synced:Long=0, val backed:Long=0
)
data class State(val book:Book,val local:Local) {
    val history by lazy { book.history+local.pending.flatMap { it.session?.rows.orEmpty() } }
    val weights by lazy { book.weights+local.pending.mapNotNull { it.weight } }
    val visible by lazy { book.copy(history=history,weights=weights) }
}
class Store private constructor(val context:Application):SQLiteOpenHelper(context,"gimnasio.db",null,1) {
    companion object {
        @Volatile private var cached:Store?=null
        fun get(context:Context):Store=cached ?: synchronized(this) {
            cached ?: Store(context.applicationContext as Application).also { cached=it }
        }
    }
    override fun onCreate(db:SQLiteDatabase) = db.execSQL("CREATE TABLE data (k TEXT PRIMARY KEY,v TEXT NOT NULL)")
    override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int)=Unit
    private fun read(k:String)=readableDatabase.rawQuery("SELECT v FROM data WHERE k=?",arrayOf(k)).use {
        if(it.moveToFirst()) it.getString(0) else null
    }
    private fun write(k:String,v:String)=writableDatabase.execSQL("INSERT OR REPLACE INTO data VALUES (?,?)",arrayOf(k,v))
    private fun initial():Book {
        val path=if(context.assets.list("").orEmpty().contains("hoja.json")) "hoja.json" else "plan.json"
        val raw=context.assets.open(path).bufferedReader().use { it.readText() }
        return parseBook(codec.parseToJsonElement(raw).jsonObject)
    }
    val state=MutableStateFlow(State(read("book")?.let { codec.decodeFromString<Book>(it) } ?: initial(),
        read("local")?.let { codec.decodeFromString<Local>(it) } ?: Local()))

    @Synchronized fun update(f:(State)->State) {
        val old=state.value
        val next=f(old)
        val db=writableDatabase
        db.transaction {
            if(next.book!==old.book) write("book",codec.encodeToString(next.book))
            write("local",codec.encodeToString(next.local))
        }
        state.value=next
    }
    fun edit(f:(Local)->Local)=update { it.copy(local=f(it.local)) }
    fun message(s:String)=edit { it.copy(status=s) }

    fun enqueue(restore:Boolean=false,backup:Boolean=false) {
        if(state.value.local.email.isEmpty()) return
        val work=OneTimeWorkRequestBuilder<Sync>()
            .setInputData(workDataOf("restore" to restore,"backup" to backup))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL,30,TimeUnit.SECONDS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sheets",ExistingWorkPolicy.APPEND_OR_REPLACE,work)
    }
    fun save(f:(Local)->Local) {
        edit(f)
        enqueue()
    }
    fun logWeight(kg:Double) {
        val weight=Weight(now(),kg)
        update { state ->
            if(state.weights.any { date(it.at)==date(weight.at) }) state
            else state.copy(local=state.local.copy(
                pending=state.local.pending+Change(weight=weight),
                healthQueue=if(state.local.health) state.local.healthQueue+weight else state.local.healthQueue))
        }
        enqueue()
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
        edit { it.copy(email="",drive=false,status="") }
    }
}

class Sync(context:Context,params:WorkerParameters):CoroutineWorker(context,params) {
    override suspend fun doWork():Result=withContext(Dispatchers.IO) {
        val store=Store.get(applicationContext)
        val start=store.state.value
        val account=start.local.email
        if(account.isBlank()) return@withContext Result.success()
        fun active()=store.state.value.local.email==account && !isStopped
        fun issue(msg:String,retry:Boolean=false):Result {
            if(active()) store.message(msg)
            return if(retry && runAttemptCount<6) Result.retry() else Result.success()
        }
        var backup=false
        try {
            store.message("Sincronizando con Google")
            val auth=Identity.getAuthorizationClient(applicationContext)
                .authorize(permissions(account,start.local.drive)).await()
            val api=Google(auth.accessToken ?: return@withContext issue("Vuelve a autorizar la cuenta en Ajustes."),start.book.id)
            if(inputData.getBoolean("restore",false)) {
                guard(start.local.drive)
                val saved=api.restore()
                if(active()) store.update {
                    guard(it.local.pending.isEmpty() && it.local.draft==null,"Termina los registros locales antes de restaurar.")
                    State(saved.book,it.local.copy(draft=saved.draft,pending=saved.pending,status="Copia restaurada. Revisa y sincroniza."))
                }
                return@withContext Result.success()
            }
            var remote=api.pull()
            val sent=mutableSetOf<String>()
            for(c in start.local.pending) {
                if(!active()) return@withContext Result.success()
                for(part in c.parts()) api.publish(part,remote)
                sent.add(c.id)
            }
            if(sent.isNotEmpty()) remote=api.pull()
            if(active()) store.update { s ->
                guard(s.local.email==account)
                State(remote,s.local.copy(pending=s.local.pending.filterNot { it.id in sent },synced=now(),status=""))
            }
            if(start.local.drive && active() && (sent.isNotEmpty() || inputData.getBoolean("backup",false))) {
                backup=true
                val current=store.state.value
                api.backup(Archive(current.book,current.local.pending,current.local.draft))
                if(active()) store.edit { it.copy(backed=now(),status="") }
            }
            Result.success()
        } catch(e:CancellationException) { throw e }
        catch(e:Conflict) { issue(e.message.orEmpty()) }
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
