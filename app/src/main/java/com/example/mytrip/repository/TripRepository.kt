package com.example.mytrip.repository

import android.content.Context
import android.content.SharedPreferences
import com.example.mytrip.R
import com.example.mytrip.data.local.AppDatabase
import com.example.mytrip.data.local.PlaceDao
import com.example.mytrip.data.local.TripDao
import com.example.mytrip.data.remote.AddExpenseRequest
import com.example.mytrip.data.remote.AddMemoryRequest
import com.example.mytrip.data.remote.AddNoteRequest
import com.example.mytrip.data.remote.AddPackingRequest
import com.example.mytrip.data.remote.AddStopRequest
import com.example.mytrip.data.remote.CreateTripRequest
import com.example.mytrip.data.remote.ImportGooglePlaceRequest
import com.example.mytrip.data.remote.LoginRequest
import com.example.mytrip.data.remote.MyTripApiService
import com.example.mytrip.data.remote.PolylineDecoder
import com.example.mytrip.data.remote.RegisterRequest
import com.example.mytrip.data.remote.RetrofitClient
import com.example.mytrip.data.remote.UpdateTripRequest
import com.example.mytrip.model.Expense
import com.example.mytrip.model.PackingItem
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.model.TripNote
import com.example.mytrip.model.UserProfile
import com.google.gson.JsonParser
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import org.osmdroid.util.GeoPoint
import retrofit2.HttpException
import java.io.IOException
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class RouteDirectionsResult(
    val points: List<GeoPoint>,
    val totalDistanceMeters: Int,
    val totalDurationSeconds: Int,
    val isFromRoutingApi: Boolean,
    val summary: String = ""
)

