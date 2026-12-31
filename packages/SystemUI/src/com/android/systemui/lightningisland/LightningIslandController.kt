/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Rect
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.PixelFormat
import android.os.Handler
import android.os.PowerManager
import android.os.UserHandle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import com.android.compose.theme.PlatformTheme
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.statusbar.StatusBarStateController
import com.android.systemui.settings.UserTracker
import com.android.systemui.shade.ShadeController
import com.android.systemui.shade.domain.interactor.ShadeInteractor
import com.android.systemui.shared.system.TaskStackChangeListener
import com.android.systemui.shared.system.TaskStackChangeListeners
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.policy.KeyguardStateController
import java.util.concurrent.Executor
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private const val WINDOW_HEIGHT_DP = 440
private const val LOCK_BAR_BOTTOM_DP = 72

@SysUISingleton
class LightningIslandController
@Inject
constructor(
    private val context: Context,
    private val windowManager: WindowManager,
    private val powerManager: PowerManager,
    private val statusBarStateController: StatusBarStateController,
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
    private val soundSource: IslandSoundSource,
    private val vpnSource: IslandVpnSource,
    private val hotspotSource: IslandHotspotSource,
    private val bluetoothSource: IslandBluetoothSource,
    private val progressSource: IslandProgressSource,
) : CoreStartable {

    private var prefs by mutableStateOf(LightningIslandPrefs())
    private var expanded by mutableStateOf(false)
    private var visible by mutableStateOf(true)
    private var shadeExpanded = false
    private var root: LightningIslandRootView? = null
    private var lockRoot: LightningIslandRootView? = null
    private var target: String? = null
    private var claimedCall: String? = null
    private var replying = false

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

                override fun onPrimaryBouncerShowingChanged() = updateVisibility()
            }
        )
        statusBarStateController.addCallback(
            object : StatusBarStateController.StateListener {
                override fun onDozingChanged(isDozing: Boolean) = updateVisibility()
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
            val notification = entry.sbn.notification
            if (
                notification.category == Notification.CATEGORY_CALL &&
                    notification.fullScreenIntent != null
            ) {
                claimCall(entry)
            } else {
                IslandType.NOTIFICATION in prefs.types &&
                    !keyguardStateController.isShowing &&
                    root?.visibility == View.VISIBLE &&
                    context.resources.configuration.orientation ==
                        Configuration.ORIENTATION_PORTRAIT &&
                    notificationSource.showCard(entry)
            }
        }
        writeTarget()
        musicSource.start()
        notificationSource.start()
        batterySource.start()
        recordingSource.start()
        soundSource.start()
        vpnSource.start()
        hotspotSource.start()
        bluetoothSource.start()
        progressSource.start()
        update()
    }

    private fun update() {
        prefs = LightningIslandPrefs.read(context.contentResolver)
        if (prefs.enabled) attach() else detach()
        updateVisibility()
    }

    private fun canShowCall() =
        prefs.callPopup &&
            IslandType.CALL in prefs.types &&
            root?.isAttachedToWindow == true &&
            !keyguardStateController.isShowing &&
            powerManager.isInteractive &&
            !statusBarStateController.isDreaming &&
            context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    private fun claimCall(entry: NotificationEntry): Boolean {
        val claim =
            canShowCall() &&
                (claimedCall == entry.key || root?.visibility == View.VISIBLE) &&
                notificationSource.showCall(entry)
        if (claim) {
            claimedCall = entry.key
            state.hidden.remove(IslandType.CALL)
        } else if (claimedCall == entry.key) {
            claimedCall = null
        }
        return claim
    }

    private fun handOffCall() {
        val key = claimedCall ?: return
        if (canShowCall()) return
        claimedCall = null
        if (!powerManager.isInteractive) return
        val options =
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                )
        try {
            notificationSource.ringingScreen(key)?.send(options.toBundle())
        } catch (ignored: PendingIntent.CanceledException) {}
    }

    private fun updateVisibility() {
        val lockedOut =
            keyguardStateController.isShowing &&
                (!prefs.lockScreen ||
                    keyguardStateController.isOccluded ||
                    keyguardStateController.isPrimaryBouncerShowing)
        val blocked = shadeExpanded || statusBarStateController.isDozing || lockedOut
        if (blocked) expanded = false
        visible = !blocked
        val bar = !blocked && keyguardStateController.isShowing && prefs.lockBar && prefs.enabled
        root?.visibility = if (blocked || bar) View.GONE else View.VISIBLE
        if (blocked || bar) setScrim(false)
        if (bar) attachLockBar() else detachLockBar()
        handOffCall()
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

    private fun setReplying(typing: Boolean) {
        val view = root ?: return
        if (replying == typing) return
        replying = typing
        val params = view.layoutParams as WindowManager.LayoutParams
        params.flags =
            if (typing) {
                params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            } else {
                params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            }
        windowManager.updateViewLayout(view, params)
        state.holdReply(typing)
    }

    private fun setScrim(shown: Boolean) {
        val view = root ?: return
        val params = view.layoutParams as WindowManager.LayoutParams
        val dim = WindowManager.LayoutParams.FLAG_DIM_BEHIND
        val flags = if (shown) params.flags or dim else params.flags and dim.inv()
        if (flags == params.flags) return
        params.flags = flags
        params.dimAmount = 0.35f
        windowManager.updateViewLayout(view, params)
    }

    private fun nowPlayingOnLockScreen(): Boolean {
        fun on(key: String) =
            Settings.System.getIntForUser(
                context.contentResolver,
                key,
                0,
                userTracker.userId,
            ) == 1
        return on("nowplaying_enabled") && on("nowplaying_show_on_lockscreen")
    }

    private fun attachLockBar() {
        if (lockRoot != null) return
        val view = LightningIslandRootView(context, {}, {})
        val skipMusic = nowPlayingOnLockScreen()
        view.addView(
            ComposeView(context).apply {
                setContent {
                    CompositionLocalProvider(LocalIslandShown provides true) {
                        PlatformTheme { IslandLockBar(state, prefs, skipMusic) }
                    }
                }
            }
        )
        val params =
            WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_NAVIGATION_BAR_PANEL,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                    PixelFormat.TRANSLUCENT,
                )
                .apply {
                    gravity = Gravity.BOTTOM
                    fitInsetsTypes = 0
                    y = (LOCK_BAR_BOTTOM_DP * context.resources.displayMetrics.density).toInt()
                    privateFlags =
                        privateFlags or WindowManager.LayoutParams.PRIVATE_FLAG_TRUSTED_OVERLAY
                    title = "LightningIslandLockBar"
                }
        view.addOnLayoutChangeListener { v, left, top, right, bottom, _, _, _, _ ->
            val side = (36 * v.resources.displayMetrics.density).toInt()
            (v as LightningIslandRootView).setTouchRect(
                0,
                Rect(side, 0, right - left - side, bottom - top),
            )
        }
        windowManager.addView(view, params)
        lockRoot = view
    }

    private fun detachLockBar() {
        lockRoot?.let { windowManager.removeView(it) }
        lockRoot = null
    }

    private fun attach() {
        if (root != null) return
        val view = LightningIslandRootView(context, { if (!replying) expanded = false }, ::handOffCall)
        view.addView(
            ComposeView(context).apply {
                setContent {
                    CompositionLocalProvider(LocalIslandShown provides visible) {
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
                                onReplying = ::setReplying,
                                onTargetChange = ::publishTarget,
                                onTouchRect = view::setTouchRect,
                                onScrim = ::setScrim,
                            )
                        }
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
                    softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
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
        detachLockBar()
        root?.let { windowManager.removeView(it) }
        root = null
        expanded = false
        if (replying) {
            replying = false
            state.holdReply(false)
        }
        IslandStatusBarSpace.set(0, 0)
        publishTarget(null)
    }
}
