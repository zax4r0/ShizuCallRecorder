/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.permissions

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Adb
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.system.openGithubReportIssue
import com.kitsumed.shizucallrecorder.ui.common.ToggleListItem
import com.kitsumed.shizucallrecorder.ui.components.IconWell
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.LocalReducedMotion
import com.kitsumed.shizucallrecorder.ui.theme.ShizuTheme
import com.kitsumed.shizucallrecorder.utils.AppLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Immutable display model for a single permission checklist item. */
@Immutable
internal data class PermissionRowData(
    val label: String,
    val description: String,
    val granted: Boolean,
    val statusOverride: String? = null,
    val icon: ImageVector? = null,
)

/**
 * Borderless tonal permission row styled for a `ConnectedGroup`.
 * Displays a uniform [IconWell], label, status chip when required, and short description.
 */
@Composable
internal fun PermissionCard(
    label: String,
    description: String,
    granted: Boolean,
    shape: Shape,
    modifier: Modifier = Modifier,
    statusOverride: String? = null,
    iconOverride: ImageVector? = null,
) {
    val statusColors = ShizuTheme.status
    val reducedMotion = LocalReducedMotion.current
    val animSpec = if (reducedMotion) snap<androidx.compose.ui.graphics.Color>() else tween(350)

    val containerColor by animateColorAsState(
        targetValue = if (granted) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        },
        animationSpec = animSpec,
        label = "PermissionCardBg",
    )
    val statusColor by animateColorAsState(
        targetValue = if (granted) statusColors.success else MaterialTheme.colorScheme.error,
        animationSpec = animSpec,
        label = "PermissionCardStatus",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = shape,
        color = containerColor,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.RowPaddingHorizontal,
                    vertical = AppSpacing.RowPaddingVertical,
                ),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
            verticalAlignment = Alignment.Top,
        ) {
            IconWell(
                icon = iconOverride ?: Icons.Rounded.Adb,
                active = granted,
                activeContainerColor = statusColors.successContainer,
                activeContentColor = statusColors.onSuccessContainer,
                inactiveContainerColor = MaterialTheme.colorScheme.errorContainer,
                inactiveContentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = statusColor,
                    )
                    Text(
                        text = statusOverride ?: stringResource(
                            if (granted) R.string.permissions_status_granted
                            else R.string.permissions_status_required,
                        ),
                        style = MaterialTheme.typography.labelSmallEmphasized,
                        color = statusColor,
                        maxLines = 1,
                    )
                }
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Blocking alert shown when Shizuku's Shell process lacks required system permissions. */
@Composable
internal fun MissingShellPermissionsDialog(
    missingPermissions: List<String>,
    onClose: () -> Unit,
) {
    val cleanList = missingPermissions.joinToString("\n") { it.substringAfterLast(".") }
    AlertDialog(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        onDismissRequest = onClose,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = { Icon(Icons.Rounded.Warning, contentDescription = null) },
        title = {
            Text(
                text = stringResource(R.string.general_system_limitation),
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
        },
        text = { Text(text = stringResource(R.string.general_system_limitation_message, cleanList)) },
        confirmButton = {
            TextButton(onClick = onClose, shape = CircleShape) {
                Text(text = stringResource(R.string.general_close))
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
        ),
    )
}

/** Alert shown when a permission setup step reports a recoverable error. */
@Composable
internal fun PermissionsErrorDialog(
    message: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.extraLarge,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = stringResource(R.string.general_system_limitation),
            )
        },
        title = {
            Text(
                text = stringResource(R.string.general_system_limitation),
                style = MaterialTheme.typography.titleLargeEmphasized,
            )
        },
        text = { Text(text = message) },
        confirmButton = {
            TextButton(onClick = onDismiss, shape = CircleShape) {
                Text(text = stringResource(R.string.general_close))
            }
        },
    )
}

/** Hidden diagnostic dialog accessible via long-press during permission onboarding. */
@Composable
internal fun PermissionsDebugDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { AppPreferences(context) }
    var isLoggingEnabled by remember { mutableStateOf(prefs.isLoggingEnabled()) }

    val exportLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                AppLogger.exportReport(context, uri)
            }
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = AppSpacing.CardPadding),
            ) {
                Text(
                    text = stringResource(R.string.settings_section_debug),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.CardPadding,
                        vertical = AppSpacing.InlineGap,
                    ),
                )
                ToggleListItem(
                    label = stringResource(R.string.settings_debug_logging_enabled),
                    description = stringResource(R.string.settings_debug_logging_enabled_description),
                    checked = isLoggingEnabled,
                    onCheckedChange = { checked ->
                        prefs.setLoggingEnabled(checked)
                        isLoggingEnabled = checked
                    },
                )
                Spacer(modifier = Modifier.height(AppSpacing.ItemGap))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                ) {
                    Button(
                        onClick = { exportLogLauncher.launch("shizucallrecorder_debug_report.txt") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                    ) {
                        Text(stringResource(R.string.settings_debug_logging_generate_report))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedButton(
                            onClick = { context.openGithubReportIssue() },
                            shape = CircleShape,
                        ) {
                            Text(stringResource(R.string.settings_debug_logging_report_on_github))
                        }
                        TextButton(onClick = onDismiss, shape = CircleShape) {
                            Text(text = stringResource(R.string.general_close))
                        }
                    }
                }
            }
        }
    }
}
