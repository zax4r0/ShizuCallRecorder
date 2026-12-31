/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.viewmodels

import android.net.Uri
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode

/**
 * Phone-call lifecycle events that can be simulated from the debug panel.
 *
 * Used by [SettingsViewModel.triggerDebugAction] to fire a broadcast that exercises the
 * recording pipeline without needing a real phone call.
 */
enum class DebugAction {
    /** Simulate an incoming call starting to ring. */
    RINGING,
    /** Simulate the call being answered (off-hook) or an outgoing call being placed. */
    OFFHOOK,
    /** Simulate the call being idle (no active call). */
    IDLE
}

/**
 * All user actions that can be triggered from the Settings screen.
 * Keeps stateless UI and previews decoupled from the concrete [SettingsViewModel].
 */
interface SettingsActions {
    fun setAutoRecordIncoming(enabled: Boolean)
    fun setAutoRecordOutgoing(enabled: Boolean)
    fun setVibrationEnabled(enabled: Boolean)
    fun setIgnoreAnonymousIncoming(enabled: Boolean)
    fun setIgnoreCrossCountryIncoming(enabled: Boolean)
    fun setIgnoreCrossCountryOutgoing(enabled: Boolean)
    fun setIgnoreContactsModeIncoming(modeEnum: AppPreferences.IgnoreContactsMode)
    fun setIgnoreContactsModeOutgoing(modeEnum: AppPreferences.IgnoreContactsMode)
    fun setAudioSource(source: String)
    fun setAudioCodec(codec: String)
    fun setAudioBitRate(bitRate: Int)
    fun setThemeMode(mode: AppPreferences.ThemeMode)
    fun setDynamicColorEnabled(enabled: Boolean)
    fun setShowToastsEnabled(enabled: Boolean)
    fun setAppLanguage(languageCode: String)
    fun setLoggingEnabled(enabled: Boolean)
    fun setDebugEnabled(enabled: Boolean)
    fun setDebugCallerNumber(number: String)
    fun triggerDebugAction(action: DebugAction)
    fun exportLogs(uri: Uri)
    fun getAppVersion(): String
    fun setShizukuAutoManageEnabled(enabled: Boolean)
    fun setShizukuStartOnRecordEnabled(enabled: Boolean)
    fun setShizukuKeepAliveEnabled(enabled: Boolean)
    fun setShizukuAuthKey(key: String)
    fun setFileNameTemplate(template: String)
    fun setCallDetectionMode(mode: CallDetectionMode)
    fun setRecordThirdPartyCalls(enabled: Boolean)
    fun setPostRecordingFileNotification(enabled: Boolean)
    fun setOverlayEnabled(enabled: Boolean)
    fun setPlaybackCaptureAllowed(enabled: Boolean)
    fun setAudioChannelSplitEnabled(enabled: Boolean)
    fun setScreenRecordingEnabled(enabled: Boolean)
    fun setScreenRecordApps(apps: Set<String>)
}
