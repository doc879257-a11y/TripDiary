package com.example.mytrip

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.GridLayoutManager
import com.example.mytrip.adapter.PlaceListAdapter
import com.example.mytrip.databinding.FragmentFavBinding
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory

class FavFragment : Fragment() {

    private var _binding: FragmentFavBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private lateinit var placeAdapter: PlaceListAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentFavBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupFragmentResultListener()
        setupListeners()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        placeAdapter = PlaceListAdapter(
            onPlaceClick = { place ->
                PlaceDetailBottomSheetFragment.newInstance(place.id)
                    .show(childFragmentManager, PlaceDetailBottomSheetFragment.TAG)
            },
            onHeartClick = { place ->
                viewModel.toggleFavorite(place)
                Toast.makeText(
                    requireContext(),
                    "Đã bỏ ${place.name} khỏi yêu thích",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
        binding.rvFavPlaces.apply {
            layoutManager = GridLayoutManager(requireContext(), 2)
            adapter = placeAdapter
            isNestedScrollingEnabled = false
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

    private fun setupListeners() {
        val categoryMap = mapOf(
            binding.chipFavAll to "Tất cả",
            binding.chipFavSightseeing to "Thăm quan",
            binding.chipFavBeach to "Biển",
            binding.chipFavFood to "Ăn uống",
            binding.chipFavStay to "Lưu trú"
        )
        categoryMap.forEach { (chip, category) ->
            chip.setOnClickListener {
                if (viewModel.favFilter.value != category) {
                    viewModel.favFilter.value = category
                }
            }
        }

        binding.btnExploreNow.setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.nav_home)
        }
    }

    private fun observeViewModel() {
        viewModel.favoritePlaces.observe(viewLifecycleOwner) {
            renderFavorites()
        }
        viewModel.favFilter.observe(viewLifecycleOwner) {
            renderFavorites()
        }
    }

    private fun renderFavorites() {
        val selectedCategory = viewModel.favFilter.value ?: "Tất cả"
        updateChipVisuals(selectedCategory)

        val allFavorites = viewModel.favoritePlaces.value ?: return
        val allFavoritesCount = allFavorites.size
        binding.tvFavSubtitle.text = "$allFavoritesCount địa điểm đã lưu cho hành trình sắp tới"

        val filteredPlaces = if (selectedCategory == "Tất cả") {
            allFavorites
        } else {
            allFavorites.filter { it.category == selectedCategory }
        }
        placeAdapter.submitList(filteredPlaces)

        val isEmpty = filteredPlaces.isEmpty()
        binding.rvFavPlaces.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.layoutEmptyFav.visibility = if (isEmpty) View.VISIBLE else View.GONE

        if (isEmpty) {
            if (allFavoritesCount == 0) {
                binding.tvEmptyFavTitle.text = "Chưa có địa điểm yêu thích"
                binding.tvEmptyFavDesc.text =
                    "Hãy khám phá và nhấn tim vào những điểm đến bạn yêu thích nhé!"
            } else {
                binding.tvEmptyFavTitle.text = "Không có địa điểm mục \"$selectedCategory\""
                binding.tvEmptyFavDesc.text =
                    "Hãy chọn danh mục khác hoặc khám phá thêm điểm đến mới!"
            }
        }
    }

    private fun updateChipVisuals(selectedCategory: String) {
        val chips: List<Pair<TextView, String>> = listOf(
            binding.chipFavAll to "Tất cả",
            binding.chipFavSightseeing to "Thăm quan",
            binding.chipFavBeach to "Biển",
            binding.chipFavFood to "Ăn uống",
            binding.chipFavStay to "Lưu trú"
        )
        chips.forEach { (chip, category) ->
            val isActive = category == selectedCategory
            chip.setBackgroundResource(
                if (isActive) R.drawable.bg_chip_active else R.drawable.bg_chip_inactive
            )
            chip.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (isActive) R.color.sea_dark else R.color.muted_gray
                )
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
