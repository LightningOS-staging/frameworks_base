/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.os.SystemClock
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.android.systemui.res.R
import kotlinx.coroutines.delay

private val CardHeight = 62.dp
private val Fan = 72.dp
private val Peek = 9.dp
private val Inset = 10.dp
private val Footer = 64.dp
private val NowPlayingSpace = 74.dp
private const val SHOWN = 3

@Composable
fun IslandLockBar(
    state: LightningIslandState,
    prefs: LightningIslandPrefs,
    skipMusic: Boolean,
) {
    val available =
        IslandType.entries
            .filter { it != IslandType.NOTIFICATION && it in prefs.types && it !in state.hidden }
            .filterNot { skipMusic && it == IslandType.MUSIC }
            .mapNotNull { state.activities[it] }
    var first by remember { mutableIntStateOf(0) }
    var fan by remember { mutableStateOf(false) }
    if (available.isEmpty()) return
    val start = first.mod(available.size)
    val cards = available.drop(start) + available.take(start)
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = SystemClock.elapsedRealtime()
            delay(1000)
        }
    }
    val open = fan && cards.size > 1
    val stack by
        animateDpAsState(
            CardHeight +
                if (open) Fan * (cards.size - 1) else Peek * (minOf(cards.size, SHOWN) - 1),
            tween(350),
            label = "lockStack",
        )
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 36.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.fillMaxWidth().height(stack)) {
            cards.forEachIndexed { index, activity ->
                if (!open && index >= SHOWN) return@forEachIndexed
                key(activity.type) {
                    val lift by
                        animateDpAsState(
                            if (open) Fan * (cards.size - 1 - index) else Peek * index,
                            tween(350),
                            label = "lockLift",
                        )
                    val inset by
                        animateDpAsState(
                            if (open) 0.dp else Inset * index,
                            tween(350),
                            label = "lockInset",
                        )
                    LockCard(
                        activity,
                        now,
                        front = index == 0,
                        text = open || index == 0,
                        onClick = { fan = !fan },
                        modifier =
                            Modifier.zIndex((SHOWN * 4 - index).toFloat())
                                .offset(y = lift)
                                .padding(horizontal = inset)
                                .fillMaxWidth()
                                .height(CardHeight),
                    )
                }
            }
        }
        val peek = if (open) 0.dp else Peek * (minOf(cards.size, SHOWN) - 1)
        Box(Modifier.height(Footer - peek), contentAlignment = Alignment.TopCenter) {
            if (cards.size > 1 && !open) {
                Box(
                    Modifier.padding(top = 14.dp)
                        .size(100.dp, 32.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                        .clickable { first++ },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.lightning_island_next_card),
                        color = Color.White,
                        fontSize = 12.sp,
                    )
                }
            }
        }
        if (skipMusic && state.activities[IslandType.MUSIC]?.live == true) {
            Spacer(Modifier.height(NowPlayingSpace))
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LockCard(
    activity: IslandActivity,
    now: Long,
    front: Boolean,
    text: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(31.dp)
    Box(
        modifier
            .then(
                if (front) Modifier.islandRing({ 31.dp }, activity.accent, fades = false)
                else Modifier
            )
            .clip(shape)
            .background(activity.accent)
            .combinedClickable(onClick = onClick, onLongClick = activity.open)
    ) {
        if (activity.type == IslandType.MUSIC) {
            IslandWave(
                Color.White.copy(alpha = 0.45f),
                activity.live,
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(16.dp),
            )
        }
        Box(
            Modifier.offset(10.dp, 10.dp)
                .size(42.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center,
        ) {
            val art = activity.art
            if (art != null) {
                Image(
                    remember(art) { art.asImageBitmap() },
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                activity.icon?.let { Glyph(it, Color.White, 22.dp) }
            }
        }
        if (!text) return@Box
        Column(Modifier.padding(start = 64.dp, top = 13.dp, end = 84.dp)) {
            Text(
                activity.title.toString(),
                color = Color.White,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                activity.subtitleText?.invoke(now) ?: activity.subtitle.toString(),
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            activity.headline?.invoke(now) ?: activity.short(now),
            color = Color.White,
            fontSize = 15.sp,
            maxLines = 1,
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 20.dp),
        )
    }
}
