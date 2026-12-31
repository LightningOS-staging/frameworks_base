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
    private val progressSource: IslandProgressSource,
) : OngoingActivityChipsRefiner {
    override fun transform(
        input: MultipleOngoingActivityChipsModel
    ): MultipleOngoingActivityChipsModel {
        val prefs = LightningIslandPrefs.read(context.contentResolver)
        if (!prefs.enabled) return input
        val shown = notificationSource.shown.filterKeys { it in prefs.types }.values
        val keys = shown.map { it.key }.toSet()
        val packages = shown.map { it.packageName }.toSet()
        val progress =
            if (IslandType.PROGRESS in prefs.types) progressSource.shownKeys else emptySet()
        fun shownInIsland(chip: OngoingActivityChipModel.Active): Boolean {
            if (chip.key == "ScreenRecord") return IslandType.RECORDING in prefs.types
            return chip.key in progress ||
                chip.key.removePrefix("callChip-") in keys ||
                chip.managingPackageName in packages
        }
        return input.copy(
            active = input.active.filterNot(::shownInIsland),
            overflow = input.overflow.filterNot(::shownInIsland),
        )
    }
}
