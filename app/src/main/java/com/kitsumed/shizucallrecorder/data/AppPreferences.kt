/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.data

import android.content.Context
import android.net.Uri
import android.os.Build
import androidx.core.net.toUri
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.data.recording.RecordingCodec
import com.kitsumed.shizucallrecorder.data.recording.RecordingSource
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.utils.AppLogger

/**
 * Wraps [android.content.SharedPreferences] to provide typed access to all user-configurable
 * settings stored on the device. Keys and raw store helpers live in `AppPreferenceKeys.kt`.
 */
class AppPreferences(context: Context) {

    companion object {
        private const val PREFS_NAME = "shizucallrecorder_prefs"
    }

    /** Single source of truth for all default settings values. */
    object DefaultsValue {
        // Onboarding & Legal
        const val DISCLAIMER_ACCEPTED = false

        /** Computes (firstInstallTime - 300 days) so 2 months remain before the first reminder. */
        fun LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME(context: Context): Long =
            runCatching {
                context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
            }.getOrDefault(Long.MIN_VALUE) - 25_920_000_000L

        // Storage & General
        val RECORDING_FOLDER_URI: String? = null
        const val VIBRATION_ENABLED = true
        val CALL_DETECTION_MODE = CallDetectionMode.getDefaultModeForDevice().key
        const val RECORD_THIRD_PARTY_CALLS = false
        const val POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED = false
        const val AUTO_RECORD_INCOMING = false
        const val AUTO_RECORD_OUTGOING = false

        // Filters & Contacts
        const val IGNORE_ANONYMOUS_INCOMING = false
        const val IGNORE_CROSS_COUNTRY_INCOMING = false
        const val IGNORE_CROSS_COUNTRY_OUTGOING = false
        val IGNORE_CONTACTS_MODE_INCOMING = IgnoreContactsMode.NONE
        val IGNORE_CONTACTS_MODE_OUTGOING = IgnoreContactsMode.NONE
        val IGNORED_CONTACTS_INCOMING = emptySet<String>()
        val IGNORED_CONTACTS_OUTGOING = emptySet<String>()

        // Developer & Debug
        const val LOGGING_ENABLED = false
        const val DEBUG_ENABLED = false
        const val DEBUG_CALLER_NUMBER = ""

        // Audio Quality / Capture Config
        val AUDIO_SOURCE = RecordingSource.VOICE_CALL
        val PLAYBACK_CAPTURE_ALLOWED = CapturePlan.AudioPlayback.isSupportedForAndroidVersion()
        val AUDIO_CHANNEL_SPLIT = false
        val AUDIO_CODEC = RecordingCodec.OPUS
        val AUDIO_BITRATE = RecordingCodec.OPUS.defaultBitRate

        // File Naming
        const val FILE_NAME_TEMPLATE = "{date}_{direction}_{phone_number}"

        // UI & Appearance
        val THEME_MODE = ThemeMode.SYSTEM
        const val DYNAMIC_COLOR = true
        const val SHOW_TOASTS = true
        const val SHOW_RECORDING_OVERLAY = false
        const val OVERLAY_Y_POSITION = -1

        // Security / Shizuku
        const val SHIZUKU_AUTO_MANAGE = false
        const val SHIZUKU_START_ON_RECORD = false
        const val SHIZUKU_KEEP_ALIVE = false
        const val SHIZUKU_AUTH_KEY = ""

        // Screen Recording (scrcpy)
        const val SCREEN_RECORD_ENABLED = true
        val SCREEN_RECORD_APPS = setOf(
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.snapchat.android",
            "com.instagram.android",
            "com.instagram.android.piko"
        )
    }

    /** Controls which contacts are excluded from automatic recording for a call direction. */
    enum class IgnoreContactsMode(val key: String) {
        NONE("none"),
        ALL("all"),
        SELECTED("selected");

        companion object {
            fun fromKey(key: String?): IgnoreContactsMode =
                entries.firstOrNull { it.key == key }
                    ?: throw IllegalArgumentException("Unknown IgnoreContactsMode key: $key")
        }
    }

