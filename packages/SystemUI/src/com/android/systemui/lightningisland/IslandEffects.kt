/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.graphics.BlurMaskFilter
import android.graphics.Canvas as NativeCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.PowerManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

private const val PI_F = PI.toFloat()

@Composable
internal fun rememberPowerSaving(): () -> Boolean {
    val context = LocalContext.current
    return remember(context) {
        val power = context.getSystemService(PowerManager::class.java)
        ({ power?.isPowerSaveMode == true })
    }
}

enum class IslandGlowStyle(val millis: Int) {
    OFF(0),
    COMET(2_220),
    CAMERA(2_400),
    RISE(2_400),
    SIDES(2_400),
    TWIN(2_500),
    CROSS(2_800),
    STRETCH(3_330),
    SWING(2_620),
    BEATS(2_500),
    SPIN_UP(2_800),
    OPEN_UP(2_400),
    TRACE(3_000),
}

private const val GLOW_FADE_MILLIS = 250f

private fun easeInOutCubic(k: Float): Float {
    if (k < 0.5f) return 4f * k * k * k
    val rest = -2f * k + 2f
    return 1f - rest * rest * rest / 2f
}

private class Outline(val rect: RectF, val corner: Float) {
    private val point = FloatArray(2)

    fun at(u: Float, grow: Float): FloatArray {
        val x = rect.left - grow
        val y = rect.top - grow
        val w = rect.width() + grow * 2
        val h = rect.height() + grow * 2
        val r = min(corner + grow, min(w, h) / 2f)
        val sx = w - 2 * r
        val sy = h - 2 * r
        val q = PI_F * r / 2f
        val length = 2 * sx + 2 * sy + 4 * q
        var d = (((u % 1f) + 1f) % 1f * length + sx / 2f) % length
        fun set(px: Float, py: Float) = point.apply {
            this[0] = px
            this[1] = py
        }
        fun arc(cx: Float, cy: Float, from: Float): FloatArray {
            val angle = from + d / r
            return set(cx + r * cos(angle), cy + r * sin(angle))
        }
        if (d <= sx) return set(x + r + d, y)
        d -= sx
        if (d <= q) return arc(x + w - r, y + r, -PI_F / 2f)
        d -= q
        if (d <= sy) return set(x + w, y + r + d)
        d -= sy
        if (d <= q) return arc(x + w - r, y + h - r, 0f)
        d -= q
        if (d <= sx) return set(x + w - r - d, y + h)
        d -= sx
        if (d <= q) return arc(x + r, y + h - r, PI_F / 2f)
        d -= q
        if (d <= sy) return set(x, y + h - r - d)
        d -= sy
        return arc(x + r, y + r, PI_F)
    }
}

