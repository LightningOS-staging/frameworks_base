/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.SystemClock
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.policy.SystemBarUtils
import com.android.systemui.res.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private val Subtle = Color(0xFFC9C5D0)
private val Track = Color(0xFF2E2B33)
private val Button = Color(0xFF232027)
private val Danger = Color(0xFFE5484D)
private val OnAccent = Color(0xFF111111)

private val PillHeight = 28.dp
private val PeekRow = 36.dp
private val PillSide = 40.dp
private val SpaceMargin = 4.dp
private val BubbleGap = 6.dp
private val ExpandedWidth = 300.dp
private const val EXPANDED_TIMEOUT_MILLIS = 8_000L

@Composable
fun LightningIsland(
    state: LightningIslandState,
    prefs: LightningIslandPrefs,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onOpenShade: () -> Unit,
    onReplying: (Boolean) -> Unit,
    onTargetChange: (String?) -> Unit,
    onTouchRect: (Int, Rect?) -> Unit,
) {
    var pinned by remember { mutableStateOf<IslandType?>(null) }
    val available =
        IslandType.entries
            .filter { it in prefs.types && it !in state.hidden }
            .mapNotNull { state.activities[it] }
    val ringing = available.firstOrNull()?.urgent == true
    val first =
        if (ringing) 0 else available.indexOfFirst { it.type == pinned }.coerceAtLeast(0)
    val activities = available.drop(first) + available.take(first)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val primary = activities.firstOrNull().takeUnless { landscape }
    var shown by remember { mutableStateOf(primary) }
    if (primary != null) shown = primary
    var dismissed by remember(ringing) { mutableStateOf(false) }
    val open = expanded || (ringing && !dismissed && !landscape)
    LaunchedEffect(primary == null) { if (primary == null) onExpandedChange(false) }
    val types = available.map { it.type }.toSet()
    val seen = remember { mutableSetOf<IslandType>() }
    LaunchedEffect(types) {
        pinned?.let { pin ->
            if (pin !in types || (types - seen).any { it < pin }) pinned = null
        }
        seen.clear()
        seen.addAll(types)
    }
    val card = state.activities[IslandType.NOTIFICATION]
    LaunchedEffect(card) {
        if (card != null) {
            if (pinned != card.type) {
                pinned = card.type
                onExpandedChange(false)
            }
        } else if (pinned == IslandType.NOTIFICATION) {
            pinned = null
            onExpandedChange(false)
        }
    }
    val peek = shown?.type == IslandType.NOTIFICATION
    LaunchedEffect(expanded, peek) {
        if (expanded && peek) state.holdCard()
    }
    var replying by remember { mutableStateOf<String?>(null) }
    val typing = open && replying != null && replying == shown?.key
    LaunchedEffect(open) { if (!open) replying = null }
    LaunchedEffect(typing) { onReplying(typing) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(expanded, typing) {
        if (expanded && !typing) {
            snapshotFlow { touches }
                .collectLatest {
                    if (state.activities[IslandType.NOTIFICATION] != null) state.holdCard()
                    delay(EXPANDED_TIMEOUT_MILLIS)
                    onExpandedChange(false)
                }
        }
    }

    val anchor = rememberIslandAnchor()
    val second = activities.getOrNull(1).takeUnless { landscape }
    val hasBubble = second != null && prefs.bubbleStyle != IslandBubbleStyle.OFF
    val density = LocalDensity.current
    val screenWidth = LocalContext.current.resources.displayMetrics.widthPixels
    SideEffect {
        with(density) {
            val space = anchor.pillWidth + SpaceMargin * 2 + anchor.dx * (2 * anchor.dxSign)
            val extra = BubbleGap + PillHeight - SpaceMargin
            IslandStatusBarSpace.set(
                if (primary != null) space.roundToPx() else 0,
                if (primary != null && hasBubble) extra.roundToPx() else 0,
            )
            val packages = activities.mapNotNull { it.packageName }.distinct()
            val left = screenWidth / 2 + (anchor.dx - anchor.pillWidth / 2).roundToPx()
            val top = anchor.top.roundToPx()
            val pill =
                Rect(
                    left,
                    top,
                    left + anchor.pillWidth.roundToPx(),
                    top + PillHeight.roundToPx(),
                )
            onTargetChange(
                if (primary != null && packages.isNotEmpty()) {
                    "${pill.flattenToString()};${packages.joinToString(",")}"
                } else {
                    null
                }
            )
        }
    }
    val position = islandMotion(open, prefs).position
    val islandTop by
        animateDpAsState(if (open) 8.dp else anchor.top, position, label = "islandTop")
    val islandX by
        animateDpAsState(if (open || peek) 0.dp else anchor.dx, position, label = "islandX")

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Bubble(
            anchor = anchor,
            activity = second,
            visible = second != null && !open && !peek && prefs.bubbleStyle != IslandBubbleStyle.OFF,
            prefs = prefs,
            onClick = { pinned = second?.type },
            onTouchRect = onTouchRect,
        )
        AnimatedVisibility(
            visible = primary != null,
            modifier = Modifier.absoluteOffset(x = islandX, y = islandTop),
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
        ) {
            shown?.let {
                Island(
                    activity = it,
                    pillWidth = anchor.pillWidth,
                    prefs = prefs,
                    expanded = open,
                    onGesture = { gesture, step ->
                        val close = {
                            dismissed = true
                            onExpandedChange(false)
                        }
                        when (gesture) {
                            IslandGesture.TOGGLE -> if (open) close() else onExpandedChange(true)
                            IslandGesture.OPEN ->
                                it.open?.let { launch ->
                                    close()
                                    launch()
                                }
                            IslandGesture.SWITCH -> pinned = activities.cycle(step) ?: pinned
                            IslandGesture.HIDE ->
                                if (it.urgent) {
                                    close()
                                } else {
                                    onExpandedChange(false)
                                    state.hidden[it.type] = true
                                }
                            IslandGesture.NONE -> {}
                        }
                    },
                    onOpenShade = onOpenShade,
                    onTouch = { touches++ },
                    typing = typing,
                    onTyping = { typingNow -> replying = it.key.takeIf { _ -> typingNow } },
                    onTouchRect = onTouchRect,
                )
            }
        }
    }
}

