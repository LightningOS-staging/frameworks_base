/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import android.content.ComponentName;
import android.content.Context;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.UserHandle;
import android.provider.Settings;

final class WorkspaceSettings {

    static final String CORNER_SWIPE = "lightning_workspace_corner_swipe";
    static final String REMEMBER_PIN = "lightning_workspace_remember_pin";
    static final String SHOW_IN_RECENTS = "lightning_workspace_show_in_recents";
    static final String MAX_APPS = "lightning_workspace_max_apps";
    static final String SIDE = "lightning_workspace_side";
    static final String ANIMATION = "lightning_workspace_animation";
    private static final String PINNED = "lightning_workspace_pinned";

    private final Context mContext;

    WorkspaceSettings(Context context) {
        mContext = context;
    }

    void observe(Handler handler, Runnable onChange) {
        final ContentObserver observer = new ContentObserver(handler) {
            @Override
            public void onChange(boolean selfChange) {
                onChange.run();
            }
        };
        for (String key : new String[] {CORNER_SWIPE, SHOW_IN_RECENTS, MAX_APPS, SIDE}) {
            mContext.getContentResolver().registerContentObserver(
                    Settings.Secure.getUriFor(key), false, observer, UserHandle.USER_ALL);
        }
    }

    private int get(String key, int fallback) {
        return Settings.Secure.getIntForUser(mContext.getContentResolver(), key, fallback,
                UserHandle.USER_CURRENT);
    }

    boolean cornerSwipe() {
        return get(CORNER_SWIPE, 0) != 0;
    }

    boolean rememberPin() {
        return get(REMEMBER_PIN, 1) != 0;
    }

    boolean showInRecents() {
        return get(SHOW_IN_RECENTS, 1) != 0;
    }

    int maxApps() {
        return Math.max(2, Math.min(5, get(MAX_APPS, 5)));
    }

    boolean rightColumn() {
        return get(SIDE, 0) == 1;
    }

    int animation() {
        return get(ANIMATION, 0);
    }

    ComponentName pinned() {
        final String value = Settings.Secure.getStringForUser(mContext.getContentResolver(),
                PINNED, UserHandle.USER_CURRENT);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }

    void setPinned(ComponentName component) {
        Settings.Secure.putStringForUser(mContext.getContentResolver(), PINNED,
                component == null ? null : component.flattenToString(), UserHandle.USER_CURRENT);
    }
}
