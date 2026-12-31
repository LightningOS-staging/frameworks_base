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
    val openStyle: IslandOpenStyle = IslandOpenStyle.CARD,
    val closeStyle: IslandCloseStyle = IslandCloseStyle.CARD,
    val glowStyle: IslandGlowStyle = IslandGlowStyle.CAMERA,
    val contentStyle: IslandContentStyle = IslandContentStyle.BLUR_FADE,
    val bubbleStyle: IslandBubbleStyle = IslandBubbleStyle.SPLIT,
    val openMillis: Int = 500,
    val closeMillis: Int = 600,
    val bounce: Int = 40,
    val callPopup: Boolean = true,
    val reply: Boolean = true,
    val dismiss: Boolean = true,
    val lockScreen: Boolean = true,
    val lockBar: Boolean = true,
    val material: Int = 0,
    val chargingStyle: IslandChargingStyle = IslandChargingStyle.RING,
    val tap: IslandGesture = IslandGesture.TOGGLE,
    val longPress: IslandGesture = IslandGesture.OPEN,
    val swipeUp: IslandGesture = IslandGesture.HIDE,
    val swipeSide: IslandGesture = IslandGesture.SWITCH,
) {
    companion object {
        const val CHARGING_STYLE = "lightning_island_charging_style"
        const val MATERIAL = "lightning_island_material"
        const val ENABLED = "lightning_island_enabled"
        const val OPEN_STYLE = "lightning_island_open_style"
        const val CLOSE_STYLE = "lightning_island_close_style"
        const val GLOW_STYLE = "lightning_island_glow"
        const val CONTENT_STYLE = "lightning_island_content_style"
        const val BUBBLE_STYLE = "lightning_island_bubble_style"
        const val OPEN_MILLIS = "lightning_island_open_ms"
        const val CLOSE_MILLIS = "lightning_island_close_ms"
        const val BOUNCE = "lightning_island_bounce"
        const val CALL_POPUP = "lightning_island_call_popup"
        const val REPLY = "lightning_island_reply"
        const val DISMISS = "lightning_island_dismiss"
        const val LOCK_SCREEN = "lightning_island_lockscreen"
        const val LOCK_BAR = "lightning_island_lock_bar"
        const val TAP = "lightning_island_tap"
        const val LONG_PRESS = "lightning_island_long_press"
        const val SWIPE_UP = "lightning_island_swipe_up"
        const val SWIPE_SIDE = "lightning_island_swipe_side"

        val keys =
            listOf(
                CHARGING_STYLE,
                MATERIAL,
                GLOW_STYLE,
                LOCK_SCREEN,
                LOCK_BAR,
                DISMISS,
                REPLY,
                CALL_POPUP,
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
                        .filter { int(it.settingsKey, 1) != 0 }
                        .toSet(),
                openStyle =
                    IslandOpenStyle.entries.getOrElse(
                        int(OPEN_STYLE, IslandOpenStyle.CARD.ordinal)
                    ) {
                        IslandOpenStyle.CARD
                    },
                closeStyle =
                    IslandCloseStyle.entries.getOrElse(
                        int(CLOSE_STYLE, IslandCloseStyle.CARD.ordinal)
                    ) {
                        IslandCloseStyle.CARD
                    },
                glowStyle =
                    IslandGlowStyle.entries.getOrElse(
                        int(GLOW_STYLE, IslandGlowStyle.CAMERA.ordinal)
                    ) {
                        IslandGlowStyle.CAMERA
                    },
                contentStyle =
                    IslandContentStyle.entries.getOrElse(int(CONTENT_STYLE, 0)) {
                        IslandContentStyle.BLUR_FADE
                    },
                bubbleStyle =
                    IslandBubbleStyle.entries.getOrElse(
                        int(BUBBLE_STYLE, IslandBubbleStyle.SPLIT.ordinal)
                    ) {
                        IslandBubbleStyle.SPLIT
                    },
                openMillis = int(OPEN_MILLIS, 500).coerceIn(250, 1400),
                closeMillis = int(CLOSE_MILLIS, 600).coerceIn(150, 1400),
                bounce = int(BOUNCE, 40).coerceIn(0, 100),
                callPopup = int(CALL_POPUP, 1) != 0,
                reply = int(REPLY, 1) != 0,
                dismiss = int(DISMISS, 1) != 0,
                lockScreen = int(LOCK_SCREEN, 1) != 0,
                lockBar = int(LOCK_BAR, 1) != 0,
                material = int(MATERIAL, 0),
                chargingStyle =
                    IslandChargingStyle.entries.getOrElse(int(CHARGING_STYLE, 0)) {
                        IslandChargingStyle.RING
                    },
                tap = gesture(TAP, IslandGesture.TOGGLE),
                longPress = gesture(LONG_PRESS, IslandGesture.OPEN),
                swipeUp = gesture(SWIPE_UP, IslandGesture.HIDE),
                swipeSide = gesture(SWIPE_SIDE, IslandGesture.SWITCH),
            )
        }
    }
}
