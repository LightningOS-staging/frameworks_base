/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.ContentResolver
import android.os.UserHandle
import android.provider.Settings

data class LightningIslandPrefs(
    val enabled: Boolean = false,
    val types: Set<IslandType> = emptySet(),
    val openStyle: IslandOpenStyle = IslandOpenStyle.SPRING,
    val closeStyle: IslandCloseStyle = IslandCloseStyle.SETTLE,
    val contentStyle: IslandContentStyle = IslandContentStyle.BLUR_FADE,
    val bubbleStyle: IslandBubbleStyle = IslandBubbleStyle.OFF,
    val openMillis: Int = 600,
    val closeMillis: Int = 390,
    val bounce: Int = 40,
    val tap: IslandGesture = IslandGesture.TOGGLE,
    val longPress: IslandGesture = IslandGesture.NONE,
    val swipeUp: IslandGesture = IslandGesture.NONE,
    val swipeSide: IslandGesture = IslandGesture.SWITCH,
) {
    companion object {
        const val ENABLED = "lightning_island_enabled"
        const val OPEN_STYLE = "lightning_island_open_style"
        const val CLOSE_STYLE = "lightning_island_close_style"
        const val CONTENT_STYLE = "lightning_island_content_style"
        const val BUBBLE_STYLE = "lightning_island_bubble_style"
        const val OPEN_MILLIS = "lightning_island_open_ms"
        const val CLOSE_MILLIS = "lightning_island_close_ms"
        const val BOUNCE = "lightning_island_bounce"
        const val TAP = "lightning_island_tap"
        const val LONG_PRESS = "lightning_island_long_press"
        const val SWIPE_UP = "lightning_island_swipe_up"
        const val SWIPE_SIDE = "lightning_island_swipe_side"

        val keys =
            listOf(
                ENABLED, OPEN_STYLE, CLOSE_STYLE, CONTENT_STYLE, BUBBLE_STYLE, OPEN_MILLIS,
                CLOSE_MILLIS, BOUNCE, TAP, LONG_PRESS, SWIPE_UP, SWIPE_SIDE,
            ) +
                IslandType.entries.map { it.settingsKey }

        fun read(resolver: ContentResolver): LightningIslandPrefs {
            fun int(key: String, default: Int) =
                Settings.Secure.getIntForUser(resolver, key, default, UserHandle.USER_CURRENT)
            fun gesture(key: String, default: IslandGesture) =
                IslandGesture.entries.getOrElse(int(key, default.ordinal)) { default }
            return LightningIslandPrefs(
                enabled = int(ENABLED, 0) != 0,
                types =
                    IslandType.entries
                        .filter {
                            int(it.settingsKey, if (it == IslandType.NOTIFICATION) 0 else 1) != 0
                        }
                        .toSet(),
                openStyle =
                    IslandOpenStyle.entries.getOrElse(int(OPEN_STYLE, 0)) { IslandOpenStyle.SPRING },
                closeStyle =
                    IslandCloseStyle.entries.getOrElse(int(CLOSE_STYLE, 0)) {
                        IslandCloseStyle.SETTLE
                    },
                contentStyle =
                    IslandContentStyle.entries.getOrElse(int(CONTENT_STYLE, 0)) {
                        IslandContentStyle.BLUR_FADE
                    },
                bubbleStyle =
                    IslandBubbleStyle.entries.getOrElse(int(BUBBLE_STYLE, 0)) {
                        IslandBubbleStyle.OFF
                    },
                openMillis = int(OPEN_MILLIS, 600).coerceIn(250, 1400),
                closeMillis = int(CLOSE_MILLIS, 390).coerceIn(150, 1400),
                bounce = int(BOUNCE, 40).coerceIn(0, 100),
                tap = gesture(TAP, IslandGesture.TOGGLE),
                longPress = gesture(LONG_PRESS, IslandGesture.NONE),
                swipeUp = gesture(SWIPE_UP, IslandGesture.NONE),
                swipeSide = gesture(SWIPE_SIDE, IslandGesture.SWITCH),
            )
        }
    }
}
