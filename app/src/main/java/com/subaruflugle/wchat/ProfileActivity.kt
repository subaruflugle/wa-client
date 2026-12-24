package com.subaruflugle.wchat

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class ProfileActivity : AppCompatActivity(), Wa.Listener {

    private lateinit var jidValue: String
    private lateinit var presenceView: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_profile)

        val self = intent.getBooleanExtra("self", false)
        val jid = if (self) Wa.selfJid else (intent.getStringExtra("jid") ?: "")
        val name = intent.getStringExtra("name") ?: jid.substringBefore("@")

        jidValue = jid
        presenceView = findViewById(R.id.profile_presence)
        val avatarText = findViewById<TextView>(R.id.profile_avatar)
        val avatarImg = findViewById<ImageView>(R.id.profile_avatar_img)
        val nameView = findViewById<TextView>(R.id.profile_name)
        val numberView = findViewById<TextView>(R.id.profile_number)
        val aboutView = findViewById<TextView>(R.id.profile_about)
        val openChat = findViewById<TextView>(R.id.profile_open_chat)

        nameView.text = name
        val digits = jid.substringBefore("@").substringBefore(":")
        numberView.text = if (digits.isNotEmpty()) "+$digits" else ""

        Avatars.load(jid, name, avatarImg, avatarText)

        if (self) {
            openChat.visibility = View.GONE
            Wa.selfInfo { obj: JSONObject? ->
                if (obj != null) {
                    val n = obj.optString("name")
                    if (n.isNotEmpty()) nameView.text = n
                    aboutView.text = obj.optString("about")
                }
            }
        } else {
            openChat.visibility = View.VISIBLE
            openChat.setOnClickListener {
                startActivity(
                    Intent(this, ChatActivity::class.java)
                        .putExtra("jid", jid)
                        .putExtra("name", name)
                )
            }
            Wa.userInfo(jid) { obj: JSONObject? ->
                aboutView.text = obj?.optString("about") ?: ""
            }
        }

        val mediaAdapter = MediaStripAdapter()
        val mediaList = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.profile_media)
        mediaList.layoutManager = androidx.recyclerview.widget.LinearLayoutManager(
            this, androidx.recyclerview.widget.LinearLayoutManager.HORIZONTAL, false
        )
        mediaList.adapter = mediaAdapter
        val media = Wa.db?.mediaFor(jid) ?: emptyList()
        mediaAdapter.submit(media)
        findViewById<TextView>(R.id.profile_media_count).text = media.size.toString()

        findViewById<View>(R.id.profile_back).setOnClickListener { finish() }

        if (!self) {
            Wa.subscribePresence(jid)
            Wa.contactName(jid) { n -> if (n.isNotEmpty()) nameView.text = n }
        }
    }

    override fun onStart() {
        super.onStart()
        Wa.addListener(this)
    }

    override fun onStop() {
        Wa.removeListener(this)
        super.onStop()
    }

    override fun onWaEvent(ev: JSONObject) {
        if (ev.optString("type") != "presence") return
        if (ev.optString("jid") != jidValue) return
        val online = ev.optBoolean("online")
        val last = ev.optLong("last_seen")
        runOnUiThread {
            presenceView.text = when {
                online -> "متصل الآن"
                last > 0 -> "آخر ظهور " + android.text.format.DateFormat.format("HH:mm", last)
                else -> "آخر ظهور غير متاح"
            }
        }
    }
}
