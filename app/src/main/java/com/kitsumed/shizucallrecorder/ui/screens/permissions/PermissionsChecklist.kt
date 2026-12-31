/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.permissions

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.QuestionAnswer
import androidx.compose.material.icons.rounded.RecentActors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.onboarding.OnboardingStatus
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.ui.common.M3DropdownField
import com.kitsumed.shizucallrecorder.ui.common.OptionItem
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroup
import com.kitsumed.shizucallrecorder.ui.components.SectionHeader
import com.kitsumed.shizucallrecorder.ui.components.connectedItemShape
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing

/** Scrollable checklist body grouping global and call-detection-mode permissions. */
@Composable
internal fun PermissionsChecklistBody(
    status: OnboardingStatus.Status,
    onCallDetectionModeChanged: (CallDetectionMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val globalRows = listOf(
        PermissionRowData(
            label = stringResource(R.string.permission_shizuku_label),
            description = stringResource(R.string.permission_shizuku_description),
            granted = status.shizukuRunning && status.shizukuPermissionGranted,
            statusOverride = when {
                !status.shizukuRunning -> stringResource(R.string.permission_shizuku_not_running)
                !status.shizukuPermissionGranted -> stringResource(R.string.permissions_status_required)
                else -> null
            },
        ),
        PermissionRowData(
            label = stringResource(R.string.permission_notifications_label),
            description = stringResource(R.string.permission_notifications_description),
            granted = status.notificationsGranted,
            icon = Icons.Rounded.QuestionAnswer,
        ),
        PermissionRowData(
            label = stringResource(R.string.permission_contacts_label),
            description = stringResource(R.string.permission_contacts_description),
            granted = status.contactsGranted,
            icon = Icons.Rounded.RecentActors,
        ),
        PermissionRowData(
            label = stringResource(R.string.permission_battery_label),
            description = stringResource(R.string.permission_battery_description),
            granted = status.batteryExempted,
            icon = Icons.Rounded.BatterySaver,
        ),
        PermissionRowData(
            label = stringResource(R.string.settings_recording_folder_label),
            description = stringResource(R.string.permission_storage_description),
            granted = status.storageSelected,
            icon = Icons.Rounded.Folder,
        ),
    )

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.SectionGap),
    ) {
        ConnectedGroup {
            globalRows.forEachIndexed { index, row ->
                PermissionCard(
                    label = row.label,
                    description = row.description,
                    granted = row.granted,
                    shape = connectedItemShape(index, globalRows.size),
                    statusOverride = row.statusOverride,
                    iconOverride = row.icon,
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap)) {
            SectionHeader(title = stringResource(R.string.settings_call_detection_method))

            val detectionOptions = CallDetectionMode.entries.map { mode ->
                OptionItem(
                    key = mode.name,
                    label = stringResource(mode.titleResId),
                    description = stringResource(mode.descriptionResId),
                    enabled = mode.isSupportedOnCurrentApi(),
                )
            }
            M3DropdownField(
                label = stringResource(R.string.settings_call_detection_method),
                selected = detectionOptions.find { it.key == status.callDetectionMode.name }
                    ?: detectionOptions.first(),
                options = detectionOptions,
                onOptionSelected = { onCallDetectionModeChanged(CallDetectionMode.valueOf(it.key)) },
            )

            AnimatedContent(
                targetState = status.callDetectionMode,
                transitionSpec = {
                    (fadeIn(tween(300)) + expandVertically(tween(300))) togetherWith
                        (fadeOut(tween(250)) + shrinkVertically(tween(250)))
                },
                label = "CallDetectionModeSettingsTransition",
            ) { selectedMode ->
                val perms = selectedMode.requiredPermissions
                ConnectedGroup {
                    perms.forEachIndexed { index, permission ->
                        PermissionCard(
                            label = stringResource(permission.titleResId),
                            description = stringResource(permission.descriptionResId),
                            granted = status.callDetectionModeGrantedPermissions.contains(permission),
                            shape = connectedItemShape(index, perms.size),
                            iconOverride = permission.icon,
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(AppSpacing.ScreenBottom))
    }
}
