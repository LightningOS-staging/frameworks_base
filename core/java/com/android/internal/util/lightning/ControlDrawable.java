/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.lightning;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import com.android.internal.R;

/** @hide */
abstract class ControlDrawable extends Drawable {

    final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    final float mDensity;
    int mAccent;
    final int mOnAccent;
    final int mSurface;
    final int mSurfaceHigh;
    final int mSurfaceHighest;
    final int mOutline;
    final int mMuted;
    final int mText;
    final int mSecondary;
    final int mTertiary;
    final int mContainer;

    boolean mPressed;
    boolean mEnabled = true;

    ControlDrawable(Context context) {
        mDensity = context.getResources().getDisplayMetrics().density;
        final boolean night = ControlStyles.isNight(context);
        mAccent = context.getColor(night
                ? android.R.color.system_primary_dark : android.R.color.system_primary_light);
        mOnAccent = context.getColor(night
                ? android.R.color.system_on_primary_dark
                : android.R.color.system_on_primary_light);
        mSurface = context.getColor(night
                ? android.R.color.system_surface_container_dark
                : android.R.color.system_surface_container_lowest_light);
        mSurfaceHigh = context.getColor(night
                ? android.R.color.system_surface_container_high_dark
                : android.R.color.system_surface_container_high_light);
        final int highest = context.getColor(night
                ? android.R.color.system_surface_container_highest_dark
                : android.R.color.system_surface_container_highest_light);
        mSurfaceHighest = translucent(context) ? alpha(highest, 0.65f) : highest;
        mOutline = context.getColor(night
                ? android.R.color.system_outline_dark : android.R.color.system_outline_light);
        mMuted = context.getColor(night
                ? android.R.color.system_on_surface_variant_dark
                : android.R.color.system_on_surface_variant_light);
        mText = context.getColor(night
                ? android.R.color.system_on_surface_dark
                : android.R.color.system_on_surface_light);
        mSecondary = context.getColor(night
                ? android.R.color.system_secondary_dark : android.R.color.system_secondary_light);
        mTertiary = context.getColor(night
                ? android.R.color.system_tertiary_dark : android.R.color.system_tertiary_light);
        mContainer = context.getColor(night
                ? android.R.color.system_primary_container_dark
                : android.R.color.system_primary_container_light);
    }

    private static boolean translucent(Context context) {
        try {
            return ControlStyles.readInt(context, "lightning_ui_material") != 0;
        } catch (RuntimeException e) {
            return false;
        }
    }

    static int mix(int from, int to, float amount) {
        final float t = Math.max(0f, Math.min(1f, amount));
        return Color.argb(
                Math.round(Color.alpha(from) + (Color.alpha(to) - Color.alpha(from)) * t),
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * t),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * t),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * t));
    }

    static int alpha(int color, float amount) {
        final float t = Math.max(0f, Math.min(1f, amount));
        return Color.argb(Math.round(Color.alpha(color) * t),
                Color.red(color), Color.green(color), Color.blue(color));
    }

    Paint fill(int color) {
        mPaint.reset();
        mPaint.setAntiAlias(true);
        mPaint.setColor(color);
        return mPaint;
    }

    Paint stroke(int color, float width) {
        fill(color);
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(width);
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        mPaint.setStrokeJoin(Paint.Join.ROUND);
        return mPaint;
    }

    @Override
    public void draw(Canvas canvas) {
        final Rect bounds = getBounds();
        if (bounds.isEmpty()) {
            return;
        }
        final int save = mEnabled ? canvas.save() : canvas.saveLayerAlpha(
                bounds.left - 100f, bounds.top - 100f,
                bounds.right + 100f, bounds.bottom + 100f, 97);
        drawControl(canvas, bounds);
        canvas.restoreToCount(save);
    }

    abstract void drawControl(Canvas canvas, Rect bounds);

    void nextFrame(Runnable frame) {
        unscheduleSelf(frame);
        scheduleSelf(frame, SystemClock.uptimeMillis() + 16);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    boolean updateState(int[] state) {
        boolean pressed = false;
        boolean enabled = false;
        for (int value : state) {
            if (value == R.attr.state_pressed) {
                pressed = true;
            } else if (value == R.attr.state_enabled) {
                enabled = true;
            }
        }
        final boolean changed = pressed != mPressed || enabled != mEnabled;
        mPressed = pressed;
        mEnabled = enabled;
        return changed;
    }

    @Override
    public void setAlpha(int alpha) {}

    @Override
    public void setColorFilter(ColorFilter colorFilter) {}

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
