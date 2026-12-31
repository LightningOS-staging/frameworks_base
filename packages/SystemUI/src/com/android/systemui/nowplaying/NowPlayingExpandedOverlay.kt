/*
 * Copyright (C) 2024-2026 Lunaris AOSP
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * SPDX-FileCopyrightText: 2026 LightningOS
 */
package com.android.systemui.nowplaying

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.android.compose.theme.PlatformTheme

class NowPlayingExpandedOverlay(
    private val context: Context,
    private val windowManager: WindowManager,
    private val mediaSessionManager: MediaSessionManager,
) {
    private var overlayView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun show() {
        if (overlayView != null) return
        NowPlayingOverlayState.setOverlayOpen(true)
        ensureMainThread { showInternal() }
    }

    fun hide() {
        NowPlayingOverlayState.setOverlayOpen(false)
        ensureMainThread {
            mainHandler.postDelayed({ hideInternal() }, 220L)
        }
    }

    private fun ensureMainThread(action: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) action()
        else mainHandler.post(action)
    }

    private fun showInternal() {
        val lco = OverlayLifecycleOwner().also { lifecycleOwner = it }
        lco.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lco.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lco.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        val view = ComposeView(context).apply {
            setContent {
                PlatformTheme {
                    NowPlayingExpandedPanel(
                        onDismiss = { hide() },
                        onTogglePlayPause = { togglePlayPause() },
                        onSkipNext = { skipNext() },
                        onSkipPrev = { skipPrev() },
                        onSeekTo = { pos -> seekTo(pos) },
                        onOpenApp = { openMediaApp() },
                    )
                }
            }
        }
        view.setViewTreeLifecycleOwner(lco)
        view.setViewTreeSavedStateRegistryOwner(lco)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_STATUS_BAR_SUB_PANEL,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.FILL_HORIZONTAL
            title = "NowPlayingExpanded"
        }

        windowManager.addView(view, params)
        overlayView = view
    }

    private fun hideInternal() {
        overlayView?.let { view ->
            lifecycleOwner?.apply {
                handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
                handleLifecycleEvent(Lifecycle.Event.ON_STOP)
                handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
            }
            windowManager.removeViewImmediate(view)
        }
        overlayView = null
        lifecycleOwner = null
    }

    private fun getController(): MediaController? =
        try { mediaSessionManager.getActiveSessions(null).firstOrNull() }
        catch (_: Exception) { null }

    private fun togglePlayPause() {
        val c = getController() ?: return
        when (c.playbackState?.state) {
            PlaybackState.STATE_PLAYING -> c.transportControls.pause()
            else -> c.transportControls.play()
        }
    }

    private fun skipNext() { getController()?.transportControls?.skipToNext() }
    private fun skipPrev() { getController()?.transportControls?.skipToPrevious() }
    private fun seekTo(pos: Long) { getController()?.transportControls?.seekTo(pos) }

    private fun openMediaApp() {
        val pkg = getController()?.packageName ?: return
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return
        try { context.startActivity(intent) } catch (_: Exception) {}
        hide()
    }
}

@Composable
private fun NowPlayingExpandedPanel(
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onOpenApp: () -> Unit,
) {
    val isOpen by NowPlayingOverlayState.isOverlayOpen.collectAsState()
    if (isOpen) {
        PlatformTheme {
            NowPlayingPlayer(
                onDismiss,
                onTogglePlayPause,
                onSkipNext,
                onSkipPrev,
                onSeekTo,
                onOpenApp,
            )
        }
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry  get() = savedStateController.savedStateRegistry

    init {
        savedStateController.performRestore(null)
    }

    fun handleLifecycleEvent(event: Lifecycle.Event) {
        registry.handleLifecycleEvent(event)
    }
}
