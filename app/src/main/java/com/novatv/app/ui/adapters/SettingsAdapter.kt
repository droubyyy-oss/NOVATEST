package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.novatv.app.R
import com.novatv.app.databinding.ItemSettingBinding

data class SettingRow(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconRes: Int,
    val badgeText: String? = null,
    val badgeActive: Boolean = false,
    val isNew: Boolean = false
)

class SettingsAdapter(
    private var items: List<SettingRow>,
    private val onClick: (SettingRow) -> Unit
) : RecyclerView.Adapter<SettingsAdapter.VH>() {

    class VH(val b: ItemSettingBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(newItems: List<SettingRow>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemSettingBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = items[position]
        holder.b.tvSettingTitle.text = row.title
        holder.b.tvSettingSubtitle.text = row.subtitle
        holder.b.imgSettingIcon.setImageResource(row.iconRes)
        holder.b.tvSettingNewBadge.visibility = if (row.isNew) View.VISIBLE else View.GONE
        if (!row.badgeText.isNullOrBlank()) {
            holder.b.tvSettingBadge.visibility = View.VISIBLE
            holder.b.tvSettingBadge.text = row.badgeText
            holder.b.tvSettingBadge.setBackgroundResource(
                if (row.badgeActive) R.drawable.bg_badge_connected else R.drawable.bg_classic_red_selected
            )
        } else {
            holder.b.tvSettingBadge.visibility = View.GONE
        }
        holder.b.settingItemRoot.setOnClickListener { onClick(row) }
    }
}
