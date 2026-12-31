/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.Color

enum class IslandType(val settingsKey: String, val color: Color) {
    CALL("lightning_island_call", Color(0xFF8FE3A0)),
    NOTIFICATION("lightning_island_notifications", Color(0xFFC2C7FF)),
    RECORDING("lightning_island_recording", Color(0xFFFFB4AB)),
    NAVIGATION("lightning_island_navigation", Color(0xFF9ECAFF)),
    TIMER("lightning_island_timer", Color(0xFFFFD166)),
    MUSIC("lightning_island_music", Color(0xFFD0BCFF)),
    CHARGING("lightning_island_charging", Color(0xFF7EE8B0)),
}

enum class IslandGesture {
    NONE, TOGGLE, OPEN, SWITCH, HIDE,
}

class IslandAction(
    val label: CharSequence,
    val run: () -> Unit,
    val icon: Drawable? = null,
    val accent: Boolean = false,
    val danger: Boolean = false,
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
    val short: (Long) -> String = { "" },
    val progress: ((Long) -> Float)? = null,
    val times: ((Long) -> Pair<String, String>)? = null,
    val headline: ((Long) -> String)? = null,
    val subtitleText: ((Long) -> String)? = null,
)
