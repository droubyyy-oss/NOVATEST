package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.MediaItem
import com.novatv.app.databinding.ItemChannelBinding

class ChannelAdapter(
    private var items: List<MediaItem>,
    private var favUrls: Set<String> = emptySet(),
    private val onSelect: (MediaItem) -> Unit
) : RecyclerView.Adapter<ChannelAdapter.VH>() {

    private var selectedUrl: String = ""

    class VH(val b: ItemChannelBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(newItems: List<MediaItem>, favs: Set<String> = favUrls) {
        items = newItems
        favUrls = favs
        notifyDataSetChanged()
    }

    fun updateFavs(favs: Set<String>) {
        favUrls = favs
        notifyDataSetChanged()
    }

    fun setSelectedUrl(url: String) {
        selectedUrl = url
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemChannelBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val ch = items[position]
        holder.b.tvChannelNumber.text = (position + 1).toString()
        holder.b.tvChannelName.text = ch.title
        holder.b.imgChannelIcon.load(ch.imageUrl.ifBlank { null }) {
            crossfade(true)
            placeholder(R.drawable.ic_placeholder_logo_padded)
            error(R.drawable.ic_placeholder_logo_padded)
        }
        val isFav = favUrls.contains(ch.streamUrl.ifBlank { ch.pageUrl })
        holder.b.ivChannelFavIndicator.visibility = if (isFav) View.VISIBLE else View.GONE
        val isSelected = selectedUrl.isNotBlank() && selectedUrl == ch.streamUrl
        holder.b.channelItemRoot.setBackgroundResource(
            if (isSelected) R.drawable.bg_channel_selected else R.drawable.bg_channel_normal
        )
        holder.b.channelItemRoot.setOnClickListener {
            selectedUrl = ch.streamUrl
            notifyDataSetChanged()
            onSelect(ch)
        }
    }
}
