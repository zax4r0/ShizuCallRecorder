/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.permissions

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.integrations.shizuku.ShizukuConnectionManager
import com.kitsumed.shizucallrecorder.onboarding.OnboardingStatus
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.system.openAppSettings
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme
import com.kitsumed.shizucallrecorder.ui.viewmodels.PermissionsViewModel
import kotlin.system.exitProcess

/**
 * Stateful wrapper that connects [PermissionsViewModel] to [PermissionsContent].
 *
 * Owns the Android activity-result launchers so [PermissionsViewModel] stays free of Compose
 * and Activity references. Long-pressing the screen opens a diagnostic debug dialog.
 */
@Composable
fun PermissionsScreen(
    status: OnboardingStatus.Status,
    onPermissionGranted: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PermissionsViewModel = viewModel(),
) {
    val activityContext = LocalContext.current
    var showDebugDialog by remember { mutableStateOf(false) }

    val isProcessingGrantingRequest by viewModel.isProcessingGrantingRequest.collectAsStateWithLifecycle()
    val errorMessage by viewModel.errorMessage.collectAsStateWithLifecycle()

    val permissionRequestLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        // Open App Info so the user can grant manually when permanently denied.
        if (!granted) {
            activityContext.openAppSettings()
        }
        onPermissionGranted()
    }
    val folderPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        if (uri != null) {
            // Persist read/write access across reboots.
            activityContext.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            AppPreferences(activityContext).setRecordingFolderUri(uri)
        }
        onPermissionGranted()
    }

    // Verify Shizuku's Shell process actually holds CAPTURE_AUDIO_OUTPUT once available.
    if (status.shizukuPermissionGranted &&
        ShizukuConnectionManager.hasPermission(activityContext) &&
        ShizukuConnectionManager.isAvailable()
    ) {
        val requiredPermissions = listOf(Manifest.permission.CAPTURE_AUDIO_OUTPUT)
        val missingPermissions = requiredPermissions.filter {
            !ShizukuConnectionManager.checkServerPermission(it)
        }
        if (missingPermissions.isNotEmpty()) {
            MissingShellPermissionsDialog(
                missingPermissions = missingPermissions,
                onClose = { exitProcess(0) },
            )
        }
    }

    if (errorMessage != null) {
        PermissionsErrorDialog(
            message = errorMessage.toString(),
            onDismiss = { viewModel.dissmissError() },
        )
    }

    if (showDebugDialog) {
        PermissionsDebugDialog(onDismiss = { showDebugDialog = false })
    }

    PermissionsContent(
        status = status,
        onGrantAccessButtonClick = {
            viewModel.onGrantAccess(
                status = status,
                onPermissionGranted = onPermissionGranted,
                requestRuntimePermission = { permission -> permissionRequestLauncher.launch(permission) },
                launchFolderPicker = { folderPickerLauncher.launch(null) },
            )
        },
        onCallDetectionModeChanged = { newMode ->
            viewModel.onCallDetectionModeChanged(newMode)
            onPermissionGranted()
        },
        isProcessingGrantingRequest = isProcessingGrantingRequest,
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(onLongPress = { showDebugDialog = true })
        },
    )
}

/**
 * Stateless permissions checklist layout using borderless tonal rows
 * and `AppSpacing` gutters capped at [AppSpacing.SinglePaneMaxWidth].
 */
@Composable
fun PermissionsContent(
    status: OnboardingStatus.Status,
    onGrantAccessButtonClick: () -> Unit,
    onCallDetectionModeChanged: (CallDetectionMode) -> Unit,
    isProcessingGrantingRequest: Boolean,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = AppSpacing.SinglePaneMaxWidth)
                    .fillMaxSize()
                    .padding(horizontal = AppSpacing.ScreenHorizontal),
            ) {
                Spacer(modifier = Modifier.height(AppSpacing.SectionGap))
                Text(
                    text = stringResource(R.string.permissions_title),
                    style = MaterialTheme.typography.headlineSmallEmphasized,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(AppSpacing.InlineGap))
                Text(
                    text = stringResource(R.string.permissions_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(AppSpacing.SectionGap))

                PermissionsChecklistBody(
                    status = status,
                    onCallDetectionModeChanged = onCallDetectionModeChanged,
                    modifier = Modifier.weight(1f),
                )

                Surface(color = MaterialTheme.colorScheme.background) {
                    Button(
                        onClick = onGrantAccessButtonClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = AppSpacing.ItemGap, bottom = AppSpacing.ScreenBottom)
                            .height(AppSpacing.PrimaryActionHeight),
                        enabled = !isProcessingGrantingRequest,
                        shape = CircleShape,
                    ) {
                        if (isProcessingGrantingRequest) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp,
                            )
                        } else {
                            Text(
                                text = when {
                                    status.isComplete() -> stringResource(R.string.general_continue)
                                    !status.shizukuRunning -> stringResource(R.string.permission_shizuku_open)
                                    else -> stringResource(R.string.permissions_grant_access)
                                },
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PermissionsScreenPreview() {
    ShizuCallRecorderTheme(darkTheme = false, dynamicColor = false) {
        PermissionsContent(
            status = OnboardingStatus.Status(
                disclaimerAccepted = true,
                notificationsGranted = false,
                contactsGranted = true,
                batteryExempted = false,
                storageSelected = false,
                shizukuRunning = false,
                shizukuPermissionGranted = false,
                callDetectionMode = CallDetectionMode.PhoneState,
                callDetectionModeGrantedPermissions = emptySet(),
            ),
            onGrantAccessButtonClick = {},
            onCallDetectionModeChanged = {},
            isProcessingGrantingRequest = false,
        )
    }
}
