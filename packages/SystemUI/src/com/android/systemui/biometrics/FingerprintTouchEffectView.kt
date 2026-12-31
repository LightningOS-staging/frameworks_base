/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.biometrics

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.os.SystemClock
import android.view.View
import com.android.internal.graphics.ColorUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

internal fun effectColor(hue: Int, alpha: Float = 1f): Int =
    ColorUtils.setAlphaComponent(
        ColorUtils.HSLToColor(floatArrayOf((hue % 360).toFloat(), .95f, .68f)),
        (alpha.coerceIn(0f, 1f) * 255).toInt(),
    )

internal const val TAU = (2 * PI).toFloat()

internal fun Canvas.arc(
    paint: Paint,
    x: Float,
    y: Float,
    r: Float,
    start: Float,
    sweep: Float,
    color: Int,
    width: Float,
) {
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = width
    paint.color = color
    val degrees = 360f / TAU
    drawArc(x - r, y - r, x + r, y + r, start * degrees, sweep * degrees, false, paint)
}

internal fun Canvas.dot(paint: Paint, x: Float, y: Float, r: Float, color: Int) {
    paint.style = Paint.Style.FILL
    paint.color = color
    drawCircle(x, y, max(r, 0f), paint)
}

class FingerprintTouchEffectView(context: Context, private val effect: Int) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val start = SystemClock.uptimeMillis()

    override fun onDraw(canvas: Canvas) {
        val t = ((SystemClock.uptimeMillis() - start) % PERIOD_MS) / PERIOD_MS.toFloat()
        canvas.translate(width / 2f, height / 2f)
        canvas.scale(width / SIZE, height / SIZE)
        draw(canvas, t)
        if (ValueAnimator.areAnimatorsEnabled()) postInvalidateOnAnimation()
    }

    private fun draw(c: Canvas, t: Float) {
        when (effect) {
            1 ->
                repeat(3) { j ->
                    val p = (t + j / 3f) % 1
                    c.arc(paint, 0f, 0f, 60 + p * 110, 0f, TAU, effectColor(260, 1 - p), 6f)
                }
            2 -> {
                c.arc(paint, 0f, 0f, 100f, 0f, TAU, effectColor(190, .3f), 3f)
                c.arc(paint, 0f, 0f, 100f, t * TAU, 1.8f, effectColor(190), 12f)
            }
            3 -> {
                val p = (sin(t * TAU / 2) + 1) / 2
                c.dot(paint, 0f, 0f, 70 + p * 60, effectColor(280, .3f))
                c.dot(paint, 0f, 0f, 70f, effectColor(280, .5f))
            }
            4 ->
                repeat(3) { j ->
                    val a = (t + j / 3f) * TAU
                    c.dot(paint, 110 * cos(a), 110 * sin(a), 14f, effectColor(40 + j * 90))
                }
            5 -> {
                val p = sin(t * TAU) * 80
                paint.style = Paint.Style.FILL
                paint.color = effectColor(0)
                c.drawRect(-95f, p, 95f, p + 6, paint)
                c.arc(paint, 0f, 0f, 100f, 0f, TAU, effectColor(0, .4f), 3f)
            }
            6 ->
                repeat(5) { j ->
                    val sweep = (t * 1.6f - j * .12f).coerceIn(0f, 1f) * 5.2f
                    c.arc(paint, 0f, 0f, 20f + j * 19, -2.6f, sweep, effectColor(170), 7f)
                }
            7 ->
                repeat(6) { j ->
                    var a = j / 6f * TAU + floor(t * 12)
                    var r = 65f
                    path.rewind()
                    path.moveTo(r * cos(a), r * sin(a))
                    repeat(3) {
                        r += 24
                        a += Random.nextFloat() * .5f - .25f
                        path.lineTo(r * cos(a), r * sin(a))
                    }
                    stroke(c, effectColor(55), 5f)
                }
            8 ->
                repeat(4) { j ->
                    val r = 90 + j * 16 + sin(t * TAU + j) * 10
                    c.arc(paint, 0f, 0f, r, t * TAU + j, 3.5f, effectColor(140 + j * 45, .55f), 14f)
                }
            9 ->
                repeat(24) { j ->
                    val f = j / 24f
                    val p = (f + t) % 1
                    val a = f * TAU * 3 + t * 5
                    val r = (1 - p) * 160
                    c.dot(paint, r * cos(a), r * sin(a), 3 + p * 8, effectColor(250, p))
                }
            10 -> {
                repeat(3) { j ->
                    c.arc(paint, 0f, 0f, 60f + j * 40, 0f, TAU, effectColor(140, .5f), 2f)
                }
                repeat(14) { j ->
                    val f = j / 14f
                    paint.style = Paint.Style.FILL
                    paint.color = effectColor(140, (1 - f) * .5f)
                    c.drawArc(
                        -140f, -140f, 140f, 140f,
                        (t * TAU - f) * 360 / TAU, .08f * 360 / TAU, true, paint,
                    )
                }
            }
            11 ->
                repeat(8) { j ->
                    c.save()
                    c.rotate((j / 8f * TAU + t * 1.5f) * 360 / TAU)
                    val rx = 30 + sin(t * TAU) * 12
                    paint.style = Paint.Style.FILL
                    paint.color = effectColor(330, .7f)
                    c.drawOval(105 - rx, -15f, 105 + rx, 15f, paint)
                    c.restore()
                }
            12 -> {
                paint.setShadowLayer(20f, 0f, 0f, effectColor(315))
                val r = if (Random.nextFloat() < .08f) 100f else 95f
                c.arc(paint, 0f, 0f, r, 0f, TAU, effectColor(315), 10f)
                c.arc(paint, 0f, 0f, 125f, t * TAU, 4f, effectColor(185), 6f)
                paint.clearShadowLayer()
            }
            13 -> {
                path.rewind()
                repeat(60) { j ->
                    val a = j / 60f * TAU
                    val r = 100 + sin(a * 5 + t * TAU) * 12 + sin(a * 3 - t * TAU * 2) * 8
                    if (j == 0) path.moveTo(r * cos(a), r * sin(a))
                    else path.lineTo(r * cos(a), r * sin(a))
                }
                path.close()
                paint.style = Paint.Style.FILL
                paint.color = effectColor(205, .45f)
                c.drawPath(path, paint)
            }
            14 ->
                repeat(60) { j ->
                    val r = 40 + j * 2.4f
                    val a = j * .55f + t * TAU
                    val color = effectColor(220 + j * 2)
                    c.dot(paint, r * cos(a), r * .55f * sin(a), 2f + j % 4, color)
                }
            15 -> {
                val p = max(0f, sin(t * TAU * 2)) * if (t < .5f) 1f else .4f
                c.dot(paint, 0f, 0f, 75 + p * 45, effectColor(350, .4f))
                path.rewind()
                repeat(40) { j ->
                    val x = -170 + j / 40f * 340
                    val y = if (j in 18..22) (if (j % 2 != 0) -90 else 60) * (.3f + p) else 0f
                    if (j == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                stroke(c, effectColor(350), 6f)
            }
            16 ->
                repeat(36) { j ->
                    val f = j / 36f
                    val a = f * TAU - TAU / 4
                    val on = f < t
                    val end = if (on) 130f else 112f
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 6f
                    paint.color = if (on) effectColor(45) else effectColor(220, .4f)
                    c.drawLine(90 * cos(a), 90 * sin(a), end * cos(a), end * sin(a), paint)
                }
        }
    }

    private fun stroke(c: Canvas, color: Int, width: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.color = color
        c.drawPath(path, paint)
    }

    companion object {
        const val SIZE = 440f
        private const val PERIOD_MS = 1600L
    }
}
