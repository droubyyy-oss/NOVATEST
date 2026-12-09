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
        holder.b.tvSearchCategory.text = listOf(item.source, item.category, item.year).filter { it.isNotBlank() }.joinToString(" • ")
        holder.b.tvSearchTypeBadge.text = when (item.type) {
            ContentType.LIVE, ContentType.SPORT -> "مباشر"
            ContentType.SERIES -> "مسلسل"
            ContentType.KIDS -> "أطفال"
            ContentType.MOVIE -> "فيلم"
        }
        holder.b.imgSearchThumb.load(item.imageUrl.ifBlank { null }) {
            crossfade(true)
            placeholder(R.drawable.ic_placeholder_logo_padded)
            error(R.drawable.ic_placeholder_logo_padded)
        }
        holder.b.root.setOnClickListener { onClick(item) }
    }
}
