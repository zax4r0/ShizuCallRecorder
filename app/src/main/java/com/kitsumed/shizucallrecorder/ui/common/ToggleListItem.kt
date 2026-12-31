/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.kitsumed.shizucallrecorder.ui.components.IconWell
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme

/**
 * A switch row following my-designs/android.md § 8.2.
 * Uses `AppSpacing` (`16×14.dp` padding, `40.dp` icon well, `48.dp` minimum touch target)
 * and makes the entire row one accessible toggle target via [Role.Switch].
 *
 * @param label           Headline text for the row.
 * @param checked         Current on/off state of the switch.
 * @param onCheckedChange Called with the new boolean when the user toggles the row.
 * @param modifier        Optional [Modifier] forwarded to the root [Row].
 * @param description     Optional supporting copy shown below [label].
 * @param enabled         Whether the row and switch are interactive.
 * @param leadingIcon     Optional `Icons.Rounded.*` icon rendered inside a uniform [IconWell].
 */
@Composable
fun ToggleListItem(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
) {
    val contentAlpha = if (enabled) 1f else 0.38f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = AppSpacing.RowMinHeight)
            .semantics(mergeDescendants = true) {}
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(
                horizontal = AppSpacing.RowPaddingHorizontal,
                vertical = AppSpacing.RowPaddingVertical,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
    ) {
        if (leadingIcon != null) {
            IconWell(
                icon = leadingIcon,
                active = checked && enabled,
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
            )
            if (description != null) {
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = null, // Handled by the parent Row's toggleable modifier.
            enabled = enabled,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun PreviewToggleListItem() {
    ShizuCallRecorderTheme(darkTheme = false, dynamicColor = false) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            Column {
                ToggleListItem(
                    label = "Example Checked Toggle",
                    checked = true,
                    onCheckedChange = {},
                    description = "This is what a toggle list item looks like",
                )
                ToggleListItem(
                    label = "Example Unchecked Toggle",
                    checked = false,
                    onCheckedChange = {},
                    description = "This is what a toggle list item looks like",
                )
                ToggleListItem(
                    label = "Example Disabled Toggle",
                    checked = false,
                    enabled = false,
                    onCheckedChange = {},
                    description = "This is what a toggle list item looks like",
                )
            }
        }
    }
}
