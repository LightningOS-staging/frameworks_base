/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.Region
import android.view.MotionEvent
import android.widget.FrameLayout
import com.android.systemui.compose.ComposeInitializer

class LightningIslandRootView(
    context: Context,
    private val onOutsideTouch: () -> Unit,
    private val onConfigChanged: () -> Unit,
) : FrameLayout(context) {

    private val rects = mutableMapOf<Int, Rect>()

    fun setTouchRect(slot: Int, rect: Rect?) {
        if (rects[slot] == rect) return
        if (rect == null) rects.remove(slot) else rects[slot] = rect
        applyRegion()
    }

    private fun applyRegion() {
        val region = Region()
        rects.values.forEach { region.union(it) }
        rootSurfaceControl?.setTouchableRegion(region)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
            onOutsideTouch()
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        onConfigChanged()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        ComposeInitializer.onAttachedToWindow(this)
        applyRegion()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        ComposeInitializer.onDetachedFromWindow(this)
    }
}
