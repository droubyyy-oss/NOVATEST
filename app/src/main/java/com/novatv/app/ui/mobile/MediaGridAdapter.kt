package com.novatv.app.ui.mobile

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.ContentType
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
        val sub: TextView = v.findViewById(R.id.cardSub)
        val badge: TextView = v.findViewById(R.id.cardBadge)
        val rating: TextView = v.findViewById(R.id.cardRating)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media_card, parent, false)
        val lp = v.layoutParams
        if (lp is ViewGroup.MarginLayoutParams) {
            lp.width = ViewGroup.LayoutParams.MATCH_PARENT
            v.layoutParams = lp
        }
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.title.text = item.title
        val meta = listOf(item.category, item.year).filter { it.isNotBlank() && it != "مباشر" && it != "LIVE" }.joinToString(" • ")
        holder.sub.text = meta.ifBlank { item.subtitle }
        holder.rating.text = "⭐ "
        holder.badge.text = when (item.type) {
            ContentType.LIVE -> "LIVE"
            ContentType.SPORT -> "SPORT"
            ContentType.SERIES -> "SERIES"
            ContentType.KIDS -> "KIDS"
            ContentType.MOVIE -> "HD"
        }
        holder.image.load(item.imageUrl) { crossfade(true) }
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount(): Int = items.size
}
