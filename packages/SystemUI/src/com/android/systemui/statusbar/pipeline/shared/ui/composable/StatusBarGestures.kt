/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.pipeline.shared.ui.composable

import android.content.Context
import android.hardware.display.DisplayManager
import android.os.PowerManager
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import com.android.settingslib.display.BrightnessUtils.GAMMA_SPACE_MAX
import com.android.settingslib.display.BrightnessUtils.convertGammaToLinearFloat
import com.android.settingslib.display.BrightnessUtils.convertLinearToGammaFloat
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.scene.shared.flag.SceneContainerFlag
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt
import lineageos.providers.LineageSettings

class StatusBarGestures
@Inject
constructor(
    @Application private val context: Context,
    private val displayManager: DisplayManager,
    private val powerManager: PowerManager,
) {
    fun modifier(displayId: Int, onLockscreen: Boolean): Modifier {
        if (!SceneContainerFlag.isEnabled) return Modifier
        return Modifier.pointerInput(displayId, onLockscreen) {
            var lastTapUptime = 0L
            awaitEachGesture {
                val down =
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val brightnessEnabled =
                    isSystemEnabled(Settings.System.STATUS_BAR_BRIGHTNESS_CONTROL) &&
                        (!onLockscreen ||
                            isSystemEnabled(
                                Settings.System.STATUS_BAR_BRIGHTNESS_CONTROL_LOCKSCREEN
                            ))
                val min =
                    powerManager.getBrightnessConstraint(
                        PowerManager.BRIGHTNESS_CONSTRAINT_TYPE_MINIMUM
                    )
                val max =
                    powerManager.getBrightnessConstraint(
                        PowerManager.BRIGHTNESS_CONSTRAINT_TYPE_MAXIMUM
                    )
                var dragged = false
                var consume = false
                var startX: Float? = null
                var startGamma = 0f
                var brightness: Float? = null
                var released = false

                while (!released) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val delta = change.position - down.position
                    if (!dragged && delta.getDistance() > viewConfiguration.touchSlop) {
                        dragged = true
                        if (brightnessEnabled && abs(delta.x) > abs(delta.y)) {
                            consume = true
                            startX = change.position.x
                            startGamma =
                                convertLinearToGammaFloat(
                                        displayManager.getBrightness(displayId),
                                        min,
                                        max,
                                    )
                                    .toFloat() / GAMMA_SPACE_MAX
                        }
                    }
                    startX?.let {
                        val gamma =
                            (startGamma + (change.position.x - it) / size.width).coerceIn(0f, 1f)
                        val linear =
                            convertGammaToLinearFloat(
                                (gamma * GAMMA_SPACE_MAX).roundToInt(),
                                min,
                                max,
                            )
                        brightness = linear
                        displayManager.setTemporaryBrightness(displayId, linear)
                    }
                    if (consume) event.changes.forEach { it.consume() }
                    released = !change.pressed
                }

                brightness?.let { displayManager.setBrightness(displayId, it) }
                if (released && !dragged && !onLockscreen && isDoubleTapToSleepEnabled()) {
                    val now = SystemClock.uptimeMillis()
                    if (now - lastTapUptime <= viewConfiguration.doubleTapTimeoutMillis) {
                        powerManager.goToSleep(now)
                        lastTapUptime = 0L
                    } else {
                        lastTapUptime = now
                    }
                }
            }
        }
    }

    private fun isSystemEnabled(key: String): Boolean =
        Settings.System.getIntForUser(context.contentResolver, key, 0, UserHandle.USER_CURRENT) != 0

    private fun isDoubleTapToSleepEnabled(): Boolean {
        val enabledByDefault =
            context.resources.getBoolean(
                org.lineageos.platform.internal.R.bool.config_dt2sGestureEnabledByDefault
            )
        return LineageSettings.System.getIntForUser(
            context.contentResolver,
            LineageSettings.System.DOUBLE_TAP_SLEEP_GESTURE,
            if (enabledByDefault) 1 else 0,
            UserHandle.USER_CURRENT,
        ) != 0
    }
}
