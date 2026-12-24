package com.subaruflugle.wchat

import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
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
        holder.bubble.layoutParams = lp
        holder.bubble.setBackgroundResource(
            if (m.fromMe) R.drawable.bg_bubble_out else R.drawable.bg_bubble_in
        )

        holder.time.text = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(m.ts))
        if (m.fromMe) {
            holder.tick.visibility = View.VISIBLE
            val ctx = holder.itemView.context
            when (m.status) {
                "read" -> {
                    holder.tick.setImageResource(R.drawable.ic_done_all)
                    holder.tick.setColorFilter(
                        androidx.core.content.ContextCompat.getColor(ctx, R.color.tick)
                    )
                }
                "delivered" -> {
                    holder.tick.setImageResource(R.drawable.ic_done_all)
                    holder.tick.setColorFilter(
                        androidx.core.content.ContextCompat.getColor(ctx, R.color.muted)
                    )
                }
                else -> {
                    holder.tick.setImageResource(R.drawable.ic_check)
                    holder.tick.setColorFilter(
                        androidx.core.content.ContextCompat.getColor(ctx, R.color.muted)
                    )
                }
            }
        } else {
            holder.tick.visibility = View.GONE
        }

        val media = File(m.mediaPath)
        val hasImage = (m.kind == "image" || m.kind == "sticker") &&
            m.mediaPath.isNotEmpty() && media.exists()
        if (hasImage) {
            holder.imageBox.visibility = View.VISIBLE
            val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
            holder.image.setImageBitmap(BitmapFactory.decodeFile(m.mediaPath, opts))
            holder.imageTime.text = holder.time.text
            holder.image.setOnClickListener {
                val ctx = it.context
                ctx.startActivity(
                    android.content.Intent(ctx, ImageViewerActivity::class.java)
                        .putExtra("path", m.mediaPath)
                )
            }
        } else {
            holder.imageBox.visibility = View.GONE
            holder.image.setImageDrawable(null)
        }

        val isAudio = m.kind == "voice" || m.kind == "audio"
        if (isAudio) {
            holder.voiceRow.visibility = View.VISIBLE
            holder.text.visibility = View.GONE
            holder.voiceTime.text = if (media.exists()) durationLabel(media) else "0:00"
            holder.voiceRow.setOnClickListener {
                if (m.mediaPath.isNotEmpty() && media.exists()) play(media)
            }
        } else {
            holder.voiceRow.visibility = View.GONE
            when {
                hasImage && m.text.isEmpty() -> holder.text.visibility = View.GONE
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
    }

    private fun durationLabel(f: File): String {
        val seconds = try {
            val p = MediaPlayer()
            p.setDataSource(f.absolutePath)
            p.prepare()
            val d = p.duration / 1000
            p.release()
            d
        } catch (t: Throwable) {
            0
        }
        return String.format(Locale.getDefault(), "%d:%02d", seconds / 60, seconds % 60)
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
        val imageBox: FrameLayout = v.findViewById(R.id.msg_image_box)
        val image: ImageView = v.findViewById(R.id.msg_image)
        val imageTime: TextView = v.findViewById(R.id.msg_image_time)
        val voiceRow: LinearLayout = v.findViewById(R.id.msg_voice_row)
        val voiceTime: TextView = v.findViewById(R.id.msg_voice_time)
        val text: TextView = v.findViewById(R.id.msg_text)
        val time: TextView = v.findViewById(R.id.msg_time)
        val tick: ImageView = v.findViewById(R.id.msg_tick)
    }
}
