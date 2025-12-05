package com.neilsoft.billetdetectionjfe.network

import android.util.Log
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Call
import retrofit2.Callback
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*
import java.io.File
import java.util.concurrent.TimeUnit
import com.google.gson.Gson

// API Response Models
data class QRDetectionResponse(
    val status: String?,
    val message: String,
    val filename: String?,
    val files: List<String>?,
    val error: String?,
    val batch_id: String?
)

data class LoginResponse(
    val success: Boolean,
    val user_id: String?,
    val message: String?
)

data class SessionResponse(
    val status: String,
    val session_id: String,
    val device_id: String?,
    val message: String
)

// NEW: Batch Result Response Models
data class BatchResultResponse(
    val status: String,
    val session_id: String?,
    val result_file: String?,
    val results_folder: String?,
    val session_folder: String?,
    val data: BatchReportData?,
    val message: String?
)

data class BatchReportData(
    val device_id: String,
    val device_uuid: String?,
    val yard_no: String,
    val billet_count: Int,
    val unique_qr_count: Int,
    val verification_status: String,
    val qr_codes: List<String>,
    val session_id: String,
    val session_start: String,
    val session_end: String,
    val session_duration: Double
)

// Django Authentication Service
interface DjangoAuthService {
    @POST("en/api/android")
    @FormUrlEncoded
    fun login(
        @Field("username") username: String,
        @Field("password") password: String
    ): Call<LoginResponse>
}

// Flask Image Upload Service
interface FlaskImageService {
    @Multipart
    @POST("upload_1x")
    fun upload1xImage(
        @Part image: MultipartBody.Part,
        @Part("session_id") sessionId: okhttp3.RequestBody
    ): Call<QRDetectionResponse>

    @Multipart
    @POST("upload_3x")
    fun upload3xImage(
        @Part image: MultipartBody.Part,
        @Part("session_id") sessionId: okhttp3.RequestBody
    ): Call<QRDetectionResponse>

    @POST("batch_complete")
    @FormUrlEncoded
    fun sendBatchCompletion(
        @Field("session_id") sessionId: String,
        @Field("user_id") userId: String,
        @Field("message") message: String = "Batch image acquisition completed"
    ): Call<QRDetectionResponse>

    @POST("start_session")
    @FormUrlEncoded
    fun startSession(
        @Field("device_id") deviceId: String
    ): Call<SessionResponse>

    // NEW: Get session result
    @GET("get_result/{session_id}")
    fun getSessionResult(
        @Path("session_id") sessionId: String
    ): Call<BatchResultResponse>
}

// Network Manager
object NetworkManager {
    private const val DJANGO_BASE_URL = "http://192.168.0.75:8080/" //"http://10.1.3.32:8000/"//"http://10.1.3.32:8000/" //192.168.0.75->routers sttaic for lenovo
    private const val FLASK_BASE_URL ="http://192.168.0.75:8000/"  //"http://172.16.151.75:8000/" //"http://172.16.151.96:5000/" //"http://10.1.1.174:5000/"

