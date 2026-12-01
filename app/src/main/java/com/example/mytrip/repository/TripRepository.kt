package com.example.mytrip.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.mytrip.data.local.AppDatabase
import com.example.mytrip.data.local.PlaceDao
import com.example.mytrip.data.local.TripDao
import com.example.mytrip.model.Expense
import com.example.mytrip.model.PackingItem
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.model.TripNote
import com.example.mytrip.model.UserProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TripRepository private constructor(
    private val placeDao: PlaceDao,
    private val tripDao: TripDao,
    appContext: Context
) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    val allPlaces: Flow<List<PlaceEntity>> = placeDao.getAllPlaces().map { list ->
        list.map { place ->
            val resolvedRes = AppDatabase.resolvePlaceImageRes(place.id, place.imageResId)
            if (place.imageResId == resolvedRes) place else place.copy(imageResId = resolvedRes)
        }
    }

    val favoritePlaces: Flow<List<PlaceEntity>> = placeDao.getFavoritePlaces().map { list ->
        list.map { place ->
            val resolvedRes = AppDatabase.resolvePlaceImageRes(place.id, place.imageResId)
            if (place.imageResId == resolvedRes) place else place.copy(imageResId = resolvedRes)
        }
    }

    val allTrips: Flow<List<TripEntity>> = tripDao.getAllTrips().map { list ->
        list.map { sanitizeTripResources(it) }
    }

    fun getTripById(tripId: Int): Flow<TripEntity?> = tripDao.getTripById(tripId).map { trip ->
        trip?.let { sanitizeTripResources(it) }
    }

    suspend fun getTripByIdOnce(tripId: Int): TripEntity? =
        tripDao.getTripByIdOnce(tripId)?.let { sanitizeTripResources(it) }

    private fun sanitizeTripResources(trip: TripEntity): TripEntity {
        val resolvedCover = AppDatabase.resolveTripCoverImageRes(trip)
        val resolvedMemories = AppDatabase.resolveTripMemories(trip)
        return if (trip.coverImageResId == resolvedCover && trip.memories == resolvedMemories) {
            trip
        } else {
            trip.copy(coverImageResId = resolvedCover, memories = resolvedMemories)
        }
    }

    suspend fun ensureSeeded() {
        val canonicalPlaces = AppDatabase.seedPlaces()
        if (placeDao.countPlaces() == 0) {
            placeDao.insertAll(canonicalPlaces)
        } else {
            canonicalPlaces.forEach { place ->
                placeDao.updateImageRes(place.id, place.imageResId)
            }
        }
        if (tripDao.countTrips() == 0) {
            tripDao.insertAllTrips(AppDatabase.seedTrips())
        } else {
            listOf(1, 2, 3).forEach { id ->
                val existing = tripDao.getTripByIdOnce(id)
                if (existing != null) {
                    val fixed = sanitizeTripResources(existing)
                    if (fixed != existing) {
                        tripDao.updateTrip(fixed)
                    }
                }
            }
        }
    }

    suspend fun insertTrip(trip: TripEntity): Long {
        val normalized = normalizeTripPlan(trip)
        return tripDao.insertTrip(normalized)
    }

    suspend fun updateTrip(trip: TripEntity) {
        val normalized = normalizeTripPlan(trip)
        tripDao.updateTrip(normalized)
    }

    suspend fun deleteTrip(trip: TripEntity) {
        tripDao.deleteTrip(trip)
    }

    suspend fun updateFavorite(placeId: String, isFav: Boolean) {
        placeDao.updateFavorite(placeId, isFav)
    }

    suspend fun addStopToTrip(tripId: Int, dayIndex: Int, placeId: String): Boolean {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return false
        val normalized = normalizeTripPlan(trip)
        if (dayIndex !in normalized.plan.indices) return false

        val mutablePlan = normalized.plan.map { it.toMutableList() }.toMutableList()
        if (mutablePlan[dayIndex].contains(placeId)) {
            return false
        }
        mutablePlan[dayIndex].add(placeId)
        tripDao.updateTrip(normalized.copy(plan = mutablePlan.map { it.toList() }))
        return true
    }

    suspend fun removeStopFromTrip(tripId: Int, dayIndex: Int, stopIndex: Int) {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        if (dayIndex !in trip.plan.indices) return
        val dayStops = trip.plan[dayIndex].toMutableList()
        if (stopIndex !in dayStops.indices) return

        dayStops.removeAt(stopIndex)
        val mutablePlan = trip.plan.map { it.toMutableList() }.toMutableList()
        mutablePlan[dayIndex] = dayStops
        tripDao.updateTrip(trip.copy(plan = mutablePlan.map { it.toList() }))
    }

    suspend fun addExpense(tripId: Int, expense: Expense) {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = trip.expenses + expense
        tripDao.updateTrip(trip.copy(expenses = updated))
    }

    suspend fun removeExpense(tripId: Int, expenseIndex: Int) {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        if (expenseIndex !in trip.expenses.indices) return
        val updated = trip.expenses.toMutableList().apply { removeAt(expenseIndex) }
        tripDao.updateTrip(trip.copy(expenses = updated))
    }

    suspend fun togglePackingItem(tripId: Int, itemIndex: Int) {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        if (itemIndex !in trip.packingList.indices) return
        val updated = trip.packingList.mapIndexed { idx, item ->
            if (idx == itemIndex) item.copy(isChecked = !item.isChecked) else item
        }
        tripDao.updateTrip(trip.copy(packingList = updated))
    }

    suspend fun addPackingItem(tripId: Int, title: String, category: String = "Đồ cá nhân") {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = trip.packingList + PackingItem(category = category, title = trimmed, isChecked = false)
        tripDao.updateTrip(trip.copy(packingList = updated))
    }

    suspend fun addNote(tripId: Int, content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = listOf(TripNote(content = trimmed, date = todayString())) + trip.notes
        tripDao.updateTrip(trip.copy(notes = updated))
    }

    suspend fun removeNote(tripId: Int, noteIndex: Int) {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        if (noteIndex !in trip.notes.indices) return
        val updated = trip.notes.toMutableList().apply { removeAt(noteIndex) }
        tripDao.updateTrip(trip.copy(notes = updated))
    }

    suspend fun addMemoryPhoto(tripId: Int, imageResId: Int) {
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = listOf(imageResId) + trip.memories
        tripDao.updateTrip(trip.copy(memories = updated))
    }

    suspend fun addMemoryUri(tripId: Int, uriString: String) {
        if (uriString.isBlank()) return
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = listOf(uriString) + trip.customMemoryUris
        tripDao.updateTrip(trip.copy(customMemoryUris = updated))
    }

    suspend fun resetData() {
        placeDao.deleteAll()
        placeDao.upsertAll(AppDatabase.seedPlaces())
        tripDao.deleteAll()
        tripDao.insertAllTrips(AppDatabase.seedTrips())
    }

    private fun normalizeTripPlan(trip: TripEntity): TripEntity {
        val targetDays = trip.days.coerceIn(1, 14)
        val mutablePlan = trip.plan.map { it.toList() }.toMutableList()
        while (mutablePlan.size < targetDays) {
            mutablePlan.add(emptyList())
        }
        val trimmedPlan = mutablePlan.take(targetDays)
        return trip.copy(days = targetDays, plan = trimmedPlan)
    }

    // --- User Session & Dark Mode Preferences ---

    fun getUser(): UserProfile {
        val name = prefs.getString(KEY_USER_NAME, "Minh Anh") ?: "Minh Anh"
        val email = prefs.getString(KEY_USER_EMAIL, "demo@mytrip.vn") ?: "demo@mytrip.vn"
        return UserProfile(name = name, email = email)
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_LOGGED_IN, false)

    fun saveUser(name: String, email: String) {
        prefs.edit()
            .putString(KEY_USER_NAME, name.trim())
            .putString(KEY_USER_EMAIL, email.trim())
            .putBoolean(KEY_LOGGED_IN, true)
            .apply()
    }

    fun logout() {
        prefs.edit()
            .putBoolean(KEY_LOGGED_IN, false)
            .apply()
    }

    fun isDarkMode(): Boolean = prefs.getBoolean(KEY_DARK_MODE, false)

    fun setDarkMode(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_DARK_MODE, enabled)
            .apply()
    }

    companion object {
        const val EXTRA_TRIP_ID = "EXTRA_TRIP_ID"
        const val EXTRA_INITIAL_TAB = "EXTRA_INITIAL_TAB"

        private const val PREF_NAME = "mytrip_prefs"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_LOGGED_IN = "is_logged_in"
        private const val KEY_DARK_MODE = "is_dark_mode"

        val EXPENSE_CATEGORIES = listOf(
            "Ăn uống",
            "Di chuyển",
            "Lưu trú",
            "Vé & tham quan",
            "Khác"
        )

        val PACKING_CATEGORIES = listOf(
            "Giấy tờ",
            "Quần áo",
            "Đồ cá nhân",
            "Điện tử"
        )

        @Volatile
        private var INSTANCE: TripRepository? = null

        fun getInstance(context: Context): TripRepository {
            return INSTANCE ?: synchronized(this) {
                val appContext = context.applicationContext
                val db = AppDatabase.getDatabase(appContext)
                val instance = TripRepository(db.placeDao(), db.tripDao(), appContext)
                INSTANCE = instance
                instance
            }
        }

        fun generatePackingList(kind: String): List<PackingItem> =
            AppDatabase.generatePackingList(kind)

        fun getTripStatus(trip: TripEntity): String {
            val today = todayString()
            val endDate = addDays(trip.startDate, (trip.days - 1).coerceAtLeast(0))
            return when {
                today < trip.startDate -> "Sắp đi"
                today <= endDate -> "Đang đi"
                else -> "Đã đi"
            }
        }

        fun getTotalSpent(trip: TripEntity): Long = trip.expenses.sumOf { it.amount }

        fun formatMoney(amount: Long): String {
            val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
                groupingSeparator = '.'
            }
            val formatter = DecimalFormat("#,###", symbols)
            return "${formatter.format(amount)}₫"
        }

        fun formatDateVi(yyyyMmDd: String): String {
            val parts = yyyyMmDd.split("-")
            return if (parts.size == 3) {
                "${parts[2]}/${parts[1]}/${parts[0]}"
            } else {
                yyyyMmDd
            }
        }

        fun addDays(yyyyMmDd: String, daysToAdd: Int): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return try {
                val date = sdf.parse(yyyyMmDd) ?: Date()
                val cal = Calendar.getInstance()
                cal.time = date
                cal.add(Calendar.DAY_OF_YEAR, daysToAdd)
                sdf.format(cal.time)
            } catch (_: Exception) {
                yyyyMmDd
            }
        }

        fun todayString(): String {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            return sdf.format(Date())
        }
    }
}
