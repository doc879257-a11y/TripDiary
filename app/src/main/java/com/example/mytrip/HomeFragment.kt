package com.example.mytrip

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mytrip.adapter.PlaceListAdapter
import com.example.mytrip.adapter.TripHorizontalAdapter
import com.example.mytrip.databinding.FragmentHomeBinding
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

class HomeFragment : Fragment() {

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private lateinit var tripAdapter: TripHorizontalAdapter
    private lateinit var placeAdapter: PlaceListAdapter
    private var liveSearchJob: Job? = null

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
                if (place.isFromGoogle) {
                    viewModel.saveDiscoveredPlace(place) {
                        if (isAdded) {
                            PlaceDetailBottomSheetFragment.newInstance(place.id)
                                .show(childFragmentManager, PlaceDetailBottomSheetFragment.TAG)
                        }
                    }
                } else {
                    PlaceDetailBottomSheetFragment.newInstance(place.id)
                        .show(childFragmentManager, PlaceDetailBottomSheetFragment.TAG)
                }
            },
            onHeartClick = { place ->
                val willBeFav = !place.isFavorite
                if (place.isFromGoogle) {
                    viewModel.saveDiscoveredPlace(place.copy(isFavorite = willBeFav))
                } else {
                    viewModel.toggleFavorite(place)
                }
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

        binding.btnSearchOnline.setOnClickListener {
            triggerOnlineSearch()
        }

        binding.etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerOnlineSearch()
                true
            } else {
                false
            }
        }

        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val newQuery = s?.toString().orEmpty()
                liveSearchJob?.cancel()
                if (newQuery.isBlank()) {
                    viewModel.onlineSearchResults.value = emptyList()
                    binding.layoutOnlineSearchStatus.visibility = View.GONE
                } else if (newQuery.trim().length >= 2) {
                    // Gợi ý tìm kiếm thông minh kiểu Google sau 450ms dừng gõ
                    liveSearchJob = viewLifecycleOwner.lifecycleScope.launch {
                        delay(450L)
                        triggerOnlineSearch(hideKeyboard = false)
                    }
                }
                if (viewModel.searchQuery.value != newQuery) {
                    viewModel.searchQuery.value = newQuery
                }
            }
        })
    }

    private fun triggerOnlineSearch(hideKeyboard: Boolean = true) {
        val query = binding.etSearch.text?.toString()?.trim().orEmpty()
        if (query.isEmpty()) {
            if (hideKeyboard) {
                Toast.makeText(requireContext(), "Vui lòng nhập tên địa điểm cần tìm", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (hideKeyboard) {
            val imm = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.hideSoftInputFromWindow(binding.etSearch.windowToken, 0)
        }

        binding.layoutOnlineSearchStatus.visibility = View.VISIBLE
        binding.pbHomeSearch.visibility = View.VISIBLE
        binding.tvHomeSearchStatus.text = "Đang tìm gợi ý cho \"$query\"..."
        binding.btnSearchOnline.isEnabled = false

        viewModel.searchOnlinePlaces(query) { result ->
            if (_binding == null) return@searchOnlinePlaces
            if (binding.etSearch.text?.toString()?.trim() != query) return@searchOnlinePlaces
            binding.pbHomeSearch.visibility = View.GONE
            binding.btnSearchOnline.isEnabled = true

            result.onSuccess { places ->
                binding.tvHomeSearchStatus.text = if (places.isEmpty()) {
                    "Không tìm thấy địa điểm phù hợp với \"$query\""
                } else {
                    "Gợi ý ${places.size} địa điểm phù hợp (chạm để xem & thêm vào chuyến đi)"
                }
                renderPlaces()
            }.onFailure { err ->
                binding.tvHomeSearchStatus.text = err.message ?: "Không thể tìm kiếm, kiểm tra kết nối mạng"
            }
        }
    }

    private fun observeViewModel() {
        viewModel.allTrips.observe(viewLifecycleOwner) {
            renderTrips()
        }
        viewModel.allPlaces.observe(viewLifecycleOwner) {
            renderPlaces()
        }
        viewModel.onlineSearchResults.observe(viewLifecycleOwner) {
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
        val filteredLocal = if (query.isEmpty()) {
            allPlaces
        } else {
            allPlaces.filter {
                it.name.lowercase(Locale.getDefault()).contains(query) ||
                    it.city.lowercase(Locale.getDefault()).contains(query) ||
                    it.address.orEmpty().lowercase(Locale.getDefault()).contains(query)
            }
        }

        val online = viewModel.onlineSearchResults.value.orEmpty()
        val combined = if (online.isNotEmpty() && query.isNotEmpty()) {
            val onlineIds = online.map { it.id }.toSet()
            online + filteredLocal.filter { it.id !in onlineIds }
        } else {
            filteredLocal
        }

        placeAdapter.submitList(combined)
        binding.rvFeaturedPlaces.visibility = if (combined.isEmpty()) View.GONE else View.VISIBLE
        binding.tvEmptyFeaturedPlaces.visibility = if (combined.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        liveSearchJob?.cancel()
        _binding = null
    }
}
