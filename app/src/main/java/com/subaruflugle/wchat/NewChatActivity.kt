package com.subaruflugle.wchat

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * New chat: a number that is not in the address book, then the contacts this
 * app knows about. The address book inside WhatsApp only reaches a linked
 * device through its own sync, so the list is a merge of what WhatsApp sent us
 * and the chats we already have, and the screen says so when it is thin.
 */
class NewChatActivity : AppCompatActivity() {

    private lateinit var adapter: ChatListAdapter
    private lateinit var empty: TextView
    private lateinit var note: TextView
    private lateinit var list: RecyclerView
    private var storeContacts: List<ChatRow> = emptyList()
    private var knownChats: List<ChatRow> = emptyList()
    private var query: String = ""
    private var generation = 0
    private var storeLoaded = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_new_chat)

        adapter = ChatListAdapter { row -> open(row.jid, row.name) }
        list = findViewById(R.id.new_list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        empty = findViewById(R.id.new_empty)
        note = findViewById(R.id.new_note)

        findViewById<View>(R.id.new_back).setOnClickListener { finish() }
        findViewById<View>(R.id.new_number_row).setOnClickListener { numberDialog() }

        val search = findViewById<EditText>(R.id.new_search)
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString()?.trim()?.lowercase() ?: ""
                apply()
            }
        })

        loadKnownChats()
        loadContacts()
    }

    override fun onResume() {
        super.onResume()
        loadKnownChats()
    }

    private fun loadKnownChats() {
        val db = Wa.db
        if (db == null) {
            knownChats = emptyList()
            apply()
            return
        }
        Thread {
            val rows = try {
                db.chats().map { ChatRow(it.jid, it.name, it.lastTs, it.lastText, 0) }
            } catch (t: Throwable) {
                emptyList()
            }
            runOnUiThread {
                knownChats = rows
                apply()
            }
        }.start()
    }

    private fun loadContacts() {
        Wa.contacts { list ->
            storeContacts = list
                .filter { it.first.endsWith("@s.whatsapp.net") }
                .map { ChatRow(it.first, it.second, 0, "", 0) }
            storeLoaded = true
            apply()
        }
    }

    private fun merged(): List<ChatRow> {
        val byJid = LinkedHashMap<String, ChatRow>()
        for (row in knownChats) {
            if (!row.jid.endsWith("@s.whatsapp.net")) continue
            byJid[row.jid] = row
        }
        for (row in storeContacts) {
            val old = byJid[row.jid]
            byJid[row.jid] = if (old == null) {
                row
            } else {
                ChatRow(row.jid, row.name.ifBlank { old.name }, old.lastTs, old.lastText, 0)
            }
        }
        return byJid.values.sortedBy { title(it).lowercase() }
    }

    private fun title(row: ChatRow): String =
        if (row.name.isNotBlank()) row.name else "+" + row.jid.substringBefore("@").substringBefore(":")

    private fun apply() {
        val all = merged()
        val rows = if (query.isEmpty()) {
            all
        } else {
            all.filter { title(it).lowercase().contains(query) || it.jid.contains(query) }
        }
        val token = ++generation
        list.post {
            if (token != generation || isFinishing || isDestroyed) return@post
            push(rows)
            empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
            empty.text = getString(
                if (storeLoaded) R.string.new_chat_empty else R.string.new_chat_empty_wait
            )
            val thin = storeContacts.isEmpty() && rows.isNotEmpty()
            note.visibility = if (thin) View.VISIBLE else View.GONE
        }
    }

    private fun push(rows: List<ChatRow>) {
        try {
            adapter.submit(rows)
        } catch (t: Throwable) {
            list.post {
                try {
                    adapter.submit(rows)
                } catch (t2: Throwable) {
                }
            }
        }
    }

    private fun numberDialog() {
        val input = EditText(this)
        input.hint = getString(R.string.chat_new_hint)
        input.inputType = android.text.InputType.TYPE_CLASS_PHONE
        val pad = (16 * resources.displayMetrics.density).toInt()
        input.setPadding(pad, pad, pad, pad)
        AlertDialog.Builder(this)
            .setTitle(R.string.new_chat_number)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.chat_new_go) { _, _ ->
                val digits = input.text.toString().filter { it.isDigit() }
                if (digits.length < 7) {
                    Toast.makeText(this, R.string.chat_new_hint, Toast.LENGTH_SHORT).show()
                } else {
                    open("$digits@s.whatsapp.net", "+$digits")
                }
            }
            .show()
    }

    private fun open(jid: String, name: String) {
        startActivity(
            Intent(this, ChatActivity::class.java)
                .putExtra("jid", jid)
                .putExtra("name", name)
        )
        finish()
    }
}
