/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.lightning;

import android.content.Context;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;

/** @hide */
public final class SecondSpace {
    public static final String USER = "lightning_second_space_user";
    public static final String CHIP = "lightning_second_space_chip";
    public static final int MAIN = UserHandle.USER_SYSTEM;
    public static final String SWITCH_ACTIVITY =
            "com.android.settings.lightning.secondspace.SecondSpaceSwitchActivity";

    private SecondSpace() {}

    public static int getUser(Context context) {
        int user = Settings.Global.getInt(context.getContentResolver(), USER, UserHandle.USER_NULL);
        if (user == UserHandle.USER_NULL
                || context.getSystemService(UserManager.class).getUserInfo(user) == null) {
            return UserHandle.USER_NULL;
        }
        return user;
    }

    public static int getPeer(Context context, int current) {
        int space = getUser(context);
        if (space == UserHandle.USER_NULL) return UserHandle.USER_NULL;
        if (current == space) return MAIN;
        return current == MAIN ? space : UserHandle.USER_NULL;
    }
}
