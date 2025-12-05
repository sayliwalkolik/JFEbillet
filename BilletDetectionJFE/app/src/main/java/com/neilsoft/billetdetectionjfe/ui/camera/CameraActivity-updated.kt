//package com.neilsoft.billetdetectionjfe.ui.camera
//
//import android.Manifest
//import android.content.Context
//import android.content.Intent
//import android.content.pm.PackageManager
//import android.graphics.Bitmap
//import android.graphics.BitmapFactory
//import android.graphics.Matrix
//import android.hardware.camera2.CameraCharacteristics
//import android.hardware.camera2.CameraManager
//import android.os.Bundle
//import android.util.Log
//import android.util.Size
//import android.view.View
//import android.widget.Toast
//import androidx.activity.OnBackPressedCallback
//import androidx.appcompat.app.AppCompatActivity
//import androidx.camera.camera2.interop.Camera2CameraInfo
//import androidx.camera.camera2.interop.ExperimentalCamera2Interop
//import androidx.camera.core.*
//import androidx.camera.core.resolutionselector.AspectRatioStrategy
//import androidx.camera.core.resolutionselector.ResolutionSelector
//import androidx.camera.lifecycle.ProcessCameraProvider
//import androidx.camera.view.PreviewView
//import androidx.core.app.ActivityCompat
//import androidx.core.content.ContextCompat
//import androidx.exifinterface.media.ExifInterface
//import com.neilsoft.billetdetectionjfe.databinding.ActivityCameraBinding
//import com.neilsoft.billetdetectionjfe.network.NetworkHelper
//import com.neilsoft.billetdetectionjfe.ui.login.LoginActivity
//import com.neilsoft.billetdetectionjfe.ui.results.ResultsActivity
//import com.neilsoft.billetdetectionjfe.utils.DeviceIdManager
//import com.neilsoft.billetdetectionjfe.utils.PreferencesManager
//import java.io.File
//import java.text.SimpleDateFormat
//import java.util.*
//import java.util.concurrent.ExecutorService
//import java.util.concurrent.Executors
//import kotlin.math.abs
//import kotlin.math.min
//import kotlin.math.sqrt
//
//@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
//class CameraActivity : AppCompatActivity() {
//
//    private lateinit var binding: ActivityCameraBinding
//    private var imageCapture: ImageCapture? = null
//    private lateinit var cameraExecutor: ExecutorService
//    private var camera: Camera? = null
//    private lateinit var prefsManager: PreferencesManager
//    private lateinit var networkHelper: NetworkHelper
//    private var bestResolution: Size? = null
//
//    private var isBilletCaptureState = false
//    private var billetImageCount = 0
//    private var currentSessionId: String? = null
//
//    private lateinit var deviceIdManager: DeviceIdManager
//    private var deviceId: String = ""
//
//    companion object {
//        private const val TAG = "CameraActivity"
//        private const val REQUEST_CODE_PERMISSIONS = 10
//        private val REQUIRED_PERMISSIONS = arrayOf(Manifest.permission.CAMERA)
//        private const val TARGET_MEGAPIXELS = 12.0
//        private const val BLUR_THRESHOLD = 15.0
//    }
//
//    override fun onCreate(savedInstanceState: Bundle?) {
//        super.onCreate(savedInstanceState)
//        binding = ActivityCameraBinding.inflate(layoutInflater)
//        setContentView(binding.root)
//
//        prefsManager = PreferencesManager(this)
//        networkHelper = NetworkHelper()
//        deviceIdManager = DeviceIdManager(this)
//        cameraExecutor = Executors.newSingleThreadExecutor()
//        deviceId = deviceIdManager.getDeviceId()
//
//        Log.d(TAG, "Device ID: $deviceId")
//        Log.d(TAG, "Device Name: ${deviceIdManager.getDeviceName()}")
//
//        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
//            override fun handleOnBackPressed() {
//                if (isBilletCaptureState) {
//                    resetToInitialState()
//                } else {
//                    finish()
//                }
//            }
//        })
//
//        if (!prefsManager.isLoggedIn()) {
//            navigateToLogin()
//            return
//        }
//
//        if (allPermissionsGranted()) {
//            startCamera()
//        } else {
//            ActivityCompat.requestPermissions(this, REQUIRED_PERMISSIONS, REQUEST_CODE_PERMISSIONS)
//        }
//
//        setupListeners()
//        resetToInitialState()
//        startNewSession()
//    }
//
//    private fun setupListeners() {
//        binding.btnCaptureYardNumber.setOnClickListener {
//            if (it.isEnabled) takePhoto()
//        }
//
//        binding.btnProceedToBillets.setOnClickListener {
//            if (it.isEnabled) sendBatchCompletionNotification()
//        }
//
//        binding.ivLogout.setOnClickListener { logout() }
//    }
//
//    private fun startNewSession() {
//        networkHelper.startSession(
//            deviceId = deviceId,
//            onSuccess = { response ->
//                currentSessionId = response.session_id
//                runOnUiThread {
//                    Log.d(TAG, "New session started: ${response.session_id} for device: $deviceId")
//                    Toast.makeText(this, "New session started", Toast.LENGTH_SHORT).show()
//                }
//            },
//            onError = { error ->
//                runOnUiThread {
//                    Toast.makeText(this, "Session start failed: $error", Toast.LENGTH_LONG).show()
//                    Log.e(TAG, "Session start failed: $error")
//                }
//            }
//        )
//    }
//
//    private fun sendBatchCompletionNotification() {
//        val sessionId = currentSessionId
//        val userId = prefsManager.getLoggedInUser()?.second ?: ""
//
//        if (sessionId == null) {
//            runOnUiThread {
//                Toast.makeText(this, "No active session to complete.", Toast.LENGTH_LONG).show()
//                resetToInitialState()
//            }
//            return
//        }
//
//        if (userId.isEmpty()) {
//            runOnUiThread {
//                Toast.makeText(this, "User ID not found. Please login again.", Toast.LENGTH_LONG).show()
//                logout()
//            }
//            return
//        }
//
//        enableCaptureButton(false)
//        enableProceedButton(false)
//        Toast.makeText(this, "Completing session...", Toast.LENGTH_SHORT).show()
//
//        Log.d(TAG, "--> CONFIRMING DATA SENT TO SERVER <--")
//        Log.d(TAG, "--> Session ID: $sessionId")
//        Log.d(TAG, "--> User ID: $userId")
//
//        networkHelper.sendBatchCompletion(
//            sessionId = sessionId,
//            userId = userId,
//            onSuccess = { response ->
//                runOnUiThread {
//                    Log.d(TAG, "Batch completed successfully, navigating to results")
//                    val intent = Intent(this, ResultsActivity::class.java)
//                    intent.putExtra(ResultsActivity.EXTRA_SESSION_ID, sessionId)
//                    startActivity(intent)
//                    resetToInitialState()
//                }
//            },
//            onError = { errorMsg ->
//                runOnUiThread {
//                    Toast.makeText(this, "Completion failed: $errorMsg", Toast.LENGTH_LONG).show()
//                    Log.e(TAG, "Batch completion failed: $errorMsg")
//                    enableCaptureButton(true)
//                    enableProceedButton(true)
//                }
//            }
//        )
//    }
//
//    private fun updateUiForBilletCapture() {
//        isBilletCaptureState = true
//        billetImageCount = 0
//        setZoomLevel(1.5f)
//
//        binding.tvStatusText.text = "3X ZOOM (SQUARE 1:1)"
//        binding.btnCaptureYardNumber.text = "CAPTURE BILLET QR"
//        binding.btnProceedToBillets.text = "CONFIRM & SUBMIT"
//        binding.btnProceedToBillets.visibility = View.VISIBLE
//
//        binding.tvImageCounter.visibility = View.VISIBLE
//        binding.tvImageCounter.text = "0/10"
//
//        enableCaptureButton(true)
//        enableProceedButton(false)
//    }
//
//    private fun resetToInitialState() {
//        isBilletCaptureState = false
//        billetImageCount = 0
//        setZoomLevel(1.0f)
//
//        binding.btnCaptureYardNumber.text = "CAPTURE YARD NUMBER"
//        binding.btnProceedToBillets.text = "PROCEED TO BILLETS"
//        binding.btnProceedToBillets.visibility = View.GONE
//        binding.tvStatusText.text = "1X ZOOM (SQUARE 1:1)"
//        binding.tvImageCounter.visibility = View.GONE
//
//        enableCaptureButton(true)
//    }
//
//    private fun enableCaptureButton(enabled: Boolean) {
//        binding.btnCaptureYardNumber.isEnabled = enabled
//        binding.btnCaptureYardNumber.alpha = if (enabled) 1.0f else 0.5f
//    }
//
//    private fun enableProceedButton(enabled: Boolean) {
//        binding.btnProceedToBillets.isEnabled = enabled
//        binding.btnProceedToBillets.alpha = if (enabled) 1.0f else 0.5f
//    }
//
//    private fun startCamera() {
//        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)
//
//        cameraProviderFuture.addListener({
//            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
//            val cameraManager = getSystemService(Context.CAMERA_SERVICE) as CameraManager
//
//            val cameraInfos = cameraProvider.availableCameraInfos
//            var bestCameraId: String? = null
//            var minDiff = Double.MAX_VALUE
//
//            for (cameraInfo in cameraInfos) {
//                if (cameraInfo.lensFacing == CameraSelector.LENS_FACING_BACK) {
//                    val characteristics = cameraManager.getCameraCharacteristics(
//                        Camera2CameraInfo.from(cameraInfo).cameraId
//                    )
//                    val streamMap = characteristics.get(
//                        CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP
//                    )
//                    streamMap?.getOutputSizes(android.graphics.ImageFormat.JPEG)?.forEach { size ->
//                        val megapixels = (size.width * size.height) / 1_000_000.0
//                        val diff = abs(megapixels - TARGET_MEGAPIXELS)
//                        if (diff < minDiff) {
//                            minDiff = diff
//                            bestCameraId = Camera2CameraInfo.from(cameraInfo).cameraId
//                            bestResolution = size
//                        }
//                    }
//                }
//            }
//
//            Log.i(TAG, "Selected Camera: ID=$bestCameraId, Resolution=${bestResolution?.width}x${bestResolution?.height}")
//
//            // SQUARE 1:1 ASPECT RATIO for QR code detection
//            val resolutionSelector = ResolutionSelector.Builder()
//                .setAspectRatioStrategy(
//                    AspectRatioStrategy(
//                        AspectRatio.RATIO_4_3,
//                        AspectRatioStrategy.FALLBACK_RULE_AUTO
//                    )
//                )
//                .build()
//
//            val preview = Preview.Builder()
//                .setResolutionSelector(resolutionSelector)
//                .setTargetRotation(binding.previewView.display.rotation)
//                .build()
//                .also {
//                    it.setSurfaceProvider(binding.previewView.surfaceProvider)
//                }
//
//            val imageCaptureBuilder = ImageCapture.Builder()
//                .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
//                .setTargetRotation(binding.previewView.display.rotation)
//                .setJpegQuality(100)
//                .setResolutionSelector(resolutionSelector)
//
//            imageCapture = imageCaptureBuilder.build()
//
//            val cameraSelector = bestCameraId?.let {
//                CameraSelector.Builder()
//                    .addCameraFilter { list ->
//                        list.filter { Camera2CameraInfo.from(it).cameraId == bestCameraId }
//                    }
//                    .build()
//            } ?: CameraSelector.DEFAULT_BACK_CAMERA
//
//            try {
//                cameraProvider.unbindAll()
//                camera = cameraProvider.bindToLifecycle(
//                    this,
//                    cameraSelector,
//                    preview,
//                    imageCapture
//                )
//                setZoomLevel(1.0f)
//
//                // CRITICAL: Set to FILL_CENTER to crop to square (1:1)
//                binding.previewView.scaleType = PreviewView.ScaleType.FILL_CENTER
//
//                Log.i(TAG, "Camera started with 1:1 square aspect ratio")
//
//            } catch (exc: Exception) {
//                Log.e(TAG, "Use case binding failed", exc)
//            }
//        }, ContextCompat.getMainExecutor(this))
//    }
//
//    private fun takePhoto() {
//        val imageCapture = imageCapture ?: return
//        val photoFile = File(
//            getOutputDirectory(),
//            SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)
//                .format(System.currentTimeMillis()) + ".jpg"
//        )
//        val outputOptions = ImageCapture.OutputFileOptions.Builder(photoFile).build()
//
//        enableCaptureButton(false)
//
//        imageCapture.takePicture(
//            outputOptions,
//            ContextCompat.getMainExecutor(this),
//            object : ImageCapture.OnImageSavedCallback {
//                override fun onError(exc: ImageCaptureException) {
//                    Log.e(TAG, "Photo capture failed: ${exc.message}", exc)
//                    enableCaptureButton(true)
//                }
//
//                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
//                    Log.d(TAG, "Photo captured: ${photoFile.absolutePath}")
//                    cameraExecutor.execute { processAndUploadImage(photoFile) }
//                }
//            }
//        )
//    }
//
//    private fun cropToSquare(bitmap: Bitmap): Bitmap {
//        val width = bitmap.width
//        val height = bitmap.height
//
//        // Determine the size of the square (use the smaller dimension)
//        val squareSize = min(width, height)
//
//        // Calculate crop offsets to center the square
//        val xOffset = (width - squareSize) / 2
//        val yOffset = (height - squareSize) / 2
//
//        Log.d(TAG, "Cropping image from ${width}x${height} to ${squareSize}x${squareSize}")
//
//        return Bitmap.createBitmap(bitmap, xOffset, yOffset, squareSize, squareSize)
//    }
//
//    private fun processAndUploadImage(imageFile: File) {
//        var bitmap: Bitmap? = null
//        var squareBitmap: Bitmap? = null
//        var downsampledBitmap: Bitmap? = null
//        try {
//            bitmap = loadAndCorrectOrientation(imageFile)
//
//            // Crop to 1:1 square to match preview
//            squareBitmap = cropToSquare(bitmap)
//
//            // Use square bitmap for blur detection
//            downsampledBitmap = getDownsampledBitmapForBlur(squareBitmap)
//            val blurScore = calculateBlurScore(downsampledBitmap)
//            Log.d(TAG, "Blur score: ${"%.2f".format(blurScore)} (threshold: $BLUR_THRESHOLD)")
//
//            runOnUiThread {
//                if (blurScore < BLUR_THRESHOLD) {
//                    enableCaptureButton(true)
//                    Toast.makeText(
//                        this,
//                        "Image is blurry! (Score: ${"%.1f".format(blurScore)}) Please retake.",
//                        Toast.LENGTH_LONG
//                    ).show()
//                    imageFile.delete()
//                } else {
//                    // Save the square cropped version back to file
//                    imageFile.outputStream().use { out ->
//                        squareBitmap.compress(Bitmap.CompressFormat.JPEG, 100, out)
//                    }
//                    handleImageUpload(imageFile)
//                }
//            }
//        } catch (e: Exception) {
//            Log.e(TAG, "Error processing image", e)
//            runOnUiThread { enableCaptureButton(true) }
//        } finally {
//            bitmap?.recycle()
//            squareBitmap?.recycle()
//            downsampledBitmap?.recycle()
//        }
//    }
//
//    private fun getDownsampledBitmapForBlur(fullBitmap: Bitmap): Bitmap {
//        val scaleFactor = 0.25
//        val sampledWidth = (fullBitmap.width * scaleFactor).toInt()
//        val sampledHeight = (fullBitmap.height * scaleFactor).toInt()
//        return Bitmap.createScaledBitmap(fullBitmap, sampledWidth, sampledHeight, true)
//    }
//
//    private fun loadAndCorrectOrientation(imageFile: File): Bitmap {
//        val options = BitmapFactory.Options().apply { inMutable = true }
//        val bitmap = BitmapFactory.decodeFile(imageFile.absolutePath, options)
//        val exif = ExifInterface(imageFile.absolutePath)
//        val orientation = exif.getAttributeInt(
//            ExifInterface.TAG_ORIENTATION,
//            ExifInterface.ORIENTATION_NORMAL
//        )
//
//        val matrix = Matrix()
//        when (orientation) {
//            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
//            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
//            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
//        }
//
//        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
//            if (it != bitmap) bitmap.recycle()
//        }
//    }
//
//    private fun calculateBlurScore(bitmap: Bitmap): Double {
//        val grayscale = IntArray(bitmap.width * bitmap.height)
//        bitmap.getPixels(grayscale, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
//
//        for (i in grayscale.indices) {
//            val pixel = grayscale[i]
//            val r = (pixel shr 16) and 0xFF
//            val g = (pixel shr 8) and 0xFF
//            val b = pixel and 0xFF
//            grayscale[i] = (0.299 * r + 0.587 * g + 0.114 * b).toInt()
//        }
//
//        var sumOfSquares = 0.0
//        var count = 0
//        for (y in 1 until bitmap.height - 1) {
//            for (x in 1 until bitmap.width - 1) {
//                val center = y * bitmap.width + x
//                val laplacian = -4 * grayscale[center] +
//                        grayscale[center - 1] + grayscale[center + 1] +
//                        grayscale[center - bitmap.width] + grayscale[center + bitmap.width]
//                sumOfSquares += (laplacian * laplacian).toDouble()
//                count++
//            }
//        }
//
//        return if (count == 0) 0.0 else sqrt(sumOfSquares / count)
//    }
//
//    private fun handleImageUpload(imageFile: File) {
//        val sessionId = currentSessionId
//        if (sessionId == null) {
//            runOnUiThread {
//                Toast.makeText(this, "No active session. Please restart app.", Toast.LENGTH_LONG).show()
//                enableCaptureButton(true)
//            }
//            return
//        }
//
//        if (!isBilletCaptureState) {
//            // 1X IMAGE WORKFLOW (YARD NUMBER)
//            runOnUiThread {
//                Toast.makeText(this, "Uploading yard number image...", Toast.LENGTH_SHORT).show()
//            }
//            networkHelper.upload1xImage(
//                imageFile = imageFile,
//                sessionId = sessionId,
//                onSuccess = { response ->
//                    runOnUiThread {
//                        Toast.makeText(
//                            this,
//                            "Yard image uploaded! Proceed to capture billets.",
//                            Toast.LENGTH_LONG
//                        ).show()
//                        updateUiForBilletCapture()
//                    }
//                },
//                onError = { errorMsg ->
//                    runOnUiThread {
//                        enableCaptureButton(true)
//                        Toast.makeText(
//                            this,
//                            "Yard Upload failed: $errorMsg",
//                            Toast.LENGTH_LONG
//                        ).show()
//                        imageFile.delete()
//                    }
//                }
//            )
//        } else {
//            // 3X IMAGE WORKFLOW (BILLETS)
//            runOnUiThread {
//                Toast.makeText(this, "Uploading billet image...", Toast.LENGTH_SHORT).show()
//            }
//            networkHelper.upload3xImage(
//                imageFile = imageFile,
//                sessionId = sessionId,
//                onSuccess = { response ->
//                    runOnUiThread {
//                        billetImageCount++
//                        binding.tvImageCounter.text = "$billetImageCount/10"
//                        enableCaptureButton(true)
//                        enableProceedButton(true)
//                        Toast.makeText(
//                            this,
//                            "Billet image uploaded! Total: $billetImageCount",
//                            Toast.LENGTH_SHORT
//                        ).show()
//                        imageFile.delete()
//
//                        if (billetImageCount >= 10) {
//                            enableCaptureButton(false)
//                        }
//                    }
//                },
//                onError = { errorMsg ->
//                    runOnUiThread {
//                        enableCaptureButton(true)
//                        Toast.makeText(
//                            this,
//                            "Billet Upload failed: $errorMsg",
//                            Toast.LENGTH_LONG
//                        ).show()
//                        imageFile.delete()
//                    }
//                }
//            )
//        }
//    }
//
//    private fun setZoomLevel(zoom: Float) {
//        camera?.cameraControl?.setZoomRatio(zoom)
//    }
//
//    private fun getOutputDirectory(): File {
//        val mediaDir = externalMediaDirs.firstOrNull()?.let {
//            File(it, "BilletDetection").apply { mkdirs() }
//        }
//        return if (mediaDir != null && mediaDir.exists()) mediaDir else filesDir
//    }
//
//    private fun allPermissionsGranted() = REQUIRED_PERMISSIONS.all {
//        ContextCompat.checkSelfPermission(baseContext, it) == PackageManager.PERMISSION_GRANTED
//    }
//
//    private fun logout() {
//        prefsManager.clearSession()
//        navigateToLogin()
//    }
//
//    private fun navigateToLogin() {
//        val intent = Intent(this, LoginActivity::class.java)
//        startActivity(intent)
//        finish()
//    }
//
//    override fun onRequestPermissionsResult(
//        requestCode: Int,
//        permissions: Array<String>,
//        grantResults: IntArray
//    ) {
//        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
//        if (requestCode == REQUEST_CODE_PERMISSIONS) {
//            if (allPermissionsGranted()) startCamera() else finish()
//        }
//    }
//
//    override fun onDestroy() {
//        super.onDestroy()
//        cameraExecutor.shutdown()
//    }
//}