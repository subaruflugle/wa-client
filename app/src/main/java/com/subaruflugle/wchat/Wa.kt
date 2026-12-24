package com.subaruflugle.wchat

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONObject
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Thin wrapper around the Go bridge. Everything that talks to the engine goes
 * through here so the rest of the app only deals with JSON events.
 */
object Wa {
    interface Listener {
        fun onWaEvent(ev: JSONObject)
    }

    private val listeners = CopyOnWriteArrayList<Listener>()
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var client: Any? = null

    @Volatile
    var db: Db? = null
        private set

    @Volatile
    var selfJid: String = ""
        private set

    @Volatile
    var connected: Boolean = false
        private set

    @Volatile
    var paired: Boolean = false
        private set

    @Volatile
    var lastError: String = ""
        private set

    /** Chat currently on screen; new messages there are not notified. */
    @Volatile
    var openChat: String = ""

    fun addListener(l: Listener) {
        listeners.addIfAbsent(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    @Synchronized
    fun ensure(ctx: Context): Any? {
        client?.let { return it }
        val dir = File(ctx.filesDir, "wa")
        if (!dir.exists()) dir.mkdirs()
        val created = Bridge.newClient(dir.absolutePath)
        if (created == null) {
            lastError = "err: bridge unavailable"
            return null
        }
        val err = Bridge.call("Start", "start") as? String ?: ""
        if (err.startsWith("err:")) {
            lastError = err
            return null
        }
        client = created
        if (db == null) {
            db = Db(ctx)
            val store = db
            io.execute {
                try {
                    Media.migrate(ctx, store)
                } catch (t: Throwable) {
                }
            }
        }
        selfJid = Bridge.call("SelfJID", "selfJID", "selfJid") as? String ?: ""
        paired = selfJid.isNotEmpty()
        return created
    }

    /** Blocking poll for the next engine event. */
    fun pollEvent(timeoutMs: Int): String =
        Bridge.call(Bridge.names("PollEvent", "pollEvent"), timeoutMs) as? String ?: ""

    fun startService(ctx: Context) {
        val i = Intent(ctx, WaService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ctx.startForegroundService(i)
        } else {
            ctx.startService(i)
        }
    }

    fun pairQR() {
        io.execute { Bridge.call("PairQR", "pairQR") }
    }

    fun pairPhone(number: String) {
        io.execute { Bridge.call(Bridge.names("PairPhone", "pairPhone"), number) }
    }

    fun sendText(chat: String, text: String, onDone: (String) -> Unit) {
        io.execute {
            val res = Bridge.call(Bridge.names("SendText", "sendText"), chat, text) as? String ?: "err: not started"
            if (!res.startsWith("err:")) {
                storeOutgoing(chat, res, "text", text, "")
            }
            main.post { onDone(res) }
        }
    }

    fun sendImage(chat: String, path: String, caption: String, onDone: (String) -> Unit) {
        io.execute {
            val res = Bridge.call(Bridge.names("SendImage", "sendImage"), chat, path, caption) as? String ?: "err: not started"
            if (!res.startsWith("err:")) {
                storeOutgoing(chat, res, "image", caption, path)
            }
            main.post { onDone(res) }
        }
    }

    fun sendAudio(chat: String, path: String, ptt: Boolean, seconds: Int, onDone: (String) -> Unit) {
        io.execute {
            val res = Bridge.call(Bridge.names("SendAudio", "sendAudio"), chat, path, ptt, seconds) as? String ?: "err: not started"
            if (!res.startsWith("err:")) {
                storeOutgoing(chat, res, if (ptt) "voice" else "audio", "", path)
            }
            main.post { onDone(res) }
        }
    }

    fun contacts(onDone: (List<Pair<String, String>>) -> Unit) {
        io.execute {
            val raw = Bridge.call("Contacts", "contacts") as? String ?: "[]"
            val out = ArrayList<Pair<String, String>>()
            try {
                val arr = org.json.JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val jid = o.optString("jid")
                    val name = o.optString("name")
                    if (jid.isNotEmpty()) out.add(Pair(jid, name.ifEmpty { jid.substringBefore("@") }))
                }
            } catch (t: Throwable) {
                // keep what we have
            }
            main.post { onDone(out) }
        }
    }

    fun contactName(jid: String, onDone: (String) -> Unit) {
        io.execute {
            val method = if (jid.endsWith("@g.us")) {
                Bridge.names("GroupName", "groupName")
            } else {
                Bridge.names("ContactName", "contactName")
            }
            val res = Bridge.call(method, jid) as? String ?: ""
            main.post { onDone(res) }
        }
    }

    fun subscribePresence(jid: String) {
        io.execute { Bridge.call(Bridge.names("SubscribePresence", "subscribePresence"), jid) }
    }

    fun profilePic(jid: String, onDone: (String) -> Unit) {
        io.execute {
            val res = Bridge.call(Bridge.names("ProfilePic", "profilePic"), jid) as? String ?: ""
            main.post { onDone(res) }
        }
    }

    fun userInfo(jid: String, onDone: (JSONObject?) -> Unit) {
        io.execute {
            val raw = Bridge.call(Bridge.names("UserInfo", "userInfo"), jid) as? String ?: ""
            val obj = try {
                if (raw.startsWith("{")) JSONObject(raw) else null
            } catch (t: Throwable) {
                null
            }
            main.post { onDone(obj) }
        }
    }

    fun selfInfo(onDone: (JSONObject?) -> Unit) {
        io.execute {
            val raw = Bridge.call("SelfInfo", "selfInfo") as? String ?: ""
            val obj = try {
                if (raw.startsWith("{")) JSONObject(raw) else null
            } catch (t: Throwable) {
                null
            }
            main.post { onDone(obj) }
        }
    }

    fun markRead(chat: String, id: String) {
        io.execute { Bridge.call(Bridge.names("MarkRead", "markRead"), chat, id) }
    }

    fun logout(onDone: (String) -> Unit) {
        io.execute {
            val res = Bridge.call("Logout", "logout") as? String ?: "err: not started"
            if (!res.startsWith("err:")) {
                paired = false
                connected = false
                selfJid = ""
                // The link goes, the history stays: the confirm text only
                // promises to remove the link.
            }
            main.post { onDone(res) }
        }
    }

    private fun storeOutgoing(chat: String, id: String, kind: String, text: String, media: String) {
        val now = System.currentTimeMillis()
        try {
            db?.insertMessage(MsgRow(id, chat, "", true, now, kind, text, media, "sent"))
            db?.touchChat(chat, null, now, previewFor(kind, text), 0)
        } catch (t: Throwable) {
            lastError = "err: store: " + (t.message ?: "unknown")
        }
        val ev = JSONObject()
        ev.put("type", "message")
        ev.put("chat", chat)
        ev.put("id", id)
        ev.put("from_me", true)
        ev.put("ts", now)
        ev.put("kind", kind)
        ev.put("text", text)
        ev.put("media_path", media)
        dispatch(ev)
    }

    private fun previewFor(kind: String, text: String): String = when (kind) {
        "image" -> "📷 صورة"
        "voice", "audio" -> "🎤 رسالة صوتية"
        "video" -> "🎬 فيديو"
        "sticker" -> "🎨 ستيكر"
        else -> text
    }

    /** Called by the service loop for every event the engine emits. */
    fun handle(raw: String, ctx: Context) {
        val ev = try {
            JSONObject(raw)
        } catch (t: Throwable) {
            return
        }
        when (ev.optString("type")) {
            "connected" -> {
                connected = true
                val s = ev.optString("self")
                if (s.isNotEmpty()) {
                    selfJid = s
                    paired = true
                }
            }
            "disconnected" -> connected = false
            "paired", "pair_success" -> {
                paired = true
                val s = ev.optString("self")
                if (s.isNotEmpty()) selfJid = s
                if (selfJid.isEmpty()) selfJid = Bridge.call("SelfJID", "selfJID", "selfJid") as? String ?: ""
            }
            "logged_out" -> {
                // Keep what is already stored: being logged out of the device
                // is not a reason to throw his chats away.
                paired = false
                connected = false
                selfJid = ""
            }
            "chat" -> db?.touchChat(
                ev.optString("jid"),
                ev.optString("name"),
                ev.optLong("ts"),
                null,
                ev.optInt("unread")
            )
            "message" -> storeIncoming(ev, ctx)
            "receipt" -> {
                val ids = ArrayList<String>()
                val arr = ev.optJSONArray("ids")
                if (arr != null) {
                    for (i in 0 until arr.length()) ids.add(arr.optString(i))
                }
                val status = when (ev.optString("receipt")) {
                    "read", "played" -> "read"
                    "delivered" -> "delivered"
                    else -> ""
                }
                if (status.isNotEmpty()) db?.updateStatus(ids, status)
            }
        }
        dispatch(ev)
    }

    private fun storeIncoming(ev: JSONObject, ctx: Context) {
        val chat = ev.optString("chat")
        if (chat.isEmpty()) return
        val fromMe = ev.optBoolean("from_me")
        val kind = ev.optString("kind", "text")
        val text = ev.optString("text")
        val media = ev.optString("media_path")
        val ts = ev.optLong("ts")
        val id = ev.optString("id")
        val sender = ev.optString("sender")
        if (id.isEmpty()) return
        val preview = previewFor(kind, text)
        val name = if (ev.optBoolean("group")) "" else ev.optString("push_name")
        try {
            db?.insertMessage(MsgRow(id, chat, sender, fromMe, ts, kind, text, media, if (fromMe) "sent" else "read"))
            db?.touchChat(chat, name, ts, preview, if (fromMe) 0 else 1)
        } catch (t: Throwable) {
            lastError = "err: store: " + (t.message ?: "unknown")
        }
        if (!fromMe && chat != openChat) {
            notifyMessage(ctx, chat, name, preview)
        }
    }

    private fun dispatch(ev: JSONObject) {
        main.post {
            for (l in listeners) {
                try {
                    l.onWaEvent(ev)
                } catch (t: Throwable) {
                    // a listener must never break the loop
                }
            }
        }
    }

    private fun notifyMessage(ctx: Context, chat: String, name: String, preview: String) {
        val title = if (name.isNotEmpty()) name else chat.substringBefore("@")
        val open = Intent(ctx, ChatActivity::class.java)
        open.putExtra("jid", chat)
        open.putExtra("name", title)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0)
        val pi = PendingIntent.getActivity(ctx, chat.hashCode(), open, flags)
        val n = NotificationCompat.Builder(ctx, App.CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_chat)
            .setContentTitle(title)
            .setContentText(preview)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            NotificationManagerCompat.from(ctx).notify(chat.hashCode(), n)
        } catch (t: SecurityException) {
            // notification permission not granted yet
        }
    }
}
