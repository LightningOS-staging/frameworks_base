/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightning.controls

import android.content.Context
import android.database.ContentObserver
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.AttributeSet
import android.view.View
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.viewinterop.AndroidView
import com.android.internal.util.lightning.ControlStyles
import com.google.android.material.materialswitch.MaterialSwitch

class LightningMaterialSwitch
@JvmOverloads
constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = com.google.android.material.R.attr.materialSwitchStyle,
) : MaterialSwitch(context, attrs, defStyleAttr) {
    init {
        val style = ControlStyles.switchStyle(getContext())
        if (style != ControlStyles.DEFAULT) {
            showText = false
            splitTrack = false
            thumbTextPadding = 0
            switchMinWidth = 0
            trackDecorationDrawable = null
            thumbIconDrawable = null
            trackTintList = null
            thumbTintList = null
            trackDrawable = ControlStyles.switchTrack(getContext(), style)
            thumbDrawable = ControlStyles.switchThumb(getContext(), style)
            refreshDrawableState()
        }
    }
}

@Composable
fun LightningSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    thumbContent: (@Composable () -> Unit)? = null,
) {
    val context = LocalContext.current
    val style = remember(context) { ControlStyles.switchStyle(context) }
    if (style == ControlStyles.DEFAULT) {
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = modifier,
            thumbContent = thumbContent,
        )
    } else {
        AndroidView(
            factory = { android.widget.Switch(it) },
            modifier = modifier,
            update = { view ->
                view.setOnCheckedChangeListener(null)
                view.isChecked = checked
                view.setOnCheckedChangeListener { _, value -> onCheckedChange(value) }
            },
        )
    }
}

@Composable
fun rememberSliderStyle(): Int {
    val context = LocalContext.current
    val style by
        produceState(ControlStyles.sliderStyle(context), context) {
            val observer =
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        value = ControlStyles.sliderStyle(context)
                    }
                }
            context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(ControlStyles.SLIDER_STYLE_KEY),
                false,
                observer,
                UserHandle.USER_ALL,
            )
            value = ControlStyles.sliderStyle(context)
            awaitDispose { context.contentResolver.unregisterContentObserver(observer) }
        }
    return style
}

@Composable
fun LightningSliderTrack(
    style: Int,
    fraction: () -> Float,
    enabled: Boolean,
    interactionSource: MutableInteractionSource,
    modifier: Modifier = Modifier,
    content: DrawScope.() -> Unit = {},
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val dragged by interactionSource.collectIsDraggedAsState()
    val pressed by interactionSource.collectIsPressedAsState()
    var frame by remember { mutableIntStateOf(0) }
    val drawable =
        remember(context, configuration, style) {
            ControlStyles.slider(context, style).apply { setShowValue(true) }
        }
    DisposableEffect(drawable) {
        val handler = Handler(Looper.getMainLooper())
        val redraw = Runnable { frame++ }
        drawable.callback =
            object : Drawable.Callback {
                override fun invalidateDrawable(who: Drawable) {
                    handler.removeCallbacks(redraw)
                    handler.post(redraw)
                }

                override fun scheduleDrawable(who: Drawable, what: Runnable, at: Long) {
                    handler.postAtTime(what, who, at)
                }

                override fun unscheduleDrawable(who: Drawable, what: Runnable) {
                    handler.removeCallbacks(what, who)
                }
            }
        onDispose {
            drawable.callback = null
            handler.removeCallbacksAndMessages(null)
        }
    }
    Spacer(
        modifier.drawBehind {
            frame
            drawable.state =
                intArrayOf(
                    if (enabled) android.R.attr.state_enabled else 0,
                    if (dragged || pressed) android.R.attr.state_pressed else 0,
                )
            drawable.layoutDirection =
                if (layoutDirection == LayoutDirection.Rtl) View.LAYOUT_DIRECTION_RTL
                else View.LAYOUT_DIRECTION_LTR
            drawable.level = (fraction() * 10000).toInt()
            drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
            drawIntoCanvas { drawable.draw(it.nativeCanvas) }
            content()
        }
    )
}
