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

class MediaGridAdapter(
    private var items: List<MediaItem>,
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<MediaGridAdapter.VH>() {

    fun update(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    class VH(v: View) : RecyclerView.ViewHolder(v) {
        val image: ImageView = v.findViewById(R.id.cardImage)
        val title: TextView = v.findViewById(R.id.cardTitle)
        val meta: TextView = v.findViewById(R.id.cardMeta)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media_card, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        holder.meta.text = listOf(item.category, item.year).filter { it.isNotBlank() && it != "مباشر" }.joinToString(" • ").ifBlank { item.subtitle }
        holder.image.load(item.imageUrl) { crossfade(true) }
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size
}
