/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.ui.composable

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Matrix
import android.graphics.drawable.Drawable
import android.os.UserHandle
import android.provider.Settings
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.android.systemui.android.header.StatusBarHeaderMachine

@SuppressLint("StaticFieldLeak") private var headerMachine: StatusBarHeaderMachine? = null

private fun headerMachine(context: Context): StatusBarHeaderMachine =
    headerMachine
        ?: StatusBarHeaderMachine(context.applicationContext).also { headerMachine = it }

@Composable
fun QsHeaderImage(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var image by remember { mutableStateOf<Drawable?>(null) }
    var refresh by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val machine = headerMachine(context)
        val observer =
            object : StatusBarHeaderMachine.IStatusBarHeaderMachineObserver {
                override fun updateHeader(headerImage: Drawable?, force: Boolean) {
                    image = headerImage
                    refresh++
                }

                override fun disableHeader() {
                    image = null
                }

                override fun refreshHeader() {
                    refresh++
                }
            }
        machine.addObserver(observer)
        machine.updateEnablement()
        onDispose { machine.removeObserver(observer) }
    }

    val drawable = image ?: return
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) return

    val height = remember(refresh) { context.headerSetting("status_bar_custom_header_height", 142) }
    val shadow = remember(refresh) { context.headerSetting("status_bar_custom_header_shadow", 0) }

    AndroidView(
        factory = {
            ImageView(it).apply {
                scaleType = ImageView.ScaleType.MATRIX
                addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                    (view as ImageView).cropFromTop()
                }
            }
        },
        update = {
            it.setImageDrawable(drawable)
            it.cropFromTop()
            it.imageAlpha = (255 - shadow).coerceIn(0, 255)
        },
        modifier =
            modifier
                .fillMaxWidth()
                .height(height.dp)
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush =
                            Brush.verticalGradient(
                                0.445f to Color.Black,
                                1f to Color.Transparent,
                            ),
                        blendMode = BlendMode.DstIn,
                    )
                },
    )
}

private fun ImageView.cropFromTop() {
    val image = drawable ?: return
    if (image.intrinsicWidth <= 0 || image.intrinsicHeight <= 0) return
    val scale =
        maxOf(width.toFloat() / image.intrinsicWidth, height.toFloat() / image.intrinsicHeight)
    imageMatrix =
        Matrix().apply {
            setScale(scale, scale)
            postTranslate((width - image.intrinsicWidth * scale) / 2f, 0f)
        }
}

private fun Context.headerSetting(key: String, default: Int): Int =
    Settings.System.getIntForUser(contentResolver, key, default, UserHandle.USER_CURRENT)
