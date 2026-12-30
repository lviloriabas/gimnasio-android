package pa.gimnasio

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement

// Derived from the same entries used by History. A source row is part of the key
// because older spreadsheets can contain several blocks with the same timestamp.
internal const val SET_SCHEMA="CREATE TABLE progress_sets ("+
    "exercise TEXT NOT NULL, start_ms INTEGER NOT NULL, source_row INTEGER NOT NULL, "+
    "set_no INTEGER NOT NULL, kg REAL, reps REAL NOT NULL, kind TEXT NOT NULL, "+
    "saved_ms INTEGER NOT NULL, opened_ms INTEGER NOT NULL, "+
    "PRIMARY KEY (exercise,start_ms,source_row,set_no)) WITHOUT ROWID"

private fun SQLiteStatement.addSet(row:Entry,source:Int,number:Int,lift:Lift) {
    bindString(1,row.name)
    bindLong(2,row.start)
    bindLong(3,source.toLong())
    bindLong(4,number.toLong())
    if(lift.missingKg) bindNull(5) else bindDouble(5,lift.kg)
    bindDouble(6,lift.reps)
    bindString(7,lift.type)
    bindLong(8,lift.at)
    bindLong(9,lift.openedAt)
    execute()
}

// Called inside the same transaction as the source data. The usual offline finish
// only appends the newly completed exercises.
internal fun SQLiteDatabase.indexSets(rows:List<Entry>,old:List<Entry>?=null) {
    // A corrected set usually touches just one source row. A date change may
    // reorder the intervening rows. Leave both unchanged ends of the index alone.
    val common=minOf(rows.size,old?.size ?: 0)
    var first=0
    while(first<common && rows[first]==old?.get(first)) first++
    var end=rows.size
    if(old!=null && old.size==rows.size) {
        while(end>first && rows[end-1]==old[end-1]) end--
    }
    if(old==null) delete("progress_sets",null,null)
    else if(first<old.size && (end>first || old.size>rows.size)) {
        delete("progress_sets","source_row>=? AND source_row<?",
            arrayOf(first.toString(),(if(old.size==rows.size) end else old.size).toString()))
    }
    if(first==end) return
    compileStatement("INSERT INTO progress_sets VALUES(?,?,?,?,?,?,?,?,?)").use { insert ->
        for(i in first until end) {
            val row=rows[i]
            val numbers=row.slotNumbers()
            row.sets.forEachIndexed { j,lift -> insert.addSet(row,i,numbers[j],lift) }
        }
    }
}

internal fun SQLiteDatabase.readSets(exercise:String):List<ProgressSession> {
    val sessions=linkedMapOf<Long,MutableList<IndexedLift>>()
    rawQuery("SELECT start_ms,source_row,set_no,kg,reps,kind,saved_ms,opened_ms FROM progress_sets "+
        "WHERE exercise=? ORDER BY start_ms,source_row,set_no",arrayOf(exercise)).use { cursor ->
        while(cursor.moveToNext()) {
            val lift=Lift(if(cursor.isNull(3)) 0.0 else cursor.getDouble(3),cursor.getDouble(4),
                cursor.getLong(6),cursor.getString(5),cursor.isNull(3),cursor.getLong(7))
            sessions.getOrPut(cursor.getLong(0)) { mutableListOf() }
                .add(IndexedLift(cursor.getInt(1),cursor.getInt(2),lift))
        }
    }
    return sessions.map { ProgressSession(it.key,it.value) }
}

// The export is self-contained. Validate even the derived rows before allowing import.
internal fun SQLiteDatabase.verifySets(rows:List<Entry>) {
    require(android.database.DatabaseUtils.longForQuery(this,"SELECT count(*) FROM progress_sets",null)==rows.sumOf { it.sets.size.toLong() })
    val grouped=rows.withIndex().groupBy { it.value.name }
    grouped.forEach { (exercise,group) ->
        val expected=group.sortedBy { it.value.start }.flatMap { (i,row) ->
            val numbers=row.slotNumbers()
            row.sets.mapIndexed { j,lift -> IndexedLift(i,numbers[j],lift) }
        }
        val actual=readSets(exercise)
        require(actual.all { session -> session.sets.all { rows[it.source].start==session.start } })
        require(actual.flatMap { it.sets }==expected)
    }
}
