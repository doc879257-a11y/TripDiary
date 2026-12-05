package com.example.mytrip.adapter

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.mytrip.databinding.ItemExpenseBinding
import com.example.mytrip.model.Expense
import com.example.mytrip.repository.TripRepository

data class ExpenseRow(
    val index: Int,
    val expense: Expense
)

class ExpenseAdapter(
    private val onDeleteClick: (Int) -> Unit
) : ListAdapter<ExpenseRow, ExpenseAdapter.ViewHolder>(ExpenseDiffCallback()) {

    inner class ViewHolder(val binding: ItemExpenseBinding) :
        RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemExpenseBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val row = getItem(position)
        val expense = row.expense
        with(holder.binding) {
            tvExpenseName.text = expense.name
            tvExpenseCategory.text = expense.category
            tvExpenseAmount.text = TripRepository.formatMoney(expense.amount)
            btnDeleteExpense.setOnClickListener {
                onDeleteClick(row.index)
            }
        }
    }

    class ExpenseDiffCallback : DiffUtil.ItemCallback<ExpenseRow>() {
        override fun areItemsTheSame(oldItem: ExpenseRow, newItem: ExpenseRow): Boolean {
            return oldItem.index == newItem.index
        }

        override fun areContentsTheSame(oldItem: ExpenseRow, newItem: ExpenseRow): Boolean {
            return oldItem == newItem
        }
    }
}
