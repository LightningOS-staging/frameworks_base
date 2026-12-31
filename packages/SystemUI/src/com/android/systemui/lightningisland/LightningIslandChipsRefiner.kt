/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import com.android.systemui.statusbar.chips.ui.model.MultipleOngoingActivityChipsModel
import com.android.systemui.statusbar.chips.ui.model.OngoingActivityChipModel
import com.android.systemui.statusbar.chips.ui.viewmodel.OngoingActivityChipsRefiner
import javax.inject.Inject

class LightningIslandChipsRefiner
@Inject
constructor(
    private val context: Context,
    private val notificationSource: IslandNotificationSource,
) : OngoingActivityChipsRefiner {
    override fun transform(
        input: MultipleOngoingActivityChipsModel
    ): MultipleOngoingActivityChipsModel {
        val prefs = LightningIslandPrefs.read(context.contentResolver)
        if (!prefs.enabled) return input
        fun shownInIsland(chip: OngoingActivityChipModel.Active): Boolean {
            if (chip.key == "ScreenRecord") return IslandType.RECORDING in prefs.types
            val key = chip.key.removePrefix("callChip-")
            return key in notificationSource.shownKeys && prefs.types.containsAll(NOTIFICATION_TYPES)
        }
        return input.copy(
            active = input.active.filterNot(::shownInIsland),
            overflow = input.overflow.filterNot(::shownInIsland),
        )
    }

    private companion object {
        val NOTIFICATION_TYPES = setOf(IslandType.CALL, IslandType.NAVIGATION, IslandType.TIMER)
    }
}