    private var djangoRetrofit: Retrofit? = null
    private var flaskRetrofit: Retrofit? = null

    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = HttpLoggingInterceptor.Level.BODY
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    fun getDjangoService(): DjangoAuthService {
        if (djangoRetrofit == null) {
            djangoRetrofit = Retrofit.Builder()
                .baseUrl(DJANGO_BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
        }
        return djangoRetrofit!!.create(DjangoAuthService::class.java)
    }

    fun getFlaskService(): FlaskImageService {
        if (flaskRetrofit == null) {
            flaskRetrofit = Retrofit.Builder()
                .baseUrl(FLASK_BASE_URL)
                .client(okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
        }
        return flaskRetrofit!!.create(FlaskImageService::class.java)
    }
}

// Network Helper Class
class NetworkHelper {

    fun loginUser(
        username: String,
        password: String,
        onSuccess: (LoginResponse) -> Unit,
        onError: (String) -> Unit,
        onTimeout: () -> Unit
    ) {
        val djangoService = NetworkManager.getDjangoService()
        Log.d("NetworkHelper", "Attempting login for user: $username on Django server")

        val call = djangoService.login(username, password)
        call.enqueue(object : Callback<LoginResponse> {
            override fun onResponse(
                call: Call<LoginResponse>,
                response: Response<LoginResponse>
            ) {
                if (response.isSuccessful && response.body() != null) {
                    val loginResponse = response.body()!!
                    if (loginResponse.success) {
                        Log.d("NetworkHelper", "Login successful for user: $username")
                        Log.d("NetworkHelper", "User ID from server: ${loginResponse.user_id}")
                        onSuccess(loginResponse)
                    } else {
                        Log.e("NetworkHelper", "Login failed: ${loginResponse.message}")
                        onError(loginResponse.message ?: "Login failed")
                    }
                } else {
                    val errorBody = response.errorBody()?.string() ?: "No error details"
                    Log.e("NetworkHelper", "Login failed: ${response.code()} - $errorBody")
                    onError("Login failed. Please register user first.")
                }
            }

            override fun onFailure(call: Call<LoginResponse>, t: Throwable) {
                Log.e("NetworkHelper", "Login network error", t)
                if (t is java.net.SocketTimeoutException ||
                    t is java.net.ConnectException ||
                    t.message?.contains("timeout", ignoreCase = true) == true
                ) {
                    onTimeout()
                } else {
                    onError("Network error: ${t.message}")
                }
            }
        })
    }

    fun upload1xImage(
        imageFile: File,
        sessionId: String,
        onSuccess: (QRDetectionResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        val requestFile = imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val imagePart = MultipartBody.Part.createFormData("image", imageFile.name, requestFile)
        val sessionIdBody = okhttp3.RequestBody.create("text/plain".toMediaTypeOrNull(), sessionId)

        val flaskService = NetworkManager.getFlaskService()
        Log.d(
            "NetworkHelper",
            "Uploading 1x image to Flask server: ${imageFile.name} for session: $sessionId"
        )

        flaskService.upload1xImage(imagePart, sessionIdBody).enqueue(
            object : Callback<QRDetectionResponse> {
                override fun onResponse(
                    call: Call<QRDetectionResponse>,
                    response: Response<QRDetectionResponse>
                ) {
                    if (response.isSuccessful && response.body() != null) {
                        onSuccess(response.body()!!)
                    } else {
                        val errorBody = response.errorBody()?.string() ?: "No error details"
                        Log.e("NetworkHelper", "1x Upload failed: ${response.code()} - $errorBody")
                        onError("1x Upload failed: ${response.code()} - ${response.message()}")
                    }
                }

                override fun onFailure(call: Call<QRDetectionResponse>, t: Throwable) {
                    Log.e("NetworkHelper", "1x Network error", t)
                    onError("1x Network error: ${t.message}")
                }
            }
        )
    }

    fun upload3xImage(
        imageFile: File,
        sessionId: String,
        onSuccess: (QRDetectionResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        val requestFile = imageFile.asRequestBody("image/jpeg".toMediaTypeOrNull())
        val imagePart = MultipartBody.Part.createFormData("image", imageFile.name, requestFile)
        val sessionIdBody = okhttp3.RequestBody.create("text/plain".toMediaTypeOrNull(), sessionId)

        val flaskService = NetworkManager.getFlaskService()
        Log.d(
            "NetworkHelper",
            "Uploading 3x image to Flask server: ${imageFile.name} for session: $sessionId"
        )

        flaskService.upload3xImage(imagePart, sessionIdBody).enqueue(
            object : Callback<QRDetectionResponse> {
                override fun onResponse(
                    call: Call<QRDetectionResponse>,
                    response: Response<QRDetectionResponse>
                ) {
                    if (response.isSuccessful && response.body() != null) {
                        onSuccess(response.body()!!)
                    } else {
                        val errorBody = response.errorBody()?.string() ?: "No error details"
                        Log.e("NetworkHelper", "3x Upload failed: ${response.code()} - $errorBody")
                        onError("3x Upload failed: ${response.code()} - ${response.message()} Details: $errorBody")
                    }
                }

                override fun onFailure(call: Call<QRDetectionResponse>, t: Throwable) {
                    Log.e("NetworkHelper", "3x Network error", t)
                    onError("3x Network error: ${t.message}")
                }
            }
        )
    }

    fun startSession(
        deviceId: String,
        onSuccess: (SessionResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        val flaskService = NetworkManager.getFlaskService()
        Log.d("NetworkHelper", "Starting session on Flask server with device_id: $deviceId")

        flaskService.startSession(deviceId).enqueue(object : Callback<SessionResponse> {
            override fun onResponse(
                call: Call<SessionResponse>,
                response: Response<SessionResponse>
            ) {
                if (response.isSuccessful && response.body() != null) {
                    Log.d(
                        "NetworkHelper",
                        "Session started successfully: ${response.body()?.session_id}"
                    )
                    onSuccess(response.body()!!)
                } else {
                    val errorBody = response.errorBody()?.string() ?: "No error details"
                    Log.e("NetworkHelper", "Session start failed: ${response.code()} - $errorBody")
                    onError("Session start failed: ${response.code()}")
                }
            }

            override fun onFailure(call: Call<SessionResponse>, t: Throwable) {
                Log.e("NetworkHelper", "Session start network error", t)
                onError("Network error: ${t.message}")
            }
        })
    }

    fun sendBatchCompletion(
        sessionId: String,
        userId: String,
        onSuccess: (QRDetectionResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        val flaskService = NetworkManager.getFlaskService()
        Log.d(
            "NetworkHelper",
            "Sending batch completion to Flask server for session: $sessionId, user: $userId"
        )

        flaskService.sendBatchCompletion(sessionId, userId).enqueue(
            object : Callback<QRDetectionResponse> {
                override fun onResponse(
                    call: Call<QRDetectionResponse>,
                    response: Response<QRDetectionResponse>
                ) {
                    if (response.isSuccessful && response.body() != null) {
                        onSuccess(response.body()!!)
                    } else {
                        val errorBody = response.errorBody()?.string() ?: "No error details"
                        Log.e(
                            "NetworkHelper",
                            "Batch completion failed: ${response.code()} - $errorBody"
                        )
                        onError("Batch completion failed: ${response.code()} - ${response.message()}")
                    }
                }

                override fun onFailure(call: Call<QRDetectionResponse>, t: Throwable) {
                    Log.e("NetworkHelper", "Batch completion network error", t)
                    onError("Batch completion network error: ${t.message}")
                }
            }
        )
    }

    // NEW: Get session result with proper status code handling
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

    // OLD CODE (REMOVE THIS):
// networkHelper.getSessionResult(sessionId, onSuccess, onError, onProcessing)

// NEW CODE (USE THIS):

    // ADD THIS AFTER sendBatchCompletion function, BEFORE the closing brace of NetworkHelper class

    // NEW: Get session result with proper status code handling
    fun getSessionResult(
        sessionId: String,
        onSuccess: (BatchResultResponse) -> Unit,
        onError: (String) -> Unit,
        onProcessing: () -> Unit
    ) {
        val flaskService = NetworkManager.getFlaskService()
        Log.d("NetworkHelper", "🔍 Fetching result for session: $sessionId")

        flaskService.getSessionResult(sessionId).enqueue(
            object : Callback<BatchResultResponse> {
                override fun onResponse(
                    call: Call<BatchResultResponse>,
                    response: Response<BatchResultResponse>
                ) {
                    val responseCode = response.code()
                    Log.d("NetworkHelper", "📡 Response code: $responseCode")

                    when (responseCode) {
                        200 -> {
                            if (response.body() != null) {
                                val result = response.body()!!
                                Log.d("NetworkHelper", "✅ Result retrieved successfully")
                                onSuccess(result)
                            } else {
                                Log.e("NetworkHelper", "❌ Response body is null")
                                onError("Empty response from server")
                            }
                        }

                        202 -> {
                            Log.d("NetworkHelper", "⏳ Results still processing (202)")
                            onProcessing()
                        }

                        404 -> {
                            try {
                                val errorBody = response.errorBody()?.string()
                                val gson = Gson()
                                val errorResponse =
                                    gson.fromJson(errorBody, BatchResultResponse::class.java)

                                if (errorResponse?.status == "processing") {
                                    Log.d(
                                        "NetworkHelper",
                                        "⏳ Server returned 404 but status is 'processing'"
                                    )
                                    onProcessing()
                                } else {
                                    Log.e("NetworkHelper", "❌ Results not found")
                                    onError(errorResponse?.message ?: "Results not found")
                                }
                            } catch (e: Exception) {
                                Log.e("NetworkHelper", "Error parsing 404 response", e)
                                onProcessing() // Treat parse errors as still processing
                            }
                        }

                        500 -> {
                            val errorBody = response.errorBody()?.string() ?: "Server error"
                            Log.e("NetworkHelper", "❌ Server error (500): $errorBody")
                            onError("Server error occurred. Please try again.")
                        }

                        else -> {
                            val errorBody = response.errorBody()?.string() ?: "Unknown error"
                            Log.e(
                                "NetworkHelper",
                                "❌ Unexpected response: $responseCode - $errorBody"
                            )
                            onError("Failed to get result: HTTP $responseCode")
                        }
                    }
                }

                override fun onFailure(call: Call<BatchResultResponse>, t: Throwable) {
                    Log.e("NetworkHelper", "❌ Network error while fetching result", t)
                    onError("Network error: ${t.message ?: "Connection failed"}")
                }
            }
        )
    }

    // NEW: Get session result WITH automatic retry logic
    fun getSessionResultWithRetry(
        sessionId: String,
        onSuccess: (BatchResultResponse) -> Unit,
        onError: (String) -> Unit,
        onRetrying: (attempt: Int, maxAttempts: Int) -> Unit,
        maxRetries: Int = 10,
        retryDelayMs: Long = 2000L
    ) {
        var retryCount = 0
        val handler = android.os.Handler(android.os.Looper.getMainLooper())

        fun attemptFetch() {
            Log.d(
                "NetworkHelper",
                "🔄 Attempt ${retryCount + 1}/$maxRetries for session: $sessionId"
            )

            getSessionResult(
                sessionId = sessionId,
                onSuccess = { result ->
                    Log.d("NetworkHelper", "✅ SUCCESS on attempt ${retryCount + 1}")
                    handler.removeCallbacksAndMessages(null)
                    onSuccess(result)
                },
                onError = { error ->
                    if (retryCount < maxRetries - 1) {
                        retryCount++
                        Log.d(
                            "NetworkHelper",
                            "⏳ Error received, retrying... ($retryCount/$maxRetries)"
                        )
                        onRetrying(retryCount, maxRetries)

                        handler.postDelayed({
                            attemptFetch()
                        }, retryDelayMs)
                    } else {
                        Log.e("NetworkHelper", "❌ Max retries ($maxRetries) exceeded")
                        handler.removeCallbacksAndMessages(null)
                        onError("Results not available after ${maxRetries * retryDelayMs / 1000} seconds. Please retry manually.")
                    }
                },
                onProcessing = {
                    if (retryCount < maxRetries - 1) {
                        retryCount++
                        Log.d(
                            "NetworkHelper",
                            "⏳ Server processing, retrying... ($retryCount/$maxRetries)"
                        )
                        onRetrying(retryCount, maxRetries)

                        handler.postDelayed({
                            attemptFetch()
                        }, retryDelayMs)
                    } else {
                        Log.e("NetworkHelper", "❌ Processing timeout after $maxRetries attempts")
                        handler.removeCallbacksAndMessages(null)
                        onError("Processing is taking longer than expected. Please retry manually.")
                    }
                }
            )
        }

        attemptFetch()
    }

}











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
//
//// API Response Models (keep the same)
//
//data class BatchResultResponse(
//    val status: String,
//    val session_id: String?,
//    val result_file: String?,
//    val results_folder: String?,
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
//    val message: String
//)
//
//// SEPARATE API SERVICE INTERFACES
//
//// Django Authentication Service
////interface DjangoAuthService {
////    @POST("api/android")
////    @FormUrlEncoded
////    fun login(
////        @Field("username") username: String,
////        @Field("password") password: String
////    ): Call<LoginResponse>
////}
//
//
////private const val DJANGO_BASE_URL = "http://10.1.3.32:8000/"
//
//// Django Authentication Service
//interface DjangoAuthService {
//    @POST("en/api/android")  // ✓ Just "api/android"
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
//    @GET("get_result/{session_id}")
//    fun getSessionResult(
//        @Path("session_id") sessionId: String
//    ): Call<BatchResultResponse>
//}
//
//// Network Manager - UPDATED FOR MULTIPLE SERVERS
//object NetworkManager {
//    // Django Server URL for Authentication
//    private const val DJANGO_BASE_URL = "http://10.1.3.32:8000/"
//
//    // Flask Server URL for Image Uploads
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
//    // Django Retrofit Instance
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
//    // Flask Retrofit Instance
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
//// Helper Class - UPDATED
//class NetworkHelper {
//
//    // Login uses Django server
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
//    // Image uploads use Flask server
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
//    fun getSessionResult(
//        sessionId: String,
//        onSuccess: (BatchResultResponse) -> Unit,
//        onError: (String) -> Unit,
//        onProcessing: () -> Unit  // Called when results are still being processed
//    ) {
//        val flaskService = NetworkManager.getFlaskService()
//        Log.d("NetworkHelper", "Fetching result for session: $sessionId")
//
//        flaskService.getSessionResult(sessionId).enqueue(
//            object : Callback<BatchResultResponse> {
//                override fun onResponse(
//                    call: Call<BatchResultResponse>,
//                    response: Response<BatchResultResponse>
//                ) {
//                    when (response.code()) {
//                        200 -> {
//                            // Success - result found
//                            if (response.isSuccessful && response.body() != null) {
//                                val result = response.body()!!
//                                Log.d("NetworkHelper", "Result retrieved successfully")
//                                Log.d("NetworkHelper", "Billet count: ${result.data?.billet_count}")
//                                Log.d("NetworkHelper", "Verification: ${result.data?.verification_status}")
//                                onSuccess(result)
//                            }
//                        }
//                        202 -> {
//                            // Processing - results not ready yet
//                            Log.d("NetworkHelper", "Results still processing for session: $sessionId")
//                            onProcessing()
//                        }
//                        404 -> {
//                            // Not found
//                            val errorBody = response.errorBody()?.string() ?: "Results not found"
//                            Log.e("NetworkHelper", "Results not found: $errorBody")
//                            onError("Results not found for this session")
//                        }
//                        else -> {
//                            val errorBody = response.errorBody()?.string() ?: "Unknown error"
//                            Log.e("NetworkHelper", "Failed to get result: ${response.code()} - $errorBody")
//                            onError("Failed to get result: ${response.code()}")
//                        }
//                    }
//                }
//
//                override fun onFailure(call: Call<BatchResultResponse>, t: Throwable) {
//                    Log.e("NetworkHelper", "Network error while fetching result", t)
//                    onError("Network error: ${t.message}")
//                }
//            }
//        )
//    }
//}
