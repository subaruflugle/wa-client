package com.subaruflugle.wchat

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Records a voice note. Android 10+ can write OGG/Opus, which WhatsApp shows as
 * a real voice note; older versions fall back to AAC in an m4a container.
 */
class VoiceRec(private val ctx: Context) {

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L
    private var opus = false

    fun start(): Boolean {
        opus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val ext = if (opus) "ogg" else "m4a"
        val f = File(Media.dir(ctx), "voice_" + System.currentTimeMillis() + "." + ext)
        val r = MediaRecorder()
        return try {
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            if (opus) {
                r.setOutputFormat(MediaRecorder.OutputFormat.OGG)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.OPUS)
                r.setAudioSamplingRate(48000)
                r.setAudioEncodingBitRate(32000)
            } else {
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioSamplingRate(44100)
                r.setAudioEncodingBitRate(64000)
            }
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = f
            startedAt = System.currentTimeMillis()
            true
        } catch (t: Throwable) {
            try {
                r.release()
            } catch (ignored: Throwable) {
            }
            false
        }
    }

    /** Returns the file, its length in seconds, and whether it is a real PTT voice note. */
    fun stop(): Triple<File, Int, Boolean>? {
        val r = recorder ?: return null
        recorder = null
        val f = file ?: return null
        file = null
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000L).toInt().coerceAtLeast(1)
        return try {
            r.stop()
            r.release()
            Triple(f, seconds, opus)
        } catch (t: Throwable) {
            try {
                r.release()
            } catch (ignored: Throwable) {
            }
            try {
                f.delete()
            } catch (ignored: Throwable) {
            }
            null
        }
    }

    fun cancel() {
        val r = recorder ?: return
        recorder = null
        try {
            r.stop()
        } catch (ignored: Throwable) {
        }
        try {
            r.release()
        } catch (ignored: Throwable) {
        }
        try {
            file?.delete()
        } catch (ignored: Throwable) {
        }
        file = null
    }
}
