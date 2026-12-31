/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.volume.dialog.lightning

import android.media.AudioManager
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.fastAny
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.Flags
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.lightning.material.lightningMaterialRim
import com.android.systemui.lightning.material.rememberLightningMaterial
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.ringer.shared.model.VolumeDialogRingerModel
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import com.android.systemui.volume.dialog.sliders.ui.viewmodel.VolumeDialogSliderStateModel
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

private val IslandColor = Color(0xFF0C0C12)
private val IslandTrack = Color(0xFF383846)
private val IslandTile = Color(0xFF24242F)
private val IslandButton = Color(0xFF2B2B37)
private val IslandAccent = Color(0xFFBFC1FF)
private val IslandFill = Color(0xFF4B4EA8)
private val IslandOnAccent = Color(0xFF1C1D86)

private val StreamOrder =
    listOf(
        AudioManager.STREAM_MUSIC,
        AudioManager.STREAM_VOICE_CALL,
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION,
        AudioManager.STREAM_ALARM,
    )

private const val STREAM_BLUETOOTH_SCO = 6

private val SlimStreams =
    listOf(AudioManager.STREAM_RING, AudioManager.STREAM_ALARM, AudioManager.STREAM_MUSIC)
private val SlimPanel = Color(0xE020263A)
private val SlimFill = Color(0xFFC9D6FF)

internal class Volumes(
    val binder: LightningVolumeBinder,
    val main: VolumeDialogSliderType,
    val all: List<VolumeDialogSliderType>,
    val ringer: VolumeDialogRingerModel?,
    val zen: Boolean,
)

internal class Level(
    val state: VolumeDialogSliderStateModel,
    val fraction: Float,
    val set: (Float) -> Unit,
    val start: () -> Unit,
    val finish: () -> Unit,
)

@Composable
fun LightningVolumePanel(
    binder: LightningVolumeBinder,
    style: Int,
    onLeft: Boolean,
    onBounds: (android.graphics.Rect) -> Unit,
) {
    val state by binder.stateInteractor.volumeDialogState.collectAsStateWithLifecycle(null)
    val sliders by binder.slidersInteractor.sliders.collectAsStateWithLifecycle(null)
    val ringer by binder.ringerInteractor.ringerModel.collectAsStateWithLifecycle(null)
    val model = state ?: return
    val shown = sliders ?: return

    val active = listOf(shown.slider) + shown.floatingSliders
    val single = ringer?.isSingleVolume == true
    val linked = remember { binder.isNotificationLinked }
    val sco = active.fastAny { it.audioStream == STREAM_BLUETOOTH_SCO }
    val fixed =
        if (single) {
            emptyList()
        } else {
            StreamOrder.filter {
                    model.streamModels.containsKey(it) &&
                        !(linked && it == AudioManager.STREAM_NOTIFICATION) &&
                        !(sco && it == AudioManager.STREAM_VOICE_CALL)
                }
                .map { VolumeDialogSliderType.Stream(it) }
        }
    val volumes =
        Volumes(
            binder = binder,
            main = active.find { it.audioStream == model.activeStream } ?: shown.slider,
            all = (fixed + active).distinctBy { it.audioStream },
            ringer = ringer?.takeIf { !it.isSingleVolume },
            zen = model.zenMode != Settings.Global.ZEN_MODE_OFF,
        )

    var expanded by remember { mutableStateOf(false) }
    val toggle = {
        expanded = !expanded
        binder.resetTimeout()
    }
    val side =
        if (onLeft) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight
    val alignment =
        when (style) {
            STYLE_COLUMNS,
            STYLE_ORBIT -> if (expanded) Alignment.Center else side
            STYLE_DOCK -> Alignment.BottomCenter
            STYLE_FROSTED -> Alignment.TopStart
            STYLE_SLIM ->
                if (onLeft) AbsoluteAlignment.TopLeft else AbsoluteAlignment.TopRight
            else -> Alignment.TopCenter
        }

    val scrim by
        animateColorAsState(
            if (style == STYLE_SLIM && expanded) Color.Black.copy(alpha = .45f)
            else Color.Transparent,
            tween(300, easing = CubicBezierEasing(.25f, .1f, .25f, 1f)),
        )

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(scrim)
            .padding(if (style == STYLE_FROSTED) 0.dp else 12.dp),
        contentAlignment = alignment,
    ) {
        val available = maxHeight
        val track =
            Modifier.onGloballyPositioned {
                    val rect = it.boundsInRoot()
                    onBounds(
                        android.graphics.Rect(
                            rect.left.toInt(),
                            rect.top.toInt(),
                            rect.right.toInt(),
                            rect.bottom.toInt(),
                        )
                    )
                }
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent(PointerEventPass.Initial)
                            binder.resetTimeout()
                        }
                    }
                }
        when (style) {
            STYLE_COLUMNS -> Columns(volumes, expanded, toggle, available, track)
            STYLE_RIBBON -> Ribbon(volumes, expanded, toggle, available, track)
            STYLE_ORBIT -> Orbit(volumes, expanded, toggle, available, onLeft, track)
            STYLE_ISLAND -> Island(volumes, expanded, toggle, available, track)
            STYLE_SLIM -> Slim(volumes, expanded, toggle, available, track)
            STYLE_FROSTED -> Frosted(volumes, expanded, toggle, onLeft, track)
            else -> Dock(volumes, expanded, toggle, available, track)
        }
    }
}

