/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.settingslib.lightning.motion

import android.graphics.Canvas
import android.graphics.Path
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private const val IN = 6f

internal class EdgePath(private val h: Float, corner: Float) {
    val rad = cl(corner, IN, (min(W, h) - 2 * IN) / 2f)
    val sx = W - 2 * IN - 2 * rad
    val sy = h - 2 * IN - 2 * rad
    val arc = rad * PI_F / 2
    val length = 2 * (sx + sy) + 4 * arc
    private val point = FloatArray(4)

    private fun line(x: Float, y: Float, dx: Float, dy: Float, s: Float) = point.also {
        it[0] = x + dx * s
        it[1] = y + dy * s
        it[2] = -dy
        it[3] = dx
    }

    private fun turn(x: Float, y: Float, from: Float, s: Float) = point.also {
        val a = from + s / rad
        it[0] = x + cos(a) * rad
        it[1] = y + sin(a) * rad
        it[2] = -cos(a)
        it[3] = -sin(a)
    }

    fun at(distance: Float): FloatArray {
        var s = ((distance % length) + length) % length
        if (s <= sx / 2) return line(W / 2, IN, 1f, 0f, s)
        s -= sx / 2
        if (s <= arc) return turn(W - IN - rad, IN + rad, -PI_F / 2, s)
        s -= arc
        if (s <= sy) return line(W - IN, IN + rad, 0f, 1f, s)
        s -= sy
        if (s <= arc) return turn(W - IN - rad, h - IN - rad, 0f, s)
        s -= arc
        if (s <= sx) return line(W - IN - rad, h - IN, -1f, 0f, s)
        s -= sx
        if (s <= arc) return turn(IN + rad, h - IN - rad, PI_F / 2, s)
        s -= arc
        if (s <= sy) return line(IN, h - IN - rad, 0f, -1f, s)
        s -= sy
        if (s <= arc) return turn(IN + rad, IN + rad, PI_F, s)
        return line(IN + rad, IN, 1f, 0f, s - arc)
    }

    fun path(a: Float, b: Float, step: Float = 6f, offset: ((Float) -> Float)? = null) =
        Path().apply {
            val n = max(1, ceil((b - a) / step).toInt())
            for (i in 0..n) {
                val s = a + (b - a) * i / n
                val o = offset?.invoke(s) ?: 0f
                val p = at(s)
                val x = p[0] + p[2] * o
                val y = p[1] + p[3] * o
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
        }
}

object EdgeMotion {
    @JvmField
    val STYLES = listOf(
        "comet", "twin_meet", "breathe", "spectrum_spin", "side_pillars", "corner_brackets",
        "marching_dashes", "bead_runner", "tide", "live_wire", "pour_down", "updraft",
        "heartbeat", "glitter", "counter_rails", "edge_meter", "cutout_halo", "implode",
        "soft_flood", "morse_tap", "link_up", "braid", "ember", "scan_line",
    )

    fun isMotion(style: String) = style in STYLES

    @JvmStatic
    fun draw(canvas: Canvas, width: Int, height: Int, corner: Float, style: String, t: Float,
            hue: Float) {
        val index = STYLES.indexOf(style)
        if (width <= 0 || height <= 0 || index < 0) return
        val scale = min(width, height) / W
        val count = canvas.save()
        canvas.scale(scale, scale)
        val h = height / scale
        Frame(MotionCanvas(canvas), EdgePath(h, corner / scale), width / scale, h, t, hue)
                .draw(index)
        canvas.restoreToCount(count)
    }

