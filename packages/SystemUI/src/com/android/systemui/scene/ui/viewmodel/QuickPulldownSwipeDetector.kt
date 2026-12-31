/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.scene.ui.viewmodel

import android.content.ContentResolver
import android.os.UserHandle
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import com.android.compose.animation.scene.Edge
import com.android.compose.animation.scene.SwipeSource
import com.android.compose.animation.scene.SwipeSourceDetector
import lineageos.providers.LineageSettings

data object QuickPulldownSource : SwipeSource {
    data object Resolved : SwipeSource.Resolved

    override fun resolve(layoutDirection: LayoutDirection): SwipeSource.Resolved = Resolved
}

class QuickPulldownSwipeDetector(
    private val edgeDetector: SwipeSourceDetector,
    private val contentResolver: ContentResolver,
    private val layoutDirection: LayoutDirection,
) : SwipeSourceDetector {
    override fun source(
        layoutSize: IntSize,
        position: IntOffset,
        density: Density,
        orientation: Orientation,
    ): SwipeSource.Resolved? {
        val edge = edgeDetector.source(layoutSize, position, density, orientation)
        if (edge != Edge.Resolved.Top) return edge
        val mode =
            LineageSettings.System.getIntForUser(
                contentResolver,
                LineageSettings.System.STATUS_BAR_QUICK_QS_PULLDOWN,
                0,
                UserHandle.USER_CURRENT,
            )
        val region = layoutSize.width / 4
        val onLeft = position.x < region
        val onRight = position.x > layoutSize.width - region
        val isRtl = layoutDirection == LayoutDirection.Rtl
        val quickPulldown =
            when (mode) {
                1 -> if (isRtl) onLeft else onRight
                2 -> if (isRtl) onRight else onLeft
                3 -> true
                else -> false
            }
        return if (quickPulldown) QuickPulldownSource.Resolved else edge
    }
}