private fun List<IslandActivity>.cycle(step: Int): IslandType? =
    if (size > 1) this[step.mod(size)].type else null

private class IslandAnchor(val dx: Dp, val top: Dp, val pillWidth: Dp) {
    val dxSign = if (dx < 0.dp) -1 else 1
}

@Composable
private fun rememberIslandAnchor(): IslandAnchor {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    return remember(configuration, density) {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val cutout =
            context.display?.cutout?.boundingRectTop?.takeIf {
                !it.isEmpty && abs(it.centerX() - screenWidth / 2) < screenWidth / 6
            }
        with(density) {
            val centerY = cutout?.centerY() ?: (SystemBarUtils.getStatusBarHeight(context) / 2)
            IslandAnchor(
                dx = ((cutout?.centerX() ?: (screenWidth / 2)) - screenWidth / 2).toDp(),
                top = (centerY.toDp() - PillHeight / 2).coerceAtLeast(0.dp),
                pillWidth = (cutout?.width() ?: 0).toDp() + PillSide * 2,
            )
        }
    }
}

@Composable
private fun Island(
    activity: IslandActivity,
    pillWidth: Dp,
    prefs: LightningIslandPrefs,
    expanded: Boolean,
    onGesture: (IslandGesture, Int) -> Unit,
    onOpenShade: () -> Unit,
    onTouch: () -> Unit,
    typing: Boolean,
    onTyping: (Boolean) -> Unit,
    onTouchRect: (Int, Rect?) -> Unit,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val expandedWidth = minOf(ExpandedWidth, screenWidth - 24.dp)
    val expandedHeight = expandedHeight(activity) * maxOf(1f, LocalDensity.current.fontScale)
    val width = remember { Animatable(pillWidth, Dp.VectorConverter) }
    val height = remember { Animatable(PillHeight, Dp.VectorConverter) }
    val radius = remember { Animatable(PillHeight / 2, Dp.VectorConverter) }
    val effect = remember { Animatable(1f) }
    var animatedExpanded by remember { mutableStateOf(expanded) }
    val peek = activity.type == IslandType.NOTIFICATION
    val restWidth = if (peek) expandedWidth else pillWidth
    val restHeight = if (peek) PillHeight + PeekRow else PillHeight
    val restRadius = if (peek) 24.dp else PillHeight / 2

    LaunchedEffect(expanded, expandedWidth, expandedHeight, pillWidth, peek) {
        val motion = islandMotion(expanded, prefs)
        if (animatedExpanded != expanded) {
            animatedExpanded = expanded
            launch {
                effect.snapTo(0f)
                effect.animateTo(1f, tween(motion.duration, easing = LinearEasing))
            }
        }
        launch {
            delay(motion.widthDelay)
            width.animateTo(if (expanded) expandedWidth else restWidth, motion.width)
        }
        launch {
            delay(motion.heightDelay)
            height.animateTo(if (expanded) expandedHeight else restHeight, motion.height)
        }
        radius.animateTo(
            if (expanded) 36.dp else restRadius,
            tween(motion.duration, easing = SoftEasing),
        )
    }

    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(activity) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    DisposableEffect(Unit) { onDispose { onTouchRect(0, null) } }

    Box(
        Modifier.islandEffect(animatedExpanded, prefs) { effect.value }
            .then(
                if (animatedExpanded && prefs.openStyle == IslandOpenStyle.GLOW_RING) {
                    Modifier.islandGlow(radius.value) { effect.value }
                } else {
                    Modifier
                }
            )
            .size(width.value.coerceAtLeast(PillHeight), height.value.coerceAtLeast(24.dp))
            .onGloballyPositioned { onTouchRect(0, it.windowRect()) }
            .clip(RoundedCornerShape(radius.value.coerceAtLeast(0.dp)))
            .background(Color.Black)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onTouch()
                    }
                }
            }
            .combinedClickable(
                onLongClick =
                    if (prefs.longPress != IslandGesture.NONE) {
                        { onGesture(prefs.longPress, 1) }
                    } else {
                        null
                    },
                onClick = {
                    onGesture(if (peek && !expanded) IslandGesture.TOGGLE else prefs.tap, 1)
                },
            )
            .islandSwipes { swipe ->
                when (swipe) {
                    IslandSwipe.DOWN -> onOpenShade()
                    IslandSwipe.UP -> onGesture(prefs.swipeUp, 1)
                    IslandSwipe.LEFT ->
                        activity.dismiss?.invoke() ?: onGesture(prefs.swipeSide, 1)
                    IslandSwipe.RIGHT ->
                        activity.dismiss?.invoke() ?: onGesture(prefs.swipeSide, -1)
                }
            }
            .semantics { contentDescription = activity.title.toString() },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true)) {
            if (expanded) {
                Expanded(
                    activity,
                    now,
                    expandedWidth,
                    expandedHeight,
                    prefs.contentStyle,
                    typing,
                    onTyping,
                )
            } else if (peek) {
                Peek(activity, restWidth)
            } else {
                Pill(activity, now, pillWidth)
            }
        }
    }
}

