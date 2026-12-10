package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.novatv.app.R
import com.novatv.app.data.ContentType
import com.novatv.app.data.MediaItem
import com.novatv.app.databinding.ItemSearchResultBinding

class SearchResultAdapter(
    private val onClick: (MediaItem) -> Unit
) : RecyclerView.Adapter<SearchResultAdapter.VH>() {

    private var items: List<MediaItem> = emptyList()

    class VH(val b: ItemSearchResultBinding) : RecyclerView.ViewHolder(b.root)

    fun submitList(newItems: List<MediaItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemSearchResultBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.b.tvSearchTitle.text = item.title
        holder.b.tvSearchCategory.text = listOf(item.year.takeIf { it != "LIVE" }.orEmpty(), item.source).filter { it.isNotBlank() }.joinToString(" • ")
        holder.b.tvSearchTypeBadge.text = when (item.type) {
            ContentType.LIVE, ContentType.SPORT -> "مباشر"
            ContentType.SERIES -> "مسلسل"
            ContentType.KIDS -> "أطفال"
            ContentType.MOVIE -> "فيلم"
        }
        // channel logos are square and should not be cropped; posters fill the card
        val isLive = item.type == ContentType.LIVE || item.type == ContentType.SPORT
        holder.b.imgSearchThumb.ratio = if (isLive) 0.75f else 1.5f
        holder.b.imgSearchThumb.scaleType = if (isLive) android.widget.ImageView.ScaleType.FIT_CENTER
            else android.widget.ImageView.ScaleType.CENTER_CROP
        holder.b.imgSearchThumb.setPadding(if (isLive) 16 else 0, if (isLive) 16 else 0, if (isLive) 16 else 0, if (isLive) 16 else 0)
        holder.b.imgSearchThumb.load(item.imageUrl.ifBlank { null }) {
            crossfade(true)
            placeholder(R.drawable.ic_placeholder_logo_padded)
            error(R.drawable.ic_placeholder_logo_padded)
        }
        holder.b.root.setOnClickListener { onClick(item) }
    }
}
