package com.example.mytrip.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Retrofit interface gọi trực tiếp tới Google Maps Platform (Places API & Directions API).
 */
interface GoogleMapsApiService {

    @GET("place/textsearch/json")
    suspend fun textSearchPlaces(
        @Query("query") query: String,
        @Query("language") language: String = "vi",
        @Query("key") apiKey: String
    ): GoogleTextSearchResponse

    @GET("directions/json")
    suspend fun getDirections(
        @Query("origin") origin: String,
        @Query("destination") destination: String,
        @Query("waypoints") waypoints: String? = null,
        @Query("mode") mode: String = "driving",
        @Query("language") language: String = "vi",
        @Query("key") apiKey: String
    ): GoogleDirectionsResponse
}
