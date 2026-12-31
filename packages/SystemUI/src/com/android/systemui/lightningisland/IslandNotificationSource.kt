/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.SystemClock
import android.service.notification.StatusBarNotification
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer as WidgetChronometer
import android.widget.FrameLayout
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.NotificationLockscreenUserManager
import com.android.systemui.statusbar.notification.collection.NotifPipeline
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.NotifCollectionListener
import com.android.systemui.statusbar.policy.SensitiveNotificationProtectionController
import javax.inject.Inject

private const val CARD_MILLIS = 6_000L
private const val HELD_CARD_MILLIS = 8_000L

@SysUISingleton
class IslandNotificationSource
@Inject
constructor(
    private val context: Context,
    private val pipeline: NotifPipeline,
    private val userManager: NotificationLockscreenUserManager,
    private val activityStarter: ActivityStarter,
    private val audioManager: AudioManager,
    private val state: LightningIslandState,
    private val protection: SensitiveNotificationProtectionController,
    @Main private val handler: Handler,
) {
    private val notifications = linkedMapOf<String, StatusBarNotification>()

    var shownKeys: Set<String> = emptySet()
        private set

    private val claimed = mutableSetOf<String>()
    private var cardKey: String? = null

    private val dismissCard = Runnable {
        cardKey = null
        state.set(IslandType.NOTIFICATION, null)
    }

    private val hidden: Boolean
        get() = protection.isSensitiveStateActive

    private class Chronometer(val countDown: Boolean, val zero: Long, val paused: Long?) {
        fun text(now: Long): String {
            val millis = paused ?: if (countDown) zero - now else now - zero
            return DateUtils.formatElapsedTime(millis.coerceAtLeast(0L) / 1000)
        }
    }

    fun start() {
        state.holdCard = {
            handler.removeCallbacks(dismissCard)
            handler.postDelayed(dismissCard, HELD_CARD_MILLIS)
        }
        protection.registerSensitiveStateListener {
            removeCard()
            refresh()
        }
        pipeline.addCollectionListener(
            object : NotifCollectionListener {
                override fun onEntryAdded(entry: NotificationEntry) = put(entry)

                override fun onEntryUpdated(entry: NotificationEntry) = put(entry)

                override fun onEntryRemoved(entry: NotificationEntry, reason: Int) {
                    claimed.remove(entry.key)
                    if (entry.key == cardKey) removeCard()
                    if (notifications.remove(entry.key) != null) refresh()
                }
            }
        )
    }

    fun showCard(entry: NotificationEntry): Boolean {
        val sbn = entry.sbn
        val notification = sbn.notification
        if (
            sbn.isOngoing ||
                notification.fullScreenIntent != null ||
                notification.category == Notification.CATEGORY_CALL ||
                notification.category == Notification.CATEGORY_ALARM ||
                !userManager.isCurrentProfile(sbn.userId)
        ) {
            return false
        }
        val alertOnce = notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0
        if (!claimed.add(entry.key) && alertOnce) return true
        cardKey = entry.key
        state.hidden.remove(IslandType.NOTIFICATION)
        state.set(IslandType.NOTIFICATION, card(entry))
        handler.removeCallbacks(dismissCard)
        handler.postDelayed(dismissCard, CARD_MILLIS)
        return true
    }

    private fun removeCard() {
        handler.removeCallbacks(dismissCard)
        dismissCard.run()
    }

    private fun card(entry: NotificationEntry): IslandActivity {
        val notification = entry.sbn.notification
        val extras = notification.extras
        val redacted = protection.shouldProtectNotification(entry)
        val app = notification.loadHeaderAppName(context)
        val open =
            notification.contentIntent?.let { intent ->
                IslandAction(
                    label = context.getString(R.string.lightning_island_open),
                    accent = true,
                    run = {
                        removeCard()
                        send(intent)
                    },
                )
            }
        return IslandActivity(
            type = IslandType.NOTIFICATION,
            open = open?.run,
            icon = notification.smallIcon?.loadDrawable(context),
            title = if (redacted) app else extras.getCharSequence(Notification.EXTRA_TITLE) ?: app,
            subtitle =
                if (redacted) context.getString(R.string.lightning_island_hidden)
                else extras.getCharSequence(Notification.EXTRA_TEXT) ?: "",
            actions =
                listOfNotNull(open) + if (redacted) emptyList() else actions(notification).take(2),
            short = { app },
        )
    }

    private fun put(entry: NotificationEntry) {
        val sbn = entry.sbn
        val notification = sbn.notification
        val category = notification.category
        val relevant =
            !notification.isGroupSummary &&
                (sbn.isOngoing || category == Notification.CATEGORY_CALL) &&
                (category == Notification.CATEGORY_CALL ||
                    category == Notification.CATEGORY_NAVIGATION ||
                    chronometer(notification) != null)
        if (relevant) {
            notifications[entry.key] = sbn
        } else if (notifications.remove(entry.key) == null) {
            return
        }
        refresh()
    }

    private fun refresh() {
        val current = notifications.values.filter { userManager.isCurrentProfile(it.userId) }
        val call = current.lastOrNull { it.notification.category == Notification.CATEGORY_CALL }
        val navigation =
            current.lastOrNull { it.notification.category == Notification.CATEGORY_NAVIGATION }
        val timer = current.lastOrNull { it !== call && it !== navigation }
        shownKeys = setOfNotNull(call?.key, navigation?.key, timer?.key)
        state.set(IslandType.CALL, call?.let(::call))
        state.set(IslandType.NAVIGATION, navigation?.let(::navigation))
        state.set(IslandType.TIMER, timer?.let(::timer))
    }

    private fun chronometer(notification: Notification): Chronometer? {
        val extras = notification.extras
        val category = notification.category
        val wallOffset = System.currentTimeMillis() - SystemClock.elapsedRealtime()
        if (extras.getString(Notification.EXTRA_TEMPLATE) == Notification.MetricStyle::class.java.name) {
            val style =
                Notification.Builder.recoverBuilder(context, notification).style
                    as? Notification.MetricStyle
            val time =
                style?.metrics?.firstNotNullOfOrNull {
                    it.value as? Notification.Metric.TimeDifference
                } ?: return null
            val zero = time.zeroElapsedRealtime ?: time.zeroTime?.let { it.toEpochMilli() - wallOffset }
            return Chronometer(time.isTimer, zero ?: 0L, time.pausedDuration?.toMillis())
        }
        if (category != Notification.CATEGORY_TRANSPORT) {
            customChronometer(notification)?.let {
                return it
            }
        }
        val timed =
            category == Notification.CATEGORY_ALARM ||
                category == Notification.CATEGORY_STOPWATCH ||
                category == Notification.CATEGORY_CALL
        if (!timed || !extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) return null
        val countDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        return Chronometer(countDown, notification.getWhen() - wallOffset, null)
    }

    private fun customChronometer(notification: Notification): Chronometer? {
        val remote = notification.contentView ?: notification.bigContentView ?: return null
        val view =
            try {
                remote.apply(context, FrameLayout(context))
            } catch (ignored: RuntimeException) {
                return null
            }
        val timer = findChronometer(view) ?: return null
        return Chronometer(timer.isCountDown, timer.base, null)
    }

    private fun findChronometer(view: View): WidgetChronometer? =
        when {
            view.visibility != View.VISIBLE -> null
            view is WidgetChronometer -> view
            view is ViewGroup ->
                (0 until view.childCount).firstNotNullOfOrNull {
                    findChronometer(view.getChildAt(it))
                }
            else -> null
        }

    private fun call(sbn: StatusBarNotification): IslandActivity {
        val notification = sbn.notification
        val extras = notification.extras
        val chronometer = chronometer(notification)
        val person = extras.getParcelable(Notification.EXTRA_CALL_PERSON, Person::class.java)
        val title =
            if (hidden) context.getString(R.string.lightning_island_hidden)
            else person?.name ?: extras.getCharSequence(Notification.EXTRA_TITLE) ?: ""
        val text = if (hidden) "" else extras.getCharSequence(Notification.EXTRA_TEXT) ?: ""
        fun intent(key: String) = extras.getParcelable(key, PendingIntent::class.java)
        val answer = intent(Notification.EXTRA_ANSWER_INTENT)
        val end =
            intent(Notification.EXTRA_HANG_UP_INTENT)
                ?: intent(Notification.EXTRA_DECLINE_INTENT)
        val muted = audioManager.isMicrophoneMute

        val actions = mutableListOf<IslandAction>()
        if (end == null) {
            actions += actions(notification)
        } else {
            if (answer != null) {
                actions +=
                    IslandAction(
                        label = context.getString(R.string.lightning_island_answer),
                        icon = context.getDrawable(R.drawable.ic_call),
                        accent = true,
                        run = { send(answer) },
                    )
            } else {
                actions +=
                    IslandAction(
                        label =
                            context.getString(
                                if (muted) R.string.lightning_island_unmute
                                else R.string.lightning_island_mute
                            ),
                        icon = context.getDrawable(R.drawable.ic_mic_off),
                        accent = muted,
                        run = {
                            audioManager.isMicrophoneMute = !muted
                            refresh()
                        },
                    )
            }
            notification.contentIntent?.let { open ->
                actions +=
                    IslandAction(
                        label = context.getString(R.string.lightning_island_open),
                        run = { send(open) },
                    )
            }
            actions +=
                IslandAction(
                    label = context.getString(R.string.lightning_island_end_call),
                    icon = context.getDrawable(R.drawable.ic_call),
                    danger = true,
                    run = { send(end) },
                )
        }

        return IslandActivity(
            type = IslandType.CALL,
            packageName = sbn.packageName,
            open = opener(notification),
            icon = context.getDrawable(R.drawable.ic_call),
            title = title,
            subtitle = text,
            actions = actions,
            live = true,
            short = { chronometer?.text(it) ?: title.toString() },
        )
    }

    private fun navigation(sbn: StatusBarNotification): IslandActivity {
        val notification = sbn.notification
        val extras = notification.extras
        val title =
            if (hidden) context.getString(R.string.lightning_island_hidden)
            else extras.getCharSequence(Notification.EXTRA_TITLE) ?: ""
        val short = if (hidden) "" else notification.shortCriticalText ?: title.toString()
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX)
        val progress = extras.getInt(Notification.EXTRA_PROGRESS)
        return IslandActivity(
            type = IslandType.NAVIGATION,
            packageName = sbn.packageName,
            open = opener(notification),
            icon = notification.smallIcon?.loadDrawable(context),
            title = title,
            subtitle = if (hidden) "" else extras.getCharSequence(Notification.EXTRA_TEXT) ?: "",
            actions = actions(notification),
            short = { short },
            progress = if (max > 0) { _ -> progress.toFloat() / max } else null,
        )
    }

    private fun timer(sbn: StatusBarNotification): IslandActivity {
        val notification = sbn.notification
        val extras = notification.extras
        val chronometer = chronometer(notification)
        val title =
            if (hidden) context.getString(R.string.lightning_island_hidden)
            else
                extras.getCharSequence(Notification.EXTRA_TITLE)
                    ?: notification.loadHeaderAppName(context)
        return IslandActivity(
            type = IslandType.TIMER,
            packageName = sbn.packageName,
            open = opener(notification),
            icon = notification.smallIcon?.loadDrawable(context),
            title = title,
            subtitle = if (hidden) "" else extras.getCharSequence(Notification.EXTRA_TEXT) ?: title,
            actions = actions(notification),
            short = { chronometer?.text(it) ?: "" },
            headline = { chronometer?.text(it) ?: "" },
        )
    }

    private fun opener(notification: Notification): (() -> Unit)? =
        notification.contentIntent?.let { intent -> { send(intent) } }

    private fun actions(notification: Notification): List<IslandAction> =
        notification.actions
            .orEmpty()
            .filter { it.actionIntent != null && it.remoteInputs == null }
            .take(3)
            .map { action ->
                IslandAction(
                    label = action.title ?: "",
                    icon = action.getIcon()?.loadDrawable(context),
                    run = { send(action.actionIntent) },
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
