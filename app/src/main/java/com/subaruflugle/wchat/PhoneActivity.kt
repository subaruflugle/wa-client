package com.subaruflugle.wchat

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

class PhoneActivity : AppCompatActivity() {

    private lateinit var countryName: TextView
    private lateinit var countryDial: TextView
    private lateinit var number: EditText
    private var country: Country = Countries.all.first()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_phone)

        countryName = findViewById(R.id.country_name)
        countryDial = findViewById(R.id.country_dial)
        number = findViewById(R.id.phone_number)

        val saved = getSharedPreferences("wchat", MODE_PRIVATE).getString("country", "EG") ?: "EG"
        country = Countries.byIso(saved)
        showCountry()

        findViewById<View>(R.id.country_row).setOnClickListener { pickCountry() }
        findViewById<View>(R.id.phone_next).setOnClickListener { next() }
    }

    private fun showCountry() {
        countryName.text = country.name
        countryDial.text = country.dial
    }

    private fun pickCountry() {
        val wrapper = LinearLayout(this)
        wrapper.orientation = LinearLayout.VERTICAL
        val pad = (12 * resources.displayMetrics.density).toInt()
        wrapper.setPadding(pad, pad, pad, 0)

        val search = EditText(this)
        search.hint = getString(R.string.search_hint)
        search.setSingleLine(true)
        wrapper.addView(search)

        val list = ListView(this)
        wrapper.addView(list)

        var filtered: List<Country> = Countries.all
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_list_item_1,
            filtered.map { it.name + "  " + it.dial }
        )
        list.adapter = adapter

        val dialog = AlertDialog.Builder(this)
            .setTitle(R.string.phone_country)
            .setView(wrapper)
            .setNegativeButton(R.string.cancel, null)
            .create()

        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val q = s?.toString()?.trim()?.lowercase() ?: ""
                filtered = if (q.isEmpty()) {
                    Countries.all
                } else {
                    Countries.all.filter {
                        it.name.lowercase().contains(q) ||
                            it.dial.contains(q) ||
                            it.iso.lowercase().contains(q)
                    }
                }
                adapter.clear()
                adapter.addAll(filtered.map { it.name + "  " + it.dial })
                adapter.notifyDataSetChanged()
            }
        })

        list.setOnItemClickListener { _, _, position, _ ->
            if (position in filtered.indices) {
                country = filtered[position]
                getSharedPreferences("wchat", MODE_PRIVATE).edit()
                    .putString("country", country.iso).apply()
                showCountry()
            }
            dialog.dismiss()
        }

        dialog.show()
    }

    private fun next() {
        val digits = number.text.toString().filter { it.isDigit() }
        if (digits.length < 7) {
            Toast.makeText(this, R.string.phone_hint, Toast.LENGTH_SHORT).show()
            return
        }
        val full = country.dial.trimStart('+') + digits.trimStart('0')
        startActivity(
            Intent(this, PairActivity::class.java).putExtra("phone", full)
        )
        finish()
    }
}
