/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaSessionManager
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.animation.graphics.ExperimentalAnimationGraphicsApi
import androidx.compose.animation.graphics.res.animatedVectorResource
import androidx.compose.animation.graphics.res.rememberAnimatedVectorPainter
import androidx.compose.animation.graphics.vector.AnimatedImageVector
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.Dependency
import com.android.systemui.common.shared.model.Icon as IconModel
import com.android.systemui.common.ui.compose.Icon
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.lightning.material.lightningMaterial
import com.android.systemui.lightning.material.lightningMaterialRim
import com.android.systemui.lightning.material.rememberLightningMaterial
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.media.remedia.ui.viewmodel.MediaCardViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaPlayPauseActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaSecondaryActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsShadeOverlayContentViewModel
import com.android.systemui.res.R

@Composable
fun LightningQsTop(
    qs: LightningQs,
    containerViewModel: QuickSettingsContainerViewModel,
    contentViewModel: QuickSettingsShadeOverlayContentViewModel,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val volume =
        remember(contentViewModel) {
            contentViewModel.createStreamSlider(AudioManager.STREAM_MUSIC, scope)
        }
    val brightness = containerViewModel.brightnessSliderViewModel
    val showBrightness = containerViewModel.isBrightnessSliderVisible
    val showMedia = qs.musicCard
    val deck = qs.top == LIGHTNING_TOP_DECK
    val detail = LocalLightningDetail.current
    val brightnessDetail: (() -> Unit)? =
        detail?.let { { it.value = LightningDetail.Brightness } }
    val volumeDetail: (() -> Unit)? = detail?.let { { it.value = LightningDetail.Volume } }
    val mediaDetail: (() -> Unit)? = detail?.let { { it.value = LightningDetail.Media } }

    if (deck) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = modifier.fillMaxWidth().height(148.dp).lightningOpening(0),
        ) {
            val slider =
                if (showMedia) Modifier.width(64.dp).fillMaxHeight()
                else Modifier.weight(1f).fillMaxHeight()
            if (showBrightness) {
                LightningBrightnessSlider(brightness, slider, onLongPress = brightnessDetail)
            }
            LightningVolumeSlider(volume, slider, onLongPress = volumeDetail)
            if (showMedia) {
                LightningMediaCard(
                    factory = containerViewModel.mediaViewModelFactory,
                    square = true,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    onOpen = mediaDetail,
                )
            }
        }
    } else {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = modifier.fillMaxWidth(),
        ) {
            val slider = Modifier.fillMaxWidth().height(50.dp)
            if (showBrightness) {
                LightningBrightnessSlider(
                    brightness,
                    Modifier.lightningOpening(0).then(slider),
                    vertical = false,
                    onLongPress = brightnessDetail,
                )
            }
            LightningVolumeSlider(
                volume,
                Modifier.lightningOpening(1).then(slider),
                vertical = false,
                onLongPress = volumeDetail,
            )
            if (showMedia) {
                LightningMediaCard(
                    factory = containerViewModel.mediaViewModelFactory,
                    square = false,
                    modifier = Modifier.lightningOpening(1).fillMaxWidth(),
                    onOpen = mediaDetail,
                )
            }
        }
    }
}

@Composable
fun LightningMediaCard(
    factory: MediaViewModel.Factory,
    square: Boolean,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    previous: Boolean = false,
    radius: Dp = 24.dp,
) {
    val context = LocalContext.current
    val viewModel =
        rememberViewModel("LightningMediaCard", key = context) {
            factory.create(
                context = context,
                carouselVisibility = MediaCarouselVisibility.WhenNotEmpty,
            )
        }
    val card = viewModel.cards.getOrNull(viewModel.currentIndex)
    if (card == null) {
        LightningIdleMediaCard(square, modifier, radius)
        return
    }
    val material = rememberLightningMaterial()
    val shape = RoundedCornerShape(radius)
    var expandableModifier =
        modifier
            .clip(shape)
            .background(LocalAndroidColorScheme.current.surfaceEffect1.lightningMaterial(material))
            .lightningMaterialRim(material, shape)
    if (onOpen != null) {
        expandableModifier =
            expandableModifier.clickable(onClickLabel = card.contentDescription, onClick = onOpen)
    }

    if (square) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = expandableModifier.padding(13.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MediaArt(card, Modifier.size(46.dp))
                MediaButton(card.outputSwitcherChipButton, Modifier.size(32.dp))
            }
            MediaLabels(card)
            Row(
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MediaButton(card.navigation.left, Modifier.size(34.dp))
                PlayPause(card.playPauseAction, Modifier.size(34.dp))
                MediaButton(card.navigation.right, Modifier.size(34.dp))
            }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = expandableModifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            MediaArt(card, Modifier.size(44.dp))
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) { MediaLabels(card) }
            if (previous) MediaButton(card.navigation.left, Modifier.size(40.dp))
            PlayPause(card.playPauseAction, Modifier.size(40.dp))
            MediaButton(card.navigation.right, Modifier.size(40.dp))
        }
    }
}

