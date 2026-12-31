/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settingslib.lightning.motion

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.sin

internal const val PI_F = Math.PI.toFloat()
internal const val TAU = PI_F * 2f
internal const val W = 360f

internal fun fr(v: Float) = v - floor(v)
internal fun cl(v: Float, a: Float = 0f, b: Float = 1f) = v.coerceIn(a, b)
internal fun ease(v: Float): Float {
    val u = 1f - cl(v)
    return 1f - u * u * u
}
internal fun lerp(a: Float, b: Float, k: Float) = a + (b - a) * k
internal fun rnd(i: Int): Float {
    val v = sin(i * 127.1 + 311.7) * 43758.5453
    return (v - floor(v)).toFloat()
}

internal fun alpha(color: Int, a: Float) =
    (color and 0xFFFFFF) or ((cl(a) * (color ushr 24)).toInt() shl 24)

internal fun hsl(h: Float, s: Float, l: Float, a: Float = 1f): Int {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = cl(s / 100f)
    val light = cl(l / 100f)
    val c = (1f - abs(2f * light - 1f)) * sat
    fun channel(n: Float): Int {
        val k = (n + hue / 30f) % 12f
        val v = light - c / 2f * cl(minOf(k - 3f, 9f - k), -1f, 1f)
        return (cl(v) * 255f + .5f).toInt()
    }
    return ((cl(a) * 255f + .5f).toInt() shl 24) or
            (channel(0f) shl 16) or (channel(8f) shl 8) or channel(4f)
}

internal class MotionCanvas(val canvas: Canvas) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val label = Paint(Paint.ANTI_ALIAS_FLAG)
    private val scratch = Path()

    var additive = false
        set(value) {
            field = value
            val mode = if (value) PorterDuffXfermode(PorterDuff.Mode.ADD) else null
            fill.xfermode = mode
            line.xfermode = mode
        }

    private fun fillWith(color: Int): Paint = fill.apply {
        shader = null
        this.color = color
    }

    private fun lineWith(color: Int, width: Float, round: Boolean): Paint = line.apply {
        this.color = color
        strokeWidth = width
        strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        strokeJoin = if (round) Paint.Join.ROUND else Paint.Join.MITER
    }

    fun fill(path: Path, color: Int) = canvas.drawPath(path, fillWith(color))

    fun fill(path: Path, shader: Shader) =
        canvas.drawPath(path, fillWith(-1).also { it.shader = shader })

    fun stroke(path: Path, color: Int, width: Float, round: Boolean = false) =
        canvas.drawPath(path, lineWith(color, width, round))

    fun glow(path: Path, h: Float, w: Float, l: Float = 60f, a: Float = 1f) {
        stroke(path, hsl(h, 100f, l, .12f * a), w * 4f, true)
        stroke(path, hsl(h, 100f, l, .3f * a), w * 2.2f, true)
        stroke(path, hsl(h, 100f, l + 8f, a), w, true)
    }

    fun disc(x: Float, y: Float, r: Float, color: Int) {
        if (r > 0f) canvas.drawCircle(x, y, r, fillWith(color))
    }

    fun ring(x: Float, y: Float, r: Float, color: Int, width: Float) {
        if (r > 0f) canvas.drawCircle(x, y, r, lineWith(color, width, false))
    }

    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int) =
        canvas.drawRect(x, y, x + w, y + h, fillWith(color))

    fun rect(x: Float, y: Float, w: Float, h: Float, shader: Shader) =
        canvas.drawRect(x, y, x + w, y + h, fillWith(-1).also { it.shader = shader })

    fun round(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int) {
        if (w > 0f && h > 0f) canvas.drawRoundRect(x, y, x + w, y + h, r, r, fillWith(color))
    }

    fun roundStroke(x: Float, y: Float, w: Float, h: Float, r: Float, color: Int, width: Float) {
        if (w > 0f && h > 0f) {
            canvas.drawRoundRect(x, y, x + w, y + h, r, r, lineWith(color, width, false))
        }
    }

    fun segment(x0: Float, y0: Float, x1: Float, y1: Float, color: Int, width: Float,
            round: Boolean = false) =
        canvas.drawLine(x0, y0, x1, y1, lineWith(color, width, round))

    fun background(top: Int, bottom: Int = top) {
        canvas.drawPaint(fillWith(-1).also { it.shader = linear(0f, 0f, 0f, 740f, top, bottom) })
    }

    fun linear(x0: Float, y0: Float, x1: Float, y1: Float, vararg colors: Int): Shader =
        LinearGradient(x0, y0, x1, y1, colors, null, Shader.TileMode.CLAMP)

    fun halo(x: Float, y: Float, r: Float, h: Float, a: Float = .5f) {
        if (r <= 0f) return
        val shader = RadialGradient(x, y, r, hsl(h, 100f, 60f, a), hsl(h, 100f, 60f, 0f),
                Shader.TileMode.CLAMP)
        canvas.drawCircle(x, y, r, fillWith(-1).also { it.shader = shader })
    }

    fun text(s: String, x: Float, y: Float, size: Float, color: Int = -1, weight: Int = 700,
            align: Paint.Align = Paint.Align.CENTER) {
        label.textSize = size
        label.color = color
        label.textAlign = align
        label.typeface = Typeface.create(Typeface.DEFAULT, weight.coerceIn(1, 1000), false)
        canvas.drawText(s, x, y - (label.ascent() + label.descent()) / 2f, label)
    }

    fun path(close: Boolean, vararg points: Float): Path = scratch.apply {
        reset()
        for (i in points.indices step 2) {
            if (i == 0) moveTo(points[0], points[1]) else lineTo(points[i], points[i + 1])
        }
        if (close) close()
    }
}
