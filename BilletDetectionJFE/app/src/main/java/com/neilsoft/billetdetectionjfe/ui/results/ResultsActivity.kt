package com.neilsoft.billetdetectionjfe.ui.results

import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.neilsoft.billetdetectionjfe.databinding.ActivityResultsBinding
import com.neilsoft.billetdetectionjfe.network.BatchResultResponse
import com.neilsoft.billetdetectionjfe.network.NetworkHelper
import com.neilsoft.billetdetectionjfe.ui.camera.CameraActivity

class ResultsActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResultsBinding
    private lateinit var networkHelper: NetworkHelper
    private var sessionId: String? = null

    companion object {
        const val EXTRA_SESSION_ID = "session_id"
        private const val TAG = "ResultsActivity"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResultsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        networkHelper = NetworkHelper()
        sessionId = intent.getStringExtra(EXTRA_SESSION_ID)

        Log.d(TAG, "🚀 ResultsActivity started")
        Log.d(TAG, "📋 Session ID: $sessionId")

        if (sessionId == null) {
            Log.e(TAG, "❌ No session ID provided")
            Toast.makeText(this, "Invalid session ID", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        setupListeners()
        showLoading()
        fetchResults()
    }

    private fun setupListeners() {
        binding.btnBackToCamera.setOnClickListener {
            Log.d(TAG, "⬅️ Back to camera clicked")
            navigateBackToCamera()
        }

        binding.btnRetry.setOnClickListener {
            Log.d(TAG, "🔄 Retry clicked")
            showLoading()
            fetchResults()
        }
    }

    private fun fetchResults() {
        Log.d(TAG, "📡 Starting result fetch with automatic retry")

        networkHelper.getSessionResultWithRetry(
            sessionId = sessionId!!,
            onSuccess = { result ->
                Log.d(TAG, "✅ Results received!")
                runOnUiThread {
                    displayResults(result)
                }
            },
            onError = { errorMessage ->
                Log.e(TAG, "❌ Failed: $errorMessage")
                runOnUiThread {
                    showError(errorMessage)
                }
            },
            onRetrying = { attempt, maxAttempts ->
                Log.d(TAG, "⏳ Waiting for results... ($attempt/$maxAttempts)")
                runOnUiThread {
                    updateLoadingMessage(attempt, maxAttempts)
                }
            },
            maxRetries = 10,      // 10 attempts
            retryDelayMs = 2000L   // 2 seconds = 20 seconds total
        )
    }

    private fun showLoading() {
        Log.d(TAG, "⌛ Showing loading state")
        binding.loadingLayout.visibility = View.VISIBLE
        binding.resultsLayout.visibility = View.GONE
        binding.errorLayout.visibility = View.GONE
        binding.tvLoadingMessage.text = "Fetching results...\n\nPlease wait..."
    }

    private fun updateLoadingMessage(attempt: Int, maxAttempts: Int) {
        binding.tvLoadingMessage.text = "Processing results...\nAttempt $attempt of $maxAttempts\n\nPlease wait..."
    }

    private fun showError(message: String) {
        Log.e(TAG, "❌ Showing error state: $message")
        binding.loadingLayout.visibility = View.GONE
        binding.resultsLayout.visibility = View.GONE
        binding.errorLayout.visibility = View.VISIBLE
        binding.tvErrorMessage.text = message
    }

    private fun displayResults(response: BatchResultResponse) {
        Log.d(TAG, "📊 Displaying results")

        binding.loadingLayout.visibility = View.GONE
        binding.errorLayout.visibility = View.GONE
        binding.resultsLayout.visibility = View.VISIBLE

        val data = response.data
        if (data != null) {
            Log.d(TAG, "✅ Valid data received")
            Log.d(TAG, "Yard: ${data.yard_no}, Count: ${data.billet_count}, Status: ${data.verification_status}")

            binding.tvDeviceId.text = data.device_id
            binding.tvDeviceUuid.text = data.device_uuid ?: "N/A"
            binding.tvYardNo.text = data.yard_no
            binding.tvBilletCount.text = data.billet_count.toString()
            binding.tvUniqueQrCount.text = data.unique_qr_count.toString()
            binding.tvVerificationStatus.text = data.verification_status
            binding.tvSessionId.text = data.session_id
            binding.tvSessionStart.text = formatDateTime(data.session_start)
            binding.tvSessionEnd.text = formatDateTime(data.session_end)
            binding.tvSessionDuration.text = String.format("%.2f seconds", data.session_duration)

            if (data.qr_codes.isNotEmpty()) {
                Log.d(TAG, "📋 ${data.qr_codes.size} QR codes found")
                binding.tvQrCodes.text = data.qr_codes.joinToString("\n")
            } else {
                Log.w(TAG, "⚠️ No QR codes detected")
                binding.tvQrCodes.text = "No QR codes detected"
            }

            when (data.verification_status.uppercase()) {
                "PASS", "VERIFIED", "MATCH" -> {
                    Log.d(TAG, "✅ Verification PASSED")
                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_green_dark))
                }
                "FAIL", "FAILED", "MISMATCH" -> {
                    Log.w(TAG, "❌ Verification FAILED")
                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_red_dark))
                }
                else -> {
                    Log.d(TAG, "⚠️ Verification status: ${data.verification_status}")
                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_orange_dark))
                }
            }

            Toast.makeText(this, "Results loaded successfully!", Toast.LENGTH_SHORT).show()
        } else {
            Log.e(TAG, "❌ No data in response")
            showError("No data available in response")
        }
    }

    private fun formatDateTime(dateTime: String): String {
        return try {
            dateTime.replace("T", " ").substringBefore(".")
        } catch (e: Exception) {
            Log.e(TAG, "Error formatting date: $dateTime", e)
            dateTime
        }
    }

    private fun navigateBackToCamera() {
        Log.d(TAG, "🔙 Navigating back to camera")
        val intent = Intent(this, CameraActivity::class.java)
        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
        startActivity(intent)
        finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        Log.d(TAG, "🛑 Activity destroying")
    }
}