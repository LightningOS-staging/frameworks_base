/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Handler
import android.provider.Settings
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.ZenModeController
import javax.inject.Inject

private const val SHOW_MILLIS = 10_000L

@SysUISingleton
class IslandSoundSource
@Inject
constructor(
    private val context: Context,
    private val audioManager: AudioManager,
    private val zenModes: ZenModeController,
    @Main private val handler: Handler,
    private val state: LightningIslandState,
) {
    private val hide = Runnable { state.set(IslandType.SOUND, null) }
    private var ringer = 0
    private var zen = Settings.Global.ZEN_MODE_OFF

    fun start() {
        ringer = audioManager.ringerModeInternal
        zen = zenModes.zen
        context.registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) = update()
            },
            IntentFilter(AudioManager.INTERNAL_RINGER_MODE_CHANGED_ACTION),
            null,
            handler,
        )
        zenModes.addCallback(
            object : ZenModeController.Callback {
                override fun onZenChanged(zen: Int) {
                    handler.post { update() }
                }
            }
        )
    }

    private fun update() {
        val newRinger = audioManager.ringerModeInternal
        val newZen = zenModes.zen
        if (newRinger == ringer && newZen == zen) return
        ringer = newRinger
        zen = newZen
        handler.removeCallbacks(hide)
        state.hidden.remove(IslandType.SOUND)
        state.set(IslandType.SOUND, activity())
        handler.postDelayed(hide, SHOW_MILLIS)
    }

    private fun activity(): IslandActivity {
        val quiet = zen != Settings.Global.ZEN_MODE_OFF
        val (name, icon) =
            when (ringer) {
                AudioManager.RINGER_MODE_SILENT ->
                    R.string.lightning_ringer_silent to R.drawable.ic_volume_ringer_mute
                AudioManager.RINGER_MODE_VIBRATE ->
                    R.string.lightning_ringer_vibrate to R.drawable.ic_volume_ringer_vibrate
                else -> R.string.lightning_ringer_sound to R.drawable.ic_volume_ringer
            }
        return IslandActivity(
            type = IslandType.SOUND,
            icon = context.getDrawable(if (quiet) R.drawable.ic_qs_dnd_on else icon),
            title = context.getString(name),
            subtitle = if (quiet) context.getString(R.string.lightning_island_dnd) else "",
            short = { context.getString(name) },
            actions =
                listOf(
                    mode(
                        AudioManager.RINGER_MODE_NORMAL,
                        R.string.lightning_ringer_sound,
                        R.drawable.ic_volume_ringer,
                    ),
                    mode(
                        AudioManager.RINGER_MODE_VIBRATE,
                        R.string.lightning_ringer_vibrate,
                        R.drawable.ic_volume_ringer_vibrate,
                    ),
                    mode(
                        AudioManager.RINGER_MODE_SILENT,
                        R.string.lightning_ringer_silent,
                        R.drawable.ic_volume_ringer_mute,
                    ),
                    IslandAction(
                        label = context.getString(R.string.lightning_island_dnd),
                        icon = context.getDrawable(R.drawable.ic_qs_dnd_on),
                        accent = quiet,
                        run = {
                            zenModes.setZen(
                                if (quiet) Settings.Global.ZEN_MODE_OFF
                                else Settings.Global.ZEN_MODE_IMPORTANT_INTERRUPTIONS,
                                null,
                                "LightningIsland",
                            )
                        },
                    ),
                ),
        )
    }

    private fun mode(value: Int, name: Int, icon: Int) =
        IslandAction(
            label = context.getString(name),
            icon = context.getDrawable(icon),
            accent = ringer == value,
            run = { audioManager.ringerModeInternal = value },
        )
}
