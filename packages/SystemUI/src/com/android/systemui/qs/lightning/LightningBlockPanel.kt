/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.lightning

import android.app.KeyguardManager
import android.graphics.Typeface
import android.media.AudioManager
import android.os.UserHandle
import android.provider.Settings
import android.service.quicksettings.Tile
import android.widget.TextClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import com.android.compose.animation.scene.ContentScope
import com.android.compose.animation.scene.content.state.TransitionState
import com.android.compose.theme.LocalAndroidColorScheme
import com.android.compose.ui.graphics.painter.rememberDrawablePainter
import com.android.systemui.common.shared.model.Icon as IconModel
import com.android.systemui.lifecycle.rememberViewModel
import com.android.systemui.media.remedia.shared.model.MediaSessionState
import com.android.systemui.media.remedia.ui.viewmodel.MediaCarouselVisibility
import com.android.systemui.media.remedia.ui.viewmodel.MediaNavigationViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaSecondaryActionViewModel
import com.android.systemui.media.remedia.ui.viewmodel.MediaViewModel
import com.android.systemui.qs.panels.ui.compose.TileListener
import com.android.systemui.qs.panels.ui.viewmodel.DetailsViewModel
import com.android.systemui.qs.panels.ui.viewmodel.TileViewModel
import com.android.systemui.qs.ui.viewmodel.QuickSettingsContainerViewModel
import com.android.systemui.res.R
import com.android.systemui.volume.panel.component.volume.slider.ui.viewmodel.AudioStreamSliderViewModel
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val Gap = 10.dp
private val RowHeight = 64.dp
private val Ease = CubicBezierEasing(.22f, .25f, 0f, 1f)
private val Move = tween<Dp>(250, easing = Ease)

private val Ink = Color(0xFF1D2448)
private val Faint = Color.White.copy(alpha = .2f)
private val SolidPane = Color(0xFF2A2F4D)
private val Accent = Color(0xFFFFB36B)
private val AccentEnd = Color(0xFFC2467E)
private val Backdrop = Color(0xFF12162E)

private fun radiusOf(block: GridBlock): Dp = if (block.h == 1) 34.dp else 30.dp

private fun paneColor(glass: BlockGlass): Color =
    when (glass) {
        BlockGlass.CLEAR -> Color.White.copy(alpha = .1f)
        BlockGlass.FROSTED -> Color.White.copy(alpha = .16f)
        BlockGlass.SOLID -> SolidPane
    }

@Composable
private fun PanelColors(primary: Color, surface: Color, content: @Composable () -> Unit) {
    val colors =
        MaterialTheme.colorScheme.copy(
            primary = primary,
            onPrimary = Ink,
            onSurface = Color.White,
            onSurfaceVariant = Color.White.copy(alpha = .75f),
        )
    val android =
        LocalAndroidColorScheme.current.copy(surfaceEffect1 = surface, surfaceEffect2 = surface)
    MaterialTheme(colorScheme = colors) {
        CompositionLocalProvider(LocalAndroidColorScheme provides android, content = content)
    }
}

@Composable
private fun Pill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    fill: Color = Color.White.copy(alpha = .22f),
    size: TextUnit = 12.sp,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .height(44.dp)
                .clip(CircleShape)
                .background(if (selected) Color.White else fill)
                .semantics { this.selected = selected }
                .clickable(role = Role.Button, onClick = onClick),
    ) {
        Text(text, color = if (selected) Ink else Color.White, fontSize = size, maxLines = 1)
    }
}

