/*
 * Copyright (C) 2024 The Android Open Source Project
 * Copyright (C) 2026 LightningOS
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
 */

package com.android.wm.shell.desktopmode

import android.app.ActivityManager.getCurrentUser
import android.app.ActivityOptions
import android.app.TaskInfo
import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.os.Bundle
import android.os.UserHandle
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.view.Display
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.addCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.fragment.app.FragmentActivity

/**
 * A transparent activity used in the desktop mode to show the wallpaper under the freeform windows.
 * This activity will be running in `FULLSCREEN` windowing mode, which ensures it hides Launcher.
 * When entering desktop, we would ensure that it's added behind desktop apps and removed when
 * leaving the desktop mode.
 *
 * Note! This activity should NOT interact directly with any other code in the Shell without calling
 * onto the shell main thread. Activities are always started on the main thread.
 */
class DesktopWallpaperActivity : FragmentActivity() {

    private var wallpaperManager: WallpaperManager? = null
    private var displayManager: DisplayManager? = null
    // TODO(b/432710419): Refresh current user on user change if needed
    private val currentUser: Int = getCurrentUser()
    private var initialDisplayId: Int? = null

    private val wallpaperColorsListener =
        object : WallpaperManager.OnColorsChangedListener {
            override fun onColorsChanged(colors: WallpaperColors?, which: Int) {}

            override fun onColorsChanged(colors: WallpaperColors?, which: Int, userId: Int) {
                if (userId == currentUser) {
                    updateStatusBarIconColors(colors)
                }
            }
        }

    private val displayRemovedListener =
        object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {
                // No-op
            }

            override fun onDisplayRemoved(displayId: Int) {
                // DesktopWallpaperActivity should never move to another display; if this
                // activity's display is removed, finish the activity.
                if (displayId == initialDisplayId) {
                    finish()
                }
            }

