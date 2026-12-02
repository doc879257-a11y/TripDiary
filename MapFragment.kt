package com.example.mytrip

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.mytrip.databinding.FragmentMapBinding
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory

class MapFragment : Fragment() {

    private var _binding: FragmentMapBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private val pinEntries = mutableListOf<PinEntry>()

    private data class PinEntry(
        val place: PlaceEntity,
        val container: LinearLayout,
        val label: TextView,
        val icon: ImageView
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentMapBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupFragmentResultListener()
        observeViewModel()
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
            renderMapData()
        }

        viewModel.allPlaces.observe(viewLifecycleOwner) {
            renderMapData()
        }

        viewModel.selectedMapPlaceId.observe(viewLifecycleOwner) { selectedId ->
            updatePinSelectionVisuals(selectedId)
            val placesToShow = computePlacesToShow()
            if (placesToShow.isNotEmpty()) {
                val selectedTrip = resolveSelectedTrip()
                val currentPlace = placesToShow.find { it.id == selectedId } ?: placesToShow.first()
                updateSelectedCard(currentPlace, selectedTrip?.name)
            }
        }
    }

    private fun resolveSelectedTrip(): TripEntity? {
        val selectedTripId = viewModel.mapTripFilterId.value ?: return null
        return viewModel.allTrips.value?.find { it.id == selectedTripId }
    }

    private fun computePlacesToShow(): List<PlaceEntity> {
        val allPlaces = viewModel.allPlaces.value ?: return emptyList()
        val allMapPlaces = allPlaces.filter { it.xRatio > 0f && it.yRatio > 0f }
        val selectedTrip = resolveSelectedTrip()
        return if (selectedTrip == null) {
            allMapPlaces
        } else {
            val stopIds = selectedTrip.plan.flatten().toSet()
            allMapPlaces.filter { it.id in stopIds }
        }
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
        if (viewModel.allPlaces.value == null) return

        val selectedTrip = resolveSelectedTrip()
        val placesToShow = computePlacesToShow()

        binding.tvMapSubtitle.text = if (selectedTrip == null) {
            "Tất cả địa điểm có tọa độ trên bản đồ"
        } else {
            "Lịch trình: ${selectedTrip.name}"
        }
        binding.tvMapLegend.text = "${placesToShow.size} điểm trên bản đồ"

        if (placesToShow.isEmpty()) {
            if (viewModel.selectedMapPlaceId.value != null) {
                viewModel.selectedMapPlaceId.value = null
            }
            binding.pinOverlayContainer.removeAllViews()
            pinEntries.clear()
            binding.tvMapEmptyHint.visibility = View.VISIBLE
            updateSelectedCard(null, selectedTrip?.name)
            return
        }

        binding.tvMapEmptyHint.visibility = View.GONE
        val currentSelectedId = viewModel.selectedMapPlaceId.value
        if (currentSelectedId == null || placesToShow.none { it.id == currentSelectedId }) {
            viewModel.selectedMapPlaceId.value = placesToShow.first().id
        }

        val overlay = binding.pinOverlayContainer
        if (overlay.width == 0 || overlay.height == 0) {
            overlay.post {
                if (_binding != null) {
                    drawPins(computePlacesToShow(), resolveSelectedTrip()?.name)
                }
            }
        } else {
            drawPins(placesToShow, selectedTrip?.name)
        }
    }

    private fun drawPins(places: List<PlaceEntity>, emptyTripName: String?) {
        val overlay = binding.pinOverlayContainer
        overlay.removeAllViews()
        pinEntries.clear()

        if (places.isEmpty()) return

        val width = overlay.width
        val height = overlay.height
        if (width <= 0 || height <= 0) return

        val iconSize = dpToPx(32)
        val labelPadH = dpToPx(10)
        val labelPadV = dpToPx(4)

        places.forEach { place ->
            val pinLayout = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                isClickable = true
                isFocusable = true
            }

            val label = TextView(requireContext()).apply {
                text = place.name
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setTypeface(null, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_card_rounded)
                setPadding(labelPadH, labelPadV, labelPadH, labelPadV)
                elevation = dpToPx(3).toFloat()
            }

            val icon = ImageView(requireContext()).apply {
                setImageResource(R.drawable.ic_pin)
                contentDescription = place.name
                layoutParams = LinearLayout.LayoutParams(iconSize, iconSize)
            }

            pinLayout.addView(label)
            pinLayout.addView(icon)

            pinLayout.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.AT_MOST)
            )
            val pinW = pinLayout.measuredWidth
            val pinH = pinLayout.measuredHeight

            val maxLeft = (width - pinW).coerceAtLeast(0)
            val maxTop = (height - pinH).coerceAtLeast(0)
            val left = (place.xRatio * width - pinW / 2f).toInt().coerceIn(0, maxLeft)
            val top = (place.yRatio * height - pinH / 2f).toInt().coerceIn(0, maxTop)

            val params = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = left
                topMargin = top
            }

            pinLayout.setOnClickListener {
                if (viewModel.selectedMapPlaceId.value != place.id) {
                    viewModel.selectedMapPlaceId.value = place.id
                } else {
                    updatePinSelectionVisuals(place.id)
                    updateSelectedCard(place, emptyTripName)
                }
            }

            overlay.addView(pinLayout, params)
            pinEntries.add(PinEntry(place, pinLayout, label, icon))
        }

        val selectedId = viewModel.selectedMapPlaceId.value
        updatePinSelectionVisuals(selectedId)
        val currentPlace = places.find { it.id == selectedId } ?: places.firstOrNull()
        updateSelectedCard(currentPlace, emptyTripName)
    }

    private fun updatePinSelectionVisuals(selectedId: String?) {
        var selectedContainer: View? = null
        pinEntries.forEach { entry ->
            val isSelected = entry.place.id == selectedId
            val tintColor = ContextCompat.getColor(
                requireContext(),
                if (isSelected) R.color.coral_orange else R.color.sea_primary
            )
            val labelColor = ContextCompat.getColor(
                requireContext(),
                if (isSelected) R.color.coral_orange else R.color.ink_dark
            )
            ImageViewCompat.setImageTintList(entry.icon, ColorStateList.valueOf(tintColor))
            entry.label.setTextColor(labelColor)
            val scale = if (isSelected) 1.15f else 1.0f
            entry.container.scaleX = scale
            entry.container.scaleY = scale
            entry.container.elevation = if (isSelected) dpToPx(8).toFloat() else dpToPx(2).toFloat()
            if (isSelected) {
                selectedContainer = entry.container
            }
        }
        selectedContainer?.bringToFront()
    }

    private fun updateSelectedCard(place: PlaceEntity?, emptyTripName: String?) {
        if (place == null) {
            binding.ivMapSelectedImage.setImageResource(R.drawable.img_danang)
            binding.tvMapSelectedTitle.text = emptyTripName ?: "Chưa có điểm ghim"
            binding.tvMapSelectedSubtitle.text = "Chuyến đi này chưa có điểm ghim tọa độ"
            val emptyClick = View.OnClickListener {
                Toast.makeText(
                    requireContext(),
                    "Chuyến đi này chưa có điểm ghim trên bản đồ",
                    Toast.LENGTH_SHORT
                ).show()
            }
            binding.cardMapSelectedTrip.setOnClickListener(emptyClick)
            binding.btnMapSelectedView.setOnClickListener(emptyClick)
            return
        }

        binding.ivMapSelectedImage.setImageResource(place.imageResId)
        binding.tvMapSelectedTitle.text = place.name
        binding.tvMapSelectedSubtitle.text = "★ ${place.rating} • ${place.city}"

        val openDetail = View.OnClickListener {
            PlaceDetailBottomSheetFragment.newInstance(place.id)
                .show(childFragmentManager, PlaceDetailBottomSheetFragment.TAG)
        }
        binding.cardMapSelectedTrip.setOnClickListener(openDetail)
        binding.btnMapSelectedView.setOnClickListener(openDetail)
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
        pinEntries.clear()
        _binding = null
    }
}
