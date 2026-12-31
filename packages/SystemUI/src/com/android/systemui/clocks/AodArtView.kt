/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.clocks

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.os.BatteryManager
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.View
import com.android.systemui.Dependency
import com.android.systemui.plugins.statusbar.StatusBarStateController
import com.android.systemui.tuner.TunerService
import java.text.NumberFormat
import java.util.Calendar
import java.util.Locale

class AodArtView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : View(context, attrs), TunerService.Tunable {

    private val tunerService = Dependency.get(TunerService::class.java)
    private val stateController = Dependency.get(StatusBarStateController::class.java)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var style = 0
    private var dozing = false

    private val stateListener = object : StatusBarStateController.StateListener {
        override fun onDozingChanged(isDozing: Boolean) {
            dozing = isDozing
            refresh()
        }
    }

    private val tickReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            refresh()
        }
    }

    init {
        visibility = GONE
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        tunerService.addTunable(this, KEY)
        stateController.addCallback(stateListener)
        dozing = stateController.isDozing
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction("com.android.systemui.doze.pulse")
        }
        context.registerReceiver(tickReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        tunerService.removeTunable(this)
        stateController.removeCallback(stateListener)
        context.unregisterReceiver(tickReceiver)
    }

    override fun onTuningChanged(key: String?, newValue: String?) {
        style = TunerService.parseInteger(newValue, 0)
        refresh()
    }

    private fun refresh() {
        visibility = if (dozing && style in 1..4) VISIBLE else GONE
        if (visibility == VISIBLE) {
            translationX = dp((-4..4).random().toFloat())
            translationY = dp((-4..4).random().toFloat())
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), dp(395f).toInt())
    }

    private fun dp(value: Float) = value * resources.displayMetrics.density

    private fun stroke(color: Int, width: Float) = paint.apply {
        reset()
        isAntiAlias = true
        this.color = color
        style = Paint.Style.STROKE
        strokeWidth = dp(width)
        strokeCap = Paint.Cap.ROUND
    }

    private fun text(canvas: Canvas, value: String, y: Float, size: Float, weight: Int, color: Int) {
        paint.reset()
        paint.isAntiAlias = true
        paint.color = color
        paint.textSize = dp(size)
        paint.textAlign = Paint.Align.CENTER
        paint.typeface = Typeface.create(Typeface.SANS_SERIF, weight, false)
        canvas.drawText(value, width / 2f, dp(y), paint)
    }

    override fun onDraw(canvas: Canvas) {
        val now = Calendar.getInstance()
        val is24 = DateFormat.is24HourFormat(context)
        val hour = DateFormat.format(if (is24) "HH" else "hh", now).toString()
        val minute = DateFormat.format("mm", now).toString()
        val time = DateFormat.format(if (is24) "HH:mm" else "h:mm", now).toString()
        val cx = width / 2f
        when (style) {
            1 -> drawDial(canvas, now, cx)
            2 -> {
                text(canvas, hour, 130f, 150f, 100, STACKED_COLOR)
                text(canvas, minute, 270f, 150f, 100, STACKED_COLOR)
            }
            3 -> {
                drawLineArt(canvas, cx)
                text(canvas, time, 325f, 34f, 200, LINE_COLOR)
            }
            4 -> {
                drawRing(canvas, cx)
                text(canvas, time, 138f, 52f, 200, Color.WHITE)
            }
        }
        val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEdMMMM")
        text(canvas, DateFormat.format(pattern, now).toString(), 355f, 15f, 400, INFO_COLOR)
        text(canvas, NumberFormat.getPercentInstance().format(battery() / 100.0),
                382f, 13f, 400, INFO_COLOR)
    }

    private fun battery() = context.getSystemService(BatteryManager::class.java)
        .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    private fun drawDial(canvas: Canvas, now: Calendar, cx: Float) {
        val cy = dp(120f)
        stroke(DIAL_COLOR, 2f).pathEffect = DashPathEffect(floatArrayOf(dp(2f), dp(17f)), 0f)
        canvas.drawCircle(cx, cy, dp(110f), paint)
        val minute = now.get(Calendar.MINUTE)
        hand(canvas, cx, cy, (now.get(Calendar.HOUR) + minute / 60f) * 30f, 59f)
        hand(canvas, cx, cy, minute * 6f, 87f)
        stroke(DIAL_COLOR, 3f).style = Paint.Style.FILL
        canvas.drawCircle(cx, cy, dp(5f), paint)
    }

    private fun hand(canvas: Canvas, cx: Float, cy: Float, degrees: Float, length: Float) {
        canvas.save()
        canvas.rotate(degrees, cx, cy)
        canvas.drawLine(cx, cy, cx, cy - dp(length), stroke(DIAL_COLOR, 3f))
        canvas.restore()
    }

    private fun drawLineArt(canvas: Canvas, cx: Float) {
        canvas.save()
        canvas.translate(cx - dp(180f), dp(-10f))
        canvas.scale(dp(1f), dp(1f))
        val line = stroke(LINE_COLOR, 0f).apply { strokeWidth = 2.5f }
        canvas.drawCircle(250f, 70f, 34f, line)
        val hills = Path().apply {
            moveTo(20f, 230f)
            cubicTo(80f, 130f, 120f, 140f, 175f, 215f)
            cubicTo(215f, 150f, 270f, 140f, 340f, 230f)
            moveTo(40f, 260f)
            lineTo(320f, 260f)
            moveTo(90f, 280f)
            lineTo(270f, 280f)
        }
        canvas.drawPath(hills, line)
        canvas.restore()
    }

    private fun drawRing(canvas: Canvas, cx: Float) {
        val cy = dp(120f)
        val r = dp(106f)
        canvas.drawCircle(cx, cy, r, stroke(RING_TRACK_COLOR, 8f))
        canvas.drawArc(cx - r, cy - r, cx + r, cy + r, -90f, battery() * 3.6f, false,
                stroke(RING_COLOR, 8f))
    }

    companion object {
        const val KEY = "system:aod_art_style"

        private val DIAL_COLOR = Color.rgb(0x8f, 0x9b, 0xff)
        private val STACKED_COLOR = Color.rgb(0xd9, 0xdd, 0xff)
        private val LINE_COLOR = Color.rgb(0xff, 0xc4, 0x8a)
        private val RING_COLOR = Color.rgb(0x35, 0xd3, 0x9a)
        private val RING_TRACK_COLOR = Color.rgb(0x16, 0x22, 0x1f)
        private val INFO_COLOR = Color.rgb(0xb9, 0xbe, 0xd6)
    }
}
