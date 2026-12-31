/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.app.KeyguardManager
import android.app.UiModeManager
import android.graphics.drawable.AnimatedVectorDrawable
import android.hardware.display.ColorDisplayManager
import android.media.AudioManager
import android.os.Vibrator
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.systemui.lightning.material.lightningMaterial
import com.android.systemui.lightning.material.lightningMaterialRim
import com.android.systemui.lightning.material.rememberLightningMaterial
import com.android.systemui.media.remedia.ui.compose.Media
import com.android.systemui.media.remedia.ui.compose.MediaPresentationStyle
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayContentViewModel
import com.android.systemui.res.R

sealed interface LightningDetail {
    data object Brightness : LightningDetail

    data object Volume : LightningDetail

    data object Media : LightningDetail

    data class Tile(val spec: String) : LightningDetail
}

val LocalLightningDetail = staticCompositionLocalOf<MutableState<LightningDetail?>?> { null }

@Composable
fun LightningDetailHost(
    detail: MutableState<LightningDetail?>,
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    modifier: Modifier = Modifier,
) {
    val current = detail.value ?: return
    val close = { detail.value = null }
    BackHandler(onBack = close)

    val pop = remember(current) { Animatable(.8f) }
    LaunchedEffect(current) { pop.animateTo(1f, spring(dampingRatio = .6f, stiffness = 500f)) }

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .background(Color.Black.copy(alpha = .6f))
                .clickable(interactionSource = null, indication = null, onClick = close),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier =
                Modifier.padding(horizontal = 18.dp).graphicsLayer {
                    scaleX = pop.value
                    scaleY = pop.value
                    alpha = ((pop.value - .8f) * 5f).coerceIn(0f, 1f)
                },
        ) {
            when (current) {
                LightningDetail.Brightness ->
                    BrightnessDetail(containerViewModel, contentViewModel)
                LightningDetail.Volume -> VolumeDetail(contentViewModel)
                LightningDetail.Media -> MediaDetail(containerViewModel, contentViewModel)
                is LightningDetail.Tile -> LightningTileModes(current.spec, close)
            }
        }
    }
}

@Composable
private fun BrightnessDetail(
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
) {
    val context = LocalContext.current
    val brightness = containerViewModel.brightnessSliderViewModel
    LightningBrightnessSlider(brightness, Modifier.width(112.dp).height(300.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (
            context.resources.getBoolean(
                com.android.internal.R.bool.config_automatic_brightness_available
            )
        ) {
            DetailChip(
                icon = R.drawable.ic_qs_brightness_auto_on,
                label = stringResource(R.string.accessibility_adaptive_brightness),
                active = brightness.autoMode,
                onClick = { brightness.onIconClick() },
            )
        }
        val dark = LocalConfiguration.current.isNightModeActive
        val locked =
            remember {
                context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true
            }
        if (!locked) {
            DetailChip(
                icon = R.drawable.qs_light_dark_theme_icon_on,
                label = stringResource(R.string.quick_settings_ui_mode_night_label),
                active = dark,
                onClick = {
                    context
                        .getSystemService(UiModeManager::class.java)
                        ?.setNightModeActivated(!dark)
                },
            )
        }
        if (ColorDisplayManager.isNightDisplayAvailable(context)) {
            DetailChip(
                icon = R.drawable.qs_nightlight_icon_on,
                label = stringResource(R.string.quick_settings_night_display_label),
                active = contentViewModel.isNightLightActivated,
                onClick = { contentViewModel.toggleNightLight() },
            )
        }
    }
}

@Composable
private fun VolumeDetail(contentViewModel: QuickSettingsShadeOverlayContentViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sliders =
        remember(contentViewModel) {
            listOf(
                    AudioManager.STREAM_MUSIC,
                    AudioManager.STREAM_RING,
                    AudioManager.STREAM_NOTIFICATION,
                    AudioManager.STREAM_ALARM,
                )
                .map { contentViewModel.createStreamSlider(it, scope) }
        }
    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        sliders.forEach { LightningVolumeSlider(it, Modifier.width(64.dp).height(280.dp)) }
    }

    val audio = remember { context.getSystemService(AudioManager::class.java)!! }
    var ringer by remember { mutableIntStateOf(audio.ringerModeInternal) }
    val hasVibrator =
        remember { context.getSystemService(Vibrator::class.java)?.hasVibrator() == true }
    val select: (Int) -> Unit = {
        audio.ringerModeInternal = it
        ringer = it
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        DetailChip(
            icon = R.drawable.ic_volume_ringer,
            label = stringResource(R.string.lightning_ringer_sound),
            active = ringer == AudioManager.RINGER_MODE_NORMAL,
            onClick = { select(AudioManager.RINGER_MODE_NORMAL) },
        )
        if (hasVibrator) {
            DetailChip(
                icon = R.drawable.ic_volume_ringer_vibrate,
                label = stringResource(R.string.lightning_ringer_vibrate),
                active = ringer == AudioManager.RINGER_MODE_VIBRATE,
                onClick = { select(AudioManager.RINGER_MODE_VIBRATE) },
            )
        }
        DetailChip(
            icon = R.drawable.ic_volume_ringer_mute,
            label = stringResource(R.string.lightning_ringer_silent),
            active = ringer == AudioManager.RINGER_MODE_SILENT,
            onClick = { select(AudioManager.RINGER_MODE_SILENT) },
        )
    }
}

@Composable
private fun MediaDetail(
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
) {
    val scope = rememberCoroutineScope()
    val volume =
        remember(contentViewModel) {
            contentViewModel.createStreamSlider(AudioManager.STREAM_MUSIC, scope)
        }
    Column(
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.pointerInput(Unit) { detectTapGestures() },
    ) {
        Media(
            viewModelFactory = containerViewModel.mediaViewModelFactory,
            presentationStyle = MediaPresentationStyle.Default,
            behavior = QuickSettingsContainerViewModel.mediaUiBehavior,
            onDismissed = containerViewModel::onMediaSwipeToDismiss,
            location = Media.Location.QS,
        )
        LightningVolumeSlider(volume, Modifier.fillMaxWidth().height(50.dp), vertical = false)
    }
}

@Composable
private fun DetailChip(icon: Int, label: String, active: Boolean, onClick: () -> Unit) {
    val material = rememberLightningMaterial()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (active) 19.dp else 28.dp)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.width(76.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(56.dp)
                    .clip(shape)
                    .background(
                        if (active) colors.primary
                        else LocalAndroidColorScheme.current.surfaceEffect1
                            .lightningMaterial(material)
                    )
                    .lightningMaterialRim(material, shape)
                    .semantics { selected = active }
                    .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        ) {
            Icon(
                painter = lightningIconPainter(icon),
                contentDescription = label,
                tint = if (active) colors.onPrimary else colors.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
    }
}

@Composable
internal fun lightningIconPainter(icon: Int): Painter {
    val context = LocalContext.current
    val animated = remember(icon) { context.getDrawable(icon) is AnimatedVectorDrawable }
    return if (animated) {
        rememberAnimatedVectorPainter(AnimatedImageVector.animatedVectorResource(icon), atEnd = true)
    } else {
        painterResource(icon)
    }
}
