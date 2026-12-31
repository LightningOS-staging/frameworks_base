/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.volume.dialog.lightning

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.android.systemui.res.R
import com.android.systemui.volume.dialog.sliders.domain.model.VolumeDialogSliderType
import kotlin.math.roundToInt

private const val MEDIA_OUTPUT_ACTION =
    "com.android.systemui.action.LAUNCH_SYSTEM_MEDIA_OUTPUT_DIALOG"
private const val CUSTOMISE_ACTION = "com.android.settings.LIGHTNING_VOLUME_CUSTOMISE"

private val Ink = Color(0xFF1B1F33)
private val Faint = Color.White.copy(alpha = .18f)
private val Accents =
    listOf(
        Color(0xFFFFFFFF),
        Color(0xFF3E91FF),
        Color(0xFF9B7BFF),
        Color(0xFF3FCF8E),
        Color(0xFFFFB35C),
    )
private val Widths = listOf(30, 12, 52, 44, 88)
private val Pop = CubicBezierEasing(.22f, .25f, 0f, 1f)

internal object FrostIcons {
    const val SOUND = "M4 9v6h4l5 4V5L8 9zM16 9a4 4 0 0 1 0 6M18.5 6.5a8 8 0 0 1 0 11"
    const val MUTE = "M4 9v6h4l5 4V5L8 9zM17 9l5 6M22 9l-5 6"
    const val VIBRATE = "M9 4h6v16H9zM5 8v8M2 10v4M19 8v8M22 10v4"
    const val BELL = "M6 16V11a6 6 0 0 1 12 0v5l2 2H4zM10 21h4"
    const val NOTE =
        "M9 18V5l11-2v12M9 18a3 2.5 0 1 1-3-2.5 3 2.5 0 0 1 3 2.5z" +
            "M20 15a3 2.5 0 1 1-3-2.5 3 2.5 0 0 1 3 2.5z"
    const val ALARM = "M12 5a8 8 0 1 0 0 16 8 8 0 0 0 0-16zM12 9v4l3 2M3 5l3-3M21 5l-3-3"
    const val GEAR =
        "M12 9a3 3 0 1 0 0 6 3 3 0 0 0 0-6zM12 2l1 3 3-1 1 3 3 1-1 3 2 1-2 2 1 3-3 1-1 3-3-1" +
            "-1 3-1-3-3 1-1-3-3-1 1-3-2-2 2-1-1-3 3-1 1-3 3 1z"
    const val PHONE =
        "M5 4h4l2 5-3 2a11 11 0 0 0 5 5l2-3 5 2v4a2 2 0 0 1-2 2A16 16 0 0 1 3 6a2 2 0 0 1 2-2z"
    const val DOTS = "M5 12h.01M12 12h.01M19 12h.01"
}

private data class Look(
    val shape: Int,
    val texture: Int,
    val height: Float,
    val corner: Float,
    val color: Color,
    val effect: Int,
    val theme: Int,
    val opacity: Float,
    val position: Float,
    val number: Boolean,
    val tools: Int,
) {
    val width = Widths[shape]
    val length = if (shape == 4) 88 else (130 + height * 120).roundToInt()
    val panel =
        listOf(Color(34, 36, 58), Color(225, 228, 240), Color(90, 60, 140))[theme]
            .copy(alpha = opacity)
}

private fun readLook(context: Context): Look {
    fun read(name: String, default: Int) =
        Settings.System.getIntForUser(
            context.contentResolver,
            "lightning_volume_$name",
            default,
            UserHandle.USER_CURRENT,
        )
    return Look(
        shape = read("shape", 0).coerceIn(0, 4),
        texture = read("texture", 0).coerceIn(0, 2),
        height = read("height", 50).coerceIn(0, 100) / 100f,
        corner = read("corner", 70).coerceIn(0, 100) / 100f,
        color = Accents[read("color", 0).coerceIn(0, 4)],
        effect = read("effect", 0).coerceIn(0, 2),
        theme = read("theme", 0).coerceIn(0, 2),
        opacity = read("opacity", 55).coerceIn(15, 100) / 100f,
        position = read("position", 55).coerceIn(0, 100) / 100f,
        number = read("number", 0) != 0,
        tools = read("tools", 7),
    )
}

