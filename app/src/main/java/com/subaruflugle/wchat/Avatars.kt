package com.subaruflugle.wchat

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import java.util.Locale

/**
 * Loads contact photos through the bridge and keeps them in memory, so a
 * scrolling list does not hit WhatsApp for the same picture again.
 */
object Avatars {

    private val cache = HashMap<String, Bitmap?>()
    private val pending = HashSet<String>()

    fun load(jid: String, name: String, image: ImageView, initial: TextView) {
        image.tag = jid
        val letter = name.trim().take(1).uppercase(Locale.getDefault())
        initial.text = if (letter.isEmpty()) "?" else letter
        val cached = cache[jid]
        if (cached != null) {
            show(image, initial, cached)
            return
        }
        if (cache.containsKey(jid) || pending.contains(jid)) {
            if (!cache.containsKey(jid)) {
                image.visibility = View.GONE
                initial.visibility = View.VISIBLE
            }
            return
        }
        if (jid.isEmpty()) {
            image.visibility = View.GONE
            initial.visibility = View.VISIBLE
            return
        }
        pending.add(jid)
        Wa.profilePic(jid) { path ->
            val bmp = if (path.isNotEmpty() && !path.startsWith("err:")) decode(path) else null
            pending.remove(jid)
            cache[jid] = bmp
            if (image.tag == jid) {
                try {
                    show(image, initial, bmp)
                } catch (t: Throwable) {
                }
            }
        }
    }

    fun show(image: ImageView, initial: TextView, bmp: Bitmap?) {
        if (bmp != null) {
            image.setImageBitmap(bmp)
            image.visibility = View.VISIBLE
            initial.visibility = View.GONE
        } else {
            image.setImageDrawable(null)
            image.visibility = View.GONE
            initial.visibility = View.VISIBLE
        }
    }

    fun decode(path: String, size: Int = 160): Bitmap? {
        return try {
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            val bmp = BitmapFactory.decodeFile(path, opts)
            if (bmp != null && (bmp.width > size || bmp.height > size)) {
                val scaled = Bitmap.createScaledBitmap(bmp, size, size, true)
                if (scaled != bmp) bmp.recycle()
                scaled
            } else {
                bmp
            }
        } catch (t: Throwable) {
            null
        }
    }
}
