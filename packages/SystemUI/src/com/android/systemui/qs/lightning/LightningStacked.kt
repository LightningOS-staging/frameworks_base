/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.app.KeyguardManager
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.UserHandle
import android.os.Vibrator
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentScope
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.systemui.lightning.controls.LightningSwitch
import com.android.systemui.lightning.material.lightningMaterial
import com.android.systemui.lightning.material.lightningMaterialRim
import com.android.systemui.lightning.material.rememberLightningMaterial
import com.android.systemui.qs.panels.ui.compose.BounceableInfo
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.compose.infinitegrid.Tile
import com.android.systemui.qs.panels.ui.viewmodel.BounceableTileViewModel
import com.android.systemui.qs.panels.ui.viewmodel.DetailsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.res.R

private const val COLUMNS = 4
private const val GRID_ROWS = 3
private const val COLLAPSED_COUNT = 6

@Composable
fun ContentScope.LightningStackedPanel(
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    modifier: Modifier = Modifier,
) {
    val qs = LocalLightningQs.current
    if (qs.frost) {
        LightningBlockPanel(
            containerViewModel,
            listening,
            detailsViewModel,
            modifier,
        )
        return
    }
    if (qs.control) {
        LightningControlPanel(
            containerViewModel,
            listening,
            detailsViewModel,
            modifier,
        )
        return
    }
    if (qs.horizon) {
        LightningHorizonPanel(
            containerViewModel,
            listening,
            detailsViewModel,
            modifier,
        )
        return
    }
    val context = LocalContext.current
    val tiles = containerViewModel.tileGridViewModel.tileViewModels
    val bySpec = tiles.associateBy { it.spec.spec }
    val groups = stackedTiles(tiles.map { it.spec.spec })
    val blocks = StackedBlocks.decode(qs.blocks)
    val showMedia = qs.musicCard
    val shown = listening()
    val keyguard = remember(context) { context.getSystemService(KeyguardManager::class.java)!! }
    val locked = remember(shown) { keyguard.isKeyguardLocked }
    var arranging by remember { mutableStateOf(false) }
    LaunchedEffect(shown) { if (!shown) arranging = false }
    TileListener(tiles, listening)

    val roomBelow = lightningRoom()
    val orientation = LocalConfiguration.current.orientation
    var gridRows by remember(orientation, tiles.size) { mutableIntStateOf(GRID_ROWS) }

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier.fillMaxWidth().onGloballyPositioned {
                if (!arranging && gridRows > 1 && it.size.height > roomBelow(it)) gridRows--
            },
    ) {
        if (arranging) {
            ArrangeBlocks(blocks, onDone = { arranging = false })
            return@Column
        }
        val visible =
            blocks.order.filter {
                it !in blocks.hidden &&
                    when (it) {
                        StackedBlock.PAIR -> groups.pair.isNotEmpty()
                        StackedBlock.GRID -> groups.grid.isNotEmpty()
                        StackedBlock.SLIDERS -> true
                        StackedBlock.MEDIA -> showMedia
                        StackedBlock.QUICK -> groups.quick.isNotEmpty()
                        StackedBlock.BOTTOM -> groups.bottom.isNotEmpty()
                    }
            }
        visible.forEachIndexed { index, block ->
            key(block) {
                Box(Modifier.lightningOpening(index)) {
                    when (block) {
                        StackedBlock.PAIR,
                        StackedBlock.QUICK,
                        StackedBlock.BOTTOM -> {
                            val specs =
                                when (block) {
                                    StackedBlock.PAIR -> groups.pair
                                    StackedBlock.QUICK -> groups.quick
                                    else -> groups.bottom
                                }
                            LargeRow(
                                specs.mapNotNull { bySpec[it] },
                                containerViewModel,
                                listening,
                                detailsViewModel,
                            )
                        }
                        StackedBlock.GRID ->
                            ButtonGrid(
                                groups.grid.mapNotNull { bySpec[it] },
                                containerViewModel,
                                listening,
                                detailsViewModel,
                                gridRows,
                            )
                        StackedBlock.SLIDERS -> Sliders(containerViewModel)
                        StackedBlock.MEDIA ->
                            LightningMediaCard(
                                factory = containerViewModel.mediaViewModelFactory,
                                square = false,
                                modifier = Modifier.fillMaxWidth(),
                            )
                    }
                }
            }
        }
        if (!locked) {
            Row(
                horizontalArrangement = Arrangement.Center,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = { containerViewModel.editModeViewModel.startEditing() }) {
                    Text(stringResource(R.string.lightning_stacked_edit_buttons))
                }
                TextButton(onClick = { arranging = true }) {
                    Text(stringResource(R.string.lightning_stacked_arrange))
                }
            }
        }
    }
}

