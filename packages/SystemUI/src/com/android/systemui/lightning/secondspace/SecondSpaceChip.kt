/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightning.secondspace

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings
import com.android.internal.util.lightning.SecondSpace
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.res.R
import com.android.systemui.settings.UserTracker
import java.util.concurrent.Executor
import javax.inject.Inject

/** Status bar chip shown inside Second Space. */
@SysUISingleton
class SecondSpaceChip
@Inject
constructor(
    private val context: Context,
    private val userTracker: UserTracker,
    @Background private val backgroundHandler: Handler,
) : CoreStartable {

    override fun start() {
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) = update()
            },
            Executor { backgroundHandler.post(it) },
        )
        val observer =
            object : ContentObserver(backgroundHandler) {
                override fun onChange(selfChange: Boolean) = update()
            }
        listOf(SecondSpace.USER, SecondSpace.CHIP).forEach {
            context.contentResolver.registerContentObserver(
                Settings.Global.getUriFor(it),
                false,
                observer,
            )
        }
        backgroundHandler.post { update() }
    }

    private fun update() {
        val space = SecondSpace.getUser(context)
        if (space == UserHandle.USER_NULL) return
        val userContext = context.createContextAsUser(UserHandle.of(space), 0)
        val manager = userContext.getSystemService(NotificationManager::class.java) ?: return
        if (
            userTracker.userId != space ||
                Settings.Global.getInt(context.contentResolver, SecondSpace.CHIP, 1) == 0
        ) {
            manager.cancel(TAG, ID)
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(
                TAG,
                context.getString(R.string.lightning_second_space_title),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
        val switchBack =
            Intent().setClassName("com.android.settings", SecondSpace.SWITCH_ACTIVITY)
        manager.notify(
            TAG,
            ID,
            Notification.Builder(userContext, TAG)
                .setSmallIcon(R.drawable.ic_lightning_second_space)
                .setContentTitle(context.getString(R.string.lightning_second_space_title))
                .setContentText(context.getString(R.string.lightning_second_space_switch_back))
                .setShortCriticalText(context.getString(R.string.lightning_second_space_chip))
                .setContentIntent(
                    PendingIntent.getActivity(
                        userContext,
                        0,
                        switchBack,
                        PendingIntent.FLAG_IMMUTABLE,
                    )
                )
                .setOngoing(true)
                .setRequestPromotedOngoing(true)
                .build(),
        )
    }

    private companion object {
        const val TAG = "lightning_second_space"
        const val ID = 0x5ace
    }
}
