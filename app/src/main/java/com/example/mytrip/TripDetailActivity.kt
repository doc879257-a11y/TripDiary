package com.example.mytrip

import android.Manifest
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextUtils
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Space
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import coil.load
import com.example.mytrip.adapter.ExpenseAdapter
import com.example.mytrip.adapter.ExpenseRow
import com.example.mytrip.adapter.PackingAdapter
import com.example.mytrip.adapter.PackingListEntry
import com.example.mytrip.databinding.ActivityTripDetailBinding
import com.example.mytrip.databinding.DialogAddExpenseBinding
import com.example.mytrip.databinding.DialogPickPlaceBinding
import com.example.mytrip.model.Expense
import com.example.mytrip.model.PlaceEntity
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.TripDetailViewModel
import com.example.mytrip.viewmodel.TripDetailViewModelFactory
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class TripDetailActivity : AppCompatActivity() {

    private sealed class MemoryTile {
        data object AddButton : MemoryTile()
        data class UriPhoto(val uriString: String) : MemoryTile()
        data class DrawablePhoto(val resId: Int) : MemoryTile()
    }

    private lateinit var binding: ActivityTripDetailBinding

    private val viewModel: TripDetailViewModel by viewModels {
        TripDetailViewModelFactory(TripRepository.getInstance(this))
    }

    private lateinit var expenseAdapter: ExpenseAdapter
    private lateinit var packingAdapter: PackingAdapter

    private var resolvedTripId: Int = -1
    private var currentTrip: TripEntity? = null
    private var hasLoadedTrip: Boolean = false
    private var isObservingTrip: Boolean = false

    private var latestPlaces: List<PlaceEntity> = emptyList()
    private var placesById: Map<String, PlaceEntity> = emptyMap()
    private var onPlacesUpdatedInDialog: (() -> Unit)? = null

    private var activeTabIndex: Int = 0
    private var selectedPackingCategory: String = "Đồ cá nhân"
    private var lastRenderedMemories: Pair<List<Int>, List<String>>? = null
    private var pendingScrollToAddedPackingTitle: String? = null
    private var pendingScrollToAddedPackingCategory: String? = null
    private var preservedChecklistScrollY: Int? = null

    private lateinit var packingCatChips: List<Pair<TextView, String>>
    private var pendingCameraFile: File? = null

    private val pickImageLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
            if (uri == null) return@registerForActivityResult
            val trip = currentTrip ?: return@registerForActivityResult
            val savedUri = copyUriToMemoriesDir(uri) ?: uri.toString()
            viewModel.addMemoryUri(trip.id, savedUri)
            Toast.makeText(this, "Đã thêm ảnh kỷ niệm từ thư viện", Toast.LENGTH_SHORT).show()
        }

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success: Boolean ->
            val file = pendingCameraFile
            pendingCameraFile = null
            if (success && file != null && file.exists() && file.length() > 0L) {
                val trip = currentTrip ?: return@registerForActivityResult
                viewModel.addMemoryUri(trip.id, Uri.fromFile(file).toString())
                Toast.makeText(this, "Đã lưu ảnh chụp vào kỷ niệm", Toast.LENGTH_SHORT).show()
            } else {
                file?.delete()
            }
        }

    private val cameraPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted: Boolean ->
            if (granted) {
                launchCameraCapture()
            } else {
                Toast.makeText(this, "Cần cấp quyền Camera để chụp ảnh kỷ niệm", Toast.LENGTH_SHORT).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityTripDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        resolvedTripId = intent.getIntExtra(TripRepository.EXTRA_TRIP_ID, -1)

        val initialTab = intent.getStringExtra(TripRepository.EXTRA_INITIAL_TAB) ?: "plan"
        val defaultTab = if (initialTab == "cost") 1 else 0
        activeTabIndex = savedInstanceState?.getInt(KEY_ACTIVE_TAB, defaultTab) ?: defaultTab

        setupRecyclerViews()
        setupStaticInteractions()
        applyActiveTab(activeTabIndex)
        setupObservers()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_ACTIVE_TAB, activeTabIndex)
    }

    override fun onResume() {
        super.onResume()
        currentTrip?.let { renderAll(it) }
    }

    private fun setupRecyclerViews() {
        expenseAdapter = ExpenseAdapter { expenseIndex ->
            val trip = currentTrip ?: return@ExpenseAdapter
            viewModel.removeExpense(trip.id, expenseIndex)
        }
        binding.rvExpenses.apply {
            layoutManager = LinearLayoutManager(this@TripDetailActivity)
            adapter = expenseAdapter
            isNestedScrollingEnabled = false
            itemAnimator = null
        }

        packingAdapter = PackingAdapter { originalIndex ->
            val trip = currentTrip ?: return@PackingAdapter
            preservedChecklistScrollY = binding.nestedScrollTripDetail.scrollY
            viewModel.togglePackingItem(trip.id, originalIndex)
        }
        binding.rvPackingList.apply {
            layoutManager = LinearLayoutManager(this@TripDetailActivity)
            adapter = packingAdapter
            isNestedScrollingEnabled = false
            itemAnimator = null
        }
    }

    private fun setupObservers() {
        viewModel.allPlaces.observe(this) { places ->
            latestPlaces = places
            placesById = places.associateBy { it.id }
            currentTrip?.let { renderScheduleSection(it) }
            onPlacesUpdatedInDialog?.invoke()
        }

        if (resolvedTripId != -1) {
            observeTrip(resolvedTripId)
            viewModel.allTrips.observe(this) { trips ->
                if (!hasLoadedTrip && trips.isNotEmpty() && trips.none { it.id == resolvedTripId }) {
                    Toast.makeText(this, "Không tìm thấy thông tin chuyến đi", Toast.LENGTH_SHORT).show()
                    finish()
                }
            }
        } else {
            viewModel.allTrips.observe(this) { trips ->
                if (resolvedTripId == -1) {
                    val firstId = trips.firstOrNull()?.id
                    if (firstId != null) {
                        resolvedTripId = firstId
                        observeTrip(firstId)
                    }
                }
            }
        }
    }

    private fun observeTrip(tripId: Int) {
        if (isObservingTrip) return
        isObservingTrip = true
        viewModel.getTripById(tripId).observe(this) { trip ->
            if (trip == null) {
                if (hasLoadedTrip) {
                    Toast.makeText(this, "Không tìm thấy thông tin chuyến đi", Toast.LENGTH_SHORT).show()
                    finish()
                }
                return@observe
            }
            hasLoadedTrip = true
            currentTrip = trip
            renderAll(trip)
        }
    }

    private fun setupStaticInteractions() {
        binding.btnBack.setOnClickListener { finish() }

        binding.btnEditTrip.setOnClickListener {
            val trip = currentTrip ?: return@setOnClickListener
            if (!isTripEditable(trip)) {
                Toast.makeText(this, "Chuyến đi đã hoàn thành, không thể chỉnh sửa", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val editIntent = Intent(this, CreateTripActivity::class.java).apply {
                putExtra(TripRepository.EXTRA_TRIP_ID, trip.id)
            }
            startActivity(editIntent)
        }

        binding.tabSchedule.setOnClickListener { applyActiveTab(0) }
        binding.tabBudget.setOnClickListener { applyActiveTab(1) }
        binding.tabChecklist.setOnClickListener { applyActiveTab(2) }
        binding.tabMemories.setOnClickListener { applyActiveTab(3) }

        binding.btnAddPlace.setOnClickListener {
            val trip = currentTrip ?: return@setOnClickListener
            if (!isTripEditable(trip)) {
                Toast.makeText(this, "Chuyến đi đã hoàn thành, không thể thêm địa điểm", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val firstEditableDay = (0 until trip.days).firstOrNull { isDayEditable(trip, it) } ?: 0
            showPickPlaceDialog(trip, firstEditableDay)
        }

        binding.btnAddExpense.setOnClickListener {
            val trip = currentTrip ?: return@setOnClickListener
            showAddExpenseDialog(trip)
        }

        packingCatChips = listOf(
            binding.chipPackCatDocs to TripRepository.PACKING_CATEGORIES[0],
            binding.chipPackCatClothes to TripRepository.PACKING_CATEGORIES[1],
            binding.chipPackCatPersonal to TripRepository.PACKING_CATEGORIES[2],
            binding.chipPackCatElec to TripRepository.PACKING_CATEGORIES[3]
        )

        packingCatChips.forEach { (chip, cat) ->
            chip.setOnClickListener {
                selectedPackingCategory = cat
                updateChipGroup(packingCatChips, selectedPackingCategory)
            }
        }
        updateChipGroup(packingCatChips, selectedPackingCategory)

        binding.btnAddPackingItem.setOnClickListener {
            handleManualAddPackingItem()
        }

        binding.etNewPackingItem.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                handleManualAddPackingItem()
                true
            } else {
                false
            }
        }

        setupQuickPackingSuggestions()

        binding.btnSaveNote.setOnClickListener {
            val trip = currentTrip ?: return@setOnClickListener
            val noteContent = binding.etNewNote.text.toString().trim()
            if (noteContent.isEmpty()) {
                binding.etNewNote.error = "Vui lòng nhập nội dung nhật ký"
                binding.etNewNote.requestFocus()
                return@setOnClickListener
            }
            viewModel.addNote(trip.id, noteContent)
            binding.etNewNote.setText("")
            binding.etNewNote.error = null
        }
    }

    private fun handleManualAddPackingItem() {
        val trip = currentTrip ?: return
        val itemTitle = binding.etNewPackingItem.text?.toString()?.trim().orEmpty()
        if (itemTitle.isEmpty()) {
            binding.etNewPackingItem.error = "Vui lòng nhập tên vật dụng"
            binding.etNewPackingItem.requestFocus()
            return
        }
        binding.etNewPackingItem.text?.clear()
        binding.etNewPackingItem.error = null
        binding.etNewPackingItem.clearFocus()
        hideKeyboard(binding.etNewPackingItem)

        pendingScrollToAddedPackingTitle = itemTitle
        pendingScrollToAddedPackingCategory = selectedPackingCategory
        viewModel.addPackingItem(trip.id, itemTitle, selectedPackingCategory)
    }

    private fun hideKeyboard(targetView: View) {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(targetView.windowToken, 0)
    }

    private fun refreshChecklistLayout() {
        binding.root.post {
            binding.rvPackingList.requestLayout()
            binding.layoutPackingGroupsContainer.requestLayout()
            binding.layoutSectionChecklist.requestLayout()
            binding.nestedScrollTripDetail.requestLayout()
        }
    }

    private fun setupQuickPackingSuggestions() {
        val suggestions = listOf(
            "Kính râm" to "Đồ cá nhân",
            "Ô / Dù gấp" to "Đồ cá nhân",
            "Tai nghe" to "Điện tử",
            "Bình nước" to "Đồ cá nhân",
            "Áo khoác mỏng" to "Quần áo",
            "Khẩu trang" to "Đồ cá nhân"
        )
        binding.layoutPackingSuggestions.removeAllViews()
        suggestions.forEach { (title, category) ->
            val chip = TextView(this).apply {
                text = "+ $title"
                setTextColor(ContextCompat.getColor(context, R.color.ink_dark))
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_chip_inactive)
                setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
                isClickable = true
                isFocusable = true
                layoutParams = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                setOnClickListener {
                    val trip = currentTrip ?: return@setOnClickListener
                    val exists = trip.packingList.any { it.title.equals(title, ignoreCase = true) }
                    if (exists) {
                        Toast.makeText(context, "\"$title\" đã có trong danh sách", Toast.LENGTH_SHORT).show()
                    } else {
                        hideKeyboard(binding.etNewPackingItem)
                        pendingScrollToAddedPackingTitle = title
                        pendingScrollToAddedPackingCategory = category
                        viewModel.addPackingItem(trip.id, title, category)
                        Toast.makeText(context, "Đã thêm \"$title\"", Toast.LENGTH_SHORT).show()
                    }
                }
            }
            binding.layoutPackingSuggestions.addView(chip)
        }
    }

    private fun applyActiveTab(tabIndex: Int) {
        activeTabIndex = tabIndex.coerceIn(0, 3)
        val sections = listOf(
            binding.layoutSectionSchedule,
            binding.layoutSectionBudget,
            binding.layoutSectionChecklist,
            binding.layoutSectionMemories
        )
        val tabs = listOf(
            binding.tabSchedule,
            binding.tabBudget,
            binding.tabChecklist,
            binding.tabMemories
        )

        sections.forEachIndexed { idx, section ->
            section.visibility = if (idx == activeTabIndex) View.VISIBLE else View.GONE
        }

        val activeColor = ContextCompat.getColor(this, R.color.sea_dark)
        val mutedColor = ContextCompat.getColor(this, R.color.muted_gray)
        tabs.forEachIndexed { idx, tab ->
            if (idx == activeTabIndex) {
                tab.setBackgroundResource(R.drawable.bg_chip_active)
                tab.setTextColor(activeColor)
            } else {
                tab.background = null
                tab.setTextColor(mutedColor)
            }
        }

        if (activeTabIndex == 2) {
            refreshChecklistLayout()
        }
    }

    private fun renderAll(trip: TripEntity) {
        renderHero(trip)
        renderStats(trip)
        renderScheduleSection(trip)
        renderBudgetSection(trip)
        renderChecklistSection(trip)
        renderMemoriesSection(trip)
        applyActiveTab(activeTabIndex)
    }

    private fun isTripEditable(trip: TripEntity): Boolean {
        return TripRepository.getTripStatus(trip) != "Đã đi"
    }

    private fun isDayEditable(trip: TripEntity, dayIndex: Int): Boolean {
        val dayDate = TripRepository.addDays(trip.startDate, dayIndex)
        return dayDate >= TripRepository.todayString()
    }

    private fun renderHero(trip: TripEntity) {
        if (!trip.coverImageUrl.isNullOrBlank()) {
            binding.ivHeroCover.load(trip.coverImageUrl) {
                crossfade(true)
                placeholder(trip.coverImageResId)
                error(trip.coverImageResId)
            }
        } else {
            binding.ivHeroCover.setImageResource(trip.coverImageResId)
        }
        val editable = isTripEditable(trip)
        binding.btnEditTrip.visibility = if (editable) View.VISIBLE else View.GONE
        binding.btnAddPlace.visibility = if (editable) View.VISIBLE else View.GONE

        val status = TripRepository.getTripStatus(trip)
        binding.tvHeroBadge.text = "${trip.tripKind} • ${trip.companion} • $status"
        binding.tvTripDetailTitle.text = trip.name

        val startVi = TripRepository.formatDateVi(trip.startDate)
        val endDate = TripRepository.addDays(trip.startDate, (trip.days - 1).coerceAtLeast(0))
        val endVi = TripRepository.formatDateVi(endDate)
        binding.tvTripDetailDates.text = "$startVi – $endVi • ${trip.days} ngày"
    }

    private fun renderStats(trip: TripEntity) {
        val nights = (trip.days - 1).coerceAtLeast(0)
        binding.tvStatDays.text = "${trip.days}N${nights}Đ"
        binding.tvStatBudget.text = formatCompactMoney(trip.budget)

        val spent = TripRepository.getTotalSpent(trip)
        val spentPercent = if (trip.budget > 0L) ((spent * 100L) / trip.budget).toInt() else 0
        binding.tvStatSpentPercent.text = "$spentPercent%"
        val percentColor = if (spent > trip.budget) R.color.status_bad else R.color.coral_orange
        binding.tvStatSpentPercent.setTextColor(ContextCompat.getColor(this, percentColor))

        val checked = trip.packingList.count { it.isChecked }
        val total = trip.packingList.size
        binding.tvStatPacking.text = "$checked/$total"
    }

    // --- Section 1: Lịch trình ---

    private fun renderScheduleSection(trip: TripEntity) {
        binding.layoutScheduleDaysContainer.removeAllViews()
        val inkDark = ContextCompat.getColor(this, R.color.ink_dark)
        val mutedGray = ContextCompat.getColor(this, R.color.muted_gray)
        val seaDark = ContextCompat.getColor(this, R.color.sea_dark)

        for (dayIndex in 0 until trip.days) {
            val dayDate = TripRepository.addDays(trip.startDate, dayIndex)
            val shortDate = formatShortDate(dayDate)

            val dayCard = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_rounded)
                setPadding(16.dp(), 16.dp(), 16.dp(), 16.dp())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 12.dp()
                }
            }

            // Day Header: Day badge + "+ Thêm địa điểm" button
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val dayBadge = TextView(this).apply {
                text = "Ngày ${dayIndex + 1} • $shortDate"
                setTextColor(ContextCompat.getColor(context, R.color.white))
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_button_sea)
                setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
            }

            val spacer = Space(this).apply {
                layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
            }

            val dayEditable = isTripEditable(trip) && isDayEditable(trip, dayIndex)
            val btnAddDayPlace = TextView(this).apply {
                if (dayEditable) {
                    text = "+ Thêm địa điểm"
                    setTextColor(seaDark)
                    setBackgroundResource(R.drawable.bg_chip_active)
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        showPickPlaceDialog(trip, dayIndex)
                    }
                } else {
                    text = "Đã qua"
                    setTextColor(mutedGray)
                    setBackgroundResource(R.drawable.bg_chip_inactive)
                    isClickable = false
                    isFocusable = false
                }
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
            }

            headerRow.addView(dayBadge)
            headerRow.addView(spacer)
            headerRow.addView(btnAddDayPlace)
            dayCard.addView(headerRow)

            val stops = trip.plan.getOrNull(dayIndex).orEmpty()
            if (stops.isEmpty()) {
                val emptyTv = TextView(this).apply {
                    text = "Chưa có điểm dừng nào cho ngày này"
                    setTextColor(mutedGray)
                    textSize = 13f
                    setPadding(0, 12.dp(), 0, 2.dp())
                }
                dayCard.addView(emptyTv)
            } else {
                stops.forEachIndexed { stopIndex, placeId ->
                    val place = placesById[placeId]
                    val stopRow = buildStopRow(trip, dayIndex, stopIndex, placeId, place, inkDark, mutedGray, dayEditable)
                    dayCard.addView(stopRow)
                }
            }

            binding.layoutScheduleDaysContainer.addView(dayCard)
        }
    }

    private fun buildStopRow(
        trip: TripEntity,
        dayIndex: Int,
        stopIndex: Int,
        placeId: String,
        place: PlaceEntity?,
        inkDark: Int,
        mutedGray: Int,
        canDelete: Boolean
    ): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundResource(R.drawable.bg_input_field)
            setPadding(10.dp(), 10.dp(), 10.dp(), 10.dp())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 10.dp()
            }
        }

        val ivThumb = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(52.dp(), 52.dp())
            scaleType = ImageView.ScaleType.CENTER_CROP
            val fallbackRes = place?.imageResId ?: R.drawable.img_danang
            if (!place?.imageUrl.isNullOrBlank()) {
                load(place?.imageUrl) {
                    crossfade(true)
                    placeholder(fallbackRes)
                    error(fallbackRes)
                }
            } else {
                setImageResource(fallbackRes)
            }
            contentDescription = place?.name ?: placeId
            outlineProvider = roundedOutline(12.dp().toFloat())
            clipToOutline = true
        }

        val textCol = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = 12.dp()
                marginEnd = 8.dp()
            }
        }

        val tvTitle = TextView(this).apply {
            text = place?.name ?: placeId
            setTextColor(inkDark)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        val tvSub = TextView(this).apply {
            text = if (place != null) {
                "${place.city} • ${place.category}"
            } else {
                "Điểm dừng"
            }
            setTextColor(mutedGray)
            textSize = 12f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 2.dp()
            }
        }

        textCol.addView(tvTitle)
        textCol.addView(tvSub)
        val prefs = getSharedPreferences("visited_places", MODE_PRIVATE)
        val email = TripRepository.getInstance(this).getUser().email
        val key = "$email|${trip.id}|$dayIndex|$placeId"

        val visitedCheck = android.widget.CheckBox(this).apply {
            isChecked = prefs.getBoolean(key, false)
            text = if (isChecked) "Đã ghé thăm" else "Chưa ghé thăm"
            textSize = 12f
            setTextColor(inkDark)

            setOnCheckedChangeListener { _, checked ->
                prefs.edit().putBoolean(key, checked).apply()
                text = if (checked) "Đã ghé thăm" else "Chưa ghé thăm"
            }
        }

        textCol.addView(visitedCheck)

        val btnDelete = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(32.dp(), 32.dp())
            setPadding(6.dp(), 6.dp(), 6.dp(), 6.dp())
            setImageResource(R.drawable.ic_trash)
            contentDescription = "Xóa điểm dừng"
            isClickable = true
            isFocusable = true
            setOnClickListener {
                viewModel.removeStop(trip.id, dayIndex, stopIndex)
            }
        }

        row.addView(ivThumb)
        row.addView(textCol)
        if (canDelete) {
            row.addView(btnDelete)
        }
        return row
    }

    private fun showPickPlaceDialog(trip: TripEntity, initialDayIndex: Int) {
        if (!isTripEditable(trip)) {
            Toast.makeText(this, "Chuyến đi đã hoàn thành, không thể thêm địa điểm", Toast.LENGTH_SHORT).show()
            return
        }
        val editableDays = (0 until trip.days).filter { isDayEditable(trip, it) }
        if (editableDays.isEmpty()) {
            Toast.makeText(this, "Các ngày trong lịch trình đều đã qua, không thể chỉnh sửa", Toast.LENGTH_SHORT).show()
            return
        }

        val dialogBinding = DialogPickPlaceBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        var selectedDayIdx = if (initialDayIndex in editableDays) initialDayIndex else editableDays.first()

        fun updateDayHeaderAndChips() {
            val dayDate = formatShortDate(TripRepository.addDays(trip.startDate, selectedDayIdx))
            dialogBinding.tvPickPlaceSubtitle.text = "Thêm vào Ngày ${selectedDayIdx + 1} • $dayDate"

            dialogBinding.layoutPickPlaceDays.removeAllViews()
            if (trip.days > 1) {
                dialogBinding.scrollPickPlaceDays.visibility = View.VISIBLE
                for (i in 0 until trip.days) {
                    val isEditable = i in editableDays
                    val isSelected = i == selectedDayIdx
                    val chip = TextView(this).apply {
                        text = if (isEditable) "Ngày ${i + 1}" else "Ngày ${i + 1} (Đã qua)"
                        textSize = 12f
                        setTypeface(typeface, Typeface.BOLD)
                        setPadding(12.dp(), 6.dp(), 12.dp(), 6.dp())
                        setBackgroundResource(if (isSelected) R.drawable.bg_chip_active else R.drawable.bg_chip_inactive)
                        setTextColor(
                            ContextCompat.getColor(
                                context,
                                when {
                                    isSelected -> R.color.sea_dark
                                    isEditable -> R.color.ink_dark
                                    else -> R.color.muted_gray
                                }
                            )
                        )
                        alpha = if (isEditable) 1.0f else 0.55f
                        isClickable = true
                        isFocusable = true
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            marginEnd = 8.dp()
                        }
                        setOnClickListener {
                            if (!isEditable) {
                                Toast.makeText(context, "Ngày ${i + 1} đã qua, không thể thêm địa điểm", Toast.LENGTH_SHORT).show()
                                return@setOnClickListener
                            }
                            selectedDayIdx = i
                            updateDayHeaderAndChips()
                        }
                    }
                    dialogBinding.layoutPickPlaceDays.addView(chip)
                }
            } else {
                dialogBinding.scrollPickPlaceDays.visibility = View.GONE
            }
        }

        val inkDark = ContextCompat.getColor(this, R.color.ink_dark)
        val mutedGray = ContextCompat.getColor(this, R.color.muted_gray)
        val seaDark = ContextCompat.getColor(this, R.color.sea_dark)
        var googleResults: List<PlaceEntity> = emptyList()

        fun renderPlaces(query: String) {
            val allPlaces = latestPlaces
            val q = query.trim().lowercase(Locale.getDefault())
            val filteredLocal = if (q.isEmpty()) {
                allPlaces
            } else {
                allPlaces.filter { place ->
                    place.name.lowercase(Locale.getDefault()).contains(q) ||
                        place.city.lowercase(Locale.getDefault()).contains(q) ||
                        place.category.lowercase(Locale.getDefault()).contains(q)
                }
            }

            // Gộp kết quả Google Places (nếu vừa tìm) lên trước và lọc trùng ID
            val combined = buildList {
                addAll(googleResults)
                val googleIds = googleResults.map { it.id }.toSet()
                addAll(filteredLocal.filter { it.id !in googleIds })
            }

            dialogBinding.layoutPlaceResults.removeAllViews()
            dialogBinding.tvEmptyPlaces.visibility = if (combined.isEmpty()) View.VISIBLE else View.GONE

            combined.forEach { place ->
                val itemRow = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setBackgroundResource(R.drawable.bg_input_field)
                    setPadding(10.dp(), 10.dp(), 10.dp(), 10.dp())
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        bottomMargin = 8.dp()
                    }
                }

                val iv = ImageView(this).apply {
                    layoutParams = LinearLayout.LayoutParams(48.dp(), 48.dp())
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    if (!place.imageUrl.isNullOrBlank()) {
                        load(place.imageUrl) {
                            crossfade(true)
                            placeholder(place.imageResId)
                            error(place.imageResId)
                        }
                    } else {
                        setImageResource(place.imageResId)
                    }
                    contentDescription = place.name
                    outlineProvider = roundedOutline(10.dp().toFloat())
                    clipToOutline = true
                }

                val infoCol = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginStart = 10.dp()
                        marginEnd = 8.dp()
                    }
                }

                val tvName = TextView(this).apply {
                    text = if (place.isFromGoogle) "${place.name} (Online)" else place.name
                    setTextColor(inkDark)
                    textSize = 14f
                    setTypeface(typeface, Typeface.BOLD)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }

                val tvMeta = TextView(this).apply {
                    val locText = place.address?.takeIf { it.isNotBlank() && place.isFromGoogle }
                        ?: "${place.city} • ${place.category}"
                    text = "$locText • ★ ${place.rating}"
                    setTextColor(mutedGray)
                    textSize = 12f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }

                infoCol.addView(tvName)
                infoCol.addView(tvMeta)

                val tvAction = TextView(this).apply {
                    text = "+ Chọn"
                    setTextColor(seaDark)
                    textSize = 12f
                    setTypeface(typeface, Typeface.BOLD)
                    setBackgroundResource(R.drawable.bg_chip_active)
                    setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
                }

                itemRow.addView(iv)
                itemRow.addView(infoCol)
                itemRow.addView(tvAction)

                itemRow.setOnClickListener {
                    if (place.isFromGoogle) {
                        viewModel.saveAndAddGoogleStop(trip.id, selectedDayIdx, place) { added ->
                            if (added) {
                                dialog.dismiss()
                                Toast.makeText(
                                    this,
                                    "Đã lưu & thêm ${place.name} vào Ngày ${selectedDayIdx + 1}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    this,
                                    "${place.name} đã có trong Ngày ${selectedDayIdx + 1}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    } else {
                        viewModel.addStop(trip.id, selectedDayIdx, place.id) { added ->
                            if (added) {
                                dialog.dismiss()
                                Toast.makeText(
                                    this,
                                    "Đã thêm ${place.name} vào Ngày ${selectedDayIdx + 1}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                Toast.makeText(
                                    this,
                                    "${place.name} đã có trong Ngày ${selectedDayIdx + 1}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    }
                }

                dialogBinding.layoutPlaceResults.addView(itemRow)
            }
        }

        var dialogLiveSearchJob: Job? = null

        fun triggerGoogleSearch(hideKb: Boolean = true) {
            val query = dialogBinding.etSearchPlace.text?.toString()?.trim().orEmpty()
            if (query.isEmpty()) {
                if (hideKb) {
                    Toast.makeText(this, "Nhập tên địa điểm muốn tìm", Toast.LENGTH_SHORT).show()
                }
                return
            }
            if (hideKb) hideKeyboard(dialogBinding.etSearchPlace)
            dialogBinding.layoutGoogleSearchStatus.visibility = View.VISIBLE
            dialogBinding.pbGoogleSearch.visibility = View.VISIBLE
            dialogBinding.tvGoogleSearchHint.text = "Đang tìm gợi ý cho \"$query\"..."
            dialogBinding.btnSearchGoogle.isEnabled = false

            viewModel.searchGooglePlaces(query) { result ->
                if (!dialog.isShowing) return@searchGooglePlaces
                if (dialogBinding.etSearchPlace.text?.toString()?.trim() != query) return@searchGooglePlaces
                dialogBinding.pbGoogleSearch.visibility = View.GONE
                dialogBinding.btnSearchGoogle.isEnabled = true
                result.onSuccess { places ->
                    googleResults = places
                    dialogBinding.tvGoogleSearchHint.text = if (places.isEmpty()) {
                        "Không tìm thấy địa điểm phù hợp với \"$query\"."
                    } else {
                        "Gợi ý ${places.size} địa điểm phù hợp (kèm ảnh thực & GPS)"
                    }
                    renderPlaces(query)
                }.onFailure { err ->
                    googleResults = emptyList()
                    dialogBinding.tvGoogleSearchHint.text = err.message ?: "Không thể tìm kiếm trực tuyến, kiểm tra kết nối mạng"
                    renderPlaces(query)
                }
            }
        }

        updateDayHeaderAndChips()
        renderPlaces("")

        onPlacesUpdatedInDialog = {
            renderPlaces(dialogBinding.etSearchPlace.text?.toString().orEmpty())
        }
        dialog.setOnDismissListener {
            dialogLiveSearchJob?.cancel()
            onPlacesUpdatedInDialog = null
        }

        dialogBinding.btnSearchGoogle.setOnClickListener {
            triggerGoogleSearch(hideKb = true)
        }

        dialogBinding.etSearchPlace.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                triggerGoogleSearch(hideKb = true)
                true
            } else {
                false
            }
        }

        dialogBinding.etSearchPlace.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                val q = s?.toString().orEmpty()
                dialogLiveSearchJob?.cancel()
                if (q.isBlank()) {
                    googleResults = emptyList()
                    dialogBinding.layoutGoogleSearchStatus.visibility = View.GONE
                } else if (q.trim().length >= 2) {
                    dialogLiveSearchJob = lifecycleScope.launch {
                        delay(450L)
                        triggerGoogleSearch(hideKb = false)
                    }
                }
                renderPlaces(q)
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        dialogBinding.btnClosePickPlace.setOnClickListener { dialog.dismiss() }
        dialog.show()
    }

    // --- Section 2: Chi phí ---

    private fun renderBudgetSection(trip: TripEntity) {
        val spent = TripRepository.getTotalSpent(trip)
        val budget = trip.budget
        val isOverBudget = spent > budget
        val percent = if (budget > 0L) ((spent * 100L) / budget).toInt() else 0

        val badColor = ContextCompat.getColor(this, R.color.status_bad)
        val okColor = ContextCompat.getColor(this, R.color.status_ok)
        val seaPrimary = ContextCompat.getColor(this, R.color.sea_primary)
        val inkDark = ContextCompat.getColor(this, R.color.ink_dark)
        val mutedGray = ContextCompat.getColor(this, R.color.muted_gray)

        binding.tvBudgetPercentCircle.text = "$percent%"
        binding.tvBudgetPercentCircle.setTextColor(if (isOverBudget) badColor else seaPrimary)

        binding.tvBudgetSpent.text = "Đã chi: ${TripRepository.formatMoney(spent)}"
        binding.tvBudgetSpent.setTextColor(if (isOverBudget) badColor else inkDark)

        binding.tvBudgetTotal.text = "Ngân sách: ${TripRepository.formatMoney(budget)}"

        if (isOverBudget) {
            binding.tvBudgetRemaining.text = "Vượt ngân sách: ${TripRepository.formatMoney(spent - budget)}"
            binding.tvBudgetRemaining.setTextColor(badColor)
        } else {
            binding.tvBudgetRemaining.text = "Còn dư: ${TripRepository.formatMoney(budget - spent)}"
            binding.tvBudgetRemaining.setTextColor(okColor)
        }

        binding.progressBudget.progress = percent.coerceIn(0, 100)
        binding.progressBudget.progressTintList = ColorStateList.valueOf(
            if (isOverBudget) badColor else seaPrimary
        )

        // Category breakdown (all 5 categories from TripRepository.EXPENSE_CATEGORIES)
        binding.layoutCategoryBreakdown.removeAllViews()
        TripRepository.EXPENSE_CATEGORIES.forEach { category ->
            val catTotal = trip.expenses.filter { it.category == category }.sumOf { it.amount }
            val catPct = if (spent > 0L) ((catTotal * 100L) / spent).toInt() else 0

            val catContainer = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 10.dp()
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvCatName = TextView(this).apply {
                text = category
                setTextColor(inkDark)
                textSize = 13f
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvCatValue = TextView(this).apply {
                text = "${TripRepository.formatMoney(catTotal)} ($catPct%)"
                setTextColor(mutedGray)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
            }

            topRow.addView(tvCatName)
            topRow.addView(tvCatValue)

            val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
                max = 100
                progress = catPct.coerceIn(0, 100)
                progressTintList = ColorStateList.valueOf(seaPrimary)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    6.dp()
                ).apply {
                    topMargin = 5.dp()
                }
            }

            catContainer.addView(topRow)
            catContainer.addView(bar)
            binding.layoutCategoryBreakdown.addView(catContainer)
        }

        // Individual expenses list via ListAdapter + DiffUtil
        val expenseRows = trip.expenses.mapIndexed { index, expense ->
            ExpenseRow(index = index, expense = expense)
        }
        expenseAdapter.submitList(expenseRows)
        val isEmpty = expenseRows.isEmpty()
        binding.rvExpenses.visibility = if (isEmpty) View.GONE else View.VISIBLE
        binding.tvEmptyExpenses.visibility = if (isEmpty) View.VISIBLE else View.GONE
    }

    private fun showAddExpenseDialog(trip: TripEntity) {
        val dialogBinding = DialogAddExpenseBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(this)
            .setView(dialogBinding.root)
            .create()
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val categoryChips = listOf(
            dialogBinding.chipCatFood to TripRepository.EXPENSE_CATEGORIES[0],
            dialogBinding.chipCatTransport to TripRepository.EXPENSE_CATEGORIES[1],
            dialogBinding.chipCatStay to TripRepository.EXPENSE_CATEGORIES[2],
            dialogBinding.chipCatTicket to TripRepository.EXPENSE_CATEGORIES[3],
            dialogBinding.chipCatOther to TripRepository.EXPENSE_CATEGORIES[4]
        )

        var selectedCategory = TripRepository.EXPENSE_CATEGORIES[0]
        updateChipGroup(categoryChips, selectedCategory)

        categoryChips.forEach { (chip, category) ->
            chip.setOnClickListener {
                selectedCategory = category
                updateChipGroup(categoryChips, selectedCategory)
            }
        }

        dialogBinding.btnCancelExpense.setOnClickListener { dialog.dismiss() }

        dialogBinding.btnConfirmAddExpense.setOnClickListener {
            val name = dialogBinding.etExpenseName.text.toString().trim()
            val amountText = dialogBinding.etExpenseAmount.text.toString().trim()
            val amount = amountText.toLongOrNull()

            if (name.isEmpty()) {
                dialogBinding.etExpenseName.error = "Vui lòng nhập tên khoản chi"
                dialogBinding.etExpenseName.requestFocus()
                return@setOnClickListener
            }

            if (amount == null || amount <= 0L) {
                dialogBinding.etExpenseAmount.error = "Số tiền phải lớn hơn 0"
                dialogBinding.etExpenseAmount.requestFocus()
                return@setOnClickListener
            }

            viewModel.addExpense(trip.id, Expense(name, amount, selectedCategory))
            dialog.dismiss()
            Toast.makeText(this, "Đã thêm khoản chi", Toast.LENGTH_SHORT).show()
        }

        dialog.show()
    }

    // --- Section 3: Vật dụng ---

    private fun renderChecklistSection(trip: TripEntity) {
        val total = trip.packingList.size
        val checked = trip.packingList.count { it.isChecked }
        val percent = if (total > 0) (checked * 100) / total else 0

        binding.tvChecklistProgressText.text = "Đã chuẩn bị $checked/$total món · $percent%"
        binding.progressChecklist.progress = percent

        val indexedItems = trip.packingList.mapIndexed { index, item -> index to item }
        val knownSet = TripRepository.PACKING_CATEGORIES.toSet()
        val categoriesToShow = TripRepository.PACKING_CATEGORIES +
            indexedItems.map { it.second.category }.distinct().filter { it !in knownSet }

        val entries = buildList {
            categoriesToShow.forEach { category ->
                val groupItems = indexedItems.filter { it.second.category == category }
                if (groupItems.isEmpty() && category !in knownSet) return@forEach

                val groupChecked = groupItems.count { it.second.isChecked }
                add(
                    PackingListEntry.Header(
                        category = category,
                        checkedCount = groupChecked,
                        totalCount = groupItems.size
                    )
                )
                groupItems.forEach { (originalIndex, item) ->
                    add(
                        PackingListEntry.Item(
                            originalIndex = originalIndex,
                            packingItem = item
                        )
                    )
                }
            }
        }
        val scrollTargetTitle = pendingScrollToAddedPackingTitle
        val scrollTargetCategory = pendingScrollToAddedPackingCategory
        val savedScrollY = preservedChecklistScrollY
        pendingScrollToAddedPackingTitle = null
        pendingScrollToAddedPackingCategory = null
        preservedChecklistScrollY = null

        val targetAdapterIndex = if (scrollTargetTitle != null) {
            entries.indexOfLast { entry ->
                entry is PackingListEntry.Item &&
                    entry.packingItem.title.equals(scrollTargetTitle, ignoreCase = true) &&
                    (scrollTargetCategory == null || entry.packingItem.category == scrollTargetCategory)
            }
        } else {
            -1
        }

        packingAdapter.submitList(entries) {
            binding.root.post {
                binding.rvPackingList.requestLayout()
                binding.layoutPackingGroupsContainer.requestLayout()
                binding.layoutSectionChecklist.requestLayout()
                binding.nestedScrollTripDetail.requestLayout()

                if (targetAdapterIndex >= 0) {
                    binding.rvPackingList.post {
                        val itemView = binding.rvPackingList.layoutManager?.findViewByPosition(targetAdapterIndex)
                        val containerTop =
                            (binding.layoutSectionChecklist.parent as? View)?.top ?: 0
                        val targetY = if (itemView != null) {
                            containerTop +
                                binding.layoutSectionChecklist.top +
                                binding.layoutPackingGroupsContainer.top +
                                binding.rvPackingList.top +
                                itemView.top - 100.dp()
                        } else {
                            containerTop +
                                binding.layoutSectionChecklist.top +
                                binding.layoutPackingGroupsContainer.top
                        }
                        binding.nestedScrollTripDetail.smoothScrollTo(0, targetY.coerceAtLeast(0))
                    }
                } else if (savedScrollY != null) {
                    binding.nestedScrollTripDetail.scrollTo(0, savedScrollY)
                }
            }
        }
    }

    // --- Section 4: Kỷ niệm ---

    private fun renderMemoriesSection(trip: TripEntity) {
        val memoriesKey = trip.memories to trip.customMemoryUris
        if (memoriesKey != lastRenderedMemories) {
            lastRenderedMemories = memoriesKey
            renderMemoriesGrid(trip)
        }
        renderNotesList(trip)
    }

    private fun renderMemoriesGrid(trip: TripEntity) {
        binding.layoutMemoriesGridContainer.removeAllViews()

        val tiles = buildList {
            add(MemoryTile.AddButton)
            trip.customMemoryUris.forEach { add(MemoryTile.UriPhoto(it)) }
            trip.memories.forEach { add(MemoryTile.DrawablePhoto(it)) }
        }

        val inkDark = ContextCompat.getColor(this, R.color.ink_dark)
        val rows = tiles.chunked(3)
        rows.forEachIndexed { rowIdx, rowTiles ->
            val rowLayout = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                weightSum = 3f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    if (rowIdx < rows.size - 1) bottomMargin = 8.dp()
                }
            }

            for (col in 0 until 3) {
                if (col < rowTiles.size) {
                    val tileView = createMemoryTileView(trip, rowTiles[col], col, inkDark)
                    rowLayout.addView(tileView)
                } else {
                    val emptySpace = Space(this).apply {
                        layoutParams = LinearLayout.LayoutParams(0, 104.dp(), 1f).apply {
                            marginStart = 4.dp()
                        }
                    }
                    rowLayout.addView(emptySpace)
                }
            }

            binding.layoutMemoriesGridContainer.addView(rowLayout)
        }
    }

    private fun createMemoryTileView(
        trip: TripEntity,
        tile: MemoryTile,
        colIndex: Int,
        inkDark: Int
    ): View {
        val marginStartPx = if (colIndex == 0) 0 else 4.dp()
        val marginEndPx = if (colIndex == 2) 0 else 4.dp()

        return when (tile) {
            is MemoryTile.AddButton -> {
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setBackgroundResource(R.drawable.bg_input_field)
                    setPadding(8.dp(), 8.dp(), 8.dp(), 8.dp())
                    isClickable = true
                    isFocusable = true
                    layoutParams = LinearLayout.LayoutParams(0, 104.dp(), 1f).apply {
                        marginStart = marginStartPx
                        marginEnd = marginEndPx
                    }

                    val icon = ImageView(context).apply {
                        layoutParams = LinearLayout.LayoutParams(28.dp(), 28.dp())
                        setImageResource(R.drawable.ic_camera)
                        contentDescription = "Thêm ảnh"
                    }

                    val label = TextView(context).apply {
                        text = "+ Thêm ảnh"
                        setTextColor(inkDark)
                        textSize = 12f
                        setTypeface(typeface, Typeface.BOLD)
                        gravity = Gravity.CENTER
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply {
                            topMargin = 6.dp()
                        }
                    }

                    addView(icon)
                    addView(label)
                    setOnClickListener {
                        showAddPhotoChooserDialog(trip)
                    }
                }
            }

            is MemoryTile.UriPhoto -> {
                FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 104.dp(), 1f).apply {
                        marginStart = marginStartPx
                        marginEnd = marginEndPx
                    }
                    outlineProvider = roundedOutline(14.dp().toFloat())
                    clipToOutline = true
                    isClickable = true
                    isFocusable = true

                    val imageView = ImageView(context).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = "Ảnh kỷ niệm"
                    }
                    bindUriToImageView(imageView, tile.uriString, reqSize = 360)
                    addView(imageView)

                    setOnClickListener {
                        showPhotoZoomDialog(uriString = tile.uriString)
                    }
                }
            }

            is MemoryTile.DrawablePhoto -> {
                FrameLayout(this).apply {
                    layoutParams = LinearLayout.LayoutParams(0, 104.dp(), 1f).apply {
                        marginStart = marginStartPx
                        marginEnd = marginEndPx
                    }
                    outlineProvider = roundedOutline(14.dp().toFloat())
                    clipToOutline = true
                    isClickable = true
                    isFocusable = true

                    val imageView = ImageView(context).apply {
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageResource(tile.resId)
                        contentDescription = "Ảnh kỷ niệm"
                    }
                    addView(imageView)

                    setOnClickListener {
                        showPhotoZoomDialog(resId = tile.resId)
                    }
                }
            }
        }
    }

    private fun showAddPhotoChooserDialog(trip: TripEntity) {
        val options = arrayOf(
            "Chọn từ thư viện máy",
            "Chụp ảnh bằng Camera"
        )
        AlertDialog.Builder(this)
            .setTitle("Thêm ảnh kỷ niệm")
            .setItems(options) { _, which ->
                if (which == 0) {
                    pickImageLauncher.launch("image/*")
                } else {
                    if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED
                    ) {
                        launchCameraCapture()
                    } else {
                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                    }
                }
            }
            .setNegativeButton("Hủy", null)
            .show()
    }

    private fun launchCameraCapture() {
        try {
            val memoriesDir = File(filesDir, "memories").apply { if (!exists()) mkdirs() }
            val photoFile = File(memoriesDir, "cam_${System.currentTimeMillis()}.jpg")
            pendingCameraFile = photoFile
            val photoUri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                photoFile
            )
            takePictureLauncher.launch(photoUri)
        } catch (_: Exception) {
            Toast.makeText(this, "Không thể mở Camera trên thiết bị này", Toast.LENGTH_SHORT).show()
        }
    }

    private fun copyUriToMemoriesDir(sourceUri: Uri): String? {
        return try {
            val memoriesDir = File(filesDir, "memories").apply { if (!exists()) mkdirs() }
            val destFile = File(memoriesDir, "gal_${System.currentTimeMillis()}.jpg")
            contentResolver.openInputStream(sourceUri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            if (destFile.exists() && destFile.length() > 0L) {
                Uri.fromFile(destFile).toString()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun showPhotoZoomDialog(resId: Int? = null, uriString: String? = null) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card_rounded)
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
        }

        val imageView = ImageView(this).apply {
            layoutParams = LinearLayout.LayoutParams(310.dp(), 360.dp())
            scaleType = ImageView.ScaleType.FIT_CENTER
            adjustViewBounds = true
            outlineProvider = roundedOutline(14.dp().toFloat())
            clipToOutline = true
            contentDescription = "Xem ảnh phóng to"
        }

        if (resId != null) {
            imageView.setImageResource(resId)
        } else if (uriString != null) {
            bindUriToImageView(imageView, uriString, reqSize = 1080)
        }

        val btnClose = AppCompatButton(this).apply {
            text = "Đóng"
            isAllCaps = false
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setTextColor(ContextCompat.getColor(context, R.color.ink_dark))
            setBackgroundResource(R.drawable.bg_chip_inactive)
            stateListAnimator = null
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                44.dp()
            ).apply {
                topMargin = 10.dp()
            }
            setOnClickListener { dialog.dismiss() }
        }

        container.addView(imageView)
        container.addView(btnClose)
        dialog.setContentView(container)
        dialog.show()
    }

    private fun renderNotesList(trip: TripEntity) {
        binding.layoutNotesList.removeAllViews()
        val inkDark = ContextCompat.getColor(this, R.color.ink_dark)
        val mutedGray = ContextCompat.getColor(this, R.color.muted_gray)

        if (trip.notes.isEmpty()) {
            val emptyTv = TextView(this).apply {
                text = "Chưa có nhật ký nào. Hãy viết cảm nghĩ đầu tiên!"
                setTextColor(mutedGray)
                textSize = 13f
            }
            binding.layoutNotesList.addView(emptyTv)
            return
        }

        trip.notes.forEachIndexed { index, note ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_input_field)
                setPadding(12.dp(), 10.dp(), 12.dp(), 12.dp())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 8.dp()
                }
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val tvDate = TextView(this).apply {
                text = TripRepository.formatDateVi(note.date)
                setTextColor(mutedGray)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            }

            val btnDelete = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(28.dp(), 28.dp())
                setPadding(4.dp(), 4.dp(), 4.dp(), 4.dp())
                setImageResource(R.drawable.ic_trash)
                contentDescription = "Xóa ghi chú"
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    viewModel.removeNote(trip.id, index)
                }
            }

            topRow.addView(tvDate)
            topRow.addView(btnDelete)

            val tvContent = TextView(this).apply {
                text = note.content
                setTextColor(inkDark)
                textSize = 14f
                setLineSpacing(4f, 1f)
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 4.dp()
                }
            }

            card.addView(topRow)
            card.addView(tvContent)
            binding.layoutNotesList.addView(card)
        }
    }

    // --- Helpers ---

    private fun bindUriToImageView(imageView: ImageView, uriString: String, reqSize: Int) {
        val uri = Uri.parse(uriString)
        val bitmap = decodeSampledBitmapFromUri(uri, reqSize)
        if (bitmap != null) {
            imageView.setImageBitmap(bitmap)
        } else {
            try {
                imageView.setImageURI(uri)
            } catch (_: Exception) {
                imageView.setImageResource(R.drawable.img_danang)
            }
        }
    }

    private fun decodeSampledBitmapFromUri(uri: Uri, reqSize: Int): Bitmap? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOpts)
            }
            var inSampleSize = 1
            val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
            if (maxDim > reqSize && reqSize > 0) {
                while (maxDim / (inSampleSize * 2) >= reqSize) {
                    inSampleSize *= 2
                }
            }
            val decodeOpts = BitmapFactory.Options().apply { this.inSampleSize = inSampleSize }
            contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }
        } catch (_: Exception) {
            null
        }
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

    private fun formatCompactMoney(amount: Long): String {
        return when {
            amount >= 1_000_000L -> {
                if (amount % 1_000_000L == 0L) {
                    "${amount / 1_000_000L} Tr"
                } else {
                    String.format(Locale.forLanguageTag("vi-VN"), "%.1f Tr", amount / 1_000_000.0)
                }
            }
            amount >= 1_000L -> "${amount / 1_000L}K"
            else -> TripRepository.formatMoney(amount)
        }
    }

    private fun formatShortDate(yyyyMmDd: String): String {
        val parts = yyyyMmDd.split("-")
        return if (parts.size == 3) "${parts[2]}/${parts[1]}" else yyyyMmDd
    }

    private fun roundedOutline(radiusPx: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    companion object {
        private const val KEY_ACTIVE_TAB = "key_active_tab"
    }
}
