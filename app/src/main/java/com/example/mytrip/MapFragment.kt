package com.example.mytrip

import android.annotation.SuppressLint
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import coil.load
import com.example.mytrip.databinding.FragmentMapBinding
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.util.Locale

class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private val markersByPlaceId = mutableMapOf<String, Marker>()
    private var currentRoutePolyline: Polyline? = null
    private var lastRouteKey: String? = null

    private data class StopMarkerItem(
        val place: PlaceEntity,
        val orderNumber: Int,
        val dayNumber: Int?
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        // Dùng User-Agent riêng (không dùng com.example.*) để không bao giờ bị chặn 403
        Configuration.getInstance().apply {
            userAgentValue = "MyTripTravelPlanner/1.0 (Android)"
            osmdroidBasePath = requireContext().cacheDir
            osmdroidTileCache = java.io.File(requireContext().cacheDir, "osmdroid_tiles")
        }
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupOsmMapView()
        setupFragmentResultListener()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        _binding?.osmMapView?.onResume()
    }

    override fun onPause() {
        super.onPause()
        _binding?.osmMapView?.onPause()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupOsmMapView() {
        val cartoVoyagerSource = XYTileSource(
            "CartoVoyager",
            0,
            19,
            256,
            ".png",
            arrayOf(
                "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://c.basemaps.cartocdn.com/rastertiles/voyager/",
                "https://d.basemaps.cartocdn.com/rastertiles/voyager/"
            ),
            "© OpenStreetMap contributors © CARTO"
        )

        binding.osmMapView.apply {
            setTileSource(cartoVoyagerSource)
            setMultiTouchControls(true)
            controller.setZoom(11.5)
            controller.setCenter(GeoPoint(16.0544, 108.2022))

            // Ngăn ScrollView cha cướp thao tác kéo/zoom bản đồ trên điện thoại thật
            setOnTouchListener { v, event ->
                when (event.action) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                        v.parent?.requestDisallowInterceptTouchEvent(false)
                }
                false
            }
        }
    }

    private fun setupFragmentResultListener() {
        childFragmentManager.setFragmentResultListener(
            PlaceDetailBottomSheetFragment.REQUEST_ADD_STOP,
            viewLifecycleOwner
        ) { _, bundle ->
            val result = PlaceDetailBottomSheetFragment.parseAddStopResult(bundle)
                ?: return@setFragmentResultListener

            viewModel.addStopToTrip(result.tripId, result.dayIndex, result.placeId) { added ->
                val ctx = context ?: return@addStopToTrip
                val msg = if (added) {
                    "Đã thêm ${result.placeName} vào Ngày ${result.dayIndex + 1} - ${result.tripName}"
                } else {
                    "${result.placeName} đã có trong Ngày ${result.dayIndex + 1}"
                }
                Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun observeViewModel() {
        viewModel.allTrips.observe(viewLifecycleOwner) { trips ->
            val selectedTripId = viewModel.mapTripFilterId.value
            if (selectedTripId != null && trips.none { it.id == selectedTripId }) {
                viewModel.mapTripFilterId.value = null
            } else {
                buildFilterChips(trips, selectedTripId)
                renderMapData()
            }
        }

        viewModel.mapTripFilterId.observe(viewLifecycleOwner) { selectedTripId ->
            val trips = viewModel.allTrips.value.orEmpty()
            buildFilterChips(trips, selectedTripId)
            lastRouteKey = null
            renderMapData()
        }

        viewModel.allPlaces.observe(viewLifecycleOwner) {
            renderMapData()
        }

        viewModel.selectedMapPlaceId.observe(viewLifecycleOwner) { selectedId ->
            highlightSelectedMarker(selectedId)
            val stopItems = computeOrderedStops()
            if (stopItems.isNotEmpty()) {
                val selectedTrip = resolveSelectedTrip()
                val currentPlace = stopItems.find { it.place.id == selectedId }?.place
                    ?: stopItems.first().place
                updateSelectedCard(currentPlace, selectedTrip?.name)
                updateCoordsBadge(currentPlace)
            }
        }
    }

    private fun resolveSelectedTrip(): TripEntity? {
        val selectedTripId = viewModel.mapTripFilterId.value ?: return null
        return viewModel.allTrips.value?.find { it.id == selectedTripId }
    }

    private fun computeOrderedStops(): List<StopMarkerItem> {
        val allPlaces = viewModel.allPlaces.value ?: return emptyList()
        val placesById = allPlaces.associateBy { it.id }
        val selectedTrip = resolveSelectedTrip()

        if (selectedTrip == null) {
            return allPlaces
                .filter { it.latitude != null && it.longitude != null }
                .mapIndexed { idx, place ->
                    StopMarkerItem(place = place, orderNumber = idx + 1, dayNumber = null)
                }
        }

        val ordered = mutableListOf<StopMarkerItem>()
        var orderCounter = 1
        selectedTrip.plan.forEachIndexed { dayIndex, placeIds ->
            placeIds.forEach { placeId ->
                val place = placesById[placeId]
                if (place != null && place.latitude != null && place.longitude != null) {
                    ordered.add(
                        StopMarkerItem(
                            place = place,
                            orderNumber = orderCounter++,
                            dayNumber = dayIndex + 1
                        )
                    )
                }
            }
        }
        return ordered
    }

    private fun buildFilterChips(trips: List<TripEntity>, selectedTripId: Int?) {
        val container = binding.llMapFilterChips
        container.removeAllViews()

        val allEntries = listOf<Pair<Int?, String>>(null to "Tất cả") + trips.map { it.id to it.name }
        val padH = dpToPx(16)
        val padV = dpToPx(8)
        val chipGap = dpToPx(8)

        allEntries.forEachIndexed { index, (tripId, title) ->
            val isActive = tripId == selectedTripId
            val params = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (index < allEntries.lastIndex) {
                    marginEnd = chipGap
                }
            }
            val chip = TextView(requireContext()).apply {
                text = title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(null, Typeface.BOLD)
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(
                    if (isActive) R.drawable.bg_chip_active else R.drawable.bg_chip_inactive
                )
                setTextColor(
                    ContextCompat.getColor(
                        requireContext(),
                        if (isActive) R.color.sea_dark else R.color.muted_gray
                    )
                )
                isClickable = true
                isFocusable = true
                layoutParams = params
                setOnClickListener {
                    if (viewModel.mapTripFilterId.value != tripId) {
                        viewModel.mapTripFilterId.value = tripId
                    }
                }
            }
            container.addView(chip)
        }
    }

    private fun renderMapData() {
        if (_binding == null || viewModel.allPlaces.value == null) return

        val selectedTrip = resolveSelectedTrip()
        val stopItems = computeOrderedStops()

        binding.tvMapSubtitle.text = if (selectedTrip == null) {
            "OpenStreetMap • Tất cả địa điểm có tọa độ GPS"
        } else {
            "Lộ trình chuyến đi: ${selectedTrip.name}"
        }

        val mapView = binding.osmMapView
        mapView.overlays.clear()
        markersByPlaceId.clear()
        currentRoutePolyline = null

        if (stopItems.isEmpty()) {
            mapView.invalidate()
            binding.tvMapEmptyHint.visibility = View.VISIBLE
            binding.tvMapLegend.text = "0 điểm trên bản đồ"
            updateSelectedCard(null, selectedTrip?.name)
            return
        }

        binding.tvMapEmptyHint.visibility = View.GONE
        val currentSelectedId = viewModel.selectedMapPlaceId.value
        val activePlace = stopItems.find { it.place.id == currentSelectedId }?.place
            ?: stopItems.first().place
        if (currentSelectedId != activePlace.id) {
            viewModel.selectedMapPlaceId.value = activePlace.id
        }
        updateSelectedCard(activePlace, selectedTrip?.name)
        updateCoordsBadge(activePlace)

        val geoPoints = mutableListOf<GeoPoint>()
        stopItems.forEach { item ->
            val point = GeoPoint(item.place.latitude!!, item.place.longitude!!)
            geoPoints.add(point)

            val isSelected = item.place.id == activePlace.id
            val marker = Marker(mapView).apply {
                position = point
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                title = if (item.dayNumber != null) {
                    "${item.orderNumber}. ${item.place.name}"
                } else {
                    item.place.name
                }
                snippet = if (item.dayNumber != null) {
                    "Ngày ${item.dayNumber} • ${item.place.city} • ★ ${item.place.rating}"
                } else {
                    "${item.place.city} • ${item.place.category} • ★ ${item.place.rating}"
                }
                icon = createTintedPinDrawable(isSelected)
                setOnMarkerClickListener { clickedMarker, _ ->
                    viewModel.selectedMapPlaceId.value = item.place.id
                    clickedMarker.showInfoWindow()
                    true
                }
            }
            mapView.overlays.add(marker)
            markersByPlaceId[item.place.id] = marker
        }

        fitCameraToPoints(geoPoints)
        mapView.invalidate()

        // Nếu đang xem 1 chuyến đi có từ 2 điểm dừng trở lên -> gọi OSRM API vẽ đường đi theo đường phố
        if (selectedTrip != null && stopItems.size >= 2) {
            val orderedPlaces = stopItems.map { it.place }
            val routeKey = "${selectedTrip.id}:${orderedPlaces.joinToString(",") { it.id }}"
            binding.tvMapLegend.text = "${stopItems.size} điểm • Đang tính tuyến đường..."

            if (lastRouteKey != routeKey || currentRoutePolyline == null) {
                lastRouteKey = routeKey
                viewModel.fetchRouteDirections(orderedPlaces) { routeResult ->
                    if (_binding == null) return@fetchRouteDirections
                    val currentMap = binding.osmMapView

                    currentRoutePolyline?.let { currentMap.overlays.remove(it) }

                    val routeColor = ContextCompat.getColor(
                        requireContext(),
                        if (routeResult.isFromRoutingApi) R.color.sea_primary else R.color.coral_orange
                    )

                    val polyline = Polyline(currentMap).apply {
                        setPoints(routeResult.points)
                        outlinePaint.color = routeColor
                        outlinePaint.strokeWidth = 10f
                        outlinePaint.strokeCap = Paint.Cap.ROUND
                        outlinePaint.strokeJoin = Paint.Join.ROUND
                        if (!routeResult.isFromRoutingApi) {
                            outlinePaint.pathEffect = DashPathEffect(floatArrayOf(24f, 14f), 0f)
                        }
                    }

                    // Thêm polyline vào vị trí 0 để nằm dưới các Marker
                    currentMap.overlays.add(0, polyline)
                    currentRoutePolyline = polyline
                    fitCameraToPoints(routeResult.points)
                    currentMap.invalidate()

                    binding.tvMapLegend.text = if (routeResult.isFromRoutingApi && routeResult.totalDistanceMeters > 0) {
                        val km = routeResult.totalDistanceMeters / 1000.0
                        val durationText = formatDuration(routeResult.totalDurationSeconds)
                        String.format(
                            Locale.forLanguageTag("vi-VN"),
                            "%d điểm • %.1f km • %s",
                            stopItems.size,
                            km,
                            durationText
                        )
                    } else {
                        "${stopItems.size} điểm • Tuyến GPS trực tiếp"
                    }
                }
            }
        } else {
            binding.tvMapLegend.text = "${stopItems.size} điểm trên OpenStreetMap"
        }
    }

    private fun fitCameraToPoints(points: List<GeoPoint>) {
        if (points.isEmpty() || _binding == null) return
        val mapView = binding.osmMapView
        mapView.post {
            if (_binding == null) return@post
            if (points.size == 1) {
                mapView.controller.setZoom(14.0)
                mapView.controller.animateTo(points.first())
            } else {
                val box = BoundingBox.fromGeoPointsSafe(points)
                if (box.latitudeSpan > 0.0001 || box.longitudeSpan > 0.0001) {
                    mapView.zoomToBoundingBox(box, true, dpToPx(48))
                } else {
                    mapView.controller.setZoom(14.0)
                    mapView.controller.animateTo(points.first())
                }
            }
        }
    }

    private fun createTintedPinDrawable(isSelected: Boolean) =
        ContextCompat.getDrawable(requireContext(), R.drawable.ic_pin)?.mutate()?.also { drawable ->
            val color = ContextCompat.getColor(
                requireContext(),
                if (isSelected) R.color.coral_orange else R.color.sea_primary
            )
            DrawableCompat.setTint(drawable, color)
        }

    private fun highlightSelectedMarker(selectedId: String?) {
        markersByPlaceId.forEach { (placeId, marker) ->
            marker.icon = createTintedPinDrawable(placeId == selectedId)
        }
        _binding?.osmMapView?.invalidate()
    }

    private fun updateCoordsBadge(place: PlaceEntity) {
        val lat = place.latitude
        val lng = place.longitude
        if (lat != null && lng != null) {
            binding.tvMapCoords.text = String.format(Locale.US, "%.4f° N, %.4f° E", lat, lng)
        }
    }

    private fun updateSelectedCard(place: PlaceEntity?, emptyTripName: String?) {
        if (place == null) {
            binding.ivMapSelectedImage.setImageResource(R.drawable.img_danang)
            binding.tvMapSelectedTitle.text = emptyTripName ?: "Chưa có điểm ghim"
            binding.tvMapSelectedSubtitle.text = "Chuyến đi này chưa có điểm có tọa độ GPS"
            val emptyClick = View.OnClickListener {
                Toast.makeText(
                    requireContext(),
                    "Hãy thêm địa điểm vào lịch trình chuyến đi để xem bản đồ",
                    Toast.LENGTH_SHORT
                ).show()
            }
            binding.cardMapSelectedTrip.setOnClickListener(emptyClick)
            binding.btnMapSelectedView.setOnClickListener(emptyClick)
            return
        }

        if (!place.imageUrl.isNullOrBlank()) {
            binding.ivMapSelectedImage.load(place.imageUrl) {
                crossfade(true)
                placeholder(place.imageResId)
                error(place.imageResId)
            }
        } else {
            binding.ivMapSelectedImage.setImageResource(place.imageResId)
        }
        binding.tvMapSelectedTitle.text = place.name
        binding.tvMapSelectedSubtitle.text = "★ ${place.rating} • ${place.city}"

        val openDetail = View.OnClickListener {
            PlaceDetailBottomSheetFragment.newInstance(place.id)
                .show(childFragmentManager, PlaceDetailBottomSheetFragment.TAG)
        }
        binding.cardMapSelectedTrip.setOnClickListener(openDetail)
        binding.btnMapSelectedView.setOnClickListener(openDetail)
    }

    private fun formatDuration(totalSeconds: Int): String {
        val totalMinutes = (totalSeconds / 60).coerceAtLeast(1)
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "${hours}g ${minutes}p"
            hours > 0 -> "${hours} giờ"
            else -> "$minutes phút"
        }
    }

    private fun dpToPx(dp: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp.toFloat(),
            resources.displayMetrics
        ).toInt()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        markersByPlaceId.clear()
        currentRoutePolyline = null
        _binding = null
    }
}
