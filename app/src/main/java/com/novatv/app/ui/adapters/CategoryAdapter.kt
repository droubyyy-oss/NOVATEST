package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.novatv.app.R
import com.novatv.app.databinding.ItemCategoryBinding

data class CategoryRow(
    val id: String,
    val title: String,
    val count: Int
)

class CategoryAdapter(
    private var items: List<CategoryRow>,
    private val onSelect: (CategoryRow) -> Unit
) : RecyclerView.Adapter<CategoryAdapter.VH>() {

    var selectedId: String = items.firstOrNull()?.id ?: ""
        private set

    class VH(val b: ItemCategoryBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(newItems: List<CategoryRow>, selectId: String? = null) {
        items = newItems
        if (selectId != null) selectedId = selectId
        notifyDataSetChanged()
    }

    fun setSelected(id: String) {
        selectedId = id
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemCategoryBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = items[position]
        holder.b.tvCategoryName.text = row.title
        holder.b.tvCategoryCount.text = row.count.toString()
        val selected = row.id == selectedId
        holder.b.categoryItemRoot.setBackgroundResource(
            if (selected) R.drawable.bg_category_selected else R.drawable.bg_category_normal
        )
        holder.b.categoryItemRoot.setOnClickListener {
            selectedId = row.id
            notifyDataSetChanged()
            onSelect(row)
        }
    }
}
