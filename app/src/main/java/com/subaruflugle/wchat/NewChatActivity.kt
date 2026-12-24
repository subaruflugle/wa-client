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

class NewChatActivity : AppCompatActivity() {

    private lateinit var adapter: ChatListAdapter
    private lateinit var empty: TextView
    private var contacts: List<ChatRow> = emptyList()
    private var query: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_new_chat)

        adapter = ChatListAdapter { row -> open(row.jid, row.name) }
        val list = findViewById<RecyclerView>(R.id.new_list)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = adapter
        empty = findViewById(R.id.new_empty)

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

        loadContacts()
    }

    private fun loadContacts() {
        Wa.contacts { list ->
            contacts = list.map { ChatRow(it.first, it.second, 0, "", 0) }
            apply()
        }
    }

    private fun apply() {
        val rows = if (query.isEmpty()) {
            contacts
        } else {
            contacts.filter { it.name.lowercase().contains(query) || it.jid.contains(query) }
        }
        adapter.submit(rows)
        empty.visibility = if (rows.isEmpty()) View.VISIBLE else View.GONE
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