private class GlowPainter(private val color: Int) {
    private val core = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val halo =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            style = Paint.Style.STROKE
            maskFilter = BlurMaskFilter(8f, BlurMaskFilter.Blur.NORMAL)
        }
    private val path = android.graphics.Path()

    lateinit var canvas: NativeCanvas
    lateinit var outline: Outline
    var fade = 1f

    private fun Paint.tinted(alpha: Float): Paint {
        color = this@GlowPainter.color
        this.alpha = (255 * alpha * fade).toInt().coerceIn(0, 255)
        return this
    }

    private fun trace(from: Float, to: Float, steps: Int, grow: Float) {
        path.rewind()
        for (i in 0..steps) {
            val p = outline.at(from + (to - from) * i / steps, grow)
            if (i == 0) path.moveTo(p[0], p[1]) else path.lineTo(p[0], p[1])
        }
    }

    fun dot(u: Float, grow: Float, radius: Float, alpha: Float) {
        val p = outline.at(u, grow)
        core.style = Paint.Style.FILL
        canvas.drawCircle(p[0], p[1], radius.coerceAtLeast(0f), core.tinted(alpha))
    }

    fun tail(u: Float, direction: Int, length: Float, alpha: Float = 1f) {
        for (part in 0 until 4) {
            trace(u - direction * length * part / 4f, u - direction * length * (part + 1) / 4f, 10, 0f)
            halo.strokeWidth = 9f - part * 1.5f
            canvas.drawPath(path, halo.tinted(alpha * (1f - part * 0.25f)))
        }
        for (i in 0 until 50) {
            dot(u - direction * length * i / 50f, 0f, 4.5f * (1f - i / 55f), alpha * (1f - i / 50f))
        }
    }

    fun arc(from: Float, to: Float, alpha: Float, heads: Boolean = true) {
        if (to - from < 0.002f || alpha <= 0f) return
        trace(from, to, 79, 2f)
        halo.strokeWidth = 8f
        canvas.drawPath(path, halo.tinted(alpha))
        core.style = Paint.Style.STROKE
        core.strokeWidth = 3f
        canvas.drawPath(path, core.tinted(alpha))
        if (heads) {
            dot(from, 2f, 5f, alpha)
            dot(to, 2f, 5f, alpha)
        }
    }

    fun ring(dx: Float, dy: Float, alpha: Float, width: Float) {
        val r = outline.rect
        val w = r.width() / 2f + dx
        val h = r.height() / 2f + dy
        val corner = outline.corner + dy
        halo.strokeWidth = width * 3f
        canvas.drawRoundRect(
            r.centerX() - w, r.centerY() - h, r.centerX() + w, r.centerY() + h,
            corner, corner, halo.tinted(alpha),
        )
        core.style = Paint.Style.STROKE
        core.strokeWidth = width
        canvas.drawRoundRect(
            r.centerX() - w, r.centerY() - h, r.centerX() + w, r.centerY() + h,
            corner, corner, core.tinted(alpha),
        )
    }
}

private fun GlowPainter.paint(style: IslandGlowStyle, t: Float) {
    fun cycle(period: Float): Pair<Float, Float> {
        val s = t % period
        val k = easeInOutCubic(min(1f, s / (period * 0.6f)))
        return k to if (s > period * 0.8f) (period - s) / (period * 0.2f) else 1f
    }
    when (style) {
        IslandGlowStyle.OFF -> {}
        IslandGlowStyle.COMET -> tail(t * 0.45f, 1, 0.36f)
        IslandGlowStyle.CAMERA -> {
            val (k, a) = cycle(2.4f)
            arc(-0.5f * k, 0.5f * k, a)
        }
        IslandGlowStyle.RISE -> {
            val (k, a) = cycle(2.4f)
            arc(0.5f - 0.5f * k, 0.5f + 0.5f * k, a)
        }
        IslandGlowStyle.SIDES -> {
            val (k, a) = cycle(2.4f)
            val p = 0.21f
            arc(p - 0.25f * k, p + 0.25f * k, a)
            arc(1f - p - 0.25f * k, 1f - p + 0.25f * k, a)
        }
        IslandGlowStyle.TWIN -> {
            tail(t * 0.4f, 1, 0.26f)
            tail(t * 0.4f + 0.5f, 1, 0.26f)
        }
        IslandGlowStyle.CROSS -> {
            val (k, a) = cycle(2.8f)
            val length = 0.2f * sin(PI_F * min(0.98f, k)) + 0.02f
            tail(k, 1, length, a)
            tail(-k, -1, length, a)
        }
        IslandGlowStyle.STRETCH -> {
            val head = t * 0.3f + 0.14f * sin(t * 2.6f)
            val length = 0.28f + 0.2f * sin(t * 2.6f + 1.6f)
            arc(head - length, head, 1f, heads = false)
            dot(head, 2f, 5.5f, 1f)
        }
        IslandGlowStyle.SWING -> {
            val u = 0.34f * sin(t * 2.4f)
            val direction = if (cos(t * 2.4f) > 0f) 1 else -1
            tail(u, direction, 0.22f * abs(cos(t * 2.4f)) + 0.03f)
        }
        IslandGlowStyle.BEATS -> {
            val s = t * 1.6f % 4f
            val q = floor(s)
            val k = easeInOutCubic(s - q)
            tail((q + k) / 4f, 1, 0.22f * sin(PI_F * k) + 0.02f)
        }
        IslandGlowStyle.SPIN_UP -> {
            val s = t % 2.8f
            val k = min(1f, s / 2f)
            if (s < 2f) {
                tail(k * k * 5f, 1, 0.1f + 0.5f * k)
            } else {
                val f = 1f - (s - 2f) / 0.8f
                arc(0f, 1f, f, heads = false)
                ring(2f + 10f * (1f - f), 2f + 7f * (1f - f), f * 0.5f, 2f)
            }
        }
        IslandGlowStyle.OPEN_UP -> {
            val (k, _) = cycle(2.4f)
            val gap = 0.5f * k
            arc(gap, 1f - gap, 1f, heads = k > 0f && k < 1f)
        }
        IslandGlowStyle.TRACE -> {
            val (k, a) = cycle(3f)
            arc(0f, k, a * 0.95f, heads = false)
            if (k < 1f) dot(k, 2f, 6f, 1f)
            val s = (t % 3f) / 3f
            if (s > 0.6f) ring(2f, 2f, a, 3f + 3f * sin(PI_F * min(1f, (s - 0.6f) / 0.2f)))
        }
    }
}

