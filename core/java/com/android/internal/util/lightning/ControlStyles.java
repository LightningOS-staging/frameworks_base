/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.lightning;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.UserHandle;
import android.provider.Settings;
import android.widget.Switch;

import com.android.internal.R;

/** @hide */
public final class ControlStyles {

    public static final String SWITCH_STYLE_KEY = "lightning_switch_style";
    public static final String SLIDER_STYLE_KEY = "lightning_slider_style";

    public static final int DEFAULT = 0;

    public static final int SLIDER_GAPLINE = 1;
    public static final int SLIDER_VESSEL = 2;
    public static final int SLIDER_CURRENT = 3;
    public static final int SLIDER_CELLS = 4;
    public static final int SLIDER_RAMP = 5;
    public static final int SLIDER_PEARL = 6;

    private static final int STYLE_COUNT = 6;

    private ControlStyles() {}

    public static int switchStyle(Context context) {
        return read(context, SWITCH_STYLE_KEY);
    }

    public static int sliderStyle(Context context) {
        return read(context, SLIDER_STYLE_KEY);
    }

    private static int read(Context context, String key) {
        try {
            final int style = readInt(context, key);
            return style < 0 || style > STYLE_COUNT ? DEFAULT : style;
        } catch (RuntimeException e) {
            return DEFAULT;
        }
    }

    static int readInt(Context context, String key) {
        final int user = "com.android.systemui".equals(context.getPackageName())
                ? UserHandle.USER_CURRENT : context.getUserId();
        return Settings.System.getIntForUser(context.getContentResolver(), key, DEFAULT, user);
    }

    public static Drawable switchTrack(Context context, int style) {
        return new SwitchStyleDrawable(context, style);
    }

    public static Drawable switchThumb(Context context, int style) {
        return spacer(context, SwitchStyleDrawable.width(style) / 2, SwitchStyleDrawable.HEIGHT);
    }

    public static SliderStyleDrawable slider(Context context, int style) {
        return new SliderStyleDrawable(context, style);
    }

    public static Drawable sliderThumb(Context context) {
        return spacer(context, 20, SliderStyleDrawable.HEIGHT);
    }

    public static void apply(Switch view, int trackResId, int thumbResId) {
        final Context context = view.getContext();
        final boolean stock = trackResId == R.drawable.switch_track_material
                && thumbResId == R.drawable.switch_thumb_material_anim;
        if (!stock && !context.getApplicationInfo().isSystemApp()) {
            return;
        }
        final int style = switchStyle(context);
        if (style == DEFAULT) {
            return;
        }
        view.setShowText(false);
        view.setSplitTrack(false);
        view.setThumbTextPadding(0);
        view.setSwitchMinWidth(0);
        view.setTrackTintList(null);
        view.setThumbTintList(null);
        view.setTrackDrawable(switchTrack(context, style));
        view.setThumbDrawable(switchThumb(context, style));
    }

    static boolean isNight(Context context) {
        return (context.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    private static Drawable spacer(Context context, int widthDp, int heightDp) {
        final float density = context.getResources().getDisplayMetrics().density;
        final GradientDrawable spacer = new GradientDrawable();
        spacer.setColor(0);
        spacer.setSize(Math.round(widthDp * density), Math.round(heightDp * density));
        return spacer;
    }
}
