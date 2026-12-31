/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.system.storage.SafHelper
import com.kitsumed.shizucallrecorder.ui.common.FileNameFormatDialog
import com.kitsumed.shizucallrecorder.ui.common.M3DropdownField
import com.kitsumed.shizucallrecorder.ui.common.OptionItem
import com.kitsumed.shizucallrecorder.ui.common.ToggleListItem
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroup
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroupItem
import com.kitsumed.shizucallrecorder.ui.components.SectionHeader
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsActions

/** Call detection, output folder/template, notifications, and auto-record filter settings. */
@Composable
internal fun RecordingSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    onSelectFolder: () -> Unit,
    onOpenContactsIncoming: () -> Unit,
    onOpenContactsOutgoing: () -> Unit,
) {
    val context = LocalContext.current
    val recordingFolderLabel = remember(updateTrigger) {
        SafHelper.getFolderDisplayNameOrNull(context, preferences.getRecordingFolderUri())
    }
    val callDetectionMode = remember(updateTrigger) { preferences.getCallDetectionMode() }
    val recordThirdPartyCalls = remember(updateTrigger) { preferences.isRecordThirdPartyCallsEnabled() }
    val fileNameFormat = remember(updateTrigger) { preferences.getFileNameTemplate() }
    val postRecordingNotifications = remember(updateTrigger) {
        preferences.isPostRecordingFileActionsNotificationEnabled()
    }
    val isVibrationEnabled = remember(updateTrigger) { preferences.isVibrationEnabled() }
    val autoRecordIncoming = remember(updateTrigger) { preferences.isAutoRecordIncomingEnabled() }
    val autoRecordOutgoing = remember(updateTrigger) { preferences.isAutoRecordOutgoingEnabled() }
    val ignoreAnonymousIncoming = remember(updateTrigger) { preferences.isIgnoreAnonymousIncomingEnabled() }
    val ignoreCrossCountryIncoming = remember(updateTrigger) { preferences.isIgnoreCrossCountryIncomingEnabled() }
    val ignoreContactsModeIncoming = remember(updateTrigger) { preferences.getIgnoreContactsModeIncoming() }
    val ignoreContactsModeOutgoing = remember(updateTrigger) { preferences.getIgnoreContactsModeOutgoing() }
    val ignoreCrossCountryOutgoing = remember(updateTrigger) { preferences.isIgnoreCrossCountryOutgoingEnabled() }
    val ignoredIncomingCount = remember(updateTrigger) { preferences.getIgnoredContactsIncoming().size }
    val ignoredOutgoingCount = remember(updateTrigger) { preferences.getIgnoredContactsOutgoing().size }
    var showFileNameFormatDialog by remember { mutableStateOf(false) }

    Column {
        SectionHeader(title = stringResource(R.string.settings_section_recording))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = 7) {
                val detectionOptions = CallDetectionMode.entries.map { mode ->
                    OptionItem(
                        key = mode.key,
                        label = stringResource(mode.titleResId),
                        description = stringResource(mode.descriptionResId),
                        enabled = mode.isSupportedOnCurrentApi(),
                    )
                }
                M3DropdownField(
                    label = stringResource(R.string.settings_call_detection_method),
                    selected = detectionOptions.find { it.key == callDetectionMode.key }
                        ?: detectionOptions.first(),
                    options = detectionOptions,
                    onOptionSelected = { actions.setCallDetectionMode(CallDetectionMode.fromKey(it.key)) },
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.RowPaddingHorizontal,
                        vertical = AppSpacing.ItemGap,
                    ),
                )
                AnimatedContent(
                    targetState = callDetectionMode,
                    transitionSpec = {
                        (fadeIn(tween(300)) + expandVertically(tween(300))) togetherWith
                            (fadeOut(tween(250)) + shrinkVertically(tween(250)))
                    },
                    label = "CallDetectionModeSettingsTransition",
                ) { targetMode ->
                    when (targetMode) {
                        CallDetectionMode.InCallService -> ToggleListItem(
                            label = stringResource(R.string.settings_record_third_party_calls),
                            description = stringResource(R.string.settings_record_third_party_calls_description),
                            checked = recordThirdPartyCalls,
                            onCheckedChange = { actions.setRecordThirdPartyCalls(it) },
                        )
                        CallDetectionMode.PhoneState -> WarningCard(
                            modifier = Modifier.padding(
                                start = AppSpacing.RowPaddingHorizontal,
                                end = AppSpacing.RowPaddingHorizontal,
                                bottom = AppSpacing.RowPaddingVertical,
                            ),
                            title = stringResource(R.string.settings_call_detection_method_warning_title),
                            message = stringResource(R.string.call_detection_mode_phonestate_limited_support),
                        )
                    }
                }
            }
            ConnectedGroupItem(index = 1, count = 7) {
                SettingsActionRow(
                    title = stringResource(R.string.settings_recording_folder_label),
                    subtitle = recordingFolderLabel ?: stringResource(R.string.settings_tap_to_select_folder),
                    subtitleColor = MaterialTheme.colorScheme.primary,
                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    onClick = onSelectFolder,
                )
            }
            ConnectedGroupItem(index = 2, count = 7) {
                SettingsActionRow(
                    title = stringResource(R.string.settings_file_name_template),
                    subtitle = fileNameFormat,
                    subtitleColor = MaterialTheme.colorScheme.primary,
                    trailingIcon = Icons.Rounded.Edit,
                    onClick = { showFileNameFormatDialog = true },
                )
            }
            ConnectedGroupItem(index = 3, count = 7) {
                ToggleListItem(
                    label = stringResource(R.string.settings_post_recording_notification),
                    description = stringResource(R.string.settings_post_recording_notification_description),
                    checked = postRecordingNotifications,
                    onCheckedChange = { actions.setPostRecordingFileNotification(it) },
                )
            }
            ConnectedGroupItem(index = 4, count = 7) {
                ToggleListItem(
                    label = stringResource(R.string.settings_vibration_enabled),
                    checked = isVibrationEnabled,
                    onCheckedChange = { actions.setVibrationEnabled(it) },
                )
            }
            ConnectedGroupItem(index = 5, count = 7) {
                ToggleListItem(
                    label = stringResource(R.string.settings_auto_record_incoming),
                    checked = autoRecordIncoming,
                    onCheckedChange = { actions.setAutoRecordIncoming(it) },
                )
                AnimatedVisibility(visible = autoRecordIncoming, enter = sectionExpand(), exit = sectionShrink()) {
                    Column {
                        ToggleListItem(
                            label = stringResource(R.string.settings_ignore_anonymous_incoming),
                            checked = ignoreAnonymousIncoming,
                            onCheckedChange = { actions.setIgnoreAnonymousIncoming(it) },
                        )
                        ToggleListItem(
                            label = stringResource(R.string.settings_ignore_cross_country_incoming),
                            checked = ignoreCrossCountryIncoming,
                            onCheckedChange = { actions.setIgnoreCrossCountryIncoming(it) },
                            enabled = ignoreAnonymousIncoming,
                        )
                        IgnoreContactsOptions(
                            label = stringResource(R.string.settings_ignore_contacts_incoming),
                            selectedEnum = ignoreContactsModeIncoming,
                            selectedCount = ignoredIncomingCount,
                            onSelected = { actions.setIgnoreContactsModeIncoming(it) },
                            onSelectContacts = onOpenContactsIncoming,
                        )
                    }
                }
            }
            ConnectedGroupItem(index = 6, count = 7) {
                ToggleListItem(
                    label = stringResource(R.string.settings_auto_record_outgoing),
                    checked = autoRecordOutgoing,
                    onCheckedChange = { actions.setAutoRecordOutgoing(it) },
                )
                AnimatedVisibility(visible = autoRecordOutgoing, enter = sectionExpand(), exit = sectionShrink()) {
                    Column {
                        ToggleListItem(
                            label = stringResource(R.string.settings_ignore_cross_country_outgoing),
                            checked = ignoreCrossCountryOutgoing,
                            onCheckedChange = { actions.setIgnoreCrossCountryOutgoing(it) },
                        )
                        IgnoreContactsOptions(
                            label = stringResource(R.string.settings_ignore_contacts_outgoing),
                            selectedEnum = ignoreContactsModeOutgoing,
                            selectedCount = ignoredOutgoingCount,
                            onSelected = { actions.setIgnoreContactsModeOutgoing(it) },
                            onSelectContacts = onOpenContactsOutgoing,
                        )
                    }
                }
            }
        }
    }

    if (showFileNameFormatDialog) {
        FileNameFormatDialog(
            initialFormat = fileNameFormat,
            activeMode = preferences.getCallDetectionMode(),
            onConfirm = { format ->
                actions.setFileNameTemplate(format)
                showFileNameFormatDialog = false
            },
            onDismiss = { showFileNameFormatDialog = false },
        )
    }
}

