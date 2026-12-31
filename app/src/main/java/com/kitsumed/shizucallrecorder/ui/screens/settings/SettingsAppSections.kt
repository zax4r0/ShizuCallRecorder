/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.settings

import android.annotation.SuppressLint
import android.content.Intent
import android.provider.Settings
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.data.AppPreferences
import com.kitsumed.shizucallrecorder.system.openGithubWiki
import com.kitsumed.shizucallrecorder.system.permissions.PermissionChecks
import com.kitsumed.shizucallrecorder.ui.common.M3DropdownField
import com.kitsumed.shizucallrecorder.ui.common.OptionItem
import com.kitsumed.shizucallrecorder.ui.common.ToggleListItem
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroup
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroupItem
import com.kitsumed.shizucallrecorder.ui.components.SectionHeader
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.ShizuTheme
import com.kitsumed.shizucallrecorder.ui.viewmodels.SettingsActions
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/** App version, wiki, licenses, and sponsor links. */
@Composable
internal fun AboutSection(versionString: String) {
    val context = LocalContext.current
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showSponsorScreen by remember { mutableStateOf(false) }

    Column {
        SectionHeader(title = stringResource(R.string.settings_section_about))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = 2) {
                Text(
                    text = versionString,
                    style = ShizuTheme.text.mono,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(
                        horizontal = AppSpacing.RowPaddingHorizontal,
                        vertical = AppSpacing.RowPaddingVertical,
                    ),
                )
            }
            ConnectedGroupItem(index = 1, count = 2) {
                Column(
                    modifier = Modifier.padding(AppSpacing.CardPadding),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap)) {
                        OutlinedButton(
                            onClick = { context.openGithubWiki() },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                        ) { Text(stringResource(R.string.settings_open_github_Wiki)) }
                        OutlinedButton(
                            onClick = { showLicensesDialog = true },
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                        ) { Text(stringResource(R.string.settings_view_licenses)) }
                    }
                    Button(
                        onClick = { showSponsorScreen = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = CircleShape,
                    ) { Text(stringResource(R.string.sponsor_title)) }
                }
            }
        }
    }

    if (showSponsorScreen) {
        SettingsSponsorDialog(onDismiss = { showSponsorScreen = false })
    }
    if (showLicensesDialog) {
        SettingsLicensesDialog(onDismiss = { showLicensesDialog = false })
    }
}

/** Language, theme mode, dynamic color, toasts, and floating overlay preferences. */
@Composable
internal fun VisualSection(
    preferences: AppPreferences,
    updateTrigger: Int,
    actions: SettingsActions,
) {
    val currentThemeMode = remember(updateTrigger) { preferences.getThemeMode() }
    val isDynamicColorEnabled = remember(updateTrigger) { preferences.isDynamicColorEnabled() }
    val isShowToastsEnabled = remember(updateTrigger) { preferences.isShowToastsEnabled() }
    val isOverlayEnabled = remember(updateTrigger) { preferences.isOverlayEnabled() }
    val context = LocalContext.current
    val resources = LocalResources.current

    val currentLanguage = remember {
        val locales = AppCompatDelegate.getApplicationLocales()
        if (locales.isEmpty) "" else locales[0]?.toLanguageTag() ?: ""
    }
    val languageOptions = remember(context) { loadLanguageOptions(context, resources) }

    Column {
        SectionHeader(title = stringResource(R.string.settings_section_visual))
        ConnectedGroup {
            ConnectedGroupItem(index = 0, count = 4) {
                M3DropdownField(
                    label = stringResource(R.string.settings_language),
                    selected = languageOptions.find { it.key == currentLanguage } ?: languageOptions.first(),
                    options = languageOptions,
                    onOptionSelected = { actions.setAppLanguage(it.key) },
                    modifier = Modifier.padding(
                        start = AppSpacing.RowPaddingHorizontal,
                        end = AppSpacing.RowPaddingHorizontal,
                        top = AppSpacing.RowPaddingVertical,
                        bottom = AppSpacing.InlineGap,
                    ),
                )
                val themeOptions = AppPreferences.ThemeMode.entries.map { mode ->
                    OptionItem(mode.key, stringResource(mode.displayNameResId))
                }
                val defaultTheme = AppPreferences.DefaultsValue.THEME_MODE.key
                M3DropdownField(
                    label = stringResource(R.string.settings_theme_mode),
                    selected = themeOptions.find { it.key == currentThemeMode.key }
                        ?: themeOptions.find { it.key == defaultTheme }
                        ?: themeOptions.first(),
                    options = themeOptions,
                    onOptionSelected = { actions.setThemeMode(AppPreferences.ThemeMode.fromKey(it.key)) },
                    modifier = Modifier.padding(
                        start = AppSpacing.RowPaddingHorizontal,
                        end = AppSpacing.RowPaddingHorizontal,
                        top = AppSpacing.InlineGap,
                        bottom = AppSpacing.RowPaddingVertical,
                    ),
                )
            }
            ConnectedGroupItem(index = 1, count = 4) {
                ToggleListItem(
                    label = stringResource(R.string.settings_dynamic_color),
                    checked = isDynamicColorEnabled,
                    onCheckedChange = { actions.setDynamicColorEnabled(it) },
                )
            }
            ConnectedGroupItem(index = 2, count = 4) {
                ToggleListItem(
                    label = stringResource(R.string.settings_show_toasts),
                    checked = isShowToastsEnabled,
                    onCheckedChange = { actions.setShowToastsEnabled(it) },
                )
            }
            ConnectedGroupItem(index = 3, count = 4) {
                ToggleListItem(
                    label = stringResource(R.string.settings_overlay_title),
                    description = stringResource(R.string.settings_overlay_subtitle),
                    checked = isOverlayEnabled,
                    onCheckedChange = { enabled ->
                        if (enabled && !PermissionChecks.hasOverlayPermission(context)) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    "package:${context.packageName}".toUri(),
                                ),
                            )
                        } else {
                            actions.setOverlayEnabled(enabled)
                        }
                    },
                )
            }
        }
    }
}

private fun loadLanguageOptions(
    context: android.content.Context,
    resources: android.content.res.Resources,
): List<OptionItem> {
    val options = mutableListOf(OptionItem("", resources.getString(R.string.settings_language_system)))
    // AGP generates _generated_res_locale_config dynamically at compile time.
    @SuppressLint("DiscouragedApi")
    val resId = resources.getIdentifier("_generated_res_locale_config", "xml", context.packageName)
    try {
        val parser = resources.getXml(resId)
        var eventType = parser.eventType
        while (eventType != XmlPullParser.END_DOCUMENT) {
            if (eventType == XmlPullParser.START_TAG && parser.name == "locale") {
                val localeName = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name")
                if (localeName != null) {
                    val locale = Locale.forLanguageTag(localeName)
                    val displayName = locale.getDisplayName(locale).replaceFirstChar {
                        if (it.isLowerCase()) it.titlecase(locale) else it.toString()
                    }
                    options.add(OptionItem(localeName, displayName))
                }
            }
            eventType = parser.next()
        }
    } catch (_: Exception) {
        options.add(OptionItem("en", "English (Provided as fallback)"))
    }
    return options.distinctBy { it.key }
}
