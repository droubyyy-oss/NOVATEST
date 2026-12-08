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

class HeroAdapter(
    private val items: List<MediaItem>,
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<HeroAdapter.VH>() {

    inner class VH(v: View) : RecyclerView.ViewHolder(v) {
        val image: ImageView = v.findViewById(R.id.heroImage)
        val title: TextView = v.findViewById(R.id.heroTitle)
        val meta: TextView = v.findViewById(R.id.heroMeta)
        val desc: TextView = v.findViewById(R.id.heroDesc)
        val badge: TextView = v.findViewById(R.id.heroBadge)
        val btnPlay: TextView = v.findViewById(R.id.btnHeroPlay)
        val btnInfo: TextView = v.findViewById(R.id.btnHeroInfo)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context).inflate(R.layout.item_hero, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.image.load(item.backdropUrl) { crossfade(true) }
        holder.title.text = item.title
        holder.meta.text = "${item.subtitle}   •   ★ ${item.rating}   •   ${item.year}"
        holder.desc.text = item.description
        holder.badge.text = when (item.type.name) { "LIVE" -> "مباشر" ; "SPORT" -> "رياضة" else -> "مميز" }
        holder.itemView.setOnClickListener { onClick(item) }
        holder.btnPlay.setOnClickListener { onClick(item) }
        holder.btnInfo.setOnClickListener { onClick(item) }
    }

    override fun getItemCount() = items.size
}
