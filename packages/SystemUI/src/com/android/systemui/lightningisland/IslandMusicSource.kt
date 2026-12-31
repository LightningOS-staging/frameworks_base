/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.SystemClock
import android.text.format.DateUtils
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.media.dialog.MediaOutputDialogManager
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.settings.UserTracker
import javax.inject.Inject

private const val PAUSED_TIMEOUT_MS = 60_000L

@SysUISingleton
class IslandMusicSource
@Inject
constructor(
    private val context: Context,
    private val sessionManager: MediaSessionManager,
    private val outputDialogManager: MediaOutputDialogManager,
    private val userTracker: UserTracker,
    private val activityStarter: ActivityStarter,
    @Main private val handler: Handler,
    private val state: LightningIslandState,
) {
    private var controllers = emptyList<MediaController>()
    private var current: MediaSession.Token? = null
    private var expired = false

    private val expire = Runnable {
        expired = true
        state.set(IslandType.MUSIC, null)
    }

    private val callback =
        object : MediaController.Callback() {
            override fun onPlaybackStateChanged(playbackState: PlaybackState?) = refresh()

            override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        }

    fun start() {
        sessionManager.addOnActiveSessionsChangedListener(
            { onSessions(it.orEmpty()) },
            null,
            handler,
        )
        onSessions(sessionManager.getActiveSessions(null))
    }

    private fun onSessions(sessions: List<MediaController>) {
        controllers.forEach { it.unregisterCallback(callback) }
        controllers = sessions
        controllers.forEach { it.registerCallback(callback, handler) }
        refresh()
    }

    private fun refresh() {
        val playing = controllers.firstOrNull { it.playbackState?.isActive == true }
        val controller =
            playing
                ?: controllers.firstOrNull {
                    it.sessionToken == current &&
                        it.playbackState?.state == PlaybackState.STATE_PAUSED
                }
        if (playing != null) {
            current = playing.sessionToken
            expired = false
            handler.removeCallbacks(expire)
        } else if (controller != null && !expired && !handler.hasCallbacks(expire)) {
            handler.postDelayed(expire, PAUSED_TIMEOUT_MS)
        }
        state.set(IslandType.MUSIC, controller?.takeUnless { expired }?.let(::activity))
    }

    private fun activity(controller: MediaController): IslandActivity {
        val metadata = controller.metadata
        val playback = controller.playbackState
        val playing = playback?.isActive == true
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val art: Bitmap? =
            metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val controls = controller.transportControls

        fun position(now: Long): Long {
            if (playback == null) return 0L
            val drift =
                if (playing) {
                    ((now - playback.lastPositionUpdateTime) * playback.playbackSpeed).toLong()
                } else {
                    0L
                }
            val position = playback.position + drift
            return if (duration > 0) position.coerceIn(0L, duration) else position.coerceAtLeast(0L)
        }

        fun format(millis: Long) = DateUtils.formatElapsedTime(millis / 1000)

        return IslandActivity(
            type = IslandType.MUSIC,
            icon = context.getDrawable(R.drawable.ic_music_note),
            title = metadata?.getText(MediaMetadata.METADATA_KEY_TITLE).orEmpty(),
            subtitle = metadata?.getText(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(),
            art = art,
            packageName = controller.packageName,
            open =
                controller.sessionActivity?.let { intent ->
                    { activityStarter.postStartActivityDismissingKeyguard(intent) }
                },
            live = playing,
            short = { format(position(it)) },
            progress = if (duration > 0) { now -> position(now).toFloat() / duration } else null,
            seek =
                if (
                    duration > 0 &&
                        (playback?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L
                ) {
                    { fraction -> controls.seekTo((fraction * duration).toLong()) }
                } else {
                    null
                },
            times =
                if (duration > 0) {
                    { now -> format(position(now)) to format(duration) }
                } else {
                    null
                },
            actions =
                listOf(
                    IslandAction(
                        label = context.getString(R.string.lightning_island_previous),
                        icon = context.getDrawable(R.drawable.ic_lightning_island_prev),
                        run = { controls.skipToPrevious() },
                    ),
                    IslandAction(
                        label =
                            context.getString(
                                if (playing) R.string.lightning_island_pause
                                else R.string.lightning_island_play
                            ),
                        icon =
                            context.getDrawable(
                                if (playing) R.drawable.ic_lightning_island_pause
                                else R.drawable.ic_lightning_island_play
                            ),
                        accent = true,
                        run = { if (playing) controls.pause() else controls.play() },
                    ),
                    IslandAction(
                        label = context.getString(R.string.lightning_island_next),
                        icon = context.getDrawable(R.drawable.ic_lightning_island_next),
                        run = { controls.skipToNext() },
                    ),
                    IslandAction(
                        label = context.getString(R.string.lightning_island_output),
                        icon = context.getDrawable(R.drawable.ic_lightning_island_output),
                        run = {
                            outputDialogManager.createAndShow(
                                userHandle = userTracker.userHandle,
                                packageName = controller.packageName,
                                token = controller.sessionToken,
                            )
                        },
                    ),
                ),
        )
    }

    private fun CharSequence?.orEmpty(): CharSequence = this ?: ""
}