@Composable
fun ContentScope.LightningStackedCollapsed(
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    modifier: Modifier = Modifier,
) {
    val tiles = containerViewModel.tileGridViewModel.tileViewModels
    val bySpec = tiles.associateBy { it.spec.spec }
    val groups = stackedTiles(tiles.map { it.spec.spec })
    val first = (groups.pair + groups.grid).take(COLLAPSED_COUNT).mapNotNull { bySpec[it] }
    TileListener(first, listening)

    Column(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(Modifier.fillMaxWidth()) {
            first.forEach { tile ->
                key(tile.spec) {
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        StackedTile(
                            tile,
                            true,
                            containerViewModel,
                            listening,
                            null,
                            Modifier.size(48.dp),
                        )
                    }
                }
            }
        }
        if (containerViewModel.isBrightnessSliderVisible) {
            LightningBrightnessSlider(
                containerViewModel.brightnessSliderViewModel,
                Modifier.fillMaxWidth().height(48.dp),
                vertical = false,
            )
        }
    }
}

@Composable
internal fun ContentScope.StackedTile(
    tile: TileViewModel,
    iconOnly: Boolean,
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val bounceable = remember { BounceableTileViewModel() }
    Tile(
        tile = tile,
        iconOnly = iconOnly,
        squishiness = { 1f },
        coroutineScope = scope,
        bounceableInfo = BounceableInfo(bounceable, null, null, false),
        tileHapticsViewModelFactory = containerViewModel.tileHapticsViewModelFactory,
        modifier = modifier,
        isVisible = listening,
        detailsViewModel = detailsViewModel,
    )
}

@Composable
internal fun ContentScope.LargeRow(
    tiles: List<TileViewModel>,
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    spacing: Dp = 8.dp,
    tileModifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(spacing),
        modifier = Modifier.fillMaxWidth(),
    ) {
        tiles.forEach { tile ->
            key(tile.spec) {
                StackedTile(
                    tile,
                    false,
                    containerViewModel,
                    listening,
                    detailsViewModel,
                    Modifier.weight(1f).then(tileModifier),
                )
            }
        }
    }
}

@Composable
internal fun ContentScope.ButtonGrid(
    tiles: List<TileViewModel>,
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    maxRows: Int,
    buttonSize: Dp = 60.dp,
    carded: Boolean = true,
) {
    val labels = LocalLightningQs.current.labels
    val pages = tiles.chunked(COLUMNS * maxRows)
    val rows = (pages.first().size + COLUMNS - 1) / COLUMNS
    val rowHeight = if (labels) buttonSize + 30.dp else buttonSize
    val pager = rememberPagerState { pages.size }
    val grid: @Composable () -> Unit = {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            HorizontalPager(
                state = pager,
                userScrollEnabled = pages.size > 1,
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth().height(rowHeight * rows + 8.dp * (rows - 1)),
            ) { page ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    pages.getOrNull(page)?.chunked(COLUMNS)?.forEach { row ->
                        Row(Modifier.fillMaxWidth().height(rowHeight)) {
                            row.forEach { tile ->
                                key(tile.spec) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        StackedTile(
                                            tile,
                                            true,
                                            containerViewModel,
                                            listening,
                                            detailsViewModel,
                                            Modifier.size(buttonSize),
                                        )
                                        if (labels) TileLabel(tile)
                                    }
                                }
                            }
                            repeat(COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            if (pages.size > 1) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    repeat(pages.size) {
                        val alpha = if (it == pager.currentPage) 1f else .3f
                        Box(
                            Modifier.size(6.dp)
                                .background(
                                    MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
                                    CircleShape,
                                )
                        )
                    }
                }
            }
        }
    }
    if (carded) StackedCard { grid() } else grid()
}

