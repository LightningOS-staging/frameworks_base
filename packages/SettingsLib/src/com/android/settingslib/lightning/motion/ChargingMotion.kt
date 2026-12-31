/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settingslib.lightning.motion

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object ChargingMotion {
    const val FIRST_STYLE = 8
    const val COUNT = 29
    const val LAST_STYLE = FIRST_STYLE + COUNT - 1
    const val RETIRED_STYLE = 34
    const val SURGE_STYLE = 36
    const val SURGE_SETTLED = 2.4f
    private const val SURGE = 0xFF2FE0A0.toInt()

    private const val H = 740f
    private const val CY = 400f
    private const val DEG = 180f / PI_F
    private const val WHITE = -1
    private val BOLT = floatArrayOf(
            .20f, -1f, -.56f, .10f, -.10f, .06f, -.28f, 1f, .56f, -.20f, .08f, -.14f)

    fun isMotion(style: Int) = style in FIRST_STYLE..LAST_STYLE

    @JvmStatic
    @JvmOverloads
    fun draw(canvas: Canvas, width: Int, height: Int, style: Int, t: Float, level: Int,
            watts: Int, minutesToFull: Int = 0) {
        if (width <= 0 || height <= 0 || !isMotion(style)) return
        val scale = min(width / W, height / H)
        val count = canvas.save()
        canvas.translate((width - W * scale) / 2f, (height - H * scale) / 2f)
        canvas.scale(scale, scale)
        val speed = if (watts < 10) .5f else if (watts < 45) 1f else 1.8f
        Frame(MotionCanvas(canvas), t, level.coerceIn(0, 100), watts, speed, minutesToFull)
                .draw(style - FIRST_STYLE)
        if (watts > 0) {
            val footer = MotionCanvas(canvas)
            footer.round(140f, 672f, 80f, 34f, 17f, 0x99000000.toInt())
            footer.text("$watts W", 180f, 689f, 13f, WHITE, 600)
        }
        canvas.restoreToCount(count)
    }

    private class Frame(
        val m: MotionCanvas,
        val t: Float,
        val lvl: Int,
        val watts: Int,
        val v: Float,
        val minutes: Int,
    ) {
        val c = m.canvas
        val k = lvl / 100f

        fun pct(x: Float, y: Float, size: Float, color: Int = WHITE) =
            m.text("$lvl%", x, y, size, color, 800)

        fun bolt(x: Float, y: Float, s: Float) = Path().apply {
            for (i in BOLT.indices step 2) {
                val px = x + BOLT[i] * s
                val py = y + BOLT[i + 1] * s
                if (i == 0) moveTo(px, py) else lineTo(px, py)
            }
            close()
        }

        fun arc(cx: Float, cy: Float, r: Float, start: Float, end: Float) = Path().apply {
            addArc(RectF(cx - r, cy - r, cx + r, cy + r), start * DEG, (end - start) * DEG)
        }

        fun wave(base: Float, fn: (Float) -> Float) = Path().apply {
            moveTo(0f, H)
            var x = 0f
            while (x <= W) {
                lineTo(x, base + fn(x))
                x += 8f
            }
            lineTo(W, H)
        }

        fun draw(index: Int) {
            when (index) {
                0 -> boltFill()
                1 -> liquidTank()
                2 -> arcRing()
                3 -> tickDial()
                4 -> cellStack()
                5 -> fizzJar()
                6 -> electronOrbit()
                7 -> stormStrike()
                8 -> plasmaOrb()
                9 -> circuitFeed()
                10 -> electronRush()
                11 -> equalizer()
                12 -> honeycomb()
                13 -> aurora()
                14 -> summit()
                15 -> rainfall()
                16 -> pixelStack()
                17 -> spiralWind()
                18 -> coilPulse()
                19 -> speedDigits()
                20 -> helixCharge()
                21 -> wattGauge()
                22 -> scopeWave()
                23 -> constellation()
                24 -> chargeBloom()
                25 -> borderRun()
                27 -> gearDrive()
                28 -> surge()
            }
        }

        fun surge() {
            m.background(0xFF04070D.toInt())
            val height = 490f * ease(cl(t / 1.2f))
            val beam = .8f * (1f - cl(t - 1.4f))
            if (height > 0f && beam > 0f) {
                m.rect(80f, H - height, 200f, height, m.linear(0f, H - height, 0f, H,
                        alpha(SURGE, 0f), alpha(SURGE, beam)))
            }
            for (i in 0 until 11) {
                val q = cl((t - rnd(i) * .9f) / 1.5f)
                if (q <= 0f || q >= 1f) continue
                m.disc(90f + rnd(i + 20) * 180f, H - 40f - 260f * ease(q), 3f,
                        alpha(0xFF9FF5D2.toInt(), sin(q * PI_F)))
            }
            val s = ease(cl((t - .6f) / .9f))
            val y = 40f * (s - 1f)
            pct(180f, 470f + y, 40f, alpha(WHITE, s))
            val state = when {
                lvl >= 100 -> "Fully charged"
                watts >= 18 -> "Fast charging"
                else -> "Charging"
            }
            m.text(state, 180f, 506f + y, 14f, alpha(WHITE, .8f * s), 500)
            if (minutes > 0 && lvl < 100) {
                m.round(93f, 600f, 174f, 50f, 25f, alpha(0xFF0D1B18.toInt(), s))
                m.roundStroke(93f, 600f, 174f, 50f, 25f, alpha(SURGE, s), 1.5f)
                m.text("\u26a1 Full in $minutes min", 180f, 625f, 14f, alpha(WHITE, s), 600)
            }
        }

        fun boltFill() {
            m.background(0xFF05060D.toInt())
            val shape = bolt(180f, 390f, 170f)
            val y = 560f - 340f * k
            c.save()
            c.clipPath(shape)
            m.fill(wave(y) { sin(it / 30f + t * 3f * v) * 9f },
                    m.linear(0f, y, 0f, 560f, 0xFFFFE45C.toInt(), 0xFFFF7A00.toInt()))
            c.restore()
            m.stroke(shape, 0xFFFFD23C.toInt(), 3f)
            pct(180f, 615f, 48f, 0xFFFFD23C.toInt())
        }

        fun liquidTank() {
            m.background(0xFF02101C.toInt())
            val y = H - H * k
            val colors = intArrayOf(0xFF0A4D8C.toInt(), 0xFF0D6FC0.toInt(), 0xFF1793E6.toInt())
            val amp = floatArrayOf(.5f, .7f, 1f)
            val off = floatArrayOf(0f, 2f, 4f)
            for (i in 0..2) {
                m.fill(wave(y + i * 10) {
                    sin(it / (45 + i * 9) + t * (1 + i * .4f) * v + off[i]) * 14f * amp[i]
                }, alpha(colors[i], .85f))
            }
            pct(180f, 390f, 96f)
        }

        fun arcRing() {
            m.background(0xFF000000.toInt())
            val a = -PI_F / 2
            val e = a + TAU * k
            m.ring(180f, CY, 128f, 0xFF16262A.toInt(), 22f)
            m.stroke(arc(180f, CY, 128f, a, e), 0xFF19E6B0.toInt(), 22f, true)
            val p = fr(t * .5f * v)
            val h = a + (e - a) * p
            m.halo(180 + cos(h) * 128, CY + sin(h) * 128, 30f, 165f, .9f * sin(p * PI_F))
            pct(180f, CY, 74f)
        }

        fun tickDial() {
            m.background(0xFF0B0806.toInt())
            val n = 72
            val lit = floor(n * k).toInt()
            for (i in 0 until n) {
                val a = i.toFloat() / n * TAU - PI_F / 2
                val d = (i - fr(t * .6f * v) * n + n) % n
                val boost = if (i < lit && d < 6) 14 * (1 - d / 6) else 0f
                m.segment(180 + cos(a) * 108, CY + sin(a) * 108,
                        180 + cos(a) * (138 + boost), CY + sin(a) * (138 + boost),
                        if (i < lit) hsl(20 + i * .5f, 100f, 58f) else 0xFF2A2420.toInt(),
                        4f, true)
            }
            pct(180f, CY, 66f)
        }

        fun cellStack() {
            m.background(0xFF06080A.toInt())
            m.round(152f, 222f, 56f, 18f, 6f, 0xFF3A4048.toInt())
            m.roundStroke(100f, 240f, 160f, 350f, 30f, 0xFF3A4048.toInt(), 6f)
            val full = floor(k * 10).toInt()
            for (i in 0 until 10) {
                val color = when {
                    i < full -> hsl(95f + i * 4, 70f, 52f)
                    i == full -> hsl(100f, 70f, 52f, .25f + .55f * abs(sin(t * 3 * v)))
                    else -> 0xFF15191D.toInt()
                }
                m.round(116f, 548f - i * 33, 128f, 26f, 9f, color)
            }
            pct(180f, 630f, 46f)
        }

        fun fizzJar() {
            m.background(0xFF130A1F.toInt())
            val r = 140f
            c.save()
            c.clipPath(Path().apply { addCircle(180f, CY, r, Path.Direction.CW) })
            val y = CY + r - 2 * r * k
            m.rect(0f, y, W, H, m.linear(0f, y, 0f, CY + r, 0xFFC44DFF.toInt(),
                    0xFF5B1A9C.toInt()))
            for (i in 0 until 40) {
                val p = fr(rnd(i) + t * (.15f + rnd(i + 9) * .3f) * v)
                val by = CY + r - p * (CY + r - y)
                m.ring(40 + rnd(i + 3) * 280 + sin(t * 2 + i) * 5, by, 2 + rnd(i + 5) * 7,
                        0x99FFFFFF.toInt(), 1.5f)
            }
            c.restore()
            m.ring(180f, CY, r + 6, 0x66C44DFF, 3f)
            pct(180f, 615f, 48f, 0xFFE3B0FF.toInt())
        }

        fun electronOrbit() {
            m.background(0xFF030512.toInt())
            m.halo(180f, CY, 110f, 220f, .6f)
            for (j in 0 until 3) {
                c.save()
                c.translate(180f, CY)
                c.rotate(j * 60f)
                m.stroke(Path().apply { addOval(-155f, -55f, 155f, 55f, Path.Direction.CW) },
                        0x445B7CFF, 1.5f)
                for (i in 0 until 14) {
                    val a = t * 2.2f * v + j * 2 - i * .07f
                    m.disc(cos(a) * 155, sin(a) * 55, 7 * (1 - i / 15f),
                            hsl(225f, 100f, 75f, 1 - i / 14f))
                }
                c.restore()
            }
            m.disc(180f, CY, 56f, 0xFF0B1340.toInt())
            pct(180f, CY, 40f)
        }

        fun jag(x0: Float, y0: Float, x1: Float, y1: Float, seed: Int, amp: Float,
                n: Int): FloatArray {
            val p = FloatArray((n + 1) * 2)
            p[0] = x0
            p[1] = y0
            for (i in 1 until n) {
                val kk = i.toFloat() / n
                p[i * 2] = lerp(x0, x1, kk) + (rnd(seed + i) - .5f) * amp
                p[i * 2 + 1] = lerp(y0, y1, kk) + (rnd(seed + i + 50) - .5f) * amp * .4f
            }
            p[n * 2] = x1
            p[n * 2 + 1] = y1
            return p
        }

        fun stormStrike() {
            m.background(0xFF0A0C1E.toInt(), 0xFF000000.toInt())
            val clock = t * 1.3f * v
            val n = floor(clock).toInt()
            val f = max(0f, 1 - fr(clock) * 2.5f)
            c.drawColor(hsl(230f, 80f, 70f, f * .16f))
            for (b in 0 until 2) {
                val x = 50 + rnd(n * 3 + b) * 260
                val pts = jag(x, 0f, 180f, 370f, n * 20 + b * 40, 90f, 11)
                m.glow(m.path(false, *pts), 225f, 3.5f, 70f, f)
                val mx = pts[10]
                val my = pts[11]
                val branch = jag(mx, my, mx + (rnd(n + b) - .5f) * 200, my + 110, n + b * 7,
                        45f, 6)
                m.glow(m.path(false, *branch), 225f, 1.5f, 70f, f * .7f)
            }
            for (i in 0 until 7) {
                m.disc(i * 62 + sin(t * .3f + i) * 14, 30 + rnd(i) * 40, 62f, 0xFF1B2040.toInt())
            }
            m.halo(180f, 440f, 140f, 230f, .25f + f * .4f)
            pct(180f, 440f, 92f)
        }

        fun plasmaOrb() {
            m.background(0xFF0D0208.toInt())
            m.additive = true
            for (l in 0 until 4) {
                val p = Path()
                for (i in 0..90) {
                    val a = i / 90f * TAU
                    val r = 70 + l * 4 + k * 50 +
                            sin(a * (3 + l) + t * (1.5f + l * .3f) * v) * 11 +
                            sin(a * 7 - t * 3 * v + l) * 5
                    val x = 180 + cos(a) * r
                    val y = CY + sin(a) * r
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                m.fill(p, hsl(330f + l * 22, 95f, 55f, .3f))
            }
            m.additive = false
            m.halo(180f, CY, 90f, 20f, .7f)
            pct(180f, CY, 56f)
        }

        fun circuitFeed() {
            m.background(0xFF02100A.toInt())
            for (i in 0 until 8) {
                val d = i - 3.5f
                val x0 = 180 + d * 14
                val x1 = 180 + d * 44
                val xc = 180 + d * 13
                val p = Path().apply {
                    moveTo(x0, 740f)
                    lineTo(x0, 660f)
                    lineTo(x1, 660 - abs(x1 - x0))
                    lineTo(x1, 500f)
                    lineTo(xc, 500 - abs(xc - x1))
                    lineTo(xc, 455f)
                }
                m.stroke(p, 0xFF134D30.toInt(), 3f, true)
                val phase = -fr(t * .55f * v + rnd(i)) * 542
                val dash = android.graphics.DashPathEffect(floatArrayOf(22f, 520f),
                        (phase % 542 + 542) % 542)
                val pulse = Path()
                Paint().apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                    pathEffect = dash
                }.getFillPath(p, pulse)
                m.glow(pulse, 145f, 2f)
                m.disc(x1, 500f, 4f, 0xFF1C7A4A.toInt())
            }
            m.round(105f, 305f, 150f, 150f, 18f, 0xFF06251A.toInt())
            m.roundStroke(105f, 305f, 150f, 150f, 18f, 0xFF35E08A.toInt(), 2f)
            for (i in 0 until 7) m.rect(116f + i * 20, 293f, 6f, 12f, 0xFF35E08A.toInt())
            pct(180f, 380f, 52f, 0xFF8DFFC4.toInt())
        }

        fun electronRush() {
            m.background(0xFF040404.toInt())
            for (i in 0 until 130) {
                val p = fr(rnd(i) + t * (.25f + rnd(i + 1) * .2f) * v)
                val sx = (rnd(i + 2) - .5f) * 340
                val x = 180 + sx * sin(p * PI_F) * (1 - p * .3f)
                m.disc(x, 730 - p * 400, 1 + 3 * (1 - p),
                        hsl(40 + p * 150, 100f, 62f, min(1f, p * 4) * min(1f, (1 - p) * 4)))
            }
            m.halo(180f, 300f, 110f, 180f, .35f + .1f * sin(t * 4 * v))
            pct(180f, 300f, 86f)
        }

        fun equalizer() {
            m.background(0xFF0E0714.toInt())
            for (i in 0 until 15) {
                val h = 20 + 300 * k *
                        (.55f + .45f * abs(sin(t * 2.4f * v + i * .7f) * cos(t * 1.1f + i * 1.9f)))
                var j = 0
                while (j * 14 < h) {
                    m.round(17f + i * 22, 620f - j * 14, 16f, 10f, 3f,
                            hsl(190f + i * 11, 90f, 45 + j * 1.2f))
                    j++
                }
                m.round(17f + i * 22, 620 - h - 18 - 6 * abs(sin(t + i)), 16f, 4f, 2f, WHITE)
            }
            pct(180f, 235f, 60f)
        }

        fun honeycomb() {
            m.background(0xFF120D00.toInt())
            val r = 25f
            val hw = r * 1.732f
            val cells = ArrayList<Pair<Float, Float>>()
            for (row in 0 until 9) {
                for (col in 0 until 7) {
                    val x = col * hw + (if (row % 2 == 1) hw / 2 else 0f) + 28
                    if (x < 345) cells.add(x to 590 - row * r * 1.5f)
                }
            }
            val n = cells.size * k
            cells.forEachIndexed { i, (x, y) ->
                val p = Path()
                for (s in 0 until 6) {
                    val a = s * PI_F / 3 + PI_F / 6
                    val px = x + cos(a) * (r - 2)
                    val py = y + sin(a) * (r - 2)
                    if (s == 0) p.moveTo(px, py) else p.lineTo(px, py)
                }
                p.close()
                when {
                    i < floor(n) -> m.fill(p, hsl(38 + rnd(i) * 14, 100f,
                            45 + 12 * max(0f, sin(t * 2 * v - i * .25f))))
                    i < n + 1 -> m.fill(p, hsl(45f, 100f, 55f, abs(sin(t * 3 * v))))
                    else -> m.stroke(p, 0xFF4A3A08.toInt(), 2f)
                }
            }
            pct(180f, 195f, 54f, 0xFFFFC933.toInt())
        }

        fun aurora() {
            m.background(0xFF01040F.toInt(), 0xFF000000.toInt())
            for (i in 0 until 60) {
                m.disc(rnd(i) * 360, rnd(i + 7) * 740, rnd(i + 3) * 1.3f, 0x77FFFFFF)
            }
            m.additive = true
            for (l in 0 until 3) {
                var x = 0f
                while (x < W) {
                    val y = 660 - 460 * k + sin(x / 70 + t * .8f * v + l * 2) * 40 +
                            sin(x / 23 - t * v + l) * 12 + l * 45
                    val h = 110 + 60 * sin(x / 41 + t + l)
                    val hue = 140f + l * 60
                    m.rect(x, y - h, 6f, h + 20, m.linear(0f, y - h, 0f, y + 20,
                            hsl(hue, 90f, 55f, 0f), hsl(hue, 90f, 55f, .34f),
                            hsl(hue, 90f, 55f, 0f)))
                    x += 6f
                }
            }
            m.additive = false
            pct(180f, 625f, 52f)
        }

        fun summit() {
            m.background(0xFF0B1B33.toInt(), 0xFF27486B.toInt())
            m.disc(290f, 210f, 26f, 0xFFE8F0FF.toInt())
            for (i in 0 until 40) {
                m.disc(rnd(i) * 360, 120 + rnd(i + 1) * 200, 1f,
                        hsl(0f, 0f, 100f, .3f + .7f * abs(sin(t + i))))
            }
            val rx = floatArrayOf(0f, 50f, 95f, 140f, 175f, 240f)
            val ry = floatArrayOf(640f, 590f, 610f, 500f, 520f, 330f)
            m.fill(m.path(true, 0f, 640f, 50f, 590f, 95f, 610f, 140f, 500f, 175f, 520f, 240f,
                    330f, 285f, 430f, 320f, 400f, 360f, 470f, 360f, 740f, 0f, 740f),
                    0xFF142C47.toInt())
            val len = FloatArray(6)
            for (i in 1 until 6) len[i] = len[i - 1] + hypot(rx[i] - rx[i - 1], ry[i] - ry[i - 1])
            val d = k * len[5]
            var px = rx[0]
            var py = ry[0]
            val done = Path().apply { moveTo(px, py) }
            for (i in 1 until 6) {
                val u = cl((d - len[i - 1]) / (len[i] - len[i - 1]))
                px = lerp(rx[i - 1], rx[i], u)
                py = lerp(ry[i - 1], ry[i], u)
                done.lineTo(px, py)
                if (u < 1) break
            }
            m.glow(done, 35f, 4f)
            m.halo(px, py, 22 + 6 * sin(t * 4 * v), 35f, .9f)
            m.disc(px, py, 6f, WHITE)
            m.stroke(m.path(false, 240f, 330f, 240f, 300f, 264f, 308f, 240f, 316f), WHITE, 2f)
            m.fill(m.path(true, 0f, 690f, 90f, 650f, 190f, 700f, 280f, 660f, 360f, 690f, 360f,
                    740f, 0f, 740f), 0xFF081525.toInt())
            pct(110f, 370f, 66f)
        }

        fun rainfall() {
            m.background(0xFF0C131A.toInt())
            val y = 700 - 430 * k
            m.rect(0f, y, W, H - y, m.linear(0f, y, 0f, H, 0xFF2F7F9E.toInt(),
                    0xFF06222E.toInt()))
            for (i in 0 until 28) {
                val x = rnd(i) * 360
                val p = fr(rnd(i + 2) + t * (.7f + rnd(i + 4) * .4f) * v)
                if (p < .8f) {
                    val dy = lerp(100f, y, p / .8f)
                    m.segment(x, dy - 18, x, dy, 0xAA8FD8F0.toInt(), 2f, true)
                } else {
                    val u = (p - .8f) * 5
                    val rx = 4 + u * 24
                    val ry = 1 + u * 6
                    m.stroke(Path().apply {
                        addOval(x - rx, y - ry, x + rx, y + ry, Path.Direction.CW)
                    }, hsl(195f, 80f, 80f, 1 - u), 1.5f)
                }
            }
            pct(180f, 225f, 74f, 0xFFBFEAF8.toInt())
        }

        fun pixelStack() {
            m.background(0xFF08080C.toInt())
            fun color(i: Int) = hsl(260 - i * 1.7f, 85f, 62f)
            fun px(i: Int) = 68f + (i % 10) * 23
            fun py(i: Int) = 535f - (i / 10) * 23
            for (i in 0 until 100) {
                m.round(px(i), py(i), 19f, 19f, 5f, if (i < lvl) color(i) else 0xFF1A1A24.toInt())
            }
            if (lvl < 100) {
                val p = fr(t * v)
                m.round(px(lvl), lerp(230f, py(lvl), p * p), 19f, 19f, 5f, color(lvl))
            }
            pct(180f, 610f, 52f)
        }

        fun spiralWind() {
            m.background(0xFF041014.toInt())
            val total = 300
            val pts = FloatArray((total + 1) * 2)
            for (i in 0..total) {
                val u = i.toFloat() / total
                val a = u * TAU * 5 + t * .5f * v
                val r = 62 + u * 105
                pts[i * 2] = 180 + cos(a) * r
                pts[i * 2 + 1] = CY + sin(a) * r
            }
            m.stroke(m.path(false, *pts), 0xFF0F2D36.toInt(), 5f)
            val n = max(1, floor(total * k).toInt())
            m.glow(m.path(false, *pts.copyOf((n + 1) * 2)), 188f, 5f)
            m.disc(pts[n * 2], pts[n * 2 + 1], 7f, WHITE)
            pct(180f, CY, 44f)
        }

        fun coilPulse() {
            m.background(0xFF000000.toInt())
            for (i in 0 until 5) {
                val p = fr(t * .45f * v + i / 5f)
                m.ring(180f, CY, 70 + p * 150, hsl(14f, 100f, 60f, (1 - p) * .8f),
                        2 + 8 * (1 - p))
            }
            for (i in 0 until 4) m.ring(180f, CY, 46f + i * 8, hsl(28f, 85f, 45f + i * 5), 4f)
            m.disc(180f, CY, 40f, 0xFF1C0D05.toInt())
            m.fill(bolt(180f, CY, 24f), 0xFFFFB068.toInt())
            pct(180f, 635f, 52f, 0xFFFFB068.toInt())
        }

        fun speedDigits() {
            m.background(0xFF0A0014.toInt())
            for (i in 0 until 30) {
                val y = rnd(i) * 740
                val p = fr(rnd(i + 1) + t * (.5f + rnd(i + 2)) * v)
                m.rect(360 - p * 520, y, 30 + rnd(i + 3) * 90, 2f, hsl(285f, 100f, 70f, .35f))
            }
            c.save()
            c.translate(180f, CY)
            c.skew(-.2f, 0f)
            val r = ease(fr(t * .8f * v) * 2)
            c.clipRect(-180f, -90f, 180f, 90f)
            for (g in 3 downTo 1) {
                m.text("$lvl", -g * 9 * v, 0f, 170f, hsl(300f, 100f, 60f, .14f), 900)
            }
            m.text("$lvl", 0f, (1 - r) * 14, 170f, WHITE, 900)
            c.restore()
            m.text("%", 180f, 505f, 22f, 0xFFD99BFF.toInt(), 800)
        }

        fun helixCharge() {
            m.background(0xFF001012.toInt())
            val n = 30
            for (i in 0 until n) {
                val y = 640f - i * 13
                val a = i * .38f + t * 2 * v
                val x1 = 110 + sin(a) * 55
                val x2 = 110 - sin(a) * 55
                val on = i < n * k
                val h = 165f + i * 3
                m.segment(x1, y, x2, y, if (on) hsl(h, 80f, 50f, .5f) else 0xFF10292C.toInt(), 2f)
                val z = cos(a)
                m.disc(x1, y, 5 + z * 2, if (on) hsl(h, 90f, 62f) else 0xFF1D3D40.toInt())
                m.disc(x2, y, 5 - z * 2, if (on) hsl(h + 60, 90f, 66f) else 0xFF1D3D40.toInt())
            }
            pct(265f, 450f, 54f)
        }

        fun wattGauge() {
            m.background(0xFF101114.toInt())
            val a0 = PI_F * .8f
            val a1 = PI_F * 2.2f
            for (i in 0 until 40) {
                m.stroke(arc(180f, CY, 140f, a0 + (a1 - a0) * i / 40,
                        a0 + (a1 - a0) * (i + .8f) / 40),
                        if (i / 40f < watts / 80f) hsl(130f - i * 3, 85f, 52f)
                        else 0xFF2A2C33.toInt(), 16f)
            }
            val a = a0 + (a1 - a0) * cl(watts / 80f + sin(t * 9 * v) * .008f)
            m.fill(m.path(true, 180 + cos(a) * 118, CY + sin(a) * 118,
                    180 + cos(a + PI_F / 2) * 7, CY + sin(a + PI_F / 2) * 7,
                    180 + cos(a - PI_F / 2) * 7, CY + sin(a - PI_F / 2) * 7), 0xFFFF4D4D.toInt())
            m.disc(180f, CY, 14f, WHITE)
            if (watts > 0) m.text("$watts W", 180f, CY + 50, 22f, 0xFFAAAABB.toInt(), 700)
            m.round(70f, 550f, 220f, 14f, 7f, 0xFF2A2C33.toInt())
            m.round(70f, 550f, 220 * k, 14f, 7f, WHITE)
            pct(180f, 615f, 50f)
        }

        fun scopeWave() {
            m.background(0xFF000803.toInt())
            for (x in 0..360 step 36) m.rect(x.toFloat(), 250f, 1f, 300f, 0xFF0D3319.toInt())
            for (y in 250..550 step 30) m.rect(0f, y.toFloat(), 360f, 1f, 0xFF0D3319.toInt())
            val p = Path()
            for (xi in 0..360 step 4) {
                val x = xi.toFloat()
                val y = 400 + sin(x * .045f - t * 6 * v) * (20 + 90 * k) * sin(x / 360 * PI_F) +
                        sin(x * .2f - t * 11 * v) * 7
                if (xi == 0) p.moveTo(x, y) else p.lineTo(x, y)
            }
            m.glow(p, 135f, 2.5f)
            m.text("$lvl%", 28f, 620f, 64f, 0xFF5DFF8F.toInt(), 300, Paint.Align.LEFT)
        }

        fun constellation() {
            m.background(0xFF050A1C.toInt(), 0xFF0B0620.toInt())
            for (i in 0 until 90) {
                m.disc(rnd(i) * 360, rnd(i + 8) * 740, rnd(i + 2) * 1.4f,
                        hsl(220f, 60f, 85f, .2f + .6f * abs(sin(t * v + i))))
            }
            val count = 24
            val pts = FloatArray(count * 2)
            for (i in 0 until 6) {
                val q = (i + 1) % 6
                for (s in 0 until 4) {
                    val j = (i * 4 + s) * 2
                    pts[j] = 180 + lerp(BOLT[i * 2], BOLT[q * 2], s / 4f) * 175
                    pts[j + 1] = 385 + lerp(BOLT[i * 2 + 1], BOLT[q * 2 + 1], s / 4f) * 175
                }
            }
            val part = count * k
            val n = floor(part).toInt()
            val line = Path().apply { moveTo(pts[0], pts[1]) }
            for (i in 1..min(n, count - 1)) line.lineTo(pts[i * 2], pts[i * 2 + 1])
            if (n < count) {
                val a = n * 2
                val b = (n + 1) % count * 2
                line.lineTo(lerp(pts[a], pts[b], part - n), lerp(pts[a + 1], pts[b + 1], part - n))
            } else {
                line.lineTo(pts[0], pts[1])
            }
            m.stroke(line, 0xAA9FC0FF.toInt(), 1.5f)
            for (i in 0 until count) {
                val x = pts[i * 2]
                val y = pts[i * 2 + 1]
                if (i <= n) {
                    m.halo(x, y, 9 + 3 * sin(t * 3 * v + i), 215f, .8f)
                    m.disc(x, y, 2.5f, WHITE)
                } else {
                    m.disc(x, y, 2f, 0xFF4A5A80.toInt())
                }
            }
            pct(180f, 620f, 50f)
        }

        fun chargeBloom() {
            m.background(0xFF14060C.toInt())
            c.save()
            c.translate(180f, CY)
            c.rotate(t * .2f * v * DEG)
            for (i in 0 until 12) {
                val o = cl(k * 12 - i)
                val len = 55 + o * 100 + sin(t * 2 * v + i) * 5
                c.save()
                c.rotate(i * 30f)
                val petal = Path().apply {
                    moveTo(0f, 0f)
                    cubicTo(42f, -len * .35f, 34f, -len * .9f, 0f, -len)
                    cubicTo(-34f, -len * .9f, -42f, -len * .35f, 0f, 0f)
                }
                m.fill(petal, if (o > 0) hsl(335f + i * 5, 85f, 62f, .35f + .45f * o)
                        else 0xFF3A1A26.toInt())
                c.restore()
            }
            c.restore()
            m.disc(180f, CY, 52f, 0xFFFFD1DC.toInt())
            pct(180f, CY, 36f, 0xFF5A0A24.toInt())
        }

        fun borderRun() {
            m.background(0xFF000000.toInt())
            val edge = EdgePath(H, 40f)
            val n = k * edge.length
            m.glow(edge.path(0f, n, 8f), 52f, 6f)
            val h = fr(t * .6f * v) * n
            m.stroke(edge.path(max(0f, h - 70), h, 8f), WHITE, 5f, true)
            m.text("$lvl", 180f, CY, 130f, 0xFFFFE14D.toInt(), 200)
            m.text("%", 180f, CY + 85, 20f, 0xFF999988.toInt(), 600)
        }

        fun gear(x: Float, y: Float, r: Float, teeth: Int, a: Float, color: Int) {
            val p = Path()
            for (i in 0 until teeth * 4) {
                val q = a + i.toFloat() / (teeth * 4) * TAU
                val rr = if (i % 4 < 2) r + 11 else r - 3
                val px = x + cos(q) * rr
                val py = y + sin(q) * rr
                if (i == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            p.close()
            m.fill(p, color)
            m.disc(x, y, r * .55f, 0xFF0D1114.toInt())
        }

        fun gearDrive() {
            m.background(0xFF0D1114.toInt())
            val a = t * .7f * v
            gear(150f, 370f, 82f, 16, a, 0xFF3D5663.toInt())
            gear(266f, 452f, 46f, 10, -a * 1.6f + .18f, 0xFFC98A3A.toInt())
            gear(96f, 510f, 58f, 12, -a * 1.33f, 0xFF6A7F8A.toInt())
            m.stroke(arc(150f, 370f, 62f, -PI_F / 2, -PI_F / 2 + TAU * k), 0xFFFFB347.toInt(), 8f)
            pct(150f, 370f, 32f)
            m.text("$lvl%", 180f, 620f, 20f, 0xFF9FB4BF.toInt(), 800)
        }
    }
}
