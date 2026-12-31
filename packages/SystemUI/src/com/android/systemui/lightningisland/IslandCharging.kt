/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.SweepGradient
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

enum class IslandChargingStyle {
    RING,
    TIDE,
    HALO,
    STREAM,
    SEGMENTS,
    AURORA,
    WHISPER,
}

internal fun chargingCardHeight(style: IslandChargingStyle): Dp =
    when (style) {
        IslandChargingStyle.RING -> 120.dp
        IslandChargingStyle.TIDE -> 176.dp
        IslandChargingStyle.HALO -> 176.dp
        IslandChargingStyle.STREAM -> 176.dp
        IslandChargingStyle.SEGMENTS -> 176.dp
        IslandChargingStyle.AURORA -> 176.dp
        IslandChargingStyle.WHISPER -> 56.dp
    }

private fun level(activity: IslandActivity, now: Long) = activity.progress?.invoke(now) ?: 0f

@Composable
internal fun ChargingPill(
    activity: IslandActivity,
    now: Long,
    width: Dp,
    style: IslandChargingStyle,
) {
    val level = level(activity, now)
    when (style) {
        IslandChargingStyle.RING ->
            ChargingPillRow(activity.short(now), width) { BoltRing(activity, level) }
        IslandChargingStyle.TIDE ->
            ChargingPillRow(
                activity.short(now),
                width,
                Modifier.tide(level, activity.accent, horizontal = true),
            ) {
                Bolt(activity, 14.dp)
            }
        IslandChargingStyle.HALO ->
            ChargingPillRow(
                activity.short(now),
                width,
                Modifier.halo(PillHeight / 2),
            ) {
                Box(
                    Modifier.padding(start = 6.dp)
                        .size(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(activity.accent)
                )
            }
        IslandChargingStyle.STREAM ->
            ChargingPillRow(
                activity.short(now),
                width,
                Modifier.stream(activity.accent, rising = false),
            ) {
                Bolt(activity, 14.dp)
            }
        IslandChargingStyle.SEGMENTS ->
            ChargingPillRow(activity.short(now), width) {
                Segments(level, 5, activity.accent, Modifier.size(27.dp, 14.dp), 3.dp)
            }
        IslandChargingStyle.AURORA ->
            ChargingPillRow(activity.short(now), width, Modifier.aurora()) {
                Box(
                    Modifier.padding(start = 4.dp)
                        .size(12.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Brush.sweepGradient(AuroraColors + AuroraColors.first()))
                )
            }
        IslandChargingStyle.WHISPER ->
            ChargingPillRow(activity.short(now), width) {
                Box(Modifier.padding(start = 3.dp)) { Bolt(activity, 14.dp) }
            }
    }
}

@Composable
internal fun ChargingCard(
    activity: IslandActivity,
    now: Long,
    width: Dp,
    height: Dp,
    style: IslandChargingStyle,
    entrance: IslandContentStyle,
) {
    val level = level(activity, now)
    val percent = (level * 100).roundToInt()
    val details = activity.subtitle.toString().ifEmpty { activity.title.toString() }
    Box(Modifier.size(width, height).islandContent(entrance, 0)) {
        when (style) {
            IslandChargingStyle.RING -> RingCard(activity, level, percent, details)
            IslandChargingStyle.TIDE -> TideCard(activity, level, percent, details)
            IslandChargingStyle.HALO -> HaloCard(activity, percent, details)
            IslandChargingStyle.STREAM -> StreamCard(activity, percent, details)
            IslandChargingStyle.SEGMENTS -> SegmentsCard(activity, level, percent, details)
            IslandChargingStyle.AURORA -> AuroraCard(activity, level, percent, details)
            IslandChargingStyle.WHISPER -> WhisperCard(activity, level, percent, details)
        }
    }
}

@Composable
private fun ChargingPillRow(
    text: String,
    width: Dp,
    modifier: Modifier = Modifier,
    start: @Composable () -> Unit,
) {
    Box(Modifier.size(width, PillHeight).then(modifier)) {
        Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) { start() }
        Text(
            text,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 9.dp),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}

@Composable
private fun Bolt(activity: IslandActivity, size: Dp) {
    activity.icon?.let { Glyph(it, activity.accent, size) }
}

@Composable
private fun BoltRing(activity: IslandActivity, level: Float) {
    ChargeRing(level, activity.accent, 20.dp, 2.5.dp) { Bolt(activity, 10.dp) }
}

@Composable
private fun Percent(percent: Int, accent: Color, fontSize: TextUnit = 60.sp) {
    Row {
        Text(
            percent.toString(),
            modifier = Modifier.alignByBaseline(),
            color = Color.White,
            fontSize = fontSize,
            lineHeight = fontSize,
            fontWeight = FontWeight(250),
        )
        Text(
            "%",
            modifier = Modifier.alignByBaseline().padding(start = 3.dp),
            color = accent,
            fontSize = fontSize / 2.7f,
        )
    }
}

@Composable
private fun Details(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        color = Subtle,
        fontSize = 13.sp,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
}

@Composable
private fun RingCard(activity: IslandActivity, level: Float, percent: Int, details: String) {
    Row(
        Modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        ChargeRing(level, activity.accent, 84.dp, 9.dp) { Bolt(activity, 30.dp) }
        Column(Modifier.weight(1f)) {
            Percent(percent, activity.accent, 40.sp)
            Details(details)
        }
    }
}

@Composable
private fun Modifier.tide(level: Float, color: Color, horizontal: Boolean): Modifier {
    val phase by loop(4_000)
    return drawBehind {
        val turn = (2 * PI).toFloat()
        if (horizontal) {
            val edge = size.width * level
            val path = Path()
            path.moveTo(0f, 0f)
            for (step in 0..12) {
                val y = size.height * step / 12f
                path.lineTo(edge + 3.dp.toPx() * sin((step / 12f + phase) * turn), y)
            }
            path.lineTo(0f, size.height)
            path.close()
            drawPath(path, color, alpha = 0.34f)
        } else {
            listOf(-1f to 0.18f, 1f to 0.34f).forEach { (direction, alpha) ->
                val surface = size.height * (1f - level) - 3.dp.toPx() * (direction - 1f)
                val path = Path()
                path.moveTo(0f, size.height)
                for (step in 0..40) {
                    val x = size.width * step / 40f
                    val wave = sin((step / 16f + phase * direction) * turn)
                    path.lineTo(x, surface + 5.dp.toPx() * wave)
                }
                path.lineTo(size.width, size.height)
                path.close()
                drawPath(path, color, alpha = alpha)
            }
        }
    }
}

@Composable
private fun TideCard(activity: IslandActivity, level: Float, percent: Int, details: String) {
    Column(
        Modifier.fillMaxSize()
            .tide(level, activity.accent, horizontal = false)
            .padding(horizontal = 26.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Bolt(activity, 14.dp)
            Text(
                activity.title.toString(),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Percent(percent, activity.accent)
        Details(details)
    }
}

@Composable
private fun Modifier.halo(radius: Dp): Modifier {
    val phase by loop(3_200)
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE } }
    val matrix = remember { Matrix() }
    return drawBehind {
        val width = 2.dp.toPx()
        val shader =
            SweepGradient(
                size.width / 2f,
                size.height / 2f,
                intArrayOf(
                    0x1CFFFFFF,
                    0x1CFFFFFF,
                    0xB06F7DFF.toInt(),
                    0xFFC9B8FF.toInt(),
                    0xFFFFFFFF.toInt(),
                    0x1CFFFFFF,
                ),
                floatArrayOf(0f, 0.28f, 0.58f, 0.8f, 0.92f, 1f),
            )
        matrix.setRotate(phase * 360f, size.width / 2f, size.height / 2f)
        shader.setLocalMatrix(matrix)
        paint.shader = shader
        paint.strokeWidth = width
        val corner = radius.toPx() - width / 2f
        drawIntoCanvas {
            it.nativeCanvas.drawRoundRect(
                width / 2f,
                width / 2f,
                size.width - width / 2f,
                size.height - width / 2f,
                corner,
                corner,
                paint,
            )
        }
    }
}

@Composable
private fun HaloCard(activity: IslandActivity, percent: Int, details: String) {
    Column(
        Modifier.fillMaxSize().halo(40.dp).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Percent(percent, activity.accent, 68.sp)
        Details(details)
    }
}

@Composable
private fun Modifier.stream(color: Color, rising: Boolean): Modifier {
    val phase by loop(2_400)
    return drawBehind {
        if (rising) {
            repeat(44) {
                val travel = (phase + it * 0.618f) % 1f
                val spread = (it * 0.377f) % 1f - 0.5f
                val x = size.width * (0.5f + spread * (0.7f - 0.45f * travel))
                drawCircle(
                    color,
                    (2.dp + 1.5.dp * ((it % 3) / 2f)).toPx() * (1f - 0.6f * travel),
                    Offset(x, size.height - 100.dp.toPx() * travel),
                    alpha = sin(travel * PI.toFloat()),
                )
            }
            val port = Size(68.dp.toPx(), 4.dp.toPx())
            val corner = CornerRadius(port.height)
            val origin = Offset((size.width - port.width) / 2f, size.height - port.height)
            drawRoundRect(color, origin, port, corner)
        } else {
            repeat(6) {
                val travel = (phase * 2f + it / 6f) % 1f
                val x = 24.dp.toPx() + (size.width - 70.dp.toPx()) * travel
                val y = size.height * (0.35f + 0.06f * (it % 5))
                drawCircle(color, 1.5.dp.toPx(), Offset(x, y), alpha = sin(travel * PI.toFloat()))
            }
        }
    }
}

@Composable
private fun StreamCard(activity: IslandActivity, percent: Int, details: String) {
    Column(
        Modifier.fillMaxSize().stream(activity.accent, rising = true).padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Percent(percent, activity.accent)
        Details(details)
    }
}

@Composable
private fun Segments(level: Float, count: Int, color: Color, modifier: Modifier, gap: Dp) {
    val phase by loop(2_400)
    Canvas(modifier) {
        val space = gap.toPx()
        val bar = (size.width - space * (count - 1)) / count
        val lit = (level * count).roundToInt()
        repeat(count) {
            val on = it < lit
            val pulse =
                if (on) maxOf(0f, 1f - 5f * abs(phase * 1.4f - it / count.toFloat() - 0.2f))
                else 0f
            val tall = size.height * (0.82f + 0.18f * pulse)
            drawRoundRect(
                if (on) color else Color.White,
                Offset(it * (bar + space), (size.height - tall) / 2f),
                Size(bar, tall),
                CornerRadius(bar / 2f),
                alpha = if (on) 0.55f + 0.45f * pulse else 0.15f,
            )
        }
    }
}

@Composable
private fun SegmentsCard(activity: IslandActivity, level: Float, percent: Int, details: String) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Percent(percent, activity.accent)
            Text(
                details.replace(" · ", "\n"),
                color = Subtle,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.End,
            )
        }
        Segments(level, 25, activity.accent, Modifier.fillMaxWidth().height(46.dp), 5.dp)
    }
}

