/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 * Copyright (C) 2026-present kitsumed (Med)
 * This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 * The full license text is available in the LICENSE file at the root of this project.
 * This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder.ui.screens.sponsor

import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.kitsumed.shizucallrecorder.R
import com.kitsumed.shizucallrecorder.system.openGithub
import com.kitsumed.shizucallrecorder.system.openGithubSponsor
import com.kitsumed.shizucallrecorder.ui.components.ConnectedGroup
import com.kitsumed.shizucallrecorder.ui.components.SectionHeader
import com.kitsumed.shizucallrecorder.ui.components.connectedItemShape
import com.kitsumed.shizucallrecorder.ui.theme.AppSpacing
import com.kitsumed.shizucallrecorder.ui.theme.LocalReducedMotion
import com.kitsumed.shizucallrecorder.ui.theme.ShizuCallRecorderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds

/**
 * A friendly, non-intrusive screen explaining ways to support the project and developer.
 * Uses borderless tonal [ConnectedGroup] cards and respects [LocalReducedMotion].
 */
@Composable
fun SponsorScreen(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scrollState = rememberScrollState()
    val reducedMotion = LocalReducedMotion.current
    var showFooter by remember { mutableStateOf(reducedMotion) }

    LaunchedEffect(scrollState) {
        snapshotFlow { scrollState.value > 60 }
            .collect { pastThreshold ->
                if (pastThreshold && !showFooter) showFooter = true
            }
    }

    // Fallback reveal when the content fits without scrolling.
    LaunchedEffect(Unit) {
        delay(4.5.seconds)
        showFooter = true
    }

    val daysUsed by produceState(initialValue = 0L, key1 = context) {
        value = withContext(Dispatchers.IO) {
            try {
                val info = context.packageManager.getPackageInfo(context.packageName, 0)
                val diffMs = System.currentTimeMillis() - info.firstInstallTime
                TimeUnit.MILLISECONDS.toDays(diffMs).coerceAtLeast(1)
            } catch (_: PackageManager.NameNotFoundException) {
                0L
            }
        }
    }

    val heartScale = rememberHeartScale(reducedMotion)
    val supportItems = listOf(
        SupportOptionData(
            icon = Icons.Rounded.Favorite,
            title = stringResource(R.string.sponsor_way_github_sponsor_title),
            description = stringResource(R.string.sponsor_way_github_sponsor_description),
            iconTint = GithubPink,
        ),
        SupportOptionData(
            icon = Icons.Rounded.Star,
            title = stringResource(R.string.sponsor_way_github_star_title),
            description = stringResource(R.string.sponsor_way_github_star_description),
            iconTint = GithubGold,
        ),
        SupportOptionData(
            icon = Icons.Rounded.Code,
            title = stringResource(R.string.sponsor_way_contribute_title),
            description = stringResource(R.string.sponsor_way_contribute_description),
        ),
        SupportOptionData(
            icon = Icons.Rounded.Share,
            title = stringResource(R.string.sponsor_way_share_title),
            description = stringResource(R.string.sponsor_way_share_description),
        ),
    )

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
                StaggeredFadePop(index = 0) {
                    Text(
                        text = stringResource(R.string.sponsor_title),
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(top = AppSpacing.SectionGap),
                    )
                }

                Spacer(modifier = Modifier.height(AppSpacing.ItemGap))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .graphicsLayer { alpha = 0.99f } // Offscreen layer required for DstIn fade.
                        .drawWithCache {
                            val fadePx = 40.dp.toPx()
                            val isScrolled = scrollState.value > 0
                            val topFade = Brush.verticalGradient(
                                0.0f to if (isScrolled) Color.Transparent else Color.Black,
                                1.0f to Color.Black,
                                startY = 0f,
                                endY = fadePx,
                            )
                            val bottomFade = Brush.verticalGradient(
                                0.0f to Color.Black,
                                1.0f to Color.Transparent,
                                startY = (size.height - fadePx).coerceAtLeast(0f),
                                endY = size.height,
                            )
                            onDrawWithContent {
                                drawContent()
                                drawRect(brush = topFade, blendMode = BlendMode.DstIn)
                                drawRect(brush = bottomFade, blendMode = BlendMode.DstIn)
                            }
                        }
                        .verticalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
                ) {
                    StaggeredFadePop(index = 1) { BioCard() }

                    StaggeredFadePop(index = 2) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.large,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {},
                        ) {
                            Row(
                                modifier = Modifier.padding(
                                    horizontal = AppSpacing.RowPaddingHorizontal,
                                    vertical = AppSpacing.RowPaddingVertical,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(AppSpacing.ItemGap),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text(
                                    text = stringResource(R.string.sponsor_days_used, daysUsed),
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.InlineGap))

                    StaggeredFadePop(index = 3) {
                        SectionHeader(title = stringResource(R.string.sponsor_way_to_help))
                    }

                    ConnectedGroup {
                        supportItems.forEachIndexed { index, item ->
                            StaggeredFadePop(index = index + 4) {
                                SupportOption(
                                    data = item,
                                    shape = connectedItemShape(index, supportItems.size),
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(AppSpacing.ScreenBottom))
                }

                SponsorFooter(
                    showFooter = showFooter,
                    heartScale = heartScale,
                    onSponsorClick = { context.openGithubSponsor() },
                    onStarClick = { context.openGithub() },
                    onDismiss = onDismiss,
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun SponsorScreenPreview() {
    ShizuCallRecorderTheme(darkTheme = true, dynamicColor = false) {
        SponsorScreen(onDismiss = {})
    }
}
