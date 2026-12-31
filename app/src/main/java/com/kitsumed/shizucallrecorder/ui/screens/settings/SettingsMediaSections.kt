/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.data.recording.CapturePlan
import com.kitsumed.shizucallrecorder.data.recording.RecordingCodec
import com.kitsumed.shizucallrecorder.data.recording.RecordingSource
import com.kitsumed.shizucallrecorder.ui.common.AppSelectionDialog
import com.kitsumed.shizucallrecorder.ui.common.M3DropdownField
import com.kitsumed.shizucallrecorder.ui.common.OptionItem
import com.kitsumed.shizucallrecorder.ui.common.ToggleListItem
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroup
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroupItem
import com.kitsumed.shizucallrecorder.ui.components.SectionHeader
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsActions

/** Optional screen-recording trigger settings and per-app picker. */
@Composable
internal fun ScreenRecordingSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
) {
    val isEnabled = remember(updateTrigger) { preferences.isScreenRecordingEnabled() }
    val selectedApps = remember(updateTrigger) { preferences.getScreenRecordApps() }
    var showAppDialog by remember { mutableStateOf(false) }
    val rowCount = if (isEnabled) 2 else 1

    Column {
        SectionHeader(title = stringResource(R.string.settings_screen_record_category))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = rowCount) {
                ToggleListItem(
                    label = stringResource(R.string.settings_screen_record_enable_label),
                    checked = isEnabled,
                    onCheckedChange = { actions.setScreenRecordingEnabled(it) },
                    description = stringResource(R.string.settings_screen_record_enable_desc),
                )
            }
            if (isEnabled) {
                ConnectedGroupItem(index = 1, count = rowCount) {
                    SettingsActionRow(
                        title = stringResource(R.string.settings_screen_record_apps_label),
                        subtitle = stringResource(R.string.settings_screen_record_apps_desc),
                        trailingLabel = "${selectedApps.size} apps",
                        trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        onClick = { showAppDialog = true },
                    )
                }
            }
        }
    }

    if (showAppDialog) {
        AppSelectionDialog(
            title = stringResource(R.string.dialog_app_selection_title),
            initialSelection = selectedApps,
            onConfirm = { actions.setScreenRecordApps(it) },
            onDismiss = { showAppDialog = false },
        )
    }
}

/** Audio source, codec, bitrate, channel splitting, and playback-capture options. */
@Composable
internal fun AudioSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
) {
    val isDebugEnabled = remember(updateTrigger) { preferences.isDebugEnabled() }
    val audioSource = remember(updateTrigger) { preferences.getAudioSource() }
    val audioCodec = remember(updateTrigger) { preferences.getAudioCodec() }
    val isPlaybackAllowed = remember(updateTrigger) { preferences.isPlaybackCaptureAllowed() }
    val isSplitEnabled = remember(updateTrigger) { preferences.isAudioChannelSplitEnabled() }
    val savedBitRate = remember(updateTrigger) { preferences.getAudioBitRate() }

    Column {
        SectionHeader(title = stringResource(R.string.settings_section_audio))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = 3) {
                val sourceOptions = RecordingSource.entries
                    .filter { !it.isDebugOnly || isDebugEnabled }
                    .map { source ->
                        OptionItem(
                            key = source.key,
                            label = stringResource(source.titleResId),
                            description = stringResource(source.descriptionResId),
                            enabled = Build.VERSION.SDK_INT >= source.minApi &&
                                (source.maxApi == null || Build.VERSION.SDK_INT <= source.maxApi),
                        )
                    }
                M3DropdownField(
                    label = stringResource(R.string.settings_audio_source),
                    selected = sourceOptions.find { it.key == audioSource.key } ?: sourceOptions.first(),
                    options = sourceOptions,
                    onOptionSelected = { actions.setAudioSource(it.key) },
                    modifier = Modifier.padding(
                        start = AppSpacing.RowPaddingHorizontal,
                        end = AppSpacing.RowPaddingHorizontal,
                        top = AppSpacing.RowPaddingVertical,
                        bottom = AppSpacing.InlineGap,
                    ),
                )

                val codecOptions = RecordingCodec.entries.map { codec ->
                    OptionItem(
                        key = codec.key,
                        label = stringResource(codec.titleResId),
                        enabled = codec.isSupported() && (!codec.isStereoOnly || isSplitEnabled),
                    )
                }
                M3DropdownField(
                    label = stringResource(R.string.settings_audio_codec),
                    selected = codecOptions.find { it.key == audioCodec.key && it.enabled } ?: codecOptions.first(),
                    options = codecOptions,
                    onOptionSelected = { actions.setAudioCodec(it.key) },
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.RowPaddingHorizontal,
                        vertical = AppSpacing.InlineGap,
                    ),
                )
                if (!LocalInspectionMode.current && audioCodec.key != RecordingCodec.AAC.key) {
                    Text(
                        text = stringResource(R.string.settings_audio_bitrate_recommendation),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(
                            horizontal = AppSpacing.RowPaddingHorizontal,
                            vertical = AppSpacing.LabelToValue,
                        ),
                    )
                }

                val bitrateOptions = listOf(6000, 8000, 10000, 12000, 16000, 32000, 64000, 128000).map { bps ->
                    val stereoOk = if (isSplitEnabled && audioCodec.minStereoBitRate != null) {
                        bps >= audioCodec.minStereoBitRate
                    } else true
                    OptionItem(
                        key = bps.toString(),
                        label = stringResource(R.string.audio_bitrate_kbps, bps / 1000),
                        enabled = audioCodec.isBitRateSupported(bps) && stereoOk,
                    )
                }
                M3DropdownField(
                    label = stringResource(R.string.settings_audio_bitrate),
                    selected = bitrateOptions.find { it.key == savedBitRate.toString() && it.enabled }
                        ?: bitrateOptions.first(),
                    options = bitrateOptions,
                    onOptionSelected = { actions.setAudioBitRate(it.key.toInt()) },
                    modifier = Modifier.padding(
                        start = AppSpacing.RowPaddingHorizontal,
                        end = AppSpacing.RowPaddingHorizontal,
                        top = AppSpacing.InlineGap,
                        bottom = AppSpacing.RowPaddingVertical,
                    ),
                )
            }
            ConnectedGroupItem(index = 1, count = 3) {
                ToggleListItem(
                    label = stringResource(R.string.settings_audio_channel_split),
                    checked = isSplitEnabled,
                    enabled = audioSource.isChannelSplitAllowed,
                    onCheckedChange = { actions.setAudioChannelSplitEnabled(it) },
                    description = stringResource(R.string.settings_audio_channel_split_desc),
                )
            }
            ConnectedGroupItem(index = 2, count = 3) {
                ToggleListItem(
                    label = stringResource(R.string.settings_audio_allow_playback_api),
                    checked = isPlaybackAllowed,
                    enabled = CapturePlan.AudioPlayback.isSupportedForAndroidVersion(),
                    onCheckedChange = { actions.setPlaybackCaptureAllowed(it) },
                    description = stringResource(R.string.settings_audio_allow_playback_api_desc),
                )
            }
        }
    }
}