@Composable
internal fun IslandGlow(
    card: IslandActivity?,
    visible: Boolean,
    style: IslandGlowStyle,
    corner: Dp,
    bounds: () -> LayoutCoordinates?,
) {
    val progress = remember { Animatable(1f) }
    val saving = rememberPowerSaving()
    LaunchedEffect(card, style) {
        if (card == null || style == IslandGlowStyle.OFF || saving()) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, tween(style.millis, easing = LinearEasing))
        }
    }
    if (card == null || !visible || style == IslandGlowStyle.OFF) return
    val color = card.tint ?: card.accent
    val painter = remember(color) { GlowPainter(color.toArgb()) }
    Canvas(Modifier.fillMaxSize()) {
        val fraction = progress.value
        if (fraction >= 1f) return@Canvas
        val target = bounds()?.takeIf { it.isAttached }?.boundsInWindow() ?: return@Canvas
        if (target.isEmpty) return@Canvas
        val elapsed = fraction * style.millis
        painter.fade =
            min(1f, min(elapsed, style.millis - elapsed) / GLOW_FADE_MILLIS).coerceAtLeast(0f)
        painter.outline = Outline(target.inDp(density), corner.value)
        drawIntoCanvas {
            painter.canvas = it.nativeCanvas
            painter.canvas.save()
            painter.canvas.scale(density, density)
            painter.paint(style, elapsed / 1000f)
            painter.canvas.restore()
        }
    }
}

private fun Rect.inDp(density: Float) =
    RectF(left / density, top / density, right / density, bottom / density)

private val CssEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

internal fun track(at: Float, vararg keys: Float): Float {
    if (at <= keys[0]) return keys[1]
    var i = 2
    while (i < keys.size) {
        if (at <= keys[i]) {
            val local = CssEase.transform((at - keys[i - 2]) / (keys[i] - keys[i - 2]))
            return keys[i - 1] + (keys[i + 1] - keys[i - 1]) * local
        }
        i += 2
    }
    return keys.last()
}

private enum class CloseTimeline(val start: Float, val rest: Float, val end: Float) {
    ELASTIC(35f, 80f, 82f),
    JELLY(35f, 80f, 88f),
    FOLD(35f, 68f, 69f),
    VORTEX(35f, 72f, 88f),
    SCREEN_OFF(35f, 68f, 88f),
    GRAVITY(30f, 80f, 90f),
    LIQUID_DROP(35f, 80f, 86f),
}

private val IslandCloseStyle.timeline: CloseTimeline?
    get() = CloseTimeline.entries.firstOrNull { it.name == name }

internal class CloseShape(
    val width: Dp,
    val height: Dp,
    val lift: Float,
    val drop: Dp,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationX: Float = 0f,
    val rotationZ: Float = 0f,
    val white: Float = 0f,
    val content: Float = 1f,
)

