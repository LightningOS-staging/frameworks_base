/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.app.WallpaperManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentScope
import com.android.systemui.scene.shared.model.Overlays

@Composable
fun ContentScope.LightningDepth(enabled: Boolean) {
    if (!enabled) return
    val notifications = isOverlayShown(Overlays.NotificationsShade)
    val quickSettings = isOverlayShown(Overlays.QuickSettingsShade)
    val zoom =
        animateFloatAsState(
            if (notifications || quickSettings) 1f else 0f,
            tween(450),
            label = "LightningDepth",
        )
    val view = LocalView.current
    LaunchedEffect(view) {
        val wallpaper = WallpaperManager.getInstance(view.context)
        snapshotFlow { zoom.value }
            .collect { value ->
                val token = view.windowToken ?: return@collect
                runCatching { wallpaper.setWallpaperZoomOut(token, value) }
            }
    }
}

@Composable
fun Modifier.lightningPageSwipe(
    enabled: Boolean,
    towardsEnd: Boolean,
    onSwipe: () -> Unit,
): Modifier {
    val action by rememberUpdatedState(onSwipe)
    if (!enabled) return this
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val sign = if (towardsEnd != rtl) 1f else -1f
    return pointerInput(sign) {
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { total = 0f },
            onDragEnd = { if (total * sign > 60.dp.toPx()) action() },
        ) { change, amount ->
            change.consume()
            total += amount
        }
    }
}
