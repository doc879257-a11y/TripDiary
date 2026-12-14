package com.example.mytrip

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.activityViewModels
import coil.load
import com.example.mytrip.databinding.BottomSheetPlaceDetailBinding
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
import com.google.android.material.bottomsheet.BottomSheetDialogFragment

class PlaceDetailBottomSheetFragment : BottomSheetDialogFragment() {

    private var _binding: BottomSheetPlaceDetailBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private var placeId: String? = null
    private var currentPlace: PlaceEntity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        placeId = arguments?.getString(ARG_PLACE_ID)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = BottomSheetPlaceDetailBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val targetPlaceId = placeId
        if (targetPlaceId.isNullOrEmpty()) {
            dismiss()
            return
        }

        // Keep allTrips LiveData active even if launched from fragments not observing allTrips
        viewModel.allTrips.observe(viewLifecycleOwner) { }

        viewModel.allPlaces.observe(viewLifecycleOwner) { places ->
            val place = places.find { it.id == targetPlaceId }
            if (place == null) {
                if (places.isNotEmpty()) {
                    dismiss()
                }
                return@observe
            }
            currentPlace = place
            bindPlace(place)
        }

        binding.btnFavorite.setOnClickListener {
            val place = currentPlace ?: return@setOnClickListener
            val willBeFav = !place.isFavorite
            viewModel.toggleFavorite(place)
            Toast.makeText(
                requireContext(),
                if (willBeFav) "Đã thêm ${place.name} vào yêu thích" else "Đã bỏ ${place.name} khỏi yêu thích",
                Toast.LENGTH_SHORT
            ).show()
        }

        binding.btnAddToTrip.setOnClickListener {
            val place = currentPlace ?: return@setOnClickListener
            showTripPickerDialog(place)
        }
    }

    private fun bindPlace(place: PlaceEntity) {
        with(binding) {
            if (!place.imageUrl.isNullOrBlank()) {
                ivPlaceImage.load(place.imageUrl) {
                    crossfade(true)
                    placeholder(place.imageResId)
                    error(place.imageResId)
                }
            } else {
                ivPlaceImage.setImageResource(place.imageResId)
            }
            tvPlaceRating.text = "★ ${place.rating}"
            tvPlaceName.text = place.name
            tvPlaceMeta.text = "${place.city} · ${place.category}"
            tvPlaceDescription.text = place.description
        }
        updateFavoriteButton(place.isFavorite)
    }

    private fun updateFavoriteButton(isFavorite: Boolean) {
        if (isFavorite) {
            binding.btnFavorite.text = "Bỏ yêu thích"
            binding.btnFavorite.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.status_bad)
            )
        } else {
            binding.btnFavorite.text = "Yêu thích"
            binding.btnFavorite.setTextColor(
                ContextCompat.getColor(requireContext(), R.color.ink_dark)
            )
        }
    }

    private fun showTripPickerDialog(place: PlaceEntity) {
        val editableTrips = viewModel.allTrips.value.orEmpty()
            .filter { TripRepository.getTripStatus(it) != "Đã đi" }
        if (editableTrips.isEmpty()) {
            Toast.makeText(
                requireContext(),
                "Chỉ có thể thêm vào chuyến đi sắp tới hoặc đang đi!",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val today = TripRepository.todayString()
        val tripLabels = editableTrips.map { "${it.name} (${it.days} ngày)" }.toTypedArray()
        AlertDialog.Builder(requireContext())
            .setTitle("Chọn chuyến đi")
            .setItems(tripLabels) { _, tripIndex ->
                val selectedTrip = editableTrips[tripIndex]
                val validDays = (0 until selectedTrip.days).mapNotNull { dayIndex ->
                    val dateIso = TripRepository.addDays(selectedTrip.startDate, dayIndex)
                    if (dateIso >= today) {
                        dayIndex to "Ngày ${dayIndex + 1} (${TripRepository.formatDateVi(dateIso)})"
                    } else {
                        null
                    }
                }
                if (validDays.isEmpty()) {
                    Toast.makeText(
                        requireContext(),
                        "Các ngày của chuyến đi này đều đã qua",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setItems
                }
                val dayLabels = validDays.map { it.second }.toTypedArray()

                AlertDialog.Builder(requireContext())
                    .setTitle("Chọn ngày (${selectedTrip.name})")
                    .setItems(dayLabels) { _, pickedIdx ->
                        val actualDayIndex = validDays[pickedIdx].first
                        parentFragmentManager.setFragmentResult(
                            REQUEST_ADD_STOP,
                            Bundle().apply {
                                putInt(KEY_TRIP_ID, selectedTrip.id)
                                putInt(KEY_DAY_INDEX, actualDayIndex)
                                putString(KEY_PLACE_ID, place.id)
                                putString(KEY_PLACE_NAME, place.name)
                                putString(KEY_TRIP_NAME, selectedTrip.name)
                            }
                        )
                        dismiss()
                    }
                    .setNegativeButton("Hủy", null)
                    .show()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    data class AddStopResult(
        val tripId: Int,
        val dayIndex: Int,
        val placeId: String,
        val placeName: String,
        val tripName: String
    )

    companion object {
        const val TAG = "PlaceDetailBottomSheetFragment"
        const val REQUEST_ADD_STOP = "request_add_stop"
        const val KEY_TRIP_ID = "key_trip_id"
        const val KEY_DAY_INDEX = "key_day_index"
        const val KEY_PLACE_ID = "key_place_id"
        const val KEY_PLACE_NAME = "key_place_name"
        const val KEY_TRIP_NAME = "key_trip_name"
        private const val ARG_PLACE_ID = "arg_place_id"

        fun newInstance(placeId: String): PlaceDetailBottomSheetFragment {
            return PlaceDetailBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_PLACE_ID, placeId)
                }
            }
        }

        fun parseAddStopResult(bundle: Bundle): AddStopResult? {
            val tripId = bundle.getInt(KEY_TRIP_ID, -1)
            val dayIndex = bundle.getInt(KEY_DAY_INDEX, -1)
            val placeId = bundle.getString(KEY_PLACE_ID).orEmpty()
            val placeName = bundle.getString(KEY_PLACE_NAME).orEmpty()
            val tripName = bundle.getString(KEY_TRIP_NAME).orEmpty()
            if (tripId < 0 || dayIndex < 0 || placeId.isEmpty()) return null
            return AddStopResult(
                tripId = tripId,
                dayIndex = dayIndex,
                placeId = placeId,
                placeName = placeName,
                tripName = tripName
            )
        }
    }
}
