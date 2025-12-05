package com.neilsoft.billetdetectionjfe.ui.login

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.neilsoft.billetdetectionjfe.R
import com.neilsoft.billetdetectionjfe.databinding.ActivityLoginBinding
import com.neilsoft.billetdetectionjfe.network.NetworkHelper
import com.neilsoft.billetdetectionjfe.ui.camera.CameraActivity
import com.neilsoft.billetdetectionjfe.utils.PreferencesManager

class LoginActivity : AppCompatActivity() {

    private lateinit var binding: ActivityLoginBinding
    private lateinit var prefsManager: PreferencesManager
    private val networkHelper = NetworkHelper()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        prefsManager = PreferencesManager(this)

        autofillCredentials()
        setupListeners()
    }

    private fun autofillCredentials() {
        binding.etUsername.setText("vaishnavigaikwad@neilsoft.com")
        binding.etPassword.setText("vaish123")
    }

    private fun setupListeners() {
        // Password visibility toggle
        binding.ivTogglePassword.setOnClickListener {
            if (binding.etPassword.inputType == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) {
                binding.etPassword.inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
                binding.ivTogglePassword.setImageResource(R.drawable.ic_visibility_off)
            } else {
                binding.etPassword.inputType = android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                binding.ivTogglePassword.setImageResource(R.drawable.ic_visibility)
            }
            binding.etPassword.setSelection(binding.etPassword.text?.length ?: 0)
        }

        // Login Button Click
        binding.btnLogin.setOnClickListener {
            performLogin()
        }

        // Enter key on password field
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                performLogin()
                true
            } else {
                false
            }
        }
    }

    private fun performLogin() {
        val username = binding.etUsername.text.toString().trim()
        val password = binding.etPassword.text.toString().trim()

        if (username.isEmpty() || password.isEmpty()) {
            Toast.makeText(this, "Please enter username and password", Toast.LENGTH_SHORT).show()
            return
        }

        showLoading(true)

        networkHelper.loginUser(
            username = username,
            password = password,
            onSuccess = { loginResponse ->
                runOnUiThread {
                    showLoading(false)
                    // Save user session with details from the successful response
                    prefsManager.saveUserSession(
                        userId = loginResponse.user_id ?: "error_no_id",
                        username = username,
                        token = "auth_token_${loginResponse.user_id}", // The API doesn't return a token, so creating a placeholder
                        role = "Operator" // Role is also not in response, using placeholder
                    )
                    Toast.makeText(this, "Login Successful!", Toast.LENGTH_SHORT).show()
                    navigateToCamera()
                }
            },
            onError = { errorMessage ->
                runOnUiThread {
                    showLoading(false)
                    Toast.makeText(this, "Login Failed: $errorMessage", Toast.LENGTH_LONG).show()
                }
            },
            onTimeout = {
                runOnUiThread {
                    showLoading(false)
                    Toast.makeText(this, "Connection timed out. Please check network.", Toast.LENGTH_LONG).show()
                }
            }
        )
    }

    private fun showLoading(show: Boolean) {
        if (show) {
            binding.progressBar.visibility = View.VISIBLE
            binding.btnLogin.isEnabled = false
            binding.btnLogin.alpha = 0.5f
        } else {
            binding.progressBar.visibility = View.GONE
            binding.btnLogin.isEnabled = true
            binding.btnLogin.alpha = 1.0f
        }
    }

    private fun navigateToCamera() {
        val intent = Intent(this, CameraActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        startActivity(intent)
        finish()
    }
}