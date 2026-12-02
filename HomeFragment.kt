package com.example.mytrip

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mytrip.adapter.PlaceListAdapter
import com.example.mytrip.adapter.TripHorizontalAdapter
import com.example.mytrip.databinding.FragmentHomeBinding
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
import java.util.Locale

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private lateinit var tripAdapter: TripHorizontalAdapter
    private lateinit var placeAdapter: PlaceListAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerViews()
        setupFragmentResultListener()
        setupListeners()
        observeViewModel()
        updateGreeting()
    }

    override fun onResume() {
        super.onResume()
        updateGreeting()
    }

    private fun setupRecyclerViews() {
        tripAdapter = TripHorizontalAdapter { trip ->
            val intent = Intent(requireContext(), TripDetailActivity::class.java).apply {
                putExtra(TripRepository.EXTRA_TRIP_ID, trip.id)
            }
            startActivity(intent)
        }
        binding.rvRecentTrips.apply {
            layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
            adapter = tripAdapter
        }

        placeAdapter = PlaceListAdapter(
            onPlaceClick = { place ->
                PlaceDetailBottomSheetFragment.newInstance(place.id)
                    .show(childFragmentManager, PlaceDetailBottomSheetFragment.TAG)
            },
            onHeartClick = { place ->
                val willBeFav = !place.isFavorite
                viewModel.toggleFavorite(place)
                Toast.makeText(
                    requireContext(),
                    if (willBeFav) "Đã thêm ${place.name} vào yêu thích" else "Đã bỏ ${place.name} khỏi yêu thích",
                    Toast.LENGTH_SHORT
                ).show()
            }
        )
        binding.rvFeaturedPlaces.apply {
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
        binding.btnNotification.setOnClickListener {
            Toast.makeText(requireContext(), "Chưa có thông báo mới", Toast.LENGTH_SHORT).show()
        }

        binding.btnQuickCreateTrip.setOnClickListener {
            startActivity(Intent(requireContext(), CreateTripActivity::class.java))
        }

        binding.btnQuickFav.setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.nav_fav)
        }

        binding.btnQuickMap.setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.nav_map)
        }

        binding.btnQuickExpense.setOnClickListener {
            val firstTrip = viewModel.allTrips.value?.firstOrNull()
            if (firstTrip == null) {
                Toast.makeText(
                    requireContext(),
                    "Hãy tạo chuyến đi để ghi chi tiêu",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                val intent = Intent(requireContext(), TripDetailActivity::class.java).apply {
                    putExtra(TripRepository.EXTRA_TRIP_ID, firstTrip.id)
                    putExtra(TripRepository.EXTRA_INITIAL_TAB, "cost")
                }
                startActivity(intent)
            }
        }

        binding.tvSeeAllTrips.setOnClickListener {
            (activity as? MainActivity)?.selectTab(R.id.nav_trips)
        }

        val currentQuery = viewModel.searchQuery.value.orEmpty()
        if (binding.etSearch.text?.toString().orEmpty() != currentQuery) {
            binding.etSearch.setText(currentQuery)
            binding.etSearch.setSelection(currentQuery.length)
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val newQuery = s?.toString().orEmpty()
                if (viewModel.searchQuery.value != newQuery) {
                    viewModel.searchQuery.value = newQuery
                }
            }
        })
    }

    private fun observeViewModel() {
        viewModel.allTrips.observe(viewLifecycleOwner) {
            renderTrips()
        }
        viewModel.allPlaces.observe(viewLifecycleOwner) {
            renderPlaces()
        }
        viewModel.searchQuery.observe(viewLifecycleOwner) {
            renderTrips()
            renderPlaces()
        }
    }

    private fun updateGreeting() {
        val user = TripRepository.getInstance(requireContext()).getUser()
        binding.tvGreetingName.text = "Xin chào, ${user.name}!"
    }

    private fun renderTrips() {
        val allTrips = viewModel.allTrips.value ?: return
        val query = viewModel.searchQuery.value.orEmpty().trim().lowercase(Locale.getDefault())
        val filteredTrips = if (query.isEmpty()) {
            allTrips
        } else {
            allTrips.filter { it.name.lowercase(Locale.getDefault()).contains(query) }
        }

        tripAdapter.submitList(filteredTrips)
        binding.rvRecentTrips.visibility = if (filteredTrips.isEmpty()) View.GONE else View.VISIBLE
        binding.tvEmptyRecentTrips.visibility = if (filteredTrips.isEmpty()) View.VISIBLE else View.GONE
    }

    private fun renderPlaces() {
        val allPlaces = viewModel.allPlaces.value ?: return
        val query = viewModel.searchQuery.value.orEmpty().trim().lowercase(Locale.getDefault())
        val filteredPlaces = if (query.isEmpty()) {
            allPlaces
        } else {
            allPlaces.filter {
                it.name.lowercase(Locale.getDefault()).contains(query) ||
                    it.city.lowercase(Locale.getDefault()).contains(query)
            }
        }

        placeAdapter.submitList(filteredPlaces)
        binding.rvFeaturedPlaces.visibility = if (filteredPlaces.isEmpty()) View.GONE else View.VISIBLE
        binding.tvEmptyFeaturedPlaces.visibility = if (filteredPlaces.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
