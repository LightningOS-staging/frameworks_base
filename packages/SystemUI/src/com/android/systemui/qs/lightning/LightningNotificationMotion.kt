/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.os.UserHandle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.animation.AlphaAnimation
import android.view.animation.Animation
import android.view.animation.AnimationSet
import android.view.animation.PathInterpolator
import android.view.animation.TranslateAnimation
import androidx.core.view.children

private const val KEY_NOTIFICATION_MOTION = "lightning_qs_notification_motion"

private const val CASCADE = 1
private const val SLIDE_IN = 2

fun playLightningNotificationMotion(stack: View) {
    val motion =
        Settings.System.getIntForUser(
            stack.context.contentResolver,
            KEY_NOTIFICATION_MOTION,
            0,
            UserHandle.USER_CURRENT,
        )
    if (motion == 0 || stack !is ViewGroup) return
    val rise = 34f * stack.resources.displayMetrics.density
    stack.children
        .filter { it.visibility == View.VISIBLE }
        .sortedBy { it.y }
        .forEachIndexed { index, child ->
            val animation = AnimationSet(false)
            animation.addAnimation(AlphaAnimation(0f, 1f))
            when (motion) {
                CASCADE -> animation.addAnimation(TranslateAnimation(0f, 0f, rise, 0f))
                SLIDE_IN ->
                    animation.addAnimation(
                        TranslateAnimation(
                            Animation.RELATIVE_TO_SELF,
                            1.1f,
                            Animation.RELATIVE_TO_SELF,
                            0f,
                            Animation.ABSOLUTE,
                            0f,
                            Animation.ABSOLUTE,
                            0f,
                        )
                    )
            }
            animation.duration = 450
            animation.startOffset = index * 80L
            animation.fillBefore = true
            animation.interpolator = PathInterpolator(.2f, 1.2f, .4f, 1f)
            child.startAnimation(animation)
        }
}
