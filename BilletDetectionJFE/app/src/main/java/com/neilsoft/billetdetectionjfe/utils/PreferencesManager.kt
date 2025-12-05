package com.neilsoft.billetdetectionjfe.utils

import android.content.Context
import android.content.SharedPreferences

class PreferencesManager(context: Context) {

    private val prefs: SharedPreferences = context.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    companion object {
        private const val PREFS_NAME = "BilletDetectionPrefs"
        private const val KEY_USER_ID = "user_id"
        private const val KEY_USERNAME = "username"
        private const val KEY_TOKEN = "token"
        private const val KEY_ROLE = "role"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_DEVICE_ID = "device_id"  // NEW
        private const val DEFAULT_SERVER_URL = "http://10.1.1.174:5000/"
    }

    // Save user session
    fun saveUserSession(userId: String, username: String, token: String, role: String) {
        prefs.edit().apply {
            putString(KEY_USER_ID, userId)
            putString(KEY_USERNAME, username)
            putString(KEY_TOKEN, token)
            putString(KEY_ROLE, role)
            putBoolean(KEY_IS_LOGGED_IN, true)
            apply()
        }
    }

    // Get user ID
    fun getUserId(): String? = prefs.getString(KEY_USER_ID, null)

    // Get username
    fun getUsername(): String? = prefs.getString(KEY_USERNAME, null)

    fun getLoggedInUser(): Pair<String, String>? {
        val username = getUsername()
        val userId = getUserId()
        if (username != null && userId != null) {
            return Pair(username, userId)
        }
        return null
    }

    // Get token
    fun getToken(): String? = prefs.getString(KEY_TOKEN, null)

    // Get role
    fun getRole(): String? = prefs.getString(KEY_ROLE, null)

    // Check if user is logged in
    fun isLoggedIn(): Boolean = prefs.getBoolean(KEY_IS_LOGGED_IN, false)

    // Clear session (logout) - BUT KEEP DEVICE ID
    fun clearSession() {
        val deviceId = getDeviceId() // Save device ID before clearing
        prefs.edit().clear().apply()
        // Restore device ID after clearing
        deviceId?.let { saveDeviceId(it) }
    }

    // Server URL management
    fun saveServerUrl(url: String) {
        prefs.edit().putString(KEY_SERVER_URL, url).apply()
    }

    fun getServerUrl(): String {
        return prefs.getString(KEY_SERVER_URL, DEFAULT_SERVER_URL) ?: DEFAULT_SERVER_URL
    }

    // NEW: Device ID management
    fun saveDeviceId(deviceId: String) {
        prefs.edit().putString(KEY_DEVICE_ID, deviceId).apply()
    }

    fun getDeviceId(): String? = prefs.getString(KEY_DEVICE_ID, null)
}