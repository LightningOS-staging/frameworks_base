/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.Handler
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.view.View
import android.view.ViewGroup
import android.widget.AbsSeekBar
import android.widget.FrameLayout
import android.widget.ProgressBar
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.NotificationLockscreenUserManager
import com.android.systemui.statusbar.notification.collection.NotifPipeline
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.NotifCollectionListener
import com.android.systemui.statusbar.policy.KeyguardStateController
import com.android.systemui.statusbar.policy.SensitiveNotificationProtectionController
import javax.inject.Inject
import kotlin.math.roundToInt

private const val REFRESH_MILLIS = 500L
private const val DONE_MILLIS = 3_000L
private const val NEARLY_DONE = 0.9f
private const val EXTRA_ROWS = 2

private val OwnedCategories =
    setOf(
        Notification.CATEGORY_CALL,
        Notification.CATEGORY_NAVIGATION,
        Notification.CATEGORY_TRANSPORT,
        Notification.CATEGORY_ALARM,
        Notification.CATEGORY_STOPWATCH,
    )

@SysUISingleton
class IslandProgressSource
@Inject
constructor(
    private val context: Context,
    private val pipeline: NotifPipeline,
    private val userManager: NotificationLockscreenUserManager,
    private val activityStarter: ActivityStarter,
    private val keyguardStateController: KeyguardStateController,
    private val protection: SensitiveNotificationProtectionController,
    private val notificationSource: IslandNotificationSource,
    private val state: LightningIslandState,
    @Main private val handler: Handler,
) {
    private class Tracked(var entry: NotificationEntry) {
        var parsed: StatusBarNotification? = null
        var active = false
        var fraction: Float? = null
        var peak = 0f
    }

    private val tracked = linkedMapOf<String, Tracked>()
    private var done: IslandActivity? = null
    private var refreshedAt = 0L

    var shownKeys: Set<String> = emptySet()
        private set

    private val refreshLater = Runnable { refresh() }
    private val clearDone = Runnable {
        done = null
        refresh()
    }

    fun start() {
        protection.registerSensitiveStateListener {
            done = null
            refresh()
        }
        keyguardStateController.addCallback(
            object : KeyguardStateController.Callback {
                override fun onKeyguardShowingChanged() {
                    done = null
                    refresh()
                }
            }
        )
        pipeline.addCollectionListener(
            object : NotifCollectionListener {
                override fun onEntryAdded(entry: NotificationEntry) = put(entry)

                override fun onEntryUpdated(entry: NotificationEntry) = put(entry)

                override fun onEntryRemoved(entry: NotificationEntry, reason: Int) {
                    val old = tracked.remove(entry.key) ?: return
                    if (old.active && old.peak >= NEARLY_DONE) finish(old.entry)
                    schedule()
                }
            }
        )
    }

    private fun put(entry: NotificationEntry) {
        if (eligible(entry.sbn)) {
            tracked.getOrPut(entry.key) { Tracked(entry) }.entry = entry
        } else {
            val old = tracked.remove(entry.key) ?: return
            if (old.active && (!entry.sbn.isOngoing || old.peak >= NEARLY_DONE)) finish(entry)
        }
        schedule()
    }

    private fun eligible(sbn: StatusBarNotification): Boolean {
        val notification = sbn.notification
        val extras = notification.extras
        return sbn.isOngoing &&
            !notification.isGroupSummary &&
            notification.category !in OwnedCategories &&
            (extras.getInt(Notification.EXTRA_PROGRESS_MAX) > 0 ||
                extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE) ||
                isProgressStyle(notification) ||
                notification.contentView != null ||
                notification.bigContentView != null)
    }

    private fun isProgressStyle(notification: Notification) =
        notification.extras.getString(Notification.EXTRA_TEMPLATE) ==
            Notification.ProgressStyle::class.java.name

    private fun schedule() {
        if (handler.hasCallbacks(refreshLater)) return
        val wait = refreshedAt + REFRESH_MILLIS - SystemClock.elapsedRealtime()
        handler.postDelayed(refreshLater, wait.coerceAtLeast(0L))
    }

    private fun refresh() {
        handler.removeCallbacks(refreshLater)
        refreshedAt = SystemClock.elapsedRealtime()
        tracked.values.forEach(::parse)
        val taken = notificationSource.shown.values.map { it.key }.toSet()
        val running =
            tracked.values
                .filter { it.active }
                .map { it to it.entry.sbn }
                .filter { (_, sbn) ->
                    sbn.key !in taken && userManager.isCurrentProfile(sbn.userId)
                }
                .filterNot { (item, _) -> secret(item.entry) }
        shownKeys = running.map { it.second.key }.toSet()
        val first = running.firstOrNull()?.first
        val others =
            running.drop(1).take(EXTRA_ROWS).map { (item, _) ->
                title(item.entry) to item.fraction
            }
        state.set(IslandType.PROGRESS, first?.let { activity(it, others) } ?: done)
    }

    private fun parse(item: Tracked) {
        val sbn = item.entry.sbn
        if (item.parsed === sbn) return
        item.parsed = sbn
        val notification = sbn.notification
        val extras = notification.extras
        var max = extras.getInt(Notification.EXTRA_PROGRESS_MAX)
        var progress = extras.getInt(Notification.EXTRA_PROGRESS)
        var indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        if (isProgressStyle(notification)) {
            val style =
                Notification.Builder.recoverBuilder(context, notification).style
                    as? Notification.ProgressStyle
            if (style != null) {
                max = style.progressMax
                progress = style.progress
                indeterminate = style.isProgressIndeterminate
            }
        } else if (max <= 0 && !indeterminate) {
            customBar(notification)?.let {
                max = it.max
                progress = it.progress
                indeterminate = it.isIndeterminate
            }
        }
        item.active = indeterminate || max > 0
        item.fraction =
            if (indeterminate || max <= 0) null else (progress.toFloat() / max).coerceIn(0f, 1f)
        item.fraction?.let { item.peak = maxOf(item.peak, it) }
    }

    private fun customBar(notification: Notification): ProgressBar? {
        val remote = notification.bigContentView ?: notification.contentView ?: return null
        val view =
            try {
                remote.apply(context, FrameLayout(context))
            } catch (ignored: RuntimeException) {
                return null
            }
        return findBar(view)
    }

    private fun findBar(view: View): ProgressBar? =
        when {
            view.visibility != View.VISIBLE -> null
            view is ProgressBar -> view.takeUnless { it is AbsSeekBar }
            view is ViewGroup ->
                (0 until view.childCount).firstNotNullOfOrNull { findBar(view.getChildAt(it)) }
            else -> null
        }

    private fun redacted(entry: NotificationEntry) =
        protection.shouldProtectNotification(entry) ||
            keyguardStateController.isShowing &&
                userManager.getRedactionType(entry) !=
                    NotificationLockscreenUserManager.REDACTION_TYPE_NONE

    private fun secret(entry: NotificationEntry) =
        keyguardStateController.isShowing &&
            (!userManager.shouldShowLockscreenNotifications() ||
                entry.sbn.notification.visibility == Notification.VISIBILITY_SECRET)

    private fun title(entry: NotificationEntry): CharSequence {
        val notification = entry.sbn.notification
        return if (redacted(entry)) {
            context.getString(R.string.lightning_island_hidden)
        } else {
            notification.extras.getCharSequence(Notification.EXTRA_TITLE)
                ?: notification.loadHeaderAppName(context)
        }
    }

    private fun finish(entry: NotificationEntry) {
        if (secret(entry) || !userManager.isCurrentProfile(entry.sbn.userId)) return
        done =
            IslandActivity(
                type = IslandType.PROGRESS,
                icon = entry.sbn.notification.smallIcon?.loadDrawable(context),
                title = title(entry),
                subtitle = context.getString(R.string.lightning_island_done),
                actions = emptyList(),
                short = { context.getString(R.string.lightning_island_done) },
                progress = { 1f },
            )
        state.hidden.remove(IslandType.PROGRESS)
        handler.removeCallbacks(clearDone)
        handler.postDelayed(clearDone, DONE_MILLIS)
    }

    private fun activity(
        item: Tracked,
        others: List<Pair<CharSequence, Float?>>,
    ): IslandActivity {
        val notification = item.entry.sbn.notification
        val hidden = redacted(item.entry)
        val fraction = item.fraction
        val percent = fraction?.let { "${(it * 100).roundToInt()}%" } ?: ""
        val app = notification.loadHeaderAppName(context)
        val text = if (hidden) app else notification.extras.getCharSequence(Notification.EXTRA_TEXT)
        return IslandActivity(
            type = IslandType.PROGRESS,
            packageName = item.entry.sbn.packageName,
            icon = notification.smallIcon?.loadDrawable(context),
            title = title(item.entry),
            subtitle = listOfNotNull(percent.ifEmpty { null }, text ?: app).joinToString(" · "),
            open = notification.contentIntent?.let { intent -> { send(intent) } },
            actions =
                if (hidden) emptyList()
                else
                    notification.actions
                        .orEmpty()
                        .filter { it.actionIntent != null && it.remoteInputs == null }
                        .take(3)
                        .map { action ->
                            IslandAction(
                                label = action.title ?: "",
                                run = { send(action.actionIntent) },
                            )
                        },
            short = { percent },
            progress = { fraction ?: 0f },
            indeterminate = fraction == null,
            others = others,
        )
    }

    private fun send(intent: PendingIntent) {
        if (intent.isActivity) {
            activityStarter.postStartActivityDismissingKeyguard(intent)
            return
        }
        val options =
            ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                )
        try {
            intent.send(options.toBundle())
        } catch (ignored: PendingIntent.CanceledException) {}
    }
}
