/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val SPRING = 1
private const val SOFT_PRESS = 2
private const val ICON_POP = 3
private const val GLOW = 4

private fun bump(p: Float): Float = 1f - abs(2f * p - 1f)

private fun springScale(p: Float): Float =
    when {
        p < .4f -> 1f - .12f * p / .4f
        p < .7f -> .88f + .18f * (p - .4f) / .3f
        else -> 1.06f - .06f * (p - .7f) / .3f
    }

fun Modifier.lightningTap(tap: Int, progress: State<Float>, shape: Shape): Modifier =
    when (tap) {
        SPRING,
        SOFT_PRESS ->
            graphicsLayer {
                val p = progress.value
                scaleX = if (tap == SPRING) springScale(p) else 1f - .05f * bump(p)
                scaleY = scaleX
            }
        GLOW ->
            drawBehind {
                val p = progress.value
                if (p < 1f) {
                    drawOutline(
                        outline = shape.createOutline(size, layoutDirection, this),
                        color = Color.White.copy(alpha = .69f * (1f - p)),
                        style = Stroke(32.dp.toPx() * p),
                    )
                }
            }
        else -> this
    }

fun Modifier.lightningIconPop(tap: Int, progress: State<Float>): Modifier =
    if (tap != ICON_POP) {
        this
    } else {
        graphicsLayer {
            val bump = bump(progress.value)
            scaleX = 1f + .5f * bump
            scaleY = scaleX
            rotationZ = -18f * bump
        }
    }
