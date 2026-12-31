/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.os.Handler
import android.os.UserHandle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.android.compose.theme.PlatformTheme
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.settings.UserTracker
import com.android.systemui.shade.ShadeController
import com.android.systemui.shade.domain.interactor.ShadeInteractor
import com.android.systemui.shared.system.TaskStackChangeListener
import com.android.systemui.shared.system.TaskStackChangeListeners
import com.android.systemui.statusbar.policy.KeyguardStateController
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val WINDOW_HEIGHT_DP = 360

@SysUISingleton
class LightningIslandController
@Inject
constructor(
    private val context: Context,
    private val windowManager: WindowManager,
    private val userTracker: UserTracker,
    private val keyguardStateController: KeyguardStateController,
    private val shadeInteractor: ShadeInteractor,
    private val shadeController: ShadeController,
    @Application private val scope: CoroutineScope,
    @Main private val handler: Handler,
    @Main private val executor: Executor,
    private val state: LightningIslandState,
    private val musicSource: IslandMusicSource,
    private val notificationSource: IslandNotificationSource,
    private val batterySource: IslandBatterySource,
    private val recordingSource: IslandRecordingSource,
) : CoreStartable {

    private var prefs by mutableStateOf(LightningIslandPrefs())
    private var expanded by mutableStateOf(false)
    private var shadeExpanded = false
    private var root: LightningIslandRootView? = null
    private var target: String? = null

    override fun start() {
        val observer =
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = update()
            }
        LightningIslandPrefs.keys.forEach {
            context.contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(it),
                false,
                observer,
                UserHandle.USER_ALL,
            )
        }
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) {
                    update()
                    writeTarget()
                }
            },
            executor,
        )
        keyguardStateController.addCallback(
            object : KeyguardStateController.Callback {
                override fun onKeyguardShowingChanged() = updateVisibility()
            }
        )
        scope.launch {
            shadeInteractor.isAnyExpanded.collect {
                shadeExpanded = it
                handler.post { updateVisibility() }
            }
        }
        TaskStackChangeListeners.getInstance()
            .registerTaskStackListener(
                object : TaskStackChangeListener {
                    override fun onTaskStackChanged() {
                        expanded = false
                    }
                }
            )
        context.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    expanded = false
                }
            },
            IntentFilter(Intent.ACTION_CLOSE_SYSTEM_DIALOGS).apply {
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            Context.RECEIVER_EXPORTED,
        )
        IslandPeek.claim = { entry ->
            IslandType.NOTIFICATION in prefs.types &&
                root?.visibility == View.VISIBLE &&
                context.resources.configuration.orientation ==
                    Configuration.ORIENTATION_PORTRAIT &&
                notificationSource.showCard(entry)
        }
        writeTarget()
        musicSource.start()
        notificationSource.start()
        batterySource.start()
        recordingSource.start()
        update()
    }

    private fun update() {
        prefs = LightningIslandPrefs.read(context.contentResolver)
        if (prefs.enabled) attach() else detach()
        updateVisibility()
    }

    private fun updateVisibility() {
        val blocked = shadeExpanded || keyguardStateController.isShowing
        if (blocked) expanded = false
        root?.visibility = if (blocked) View.GONE else View.VISIBLE
    }

    private fun publishTarget(value: String?) {
        if (target == value) return
        target = value
        writeTarget()
    }

    private fun writeTarget() {
        Settings.Secure.putStringForUser(
            context.contentResolver,
            Settings.Secure.LIGHTNING_ISLAND_TARGET,
            target,
            userTracker.userId,
        )
    }

    private fun attach() {
        if (root != null) return
        val view = LightningIslandRootView(context) { expanded = false }
        view.addView(
            ComposeView(context).apply {
                setContent {
                    PlatformTheme {
                        LightningIsland(
                            state = state,
                            prefs = prefs,
                            expanded = expanded,
                            onExpandedChange = { expanded = it },
                            onOpenShade = {
                                expanded = false
                                shadeController.animateExpandShade()
                            },
                            onTargetChange = ::publishTarget,
                            onTouchRect = view::setTouchRect,
                        )
                    }
                }
            }
        )
        val height = (WINDOW_HEIGHT_DP * context.resources.displayMetrics.density).toInt()
        val params =
            WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    height,
                    WindowManager.LayoutParams.TYPE_NAVIGATION_BAR_PANEL,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                )
                .apply {
                    gravity = Gravity.TOP
                    fitInsetsTypes = 0
                    layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    privateFlags =
                        privateFlags or WindowManager.LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY
                    title = "LightningIsland"
                }
        windowManager.addView(view, params)
        root = view
    }

    private fun detach() {
        root?.let { windowManager.removeView(it) }
        root = null
        expanded = false
        IslandStatusBarSpace.set(0, 0)
        publishTarget(null)
    }
}
