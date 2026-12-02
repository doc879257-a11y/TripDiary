package com.example.mytrip

import android.content.Intent
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.mytrip.databinding.ActivityAuthBinding
import com.example.mytrip.repository.TripRepository
import java.util.Locale

class AuthActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAuthBinding
    private var isRegisterMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityAuthBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (binding.etEmail.text.isNullOrBlank()) {
            binding.etEmail.setText("demo@mytrip.vn")
        }
        if (binding.etPassword.text.isNullOrBlank()) {
            binding.etPassword.setText("123456")
        }
        updateAuthModeUi()

        binding.tvToggleAuth.setOnClickListener {
            isRegisterMode = !isRegisterMode
            clearFieldErrors()
            updateAuthModeUi()
        }

        binding.btnSubmitAuth.setOnClickListener {
            handleAuthSubmit()
        }
    }

    private fun updateAuthModeUi() {
        if (isRegisterMode) {
            binding.layoutRegisterFields.visibility = View.VISIBLE
            binding.tvAuthTitle.text = "Tạo tài khoản mới"
            binding.tvAuthSubtitle.text = "Bắt đầu lưu giữ hành trình du lịch tuyệt vời cùng MyTrip"
            binding.btnSubmitAuth.text = "Đăng ký"
            binding.tvAuthSwitchPrompt.text = "Đã có tài khoản? "
            binding.tvToggleAuth.text = "Đăng nhập"
        } else {
            binding.layoutRegisterFields.visibility = View.GONE
            binding.tvAuthTitle.text = "Chào mừng trở lại"
            binding.tvAuthSubtitle.text = "Đăng nhập để tiếp tục lên kế hoạch cho chuyến đi tiếp theo của bạn"
            binding.btnSubmitAuth.text = "Đăng nhập"
            binding.tvAuthSwitchPrompt.text = "Chưa có tài khoản? "
            binding.tvToggleAuth.text = "Đăng ký"
        }
    }

    private fun clearFieldErrors() {
        binding.etEmail.error = null
        binding.etPassword.error = null
        binding.etFullName.error = null
        binding.etConfirmPassword.error = null
    }

    private fun handleAuthSubmit() {
        clearFieldErrors()

        val email = binding.etEmail.text.toString().trim()
        val password = binding.etPassword.text.toString()

        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.etEmail.error = "Email không hợp lệ"
            binding.etEmail.requestFocus()
            Toast.makeText(this, "Vui lòng nhập địa chỉ email hợp lệ", Toast.LENGTH_SHORT).show()
            return
        }

        if (password.length < 6) {
            binding.etPassword.error = "Mật khẩu phải có ít nhất 6 ký tự"
            binding.etPassword.requestFocus()
            Toast.makeText(this, "Mật khẩu phải có ít nhất 6 ký tự", Toast.LENGTH_SHORT).show()
            return
        }

        val displayName: String
        if (isRegisterMode) {
            val fullName = binding.etFullName.text.toString().trim()
            val confirmPassword = binding.etConfirmPassword.text.toString()

            if (fullName.isEmpty()) {
                binding.etFullName.error = "Vui lòng nhập họ và tên"
                binding.etFullName.requestFocus()
                Toast.makeText(this, "Vui lòng nhập họ và tên", Toast.LENGTH_SHORT).show()
                return
            }

            if (confirmPassword != password) {
                binding.etConfirmPassword.error = "Mật khẩu xác nhận không khớp"
                binding.etConfirmPassword.requestFocus()
                Toast.makeText(this, "Mật khẩu xác nhận không khớp", Toast.LENGTH_SHORT).show()
                return
            }

            displayName = fullName
        } else {
            val prefix = email.substringBefore("@").trim()
            displayName = if (prefix.isNotEmpty()) {
                prefix.replaceFirstChar { ch ->
                    if (ch.isLowerCase()) ch.titlecase(Locale.getDefault()) else ch.toString()
                }
            } else {
                "Người dùng"
            }
        }

        TripRepository.getInstance(this).saveUser(displayName, email)
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