    private class Frame(
        val m: MotionCanvas,
        val edge: EdgePath,
        val w: Float,
        val h: Float,
        val t: Float,
        val hue: Float,
    ) {
        val e = edge.length
        val half = e / 2

        init {
            if (w > W) m.canvas.scale(w / W, 1f)
        }

        fun glow(a: Float, b: Float, h: Float, width: Float, l: Float = 60f, alpha: Float = 1f) =
            m.glow(edge.path(a, b), h, width, l, alpha)

        fun comet(head: Float, len: Float, h: Float, width: Float, dir: Int = 1) {
            for (i in 0 until 12) {
                val a = head - dir * len * i / 12
                val b = head - dir * len * (i + 1.1f) / 12
                val p = edge.path(min(a, b), max(a, b), 8f)
                m.stroke(p, hsl(h, 100f, 62f, (1 - i / 12f) * .3f),
                        width * 3 * (1 - i / 14f), true)
                m.stroke(p, hsl(h, 100f, 66f, 1 - i / 12f), width * (1 - i / 16f), true)
            }
        }

        fun draw(index: Int) {
            when (index) {
                0 -> comet(t * e * .45f, 500f, hue, 7f)
                1 -> twinMeet()
                2 -> glow(0f, e, hue, 5f, 60f, .15f + .85f * (.5f - .5f * cos(t * 2.4f)))
                3 -> spectrumSpin()
                4 -> sidePillars()
                5 -> cornerBrackets()
                6 -> marchingDashes()
                7 -> beadRunner()
                8 -> tide()
                9 -> liveWire()
                10 -> pourDown()
                11 -> updraft()
                12 -> heartbeat()
                13 -> glitter()
                14 -> counterRails()
                15 -> edgeMeter()
                16 -> cutoutHalo()
                17 -> implode()
                18 -> softFlood()
                19 -> morseTap()
                20 -> linkUp()
                21 -> braid()
                22 -> ember()
                23 -> scanLine()
            }
        }

        fun twinMeet() {
            val p = ease(fr(t * .6f)) * half
            comet(p, 260f, hue, 7f)
            comet(e - p, 260f, hue, 7f, -1)
            if (p > half - 60) m.halo(180f, h - 6, 90f, hue, (p - half + 60) / 60)
        }

        fun spectrumSpin() {
            var s = 0f
            while (s < e) {
                m.stroke(edge.path(s, s + 29), hsl(hue + s / e * 360 - t * 160, 100f, 60f), 7f)
                s += 28f
            }
        }

        fun sidePillars() {
            val l = 60 + 260 * abs(sin(t * 2.2f))
            for (x in floatArrayOf(IN, W - IN)) {
                m.glow(m.path(false, x, h / 2 - l, x, h / 2 + l), hue, 7f)
            }
        }

        fun cornerBrackets() {
            val l = 30 + 50 * abs(sin(t * 2.5f))
            val c = edge.sx / 2 + edge.arc / 2
            val a = edge.arc
            for (s in floatArrayOf(c, c + edge.sy + a, c + edge.sy + a + edge.sx + a,
                    c + 2 * edge.sy + edge.sx + 3 * a)) {
                glow(s - l, s + l, hue, 6f)
            }
        }

        fun marchingDashes() {
            val d = e / 28
            for (i in 0 until 28) {
                glow(i * d + t * 130, i * d + t * 130 + d * .45f, hue + (i % 2) * 40, 4f)
            }
        }

        fun beadRunner() {
            for (i in 0 until 44) {
                val p = edge.at(i * e / 44)
                val k = max(0f, sin(i / 44f * TAU * 3 - t * 7))
                m.disc(p[0] + p[2] * 3, p[1] + p[3] * 3, 2 + 5 * k,
                        hsl(hue, 100f, 65f, .3f + .7f * k))
            }
        }

        fun tide() {
            m.glow(edge.path(0f, e) { 9 + 9 * sin(it / e * TAU * 22 + t * 6) }, hue, 3f)
        }

        fun liveWire() {
            val n = floor(t * 14).toInt()
            for (l in 0 until 2) {
                val p = edge.path(0f, e, 14f) {
                    rnd(floor(it / 14).toInt() + n * 97 + l * 13) * 14 - 3
                }
                m.glow(p, hue + l * 25, 1.8f, 68f)
            }
        }

        fun pourDown() {
            val p = fr(t * .55f)
            val a = cl(p * 1.6f) * half
            val b = ease(cl(p * 1.6f - .45f)) * half
            if (a > b) {
                glow(b, a, hue, 7f)
                glow(e - a, e - b, hue, 7f)
            }
            if (p > .6f) m.halo(180f, h - 6, 120f, hue, (1 - p) * 2)
        }

        fun updraft() {
            for (i in 0 until 3) {
                val p = fr(t * .5f + i / 3f)
                val c = half * (1 - p)
                val l = 90 * sin(p * PI_F) + 4
                comet(c, l, hue + i * 30, 6f, -1)
                comet(e - c, l, hue + i * 30, 6f)
            }
        }

        fun heartbeat() {
            val shape = floatArrayOf(0f, 3f, -5f, 30f, -8f, 8f, 3f, 0f, 0f)
            val center = fr(t * .8f) * (h - 200) + 100
            for (dir in intArrayOf(1, -1)) {
                val p = Path()
                var y = IN + edge.rad
                var first = true
                while (y < h - IN - edge.rad) {
                    val d = y - center
                    val o = if (abs(d) < 60) shape[cl(floor(d / 14 + 4), 0f, 8f).toInt()] else 0f
                    val x = if (dir > 0) IN + o else W - IN - o
                    if (first) p.moveTo(x, y) else p.lineTo(x, y)
                    first = false
                    y += 7f
                }
                m.glow(p, hue, 3f)
            }
        }

        fun glitter() {
            for (i in 0 until 90) {
                val p = fr(t * .9f + rnd(i))
                val n = floor(t * .9f + rnd(i)).toInt()
                val q = edge.at(rnd(i * 7 + n) * e)
                val o = rnd(i + n) * 22
                val k = sin(p * PI_F)
                val x = q[0] + q[2] * o
                val y = q[1] + q[3] * o
                val r = 7 * k * rnd(i + 4) + 1
                m.fill(m.path(true, x - r, y, x - 1, y - 1, x, y - r, x + 1, y - 1, x + r, y,
                        x + 1, y + 1, x, y + r, x - 1, y + 1),
                        hsl(hue + rnd(i) * 60, 100f, 72f, k))
            }
        }

        fun counterRails() {
            comet(t * 420, 700f, hue, 3f)
            comet(-t * 420 + half, 700f, hue + 140, 3f, -1)
            m.roundStroke(IN + 9, IN + 9, W - 2 * IN - 18, h - 2 * IN - 18,
                    max(0f, edge.rad - 9), hsl(hue, 60f, 60f, .25f), 1f)
        }

        fun edgeMeter() {
            var s = 0f
            while (s < e) {
                val p = edge.at(s)
                val l = 4 + 26 * abs(sin(s * .031f + t * 5) * sin(s * .0071f - t * 2.3f))
                m.segment(p[0], p[1], p[0] + p[2] * l, p[1] + p[3] * l,
                        hsl(hue + l * 2, 100f, 62f), 4f, true)
                s += 17f
            }
        }

        fun cutoutHalo() {
            for (i in 0 until 3) {
                val p = fr(t * .7f + i / 3f)
                m.roundStroke(152 - p * 90, 14 - p * 30, 56 + p * 180, 24 + p * 60, 12 + p * 30,
                        hsl(hue, 100f, 65f, 1 - p), 4 * (1 - p) + 1)
            }
            comet(fr(t * .5f) * edge.sx - edge.sx / 2, 110f, hue, 4f)
        }

        fun implode() {
            for (i in 0 until 3) {
                val p = fr(t * .8f - i * .12f)
                val o = p * 55
                m.roundStroke(IN + o, IN + o, W - 2 * IN - 2 * o, h - 2 * IN - 2 * o,
                        max(4f, edge.rad - o * .4f),
                        hsl(hue + i * 25, 100f, 62f, (1 - p) * (1 - p)), 10 * (1 - p))
            }
        }

        fun softFlood() {
            val a = .75f * sin(fr(t * .5f) * PI_F)
            val on = hsl(hue, 100f, 60f, a)
            val off = hsl(hue, 100f, 60f, 0f)
            m.rect(0f, 0f, 80f, h, m.linear(0f, 0f, 80f, 0f, on, off))
            m.rect(280f, 0f, 80f, h, m.linear(360f, 0f, 280f, 0f, on, off))
            m.rect(0f, 0f, W, 100f, m.linear(0f, 0f, 0f, 100f, on, off))
            m.rect(0f, h - 100, W, 100f, m.linear(0f, h, 0f, h - 100, on, off))
        }

        fun morseTap() {
            val code = "1010111011101010001000"
            if (code[floor(t * 9).toInt() % code.length] == '1') {
                for (s in floatArrayOf(0f, e * .25f, half, e * .75f)) glow(s - 55, s + 55, hue, 8f)
            } else {
                m.stroke(edge.path(0f, e), hsl(hue, 80f, 60f, .15f), 2f)
            }
        }

        fun linkUp() {
            val d = e / 24
            val k = fr(t * .35f) * 30
            for (i in 0 until min(24, floor(k).toInt())) {
                glow(i * d + 4, (i + 1) * d - 4, hue + i * 3, 5f, 60f,
                        if (k > 24) 1 - (k - 24) / 6 else 1f)
            }
            if (k < 24) comet((floor(k) + fr(k)) * d, 60f, hue, 6f)
        }

        fun braid() {
            for (l in 0 until 3) {
                val p = edge.path(0f, e, 8f) {
                    7 + 7 * sin(it / e * TAU * 12 + t * 4 + l * TAU / 3)
                }
                m.glow(p, hue + l * 50, 2f)
            }
        }

        fun ember() {
            m.additive = true
            for (i in 0 until 150) {
                val p = fr(rnd(i) + t * (.25f + rnd(i + 1) * .35f))
                val x = if (i % 2 == 1) W - 4 - rnd(i + 2) * 30 * p else 4 + rnd(i + 2) * 30 * p
                val y = h - rnd(i + 3) * 330 - p * 300
                m.disc(x, y, 9 * (1 - p) + 1,
                        hsl(hue - 20 + 40 * (1 - p), 100f, 55f, .55f * (1 - p)))
            }
            m.additive = false
            glow(e * .25f, e * .75f, hue - 10, 5f, 55f)
        }

        fun scanLine() {
            val y = fr(t * .45f) * (h + 80) - 40
            for (x in floatArrayOf(IN, W - IN)) {
                if (y > 40) {
                    m.glow(m.path(false, x, max(40f, y - 150), x, cl(y, 40f, h - 40)), hue, 7f)
                }
            }
            m.rect(0f, y - 18, 360f, 20f, m.linear(0f, y - 18, 0f, y + 2,
                    hsl(hue, 100f, 60f, 0f), hsl(hue, 100f, 65f, .5f)))
        }
    }
}
