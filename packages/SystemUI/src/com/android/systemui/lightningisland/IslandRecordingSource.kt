/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import android.media.projection.StopReason
import android.os.SystemClock
import android.text.format.DateUtils
import com.android.systemui.Flags
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.res.R
import com.android.systemui.screenrecord.ScreenRecordUxController
import com.android.systemui.screenrecord.domain.interactor.ScreenRecordingServiceInteractor
import java.util.concurrent.Executor
import javax.inject.Inject

@SysUISingleton
class IslandRecordingSource
@Inject
constructor(
    private val context: Context,
    private val screenRecord: ScreenRecordUxController,
    private val recordingService: ScreenRecordingServiceInteractor,
    @Main private val executor: Executor,
    private val state: LightningIslandState,
) {
    fun start() {
        if (Flags.screenReactions()) return
        screenRecord.addCallback(
            object : ScreenRecordUxController.StateChangeCallback {
                override fun onRecordingStart() = executor.execute { update(true) }

                override fun onRecordingEnd() = executor.execute { update(false) }
            }
        )
        update(screenRecord.isRecording)
    }

    private fun update(recording: Boolean) {
        if (!recording) {
            state.set(IslandType.RECORDING, null)
            return
        }
        val started = SystemClock.elapsedRealtime()
        fun elapsed(now: Long) =
            DateUtils.formatElapsedTime((now - started).coerceAtLeast(0L) / 1000)
        state.set(
            IslandType.RECORDING,
            IslandActivity(
                type = IslandType.RECORDING,
                icon = context.getDrawable(R.drawable.ic_screenrecord),
                title = context.getString(R.string.lightning_island_recording),
                subtitle = "",
                live = true,
                subtitleText = ::elapsed,
                short = ::elapsed,
                actions =
                    listOf(
                        IslandAction(
                            label = context.getString(R.string.lightning_island_stop),
                            icon = context.getDrawable(R.drawable.ic_stop),
                            danger = true,
                            run = {
                                if (recordingService.status.value.isRecording) {
                                    recordingService.stopRecording(StopReason.STOP_QS_TILE)
                                } else {
                                    screenRecord.stopRecording(StopReason.STOP_QS_TILE)
                                }
                            },
                        )
                    ),
            ),
        )
    }
}
