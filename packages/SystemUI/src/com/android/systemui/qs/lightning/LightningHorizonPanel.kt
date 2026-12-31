/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.media.AudioManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.android.compose.animation.scene.ContentScope
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.DetailsViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.res.R

private const val COLLAPSED_ROWS = 3
private const val EXPANDED_ROWS = 4
private val SliderHeight = 42.dp
private val MediaHeight = 116.dp
private val ButtonSize = 52.dp

private fun corners(shape: Int): Pair<Dp, Dp> =
    when (shape) {
        1 -> 31.dp to 47.dp
        2 -> 25.dp to 34.dp
        3 -> 6.dp to 8.dp
        else -> 18.dp to 24.dp
    }

@Composable
fun ContentScope.LightningHorizonPanel(
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    modifier: Modifier = Modifier,
) {
    val qs = LocalLightningQs.current
    val tiles = containerViewModel.tileGridViewModel.tileViewModels
    val scope = rememberCoroutineScope()
    val volume =
        remember(containerViewModel) {
            containerViewModel.createStreamSlider(AudioManager.STREAM_MUSIC, scope)
        }
    val detail = LocalLightningDetail.current
    val (medium, large) = corners(qs.shape)
    val pill = min(medium, SliderHeight / 2)
    var expanded by remember { mutableStateOf(false) }
    val shown = listening()
    LaunchedEffect(shown) { if (!shown) expanded = false }
    TileListener(tiles, listening)

    val android = LocalAndroidColorScheme.current
    val colors = MaterialTheme.colorScheme

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        if (qs.musicCard) {
            LightningMediaCard(
                factory = containerViewModel.mediaViewModelFactory,
                square = false,
                modifier = Modifier.fillMaxWidth().height(MediaHeight).lightningOpening(0),
                previous = true,
                radius = large,
            )
        }
        MaterialTheme(
            colorScheme =
                colors.copy(primary = android.primaryFixed, onPrimary = android.onPrimaryFixed)
        ) {
            val slider = Modifier.fillMaxWidth().height(SliderHeight)
            if (containerViewModel.isBrightnessSliderVisible) {
                LightningBrightnessSlider(
                    containerViewModel.brightnessSliderViewModel,
                    slider.lightningOpening(1),
                    vertical = false,
                    onLongPress = detail?.let { { it.value = LightningDetail.Brightness } },
                    corner = pill,
                )
            }
            LightningVolumeSlider(
                volume,
                slider.lightningOpening(2),
                vertical = false,
                onLongPress = detail?.let { { it.value = LightningDetail.Volume } },
                corner = pill,
            )
        }
        if (tiles.isNotEmpty()) {
            Box(Modifier.lightningOpening(3)) {
                ButtonGrid(
                    tiles,
                    containerViewModel,
                    listening,
                    detailsViewModel,
                    maxRows = if (expanded) EXPANDED_ROWS else COLLAPSED_ROWS,
                    buttonSize = ButtonSize,
                    carded = false,
                )
            }
        }
        if (tiles.size > COLLAPSED_ROWS * 4) {
            TextButton(onClick = { expanded = !expanded }) {
                Text(
                    text =
                        stringResource(
                            if (expanded) R.string.lightning_qs_collapse
                            else R.string.lightning_qs_expand
                        ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Box(
            Modifier.size(width = 48.dp, height = 4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant)
        )
    }
}
