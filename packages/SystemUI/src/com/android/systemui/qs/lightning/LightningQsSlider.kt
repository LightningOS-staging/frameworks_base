/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.os.UserHandle
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.material3.Text
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.server.display.feature.flags.Flags
import com.android.systemui.brightness.domain.model.GammaBrightness
import com.android.systemui.brightness.ui.viewmodel.BrightnessSliderViewModel
import com.android.systemui.brightness.ui.viewmodel.Drag
import com.android.systemui.haptics.slider.SeekableSliderTrackerConfig
import com.android.systemui.haptics.slider.SliderHapticFeedbackConfig
import com.android.systemui.haptics.slider.compose.ui.SliderHapticsViewModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.lightning.material.lightningMaterial
import com.android.systemui.lightning.material.lightningMaterialRim
import com.android.systemui.lightning.material.rememberLightningMaterial
import com.android.systemui.res.R
import com.android.systemui.util.policy.PolicyRestriction
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.SliderState
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun LightningSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (Float) -> Unit,
    icon: Painter?,
    label: String,
    hapticsViewModelFactory: SliderHapticsViewModel.Factory?,
    modifier: Modifier = Modifier,
    vertical: Boolean = true,
    enabled: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    iconTint: Color? = null,
    corner: Dp? = null,
    caption: String? = null,
) {
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val interactionSource = remember { MutableInteractionSource() }
    val haptics =
        hapticsViewModelFactory?.let { factory ->
            rememberViewModel("LightningSliderHaptics") {
                factory.create(
                    interactionSource,
                    valueRange,
                    if (vertical) Orientation.Vertical else Orientation.Horizontal,
                    SliderHapticFeedbackConfig(maxVelocityToScale = 1f),
                    SeekableSliderTrackerConfig(),
                )
            }
        }
    val pressHaptics = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(value) { if (!dragging) pending = null }

    val start = valueRange.start
    val span = (valueRange.endInclusive - start).takeIf { it > 0f } ?: 1f
    val fraction = (((pending ?: value) - start) / span).coerceIn(0f, 1f)

    val shownFraction = if (caption == null) fraction else fraction.coerceAtLeast(.12f)

    val set by
        rememberUpdatedState { position: Offset, width: Int, height: Int ->
            val raw =
                when {
                    vertical -> 1f - position.y / height
                    rtl -> 1f - position.x / width
                    else -> position.x / width
                }
            val next = start + raw.coerceIn(0f, 1f) * span
            pending = next
            haptics?.onValueChange(next)
            onValueChange(next)
        }
    val finish by
        rememberUpdatedState {
            haptics?.onValueChangeEnded()
            onValueChangeFinished(pending ?: value)
        }
    val longPress by rememberUpdatedState(onLongPress)

    val material = rememberLightningMaterial()
    val colors = MaterialTheme.colorScheme
    val track = LocalAndroidColorScheme.current.surfaceEffect1.lightningMaterial(material)
    val shape =
        RoundedCornerShape(
            corner ?: (dimensionResource(R.dimen.lightning_slider_track_corner) * 2)
        )
    val style = LocalLightningQs.current.style
    val outlineWidth = dimensionResource(R.dimen.lightning_ui_outline_width)
    val border = style?.border?.invoke(colors)

    Box(
        modifier =
            modifier
                .semantics(mergeDescendants = true) {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(pending ?: value, valueRange)
                    if (enabled) {
                        setProgress { target ->
                            val next = target.coerceIn(valueRange)
                            pending = next
                            onValueChange(next)
                            onValueChangeFinished(next)
                            true
                        }
                    }
                    if (onLongPress != null) {
                        onLongClick {
                            longPress?.invoke()
                            true
                        }
                    }
                }
                .clip(shape)
                .background(track)
                .then(
                    when {
                        outlineWidth > 0.dp ->
                            Modifier.border(outlineWidth, colors.onSurface, shape)
                        border != null -> Modifier.border(style.borderWidth, border, shape)
                        else -> Modifier
                    }
                )
                .lightningMaterialRim(material, shape)
                .pointerInput(enabled, vertical) {
                    detectTapGestures(
                        onLongPress =
                            if (longPress == null) {
                                null
                            } else {
                                {
                                    pressHaptics.performHapticFeedback(
                                        HapticFeedbackType.LongPress
                                    )
                                    longPress?.invoke()
                                }
                            },
                        onTap = { position ->
                            if (enabled) {
                                set(position, size.width, size.height)
                                finish()
                            }
                        },
                    )
                }
                .pointerInput(enabled, vertical) {
                    if (!enabled) return@pointerInput
                    var drag: DragInteraction.Start? = null
                    val onStart: (Offset) -> Unit = { position ->
                        dragging = true
                        drag =
                            DragInteraction.Start().also { interactionSource.tryEmit(it) }
                        set(position, size.width, size.height)
                    }
                    val onEnd: () -> Unit = {
                        dragging = false
                        drag?.let { interactionSource.tryEmit(DragInteraction.Stop(it)) }
                        finish()
                    }
                    if (vertical) {
                        detectVerticalDragGestures(
                            onDragStart = onStart,
                            onDragEnd = onEnd,
                            onDragCancel = onEnd,
                        ) { change, _ ->
                            change.consume()
                            set(change.position, size.width, size.height)
                        }
                    } else {
                        detectHorizontalDragGestures(
                            onDragStart = onStart,
                            onDragEnd = onEnd,
                            onDragCancel = onEnd,
                        ) { change, _ ->
                            change.consume()
                            set(change.position, size.width, size.height)
                        }
                    }
                }
    ) {
        Box(
            Modifier.align(if (vertical) Alignment.BottomCenter else Alignment.CenterStart)
                .then(
                    if (vertical) {
                        Modifier.fillMaxWidth().fillMaxHeight(shownFraction)
                    } else {
                        Modifier.fillMaxHeight().fillMaxWidth(shownFraction)
                    }
                )
                .background(colors.primary)
        )
        if (caption != null) {
            Text(
                text = caption,
                color = colors.onPrimary,
                fontSize = if (vertical) 11.sp else 12.sp,
                maxLines = 1,
                modifier =
                    Modifier.align(
                            if (vertical) Alignment.BottomCenter else Alignment.CenterStart
                        )
                        .padding(
                            start = if (vertical) 0.dp else 18.dp,
                            bottom = if (vertical) 12.dp else 0.dp,
                        )
                        .clearAndSetSemantics {},
            )
        } else if (icon != null) {
            Icon(
                painter = icon,
                contentDescription = null,
                tint =
                    iconTint
                        ?: if (fraction > if (vertical) .22f else .12f) colors.onPrimary
                    else colors.onSurface,
                modifier =
                    Modifier.align(
                            if (vertical) Alignment.BottomCenter else Alignment.CenterStart
                        )
                        .padding(14.dp)
                        .size(24.dp),
            )
        }
    }
}

