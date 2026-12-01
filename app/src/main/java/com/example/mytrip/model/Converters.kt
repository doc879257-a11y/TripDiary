package com.example.mytrip.model

import androidx.room.TypeConverter
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

class Converters {

    private val gson = Gson()

    @TypeConverter
    fun fromPlanList(value: List<List<String>>?): String {
        return gson.toJson(value ?: emptyList<List<String>>())
    }

    @TypeConverter
    fun toPlanList(value: String?): List<List<String>> {
        if (value.isNullOrBlank()) return emptyList()
        val type = object : TypeToken<List<List<String>>>() {}.type
        return gson.fromJson(value, type) ?: emptyList()
    }

    @TypeConverter
    fun fromExpenseList(value: List<Expense>?): String {
        return gson.toJson(value ?: emptyList<Expense>())
    }

    @TypeConverter
    fun toExpenseList(value: String?): List<Expense> {
        if (value.isNullOrBlank()) return emptyList()
        val type = object : TypeToken<List<Expense>>() {}.type
        return gson.fromJson(value, type) ?: emptyList()
    }

    @TypeConverter
    fun fromPackingList(value: List<PackingItem>?): String {
        return gson.toJson(value ?: emptyList<PackingItem>())
    }

    @TypeConverter
    fun toPackingList(value: String?): List<PackingItem> {
        if (value.isNullOrBlank()) return emptyList()
        val type = object : TypeToken<List<PackingItem>>() {}.type
        return gson.fromJson(value, type) ?: emptyList()
    }

    @TypeConverter
    fun fromNoteList(value: List<TripNote>?): String {
        return gson.toJson(value ?: emptyList<TripNote>())
    }

    @TypeConverter
    fun toNoteList(value: String?): List<TripNote> {
        if (value.isNullOrBlank()) return emptyList()
        val type = object : TypeToken<List<TripNote>>() {}.type
        return gson.fromJson(value, type) ?: emptyList()
    }

    @TypeConverter
    fun fromIntList(value: List<Int>?): String {
        return gson.toJson(value ?: emptyList<Int>())
    }

    @TypeConverter
    fun toIntList(value: String?): List<Int> {
        if (value.isNullOrBlank()) return emptyList()
        val type = object : TypeToken<List<Int>>() {}.type
        return gson.fromJson(value, type) ?: emptyList()
    }

    @TypeConverter
    fun fromStringList(value: List<String>?): String {
        return gson.toJson(value ?: emptyList<String>())
    }

    @TypeConverter
    fun toStringList(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        val type = object : TypeToken<List<String>>() {}.type
        return gson.fromJson(value, type) ?: emptyList()
    }
}