    /** Controls the application light/dark theme mode. */
    enum class ThemeMode(val key: String, val displayNameResId: Int) {
        SYSTEM("system", R.string.settings_theme_mode_system),
        LIGHT("light", R.string.settings_theme_mode_light),
        DARK("dark", R.string.settings_theme_mode_dark);

        companion object {
            fun fromKey(key: String?): ThemeMode =
                entries.firstOrNull { it.key == key }
                    ?: throw IllegalArgumentException("Unknown ThemeMode key: $key")
        }
    }

    private val appContext = context.applicationContext
    private val store = AppPreferenceStore(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    // -------- Onboarding & Disclaimer --------

    fun isDisclaimerAccepted() = store.getBoolean(AppPreferenceKey.DISCLAIMER_ACCEPTED, DefaultsValue.DISCLAIMER_ACCEPTED)
    fun setDisclaimerAccepted(accepted: Boolean) = store.setBoolean(AppPreferenceKey.DISCLAIMER_ACCEPTED, accepted)

    fun getLastForcedReminderSupportProjectTimeInApp() = store.getLong(
        AppPreferenceKey.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_INAPP,
        DefaultsValue.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME(appContext)
    )
    fun setLastForcedReminderSupportProjectTimeInApp(time: Long) =
        store.setLong(AppPreferenceKey.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_INAPP, time)

    fun getLastForcedReminderSupportProjectTimeNotification() = store.getLong(
        AppPreferenceKey.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_NOTIFICATION,
        DefaultsValue.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME(appContext)
    )
    fun setLastForcedReminderSupportProjectTimeNotification(time: Long) =
        store.setLong(AppPreferenceKey.LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_NOTIFICATION, time)

    // -------- Storage & General --------

    fun getRecordingFolderUri(): Uri? =
        store.getString(AppPreferenceKey.RECORDING_FOLDER_URI, DefaultsValue.RECORDING_FOLDER_URI)?.toUri()
    fun setRecordingFolderUri(uri: Uri?) = store.setString(AppPreferenceKey.RECORDING_FOLDER_URI, uri?.toString())

    fun isVibrationEnabled() = store.getBoolean(AppPreferenceKey.VIBRATION_ENABLED, DefaultsValue.VIBRATION_ENABLED)
    fun setVibrationEnabled(enabled: Boolean) = store.setBoolean(AppPreferenceKey.VIBRATION_ENABLED, enabled)

    fun isPostRecordingFileActionsNotificationEnabled() = store.getBoolean(
        AppPreferenceKey.POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED,
        DefaultsValue.POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED
    )
    fun setPostRecordingFileActionsNotificationEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED, enabled)

    /**
     * Returns the saved detection mode, falling back to the device default if the saved key
     * is unrecognized or unsupported on the current Android API level.
     */
    fun getCallDetectionMode(): CallDetectionMode {
        val savedKey = store.getString(AppPreferenceKey.CALL_DETECTION_MODE, DefaultsValue.CALL_DETECTION_MODE)
        val savedMode = try {
            CallDetectionMode.fromKey(savedKey)
        } catch (e: IllegalArgumentException) {
            AppLogger.e("Invalid saved CallDetectionMode key: $savedKey, falling back to default. Error: ${e.message}")
            CallDetectionMode.getDefaultModeForDevice()
        }

        // Guard against OS upgrades/downgrades making a persisted mode unavailable.
        return if (savedMode.isSupportedOnCurrentApi()) {
            savedMode
        } else {
            AppLogger.w("Saved CallDetectionMode ${savedMode.key} is not supported on current API level, falling back to default.")
            CallDetectionMode.getDefaultModeForDevice()
        }
    }

    /** @throws IllegalArgumentException if [mode] is unsupported on the current API level. */
    fun setCallDetectionMode(mode: CallDetectionMode) {
        if (!mode.isSupportedOnCurrentApi()) {
            throw IllegalArgumentException("Mode ${mode.name} is not supported on API ${Build.VERSION.SDK_INT}")
        }
        store.setString(AppPreferenceKey.CALL_DETECTION_MODE, mode.key)
    }