private const val PREVIEW_PILL_WIDTH = 96f
private const val PREVIEW_PILL_HEIGHT = 24f
private const val DEFAULT_CLOSE_MILLIS = 390f
private const val PREVIEW_CYCLE_MILLIS = 3_500f

internal class IslandCloseRun {
    private var style by mutableStateOf<IslandCloseStyle?>(null)
    private var at by mutableFloatStateOf(0f)
    private var openWidth = 0.dp
    private var openHeight = 0.dp
    private var pillWidth = 0.dp
    private var lit = false

    fun reset() {
        style = null
    }

    suspend fun play(
        next: IslandCloseStyle,
        closeMillis: Int,
        expandedWidth: Dp,
        expandedHeight: Dp,
        width: Dp,
        light: Boolean,
    ): Boolean {
        val timeline = next.timeline ?: return false
        openWidth = expandedWidth
        openHeight = expandedHeight
        pillWidth = width
        lit = light
        at = timeline.start
        style = next
        val millis =
            (timeline.end - timeline.start) / 100f * PREVIEW_CYCLE_MILLIS *
                closeMillis / DEFAULT_CLOSE_MILLIS
        Animatable(timeline.start).animateTo(
            timeline.end,
            tween(millis.toInt(), easing = LinearEasing),
        ) {
            at = value
        }
        return true
    }

    val shape: CloseShape?
        get() {
            val current = style ?: return null
            val timeline = current.timeline ?: return null
            val p = at
            val w = openWidth.value
            val h = openHeight.value
            fun x(px: Float) = pillWidth.value * px / PREVIEW_PILL_WIDTH
            fun y(px: Float) = PillHeight.value * px / PREVIEW_PILL_HEIGHT
            val content =
                track(p, timeline.start, 1f, 41f, 0f, timeline.rest - 8f, 0f, timeline.rest, 1f)
            return when (current) {
                IslandCloseStyle.ELASTIC ->
                    CloseShape(
                        track(p, 35f, w, 44f, w * 250f / 230f, 56f, x(66f), 64f, x(150f), 72f,
                            x(80f), 80f, x(96f)).dp,
                        track(p, 35f, h, 44f, h * 74f / 66f, 56f, y(22f), 64f, y(21f), 72f,
                            y(26f), 80f, y(24f)).dp,
                        track(p, 44f, 1f, 56f, 0f),
                        0.dp,
                        content = content,
                    )
                IslandCloseStyle.JELLY ->
                    CloseShape(
                        track(p, 35f, w, 45f, x(96f)).dp,
                        track(p, 35f, h, 45f, y(24f)).dp,
                        track(p, 35f, 1f, 45f, 0f),
                        0.dp,
                        scaleX = track(p, 35f, 1f, 45f, 1.25f, 55f, 0.8f, 65f, 1.1f, 73f, 0.95f,
                            80f, 1f),
                        scaleY = track(p, 35f, 1f, 45f, 0.75f, 55f, 1.2f, 65f, 0.9f, 73f, 1.05f,
                            80f, 1f),
                        content = content,
                    )
                IslandCloseStyle.FOLD ->
                    CloseShape(
                        if (p < 52.5f) openWidth else pillWidth,
                        if (p < 52.5f) openHeight else PillHeight,
                        if (p < 52.5f) 1f else 0f,
                        0.dp,
                        rotationX =
                            if (p < 52.5f) track(p, 35f, 0f, 52f, 88f)
                            else track(p, 53f, -88f, 68f, 0f),
                        content = content,
                    )
                IslandCloseStyle.VORTEX ->
                    CloseShape(
                        track(p, 35f, w, 55f, x(96f)).dp,
                        track(p, 55f, h, 56f, y(24f)).dp,
                        track(p, 55f, 1f, 56f, 0f),
                        0.dp,
                        scaleX = track(p, 35f, 1f, 55f, 0.05f, 72f, 1f),
                        scaleY = track(p, 35f, 1f, 55f, 0.05f, 72f, 1f),
                        rotationZ =
                            if (p < 55.5f) track(p, 35f, 0f, 55f, 200f)
                            else track(p, 56f, -90f, 72f, 0f),
                        content = content,
                    )
                IslandCloseStyle.SCREEN_OFF ->
                    CloseShape(
                        track(p, 48f, w, 58f, 8f, 68f, x(96f)).dp,
                        track(p, 35f, h, 48f, 3f, 58f, 3f, 68f, y(24f)).dp,
                        track(p, 58f, 1f, 68f, 0f),
                        (track(p, 35f, 0f, 48f, 1f, 58f, 1f, 68f, 0f) * (h / 2f - 1.5f)).dp,
                        white = track(p, 35f, 0f, 48f, 1f, 58f, 1f, 68f, 0f),
                        content = content,
                    )
                IslandCloseStyle.GRAVITY ->
                    CloseShape(
                        track(p, 30f, w, 58f, x(96f), 72f, x(76f), 80f, x(96f)).dp,
                        track(p, 30f, h, 42f, h * 58f / 66f, 58f, y(24f), 72f, y(32f), 80f,
                            y(24f)).dp,
                        track(p, 30f, 1f, 42f, 1.75f, 50f, 1.25f, 58f, 1.625f, 72f, -0.1875f,
                            80f, 0f),
                        0.dp,
                        content = content,
                    )
                IslandCloseStyle.LIQUID_DROP ->
                    CloseShape(
                        track(p, 35f, w, 48f, x(80f), 58f, x(40f), 66f, x(124f), 74f, x(84f),
                            80f, x(96f)).dp,
                        track(p, 35f, h, 48f, y(80f), 58f, y(62f), 66f, y(18f), 74f, y(30f),
                            80f, y(24f)).dp,
                        track(p, 35f, 1f, 48f, 1.125f, 58f, 0.1875f, 66f, 0.094f, 74f, -0.094f,
                            80f, 0f),
                        0.dp,
                        content = content,
                    )
                else -> null
            }
        }

