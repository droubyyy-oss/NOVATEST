package com.novatv.app.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.novatv.app.data.Review
import com.novatv.app.databinding.ItemReviewBinding
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ReviewsAdapter(private var items: List<Review>) : RecyclerView.Adapter<ReviewsAdapter.VH>() {

    class VH(val b: ItemReviewBinding) : RecyclerView.ViewHolder(b.root)

    fun submit(list: List<Review>) {
        items = list
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(ItemReviewBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val r = items[position]
        holder.b.tvReviewAvatar.text = r.name.trim().take(1).uppercase()
        holder.b.tvReviewName.text = r.name
        holder.b.tvReviewDate.text = if (r.createdAt > 0)
            SimpleDateFormat("d MMM yyyy", Locale("ar")).format(Date(r.createdAt)) else ""
        holder.b.tvReviewStars.text = "${stars(r.rating)}  ${formatRating(r.rating)}"
        holder.b.tvReviewComment.text = r.comment.ifBlank { "—" }
    }

    companion object {
        /** e.g. 3.5 -> ★★★⯪☆ */
        fun stars(rating: Float): String {
            val full = rating.toInt().coerceIn(0, 5)
            val half = (rating - full) >= 0.5f && full < 5
            val empty = 5 - full - if (half) 1 else 0
            return "★".repeat(full) + (if (half) "⯪" else "") + "☆".repeat(empty)
        }

        fun formatRating(r: Float): String = if (r % 1f == 0f) r.toInt().toString() else String.format(Locale.US, "%.1f", r)
    }
}
