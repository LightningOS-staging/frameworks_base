/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.display

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.hardware.display.DisplayManagerGlobal
import android.os.Handler
import android.os.PowerManager
import android.os.UserHandle
import android.provider.Settings
import android.view.Display
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.res.R
import com.android.systemui.util.NotificationChannels
import com.android.systemui.util.settings.SecureSettings
import com.android.wm.shell.shared.desktopmode.DesktopState
import javax.inject.Inject

@SysUISingleton
class LightningDexStartable
@Inject
constructor(
    private val context: Context,
    private val displayManager: DisplayManager,
    private val notificationManager: NotificationManager,
    private val powerManager: PowerManager,
    private val desktopState: DesktopState,
    private val secureSettings: SecureSettings,
    @Main private val handler: Handler,
) : CoreStartable {

    private val notifiedDisplays = mutableSetOf<Int>()
    private val wakeLocks = mutableMapOf<Int, PowerManager.WakeLock>()

    override fun start() {
        displayManager.registerDisplayListener(
            object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {
                    handler.postDelayed(
                        {
                            offerTouchpad(displayId)
                            updateWakeLocks()
                        },
                        SETTLE_DELAY_MS,
                    )
                }

                override fun onDisplayRemoved(displayId: Int) {
                    updateWakeLocks()
                    if (notifiedDisplays.remove(displayId) && notifiedDisplays.isEmpty()) {
                        notificationManager.cancelAsUser(TAG, NOTIFICATION_ID, UserHandle.ALL)
                    }
                }

                override fun onDisplayChanged(displayId: Int) = updateWakeLocks()
            },
            handler,
        )
        secureSettings.registerContentObserverForUserSync(
            KEEP_ON_LOCK,
            false,
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = updateWakeLocks()
            },
            UserHandle.USER_ALL,
        )
        handler.post { updateWakeLocks() }
    }

    private fun updateWakeLocks() {
        val wanted =
            if (getInt(KEEP_ON_LOCK, 1) == 0) {
                emptySet()
            } else {
                displayManager.displays
                    .map { it.displayId }
                    .filter {
                        isAlwaysUnlockedDisplay(it) &&
                            desktopState.isDesktopModeSupportedOnDisplay(it)
                    }
                    .toSet()
            }
        (wakeLocks.keys - wanted).forEach { wakeLocks.remove(it)?.release() }
        (wanted - wakeLocks.keys).forEach {
            val flags = PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP
            wakeLocks[it] = powerManager.newWakeLock(flags, TAG, it).apply { acquire() }
        }
    }

    private fun offerTouchpad(displayId: Int) {
        if (getInt("lightning_dex_notification", 1) == 0) return
        if (getInt(Settings.Secure.MIRROR_BUILT_IN_DISPLAY, 0) != 0) return
        val type = displayManager.getDisplay(displayId)?.type ?: return
        if (
            type != Display.TYPE_EXTERNAL &&
                type != Display.TYPE_WIFI &&
                type != Display.TYPE_OVERLAY
        ) {
            return
        }
        if (!desktopState.isDesktopModeSupportedOnDisplay(displayId)) return
        val intent =
            Intent("com.lightning.settings.DEX_TOUCHPAD")
                .setPackage("com.android.settings")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val options = ActivityOptions.makeBasic().setLaunchDisplayId(Display.DEFAULT_DISPLAY)
        val pendingIntent =
            PendingIntent.getActivityAsUser(
                context,
                0,
                intent,
                PendingIntent.FLAG_IMMUTABLE,
                options.toBundle(),
                UserHandle.CURRENT,
            )
        val notification =
            Notification.Builder(context, NotificationChannels.HINTS)
                .setSmallIcon(R.drawable.ic_lightning_dex)
                .setContentTitle(context.getString(R.string.lightning_dex_notification_title))
                .setContentText(context.getString(R.string.lightning_dex_notification_text))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()
        notifiedDisplays.add(displayId)
        notificationManager.notifyAsUser(TAG, NOTIFICATION_ID, notification, UserHandle.ALL)
    }

    private fun getInt(key: String, default: Int) =
        secureSettings.getIntForUser(key, default, UserHandle.USER_CURRENT)

    private companion object {
        const val TAG = "LightningDex"
        const val NOTIFICATION_ID = 1
        const val SETTLE_DELAY_MS = 1500L
        const val KEEP_ON_LOCK = "lightning_dex_keep_on_lock"
    }
}

fun isAlwaysUnlockedDisplay(displayId: Int): Boolean {
    if (displayId == Display.DEFAULT_DISPLAY) return false
    val info = DisplayManagerGlobal.getInstance().getDisplayInfo(displayId) ?: return false
    return info.flags and Display.FLAG_ALWAYS_UNLOCKED != 0
}
