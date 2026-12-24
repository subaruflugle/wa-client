package com.subaruflugle.wchat

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class ChatListAdapter(private val onClick: (ChatRow) -> Unit) :
    RecyclerView.Adapter<ChatListAdapter.VH>() {

    private val items = ArrayList<ChatRow>()

    fun submit(list: List<ChatRow>) {
        items.clear()
        items.addAll(list)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_chat, parent, false)
        return VH(v)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val c = items[position]
        val title = if (c.name.isNotEmpty()) c.name else "+" + c.jid.substringBefore("@").substringBefore(":")
        holder.itemView.tag = c.jid
        holder.name.text = title
        holder.last.text = c.lastText
        holder.time.text = label(c.lastTs)
        Avatars.load(c.jid, title, holder.avatarImg, holder.avatar)
        if (c.unread > 0) {
            holder.badge.visibility = View.VISIBLE
            holder.badge.text = if (c.unread > 99) "99+" else c.unread.toString()
            holder.time.setTextColor(0xFF21C063.toInt())
        } else {
            holder.badge.visibility = View.GONE
            holder.time.setTextColor(0xFF8696A0.toInt())
        }
        holder.pin.visibility = View.GONE
        holder.itemView.setOnClickListener { onClick(c) }
    }

    private fun label(ts: Long): String {
        if (ts <= 0) return ""
        val now = Calendar.getInstance()
        val then = Calendar.getInstance().apply { timeInMillis = ts }
        return if (now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        ) {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(ts))
        } else {
            SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(Date(ts))
        }
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val avatar: TextView = v.findViewById(R.id.row_avatar)
        val avatarImg: ImageView = v.findViewById(R.id.row_avatar_img)
        val name: TextView = v.findViewById(R.id.row_name)
        val last: TextView = v.findViewById(R.id.row_last)
        val time: TextView = v.findViewById(R.id.row_time)
        val pin: ImageView = v.findViewById(R.id.row_pin)
        val badge: TextView = v.findViewById(R.id.row_badge)
    }
}
