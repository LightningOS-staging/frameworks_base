/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import androidx.compose.runtime.mutableStateMapOf
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import javax.inject.Inject

object IslandStatusBarSpace {
    fun interface Listener {
        fun onSpaceChanged(width: Int, extraEnd: Int)
    }

    private val listeners = mutableSetOf<Listener>()
    private var width = 0
    private var extraEnd = 0

    fun set(width: Int, extraEnd: Int) {
        if (this.width == width && this.extraEnd == extraEnd) return
        this.width = width
        this.extraEnd = extraEnd
        listeners.forEach { it.onSpaceChanged(width, extraEnd) }
    }

    fun addListener(listener: Listener) {
        listeners.add(listener)
        listener.onSpaceChanged(width, extraEnd)
    }

    fun removeListener(listener: Listener) {
        listeners.remove(listener)
    }
}

object IslandPeek {
    var claim: ((NotificationEntry) -> Boolean)? = null
}

@SysUISingleton
class LightningIslandState @Inject constructor() {
    val activities = mutableStateMapOf<IslandType, IslandActivity>()

    val hidden = mutableStateMapOf<IslandType, Boolean>()

    var holdCard: () -> Unit = {}

    var holdReply: (Boolean) -> Unit = {}

    var pauseCard: (Boolean) -> Unit = {}

    fun set(type: IslandType, activity: IslandActivity?) {
        if (activity == null) {
            activities.remove(type)
            hidden.remove(type)
        } else {
            activities[type] = activity
        }
    }
}
