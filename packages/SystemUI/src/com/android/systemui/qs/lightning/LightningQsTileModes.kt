/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.service.notification.ZenModeConfig
import android.view.Display
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.android.systemui.lightning.material.lightningMaterial
import com.android.systemui.lightning.material.lightningMaterialRim
import com.android.systemui.lightning.material.rememberLightningMaterial
import com.android.systemui.res.R
import java.time.Duration
import java.time.LocalDateTime
import kotlin.math.roundToInt

private const val TILE_REFRESH_RATE = "refresh_rate"
private const val TILE_TORCH = "flashlight"
private val DndTiles = setOf("dnd", "modes_dnd")
private const val ZEN_REASON = "LightningQs"
private const val MORNING_HOUR = 7

val LightningModeTiles = DndTiles + TILE_REFRESH_RATE + TILE_TORCH

val LightningNetworkTiles = setOf("internet", "wifi", "cell", "bt")

private class ModeOption(val label: String, val apply: () -> Unit)

@Composable
fun LightningTileModes(spec: String, onDone: () -> Unit) {
    when (spec) {
        TILE_REFRESH_RATE -> RefreshRateModes(onDone)
        TILE_TORCH -> TorchModes(onDone)
        else -> DndModes(onDone)
    }
}

@Composable
private fun RefreshRateModes(onDone: () -> Unit) {
    val context = LocalContext.current
    val auto = stringResource(R.string.auto_mode_label)
    val rates =
        remember {
            context
                .getSystemService(DisplayManager::class.java)
                ?.getDisplay(Display.DEFAULT_DISPLAY)
                ?.supportedModes
                ?.map { it.refreshRate }
                ?.distinctBy { it.roundToInt() }
                ?.sorted()
                .orEmpty()
        }
    val resolver = context.contentResolver
    val set: (Float, Float) -> Unit = { min, peak ->
        Settings.System.putFloatForUser(
            resolver,
            Settings.System.MIN_REFRESH_RATE,
            min,
            UserHandle.USER_CURRENT,
        )
        Settings.System.putFloatForUser(
            resolver,
            Settings.System.PEAK_REFRESH_RATE,
            peak,
            UserHandle.USER_CURRENT,
        )
    }
    val options =
        listOf(ModeOption(auto) { set(rates.first(), rates.last()) }) +
            rates.map { ModeOption("${it.roundToInt()} Hz") { set(it, it) } }
    val initial =
        remember {
            fun read(key: String) =
                Settings.System.getFloatForUser(resolver, key, 0f, UserHandle.USER_CURRENT)
            val min = read(Settings.System.MIN_REFRESH_RATE)
            if (min != read(Settings.System.PEAK_REFRESH_RATE)) 0
            else rates.indexOfFirst { it.roundToInt() == min.roundToInt() } + 1
        }
    var selected by remember { mutableIntStateOf(initial) }
    ModeCard(
        R.drawable.ic_refresh_rate,
        stringResource(R.string.refresh_rate_tile_label),
        if (rates.isEmpty()) emptyList() else options,
        selected,
        { selected = it },
        onDone,
    )
}

@Composable
private fun TorchModes(onDone: () -> Unit) {
    val context = LocalContext.current
    val camera = remember { context.getSystemService(CameraManager::class.java)!! }
    val torch = remember { findTorch(camera) }
    var selected by remember { mutableIntStateOf(-1) }
    val max = torch?.second ?: 1
    val levels = if (max > 1) listOf(1, (max + 1) / 2, max) else listOf(1)

    DisposableEffect(torch) {
        val callback =
            object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                    if (cameraId != torch?.first) return
                    selected =
                        when {
                            !enabled -> 0
                            max > 1 -> {
                                val level = camera.getTorchStrengthLevel(cameraId)
                                levels.indexOf(level) + 1
                            }
                            else -> 1
                        }
                }
            }
        camera.registerTorchCallback(callback, Handler(Looper.getMainLooper()))
        onDispose { camera.unregisterTorchCallback(callback) }
    }

    val names =
        if (max > 1) {
            listOf(
                stringResource(R.string.lightning_torch_low),
                stringResource(R.string.lightning_torch_medium),
                stringResource(R.string.lightning_torch_high),
            )
        } else {
            listOf(stringResource(R.string.lightning_mode_on))
        }
    val options =
        torch?.let { (id, _) ->
            listOf(
                ModeOption(stringResource(R.string.lightning_mode_off)) {
                    runCatching { camera.setTorchMode(id, false) }
                }
            ) +
                levels.mapIndexed { index, level ->
                    ModeOption(names[index]) {
                        runCatching {
                            if (max > 1) camera.turnOnTorchWithStrengthLevel(id, level)
                            else camera.setTorchMode(id, true)
                        }
                    }
                }
        }
    ModeCard(
        R.drawable.qs_flashlight_icon_on,
        stringResource(R.string.quick_settings_flashlight_label),
        options.orEmpty(),
        selected,
        { selected = it },
        onDone,
    )
}

