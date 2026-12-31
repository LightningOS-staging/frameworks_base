/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.nowplaying

import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import android.widget.SeekBar
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.media.controls.shared.MediaSeekBarStyle
import com.android.systemui.media.controls.ui.composable.StyledMediaSeekBar
import com.android.systemui.media.controls.ui.view.WaveformSeekBar
import com.android.systemui.res.R
import kotlinx.coroutines.delay

private const val STYLE_KEY = "lightning_now_playing_style"
private const val STYLE_VINYL = 1
private const val STYLE_RING = 2
private val Grow = CubicBezierEasing(0.22f, 0.25f, 0f, 1f)
private val Base = Color(0xFF0B0D1A)

@Composable
internal fun NowPlayingPlayer(
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenApp: () -> Unit,
) {
    val state by NowPlayingOverlayState.state.collectAsState()
    val context = LocalContext.current
    var style by remember {
        mutableIntStateOf(
            Settings.Secure.getIntForUser(
                context.contentResolver,
                STYLE_KEY,
                0,
                UserHandle.USER_CURRENT,
            )
        )
    }
    var lyrics by remember { mutableStateOf(false) }
    val grow = remember { Animatable(0f) }
    val late = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(500, easing = Grow)) }
    LaunchedEffect(Unit) { late.animateTo(1f, tween(300, delayMillis = 200)) }
    var position by remember { mutableLongStateOf(state.position) }
    LaunchedEffect(state.position, state.positionUpdateTime, state.isPlaying) {
        while (true) {
            val drift =
                if (state.isPlaying && state.positionUpdateTime > 0) {
                    ((SystemClock.elapsedRealtime() - state.positionUpdateTime) *
                            state.playbackSpeed)
                        .toLong()
                } else {
                    0L
                }
            position = (state.position + drift).coerceIn(0L, maxOf(0L, state.duration))
            delay(250)
        }
    }
    val (first, second) = nowPlayingColors(state.albumArtColor).let { Color(it.first) to Color(it.second) }
    val fraction =
        if (state.duration > 0) position.toFloat() / state.duration else 0f

    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = grow.value.coerceIn(0f, 1f) }
            .background(Base)
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(first.copy(alpha = 0.67f), Color.Transparent),
                        Offset(size.width * 0.3f, size.height * 0.3f),
                        size.height * 0.45f,
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        listOf(second.copy(alpha = 0.67f), Color.Transparent),
                        Offset(size.width * 0.75f, size.height * 0.7f),
                        size.height * 0.45f,
                    )
                )
            }
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
    ) {
        val artSize = minOf(280.dp, maxWidth - 80.dp, maxHeight * 0.4f)
        Column(
            Modifier.fillMaxSize().statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundButton(false, onDismiss, stringResource(R.string.lightning_now_playing_close)) {
                    Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.size(26.dp), Color.White)
                }
                Text(
                    stringResource(R.string.lightning_now_playing_title),
                    Modifier.weight(1f).alpha(0.7f),
                    color = Color.White,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center,
                )
                RoundButton(
                    lyrics,
                    { lyrics = !lyrics },
                    stringResource(R.string.lightning_now_playing_lyrics),
                ) {
                    Icon(
                        Icons.Filled.MusicNote,
                        null,
                        Modifier.size(20.dp),
                        if (lyrics) Color(0xFF111111) else Color.White,
                    )
                }
            }
            Box(
                Modifier.padding(top = 12.dp).fillMaxWidth().height(artSize + 24.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (lyrics) {
                    Lyrics(state)
                } else {
                    Box(
                        Modifier.graphicsLayer {
                            val left = 1f - grow.value
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = -23.dp.toPx() * left
                            translationY = 439.dp.toPx() * left
                            scaleX = 1f - 0.82f * left
                            scaleY = 1f - 0.82f * left
                        }
                    ) {
                        Art(state, style, artSize, first, second)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().alpha(late.value)) {
                Row(
                    Modifier.fillMaxWidth()
                        .padding(start = 28.dp, end = 28.dp, top = 34.dp)
                        .clickable(onClick = onOpenApp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            state.track,
                            color = Color.White,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            state.artist,
                            Modifier.alpha(0.75f),
                            color = Color.White,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Bars(first, state.isPlaying)
                }
                val seekPadding = Modifier.padding(start = 28.dp, end = 28.dp, top = 20.dp)
                val seek = { target: Float ->
                    if (state.duration > 0) {
                        position = (target * state.duration).toLong()
                        onSeekTo(position)
                    }
                }
                if (state.seekBarStyle == MediaSeekBarStyle.DEFAULT) {
                    SeekWave(fraction, first, state.isPlaying, seekPadding, seek)
                } else {
                    StyledSeek(state, position, seekPadding, seek)
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 22.dp).height(56.dp),
                    horizontalArrangement = Arrangement.spacedBy(34.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onSkipPrev),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.SkipPrevious, null, Modifier.size(28.dp), Color.White)
                    }
                    val corner by
                        animateDpAsState(
                            if (state.isPlaying) 18.dp else 28.dp,
                            tween(300),
                            label = "playCorner",
                        )
                    Box(
                        Modifier.size(56.dp)
                            .clip(RoundedCornerShape(corner))
                            .background(Color.White)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            null,
                            Modifier.size(28.dp),
                            Color(0xFF161A30),
                        )
                    }
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onSkipNext),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.SkipNext, null, Modifier.size(28.dp), Color.White)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(
                            R.string.lightning_now_playing_art,
                            R.string.lightning_now_playing_vinyl,
                            R.string.lightning_now_playing_ring,
                        )
                        .forEachIndexed { index, label ->
                            val selected = style == index
                            Box(
                                Modifier.weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(19.dp))
                                    .background(
                                        if (selected) Color.White
                                        else Color.White.copy(alpha = 0.16f)
                                    )
                                    .clickable {
                                        style = index
                                        Settings.Secure.putIntForUser(
                                            context.contentResolver,
                                            STYLE_KEY,
                                            index,
                                            UserHandle.USER_CURRENT,
                                        )
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    stringResource(label),
                                    color = if (selected) Color(0xFF111111) else Color.White,
                                    fontSize = 12.sp,
                                )
                            }
                        }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun RoundButton(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    content: @Composable () -> Unit,
) {
    Box(
        Modifier.size(40.dp)
            .clip(CircleShape)
            .background(if (selected) Color.White else Color.Transparent)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun spin(millis: Int, running: Boolean): Float {
    if (!running) return 0f
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by
        transition.animateFloat(
            0f,
            360f,
            infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
            label = "angle",
        )
    return angle
}

@Composable
private fun Art(
    state: NowPlayingMediaState,
    style: Int,
    size: androidx.compose.ui.unit.Dp,
    first: Color,
    second: Color,
) {
    val vinyl = style == STYLE_VINYL
    val shown = if (vinyl) size - 20.dp else size
    val shape = if (vinyl) CircleShape else RoundedCornerShape(40.dp)
    Box(contentAlignment = Alignment.Center) {
        if (style == STYLE_RING) {
            val transition = rememberInfiniteTransition(label = "ring")
            val alpha by
                transition.animateFloat(
                    0f,
                    1f,
                    infiniteRepeatable(tween(1200), RepeatMode.Reverse),
                    label = "ringAlpha",
                )
            Box(
                Modifier.size(size + 24.dp)
                    .alpha(alpha)
                    .border(
                        3.dp,
                        Brush.sweepGradient(
                            0f to first,
                            0.3f to Color.Transparent,
                            0.6f to second,
                            0.85f to Color.Transparent,
                            1f to first,
                        ),
                        RoundedCornerShape(52.dp),
                    )
            )
        }
        Box(
            Modifier.size(shown)
                .shadow(30.dp, shape, ambientColor = first, spotColor = first)
                .rotate(if (vinyl) spin(9_000, state.isPlaying) else 0f)
                .clip(shape)
                .background(Brush.linearGradient(listOf(first, second))),
            contentAlignment = Alignment.Center,
        ) {
            val art = state.albumArt
            if (art != null && !art.isRecycled) {
                Image(
                    remember(art) { art.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(Icons.Filled.MusicNote, null, Modifier.size(shown * 0.42f), Color.White)
            }
            if (vinyl) Box(Modifier.size(16.dp).clip(CircleShape).background(Color(0xFF111111)))
        }
    }
}

@Composable
private fun Bars(color: Color, running: Boolean) {
    val transition = rememberInfiniteTransition(label = "bars")
    Row(
        Modifier.height(18.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(12, 18, 9, 15).forEachIndexed { index, full ->
            val level by
                transition.animateFloat(
                    1f,
                    0.3f,
                    infiniteRepeatable(tween(260 + index * 65), RepeatMode.Reverse),
                    label = "bar",
                )
            Box(
                Modifier.width(3.dp)
                    .height(full.dp)
                    .graphicsLayer { scaleY = if (running) level else 0.3f }
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun SeekWave(
    fraction: Float,
    color: Color,
    running: Boolean,
    modifier: Modifier,
    onSeek: (Float) -> Unit,
) {
    val seek by rememberUpdatedState(onSeek)
    var dragged by remember { mutableStateOf<Float?>(null) }
    val phase = spin(1_400, running) / 360f
    Canvas(
        modifier.fillMaxWidth().height(26.dp).pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var x = down.position.x
                while (true) {
                    dragged = (x / size.width).coerceIn(0f, 1f)
                    val change =
                        awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    x = change.position.x
                    change.consume()
                    if (!change.pressed) break
                }
                dragged?.let(seek)
                dragged = null
            }
        }
    ) {
        val shown = (dragged ?: fraction).coerceIn(0f, 1f)
        val end = size.width * shown
        drawRect(
            Color.White.copy(alpha = 0.3f),
            Offset(0f, 19.dp.toPx()),
            androidx.compose.ui.geometry.Size(size.width, 3.dp.toPx()),
        )
        val period = 40.dp.toPx()
        val bottom = 22.dp.toPx()
        val crest = 14.dp.toPx()
        val swing = 9.dp.toPx()
        val path = Path()
        var x = -period * phase
        path.moveTo(x, bottom)
        path.lineTo(x, crest)
        while (x < end + period) {
            path.quadraticTo(x + period / 4, crest - swing, x + period / 2, crest)
            path.quadraticTo(x + period * 3 / 4, crest + swing, x + period, crest)
            x += period
        }
        path.lineTo(x, bottom)
        path.close()
        drawContext.canvas.save()
        drawContext.canvas.clipRect(0f, 0f, end, size.height)
        drawPath(path, color)
        drawContext.canvas.restore()
        val thumb = Offset(end, 20.dp.toPx())
        drawCircle(color, 8.dp.toPx(), thumb)
        drawCircle(Color.White, 5.dp.toPx(), thumb)
    }
}

@Composable
private fun StyledSeek(
    state: NowPlayingMediaState,
    position: Long,
    modifier: Modifier,
    onSeek: (Float) -> Unit,
) {
    val seek by rememberUpdatedState(onSeek)
    var scrubbing by remember { mutableStateOf(false) }
    val size = modifier.fillMaxWidth().height(34.dp)
    if (state.seekBarStyle == MediaSeekBarStyle.WAVEFORM) {
        AndroidView(
            factory = { context ->
                WaveformSeekBar(context).apply {
                    max = 10_000
                    setWaveformColor(android.graphics.Color.WHITE)
                    setThumbColor(android.graphics.Color.WHITE)
                    setOnSeekBarChangeListener(
                        object : SeekBar.OnSeekBarChangeListener {
                            override fun onProgressChanged(bar: SeekBar?, v: Int, user: Boolean) {
                                if (user) seek(v / 10_000f)
                            }

                            override fun onStartTrackingTouch(bar: SeekBar?) {
                                scrubbing = true
                            }

                            override fun onStopTrackingTouch(bar: SeekBar?) {
                                scrubbing = false
                            }
                        }
                    )
                }
            },
            update = { bar ->
                if (!scrubbing && state.duration > 0) {
                    bar.progress = (position * 10_000 / state.duration).toInt()
                }
                if (state.isPlaying && !bar.isPlaying) bar.startWaveAnimation()
                if (!state.isPlaying && bar.isPlaying) bar.stopWaveAnimation()
            },
            modifier = size,
        )
    } else {
        val resources = LocalContext.current.resources
        StyledMediaSeekBar(
            style = state.seekBarStyle,
            artwork =
                remember(state.albumArt) { state.albumArt?.let { BitmapDrawable(resources, it) } },
            positionMs = position,
            durationMs = state.duration,
            isPlaying = state.isPlaying,
            isScrubbing = scrubbing,
            interactive = true,
            onScrubStart = { scrubbing = true },
            onScrubStop = { scrubbing = false },
            onSeek = { if (state.duration > 0) seek(it.toFloat() / state.duration) },
            modifier = size,
        )
    }
}

@Composable
private fun Lyrics(state: NowPlayingMediaState) {
    Column(
        Modifier.fillMaxSize().padding(start = 28.dp, end = 20.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        if (state.lyric.isEmpty()) {
            Text(
                stringResource(R.string.lightning_now_playing_no_lyrics),
                Modifier.alpha(0.6f),
                color = Color.White,
                fontSize = 20.sp,
            )
        } else {
            listOf(state.previousLyric, state.lyric, state.nextLyric).forEachIndexed { index, line ->
                if (line.isEmpty()) return@forEachIndexed
                val current = index == 1
                Text(
                    line,
                    Modifier.padding(bottom = 26.dp).alpha(if (current) 1f else 0.4f),
                    color = Color.White,
                    fontSize = if (current) 26.sp else 20.sp,
                    lineHeight = if (current) 32.sp else 25.sp,
                    fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
