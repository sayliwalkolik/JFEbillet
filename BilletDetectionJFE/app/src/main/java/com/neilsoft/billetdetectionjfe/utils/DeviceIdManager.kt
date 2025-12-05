package com.neilsoft.billetdetectionjfe.utils

import android.content.Context
import android.provider.Settings
import java.util.*

class DeviceIdManager(private val context: Context) {

    private val prefsManager = PreferencesManager(context)

    companion object {
        private const val KEY_DEVICE_ID = "device_id"
    }

    /**
     * Gets the unique Device ID for this device.
     * If not exists, generates a new one and saves it permanently.
     * This ID persists across app reinstalls (stored in SharedPreferences).
     */
    fun getDeviceId(): String {
        // Check if Device ID already exists in SharedPreferences
        var deviceId = prefsManager.getDeviceId()

        if (deviceId.isNullOrEmpty()) {
            // Generate new Device ID
            deviceId = generateDeviceId()
            // Save it permanently
            prefsManager.saveDeviceId(deviceId)
        }

        return deviceId
    }

    /**
     * Generates a unique Device ID combining:
     * - Android ID (unique per device + app combination)
     * - Random UUID (for extra uniqueness)
     * Format: ANDROID_ID-UUID
     */
    private fun generateDeviceId(): String {
        // Get Android ID (unique per device)
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "unknown"

        // Generate random UUID for additional uniqueness
        val uuid = UUID.randomUUID().toString().substring(0, 8)

        // Combine: e.g., "9774d56d682e549c-a4f3b2e1"
        return "$androidId-$uuid"
    }

    /**
     * Get a readable device name (optional, for display purposes)
     */
    fun getDeviceName(): String {
        val manufacturer = android.os.Build.MANUFACTURER
        val model = android.os.Build.MODEL
        return if (model.startsWith(manufacturer)) {
            model.capitalize(Locale.getDefault())
        } else {
            "${manufacturer.capitalize(Locale.getDefault())} $model"
        }
    }

    /**
     * Force regenerate Device ID (use only if needed for testing)
     */
    fun regenerateDeviceId(): String {
        val newDeviceId = generateDeviceId()
        prefsManager.saveDeviceId(newDeviceId)
        return newDeviceId
    }
}