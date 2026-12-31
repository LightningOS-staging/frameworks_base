/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

internal val CardEasing = CubicBezierEasing(0.4f, 1.22f, 0.47f, 1f)
internal val CardExitEasing = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)
internal val CardColor = Color(0xFF0C0D12)
internal val CardTrack = Color(0xFF2A2C36)
internal val CardButton = Color(0xFF24262F)
internal val CardDanger = Color(0xFFD9433A)

private const val GLOW_MILLIS = 6_500L
private const val GLOW_FADE_MILLIS = 500

@Composable
internal fun IslandWave(color: Color, running: Boolean, modifier: Modifier = Modifier) {
    val phase =
        if (running && LocalIslandShown.current) {
            val transition = rememberInfiniteTransition(label = "wave")
            val value by
                transition.animateFloat(
                    0f,
                    1f,
                    infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
                    label = "wavePhase",
                )
            value
        } else {
            0f
        }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(modifier.clipToBounds()) {
        val period = 40.dp.toPx()
        val height = size.height
        val crest = height * 0.55f
        val swing = height * 0.25f
        val path = Path()
        var x = -period * phase
        path.moveTo(x, height)
        path.lineTo(x, crest)
        while (x < size.width + period) {
            path.quadraticTo(x + period / 4, crest - swing * 2, x + period / 2, crest)
            path.quadraticTo(x + period * 3 / 4, crest + swing * 2, x + period, crest)
            x += period
        }
        path.lineTo(x, height)
        path.close()
        scale(if (rtl) -1f else 1f, 1f) { drawPath(path, color) }
    }
}

@Composable
internal fun Modifier.islandRing(radius: () -> Dp, accent: Color, fades: Boolean): Modifier {
    val transition = rememberInfiniteTransition(label = "ring")
    val angle by
        transition.animateFloat(
            0f,
            360f,
            infiniteRepeatable(tween(5_000, easing = LinearEasing), RepeatMode.Restart),
            label = "ringAngle",
        )
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(fades) {
        alpha.snapTo(1f)
        if (fades) {
            delay(GLOW_MILLIS)
            alpha.animateTo(0f, tween(GLOW_FADE_MILLIS))
        }
    }
    val paint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    }
    val matrix = remember { Matrix() }
    return drawBehind {
        if (alpha.value <= 0f) return@drawBehind
        val stroke = 2.dp.toPx()
        val cx = size.width / 2
        val cy = size.height / 2
        val colors =
            intArrayOf(
                accent.toArgb(),
                accent.copy(alpha = 0f).toArgb(),
                0xFF7FD0FF.toInt(),
                0x007FD0FF,
                accent.toArgb(),
            )
        val shader = SweepGradient(cx, cy, colors, floatArrayOf(0f, 0.35f, 0.55f, 0.8f, 1f))
        matrix.setRotate(angle - 90f, cx, cy)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.strokeWidth = stroke
        paint.alpha = (alpha.value * 255).toInt()
        val corner = radius().toPx() + stroke / 2
        drawIntoCanvas {
            it.nativeCanvas.drawRoundRect(
                -stroke / 2,
                -stroke / 2,
                size.width + stroke / 2,
                size.height + stroke / 2,
                corner,
                corner,
                paint,
            )
        }
    }
}
