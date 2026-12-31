/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.OverlayKey
import com.android.compose.animation.scene.SceneKey
import com.android.compose.theme.LocalAndroidColorScheme

private const val KEY_STYLE = "lightning_qs_style"
private const val KEY_SHAPE = "lightning_qs_shape"
private const val KEY_TINT = "lightning_qs_tint"
private const val KEY_LABELS = "lightning_qs_labels"
private const val KEY_OPENING = "lightning_qs_opening"
private const val KEY_TAP = "lightning_qs_tap"
private const val KEY_TOP = "lightning_qs_top"
private const val KEY_MUSIC_CARD = "lightning_qs_music_card"
private const val KEY_TILE_MODES = "lightning_qs_tile_modes"
private const val KEY_DEPTH = "lightning_qs_depth"
private const val KEY_OVERPULL = "lightning_qs_overpull"
internal const val KEY_PAGE_SWIPE = "lightning_qs_page_swipe"
private const val KEY_TILE_MIX = "lightning_qs_tile_mix"
const val KEY_BLOCKS = "lightning_qs_blocks"
const val KEY_GRID = "lightning_qs_grid"
private const val STYLE_STACKED = 11
private const val STYLE_CONTROL = 12
private const val STYLE_HORIZON = 13
private const val STYLE_BLOCKS = 14

const val LIGHTNING_TOP_DECK = 1
const val LIGHTNING_TOP_FLAT = 2

private val Keys =
    listOf(
        KEY_STYLE,
        KEY_SHAPE,
        KEY_TINT,
        KEY_LABELS,
        KEY_OPENING,
        KEY_TAP,
        KEY_TOP,
        KEY_MUSIC_CARD,
        KEY_TILE_MODES,
        KEY_TILE_MIX,
        KEY_PAGE_SWIPE,
        KEY_OVERPULL,
        KEY_DEPTH,
        KEY_BLOCKS,
        KEY_GRID,
    )

private val TintInk = Color(0xFF14161C)

private val ControlCard = Color(0x8014101C)
private val ControlActive = Color(0xFFEEEAF2)
private val ControlAccent = Color(0xFF0066FF)

private val Tints =
    listOf(Color(0xFF8AB4F8), Color(0xFF7FE0A0), Color(0xFFFFB870), Color(0xFFFF9EC4))

data class LightningQsStyle(
    val card: ColorScheme.() -> Color,
    val radius: Dp,
    val activeRadius: Dp = radius,
    val border: (ColorScheme.() -> Color)? = null,
    val borderWidth: Dp = 1.dp,
    val toned: Boolean = false,
    val glow: Boolean = false,
    val wide: Boolean = false,
    val bento: Boolean = false,
    val wideHeight: Dp? = null,
) {
    fun isLarge(index: Int): Boolean = wide || (bento && index < 2)

    fun height(index: Int): Dp? =
        when {
            bento && index < 2 -> 120.dp
            isLarge(index) -> wideHeight
            else -> null
        }
}

fun ColorScheme.lightningTones(): List<Pair<Color, Color>> =
    listOf(
        primary to onPrimary,
        secondary to onSecondary,
        tertiary to onTertiary,
        primaryContainer to onPrimaryContainer,
        tertiaryContainer to onTertiaryContainer,
    )

private val Styles =
    listOf(
        LightningQsStyle(card = { onSurface.copy(alpha = .1f) }, radius = 40.dp),
        LightningQsStyle(
            card = { surfaceContainerHigh },
            radius = 42.dp,
            activeRadius = 20.dp,
            wide = true,
            wideHeight = 84.dp,
        ),
        LightningQsStyle(
            card = { surfaceBright.copy(alpha = .4f) },
            radius = 24.dp,
            border = { onSurface.copy(alpha = .25f) },
            wide = true,
        ),
        LightningQsStyle(card = { secondaryContainer }, radius = 40.dp),
        LightningQsStyle(
            card = { surfaceContainerHigh },
            radius = 28.dp,
            toned = true,
            wide = true,
        ),
        LightningQsStyle(
            card = { Color.Transparent },
            radius = 18.dp,
            border = { outline },
            borderWidth = 1.5.dp,
        ),
        LightningQsStyle(card = { surfaceContainerHigh }, radius = 28.dp, bento = true),
        LightningQsStyle(
            card = { surfaceContainer },
            radius = 16.dp,
            border = { primary.copy(alpha = .6f) },
            glow = true,
        ),
        LightningQsStyle(card = { surfaceBright }, radius = 28.dp, wide = true),
        LightningQsStyle(card = { surfaceContainerHighest }, radius = 40.dp, wide = true),
    )

data class LightningQs(
    val style: LightningQsStyle? = null,
    val shape: Int = 0,
    val tint: Color? = null,
    val labels: Boolean = true,
    val opening: Int = 0,
    val tap: Int = 0,
    val shown: Boolean = false,
    val top: Int = 0,
    val musicCard: Boolean = true,
    val tileModes: Boolean = false,
    val tileMix: Boolean = false,
    val pageSwipe: Boolean = false,
    val overpull: Boolean = false,
    val depth: Boolean = false,
    val stacked: Boolean = false,
    val control: Boolean = false,
    val horizon: Boolean = false,
    val blocks: String? = null,
    val frost: Boolean = false,
    val grid: String? = null,
) {

    fun tileRadius(active: Boolean, default: Dp): Dp =
        when (shape) {
            1 -> 99.dp
            2 -> 22.dp
            3 -> 8.dp
            else ->
                if (horizon) 18.dp
                else if (stacked) 99.dp
                else style?.let { if (active) it.activeRadius else it.radius } ?: default
        }

    fun iconRadius(default: Dp): Dp =
        when (shape) {
            1 -> 99.dp
            2 -> 16.dp
            3 -> 6.dp
            else -> if (horizon) 18.dp else if (stacked) 99.dp else default
        }
}

