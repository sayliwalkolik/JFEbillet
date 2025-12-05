//package com.neilsoft.billetdetectionjfe.network
//
//import android.util.Log
//import okhttp3.MediaType.Companion.toMediaTypeOrNull
//import okhttp3.MultipartBody
//import okhttp3.OkHttpClient
//import okhttp3.RequestBody.Companion.asRequestBody
//import okhttp3.logging.HttpLoggingInterceptor
//import retrofit2.Call
//import retrofit2.Callback
//import retrofit2.Response
//import retrofit2.Retrofit
//import retrofit2.converter.gson.GsonConverterFactory
//import retrofit2.http.*
//import java.io.File
//import java.util.concurrent.TimeUnit
//import com.google.gson.Gson
//
//// API Response Models
//data class QRDetectionResponse(
//    val status: String?,
//    val message: String,
//    val filename: String?,
//    val files: List<String>?,
//    val error: String?,
//    val batch_id: String?
//)
//
//data class LoginResponse(
//    val success: Boolean,
//    val user_id: String?,
//    val message: String?
//)
//
//data class SessionResponse(
//    val status: String,
//    val session_id: String,
//    val device_id: String?,
//    val message: String
//)
//
//// NEW: Batch Result Response Models
//data class BatchResultResponse(
//    val status: String,
//    val session_id: String?,
//    val result_file: String?,
//    val results_folder: String?,
//    val session_folder: String?,
//    val data: BatchReportData?,
//    val message: String?
//)
//
//data class BatchReportData(
//    val device_id: String,
//    val device_uuid: String?,
//    val yard_no: String,
//    val billet_count: Int,
//    val unique_qr_count: Int,
//    val verification_status: String,
//    val qr_codes: List<String>,
//    val session_id: String,
//    val session_start: String,
//    val session_end: String,
//    val session_duration: Double
//)
//
//// Django Authentication Service
//interface DjangoAuthService {
//    @POST("en/api/android")
//    @FormUrlEncoded
//    fun login(
//        @Field("username") username: String,
//        @Field("password") password: String
//    ): Call<LoginResponse>
//}
//
//// Flask Image Upload Service
//interface FlaskImageService {
//    @Multipart
//    @POST("upload_1x")
//    fun upload1xImage(
//        @Part image: MultipartBody.Part,
//        @Part("session_id") sessionId: okhttp3.RequestBody
//    ): Call<QRDetectionResponse>
//
//    @Multipart
//    @POST("upload_3x")
//    fun upload3xImage(
//        @Part image: MultipartBody.Part,
//        @Part("session_id") sessionId: okhttp3.RequestBody
//    ): Call<QRDetectionResponse>
//
//    @POST("batch_complete")
//    @FormUrlEncoded
//    fun sendBatchCompletion(
//        @Field("session_id") sessionId: String,
//        @Field("user_id") userId: String,
//        @Field("message") message: String = "Batch image acquisition completed"
//    ): Call<QRDetectionResponse>
//
//    @POST("start_session")
//    @FormUrlEncoded
//    fun startSession(
//        @Field("device_id") deviceId: String
//    ): Call<SessionResponse>
//
//    // NEW: Get session result
//    @GET("get_result/{session_id}")
//    fun getSessionResult(
//        @Path("session_id") sessionId: String
//    ): Call<BatchResultResponse>
//}
//
//// Network Manager
//object NetworkManager {
//    private const val DJANGO_BASE_URL = "http://10.1.3.32:8000/"
//    private const val FLASK_BASE_URL = "http://10.1.1.174:5000/"
//
//    private var djangoRetrofit: Retrofit? = null
//    private var flaskRetrofit: Retrofit? = null
//
//    private val loggingInterceptor = HttpLoggingInterceptor().apply {
//        level = HttpLoggingInterceptor.Level.BODY
//    }
//
//    private val okHttpClient = OkHttpClient.Builder()
//        .addInterceptor(loggingInterceptor)
//        .connectTimeout(15, TimeUnit.SECONDS)
//        .readTimeout(15, TimeUnit.SECONDS)
//        .writeTimeout(30, TimeUnit.SECONDS)
//        .build()
//
//    fun getDjangoService(): DjangoAuthService {
//        if (djangoRetrofit == null) {
//            djangoRetrofit = Retrofit.Builder()
//                .baseUrl(DJANGO_BASE_URL)
//                .client(okHttpClient)
//                .addConverterFactory(GsonConverterFactory.create())
//                .build()
//        }
//        return djangoRetrofit!!.create(DjangoAuthService::class.java)
//    }
//
//    fun getFlaskService(): FlaskImageService {
//        if (flaskRetrofit == null) {
//            flaskRetrofit = Retrofit.Builder()
//                .baseUrl(FLASK_BASE_URL)
//                .client(okHttpClient)
//                .addConverterFactory(GsonConverterFactory.create())
//                .build()
//        }
//        return flaskRetrofit!!.create(FlaskImageService::class.java)
//    }
//}
//
//// Network Helper Class
//class NetworkHelper {
//
//    fun loginUser(
//        username: String,
//        password: String,
//        onSuccess: (LoginResponse) -> Unit,
//        onError: (String) -> Unit,
//        onTimeout: () -> Unit
//    ) {
//        val djangoService = NetworkManager.getDjangoService()
//        Log.d("NetworkHelper", "Attempting login for user: $username on Django server")
//
//        val call = djangoService.login(username, password)
//        call.enqueue(object : Callback<LoginResponse> {
//            override fun onResponse(
//                call: Call<LoginResponse>,
//                response: Response<LoginResponse>
//            ) {
//                if (response.isSuccessful && response.body() != null) {
//                    val loginResponse = response.body()!!
//                    if (loginResponse.success) {
//                        Log.d("NetworkHelper", "Login successful for user: $username")
//                        Log.d("NetworkHelper", "User ID from server: ${loginResponse.user_id}")
//                        onSuccess(loginResponse)
//                    } else {
//                        Log.e("NetworkHelper", "Login failed: ${loginResponse.message}")
//                        onError(loginResponse.message ?: "Login failed")
//                    }
//                } else {
//                    val errorBody = response.errorBody()?.string() ?: "No error details"
//                    Log.e("NetworkHelper", "Login failed: ${response.code()} - $errorBody")
//                    onError("Login failed. Please register user first.")
//                }
//            }
//
//            override fun onFailure(call: Call<LoginResponse>, t: Throwable) {
//                Log.e("NetworkHelper", "Login network error", t)
//                if (t is java.net.SocketTimeoutException ||
//                    t is java.net.ConnectException ||
//                    t.message?.contains("timeout", ignoreCase = true) == true) {
//                    onTimeout()
//                } else {
//                    onError("Network error: ${t.message}")
//                }
//            }
//        })
//    }
//
//    fun upload1xImage(
//        imageFile: File,
//        sessionId: String,
//        onSuccess: (QRDetectionResponse) -> Unit,
//        onError: (String) -> Unit
//    ) {
//        val requestFile = imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
//        val imagePart = MultipartBody.Part.createFormData("image", imageFile.name, requestFile)
//        val sessionIdBody = okhttp3.RequestBody.create("text/plain".toMediaTypeOrNull(), sessionId)
//
//        val flaskService = NetworkManager.getFlaskService()
//        Log.d("NetworkHelper", "Uploading 1x image to Flask server: ${imageFile.name} for session: $sessionId")
//
//        flaskService.upload1xImage(imagePart, sessionIdBody).enqueue(
//            object : Callback<QRDetectionResponse> {
//                override fun onResponse(
//                    call: Call<QRDetectionResponse>,
//                    response: Response<QRDetectionResponse>
//                ) {
//                    if (response.isSuccessful && response.body() != null) {
//                        onSuccess(response.body()!!)
//                    } else {
//                        val errorBody = response.errorBody()?.string() ?: "No error details"
//                        Log.e("NetworkHelper", "1x Upload failed: ${response.code()} - $errorBody")
//                        onError("1x Upload failed: ${response.code()} - ${response.message()}")
//                    }
//                }
//
//                override fun onFailure(call: Call<QRDetectionResponse>, t: Throwable) {
//                    Log.e("NetworkHelper", "1x Network error", t)
//                    onError("1x Network error: ${t.message}")
//                }
//            }
//        )
//    }
//
//    fun upload3xImage(
//        imageFile: File,
//        sessionId: String,
//        onSuccess: (QRDetectionResponse) -> Unit,
//        onError: (String) -> Unit
//    ) {
//        val requestFile = imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
//        val imagePart = MultipartBody.Part.createFormData("image", imageFile.name, requestFile)
//        val sessionIdBody = okhttp3.RequestBody.create("text/plain".toMediaTypeOrNull(), sessionId)
//
//        val flaskService = NetworkManager.getFlaskService()
//        Log.d("NetworkHelper", "Uploading 3x image to Flask server: ${imageFile.name} for session: $sessionId")
//
//        flaskService.upload3xImage(imagePart, sessionIdBody).enqueue(
//            object : Callback<QRDetectionResponse> {
//                override fun onResponse(
//                    call: Call<QRDetectionResponse>,
//                    response: Response<QRDetectionResponse>
//                ) {
//                    if (response.isSuccessful && response.body() != null) {
//                        onSuccess(response.body()!!)
//                    } else {
//                        val errorBody = response.errorBody()?.string() ?: "No error details"
//                        Log.e("NetworkHelper", "3x Upload failed: ${response.code()} - $errorBody")
//                        onError("3x Upload failed: ${response.code()} - ${response.message()} Details: $errorBody")
//                    }
//                }
//
//                override fun onFailure(call: Call<QRDetectionResponse>, t: Throwable) {
//                    Log.e("NetworkHelper", "3x Network error", t)
//                    onError("3x Network error: ${t.message}")
//                }
//            }
//        )
//    }
//
//    fun startSession(
//        deviceId: String,
//        onSuccess: (SessionResponse) -> Unit,
//        onError: (String) -> Unit
//    ) {
//        val flaskService = NetworkManager.getFlaskService()
//        Log.d("NetworkHelper", "Starting session on Flask server with device_id: $deviceId")
//
//        flaskService.startSession(deviceId).enqueue(object : Callback<SessionResponse> {
//            override fun onResponse(call: Call<SessionResponse>, response: Response<SessionResponse>) {
//                if (response.isSuccessful && response.body() != null) {
//                    Log.d("NetworkHelper", "Session started successfully: ${response.body()?.session_id}")
//                    onSuccess(response.body()!!)
//                } else {
//                    val errorBody = response.errorBody()?.string() ?: "No error details"
//                    Log.e("NetworkHelper", "Session start failed: ${response.code()} - $errorBody")
//                    onError("Session start failed: ${response.code()}")
//                }
//            }
//
//            override fun onFailure(call: Call<SessionResponse>, t: Throwable) {
//                Log.e("NetworkHelper", "Session start network error", t)
//                onError("Network error: ${t.message}")
//            }
//        })
//    }
//
//    fun sendBatchCompletion(
//        sessionId: String,
//        userId: String,
//        onSuccess: (QRDetectionResponse) -> Unit,
//        onError: (String) -> Unit
//    ) {
//        val flaskService = NetworkManager.getFlaskService()
//        Log.d("NetworkHelper", "Sending batch completion to Flask server for session: $sessionId, user: $userId")
//
//        flaskService.sendBatchCompletion(sessionId, userId).enqueue(
//            object : Callback<QRDetectionResponse> {
//                override fun onResponse(
//                    call: Call<QRDetectionResponse>,
//                    response: Response<QRDetectionResponse>
//                ) {
//                    if (response.isSuccessful && response.body() != null) {
//                        onSuccess(response.body()!!)
//                    } else {
//                        val errorBody = response.errorBody()?.string() ?: "No error details"
//                        Log.e("NetworkHelper", "Batch completion failed: ${response.code()} - $errorBody")
//                        onError("Batch completion failed: ${response.code()} - ${response.message()}")
//                    }
//                }
//
//                override fun onFailure(call: Call<QRDetectionResponse>, t: Throwable) {
//                    Log.e("NetworkHelper", "Batch completion network error", t)
//                    onError("Batch completion network error: ${t.message}")
//                }
//            }
//        )
//    }
//
//    // NEW: Get session result with proper status code handling
//    fun getSessionResult(
//        sessionId: String,
//        onSuccess: (BatchResultResponse) -> Unit,
//        onError: (String) -> Unit,
//        onProcessing: () -> Unit
//    ) {
//        val flaskService = NetworkManager.getFlaskService()
//        Log.d("NetworkHelper", "🔍 Fetching result for session: $sessionId")
//
//        flaskService.getSessionResult(sessionId).enqueue(
//            object : Callback<BatchResultResponse> {
//                override fun onResponse(
//                    call: Call<BatchResultResponse>,
//                    response: Response<BatchResultResponse>
//                ) {
//                    val responseCode = response.code()
//                    Log.d("NetworkHelper", "📡 Response code: $responseCode")
//
//                    when (responseCode) {
//                        200 -> {
//                            // Success - result found
//                            if (response.body() != null) {
//                                val result = response.body()!!
//                                Log.d("NetworkHelper", "✅ Result retrieved successfully")
//                                Log.d("NetworkHelper", "Status: ${result.status}")
//                                Log.d("NetworkHelper", "Billet count: ${result.data?.billet_count}")
//                                Log.d("NetworkHelper", "Verification: ${result.data?.verification_status}")
//                                onSuccess(result)
//                            } else {
//                                Log.e("NetworkHelper", "❌ Response body is null")
//                                onError("Empty response from server")
//                            }
//                        }
//                        202 -> {
//                            // Processing - results not ready yet (Accepted)
//                            Log.d("NetworkHelper", "⏳ Results still processing (202 Accepted)")
//                            val errorBody = response.errorBody()?.string()
//                            Log.d("NetworkHelper", "Response body: $errorBody")
//                            onProcessing()
//                        }
//                        404 -> {
//                            // Not found - could be session not found or still processing
//                            try {
//                                val errorBody = response.errorBody()?.string()
//                                Log.e("NetworkHelper", "404 Response: $errorBody")
//
//                                // Try to parse the error response
//                                val gson = Gson()
//                                val errorResponse = gson.fromJson(errorBody, BatchResultResponse::class.java)
//
//                                // Check if it's actually a processing status
//                                if (errorResponse?.status == "processing") {
//                                    Log.d("NetworkHelper", "⏳ Server returned 404 but status is 'processing'")
//                                    onProcessing()
//                                } else {
//                                    Log.e("NetworkHelper", "❌ Results not found")
//                                    onError(errorResponse?.message ?: "Results not found for this session")
//                                }
//                            } catch (e: Exception) {
//                                Log.e("NetworkHelper", "Error parsing 404 response", e)
//                                onError("Results not found for this session")
//                            }
//                        }
//                        500 -> {
//                            // Server error
//                            val errorBody = response.errorBody()?.string() ?: "Server error"
//                            Log.e("NetworkHelper", "❌ Server error (500): $errorBody")
//                            onError("Server error occurred. Please try again.")
//                        }
//                        else -> {
//                            // Other unexpected response codes
//                            val errorBody = response.errorBody()?.string() ?: "Unknown error"
//                            Log.e("NetworkHelper", "❌ Unexpected response: $responseCode - $errorBody")
//                            onError("Failed to get result: HTTP $responseCode")
//                        }
//                    }
//                }
//
//                override fun onFailure(call: Call<BatchResultResponse>, t: Throwable) {
//                    Log.e("NetworkHelper", "❌ Network error while fetching result", t)
//                    Log.e("NetworkHelper", "Error type: ${t.javaClass.simpleName}")
//                    Log.e("NetworkHelper", "Error message: ${t.message}")
//                    onError("Network error: ${t.message ?: "Connection failed"}")
//                }
//            }
//        )
//    }
//}
//
//
//--------------------------------------------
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
//        Log.d(TAG, "🚀 ResultsActivity started")
//        Log.d(TAG, "📋 Session ID: $sessionId")
//
//        if (sessionId == null) {
//            Log.e(TAG, "❌ No session ID provided")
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
//            Log.d(TAG, "⬅️ Back to camera clicked")
//            navigateBackToCamera()
//        }
//
//        binding.btnRetry.setOnClickListener {
//            Log.d(TAG, "🔄 Retry clicked - resetting counter")
//            retryCount = 0
//            showLoading()
//            fetchResults()
//        }
//    }
//
//    private fun fetchResults() {
//        Log.d(TAG, "📡 Fetching results for session: $sessionId (attempt ${retryCount + 1}/$maxRetries)")
//
//        networkHelper.getSessionResult(
//            sessionId = sessionId!!,
//            onSuccess = { response ->
//                Log.d(TAG, "✅ Success callback triggered")
//                Log.d(TAG, "Response status: ${response.status}")
//                Log.d(TAG, "Data available: ${response.data != null}")
//
//                runOnUiThread {
//                    // Cancel any pending retries
//                    handler.removeCallbacksAndMessages(null)
//                    displayResults(response)
//                }
//            },
//            onError = { errorMsg ->
//                Log.e(TAG, "❌ Error callback triggered: $errorMsg")
//
//                runOnUiThread {
//                    // Cancel any pending retries
//                    handler.removeCallbacksAndMessages(null)
//                    showError(errorMsg)
//                }
//            },
//            onProcessing = {
//                Log.d(TAG, "⏳ Processing callback triggered")
//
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
//            Log.d(TAG, "⏳ Results still processing... Retry $retryCount/$maxRetries")
//            Log.d(TAG, "⏰ Will retry in ${POLL_INTERVAL / 1000} seconds")
//
//            binding.tvLoadingMessage.text = "Processing results...\nAttempt $retryCount of $maxRetries\n\nPlease wait..."
//
//            // Schedule next poll
//            handler.postDelayed({
//                Log.d(TAG, "⏰ Retry timer triggered")
//                fetchResults()
//            }, POLL_INTERVAL)
//        } else {
//            Log.e(TAG, "⚠️ Max retries reached ($maxRetries)")
//            showError("Results are taking longer than expected.\n\nThe processing may still be in progress.\nPlease try again in a few moments.")
//        }
//    }
//
//    private fun showLoading() {
//        Log.d(TAG, "⌛ Showing loading state")
//        binding.loadingLayout.visibility = View.VISIBLE
//        binding.resultsLayout.visibility = View.GONE
//        binding.errorLayout.visibility = View.GONE
//        binding.tvLoadingMessage.text = if (retryCount == 0) {
//            "Fetching results...\n\nPlease wait..."
//        } else {
//            "Processing results...\nAttempt $retryCount of $maxRetries\n\nPlease wait..."
//        }
//    }
//
//    private fun showError(message: String) {
//        Log.e(TAG, "❌ Showing error state: $message")
//        binding.loadingLayout.visibility = View.GONE
//        binding.resultsLayout.visibility = View.GONE
//        binding.errorLayout.visibility = View.VISIBLE
//        binding.tvErrorMessage.text = message
//    }
//
//    private fun displayResults(response: BatchResultResponse) {
//        Log.d(TAG, "📊 Displaying results")
//
//        binding.loadingLayout.visibility = View.GONE
//        binding.errorLayout.visibility = View.GONE
//        binding.resultsLayout.visibility = View.VISIBLE
//
//        val data = response.data
//        if (data != null) {
//            Log.d(TAG, "✅ Valid data received")
//            Log.d(TAG, "Yard: ${data.yard_no}, Count: ${data.billet_count}, Status: ${data.verification_status}")
//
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
//                Log.d(TAG, "📋 ${data.qr_codes.size} QR codes found")
//                binding.tvQrCodes.text = data.qr_codes.joinToString("\n")
//            } else {
//                Log.w(TAG, "⚠️ No QR codes detected")
//                binding.tvQrCodes.text = "No QR codes detected"
//            }
//
//            // Set status color based on verification
//            when (data.verification_status.uppercase()) {
//                "PASS", "VERIFIED", "MATCH" -> {
//                    Log.d(TAG, "✅ Verification PASSED")
//                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_green_dark))
//                }
//                "FAIL", "FAILED", "MISMATCH" -> {
//                    Log.w(TAG, "❌ Verification FAILED")
//                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_red_dark))
//                }
//                else -> {
//                    Log.d(TAG, "⚠️ Verification status: ${data.verification_status}")
//                    binding.tvVerificationStatus.setTextColor(getColor(android.R.color.holo_orange_dark))
//                }
//            }
//
//            Toast.makeText(this, "Results loaded successfully!", Toast.LENGTH_SHORT).show()
//        } else {
//            Log.e(TAG, "❌ No data in response")
//            showError("No data available in response")
//        }
//    }
//
//    private fun formatDateTime(dateTime: String): String {
//        return try {
//            // Format: 2025-11-10T15:59:18.950709 -> 2025-11-10 15:59:18
//            dateTime.replace("T", " ").substringBefore(".")
//        } catch (e: Exception) {
//            Log.e(TAG, "Error formatting date: $dateTime", e)
//            dateTime
//        }
//    }
//
//    private fun navigateBackToCamera() {
//        Log.d(TAG, "🔙 Navigating back to camera")
//        val intent = Intent(this, CameraActivity::class.java)
//        intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
//        startActivity(intent)
//        finish()
//    }
//
//    override fun onDestroy() {
//        super.onDestroy()
//        Log.d(TAG, "🛑 Activity destroying - removing all callbacks")
//        handler.removeCallbacksAndMessages(null)
//    }
//}