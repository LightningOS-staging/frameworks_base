/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import com.android.internal.net.VpnConfig
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.SecurityController
import java.util.concurrent.Executor
import javax.inject.Inject

@SysUISingleton
class IslandVpnSource
@Inject
constructor(
    private val context: Context,
    private val security: SecurityController,
    private val activityStarter: ActivityStarter,
    @Main private val executor: Executor,
    private val state: LightningIslandState,
) {
    fun start() {
        security.addCallback(
            object : SecurityController.SecurityControllerCallback {
                override fun onStateChanged() {
                    executor.execute(::update)
                }
            }
        )
        update()
    }

    private fun update() {
        if (!security.isVpnEnabled) {
            state.set(IslandType.VPN, null)
            return
        }
        state.set(
            IslandType.VPN,
            IslandActivity(
                type = IslandType.VPN,
                icon = context.getDrawable(R.drawable.ic_qs_vpn),
                title = context.getString(R.string.lightning_island_vpn),
                subtitle = security.primaryVpnName ?: "",
                actions =
                    listOf(
                        IslandAction(
                            label = context.getString(R.string.lightning_island_disconnect),
                            danger = true,
                            run = {
                                activityStarter.postStartActivityDismissingKeyguard(
                                    VpnConfig.getIntentForStatusPanel(context)
                                )
                            },
                        )
                    ),
            ),
        )
    }
}