@Composable
fun LightningBrightnessSlider(
    viewModel: BrightnessSliderViewModel,
    modifier: Modifier = Modifier,
    vertical: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    iconTint: Color? = null,
    corner: Dp? = null,
    caption: String? = null,
) {
    val gamma = viewModel.currentBrightness.value
    if (gamma == BrightnessSliderViewModel.initialValue.value) {
        Box(modifier)
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val restriction by
        viewModel.policyRestriction.collectAsStateWithLifecycle(
            initialValue = PolicyRestriction.NoRestriction
        )
    val overridden by viewModel.brightnessOverriddenByWindow.collectAsStateWithLifecycle()
    val unsupported = viewModel.connectedDisplayUnsupported
    val blocked = (overridden && !Flags.brightnessSliderConstraintBypass()) || unsupported
    val restricted = restriction as? PolicyRestriction.Restricted
    val hapticsEnabled =
        remember {
            Settings.System.getIntForUser(
                context.contentResolver,
                Settings.System.QS_BRIGHTNESS_SLIDER_HAPTIC,
                1,
                UserHandle.USER_CURRENT,
            ) != 0
        }
    val range =
        viewModel.minBrightness.value.toFloat()..viewModel.maxBrightness.value.toFloat()
    val percent =
        (gamma - range.start) * 100f / (range.endInclusive - range.start).coerceAtLeast(1f)

    LightningSlider(
        value = gamma.toFloat(),
        valueRange = range,
        onValueChange = {
            if (restricted == null && !blocked) {
                scope.launch {
                    viewModel.onDrag(Drag.Dragging(GammaBrightness(it.roundToInt())))
                }
            }
        },
        onValueChangeFinished = {
            viewModel.emitBrightnessTouchForFalsing()
            when {
                restricted != null -> viewModel.showPolicyRestrictionDialog(restricted)
                blocked ->
                    viewModel.showToast(
                        context,
                        if (unsupported) {
                            com.android.internal.R.string
                                .brightness_unsupported_for_connected_display
                        } else {
                            com.android.internal.R.string.brightness_unable_adjust_msg
                        },
                    )
                else ->
                    scope.launch {
                        viewModel.onDrag(Drag.Stopped(GammaBrightness(it.roundToInt())))
                    }
            }
        },
        icon = painterResource(BrightnessSliderViewModel.getIconForPercentage(percent)),
        label = stringResource(R.string.accessibility_brightness),
        hapticsViewModelFactory = viewModel.hapticsViewModelFactory.takeIf { hapticsEnabled },
        modifier = modifier,
        vertical = vertical,
        onLongPress = onLongPress,
        iconTint = iconTint,
        corner = corner,
        caption = caption,
    )
}

@Composable
fun LightningVolumeSlider(
    viewModel: AudioStreamSliderViewModel,
    modifier: Modifier = Modifier,
    vertical: Boolean = true,
    onLongPress: (() -> Unit)? = null,
    iconTint: Color? = null,
    corner: Dp? = null,
    caption: String? = null,
) {
    val state by viewModel.slider.collectAsStateWithLifecycle()
    if (state == SliderState.Empty) {
        Box(modifier)
        return
    }
    LightningSlider(
        value = state.value,
        valueRange = state.valueRange,
        onValueChange = { viewModel.onValueChanged(state, it) },
        onValueChangeFinished = { viewModel.onValueChangeFinished() },
        icon = state.icon?.let { rememberDrawablePainter(it.drawable) },
        label = state.label,
        hapticsViewModelFactory = viewModel.getSliderHapticsViewModelFactory(),
        modifier = modifier,
        vertical = vertical,
        enabled = state.isEnabled,
        onLongPress = onLongPress,
        iconTint = iconTint,
        corner = corner,
        caption = caption,
    )
}
