/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.viewmodels

import android.app.Application
import android.content.pm.PackageManager
import android.net.Uri
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionOrchestrator
import com.kitsumed.shizucallrecorder.services.callDetection.phoneState.PhoneStateSessionManager
import com.kitsumed.shizucallrecorder.services.callDetection.voip.VoipCallWatcher
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder and action dispatcher for the Settings screen.
 * Action contracts live in [SettingsActions]; dependent audio rules live in [SettingsAudioPolicy].
 *
 * Navigation and onboarding routing are handled by [AppNavigationViewModel].
 */
class SettingsViewModel(application: Application) : AndroidViewModel(application), SettingsActions {

    private val appContext = application.applicationContext

    /** SharedPreferences wrapper backing all settings reads and writes. */
    val preferences = AppPreferences(appContext)

    private val _updateTrigger = MutableStateFlow(0)

    /** Monotonic counter incremented whenever a preference changes so Compose re-reads [preferences]. */
    val updateTrigger: StateFlow<Int> = _updateTrigger.asStateFlow()

    override fun getAppVersion(): String {
        return try {
            val packageInfo = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            "Version ${packageInfo.versionName} (${packageInfo.longVersionCode})"
        } catch (_: PackageManager.NameNotFoundException) {
            "Unknown Version"
        }
    }

    /**
     * Triggers recomposition across the settings screen.
     *
     * Because [preferences] reads are not backed by Compose `State`, wrap reads in
     * `remember(updateTrigger)` so the Compose compiler re-evaluates them:
     * ```kotlin
     * val updateTrigger by viewModel.updateTrigger.collectAsStateWithLifecycle()
     * val autoRecord = remember(updateTrigger) { preferences.isAutoRecordIncomingEnabled() }
     * ```
     */
    fun refresh() {
        _updateTrigger.update { it + 1 }
    }

    // -------- Recording & Filter Settings --------

    override fun setAutoRecordIncoming(enabled: Boolean) {
        preferences.setAutoRecordIncomingEnabled(enabled)
        refresh()
    }

    override fun setAutoRecordOutgoing(enabled: Boolean) {
        preferences.setAutoRecordOutgoingEnabled(enabled)
        refresh()
    }

    override fun setVibrationEnabled(enabled: Boolean) {
        preferences.setVibrationEnabled(enabled)
        refresh()
    }

    override fun setIgnoreAnonymousIncoming(enabled: Boolean) {
        preferences.setIgnoreAnonymousIncomingEnabled(enabled)
        // Cross-country ignore depends on anonymous ignore because anonymous calls may be cross-country.
        if (!enabled) preferences.setIgnoreCrossCountryIncomingEnabled(false)
        refresh()
    }

    override fun setIgnoreCrossCountryIncoming(enabled: Boolean) {
        preferences.setIgnoreCrossCountryIncomingEnabled(enabled)
        refresh()
    }

    override fun setIgnoreCrossCountryOutgoing(enabled: Boolean) {
        preferences.setIgnoreCrossCountryOutgoingEnabled(enabled)
        refresh()
    }

    override fun setIgnoreContactsModeIncoming(modeEnum: AppPreferences.IgnoreContactsMode) {
        preferences.setIgnoreContactsModeIncoming(modeEnum)
        refresh()
    }

    override fun setIgnoreContactsModeOutgoing(modeEnum: AppPreferences.IgnoreContactsMode) {
        preferences.setIgnoreContactsModeOutgoing(modeEnum)
        refresh()
    }

    override fun setAudioSource(source: String) {
        if (SettingsAudioPolicy.applyAudioSource(preferences, source)) refresh()
    }

    override fun setAudioCodec(codec: String) {
        SettingsAudioPolicy.applyAudioCodec(preferences, codec)
        refresh()
    }

    override fun setAudioBitRate(bitRate: Int) {
        preferences.setAudioBitRate(bitRate)
        refresh()
    }

    override fun setAudioChannelSplitEnabled(enabled: Boolean) {
        SettingsAudioPolicy.applyChannelSplit(preferences, enabled)
        refresh()
    }

