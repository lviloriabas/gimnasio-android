package pa.gimnasio

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.core.database.sqlite.transaction
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.Base64

internal const val DATA_SCHEMA="CREATE TABLE data (k TEXT PRIMARY KEY,v TEXT NOT NULL)"
private const val MAX_DB=128L*1024*1024

// Keep each result below Android's cursor window as offline history grows.
internal fun SQLiteDatabase.readValue(k:String):String? {
    val result=StringBuilder()
    var offset=1
    while(true) {
        val part=rawQuery("SELECT substr(v,?,131072) FROM data WHERE k=?",
            arrayOf(offset.toString(),k)).use { if(it.moveToFirst()) it.getString(0) else return null }
        result.append(part)
        if(part.codePointCount(0,part.length)<131072) return result.toString()
        offset+=131072
    }
}

// Length prefixes distinguish field boundaries. This detects accidental data changes.
internal class CopyDigest {
    private val digest=MessageDigest.getInstance("SHA-256")
    fun field(text:String):String {
        val bytes=text.toByteArray()
        digest.update((bytes.size.toString()+"|").toByteArray())
        digest.update(bytes)
        return text
    }
    fun finish():String=Base64.getEncoder().encodeToString(digest.digest())
}

internal data class DatabaseCopy(val state:State,val previous:String?,val created:Long) {
    fun archive()=state.snapshot().copy(created=created).checked()

    fun write(file:File) {
        // Rebuild from one immutable revision, including the bundled book on first launch.
        SQLiteDatabase.openOrCreateDatabase(file,null).use { db ->
            db.transaction {
                version=2
                execSQL(DATA_SCHEMA)
                execSQL(SET_SCHEMA)
                indexSets(state.history)
                val digest=CopyDigest()
                fun put(k:String,v:String)=execSQL("INSERT INTO data VALUES (?,?)",arrayOf(k,digest.field(v)))
                put("book",codec.encodeToString(state.book))
                put("local",codec.encodeToString(state.local))
                put("logs",codec.encodeToString(state.logs))
                previous?.let { put("before-import",it) }
                put("exported-at",created.toString())
                put("sha256",digest.finish())
            }
        }
        require(file.length() in 1..MAX_DB)
    }
}

private inline fun <T> Context.temporaryDatabase(block:(File)->T):T {
    val file=File.createTempFile("gym-", ".db",cacheDir)
    try { return block(file) } finally { SQLiteDatabase.deleteDatabase(file) }
}

private fun Context.readDatabase(input:InputStream)=temporaryDatabase { file ->
    file.outputStream().use { output ->
        val buf=ByteArray(65536)
        var total=0L
        while(true) {
            val size=input.read(buf)
            if(size<0) break
            total+=size
            require(total<=MAX_DB)
            output.write(buf,0,size)
        }
    }
    SQLiteDatabase.openDatabase(file.path,null,SQLiteDatabase.OPEN_READONLY).use { db ->
        require(db.version in 1..2)
        db.rawQuery("SELECT sql FROM sqlite_master WHERE name NOT IN ('sqlite_autoindex_data_1','android_metadata')",null).use {
            val expected=if(db.version==2) setOf(DATA_SCHEMA,SET_SCHEMA) else setOf(DATA_SCHEMA)
            require(it.count==expected.size)
            while(it.moveToNext()) require(it.getString(0) in expected)
        }
        db.rawQuery("PRAGMA quick_check(1)",null).use { require(it.moveToFirst() && it.getString(0)=="ok") }
        val digest=CopyDigest()
        fun value(k:String)=digest.field(requireNotNull(db.readValue(k)))
        val state=State(codec.decodeFromString<Book>(value("book")),codec.decodeFromString<Local>(value("local")),
            codec.decodeFromString<Map<Long,SessionLog>>(value("logs")))
        if(db.version==2) db.verifySets(state.history)
        val previous=db.readValue("before-import")?.let { digest.field(it) }
        val created=value("exported-at").toLong()
        require(created>0 && digest.finish()==db.readValue("sha256"))
        db.rawQuery("SELECT count(*) FROM data",null).use { require(it.moveToFirst() && it.getInt(0)==(if(previous==null) 5 else 6)) }
        DatabaseCopy(state,previous,created)
    }
}

internal fun Context.saveDatabase(uri:Uri,store:Store)=temporaryDatabase { file ->
    val copy=store.databaseCopy()
    copy.archive()
    copy.write(file)
    requireNotNull(contentResolver.openOutputStream(uri,"wt")).use { output ->
        file.inputStream().use { it.copyTo(output) }
    }
    requireNotNull(contentResolver.openInputStream(uri)).use { require(readDatabase(it)==copy) }
}

internal fun Context.openBackup(input:InputStream):Archive {
    val stream=input.buffered()
    stream.mark(16)
    val sqlite="SQLite format 3\u0000".all { stream.read()==it.code }
    stream.reset()
    return if(sqlite) readDatabase(stream).archive() else readBackup(stream)
}
