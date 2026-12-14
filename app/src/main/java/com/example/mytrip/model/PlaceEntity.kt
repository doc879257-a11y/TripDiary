package com.example.mytrip.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "places_table")
data class PlaceEntity(
    @PrimaryKey val id: String,
    val name: String,
    val city: String,
    val category: String, // "Thăm quan", "Biển", "Ăn uống", "Lưu trú"
    val imageResId: Int,
    val imageUrl: String? = null,
    val rating: Double,
    val xRatio: Float = 0f,
    val yRatio: Float = 0f,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String? = null,
    val description: String,
    val isFavorite: Boolean = false,
    val isFromGoogle: Boolean = false
)
