package com.example.mytrip.adapter

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.mytrip.R
import com.example.mytrip.databinding.ItemPlaceGridBinding
import com.example.mytrip.model.PlaceEntity

class PlaceListAdapter(
    private val onPlaceClick: (PlaceEntity) -> Unit,
    private val onHeartClick: (PlaceEntity) -> Unit
) : ListAdapter<PlaceEntity, PlaceListAdapter.PlaceViewHolder>(PlaceDiffCallback()) {

    inner class PlaceViewHolder(
        private val binding: ItemPlaceGridBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(place: PlaceEntity) {
            val context = binding.root.context
            val heartColor = ContextCompat.getColor(
                context,
                if (place.isFavorite) R.color.status_bad else R.color.muted_gray
            )

            with(binding) {
                if (!place.imageUrl.isNullOrBlank()) {
                    ivPlaceImage.load(place.imageUrl) {
                        crossfade(true)
                        placeholder(place.imageResId)
                        error(place.imageResId)
                    }
                } else {
                    ivPlaceImage.setImageResource(place.imageResId)
                }
                tvRating.text = "★ ${place.rating}"
                tvPlaceName.text = place.name
                tvPlaceMeta.text = if (place.isFromGoogle && !place.address.isNullOrBlank()) {
                    place.address
                } else {
                    "${place.city} · ${place.category}"
                }
                ivHeart.setImageResource(
                    if (place.isFavorite) R.drawable.ic_heart_filled else R.drawable.ic_heart
                )
                ImageViewCompat.setImageTintList(ivHeart, ColorStateList.valueOf(heartColor))

                btnHeart.setOnClickListener { onHeartClick(place) }
                root.setOnClickListener { onPlaceClick(place) }
            }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaceViewHolder {
        val binding = ItemPlaceGridBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PlaceViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PlaceViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class PlaceDiffCallback : DiffUtil.ItemCallback<PlaceEntity>() {
        override fun areItemsTheSame(oldItem: PlaceEntity, newItem: PlaceEntity): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: PlaceEntity, newItem: PlaceEntity): Boolean {
            return oldItem == newItem
        }
    }
}
