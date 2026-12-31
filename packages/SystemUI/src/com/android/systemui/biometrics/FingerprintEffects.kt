/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.biometrics

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.PointF
import android.hardware.display.DisplayManager
import android.os.RemoteException
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import android.util.RotationUtils
import android.view.Gravity
import android.view.Surface
import android.view.View
import android.view.WindowManager
import android.view.WindowManagerGlobal
import android.window.ScreenCaptureInternal

class FingerprintEffects(
    private val context: Context,
    private val authController: AuthController,
) {
    private val windowManager by lazy { context.getSystemService(WindowManager::class.java)!! }
    private var touchView: View? = null
    private var unlockAnimator: ValueAnimator? = null

    private val touchEffect: Int
        get() =
            Settings.System.getIntForUser(
                context.contentResolver,
                Settings.System.UDFPS_TOUCH_EFFECT,
                0,
                UserHandle.USER_CURRENT,
            )

    val hasTouchEffect: Boolean
        get() = touchEffect in 1..TOUCH_EFFECT_COUNT

    fun showTouch() {
        val effect = touchEffect
        if (effect !in 1..TOUCH_EFFECT_COUNT) return
        if (authController.udfpsLocation == null) return
        val center = authController.fingerprintSensorLocation ?: return
        hideTouch()
        val size =
            (FingerprintTouchEffectView.SIZE * context.resources.displayMetrics.density / 2).toInt()
        val params =
            windowParams(WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY, size, size).apply {
                x = center.x - size / 2
                y = center.y - size / 2
                title = "FingerprintTouchEffect"
            }
        touchView = addWindow(FingerprintTouchEffectView(context, effect), params)
    }

    fun hideTouch() {
        touchView?.let { removeWindow(it) }
        touchView = null
    }

    fun playUnlock() {
        val effect =
            Settings.System.getIntForUser(
                context.contentResolver,
                Settings.System.LOCKSCREEN_UNLOCK_ANIMATION,
                0,
                UserHandle.USER_CURRENT,
            )
        if (!isUnlockEffect(effect) || !ValueAnimator.areAnimatorsEnabled()) return
        cancelUnlock()
        hideTouch()
        val screen = captureScreen() ?: return
        val view =
            FingerprintUnlockEffectView(
                context,
                effect - FIRST_UNLOCK_EFFECT + 1,
                screen,
                unlockOrigin(),
            )
        val params =
            windowParams(
                    WindowManager.LayoutParams.TYPE_SECURE_SYSTEM_OVERLAY,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                )
                .apply { title = "FingerprintUnlockEffect" }
        addWindow(view, params) ?: return
        unlockAnimator =
            ValueAnimator.ofFloat(0f, 1f).apply {
                duration = UNLOCK_DURATION_MS
                addUpdateListener { view.progress = it.animatedValue as Float }
                addListener(
                    object : AnimatorListenerAdapter() {
                        override fun onAnimationEnd(animation: Animator) {
                            removeWindow(view)
                        }
                    }
                )
                start()
            }
    }

    fun cancelUnlock() {
        unlockAnimator?.cancel()
        unlockAnimator = null
    }

    private fun captureScreen(): Bitmap? =
        try {
            val listener = ScreenCaptureInternal.createSyncCaptureListener()
            WindowManagerGlobal.getWindowManagerService()
                ?.captureDisplay(context.displayId, null, listener)
            listener.getBuffer()?.asBitmap()
        } catch (e: RemoteException) {
            Log.e(TAG, "Unable to capture the lock screen", e)
            null
        }

    private fun unlockOrigin(): PointF {
        val bounds = windowManager.currentWindowMetrics.bounds
        if (authController.udfpsLocation != null) {
            authController.fingerprintSensorLocation?.let {
                return PointF(it.x.toFloat(), it.y.toFloat())
            }
        }
        val side =
            authController.sfpsProps?.firstOrNull()?.location
                ?: return PointF(bounds.width() / 2f, bounds.height() / 2f)
        val rotation =
            context
                .getSystemService(DisplayManager::class.java)!!
                .getDisplay(context.displayId)
                .rotation
        val sideways = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
        val width = (if (sideways) bounds.height() else bounds.width()).toFloat()
        val height = (if (sideways) bounds.width() else bounds.height()).toFloat()
        val scale = authController.scaleFactor
        val origin =
            if (side.sensorLocationY != 0) {
                PointF(width, side.sensorLocationY * scale)
            } else {
                PointF(side.sensorLocationX * scale, 0f)
            }
        RotationUtils.rotatePointF(origin, rotation, width, height)
        return origin
    }

    private fun windowParams(type: Int, width: Int, height: Int) =
        WindowManager.LayoutParams(
                width,
                height,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            )
            .apply {
                gravity = Gravity.TOP or Gravity.LEFT
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
                setTrustedOverlay()
            }

    private fun addWindow(view: View, params: WindowManager.LayoutParams): View? =
        try {
            windowManager.addView(view, params)
            view
        } catch (e: RuntimeException) {
            Log.e(TAG, "Unable to add effect window", e)
            null
        }

    private fun removeWindow(view: View) {
        try {
            windowManager.removeViewImmediate(view)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Effect window already removed", e)
        }
    }

    companion object {
        private const val TAG = "FingerprintEffects"
        private const val TOUCH_EFFECT_COUNT = 16
        private const val FIRST_UNLOCK_EFFECT = 5
        private const val UNLOCK_EFFECT_COUNT = 16
        private const val UNLOCK_DURATION_MS = 850L

        fun isUnlockEffect(animation: Int): Boolean =
            animation in FIRST_UNLOCK_EFFECT until FIRST_UNLOCK_EFFECT + UNLOCK_EFFECT_COUNT
    }
}