@Composable
private fun Header(editing: Boolean, locked: Boolean, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f).padding(start = 4.dp)) {
            AndroidView(
                factory = {
                    TextClock(it).apply {
                        format12Hour = "h:mm"
                        format24Hour = "H:mm"
                        textSize = 30f
                        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                        setTextColor(android.graphics.Color.WHITE)
                        includeFontPadding = false
                    }
                }
            )
            Text(
                stringResource(
                    if (editing) R.string.lightning_block_hint_editing
                    else R.string.lightning_block_hint
                ),
                color = Color.White.copy(alpha = .75f),
                fontSize = 11.sp,
            )
        }
        if (!locked) {
            val fill = Color.White.copy(alpha = .2f)
            Pill(
                stringResource(
                    if (editing) R.string.lightning_stacked_done else R.string.lightning_block_edit
                ),
                Modifier.width(72.dp),
                fill = fill,
                size = 13.sp,
                onClick = onToggle,
            )
        }
    }
}

@Composable
fun ContentScope.LightningBlockPanel(
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
    modifier: Modifier = Modifier,
) {
    val qs = LocalLightningQs.current
    val context = LocalContext.current
    val tiles = containerViewModel.tileGridViewModel.tileViewModels
    val bySpec = tiles.associateBy { it.spec.spec }
    val bound =
        mapOf(
            BlockId.WIFI to (bySpec["internet"] ?: bySpec["wifi"]),
            BlockId.BLUETOOTH to bySpec["bt"],
            BlockId.CAST to bySpec["cast"],
            BlockId.CONTROLS to bySpec["controls"],
        )
    val shortcuts = tiles.filter { it !in bound.values && it.spec.spec != "dark" }
    var layout by remember(qs.grid) { mutableStateOf(BlockLayout.decode(qs.grid)) }
    var preview by remember { mutableStateOf<List<GridBlock>?>(null) }
    var editing by remember { mutableStateOf(false) }
    var held by remember { mutableStateOf<BlockId?>(null) }
    val shown = listening()
    val keyguard = remember(context) { context.getSystemService(KeyguardManager::class.java)!! }
    val locked = remember(shown) { keyguard.isKeyguardLocked }
    LaunchedEffect(shown) { if (!shown) editing = false }
    TileListener(tiles, listening)
    val pop = remember { Animatable(1f) }
    LaunchedEffect(shown) {
        if (shown && qs.opening == 0) {
            pop.snapTo(0f)
            pop.animateTo(1f, tween(350, easing = Ease))
        }
    }
    val settled =
        shown && !pop.isRunning && layoutState.transitionState is TransitionState.Idle

    val scope = rememberCoroutineScope()
    val volume =
        remember(containerViewModel) {
            containerViewModel.createStreamSlider(AudioManager.STREAM_MUSIC, scope)
        }

    val available =
        layout.blocks.filter {
            when (it.id) {
                BlockId.WIFI,
                BlockId.BLUETOOTH,
                BlockId.CAST,
                BlockId.CONTROLS -> bound[it.id] != null
                BlockId.SHORTCUTS -> shortcuts.isNotEmpty()
                BlockId.BRIGHTNESS -> containerViewModel.isBrightnessSliderVisible
                BlockId.MEDIA -> qs.musicCard
                else -> true
            }
        }
    val arranged = arrangeBlocks(available)
    val placed = preview ?: arranged
    val save: (BlockLayout) -> Unit = {
        layout = it
        Settings.System.putStringForUser(
            context.contentResolver,
            KEY_GRID,
            it.encode(),
            UserHandle.USER_CURRENT,
        )
    }
    val commit: (List<GridBlock>) -> Unit = { changed ->
        preview = null
        val hidden = layout.blocks.filter { old -> changed.none { it.id == old.id } }
        save(layout.copy(blocks = arrangeBlocks(changed) + hidden))
    }

    val backdrop =
        if (detailsViewModel == null) {
            Modifier.background(Backdrop, RoundedCornerShape(36.dp)).padding(14.dp)
        } else {
            Modifier
        }
    val pane = paneColor(layout.glass)

    val pinned = detailsViewModel != null
    val window = LocalWindowInfo.current
    val density = LocalDensity.current
    val navigation = WindowInsets.navigationBars.getBottom(density)
    var top by remember { mutableFloatStateOf(0f) }
    val screen =
        if (pinned) {
            val room =
                with(density) { (window.containerSize.height - top - navigation).toDp() - 14.dp }
            Modifier.onGloballyPositioned {
                    if (top == 0f || layoutState.transitionState is TransitionState.Idle) {
                        top = it.positionInWindow().y
                    }
                }
                .height(room.coerceAtLeast(240.dp))
        } else {
            Modifier
        }
    val scroll = rememberScrollState()

    Column(
        verticalArrangement = Arrangement.spacedBy(Gap),
        modifier = modifier.fillMaxWidth().then(backdrop).then(screen),
    ) {
        Header(
            editing,
            locked,
            onToggle = { editing = !editing },
        )
        BoxWithConstraints(
            Modifier.fillMaxWidth()
                .then(if (pinned) Modifier.weight(1f).verticalScroll(scroll) else Modifier)
        ) {
            val column = (maxWidth - Gap * (BLOCK_COLUMNS - 1)) / BLOCK_COLUMNS
            val rows = placed.maxOfOrNull { it.y + it.h } ?: 0
            val step = with(LocalDensity.current) { (column + Gap).toPx() }
            val rowStep = with(LocalDensity.current) { (RowHeight + Gap).toPx() }
            val height by
                animateDpAsState((RowHeight + Gap) * rows, Move, label = "LightningGridHeight")
            Box(Modifier.fillMaxWidth().height(height)) {
                placed.forEachIndexed { index, block ->
                    key(block.id) {
                        val spec = if (held == block.id) snap<Dp>() else Move
                        val x by
                            animateDpAsState((column + Gap) * block.x, spec, label = "BlockX")
                        val y by
                            animateDpAsState((RowHeight + Gap) * block.y, spec, label = "BlockY")
                        val width by
                            animateDpAsState(
                                column * block.w + Gap * (block.w - 1),
                                spec,
                                label = "BlockWidth",
                            )
                        val tall by
                            animateDpAsState(
                                RowHeight * block.h + Gap * (block.h - 1),
                                spec,
                                label = "BlockHeight",
                            )
                        val shape = RoundedCornerShape(radiusOf(block))
                        var pressed by remember { mutableStateOf(false) }
                        val press by
                            animateFloatAsState(
                                if (pressed) .98f else 1f,
                                tween(if (pressed) 100 else 350, easing = Ease),
                                label = "BlockPress",
                            )
                        Box(
                            Modifier.zIndex(if (held == block.id) 1f else 0f)
                                .offset(x, y)
                                .size(width, tall)
                                .lightningOpening(index)
                                .graphicsLayer {
                                    val scale = (.8f + .2f * pop.value) * press
                                    scaleX = scale
                                    scaleY = scale
                                    alpha = pop.value.coerceIn(0f, 1f)
                                }
                                .frost(radiusOf(block), layout.glass.blur.dp, settled)
                                .clip(shape)
                                .background(
                                    if (block.id.type == BlockType.BAR) Color.Transparent else pane
                                )
                                .pointerInput(Unit) {
                                    awaitEachGesture {
                                        awaitFirstDown(
                                            requireUnconsumed = false,
                                            pass = PointerEventPass.Initial,
                                        )
                                        pressed = true
                                        waitForUpOrCancellation(PointerEventPass.Initial)
                                        pressed = false
                                    }
                                }
                        ) {
                            PanelColors(Color.White, Faint) {
                                BlockContent(
                                    block,
                                    bound[block.id],
                                    shortcuts,
                                    pane,
                                    volume,
                                    containerViewModel,
                                    listening,
                                    detailsViewModel,
                                )
                            }
                            Box(
                                Modifier.fillMaxSize()
                                    .border(
                                        1.dp,
                                        Brush.verticalGradient(
                                            listOf(
                                                Color.White.copy(alpha = .35f),
                                                Color.Transparent,
                                                Color.White.copy(alpha = .08f),
                                            )
                                        ),
                                        shape,
                                    )
                            )
                            if (editing) {
                                EditOverlay(
                                    block,
                                    step,
                                    rowStep,
                                    arranged,
                                    onHold = { held = it },
                                    onPreview = { preview = it },
                                    onCommit = commit,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (!locked) {
            if (editing) {
                Pill(
                    stringResource(R.string.lightning_stacked_edit_buttons),
                    Modifier.fillMaxWidth(),
                ) {
                    containerViewModel.editModeViewModel.startEditing()
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BlockGlass.entries.forEach { glass ->
                    Pill(
                        stringResource(
                            when (glass) {
                                BlockGlass.CLEAR -> R.string.lightning_block_glass_clear
                                BlockGlass.FROSTED -> R.string.lightning_block_glass_frosted
                                BlockGlass.SOLID -> R.string.lightning_block_glass_solid
                            }
                        ),
                        Modifier.weight(1f),
                        selected = glass == layout.glass,
                    ) {
                        save(layout.copy(glass = glass))
                    }
                }
                Pill(stringResource(R.string.lightning_block_reset), Modifier.weight(1f)) {
                    save(BlockLayout(glass = layout.glass))
                }
            }
        }
    }
}

@Composable
private fun Modifier.frost(radius: Dp, blur: Dp, active: Boolean): Modifier {
    val view = LocalView.current
    val drawable =
        remember(view) {
            view.viewRootImpl?.createBackgroundBlurDrawable()?.apply {
                setBlurRadius(0)
                setXfermode(null)
            }
        } ?: return this
    DisposableEffect(drawable) { onDispose { drawable.setBlurRadius(0) } }
    val strength by
        animateFloatAsState(
            if (active) 1f else 0f,
            tween(if (active) 200 else 0),
            label = "BlockFrost",
        )
    return drawBehind {
        drawable.setBlurRadius((blur.toPx() * strength).roundToInt())
        drawable.setCornerRadius(minOf(radius.toPx(), size.minDimension / 2))
        drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
        drawIntoCanvas { drawable.draw(it.nativeCanvas) }
    }
}

@Composable
private fun ContentScope.BlockContent(
    block: GridBlock,
    tile: TileViewModel?,
    shortcuts: List<TileViewModel>,
    pane: Color,
    volume: AudioStreamSliderViewModel,
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
) {
    val detail = LocalLightningDetail.current
    val radius = radiusOf(block)
    val vertical = block.h > block.w
    when (block.id) {
        BlockId.WIFI,
        BlockId.BLUETOOTH,
        BlockId.CAST,
        BlockId.CONTROLS -> if (tile != null) QsBlock(block, tile)
        BlockId.DARK -> DarkBlock(block)
        BlockId.SOUND -> SoundBlock(block)
        BlockId.SHORTCUTS ->
            Shortcuts(block, shortcuts, containerViewModel, listening, detailsViewModel)
        BlockId.BRIGHTNESS ->
            PanelColors(Color.White.copy(alpha = .75f), pane) {
                LightningBrightnessSlider(
                    containerViewModel.brightnessSliderViewModel,
                    Modifier.fillMaxSize(),
                    vertical = vertical,
                    onLongPress = detail?.let { { it.value = LightningDetail.Brightness } },
                    corner = radius,
                    caption = stringResource(R.string.lightning_block_brightness),
                )
            }
        BlockId.VOLUME ->
            PanelColors(Color.White.copy(alpha = .75f), pane) {
                LightningVolumeSlider(
                    volume,
                    Modifier.fillMaxSize(),
                    vertical = vertical,
                    onLongPress = detail?.let { { it.value = LightningDetail.Volume } },
                    corner = radius,
                    caption = stringResource(R.string.lightning_block_volume),
                )
            }
        BlockId.MEDIA ->
            BlockMedia(containerViewModel.mediaViewModelFactory, block, listening())
    }
}

@Composable
private fun QsBlock(block: GridBlock, tile: TileViewModel) {
    val state by produceState(tile.currentState, tile) { tile.state.collect { value = it } }
    val icon =
        when (block.id) {
            BlockId.WIFI -> R.drawable.ic_lightning_block_wifi
            BlockId.BLUETOOTH -> R.drawable.ic_lightning_block_bt
            BlockId.CAST -> R.drawable.ic_lightning_block_cast
            else -> R.drawable.ic_lightning_block_link
        }
    TileFace(
        block,
        icon,
        active = state.state == Tile.STATE_ACTIVE,
        enabled = state.state != Tile.STATE_UNAVAILABLE,
        onLongClick = { tile.settingsClick(null) },
    ) {
        if (state.handlesSecondaryClick) tile.toggleClick() else tile.mainClick(null)
    }
}

@Composable
private fun DarkBlock(block: GridBlock) {
    val context = LocalContext.current
    val dark = LocalConfiguration.current.isNightModeActive
    TileFace(block, R.drawable.ic_lightning_block_moon, active = dark) {
        setDarkTheme(context, !dark)
    }
}

@Composable
private fun SoundBlock(block: GridBlock) {
    val context = LocalContext.current
    var ringer by rememberRingerMode()
    val icon =
        when (ringer) {
            AudioManager.RINGER_MODE_VIBRATE -> R.drawable.ic_lightning_block_vibrate
            AudioManager.RINGER_MODE_SILENT -> R.drawable.ic_lightning_block_mute
            else -> R.drawable.ic_lightning_block_sound
        }
    TileFace(block, icon, active = ringer == AudioManager.RINGER_MODE_NORMAL) {
        ringer = nextRingerMode(context, ringer)
    }
}

@Composable
private fun TileFace(
    block: GridBlock,
    icon: Int,
    active: Boolean,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    val name = stringResource(block.id.label())
    val note =
        stringResource(
            if (active) R.string.lightning_block_on else R.string.lightning_block_off
        )
    val height = RowHeight * block.h + Gap * (block.h - 1)
    Box(
        Modifier.fillMaxSize()
            .combinedClickable(
                enabled = enabled,
                role = Role.Switch,
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .semantics {
                contentDescription = name
                stateDescription = note
            }
    ) {
        val tall = block.h > 1
        val wide = block.w > 1
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.align(if (tall || !wide) Alignment.TopCenter else Alignment.TopStart)
                    .offset(
                        x = if (!tall && wide) 12.dp else 0.dp,
                        y = if (tall) height / 2 - 36.dp else 12.dp,
                    )
                    .size(44.dp)
                    .background(if (active) Color.White else Faint, CircleShape),
        ) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = if (active) Ink else Color.White,
                modifier = Modifier.size(22.dp),
            )
        }
        if (tall) {
            Line(
                name,
                12.sp,
                Modifier.align(Alignment.TopCenter).offset(y = height / 2 + 16.dp),
            )
        } else if (wide) {
            Line(name, 13.sp, Modifier.padding(start = 66.dp, top = 16.dp, end = 10.dp))
            Line(
                note,
                11.sp,
                Modifier.padding(start = 66.dp, top = 36.dp, end = 10.dp),
                secondary = true,
            )
        }
    }
}

@Composable
private fun Line(text: String, size: TextUnit, modifier: Modifier, secondary: Boolean = false) {
    Text(
        text = text,
        color = Color.White.copy(alpha = if (secondary) .75f else 1f),
        fontSize = size,
        lineHeight = size,
        fontWeight = if (secondary) FontWeight.Normal else FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.clearAndSetSemantics {},
    )
}

@Composable
private fun ContentScope.Shortcuts(
    block: GridBlock,
    tiles: List<TileViewModel>,
    containerViewModel: QuickSettingsContainerViewModel,
    listening: () -> Boolean,
    detailsViewModel: DetailsViewModel?,
) {
    val columns =
        if (block.w * 2 > 6) 6 else maxOf(2, block.w * 2 - if (block.w > 2) 2 else 0)
    val height = RowHeight * block.h + Gap * (block.h - 1)
    val rows = ((height - 12.dp) / 56.dp).toInt().coerceAtLeast(1)
    val pages = tiles.chunked(columns * rows)
    val pager = rememberPagerState { pages.size }
    HorizontalPager(
        state = pager,
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 6.dp),
    ) { page ->
        val lines = pages.getOrNull(page).orEmpty().chunked(columns)
        Column(Modifier.fillMaxSize()) {
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    repeat(columns) { column ->
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        ) {
                            val tile = lines.getOrNull(row)?.getOrNull(column)
                            if (tile != null) {
                                key(tile.spec) {
                                    StackedTile(
                                        tile,
                                        true,
                                        containerViewModel,
                                        listening,
                                        detailsViewModel,
                                        Modifier.size(44.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BlockMedia(factory: MediaViewModel.Factory, block: GridBlock, shown: Boolean) {
    val context = LocalContext.current
    val viewModel =
        rememberViewModel("LightningBlockMedia", key = context) {
            factory.create(
                context = context,
                carouselVisibility = MediaCarouselVisibility.WhenNotEmpty,
            )
        }
    val idle = rememberIdleMediaActions()
    val card = viewModel.cards.getOrNull(viewModel.currentIndex)
    val navigation = card?.navigation
    val showing = navigation as? MediaNavigationViewModel.Showing
    val progress = showing?.progress ?: 0f
    val action = card?.playPauseAction
    val playing = action?.state == MediaSessionState.Playing
    val toggle: () -> Unit = { if (card == null) idle.second() else action?.onClick?.invoke() }
    val seek by rememberUpdatedState(showing)
    val position by rememberUpdatedState(progress)
    var dragged by remember { mutableFloatStateOf(0f) }
    val scrub =
        if (showing?.onScrubChange == null) {
            Modifier
        } else {
            Modifier.semantics {
                    contentDescription = seek?.contentDescription.orEmpty()
                    progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
                    setProgress { target ->
                        viewModel.onCardSelected(viewModel.currentIndex)
                        seek?.onScrubChange?.invoke(target.coerceIn(0f, 1f))
                        seek?.onScrubFinished?.invoke(Offset(1f, 0f), true)
                        true
                    }
                }
                .pointerInput(Unit) {
                    val finish: (Float) -> Unit = { distance ->
                        seek?.onScrubFinished?.invoke(Offset(distance, 0f), true)
                    }
                    detectHorizontalDragGestures(
                        onDragStart = {
                            dragged = 0f
                            viewModel.onCardSelected(viewModel.currentIndex)
                        },
                        onDragEnd = { finish(dragged) },
                        onDragCancel = { finish(0f) },
                    ) { change, amount ->
                        change.consume()
                        dragged += amount
                        seek?.onScrubChange?.invoke(
                            (change.position.x / size.width).coerceIn(0f, 1f)
                        )
                    }
                }
        }

    val row = block.h == 1
    val full = block.h == 3
    val small = block.w < 4
    Box(
        Modifier.fillMaxSize()
            .then(
                if (card == null) Modifier.clickable(onClick = idle.first) else Modifier
            )
    ) {
        val art = (card?.background as? IconModel.Loaded)?.drawable
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.offset(12.dp, 14.dp)
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(Accent, AccentEnd)))
                    .clickable(
                        onClickLabel = stringResource(R.string.lightning_media_idle_play),
                        onClick = toggle,
                    ),
        ) {
            if (art != null) {
                Image(
                    painter = rememberDrawablePainter(art),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    painterResource(R.drawable.ic_lightning_block_note),
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        val title = card?.title ?: stringResource(R.string.lightning_media_idle_title)
        val subtitle =
            if (card == null) stringResource(R.string.lightning_media_idle_open)
            else card.subtitle.orEmpty()
        val room = if (row && !small) Modifier.width(166.dp) else Modifier.fillMaxWidth()
        Line(
            title,
            if (small) 12.sp else 13.sp,
            room.padding(start = 66.dp, top = if (row && small) 14.dp else 18.dp, end = 10.dp),
        )
        if (!(row && small)) {
            Line(
                subtitle,
                11.sp,
                room.padding(start = 66.dp, top = 38.dp, end = 10.dp),
                secondary = true,
            )
        }
        if (!(row && small)) {
            val start = if (row) 174.dp else if (small) 12.dp else 16.dp
            val top = if (row) 24.dp else if (full) 122.dp else if (small) 54.dp else 58.dp
            val wave = if (full) 18.dp else 12.dp
            Box(
                Modifier.fillMaxWidth()
                    .padding(start = start, end = if (row) 16.dp else 32.dp - start)
                    .offset(y = top - 8.dp)
                    .height(wave + 16.dp)
                    .then(scrub)
                    .padding(vertical = 8.dp)
            ) {
                Wave(progress, shown && playing, Modifier.fillMaxSize())
            }
        }
        if (!row) {
            val glyph = if (full) 24.dp else 17.dp
            val touch = if (full) 40.dp else 32.dp
            val gap = if (small) 26.dp else if (full) 52.dp else 44.dp
            Row(
                horizontalArrangement = Arrangement.spacedBy(gap - (touch - glyph)),
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .padding(bottom = (if (full) 22.dp else 12.dp) - (touch - glyph) / 2),
            ) {
                val previous = navigation?.left as? MediaSecondaryActionViewModel.Action
                val next = navigation?.right as? MediaSecondaryActionViewModel.Action
                Control(
                    R.drawable.ic_lightning_island_prev,
                    R.string.lightning_block_previous,
                    touch,
                    glyph,
                    previous?.onClick,
                )
                Control(
                    if (playing) R.drawable.ic_lightning_island_pause
                    else R.drawable.ic_lightning_island_play,
                    R.string.lightning_media_idle_play,
                    touch,
                    glyph,
                    toggle,
                )
                Control(
                    R.drawable.ic_lightning_island_next,
                    R.string.lightning_block_next,
                    touch,
                    glyph,
                    next?.onClick,
                )
            }
        }
    }
}

@Composable
private fun Control(icon: Int, label: Int, touch: Dp, glyph: Dp, onClick: (() -> Unit)?) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier.size(touch)
                .clip(CircleShape)
                .clickable(enabled = onClick != null, role = Role.Button) { onClick?.invoke() },
    ) {
        Icon(
            painterResource(icon),
            contentDescription = stringResource(label),
            tint = Color.White,
            modifier = Modifier.size(glyph),
        )
    }
}

@Composable
private fun Wave(progress: Float, moving: Boolean, modifier: Modifier) {
    val phase =
        if (moving) {
            rememberInfiniteTransition(label = "LightningWave")
                .animateFloat(
                    initialValue = 0f,
                    targetValue = (2 * PI).toFloat(),
                    animationSpec =
                        infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Restart),
                    label = "LightningWavePhase",
                )
        } else {
            null
        }
    Canvas(modifier) {
        val base = size.height * .55f
        val crest = size.height * .25f
        val length = 40.dp.toPx()
        val shift = phase?.value ?: 0f
        val path = Path()
        path.moveTo(0f, size.height)
        var x = 0f
        while (x < size.width + 3f) {
            path.lineTo(x, base - crest * sin(x / length * (2 * PI).toFloat() + shift))
            x += 3f
        }
        path.lineTo(x, size.height)
        path.close()
        clipRect(right = size.width) { drawPath(path, Accent, alpha = .35f) }
        clipRect(right = size.width * progress.coerceIn(0f, 1f)) { drawPath(path, Accent) }
    }
}

@Composable
private fun EditOverlay(
    block: GridBlock,
    step: Float,
    rowStep: Float,
    arranged: List<GridBlock>,
    onHold: (BlockId?) -> Unit,
    onPreview: (List<GridBlock>?) -> Unit,
    onCommit: (List<GridBlock>) -> Unit,
) {
    val current by rememberUpdatedState(block)
    val all by rememberUpdatedState(arranged)
    val preview by rememberUpdatedState(onPreview)
    val commit by rememberUpdatedState(onCommit)
    val hold by rememberUpdatedState(onHold)

    fun change(from: List<GridBlock>, next: GridBlock) =
        arrangeBlocks(from.map { if (it.id == next.id) next else it }, next.id)

    fun Modifier.drag(resize: Boolean) =
        pointerInput(block.id, step, rowStep, resize) {
            var start = current
            var from = all
            var result: List<GridBlock>? = null
            var total = Offset.Zero
            detectDragGestures(
                onDragStart = {
                    start = current
                    from = all
                    result = null
                    total = Offset.Zero
                    hold(block.id)
                },
                onDragEnd = {
                    hold(null)
                    result?.let { commit(it) }
                },
                onDragCancel = {
                    hold(null)
                    preview(null)
                },
            ) { input, amount ->
                input.consume()
                total += amount
                val columns = (total.x / step).roundToInt()
                val rows = (total.y / rowStep).roundToInt()
                val next =
                    if (resize) start.resize(start.w + columns, start.h + rows)
                    else start.moveTo(start.x + columns, start.y + rows)
                result = change(from, next)
                preview(result)
            }
        }

    val name = stringResource(block.id.label())
    val actions =
        listOf(
            R.string.lightning_block_move_left to block.moveTo(block.x - 1, block.y),
            R.string.lightning_block_move_right to block.moveTo(block.x + 1, block.y),
            R.string.lightning_block_move_up to block.moveTo(block.x, block.y - 1),
            R.string.lightning_block_move_down to block.moveTo(block.x, block.y + block.h + 1),
            R.string.lightning_block_wider to block.resize(block.w + 1, block.h),
            R.string.lightning_block_narrower to block.resize(block.w - 1, block.h),
            R.string.lightning_block_taller to block.resize(block.w, block.h + 1),
            R.string.lightning_block_shorter to block.resize(block.w, block.h - 1),
        )
            .filter { it.second != block }
            .map { (label, next) ->
                CustomAccessibilityAction(stringResource(label)) {
                    commit(change(all, next))
                    true
                }
            }

    val outline = Color.White.copy(alpha = .8f)
    Box(
        Modifier.fillMaxSize()
            .drawWithContent {
                drawContent()
                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
                drawRoundRect(
                    color = outline,
                    cornerRadius =
                        CornerRadius(minOf(radiusOf(block).toPx(), size.minDimension / 2)),
                    style = Stroke(1.5.dp.toPx(), pathEffect = dash),
                )
            }
            .semantics {
                contentDescription = name
                customActions = actions
            }
            .drag(resize = false)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier =
                Modifier.align(Alignment.BottomEnd)
                    .size(30.dp)
                    .background(Color.White, CircleShape)
                    .drag(resize = true),
        ) {
            Text("\u21F2", color = Color(0xFF1D2448))
        }
    }
}

private fun BlockId.label(): Int =
    when (this) {
        BlockId.WIFI -> R.string.lightning_block_wifi
        BlockId.BLUETOOTH -> R.string.lightning_block_bluetooth
        BlockId.SHORTCUTS -> R.string.lightning_block_shortcuts
        BlockId.BRIGHTNESS -> R.string.lightning_block_brightness
        BlockId.DARK -> R.string.lightning_block_dark
        BlockId.VOLUME -> R.string.lightning_block_volume
        BlockId.SOUND -> R.string.lightning_block_sound
        BlockId.MEDIA -> R.string.lightning_stacked_media
        BlockId.CAST -> R.string.lightning_block_cast
        BlockId.CONTROLS -> R.string.lightning_block_controls
    }
