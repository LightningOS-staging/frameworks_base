/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.ext;

import android.app.compat.gms.GmsCompat;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.os.Handler;
import android.os.UserHandle;
import android.os.UserManager;
import android.provider.Settings;
import android.util.PackageUtils;
import android.util.Slog;

final class SandboxGmsController {
    private static final String TAG = "SandboxGms";

    static void init(SystemServerExt sse) {
        if (!GmsCompat.isSupported()) {
            return;
        }

        Context context = sse.context;
        Handler handler = sse.bgHandler;

        context.getContentResolver().registerContentObserver(
                Settings.Global.getUriFor(GmsCompat.SETTING_SANDBOX_GMS), false,
                new ContentObserver(handler) {
                    @Override
                    public void onChange(boolean selfChange) {
                        applyToAllUsers(context);
                    }
                });

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                applyToAllUsers(context);
            }
        };
        context.registerReceiverForAllUsers(receiver,
                new IntentFilter(Intent.ACTION_USER_ADDED), null, handler);
        IntentFilter packageFilter = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        packageFilter.addDataScheme("package");
        context.registerReceiverForAllUsers(receiver, packageFilter, null, handler);

        handler.post(() -> applyToAllUsers(context));
    }

    private static void applyToAllUsers(Context context) {
        boolean enabled = Settings.Global.getInt(context.getContentResolver(),
                GmsCompat.SETTING_SANDBOX_GMS, 0) == 1;
        String appStore = PackageUtils.getFirstPartyAppSourcePackageName(context);

        for (UserHandle user : context.getSystemService(UserManager.class).getUserHandles(true)) {
            try {
                PackageManager pm = context.createContextAsUser(user, 0).getPackageManager();
                for (ApplicationInfo app : pm.getInstalledApplications(0)) {
                    if (appStore.equals(app.packageName) || GmsCompat.isEnabledFor(app)) {
                        apply(pm, app.packageName, enabled);
                    }
                }
            } catch (RuntimeException e) {
                Slog.e(TAG, "failed to update user " + user.getIdentifier(), e);
            }
        }
    }

    private static void apply(PackageManager pm, String packageName, boolean enabled) {
        int state = pm.getApplicationEnabledSetting(packageName);
        if (enabled) {
            if (state == PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                pm.setApplicationEnabledSetting(packageName,
                        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, 0);
            }
        } else if (state == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT
                || state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            pm.setApplicationEnabledSetting(packageName,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED, 0);
        }
    }
}