@Composable
private fun TileLabel(tile: TileViewModel) {
    val state by produceState(tile.currentState, tile) { tile.state.collect { value = it } }
    Text(
        text = state.label?.toString().orEmpty(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = 2.dp, top = 4.dp, end = 2.dp).clearAndSetSemantics {},
    )
}

@Composable
private fun StackedCard(content: @Composable () -> Unit) {
    val material = rememberLightningMaterial()
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(
                MaterialTheme.colorScheme.onSurface.copy(alpha = .08f).lightningMaterial(material)
            )
            .lightningMaterialRim(material, shape)
            .padding(10.dp)
    ) {
        content()
    }
}

@Composable
private fun Sliders(containerViewModel: QuickSettingsContainerViewModel) {
    val scope = rememberCoroutineScope()
    val volume =
        remember(containerViewModel) {
            containerViewModel.createStreamSlider(AudioManager.STREAM_MUSIC, scope)
        }
    val detail = LocalLightningDetail.current
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (containerViewModel.isBrightnessSliderVisible) {
            val openBrightness: (() -> Unit)? =
                detail?.let { { it.value = LightningDetail.Brightness } }
            StackedCard {
                SliderRow(button = { DarkThemeButton() }) { slider ->
                    LightningBrightnessSlider(
                        containerViewModel.brightnessSliderViewModel,
                        slider,
                        vertical = false,
                        onLongPress = openBrightness,
                    )
                }
            }
        }
        val openVolume: (() -> Unit)? = detail?.let { { it.value = LightningDetail.Volume } }
        StackedCard {
            SliderRow(button = { SoundModeButton() }) { slider ->
                LightningVolumeSlider(volume, slider, vertical = false, onLongPress = openVolume)
            }
        }
    }
}

@Composable
private fun SliderRow(button: @Composable () -> Unit, slider: @Composable (Modifier) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        slider(Modifier.weight(1f).height(48.dp))
        button()
    }
}

@Composable
private fun DarkThemeButton() {
    val context = LocalContext.current
    val dark = LocalConfiguration.current.isNightModeActive
    RoundButton(
        icon = R.drawable.qs_light_dark_theme_icon_on,
        label = stringResource(R.string.quick_settings_ui_mode_night_label),
        active = dark,
    ) {
        setDarkTheme(context, !dark)
    }
}

internal fun setDarkTheme(context: Context, dark: Boolean) {
    val keyguard = context.getSystemService(KeyguardManager::class.java)
    if (keyguard?.isKeyguardLocked == false) {
        context.getSystemService(UiModeManager::class.java)?.setNightModeActivated(dark)
    }
}

internal fun nextRingerMode(context: Context, mode: Int): Int =
    when (mode) {
        AudioManager.RINGER_MODE_NORMAL ->
            if (context.getSystemService(Vibrator::class.java)?.hasVibrator() == true) {
                AudioManager.RINGER_MODE_VIBRATE
            } else {
                AudioManager.RINGER_MODE_SILENT
            }
        AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
        else -> AudioManager.RINGER_MODE_NORMAL
    }