private enum class IslandSwipe {
    UP, DOWN, LEFT, RIGHT,
}

@Composable
private fun Modifier.islandSwipes(onSwipe: (IslandSwipe) -> Unit): Modifier {
    val swipe by rememberUpdatedState(onSwipe)
    val threshold = with(LocalDensity.current) { 12.dp.toPx() }
    return pointerInput(threshold) {
        var total = Offset.Zero
        var handled = false
        detectDragGestures(
            onDragStart = {
                total = Offset.Zero
                handled = false
            }
        ) { change, amount ->
            change.consume()
            total += amount
            if (!handled && total.getDistance() >= threshold) {
                handled = true
                swipe(
                    when {
                        abs(total.y) > abs(total.x) ->
                            if (total.y > 0) IslandSwipe.DOWN else IslandSwipe.UP
                        total.x > 0 -> IslandSwipe.RIGHT
                        else -> IslandSwipe.LEFT
                    }
                )
            }
        }
    }
}

@Composable
private fun Bubble(
    anchor: IslandAnchor,
    activity: IslandActivity?,
    visible: Boolean,
    prefs: LightningIslandPrefs,
    onClick: () -> Unit,
    onTouchRect: (Int, Rect?) -> Unit,
) {
    var shown by remember { mutableStateOf(activity) }
    if (activity != null) shown = activity
    val progress by
        animateFloatAsState(
            if (visible) 1f else 0f,
            tween(prefs.openMillis, easing = islandSpring(prefs.bounce)),
            label = "bubble",
        )
    val alpha by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "bubbleAlpha")
    LaunchedEffect(visible) { if (!visible) onTouchRect(1, null) }
    val current = shown ?: return
    if (!visible && alpha == 0f) return

    val style = prefs.bubbleStyle
    val rest = (anchor.pillWidth / 2 + BubbleGap + PillHeight / 2).value
    val from = if (style == IslandBubbleStyle.POP) rest else PillHeight.value
    val to = if (style == IslandBubbleStyle.LIQUID) rest - 10f else rest
    val startScale = if (style == IslandBubbleStyle.POP) 0f else 0.6f
    Box(
        Modifier.absoluteOffset(x = anchor.dx, y = anchor.top)
            .offset(x = lerp(from, to, progress).dp)
            .size(PillHeight)
            .graphicsLayer {
                val scale = lerp(startScale, 1f, progress).coerceAtLeast(0f)
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .onGloballyPositioned { if (visible) onTouchRect(1, it.windowRect()) }
            .clip(CircleShape)
            .background(Color.Black)
            .clickable(enabled = visible) { onClick() }
            .semantics { contentDescription = current.title.toString() },
        contentAlignment = Alignment.Center,
    ) {
        current.icon?.let { Glyph(it, current.type.color, 15.dp) }
    }
}

