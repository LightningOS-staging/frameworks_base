/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.shared.clocks

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.icu.util.TimeZone
import android.util.TypedValue
import android.view.Gravity
import android.widget.TextView
import com.android.systemui.customization.clocks.DigitalTimeFormatter
import com.android.systemui.customization.clocks.DigitalTimespec
import com.android.systemui.customization.clocks.DigitalTimespecHandler
import com.android.systemui.customization.clocks.TimeKeeper
import com.android.systemui.customization.clocks.view.DefaultClockFaceLayout
import com.android.systemui.plugins.keyguard.VRect
import com.android.systemui.plugins.keyguard.data.model.AlarmData
import com.android.systemui.plugins.keyguard.data.model.WeatherData
import com.android.systemui.plugins.keyguard.data.model.ZenData
import com.android.systemui.plugins.keyguard.ui.clocks.AxisPresetConfig
import com.android.systemui.plugins.keyguard.ui.clocks.ClockAnimations
import com.android.systemui.plugins.keyguard.ui.clocks.ClockAxisStyle
import com.android.systemui.plugins.keyguard.ui.clocks.ClockConfig
import com.android.systemui.plugins.keyguard.ui.clocks.ClockController
import com.android.systemui.plugins.keyguard.ui.clocks.ClockEventListeners
import com.android.systemui.plugins.keyguard.ui.clocks.ClockEvents
import com.android.systemui.plugins.keyguard.ui.clocks.ClockFaceConfig
import com.android.systemui.plugins.keyguard.ui.clocks.ClockFaceController
import com.android.systemui.plugins.keyguard.ui.clocks.ClockFaceEvents
import com.android.systemui.plugins.keyguard.ui.clocks.ClockPickerConfig
import com.android.systemui.plugins.keyguard.ui.clocks.ClockPositionAnimationArgs
import com.android.systemui.plugins.keyguard.ui.clocks.ClockSettings
import com.android.systemui.plugins.keyguard.ui.clocks.ClockViewIds
import com.android.systemui.plugins.keyguard.ui.clocks.ThemeConfig
import com.android.systemui.plugins.keyguard.ui.clocks.TimeFormatKind
import java.io.File
import java.io.PrintWriter
import java.util.Locale

enum class LightningClockFace(
    val id: String,
    val title: String,
    val family: String,
    val width: Int,
    val weight: Int?,
    val stacked: Boolean,
    val scale: Float,
    val file: String? = null,
) {
    STACK("LIGHTNING_STACK", "Stack", "roboto-flex", 130, null, true, 1f),
    WIDE("LIGHTNING_WIDE", "Wide", "sans-serif", 100, null, false, 0.55f, "Unbounded.ttf"),
    SERIF("LIGHTNING_SERIF", "Serif", "serif", 100, null, false, 0.7f, "Fraunces-Regular.ttf"),
    MONO("LIGHTNING_MONO", "Mono", "monospace", 100, null, false, 0.6f, "SpaceMono-Bold.ttf"),
    TALL("LIGHTNING_TALL", "Tall", "sans-serif", 100, 400, true, 1.15f, "BebasNeue-Regular.ttf"),
    THIN("LIGHTNING_THIN", "Thin", "roboto-flex", 90, 200, false, 0.8f);

    fun typeface(weight: Int): Typeface {
        val font = file?.let { File("/product/fonts", it) }
        if (font != null && font.exists()) return Typeface.createFromFile(font)
        return Typeface.create(Typeface.create(family, Typeface.NORMAL), weight, false)
    }

    fun variation(weight: Int) = "'wght' $weight, 'wdth' $width"

    companion object {
        const val DEFAULT_WEIGHT = 800
        val WEIGHTS = (300..1000 step 100).toList()

        fun of(id: String?) = entries.firstOrNull { it.id == id }

        fun pickerConfig(face: LightningClockFace, settings: ClockSettings): ClockPickerConfig {
            val thumbnail = LightningClockThumbnail(face)
            val presets =
                AxisPresetConfig(
                    listOf(
                        AxisPresetConfig.Group(
                            WEIGHTS.map { ClockAxisStyle("wght", it.toFloat()) },
                            thumbnail,
                        )
                    )
                )
            val weight = settings.axes["wght"] ?: (face.weight ?: DEFAULT_WEIGHT).toFloat()
            return ClockPickerConfig(
                face.id,
                face.title,
                face.title,
                thumbnail,
                isReactiveToTone = true,
                presetConfig =
                    presets.copy(current = presets.findStyle(ClockAxisStyle("wght", weight))),
            )
        }
    }
}

