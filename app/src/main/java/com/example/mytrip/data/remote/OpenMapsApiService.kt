package com.example.mytrip.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Path
import retrofit2.http.Query

// --- 1. Photon API by Komoot (Tìm kiếm địa điểm OSM siêu nhanh <300ms, miễn phí 100%) ---

data class PhotonResponse(
    val features: List<PhotonFeatureDto> = emptyList()
)

data class PhotonFeatureDto(
    val geometry: PhotonGeometryDto? = null,
    val properties: PhotonPropertiesDto? = null
)

data class PhotonGeometryDto(
    val coordinates: List<Double> = emptyList() // [lon, lat]
)

data class PhotonPropertiesDto(
    @SerializedName("osm_id") val osmId: Long = 0L,
    val name: String? = null,
    val housenumber: String? = null,
    val street: String? = null,
    val district: String? = null,
    val city: String? = null,
    val county: String? = null,
    val state: String? = null,
    val country: String? = null,
    @SerializedName("osm_key") val osmKey: String? = null,
    @SerializedName("osm_value") val osmValue: String? = null
)

interface PhotonApiService {
    @GET("api/")
    suspend fun searchPlaces(
        @Query("q") query: String,
        @Query("limit") limit: Int = 6,
        @Query("lat") lat: Double = 16.0544,
        @Query("lon") lon: Double = 108.2022
    ): PhotonResponse
}

// --- 2. OpenStreetMap Nominatim (Fallback tìm kiếm địa điểm) ---

data class NominatimPlaceDto(
    @SerializedName("place_id") val placeId: Long = 0L,
    @SerializedName("osm_id") val osmId: Long = 0L,
    val name: String? = null,
    @SerializedName("display_name") val displayName: String = "",
    val lat: String = "0",
    val lon: String = "0",
    @SerializedName("class") val osmClass: String? = null,
    val type: String? = null,
    val address: NominatimAddressDto? = null
)

data class NominatimAddressDto(
    val city: String? = null,
    val town: String? = null,
    val village: String? = null,
    val county: String? = null,
    val state: String? = null,
    val country: String? = null
)

interface NominatimApiService {
    @GET("search")
    suspend fun searchPlaces(
        @Query("q") query: String,
        @Query("format") format: String = "json",
        @Query("addressdetails") addressDetails: Int = 1,
        @Query("limit") limit: Int = 6,
        @Query("accept-language") acceptLanguage: String = "vi"
    ): List<NominatimPlaceDto>
}

// --- 3. Wikipedia & Wikimedia Commons API (Lấy ảnh thật + mô tả 100% miễn phí) ---

data class WikiQueryResponse(
    val query: WikiQueryBody? = null
)

data class WikiQueryBody(
    val pages: Map<String, WikiPageDto>? = null
)

data class WikiPageDto(
    val title: String? = null,
    val extract: String? = null,
    val thumbnail: WikiThumbnailDto? = null,
    @SerializedName("imageinfo") val imageInfo: List<WikimediaImageInfoDto>? = null
)

data class WikiThumbnailDto(
    val source: String? = null
)

data class WikimediaImageInfoDto(
    @SerializedName("thumburl") val thumbUrl: String? = null,
    val url: String? = null
)

interface WikipediaApiService {
    @GET("w/api.php")
    suspend fun searchPlaceInfo(
        @Query("action") action: String = "query",
        @Query("generator") generator: String = "search",
        @Query("gsrsearch") search: String,
        @Query("gsrlimit") limit: Int = 1,
        @Query("prop") prop: String = "pageimages|extracts",
        @Query("exintro") exIntro: Int = 1,
        @Query("explaintext") exPlainText: Int = 1,
        @Query("exsentences") exSentences: Int = 2,
        @Query("piprop") piProp: String = "thumbnail",
        @Query("pithumbsize") piThumbSize: Int = 640,
        @Query("format") format: String = "json"
    ): WikiQueryResponse
}

interface WikimediaCommonsApiService {
    @GET("w/api.php")
    suspend fun searchPlacePhoto(
        @Query("action") action: String = "query",
        @Query("generator") generator: String = "search",
        @Query("gsrnamespace") namespace: Int = 6,
        @Query("gsrsearch") search: String,
        @Query("gsrlimit") limit: Int = 4,
        @Query("prop") prop: String = "imageinfo",
        @Query("iiprop") iiProp: String = "url",
        @Query("iiurlwidth") width: Int = 640,
        @Query("format") format: String = "json"
    ): WikiQueryResponse

    @GET("w/api.php")
    suspend fun searchPhotosNearCoordinates(
        @Query("action") action: String = "query",
        @Query("generator") generator: String = "geosearch",
        @Query("ggscoord") coords: String,
        @Query("ggsradius") radius: Int = 5000,
        @Query("ggsnamespace") namespace: Int = 6,
        @Query("ggslimit") limit: Int = 8,
        @Query("prop") prop: String = "imageinfo",
        @Query("iiprop") iiProp: String = "url",
        @Query("iiurlwidth") width: Int = 640,
        @Query("format") format: String = "json"
    ): WikiQueryResponse
}

// --- 4. OSRM Public Routing API (Vẽ đường đi thực tế 100% miễn phí) ---

data class OsrmRouteResponse(
    val code: String = "",
    val routes: List<OsrmRouteDto> = emptyList()
)

data class OsrmRouteDto(
    val geometry: String = "",
    val distance: Double = 0.0,
    val duration: Double = 0.0
)

interface OsrmApiService {
    @GET("route/v1/driving/{coordinates}")
    suspend fun getDrivingRoute(
        @Path("coordinates", encoded = true) coordinates: String,
        @Query("overview") overview: String = "full",
        @Query("geometries") geometries: String = "polyline"
    ): OsrmRouteResponse
}
