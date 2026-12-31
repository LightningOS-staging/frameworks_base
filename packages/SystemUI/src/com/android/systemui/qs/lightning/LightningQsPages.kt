/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp

private val BottomRoom = 96.dp

val LocalLightningPanel = staticCompositionLocalOf<MutableState<LayoutCoordinates?>?> { null }

@Composable
fun Modifier.lightningPanel(): Modifier {
    val panel = LocalLightningPanel.current ?: return this
    return onPlaced { panel.value = it }
}

/** Height from the top of a node down to the space kept free at the bottom of the screen. */
@Composable
fun lightningRoom(): (LayoutCoordinates) -> Float {
    val panel = LocalLightningPanel.current
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    val bars = WindowInsets.systemBars
    return { coordinates ->
        val root = panel?.value?.takeIf { it.isAttached }
        val top =
            root?.localPositionOf(coordinates, Offset.Zero)?.y ?: coordinates.positionInWindow().y
        val reserved =
            bars.getTop(density) + bars.getBottom(density) + with(density) { BottomRoom.toPx() }
        window.containerSize.height - reserved - top
    }
}

/** Index of the first item of every page, for items laid out in rows. */
fun lightningPageStarts(
    rows: List<Int>,
    heights: List<Float>,
    spacing: Float,
    room: Float,
): List<Int> {
    val starts = mutableListOf(0)
    var used = 0f
    var first = 0
    while (first < rows.size) {
        var end = first
        var height = 0f
        while (end < rows.size && rows[end] == rows[first]) height = maxOf(height, heights[end++])
        if (used > 0f && used + spacing + height > room) {
            starts.add(first)
            used = height
        } else {
            used += if (used > 0f) spacing + height else height
        }
        first = end
    }
    return starts
}
