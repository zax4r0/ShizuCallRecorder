/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.data

import android.content.SharedPreferences
import androidx.core.content.edit

/**
 * All SharedPreferences keys used by [AppPreferences].
 * Keeping keys in one enum prevents string typos across readers and writers.
 */
internal enum class AppPreferenceKey(val id: String) {
    // Onboarding & Legal
    DISCLAIMER_ACCEPTED("disclaimer_accepted"),
    LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_INAPP("last_forced_reminder_support_project_time_inapp"),
    LAST_FORCED_REMINDER_SUPPORT_PROJECT_TIME_NOTIFICATION("last_forced_reminder_support_project_time_notification"),

    // Storage & General
    RECORDING_FOLDER_URI("recording_folder_uri"),
    VIBRATION_ENABLED("vibration_enabled"),
    POST_RECORDING_FILE_ACTIONS_NOTIFICATION_ENABLED("post_recording_file_actions_notification_enabled"),
    AUTO_RECORD_INCOMING("auto_record_incoming"),
    AUTO_RECORD_OUTGOING("auto_record_outgoing"),
    CALL_DETECTION_MODE("call_detection_mode"),
    RECORD_THIRD_PARTY_CALLS("record_third_party_calls"),

    // Filters & Contacts
    IGNORE_ANONYMOUS_INCOMING("ignore_anonymous_incoming"),
    IGNORE_CROSS_COUNTRY_INCOMING("ignore_cross_country_incoming"),
    IGNORE_CROSS_COUNTRY_OUTGOING("ignore_cross_country_outgoing"),
    IGNORE_CONTACTS_MODE_INCOMING("ignore_contacts_mode_incoming"),
    IGNORE_CONTACTS_MODE_OUTGOING("ignore_contacts_mode_outgoing"),
    IGNORED_CONTACTS_INCOMING("ignored_contacts_incoming"),
    IGNORED_CONTACTS_OUTGOING("ignored_contacts_outgoing"),

    // Developer & Debug
    LOGGING_ENABLED("logging_enabled"),
    DEBUG_ENABLED("debug_enabled"),
    DEBUG_CALLER_NUMBER("debug_caller_number"),

    // Audio Quality
    AUDIO_SOURCE("audio_source"),
    PLAYBACK_CAPTURE_ALLOWED("playback_capture_allowed"),
    AUDIO_CHANNEL_SPLIT("audio_channel_split"),
    AUDIO_CODEC("audio_codec"),
    AUDIO_BITRATE("audio_bitrate"),

    // File Naming
    FILE_NAME_TEMPLATE("file_name_template"),

    // UI & Appearance
    THEME_MODE("theme_mode"),
    DYNAMIC_COLOR("dynamic_color"),
    SHOW_TOASTS("show_toasts"),
    SHOW_RECORDING_OVERLAY("show_recording_overlay"),
    OVERLAY_Y_POSITION("overlay_y_position"),

    // Security / Shizuku
    SHIZUKU_AUTO_MANAGE("shizuku_auto_manage"),
    SHIZUKU_START_ON_RECORD("shizuku_start_on_record"),
    SHIZUKU_KEEP_ALIVE("shizuku_keep_alive"),
    SHIZUKU_AUTH_KEY("shizuku_auth_key"),

    // Screen Recording (scrcpy)
    SCREEN_RECORD_ENABLED("screen_record_enabled"),
    SCREEN_RECORD_APPS("screen_record_apps")
}

/**
 * Typed [SharedPreferences] wrapper used internally by [AppPreferences].
 * Returns defensive copies of string sets so callers cannot mutate backing preference storage.
 */
internal class AppPreferenceStore(private val prefs: SharedPreferences) {
    fun getBoolean(key: AppPreferenceKey, default: Boolean = false): Boolean =
        prefs.getBoolean(key.id, default)

    fun setBoolean(key: AppPreferenceKey, value: Boolean) =
        prefs.edit { putBoolean(key.id, value) }

    fun getString(key: AppPreferenceKey, default: String? = null): String? =
        prefs.getString(key.id, default)

    fun setString(key: AppPreferenceKey, value: String?) =
        prefs.edit { putString(key.id, value) }

    fun getInt(key: AppPreferenceKey, default: Int = 0): Int =
        prefs.getInt(key.id, default)

    fun setInt(key: AppPreferenceKey, value: Int) =
        prefs.edit { putInt(key.id, value) }

    fun getLong(key: AppPreferenceKey, default: Long = 0L): Long =
        prefs.getLong(key.id, default)

    fun setLong(key: AppPreferenceKey, value: Long) =
        prefs.edit { putLong(key.id, value) }

    fun getStringSet(key: AppPreferenceKey, default: Set<String> = emptySet()): Set<String> =
        prefs.getStringSet(key.id, default)?.toSet().orEmpty()

    fun setStringSet(key: AppPreferenceKey, value: Set<String>) =
        prefs.edit { putStringSet(key.id, value) }
}
