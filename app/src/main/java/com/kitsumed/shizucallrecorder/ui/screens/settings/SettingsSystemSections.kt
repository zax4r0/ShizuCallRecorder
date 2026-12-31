/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.system.openGithubReportIssue
import com.kitsumed.shizucallrecorder.ui.common.ToggleListItem
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroup
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroupItem
import com.kitsumed.shizucallrecorder.ui.components.SectionHeader
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.viewmodels.DebugAction
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsActions
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/** Shizuku auto-management and authentication key settings. */
@Composable
internal fun SecuritySection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
) {
    val autoManageShizuku = remember(updateTrigger) { preferences.isShizukuAutoManageEnabled() }
    val shizukuStartOnRecord = remember(updateTrigger) { preferences.isShizukuStartOnRecordEnabled() }
    val shizukuKeepAlive = remember(updateTrigger) { preferences.isShizukuKeepAliveEnabled() }
    val shizukuAuthKey = remember(updateTrigger) { preferences.getShizukuAuthKey() }

    Column {
        SectionHeader(title = stringResource(R.string.settings_section_security))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = 1) {
                ToggleListItem(
                    label = stringResource(R.string.settings_shizuku_auto_manage),
                    checked = autoManageShizuku,
                    onCheckedChange = { actions.setShizukuAutoManageEnabled(it) },
                    description = stringResource(R.string.settings_shizuku_auto_manage_desc),
                )
                AnimatedVisibility(
                    visible = autoManageShizuku,
                    enter = fadeIn(tween(400)) + expandVertically(
                        spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
                    ),
                    exit = fadeOut(tween(300)) + shrinkVertically(tween(300, easing = LinearOutSlowInEasing)),
                ) {
                    Column {
                        var textState by remember(shizukuAuthKey) { mutableStateOf(shizukuAuthKey) }
                        var isFocused by remember { mutableStateOf(false) }
                        LaunchedEffect(textState) {
                            delay(100.milliseconds)
                            if (textState != shizukuAuthKey) actions.setShizukuAuthKey(textState)
                        }
                        OutlinedTextField(
                            value = textState,
                            onValueChange = { textState = it },
                            label = { Text(stringResource(R.string.settings_shizuku_auth_key)) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = AppSpacing.RowPaddingHorizontal,
                                    end = AppSpacing.RowPaddingHorizontal,
                                    bottom = AppSpacing.ItemGap,
                                )
                                .onFocusChanged { isFocused = it.isFocused },
                            singleLine = true,
                            isError = textState.isBlank(),
                            visualTransformation = if (isFocused) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Done,
                                keyboardType = KeyboardType.Password,
                                showKeyboardOnFocus = true,
                            ),
                            trailingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        )
                        if (textState.trim().isEmpty()) {
                            WarningCard(
                                modifier = Modifier.padding(horizontal = AppSpacing.RowPaddingHorizontal),
                                message = stringResource(R.string.recording_shizuku_auth_key_missing),
                            )
                        }
                        ToggleListItem(
                            label = stringResource(R.string.settings_shizuku_start_on_record),
                            checked = shizukuStartOnRecord,
                            onCheckedChange = { actions.setShizukuStartOnRecordEnabled(it) },
                            description = stringResource(R.string.settings_shizuku_start_on_record_desc),
                        )
                        ToggleListItem(
                            label = stringResource(R.string.settings_shizuku_keep_alive),
                            checked = shizukuKeepAlive,
                            onCheckedChange = { actions.setShizukuKeepAliveEnabled(it) },
                            description = stringResource(R.string.settings_shizuku_keep_alive_desc),
                        )
                    }
                }
            }
        }
    }
}

