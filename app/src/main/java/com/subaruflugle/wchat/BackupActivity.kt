package com.subaruflugle.wchat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity

/**
 * The backup screen: the recovery code, the last upload, and the two buttons
 * that move the encrypted chat database to the server and back.
 */
class BackupActivity : AppCompatActivity() {

    private lateinit var codeView: TextView
    private lateinit var stateView: TextView
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_backup)

        codeView = findViewById(R.id.backup_code)
        stateView = findViewById(R.id.backup_state)

        findViewById<View>(R.id.backup_back).setOnClickListener { finish() }
        findViewById<View>(R.id.backup_copy).setOnClickListener { copyCode() }
        findViewById<View>(R.id.backup_new_code).setOnClickListener { newCode() }
        findViewById<View>(R.id.backup_upload).setOnClickListener { upload() }
        findViewById<View>(R.id.backup_restore).setOnClickListener { confirmRestore() }

        codeView.text = Backup.code(this)
        refreshState()
    }

    private fun refreshState() {
        if (!Backup.configured()) {
            stateView.text = getString(R.string.backup_off)
            return
        }
        val last = Backup.lastUpload(this)
        stateView.text = if (last > 0) {
            getString(R.string.backup_last) + " " + Backup.formatTime(last)
        } else {
            getString(R.string.backup_never)
        }
    }

    private fun copyCode() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("wchat", codeView.text.toString()))
        toast(getString(R.string.backup_copied))
    }

    private fun newCode() {
        AlertDialog.Builder(this)
            .setMessage(R.string.backup_new_code_warn)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                codeView.text = Backup.rotate(this)
                refreshState()
                toast(getString(R.string.backup_new_code_done))
            }
            .show()
    }

    private fun upload() {
        if (busy) return
        if (!Backup.configured()) {
            toast(getString(R.string.backup_off))
            return
        }
        busy = true
        stateView.text = getString(R.string.backup_working)
        Wa.ensure(this)
        Thread {
            val res = Backup.upload(this, Wa.db)
            runOnUiThread {
                busy = false
                if (res.isEmpty()) {
                    refreshState()
                    toast(getString(R.string.backup_done))
                } else {
                    stateView.text = getString(R.string.backup_failed) + " " + res.removePrefix("err: ")
                }
            }
        }.start()
    }

    private fun confirmRestore() {
        if (!Backup.configured()) {
            toast(getString(R.string.backup_off))
            return
        }
        AlertDialog.Builder(this)
            .setMessage(R.string.backup_restore_warn)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ -> restore() }
            .show()
    }

    private fun restore() {
        if (busy) return
        busy = true
        stateView.text = getString(R.string.backup_working)
        val typed = codeView.text.toString()
        Wa.ensure(this)
        Thread {
            val got = Backup.download(this, typed)
            val err = if (got.first == null) {
                got.second
            } else {
                Backup.restore(this, Wa.db, got.first!!)
            }
            runOnUiThread {
                busy = false
                if (err.isEmpty()) {
                    toast(getString(R.string.backup_restore_done))
                    finish()
                } else {
                    stateView.text = getString(R.string.backup_failed) + " " + err.removePrefix("err: ")
                }
            }
        }.start()
    }

    private fun toast(text: String) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show()
    }
}
