/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.lightningisland

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Bundle
import android.os.Handler
import android.os.SystemClock
import android.service.notification.NotificationStats
import android.service.notification.StatusBarNotification
import android.text.format.DateUtils
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer as WidgetChronometer
import android.widget.FrameLayout
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import com.android.internal.statusbar.IStatusBarService
import com.android.internal.statusbar.NotificationVisibility
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Main
import com.android.systemui.plugins.ActivityStarter
import com.android.systemui.res.R
import com.android.systemui.statusbar.NotificationLockscreenUserManager
import com.android.systemui.statusbar.notification.collection.NotifCollection
import com.android.systemui.statusbar.notification.collection.NotifPipeline
import com.android.systemui.statusbar.notification.collection.NotificationEntry
import com.android.systemui.statusbar.notification.collection.notifcollection.DismissedByUserStats
import com.android.systemui.statusbar.notification.collection.notifcollection.NotifCollectionListener
import com.android.systemui.statusbar.policy.KeyguardStateController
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
    private val collection: NotifCollection,
    private val userManager: NotificationLockscreenUserManager,
    private val activityStarter: ActivityStarter,
    private val audioManager: AudioManager,
    private val statusBarService: IStatusBarService,
    private val keyguardStateController: KeyguardStateController,
    private val state: LightningIslandState,
    private val protection: SensitiveNotificationProtectionController,
    @Main private val handler: Handler,
) {
    private val notifications = linkedMapOf<String, NotificationEntry>()

    var shown: Map<IslandType, StatusBarNotification> = emptyMap()
        private set

    private val claimed = mutableSetOf<String>()
    private var cardKey: String? = null
    private var replying = false
    private var paused = false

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
        state.holdCard = { scheduleDismiss(HELD_CARD_MILLIS) }
        state.holdReply = { held ->
            replying = held
            scheduleDismiss(HELD_CARD_MILLIS)
        }
        state.pauseCard = { pause ->
            if (paused != pause) {
                paused = pause
                scheduleDismiss(CARD_MILLIS)
            }
        }
        protection.registerSensitiveStateListener {
            removeCard()
            refresh()
        }
        keyguardStateController.addCallback(
            object : KeyguardStateController.Callback {
                override fun onKeyguardShowingChanged() {
                    removeCard()
                    refresh()
                }
            }
        )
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
            replying ||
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
        scheduleDismiss(CARD_MILLIS)
        return true
    }

    fun showCall(entry: NotificationEntry): Boolean {
        if (!userManager.isCurrentProfile(entry.sbn.userId) || hidden) return false
        put(entry)
        val call = state.activities[IslandType.CALL]
        return call?.key == entry.key && call.urgent
    }

    fun ringingScreen(key: String): PendingIntent? =
        notifications[key]?.sbn?.notification?.fullScreenIntent

    private fun scheduleDismiss(millis: Long) {
        handler.removeCallbacks(dismissCard)
        if (cardKey != null && !replying && !paused) handler.postDelayed(dismissCard, millis)
    }

    private fun bitmap(icon: Icon?): Bitmap? =
        icon
            ?.loadDrawable(context)
            ?.takeIf { it.intrinsicWidth > 0 && it.intrinsicHeight > 0 }
            ?.toBitmap()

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
        val reply = if (redacted) null else reply(entry)
        return IslandActivity(
            type = IslandType.NOTIFICATION,
            key = entry.key,
            dismiss = dismisser(entry),
            open = open?.run,
            icon = notification.smallIcon?.loadDrawable(context),
            art = if (redacted) null else bitmap(notification.getLargeIcon()),
            title = if (redacted) app else extras.getCharSequence(Notification.EXTRA_TITLE) ?: app,
            subtitle =
                if (redacted) context.getString(R.string.lightning_island_hidden)
                else extras.getCharSequence(Notification.EXTRA_TEXT) ?: "",
            actions =
                listOfNotNull(reply, open) +
                    if (redacted) emptyList()
                    else actions(notification).take(if (reply == null) 2 else 1),
            short = { app },
            tint = appColor(entry.sbn),
        )
    }

    private fun appColor(sbn: StatusBarNotification): Color? {
        val color = sbn.notification.color
        if (color != Notification.COLOR_DEFAULT) return vivid(color)
        return try {
            vividColor(
                context.packageManager.getApplicationIcon(sbn.packageName).toBitmap(32, 32)
            )
        } catch (ignored: PackageManager.NameNotFoundException) {
            null
        }
    }

    private fun dismisser(entry: NotificationEntry): (() -> Unit)? {
        if (!entry.sbn.isClearable || !LightningIslandPrefs.read(context.contentResolver).dismiss) {
            return null
        }
        return {
            removeCard()
            collection.dismissNotification(
                entry,
                DismissedByUserStats(
                    NotificationStats.DISMISSAL_PEEK,
                    NotificationStats.DISMISS_SENTIMENT_NEUTRAL,
                    NotificationVisibility.obtain(
                        entry.key,
                        entry.ranking.rank,
                        pipeline.allNotifs.size,
                        true,
                    ),
                ),
            )
        }
    }

    private fun reply(entry: NotificationEntry): IslandAction? {
        if (
            keyguardStateController.isShowing ||
                !LightningIslandPrefs.read(context.contentResolver).reply
        ) {
            return null
        }
        val action =
            entry.sbn.notification.actions.orEmpty().firstOrNull { action ->
                action.actionIntent != null &&
                    action.remoteInputs.orEmpty().any { it.allowFreeFormInput }
            } ?: return null
        val inputs = action.remoteInputs.orEmpty()
        val resultKey = inputs.first { it.allowFreeFormInput }.resultKey
        return IslandAction(
            label = context.getString(R.string.lightning_island_reply),
            run = {},
            reply =
                IslandReply { text ->
                    if (!keyguardStateController.isShowing) {
                        val results = Bundle().apply { putCharSequence(resultKey, text) }
                        val fill = Intent().addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                        RemoteInput.addResultsToIntent(inputs, fill, results)
                        RemoteInput.setResultsSource(fill, RemoteInput.SOURCE_FREE_FORM_INPUT)
                        try {
                            action.actionIntent.send(context, 0, fill)
                            statusBarService.onNotificationDirectReplied(entry.key)
                        } catch (ignored: PendingIntent.CanceledException) {}
                        removeCard()
                    }
                },
        )
    }

    private fun put(entry: NotificationEntry) {
        val sbn = entry.sbn
        val notification = sbn.notification
        val category = notification.category
        val ringing =
            category == Notification.CATEGORY_ALARM && notification.fullScreenIntent != null
        val relevant =
            !notification.isGroupSummary &&
                (sbn.isOngoing || category == Notification.CATEGORY_CALL) &&
                (category == Notification.CATEGORY_CALL ||
                    category == Notification.CATEGORY_NAVIGATION ||
                    ringing ||
                    chronometer(notification) != null)
        if (relevant) {
            notifications[entry.key] = entry
        } else if (notifications.remove(entry.key) == null) {
            return
        }
        refresh()
    }

    private fun redacted(entry: NotificationEntry) =
        hidden ||
            keyguardStateController.isShowing &&
                userManager.getRedactionType(entry) !=
                    NotificationLockscreenUserManager.REDACTION_TYPE_NONE

    private fun secret(entry: NotificationEntry) =
        keyguardStateController.isShowing &&
            (!userManager.shouldShowLockscreenNotifications() ||
                entry.sbn.notification.visibility == Notification.VISIBILITY_SECRET)

    private fun refresh() {
        val current = notifications.values.filter { userManager.isCurrentProfile(it.sbn.userId) }
        val call = current.lastOrNull { it.sbn.notification.category == Notification.CATEGORY_CALL }
        val visible = current.filterNot(::secret)
        val navigation =
            visible.lastOrNull {
                it.sbn.notification.category == Notification.CATEGORY_NAVIGATION
            }
        val timer = visible.lastOrNull { it !== call && it !== navigation }
        shown =
            listOfNotNull(
                    call?.let { IslandType.CALL to it.sbn },
                    navigation?.let { IslandType.NAVIGATION to it.sbn },
                    timer?.let { IslandType.TIMER to it.sbn },
                )
                .toMap()
        state.set(IslandType.CALL, call?.let { call(it.sbn, redacted(it)) })
        state.set(IslandType.NAVIGATION, navigation?.let { navigation(it.sbn, redacted(it)) })
        state.set(IslandType.TIMER, timer?.let { timer(it.sbn, redacted(it)) })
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
            extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN) ||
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

    private fun call(sbn: StatusBarNotification, hidden: Boolean): IslandActivity {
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
        val ringing = answer != null || notification.fullScreenIntent != null
        val mute =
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

        val actions = mutableListOf<IslandAction>()
        if (end == null) {
            actions += actions(notification)
            if (!ringing) actions += mute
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
                actions += mute
            }
            notification.contentIntent?.let { open ->
                actions +=
                    IslandAction(
                        label = context.getString(R.string.lightning_island_open),
                        run = { send(open) },
                    )
            }
            actions +=
                actions(
                    notification,
                    setOfNotNull(answer, end, intent(Notification.EXTRA_DECLINE_INTENT)),
                )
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
            key = sbn.key,
            packageName = sbn.packageName,
            open = opener(notification),
            icon = context.getDrawable(R.drawable.ic_call),
            art = if (hidden) null else bitmap(person?.icon ?: notification.getLargeIcon()),
            title = title,
            subtitle = text,
            actions = actions,
            live = true,
            urgent =
                ringing && actions.isNotEmpty(),
            short = { chronometer?.text(it) ?: title.toString() },
        )
    }

    private fun navigation(sbn: StatusBarNotification, hidden: Boolean): IslandActivity {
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
            actions = if (hidden) emptyList() else actions(notification),
            short = { short },
            progress = if (max > 0) { _ -> progress.toFloat() / max } else null,
        )
    }

    private fun timer(sbn: StatusBarNotification, hidden: Boolean): IslandActivity {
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
            actions = if (hidden) emptyList() else actions(notification),
            short = { chronometer?.text(it) ?: title.toString() },
            headline = { chronometer?.text(it) ?: title.toString() },
        )
    }

    private fun opener(notification: Notification): (() -> Unit)? =
        notification.contentIntent?.let { intent -> { send(intent) } }

    private fun actions(
        notification: Notification,
        skip: Set<PendingIntent> = emptySet(),
    ): List<IslandAction> =
        notification.actions
            .orEmpty()
            .filter {
                it.actionIntent != null && it.actionIntent !in skip && it.remoteInputs == null
            }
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
