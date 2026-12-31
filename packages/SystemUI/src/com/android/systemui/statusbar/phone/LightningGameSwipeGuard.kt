/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.phone

import android.app.ActivityTaskManager
import android.app.KeyguardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.SystemClock
import android.os.UserHandle
import android.provider.Settings
import android.widget.Toast
import com.android.systemui.res.R

private const val KEY_GUARD = "lightning_qs_game_guard"
private const val KEY_GAMES = "gamespace_game_list"
private const val WINDOW_MS = 2500L

class LightningGameSwipeGuard(private val context: Context) {
    private var armedUntil = 0L

    fun shouldBlock(): Boolean {
        val enabled =
            Settings.System.getIntForUser(
                context.contentResolver,
                KEY_GUARD,
                0,
                UserHandle.USER_CURRENT,
            ) != 0
        if (!enabled || !isGameInFront()) return false
        val now = SystemClock.elapsedRealtime()
        if (now < armedUntil) {
            armedUntil = 0L
            return false
        }
        armedUntil = now + WINDOW_MS
        Toast.makeText(context, R.string.lightning_game_guard_toast, Toast.LENGTH_SHORT).show()
        return true
    }

    private fun isGameInFront(): Boolean {
        if (context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) {
            return false
        }
        val task =
            runCatching { ActivityTaskManager.getService().focusedRootTaskInfo }.getOrNull()
        val packageName = task?.topActivity?.packageName ?: return false
        val userId = task.userId
        val listed =
            Settings.System.getStringForUser(context.contentResolver, KEY_GAMES, userId)
                ?.split(";")
                ?.any { it.substringBefore("=") == packageName } == true
        if (listed) return true
        return try {
            context.packageManager.getApplicationInfoAsUser(packageName, 0, userId).category ==
                ApplicationInfo.CATEGORY_GAME
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }
}
