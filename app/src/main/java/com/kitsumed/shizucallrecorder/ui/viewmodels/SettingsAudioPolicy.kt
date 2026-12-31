/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.viewmodels

import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.recording.RecordingCodec
import com.kitsumed.shizucallrecorder.data.recording.RecordingSource
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlin.math.max

/**
 * Keeps dependent audio recording preferences (source, codec, channel split, bitrate) coherent.
 */
internal object SettingsAudioPolicy {

    /**
     * Persists [source] and disables channel split when the new source cannot record separate channels.
     *
     * @return `true` if a valid source was saved, `false` if [source] was unrecognized.
     */
    fun applyAudioSource(preferences: AppPreferences, source: String): Boolean {
        val sourceEnum = RecordingSource.fromKey(source)
        if (sourceEnum == null) {
            AppLogger.w("Invalid audio source key: $source")
            return false
        }
        preferences.setAudioSource(sourceEnum)
        if (!sourceEnum.isChannelSplitAllowed) {
            applyChannelSplit(preferences, false)
        }
        return true
    }

    /**
     * Persists [codec] and adjusts bitrate to match the codec's recommended default or stereo minimum.
     */
    fun applyAudioCodec(preferences: AppPreferences, codec: String) {
        preferences.setAudioCodec(codec)
        val codecEnum = RecordingCodec.fromKey(codec)
        val targetBitRate = if (preferences.isAudioChannelSplitEnabled() && codecEnum.minStereoBitRate != null) {
            max(codecEnum.defaultBitRate, codecEnum.minStereoBitRate)
        } else {
            codecEnum.defaultBitRate
        }
        preferences.setAudioBitRate(targetBitRate)
    }

    /**
     * Persists stereo channel splitting and coerces codec/bitrate to a valid combination.
     */
    fun applyChannelSplit(preferences: AppPreferences, enabled: Boolean) {
        preferences.setAudioChannelSplitEnabled(enabled)

        val currentCodec = preferences.getAudioCodec()
        val minStereoBitRate = currentCodec.minStereoBitRate

        if (!enabled && currentCodec.isStereoOnly) {
            // Fall back to the first mono-capable codec so recording doesn't fail on mono output.
            val fallbackCodec = RecordingCodec.entries.first { !it.isStereoOnly }
            applyAudioCodec(preferences, fallbackCodec.key)
        } else if (!enabled && minStereoBitRate != null && preferences.getAudioBitRate() > currentCodec.defaultBitRate) {
            preferences.setAudioBitRate(currentCodec.defaultBitRate)
        }

        if (enabled && minStereoBitRate != null && preferences.getAudioBitRate() < minStereoBitRate) {
            preferences.setAudioBitRate(minStereoBitRate)
        }
    }
}
