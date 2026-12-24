package com.subaruflugle.wchat

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Encrypted backup of the chat database.
 *
 * The phone encrypts everything before it leaves: the recovery code is the key,
 * and the server only ever holds a hash of the code and a blob it cannot read.
 * Lose the code and the backup is gone, which is the price of nobody else being
 * able to read it either.
 */
object Backup {

    /** Set once the backup endpoint is deployed. Empty means not configured yet. */
    const val BASE = "https://wchat-backup.adhm60160.workers.dev"

    private const val FILE = "wchat_backup"
    private const val KEY_CODE = "code"
    private const val KEY_LAST = "last"

    fun configured(): Boolean = BASE.isNotEmpty()

    fun code(ctx: Context): String {
        val sp = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val existing = sp.getString(KEY_CODE, "") ?: ""
        if (existing.isNotEmpty()) return existing
        val fresh = newCode()
        sp.edit().putString(KEY_CODE, fresh).apply()
        return fresh
    }

    fun rotate(ctx: Context): String {
        val fresh = newCode()
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString(KEY_CODE, fresh).remove(KEY_LAST).apply()
        return fresh
    }

    fun lastUpload(ctx: Context): Long =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getLong(KEY_LAST, 0)

    private fun setLastUpload(ctx: Context, at: Long) {
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putLong(KEY_LAST, at).apply()
    }

    private fun newCode(): String {
        val alphabet = "abcdefghijkmnpqrstuvwxyz23456789"
        val r = SecureRandom()
        val sb = StringBuilder()
        for (group in 0 until 5) {
            if (group > 0) sb.append('-')
            for (i in 0 until 4) sb.append(alphabet[r.nextInt(alphabet.length)])
        }
        return sb.toString()
    }

    private fun normalize(code: String): String =
        code.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

    fun keyId(code: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val digest = md.digest(normalize(code).toByteArray())
        val sb = StringBuilder()
        for (b in digest) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    private fun derive(code: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(normalize(code).toCharArray(), salt, 120000, 256)
        val factory = try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        } catch (t: Throwable) {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1")
        }
        return factory.generateSecret(spec).encoded
    }

    fun encrypt(plain: ByteArray, code: String): ByteArray {
        val salt = ByteArray(16)
        val iv = ByteArray(12)
        SecureRandom().nextBytes(salt)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(derive(code, salt), "AES"),
            GCMParameterSpec(128, iv)
        )
        val body = cipher.doFinal(plain)
        val out = ByteArray(salt.size + iv.size + body.size)
        System.arraycopy(salt, 0, out, 0, salt.size)
        System.arraycopy(iv, 0, out, salt.size, iv.size)
        System.arraycopy(body, 0, out, salt.size + iv.size, body.size)
        return out
    }

    fun decrypt(blob: ByteArray, code: String): ByteArray? {
        if (blob.size < 29) return null
        return try {
            val salt = blob.copyOfRange(0, 16)
            val iv = blob.copyOfRange(16, 28)
            val body = blob.copyOfRange(28, blob.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(derive(code, salt), "AES"),
                GCMParameterSpec(128, iv)
            )
            cipher.doFinal(body)
        } catch (t: Throwable) {
            null
        }
    }

    /** Reads the whole chat database into memory. */
    private fun snapshot(ctx: Context, db: Db): ByteArray? {
        return try {
            db.snapshotBytes()
        } catch (t: Throwable) {
            null
        }
    }

    /** Uploads an encrypted copy. Returns "" on success or an error message. */
    fun upload(ctx: Context, db: Db?): String {
        if (!configured()) return "err: not configured"
        if (db == null) return "err: no database"
        val plain = snapshot(ctx, db) ?: return "err: snapshot"
        if (plain.isEmpty()) return "err: empty"
        val code = code(ctx)
        val blob = encrypt(plain, code)
        val conn = try {
            URL("$BASE/v1/blob").openConnection() as HttpURLConnection
        } catch (t: Throwable) {
            return "err: " + (t.message ?: "connect")
        }
        return try {
            conn.requestMethod = "PUT"
            conn.doOutput = true
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.setRequestProperty("x-backup-key", keyId(code))
            conn.setRequestProperty("content-type", "application/octet-stream")
            conn.setFixedLengthStreamingMode(blob.size)
            conn.outputStream.use { it.write(blob) }
            val status = conn.responseCode
            if (status in 200..299) {
                setLastUpload(ctx, System.currentTimeMillis())
                ""
            } else {
                "err: http $status"
            }
        } catch (t: Throwable) {
            "err: " + (t.message ?: "upload")
        } finally {
            conn.disconnect()
        }
    }

    /** Downloads and decrypts the newest backup. */
    fun download(ctx: Context, code: String): Pair<ByteArray?, String> {
        if (!configured()) return Pair(null, "err: not configured")
        val conn = try {
            URL("$BASE/v1/blob").openConnection() as HttpURLConnection
        } catch (t: Throwable) {
            return Pair(null, "err: " + (t.message ?: "connect"))
        }
        return try {
            conn.requestMethod = "GET"
            conn.connectTimeout = 20000
            conn.readTimeout = 60000
            conn.setRequestProperty("x-backup-key", keyId(code))
            val status = conn.responseCode
            if (status !in 200..299) {
                conn.disconnect()
                return Pair(null, if (status == 404) "err: no backup" else "err: http $status")
            }
            val blob = conn.inputStream.use { it.readBytes() }
            val plain = decrypt(blob, code)
            if (plain == null) Pair(null, "err: wrong code") else Pair(plain, "")
        } catch (t: Throwable) {
            Pair(null, "err: " + (t.message ?: "download"))
        } finally {
            conn.disconnect()
        }
    }

    fun restore(ctx: Context, db: Db?, bytes: ByteArray): String {
        if (db == null) return "err: no database"
        return try {
            db.restoreBytes(bytes)
            ""
        } catch (t: Throwable) {
            "err: " + (t.message ?: "restore")
        }
    }

    fun formatTime(ts: Long): String {
        if (ts <= 0) return ""
        return java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            .format(java.util.Date(ts))
    }

    fun fileOf(ctx: Context): File = ctx.getDatabasePath("wchat.db")
}
