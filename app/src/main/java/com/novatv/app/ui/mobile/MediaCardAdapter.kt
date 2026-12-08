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

class MediaCardAdapter(
    private val items: List<MediaItem>,
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<MediaCardAdapter.VH>() {

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val image: ImageView = v.findViewById(R.id.cardImage)
        val title: TextView = v.findViewById(R.id.cardTitle)
        val sub: TextView = v.findViewById(R.id.cardSub)
        val badge: TextView = v.findViewById(R.id.cardBadge)
        val rating: TextView = v.findViewById(R.id.cardRating)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_media_card, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.image.load(item.imageUrl) { crossfade(true) }
        holder.title.text = item.title
        holder.sub.text = item.subtitle
        holder.rating.text = "★ ${item.rating}"
        holder.badge.text = when (item.type) {
            ContentType.LIVE -> "LIVE"
            ContentType.SPORT -> "SPORT"
            ContentType.SERIES -> "SERIES"
            ContentType.KIDS -> "KIDS"
            ContentType.MOVIE -> "HD"
        }
        holder.itemView.setOnClickListener { onClick(item) }
    }

    override fun getItemCount() = items.size
}
