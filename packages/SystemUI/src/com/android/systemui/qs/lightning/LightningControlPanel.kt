/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.media.AudioManager
import android.os.Vibrator
import android.telephony.SubscriptionManager
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentScope
import com.android.settingslib.net.DataUsageController
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.DetailsViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.res.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Gap = 14.dp
private val PillHeight = 62.dp
private val TallHeight = 138.dp
private val SunTint = Color(0xFFF5AD00)
private val SpeakerTint = Color(0xFF0066FF)
private val MutedTint = Color(0xFFE0352B)
private val DataTint = Color(0xFF039B1F)

@Composable
fun ContentScope.LightningControlPanel(
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    modifier: Modifier = Modifier,
) {
    val tiles = containerViewModel.tileGridViewModel.tileViewModels
    val bySpec = tiles.associateBy { it.spec.spec }
    val groups = stackedTiles(tiles.map { it.spec.spec })
    val grid = (groups.grid + groups.quick + groups.bottom).mapNotNull { bySpec[it] }
    val scope = rememberCoroutineScope()
    val volume =
        remember(containerViewModel) {
            containerViewModel.createStreamSlider(AudioManager.STREAM_MUSIC, scope)
        }
    val detail = LocalLightningDetail.current
    TileListener(tiles, listening)

    Column(
        verticalArrangement = Arrangement.spacedBy(Gap),
        modifier = modifier.fillMaxWidth(),
    ) {
        Box(Modifier.lightningOpening(0)) {
            LargeRow(
                groups.pair.mapNotNull { bySpec[it] },
                containerViewModel,
                listening,
                detailsViewModel,
                spacing = Gap,
                tileModifier = Modifier.height(PillHeight),
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Gap),
            modifier = Modifier.fillMaxWidth().height(TallHeight).lightningOpening(1),
        ) {
            if (LocalLightningQs.current.musicCard) {
                LightningMediaCard(
                    factory = containerViewModel.mediaViewModelFactory,
                    square = true,
                    modifier = Modifier.weight(2f).height(TallHeight),
                )
            }
            if (containerViewModel.isBrightnessSliderVisible) {
                LightningBrightnessSlider(
                    containerViewModel.brightnessSliderViewModel,
                    Modifier.weight(1f).height(TallHeight),
                    onLongPress =
                        detail?.let { { it.value = LightningDetail.Brightness } },
                    iconTint = SunTint,
                )
            }
            LightningVolumeSlider(
                volume,
                Modifier.weight(1f).height(TallHeight),
                onLongPress = detail?.let { { it.value = LightningDetail.Volume } },
                iconTint = SpeakerTint,
            )
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Gap),
            modifier = Modifier.fillMaxWidth().height(PillHeight).lightningOpening(2),
        ) {
            RingerPill(Modifier.weight(1f))
            DataCard(listening, Modifier.weight(1f))
        }
        Box(Modifier.padding(top = Gap).lightningOpening(3)) {
            if (grid.isNotEmpty()) {
                ButtonGrid(
                    grid,
                    containerViewModel,
                    listening,
                    detailsViewModel,
                    maxRows = 3,
                    buttonSize = PillHeight,
                    carded = false,
                )
            }
        }
    }
}

@Composable
private fun RingerPill(modifier: Modifier) {
    val context = LocalContext.current
    val hasVibrator =
        remember { context.getSystemService(Vibrator::class.java)?.hasVibrator() == true }
    var ringer by rememberRingerMode()
    Row(
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            modifier
                .height(PillHeight)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        RingerButton(
            R.drawable.ic_volume_ringer,
            R.string.lightning_ringer_sound,
            ringer == AudioManager.RINGER_MODE_NORMAL,
            Color(0xFFC9871A),
        ) {
            ringer = AudioManager.RINGER_MODE_NORMAL
        }
        if (hasVibrator) {
            RingerButton(
                R.drawable.ic_volume_ringer_vibrate,
                R.string.lightning_ringer_vibrate,
                ringer == AudioManager.RINGER_MODE_VIBRATE,
                Color(0xFF6B4FC0),
            ) {
                ringer = AudioManager.RINGER_MODE_VIBRATE
            }
        }
        RingerButton(
            R.drawable.ic_volume_ringer_mute,
            R.string.lightning_ringer_silent,
            ringer == AudioManager.RINGER_MODE_SILENT,
            MutedTint,
        ) {
            ringer = AudioManager.RINGER_MODE_SILENT
        }
    }
}

@Composable
private fun RingerButton(
    icon: Int,
    label: Int,
    active: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(42.dp)
                .clip(CircleShape)
                .background(
                    if (active) MaterialTheme.colorScheme.primary else Color.Transparent
                )
                .semantics { selected = active }
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = stringResource(label),
            tint = if (active) tint else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

private data class MobileData(val enabled: Boolean, val used: Long)

@Composable
private fun DataCard(listening: () -> Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val controller = remember(context) { DataUsageController(context) }
    var data by remember { mutableStateOf<MobileData?>(null) }
    var toggles by remember { mutableStateOf(0) }
    val shown = listening()
    LaunchedEffect(shown, toggles) {
        data =
            withContext(Dispatchers.IO) {
                if (!controller.isMobileDataSupported) return@withContext null
                controller.setSubscriptionId(SubscriptionManager.getDefaultDataSubscriptionId())
                MobileData(
                    controller.isMobileDataEnabled,
                    controller.dailyDataUsageInfo?.usageLevel ?: 0L,
                )
            }
    }
    val current = data ?: return
    val scope = rememberCoroutineScope()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            modifier
                .height(PillHeight)
                .clip(RoundedCornerShape(21.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .semantics { selected = current.enabled }
                .clickable(
                    onClickLabel = stringResource(R.string.lightning_control_mobile_data),
                    role = Role.Switch,
                ) {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            controller.setMobileDataEnabled(!current.enabled)
                        }
                        toggles++
                    }
                }
                .padding(horizontal = 10.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (current.enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    ),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_lightning_control_data),
                contentDescription = stringResource(R.string.lightning_control_mobile_data),
                tint =
                    if (current.enabled) DataTint
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(23.dp),
            )
        }
        Text(
            text = Formatter.formatShortFileSize(context, current.used),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
