/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.settings

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.services.callDetection.CallDetectionMode
import com.kitsumed.shizucallrecorder.system.PersistentFolderPickerContract
import com.kitsumed.shizucallrecorder.system.takePersistableFolderPermission
import com.kitsumed.shizucallrecorder.ui.common.ContactSelectionDialog
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme
import com.kitsumed.shizucallrecorder.ui.viewmodels.ContactPickerState
import com.kitsumed.shizucallrecorder.ui.viewmodels.ContactPickerType
import com.kitsumed.shizucallrecorder.ui.viewmodels.ContactPickerViewModel
import com.kitsumed.shizucallrecorder.ui.viewmodels.DebugAction
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsActions
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsViewModel

/**
 * Stateful wrapper connecting [SettingsViewModel] and [ContactPickerViewModel] to
 * [SettingsContent]. Owns the SAF activity-result launchers.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val updateTrigger by viewModel.updateTrigger.collectAsStateWithLifecycle()

    val contactPickerViewModel: ContactPickerViewModel = viewModel()
    val contactPickerState by contactPickerViewModel.contactPickerState.collectAsStateWithLifecycle()

    // PersistentFolderPickerContract keeps folder access alive across reboots.
    val folderPickerLauncher = rememberLauncherForActivityResult(
        PersistentFolderPickerContract(),
    ) { uri ->
        if (uri != null) {
            context.takePersistableFolderPermission(uri)
            viewModel.preferences.setRecordingFolderUri(uri)
        }
        viewModel.refresh()
    }

    val exportLogLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.exportLogs(uri)
        }
    }

    SettingsContent(
        preferences = viewModel.preferences,
        updateTrigger = updateTrigger,
        actions = viewModel,
        contactPickerState = contactPickerState,
        onSelectFolder = { folderPickerLauncher.launch(null) },
        onOpenContactsIncoming = { contactPickerViewModel.openContactPicker(ContactPickerType.INCOMING) },
        onOpenContactsOutgoing = { contactPickerViewModel.openContactPicker(ContactPickerType.OUTGOING) },
        onConfirmContacts = { lookupIds ->
            contactPickerViewModel.confirmContactPicker(lookupIds)
            viewModel.refresh()
        },
        onDismissContacts = { contactPickerViewModel.dismissContactPicker() },
        onExportLogs = { exportLogLauncher.launch("shizucallrecorder_bug_report.log") },
        modifier = modifier,
    )
}

/**
 * Stateless visual shell for Settings.
 * Uses a pinned [TopAppBar], centered [AppSpacing.SinglePaneMaxWidth] column,
 * stable lazy-list keys, and `innerPadding.calculateBottomPadding() + 24.dp` clearance.
 */
