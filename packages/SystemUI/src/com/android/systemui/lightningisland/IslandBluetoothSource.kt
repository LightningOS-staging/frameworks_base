/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.provider.Settings
import com.android.settingslib.bluetooth.CachedBluetoothDevice
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.BluetoothController
import javax.inject.Inject

private const val SHOW_MILLIS = 10_000L

@SysUISingleton
class IslandBluetoothSource
@Inject
constructor(
    private val context: Context,
    private val bluetooth: BluetoothController,
    private val activityStarter: ActivityStarter,
    @Main private val handler: Handler,
    private val state: LightningIslandState,
) {
    private var connected = emptySet<String>()
    private var shown: String? = null
    private val hide = Runnable { show(null) }

    fun start() {
        connected = bluetooth.connectedDevices.map { it.address }.toSet()
        bluetooth.addCallback(
            object : BluetoothController.Callback {
                override fun onBluetoothStateChange(enabled: Boolean) = update()

                override fun onBluetoothDevicesChanged() = update()
            }
        )
    }

    private fun update() {
        val devices = bluetooth.connectedDevices
        val added = devices.lastOrNull { it.address !in connected }
        connected = devices.map { it.address }.toSet()
        if (added != null) show(added) else if (shown !in connected) show(null)
    }

    private fun show(device: CachedBluetoothDevice?) {
        handler.removeCallbacks(hide)
        shown = device?.address
        state.hidden.remove(IslandType.BLUETOOTH)
        state.set(IslandType.BLUETOOTH, device?.let(::activity))
        if (device != null) handler.postDelayed(hide, SHOW_MILLIS)
    }

    private fun activity(device: CachedBluetoothDevice): IslandActivity {
        val level = device.batteryLevel
        return IslandActivity(
            type = IslandType.BLUETOOTH,
            icon = context.getDrawable(R.drawable.ic_bluetooth_connected),
            title = device.name,
            subtitle = context.getString(R.string.lightning_island_connected),
            short = { if (level >= 0) "$level%" else "" },
            actions =
                listOf(
                    IslandAction(
                        label = context.getString(R.string.lightning_island_disconnect),
                        danger = true,
                        run = { device.disconnect() },
                    ),
                    settings(Settings.ACTION_BLUETOOTH_SETTINGS),
                ),
        )
    }

    private fun settings(action: String) =
        IslandAction(
            label = context.getString(R.string.lightning_island_settings),
            run = { activityStarter.postStartActivityDismissingKeyguard(Intent(action), 0) },
        )
}
