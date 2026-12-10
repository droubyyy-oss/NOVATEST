package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.ContentType
import com.novatv.app.data.MediaItem
import com.novatv.app.databinding.ItemPosterBinding
import java.util.Locale

/** Horizontal poster cards for the home rows. */
class PosterAdapter(
    private val items: List<MediaItem>,
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<PosterAdapter.VH>() {

    class VH(val b: ItemPosterBinding) : RecyclerView.ViewHolder(b.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemPosterBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.b.tvPosterTitle.text = item.title
        holder.b.tvPosterMeta.text = listOf(item.year, item.source)
            .filter { it.isNotBlank() && it != "LIVE" }
            .joinToString(" • ")
        val badge = when {
            item.type == ContentType.LIVE -> "LIVE"
            item.rating > 0.0 -> String.format(Locale.US, "★ %.1f", item.rating)
            else -> null
        }
        holder.b.tvPosterBadge.visibility = if (badge == null) View.GONE else View.VISIBLE
        holder.b.tvPosterBadge.text = badge.orEmpty()
        holder.b.imgPoster.load(item.imageUrl.ifBlank { null }) {
            crossfade(!com.novatv.app.data.UiPrefs.reduceMotion(holder.itemView.context))
            placeholder(R.drawable.ic_placeholder_logo_padded)
            error(R.drawable.ic_placeholder_logo_padded)
        }
        holder.b.posterRoot.setOnClickListener { onClick(item) }
    }
}
