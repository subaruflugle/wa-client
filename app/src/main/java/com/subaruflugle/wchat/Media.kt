package com.subaruflugle.wchat

import android.content.Context
import java.io.File

/**
 * Where the app keeps photos and voice notes that belong to a chat.
 *
 * Anything written to the cache can be deleted by Android at any time, which
 * used to take sent photos and voice notes with it. Everything that belongs to
 * a message now lives under the app's own files directory, next to the
 * database, and a message keeps pointing at it.
 */
object Media {

    fun dir(ctx: Context): File {
        val d = File(ctx.filesDir, "media")
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** Copies a temporary file into permanent storage and returns the new file. */
    fun persist(ctx: Context, src: File): File {
        return try {
            val target = File(dir(ctx), src.name)
            if (src.absolutePath == target.absolutePath) {
                src
            } else {
                src.inputStream().use { input ->
                    target.outputStream().use { out -> input.copyTo(out) }
                }
                src.delete()
                target
            }
        } catch (t: Throwable) {
            src
        }
    }

    /**
     * Moves files that older builds left in the cache into permanent storage
     * and repoints their messages at the new path.
     */
    fun migrate(ctx: Context, db: Db?) {
        if (db == null) return
        val cache = ctx.cacheDir.absolutePath
        val rows = try {
            db.mediaPaths()
        } catch (t: Throwable) {
            return
        }
        for (row in rows) {
            val id = row.first
            val path = row.second
            if (path.isEmpty() || !path.startsWith(cache)) continue
            val f = File(path)
            if (!f.exists()) continue
            val moved = persist(ctx, f)
            if (moved.absolutePath != path) {
                try {
                    db.repointMedia(id, moved.absolutePath)
                } catch (t: Throwable) {
                }
            }
        }
    }
}
