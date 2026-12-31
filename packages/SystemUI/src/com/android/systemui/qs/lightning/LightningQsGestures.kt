/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.app.WallpaperManager
import android.content.Context
import android.hardware.power.Boost
import android.os.IPowerManager
import android.os.ServiceManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.SceneTransitionLayoutState
import com.android.systemui.scene.shared.model.Overlays

const val LIGHTNING_PAGE_SWIPE = "lightning_qs_page_swipe"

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

fun SceneTransitionLayoutState.isLightningPageSwitch(): Boolean =
    currentTransition?.isTransitioningBetween(
        Overlays.NotificationsShade,
        Overlays.QuickSettingsShade,
    ) == true

@Composable
fun ContentScope.arrivedByPageSwitch(shown: Boolean): Boolean =
    remember(shown) { layoutState.isLightningPageSwitch() }

fun boostLightningPageSwitch() {
    runCatching {
        IPowerManager.Stub.asInterface(ServiceManager.getService(Context.POWER_SERVICE))
            .setPowerBoost(Boost.INTERACTION, PageSwitchBoostMillis)
    }
}

private const val PageSwitchBoostMillis = 1000
