/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.graphics.Rect
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.systemui.res.R
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlinx.coroutines.launch

private const val TOUCH_SLOT = 2
internal val CardRadius = 30.dp
private val CardShape = RoundedCornerShape(CardRadius)
private val CardMaxWidth = 420.dp

@Composable
internal fun IslandAlertCard(
    activity: IslandActivity?,
    visible: Boolean,
    top: Dp,
    style: IslandContentStyle,
    material: Int,
    onTouch: () -> Unit,
    onHide: () -> Unit,
    onOpenShade: () -> Unit,
    onReplying: (Boolean) -> Unit,
    onTouchRect: (Int, Rect?) -> Unit,
    pillTop: Dp,
    pillX: Dp,
    pillWidth: Dp,
    onBounds: (LayoutCoordinates) -> Unit,
    onFlick: (Color) -> Unit,
) {
    var last by remember { mutableStateOf(activity) }
    if (activity != null) last = activity
    var typing by remember(last?.key) { mutableStateOf(false) }
    val offset = remember(last?.key) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val fly = remember(last?.key) { Animatable(SWIPE_START) }
    val saving = rememberPowerSaving()
    val flick by rememberUpdatedState(onFlick)
    val hide by rememberUpdatedState(onHide)
    val landing by rememberUpdatedState(Triple(pillTop, pillX, pillWidth))
    val cardTop by rememberUpdatedState(top)
    val replying = visible && typing
    LaunchedEffect(replying) { onReplying(replying) }
    LaunchedEffect(visible) {
        if (visible) {
            offset.snapTo(Offset.Zero)
            fly.snapTo(SWIPE_START)
        } else {
            typing = false
            onTouchRect(TOUCH_SLOT, null)
        }
    }
    val width = minOf(CardMaxWidth, LocalConfiguration.current.screenWidthDp.dp - 20.dp)
    val origin = TransformOrigin(0.5f, 0f)

    Box(
        Modifier.padding(top = top).onGloballyPositioned {
            if (visible) onTouchRect(TOUCH_SLOT, it.windowRect())
        }
    ) {
        AnimatedVisibility(
            visible = visible,
            enter =
                slideInVertically(spring(0.7f, 400f)) { -it } +
                    scaleIn(spring(0.7f, 400f), initialScale = 0.35f, transformOrigin = origin) +
                    fadeIn(),
            exit =
                slideOutVertically { -it / 2 } +
                    scaleOut(targetScale = 0.4f, transformOrigin = origin) +
                    fadeOut(),
        ) {
            val fade =
                transition.animateFloat(label = "cardFade") {
                    if (it == EnterExitState.Visible) 1f else 0f
                }
            val card = last ?: return@AnimatedVisibility
            val current by rememberUpdatedState(card)
            val accent by animateColorAsState(card.accent, tween(400), label = "cardAccent")
            val press = remember { MutableInteractionSource() }
            Column(
                Modifier.width(width)
                    .offset {
                        IntOffset(offset.value.x.roundToInt(), offset.value.y.roundToInt())
                    }
                    .graphicsLayer {
                        alpha = 1f - (abs(offset.value.x) / size.width).coerceIn(0f, 1f)
                    }
                    .graphicsLayer {
                        val at = fly.value
                        if (at <= SWIPE_START) return@graphicsLayer
                        val (restTop, restX, restWidth) = landing
                        val full = size.width.coerceAtLeast(1f)
                        val tall = size.height.coerceAtLeast(1f)
                        val narrow = restWidth.toPx()
                        val short = PillHeight.toPx()
                        transformOrigin = TransformOrigin(0.5f, 0f)
                        scaleX =
                            track(at, 30f, full, 42f, full * 0.87f, 58f, narrow, 64f,
                                narrow * 112f / 96f, 74f, narrow) / full
                        scaleY =
                            track(at, 30f, tall, 58f, short, 64f, short * 30f / 24f, 74f, short) /
                                tall
                        val away = 1f - track(at, 30f, 1f, 42f, 0.69f, 58f, 0f)
                        translationY = ((restTop - cardTop).toPx() - offset.value.y) * away
                        translationX = restX.toPx() * away
                        rotationZ = track(at, 30f, 0f, 42f, -6f, 58f, 0f)
                    }
                    .onGloballyPositioned { onBounds(it) }
                    .pressScale(press, 0.96f)
                    .clip(CardShape)
                    .islandSurface(material, { CardRadius }, { fade.value })
                    .background(
                        Brush.linearGradient(
                            listOf(accent.copy(alpha = 0.22f), accent.copy(alpha = 0.08f))
                        )
                    )
                    .border(1.dp, accent.copy(alpha = 0.24f), CardShape)
                    .islandStreak({ accent }) { fly.value }
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                onTouch()
                            }
                        }
                    }
                    .pointerInput(offset) {
                        val side = 80.dp.toPx()
                        val vertical = 24.dp.toPx()
                        val fling = 400.dp.toPx()
                        val away = 240.dp.toPx()
                        val velocity = VelocityTracker()
                        var total = Offset.Zero
                        fun settle(target: Offset) {
                            scope.launch { offset.animateTo(target, spring(0.8f, 500f)) }
                        }
                        detectDragGestures(
                            onDragStart = {
                                velocity.resetTracking()
                                total = Offset.Zero
                            },
                            onDragCancel = { settle(Offset.Zero) },
                            onDragEnd = {
                                val speed = velocity.calculateVelocity()
                                if (abs(total.x) > abs(total.y)) {
                                    if (abs(total.x) > side || abs(speed.x) > fling * 2) {
                                        settle(Offset(sign(total.x) * size.width, 0f))
                                        current.dismiss?.invoke() ?: onHide()
                                    } else {
                                        settle(Offset.Zero)
                                    }
                                } else if (
                                    speed.y < -fling || total.y < -vertical && speed.y < fling
                                ) {
                                    if (saving()) {
                                        settle(Offset(0f, -away))
                                        onHide()
                                    } else if (!fly.isRunning) {
                                        flick(accent)
                                        val flown = current.key
                                        scope.launch {
                                            fly.animateTo(
                                                SWIPE_END,
                                                tween(SWIPE_MILLIS, easing = LinearEasing),
                                            )
                                            if (current.key == flown) hide()
                                        }
                                    }
                                } else {
                                    settle(Offset.Zero)
                                    if (total.y > vertical) onOpenShade()
                                }
                            },
                        ) { change, amount ->
                            change.consume()
                            total += amount
                            velocity.addPosition(change.uptimeMillis, total)
                            val follow =
                                if (abs(total.x) > abs(total.y)) Offset(total.x, 0f)
                                else Offset(0f, total.y.coerceAtMost(0f))
                            scope.launch { offset.snapTo(follow) }
                        }
                    }
                    .clickable(press, indication = null) { current.open?.invoke() ?: onHide() }
                    .padding(14.dp),
            ) {
                AnimatedContent(
                    targetState = card,
                    contentKey = { it.key },
                    transitionSpec = {
                        (slideInVertically(spring(0.8f, 400f)) { it / 2 } + fadeIn()) togetherWith
                            (slideOutVertically { -it / 2 } + fadeOut()) using
                            SizeTransform(clip = false)
                    },
                    label = "cardContent",
                ) { content ->
                    Column(
                        Modifier.graphicsLayer { alpha = track(fly.value, 40f, 1f, 52f, 0f) },
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(Modifier.islandContent(style, 0)) { Message(content) }
                        val reply = content.actions.firstNotNullOfOrNull { it.reply }
                        if (typing && reply != null) {
                            ReplyField(content, reply) { typing = it }
                        } else if (content.actions.isNotEmpty()) {
                            Box(Modifier.islandContent(style, 1)) {
                                Chips(content) { typing = true }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(card: IslandActivity) {
    val accent = card.accent
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(48.dp)) {
            val art = card.art
            Box(
                Modifier.size(46.dp)
                    .clip(if (art != null) CircleShape else RoundedCornerShape(16.dp))
                    .background(accent),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    Image(
                        art.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(46.dp),
                        contentScale = ContentScale.Crop,
                    )
                } else {
                    card.icon?.let { Glyph(it, OnAccent, 24.dp) }
                }
            }
            if (art != null) {
                Box(
                    Modifier.align(Alignment.BottomEnd)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center,
                ) {
                    card.icon?.let { Glyph(it, OnAccent, 12.dp) }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(
                card.short(0L),
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                card.title.toString(),
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.subtitle.isNotEmpty()) {
                Text(
                    card.subtitle.toString(),
                    color = Subtle,
                    fontSize = 13.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Chips(card: IslandActivity, onReply: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        card.actions.forEach { action ->
            Box(
                Modifier.weight(1f)
                    .height(40.dp)
                    .pressable(action.label) {
                        if (action.reply != null) onReply() else action.run()
                    }
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (action.accent) card.accent else Button),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    action.label.toString(),
                    modifier = Modifier.padding(horizontal = 8.dp),
                    color = if (action.accent) OnAccent else Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
            cursorBrush = SolidColor(activity.accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
        )
        Box(
            Modifier.height(52.dp)
                .pressable(null) { send() }
                .clip(RoundedCornerShape(26.dp))
                .background(activity.accent)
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
