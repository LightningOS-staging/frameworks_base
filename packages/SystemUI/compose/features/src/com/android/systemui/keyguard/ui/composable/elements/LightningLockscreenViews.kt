/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.keyguard.ui.composable.elements

import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.LayoutInflater
import androidx.annotation.LayoutRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.Dependency
import com.android.systemui.plugins.statusbar.StatusBarStateController
import com.android.systemui.res.R

@Composable
fun rememberCustomClockStyle(): State<Int> {
    val resolver = LocalContext.current.contentResolver
    val read = {
        Settings.Secure.getIntForUser(
            resolver,
            Settings.Secure.LOCK_SCREEN_CUSTOM_CLOCK_STYLE,
            0,
            UserHandle.USER_CURRENT,
        )
    }
    return produceState(initialValue = read(), resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    value = read()
                }
            }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.LOCK_SCREEN_CUSTOM_CLOCK_STYLE),
            false,
            observer,
            UserHandle.USER_ALL,
        )
        value = read()
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
}

@Composable
fun rememberSystemSetting(name: String): State<Int> {
    val resolver = LocalContext.current.contentResolver
    val read = { Settings.System.getIntForUser(resolver, name, 0, UserHandle.USER_CURRENT) }
    return produceState(initialValue = read(), resolver, name) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) {
                    value = read()
                }
            }
        resolver.registerContentObserver(
            Settings.System.getUriFor(name),
            false,
            observer,
            UserHandle.USER_ALL,
        )
        value = read()
        awaitDispose { resolver.unregisterContentObserver(observer) }
    }
}

@Composable
fun rememberClockAlpha(): Float {
    val art by rememberSystemSetting("aod_art_style")
    val controller = remember { Dependency.get(StatusBarStateController::class.java) }
    val dozing by
        produceState(initialValue = controller.isDozing, controller) {
            val listener =
                object : StatusBarStateController.StateListener {
                    override fun onDozingChanged(isDozing: Boolean) {
                        value = isDozing
                    }
                }
            controller.addCallback(listener)
            value = controller.isDozing
            awaitDispose { controller.removeCallback(listener) }
        }
    return if (dozing && art in 1..4) 0f else 1f
}

@Composable
fun AodImage() {
    LegacyLayout(R.layout.keyguard_aod_style)
}

@Composable
fun CustomClock() {
    LegacyLayout(R.layout.keyguard_clock_style)
}

@Composable
fun BelowClockViews() {
    LegacyLayout(R.layout.keyguard_weather)
    LegacyLayout(R.layout.keyguard_info_widgets)
    LegacyLayout(R.layout.keyguard_clock_widgets)
}

@Composable
private fun LegacyLayout(@LayoutRes layout: Int) {
    AndroidView(
        factory = { context -> LayoutInflater.from(context).inflate(layout, null) },
        modifier = Modifier.fillMaxWidth(),
    )
}
