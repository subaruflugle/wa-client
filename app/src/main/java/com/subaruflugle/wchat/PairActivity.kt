package com.subaruflugle.wchat

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject

class PairActivity : AppCompatActivity(), Wa.Listener {

    private lateinit var qrView: ImageView
    private lateinit var codeView: TextView
    private lateinit var codeHint: TextView
    private lateinit var number: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pair)

        findViewById<View>(R.id.pair_back).setOnClickListener { finish() }
        qrView = findViewById(R.id.pair_qr)
        codeView = findViewById(R.id.pair_code)
        codeHint = findViewById(R.id.pair_code_hint)
        number = findViewById(R.id.pair_number)

        val phone = intent.getStringExtra("phone")
        if (!phone.isNullOrEmpty()) {
            number.setText(phone)
        }

        findViewById<View>(R.id.pair_get_code).setOnClickListener {
            val phone = number.text.toString().trim()
            if (phone.length < 7) {
                Toast.makeText(this, R.string.pair_phone_hint, Toast.LENGTH_SHORT).show()
            } else {
                Wa.pairPhone(phone)
                codeView.visibility = View.VISIBLE
                codeView.text = "…"
                codeHint.visibility = View.VISIBLE
            }
        }

        if (Wa.ensure(this) == null) {
            findViewById<TextView>(R.id.pair_waiting).text =
                Wa.lastError.ifEmpty { getString(R.string.err_generic) }
            return
        }
        if (Wa.selfJid.isNotEmpty()) {
            goMain()
            return
        }
        Wa.startService(this)
        if (!phone.isNullOrEmpty()) {
            Wa.pairPhone(phone)
            codeView.visibility = View.VISIBLE
            codeView.text = "…"
            codeHint.visibility = View.VISIBLE
        } else {
            Wa.pairQR()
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
        when (ev.optString("type")) {
            "qr" -> {
                val code = ev.optString("code")
                if (code.isNotEmpty()) {
                    val bmp = Qr.bitmap(code, 720)
                    runOnUiThread { qrView.setImageBitmap(bmp) }
                }
            }
            "pair_code" -> {
                val code = ev.optString("code")
                runOnUiThread {
                    codeView.visibility = View.VISIBLE
                    codeHint.visibility = View.VISIBLE
                    codeView.text = code
                }
            }
            "paired", "pair_success" -> runOnUiThread { goMain() }
            "pair_error" -> {
                val msg = ev.optString("message")
                runOnUiThread {
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun goMain() {
        startActivity(Intent(this, MainActivity::class.java).putExtra("skip_pair", true))
        finish()
    }
}
