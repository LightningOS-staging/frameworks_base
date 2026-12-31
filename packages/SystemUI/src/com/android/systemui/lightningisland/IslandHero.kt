/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val TURN = (2 * PI).toFloat()
private val LowCharge = Color(0xFFF2C58A)

internal val LocalIslandShown = compositionLocalOf { true }

@Composable
internal fun loop(millis: Int): State<Float> =
    if (LocalIslandShown.current) {
        rememberInfiniteTransition(label = "island")
            .animateFloat(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(millis, easing = LinearEasing)),
                label = "phase",
            )
    } else {
        remember { mutableFloatStateOf(0f) }
    }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Artwork(activity: IslandActivity, size: Dp) {
    val art = activity.art ?: return
    val spin = remember { Animatable(0f) }
    val shown = LocalIslandShown.current
    LaunchedEffect(activity.live, shown) {
        if (activity.live && shown) {
            spin.animateTo(
                spin.value + 360f,
                infiniteRepeatable(tween(14_000, easing = LinearEasing)),
            )
        }
    }
    val music = activity.type == IslandType.MUSIC
    Image(
        art.asImageBitmap(),
        contentDescription = null,
        modifier =
            Modifier.size(size)
                .graphicsLayer { rotationZ = if (music) spin.value else 0f }
                .clip(if (music) MaterialShapes.Cookie9Sided.toShape() else CircleShape),
        contentScale = ContentScale.Crop,
    )
}

@Composable
internal fun Hero(activity: IslandActivity) {
    val phase by loop(if (activity.type == IslandType.TIMER) 4_000 else 1_800)
    val accent = activity.accent
    val type = activity.type
    val ringing = type == IslandType.CALL && activity.urgent
    val radiating =
        ringing ||
            type == IslandType.HOTSPOT ||
            type == IslandType.BLUETOOTH ||
            type == IslandType.RECORDING
    Box(
        Modifier.size(56.dp).drawBehind {
            val half = size.minDimension / 2f
            if (radiating) {
                repeat(2) {
                    val wave = (phase + it * 0.5f) % 1f
                    drawCircle(accent.copy(alpha = (1f - wave) * 0.4f), half * (1f + wave * 0.45f))
                }
            }
            if (type == IslandType.TIMER) {
                drawArc(
                    accent,
                    startAngle = phase * 360f - 90f,
                    sweepAngle = 100f,
                    useCenter = false,
                    style = Stroke(3.dp.toPx(), cap = StrokeCap.Round),
                )
            }
            if (type == IslandType.VPN) {
                val angle = phase * TURN
                drawCircle(accent, 3.dp.toPx(), center + Offset(cos(angle), sin(angle)) * half)
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        if (activity.art != null) {
            Artwork(activity, if (type == IslandType.MUSIC) 56.dp else 50.dp)
        } else {
            Box(
                Modifier.size(46.dp)
                    .graphicsLayer {
                        if (ringing && phase < 0.5f) rotationZ = 10f * sin(phase * TURN * 8f)
                    }
                    .clip(
                        if (type == IslandType.CALL) CircleShape else RoundedCornerShape(18.dp)
                    )
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = activity.icon,
                    contentKey = { it?.constantState },
                    transitionSpec = {
                        (scaleIn(spring(0.45f, 500f), 0.3f) + fadeIn()) togetherWith
                            (scaleOut(targetScale = 0.3f) + fadeOut())
                    },
                    label = "heroIcon",
                ) { icon ->
                    icon?.let { Glyph(it, OnAccent, 24.dp) }
                }
            }
        }
    }
}

@Composable
internal fun ChargeRing(
    fraction: Float,
    color: Color,
    size: Dp,
    stroke: Dp,
    warnLow: Boolean = true,
    glyph: @Composable () -> Unit,
) {
    val phase by loop(2_400)
    val level by
        animateFloatAsState(fraction.coerceIn(0f, 1f), spring(0.8f, 80f), label = "charge")
    val ring = if (warnLow && level < 0.2f) LowCharge else color
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val width = stroke.toPx()
            val inset = Offset(width / 2f, width / 2f)
            val bounds = Size(this.size.width - width, this.size.height - width)
            val style = Stroke(width, cap = StrokeCap.Round)
            val sweep = level * 360f
            drawArc(ring.copy(alpha = 0.18f), 0f, 360f, false, inset, bounds, style = style)
            drawArc(ring, -90f, sweep, false, inset, bounds, style = style)
            val glint = minOf(36f, sweep)
            drawArc(
                Color.White.copy(alpha = 0.55f * sin(phase * PI.toFloat())),
                -90f + (sweep - glint) * phase,
                glint,
                false,
                inset,
                bounds,
                style = style,
            )
        }
        glyph()
    }
}
