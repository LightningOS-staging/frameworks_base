/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.hypot
import kotlinx.coroutines.launch

private const val AURA = 1
private const val SLIDE = 2
private const val FADE = 3
private const val SCALE = 4
private const val REVEAL = 5
private const val DROP = 6
private const val ROWS = 7

private fun openingSpec(opening: Int, index: Int): AnimationSpec<Float> =
    when (opening) {
        AURA -> tween(500, 60 + index * 25, CubicBezierEasing(.2f, 1.35f, .4f, 1f))
        SLIDE -> tween(380, 0, CubicBezierEasing(.2f, .8f, .2f, 1f))
        SCALE -> tween(320, index * 12, CubicBezierEasing(.2f, 1.2f, .4f, 1f))
        REVEAL -> tween(550)
        DROP -> tween(500, index * 12)
        ROWS -> tween(500, index * 45, CubicBezierEasing(.2f, 1.25f, .4f, 1f))
        else -> tween(400)
    }

@Composable
private fun rememberOpeningProgress(qs: LightningQs, index: Int): State<Float> {
    val progress = remember { Animatable(1f) }
    LaunchedEffect(qs.shown, qs.opening) {
        if (qs.shown) {
            progress.snapTo(0f)
            progress.animateTo(1f, openingSpec(qs.opening, index))
        }
    }
    return progress.asState()
}

val LocalLightningPull =
    staticCompositionLocalOf<Animatable<Float, AnimationVector1D>?> { null }

@Composable
fun Modifier.lightningOverpull(pull: Animatable<Float, AnimationVector1D>): Modifier {
    if (!LocalLightningQs.current.overpull) return this
    val scope = rememberCoroutineScope()
    return pointerInput(pull) {
        val limit = 90.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var pulling = false
            do {
                val change =
                    awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed && !pulling) break
                val drag = change.position - down.position
                val downwards = drag.y > viewConfiguration.touchSlop && drag.y > abs(drag.x)
                if (downwards || pulling) {
                    pulling = true
                    val target = (drag.y * .45f).coerceIn(0f, limit)
                    scope.launch { pull.snapTo(target) }
                }
            } while (change.pressed)
            if (pulling) scope.launch { pull.animateTo(0f, spring(.5f, 400f)) }
        }
    }
}

@Composable
private fun Modifier.lightningStretch(row: Int): Modifier {
    val pull = LocalLightningPull.current
    if (pull == null || !LocalLightningQs.current.overpull) return this
    return graphicsLayer { translationY = pull.value * (.18f + row * .17f) }
}

@Composable
fun Modifier.lightningOpening(index: Int, row: Int = index): Modifier =
    lightningStretch(row)
        .lightningEntrance(if (LocalLightningQs.current.opening == ROWS) row else index)

@Composable
private fun Modifier.lightningEntrance(index: Int): Modifier {
    val qs = LocalLightningQs.current
    if (qs.opening == 0 || qs.opening == REVEAL) return this
    val progress = rememberOpeningProgress(qs, index)
    return graphicsLayer {
        val p = progress.value
        when (qs.opening) {
            AURA -> {
                alpha = p.coerceIn(0f, 1f)
                translationY = (1f - p) * 34.dp.toPx()
            }
            SLIDE -> translationY = (p - 1f) * size.height * 1.2f
            FADE -> alpha = p
            SCALE -> {
                alpha = p.coerceIn(0f, 1f)
                scaleX = .82f + .18f * p
                scaleY = scaleX
            }
            ROWS -> {
                alpha = p.coerceIn(0f, 1f)
                translationY = (p - 1f) * 22.dp.toPx()
                scaleX = .92f + .08f * p
                scaleY = scaleX
            }
            DROP -> {
                alpha = (p / .7f).coerceIn(0f, 1f)
                val offset = if (p < .7f) -70f + 78f * p / .7f else 8f * (1f - p) / .3f
                translationY = offset.dp.toPx()
            }
        }
    }
}

@Composable
fun Modifier.lightningReveal(): Modifier {
    val qs = LocalLightningQs.current
    if (qs.opening != REVEAL) return this
    val progress = rememberOpeningProgress(qs, 0)
    val path = remember { Path() }
    return drawWithContent {
        val radius = progress.value * hypot(size.width, size.height)
        path.reset()
        path.addOval(Rect(Offset(size.width * .8f, 0f), radius))
        clipPath(path) { this@drawWithContent.drawContent() }
    }
}