@Composable
private fun IgnoreContactsOptions(
    label: String,
    selectedEnum: AppPreferences.IgnoreContactsMode,
    selectedCount: Int,
    onSelected: (AppPreferences.IgnoreContactsMode) -> Unit,
    onSelectContacts: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(
            horizontal = AppSpacing.RowPaddingHorizontal,
            vertical = AppSpacing.InlineGap,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLargeEmphasized,
            color = MaterialTheme.colorScheme.secondary,
        )
        Spacer(modifier = Modifier.height(AppSpacing.InlineGap))
        AppPreferences.IgnoreContactsMode.entries.forEach { mode ->
            val selected = selectedEnum == mode
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .selectable(selected = selected, onClick = { onSelected(mode) }, role = Role.RadioButton)
                    .semantics(mergeDescendants = true) {}
                    .padding(vertical = AppSpacing.LabelToValue),
            ) {
                RadioButton(selected = selected, onClick = null)
                Text(
                    text = when (mode) {
                        AppPreferences.IgnoreContactsMode.NONE -> stringResource(R.string.settings_ignore_contacts_none)
                        AppPreferences.IgnoreContactsMode.ALL -> stringResource(R.string.settings_ignore_contacts_all)
                        AppPreferences.IgnoreContactsMode.SELECTED -> stringResource(R.string.settings_ignore_contacts_selected)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = AppSpacing.ItemGap),
                )
            }
        }
        AnimatedVisibility(
            visible = selectedEnum == AppPreferences.IgnoreContactsMode.SELECTED,
            enter = fadeIn(tween(300)) + expandVertically(tween(300, easing = LinearOutSlowInEasing)),
            exit = fadeOut(tween(250)) + shrinkVertically(tween(250, easing = LinearOutSlowInEasing)),
        ) {
            Button(
                onClick = onSelectContacts,
                modifier = Modifier
                    .padding(top = AppSpacing.InlineGap)
                    .fillMaxWidth(),
                shape = CircleShape,
            ) { Text(stringResource(R.string.settings_select_contacts, selectedCount)) }
        }
    }
}

private fun sectionExpand() =
    fadeIn(tween(400)) + expandVertically(
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        expandFrom = Alignment.Top,
    )

private fun sectionShrink() =
    fadeOut(tween(300)) + shrinkVertically(
        animationSpec = tween(300, easing = LinearOutSlowInEasing),
        shrinkTowards = Alignment.Top,
    )