private val AuroraColors = listOf(Color(0xFF5B50C8), Color(0xFF2F9D93), Color(0xFFB5648F))

@Composable
private fun Modifier.aurora(): Modifier {
    val phase by loop(12_000)
    return drawBehind {
        AuroraColors.forEachIndexed { index, color ->
            val angle = (phase + index / 3f) * 2f * PI.toFloat()
            val center =
                Offset(
                    size.width * (0.2f + 0.3f * index + 0.12f * sin(angle)),
                    size.height * (if (index == 2) 0f else 1f) + size.height * 0.15f * sin(angle * 2f),
                )
            val radius = maxOf(size.width * 0.42f, size.height)
            drawCircle(
                Brush.radialGradient(
                    listOf(color.copy(alpha = 0.62f), Color.Transparent),
                    center,
                    radius,
                ),
                radius,
                center,
            )
        }
    }
}

@Composable
private fun AuroraCard(activity: IslandActivity, level: Float, percent: Int, details: String) {
    Column(
        Modifier.fillMaxSize().aurora().padding(horizontal = 26.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            activity.title.toString(),
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Percent(percent, activity.accent)
        Box(
            Modifier.fillMaxWidth()
                .height(3.dp)
                .drawBehind {
                    val corner = CornerRadius(size.height)
                    drawRoundRect(Color.White, cornerRadius = corner, alpha = 0.15f)
                    drawRoundRect(
                        Color.White,
                        size = Size(size.width * level, size.height),
                        cornerRadius = corner,
                    )
                }
        )
        Details(details)
    }
}

@Composable
private fun WhisperCard(activity: IslandActivity, level: Float, percent: Int, details: String) {
    Box(
        Modifier.fillMaxSize().drawBehind {
            val line = 2.dp.toPx()
            drawRect(activity.accent, Offset(0f, size.height - line), Size(size.width * level, line))
        }
    ) {
        Row(
            Modifier.fillMaxSize().padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Bolt(activity, 22.dp)
            Text(
                details,
                modifier = Modifier.weight(1f),
                color = Color.White,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                "$percent%",
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
