package com.example.mytrip

import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Space
import android.widget.TextView
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatButton
import androidx.core.content.ContextCompat
import coil.load
import com.example.mytrip.databinding.ActivityMemoriesGalleryBinding
import com.example.mytrip.model.TripEntity
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.TripDetailViewModel
import com.example.mytrip.viewmodel.TripDetailViewModelFactory

class MemoriesGalleryActivity : AppCompatActivity() {

    private sealed class PhotoItem {
        data class UriPhoto(val uriString: String) : PhotoItem()
        data class DrawablePhoto(val resId: Int) : PhotoItem()
    }

    private lateinit var binding: ActivityMemoriesGalleryBinding

    private val viewModel: TripDetailViewModel by viewModels {
        TripDetailViewModelFactory(TripRepository.getInstance(this))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMemoriesGalleryBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnBackMemories.setOnClickListener { finish() }

        viewModel.allTrips.observe(this) { trips ->
            renderTripsMemories(trips)
        }
    }

    private fun renderTripsMemories(trips: List<TripEntity>) {
        binding.layoutMemoriesByTrip.removeAllViews()

        // Sắp xếp theo ngày khởi hành mới nhất trước và chỉ giữ chuyến đi có ảnh kỷ niệm
        val tripsWithPhotos = trips
            .sortedByDescending { it.startDate }
            .map { trip ->
                val photos = buildList {
                    trip.customMemoryUris.forEach { add(PhotoItem.UriPhoto(it)) }
                    trip.memories.forEach { add(PhotoItem.DrawablePhoto(it)) }
                }
                trip to photos
            }
            .filter { it.second.isNotEmpty() }

        val totalPhotos = tripsWithPhotos.sumOf { it.second.size }
        binding.tvMemoriesSummary.text = if (totalPhotos > 0) {
            "$totalPhotos ảnh kỷ niệm từ ${tripsWithPhotos.size} chuyến đi"
        } else {
            "Ảnh kỷ niệm được sắp xếp theo từng chuyến đi"
        }

        if (tripsWithPhotos.isEmpty()) {
            binding.layoutEmptyMemories.visibility = View.VISIBLE
            return
        }
        binding.layoutEmptyMemories.visibility = View.GONE

        val inkDark = ContextCompat.getColor(this, R.color.ink_dark)
        val mutedGray = ContextCompat.getColor(this, R.color.muted_gray)
        val seaDark = ContextCompat.getColor(this, R.color.sea_dark)

        tripsWithPhotos.forEach { (trip, photos) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card_rounded)
                setPadding(16.dp(), 16.dp(), 16.dp(), 16.dp())
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 14.dp()
                }
            }

            // Header của từng chuyến đi
            val headerRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    val intent = Intent(this@MemoriesGalleryActivity, TripDetailActivity::class.java).apply {
                        putExtra(TripRepository.EXTRA_TRIP_ID, trip.id)
                    }
                    startActivity(intent)
                }
            }

            val titleCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginEnd = 10.dp()
                }
            }

            val tvTripName = TextView(this).apply {
                text = trip.name
                setTextColor(inkDark)
                textSize = 16f
                setTypeface(typeface, Typeface.BOLD)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }

            val startVi = TripRepository.formatDateVi(trip.startDate)
            val endVi = TripRepository.formatDateVi(
                TripRepository.addDays(trip.startDate, (trip.days - 1).coerceAtLeast(0))
            )
            val tvDate = TextView(this).apply {
                text = "$startVi – $endVi • ${TripRepository.getTripStatus(trip)}"
                setTextColor(mutedGray)
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = 2.dp()
                }
            }

            titleCol.addView(tvTripName)
            titleCol.addView(tvDate)

            val tvCountBadge = TextView(this).apply {
                text = "${photos.size} ảnh"
                setTextColor(seaDark)
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
                setBackgroundResource(R.drawable.bg_chip_active)
                setPadding(10.dp(), 5.dp(), 10.dp(), 5.dp())
            }

            headerRow.addView(titleCol)
            headerRow.addView(tvCountBadge)
            card.addView(headerRow)

            // Lưới ảnh 3 cột
            val rows = photos.chunked(3)
            rows.forEachIndexed { rowIdx, rowItems ->
                val rowLayout = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    weightSum = 3f
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = if (rowIdx == 0) 12.dp() else 8.dp()
                    }
                }

                for (col in 0 until 3) {
                    val marginStartPx = if (col == 0) 0 else 4.dp()
                    val marginEndPx = if (col == 2) 0 else 4.dp()

                    if (col < rowItems.size) {
                        val photo = rowItems[col]
                        val tile = FrameLayout(this).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 102.dp(), 1f).apply {
                                marginStart = marginStartPx
                                marginEnd = marginEndPx
                            }
                            outlineProvider = roundedOutline(12.dp().toFloat())
                            clipToOutline = true
                            isClickable = true
                            isFocusable = true
                        }

                        val iv = ImageView(this).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            contentDescription = "Ảnh kỷ niệm ${trip.name}"
                        }

                        when (photo) {
                            is PhotoItem.UriPhoto -> {
                                iv.load(Uri.parse(photo.uriString)) {
                                    crossfade(true)
                                    error(R.drawable.img_danang)
                                }
                                tile.setOnClickListener {
                                    showPhotoZoomDialog(trip.name, uriString = photo.uriString)
                                }
                            }
                            is PhotoItem.DrawablePhoto -> {
                                iv.setImageResource(photo.resId)
                                tile.setOnClickListener {
                                    showPhotoZoomDialog(trip.name, resId = photo.resId)
                                }
                            }
                        }

                        tile.addView(iv)
                        rowLayout.addView(tile)
                    } else {
                        val emptySpace = Space(this).apply {
                            layoutParams = LinearLayout.LayoutParams(0, 102.dp(), 1f).apply {
                                marginStart = marginStartPx
                                marginEnd = marginEndPx
                            }
                        }
                        rowLayout.addView(emptySpace)
                    }
                }

                card.addView(rowLayout)
            }

            binding.layoutMemoriesByTrip.addView(card)
        }
    }

    private fun showPhotoZoomDialog(tripName: String, resId: Int? = null, uriString: String? = null) {
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card_rounded)
            setPadding(12.dp(), 12.dp(), 12.dp(), 12.dp())
        }

        val tvCaption = TextView(this).apply {
            text = tripName
            setTextColor(ContextCompat.getColor(context, R.color.ink_dark))
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(4.dp(), 0, 4.dp(), 8.dp())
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
            imageView.load(Uri.parse(uriString)) {
                crossfade(true)
                error(R.drawable.img_danang)
            }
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

        container.addView(tvCaption)
        container.addView(imageView)
        container.addView(btnClose)
        dialog.setContentView(container)
        dialog.show()
    }

    private fun roundedOutline(radiusPx: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()
}
