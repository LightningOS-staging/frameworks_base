/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightning.secondspace

import android.app.ActivityManager
import android.content.Context
import android.os.UserHandle
import com.android.internal.util.lightning.SecondSpace
import com.android.internal.widget.LockPatternChecker.OnCheckCallback
import com.android.internal.widget.LockPatternUtils
import com.android.internal.widget.LockscreenCredential
import com.android.internal.widget.VerifyCredentialResponse
import com.android.keyguard.ViewMediatorCallback
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.settings.UserTracker
import dagger.Lazy
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Opens the other space when its PIN is entered on the lock screen. */
@SysUISingleton
class SecondSpaceUnlock
@Inject
constructor(
    private val context: Context,
    private val lockPatternUtils: LockPatternUtils,
    private val activityManager: ActivityManager,
    private val userTracker: UserTracker,
    private val viewMediatorCallback: Lazy<ViewMediatorCallback>,
    @Background private val backgroundExecutor: Executor,
    @Main private val mainExecutor: Executor,
) {
    /** Blocking. Returns the user switched to, or null if the credential is not the peer's. */
    fun unlock(userId: Int, credential: LockscreenCredential): Int? {
        val peer = SecondSpace.getPeer(context, userId)
        if (peer == UserHandle.USER_NULL) return null
        if (!lockPatternUtils.checkCredential(credential, peer, null).isMatched) return null
        lockPatternUtils.reportSuccessfulPasswordAttempt(peer)

        val switched = CountDownLatch(1)
        val callback =
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) {
                    if (newUser == peer) switched.countDown()
                }
            }
        userTracker.addCallback(callback, Executor { it.run() })
        try {
            if (!activityManager.switchUser(UserHandle.of(peer))) return null
            switched.await(SWITCH_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } finally {
            userTracker.removeCallback(callback)
        }
        return peer
    }

    fun wrap(
        userId: Int,
        credential: LockscreenCredential,
        callback: OnCheckCallback,
    ): OnCheckCallback =
        object : OnCheckCallback {
            override fun onEarlyMatched() = callback.onEarlyMatched()

            override fun onCancelled() = callback.onCancelled()

            override fun onChecked(response: VerifyCredentialResponse) {
                if (response.isMatched) {
                    callback.onChecked(response)
                    return
                }
                backgroundExecutor.execute {
                    val peer = unlock(userId, credential)
                    mainExecutor.execute {
                        if (peer == null) {
                            callback.onChecked(response)
                        } else {
                            callback.onCancelled()
                            viewMediatorCallback.get().keyguardDone(peer)
                        }
                    }
                }
            }
        }

    private companion object {
        const val SWITCH_TIMEOUT_SECONDS = 10L
    }
}
