/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.res.Configuration
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.policy.SystemBarUtils
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

internal val Subtle = Color(0xFFC9C5D0)
internal val Button = Color(0xFF232027)
internal val OnAccent = Color(0xFF111111)

internal val PillHeight = 30.dp
private val PillSide = 48.dp
private val MinPillWidth = 144.dp
private val CardTop = 8.dp
private val WidePillSide = 60.dp
private val SpaceMargin = 4.dp
private val BubbleGap = 6.dp
private val ExpandedWidth = 324.dp
private val ExpandedRadius = 36.dp
private const val EXPANDED_TIMEOUT_MILLIS = 8_000L
private const val GREETING_MILLIS = 3_500L
private const val FLICK_RING_MILLIS =
    ((SWIPE_RING - SWIPE_START) / (SWIPE_END - SWIPE_START) * SWIPE_MILLIS).toInt()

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
    onScrim: (Boolean) -> Unit,
) {
    var pinned by remember { mutableStateOf<IslandType?>(null) }
    val available =
        IslandType.entries
            .filter { it != IslandType.NOTIFICATION && it in prefs.types && it !in state.hidden }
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
    val plugged =
        primary?.takeIf {
                it.type == IslandType.CHARGING && prefs.chargingStyle == IslandChargingStyle.WHISPER
            }
            ?.since
    var greeting by remember { mutableStateOf(false) }
    LaunchedEffect(plugged) {
        greeting = plugged != null && SystemClock.elapsedRealtime() - plugged < GREETING_MILLIS
        if (greeting) {
            delay(GREETING_MILLIS)
            greeting = false
        }
    }
    val open = expanded || greeting || (ringing && !dismissed && !landscape)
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
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(expanded) {
        if (expanded) {
            snapshotFlow { touches }
                .collectLatest {
                    delay(EXPANDED_TIMEOUT_MILLIS)
                    onExpandedChange(false)
                }
        }
    }

    val anchor = rememberIslandAnchor(pillSide(shown))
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
    val card =
        state.activities[IslandType.NOTIFICATION].takeIf {
            IslandType.NOTIFICATION in prefs.types && IslandType.NOTIFICATION !in state.hidden
        }
    LaunchedEffect(open) {
        state.pauseCard(open)
        onScrim(open)
    }
    val position = islandMotion(open, prefs).position
    val closing = remember { IslandCloseRun() }
    var cardBounds by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var ripple by remember { mutableStateOf<IslandRippleRequest?>(null) }
    val openTop = minOf(anchor.top, CardTop)
    val islandTop by
        animateDpAsState(if (open) openTop else anchor.top, position, label = "islandTop")
    val islandX by
        animateDpAsState(if (open) 0.dp else anchor.dx, position, label = "islandX")

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Bubble(
            anchor = anchor,
            activity = second,
            visible = second != null && !open && prefs.bubbleStyle != IslandBubbleStyle.OFF,
            prefs = prefs,
            count = activities.size - 1,
            onClick = { pinned = second?.type },
            onTouchRect = onTouchRect,
            pillShown = primary != null && !open,
        )
        AnimatedVisibility(
            visible = primary != null,
            modifier =
                Modifier.absoluteOffset {
                    val shape = closing.shape
                    if (shape == null) {
                        IntOffset(islandX.roundToPx(), islandTop.roundToPx())
                    } else {
                        IntOffset(
                            (anchor.dx * (1f - shape.lift.coerceIn(0f, 1f))).roundToPx(),
                            (anchor.top + (openTop - anchor.top) * shape.lift + shape.drop)
                                .roundToPx(),
                        )
                    }
                },
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
        ) {
            val fade =
                transition.animateFloat(label = "islandFade") {
                    if (it == EnterExitState.Visible) 1f else 0f
                }
            shown?.let {
                Island(
                    activity = it,
                    pillWidth = anchor.pillWidth,
                    prefs = prefs,
                    expanded = open,
                    onGesture = { gesture, step ->
                        val close = {
                            dismissed = true
                            greeting = false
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
                                    if (!open) ripple = IslandRippleRequest(it.accent, 200)
                                    onExpandedChange(false)
                                    state.hidden[it.type] = true
                                }
                            IslandGesture.NONE -> {}
                        }
                    },
                    onOpenShade = onOpenShade,
                    onTouch = { touches++ },
                    onTouchRect = onTouchRect,
                    opacity = { fade.value },
                    closing = closing,
                )
            }
        }
        IslandAlertCard(
            activity = card,
            visible = card != null && !open && !landscape,
            top = anchor.below,
            style = prefs.contentStyle,
            material = prefs.material,
            onTouch = state.holdCard,
            onHide = { state.hidden[IslandType.NOTIFICATION] = true },
            onOpenShade = onOpenShade,
            onReplying = onReplying,
            onTouchRect = onTouchRect,
            pillTop = anchor.top,
            pillX = anchor.dx,
            pillWidth = anchor.pillWidth,
            onBounds = { cardBounds = it },
            onFlick = { ripple = IslandRippleRequest(it, FLICK_RING_MILLIS) },
        )
        IslandGlow(
            card = card,
            visible = !open && !landscape,
            style = prefs.glowStyle,
            corner = CardRadius,
            bounds = { cardBounds },
        )
        IslandRipple(ripple, anchor.dx, anchor.top, anchor.pillWidth)
    }
}

