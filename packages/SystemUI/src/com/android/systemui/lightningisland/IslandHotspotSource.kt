/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import android.content.Intent
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.HotspotController
import javax.inject.Inject

@SysUISingleton
class IslandHotspotSource
@Inject
constructor(
    private val context: Context,
    private val hotspot: HotspotController,
    private val activityStarter: ActivityStarter,
    private val state: LightningIslandState,
) {
    fun start() {
        hotspot.addCallback(
            object : HotspotController.Callback {
                override fun onHotspotChanged(enabled: Boolean, numDevices: Int) =
                    update(enabled, numDevices)
            }
        )
    }

    private fun update(enabled: Boolean, devices: Int) {
        if (!enabled) {
            state.set(IslandType.HOTSPOT, null)
            return
        }
        state.set(
            IslandType.HOTSPOT,
            IslandActivity(
                type = IslandType.HOTSPOT,
                icon = context.getDrawable(R.drawable.ic_hotspot),
                title = context.getString(R.string.lightning_island_hotspot),
                subtitle = context.getString(R.string.lightning_island_devices, devices),
                short = { devices.toString() },
                actions =
                    listOf(
                        IslandAction(
                            label = context.getString(R.string.lightning_island_turn_off),
                            danger = true,
                            run = { hotspot.isHotspotEnabled = false },
                        ),
                        IslandAction(
                            label = context.getString(R.string.lightning_island_settings),
                            run = {
                                activityStarter.postStartActivityDismissingKeyguard(
                                    Intent("android.settings.TETHER_SETTINGS"),
                                    0,
                                )
                            },
                        ),
                    ),
            ),
        )
    }
}