private class LightningClockThumbnail(private val face: LightningClockFace) : Drawable() {
    private val paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            color = Color.GRAY
            typeface = face.typeface(face.weight ?: LightningClockFace.DEFAULT_WEIGHT)
            fontVariationSettings =
                face.variation(face.weight ?: LightningClockFace.DEFAULT_WEIGHT)
        }

    override fun draw(canvas: Canvas) {
        val lines = if (face.stacked) listOf("10", "24") else listOf("10:24")
        paint.textSize = bounds.height() * if (face.stacked) 0.42f else 0.3f * face.scale + 0.1f
        val metrics = paint.fontMetrics
        val height = paint.textSize * 0.95f
        var baseline =
            bounds.exactCenterY() - height * lines.size / 2f + height / 2f -
                (metrics.ascent + metrics.descent) / 2f
        lines.forEach {
            canvas.drawText(it, bounds.exactCenterX(), baseline, paint)
            baseline += height
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT

    override fun getIntrinsicWidth() = 200

    override fun getIntrinsicHeight() = 200
}

private class LightningClockFaceController(
    private val context: Context,
    private val face: LightningClockFace,
    private val settings: ClockSettings,
    private val formatter: DigitalTimeFormatter,
    private val large: Boolean,
) : ClockFaceController {
    private val timespec =
        DigitalTimespecHandler(DigitalTimespec.TIME_FULL_FORMAT, formatter)
    private val weight =
        settings.axes["wght"]?.toInt() ?: face.weight ?: LightningClockFace.DEFAULT_WEIGHT

    override val config = ClockFaceConfig()
    override var theme = ThemeConfig(isDarkTheme = true, settings.seedColor)

    override val view: TextView =
        TextView(context).also {
            it.id =
                if (large) ClockViewIds.LOCKSCREEN_CLOCK_VIEW_LARGE
                else ClockViewIds.LOCKSCREEN_CLOCK_VIEW_SMALL
            it.gravity = if (large) Gravity.CENTER else Gravity.START
            it.typeface = face.typeface(weight)
            it.fontVariationSettings = face.variation(weight)
            it.includeFontPadding = false
            it.setLineSpacing(0f, 0.85f)
        }

    override val layout = DefaultClockFaceLayout(view)

    fun update() {
        val time = timespec.getText().toString()
        view.text = if (large && face.stacked) time.replace(":", "\n") else time
        view.contentDescription = time
    }

    override val events =
        object : ClockFaceEvents {
            override fun onTimeTick() = update()

            override fun onThemeChanged(theme: ThemeConfig) {
                this@LightningClockFaceController.theme = theme
                view.setTextColor(theme.getDefaultColor(context))
            }

            override fun onFontSettingChanged(fontSizePx: Float) {
                val scale = if (large) face.scale else 1f
                view.setTextSize(TypedValue.COMPLEX_UNIT_PX, fontSizePx * scale)
            }

            override fun onTargetRegionChanged(targetRegion: VRect) {}

            override fun onSecondaryDisplayChanged(onSecondaryDisplay: Boolean) {}
        }

    override val animations =
        object : ClockAnimations {
            override fun enter() {}

            override fun doze(fraction: Float) {}

            override fun fold(fraction: Float) {}

            override fun charge() {}

            override fun onPickerCarouselSwiping(swipingFraction: Float) {}

            override fun onPositionAnimated(args: ClockPositionAnimationArgs) {}

            override fun onFidgetTap(x: Float, y: Float) {}

            override fun onFontAxesChanged(style: ClockAxisStyle) {
                val next = style["wght"]?.toInt() ?: return
                view.typeface = face.typeface(next)
                view.fontVariationSettings = face.variation(next)
            }
        }
}

class LightningClockController(
    context: Context,
    private val face: LightningClockFace,
    settings: ClockSettings,
    timeKeeper: TimeKeeper,
) : ClockController {
    private val formatter = DigitalTimeFormatter("hh:mm", timeKeeper)

    override val smallClock: ClockFaceController
    override val largeClock: ClockFaceController
    private val faces: List<LightningClockFaceController>

    init {
        val small = LightningClockFaceController(context, face, settings, formatter, false)
        val large = LightningClockFaceController(context, face, settings, formatter, true)
        smallClock = small
        largeClock = large
        faces = listOf(small, large)
    }

    override val config = ClockConfig(face.id, face.title, face.title)

    override val eventListeners = ClockEventListeners()

    override val events =
        object : ClockEvents {
            override fun onTimeZoneChanged(timeZone: TimeZone) {
                formatter.timeKeeper.timeZone = timeZone
                faces.forEach { it.update() }
            }

            override fun onTimeFormatChanged(formatKind: TimeFormatKind) {
                formatter.formatKind = formatKind
                faces.forEach { it.update() }
            }

            override fun onLocaleChanged(locale: Locale) {
                formatter.locale = locale
                faces.forEach { it.update() }
            }

            override fun onWeatherDataChanged(data: WeatherData) {}

            override fun onAlarmDataChanged(data: AlarmData) {}

            override fun onZenDataChanged(data: ZenData) {}
        }

    override fun initialize(isDarkTheme: Boolean, dozeFraction: Float, foldFraction: Float) {
        faces.forEach {
            it.events.onThemeChanged(it.theme.copy(isDarkTheme = isDarkTheme))
            it.update()
        }
    }

    override fun dump(pw: PrintWriter) {}
}