private fun findTorch(camera: CameraManager): Pair<String, Int>? =
    runCatching {
            camera.cameraIdList.firstNotNullOfOrNull { id ->
                val info = camera.getCameraCharacteristics(id)
                val back =
                    info.get(CameraCharacteristics.LENS_FACING) ==
                        CameraCharacteristics.LENS_FACING_BACK
                if (info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true && back) {
                    id to
                        (info.get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1)
                } else {
                    null
                }
            }
        }
        .getOrNull()

@Composable
private fun DndModes(onDone: () -> Unit) {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(NotificationManager::class.java)!! }
    var selected by remember {
        mutableIntStateOf(if (manager.zenMode == Settings.Global.ZEN_MODE_OFF) 0 else -1)
    }
    val options =
        listOf(
            ModeOption(stringResource(R.string.lightning_mode_off)) {
                manager.setZenMode(Settings.Global.ZEN_MODE_OFF, null, ZEN_REASON)
            },
            ModeOption(stringResource(R.string.lightning_dnd_hour)) { silence(context, 60) },
            ModeOption(stringResource(R.string.lightning_dnd_morning)) {
                silence(context, minutesUntilMorning())
            },
            ModeOption(stringResource(R.string.lightning_dnd_forever)) { silence(context, 0) },
        )
    ModeCard(
        R.drawable.qs_dnd_icon_on,
        stringResource(R.string.quick_settings_dnd_label),
        options,
        selected,
        { selected = it },
        onDone,
    )
}

private fun minutesUntilMorning(): Int {
    val now = LocalDateTime.now()
    var end = now.toLocalDate().atTime(MORNING_HOUR, 0)
    if (!end.isAfter(now)) end = end.plusDays(1)
    return Duration.between(now, end).toMinutes().toInt().coerceAtLeast(1)
}

private fun silence(context: Context, minutes: Int) {
    val condition =
        if (minutes > 0) {
            ZenModeConfig.toTimeCondition(context, minutes, ActivityManager.getCurrentUser()).id
        } else {
            null
        }
    context
        .getSystemService(NotificationManager::class.java)
        ?.setZenMode(Settings.Global.ZEN_MODE_IMPORTANT_INTERRUPTIONS, condition, ZEN_REASON)
}

@Composable
private fun ModeCard(
    icon: Int,
    title: String,
    options: List<ModeOption>,
    selected: Int,
    onSelected: (Int) -> Unit,
    onDone: () -> Unit,
) {
    val material = rememberLightningMaterial()
    val colors = MaterialTheme.colorScheme
    val card = RoundedCornerShape(24.dp)
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier =
            Modifier.fillMaxWidth()
                .clip(card)
                .background(colors.surfaceBright.lightningMaterial(material))
                .lightningMaterialRim(material, card)
                .pointerInput(Unit) { detectTapGestures() }
                .padding(18.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painter = lightningIconPainter(icon),
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(26.dp),
            )
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
        }
        options.forEachIndexed { index, option ->
            val active = index == selected
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier =
                    Modifier.fillMaxWidth()
                        .height(48.dp)
                        .clip(RoundedCornerShape(if (active) 16.dp else 24.dp))
                        .background(
                            if (active) colors.primary else colors.onSurface.copy(alpha = .08f)
                        )
                        .semantics { this.selected = active }
                        .clickable(role = Role.RadioButton) {
                            option.apply()
                            onSelected(index)
                        }
                        .padding(horizontal = 16.dp),
            ) {
                Text(
                    option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) colors.onPrimary else colors.onSurface,
                )
            }
        }
        Button(onClick = onDone, modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.quick_settings_done))
        }
    }
}
