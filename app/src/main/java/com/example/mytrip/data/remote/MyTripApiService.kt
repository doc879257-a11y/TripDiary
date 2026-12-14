package com.example.mytrip.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface MyTripApiService {

    // --- Auth ---
    @POST("auth/login")
    suspend fun login(@Body request: LoginRequest): AuthResponse

    @POST("auth/register")
    suspend fun register(@Body request: RegisterRequest): AuthResponse

    @POST("auth/reset-sample-data")
    suspend fun resetSampleData(): Map<String, Any>

    // --- Places ---
    @GET("places")
    suspend fun getPlaces(
        @Query("category") category: String? = null,
        @Query("search") search: String? = null,
        @Query("onlyFavorites") onlyFavorites: Boolean = false
    ): List<PlaceDto>

    @POST("places/{placeId}/favorite")
    suspend fun toggleFavorite(@Path("placeId") placeId: String): ToggleFavoriteResponse

    // --- Google Places & Directions Proxy on Backend ---
    @GET("google/places/search")
    suspend fun searchGooglePlacesViaBackend(@Query("q") query: String): List<GooglePlaceSearchItemDto>

    @POST("google/places/import")
    suspend fun importGooglePlace(@Body request: ImportGooglePlaceRequest): PlaceDto

    @GET("google/directions")
    suspend fun getDirectionsViaBackend(
        @Query("origin") origin: String,
        @Query("destination") destination: String,
        @Query("waypoints") waypoints: String? = null,
        @Query("mode") mode: String = "driving"
    ): BackendDirectionsResponse

    // --- Trips ---
    @GET("trips")
    suspend fun getTrips(@Query("status") status: String = "Tất cả"): List<TripSummaryDto>

    @GET("trips/{tripId}")
    suspend fun getTripDetail(@Path("tripId") tripId: Int): TripDetailResponse

    @POST("trips")
    suspend fun createTrip(@Body request: CreateTripRequest): TripSummaryDto

    @PUT("trips/{tripId}")
    suspend fun updateTrip(
        @Path("tripId") tripId: Int,
        @Body request: UpdateTripRequest
    ): TripSummaryDto

    @DELETE("trips/{tripId}")
    suspend fun deleteTrip(@Path("tripId") tripId: Int): Map<String, Any>

    // --- Trip Sub-resources ---
    @POST("trips/{tripId}/stops")
    suspend fun addStop(
        @Path("tripId") tripId: Int,
        @Body request: AddStopRequest
    ): Map<String, Any>

    @POST("trips/{tripId}/expenses")
    suspend fun addExpense(
        @Path("tripId") tripId: Int,
        @Body request: AddExpenseRequest
    ): TripExpenseDto

    @POST("trips/{tripId}/packing")
    suspend fun addPackingItem(
        @Path("tripId") tripId: Int,
        @Body request: AddPackingRequest
    ): TripPackingDto

    @PATCH("trips/packing/{packingId}/toggle")
    suspend fun togglePackingItem(@Path("packingId") packingId: Int): TripPackingDto

    @POST("trips/{tripId}/notes")
    suspend fun addNote(
        @Path("tripId") tripId: Int,
        @Body request: AddNoteRequest
    ): TripNoteDto

    @POST("trips/{tripId}/memories")
    suspend fun addMemory(
        @Path("tripId") tripId: Int,
        @Body request: AddMemoryRequest
    ): TripMemoryDto
}
