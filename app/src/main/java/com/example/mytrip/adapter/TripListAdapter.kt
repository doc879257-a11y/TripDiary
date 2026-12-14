package com.example.mytrip.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.mytrip.databinding.ItemTripVerticalBinding
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository

class TripListAdapter(
    private val onTripClick: (TripEntity) -> Unit,
    private val onDeleteClick: (TripEntity) -> Unit
) : ListAdapter<TripEntity, TripListAdapter.TripViewHolder>(TripDiffCallback()) {

    inner class TripViewHolder(
        private val binding: ItemTripVerticalBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(trip: TripEntity) {
            val nights = (trip.days - 1).coerceAtLeast(0)
            val endDate = TripRepository.addDays(trip.startDate, nights)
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
                tvTripName.text = trip.name
                tvTripSubtitle.text = "${trip.tripKind} · ${trip.companion}"
                tvTripDates.text = "${trip.companion} · $startVi – $endVi (${trip.days}N${nights}Đ)"
                tvTripBudget.text = TripRepository.formatMoney(trip.budget)

                btnDelete.setOnClickListener { onDeleteClick(trip) }
                root.setOnClickListener { onTripClick(trip) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TripViewHolder {
        val binding = ItemTripVerticalBinding.inflate(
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
