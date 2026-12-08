package com.novatv.app.ui.mobile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.MediaItem

class MediaListAdapter(
    private var items: List<MediaItem>,
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<MediaListAdapter.VH>() {

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val image: ImageView = v.findViewById(R.id.listImage)
        val title: TextView = v.findViewById(R.id.listTitle)
        val sub: TextView = v.findViewById(R.id.listSub)
        val meta: TextView = v.findViewById(R.id.listMeta)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media_list, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.image.load(item.imageUrl) { crossfade(true) }
        holder.title.text = item.title
        holder.sub.text = item.subtitle
        holder.meta.text = "★ ${item.rating} • ${item.year}"
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount() = items.size

    fun update(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }
}
