/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlinx.coroutines.delay

val SoftEasing = CubicBezierEasing(0.33f, 0f, 0.2f, 1f)
private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

enum class IslandContentStyle {
    BLUR_FADE, RISE, CASCADE, ZOOM, SLIDE, FLIP, NONE,
}

enum class IslandBubbleStyle {
    OFF, POP, SLIDE, LIQUID, SPLIT,
}

fun islandSpring(bounce: Int): Easing =
    CubicBezierEasing(0.3f, 1f + bounce / 100f * 1.4f, 0.45f, 1f)

private class Frame(
    val at: Float,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val shift: Float = 0f,
    val rotationX: Float = 0f,
    val rotationY: Float = 0f,
    val rotationZ: Float = 0f,
    val blur: Float = 0f,
    val alpha: Float = 1f,
)

enum class IslandOpenStyle {
    SPRING, BOUNCY, SMOOTH, LIQUID, WATERFALL, DROP, STRETCH, JELLY, UNFOLD, POP, ELASTIC, SWING,
    BLOOM, DETACH, GLOW_RING, FLIP, CARD,
}

enum class IslandCloseStyle {
    SETTLE, SNAP, SUCK_IN, SQUASH, MELT, LIQUID, ELASTIC, BLINK, JELLY, FOLD, VORTEX, SCREEN_OFF,
    GRAVITY, LIQUID_DROP, CARD,
}

private val Rest = Frame(0f)
private val End = Frame(1f)

private val Drop =
    listOf(Rest, Frame(0.35f, 0.9f, 1.12f, 14f), Frame(0.65f, 1.05f, 0.94f, -4f), End)
private val Stretch = listOf(Rest, Frame(0.4f, 1.14f, 0.9f), Frame(0.7f, 0.97f, 1.03f), End)
private val Jelly =
    listOf(
        Rest, Frame(0.3f, 1.1f, 0.86f), Frame(0.45f, 0.9f, 1.12f), Frame(0.6f, 1.05f, 0.95f),
        Frame(0.75f, 0.98f, 1.02f), End,
    )
private val Unfold = listOf(Frame(0f, rotationX = -75f), Frame(0.6f, rotationX = 14f), End)
private val Pop = listOf(Frame(0f, 0.55f, 0.55f, alpha = 0.3f), Frame(0.6f, 1.07f, 1.07f), End)
private val Swing =
    listOf(
        Rest, Frame(0.25f, rotationZ = 5f), Frame(0.5f, rotationZ = -3.5f),
        Frame(0.75f, rotationZ = 1.5f), End,
    )
private val Bloom = listOf(Frame(0f, blur = 18f), End)
private val Detach = listOf(Rest, Frame(0.4f, 0.92f, 0.92f, 34f), End)
private val Flip = listOf(Rest, Frame(1f, rotationY = 360f))
private val SuckIn = listOf(Rest, Frame(0.5f, 0.82f, 1.15f, -8f, blur = 3f), End)
private val Squash = listOf(Rest, Frame(0.45f, 1.08f, 0.6f), Frame(0.75f, 0.95f, 1.1f), End)
private val Melt = listOf(Rest, Frame(0.4f, 0.94f, 1.18f, 10f), End)
private val Blink = listOf(Rest, Frame(0.45f, blur = 8f, alpha = 0.35f), End)

class IslandMotion(
    val duration: Int,
    val widthDelay: Long,
    val heightDelay: Long,
    private val damping: Float,
    private val stiffness: Float,
    private val card: Boolean = false,
) {
    val width = dpSpec(damping, stiffness * 1.25f)
    val height = dpSpec(damping, stiffness * 0.85f)
    val position = dpSpec(damping.coerceAtLeast(0.75f), stiffness)

    private fun dpSpec(damping: Float, stiffness: Float): FiniteAnimationSpec<Dp> =
        if (card) {
            tween(duration, easing = CardEasing)
        } else {
            spring(damping, stiffness, Dp.VisibilityThreshold)
        }
}

