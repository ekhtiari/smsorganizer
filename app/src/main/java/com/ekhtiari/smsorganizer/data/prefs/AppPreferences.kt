package com.ekhtiari.smsorganizer.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK,
}

class AppPreferences(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _themeMode = MutableStateFlow(readThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _autoDeleteOtp = MutableStateFlow(prefs.getBoolean(KEY_AUTO_DELETE_OTP, false))
    val autoDeleteOtp: StateFlow<Boolean> = _autoDeleteOtp.asStateFlow()

    private fun readThemeMode(): ThemeMode {
        val raw = prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name)
        return ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.SYSTEM
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeMode.value = mode
    }

    fun setAutoDeleteOtp(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_DELETE_OTP, enabled).apply()
        _autoDeleteOtp.value = enabled
    }

    companion object {
        private const val PREFS_NAME = "sms_organizer_prefs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_AUTO_DELETE_OTP = "auto_delete_otp"
    }
}
