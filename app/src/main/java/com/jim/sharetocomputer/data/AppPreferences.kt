package com.jim.sharetocomputer.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppPreferences(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _autoShareUploads = MutableStateFlow(prefs.getBoolean(KEY_AUTO_SHARE_UPLOADS, false))
    val autoShareUploads: StateFlow<Boolean> = _autoShareUploads.asStateFlow()

    private val _passcodeEnabled = MutableStateFlow(prefs.getBoolean(KEY_PASSCODE_ENABLED, false))
    val passcodeEnabled: StateFlow<Boolean> = _passcodeEnabled.asStateFlow()

    private val _passcode = MutableStateFlow(prefs.getString(KEY_PASSCODE, "") ?: "")
    val passcode: StateFlow<String> = _passcode.asStateFlow()

    private val _customPort = MutableStateFlow(
        normalizePort(prefs.getInt(KEY_CUSTOM_PORT, 0))
    )
    val customPort: StateFlow<Int> = _customPort.asStateFlow()

    fun setAutoShareUploads(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_AUTO_SHARE_UPLOADS, enabled) }
        _autoShareUploads.value = enabled
    }

    fun setPasscode(enabled: Boolean, code: String) {
        val trimmed = code.trim()
        prefs.edit {
            putBoolean(KEY_PASSCODE_ENABLED, enabled)
            putString(KEY_PASSCODE, trimmed)
        }
        _passcodeEnabled.value = enabled
        _passcode.value = trimmed
    }

    fun setCustomPort(port: Int) {
        val normalized = normalizePort(port)
        prefs.edit { putInt(KEY_CUSTOM_PORT, normalized) }
        _customPort.value = normalized
    }

    private fun normalizePort(port: Int): Int {
        return if (port in MIN_CUSTOM_PORT..MAX_CUSTOM_PORT) port else 0
    }

    companion object {
        private const val PREFS_NAME = "share_to_computer_prefs"
        private const val KEY_AUTO_SHARE_UPLOADS = "auto_share_uploads"
        private const val KEY_PASSCODE_ENABLED = "passcode_enabled"
        private const val KEY_PASSCODE = "passcode"
        private const val KEY_CUSTOM_PORT = "custom_port"
        const val MIN_CUSTOM_PORT = 1024
        const val MAX_CUSTOM_PORT = 65535
    }
}
