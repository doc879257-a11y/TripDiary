package com.example.mytrip

import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import com.example.mytrip.databinding.FragmentProfileBinding
import com.example.mytrip.repository.TripRepository
import com.example.mytrip.viewmodel.MainViewModel
import com.example.mytrip.viewmodel.MainViewModelFactory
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
        }

        viewModel.favoritePlaces.observe(viewLifecycleOwner) { favorites ->
            binding.tvStatFavCount.text = favorites.size.toString()
        }
    }

    private fun setupActions() {
        binding.btnResetData.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Đặt lại dữ liệu mẫu")
                .setMessage("Mọi thay đổi sẽ được khôi phục về dữ liệu mẫu ban đầu. Bạn có chắc chắn?")
                .setPositiveButton("Đặt lại") { _, _ ->
                    viewModel.resetData {
                        val ctx = context ?: return@resetData
                        Toast.makeText(
                            ctx,
                            "Đã đặt lại dữ liệu mẫu",
                            Toast.LENGTH_SHORT
                        ).show()
                        (activity as? MainActivity)?.selectTab(R.id.nav_home)
                    }
                }
                .setNegativeButton("Hủy", null)
                .show()
        }

        binding.btnLogout.setOnClickListener {
            repository.logout()
            val intent = Intent(requireContext(), AuthActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            }
            startActivity(intent)
            activity?.finish()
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