@Composable
fun SettingsContent(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
    contactPickerState: ContactPickerState?,
    onSelectFolder: () -> Unit,
    onOpenContactsIncoming: () -> Unit,
    onOpenContactsOutgoing: () -> Unit,
    onConfirmContacts: (Set<String>) -> Unit,
    onDismissContacts: () -> Unit,
    onExportLogs: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val listState = rememberLazyListState()

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.general_settings),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentAlignment = Alignment.TopCenter,
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .widthIn(max = AppSpacing.SinglePaneMaxWidth)
                    .fillMaxSize(),
                contentPadding = PaddingValues(
                    start = AppSpacing.ScreenHorizontal,
                    end = AppSpacing.ScreenHorizontal,
                    top = innerPadding.calculateTopPadding() + AppSpacing.ScreenTop,
                    bottom = innerPadding.calculateBottomPadding() + AppSpacing.ScreenBottom,
                ),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.SectionGap),
            ) {
                item(key = "about", contentType = "section") {
                    AboutSection(versionString = actions.getAppVersion())
                }
                item(key = "recording", contentType = "section") {
                    RecordingSection(
                        preferences = preferences,
                        updateTrigger = updateTrigger,
                        actions = actions,
                        onSelectFolder = onSelectFolder,
                        onOpenContactsIncoming = onOpenContactsIncoming,
                        onOpenContactsOutgoing = onOpenContactsOutgoing,
                    )
                }
                item(key = "screen_recording", contentType = "section") {
                    ScreenRecordingSection(preferences, updateTrigger, actions)
                }
                item(key = "audio", contentType = "section") {
                    AudioSection(preferences, updateTrigger, actions)
                }
                item(key = "security", contentType = "section") {
                    SecuritySection(preferences, updateTrigger, actions)
                }
                item(key = "visual", contentType = "section") {
                    VisualSection(preferences, updateTrigger, actions)
                }
                item(key = "debug", contentType = "section") {
                    DebugSection(preferences, updateTrigger, actions, onExportLogs)
                }
            }
        }
    }

    contactPickerState?.let { picker ->
        ContactSelectionDialog(
            title = when (picker.type) {
                ContactPickerType.INCOMING -> stringResource(R.string.settings_select_contacts_incoming)
                ContactPickerType.OUTGOING -> stringResource(R.string.settings_select_contacts_outgoing)
            },
            contacts = picker.contacts,
            initialSelection = picker.selectedContactsLookupId,
            onConfirm = onConfirmContacts,
            onDismiss = onDismissContacts,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ShizuCallRecorderTheme(darkTheme = false, dynamicColor = false) {
        val mockContext = LocalContext.current
        SettingsContent(
            preferences = AppPreferences(mockContext),
            updateTrigger = 0,
            actions = previewSettingsActions,
            contactPickerState = null,
            onSelectFolder = {},
            onOpenContactsIncoming = {},
            onOpenContactsOutgoing = {},
            onConfirmContacts = {},
            onDismissContacts = {},
            onExportLogs = {},
        )
    }
}

private val previewSettingsActions = object : SettingsActions {
    override fun setAutoRecordIncoming(enabled: Boolean) {}
    override fun setAutoRecordOutgoing(enabled: Boolean) {}
    override fun setVibrationEnabled(enabled: Boolean) {}
    override fun setIgnoreAnonymousIncoming(enabled: Boolean) {}
    override fun setIgnoreCrossCountryIncoming(enabled: Boolean) {}
    override fun setIgnoreCrossCountryOutgoing(enabled: Boolean) {}
    override fun setIgnoreContactsModeIncoming(modeEnum: AppPreferences.IgnoreContactsMode) {}
    override fun setIgnoreContactsModeOutgoing(modeEnum: AppPreferences.IgnoreContactsMode) {}
    override fun setAudioSource(source: String) {}
    override fun setAudioCodec(codec: String) {}
    override fun setAudioBitRate(bitRate: Int) {}
    override fun setThemeMode(mode: AppPreferences.ThemeMode) {}
    override fun setDynamicColorEnabled(enabled: Boolean) {}
    override fun setShowToastsEnabled(enabled: Boolean) {}
    override fun setAppLanguage(languageCode: String) {}
    override fun setLoggingEnabled(enabled: Boolean) {}
    override fun setDebugEnabled(enabled: Boolean) {}
    override fun setDebugCallerNumber(number: String) {}
    override fun triggerDebugAction(action: DebugAction) {}
    override fun exportLogs(uri: Uri) {}
    override fun getAppVersion(): String = "Version 1.0.0 (Mock)"
    override fun setShizukuAutoManageEnabled(enabled: Boolean) {}
    override fun setShizukuStartOnRecordEnabled(enabled: Boolean) {}
    override fun setShizukuKeepAliveEnabled(enabled: Boolean) {}
    override fun setShizukuAuthKey(key: String) {}
    override fun setFileNameTemplate(template: String) {}
    override fun setCallDetectionMode(mode: CallDetectionMode) {}
    override fun setRecordThirdPartyCalls(enabled: Boolean) {}
    override fun setPostRecordingFileNotification(enabled: Boolean) {}
    override fun setOverlayEnabled(enabled: Boolean) {}
    override fun setPlaybackCaptureAllowed(enabled: Boolean) {}
    override fun setAudioChannelSplitEnabled(enabled: Boolean) {}
    override fun setScreenRecordingEnabled(enabled: Boolean) {}
    override fun setScreenRecordApps(apps: Set<String>) {}
}
