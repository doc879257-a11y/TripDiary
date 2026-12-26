package com.example.mytrip

import android.app.DatePickerDialog
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.mytrip.databinding.ActivityCreateTripBinding
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.TripDetailViewModel
import com.example.mytrip.viewmodel.TripDetailViewModelFactory
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class CreateTripActivity : AppCompatActivity() {

    private data class DestinationOption(
        val card: View,
        val badge: View,
        val imageResId: Int,
        val suggestedName: String,
        val airportCode: String
    )

    private lateinit var binding: ActivityCreateTripBinding

    private val viewModel: TripDetailViewModel by viewModels {
        TripDetailViewModelFactory(TripRepository.getInstance(this))
    }

    private var editTripId: Int = -1
    private var editingTrip: TripEntity? = null
    private var selectedCoverResId: Int = R.drawable.img_danang
    private var selectedStartDate: String = ""
    private var selectedDays: Int = 3
    private var selectedBudget: Long = 3_000_000L
    private var selectedCompanion: String = "Cặp đôi"
    private var selectedKind: String = "Biển"

    private lateinit var destinationOptions: List<DestinationOption>
    private lateinit var companionChips: List<Pair<TextView, String>>
    private lateinit var kindChips: List<Pair<TextView, String>>

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityCreateTripBinding.inflate(layoutInflater)
        setContentView(binding.root)

        initOptionGroups()
        loadInitialState()
        bindInteractions()
        refreshAllUi()
    }

    private fun initOptionGroups() {
        destinationOptions = listOf(
            DestinationOption(
                card = binding.cardDestDaNang,
                badge = binding.badgeDestDaNang,
                imageResId = R.drawable.img_danang,
                suggestedName = "Hè Đà Nẵng",
                airportCode = "DAD"
            ),
            DestinationOption(
                card = binding.cardDestHaLong,
                badge = binding.badgeDestHaLong,
                imageResId = R.drawable.img_halong,
                suggestedName = "Du thuyền Hạ Long",
                airportCode = "VDO"
            ),
            DestinationOption(
                card = binding.cardDestPhuQuoc,
                badge = binding.badgeDestPhuQuoc,
                imageResId = R.drawable.img_phuquoc,
                suggestedName = "Nghỉ dưỡng Phú Quốc",
                airportCode = "PQC"
            ),
            DestinationOption(
                card = binding.cardDestHoiAn,
                badge = binding.badgeDestHoiAn,
                imageResId = R.drawable.img_hoian,
                suggestedName = "Dạo phố Hội An",
                airportCode = "DAD"
            )
        )

        companionChips = listOf(
            binding.chipWhoSolo to "Một mình",
            binding.chipWhoCouple to "Cặp đôi",
            binding.chipWhoFamily to "Gia đình",
            binding.chipWhoFriends to "Bạn bè"
        )

        kindChips = listOf(
            binding.chipKindSea to "Biển",
            binding.chipKindMountain to "Núi",
            binding.chipKindCity to "Thành phố"
        )
    }

    private fun loadInitialState() {
        editTripId = intent.getIntExtra(TripRepository.EXTRA_TRIP_ID, -1)

        selectedCoverResId = R.drawable.img_danang
        selectedStartDate = TripRepository.addDays(TripRepository.todayString(), 14)
        selectedDays = 3
        selectedBudget = 3_000_000L
        selectedCompanion = "Cặp đôi"
        selectedKind = "Biển"

        if (editTripId != -1) {
            binding.tvCreateTitle.text = "Chỉnh sửa chuyến đi"
            binding.tvStepBadge.text = "Chỉnh sửa"
            binding.btnSaveTrip.text = "Lưu thay đổi"
            binding.switchDefaultChecklist.visibility = View.GONE
            binding.layoutDefaultChecklist.visibility = View.GONE
            binding.dividerChecklist.visibility = View.GONE
            binding.btnSaveTrip.isEnabled = false

            viewModel.getTripById(editTripId).observe(this) { existing ->
                if (existing != null && editingTrip == null) {
                    if (TripRepository.getTripStatus(existing) == "Đã đi") {
                        Toast.makeText(
                            this,
                            "Chuyến đi đã hoàn thành, không thể chỉnh sửa",
                            Toast.LENGTH_SHORT
                        ).show()
                        finish()
                        return@observe
                    }
                    editingTrip = existing
                    selectedCoverResId = existing.coverImageResId
                    selectedStartDate = existing.startDate
                    selectedDays = existing.days.coerceIn(1, 14)
                    selectedBudget = existing.budget.coerceAtLeast(500_000L)
                    selectedCompanion = existing.companion.ifBlank { "Cặp đôi" }
                    selectedKind = existing.tripKind.ifBlank { "Biển" }

                    binding.etTripName.setText(existing.name)
                    binding.etTripName.setSelection(existing.name.length)
                    val initialProgress = ((selectedBudget / 500_000L).toInt() - 1).coerceIn(0, 59)
                    binding.seekBarBudget.progress = initialProgress
                    binding.btnSaveTrip.isEnabled = true
                    refreshAllUi()
                }
            }
        } else {
            binding.tvCreateTitle.text = "Chuyến đi mới"
            binding.tvStepBadge.text = "Bước 1/1"
            binding.btnSaveTrip.text = "Bắt đầu hành trình"
            val initialProgress = ((selectedBudget / 500_000L).toInt() - 1).coerceIn(0, 59)
            binding.seekBarBudget.progress = initialProgress
        }
    }

    private fun bindInteractions() {
        binding.btnBack.setOnClickListener { finish() }

        destinationOptions.forEach { option ->
            option.card.setOnClickListener {
                selectedCoverResId = option.imageResId
                if (editingTrip == null && editTripId == -1) {
                    binding.etTripName.setText(option.suggestedName)
                    binding.etTripName.setSelection(option.suggestedName.length)
                    binding.etTripName.error = null
                }
                updateDestinationSelectionUi()
            }
        }

        binding.layoutDatePicker.setOnClickListener {
            openDatePickerDialog()
        }

        binding.btnMinusDays.setOnClickListener {
            if (selectedDays > 1) {
                selectedDays -= 1
                updateDurationAndBudgetUi()
            } else {
                Toast.makeText(this, "Số ngày tối thiểu là 1 ngày", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnPlusDays.setOnClickListener {
            if (selectedDays < 14) {
                selectedDays += 1
                updateDurationAndBudgetUi()
            } else {
                Toast.makeText(this, "Số ngày tối đa là 14 ngày", Toast.LENGTH_SHORT).show()
            }
        }

        binding.seekBarBudget.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    selectedBudget = (progress + 1) * 500_000L
                    updateBudgetUi()
                }
            }

            override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
        })

        companionChips.forEach { (chip, label) ->
            chip.setOnClickListener {
                selectedCompanion = label
                updateChipGroup(companionChips, selectedCompanion)
            }
        }

        kindChips.forEach { (chip, label) ->
            chip.setOnClickListener {
                selectedKind = label
                updateChipGroup(kindChips, selectedKind)
            }
        }

        binding.btnSaveTrip.setOnClickListener {
            saveTrip()
        }
    }

    private fun refreshAllUi() {
        updateDestinationSelectionUi()
        updateDurationAndBudgetUi()
        updateChipGroup(companionChips, selectedCompanion)
        updateChipGroup(kindChips, selectedKind)
    }

    private fun updateDestinationSelectionUi() {
        var matchedCode = "DAD"
        destinationOptions.forEach { option ->
            val isSelected = option.imageResId == selectedCoverResId
            option.badge.visibility = if (isSelected) View.VISIBLE else View.GONE
            if (isSelected) {
                matchedCode = option.airportCode
            }
        }
        binding.tvRouteDest.text = matchedCode
    }

    private fun updateDurationAndBudgetUi() {
        val nights = (selectedDays - 1).coerceAtLeast(0)
        val endDate = TripRepository.addDays(selectedStartDate, nights)

        binding.tvStartDateDisplay.text = "Ngày khởi hành: ${TripRepository.formatDateVi(selectedStartDate)}"
        binding.tvEndDateDisplay.text = "Ngày kết thúc dự kiến: ${TripRepository.formatDateVi(endDate)}"
        binding.tvDurationDays.text = "$selectedDays ngày $nights đêm"
        binding.progressRoute.progress = selectedDays

        updateBudgetUi()
    }

    private fun updateBudgetUi() {
        binding.tvBudgetAmount.text = TripRepository.formatMoney(selectedBudget)
        val perDay = selectedBudget / selectedDays.coerceAtLeast(1)
        binding.tvBudgetPerDay.text = "Ước tính chi phí: ≈ ${TripRepository.formatMoney(perDay)} / ngày"
    }

    private fun updateChipGroup(chips: List<Pair<TextView, String>>, selectedValue: String) {
        val activeColor = ContextCompat.getColor(this, R.color.sea_dark)
        val inactiveColor = ContextCompat.getColor(this, R.color.ink_dark)

        chips.forEach { (chip, value) ->
            if (value == selectedValue) {
                chip.setBackgroundResource(R.drawable.bg_chip_active)
                chip.setTextColor(activeColor)
            } else {
                chip.setBackgroundResource(R.drawable.bg_chip_inactive)
                chip.setTextColor(inactiveColor)
            }
        }
    }

    private fun openDatePickerDialog() {
        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        try {
            val parsed = sdf.parse(selectedStartDate)
            if (parsed != null) cal.time = parsed
        } catch (_: Exception) {
            // Use current calendar date as fallback
        }

        val dialog =DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                selectedStartDate = String.format(Locale.US, "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                updateDurationAndBudgetUi()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        if (editTripId == -1) {
            dialog.datePicker.minDate = System.currentTimeMillis() - 1000
        }
        dialog.show()
    }

    private fun saveTrip() {
        val validNameRegex = Regex("^[\\p{L}0-9\\s,–\\-]+$")
        val tripName = binding.etTripName.text.toString().trim()
        if (tripName.isEmpty()) {
            binding.etTripName.error = "Vui lòng nhập tên chuyến đi"
            binding.etTripName.requestFocus()
            Toast.makeText(this, "Vui lòng nhập tên chuyến đi", Toast.LENGTH_SHORT).show()
            return
        }

        val existing = editingTrip
        if (editTripId != -1 && existing == null) {
            Toast.makeText(this, "Đang tải thông tin chuyến đi, vui lòng thử lại", Toast.LENGTH_SHORT).show()
            return
        }
        if (tripName.length < 3 || tripName.length > 80 || !validNameRegex.matches(tripName)) {
            binding.etTripName.error = "Tên chuyến đi/điểm đến từ 3–80 ký tự, không chứa ký tự đặc biệt"
            binding.etTripName.requestFocus()
            return
        }

// Kiểm tra ngày khởi hành không được ở quá khứ khi tạo mới
        if (editTripId == -1 && selectedStartDate < TripRepository.todayString()) {
            Toast.makeText(this, "Ngày khởi hành phải từ hôm nay trở đi", Toast.LENGTH_SHORT).show()
            return
        }

        binding.btnSaveTrip.isEnabled = false
        lifecycleScope.launch {
            try {
                if (existing != null) {
                    val updatedTrip = existing.copy(
                        name = tripName,
                        coverImageResId = selectedCoverResId,
                        startDate = selectedStartDate,
                        days = selectedDays,
                        budget = selectedBudget,
                        companion = selectedCompanion,
                        tripKind = selectedKind
                    )
                    viewModel.updateTrip(updatedTrip)
                    Toast.makeText(
                        this@CreateTripActivity,
                        "Đã lưu thay đổi chuyến đi",
                        Toast.LENGTH_SHORT
                    ).show()
                    setResult(RESULT_OK)
                    finish()
                } else {
                    val packingList = if (binding.switchDefaultChecklist.isChecked) {
                        TripRepository.generatePackingList(selectedKind)
                    } else {
                        emptyList()
                    }
                    val emptyPlan = List(selectedDays) { emptyList<String>() }
                    val newTrip = TripEntity(
                        id = 0,
                        name = tripName,
                        coverImageResId = selectedCoverResId,
                        startDate = selectedStartDate,
                        days = selectedDays,
                        budget = selectedBudget,
                        companion = selectedCompanion,
                        tripKind = selectedKind,
                        plan = emptyPlan,
                        packingList = packingList
                    )
                    val newId = viewModel.insertTrip(newTrip)
                    val detailIntent = Intent(this@CreateTripActivity, TripDetailActivity::class.java).apply {
                        putExtra(TripRepository.EXTRA_TRIP_ID, newId.toInt())
                    }
                    startActivity(detailIntent)
                    finish()
                }
            } catch (_: Exception) {
                binding.btnSaveTrip.isEnabled = true
                Toast.makeText(
                    this@CreateTripActivity,
                    "Không thể lưu chuyến đi, vui lòng thử lại",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }
}
