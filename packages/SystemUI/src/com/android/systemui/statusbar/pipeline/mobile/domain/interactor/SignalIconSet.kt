/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.pipeline.mobile.domain.interactor

import android.content.Context
import android.content.om.OverlayIdentifier
import android.content.om.OverlayManager
import android.database.ContentObserver
import android.os.UserHandle
import android.provider.Settings
import com.android.systemui.utils.coroutines.flow.conflatedCallbackFlow
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import org.json.JSONObject

private const val SIGNAL_ICON_CATEGORY = "android.theme.customization.signal_icon"

fun Context.signalIconSetSelected(): Flow<Boolean> =
    conflatedCallbackFlow {
            val setting = Settings.Secure.THEME_CUSTOMIZATION_OVERLAY_PACKAGES
            fun send() {
                val overlays = Settings.Secure.getString(contentResolver, setting)
                trySend(isOverlayPresent(overlays))
            }
            val observer =
                object : ContentObserver(null) {
                    override fun onChange(selfChange: Boolean) = send()
                }
            contentResolver.registerContentObserver(
                Settings.Secure.getUriFor(setting),
                false,
                observer,
            )
            send()
            awaitClose { contentResolver.unregisterContentObserver(observer) }
        }
        .distinctUntilChanged()

private fun Context.isOverlayPresent(overlays: String?): Boolean {
    val name =
        runCatching { JSONObject(overlays.orEmpty()).getString(SIGNAL_ICON_CATEGORY) }.getOrNull()
            ?: return false
    val manager = getSystemService(OverlayManager::class.java) ?: return false
    return manager.getOverlayInfo(OverlayIdentifier.fromString(name), UserHandle.SYSTEM) != null
}
