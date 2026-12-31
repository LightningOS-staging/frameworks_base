/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.biometrics

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.View
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

class FingerprintUnlockEffectView(
    context: Context,
    private val effect: Int,
    private val screen: Bitmap,
    private val origin: PointF,
) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val path = Path()
    private val dst = RectF()

    var progress = 0f
        set(value) {
            field = value
            invalidate()
        }

    override fun onDraw(canvas: Canvas) {
        val unit = width / WIDTH
        if (unit <= 0f) return
        canvas.scale(unit, unit)
        dst.set(0f, 0f, WIDTH, height / unit)
        draw(canvas, progress, origin.x / unit, origin.y / unit, dst.height())
    }

    private fun lock(c: Canvas, alpha: Float = 1f) {
        bitmapPaint.alpha = (alpha.coerceIn(0f, 1f) * 255).toInt()
        c.drawBitmap(screen, null, dst, bitmapPaint)
    }

    private inline fun Canvas.saved(block: Canvas.() -> Unit) {
        val count = save()
        block()
        restoreToCount(count)
    }

    private fun draw(c: Canvas, p: Float, x: Float, y: Float, h: Float) {
        val cx = WIDTH / 2
        val cy = h / 2
        when (effect) {
            1 -> {
                c.saved {
                    path.rewind()
                    path.addCircle(x, y, p * 1700, Path.Direction.CW)
                    clipOutPath(path)
                    lock(this)
                }
                c.arc(paint, x, y, p * 1700, 0f, TAU, effectColor(260, 1 - p), 40f)
            }
            2 ->
                c.saved {
                    path.rewind()
                    repeat(8) { j ->
                        val a = j / 8f * TAU + p * 2
                        val px = cx + (1 - p) * 1100 * cos(a)
                        val py = cy + (1 - p) * 1100 * sin(a)
                        if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
                    }
                    path.close()
                    clipPath(path)
                    lock(this)
                }
            3 -> {
                lock(c, 1 - p)
                if (p < .5f) {
                    path.rewind()
                    path.moveTo(x, y)
                    repeat(12) { j ->
                        path.lineTo(x + (Random.nextFloat() - .5f) * 200, y - j * 110)
                    }
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 14f
                    paint.color = Color.WHITE
                    c.drawPath(path, paint)
                    c.drawColor(effectColor(55, .5f - p))
                }
            }
            4 ->
                c.saved {
                    scale(1 + p * 5, 1 + p * 5, x, y)
                    lock(this, 1 - p)
                }
            5 ->
                c.saved {
                    translate(0f, -p * p * h)
                    lock(this)
                }
            6 ->
                c.saved {
                    path.rewind()
                    path.moveTo(p * 1300 - 500, 0f)
                    path.lineTo(WIDTH, 0f)
                    path.lineTo(WIDTH, h)
                    path.lineTo(p * 1300 - 100, h)
                    path.close()
                    clipPath(path)
                    lock(this)
                }
            7 ->
                c.saved {
                    rotate(degrees(p * 3), cx, cy)
                    scale(1 - p, 1 - p, cx, cy)
                    lock(this, 1 - p)
                }
            8 -> {
                c.saved {
                    rotate(degrees(p * p * 6), x, y)
                    scale(1 - p, 1 - p, x, y)
                    lock(this)
                }
                c.dot(paint, x, y, sin(p * PI.toFloat()) * 90, effectColor(270, .9f))
            }
            9 -> {
                val tileW = WIDTH / 5
                val tileH = h / 6
                repeat(30) { j ->
                    val i = j % 5
                    val k = j / 5
                    c.saved {
                        translate((i - 2) * p * 260, (k - 2) * p * 200 + p * p * 900)
                        clipRect(i * tileW, k * tileH, (i + 1) * tileW, (k + 1) * tileH)
                        lock(this, 1 - p)
                    }
                }
            }
            10 ->
                for (side in intArrayOf(-1, 1)) {
                    c.saved {
                        translate(side * p * cx, 0f)
                        val left = if (side < 0) 0f else cx
                        clipRect(left, 0f, left + cx, h)
                        lock(this)
                    }
                }
            11 -> {
                val slice = h / 20
                repeat(20) { j ->
                    c.saved {
                        clipRect(0f, j * slice, WIDTH, (j + 1) * slice)
                        val visible = Random.nextFloat() > p
                        translate((Random.nextFloat() - .5f) * 500 * p, 0f)
                        if (visible) lock(this)
                    }
                }
            }
            12 ->
                repeat(380) { j ->
                    val gx = (j % 19) * 42f
                    val gy = (j / 19) * h / 20
                    c.dot(
                        paint,
                        gx + sin(j.toFloat()) * 300 * p + 19,
                        gy - p * p * 500 * (1 + sin(j * 3f)) + 38,
                        30 * (1 - p),
                        effectColor(260 + (j % 19) * 5, 1 - p),
                    )
                }
            13 -> {
                path.rewind()
                path.addOval(
                    cx - p * 700, cy - p * 1300, cx + p * 700, cy + p * 1300,
                    Path.Direction.CW,
                )
                c.saved {
                    clipOutPath(path)
                    lock(this)
                }
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 36f
                paint.color = effectColor(190, 1 - p)
                c.drawPath(path, paint)
            }
            14 -> {
                if (p < .5f) lock(c)
                val alpha = (sin(p * PI.toFloat()).coerceIn(0f, 1f) * 255).toInt()
                c.drawColor(Color.argb(alpha, 255, 245, 220))
            }
            15 ->
                c.saved {
                    translate(cx, 0f)
                    scale(1 - p, 1f)
                    skew(0f, p * .3f)
                    translate(-cx, 0f)
                    lock(this)
                }
            16 -> {
                c.saved {
                    path.rewind()
                    path.addCircle(x, y, p * 1800, Path.Direction.CW)
                    clipOutPath(path)
                    lock(this)
                }
                repeat(3) { j ->
                    val r = p * 1800 - j * 90
                    if (r > 0) {
                        c.arc(paint, x, y, r, 0f, TAU, effectColor(30 + j * 30, 1 - p), 26f)
                    }
                }
            }
        }
    }

    private fun degrees(radians: Float) = radians * 360 / TAU

    companion object {
        private const val WIDTH = 780f
    }
}
