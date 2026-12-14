package com.example.mytrip

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.example.mytrip.databinding.FragmentProfileBinding
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private val viewModel: MainViewModel by activityViewModels {
        MainViewModelFactory(TripRepository.getInstance(requireContext()))
    }

    private val repository: TripRepository by lazy {
        TripRepository.getInstance(requireContext())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupActions()
        observeViewModel()
        loadUserAndTheme()
    }

    override fun onResume() {
        super.onResume()
        loadUserAndTheme()
    }

    private fun loadUserAndTheme() {
        val user = repository.getUser()
        binding.tvProfileName.text = user.name
        binding.tvProfileEmail.text = user.email

        binding.switchDarkMode.setOnCheckedChangeListener(null)
        binding.switchDarkMode.isChecked = repository.isDarkMode()
        binding.switchDarkMode.setOnCheckedChangeListener { _, isChecked ->
            repository.setDarkMode(isChecked)
            val targetMode = if (isChecked) {
                AppCompatDelegate.MODE_NIGHT_YES
            } else {
                AppCompatDelegate.MODE_NIGHT_NO
            }
            if (AppCompatDelegate.getDefaultNightMode() != targetMode) {
                AppCompatDelegate.setDefaultNightMode(targetMode)
            }
        }
    }

    private fun observeViewModel() {
        viewModel.allTrips.observe(viewLifecycleOwner) { trips ->
            binding.tvStatTripsCount.text = trips.size.toString()
            val totalSpent = trips.sumOf { TripRepository.getTotalSpent(it) }
            binding.tvStatTotalSpent.text = formatCompactMoney(totalSpent)

            val totalMemories = trips.sumOf { it.customMemoryUris.size + it.memories.size }
            binding.tvMemoriesCountSubtitle.text = if (totalMemories > 0) {
                "$totalMemories ảnh đã lưu theo các chuyến đi"
            } else {
                "Xem lại ảnh kỷ niệm theo từng chuyến đi"
            }
        }

        viewModel.favoritePlaces.observe(viewLifecycleOwner) { favorites ->
            binding.tvStatFavCount.text = favorites.size.toString()
        }
    }

    private fun setupActions() {
        binding.btnViewMemories.setOnClickListener {
            startActivity(Intent(requireContext(), MemoriesGalleryActivity::class.java))
        }

        binding.btnLogout.setOnClickListener {
            viewLifecycleOwner.lifecycleScope.launch {
                withContext(Dispatchers.IO) {
                    repository.clearLocalUserData()
                    repository.logout()
                }
                val intent = Intent(requireContext(), AuthActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                activity?.finish()
            }
        }
    }

    private fun formatCompactMoney(amount: Long): String {
        return when {
            amount >= 1_000_000L -> {
                if (amount % 1_000_000L == 0L) {
                    "${amount / 1_000_000L} Tr"
                } else {
                    val value = amount / 1_000_000.0
                    "${String.format(Locale.US, "%.1f", value).replace('.', ',')} Tr"
                }
            }
            amount >= 1_000L -> "${amount / 1_000L} K"
            else -> TripRepository.formatMoney(amount)
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