            override fun onDisplayChanged(displayId: Int) {
                // If the display can no longer host tasks, remove this to ensure
                // core does not move it to the front of another display.
                if (displayId == initialDisplayId && !display.canHostTasks()) finish()
            }
        }

    private lateinit var gestureDetector: GestureDetector

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Log.d(TAG, "onCreate")
        // Set to |false| by default. This shouldn't matter because
        // [Activity#onTopResumedActivityChanged] is supposed to be called after [onResume] which
        // should set the correct state. However, there's a lifecycle bug that causes it not to
        // be called after [onCreate] (see b/416700931) and may leave the wallpaper touchable after
        // entering desktop mode with another app. To prevent this make it not focusable by
        // default, as it is more likely a user will enter desktop with a task than without one
        // (entering through an empty desk may result in a reversed bug: unfocusable when we wanted
        // it to be focusable).
        updateFocusableFlag(focusable = false)

        onBackPressedDispatcher.addCallback(this) { moveTaskToBack(true) }

        // Handle wallpaper color changes
        wallpaperManager = getSystemService(WallpaperManager::class.java)
        wallpaperManager?.addOnColorsChangedListener(wallpaperColorsListener, mainThreadHandler)

        // Handle self-removal on display disconnect
        displayManager = getSystemService(DisplayManager::class.java)
        displayManager?.registerDisplayListener(displayRemovedListener, mainThreadHandler)

        // Set the initial color of status bar icons on activity creation.
        updateStatusBarIconColors(
            wallpaperManager?.getWallpaperColors(WallpaperManager.FLAG_SYSTEM, currentUser)
        )
        initialDisplayId = displayId
        gestureDetector = createWallpaperTouchGestureDetector()
        if (displayId != Display.DEFAULT_DISPLAY) addDesktopShortcuts()
    }

    override fun onResume() {
        super.onResume()
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onDestroy() {
        super.onDestroy()
        wallpaperManager?.removeOnColorsChangedListener(wallpaperColorsListener)
        displayManager?.unregisterDisplayListener(displayRemovedListener)
    }

    override fun onMovedToDisplay(displayId: Int, config: Configuration?) {
        finish()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean =
        gestureDetector.onTouchEvent(event) || super.onTouchEvent(event)

    private fun addDesktopShortcuts() {
        val userContext = createContextAsUser(UserHandle.of(currentUser), 0)
        val pm = userContext.packageManager
        val density = resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val column =
            LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(14), dp(14), dp(14))
            }
        val queries =
            listOf(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_FILES),
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY),
                Intent(Settings.ACTION_SETTINGS),
            )
        for (query in queries) {
            val target = pm.queryIntentActivities(query, 0).firstOrNull() ?: continue
            val intent =
                pm.getLaunchIntentForPackage(target.activityInfo.packageName) ?: continue
            val app = pm.resolveActivity(intent, 0) ?: continue
            val icon = app.loadIcon(pm).apply { setBounds(0, 0, dp(44), dp(44)) }
            val shortcut =
                TextView(this).apply {
                    text = app.loadLabel(pm)
                    textSize = 11f
                    setTextColor(Color.WHITE)
                    setShadowLayer(dp(2).toFloat(), 0f, 0f, Color.BLACK)
                    gravity = Gravity.CENTER_HORIZONTAL
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    compoundDrawablePadding = dp(4)
                    setCompoundDrawables(null, icon, null, null)
                    isFocusable = true
                    setOnClickListener {
                        val options = ActivityOptions.makeBasic().setLaunchDisplayId(displayId)
                        userContext.startActivity(intent, options.toBundle())
                    }
                }
            column.addView(
                shortcut,
                LinearLayout.LayoutParams(dp(64), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(14)
                },
            )
        }
        val root = FrameLayout(this).apply { fitsSystemWindows = true }
        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ),
        )
        setContentView(root)
    }

    private fun createWallpaperTouchGestureDetector() =
        GestureDetector(
            this,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onDown(event: MotionEvent): Boolean {
                    Log.d(TAG, "onDown: $event")
                    processTouch(isSingleTap = false)
                    return true
                }

                override fun onSingleTapUp(event: MotionEvent): Boolean {
                    Log.d(TAG, "onSingleTapUp: $event")
                    processTouch(isSingleTap = true)
                    return true
                }

                private fun processTouch(isSingleTap: Boolean) {
                    val intent = Intent(ACTION_WALLPAPER_TOUCH)
                    intent.putExtra(WALLPAPER_TOUCH_EXTRA_DISPLAY_ID, displayId)
                    intent.putExtra(WALLPAPER_TOUCH_EXTRA_IS_SINGLE_TAP, isSingleTap)
                    intent.setPackage(packageName)
                    sendBroadcast(intent)
                }
            },
        )

    override fun onTopResumedActivityChanged(isTopResumedActivity: Boolean) {
        Log.d(TAG, "onTopResumedActivityChanged: $isTopResumedActivity")
        // Let the activity be focusable when it is top-resumed (e.g. empty desk), otherwise input
        // events will result in an ANR because the focused app would have no focusable window.
        updateFocusableFlag(focusable = isTopResumedActivity)
    }

    private fun updateFocusableFlag(focusable: Boolean) {
        if (focusable) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
        }
    }

    /** Set the status bar icon colours depending on wallpaper hint. */
    private fun updateStatusBarIconColors(wallpaperColors: WallpaperColors?) {
        wallpaperColors?.colorHints?.let {
            getWindowInsetsController().isAppearanceLightStatusBars =
                (it and WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
        }
    }

    private fun getWindowInsetsController(): WindowInsetsControllerCompat =
        WindowCompat.getInsetsController(window, window.decorView)

    companion object {
        private const val TAG = "DesktopWallpaperActivity"
        private const val SYSTEM_UI_PACKAGE_NAME = "com.android.systemui"

        /** Action for the broadcast intent sent when the wallpaper is touched. */
        const val ACTION_WALLPAPER_TOUCH = "com.android.wm.shell.desktop.action.WALLPAPER_TOUCH"
        const val WALLPAPER_TOUCH_EXTRA_DISPLAY_ID = "display_id"
        const val WALLPAPER_TOUCH_EXTRA_IS_SINGLE_TAP = "is_single_tap"

        @JvmStatic
        val wallpaperActivityComponent =
            ComponentName(SYSTEM_UI_PACKAGE_NAME, DesktopWallpaperActivity::class.java.name)

        @JvmStatic
        fun isWallpaperTask(taskInfo: TaskInfo) =
            taskInfo.baseIntent.component?.let(::isWallpaperComponent) ?: false

        @JvmStatic
        fun isWallpaperComponent(component: ComponentName) = component == wallpaperActivityComponent
    }
}