@Composable
private fun Slim(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    available: Dp,
    modifier: Modifier,
) {
    val streams =
        if (expanded) {
            (SlimStreams.mapNotNull { stream ->
                    volumes.all.find { it.audioStream == stream }
                } + volumes.main)
                .distinctBy { it.audioStream }
        } else {
            listOf(volumes.main)
        }
    val height = (available - 130.dp).coerceIn(90.dp, 145.dp)
    val top = (available - 270.dp).coerceIn(0.dp, 117.dp)
    val colors = MaterialTheme.colorScheme
    MaterialTheme(
        colorScheme =
            colors.copy(
                onSurface = Color.White,
                surfaceContainerHigh = Color.White.copy(alpha = .12f),
            )
    ) {
        Panel(
            RoundedCornerShape(if (expanded) 25.dp else 21.dp),
            Modifier.padding(top = top).then(modifier),
            SlimPanel,
        ) {
            Column(
                Modifier.padding(horizontal = if (expanded) 11.dp else 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(13.dp)) {
                    streams.forEach { type ->
                        key(type.audioStream) {
                            Column(
                                Modifier.width(41.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                val level = level(volumes, type)
                                if (level != null) {
                                    Bar(
                                        level,
                                        vertical = true,
                                        shape = RoundedCornerShape(16.5.dp),
                                        track = Color.White.copy(alpha = .12f),
                                        fill = SlimFill,
                                        modifier = Modifier.width(41.dp).height(height),
                                    ) {
                                        CompositionLocalProvider(
                                            LocalContentColor provides
                                                if (level.fraction > .2f) SlimPanel.copy(alpha = 1f)
                                                else Color.White
                                        ) {
                                            Icon(
                                                level.state.icon,
                                                Modifier.align(Alignment.BottomCenter)
                                                    .padding(bottom = 10.dp)
                                                    .size(19.dp),
                                            )
                                        }
                                    }
                                    if (expanded) Label(level.state.label)
                                }
                            }
                        }
                    }
                }
                MoreButton(expanded, toggle)
            }
        }
    }
}

@Composable
private fun Columns(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    available: Dp,
    modifier: Modifier,
) {
    if (expanded) {
        Sheet(RoundedCornerShape(36.dp), available, modifier.widthIn(max = 420.dp).fillMaxWidth()) {
            Header(expanded, toggle) { Title() }
            val height = (available - 230.dp).coerceIn(120.dp, 270.dp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                volumes.all.forEach { type ->
                    Column(
                        Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val level = level(volumes, type)
                        if (level != null) {
                            Bar(
                                level,
                                vertical = true,
                                modifier = Modifier.widthIn(max = 54.dp).fillMaxWidth().height(height),
                            ) {
                                StreamIcon(level, Modifier.align(Alignment.BottomCenter))
                            }
                            Label(level.state.label)
                        }
                    }
                }
            }
            Footer(volumes, settings = true)
        }
    } else {
        Panel(RoundedCornerShape(40.dp), modifier) {
            Column(
                Modifier.padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RingerButton(volumes)
                CaptionsButton(volumes)
                level(volumes, volumes.main)?.let { level ->
                    Bar(
                        level,
                        vertical = true,
                        modifier =
                            Modifier.width(56.dp)
                                .height((available - 190.dp).coerceIn(120.dp, 220.dp)),
                    ) {
                        StreamIcon(level, Modifier.align(Alignment.BottomCenter))
                    }
                }
                MoreButton(expanded, toggle)
            }
        }
    }
}

@Composable
private fun Ribbon(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    available: Dp,
    modifier: Modifier,
) {
    val width = modifier.widthIn(max = 480.dp).fillMaxWidth()
    if (expanded) {
        Sheet(RoundedCornerShape(34.dp), available, width) {
            Header(expanded, toggle) { OutputChip(volumes) { Title() } }
            LabeledBars(volumes, 46.dp, RoundedCornerShape(23.dp))
            Footer(volumes, settings = false)
        }
    } else {
        Panel(RoundedCornerShape(34.dp), width) {
            Row(
                Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                level(volumes, volumes.main)?.let { level ->
                    Bar(level, modifier = Modifier.weight(1f).height(46.dp)) {
                        StreamIcon(level, Modifier.align(Alignment.CenterStart))
                    }
                }
                CaptionsButton(volumes)
                MoreButton(expanded, toggle)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Orbit(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    available: Dp,
    onLeft: Boolean,
    modifier: Modifier,
) {
    var selected by remember { mutableIntStateOf(-1) }
    if (expanded) {
        val type = volumes.all.find { it.audioStream == selected } ?: volumes.main
        Sheet(RoundedCornerShape(44.dp), available, modifier.widthIn(max = 420.dp).fillMaxWidth()) {
            Header(expanded, toggle) { Title() }
            level(volumes, type)?.let { level ->
                Box(Modifier.size(260.dp).align(Alignment.CenterHorizontally)) {
                    Arc(level, radius = 108.dp, centerX = 130.dp, start = 135f, sweep = 270f)
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            (level.fraction * 100).roundToInt().toString(),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Label(level.state.label)
                    }
                }
            }
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                volumes.all.forEach { stream ->
                    level(volumes, stream)?.let { level ->
                        Chip(
                            label = level.state.label,
                            selected = stream.audioStream == type.audioStream,
                            onClick = { selected = stream.audioStream },
                        ) {
                            Icon(level.state.icon, Modifier.size(20.dp))
                        }
                    }
                }
            }
            Footer(volumes, settings = true)
        }
    } else {
        val shape =
            if (onLeft) {
                RoundedCornerShape(
                    topStart = 0.dp,
                    bottomStart = 0.dp,
                    topEnd = 150.dp,
                    bottomEnd = 150.dp,
                )
            } else {
                RoundedCornerShape(
                    topStart = 150.dp,
                    bottomStart = 150.dp,
                    topEnd = 0.dp,
                    bottomEnd = 0.dp,
                )
            }
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Panel(shape, modifier.size(150.dp, 300.dp)) {
                level(volumes, volumes.main)?.let { level ->
                    Arc(
                        level,
                        radius = 116.dp,
                        centerX = if (onLeft) (-2).dp else 152.dp,
                        start = if (onLeft) 60f else 120f,
                        sweep = if (onLeft) -120f else 120f,
                    )
                    Box(
                        Modifier.align(Alignment.Center)
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        CompositionLocalProvider(
                            LocalContentColor provides MaterialTheme.colorScheme.onPrimaryContainer
                        ) {
                            Icon(level.state.icon, Modifier.size(22.dp))
                        }
                    }
                }
                val edge =
                    if (onLeft) AbsoluteAlignment.BottomLeft else AbsoluteAlignment.BottomRight
                Box(Modifier.align(edge).padding(horizontal = 8.dp, vertical = 8.dp)) {
                    MoreButton(expanded, toggle)
                }
                Box(
                    Modifier.align(Alignment.Center)
                        .padding(
                            start = if (onLeft) 0.dp else 48.dp,
                            end = if (onLeft) 48.dp else 0.dp,
                            top = 96.dp,
                        )
                ) {
                    CaptionsButton(volumes)
                }
            }
        }
    }
}

@Composable
private fun Island(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    available: Dp,
    modifier: Modifier,
) {
    val colors =
        MaterialTheme.colorScheme.copy(
            primary = IslandAccent,
            onPrimary = IslandOnAccent,
            primaryContainer = IslandFill,
            onPrimaryContainer = Color.White,
            surface = IslandColor,
            onSurface = Color.White,
            onSurfaceVariant = Color.White,
            surfaceContainerHigh = IslandButton,
            surfaceContainerHighest = IslandTrack,
        )
    MaterialTheme(colorScheme = colors) {
        if (expanded) {
            Sheet(
                RoundedCornerShape(44.dp),
                available,
                modifier.widthIn(max = 460.dp).fillMaxWidth(),
                IslandColor,
            ) {
                Header(expanded, toggle) { Title() }
                volumes.all.firstOrNull()?.let { IslandTileRow(volumes, listOf(it)) }
                volumes.all.drop(1).chunked(2).forEach { IslandTileRow(volumes, it) }
                Footer(volumes, settings = true)
            }
        } else {
            Panel(
                RoundedCornerShape(30.dp),
                modifier.widthIn(max = 320.dp).fillMaxWidth().padding(horizontal = 24.dp),
                IslandColor,
            ) {
                Row(
                    Modifier.padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    level(volumes, volumes.main)?.let { level ->
                        Box(Modifier.padding(start = 8.dp)) {
                            CompositionLocalProvider(LocalContentColor provides IslandAccent) {
                                Icon(level.state.icon, Modifier.size(22.dp))
                            }
                        }
                        Bar(
                            level,
                            modifier = Modifier.weight(1f).height(44.dp),
                            thickness = 14.dp,
                            fill = IslandAccent,
                        )
                    }
                    CaptionsButton(volumes)
                    MoreButton(expanded, toggle)
                }
            }
        }
    }
}

@Composable
private fun IslandTileRow(volumes: Volumes, types: List<VolumeDialogSliderType>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        types.forEach { type ->
            level(volumes, type)?.let { level ->
                Bar(
                    level,
                    modifier = Modifier.weight(1f).height(92.dp),
                    shape = RoundedCornerShape(26.dp),
                    track = IslandTile,
                    fill = IslandFill,
                ) {
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        CompositionLocalProvider(LocalContentColor provides Color.White) {
                            Icon(level.state.icon, Modifier.size(22.dp))
                            Label(level.state.label)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Dock(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    available: Dp,
    modifier: Modifier,
) {
    val width = modifier.widthIn(max = 480.dp).fillMaxWidth()
    if (expanded) {
        Sheet(RoundedCornerShape(36.dp), available, width) {
            Header(expanded, toggle) { OutputChip(volumes) { Title() } }
            LabeledBars(volumes, 52.dp, RoundedCornerShape(18.dp))
            Footer(volumes, settings = false)
        }
    } else {
        Panel(RoundedCornerShape(36.dp), width) {
            Row(
                Modifier.padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RingerButton(volumes)
                level(volumes, volumes.main)?.let { level ->
                    Bar(
                        level,
                        modifier = Modifier.weight(1f).height(64.dp),
                        shape = RoundedCornerShape(26.dp),
                    ) {
                        StreamIcon(level, Modifier.align(Alignment.CenterStart))
                        Text(
                            (level.fraction * 100).roundToInt().toString(),
                            Modifier.align(Alignment.CenterEnd).padding(end = 18.dp),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                        )
                    }
                }
                CaptionsButton(volumes)
                MoreButton(expanded, toggle)
            }
        }
    }
}

@Composable
private fun LabeledBars(volumes: Volumes, height: Dp, shape: Shape) {
    volumes.all.forEach { type ->
        level(volumes, type)?.let { level ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label(level.state.label, Modifier.padding(start = 6.dp))
                Bar(level, modifier = Modifier.fillMaxWidth().height(height), shape = shape) {
                    StreamIcon(level, Modifier.align(Alignment.CenterStart))
                }
            }
        }
    }
}

@Composable
internal fun level(volumes: Volumes, type: VolumeDialogSliderType): Level? {
    val viewModel = remember(type) { volumes.binder.slider(type) }
    val collected by viewModel.state.collectAsStateWithLifecycle(null)
    val state = collected ?: return null
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(state)
    var last by remember(type) { mutableIntStateOf(state.value.roundToInt()) }
    val start = state.valueRange.start
    val span = (state.valueRange.endInclusive - start).takeIf { it > 0f } ?: 1f
    return Level(
        state = state,
        fraction = ((state.value - start) / span).coerceIn(0f, 1f),
        set = { fraction ->
            val range = current.valueRange
            val value =
                range.start + fraction.coerceIn(0f, 1f) * (range.endInclusive - range.start)
            if (value.roundToInt() != last) {
                last = value.roundToInt()
                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            viewModel.setStreamVolume(value, true)
        },
        start = { viewModel.onSliderDragStarted() },
        finish = {
            viewModel.onSliderDragFinished()
            viewModel.onSliderChangeFinished(current.value)
        },
    )
}

internal fun Modifier.levelSemantics(level: Level): Modifier =
    semantics(mergeDescendants = true) {
        val state = level.state
        contentDescription = state.label
        progressBarRangeInfo =
            ProgressBarRangeInfo(
                state.value,
                state.valueRange,
                (state.valueRange.endInclusive - state.valueRange.start).roundToInt()
                    .minus(1)
                    .coerceAtLeast(0),
            )
        if (state.isDisabled) {
            disabled()
        } else {
            setProgress { target ->
                val span = state.valueRange.endInclusive - state.valueRange.start
                if (span <= 0f) return@setProgress false
                level.set((target - state.valueRange.start) / span)
                level.finish()
                true
            }
        }
    }

@Composable
private fun Bar(
    level: Level,
    modifier: Modifier = Modifier,
    vertical: Boolean = false,
    shape: Shape = CircleShape,
    thickness: Dp? = null,
    track: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    fill: Color = MaterialTheme.colorScheme.primaryContainer,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val enabled = !level.state.isDisabled
    Box(modifier.levelSemantics(level).levelInput(level, vertical), contentAlignment = Alignment.Center) {
        val body =
            if (thickness == null) Modifier.fillMaxSize()
            else Modifier.fillMaxWidth().height(thickness)
        Box(body.clip(shape).background(track)) {
            val amount =
                if (vertical) {
                    Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .fillMaxHeight(level.fraction)
                } else {
                    Modifier.align(Alignment.CenterStart)
                        .fillMaxHeight()
                        .fillMaxWidth(level.fraction)
                }
            Box(amount.background(if (enabled) fill else fill.copy(alpha = .38f)))
        }
        content()
    }
}

@Composable
internal fun Modifier.levelInput(level: Level, vertical: Boolean): Modifier {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val current by rememberUpdatedState(level)
    val enabled = !level.state.isDisabled
    return pointerInput(enabled, vertical, rtl) {
            if (!enabled) return@pointerInput
            detectTapGestures { position ->
                current.set(fractionAt(position, size.toSize(), vertical, rtl))
                current.finish()
            }
        }
        .pointerInput(enabled, vertical, rtl) {
            if (!enabled) return@pointerInput
            val onStart: (Offset) -> Unit = {
                current.start()
                current.set(fractionAt(it, size.toSize(), vertical, rtl))
            }
            val onEnd = { current.finish() }
            if (vertical) {
                detectVerticalDragGestures(
                    onDragStart = onStart,
                    onDragEnd = onEnd,
                    onDragCancel = onEnd,
                ) { change, _ ->
                    change.consume()
                    current.set(fractionAt(change.position, size.toSize(), true, rtl))
                }
            } else {
                detectHorizontalDragGestures(
                    onDragStart = onStart,
                    onDragEnd = onEnd,
                    onDragCancel = onEnd,
                ) { change, _ ->
                    change.consume()
                    current.set(fractionAt(change.position, size.toSize(), false, rtl))
                }
            }
        }
}

private fun fractionAt(position: Offset, size: Size, vertical: Boolean, rtl: Boolean): Float =
    when {
        vertical -> 1f - position.y / size.height
        rtl -> 1f - position.x / size.width
        else -> position.x / size.width
    }

@Composable
private fun BoxScope.Arc(level: Level, radius: Dp, centerX: Dp, start: Float, sweep: Float) {
    val current by rememberUpdatedState(level)
    val enabled = !level.state.isDisabled
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val radiusPx = with(density) { radius.toPx() }
    val centerPx = with(density) { centerX.toPx() }
    val reach = with(density) { 40.dp.toPx() }
    val input =
        Modifier.pointerInput(enabled, start, sweep, centerPx) {
                if (!enabled) return@pointerInput
                detectTapGestures { position ->
                    val center = Offset(centerPx, size.height / 2f)
                    if (near(position, center, radiusPx, reach)) {
                        current.set(arcFraction(position, center, start, sweep))
                        current.finish()
                    }
                }
            }
            .pointerInput(enabled, start, sweep, centerPx) {
                if (!enabled) return@pointerInput
                var active = false
                val onEnd = {
                    if (active) current.finish()
                    active = false
                }
                detectDragGestures(
                    onDragStart = { position ->
                        val center = Offset(centerPx, size.height / 2f)
                        active = near(position, center, radiusPx, reach)
                        if (active) current.start()
                    },
                    onDragEnd = onEnd,
                    onDragCancel = onEnd,
                ) { change, _ ->
                    if (active) {
                        change.consume()
                        val center = Offset(centerPx, size.height / 2f)
                        current.set(arcFraction(change.position, center, start, sweep))
                    }
                }
            }
    Canvas(Modifier.matchParentSize().levelSemantics(level).then(input)) {
        val center = Offset(centerPx, size.height / 2f)
        val topLeft = center - Offset(radiusPx, radiusPx)
        val arcSize = Size(radiusPx * 2, radiusPx * 2)
        val stroke = Stroke(24.dp.toPx(), cap = StrokeCap.Round)
        drawArc(
            colors.surfaceContainerHighest,
            start,
            sweep,
            false,
            topLeft,
            arcSize,
            style = stroke,
        )
        val active = if (enabled) colors.primary else colors.primary.copy(alpha = .38f)
        drawArc(active, start, sweep * level.fraction, false, topLeft, arcSize, style = stroke)
        val angle = (start + sweep * level.fraction) * PI.toFloat() / 180f
        val thumb = center + Offset(cos(angle) * radiusPx, sin(angle) * radiusPx)
        drawCircle(colors.surface, 14.dp.toPx(), thumb)
        drawCircle(colors.onSurface, 14.dp.toPx(), thumb, style = Stroke(2.dp.toPx()))
    }
}

private fun near(position: Offset, center: Offset, radius: Float, reach: Float): Boolean {
    val distance = hypot(position.x - center.x, position.y - center.y)
    return distance > radius - reach && distance < radius + reach
}

private fun arcFraction(position: Offset, center: Offset, start: Float, sweep: Float): Float {
    var angle = atan2(position.y - center.y, position.x - center.x) * 180f / PI.toFloat()
    val middle = start + sweep / 2f
    while (angle < middle - 180f) angle += 360f
    while (angle > middle + 180f) angle -= 360f
    return ((angle - start) / sweep).coerceIn(0f, 1f)
}

@Composable
private fun Panel(
    shape: Shape,
    modifier: Modifier,
    color: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val material = rememberLightningMaterial()
    val context = LocalContext.current
    val base = color ?: MaterialTheme.colorScheme.surfaceContainer
    val background =
        if (color != null) base else Color(material.color(context, base.toArgb(), false))
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(
            modifier
                .animateContentSize()
                .clip(shape)
                .background(background)
                .lightningMaterialRim(material, shape),
            content = content,
        )
    }
}

@Composable
private fun Sheet(
    shape: Shape,
    available: Dp,
    modifier: Modifier,
    color: Color? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Panel(shape, modifier.heightIn(max = available), color) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
    }
}

@Composable
private fun Header(expanded: Boolean, toggle: () -> Unit, start: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        start()
        MoreButton(expanded, toggle)
    }
}

@Composable
private fun Title() {
    Text(
        stringResource(R.string.lightning_volume_title),
        Modifier.padding(start = 8.dp),
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Label(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun StreamIcon(level: Level, modifier: Modifier) {
    Box(
        modifier.padding(8.dp).size(32.dp).clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Icon(level.state.icon, Modifier.size(19.dp))
        }
    }
}

@Composable
private fun RoundButton(
    description: String,
    onClick: () -> Unit,
    checked: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(44.dp)
            .clip(CircleShape)
            .background(if (checked) colors.primary else colors.surfaceContainerHigh)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = description
                role = Role.Button
            },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides if (checked) colors.onPrimary else colors.onSurface,
            content = content,
        )
    }
}

@Composable
private fun MoreButton(expanded: Boolean, toggle: () -> Unit) {
    val description =
        stringResource(
            if (expanded) R.string.lightning_volume_collapse else R.string.lightning_volume_expand
        )
    RoundButton(description, toggle) {
        Icon(if (expanded) Icons.Filled.Close else Icons.Filled.MoreHoriz, null)
    }
}

private fun ringerIcon(mode: Int): Int =
    when (mode) {
        AudioManager.RINGER_MODE_SILENT -> R.drawable.ic_notifications_off
        AudioManager.RINGER_MODE_VIBRATE -> R.drawable.ic_mobile_vibrate
        else -> R.drawable.ic_notifications_active
    }

internal fun ringerLabel(mode: Int): Int =
    when (mode) {
        AudioManager.RINGER_MODE_SILENT -> R.string.volume_ringer_status_silent
        AudioManager.RINGER_MODE_VIBRATE -> R.string.volume_ringer_status_vibrate
        else -> R.string.volume_ringer_status_normal
    }

private val RingerOrder =
    listOf(
        AudioManager.RINGER_MODE_NORMAL,
        AudioManager.RINGER_MODE_VIBRATE,
        AudioManager.RINGER_MODE_SILENT,
    )

internal fun availableRingerModes(ringer: VolumeDialogRingerModel): List<Int> =
    RingerOrder.filter { mode -> ringer.availableModes.fastAny { it.value == mode } }

internal fun Volumes.setRinger(mode: Int) {
    val target = ringer?.availableModes?.find { it.value == mode } ?: return
    binder.ringerInteractor.setRingerMode(target)
    binder.onRingerChanged(mode)
}

@Composable
private fun RingerButton(volumes: Volumes) {
    val ringer = volumes.ringer ?: return
    val modes = availableRingerModes(ringer)
    val current = ringer.currentRingerMode.value
    if (modes.isEmpty()) return
    val description =
        stringResource(ringerLabel(current)) + ", " + stringResource(R.string.volume_ringer_change)
    RoundButton(
        description,
        { volumes.setRinger(modes[(modes.indexOf(current) + 1) % modes.size]) },
    ) {
        Icon(painterResource(ringerIcon(current)), null, Modifier.size(22.dp))
    }
}

@Composable
private fun CaptionsButton(volumes: Volumes) {
    if (!Flags.captionsToggleInVolumeDialogV1()) return
    val viewModel = volumes.binder.captionsViewModel
    val visible by viewModel.isVisible.collectAsStateWithLifecycle()
    val enabled by viewModel.isEnable.collectAsStateWithLifecycle()
    if (!visible) return
    RoundButton(
        stringResource(R.string.volume_odi_captions_content_description),
        {
            viewModel.onButtonClicked()
            volumes.binder.resetTimeout()
        },
        checked = enabled,
    ) {
        Icon(
            painterResource(
                if (enabled) R.drawable.ic_volume_odi_captions
                else R.drawable.ic_volume_odi_captions_disabled
            ),
            null,
            Modifier.size(22.dp),
        )
    }
}

@Composable
private fun OutputChip(volumes: Volumes, fallback: @Composable () -> Unit = {}) {
    val viewModel = volumes.binder.settingsViewModel
    val visible by viewModel.isVisible.collectAsStateWithLifecycle()
    if (!visible) {
        fallback()
        return
    }
    Chip(
        label = stringResource(R.string.accessibility_volume_settings),
        selected = false,
        onClick = { viewModel.onButtonClicked() },
    ) {
        Icon(painterResource(R.drawable.ic_tuner), null, Modifier.size(20.dp))
    }
}

@Composable
private fun AppVolumeButton(volumes: Volumes) {
    val viewModel = volumes.binder.appVolumeViewModel
    val visible by viewModel.isVisible.collectAsStateWithLifecycle()
    if (!visible) return
    RoundButton(
        stringResource(R.string.lightning_volume_apps),
        { viewModel.onButtonClicked() },
    ) {
        Icon(painterResource(R.drawable.ic_app_volume), null, Modifier.size(22.dp))
    }
}

@Composable
private fun Chip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (selected) colors.onPrimary else colors.onSurface
    Row(
        modifier
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainerHigh)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            icon()
            Text(
                label,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Footer(volumes: Volumes, settings: Boolean) {
    val ringer = volumes.ringer
    if (ringer != null) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            availableRingerModes(ringer).forEach { mode ->
                Chip(
                    label = stringResource(ringerLabel(mode)),
                    selected = ringer.currentRingerMode.value == mode,
                    onClick = { volumes.setRinger(mode) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(painterResource(ringerIcon(mode)), null, Modifier.size(20.dp))
                }
            }
        }
    }
    if (volumes.zen) {
        Text(
            stringResource(R.string.quick_settings_dnd_label),
            Modifier.fillMaxWidth(),
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (settings) OutputChip(volumes)
        CaptionsButton(volumes)
        AppVolumeButton(volumes)
    }
}