@Composable
internal fun Frosted(
    volumes: Volumes,
    expanded: Boolean,
    toggle: () -> Unit,
    onLeft: Boolean,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val look = remember { readLook(context) }
    val scrim by animateFloatAsState(if (expanded) .45f else 0f, tween(200), label = "Scrim")
    val pop = remember { Animatable(0f) }
    LaunchedEffect(expanded) {
        pop.snapTo(0f)
        pop.animateTo(1f, tween(350, easing = Pop))
    }
    val popped =
        Modifier.graphicsLayer {
            scaleX = .8f + .2f * pop.value
            scaleY = scaleX
            alpha = pop.value
        }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .background(Color.Black.copy(alpha = scrim))
            .then(
                if (expanded) {
                    modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = toggle,
                    )
                } else {
                    Modifier
                }
            )
    ) {
        val inset = with(LocalDensity.current) {
            ((LocalView.current.parent as? View)?.paddingTop ?: 0).toDp()
        }
        if (expanded) {
            val top = (190.dp - inset).coerceAtMost(maxHeight - 490.dp).coerceAtLeast(0.dp)
            Box(
                Modifier.align(Alignment.TopCenter)
                    .offset(y = top)
                    .height(minOf(490.dp, maxHeight))
                    .width(320.dp)
                    .then(popped)
                    .frost(32.dp, look.panel)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .verticalScroll(rememberScrollState())
            ) {
                FullPanel(volumes, look)
            }
        } else {
            val width = maxOf(48, look.width + 22)
            val tall = look.length + 108
            val y =
                ((90 + (1 - look.position) * (468 - look.length)).dp - inset)
                    .coerceAtMost(maxHeight - tall.dp)
                    .coerceAtLeast(0.dp)
            val x = if (onLeft) 10.dp else maxWidth - (width + 10).dp
            Box(
                Modifier.offset(x = x, y = y)
                    .size(width.dp, tall.dp)
                    .then(popped)
                    .then(modifier)
                    .frost((look.corner * width / 2).roundToInt().dp, look.panel)
            ) {
                RingerCircle(volumes, Modifier.align(Alignment.TopCenter).offset(y = 10.dp))
                key(volumes.main.audioStream) {
                    level(volumes, volumes.main)?.let { level ->
                        FrostSlider(
                            level,
                            look,
                            look.width,
                            look.length,
                            streamIcon(volumes.main.audioStream),
                            Modifier.align(Alignment.TopCenter).offset(y = 54.dp),
                        )
                    }
                }
                Round(
                    stringResource(R.string.lightning_volume_expand),
                    toggle,
                    Modifier.align(Alignment.TopCenter).offset(y = (look.length + 62).dp),
                    Color.Transparent,
                ) {
                    Stroked(FrostIcons.DOTS, 22.dp, Color.White, 3f)
                }
            }
        }
    }
}

@Composable
private fun RingerCircle(volumes: Volumes, modifier: Modifier) {
    val ringer = volumes.ringer ?: return
    val modes = availableRingerModes(ringer)
    if (modes.isEmpty()) return
    val current = ringer.currentRingerMode.value
    Round(
        stringResource(ringerLabel(current)) + ", " +
            stringResource(R.string.volume_ringer_change),
        { volumes.setRinger(modes[(modes.indexOf(current) + 1) % modes.size]) },
        modifier,
        Color.White.copy(alpha = .2f),
    ) {
        Stroked(
            when (current) {
                AudioManager.RINGER_MODE_SILENT -> FrostIcons.MUTE
                AudioManager.RINGER_MODE_VIBRATE -> FrostIcons.VIBRATE
                else -> FrostIcons.SOUND
            },
            18.dp,
            Color.White,
        )
    }
}

private fun streamIcon(stream: Int) =
    when (stream) {
        AudioManager.STREAM_MUSIC -> FrostIcons.NOTE
        AudioManager.STREAM_ALARM -> FrostIcons.ALARM
        AudioManager.STREAM_SYSTEM -> FrostIcons.GEAR
        AudioManager.STREAM_VOICE_CALL -> FrostIcons.PHONE
        AudioManager.STREAM_RING,
        AudioManager.STREAM_NOTIFICATION -> FrostIcons.BELL
        else -> FrostIcons.SOUND
    }

private val FullStreams =
    listOf(
        AudioManager.STREAM_RING to R.string.lightning_volume_ring,
        AudioManager.STREAM_MUSIC to R.string.lightning_volume_media,
        AudioManager.STREAM_NOTIFICATION to R.string.lightning_volume_alerts,
        AudioManager.STREAM_SYSTEM to R.string.lightning_volume_system,
        AudioManager.STREAM_ALARM to R.string.lightning_volume_alarm,
    )

private class AppLevel(val name: String, val label: String, val icon: android.graphics.Bitmap?,
    val volume: Float)

