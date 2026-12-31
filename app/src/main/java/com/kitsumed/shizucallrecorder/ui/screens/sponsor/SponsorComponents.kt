/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 * Copyright (C) 2026-present kitsumed (Med)
 * This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 * The full license text is available in the LICENSE file at the root of this project.
 * This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.sponsor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.ui.components.IconWell
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.LocalReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

internal val GithubPink = Color(0xFFDB61A2)
internal val GithubGold = Color(0xFFE3B341)

/** Display data for one way to support the project. */
@Immutable
internal data class SupportOptionData(
    val icon: ImageVector,
    val title: String,
    val description: String,
    val iconTint: Color? = null,
)

/**
 * Borderless tonal row inside the Sponsor screen's `ConnectedGroup`.
 */
@Composable
internal fun SupportOption(
    data: SupportOptionData,
    shape: Shape,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = AppSpacing.RowPaddingHorizontal,
                    vertical = AppSpacing.RowPaddingVertical,
                ),
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconWell(
                icon = data.icon,
                active = true,
                activeContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                activeContentColor = data.iconTint ?: MaterialTheme.colorScheme.primary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.LabelToValue),
            ) {
                Text(
                    text = data.title,
                    style = MaterialTheme.typography.bodyLargeEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = data.description,
                    style = MaterialTheme.typography.bodySmall.copy(
                        lineBreak = LineBreak.Paragraph,
                        hyphens = Hyphens.Auto,
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Tonal bio card with a subtle periodic sheen animation (disabled under [LocalReducedMotion]).
 */
@Composable
internal fun BioCard(modifier: Modifier = Modifier) {
    val reducedMotion = LocalReducedMotion.current
    val shineProgress = remember { Animatable(0f) }
    val cardShape = MaterialTheme.shapes.large
    val flashColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.2f)

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        delay(800.milliseconds)
        while (true) {
            shineProgress.snapTo(0f)
            shineProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 1400, easing = LinearEasing),
            )
            delay(14.seconds)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {}
            .drawWithCache {
                onDrawWithContent {
                    drawContent()
                    if (!reducedMotion && shineProgress.value > 0f && shineProgress.value < 1f) {
                        val w = size.width
                        val h = size.height
                        val xStart = (w * 2 * shineProgress.value) - w
                        val yStart = (h * 2 * shineProgress.value) - h
                        val brush = Brush.linearGradient(
                            colors = listOf(Color.Transparent, flashColor, Color.Transparent),
                            start = Offset(xStart, yStart),
                            end = Offset(xStart + w, yStart + h),
                        )
                        drawOutline(
                            outline = cardShape.createOutline(size, layoutDirection, this),
                            brush = brush,
                        )
                    }
                }
            },
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(modifier = Modifier.padding(AppSpacing.CardPadding)) {
            Text(
                text = stringResource(R.string.sponsor_body_title),
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(AppSpacing.InlineGap))
            Text(
                text = stringResource(R.string.sponsor_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium.copy(
                    lineBreak = LineBreak.Paragraph,
                    hyphens = Hyphens.Auto,
                ),
            )
        }
    }
}

/** Staggered expand + slide-up reveal that snaps immediately under [LocalReducedMotion]. */
@Composable
internal fun StaggeredExpandAndSlideUp(
    index: Int,
    showTrigger: Boolean,
    modifier: Modifier = Modifier,
    delayPerItem: Duration = 140.milliseconds,
    content: @Composable () -> Unit,
) {
    val skipAnimation = LocalInspectionMode.current || LocalReducedMotion.current
    var isVisible by remember { mutableStateOf(skipAnimation) }

    LaunchedEffect(showTrigger, skipAnimation) {
        if (skipAnimation) {
            isVisible = true
        } else if (showTrigger && !isVisible) {
            delay(delayPerItem * index)
            isVisible = true
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = expandVertically(
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            expandFrom = Alignment.Top,
        ) + slideInVertically(
            animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
            initialOffsetY = { it },
        ) + fadeIn(animationSpec = tween(durationMillis = 400)),
        modifier = modifier,
    ) {
        content()
    }
}

/** Staggered scale + fade entrance that snaps immediately under [LocalReducedMotion]. */
@Composable
internal fun StaggeredFadePop(
    index: Int,
    delayPerItem: Duration = 80.milliseconds,
    content: @Composable () -> Unit,
) {
    val skipAnimation = LocalInspectionMode.current || LocalReducedMotion.current
    val alpha = remember { Animatable(if (skipAnimation) 1f else 0f) }
    val scale = remember { Animatable(if (skipAnimation) 1f else 0.85f) }
    val translateY = remember { Animatable(if (skipAnimation) 0f else 100f) }

    LaunchedEffect(skipAnimation) {
        if (skipAnimation) {
            alpha.snapTo(1f)
            scale.snapTo(1f)
            translateY.snapTo(0f)
            return@LaunchedEffect
        }
        delay(delayPerItem * index)
        launch { alpha.animateTo(1f, spring(stiffness = Spring.StiffnessLow)) }
        launch {
            scale.animateTo(
                1f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
            )
        }
        launch {
            translateY.animateTo(
                0f,
                spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
            )
        }
    }

    Box(
        modifier = Modifier.graphicsLayer {
            this.alpha = alpha.value
            this.scaleX = scale.value
            this.scaleY = scale.value
            this.translationY = translateY.value
        },
    ) {
        content()
    }
}
