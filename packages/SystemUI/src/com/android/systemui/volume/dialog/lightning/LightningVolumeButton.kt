/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.volume.dialog.lightning

import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import com.android.systemui.res.R
import lineageos.providers.LineageSettings

class LightningVolumeButton(private val context: Context) {

    private val windows = context.getSystemService(WindowManager::class.java)!!
    private var button: View? = null
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = update()
        }

    fun start() {
        val resolver = context.contentResolver
        listOf(
                Settings.System.getUriFor(KEY),
                Settings.System.getUriFor("lightning_volume_style"),
                LineageSettings.Secure.getUriFor(LineageSettings.Secure.VOLUME_PANEL_ON_LEFT),
            )
            .forEach {
                resolver.registerContentObserver(it, false, observer, UserHandle.USER_ALL)
            }
        context.registerReceiverForAllUsers(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = update()
            },
            IntentFilter(Intent.ACTION_USER_SWITCHED),
            null,
            Handler(Looper.getMainLooper()),
            Context.RECEIVER_EXPORTED,
        )
        update()
    }

    private fun update() {
        button?.let { windows.removeView(it) }
        button = null
        val enabled =
            Settings.System.getIntForUser(
                context.contentResolver,
                KEY,
                0,
                ActivityManager.getCurrentUser(),
            ) != 0 && lightningVolumeStyle(context) == STYLE_FROSTED
        if (!enabled) return
        val onLeft =
            LineageSettings.Secure.getIntForUser(
                context.contentResolver,
                LineageSettings.Secure.VOLUME_PANEL_ON_LEFT,
                0,
                ActivityManager.getCurrentUser(),
            ) != 0
        val density = context.resources.displayMetrics.density
        fun px(dp: Int) = (dp * density).toInt()
        val view =
            ImageView(context).apply {
                setImageResource(R.drawable.ic_lightning_volume_button)
                scaleType = ImageView.ScaleType.CENTER
                contentDescription = context.getString(R.string.lightning_volume_title)
                setOnClickListener {
                    context
                        .getSystemService(AudioManager::class.java)!!
                        .adjustStreamVolume(
                            AudioManager.STREAM_MUSIC,
                            AudioManager.ADJUST_SAME,
                            AudioManager.FLAG_SHOW_UI,
                        )
                }
            }
        val tint =
            GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0x8C22243A.toInt())
            }
        view.background = tint
        view.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    val blur = v.viewRootImpl.createBackgroundBlurDrawable()
                    blur.setBlurRadius(px(34))
                    blur.setCornerRadius(px(24).toFloat())
                    v.background = LayerDrawable(arrayOf(blur, tint))
                }

                override fun onViewDetachedFromWindow(v: View) {}
            }
        )
        val params =
            WindowManager.LayoutParams(
                px(48),
                px(48),
                WindowManager.LayoutParams.TYPE_VOLUME_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT,
            )
        params.gravity = Gravity.TOP or if (onLeft) Gravity.LEFT else Gravity.RIGHT
        params.x = px(14)
        params.y = px(300)
        params.privateFlags =
            params.privateFlags or WindowManager.LayoutParams.SYSTEM_FLAG_SHOW_FOR_ALL_USERS
        params.title = "LightningVolumeButton"
        windows.addView(view, params)
        button = view
    }

    private companion object {
        const val KEY = "lightning_volume_button"
    }
}