@Composable
private fun FullPanel(volumes: Volumes, look: Look) {
    val context = LocalContext.current
    val binder = volumes.binder
    Box(Modifier.fillMaxWidth().height(490.dp)) {
        Text(
            stringResource(R.string.lightning_volume_header),
            Modifier.offset(24.dp, 18.dp),
            color = Color.White,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Round(
            stringResource(R.string.lightning_volume_customise),
            {
                binder.open(Intent(CUSTOMISE_ACTION).setPackage("com.android.settings"))
            },
            Modifier.offset(266.dp, 10.dp),
            Color.Transparent,
            40.dp,
        ) {
            Stroked(FrostIcons.GEAR, 20.dp, Color.White)
        }
        val width = maxOf(24, minOf(look.width, 44))
        FullStreams.forEachIndexed { index, (stream, name) ->
            val type = VolumeDialogSliderType.Stream(stream)
            key(stream) {
                level(volumes, type)?.let { level ->
                    FrostSlider(
                        level,
                        look,
                        width,
                        200,
                        streamIcon(stream),
                        Modifier.offset((20 + index * 58 + (44 - width) / 2).dp, 60.dp),
                    )
                }
            }
            Text(
                stringResource(name),
                Modifier.offset((14 + index * 58).dp, 266.dp).width(56.dp),
                color = Color.White,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
            )
        }
        val apps = remember { binder.appLevels() }
        if (apps.isNotEmpty()) {
            Text(
                stringResource(R.string.lightning_volume_playing),
                Modifier.offset(24.dp, 296.dp),
                color = Color.White.copy(alpha = .7f),
                fontSize = 12.sp,
            )
        }
        Column(
            Modifier.offset(24.dp, 320.dp)
                .size(276.dp, 104.dp)
                .verticalScroll(rememberScrollState())
        ) {
            apps.forEach { app ->
                key(app.name) {
                    AppRow(app, look) {
                        binder.setAppLevel(app.name, it)
                        binder.resetTimeout()
                    }
                }
            }
        }
        var slot = 0
        if (look.tools and 1 != 0) {
            Tool(slot++, stringResource(R.string.lightning_volume_output), false) {
                context.sendBroadcast(
                    Intent(MEDIA_OUTPUT_ACTION).setPackage(context.packageName)
                )
            }
        }
        val captions = binder.captionsViewModel
        val captionsVisible by captions.isVisible.collectAsStateWithLifecycle()
        val captionsOn by captions.isEnable.collectAsStateWithLifecycle()
        if (look.tools and 2 != 0 && captionsVisible) {
            Tool(slot++, stringResource(R.string.lightning_volume_captions), captionsOn) {
                captions.onButtonClicked()
                binder.resetTimeout()
            }
        }
        val equaliser = remember { Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL) }
        if (look.tools and 4 != 0 &&
            remember { context.packageManager.resolveActivity(equaliser, 0) != null }
        ) {
            Tool(slot, stringResource(R.string.lightning_volume_equaliser), false) {
                binder.open(equaliser)
            }
        }
    }
}

private fun LightningVolumeBinder.appLevels(): List<AppLevel> =
    listAppVolumes().map { app ->
        val info = runCatching { packageManager.getApplicationInfo(app.packageName, 0) }.getOrNull()
        AppLevel(
            app.packageName,
            info?.loadLabel(packageManager)?.toString() ?: app.packageName,
            info?.loadIcon(packageManager)?.toBitmap(96, 96),
            app.volume,
        )
    }

