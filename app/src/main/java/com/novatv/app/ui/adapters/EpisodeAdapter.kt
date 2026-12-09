package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.EpisodeItem
import com.novatv.app.databinding.ItemEpisodeCardBinding
import java.util.Locale

class EpisodeAdapter(
    private var items: List<EpisodeItem>,
    private val onClick: (EpisodeItem) -> Unit
) : RecyclerView.Adapter<EpisodeAdapter.VH>() {

    class VH(val b: ItemEpisodeCardBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(newItems: List<EpisodeItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemEpisodeCardBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ep = items[position]
        holder.b.tvEpisodeTitle.text = ep.title
        holder.b.tvEpisodeBadge.text = String.format(Locale.US, "E%02d", ep.episodeNumber)
        holder.b.imgEpisodeThumb.load(ep.posterUrl.ifBlank { null }) {
            crossfade(true)
            placeholder(R.drawable.ic_placeholder_logo_padded)
            error(R.drawable.ic_placeholder_logo_padded)
        }
        holder.b.root.setOnClickListener { onClick(ep) }
    }
}
