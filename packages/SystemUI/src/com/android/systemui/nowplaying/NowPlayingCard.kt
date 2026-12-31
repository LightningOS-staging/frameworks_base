/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.nowplaying

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils

internal fun nowPlayingColors(albumColor: Int?): Pair<Int, Int> {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(albumColor ?: 0xFFD9568F.toInt(), hsl)
    hsl[1] = hsl[1].coerceAtLeast(0.6f)
    hsl[2] = hsl[2].coerceIn(0.55f, 0.7f)
    val first = ColorUtils.HSLToColor(hsl)
    hsl[0] = (hsl[0] + 320f) % 360f
    hsl[2] = 0.5f
    return first to ColorUtils.HSLToColor(hsl)
}

internal class NowPlayingCard(private val density: Float, private val note: Drawable?) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val matrix = Matrix()
    private val rect = RectF()

    val bounds = RectF()

    private fun dp(value: Float) = value * density

    fun draw(
        canvas: Canvas,
        width: Int,
        height: Int,
        position: Float,
        title: String,
        artist: String,
        titlePaint: TextPaint,
        artistPaint: TextPaint,
        backdrop: Drawable?,
    ) {
        val state = NowPlayingOverlayState.state.value
        val cardWidth = minOf(dp(280f), width - dp(32f))
        val left = (width - cardWidth) / 2f
        val top = (height * position - dp(33f)).coerceIn(0f, maxOf(0f, height - dp(180f)))
        bounds.set(left, top, left + cardWidth, top + dp(66f))
        val (first, second) = nowPlayingColors(state.albumArtColor)

        if (canvas.isHardwareAccelerated) {
            backdrop?.setBounds(
                bounds.left.toInt(),
                bounds.top.toInt(),
                bounds.right.toInt(),
                bounds.bottom.toInt(),
            )
            backdrop?.draw(canvas)
        }

        canvas.save()
        path.reset()
        path.addRoundRect(bounds, dp(33f), dp(33f), Path.Direction.CW)
        canvas.clipPath(path)
        paint.shader = null
        paint.color = 0x29FFFFFF
        canvas.drawRect(bounds, paint)
        drawWave(canvas, bounds.left, bounds.bottom, cardWidth, first, state.isPlaying)
        canvas.restore()

        drawArt(canvas, left + dp(35f), top + dp(33f), dp(25f), first, second, state.albumArt, state.isPlaying)

        val textLeft = left + dp(72f)
        val textWidth = cardWidth - dp(72f + 52f)
        drawLine(canvas, title, textLeft, top + dp(28f), textWidth, titlePaint, 255)
        drawLine(canvas, artist, textLeft, top + dp(46f), textWidth, artistPaint, 191)
        drawBars(canvas, bounds.right - dp(44f), top + dp(33f), first, state.isPlaying)
    }

    fun drawAlwaysOn(
        canvas: Canvas,
        width: Int,
        height: Int,
        title: String,
        artist: String,
        titlePaint: TextPaint,
        artistPaint: TextPaint,
    ) {
        val state = NowPlayingOverlayState.state.value
        val (first, second) = nowPlayingColors(state.albumArtColor)
        val cx = width / 2f
        val top = height * 0.41f
        rect.set(cx - dp(60f), top, cx + dp(60f), top + dp(120f))
        paint.shader =
            LinearGradient(rect.left, rect.top, rect.right, rect.bottom, first, second, Shader.TileMode.CLAMP)
        paint.color = Color.BLACK
        paint.alpha = 204
        state.albumArt?.takeIf { !it.isRecycled }?.let {
            val scale = rect.width() / minOf(it.width, it.height)
            matrix.setScale(scale, scale)
            matrix.postTranslate(cx - it.width * scale / 2f, rect.centerY() - it.height * scale / 2f)
            paint.shader =
                BitmapShader(it, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(matrix)
                }
        }
        canvas.drawRoundRect(rect, dp(30f), dp(30f), paint)
        val textWidth = width - dp(64f)
        drawLine(canvas, title, cx, top + dp(164f), textWidth, titlePaint, 255, centered = true)
        drawLine(canvas, artist, cx, top + dp(184f), textWidth, artistPaint, 153, centered = true)
        drawBars(canvas, cx - dp(11f), top + dp(218f), first, false)
        bounds.set(cx - dp(120f), top, cx + dp(120f), top + dp(228f))
    }

    private fun drawLine(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        source: TextPaint,
        alpha: Int,
        centered: Boolean = false,
    ) {
        val line = TextPaint(source)
        line.textAlign = if (centered) Paint.Align.CENTER else Paint.Align.LEFT
        line.alpha = alpha
        val shown = TextUtils.ellipsize(text, line, maxWidth, TextUtils.TruncateAt.END)
        canvas.drawText(shown, 0, shown.length, x, y, line)
    }

    private fun drawWave(canvas: Canvas, left: Float, bottom: Float, width: Float, color: Int, running: Boolean) {
        val period = dp(40f)
        val crest = bottom - dp(16f) * 0.45f
        val swing = dp(16f) * 0.5f
        val phase = if (running) (SystemClock.uptimeMillis() % 1400) / 1400f else 0f
        var x = left - period * phase
        path.reset()
        path.moveTo(x, bottom)
        path.lineTo(x, crest)
        while (x < left + width + period) {
            path.quadTo(x + period / 4, crest - swing, x + period / 2, crest)
            path.quadTo(x + period * 3 / 4, crest + swing, x + period, crest)
            x += period
        }
        path.lineTo(x, bottom)
        path.close()
        paint.shader = null
        paint.color = color
        paint.alpha = 230
        canvas.drawPath(path, paint)
    }

    private fun drawArt(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        radius: Float,
        first: Int,
        second: Int,
        art: Bitmap?,
        spinning: Boolean,
    ) {
        canvas.save()
        if (spinning) canvas.rotate((SystemClock.uptimeMillis() % 9000) / 9000f * 360f, cx, cy)
        paint.color = Color.BLACK
        if (art != null && !art.isRecycled) {
            val scale = radius * 2 / minOf(art.width, art.height)
            matrix.setScale(scale, scale)
            matrix.postTranslate(cx - art.width * scale / 2f, cy - art.height * scale / 2f)
            paint.shader =
                BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
                    setLocalMatrix(matrix)
                }
            canvas.drawCircle(cx, cy, radius, paint)
        } else {
            paint.shader =
                LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius, first, second, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius, paint)
            note?.let {
                val half = (radius * 0.42f).toInt()
                it.setBounds(cx.toInt() - half, cy.toInt() - half, cx.toInt() + half, cy.toInt() + half)
                it.setTint(Color.WHITE)
                it.draw(canvas)
            }
        }
        paint.shader = null
        canvas.restore()
    }

    private fun drawBars(canvas: Canvas, left: Float, centerY: Float, color: Int, running: Boolean) {
        paint.shader = null
        paint.color = color
        val time = SystemClock.uptimeMillis()
        BARS.forEachIndexed { index, full ->
            val cycle = 520 + index * 130
            val wave = kotlin.math.abs((time % cycle) / cycle.toFloat() * 2f - 1f)
            val level = if (running) 0.3f + 0.7f * wave else 0.3f
            val half = dp(full) * level / 2f
            val x = left + dp(6f) * index
            canvas.drawRoundRect(x, centerY - half, x + dp(3f), centerY + half, dp(2f), dp(2f), paint)
        }
    }

    private companion object {
        val BARS = floatArrayOf(12f, 18f, 9f, 15f)
    }
}