@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
internal fun rememberIdleMediaActions(): Pair<() -> Unit, () -> Unit> {
    val context = LocalContext.current
    val audio = remember(context) { context.getSystemService(AudioManager::class.java)!! }
    val sessions = remember(context) { context.getSystemService(MediaSessionManager::class.java)!! }
    val open = {
        val intent =
            context.packageManager.getLaunchIntentForPackage(
                sessions.mediaKeyEventSessionPackageName
            ) ?: Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
        Dependency.get(ActivityStarter::class.java).postStartActivityDismissingKeyguard(intent, 0)
    }
    val play = {
        if (sessions.mediaKeyEventSessionPackageName.isEmpty()) {
            open()
        } else {
            val now = SystemClock.uptimeMillis()
            for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
                audio.dispatchMediaKeyEvent(
                    KeyEvent(now, now, action, KeyEvent.KEYCODE_MEDIA_PLAY, 0)
                )
            }
        }
    }
    return open to play
}

@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
fun LightningIdleMediaCard(square: Boolean, modifier: Modifier = Modifier, radius: Dp = 24.dp) {
    val context = LocalContext.current
    val material = rememberLightningMaterial()
    val shape = RoundedCornerShape(radius)
    val (open, play) = rememberIdleMediaActions()
    val cardModifier =
        modifier
            .clip(shape)
            .background(LocalAndroidColorScheme.current.surfaceEffect1.lightningMaterial(material))
            .lightningMaterialRim(material, shape)
            .clickable(
                onClickLabel = stringResource(R.string.lightning_media_idle_open),
                onClick = open,
            )
    val art: @Composable () -> Unit = {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_music_note),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
    val labels: @Composable () -> Unit = {
        Column {
            Text(
                text = stringResource(R.string.lightning_media_idle_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(R.string.lightning_media_idle_open),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val button: @Composable () -> Unit = {
        IconButton(onClick = play, modifier = Modifier.size(40.dp)) {
            Icon(
                painter =
                    rememberAnimatedVectorPainter(
                        animatedImageVector =
                            AnimatedImageVector.animatedVectorResource(R.drawable.ic_media_play),
                        atEnd = false,
                    ),
                contentDescription = stringResource(R.string.lightning_media_idle_play),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    if (square) {
        Column(
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = cardModifier.padding(13.dp),
        ) {
            art()
            labels()
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { button() }
        }
    } else {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = cardModifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            art()
            Spacer(Modifier.width(12.dp))
            Box(Modifier.weight(1f)) { labels() }
            button()
        }
    }
}

@Composable
private fun MediaArt(card: MediaCardViewModel, modifier: Modifier) {
    val art = (card.background as? IconModel.Loaded)?.drawable
    val clipped =
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
    if (art != null) {
        Image(
            painter = rememberDrawablePainter(art),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = clipped,
        )
    } else {
        Box(clipped)
    }
}

@Composable
private fun MediaLabels(card: MediaCardViewModel) {
    Column {
        Text(
            text = card.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        card.subtitle?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun MediaButton(action: MediaSecondaryActionViewModel, modifier: Modifier) {
    if (action !is MediaSecondaryActionViewModel.Action) return
    IconButton(
        onClick = { action.onClick?.invoke() },
        enabled = action.onClick != null,
        modifier = modifier,
    ) {
        Icon(icon = action.icon, tint = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalAnimationGraphicsApi::class)
@Composable
private fun PlayPause(action: MediaPlayPauseActionViewModel?, modifier: Modifier) {
    val icon = action?.icon ?: return
    val painter =
        when (icon) {
            is IconModel.Resource ->
                rememberAnimatedVectorPainter(
                    animatedImageVector = AnimatedImageVector.animatedVectorResource(icon.resId),
                    atEnd = action.state == MediaSessionState.Playing,
                )
            is IconModel.Loaded -> rememberDrawablePainter(icon.drawable)
        }
    IconButton(
        onClick = { action.onClick?.invoke() },
        enabled = action.onClick != null,
        modifier = modifier,
    ) {
        Icon(
            painter = painter,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}