@Composable
internal fun rememberRingerMode(): MutableState<Int> {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java)!! }
    val ringer = remember { mutableIntStateOf(audio.ringerModeInternal) }
    DisposableEffect(context) {
        val receiver =
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    ringer.intValue = audio.ringerModeInternal
                }
            }
        context.registerReceiver(
            receiver,
            IntentFilter(AudioManager.INTERNAL_RINGER_MODE_CHANGED_ACTION),
            Context.RECEIVER_NOT_EXPORTED,
        )
        onDispose { context.unregisterReceiver(receiver) }
    }
    return remember(ringer) {
        object : MutableState<Int> by ringer {
            override var value: Int
                get() = ringer.intValue
                set(mode) {
                    audio.ringerModeInternal = mode
                    ringer.intValue = mode
                }
        }
    }
}

@Composable
private fun SoundModeButton() {
    val context = LocalContext.current
    var ringer by rememberRingerMode()
    val (icon, label) =
        when (ringer) {
            AudioManager.RINGER_MODE_VIBRATE ->
                R.drawable.ic_volume_ringer_vibrate to R.string.lightning_ringer_vibrate
            AudioManager.RINGER_MODE_SILENT ->
                R.drawable.ic_volume_ringer_mute to R.string.lightning_ringer_silent
            else -> R.drawable.ic_volume_ringer to R.string.lightning_ringer_sound
        }
    RoundButton(
        icon = icon,
        label = stringResource(label),
        active = ringer == AudioManager.RINGER_MODE_NORMAL,
    ) {
        ringer = nextRingerMode(context, ringer)
    }
}

@Composable
private fun RoundButton(icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    val material = rememberLightningMaterial()
    val colors = MaterialTheme.colorScheme
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(48.dp)
                .clip(CircleShape)
                .background(
                    if (active) colors.primary
                    else LocalAndroidColorScheme.current.surfaceEffect1.lightningMaterial(material)
                )
                .lightningMaterialRim(material, CircleShape)
                .semantics { selected = active }
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Icon(
            painter = lightningIconPainter(icon),
            contentDescription = label,
            tint = if (active) colors.onPrimary else colors.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun ArrangeBlocks(blocks: StackedBlocks, onDone: () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val save: (StackedBlocks) -> Unit = {
        Settings.System.putStringForUser(
            resolver,
            KEY_BLOCKS,
            it.encode(),
            UserHandle.USER_CURRENT,
        )
    }
    blocks.order.forEachIndexed { index, block ->
        key(block) {
            val name =
                stringResource(
                    when (block) {
                        StackedBlock.PAIR -> R.string.lightning_stacked_pair
                        StackedBlock.GRID -> R.string.lightning_stacked_grid
                        StackedBlock.SLIDERS -> R.string.lightning_stacked_sliders
                        StackedBlock.MEDIA -> R.string.lightning_stacked_media
                        StackedBlock.QUICK -> R.string.lightning_stacked_quick
                        StackedBlock.BOTTOM -> R.string.lightning_stacked_bottom
                    }
                )
            StackedCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).padding(start = 6.dp),
                    )
                    MoveButton(
                        R.drawable.ic_arrow_up_24dp,
                        stringResource(R.string.lightning_stacked_move_up, name),
                        enabled = index > 0,
                    ) {
                        save(blocks.move(block, -1))
                    }
                    MoveButton(
                        R.drawable.ic_arrow_down_24dp,
                        stringResource(R.string.lightning_stacked_move_down, name),
                        enabled = index < blocks.order.lastIndex,
                    ) {
                        save(blocks.move(block, 1))
                    }
                    LightningSwitch(
                        checked = block !in blocks.hidden,
                        onCheckedChange = { save(blocks.show(block, it)) },
                        modifier = Modifier.semantics { contentDescription = name },
                    )
                }
            }
        }
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextButton(onClick = onDone) { Text(stringResource(R.string.lightning_stacked_done)) }
    }
}

@Composable
private fun MoveButton(icon: Int, label: String, enabled: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(painter = painterResource(icon), contentDescription = label)
    }
}