fun islandMotion(expanding: Boolean, prefs: LightningIslandPrefs): IslandMotion {
    val duration = if (expanding) prefs.openMillis else prefs.closeMillis
    var damping = 1f - prefs.bounce * 0.006f
    var size = duration
    var widthDelay = 0L
    var heightDelay = 0L
    if (expanding) {
        when (prefs.openStyle) {
            IslandOpenStyle.SMOOTH, IslandOpenStyle.BLOOM -> damping = 1f
            IslandOpenStyle.BOUNCY -> damping = 0.5f
            IslandOpenStyle.ELASTIC -> damping = 0.35f
            IslandOpenStyle.LIQUID -> heightDelay = (duration * 0.3f).toLong()
            IslandOpenStyle.WATERFALL -> widthDelay = (duration * 0.4f).toLong()
            else -> {}
        }
    } else {
        when (prefs.closeStyle) {
            IslandCloseStyle.SNAP -> {
                damping = 1f
                size = 180
            }
            IslandCloseStyle.SUCK_IN, IslandCloseStyle.BLINK -> damping = 1f
            IslandCloseStyle.LIQUID -> widthDelay = (duration * 0.4f).toLong()
            else -> {}
        }
    }
    val frequency = 2f * PI.toFloat() * 1000f / size
    val card =
        if (expanding) prefs.openStyle == IslandOpenStyle.CARD
        else prefs.closeStyle == IslandCloseStyle.CARD
    return IslandMotion(duration, widthDelay, heightDelay, damping, frequency * frequency, card)
}

private fun keyframes(expanding: Boolean, prefs: LightningIslandPrefs): List<Frame>? =
    if (expanding) {
        when (prefs.openStyle) {
            IslandOpenStyle.DROP -> Drop
            IslandOpenStyle.STRETCH -> Stretch
            IslandOpenStyle.JELLY -> Jelly
            IslandOpenStyle.UNFOLD -> Unfold
            IslandOpenStyle.POP -> Pop
            IslandOpenStyle.SWING -> Swing
            IslandOpenStyle.BLOOM -> Bloom
            IslandOpenStyle.DETACH -> Detach
            IslandOpenStyle.FLIP -> Flip
            else -> null
        }
    } else {
        when (prefs.closeStyle) {
            IslandCloseStyle.SUCK_IN -> SuckIn
            IslandCloseStyle.SQUASH -> Squash
            IslandCloseStyle.MELT -> Melt
            IslandCloseStyle.BLINK -> Blink
            else -> null
        }
    }

fun Modifier.islandEffect(
    expanding: Boolean,
    prefs: LightningIslandPrefs,
    progress: () -> Float,
): Modifier {
    val frames = keyframes(expanding, prefs) ?: return this

    fun value(of: (Frame) -> Float): Float {
        val fraction = progress().coerceIn(0f, 1f)
        val next = frames.indexOfFirst { it.at >= fraction }.coerceAtLeast(1)
        val start = frames[next - 1]
        val end = frames[next]
        val local = ((fraction - start.at) / (end.at - start.at)).coerceIn(0f, 1f)
        return lerp(of(start), of(end), EaseOut.transform(local))
    }

    val layered = graphicsLayer {
        transformOrigin = TransformOrigin(0.5f, 0f)
        cameraDistance = 16f * density
        scaleX = value { it.scaleX }
        scaleY = value { it.scaleY }
        translationY = value { it.shift }.dp.toPx()
        rotationX = value { it.rotationX }
        rotationY = value { it.rotationY }
        rotationZ = value { it.rotationZ }
        alpha = value { it.alpha }
    }
    val blur = value { it.blur }
    return if (blur > 0.5f) layered.blur(blur.dp) else layered
}

fun Modifier.islandGlow(radius: Dp, progress: () -> Float): Modifier = drawBehind {
    val fraction = progress().coerceIn(0f, 1f)
    val spread = 26.dp.toPx() * fraction
    if (spread <= 0f || fraction >= 1f) return@drawBehind
    val corner = radius.toPx().coerceAtLeast(0f) + spread / 2f
    drawRoundRect(
        color = Color(0xFF8C6EFF).copy(alpha = 0.9f * (1f - fraction)),
        topLeft = Offset(-spread / 2f, -spread / 2f),
        size = Size(size.width + spread, size.height + spread),
        cornerRadius = CornerRadius(corner, corner),
        style = Stroke(spread),
    )
}

@Composable
fun Modifier.islandContent(style: IslandContentStyle, index: Int): Modifier {
    if (style == IslandContentStyle.NONE) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(120L + index * 90L)
        progress.animateTo(1f, tween(340, easing = SoftEasing))
    }
    val remaining = 1f - progress.value
    val layered = graphicsLayer {
        cameraDistance = 16f * density
        alpha = 1f - remaining
        when (style) {
            IslandContentStyle.RISE,
            IslandContentStyle.CASCADE -> translationY = 22.dp.toPx() * remaining
            IslandContentStyle.ZOOM -> {
                scaleX = 1f - 0.3f * remaining
                scaleY = 1f - 0.3f * remaining
            }
            IslandContentStyle.SLIDE -> translationX = -30.dp.toPx() * remaining
            IslandContentStyle.FLIP -> rotationX = -90f * remaining
            else -> {}
        }
    }
    val blur = 14f * remaining
    return if (style == IslandContentStyle.BLUR_FADE && blur > 0.5f) {
        layered.blur(blur.dp)
    } else {
        layered
    }
}
