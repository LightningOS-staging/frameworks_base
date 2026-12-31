/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.res.Configuration
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.internal.lightning.LightningMaterial
import kotlin.math.roundToInt

private val BlurRadius = 24.dp
private const val MIN_OPACITY = 0.6f

@Composable
internal fun Modifier.islandSurface(
    type: Int,
    radius: () -> Dp,
    opacity: () -> Float = { 1f },
): Modifier {
    val context = LocalContext.current
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    val windowManager =
        remember(context) { context.getSystemService(WindowManager::class.java) }
    var blurEnabled by remember { mutableStateOf(windowManager.isCrossWindowBlurEnabled) }
    DisposableEffect(windowManager) {
        val listener = java.util.function.Consumer<Boolean> { blurEnabled = it }
        windowManager.addCrossWindowBlurEnabledListener(context.mainExecutor, listener)
        onDispose { windowManager.removeCrossWindowBlurEnabledListener(listener) }
    }
    val dark =
        remember(context, configuration) {
            val night = Configuration(configuration)
            night.uiMode =
                night.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv() or
                    Configuration.UI_MODE_NIGHT_YES
            context.createConfigurationContext(night)
        }
    val material =
        remember(dark, type) { LightningMaterial.of(dark, type).takeUnless { it.isStock } }
    val blur =
        remember(material, blurEnabled) {
            if (material == null || !blurEnabled) {
                null
            } else {
                view.viewRootImpl?.createBackgroundBlurDrawable()
            }
        }
    DisposableEffect(blur) { onDispose { blur?.setVisible(false, false) } }
    if (material == null || blur == null) {
        return drawBehind {
            val corner = CornerRadius(radius().toPx().coerceAtLeast(0f))
            drawRoundRect(Color.Black, cornerRadius = corner)
        }
    }
    val base = Color(material.color(dark, android.graphics.Color.BLACK, true))
    val fill = base.copy(alpha = maxOf(base.alpha, MIN_OPACITY))
    val rim = material.rimColors(dark).map { Color(it) }
    return drawBehind {
        val round = radius().toPx().coerceAtLeast(0f).coerceAtMost(size.minDimension / 2f)
        val corner = CornerRadius(round)
        drawIntoCanvas {
            blur.setBlurRadius(material.blurRadius(BlurRadius.roundToPx()))
            blur.setCornerRadius(round)
            blur.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            blur.alpha = (opacity() * 255).roundToInt().coerceIn(0, 255)
            blur.draw(it.nativeCanvas)
        }
        drawRoundRect(fill, cornerRadius = corner)
        drawRoundRect(
            Brush.linearGradient(rim),
            cornerRadius = corner,
            style = Stroke(material.rimWidthDp().dp.toPx()),
        )
    }
}