/** Diagnostic logging export and simulated call-state debug triggers. */
@Composable
internal fun DebugSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    onExportLogs: () -> Unit,
) {
    val isDebugEnabled = remember(updateTrigger) { preferences.isDebugEnabled() }
    val debugCallerNumber = remember(updateTrigger) { preferences.getDebugCallerNumber() }
    val isLoggingEnabled = remember(updateTrigger) { preferences.isLoggingEnabled() }
    val context = LocalContext.current

    Column {
        SectionHeader(title = stringResource(R.string.settings_section_debug))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = 2) {
                ToggleListItem(
                    label = stringResource(R.string.settings_debug_logging_enabled),
                    checked = isLoggingEnabled,
                    onCheckedChange = { actions.setLoggingEnabled(it) },
                    description = if (!isLoggingEnabled) stringResource(R.string.settings_debug_logging_enabled_description) else null,
                )
                AnimatedVisibility(
                    visible = isLoggingEnabled,
                    enter = fadeIn(tween(350)) + expandVertically(tween(350, easing = LinearOutSlowInEasing)),
                    exit = fadeOut(tween(250)) + shrinkVertically(tween(250, easing = LinearOutSlowInEasing)),
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = AppSpacing.ItemGap,
                                end = AppSpacing.ItemGap,
                                bottom = AppSpacing.ItemGap,
                            ),
                    ) {
                        Column(modifier = Modifier.padding(AppSpacing.CardPadding)) {
                            Text(
                                text = stringResource(R.string.settings_debug_logging_title),
                                style = MaterialTheme.typography.titleMediumEmphasized,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.InlineGap))
                            Text(
                                text = stringResource(R.string.settings_debug_logging_steps),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(modifier = Modifier.height(AppSpacing.ItemGap))
                            Text(
                                text = stringResource(R.string.settings_debug_logging_step_warning),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                            if (isDebugEnabled) {
                                Spacer(modifier = Modifier.height(AppSpacing.LabelToValue))
                                Text(
                                    text = stringResource(R.string.settings_debug_logging_step_warning_no_redaction),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Spacer(modifier = Modifier.height(AppSpacing.ItemGap))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                            ) {
                                Button(onClick = onExportLogs, modifier = Modifier.weight(1f), shape = CircleShape) {
                                    Text(stringResource(R.string.settings_debug_logging_generate_report))
                                }
                                OutlinedButton(
                                    onClick = { context.openGithubReportIssue() },
                                    modifier = Modifier.weight(1f),
                                    shape = CircleShape,
                                ) {
                                    Text(stringResource(R.string.settings_debug_logging_report_on_github))
                                }
                            }
                        }
                    }
                }
            }
            ConnectedGroupItem(index = 1, count = 2) {
                ToggleListItem(
                    label = stringResource(R.string.settings_debug_mode),
                    checked = isDebugEnabled,
                    onCheckedChange = { actions.setDebugEnabled(it) },
                    description = stringResource(R.string.settings_debug_mode_description),
                )
                AnimatedVisibility(
                    visible = isDebugEnabled,
                    enter = fadeIn(tween(350)) + expandVertically(tween(350, easing = LinearOutSlowInEasing)),
                    exit = fadeOut(tween(250)) + shrinkVertically(tween(250, easing = LinearOutSlowInEasing)),
                ) {
                    Column(
                        modifier = Modifier.padding(AppSpacing.CardPadding),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
                    ) {
                        var textState by remember(debugCallerNumber) { mutableStateOf(debugCallerNumber) }
                        val allowedChars = "^[0-9+-]*$".toRegex()
                        LaunchedEffect(textState) {
                            delay(100.milliseconds)
                            if (textState != debugCallerNumber) actions.setDebugCallerNumber(textState)
                        }
                        OutlinedTextField(
                            value = textState,
                            onValueChange = { if (it.matches(allowedChars)) textState = it },
                            label = { Text(stringResource(R.string.settings_debug_caller_number)) },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                imeAction = ImeAction.Done,
                                keyboardType = KeyboardType.Phone,
                                showKeyboardOnFocus = true,
                            ),
                        )
                        DebugActionGrid(actions)
                    }
                }
            }
        }
    }
}

@Composable
private fun DebugActionGrid(actions: SettingsActions) {
    val items = listOf(
        DebugAction.RINGING to stringResource(R.string.settings_debug_action_ringing),
        DebugAction.OFFHOOK to stringResource(R.string.settings_debug_action_offhook),
        DebugAction.IDLE to stringResource(R.string.settings_debug_action_idle),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items.forEach { (action, label) ->
            FilledTonalButton(
                onClick = { actions.triggerDebugAction(action) },
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = AppSpacing.LabelToValue),
            ) { Text(label, style = MaterialTheme.typography.labelSmallEmphasized) }
        }
    }
}

/** Borderless tonal error callout used for high-risk warnings inside settings cards. */
@Composable
fun WarningCard(
    message: String,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
    ) {
        Row(
            modifier = Modifier
                .padding(
                    horizontal = AppSpacing.RowPaddingHorizontal,
                    vertical = AppSpacing.ItemGap,
                )
                .fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = Icons.Rounded.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
            Spacer(modifier = Modifier.width(AppSpacing.ItemGap))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
            ) {
                if (title != null) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Text(text = message, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