private fun LayoutCoordinates.windowRect(): Rect {
    val bounds = boundsInWindow()
    return Rect(
        bounds.left.roundToInt(),
        bounds.top.roundToInt(),
        bounds.right.roundToInt(),
        bounds.bottom.roundToInt(),
    )
}

private fun expandedHeight(activity: IslandActivity): Dp =
    when {
        activity.times != null -> 224.dp
        activity.progress != null -> 188.dp
        activity.actions.isNotEmpty() -> 150.dp
        activity.headline != null -> 88.dp
        else -> 76.dp
    }

@Composable
private fun Pill(activity: IslandActivity, now: Long, width: Dp) {
    val short = activity.short(now)
    Row(
        Modifier.size(width, PillHeight).padding(start = 5.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(
            Modifier.size(20.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(activity.type.color),
            contentAlignment = Alignment.Center,
        ) {
            activity.icon?.let { Glyph(it, OnAccent, 13.dp) }
        }
        Text(
            short,
            modifier = Modifier.widthIn(max = PillSide - 4.dp),
            color = activity.type.color,
            fontSize = if (short.length > 5) 10.sp else 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Peek(activity: IslandActivity, width: Dp) {
    Box(Modifier.size(width, PillHeight + PeekRow), contentAlignment = Alignment.BottomCenter) {
        Row(
            Modifier.fillMaxWidth().height(PeekRow).padding(start = 12.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                Modifier.size(22.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(activity.type.color),
                contentAlignment = Alignment.Center,
            ) {
                activity.icon?.let { Glyph(it, OnAccent, 14.dp) }
            }
            Text(
                activity.title.toString(),
                modifier = Modifier.widthIn(max = width / 2),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                activity.subtitle.toString(),
                modifier = Modifier.weight(1f),
                color = Subtle,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun Expanded(
    activity: IslandActivity,
    now: Long,
    width: Dp,
    height: Dp,
    style: IslandContentStyle,
    typing: Boolean,
    onTyping: (Boolean) -> Unit,
) {
    Column(
        Modifier.size(width, height).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Box(Modifier.islandContent(style, 0)) { Header(activity, now) }
        activity.progress?.let {
            Box(Modifier.islandContent(style, 1)) { Progress(activity, it(now), now) }
        }
        if (activity.actions.isNotEmpty()) {
            Box(Modifier.islandContent(style, 2)) {
                val reply = activity.actions.firstNotNullOfOrNull { it.reply }
                if (typing && reply != null) {
                    ReplyField(activity, reply, onTyping)
                } else {
                    Actions(activity, onTyping)
                }
            }
        }
    }
}

@Composable
private fun Header(activity: IslandActivity, now: Long) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(44.dp)
                .clip(RoundedCornerShape(if (activity.type == IslandType.CALL) 22.dp else 14.dp))
                .background(activity.type.color),
            contentAlignment = Alignment.Center,
        ) {
            val art = activity.art
            if (art != null) {
                Image(
                    art.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                activity.icon?.let { Glyph(it, OnAccent, 24.dp) }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                activity.headline?.invoke(now) ?: activity.title.toString(),
                color = Color.White,
                fontSize = if (activity.headline != null) 30.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                activity.subtitleText?.invoke(now) ?: activity.subtitle.toString(),
                color = Subtle,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (activity.live) Levels(activity.type.color)
    }
}

@Composable
private fun Levels(color: Color) {
    val transition = rememberInfiniteTransition(label = "levels")
    Row(
        Modifier.height(26.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        listOf(0, 200, 450, 100).forEach { offset ->
            val level by
                transition.animateFloat(
                    initialValue = 0.3f,
                    targetValue = 1f,
                    animationSpec =
                        infiniteRepeatable(
                            tween(450, easing = FastOutSlowInEasing),
                            RepeatMode.Reverse,
                            StartOffset(offset),
                        ),
                    label = "level",
                )
            Box(
                Modifier.size(3.5.dp, 24.dp)
                    .graphicsLayer { scaleY = level }
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Progress(activity: IslandActivity, fraction: Float, now: Long) {
    val paused = activity.type == IslandType.MUSIC && !activity.live
    Column {
        var dragged by remember { mutableStateOf<Float?>(null) }
        val seek by rememberUpdatedState(activity.seek)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val seekable =
            if (activity.seek == null) {
                Modifier
            } else {
                Modifier.height(32.dp)
                    .semantics {
                        setProgress {
                            seek?.invoke(it.coerceIn(0f, 1f))
                            true
                        }
                    }
                    .pointerInput(rtl) {
                        fun at(x: Float) =
                            (x / size.width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            var target = at(down.position.x)
                            dragged = target
                            val released =
                                horizontalDrag(down.id) {
                                    target = at(it.position.x)
                                    dragged = target
                                    it.consume()
                                }
                            if (released) seek?.invoke(target)
                            dragged = null
                        }
                    }
            }
        Box(Modifier.fillMaxWidth().then(seekable), contentAlignment = Alignment.Center) {
            LinearWavyProgressIndicator(
                progress = { dragged ?: fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = activity.type.color,
                trackColor = Track,
                amplitude = { if (paused) 0f else 1f },
            )
        }
        activity.times?.invoke(now)?.let { (start, end) ->
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(start, color = Subtle, fontSize = 11.sp)
                Text(end, color = Subtle, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun Actions(activity: IslandActivity, onTyping: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        activity.actions.forEach { action ->
            val background =
                when {
                    action.danger -> Danger
                    action.accent -> activity.type.color
                    else -> Button
                }
            val foreground = if (action.accent && !action.danger) OnAccent else Color.White
            Box(
                Modifier.weight(1f)
                    .height(52.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(background)
                    .clickable { if (action.reply != null) onTyping(true) else action.run() }
                    .semantics { contentDescription = action.label.toString() },
                contentAlignment = Alignment.Center,
            ) {
                val icon = action.icon
                if (icon != null) {
                    Glyph(icon, foreground, 26.dp)
                } else {
                    Text(
                        action.label.toString(),
                        modifier = Modifier.padding(horizontal = 8.dp),
                        color = foreground,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReplyField(activity: IslandActivity, reply: IslandReply, onTyping: (Boolean) -> Unit) {
    var text by remember(activity.key) { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focused = LocalWindowInfo.current.isWindowFocused
    val view = LocalView.current
    val close by rememberUpdatedState(onTyping)
    LaunchedEffect(focused) {
        if (focused) {
            focus.requestFocus()
            keyboard?.show()
        }
    }
    DisposableEffect(focused) {
        val dispatcher = if (focused) view.findOnBackInvokedDispatcher() else null
        val callback = OnBackInvokedCallback { close(false) }
        dispatcher?.registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback)
        onDispose { dispatcher?.unregisterOnBackInvokedCallback(callback) }
    }
    val send = {
        if (text.isNotBlank()) {
            reply.send(text)
            onTyping(false)
        }
    }
    Row(
        Modifier.fillMaxWidth().height(52.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            modifier =
                Modifier.weight(1f)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Button)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .focusRequester(focus),
            textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
            cursorBrush = SolidColor(activity.type.color),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        Box(
            Modifier.height(52.dp)
                .clip(RoundedCornerShape(26.dp))
                .background(activity.type.color)
                .clickable { send() }
                .padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                stringResource(R.string.lightning_island_send),
                color = OnAccent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun Glyph(drawable: Drawable, tint: Color, size: Dp) {
    val bitmap = remember(drawable) { drawable.toBitmap(96, 96).asImageBitmap() }
    Image(
        bitmap,
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
