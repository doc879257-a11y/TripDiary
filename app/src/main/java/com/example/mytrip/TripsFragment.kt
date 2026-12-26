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
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.mytrip.adapter.TripListAdapter
import com.example.mytrip.databinding.FragmentTripsBinding
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
import java.text.Normalizer
import java.util.Locale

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

        val savedQuery = viewModel.tripSearchQuery.value.orEmpty()
        if (binding.etSearchTrips.text.toString() != savedQuery) {
            binding.etSearchTrips.setText(savedQuery)
            binding.etSearchTrips.setSelection(savedQuery.length)
        }
        binding.btnClearTripSearch.visibility = if (savedQuery.isNotBlank()) View.VISIBLE else View.GONE

        binding.etSearchTrips.doAfterTextChanged { editable ->
            val query = editable?.toString().orEmpty()
            binding.btnClearTripSearch.visibility = if (query.isNotBlank()) View.VISIBLE else View.GONE
            if (viewModel.tripSearchQuery.value != query) {
                viewModel.tripSearchQuery.value = query
            }
        }

        binding.btnClearTripSearch.setOnClickListener {
            binding.etSearchTrips.text?.clear()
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
        viewModel.tripSearchQuery.observe(viewLifecycleOwner) {
            renderTrips()
        }
    }

    private fun renderTrips() {
        val selectedStatus = viewModel.tripFilter.value ?: "Tất cả"
        updateChipVisuals(selectedStatus)

        val allTrips = viewModel.allTrips.value ?: return
        val rawQuery = viewModel.tripSearchQuery.value.orEmpty().trim()
        val normalizedQuery = normalizeForSearch(rawQuery)

        val matchedByQuery = if (normalizedQuery.isEmpty()) {
            allTrips
        } else {
            allTrips.filter { trip -> matchesTripQuery(trip, normalizedQuery) }
        }
        // 2. Đếm lại số lượng theo từng trạng thái dựa trên kết quả tìm được
        val upcomingCount = matchedByQuery.count { TripRepository.getTripStatus(it) == "Sắp đi" }
        val ongoingCount = matchedByQuery.count { TripRepository.getTripStatus(it) == "Đang đi" }
        val pastCount = matchedByQuery.count { TripRepository.getTripStatus(it) == "Đã đi" }

        binding.chipFilterAll.text = "Tất cả (${matchedByQuery.size})"
        binding.chipFilterUpcoming.text = "Sắp đi ($upcomingCount)"
        binding.chipFilterOngoing.text = "Đang đi ($ongoingCount)"
        binding.chipFilterPast.text = "Đã đi ($pastCount)"

        // 3. Lọc tiếp theo chip trạng thái đang chọn
        val filtered = if (selectedStatus == "Tất cả") {
            matchedByQuery
        } else {
            matchedByQuery.filter { TripRepository.getTripStatus(it) == selectedStatus }
        }

        tripAdapter.submitList(filtered)

        // 4. Hiển thị trạng thái trống phù hợp
        val isEmpty = filtered.isEmpty()
        binding.rvTrips.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.tvEmptyTrips.visibility = if (isEmpty) View.VISIBLE else View.GONE
        if (isEmpty) {
            binding.tvEmptyTrips.text = if (rawQuery.isNotEmpty()) {
                "Không tìm thấy chuyến đi nào khớp với \"$rawQuery\"."
            } else {
                "Chưa có chuyến đi nào trong mục này.\nHãy bấm nút + để tạo hành trình mới!"
            }
        }
    }

    // Kiểm tra khớp từ khóa theo tên, loại hình, bạn đồng hành hoặc ngày bắt đầu
    private fun matchesTripQuery(trip: TripEntity, normalizedQuery: String): Boolean {
        val searchableText = listOf(
            trip.name,
            trip.tripKind,
            trip.companion,
            trip.startDate
        ).joinToString(" ")
        return normalizeForSearch(searchableText).contains(normalizedQuery)
    }

    // Bỏ dấu tiếng Việt và chuyển chữ thường để tìm "da nang" vẫn ra "Đà Nẵng"
    private fun normalizeForSearch(input: String): String {
        val decomposed = Normalizer.normalize(input, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace('đ', 'd')
            .replace('Đ', 'D')
            .lowercase(Locale.getDefault())
            .trim()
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
