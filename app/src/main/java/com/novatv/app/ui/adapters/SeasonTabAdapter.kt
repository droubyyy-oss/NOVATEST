package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.novatv.app.R
import com.novatv.app.databinding.ItemSeasonTabBinding

private const val SEL = "sel"

class SeasonTabAdapter(
    private var seasons: List<Int>,
    private val onSelect: (Int) -> Unit
) : RecyclerView.Adapter<SeasonTabAdapter.VH>() {

    private var selectedSeason: Int = seasons.firstOrNull() ?: 1

    class VH(val b: ItemSeasonTabBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(newSeasons: List<Int>) {
        seasons = newSeasons
        if (selectedSeason !in newSeasons) selectedSeason = newSeasons.firstOrNull() ?: 1
        notifyDataSetChanged()
    }

    fun select(season: Int) {
        selectedSeason = season
        notifyItemRangeChanged(0, itemCount, SEL)
    }

    override fun onBindViewHolder(holder: VH, position: Int, payloads: MutableList<Any>) {
        if (payloads.isEmpty()) { onBindViewHolder(holder, position); return }
        paint(holder, seasons[position] == selectedSeason)
    }

    private fun paint(holder: VH, isSelected: Boolean) {
        holder.b.seasonIndicator.visibility = View.GONE
        holder.b.seasonTabRoot.setBackgroundResource(
            if (isSelected) R.drawable.bg_aj_season_active else R.drawable.bg_pill_button
        )
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val b = ItemSeasonTabBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return VH(b)
    }

    override fun getItemCount(): Int = seasons.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val s = seasons[position]
        val isSelected = s == selectedSeason
        holder.b.tvSeasonName.text = "الجزء $s"
        paint(holder, isSelected)
        holder.b.seasonTabRoot.setOnClickListener {
            // Payload update keeps the remote's focus on this tab.
            select(s)
            onSelect(s)
        }
    }
}
