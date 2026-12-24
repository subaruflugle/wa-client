package com.subaruflugle.wchat

import android.content.Intent
import android.graphics.BitmapFactory
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.recyclerview.widget.RecyclerView
import java.io.File

class MediaStripAdapter : RecyclerView.Adapter<MediaStripAdapter.VH>() {

    private val items = ArrayList<MsgRow>()

    fun submit(list: List<MsgRow>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val m = items[position]
        val f = File(m.mediaPath)
        if (f.exists()) {
            val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
            holder.image.setImageBitmap(BitmapFactory.decodeFile(m.mediaPath, opts))
        } else {
            holder.image.setImageDrawable(null)
        }
        holder.image.setOnClickListener {
            it.context.startActivity(
                Intent(it.context, ImageViewerActivity::class.java).putExtra("path", m.mediaPath)
            )
        }
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val image: ImageView = v.findViewById(R.id.media_image)
    }
}