private fun List<IslandActivity>.cycle(step: Int): IslandType? =
    if (size > 1) this[step.mod(size)].type else null

private fun pillSide(activity: IslandActivity?) =
    if (activity?.type == IslandType.SOUND) WidePillSide else PillSide

private class IslandAnchor(val dx: Dp, val top: Dp, val pillWidth: Dp, val below: Dp) {
    val dxSign = if (dx < 0.dp) -1 else 1
}

@Composable
private fun rememberIslandAnchor(side: Dp): IslandAnchor {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    return remember(configuration, density, side) {
        val screenWidth = context.resources.displayMetrics.widthPixels
        val cutout =
            context.display?.cutout?.boundingRectTop?.takeIf {
                !it.isEmpty && abs(it.centerX() - screenWidth / 2) < screenWidth / 6
            }
        with(density) {
            val statusBar = SystemBarUtils.getStatusBarHeight(context)
            val centerY = cutout?.centerY() ?: (statusBar / 2)
            IslandAnchor(
                dx = ((cutout?.centerX() ?: (screenWidth / 2)) - screenWidth / 2).toDp(),
                top = (centerY.toDp() - PillHeight / 2).coerceAtLeast(0.dp),
                pillWidth = maxOf(MinPillWidth, (cutout?.width() ?: 0).toDp() + side * 2),
                below = maxOf(statusBar, cutout?.bottom ?: 0).toDp() + 8.dp,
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
    onTouchRect: (Int, Rect?) -> Unit,
    opacity: () -> Float,
    closing: IslandCloseRun,
) {
    val screenWidth = LocalConfiguration.current.screenWidthDp.dp
    val expandedWidth = minOf(ExpandedWidth, screenWidth - 36.dp)
    val fontScale = maxOf(1f, LocalDensity.current.fontScale)
    val expandedHeight = expandedHeight(activity, prefs) * fontScale
    val width = remember { Animatable(pillWidth, Dp.VectorConverter) }
    val height = remember { Animatable(PillHeight, Dp.VectorConverter) }
    val radius = remember { Animatable(PillHeight / 2, Dp.VectorConverter) }
    val effect = remember { Animatable(1f) }
    var animatedExpanded by remember { mutableStateOf(expanded) }
    val saving = rememberPowerSaving()
    DisposableEffect(closing) { onDispose { closing.reset() } }
    LaunchedEffect(expanded, expandedWidth, expandedHeight, pillWidth) {
        val motion = islandMotion(expanded, prefs)
        closing.shape?.let {
            width.snapTo(it.width)
            height.snapTo(it.height)
            radius.snapTo(minOf(ExpandedRadius, minOf(it.width, it.height) / 2))
            closing.reset()
        }
        if (animatedExpanded != expanded) {
            animatedExpanded = expanded
            if (
                !expanded &&
                    closing.play(
                        prefs.closeStyle,
                        prefs.closeMillis,
                        width.value,
                        height.value,
                        pillWidth,
                        !saving(),
                    )
            ) {
                width.snapTo(pillWidth)
                height.snapTo(PillHeight)
                radius.snapTo(PillHeight / 2)
                closing.reset()
                return@LaunchedEffect
            }
            launch {
                effect.snapTo(0f)
                effect.animateTo(1f, tween(motion.duration, easing = LinearEasing))
            }
        }
        launch {
            delay(motion.widthDelay)
            width.animateTo(if (expanded) expandedWidth else pillWidth, motion.width)
        }
        launch {
            delay(motion.heightDelay)
            height.animateTo(if (expanded) expandedHeight else PillHeight, motion.height)
        }
        radius.animateTo(
            if (expanded) ExpandedRadius else PillHeight / 2,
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

    val tint by animateFloatAsState(if (expanded) 1f else 0f, tween(300), label = "islandTint")
    val accent by animateColorAsState(activity.accent, tween(400), label = "islandAccent")

    val lift = remember { Animatable(0f) }
    LaunchedEffect(activity.type, expanded) { lift.snapTo(0f) }
    val press = remember { MutableInteractionSource() }

    val wave = remember { Animatable(1f) }
    val plugged = activity.since.takeIf { activity.type == IslandType.CHARGING }
    LaunchedEffect(plugged) {
        val recent =
            plugged != null && SystemClock.elapsedRealtime() - plugged < WAVE_MILLIS && !saving()
        wave.snapTo(if (recent) 0f else 1f)
        if (recent) wave.animateTo(1f, tween(WAVE_MILLIS, easing = LinearEasing))
    }
    val shape = closing.shape
    val shownWidth = shape?.width ?: width.value.coerceAtLeast(PillHeight)
    val shownHeight = shape?.height ?: height.value.coerceAtLeast(24.dp)
    val shownRadius = {
        val current = closing.shape
        if (current == null) radius.value
        else minOf(ExpandedRadius, minOf(current.width, current.height) / 2)
    }

    Box(
        Modifier.graphicsLayer { translationY = lift.value }
            .pressScale(press, if (expanded) 0.97f else 0.9f)
            .islandEffect(animatedExpanded, prefs) { effect.value }
            .then(
                if (animatedExpanded && prefs.openStyle == IslandOpenStyle.GLOW_RING) {
                    Modifier.islandGlow(radius.value) { effect.value }
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                val current = closing.shape ?: return@graphicsLayer
                cameraDistance = 16f * density
                scaleX = current.scaleX
                scaleY = current.scaleY
                rotationX = current.rotationX
                rotationZ = current.rotationZ
            }
            .size(shownWidth, shownHeight)
            .then(
                if (animatedExpanded) {
                    Modifier.islandRing(
                        { shownRadius().coerceAtLeast(0.dp) },
                        accent,
                        fades = true,
                    )
                } else {
                    Modifier
                }
            )
            .onGloballyPositioned { onTouchRect(0, it.windowRect()) }
            .clip(RoundedCornerShape(shownRadius().coerceAtLeast(0.dp)))
            .islandSurface(prefs.material, shownRadius, opacity)
            .drawBehind {
                if (tint <= 0f || prefs.material != 0) return@drawBehind
                val corner = CornerRadius(shownRadius().toPx().coerceAtLeast(0f))
                drawRoundRect(CardColor, cornerRadius = corner, alpha = tint)
            }
            .islandWave(activity.progress?.invoke(now) ?: 0f, accent) { wave.value }
            .islandCloseLight(closing) { accent }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onTouch()
                    }
                }
            }
            .combinedClickable(
                interactionSource = press,
                indication = null,
                onLongClick =
                    if (prefs.longPress != IslandGesture.NONE) {
                        { onGesture(prefs.longPress, 1) }
                    } else {
                        null
                    },
                onClick = { onGesture(prefs.tap, 1) },
            )
            .islandSwipes(
                lift,
                dismisses = !expanded && !activity.urgent && prefs.swipeUp == IslandGesture.HIDE,
            ) { swipe ->
                when (swipe) {
                    IslandSwipe.DOWN -> onOpenShade()
                    IslandSwipe.UP ->
                        onGesture(if (expanded) IslandGesture.TOGGLE else prefs.swipeUp, 1)
                    IslandSwipe.LEFT -> onGesture(prefs.swipeSide, 1)
                    IslandSwipe.RIGHT -> onGesture(prefs.swipeSide, -1)
                }
            }
            .semantics { contentDescription = activity.title.toString() },
        contentAlignment = Alignment.TopCenter,
    ) {
        Box(
            Modifier.wrapContentSize(Alignment.TopCenter, unbounded = true).graphicsLayer {
                alpha = closing.shape?.content ?: 1f
            }
        ) {
            AnimatedContent(
                targetState = activity to expanded,
                contentKey = { (content, open) -> content.type to open },
                contentAlignment = Alignment.TopCenter,
                transitionSpec = {
                    if (prefs.openStyle == IslandOpenStyle.CARD) {
                        val opening = !initialState.second && targetState.second
                        return@AnimatedContent (fadeIn(
                            tween(250, delayMillis = if (opening) 150 else 0)
                        ) togetherWith fadeOut(tween(150, easing = CardExitEasing))) using
                            SizeTransform(clip = false)
                    }
                    val side =
                        when {
                            initialState.second != targetState.second -> 0
                            targetState.first.type > initialState.first.type -> 1
                            else -> -1
                        }
                    val enter =
                        slideInHorizontally(spring(0.8f, 400f)) { it / 2 * side } +
                            scaleIn(spring(0.8f, 400f), initialScale = 0.85f) +
                            fadeIn(tween(220, delayMillis = 60))
                    val exit =
                        slideOutHorizontally { -it / 2 * side } +
                            scaleOut(targetScale = 0.9f) +
                            fadeOut(tween(120))
                    (enter togetherWith exit) using SizeTransform(clip = false)
                },
                label = "islandContent",
            ) { (content, open) ->
                if (open && content.type == IslandType.CHARGING) {
                    ChargingCard(
                        content,
                        now,
                        expandedWidth,
                        expandedHeight(content, prefs) * fontScale,
                        prefs.chargingStyle,
                        prefs.contentStyle,
                    )
                } else if (open) {
                    Expanded(
                        content,
                        now,
                        expandedWidth,
                        expandedHeight(content, prefs) * fontScale,
                        if (prefs.openStyle == IslandOpenStyle.CARD) IslandContentStyle.NONE
                        else prefs.contentStyle,
                    )
                } else if (content.type == IslandType.CHARGING) {
                    ChargingPill(content, now, pillWidth, prefs.chargingStyle)
                } else {
                    Pill(content, now, pillWidth)
                }
            }
        }
    }
}

private enum class IslandSwipe {
    UP, DOWN, LEFT, RIGHT,
}

@Composable
private fun Modifier.islandSwipes(
    lift: Animatable<Float, AnimationVector1D>,
    dismisses: Boolean,
    onSwipe: (IslandSwipe) -> Unit,
): Modifier {
    val swipe by rememberUpdatedState(onSwipe)
    val flies by rememberUpdatedState(dismisses)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val threshold = with(density) { 12.dp.toPx() }
    val fling = with(density) { 400.dp.toPx() }
    val away = with(density) { 240.dp.toPx() }
    return pointerInput(threshold) {
        val velocity = VelocityTracker()
        var total = Offset.Zero
        var handled = false
        var lifting = false
        detectDragGestures(
            onDragStart = {
                velocity.resetTracking()
                total = Offset.Zero
                handled = false
                lifting = false
            },
            onDragCancel = { scope.launch { lift.animateTo(0f) } },
            onDragEnd = {
                if (lifting) {
                    val speed = velocity.calculateVelocity().y
                    val up = speed < -fling || (total.y < -threshold && speed < fling)
                    if (up) swipe(IslandSwipe.UP)
                    scope.launch {
                        lift.animateTo(if (up && flies) -away else 0f, initialVelocity = speed)
                    }
                }
            },
        ) { change, amount ->
            change.consume()
            total += amount
            velocity.addPosition(change.uptimeMillis, total)
            if (!handled && total.getDistance() >= threshold) {
                handled = true
                when {
                    abs(total.x) >= abs(total.y) ->
                        swipe(if (total.x > 0) IslandSwipe.RIGHT else IslandSwipe.LEFT)
                    total.y > 0 -> swipe(IslandSwipe.DOWN)
                    else -> lifting = true
                }
            }
            if (lifting) scope.launch { lift.snapTo(total.y.coerceAtMost(0f)) }
        }
    }
}

@Composable
private fun Bubble(
    anchor: IslandAnchor,
    activity: IslandActivity?,
    visible: Boolean,
    prefs: LightningIslandPrefs,
    count: Int,
    onClick: () -> Unit,
    onTouchRect: (Int, Rect?) -> Unit,
    pillShown: Boolean,
) {
    var shown by remember { mutableStateOf(activity) }
    if (activity != null) shown = activity
    val split = prefs.bubbleStyle == IslandBubbleStyle.SPLIT
    val progress by
        animateFloatAsState(
            if (visible) 1f else 0f,
            if (split) SplitSpec
            else tween(prefs.openMillis, easing = islandSpring(prefs.bounce)),
            label = "bubble",
        )
    val faded by animateFloatAsState(if (visible) 1f else 0f, tween(200), label = "bubbleAlpha")
    val alpha = if (!split) faded else if (visible || progress > 0.05f) 1f else 0f
    LaunchedEffect(visible) { if (!visible) onTouchRect(1, null) }
    val current = shown ?: return
    if (!visible && alpha == 0f) return
    val press = remember { MutableInteractionSource() }

    val style = prefs.bubbleStyle
    val rest = (anchor.pillWidth / 2 + BubbleGap + PillHeight / 2).value
    val from =
        when (style) {
            IslandBubbleStyle.POP -> rest
            IslandBubbleStyle.SPLIT -> anchor.pillWidth.value / 2 - PillHeight.value / 2
            else -> PillHeight.value
        }
    val to = if (style == IslandBubbleStyle.LIQUID) rest - 10f else rest
    val startScale =
        when (style) {
            IslandBubbleStyle.POP -> 0f
            IslandBubbleStyle.SPLIT -> 1f
            else -> 0.6f
        }
    if (split && pillShown && prefs.material == 0) {
        Box(
            Modifier.absoluteOffset(x = anchor.dx, y = anchor.top).size(PillHeight).drawBehind {
                val offset = lerp(from, to, progress).dp
                val sign = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                scale(sign, 1f) {
                    islandNeck(
                        (offset - anchor.pillWidth / 2 - PillHeight / 2).toPx(),
                        (anchor.pillWidth / 2).toPx(),
                        (offset + PillHeight / 2).toPx(),
                    )
                }
            }
        )
    }
    Box(
        Modifier.absoluteOffset(x = anchor.dx, y = anchor.top)
            .offset(x = lerp(from, to, progress).dp)
            .size(PillHeight)
            .pressScale(press, 0.82f)
            .graphicsLayer {
                val scale = lerp(startScale, 1f, progress).coerceAtLeast(0f)
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .onGloballyPositioned { if (visible) onTouchRect(1, it.windowRect()) }
            .clip(CircleShape)
            .islandSurface(prefs.material, { PillHeight / 2 }, { alpha })
            .clickable(press, indication = null, enabled = visible) { onClick() }
            .semantics { contentDescription = current.title.toString() },
        contentAlignment = Alignment.Center,
    ) {
        Text("+${count.coerceAtLeast(1)}", color = Color.White, fontSize = 11.sp)
    }
}

internal fun LayoutCoordinates.windowRect(): Rect {
    val bounds = boundsInWindow()
    return Rect(
        bounds.left.roundToInt(),
        bounds.top.roundToInt(),
        bounds.right.roundToInt(),
        bounds.bottom.roundToInt(),
    )
}

private fun expandedHeight(activity: IslandActivity, prefs: LightningIslandPrefs): Dp {
    if (activity.type == IslandType.CHARGING) return chargingCardHeight(prefs.chargingStyle)
    var height = 84.dp
    if (activity.progress != null) height += 30.dp
    height += 20.dp * activity.others.size
    if (activity.actions.isNotEmpty()) {
        height += if (activity.progress != null) 34.dp else 48.dp
    }
    return height
}

@Composable
private fun Pill(activity: IslandActivity, now: Long, width: Dp) {
    val short = activity.short(now)
    Row(
        Modifier.size(width, PillHeight).padding(start = 4.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (activity.type == IslandType.PROGRESS) {
            ProgressRing(activity, now)
        } else if (activity.art != null) {
            Box(Modifier.size(24.dp).clip(CircleShape)) { Artwork(activity, 24.dp) }
        } else {
            Box(
                Modifier.size(24.dp).clip(CircleShape).background(activity.accent),
                contentAlignment = Alignment.Center,
            ) {
                activity.icon?.let { Glyph(it, Color.White, 14.dp) }
            }
        }
        if (activity.type == IslandType.MUSIC) {
            IslandWave(activity.accent, activity.live, Modifier.size(40.dp, 14.dp))
        } else {
            Text(
                short,
                modifier = Modifier.widthIn(max = pillSide(activity)),
                color = Color.White,
                fontSize = if (short.length > 5) 10.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ProgressRing(activity: IslandActivity, now: Long) {
    val spin by loop(1_400)
    val fraction = if (activity.indeterminate) 0.3f else activity.progress?.invoke(now) ?: 0f
    Box(Modifier.graphicsLayer { rotationZ = if (activity.indeterminate) spin * 360f else 0f }) {
        ChargeRing(fraction, activity.accent, 24.dp, 2.5.dp, warnLow = false) {
            activity.icon?.let { Glyph(it, activity.accent, 10.dp) }
        }
    }
}

@Composable
private fun Others(activity: IslandActivity) {
    Column {
        activity.others.forEach { (title, fraction) ->
            Row(
                Modifier.fillMaxWidth().height(20.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    title.toString(),
                    modifier = Modifier.weight(1f),
                    color = Subtle,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    fraction?.let { "${(it * 100).roundToInt()}%" } ?: "…",
                    color = activity.accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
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
) {
    Column(Modifier.size(width, height).padding(start = 16.dp, top = 18.dp, end = 16.dp)) {
        Box(Modifier.islandContent(style, 0)) { Header(activity, now) }
        activity.progress?.let {
            Box(Modifier.islandContent(style, 1)) { Progress(activity, it(now)) }
        }
        if (activity.others.isNotEmpty()) Others(activity)
        if (activity.actions.isNotEmpty()) {
            Spacer(Modifier.height(if (activity.progress != null) 0.dp else 14.dp))
            Box(Modifier.islandContent(style, 2)) { Actions(activity) }
        }
    }
}

@Composable
private fun Header(activity: IslandActivity, now: Long) {
    Row(Modifier.height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(CircleShape).background(activity.accent),
            contentAlignment = Alignment.Center,
        ) {
            val art = activity.art
            if (art != null) {
                Artwork(activity, 48.dp)
            } else {
                activity.icon?.let { Glyph(it, Color.White, 24.dp) }
            }
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(
                activity.title.toString(),
                modifier = Modifier.basicMarquee(),
                color = Color.White,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                activity.subtitleText?.invoke(now) ?: activity.subtitle.toString(),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val value =
            activity.headline?.invoke(now)
                ?: activity.times?.invoke(now)?.first
                ?: activity.short(now)
        Text(
            value,
            modifier = Modifier.padding(end = 2.dp),
            color = Color.White,
            fontSize = 24.sp,
            fontWeight = FontWeight.Light,
            maxLines = 1,
        )
    }
}

@Composable
private fun Progress(activity: IslandActivity, fraction: Float) {
    var dragged by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(activity.seek)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seekable =
        if (activity.seek == null) {
            Modifier
        } else {
            Modifier.semantics {
                    setProgress {
                        seek?.invoke(it.coerceIn(0f, 1f))
                        true
                    }
                }
                .pointerInput(rtl) {
                    fun at(x: Float) =
                        (x / size.width).coerceIn(0f, 1f).let { if (rtl) 1f - it else it }
                    awaitEachGesture {
                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                        down.consume()
                        var horizontal = false
                        try {
                            while (true) {
                                val change =
                                    awaitPointerEvent(PointerEventPass.Initial)
                                        .changes
                                        .firstOrNull { it.id == down.id } ?: break
                                val moved = change.position - down.position
                                if (!horizontal) {
                                    val x = abs(moved.x)
                                    val y = abs(moved.y)
                                    if (y > viewConfiguration.touchSlop && y > x) break
                                    horizontal = x > viewConfiguration.touchSlop
                                }
                                if (!change.pressed) {
                                    change.consume()
                                    seek?.invoke(at(change.position.x))
                                    break
                                }
                                if (horizontal) {
                                    change.consume()
                                    dragged = at(change.position.x)
                                }
                            }
                        } finally {
                            dragged = null
                        }
                    }
                }
        }
    val music = activity.type == IslandType.MUSIC
    val shown =
        if (activity.indeterminate) 0.3f else (dragged ?: fraction).coerceIn(0f, 1f)
    Box(Modifier.fillMaxWidth().height(30.dp).then(seekable)) {
        if (music) {
            IslandWave(
                activity.accent,
                activity.live,
                Modifier.padding(top = 8.dp).fillMaxWidth(shown).height(17.dp),
            )
        }
        Box(
            Modifier.padding(top = if (music) 22.dp else 12.dp)
                .fillMaxWidth()
                .height(if (music) 3.dp else 5.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(CardTrack)
        ) {
            if (!music) {
                Box(Modifier.fillMaxWidth(shown).fillMaxHeight().background(activity.accent))
            }
        }
    }
}

@Composable
internal fun Modifier.pressScale(interaction: InteractionSource, pressedScale: Float): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by
        animateFloatAsState(if (pressed) pressedScale else 1f, spring(0.4f, 600f), label = "press")
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
internal fun Modifier.pressable(label: CharSequence?, onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return pressScale(interaction, 0.88f)
        .clickable(interaction, indication = null, onClick = onClick)
        .then(
            if (label == null) Modifier
            else Modifier.semantics { contentDescription = label.toString() }
        )
}

@Composable
private fun Actions(activity: IslandActivity) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        activity.actions.forEach { action ->
            val background =
                when {
                    action.danger -> CardDanger
                    action.accent && activity.urgent -> activity.accent
                    else -> CardButton
                }
            Box(
                Modifier.weight(1f)
                    .height(38.dp)
                    .pressable(action.label, action.run)
                    .clip(RoundedCornerShape(19.dp))
                    .background(background)
                    .padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    action.label.toString(),
                    color = Color.White,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun Glyph(drawable: Drawable, tint: Color, size: Dp) {
    val bitmap = remember(drawable) { drawable.toBitmap(96, 96).asImageBitmap() }
    Image(
        bitmap,
        contentDescription = null,
        modifier = Modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}