    override fun setPlaybackCaptureAllowed(enabled: Boolean) {
        preferences.setPlaybackCaptureAllowed(enabled)
        refresh()
    }

    override fun setFileNameTemplate(template: String) {
        preferences.setFileNameTemplate(template)
        refresh()
    }

    // -------- Appearance & Locale --------

    override fun setThemeMode(mode: AppPreferences.ThemeMode) {
        preferences.setThemeMode(mode)
        refresh()
    }

    override fun setDynamicColorEnabled(enabled: Boolean) {
        preferences.setDynamicColorEnabled(enabled)
        refresh()
    }

    override fun setShowToastsEnabled(enabled: Boolean) {
        preferences.setShowToastsEnabled(enabled)
        refresh()
    }

    override fun setAppLanguage(languageCode: String) {
        val localeList = if (languageCode.isEmpty()) {
            LocaleListCompat.getEmptyLocaleList()
        } else {
            LocaleListCompat.forLanguageTags(languageCode)
        }
        AppCompatDelegate.setApplicationLocales(localeList)
        refresh()
    }

    override fun setOverlayEnabled(enabled: Boolean) {
        preferences.setOverlayEnabled(enabled)
        refresh()
    }

    // -------- Shizuku Automation --------

    override fun setShizukuAutoManageEnabled(enabled: Boolean) {
        preferences.setShizukuAutoManageEnabled(enabled)
        refresh()
    }

    override fun setShizukuStartOnRecordEnabled(enabled: Boolean) {
        preferences.setShizukuStartOnRecordEnabled(enabled)
        refresh()
    }

    override fun setShizukuKeepAliveEnabled(enabled: Boolean) {
        preferences.setShizukuKeepAliveEnabled(enabled)
        refresh()
    }

    override fun setShizukuAuthKey(key: String) {
        preferences.setShizukuAuthKey(key)
        refresh()
    }

    // -------- Call Detection & VoIP --------

    override fun setCallDetectionMode(mode: CallDetectionMode) {
        preferences.setCallDetectionMode(mode)
        // Sync PackageManager component enabled states immediately for the new detection mode.
        CallDetectionOrchestrator(appContext).syncComponents()
        refresh()
    }

    override fun setRecordThirdPartyCalls(enabled: Boolean) {
        preferences.setRecordThirdPartyCallsEnabled(enabled)
        refresh()
    }

    override fun setPostRecordingFileNotification(enabled: Boolean) {
        preferences.setPostRecordingFileActionsNotificationEnabled(enabled)
        refresh()
    }

    override fun setScreenRecordingEnabled(enabled: Boolean) {
        preferences.setScreenRecordingEnabled(enabled)
        if (enabled) VoipCallWatcher.getInstance(appContext).start()
        refresh()
    }

    override fun setScreenRecordApps(apps: Set<String>) {
        preferences.setScreenRecordApps(apps)
        refresh()
    }

    // -------- Logging & Debug --------

    override fun setLoggingEnabled(enabled: Boolean) {
        preferences.setLoggingEnabled(enabled)
        if (!enabled) AppLogger.clearLogs()
        refresh()
    }

    override fun setDebugEnabled(enabled: Boolean) {
        preferences.setDebugEnabled(enabled)
        refresh()
    }

    /** Does not call [refresh] because the text field already holds the edited value. */
    override fun setDebugCallerNumber(number: String) {
        preferences.setDebugCallerNumber(number)
    }

    override fun triggerDebugAction(action: DebugAction) {
        viewModelScope.launch {
            val actionType = when (action) {
                DebugAction.IDLE -> PhoneStateSessionManager.ACTION_DEBUG_IDLE
                DebugAction.RINGING -> PhoneStateSessionManager.ACTION_DEBUG_RINGING
                DebugAction.OFFHOOK -> PhoneStateSessionManager.ACTION_DEBUG_OFFHOOK
            }
            PhoneStateSessionManager.getInstance(appContext).handleDebugAction(actionType)
        }
    }

    override fun exportLogs(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            AppLogger.exportReport(appContext, uri)
        }
    }
}
