package com.example.mytrip.data.remote

import com.google.gson.annotations.SerializedName

// --- Auth DTOs ---

data class LoginRequest(
    val email: String,
    val password: String
)

data class RegisterRequest(
    val fullName: String,
    val email: String,
    val password: String
)

data class AuthResponse(
    val token: String,
    val user: UserDto
)

data class UserDto(
    @SerializedName("user_id") val userId: Int,
    @SerializedName("full_name") val fullName: String,
    val email: String,
    @SerializedName("is_dark_mode") val isDarkMode: Boolean = false
)

// --- Places DTOs ---

data class PlaceDto(
    @SerializedName("place_id") val placeId: String,
    val name: String,
    val city: String,
    val category: String,
    @SerializedName("image_key") val imageKey: String? = null,
    @SerializedName("image_url") val imageUrl: String? = null,
    val rating: Double = 4.5,
    @SerializedName("x_ratio") val xRatio: Float = 0f,
    @SerializedName("y_ratio") val yRatio: Float = 0f,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val description: String = "",
    @SerializedName("is_favorite") val isFavorite: Boolean = false
)

data class ToggleFavoriteResponse(
    @SerializedName("place_id") val placeId: String,
    @SerializedName("is_favorite") val isFavorite: Boolean
)

data class ImportGooglePlaceRequest(
    val placeId: String,
    val name: String,
    val city: String,
    val category: String,
    val imageKey: String = "img_danang",
    val imageUrl: String? = null,
    val rating: Double = 4.5,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val description: String = ""
)

data class GooglePlaceSearchItemDto(
    val placeId: String,
    val googlePlaceId: String? = null,
    val name: String,
    val city: String,
    val address: String? = null,
    val category: String,
    val rating: Double = 4.5,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val imageUrl: String? = null,
    val description: String = ""
)

// --- Trips DTOs ---

data class TripSummaryDto(
    @SerializedName("trip_id") val tripId: Int,
    @SerializedName("user_id") val userId: Int = 0,
    val name: String,
    @SerializedName("cover_image_key") val coverImageKey: String? = "img_danang",
    @SerializedName("cover_image_url") val coverImageUrl: String? = null,
    @SerializedName("start_date") val startDate: String,
    val days: Int,
    val budget: Long,
    @SerializedName("total_spent") val totalSpent: Long = 0L,
    val companion: String = "Cặp đôi",
    @SerializedName("trip_kind") val tripKind: String = "Biển"
)

data class CreateTripRequest(
    val name: String,
    val coverImageKey: String,
    val coverImageUrl: String? = null,
    val startDate: String,
    val days: Int,
    val budget: Long,
    val companion: String,
    val tripKind: String,
    val autoGenerateChecklist: Boolean = true
)

data class UpdateTripRequest(
    val name: String,
    val coverImageKey: String,
    val coverImageUrl: String? = null,
    val startDate: String,
    val days: Int,
    val budget: Long,
    val companion: String,
    val tripKind: String
)

data class TripDetailResponse(
    val trip: TripSummaryDto,
    val stops: List<TripStopDto> = emptyList(),
    val expenses: List<TripExpenseDto> = emptyList(),
    val packingList: List<TripPackingDto> = emptyList(),
    val notes: List<TripNoteDto> = emptyList(),
    val memories: List<TripMemoryDto> = emptyList()
)

data class TripStopDto(
    @SerializedName("stop_id") val stopId: Int,
    @SerializedName("day_number") val dayNumber: Int,
    @SerializedName("place_id") val placeId: String
)

data class TripExpenseDto(
    @SerializedName("expense_id") val expenseId: Int,
    val name: String,
    val amount: Long,
    val category: String
)

data class TripPackingDto(
    @SerializedName("packing_id") val packingId: Int,
    val category: String,
    val title: String,
    @SerializedName("is_checked") val isChecked: Boolean
)

data class TripNoteDto(
    @SerializedName("note_id") val noteId: Int,
    val content: String,
    @SerializedName("note_date") val noteDate: String
)

data class TripMemoryDto(
    @SerializedName("memory_id") val memoryId: Int,
    @SerializedName("source_type") val sourceType: String,
    @SerializedName("image_key") val imageKey: String? = null,
    @SerializedName("image_uri") val imageUri: String? = null
)

data class AddStopRequest(
    val dayNumber: Int,
    val placeId: String
)

data class AddExpenseRequest(
    val name: String,
    val amount: Long,
    val category: String
)

data class AddPackingRequest(
    val title: String,
    val category: String
)

data class AddNoteRequest(
    val content: String
)

data class AddMemoryRequest(
    val sourceType: String,
    val imageKey: String? = null,
    val imageUri: String? = null
)

// --- Direct Google Maps Platform API DTOs ---

data class GoogleTextSearchResponse(
    val status: String = "",
    @SerializedName("error_message") val errorMessage: String? = null,
    val results: List<GooglePlaceResult> = emptyList()
)

data class GooglePlaceResult(
    @SerializedName("place_id") val placeId: String = "",
    val name: String = "",
    @SerializedName("formatted_address") val formattedAddress: String? = null,
    val rating: Double? = null,
    val types: List<String>? = null,
    val geometry: GoogleGeometry? = null,
    val photos: List<GooglePhoto>? = null
)

data class GoogleGeometry(
    val location: GoogleLatLng? = null
)

data class GoogleLatLng(
    val lat: Double = 0.0,
    val lng: Double = 0.0
)

data class GooglePhoto(
    @SerializedName("photo_reference") val photoReference: String = ""
)

data class GoogleDirectionsResponse(
    val status: String = "",
    @SerializedName("error_message") val errorMessage: String? = null,
    val routes: List<GoogleRoute> = emptyList()
)

data class GoogleRoute(
    val summary: String? = null,
    @SerializedName("overview_polyline") val overviewPolyline: GooglePolyline? = null,
    val legs: List<GoogleLeg> = emptyList()
)

data class GooglePolyline(
    val points: String = ""
)

data class GoogleLeg(
    val distance: GoogleTextValue? = null,
    val duration: GoogleTextValue? = null
)

data class GoogleTextValue(
    val text: String = "",
    val value: Int = 0
)

data class BackendDirectionsResponse(
    val summary: String = "",
    val overviewPolyline: String = "",
    val totalDistanceMeters: Int = 0,
    val totalDurationSeconds: Int = 0
)
