package com.subaruflugle.wchat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ChatActivity : AppCompatActivity(), Wa.Listener {

    private lateinit var jid: String
    private lateinit var adapter: MessageAdapter
    private lateinit var list: RecyclerView
    private lateinit var input: EditText
    private lateinit var voiceBtn: ImageButton
    private lateinit var sendBtn: ImageButton
    private lateinit var stateView: TextView
    private lateinit var nameView: TextView
    private lateinit var errorView: TextView

    private var recorder: VoiceRec? = null
    private var recording = false
    private var lastMarked = ""

    private val pickImage = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) sendPickedImage(uri)
    }

    private val micPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) {
                toggleRecording()
            } else {
                toast(getString(R.string.perm_mic))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_chat)

        jid = intent.getStringExtra("jid") ?: ""
        val title = intent.getStringExtra("name") ?: jid.substringBefore("@")
        if (jid.isEmpty()) {
            finish()
            return
        }

        val nameView = findViewById<TextView>(R.id.chat_name)
        this.nameView = nameView
        nameView.text = title
        findViewById<TextView>(R.id.chat_avatar).text =
            title.take(1).uppercase(Locale.getDefault())
        stateView = findViewById(R.id.chat_state)
        errorView = findViewById(R.id.chat_error)

        list = findViewById(R.id.msg_list)
        input = findViewById(R.id.msg_input)
        voiceBtn = findViewById(R.id.btn_voice)
        sendBtn = findViewById(R.id.btn_send)

        adapter = MessageAdapter()
        list.layoutManager = LinearLayoutManager(this).apply { stackFromEnd = true }
        list.adapter = adapter

        findViewById<View>(R.id.chat_back).setOnClickListener { finish() }
        sendBtn.setOnClickListener { sendText() }
        findViewById<View>(R.id.btn_image).setOnClickListener { pickImage.launch("image/*") }
        findViewById<View>(R.id.btn_camera).setOnClickListener { toast(getString(R.string.coming_soon)) }
        findViewById<View>(R.id.btn_emoji).setOnClickListener { toast(getString(R.string.coming_soon)) }
        findViewById<View>(R.id.btn_call).setOnClickListener { toast(getString(R.string.coming_soon)) }
        findViewById<View>(R.id.btn_video).setOnClickListener { toast(getString(R.string.coming_soon)) }
        findViewById<View>(R.id.btn_chat_menu).setOnClickListener { toast(getString(R.string.coming_soon)) }

        voiceBtn.setOnClickListener {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
                toggleRecording()
            } else {
                micPermission.launch(Manifest.permission.RECORD_AUDIO)
            }
        }

        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val hasText = !s.isNullOrBlank()
                sendBtn.visibility = if (hasText) View.VISIBLE else View.GONE
                voiceBtn.visibility = if (hasText) View.GONE else View.VISIBLE
            }
        })

        Wa.ensure(this)
        load()
    }

    override fun onResume() {
        super.onResume()
        Wa.openChat = jid
        Wa.addListener(this)
        load()
        markLastRead()
        stateView.text = if (Wa.connected) "متصل" else "غير متصل"
        Wa.subscribePresence(jid)
        Wa.contactName(jid) { name ->
            if (name.isNotEmpty()) {
                nameView.text = name
                findViewById<TextView>(R.id.chat_avatar).text =
                    name.take(1).uppercase(Locale.getDefault())
            }
        }
    }

    override fun onPause() {
        if (Wa.openChat == jid) Wa.openChat = ""
        Wa.removeListener(this)
        super.onPause()
    }

    override fun onDestroy() {
        errorView.removeCallbacks(hideError)
        recorder?.cancel()
        super.onDestroy()
    }

    override fun onWaEvent(ev: JSONObject) {
        if (ev.optString("type") == "presence") {
            if (ev.optString("jid") != jid) return
            val online = ev.optBoolean("online")
            val last = ev.optLong("last_seen")
            runOnUiThread {
                stateView.text = when {
                    online -> "متصل الآن"
                    last > 0 -> "آخر ظهور " +
                        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(last))
                    else -> "آخر ظهور غير متاح"
                }
            }
            return
        }
        if (ev.optString("chat") != jid) return
        runOnUiThread {
            load()
            if (!ev.optBoolean("from_me")) markLastRead()
        }
    }

    private fun load() {
        val rows = try {
            Wa.db?.messages(jid) ?: emptyList()
        } catch (t: Throwable) {
            showError(t.message ?: getString(R.string.err_generic))
            emptyList()
        }
        adapter.submit(rows)
        if (rows.isNotEmpty()) list.scrollToPosition(rows.size - 1)
        val storeError = Wa.db?.lastError ?: ""
        if (rows.isEmpty() && storeError.isNotEmpty()) showError(storeError)
    }

    /** A failure shows up in the chat instead of taking the app down. */
    private fun showError(text: String) {
        errorView.text = text
        errorView.visibility = View.VISIBLE
        errorView.removeCallbacks(hideError)
        errorView.postDelayed(hideError, 8000)
    }

    private val hideError = Runnable { errorView.visibility = View.GONE }

    private fun clearError() {
        errorView.removeCallbacks(hideError)
        errorView.visibility = View.GONE
    }

    private fun markLastRead() {
        val rows = Wa.db?.messages(jid) ?: return
        for (i in rows.indices.reversed()) {
            val m = rows[i]
            if (!m.fromMe && m.id != lastMarked) {
                lastMarked = m.id
                Wa.markRead(jid, m.id)
                Wa.db?.clearUnread(jid)
                return
            }
        }
    }

    private fun sendText() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.setText("")
        clearError()
        Wa.sendText(jid, text) { res ->
            if (res.startsWith("err:")) {
                input.setText(text)
                input.setSelection(text.length)
                showError(getString(R.string.chat_send_failed) + ": " + res.removePrefix("err: "))
            }
        }
    }

    private fun sendPickedImage(uri: Uri) {
        Thread {
            val file = copyToMedia(uri)
            runOnUiThread {
                if (file == null) {
                    toast(getString(R.string.err_generic))
                } else {
                    Wa.sendImage(jid, file.absolutePath, "") { res ->
                        if (res.startsWith("err:")) {
                            showError(getString(R.string.chat_send_failed) + ": " + res.removePrefix("err: "))
                        }
                    }
                }
            }
        }.start()
    }

    private fun copyToMedia(uri: Uri): File? {
        return try {
            val mime = contentResolver.getType(uri) ?: "image/jpeg"
            val ext = if (mime.contains("png")) ".png" else ".jpg"
            val f = File(Media.dir(this), "img_" + System.currentTimeMillis() + ext)
            contentResolver.openInputStream(uri)?.use { inputStream ->
                f.outputStream().use { out -> inputStream.copyTo(out) }
            }
            f
        } catch (t: Throwable) {
            null
        }
    }

    private fun toggleRecording() {
        if (!recording) {
            val r = VoiceRec(this)
            if (r.start()) {
                recorder = r
                recording = true
                voiceBtn.setColorFilter(ContextCompat.getColor(this, R.color.on_accent))
                toast(getString(R.string.chat_recording))
            } else {
                toast(getString(R.string.err_generic))
            }
        } else {
            recording = false
            voiceBtn.clearColorFilter()
            val result = recorder?.stop()
            recorder = null
            if (result != null) {
                val file = result.first
                val seconds = result.second
                val ptt = result.third
                Wa.sendAudio(jid, file.absolutePath, ptt, seconds) { res ->
                    if (res.startsWith("err:")) {
                        showError(getString(R.string.chat_send_failed) + ": " + res.removePrefix("err: "))
                    }
                }
            }
        }
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
