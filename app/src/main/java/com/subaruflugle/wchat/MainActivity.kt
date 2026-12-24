package com.subaruflugle.wchat

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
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
    private lateinit var search: EditText
    private lateinit var profileName: TextView
    private lateinit var profileSub: TextView
    private lateinit var profileAvatar: TextView
    private lateinit var state: TextView
    private lateinit var number: TextView

    private var allChats: List<ChatRow> = emptyList()
    private var query: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        list = findViewById(R.id.chats_list)
        empty = findViewById(R.id.chats_empty)
        search = findViewById(R.id.search)
        profileName = findViewById(R.id.profile_name)
        profileSub = findViewById(R.id.profile_sub)
        profileAvatar = findViewById(R.id.profile_avatar)
        state = findViewById(R.id.settings_state)
        number = findViewById(R.id.settings_number)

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

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim()?.lowercase() ?: ""
                applyFilter()
            }
        })

        findViewById<View>(R.id.btn_menu).setOnClickListener {
            findViewById<BottomNavigationView>(R.id.bottom).selectedItemId = R.id.nav_settings
            showPanel(R.id.nav_settings)
        }
        findViewById<View>(R.id.btn_camera).setOnClickListener {
            Toast.makeText(this, R.string.coming_soon, Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.row_archived).setOnClickListener {
            Toast.makeText(this, R.string.empty_chats, Toast.LENGTH_SHORT).show()
        }
        findViewById<View>(R.id.fab_chat).setOnClickListener {
            startActivity(Intent(this, NewChatActivity::class.java))
        }
        findViewById<View>(R.id.status_add_row).setOnClickListener {
            Toast.makeText(this, R.string.coming_soon, Toast.LENGTH_SHORT).show()
        }

        findViewById<BottomNavigationView>(R.id.bottom).setOnItemSelectedListener { item ->
            showPanel(item.itemId)
            true
        }
        showPanel(R.id.nav_chats)

        findViewById<View>(R.id.row_battery).setOnClickListener { openBattery() }
        findViewById<View>(R.id.row_theme).setOnClickListener { pickTheme() }
        findViewById<View>(R.id.row_profile).setOnClickListener {
            startActivity(Intent(this, ProfileActivity::class.java).putExtra("self", true))
        }
        findViewById<View>(R.id.row_backup).setOnClickListener {
            startActivity(Intent(this, BackupActivity::class.java))
        }
        findViewById<View>(R.id.row_open_wa).setOnClickListener { openOfficialWhatsApp() }
        findViewById<View>(R.id.row_logout).setOnClickListener { confirmLogout() }

        Wa.ensure(this)
        Wa.startService(this)
        maybeAutoBackup()
        askNotifications()

        if (Wa.selfJid.isEmpty() && !intent.getBooleanExtra("skip_pair", false)) {
            startActivity(Intent(this, PhoneActivity::class.java))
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

    private fun pickTheme() {
        val options = arrayOf(getString(R.string.theme_light), getString(R.string.theme_dark))
        val current = if (Prefs.theme(this) == "light") 0 else 1
        AlertDialog.Builder(this)
            .setTitle(R.string.theme_title)
            .setSingleChoiceItems(options, current) { dialog, which ->
                Prefs.setTheme(this, if (which == 0) "light" else "dark")
                Prefs.apply(this)
                dialog.dismiss()
                recreate()
            }
            .show()
    }

    private fun refresh() {
        allChats = Wa.db?.chats() ?: emptyList()
        applyFilter()

        val digits = Wa.selfJid.substringBefore("@").substringBefore(":")
        profileName.text = "We Chat"
        profileSub.text = if (digits.isNotEmpty()) "+$digits" else getString(R.string.settings_linked_sub)
        profileAvatar.text = "W"
        Avatars.load(Wa.selfJid, "W", findViewById(R.id.profile_avatar_img), profileAvatar)
        number.text = if (digits.isNotEmpty()) "+$digits" else "—"
        findViewById<TextView>(R.id.theme_value).text =
            if (Prefs.theme(this) == "light") getString(R.string.theme_light) else getString(R.string.theme_dark)
        state.text = when {
            Wa.lastError.isNotEmpty() -> Wa.lastError
            Wa.connected -> "متصل"
            Wa.selfJid.isNotEmpty() -> "غير متصل"
            else -> "مش مربوط"
        }
    }

    private fun applyFilter() {
        val rows = if (query.isEmpty()) {
            allChats
        } else {
            allChats.filter {
                it.name.lowercase().contains(query) ||
                    it.lastText.lowercase().contains(query) ||
                    it.jid.contains(query)
            }
        }
        adapter.submit(rows)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
        list.visibility = if (rows.isEmpty()) View.GONE else View.VISIBLE
        empty.text = if (query.isEmpty()) {
            getString(R.string.empty_chats)
        } else {
            getString(R.string.search_hint) + " " + query
        }
    }

    private fun newChatDialog() {
        val input = EditText(this)
        input.hint = getString(R.string.chat_new_hint)
        input.inputType = android.text.InputType.TYPE_CLASS_PHONE
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad, pad, pad)
        AlertDialog.Builder(this)
            .setTitle(R.string.chat_new)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.chat_new_go) { _, _ ->
                val digits = input.text.toString().filter { it.isDigit() }
                if (digits.length < 7) {
                    Toast.makeText(this, R.string.chat_new_hint, Toast.LENGTH_SHORT).show()
                } else {
                    startActivity(
                        Intent(this, ChatActivity::class.java)
                            .putExtra("jid", "$digits@s.whatsapp.net")
                            .putExtra("name", "+$digits")
                    )
                }
            }
            .show()
    }

    private fun askNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 10)
        }
    }

    private fun openOfficialWhatsApp() {
        val pkg = "com.whatsapp"
        val launch = packageManager.getLaunchIntentForPackage(pkg)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(launch)
                return
            } catch (t: Throwable) {
            }
        }
        val targets = listOf(
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")),
            Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$pkg"))
        )
        for (i in targets) {
            try {
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(i)
                return
            } catch (t: Throwable) {
            }
        }
        Toast.makeText(this, R.string.settings_open_wa_missing, Toast.LENGTH_LONG).show()
    }

    /** One encrypted upload a day, so a lost phone does not mean a lost history. */
    private fun maybeAutoBackup() {
        if (!Backup.configured()) return
        val last = Backup.lastUpload(this)
        if (System.currentTimeMillis() - last < 20L * 60L * 60L * 1000L) return
        Thread {
            try {
                Backup.upload(this, Wa.db)
            } catch (t: Throwable) {
            }
        }.start()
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
                        startActivity(Intent(this, PhoneActivity::class.java))
                    }
                }
            }
            .show()
    }
}
