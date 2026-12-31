/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import android.os.SystemClock
import android.text.format.Formatter
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_REMAINING_MILLIS = 24 * 60 * 60 * 1000L
private const val SAMPLE_MILLIS = 5_000L
private const val SMOOTHING = 0.2f

@SysUISingleton
class IslandBatterySource
@Inject
constructor(
    private val context: Context,
    private val activityStarter: ActivityStarter,
    private val state: LightningIslandState,
    @Main private val handler: Handler,
) {
    private var lastIntent: Intent? = null
    private var smoothedWatts = 0f
    private var fullAt = 0L
    private var pluggedAt = 0L
    private val sample = Runnable { lastIntent?.let(::update) }

    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = update(intent)
        }

    fun start() {
        context
            .registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.let(::update)
    }

    private fun update(intent: Intent) {
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        lastIntent = intent
        handler.removeCallbacks(sample)
        if (status != BatteryManager.BATTERY_STATUS_CHARGING || scale <= 0) {
            smoothedWatts = 0f
            fullAt = 0L
            pluggedAt = 0L
            state.set(IslandType.CHARGING, null)
            return
        }
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
        val batteryManager = context.getSystemService(BatteryManager::class.java)
        val divider = context.resources.getInteger(R.integer.config_currentInfoDivider)
        val rawCurrent =
            batteryManager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                ?: Int.MIN_VALUE
        val milliVolts = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val watts =
            if (rawCurrent != Int.MIN_VALUE && divider > 0 && milliVolts > 0) {
                val microAmps = abs(rawCurrent.toFloat()) * (1000f / divider)
                microAmps / 1_000_000f * (milliVolts / 1000f)
            } else {
                0f
            }
        smoothedWatts =
            if (smoothedWatts > 0f) smoothedWatts + (watts - smoothedWatts) * SMOOTHING
            else watts
        val now = SystemClock.elapsedRealtime()
        if (pluggedAt == 0L) pluggedAt = now
        val estimate = batteryManager?.computeChargeTimeRemaining() ?: -1L
        fullAt =
            when {
                estimate !in 1..MAX_REMAINING_MILLIS -> 0L
                fullAt <= now -> now + estimate
                else -> fullAt + ((now + estimate - fullAt) * SMOOTHING).toLong()
            }
        val remaining = fullAt - now
        val shownWatts =
            smoothedWatts.roundToInt().takeIf {
                it <= context.resources.getInteger(R.integer.config_maxShownChargingWatts)
            } ?: 0
        handler.postDelayed(sample, SAMPLE_MILLIS)
        val details =
            listOfNotNull(
                if (remaining in 1..MAX_REMAINING_MILLIS) {
                    context.getString(
                        R.string.lightning_island_full_in,
                        Formatter.formatShortElapsedTimeRoundingUpToMinutes(context, remaining),
                    )
                } else {
                    null
                },
                if (shownWatts > 0) {
                    context.getString(R.string.lightning_island_watts, shownWatts)
                } else {
                    null
                },
            )
        state.set(
            IslandType.CHARGING,
            IslandActivity(
                type = IslandType.CHARGING,
                icon = context.getDrawable(R.drawable.ic_lightning_island_bolt),
                title = context.getString(R.string.lightning_island_charged, level),
                open = {
                    activityStarter.postStartActivityDismissingKeyguard(
                        Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                        0,
                    )
                },
                subtitle = details.joinToString(" · "),
                short = { "$level%" },
                progress = { level / 100f },
                actions = emptyList(),
                since = pluggedAt,
            ),
        )
    }
}