class TripRepository private constructor(
    private val placeDao: PlaceDao,
    private val tripDao: TripDao,
    private val appContext: Context
) {

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)

    private val backendApi: MyTripApiService
        get() = RetrofitClient.getBackendService(appContext)

    private val photonApi
        get() = RetrofitClient.getPhotonService()

    private val nominatimApi
        get() = RetrofitClient.getNominatimService()

    private val wikipediaApi
        get() = RetrofitClient.getWikipediaService()

    private val wikimediaCommonsApi
        get() = RetrofitClient.getWikimediaCommonsService()

    private val osrmApi
        get() = RetrofitClient.getOsrmService()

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
        // Không tự tạo 3 chuyến đi mẫu: mỗi tài khoản mới bắt đầu với 0 chuyến đi.
        if (placeDao.countPlaces() == 0 && !hasRemoteToken()) {
            placeDao.insertAll(AppDatabase.seedPlaces())
        }
    }

    // =========================================================================
    // XÁC THỰC CHẶT CHẼ VỚI SQL SERVER & CÔ LẬP DỮ LIỆU TỪNG TÀI KHOẢN
    // =========================================================================

    private fun hasRemoteToken(): Boolean = !RetrofitClient.getAuthToken(appContext).isNullOrBlank()

    private fun parseBackendError(e: HttpException, defaultMsg: String): String {
        return runCatching {
            val raw = e.response()?.errorBody()?.string().orEmpty()
            if (raw.isNotBlank()) {
                val obj = JsonParser.parseString(raw).asJsonObject
                obj.get("message")?.asString?.takeIf { it.isNotBlank() } ?: defaultMsg
            } else {
                defaultMsg
            }
        }.getOrDefault(defaultMsg)
    }

    suspend fun authenticate(
        email: String,
        password: String,
        fullName: String?,
        isRegisterMode: Boolean
    ): Pair<Boolean, String> {
        return try {
            val response = if (isRegisterMode) {
                backendApi.register(
                    RegisterRequest(
                        fullName = fullName.orEmpty().ifBlank { email.substringBefore("@") },
                        email = email,
                        password = password
                    )
                )
            } else {
                backendApi.login(LoginRequest(email = email, password = password))
            }
            RetrofitClient.saveAuthToken(appContext, response.token)
            saveUser(response.user.fullName, response.user.email)

            // Xóa sạch cache Room của tài khoản cũ để cô lập dữ liệu 100% theo tài khoản
            tripDao.deleteAll()
            placeDao.deleteAll()

            // Kéo đúng dữ liệu chuyến đi & địa điểm của tài khoản này từ SQL Server
            syncFromRemote()

            val okMsg = if (isRegisterMode) {
                "Đăng ký thành công! Chào mừng ${response.user.fullName}"
            } else {
                "Đăng nhập thành công! Xin chào ${response.user.fullName}"
            }
            true to okMsg
        } catch (e: HttpException) {
            RetrofitClient.saveAuthToken(appContext, null)
            val fallback = when (e.code()) {
                401 -> "Email hoặc mật khẩu không đúng."
                400, 409 -> "Email này đã được đăng ký hoặc thông tin chưa hợp lệ."
                else -> "Lỗi máy chủ (${e.code()})."
            }
            false to parseBackendError(e, fallback)
        } catch (_: IOException) {
            RetrofitClient.saveAuthToken(appContext, null)
            false to "Không thể kết nối máy chủ MyTrip. Hãy kiểm tra Backend đang chạy và đã nối cổng USB."
        } catch (e: Exception) {
            RetrofitClient.saveAuthToken(appContext, null)
            false to (e.message ?: "Đăng nhập thất bại, vui lòng thử lại.")
        }
    }

    suspend fun syncFromRemote(): Boolean {
        if (!hasRemoteToken()) return false
        return runCatching {
            val remotePlaces = backendApi.getPlaces()
            val mappedPlaces = remotePlaces.map { dto ->
                PlaceEntity(
                    id = dto.placeId,
                    name = dto.name,
                    city = dto.city,
                    category = dto.category,
                    imageResId = AppDatabase.keyToImageRes(dto.imageKey),
                    imageUrl = dto.imageUrl,
                    rating = dto.rating,
                    xRatio = dto.xRatio,
                    yRatio = dto.yRatio,
                    latitude = dto.latitude,
                    longitude = dto.longitude,
                    description = dto.description,
                    isFavorite = dto.isFavorite,
                    isFromGoogle = !dto.imageUrl.isNullOrBlank()
                )
            }
            placeDao.deleteAll()
            if (mappedPlaces.isNotEmpty()) {
                placeDao.upsertAll(mappedPlaces)
            }

            val remoteTrips = backendApi.getTrips()
            val mappedTrips = remoteTrips.map { summary ->
                val detail = runCatching { backendApi.getTripDetail(summary.tripId) }.getOrNull()
                val planDays = MutableList(summary.days.coerceIn(1, 14)) { mutableListOf<String>() }
                detail?.stops?.forEach { stop ->
                    val idx = (stop.dayNumber - 1)
                    if (idx in planDays.indices) {
                        planDays[idx].add(stop.placeId)
                    }
                }

                val memoriesRes = detail?.memories
                    ?.filter { it.sourceType == "SAMPLE" }
                    ?.map { AppDatabase.keyToImageRes(it.imageKey) }
                    .orEmpty()

                val customUris = detail?.memories
                    ?.filter { it.sourceType != "SAMPLE" && !it.imageUri.isNullOrBlank() }
                    ?.mapNotNull { it.imageUri }
                    .orEmpty()

                val resolvedCoverUrl = summary.coverImageUrl?.takeIf { it.isNotBlank() }
                    ?: withTimeoutOrNull(3000L) { fetchBestOnlinePhotoForQuery(summary.name) }

                TripEntity(
                    id = summary.tripId,
                    name = summary.name,
                    coverImageResId = AppDatabase.keyToImageRes(summary.coverImageKey),
                    coverImageUrl = resolvedCoverUrl,
                    startDate = summary.startDate.take(10),
                    days = summary.days.coerceIn(1, 14),
                    budget = summary.budget,
                    companion = summary.companion,
                    tripKind = summary.tripKind,
                    plan = planDays.map { it.toList() },
                    expenses = detail?.expenses?.map { Expense(it.name, it.amount, it.category) }.orEmpty(),
                    packingList = detail?.packingList?.map { PackingItem(it.category, it.title, it.isChecked) }.orEmpty(),
                    notes = detail?.notes?.map { TripNote(it.content, it.noteDate.take(10)) }.orEmpty(),
                    memories = memoriesRes,
                    customMemoryUris = customUris,
                    remoteId = summary.tripId,
                    isSynced = true
                )
            }

            // Luôn xóa trips cũ trong Room (tài khoản mới -> 0 chuyến đi!)
            tripDao.deleteAll()
            if (mappedTrips.isNotEmpty()) {
                tripDao.insertAllTrips(mappedTrips)
            }

            // Tự động làm giàu ảnh thực tế trực tuyến cho toàn bộ địa điểm chưa có URL ảnh
            enrichMissingPlacePhotos()
            true
        }.getOrDefault(false)
    }

    suspend fun enrichMissingPlacePhotos() {
        val missing = placeDao.getAllPlacesOnce().filter { it.imageUrl.isNullOrBlank() }
        if (missing.isEmpty()) return

        coroutineScope {
            missing.map { place ->
                async {
                    val photo = withTimeoutOrNull(3500L) {
                        fetchRealPhotoAndExtract(place.name).first
                            ?: if (place.latitude != null && place.longitude != null) {
                                fetchGeoPhotos(place.latitude, place.longitude).firstOrNull()
                            } else {
                                null
                            }
                            ?: fetchRealPhotoAndExtract(place.city).first
                    }
                    if (!photo.isNullOrBlank()) {
                        placeDao.updateImageUrl(place.id, photo)
                        if (hasRemoteToken()) {
                            runCatching {
                                backendApi.importGooglePlace(
                                    ImportGooglePlaceRequest(
                                        placeId = place.id,
                                        name = place.name,
                                        city = place.city,
                                        category = place.category,
                                        imageKey = AppDatabase.imageResToKey(place.imageResId),
                                        imageUrl = photo,
                                        rating = place.rating,
                                        latitude = place.latitude,
                                        longitude = place.longitude,
                                        description = place.description
                                    )
                                )
                            }
                        }
                    }
                }
            }.awaitAll()
        }
    }

    suspend fun fetchBestOnlinePhotoForQuery(query: String): String? {
        val clean = query.trim()
        if (clean.isEmpty()) return null
        val byName = withTimeoutOrNull(3000L) { fetchRealPhotoAndExtract(clean).first }
        if (!byName.isNullOrBlank()) return byName

        val firstFeature = withTimeoutOrNull(3000L) {
            runCatching { photonApi.searchPlaces(query = clean, limit = 1).features.firstOrNull() }.getOrNull()
        }
        val coords = firstFeature?.geometry?.coordinates.orEmpty()
        if (coords.size >= 2) {
            val geo = withTimeoutOrNull(3000L) { fetchGeoPhotos(coords[1], coords[0]).firstOrNull() }
            if (!geo.isNullOrBlank()) return geo
        }
        return null
    }

    suspend fun clearLocalUserData() {
        tripDao.deleteAll()
        placeDao.deleteAll()
    }

    // =========================================================================
    // TÌM KIẾM THÔNG MINH KIỂU GOOGLE + ẢNH THỰC TẾ 100% MIỄN PHÍ
    // =========================================================================

    suspend fun searchGooglePlaces(query: String): Result<List<PlaceEntity>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())

        return runCatching {
            val rawCandidates = mutableListOf<PlaceEntity>()
            val seenKeys = mutableSetOf<String>()

            // 1. Photon API (siêu nhanh <300ms, hỗ trợ gợi ý tên gần giống kiểu Google)
            val photonFeatures = withTimeoutOrNull(6000L) {
                runCatching { photonApi.searchPlaces(query = trimmed, limit = 10).features }.getOrNull()
            }.orEmpty()

            photonFeatures.forEachIndexed { idx, feature ->
                val props = feature.properties ?: return@forEachIndexed
                val coords = feature.geometry?.coordinates.orEmpty()
                val lon = coords.getOrNull(0)
                val lat = coords.getOrNull(1)
                val name = props.name?.takeIf { it.isNotBlank() } ?: trimmed

                val addressParts = listOfNotNull(
                    props.housenumber,
                    props.street,
                    props.district,
                    props.city,
                    props.state,
                    props.country
                ).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

                val fullAddress = addressParts.joinToString(", ").ifBlank { name }
                val city = props.city ?: props.state ?: props.county ?: props.country ?: "Việt Nam"
                val dedupKey = "${normalizeForSearch(name)}|${normalizeForSearch(city)}"
                if (!seenKeys.add(dedupKey)) return@forEachIndexed

                rawCandidates.add(
                    PlaceEntity(
                        id = "ph_${props.osmId}_$idx".take(50),
                        name = name,
                        city = city,
                        category = mapOsmValueToCategory(props.osmValue, props.osmKey),
                        imageResId = R.drawable.img_danang,
                        imageUrl = null,
                        rating = 4.6,
                        latitude = lat,
                        longitude = lon,
                        address = fullAddress,
                        description = fullAddress,
                        isFavorite = false,
                        isFromGoogle = true
                    )
                )
            }

            // 2. Bổ sung Nominatim khi Photon trả ít kết quả (hỗ trợ tốt tên tiếng Việt & gần giống)
            if (rawCandidates.size < 6) {
                val osmResults = withTimeoutOrNull(5000L) {
                    runCatching { nominatimApi.searchPlaces(query = trimmed, limit = 6) }.getOrNull()
                }.orEmpty()

                osmResults.forEach { osm ->
                    val rawName = osm.name?.takeIf { it.isNotBlank() }
                        ?: osm.displayName.substringBefore(",").trim().ifBlank { trimmed }
                    val city = osm.address?.city
                        ?: osm.address?.town
                        ?: osm.address?.state
                        ?: osm.address?.country
                        ?: "Việt Nam"
                    val dedupKey = "${normalizeForSearch(rawName)}|${normalizeForSearch(city)}"
                    if (!seenKeys.add(dedupKey)) return@forEach

                    rawCandidates.add(
                        PlaceEntity(
                            id = "osm_${osm.placeId}".take(50),
                            name = rawName,
                            city = city,
                            category = mapOsmValueToCategory(osm.type, osm.osmClass),
                            imageResId = R.drawable.img_danang,
                            imageUrl = null,
                            rating = 4.6,
                            latitude = osm.lat.toDoubleOrNull(),
                            longitude = osm.lon.toDoubleOrNull(),
                            address = osm.displayName,
                            description = osm.displayName.ifBlank { "$rawName - $city" },
                            isFavorite = false,
                            isFromGoogle = true
                        )
                    )
                }
            }

            if (rawCandidates.isEmpty()) return@runCatching emptyList()

            // Sắp xếp theo độ phù hợp giống Google (khớp chính xác -> khớp đầu từ -> gần giống không dấu)
            val normQuery = normalizeForSearch(trimmed)
            val rankedCandidates = rawCandidates.sortedBy { place ->
                val normName = normalizeForSearch(place.name)
                val normAddr = normalizeForSearch(place.address.orEmpty())
                when {
                    normName == normQuery -> 0
                    normName.startsWith(normQuery) -> 1
                    normName.contains(normQuery) -> 2
                    normAddr.contains(normQuery) -> 3
                    else -> 4
                }
            }.take(8)

            // 3. Lấy ảnh thật & mô tả: Wikipedia VI -> Wikimedia Commons theo tên -> Geosearch theo tọa độ GPS
            val firstWithCoords = rankedCandidates.firstOrNull { it.latitude != null && it.longitude != null }
            val geoPhotoPool = if (firstWithCoords != null) {
                withTimeoutOrNull(3500L) {
                    fetchGeoPhotos(firstWithCoords.latitude!!, firstWithCoords.longitude!!)
                }.orEmpty()
            } else {
                emptyList()
            }

            val sharedQueryPhotos = withTimeoutOrNull(3500L) {
                fetchCommonsPhotoList(trimmed)
            }.orEmpty()

            val sharedWiki = withTimeoutOrNull(3000L) {
                fetchRealPhotoAndExtract(trimmed)
            }

            coroutineScope {
                rankedCandidates.mapIndexed { idx, candidate ->
                    async {
                        val enriched = withTimeoutOrNull(3000L) {
                            fetchRealPhotoAndExtract(candidate.name)
                        }
                        val localGeoPhoto = if (enriched?.first == null && candidate.latitude != null && candidate.longitude != null) {
                            geoPhotoPool.getOrNull(idx)
                                ?: withTimeoutOrNull(2500L) {
                                    fetchGeoPhotos(candidate.latitude, candidate.longitude).firstOrNull()
                                }
                        } else {
                            null
                        }

                        val bestPhoto = enriched?.first
                            ?: localGeoPhoto
                            ?: sharedQueryPhotos.getOrNull(idx)
                            ?: sharedWiki?.first
                            ?: geoPhotoPool.firstOrNull()

                        val bestDesc = enriched?.second?.takeIf { it.isNotBlank() }
                            ?: candidate.address?.takeIf { it.isNotBlank() }
                            ?: candidate.description

                        candidate.copy(
                            imageUrl = bestPhoto,
                            description = bestDesc
                        )
                    }
                }.awaitAll()
            }
        }
    }

    private fun normalizeForSearch(text: String): String {
        val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed
            .replace("\\p{InCombiningDiacriticalMarks}+".toRegex(), "")
            .replace("đ", "d")
            .trim()
    }

    private fun isValidPhotoUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val lower = url.lowercase(Locale.US)
        return (lower.contains(".jpg") || lower.contains(".jpeg") || lower.contains(".png") || lower.contains(".webp")) &&
            !lower.contains(".svg") && !lower.contains("flag_of_") && !lower.contains("map_")
    }

    private suspend fun fetchGeoPhotos(lat: Double, lon: Double): List<String> {
        val coords = String.format(Locale.US, "%.5f|%.5f", lat, lon)
        val pages = runCatching {
            wikimediaCommonsApi.searchPhotosNearCoordinates(coords = coords)
                .query?.pages?.values.orEmpty()
        }.getOrDefault(emptyList())

        return pages.mapNotNull { page ->
            val info = page.imageInfo?.firstOrNull()
            val url = info?.thumbUrl ?: info?.url
            if (isValidPhotoUrl(url)) url else null
        }.distinct()
    }

    private suspend fun fetchCommonsPhotoList(keyword: String): List<String> {
        val pages = runCatching {
            wikimediaCommonsApi.searchPlacePhoto(search = keyword, limit = 6)
                .query?.pages?.values.orEmpty()
        }.getOrDefault(emptyList())

        return pages.mapNotNull { page ->
            val info = page.imageInfo?.firstOrNull()
            val url = info?.thumbUrl ?: info?.url
            if (isValidPhotoUrl(url)) url else null
        }.distinct()
    }

    private suspend fun fetchRealPhotoAndExtract(keyword: String): Pair<String?, String?> {
        val wikiPage = runCatching {
            wikipediaApi.searchPlaceInfo(search = keyword)
                .query?.pages?.values?.firstOrNull()
        }.getOrNull()

        val wikiThumb = wikiPage?.thumbnail?.source?.takeIf { isValidPhotoUrl(it) }
        val wikiExtract = wikiPage?.extract?.takeIf { it.isNotBlank() }
        if (!wikiThumb.isNullOrBlank()) {
            return wikiThumb to wikiExtract
        }

        val commonsImg = fetchCommonsPhotoList(keyword).firstOrNull()
        return commonsImg to wikiExtract
    }

    private fun mapOsmValueToCategory(osmValue: String?, osmKey: String?): String = when {
        osmValue in setOf("restaurant", "cafe", "fast_food", "food_court", "bakery", "bar") -> "Ăn uống"
        osmValue in setOf("hotel", "hostel", "guest_house", "motel", "resort") -> "Lưu trú"
        osmValue in setOf("beach", "bay", "coastline", "island") -> "Biển"
        osmKey == "amenity" -> "Ăn uống"
        else -> "Thăm quan"
    }

    suspend fun saveDiscoveredPlace(place: PlaceEntity) {
        placeDao.upsertPlace(place)
        if (hasRemoteToken()) {
            runCatching {
                backendApi.importGooglePlace(
                    ImportGooglePlaceRequest(
                        placeId = place.id,
                        name = place.name,
                        city = place.city,
                        category = place.category,
                        imageKey = AppDatabase.imageResToKey(place.imageResId),
                        imageUrl = place.imageUrl,
                        rating = place.rating,
                        latitude = place.latitude,
                        longitude = place.longitude,
                        description = place.description
                    )
                )
            }
        }
    }

    // =========================================================================
    // OSRM ROUTING API (Vẽ đường đi thực tế theo đường phố - 100% miễn phí)
    // =========================================================================

    suspend fun fetchRouteDirections(stops: List<PlaceEntity>): RouteDirectionsResult {
        val validStops = stops.filter { it.latitude != null && it.longitude != null }
        val fallbackPoints = validStops.map { GeoPoint(it.latitude!!, it.longitude!!) }

        if (validStops.size < 2) {
            return RouteDirectionsResult(
                points = fallbackPoints,
                totalDistanceMeters = 0,
                totalDurationSeconds = 0,
                isFromRoutingApi = false
            )
        }

        val coordinates = validStops.joinToString(";") { "${it.longitude},${it.latitude}" }

        val osrmResult = runCatching {
            val resp = osrmApi.getDrivingRoute(coordinates = coordinates)
            val route = resp.routes.firstOrNull()
            if (resp.code.equals("Ok", ignoreCase = true) && route != null && route.geometry.isNotBlank()) {
                RouteDirectionsResult(
                    points = PolylineDecoder.decode(route.geometry),
                    totalDistanceMeters = route.distance.toInt(),
                    totalDurationSeconds = route.duration.toInt(),
                    isFromRoutingApi = true,
                    summary = "Lộ trình OSRM"
                )
            } else {
                null
            }
        }.getOrNull()

        if (osrmResult != null) return osrmResult

        return RouteDirectionsResult(
            points = fallbackPoints,
            totalDistanceMeters = 0,
            totalDurationSeconds = 0,
            isFromRoutingApi = false
        )
    }

    // =========================================================================
    // CRUD ROOM + ĐỒNG BỘ SQL SERVER (LƯU TRỮ RIÊNG THEO TÀI KHOẢN)
    // =========================================================================

    suspend fun insertTrip(trip: TripEntity): Long {
        val autoCoverUrl = trip.coverImageUrl?.takeIf { it.isNotBlank() }
            ?: withTimeoutOrNull(3500L) { fetchBestOnlinePhotoForQuery(trip.name) }
        val normalized = normalizeTripPlan(trip.copy(coverImageUrl = autoCoverUrl))
        val localId = tripDao.insertTrip(normalized)

        if (hasRemoteToken()) {
            runCatching {
                val created = backendApi.createTrip(
                    CreateTripRequest(
                        name = normalized.name,
                        coverImageKey = AppDatabase.imageResToKey(normalized.coverImageResId),
                        coverImageUrl = normalized.coverImageUrl,
                        startDate = normalized.startDate,
                        days = normalized.days,
                        budget = normalized.budget,
                        companion = normalized.companion,
                        tripKind = normalized.tripKind,
                        autoGenerateChecklist = normalized.packingList.isNotEmpty()
                    )
                )
                tripDao.updateTrip(
                    normalized.copy(
                        id = localId.toInt(),
                        remoteId = created.tripId,
                        isSynced = true
                    )
                )
            }
        }
        return localId
    }

    suspend fun updateTrip(trip: TripEntity) {
        val resolvedCoverUrl = trip.coverImageUrl?.takeIf { it.isNotBlank() }
            ?: withTimeoutOrNull(3000L) { fetchBestOnlinePhotoForQuery(trip.name) }
        val normalized = normalizeTripPlan(trip.copy(coverImageUrl = resolvedCoverUrl))
        tripDao.updateTrip(normalized)

        val remoteId = normalized.remoteId ?: normalized.id
        if (hasRemoteToken()) {
            runCatching {
                backendApi.updateTrip(
                    remoteId,
                    UpdateTripRequest(
                        name = normalized.name,
                        coverImageKey = AppDatabase.imageResToKey(normalized.coverImageResId),
                        coverImageUrl = normalized.coverImageUrl,
                        startDate = normalized.startDate,
                        days = normalized.days,
                        budget = normalized.budget,
                        companion = normalized.companion,
                        tripKind = normalized.tripKind
                    )
                )
                tripDao.updateTrip(normalized.copy(isSynced = true))
            }
        }
    }

    suspend fun deleteTrip(trip: TripEntity) {
        tripDao.deleteTrip(trip)
        val remoteId = trip.remoteId ?: trip.id
        if (hasRemoteToken()) {
            runCatching { backendApi.deleteTrip(remoteId) }
        }
    }

    suspend fun updateFavorite(placeId: String, isFav: Boolean) {
        placeDao.updateFavorite(placeId, isFav)
        if (hasRemoteToken()) {
            runCatching { backendApi.toggleFavorite(placeId) }
        }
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

        if (hasRemoteToken()) {
            val remoteId = normalized.remoteId ?: normalized.id
            runCatching {
                backendApi.addStop(remoteId, AddStopRequest(dayNumber = dayIndex + 1, placeId = placeId))
            }
        }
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

        if (hasRemoteToken()) {
            val remoteId = trip.remoteId ?: trip.id
            runCatching {
                backendApi.addExpense(
                    remoteId,
                    AddExpenseRequest(expense.name, expense.amount, expense.category)
                )
            }
        }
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

        if (hasRemoteToken()) {
            val remoteId = trip.remoteId ?: trip.id
            runCatching { backendApi.addPackingItem(remoteId, AddPackingRequest(trimmed, category)) }
        }
    }

    suspend fun addNote(tripId: Int, content: String) {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = listOf(TripNote(content = trimmed, date = todayString())) + trip.notes
        tripDao.updateTrip(trip.copy(notes = updated))

        if (hasRemoteToken()) {
            val remoteId = trip.remoteId ?: trip.id
            runCatching { backendApi.addNote(remoteId, AddNoteRequest(trimmed)) }
        }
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

        if (hasRemoteToken()) {
            val remoteId = trip.remoteId ?: trip.id
            runCatching {
                backendApi.addMemory(
                    remoteId,
                    AddMemoryRequest(sourceType = "SAMPLE", imageKey = AppDatabase.imageResToKey(imageResId))
                )
            }
        }
    }

    suspend fun addMemoryUri(tripId: Int, uriString: String) {
        if (uriString.isBlank()) return
        val trip = tripDao.getTripByIdOnce(tripId) ?: return
        val updated = listOf(uriString) + trip.customMemoryUris
        tripDao.updateTrip(trip.copy(customMemoryUris = updated))

        if (hasRemoteToken()) {
            val remoteId = trip.remoteId ?: trip.id
            runCatching {
                backendApi.addMemory(
                    remoteId,
                    AddMemoryRequest(sourceType = "UPLOAD", imageUri = uriString)
                )
            }
        }
    }

    suspend fun resetData() {
        if (hasRemoteToken()) {
            runCatching { backendApi.resetSampleData() }
            syncFromRemote()
        } else {
            tripDao.deleteAll()
            placeDao.deleteAll()
            placeDao.upsertAll(AppDatabase.seedPlaces())
        }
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
        val name = prefs.getString(KEY_USER_NAME, "Người dùng") ?: "Người dùng"
        val email = prefs.getString(KEY_USER_EMAIL, "") ?: ""
        return UserProfile(name = name, email = email)
    }

    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_LOGGED_IN, false) && hasRemoteToken()

    fun saveUser(name: String, email: String) {
        prefs.edit()
            .putString(KEY_USER_NAME, name.trim())
            .putString(KEY_USER_EMAIL, email.trim())
            .putBoolean(KEY_LOGGED_IN, true)
            .apply()
    }

    fun logout() {
        RetrofitClient.saveAuthToken(appContext, null)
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
