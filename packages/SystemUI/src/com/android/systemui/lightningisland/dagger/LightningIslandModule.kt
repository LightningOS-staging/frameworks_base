/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland.dagger

import com.android.systemui.CoreStartable
import com.android.systemui.lightningisland.LightningIslandChipsRefiner
import com.android.systemui.lightningisland.LightningIslandController
import com.android.systemui.statusbar.chips.ui.viewmodel.OngoingActivityChipsRefiner
import dagger.Binds
import dagger.Module
import dagger.multibindings.ClassKey
import dagger.multibindings.IntoMap
import dagger.multibindings.IntoSet

@Module
abstract class LightningIslandModule {

    @Binds
    @IntoMap
    @ClassKey(LightningIslandController::class)
    abstract fun bindLightningIslandController(impl: LightningIslandController): CoreStartable

    @Binds
    @IntoSet
    abstract fun bindLightningIslandChipsRefiner(
        impl: LightningIslandChipsRefiner
    ): OngoingActivityChipsRefiner
}