    fun DrawScope.light(color: Color) {
        val current = style ?: return
        if (!lit) return
        val p = at
        val w = size.width
        val h = size.height
        val clear = color.copy(alpha = 0f)
        val bright = color.copy(alpha = 0.95f)
        fun vertical(top: Float, shift: Float, vararg stops: Pair<Float, Color>, alpha: Float) {
            translate(top = shift * h) {
                drawRect(
                    Brush.verticalGradient(*stops, startY = top, endY = top + h),
                    alpha = alpha,
                    blendMode = BlendMode.Screen,
                )
            }
        }
        fun radial(center: Offset, radius: Float, stretch: Float, alpha: Float, vararg stops: Pair<Float, Color>) {
            if (radius <= 0f || alpha <= 0f) return
            scale(stretch, 1f, center) {
                drawCircle(
                    Brush.radialGradient(*stops, center = center, radius = radius),
                    radius,
                    center,
                    alpha = alpha,
                    blendMode = BlendMode.Screen,
                )
            }
        }
        when (current) {
            IslandCloseStyle.LIQUID_DROP ->
                vertical(
                    0f,
                    track(p, 35f, 1f, 58f, 0f, 74f, -0.3f, 86f, -1f),
                    0f to clear,
                    0.35f to clear,
                    0.6f to color.copy(alpha = 0.3f),
                    1f to bright,
                    alpha = track(p, 35f, 0f, 58f, 1f, 74f, 0.9f, 86f, 0f),
                )
            IslandCloseStyle.FOLD ->
                vertical(
                    0f,
                    track(p, 35f, 1f, 68f, -1f),
                    0.3f to clear,
                    0.5f to color,
                    0.7f to clear,
                    alpha = track(p, 35f, 0f, 40f, 1f, 68f, 1f, 69f, 0f),
                )
            IslandCloseStyle.ELASTIC -> {
                val span = w * track(p, 35f, 2.4f, 64f, 1f, 82f, 0.4f)
                val start = (w - span) / 2f
                drawRect(
                    Brush.horizontalGradient(
                        0f to bright,
                        0.3f to clear,
                        0.7f to clear,
                        1f to bright,
                        startX = start,
                        endX = start + span,
                        tileMode = TileMode.Repeated,
                    ),
                    alpha = track(p, 35f, 0f, 46f, 1f, 64f, 1f, 82f, 0f),
                    blendMode = BlendMode.Screen,
                )
            }
            IslandCloseStyle.JELLY -> {
                val beat = track(p, 35f, 0.2f, 45f, 1.3f, 55f, 0.6f, 65f, 1.1f, 75f, 0.8f, 88f, 1f)
                radial(
                    center,
                    hypot(w, h) / 2f * 0.65f * beat,
                    1f,
                    track(p, 35f, 0f, 45f, 1f, 55f, 0.5f, 65f, 0.9f, 75f, 0.4f, 88f, 0f),
                    0f to bright,
                    1f to clear,
                )
            }
            IslandCloseStyle.SCREEN_OFF -> {
                val grow = if (p < 74f) track(p, 35f, 1f, 74f, 1.4f) else track(p, 74f, 1.4f, 88f, 1f)
                val radius = h * 0.707f * 0.7f * grow
                radial(
                    center,
                    radius,
                    w / h.coerceAtLeast(1f),
                    track(p, 35f, 0f, 48f, 1f, 66f, 1f, 74f, 0.7f, 88f, 0f),
                    0f to Color.White,
                    0.43f to color.copy(alpha = 0.9f),
                    1f to clear,
                )
            }
            IslandCloseStyle.GRAVITY -> {
                val shift = track(p, 42f, 0f, 58f, -0.2f, 72f, -0.5f, 90f, 0f)
                radial(
                    Offset(w / 2f, h + shift * h),
                    h * 1.414f * 0.7f,
                    w / 2f / h.coerceAtLeast(1f),
                    track(p, 30f, 0f, 42f, 1f, 50f, 0.2f, 58f, 0.8f, 72f, 1f, 90f, 0f),
                    0f to color,
                    1f to clear,
                )
            }
            IslandCloseStyle.VORTEX ->
                rotate(track(p, 35f, 0f, 72f, 720f, 88f, 900f) - 90f) {
                    drawCircle(
                        Brush.sweepGradient(
                            0f to clear,
                            0.2f to color,
                            0.4f to clear,
                            0.7f to color.copy(alpha = 0.8f),
                            1f to clear,
                            center = center,
                        ),
                        hypot(w, h * 2.2f) / 2f,
                        center,
                        alpha = track(p, 35f, 0f, 50f, 1f, 72f, 1f, 88f, 0f),
                        blendMode = BlendMode.Screen,
                    )
                }
            else -> {}
        }
    }
}