    fun isRecordThirdPartyCallsEnabled() =
        store.getBoolean(AppPreferenceKey.RECORD_THIRD_PARTY_CALLS, DefaultsValue.RECORD_THIRD_PARTY_CALLS)
    fun setRecordThirdPartyCallsEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.RECORD_THIRD_PARTY_CALLS, enabled)

    // -------- Automation --------

    fun isAutoRecordIncomingEnabled() =
        store.getBoolean(AppPreferenceKey.AUTO_RECORD_INCOMING, DefaultsValue.AUTO_RECORD_INCOMING)
    fun setAutoRecordIncomingEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.AUTO_RECORD_INCOMING, enabled)

    fun isAutoRecordOutgoingEnabled() =
        store.getBoolean(AppPreferenceKey.AUTO_RECORD_OUTGOING, DefaultsValue.AUTO_RECORD_OUTGOING)
    fun setAutoRecordOutgoingEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.AUTO_RECORD_OUTGOING, enabled)

    // -------- Filters & Contacts --------

    fun isIgnoreAnonymousIncomingEnabled() =
        store.getBoolean(AppPreferenceKey.IGNORE_ANONYMOUS_INCOMING, DefaultsValue.IGNORE_ANONYMOUS_INCOMING)
    fun setIgnoreAnonymousIncomingEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.IGNORE_ANONYMOUS_INCOMING, enabled)

    fun isIgnoreCrossCountryIncomingEnabled() =
        store.getBoolean(AppPreferenceKey.IGNORE_CROSS_COUNTRY_INCOMING, DefaultsValue.IGNORE_CROSS_COUNTRY_INCOMING)
    fun setIgnoreCrossCountryIncomingEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.IGNORE_CROSS_COUNTRY_INCOMING, enabled)

    fun isIgnoreCrossCountryOutgoingEnabled() =
        store.getBoolean(AppPreferenceKey.IGNORE_CROSS_COUNTRY_OUTGOING, DefaultsValue.IGNORE_CROSS_COUNTRY_OUTGOING)
    fun setIgnoreCrossCountryOutgoingEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.IGNORE_CROSS_COUNTRY_OUTGOING, enabled)

    fun getIgnoreContactsModeIncoming() = IgnoreContactsMode.fromKey(
        store.getString(AppPreferenceKey.IGNORE_CONTACTS_MODE_INCOMING, DefaultsValue.IGNORE_CONTACTS_MODE_INCOMING.key)
    )
    fun setIgnoreContactsModeIncoming(mode: IgnoreContactsMode) =
        store.setString(AppPreferenceKey.IGNORE_CONTACTS_MODE_INCOMING, mode.key)

    fun getIgnoreContactsModeOutgoing() = IgnoreContactsMode.fromKey(
        store.getString(AppPreferenceKey.IGNORE_CONTACTS_MODE_OUTGOING, DefaultsValue.IGNORE_CONTACTS_MODE_OUTGOING.key)
    )
    fun setIgnoreContactsModeOutgoing(mode: IgnoreContactsMode) =
        store.setString(AppPreferenceKey.IGNORE_CONTACTS_MODE_OUTGOING, mode.key)

    fun getIgnoredContactsIncoming() =
        store.getStringSet(AppPreferenceKey.IGNORED_CONTACTS_INCOMING, DefaultsValue.IGNORED_CONTACTS_INCOMING)
    fun setIgnoredContactsIncoming(numbers: Set<String>) =
        store.setStringSet(AppPreferenceKey.IGNORED_CONTACTS_INCOMING, numbers)

    fun getIgnoredContactsOutgoing() =
        store.getStringSet(AppPreferenceKey.IGNORED_CONTACTS_OUTGOING, DefaultsValue.IGNORED_CONTACTS_OUTGOING)
    fun setIgnoredContactsOutgoing(numbers: Set<String>) =
        store.setStringSet(AppPreferenceKey.IGNORED_CONTACTS_OUTGOING, numbers)

    // -------- Debug --------

    fun isLoggingEnabled() = store.getBoolean(AppPreferenceKey.LOGGING_ENABLED, DefaultsValue.LOGGING_ENABLED)
    fun setLoggingEnabled(enabled: Boolean) = store.setBoolean(AppPreferenceKey.LOGGING_ENABLED, enabled)

    fun isDebugEnabled() = store.getBoolean(AppPreferenceKey.DEBUG_ENABLED, DefaultsValue.DEBUG_ENABLED)
    fun setDebugEnabled(enabled: Boolean) = store.setBoolean(AppPreferenceKey.DEBUG_ENABLED, enabled)

    fun getDebugCallerNumber() =
        store.getString(AppPreferenceKey.DEBUG_CALLER_NUMBER, DefaultsValue.DEBUG_CALLER_NUMBER) ?: DefaultsValue.DEBUG_CALLER_NUMBER
    fun setDebugCallerNumber(number: String) = store.setString(AppPreferenceKey.DEBUG_CALLER_NUMBER, number)

    // -------- Audio Quality --------

    fun getAudioSource(): RecordingSource {
        val key = store.getString(AppPreferenceKey.AUDIO_SOURCE) ?: DefaultsValue.AUDIO_SOURCE.key
        return RecordingSource.fromKey(key) ?: DefaultsValue.AUDIO_SOURCE
    }
    fun setAudioSource(source: RecordingSource) = store.setString(AppPreferenceKey.AUDIO_SOURCE, source.key)

    fun getAudioCodec(): RecordingCodec {
        val key = store.getString(AppPreferenceKey.AUDIO_CODEC) ?: DefaultsValue.AUDIO_CODEC.key
        return RecordingCodec.fromKey(key)
    }
    fun setAudioCodec(codec: String) = store.setString(AppPreferenceKey.AUDIO_CODEC, codec)

    fun isPlaybackCaptureAllowed() =
        store.getBoolean(AppPreferenceKey.PLAYBACK_CAPTURE_ALLOWED, DefaultsValue.PLAYBACK_CAPTURE_ALLOWED)
    fun setPlaybackCaptureAllowed(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.PLAYBACK_CAPTURE_ALLOWED, enabled)

    fun isAudioChannelSplitEnabled() =
        store.getBoolean(AppPreferenceKey.AUDIO_CHANNEL_SPLIT, DefaultsValue.AUDIO_CHANNEL_SPLIT)
    fun setAudioChannelSplitEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.AUDIO_CHANNEL_SPLIT, enabled)

    fun getAudioBitRate() = store.getInt(AppPreferenceKey.AUDIO_BITRATE, DefaultsValue.AUDIO_BITRATE)
    fun setAudioBitRate(bitRate: Int) = store.setInt(AppPreferenceKey.AUDIO_BITRATE, bitRate)

    // -------- File Naming --------

    fun getFileNameTemplate() =
        store.getString(AppPreferenceKey.FILE_NAME_TEMPLATE, DefaultsValue.FILE_NAME_TEMPLATE) ?: DefaultsValue.FILE_NAME_TEMPLATE
    fun setFileNameTemplate(template: String) = store.setString(AppPreferenceKey.FILE_NAME_TEMPLATE, template)

    // -------- UI & Appearance --------

    fun getThemeMode() = ThemeMode.fromKey(
        store.getString(AppPreferenceKey.THEME_MODE, DefaultsValue.THEME_MODE.key)
    )
    fun setThemeMode(mode: ThemeMode) = store.setString(AppPreferenceKey.THEME_MODE, mode.key)

    fun isDynamicColorEnabled() = store.getBoolean(AppPreferenceKey.DYNAMIC_COLOR, DefaultsValue.DYNAMIC_COLOR)
    fun setDynamicColorEnabled(enabled: Boolean) = store.setBoolean(AppPreferenceKey.DYNAMIC_COLOR, enabled)

    fun isShowToastsEnabled() = store.getBoolean(AppPreferenceKey.SHOW_TOASTS, DefaultsValue.SHOW_TOASTS)
    fun setShowToastsEnabled(enabled: Boolean) = store.setBoolean(AppPreferenceKey.SHOW_TOASTS, enabled)

    fun isOverlayEnabled() =
        store.getBoolean(AppPreferenceKey.SHOW_RECORDING_OVERLAY, DefaultsValue.SHOW_RECORDING_OVERLAY)
    fun setOverlayEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.SHOW_RECORDING_OVERLAY, enabled)

    fun getOverlayYPosition() = store.getInt(AppPreferenceKey.OVERLAY_Y_POSITION, DefaultsValue.OVERLAY_Y_POSITION)
    fun setOverlayYPosition(y: Int) = store.setInt(AppPreferenceKey.OVERLAY_Y_POSITION, y)

    // -------- Security / Shizuku --------

    fun isShizukuAutoManageEnabled() =
        store.getBoolean(AppPreferenceKey.SHIZUKU_AUTO_MANAGE, DefaultsValue.SHIZUKU_AUTO_MANAGE)
    fun setShizukuAutoManageEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.SHIZUKU_AUTO_MANAGE, enabled)

    fun isShizukuStartOnRecordEnabled() =
        store.getBoolean(AppPreferenceKey.SHIZUKU_START_ON_RECORD, DefaultsValue.SHIZUKU_START_ON_RECORD)
    fun setShizukuStartOnRecordEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.SHIZUKU_START_ON_RECORD, enabled)

    fun isShizukuKeepAliveEnabled() =
        store.getBoolean(AppPreferenceKey.SHIZUKU_KEEP_ALIVE, DefaultsValue.SHIZUKU_KEEP_ALIVE)
    fun setShizukuKeepAliveEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.SHIZUKU_KEEP_ALIVE, enabled)

    fun getShizukuAuthKey() =
        store.getString(AppPreferenceKey.SHIZUKU_AUTH_KEY, DefaultsValue.SHIZUKU_AUTH_KEY) ?: DefaultsValue.SHIZUKU_AUTH_KEY
    fun setShizukuAuthKey(key: String) = store.setString(AppPreferenceKey.SHIZUKU_AUTH_KEY, key)

    // -------- Screen Recording (scrcpy) --------

    fun isScreenRecordingEnabled(): Boolean =
        store.getBoolean(AppPreferenceKey.SCREEN_RECORD_ENABLED, DefaultsValue.SCREEN_RECORD_ENABLED)
    fun setScreenRecordingEnabled(enabled: Boolean) =
        store.setBoolean(AppPreferenceKey.SCREEN_RECORD_ENABLED, enabled)

    /**
     * Returns selected VoIP package names, migrating older saved sets that include WhatsApp
     * but predate Instagram default entries.
     */
    fun getScreenRecordApps(): Set<String> {
        val saved = store.getStringSet(AppPreferenceKey.SCREEN_RECORD_APPS, DefaultsValue.SCREEN_RECORD_APPS)
        if (saved.contains("com.whatsapp") && !saved.contains("com.instagram.android")) {
            val updated = saved + setOf("com.instagram.android", "com.instagram.android.piko")
            setScreenRecordApps(updated)
            return updated
        }
        return saved
    }

    fun setScreenRecordApps(apps: Set<String>) = store.setStringSet(AppPreferenceKey.SCREEN_RECORD_APPS, apps)

    fun isAppSelectedForScreenRecord(packageName: String): Boolean {
        if (!isScreenRecordingEnabled()) return false
        val apps = getScreenRecordApps()
        if (apps.contains(packageName)) return true
        if (packageName.startsWith("com.instagram.android") &&
            (apps.contains("com.instagram.android") || apps.contains("com.instagram.android.piko"))
        ) return true
        if (packageName.startsWith("com.whatsapp") &&
            (apps.contains("com.whatsapp") || apps.contains("com.whatsapp.w4b"))
        ) return true
        return false
    }
}
