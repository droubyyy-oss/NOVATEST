package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.MediaItem
import com.novatv.app.databinding.ItemChannelBinding

private const val STATE = "state"

class ChannelAdapter(
    private var items: List<MediaItem>,
    private var favUrls: Set<String> = emptySet(),
    private val onLongPress: (MediaItem) -> Unit = {},
    /** again = the channel was already the one playing (second press). */
    private val onSelect: (MediaItem, Boolean) -> Unit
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
        notifyItemRangeChanged(0, itemCount, STATE)
    }

    fun setSelectedUrl(url: String) {
        selectedUrl = url
        notifyItemRangeChanged(0, itemCount, STATE)
    }

    fun positionOf(url: String) = items.indexOfFirst { it.streamUrl == url }

    // Payload updates reuse the same row view, so the remote's focus never jumps away.
    override fun onBindViewHolder(holder: VH, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) { onBindViewHolder(holder, position); return }
        paint(holder, items[position])
    }

    private fun paint(holder: VH, ch: MediaItem) {
        val isFav = favUrls.contains(ch.streamUrl.ifBlank { ch.pageUrl })
        holder.b.ivChannelFavIndicator.visibility = if (isFav) View.VISIBLE else View.GONE
        val isSelected = selectedUrl.isNotBlank() && selectedUrl == ch.streamUrl
        holder.b.channelItemRoot.setBackgroundResource(
            if (isSelected) R.drawable.bg_channel_selected else R.drawable.bg_channel_normal
        )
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
        paint(holder, ch)
        holder.b.channelItemRoot.setOnClickListener {
            val again = selectedUrl.isNotBlank() && selectedUrl == ch.streamUrl
            onSelect(ch, again)
        }
        holder.b.channelItemRoot.setOnLongClickListener { onLongPress(ch); true }
    }
}
