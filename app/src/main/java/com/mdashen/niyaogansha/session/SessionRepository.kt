package com.mdashen.niyaogansha.session

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.time.ZoneId

/** Settings stay in DataStore. Session snapshot and its journal row commit in one SQLite transaction. */
class SessionRepository(context: Context) : SQLiteOpenHelper(context, "sessions.db", null, 1) {
    init { setWriteAheadLoggingEnabled(true) }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE sessions (seq INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE, payload TEXT NOT NULL)")
        db.execSQL("CREATE TABLE runtime (slot INTEGER PRIMARY KEY CHECK(slot=1), payload TEXT NOT NULL)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    data class Runtime(val state: SessionState, val activeId: String?, val checkpointAt: Long, val pid: Int, val boot: Int)
    fun loadRuntime(): Runtime? = readableDatabase.rawQuery("SELECT payload FROM runtime WHERE slot=1", null).use {
        if (!it.moveToFirst()) null else JSONObject(it.getString(0)).let { j ->
            Runtime(readState(j.getJSONObject("state")), j.nullString("activeId"), j.getLong("at"), j.getInt("pid"), j.getInt("boot"))
        }
    }
    fun read(id: String): SessionRecord? = readableDatabase.rawQuery("SELECT payload FROM sessions WHERE id=?", arrayOf(id)).use {
        if (it.moveToFirst()) readRecord(JSONObject(it.getString(0))) else null
    }
    fun recent(limit: Int): List<SessionRecord> = readableDatabase.rawQuery("SELECT payload FROM sessions ORDER BY seq DESC LIMIT ?", arrayOf(limit.toString())).use {
        buildList { while(it.moveToNext()) add(readRecord(JSONObject(it.getString(0)))) }
    }
    internal fun summarize(period: HistoryPeriod, excludeBlank: Boolean, zone: ZoneId): List<HistoryBucket> =
        readableDatabase.rawQuery("SELECT payload FROM sessions", null).use { cursor ->
            val completed = sequence {
                while (cursor.moveToNext()) {
                    val row = JSONObject(cursor.getString(0))
                    if (row.getString("status") != RecordStatus.ENDED.name) continue
                    yield(HistorySummaryEntry(
                        row.nullLong("started") ?: row.getLong("created"),
                        row.nullString("purpose"), row.getLong("used"), row.getBoolean("estimated")
                    ))
                }
            }
            summarizeHistory(completed, period, excludeBlank, zone)
        }
    fun count(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM sessions", null).use { it.moveToFirst(); it.getInt(0) }
    fun maxSequence(): Long = readableDatabase.rawQuery("SELECT COALESCE(MAX(seq),0) FROM sessions", null).use { it.moveToFirst(); it.getLong(0) }
    fun save(runtime: Runtime, record: SessionRecord?) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (record != null) db.execSQL("INSERT OR REPLACE INTO sessions(seq,id,payload) VALUES(?,?,?)",
                arrayOf<Any>(record.sequence, record.id, recordJson(record).toString()))
            val runtimeJson = JSONObject().apply {
                put("state", stateJson(runtime.state)); put("activeId", runtime.activeId ?: JSONObject.NULL)
                put("at", runtime.checkpointAt); put("pid", runtime.pid); put("boot", runtime.boot)
            }
            db.execSQL("INSERT OR REPLACE INTO runtime(slot,payload) VALUES(1,?)", arrayOf(runtimeJson.toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    private fun stateJson(s: SessionState) = JSONObject().apply {
        put("purpose",s.purpose); put("phase",s.phase.name); put("remaining",s.remainingMs); put("total",s.totalMs)
        put("extensions",s.extensions); put("id",s.id); put("used",s.usedMs)
    }
    private fun readState(j: JSONObject) = SessionState(j.getString("purpose"), Phase.valueOf(j.getString("phase")),
        j.getLong("remaining"), 0, j.getLong("total"), j.getInt("extensions"), j.getString("id"), j.getLong("used"), -1)
    private fun recordJson(r: SessionRecord) = JSONObject().apply {
        put("id",r.id); put("sequence",r.sequence); put("source",r.source); put("created",r.createdAt)
        put("purpose",r.purpose ?: JSONObject.NULL); put("started",r.startedAt ?: JSONObject.NULL); put("ended",r.endedAt ?: JSONObject.NULL)
        put("initial",r.initialMs); put("budget",r.budgetMs); put("used",r.usedMs); put("remaining",r.remainingMs)
        put("extensions",r.extensions); put("status",r.status.name); put("reason",r.endReason?.name ?: JSONObject.NULL)
        put("checkpoint",r.checkpointAt); put("inputWait",r.inputWaitMs); put("estimated",r.estimated)
        put("events",JSONArray().apply { r.events.forEach { e -> put(JSONObject().apply { put("at",e.at); put("title",e.title); put("detail",e.detail) }) } })
    }
    private fun readRecord(j: JSONObject): SessionRecord = SessionRecord(
        id=j.getString("id"), sequence=j.getLong("sequence"), source=j.getString("source"), createdAt=j.getLong("created"),
        purpose=j.nullString("purpose"), startedAt=j.nullLong("started"), endedAt=j.nullLong("ended"),
        initialMs=j.getLong("initial"), budgetMs=j.getLong("budget"), usedMs=j.getLong("used"), remainingMs=j.getLong("remaining"),
        extensions=j.getInt("extensions"), status=RecordStatus.valueOf(j.getString("status")), endReason=j.nullString("reason")?.let(EndReason::valueOf),
        checkpointAt=j.getLong("checkpoint"), inputWaitMs=j.getLong("inputWait"), estimated=j.getBoolean("estimated"),
        events=j.getJSONArray("events").let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { SessionEvent(it.getLong("at"),it.getString("title"),it.getString("detail")) } } }
    )
    private fun JSONObject.nullString(key: String): String? = if (isNull(key)) null else getString(key)
    private fun JSONObject.nullLong(key: String): Long? = if (isNull(key)) null else getLong(key)
}
