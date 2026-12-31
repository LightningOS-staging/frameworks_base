/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.om;

import android.app.Notification;
import android.app.NotificationManager;
import android.content.ContentResolver;
import android.content.Context;
import android.content.om.IOverlayManager;
import android.content.om.OverlayIdentifier;
import android.content.om.OverlayInfo;
import android.content.om.OverlayManagerTransaction;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.RemoteException;
import android.os.SystemClock;
import android.os.SystemProperties;
import android.os.UserHandle;
import android.provider.Settings;
import android.util.Slog;

import com.android.internal.R;
import com.android.internal.notification.SystemNotificationChannels;
import com.android.internal.os.BackgroundThread;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.Map;

public final class ThemeStoreGuard {

    private static final String TAG = "ThemeStoreGuard";

    private static final String PREFIX = "org.lightning.theme.";
    private static final String CATEGORY_PREFIX = "android.theme.customization.";
    private static final String BOOTS_PROP = "persist.sys.lightning.theme_boots";
    private static final String TRIAL_KEY = "lightning_theme_trial";
    private static final String TURNED_OFF_KEY = "lightning_theme_turned_off";

    private static final String SYSTEMUI = "com.android.systemui";
    private static final String SETTINGS = "com.android.settings";
    private static final String[] TARGETS = {"android", SYSTEMUI, SETTINGS};

    private static final int MAX_FAILED_BOOTS = 2;
    private static final long CRASH_WINDOW_MS = 60_000;
    private static final long TRIAL_MS = 15_000;
    private static final int USER = UserHandle.USER_SYSTEM;

    private static volatile ThemeStoreGuard sInstance;

    private final Context mContext;
    private final IOverlayManager mOverlays;
    private final Handler mHandler = BackgroundThread.getHandler();
    private final Map<String, Long> mCrashes = new HashMap<>();
    private final Runnable mRevert = this::revert;
    private boolean mDroppedAtBoot;

    ThemeStoreGuard(Context context, IOverlayManager overlays) {
        mContext = context;
        mOverlays = overlays;
        sInstance = this;
    }

    private static boolean isStore(OverlayIdentifier overlay) {
        final String name = overlay.getOverlayName() != null
                ? overlay.getOverlayName() : overlay.getPackageName();
        return name.startsWith(PREFIX);
    }

    void checkBootLoop(OverlayManagerSettings settings) {
        final int boots = SystemProperties.getInt(BOOTS_PROP, 0);
        final boolean[] enabled = {false};
        settings.removeIf(info -> {
            final boolean store = isStore(info.getOverlayIdentifier()) && info.isEnabled();
            enabled[0] |= store;
            return store && boots >= MAX_FAILED_BOOTS;
        });
        if (!enabled[0]) {
            return;
        }
        if (boots >= MAX_FAILED_BOOTS) {
            Slog.w(TAG, "Dropping store themes after " + boots + " failed boots");
            mDroppedAtBoot = true;
        } else {
            SystemProperties.set(BOOTS_PROP, Integer.toString(boots + 1));
        }
    }

    void onBootCompleted() {
        SystemProperties.set(BOOTS_PROP, "0");
        final ContentResolver resolver = mContext.getContentResolver();
        resolver.registerContentObserver(Settings.Secure.getUriFor(TRIAL_KEY), false,
                new ContentObserver(mHandler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        schedule();
                    }
                }, USER);
        mHandler.post(() -> {
            revert();
            if (mDroppedAtBoot) {
                notifyTurnedOff();
            }
        });
    }

    public static void onAppCrash(String packageName) {
        final ThemeStoreGuard guard = sInstance;
        if (guard != null && (SYSTEMUI.equals(packageName) || SETTINGS.equals(packageName))) {
            guard.mHandler.post(() -> guard.recordCrash(packageName));
        }
    }

    private JSONObject trial() {
        final String value = Settings.Secure.getStringForUser(
                mContext.getContentResolver(), TRIAL_KEY, USER);
        if (value == null) {
            return null;
        }
        try {
            return new JSONObject(value);
        } catch (JSONException e) {
            Slog.e(TAG, "Invalid trial state", e);
            return null;
        }
    }

    private void schedule() {
        mHandler.removeCallbacks(mRevert);
        final JSONObject trial = trial();
        if (trial != null) {
            final long left = trial.optLong("until") - SystemClock.elapsedRealtime();
            mHandler.postDelayed(mRevert, Math.max(0, Math.min(left, TRIAL_MS)));
        }
    }

    private void revert() {
        mHandler.removeCallbacks(mRevert);
        final JSONObject trial = trial();
        if (trial == null) {
            return;
        }
        final JSONArray on = trial.optJSONArray("on");
        final JSONArray was = trial.optJSONArray("was");
        for (int i = 0; on != null && i < on.length(); i++) {
            final OverlayIdentifier overlay = OverlayIdentifier.fromString(on.optString(i));
            if (isStore(overlay)) {
                setEnabled(overlay, false);
            }
        }
        for (int i = 0; was != null && i < was.length(); i++) {
            final OverlayIdentifier overlay = OverlayIdentifier.fromString(was.optString(i));
            if (isThemeOverlay(overlay)) {
                setEnabled(overlay, true);
            }
        }
        Settings.Secure.putStringForUser(mContext.getContentResolver(), TRIAL_KEY, null, USER);
    }

    private boolean isThemeOverlay(OverlayIdentifier overlay) {
        try {
            final OverlayInfo info = mOverlays.getOverlayInfoByIdentifier(overlay, USER);
            return info != null && (isStore(overlay)
                    || info.category != null && info.category.startsWith(CATEGORY_PREFIX));
        } catch (RemoteException e) {
            return false;
        }
    }

    private void setEnabled(OverlayIdentifier overlay, boolean enabled) {
        try {
            mOverlays.commit(new OverlayManagerTransaction.Builder()
                    .setEnabled(overlay, enabled, USER)
                    .build());
        } catch (RemoteException | RuntimeException e) {
            Slog.e(TAG, "Failed to change " + overlay, e);
        }
    }

    private void recordCrash(String packageName) {
        if (trial() != null) {
            revert();
            return;
        }
        final long now = SystemClock.elapsedRealtime();
        final Long last = mCrashes.put(packageName, now);
        if (last != null && now - last < CRASH_WINDOW_MS && disableAll()) {
            mCrashes.clear();
            notifyTurnedOff();
        }
    }

    private boolean disableAll() {
        boolean disabled = false;
        for (String target : TARGETS) {
            try {
                for (OverlayInfo info : mOverlays.getOverlayInfosForTarget(target, USER)) {
                    if (isStore(info.getOverlayIdentifier()) && info.isEnabled()) {
                        setEnabled(info.getOverlayIdentifier(), false);
                        disabled = true;
                    }
                }
            } catch (RemoteException e) {
                Slog.e(TAG, "Failed to list overlays of " + target, e);
            }
        }
        return disabled;
    }

    private void notifyTurnedOff() {
        Settings.Secure.putIntForUser(mContext.getContentResolver(), TURNED_OFF_KEY, 1, USER);
        final Notification notification =
                new Notification.Builder(mContext, SystemNotificationChannels.ALERTS)
                        .setSmallIcon(R.drawable.stat_sys_warning)
                        .setContentTitle(mContext.getString(R.string.theme_store_off_title))
                        .setContentText(mContext.getString(R.string.theme_store_off_text))
                        .setAutoCancel(true)
                        .build();
        mContext.getSystemService(NotificationManager.class).notifyAsUser(
                TAG, R.string.theme_store_off_title, notification, UserHandle.ALL);
    }
}
