/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 * Copyright (C) 2026-present kitsumed (Med)
 * This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 * The full license text is available in the LICENSE file at the root of this project.
 * This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.sponsor

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing

/** Action footer for [SponsorScreen] with staggered reveal and reduced-motion-safe pulse. */
@Composable
internal fun SponsorFooter(
    showFooter: Boolean,
    heartScale: Float,
    onSponsorClick: () -> Unit,
    onStarClick: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = AppSpacing.ItemGap, bottom = AppSpacing.ScreenBottom),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        StaggeredExpandAndSlideUp(
            index = 0,
            showTrigger = showFooter,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Button(
                onClick = onSponsorClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(AppSpacing.PrimaryActionHeight),
                shape = CircleShape,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = heartScale
                            scaleY = heartScale
                        },
                    tint = GithubPink,
                )
                Spacer(modifier = Modifier.width(AppSpacing.InlineGap))
                Text(
                    text = stringResource(R.string.sponsor_github_sponsor_button),
                    style = MaterialTheme.typography.labelLargeEmphasized,
                )
            }
        }

        StaggeredExpandAndSlideUp(
            index = 1,
            showTrigger = showFooter,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.InlineGap),
            ) {
                OutlinedButton(
                    onClick = onStarClick,
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = GithubGold,
                    )
                    Spacer(modifier = Modifier.width(AppSpacing.InlineGap))
                    Text(text = stringResource(R.string.sponsor_github_star_button))
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    shape = CircleShape,
                ) {
                    Text(text = stringResource(R.string.sponsor_maybe_later_button))
                }
            }
        }
    }
}

/** Lub-dub heartbeat scale animation that returns static `1f` when reduced motion is enabled. */
@Composable
internal fun rememberHeartScale(reducedMotion: Boolean): Float {
    if (reducedMotion) return 1f
    val infiniteTransition = rememberInfiniteTransition(label = "pulse")
    val scale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = keyframes {
                durationMillis = 3600
                1.0f at 0 using FastOutSlowInEasing
                1.4f at 150 using FastOutSlowInEasing
                1.0f at 300 using LinearEasing
                1.4f at 450 using FastOutSlowInEasing
                1.0f at 600 using LinearEasing
                1.0f at 3600
            },
            repeatMode = RepeatMode.Restart,
        ),
        label = "heartPulse",
    )
    return scale
}
