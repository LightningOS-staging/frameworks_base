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
import android.text.TextUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class WorkspaceSettings {

    static final String CORNER_SWIPE = "lightning_workspace_corner_swipe";
    static final String REMEMBER_PIN = "lightning_workspace_remember_pin";
    static final String SHOW_IN_RECENTS = "lightning_workspace_show_in_recents";
    static final String MAX_APPS = "lightning_workspace_max_apps";
    static final String SIDE = "lightning_workspace_side";
    static final String ANIMATION = "lightning_workspace_animation";
    static final String AUTO_LAYOUT = "lightning_workspace_auto_layout";
    private static final String SAVE_HISTORY = "lightning_workspace_save_history";
    private static final String LAST = "lightning_workspace_last";
    private static final String BLOCKED = "lightning_workspace_blocked";
    private static final String TUTORIAL_SEEN = "lightning_workspace_tutorial_seen";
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
        for (String key : new String[] {CORNER_SWIPE, SHOW_IN_RECENTS, MAX_APPS, SIDE,
                AUTO_LAYOUT}) {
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

    boolean autoLayout() {
        return get(AUTO_LAYOUT, 1) != 0;
    }

    int animation() {
        return get(ANIMATION, 0);
    }

    boolean blocked(String packageName) {
        final String value = Settings.Secure.getStringForUser(mContext.getContentResolver(),
                BLOCKED, UserHandle.USER_CURRENT);
        return value != null && Arrays.asList(value.split(",")).contains(packageName);
    }

    boolean tutorialSeen() {
        return get(TUTORIAL_SEEN, 0) != 0;
    }

    void setTutorialSeen() {
        Settings.Secure.putIntForUser(mContext.getContentResolver(), TUTORIAL_SEEN, 1,
                UserHandle.USER_CURRENT);
    }

    ComponentName pinned() {
        final String value = Settings.Secure.getStringForUser(mContext.getContentResolver(),
                PINNED, UserHandle.USER_CURRENT);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }

    List<ComponentName> last() {
        final ArrayList<ComponentName> components = new ArrayList<>();
        if (get(SAVE_HISTORY, 1) == 0) {
            return components;
        }
        final String value = Settings.Secure.getStringForUser(mContext.getContentResolver(),
                LAST, UserHandle.USER_CURRENT);
        for (String name : TextUtils.split(value == null ? "" : value, ",")) {
            final ComponentName component = ComponentName.unflattenFromString(name);
            if (component != null) {
                components.add(component);
            }
        }
        return components;
    }

    void setLast(List<ComponentName> components) {
        if (get(SAVE_HISTORY, 1) == 0) {
            return;
        }
        final ArrayList<String> names = new ArrayList<>();
        for (ComponentName component : components) {
            names.add(component.flattenToString());
        }
        Settings.Secure.putStringForUser(mContext.getContentResolver(), LAST,
                TextUtils.join(",", names), UserHandle.USER_CURRENT);
    }

    void setPinned(ComponentName component) {
        Settings.Secure.putStringForUser(mContext.getContentResolver(), PINNED,
                component == null ? null : component.flattenToString(), UserHandle.USER_CURRENT);
    }
}