internal fun Modifier.islandCloseLight(run: IslandCloseRun, color: () -> Color): Modifier =
    drawWithContent {
        drawContent()
        val white = run.shape?.white ?: 0f
        if (white > 0f) drawRect(Color.White, alpha = white)
        with(run) { light(color()) }
    }

internal const val WAVE_MILLIS = 3_500

internal fun Modifier.islandWave(level: Float, color: Color, progress: () -> Float): Modifier =
    drawBehind {
        val p = progress() * 100f
        if (p >= 100f) return@drawBehind
        val front = size.width * level * track(p, 0f, 0f, 45f, 1f, 85f, 1f, 100f, 0f)
        val wave = Path()
        wave.moveTo(0f, 0f)
        for (step in 0..12) {
            val y = size.height * step / 12f
            wave.lineTo(front + 3.dp.toPx() * sin(step / 12f * 2f * PI_F + p / 6f), y)
        }
        wave.lineTo(0f, size.height)
        wave.close()
        drawPath(wave, color.copy(alpha = 0.4f))
        val rise = track(p, 0f, 0f, 30f, 1f, 60f, 1f, 100f, 0f)
        if (rise <= 0f) return@drawBehind
        val center = Offset(size.width / 2f, size.height * (1f + 0.6f * (1f - rise)))
        val radius = size.height * 1.4f
        scale(size.width / 2f / radius, 1f, center) {
            drawCircle(
                Brush.radialGradient(
                    0f to color.copy(alpha = 0.67f),
                    0.7f to color.copy(alpha = 0f),
                    center = center,
                    radius = radius,
                ),
                radius,
                center,
                alpha = rise,
            )
        }
    }

