/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils

enum class IslandType(val settingsKey: String, val color: Color) {
    CALL("lightning_island_call", Color(0xFF2F9E6E)),
    NOTIFICATION("lightning_island_notifications", Color(0xFFC2C7FF)),
    BLUETOOTH("lightning_island_bluetooth", Color(0xFF82B1FF)),
    SOUND("lightning_island_sound", Color(0xFFCE93D8)),
    RECORDING("lightning_island_recording", Color(0xFFFFB4AB)),
    NAVIGATION("lightning_island_navigation", Color(0xFF9ECAFF)),
    TIMER("lightning_island_timer", Color(0xFF8A6CF0)),
    PROGRESS("lightning_island_progress", Color(0xFF9FCBFF)),
    MUSIC("lightning_island_music", Color(0xFFD9568F)),
    CHARGING("lightning_island_charging", Color(0xFF2F9E6E)),
    HOTSPOT("lightning_island_hotspot", Color(0xFFFFCC80)),
    VPN("lightning_island_vpn", Color(0xFFB0BEC5)),
}

enum class IslandGesture {
    NONE, TOGGLE, OPEN, SWITCH, HIDE,
}

class IslandReply(val send: (CharSequence) -> Unit)

class IslandAction(
    val label: CharSequence,
    val run: () -> Unit,
    val icon: Drawable? = null,
    val accent: Boolean = false,
    val danger: Boolean = false,
    val reply: IslandReply? = null,
)

class IslandActivity(
    val type: IslandType,
    val icon: Drawable?,
    val title: CharSequence,
    val subtitle: CharSequence,
    val actions: List<IslandAction>,
    val art: Bitmap? = null,
    val packageName: String? = null,
    val open: (() -> Unit)? = null,
    val live: Boolean = false,
    val urgent: Boolean = false,
    val key: String? = null,
    val dismiss: (() -> Unit)? = null,
    val short: (Long) -> String = { "" },
    val progress: ((Long) -> Float)? = null,
    val seek: ((Float) -> Unit)? = null,
    val times: ((Long) -> Pair<String, String>)? = null,
    val headline: ((Long) -> String)? = null,
    val subtitleText: ((Long) -> String)? = null,
    val since: Long = 0L,
    val indeterminate: Boolean = false,
    val others: List<Pair<CharSequence, Float?>> = emptyList(),
    val tint: Color? = null,
) {
    val accent: Color by lazy { art?.let(::vividColor) ?: type.color }
}

internal fun vividColor(art: Bitmap): Color? {
    val soft =
        if (art.config == Bitmap.Config.HARDWARE) art.copy(Bitmap.Config.ARGB_8888, false) else art
    val pixel = soft?.let { Bitmap.createScaledBitmap(it, 1, 1, true).getPixel(0, 0) } ?: return null
    return vivid(pixel)
}

internal fun vivid(argb: Int): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[1] = hsl[1].coerceAtLeast(0.45f)
    hsl[2] = 0.76f
    return Color(ColorUtils.HSLToColor(hsl))
}
