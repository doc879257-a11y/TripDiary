package com.example.mytrip.adapter

import android.graphics.Color
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.mytrip.R
import com.example.mytrip.databinding.ItemTripHorizontalBinding
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository

internal fun bindTripStatusBadge(badge: TextView, status: String) {
    badge.text = status
    when (status) {
        "Sắp đi" -> {
            badge.setBackgroundResource(R.drawable.bg_badge_sun)
            badge.setTextColor(Color.parseColor("#0B2A3A"))
        }
        "Đang đi" -> {
            badge.setBackgroundResource(R.drawable.bg_badge_sea)
            badge.setTextColor(ContextCompat.getColor(badge.context, R.color.white))
        }
        else -> {
            badge.setBackgroundResource(R.drawable.bg_badge_ok)
            badge.setTextColor(ContextCompat.getColor(badge.context, R.color.white))
        }
    }
}

class TripHorizontalAdapter(
    private val onTripClick: (TripEntity) -> Unit
) : ListAdapter<TripEntity, TripHorizontalAdapter.TripViewHolder>(TripDiffCallback()) {

    inner class TripViewHolder(
        private val binding: ItemTripHorizontalBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(trip: TripEntity) {
            val endDate = TripRepository.addDays(trip.startDate, (trip.days - 1).coerceAtLeast(0))
            val startVi = TripRepository.formatDateVi(trip.startDate)
            val endVi = TripRepository.formatDateVi(endDate)

            with(binding) {
                if (!trip.coverImageUrl.isNullOrBlank()) {
                    ivCover.load(trip.coverImageUrl) {
                        crossfade(true)
                        placeholder(trip.coverImageResId)
                        error(trip.coverImageResId)
                    }
                } else {
                    ivCover.setImageResource(trip.coverImageResId)
                }
                bindTripStatusBadge(tvStatusBadge, TripRepository.getTripStatus(trip))
                tvTripKind.text = "${trip.tripKind} • ${trip.companion}"
                tvTripName.text = trip.name
                tvTripDates.text = "$startVi - $endVi · ${trip.days} ngày"
                tvTripBudget.text = "Ngân sách: ${TripRepository.formatMoney(trip.budget)}"
                root.setOnClickListener { onTripClick(trip) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TripViewHolder {
        val binding = ItemTripHorizontalBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return TripViewHolder(binding)
    }

    override fun onBindViewHolder(holder: TripViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class TripDiffCallback : DiffUtil.ItemCallback<TripEntity>() {
        override fun areItemsTheSame(oldItem: TripEntity, newItem: TripEntity): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: TripEntity, newItem: TripEntity): Boolean {
            return oldItem == newItem
        }
    }
}
