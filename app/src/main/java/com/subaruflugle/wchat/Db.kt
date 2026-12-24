package com.subaruflugle.wchat

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File

data class ChatRow(
    val jid: String,
    val name: String,
    val lastTs: Long,
    val lastText: String,
    val unread: Int
)

data class MsgRow(
    val id: String,
    val chat: String,
    val sender: String,
    val fromMe: Boolean,
    val ts: Long,
    val kind: String,
    val text: String,
    val mediaPath: String,
    val status: String = ""
)

class Db(context: Context) : SQLiteOpenHelper(context.applicationContext, "wchat.db", null, 2) {

    @Volatile
    var lastError: String = ""

    private val dbPath: String = context.getDatabasePath("wchat.db").absolutePath

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE chats(jid TEXT PRIMARY KEY, name TEXT NOT NULL DEFAULT '', " +
                "last_ts INTEGER NOT NULL DEFAULT 0, last_text TEXT NOT NULL DEFAULT '', " +
                "unread INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL(
            "CREATE TABLE messages(id TEXT PRIMARY KEY, chat TEXT NOT NULL, " +
                "sender TEXT NOT NULL DEFAULT '', from_me INTEGER NOT NULL DEFAULT 0, " +
                "ts INTEGER NOT NULL DEFAULT 0, kind TEXT NOT NULL DEFAULT 'text', " +
                "text TEXT NOT NULL DEFAULT '', media_path TEXT NOT NULL DEFAULT '', " +
                "status TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL("CREATE INDEX idx_msg_chat ON messages(chat, ts)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 2 added the delivery status column. A database created before
        // it has no such column, and every message read or write would throw.
        if (oldVersion < 2 && !hasColumn(db, "messages", "status")) {
            try {
                db.execSQL("ALTER TABLE messages ADD COLUMN status TEXT NOT NULL DEFAULT ''")
            } catch (t: Throwable) {
                lastError = t.message ?: "migrate"
            }
        }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean {
        var found = false
        try {
            val c = db.rawQuery("PRAGMA table_info($table)", null)
            while (c.moveToNext()) {
                if (c.getString(1) == column) {
                    found = true
                    break
                }
            }
            c.close()
        } catch (t: Throwable) {
        }
        return found
    }

    @Synchronized
    fun touchChat(jid: String, name: String?, ts: Long, lastText: String?, unreadInc: Int) {
        if (jid.isEmpty()) return
        val db = writableDatabase
        val cv = ContentValues()
        cv.put("jid", jid)
        if (!name.isNullOrEmpty()) cv.put("name", name)
        if (ts > 0) cv.put("last_ts", ts)
        if (lastText != null) cv.put("last_text", lastText)
        db.insertWithOnConflict("chats", null, cv, SQLiteDatabase.CONFLICT_IGNORE)
        if (!name.isNullOrEmpty()) {
            db.execSQL("UPDATE chats SET name=? WHERE jid=? AND name=''", arrayOf(name, jid))
        }
        if (ts > 0) {
            db.execSQL("UPDATE chats SET last_ts=? WHERE jid=? AND last_ts<?", arrayOf(ts, jid, ts))
            if (lastText != null) {
                db.execSQL("UPDATE chats SET last_text=? WHERE jid=?", arrayOf(lastText, jid))
            }
        }
        if (unreadInc > 0) {
            db.execSQL("UPDATE chats SET unread=unread+? WHERE jid=?", arrayOf(unreadInc, jid))
        }
    }

    @Synchronized
    fun insertMessage(m: MsgRow): Boolean {
        try {
            writeMessage(m)
            return true
        } catch (t: Throwable) {
            lastError = t.message ?: "insert"
            if (hasColumn(readableDatabase, "messages", "status") == false) {
                try {
                    writableDatabase.execSQL(
                        "ALTER TABLE messages ADD COLUMN status TEXT NOT NULL DEFAULT ''"
                    )
                    writeMessage(m)
                    return true
                } catch (t2: Throwable) {
                    lastError = t2.message ?: "insert"
                }
            }
            return false
        }
    }

    @Synchronized
    private fun writeMessage(m: MsgRow) {
        val cv = ContentValues()
        cv.put("id", m.id)
        cv.put("chat", m.chat)
        cv.put("sender", m.sender)
        cv.put("from_me", if (m.fromMe) 1 else 0)
        cv.put("ts", m.ts)
        cv.put("kind", m.kind)
        cv.put("text", m.text)
        cv.put("media_path", m.mediaPath)
        cv.put("status", m.status)
        writableDatabase.insertWithOnConflict("messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    @Synchronized
    fun chats(): List<ChatRow> {
        try {
            return readChats()
        } catch (t: Throwable) {
            lastError = t.message ?: "chats"
            return emptyList()
        }
    }

    @Synchronized
    private fun readChats(): List<ChatRow> {
        val out = ArrayList<ChatRow>()
        val c = readableDatabase.rawQuery(
            "SELECT jid, name, last_ts, last_text, unread FROM chats ORDER BY last_ts DESC",
            null
        )
        while (c.moveToNext()) {
            out.add(
                ChatRow(
                    jid = c.getString(0),
                    name = c.getString(1),
                    lastTs = c.getLong(2),
                    lastText = c.getString(3),
                    unread = c.getInt(4)
                )
            )
        }
        c.close()
        return out
    }

    @Synchronized
    fun messages(chat: String, limit: Int = 400): List<MsgRow> {
        try {
            return readMessages(chat, limit)
        } catch (t: Throwable) {
            lastError = t.message ?: "messages"
            return emptyList()
        }
    }

    @Synchronized
    private fun readMessages(chat: String, limit: Int = 400): List<MsgRow> {
        val out = ArrayList<MsgRow>()
        val c = readableDatabase.rawQuery(
            "SELECT id, chat, sender, from_me, ts, kind, text, media_path, status FROM messages " +
                "WHERE chat=? ORDER BY ts ASC LIMIT ?",
            arrayOf(chat, limit.toString())
        )
        while (c.moveToNext()) {
            out.add(
                MsgRow(
                    id = c.getString(0),
                    chat = c.getString(1),
                    sender = c.getString(2),
                    fromMe = c.getInt(3) == 1,
                    ts = c.getLong(4),
                    kind = c.getString(5),
                    text = c.getString(6),
                    mediaPath = c.getString(7),
                    status = c.getString(8)
                )
            )
        }
        c.close()
        return out
    }

    @Synchronized
    fun mediaFor(chat: String, limit: Int = 24): List<MsgRow> {
        try {
            return readMedia(chat, limit)
        } catch (t: Throwable) {
            lastError = t.message ?: "media"
            return emptyList()
        }
    }

    @Synchronized
    private fun readMedia(chat: String, limit: Int = 24): List<MsgRow> {
        val out = ArrayList<MsgRow>()
        val c = readableDatabase.rawQuery(
            "SELECT id, chat, sender, from_me, ts, kind, text, media_path, status FROM messages " +
                "WHERE chat=? AND media_path!='' AND (kind='image' OR kind='video' OR kind='sticker') " +
                "ORDER BY ts DESC LIMIT ?",
            arrayOf(chat, limit.toString())
        )
        while (c.moveToNext()) {
            out.add(
                MsgRow(
                    id = c.getString(0),
                    chat = c.getString(1),
                    sender = c.getString(2),
                    fromMe = c.getInt(3) == 1,
                    ts = c.getLong(4),
                    kind = c.getString(5),
                    text = c.getString(6),
                    mediaPath = c.getString(7),
                    status = c.getString(8)
                )
            )
        }
        c.close()
        return out
    }

    /** The whole database file, for the encrypted backup. */
    @Synchronized
    fun snapshotBytes(): ByteArray {
        writableDatabase
        val f = File(dbPath)
        return f.readBytes()
    }

    /** Replaces the database with a restored copy; it reopens on next use. */
    @Synchronized
    fun restoreBytes(bytes: ByteArray) {
        close()
        val f = File(dbPath)
        File(dbPath + "-journal").delete()
        File(dbPath + "-wal").delete()
        File(dbPath + "-shm").delete()
        f.writeBytes(bytes)
    }

    @Synchronized
    fun mediaPaths(): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        try {
            val c = readableDatabase.rawQuery(
                "SELECT id, media_path FROM messages WHERE media_path!=''",
                null
            )
            while (c.moveToNext()) {
                out.add(Pair(c.getString(0), c.getString(1)))
            }
            c.close()
        } catch (t: Throwable) {
            lastError = t.message ?: "media paths"
        }
        return out
    }

    @Synchronized
    fun repointMedia(id: String, path: String) {
        try {
            writableDatabase.execSQL(
                "UPDATE messages SET media_path=? WHERE id=?",
                arrayOf(path, id)
            )
        } catch (t: Throwable) {
            lastError = t.message ?: "repoint"
        }
    }

    @Synchronized
    fun updateStatus(ids: List<String>, status: String) {
        if (ids.isEmpty()) return
        val db = writableDatabase
        for (id in ids) {
            db.execSQL(
                "UPDATE messages SET status=? WHERE id=? AND (status='' OR status='sent' OR (status='delivered' AND ?='read'))",
                arrayOf(status, id, status)
            )
        }
    }

    @Synchronized
    fun clearUnread(chat: String) {
        writableDatabase.execSQL("UPDATE chats SET unread=0 WHERE jid=?", arrayOf(chat))
    }

    @Synchronized
    fun reset() {
        writableDatabase.execSQL("DELETE FROM messages")
        writableDatabase.execSQL("DELETE FROM chats")
    }
}
