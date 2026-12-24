package com.subaruflugle.wchat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import org.json.JSONObject

class MainActivity : AppCompatActivity(), Wa.Listener {

    private lateinit var adapter: ChatListAdapter
    private lateinit var list: RecyclerView
    private lateinit var empty: TextView
    private lateinit var sub: TextView
    private lateinit var number: TextView
    private lateinit var state: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        list = findViewById(R.id.chats_list)
        empty = findViewById(R.id.chats_empty)
        sub = findViewById(R.id.chats_sub)
        number = findViewById(R.id.settings_number)
        state = findViewById(R.id.settings_state)

        adapter = ChatListAdapter { chat ->
            val title = if (chat.name.isNotEmpty()) chat.name else chat.jid.substringBefore("@")
            startActivity(
                Intent(this, ChatActivity::class.java)
                    .putExtra("jid", chat.jid)
                    .putExtra("name", title)
            )
        }
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter

        findViewById<BottomNavigationView>(R.id.bottom).setOnItemSelectedListener { item ->
            showPanel(item.itemId)
            true
        }
        showPanel(R.id.nav_chats)

        findViewById<View>(R.id.row_battery).setOnClickListener { openBattery() }
        findViewById<View>(R.id.row_logout).setOnClickListener { confirmLogout() }

        Wa.ensure(this)
        Wa.startService(this)
        askNotifications()

        if (Wa.selfJid.isEmpty()) {
            startActivity(Intent(this, PairActivity::class.java))
        }
    }

    override fun onStart() {
        super.onStart()
        Wa.addListener(this)
        refresh()
    }

    override fun onStop() {
        Wa.removeListener(this)
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onWaEvent(ev: JSONObject) {
        runOnUiThread { refresh() }
    }

    private fun showPanel(itemId: Int) {
        findViewById<View>(R.id.panel_chats).visibility =
            if (itemId == R.id.nav_chats) View.VISIBLE else View.GONE
        findViewById<View>(R.id.panel_status).visibility =
            if (itemId == R.id.nav_status) View.VISIBLE else View.GONE
        findViewById<View>(R.id.panel_settings).visibility =
            if (itemId == R.id.nav_settings) View.VISIBLE else View.GONE
    }

    private fun refresh() {
        val rows = Wa.db?.chats() ?: emptyList()
        adapter.submit(rows)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        list.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE

        sub.text = when {
            Wa.selfJid.isEmpty() -> getString(R.string.empty_chats_hint)
            Wa.connected -> "متصل"
            else -> "بيتصل…"
        }

        number.text = if (Wa.selfJid.isNotEmpty()) {
            "+" + Wa.selfJid.substringBefore("@").substringBefore(":")
        } else {
            "—"
        }

        state.text = when {
            Wa.lastError.isNotEmpty() -> Wa.lastError
            Wa.connected -> "متصل"
            Wa.selfJid.isNotEmpty() -> "غير متصل"
            else -> "مش مربوط"
        }
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
    }

    private fun openBattery() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (t: Throwable) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:$packageName")
                    )
                )
            } catch (ignored: Throwable) {
            }
        }
    }

    private fun confirmLogout() {
        AlertDialog.Builder(this)
            .setMessage(R.string.logout_confirm)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                Wa.logout {
                    runOnUiThread {
                        refresh()
                        startActivity(Intent(this, PairActivity::class.java))
                    }
                }
            }
            .show()
    }
}
