/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.scene.ui.composable.transitions

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import com.android.compose.animation.scene.SceneTransitionLayoutState
import com.android.compose.animation.scene.TransitionBuilder
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.systemui.notifications.ui.composable.NotificationsShade
import com.android.systemui.qs.ui.composable.QuickSettingsShade
import com.android.systemui.scene.shared.model.Overlays

private const val OutgoingEnd = 0.6f
private const val IncomingStart = 0.4f

fun TransitionBuilder.lightningShadePageTransition(toQuickSettings: Boolean) {
    spec = tween(durationMillis = 300)
    swipeSpec =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = 0.5f,
        )
    val notifications = NotificationsShade.Elements.Panel
    val quickSettings = QuickSettingsShade.Elements.Panel
    fractionRange(end = OutgoingEnd) { fade(if (toQuickSettings) notifications else quickSettings) }
    fractionRange(start = IncomingStart) {
        fade(if (toQuickSettings) quickSettings else notifications)
    }
}

/** How much of the notifications panel is on screen during a switch, from 0 (gone) to 1. */
fun SceneTransitionLayoutState.lightningNotificationsPresence(): Float {
    val transition = currentTransition as? TransitionState.Transition.ReplaceOverlay ?: return 1f
    return when {
        transition.fromContent == Overlays.NotificationsShade &&
            transition.toContent == Overlays.QuickSettingsShade ->
            1f - (transition.progress / OutgoingEnd).coerceIn(0f, 1f)
        transition.fromContent == Overlays.QuickSettingsShade &&
            transition.toContent == Overlays.NotificationsShade ->
            ((transition.progress - IncomingStart) / (1f - IncomingStart)).coerceIn(0f, 1f)
        else -> 1f
    }
}