private const val RIPPLE_MILLIS = 770

internal class IslandRippleRequest(val color: Color, val delayMillis: Int)

@Composable
internal fun IslandRipple(
    request: IslandRippleRequest?,
    x: Dp,
    top: Dp,
    width: Dp,
) {
    val progress = remember { Animatable(1f) }
    val saving = rememberPowerSaving()
    LaunchedEffect(request) {
        if (request == null || saving()) return@LaunchedEffect
        progress.snapTo(1f)
        kotlinx.coroutines.delay(request.delayMillis.toLong())
        progress.snapTo(0f)
        progress.animateTo(1f, tween(RIPPLE_MILLIS, easing = LinearEasing))
    }
    val color = request?.color ?: return
    Canvas(Modifier.fillMaxSize()) {
        val p = 58f + progress.value * 22f
        if (p >= 80f) return@Canvas
        val sx = track(p, 58f, 1f, 80f, 2f)
        val sy = track(p, 58f, 1f, 80f, 2.6f)
        val w = width.toPx()
        val h = PillHeight.toPx()
        val center = Offset(size.width / 2f + x.toPx(), top.toPx() + h / 2f)
        scale(sx, sy, center) {
            drawRoundRect(
                color,
                topLeft = Offset(center.x - w / 2f, center.y - h / 2f),
                size = Size(w, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(h / 2f),
                alpha = track(p, 58f, 0f, 62f, 1f, 80f, 0f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()),
            )
        }
    }
}

internal const val SWIPE_START = 30f
internal const val SWIPE_END = 74f
internal const val SWIPE_RING = 58f
internal const val SWIPE_MILLIS = ((SWIPE_END - SWIPE_START) / 100f * PREVIEW_CYCLE_MILLIS).toInt()

internal fun Modifier.islandStreak(color: () -> Color, at: () -> Float): Modifier =
    drawWithContent {
        drawContent()
        val p = at()
        if (p <= SWIPE_START || p >= 64f) return@drawWithContent
        val shift = track(p, 30f, -1f, 60f, 1f) * size.width
        val clear = color().copy(alpha = 0f)
        val slope = size.height * 0.364f
        translate(left = shift) {
            drawRect(
                Brush.linearGradient(
                    0.35f to clear,
                    0.5f to color().copy(alpha = 0.95f),
                    0.65f to clear,
                    start = Offset.Zero,
                    end = Offset(size.width, slope),
                ),
                alpha = track(p, 30f, 0f, 36f, 1f, 60f, 1f, 64f, 0f),
                blendMode = BlendMode.Screen,
            )
        }
    }

private val SplitEasing = CubicBezierEasing(0.4f, 1.6f, 0.4f, 1f)

internal val SplitSpec = tween<Float>(700, easing = SplitEasing)

internal fun DrawScope.islandNeck(gap: Float, pillCap: Float, bubble: Float) {
    val reach = 5.5.dp.toPx()
    if (gap >= reach || gap <= -size.height) return
    val half = size.height / 2f
    val end = half * (1f - (gap / reach).coerceIn(0f, 1f))
    val pinch = end * 0.35f
    val middle = (pillCap + bubble) / 2f
    val neck = Path()
    neck.moveTo(pillCap, half - end)
    neck.quadraticTo(middle, half - pinch, bubble, half - end)
    neck.lineTo(bubble, half + end)
    neck.quadraticTo(middle, half + pinch, pillCap, half + end)
    neck.close()
    drawPath(neck, Color.Black)
}
