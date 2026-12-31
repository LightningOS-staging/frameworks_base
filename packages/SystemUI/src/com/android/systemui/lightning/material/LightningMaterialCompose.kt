/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightning.material

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.android.internal.lightning.LightningMaterial

@Composable
fun rememberLightningMaterial(): LightningMaterial {
    val context = LocalContext.current
    val initial = remember(context) { LightningMaterial.get(context) }
    val material by
        produceState(initial, context) {
            val observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        value = LightningMaterial.get(context)
                    }
                }
            LightningMaterial.SETTINGS.forEach {
                context.contentResolver.registerContentObserver(
                    Settings.System.getUriFor(it),
                    false,
                    observer,
                    UserHandle.USER_ALL,
                )
            }
            value = LightningMaterial.get(context)
            awaitDispose { context.contentResolver.unregisterContentObserver(observer) }
        }
    return material
}

@Composable
fun Color.lightningMaterial(material: LightningMaterial): Color {
    return if (material.isStock) this
    else Color(material.color(LocalContext.current, toArgb(), true))
}

@Composable
fun Modifier.lightningMaterialRim(material: LightningMaterial, shape: Shape): Modifier {
    if (material.isStock) return this
    val colors = material.rimColors(LocalContext.current).map { Color(it) }
    return border(material.rimWidthDp().dp, Brush.linearGradient(colors), shape)
}
