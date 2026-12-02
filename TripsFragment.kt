package com.example.mytrip

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mytrip.adapter.TripListAdapter
import com.example.mytrip.databinding.FragmentTripsBinding
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory

class TripsFragment : Fragment() {

    private var _binding: FragmentTripsBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private lateinit var tripAdapter: TripListAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentTripsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()
        setupListeners()
        observeViewModel()
    }

    private fun setupRecyclerView() {
        tripAdapter = TripListAdapter(
            onTripClick = { trip ->
                val intent = Intent(requireContext(), TripDetailActivity::class.java).apply {
                    putExtra(TripRepository.EXTRA_TRIP_ID, trip.id)
                }
                startActivity(intent)
            },
            onDeleteClick = { trip ->
                confirmDeleteTrip(trip)
            }
        )
        binding.rvTrips.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = tripAdapter
            isNestedScrollingEnabled = false
        }
    }

    private fun setupListeners() {
        binding.btnAddTrip.setOnClickListener {
            startActivity(Intent(requireContext(), CreateTripActivity::class.java))
        }

        val filterMap = mapOf(
            binding.chipFilterAll to "Tất cả",
            binding.chipFilterUpcoming to "Sắp đi",
            binding.chipFilterOngoing to "Đang đi",
            binding.chipFilterPast to "Đã đi"
        )
        filterMap.forEach { (chip, status) ->
            chip.setOnClickListener {
                if (viewModel.tripFilter.value != status) {
                    viewModel.tripFilter.value = status
                }
            }
        }
    }

    private fun observeViewModel() {
        viewModel.allTrips.observe(viewLifecycleOwner) {
            renderTrips()
        }
        viewModel.tripFilter.observe(viewLifecycleOwner) {
            renderTrips()
        }
    }

    private fun renderTrips() {
        val selectedStatus = viewModel.tripFilter.value ?: "Tất cả"
        updateChipVisuals(selectedStatus)

        val allTrips = viewModel.allTrips.value ?: return
        val upcomingCount = allTrips.count { TripRepository.getTripStatus(it) == "Sắp đi" }
        val ongoingCount = allTrips.count { TripRepository.getTripStatus(it) == "Đang đi" }
        val pastCount = allTrips.count { TripRepository.getTripStatus(it) == "Đã đi" }

        binding.chipFilterAll.text = "Tất cả (${allTrips.size})"
        binding.chipFilterUpcoming.text = "Sắp đi ($upcomingCount)"
        binding.chipFilterOngoing.text = "Đang đi ($ongoingCount)"
        binding.chipFilterPast.text = "Đã đi ($pastCount)"

        val filtered = if (selectedStatus == "Tất cả") {
            allTrips
        } else {
            allTrips.filter { TripRepository.getTripStatus(it) == selectedStatus }
        }

        tripAdapter.submitList(filtered)

        val isEmpty = filtered.isEmpty()
        binding.rvTrips.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.tvEmptyTrips.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }

    private fun updateChipVisuals(selectedStatus: String) {
        val chips: List<Pair<TextView, String>> = listOf(
            binding.chipFilterAll to "Tất cả",
            binding.chipFilterUpcoming to "Sắp đi",
            binding.chipFilterOngoing to "Đang đi",
            binding.chipFilterPast to "Đã đi"
        )
        chips.forEach { (chip, status) ->
            val isActive = status == selectedStatus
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

    private fun confirmDeleteTrip(trip: TripEntity) {
        AlertDialog.Builder(requireContext())
            .setTitle("Xóa chuyến đi")
            .setMessage("Bạn có chắc muốn xóa chuyến đi \"${trip.name}\"?")
            .setPositiveButton("Xóa") { _, _ ->
                viewModel.deleteTrip(trip)
                Toast.makeText(requireContext(), "Đã xóa ${trip.name}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