val LocalLightningQs = staticCompositionLocalOf { LightningQs() }

private fun ContentResolver.lightningInt(key: String, default: Int = 0): Int =
    Settings.System.getIntForUser(this, key, default, UserHandle.USER_CURRENT)

private fun ContentResolver.readLightningQs(): LightningQs {
    val selected = lightningInt(KEY_STYLE, STYLE_BLOCKS)
    return LightningQs(
        style = Styles.getOrNull(selected - 1),
        shape = lightningInt(KEY_SHAPE),
        tint = Tints.getOrNull(lightningInt(KEY_TINT) - 1),
        labels = lightningInt(KEY_LABELS, 1) != 0,
        opening = lightningInt(KEY_OPENING),
        tap = lightningInt(KEY_TAP),
        top = lightningInt(KEY_TOP),
        musicCard = lightningInt(KEY_MUSIC_CARD, 1) != 0,
        tileModes = lightningInt(KEY_TILE_MODES) != 0,
        tileMix = lightningInt(KEY_TILE_MIX) != 0,
        pageSwipe = lightningInt(KEY_PAGE_SWIPE) != 0,
        overpull = lightningInt(KEY_OVERPULL) != 0,
        depth = lightningInt(KEY_DEPTH) != 0,
        stacked = selected in STYLE_STACKED..STYLE_BLOCKS,
        control = selected == STYLE_CONTROL,
        horizon = selected == STYLE_HORIZON,
        blocks = Settings.System.getStringForUser(this, KEY_BLOCKS, UserHandle.USER_CURRENT),
        frost = selected == STYLE_BLOCKS,
        grid = Settings.System.getStringForUser(this, KEY_GRID, UserHandle.USER_CURRENT),
    )
}

@Composable
fun rememberLightningQs(visible: Boolean): LightningQs {
    val resolver = LocalContext.current.contentResolver
    var qs by remember(resolver) { mutableStateOf(resolver.readLightningQs()) }
    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    qs = resolver.readLightningQs()
                }
            }
        Keys.forEach {
            resolver.registerContentObserver(
                Settings.System.getUriFor(it),
                false,
                observer,
                UserHandle.USER_ALL,
            )
        }
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    LaunchedEffect(visible) { qs = resolver.readLightningQs() }
    return qs.copy(shown = visible && qs.opening != 0)
}

@Composable
fun ContentScope.isOverlayShown(overlay: OverlayKey): Boolean {
    val shown by
        remember(overlay) {
            derivedStateOf {
                overlay in layoutState.transitionState.currentOverlays ||
                    layoutState.isTransitioning(to = overlay)
            }
        }
    return shown
}

@Composable
fun ContentScope.isSceneShown(scene: SceneKey): Boolean {
    val shown by
        remember(scene) {
            derivedStateOf {
                layoutState.transitionState.currentScene == scene ||
                    layoutState.isTransitioning(to = scene)
            }
        }
    return shown
}

@Composable
fun LightningQsTheme(qs: LightningQs, content: @Composable () -> Unit) {
    val style = qs.style
    val baseColors = MaterialTheme.colorScheme
    val baseAndroidColors = LocalAndroidColorScheme.current
    val (colors, androidColors) =
        remember(style, qs.control, qs.horizon, qs.tint, baseColors, baseAndroidColors) {
            var colors = baseColors
            var androidColors = baseAndroidColors
            if (style != null) {
                val card = style.card(colors)
                val raised = colors.onSurface.copy(alpha = .14f).compositeOver(card)
                colors =
                    colors.copy(
                        surfaceContainer = card,
                        surfaceContainerHigh = raised,
                        surfaceContainerHighest = raised,
                        secondaryContainer = raised,
                    )
                androidColors =
                    androidColors.copy(surfaceEffect1 = card, surfaceEffect2 = raised)
            }
            if (qs.control) {
                val raised = Color.White.copy(alpha = .14f).compositeOver(ControlCard)
                colors =
                    colors.copy(
                        primary = ControlActive,
                        onPrimary = ControlAccent,
                        onSurface = Color.White,
                        onSurfaceVariant = Color.White.copy(alpha = .55f),
                        surfaceContainer = ControlCard,
                        surfaceContainerHigh = raised,
                        surfaceContainerHighest = raised,
                        secondaryContainer = raised,
                    )
                androidColors =
                    androidColors.copy(surfaceEffect1 = ControlCard, surfaceEffect2 = raised)
            }
            if (qs.horizon) {
                val faint = Color.White.copy(alpha = .18f)
                val track = Color.White.copy(alpha = .22f)
                colors =
                    colors.copy(
                        onSurface = Color.White,
                        onSurfaceVariant = Color.White.copy(alpha = .7f),
                        surfaceContainer = faint,
                        surfaceContainerHigh = faint,
                        surfaceContainerHighest = faint,
                        secondaryContainer = faint,
                    )
                androidColors =
                    androidColors.copy(surfaceEffect1 = track, surfaceEffect2 = faint)
            }
            qs.tint?.let { colors = colors.copy(primary = it, onPrimary = TintInk) }
            colors to androidColors
        }
    val panel = remember { mutableStateOf<LayoutCoordinates?>(null) }
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(
            LocalLightningPanel provides panel,
            LocalLightningQs provides qs,
            LocalAndroidColorScheme provides androidColors,
            content = content,
        )
    }
}
