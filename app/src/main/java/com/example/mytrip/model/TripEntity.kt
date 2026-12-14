package com.example.mytrip.model

import androidx.room.Entity
import androidx.room.PrimaryKey

data class Expense(
    val name: String,
    val amount: Long,
    val category: String // "Ăn uống", "Di chuyển", "Lưu trú", "Vé & tham quan", "Khác"
)

data class PackingItem(
    val category: String, // "Giấy tờ", "Quần áo", "Đồ cá nhân", "Điện tử"
    val title: String,
    val isChecked: Boolean = false
)

data class TripNote(
    val content: String,
    val date: String
)

data class UserProfile(
    val name: String,
    val email: String
)

@Entity(tableName = "trips_table")
data class TripEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val coverImageResId: Int,
    val coverImageUrl: String? = null,
    val startDate: String, // yyyy-MM-dd
    val days: Int,
    val budget: Long,
    val companion: String,
    val tripKind: String,
    val plan: List<List<String>> = emptyList(),
    val expenses: List<Expense> = emptyList(),
    val packingList: List<PackingItem> = emptyList(),
    val notes: List<TripNote> = emptyList(),
    val memories: List<Int> = emptyList(),
    val customMemoryUris: List<String> = emptyList(),
    val remoteId: Int? = null,
    val isSynced: Boolean = false
)
