package com.subaruflugle.wchat

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MessageAdapter : RecyclerView.Adapter<MessageAdapter.VH>() {

    private val items = ArrayList<MsgRow>()
    private var player: MediaPlayer? = null

    fun submit(list: List<MsgRow>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_message, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        val lp = holder.bubble.layoutParams as LinearLayout.LayoutParams
        lp.gravity = if (m.fromMe) Gravity.START else Gravity.END
        holder.bubble.setBackgroundResource(if (m.fromMe) R.drawable.bubble_out else R.drawable.bubble_in)
        holder.bubble.layoutParams = lp

        holder.time.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.ts))

        val media = File(m.mediaPath)
        val hasImage = (m.kind == "image" || m.kind == "sticker") && m.mediaPath.isNotEmpty() && media.exists()
        if (hasImage) {
            holder.image.visibility = View.VISIBLE
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            holder.image.setImageBitmap(BitmapFactory.decodeFile(m.mediaPath, opts))
        } else {
            holder.image.visibility = View.GONE
            holder.image.setImageDrawable(null)
        }

        val isAudio = m.kind == "voice" || m.kind == "audio"
        when {
            hasImage && m.text.isEmpty() -> {
                holder.text.visibility = View.GONE
            }
            isAudio -> {
                holder.text.visibility = View.VISIBLE
                holder.text.text = "▶ رسالة صوتية"
                holder.text.setOnClickListener {
                    if (m.mediaPath.isNotEmpty() && media.exists()) play(media)
                }
            }
            m.kind == "video" -> {
                holder.text.visibility = View.VISIBLE
                holder.text.text = "🎬 فيديو"
            }
            else -> {
                holder.text.visibility = View.VISIBLE
                holder.text.text = m.text
            }
        }
    }

    private fun play(f: File) {
        try {
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                prepare()
                start()
            }
        } catch (t: Throwable) {
            player = null
        }
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val bubble: LinearLayout = v.findViewById(R.id.bubble)
        val image: ImageView = v.findViewById(R.id.msg_image)
        val text: TextView = v.findViewById(R.id.msg_text)
        val time: TextView = v.findViewById(R.id.msg_time)
    }
}
