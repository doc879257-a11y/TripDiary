package com.example.mytrip.adapter

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mytrip.R
import com.example.mytrip.databinding.ItemPackingHeaderBinding
import com.example.mytrip.databinding.ItemPackingItemBinding
import com.example.mytrip.model.PackingItem

sealed class PackingListEntry {
    data class Header(
        val category: String,
        val checkedCount: Int,
        val totalCount: Int
    ) : PackingListEntry()

    data class Item(
        val originalIndex: Int,
        val packingItem: PackingItem
    ) : PackingListEntry()
}

class PackingAdapter(
    private val onToggleClick: (Int) -> Unit
) : ListAdapter<PackingListEntry, RecyclerView.ViewHolder>(DiffCallback()) {

    inner class HeaderViewHolder(val binding: ItemPackingHeaderBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: PackingListEntry.Header) {
            binding.tvCategoryTitle.text = entry.category
            binding.tvCategoryCount.text = "${entry.checkedCount}/${entry.totalCount}"
        }
    }

    inner class ItemViewHolder(val binding: ItemPackingItemBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(entry: PackingListEntry.Item) {
            val item = entry.packingItem
            val context = binding.root.context
            binding.tvPackingTitle.text = item.title

            if (item.isChecked) {
                binding.layoutPackingItemRoot.setBackgroundResource(R.drawable.bg_chip_active)
                binding.ivCheckedIcon.visibility = View.VISIBLE
                binding.tvUncheckedDot.visibility = View.GONE
                binding.tvPackingTitle.paintFlags =
                    binding.tvPackingTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
                binding.tvPackingTitle.setTextColor(ContextCompat.getColor(context, R.color.sea_dark))
            } else {
                binding.layoutPackingItemRoot.setBackgroundResource(R.drawable.bg_input_field)
                binding.ivCheckedIcon.visibility = View.GONE
                binding.tvUncheckedDot.visibility = View.VISIBLE
                binding.tvPackingTitle.paintFlags =
                    binding.tvPackingTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
                binding.tvPackingTitle.setTextColor(ContextCompat.getColor(context, R.color.ink_dark))
            }

            binding.root.setOnClickListener {
                onToggleClick(entry.originalIndex)
            }
        }
    }

    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is PackingListEntry.Header -> VIEW_TYPE_HEADER
        is PackingListEntry.Item -> VIEW_TYPE_ITEM
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_HEADER -> {
                val binding = ItemPackingHeaderBinding.inflate(inflater, parent, false)
                HeaderViewHolder(binding)
            }
            VIEW_TYPE_ITEM -> {
                val binding = ItemPackingItemBinding.inflate(inflater, parent, false)
                ItemViewHolder(binding)
            }
            else -> throw IllegalArgumentException("Unknown viewType: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val entry = getItem(position)) {
            is PackingListEntry.Header -> (holder as HeaderViewHolder).bind(entry)
            is PackingListEntry.Item -> (holder as ItemViewHolder).bind(entry)
        }
    }

    class DiffCallback : DiffUtil.ItemCallback<PackingListEntry>() {
        override fun areItemsTheSame(
            oldItem: PackingListEntry,
            newItem: PackingListEntry
        ): Boolean = when {
            oldItem is PackingListEntry.Header && newItem is PackingListEntry.Header ->
                oldItem.category == newItem.category
            oldItem is PackingListEntry.Item && newItem is PackingListEntry.Item ->
                oldItem.originalIndex == newItem.originalIndex
            else -> false
        }

        override fun areContentsTheSame(
            oldItem: PackingListEntry,
            newItem: PackingListEntry
        ): Boolean = oldItem == newItem
    }

    companion object {
        private const val VIEW_TYPE_HEADER = 0
        private const val VIEW_TYPE_ITEM = 1
    }
}
