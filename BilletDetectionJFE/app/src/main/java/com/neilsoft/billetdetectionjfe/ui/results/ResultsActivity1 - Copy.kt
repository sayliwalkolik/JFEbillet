//package com.neilsoft.billetdetectionjfe.ui.results
//
//import android.content.Intent
//import android.os.Bundle
//import android.os.Handler
//import android.os.Looper
//import android.util.Log
//import android.view.View
//import android.widget.Toast
//import androidx.appcompat.app.AppCompatActivity
//import com.neilsoft.billetdetectionjfe.databinding.ActivityResultsBinding
//import com.neilsoft.billetdetectionjfe.network.BatchResultResponse
//import com.neilsoft.billetdetectionjfe.network.NetworkHelper
//import com.neilsoft.billetdetectionjfe.ui.camera.CameraActivity
//
//class ResultsActivity : AppCompatActivity() {
//
//    private lateinit var binding: ActivityResultsBinding
//    private lateinit var networkHelper: NetworkHelper
//    private var sessionId: String? = null
//    private val handler = Handler(Looper.getMainLooper())
//    private var retryCount = 0
//    private val maxRetries = 20 // Poll for up to 2 minutes (20 * 6 seconds)
//
//    companion object {
//        const val EXTRA_SESSION_ID = "session_id"
//        private const val TAG = "ResultsActivity"
//        private const val POLL_INTERVAL = 6000L // 6 seconds
//    }
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        binding = ActivityResultsBinding.inflate(layoutInflater)
//        setContentView(binding.root)
//
//        networkHelper = NetworkHelper()
//        sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
//
//        if (sessionId == null) {
//            Toast.makeText(this, "Invalid session ID", Toast.LENGTH_SHORT).show()
//            finish()
//            return
//        }
//
//        setupListeners()
//        showLoading()
//        fetchResults()
//    }
//
//    private fun setupListeners() {
//        binding.btnBackToCamera.setOnClickListener {
//            navigateBackToCamera()
//        }
//
//        binding.btnRetry.setOnClickListener {
//            retryCount = 0
//            showLoading()
//            fetchResults()
//        }
//    }
//
//    private fun fetchResults() {
//        networkHelper.getSessionResult(
//            sessionId = sessionId!!,
//            onSuccess = { response ->
//                runOnUiThread {
//                    displayResults(response)
//                }
//            },
//            onError = { errorMsg ->
//                runOnUiThread {
//                    showError(errorMsg)
//                }
//            },
//            onProcessing = {
//                runOnUiThread {
//                    handleProcessing()
//                }
//            }
//        )
//    }
//
//    private fun handleProcessing() {
//        if (retryCount < maxRetries) {
//            retryCount++
//            Log.d(TAG, "Results still processing... Retry $retryCount/$maxRetries")
//            binding.tvLoadingMessage.text = "Processing results... ($retryCount/$maxRetries)"
//
//            // Poll again after interval
//            handler.postDelayed({
//                fetchResults()
//            }, POLL_INTERVAL)
//        } else {
//            showError("Results are taking longer than expected. Please try again later.")
//        }
//    }
//
//    private fun showLoading() {
//        binding.loadingLayout.visibility = View.VISIBLE
//        binding.resultsLayout.visibility = View.GONE
//        binding.errorLayout.visibility = View.GONE
//        binding.tvLoadingMessage.text = "Fetching results..."
//    }
//
//    private fun showError(message: String) {
//        binding.loadingLayout.visibility = View.GONE
//        binding.resultsLayout.visibility = View.GONE
//        binding.errorLayout.visibility = View.VISIBLE
//        binding.tvErrorMessage.text = message
//    }
//
//    private fun displayResults(response: BatchResultResponse) {
//        binding.loadingLayout.visibility = View.GONE
//        binding.errorLayout.visibility = View.GONE
//        binding.resultsLayout.visibility = View.VISIBLE
//
//        val data = response.data
//        if (data != null) {
//            // Display all the data
//            binding.tvDeviceId.text = data.device_id
//            binding.tvDeviceUuid.text = data.device_uuid ?: "N/A"
//            binding.tvYardNo.text = data.yard_no
//            binding.tvBilletCount.text = data.billet_count.toString()
//            binding.tvUniqueQrCount.text = data.unique_qr_count.toString()
//            binding.tvVerificationStatus.text = data.verification_status
//            binding.tvSessionId.text = data.session_id
//            binding.tvSessionStart.text = formatDateTime(data.session_start)
//            binding.tvSessionEnd.text = formatDateTime(data.session_end)
//            binding.tvSessionDuration.text = String.format("%.2f seconds", data.session_duration)
//
//            // Display QR codes
//            if (data.qr_codes.isNotEmpty()) {
//                binding.tvQrCodes.text = data.qr_codes.joinToString("\n")
//            } else {
//                binding.tvQrCodes.text = "No QR codes detected"
//            }
//
//            // Set status color
//            when (data.verification_status.uppercase()) {
//                "PASS", "VERIFIED" -> {
//                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_green_dark))
//                }
//                "FAIL", "FAILED" -> {
//                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_red_dark))
//                }
//                else -> {
//                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_orange_dark))
//                }
//            }
//        } else {
//            showError("No data available in response")
//        }
//    }
//
//    private fun formatDateTime(dateTime: String): String {
//        // Simple formatting - you can enhance this
//        return dateTime.replace("T", " ").substringBefore(".")
//    }
//
//    private fun navigateBackToCamera() {
//        val intent = Intent(this, CameraActivity::class.java)
//        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
//        startActivity(intent)
//        finish()
//    }
//
//    override fun onDestroy() {
//        super.onDestroy()
//        handler.removeCallbacksAndMessages(null)
//    }
//}