@Composable
private fun AppRow(app: AppLevel, look: Look, set: (Float) -> Unit) {
    var volume by remember { mutableFloatStateOf(app.volume) }
    val current by rememberUpdatedState(set)
    val change = { x: Float, width: Int ->
        volume = (x / width).coerceIn(0f, 1f)
        current(volume)
    }
    Box(Modifier.fillMaxWidth().height(52.dp)) {
        app.icon?.let {
            Image(
                it.asImageBitmap(),
                null,
                Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)),
            )
        }
        Box(
            Modifier.offset(48.dp, 4.dp)
                .size(228.dp, 28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Faint)
                .pointerInput(Unit) { detectTapGestures { change(it.x, size.width) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { input, _ ->
                        input.consume()
                        change(input.position.x, size.width)
                    }
                }
                .semantics { contentDescription = app.label }
                .drawBehind {
                    val fill = Size(size.width * volume, size.height)
                    if (look.effect == 0) {
                        drawRect(look.color, size = fill)
                    } else {
                        drawRect(
                            Brush.horizontalGradient(
                                gradient(look.color), 0f, fill.width.coerceAtLeast(1f)
                            ),
                            size = fill,
                        )
                    }
                }
        ) {
            Text(
                app.label,
                Modifier.align(Alignment.CenterStart).offset(x = 12.dp).width(200.dp),
                color = Ink,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun gradient(color: Color) =
    listOf(color, Color(0xFFFF6FA8), Color(0xFFFFD36B), color)

@Composable
private fun Tool(slot: Int, label: String, checked: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.offset((24 + slot * 92).dp, 434.dp)
            .size(86.dp, 36.dp)
            .clip(CircleShape)
            .background(if (checked) Color.White else Faint)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = if (checked) Ink else Color.White, fontSize = 11.sp, maxLines = 1)
    }
}

@Composable
private fun Round(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
    color: Color,
    size: Dp = 36.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

@Composable
internal fun Stroked(path: String, size: Dp, color: Color, width: Float = 1.8f) {
    val shape = remember(path) { PathParser().parsePathString(path).toPath() }
    Canvas(Modifier.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) {
            drawPath(shape, color, style = Stroke(width, cap = StrokeCap.Round,
                join = StrokeJoin.Round))
        }
    }
}

@Composable
private fun FrostSlider(
    level: Level,
    look: Look,
    width: Int,
    length: Int,
    icon: String,
    modifier: Modifier,
) {
    val steps = (level.state.value - level.state.valueRange.start).roundToInt()
    val shift =
        if (look.effect == 2) {
            val transition = rememberInfiniteTransition(label = "Flow")
            val value by
                transition.animateFloat(
                    0f,
                    1f,
                    infiniteRepeatable(tween(2000, easing = LinearEasing)),
                    label = "Flow",
                )
            value
        } else {
            0f
        }
    val alpha = if (level.state.isDisabled) .38f else 1f
    val base = modifier.levelSemantics(level).levelInput(level, true).alpha(alpha)
    if (look.shape == 4 && width >= 80) {
        Box(base.size(width.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawArc(Color.White.copy(alpha = .2f), 135f, 270f, true)
                drawArc(look.color, 135f, 270f * level.fraction, true)
            }
            Box(
                Modifier.size((width - 18).dp).clip(CircleShape).background(Color(0xFF1B1F33)),
                contentAlignment = Alignment.Center,
            ) {
                if (look.number) {
                    Text("$steps", color = Color.White, fontSize = 15.sp)
                } else {
                    Stroked(icon, 24.dp, Color.White)
                }
            }
        }
        return
    }
    val radius =
        if (look.shape == 3) minOf(10, width / 4).dp
        else (look.corner * width / 2).roundToInt().dp
    Box(base.size(width.dp, length.dp).clip(RoundedCornerShape(radius)).background(Faint)) {
        Canvas(Modifier.fillMaxSize()) {
            val filled = size.height * level.fraction
            val top = Offset(0f, size.height - filled)
            val area = Size(size.width, filled)
            if (filled > 0f) {
                if (look.effect == 0) {
                    drawRect(look.color, top, area)
                } else {
                    val span = if (look.effect == 2) filled * 3 else filled
                    val start = size.height + span * shift
                    drawRect(
                        Brush.verticalGradient(
                            gradient(look.color).reversed(),
                            start - span,
                            start,
                            TileMode.Repeated,
                        ),
                        top,
                        area,
                    )
                }
            }
            texture(look.texture, radius.toPx())
        }
        if (width >= 24) {
            Box(
                Modifier.align(Alignment.BottomCenter).offset(y = (-8).dp).height(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Stroked(
                    icon,
                    minOf(20, width - 8).dp,
                    if (level.fraction > .12f) Ink else Color.White,
                )
            }
            if (look.number) {
                Text(
                    "$steps",
                    Modifier.align(Alignment.TopCenter).offset(y = 6.dp),
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private fun DrawScope.texture(texture: Int, radius: Float) {
    if (texture == 1) {
        val corner = androidx.compose.ui.geometry.CornerRadius(radius)
        drawRoundRect(
            Color.White.copy(alpha = .55f),
            cornerRadius = corner,
            style = Stroke(2.dp.toPx()),
        )
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.White.copy(alpha = .35f), Color.Transparent),
                0f,
                10.dp.toPx(),
            )
        )
    } else if (texture == 2) {
        val step = 7.dp.toPx()
        var y = step / 2
        while (y < size.height) {
            var x = step / 2
            while (x < size.width) {
                drawCircle(Color.White.copy(alpha = .55f), 1.3.dp.toPx(), Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

@Composable
private fun Modifier.frost(radius: Dp, color: Color): Modifier {
    val view = LocalView.current
    val drawable =
        remember(view) {
            view.viewRootImpl?.createBackgroundBlurDrawable()
        }
    DisposableEffect(drawable) { onDispose { drawable?.setBlurRadius(0) } }
    return drawBehind {
            drawable?.let {
                it.setBlurRadius(34.dp.roundToPx())
                it.setCornerRadius(minOf(radius.toPx(), size.minDimension / 2))
                it.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
                drawIntoCanvas { canvas -> it.draw(canvas.nativeCanvas) }
            }
        }
        .clip(RoundedCornerShape(radius))
        .background(color)
        .drawBehind {
            val corner = androidx.compose.ui.geometry.CornerRadius(radius.toPx())
            drawRoundRect(
                Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = .28f), Color.Transparent),
                    0f,
                    16.dp.toPx(),
                ),
                cornerRadius = corner,
                style = Stroke(2.dp.toPx()),
            )
        }
}
