/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.lightning;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/** @hide */
public final class SliderStyleDrawable extends ControlDrawable {

    public static final int HEIGHT = 44;

    private final int mStyle;
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private final float[] mRadii = new float[8];
    private final Runnable mFrame = this::invalidateSelf;
    private int mInset;
    private boolean mShowValue;

    SliderStyleDrawable(Context context, int style) {
        super(context);
        mStyle = style;
    }

    public void setHorizontalInset(int inset) {
        if (mInset != inset) {
            mInset = inset;
            invalidateSelf();
        }
    }

    public void setAccent(int accent) {
        mAccent = accent;
        invalidateSelf();
    }

    public void setShowValue(boolean showValue) {
        mShowValue = showValue;
        invalidateSelf();
    }

    @Override
    public int getIntrinsicHeight() {
        return Math.round(HEIGHT * mDensity);
    }

    @Override
    protected boolean onLevelChange(int level) {
        invalidateSelf();
        return true;
    }

    @Override
    protected boolean onStateChange(int[] state) {
        final boolean changed = updateState(state);
        if (changed) {
            invalidateSelf();
        }
        return changed;
    }

    @Override
    void drawControl(Canvas canvas, Rect bounds) {
        final float w = (bounds.width() - 2 * mInset) / mDensity;
        if (w <= 0) {
            return;
        }
        final float scale = Math.min(mDensity, bounds.height() / (float) HEIGHT);
        final float width = w * mDensity / scale;
        final boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        canvas.translate(bounds.left + mInset, bounds.exactCenterY() - HEIGHT * scale / 2f);
        canvas.scale(scale, scale);
        final float v = getLevel() / 10000f;
        final int save = canvas.save();
        if (rtl) {
            canvas.scale(-1f, 1f, width / 2f, 0f);
        }
        switch (mStyle) {
            case ControlStyles.SLIDER_GAPLINE:
                drawGapline(canvas, width, v);
                break;
            case ControlStyles.SLIDER_VESSEL:
                drawVessel(canvas, width, v);
                break;
            case ControlStyles.SLIDER_CURRENT:
                drawCurrent(canvas, width, v);
                break;
            case ControlStyles.SLIDER_CELLS:
                drawCells(canvas, width, v);
                break;
            case ControlStyles.SLIDER_RAMP:
                drawRamp(canvas, width, v);
                break;
            default:
                drawPearl(canvas, width, v);
                break;
        }
        canvas.restoreToCount(save);
        if (mShowValue) {
            drawValue(canvas, width, v, rtl);
        }
    }

    private void box(Canvas canvas, float left, float top, float right, float bottom,
            float radius, Paint paint) {
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, paint);
    }

    private void half(Canvas canvas, float left, float right, float startRadius, float endRadius,
            int color) {
        if (right <= left) {
            return;
        }
        for (int i = 0; i < 8; i++) {
            mRadii[i] = i < 2 || i > 5 ? startRadius : endRadius;
        }
        mRect.set(left, 4, right, 40);
        mPath.rewind();
        mPath.addRoundRect(mRect, mRadii, Path.Direction.CW);
        canvas.drawPath(mPath, fill(color));
    }

    private void drawGapline(Canvas canvas, float width, float v) {
        final float handle = 7 + v * (width - 18);
        half(canvas, 0, v * (width - 18), 16, 4, mAccent);
        half(canvas, width - (1 - v) * (width - 18), width, 4, 16, mSurfaceHighest);
        final float thickness = mPressed ? 2 : 4;
        box(canvas, handle + 2 - thickness / 2, 0, handle + 2 + thickness / 2, HEIGHT,
                thickness / 2, fill(mAccent));
        if ((1 - v) * (width - 18) > 14) {
            canvas.drawCircle(width - 9, 22, 2, fill(mAccent));
        }
    }

    private void drawVessel(Canvas canvas, float width, float v) {
        box(canvas, 0, 0, width, HEIGHT, 22, fill(mSurfaceHighest));
        box(canvas, 0, 0, HEIGHT + v * (width - HEIGHT), HEIGHT, 22, fill(mAccent));
    }

    private void drawCurrent(Canvas canvas, float width, float v) {
        final float x = v * (width - 8);
        final boolean moving = ValueAnimator.areAnimatorsEnabled();
        final float phase = moving
                ? (SystemClock.uptimeMillis() % 1309) / 1309f * (float) (Math.PI * 2) : 0f;
        if (x + 14 < width - 2) {
            canvas.drawLine(x + 14, 22, width - 3, 22, stroke(mSurfaceHighest, 6));
        }
        mPath.rewind();
        mPath.moveTo(3, 22);
        for (float p = 3; p < x - 6; p += 2) {
            mPath.lineTo(p, 22 + 6 * (float) Math.sin(p / 6 - phase));
        }
        canvas.drawPath(mPath, stroke(mAccent, 6));
        box(canvas, x, 8, x + 8, 36, 4, fill(mAccent));
        if (moving && x > 9) {
            nextFrame(mFrame);
        }
    }

    private void drawCells(Canvas canvas, float width, float v) {
        final int count = 18;
        final float cell = (width - 3 * (count - 1)) / count;
        final int on = Math.round(v * count);
        for (int i = 0; i < count; i++) {
            final float left = i * (cell + 3);
            final float grow = i == on - 1 ? 5.5f : 0f;
            final float radius = Math.min(6, cell / 2);
            box(canvas, left, 6 - grow, left + cell, 38 + grow, radius,
                    fill(i < on ? mAccent : mSurfaceHighest));
        }
    }

    private void drawRamp(Canvas canvas, float width, float v) {
        mPath.rewind();
        mPath.moveTo(0, HEIGHT * 0.68f);
        mPath.lineTo(width, HEIGHT * 0.08f);
        mPath.lineTo(width, HEIGHT * 0.92f);
        mPath.lineTo(0, HEIGHT * 0.82f);
        mPath.close();
        canvas.drawPath(mPath, fill(mSurfaceHighest));
        final int save = canvas.save();
        canvas.clipRect(0, 0, v * width, HEIGHT);
        fill(mAccent);
        mPaint.setShader(new LinearGradient(0, 0, width, 0,
                new int[] {mSecondary, mAccent, mTertiary}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(mPath, mPaint);
        canvas.restoreToCount(save);
        final float left = v * (width - 14);
        box(canvas, left, 0, left + 14, HEIGHT, 9, fill(mSurface));
        box(canvas, left + 1.5f, 1.5f, left + 12.5f, HEIGHT - 1.5f, 7.5f, stroke(mAccent, 3));
    }

    private void drawPearl(Canvas canvas, float width, float v) {
        box(canvas, 0, 13, width, 31, 9, fill(mSurfaceHighest));
        fill(0xff000000);
        mPaint.setShader(new LinearGradient(0, 13, 0, 21, 0x38000000, 0, Shader.TileMode.CLAMP));
        box(canvas, 0, 13, width, 31, 9, mPaint);
        box(canvas, 3, 16, 17 + v * (width - 36), 28, 6, fill(mAccent));
        final float x = 18 + v * (width - 36);
        fill(0xffd9d9ee);
        mPaint.setShader(new RadialGradient(x - 5, 16, 26,
                new int[] {0xffffffff, 0xffd9d9ee, 0xffb9bad6},
                new float[] {0f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        mPaint.setShadowLayer(4, 0, 2, 0x59000000);
        canvas.drawCircle(x, 22, 18, mPaint);
        canvas.drawCircle(x, 22, 5, fill(mAccent));
    }

    private void drawValue(Canvas canvas, float width, float v, boolean rtl) {
        final boolean vessel = mStyle == ControlStyles.SLIDER_VESSEL;
        if (!vessel && !(mStyle == ControlStyles.SLIDER_PEARL && mPressed)) {
            return;
        }
        final String text = Math.round(v * 100) + "%";
        float x = vessel ? width - 30 : 18 + v * (width - 36);
        if (rtl) {
            x = width - x;
        }
        if (!vessel) {
            box(canvas, x - 20, -28, x + 20, -6, 11, fill(mText));
        }
        fill(vessel ? (v * width > width - 40 ? mOnAccent : mText) : mSurface);
        mPaint.setTextAlign(Paint.Align.CENTER);
        mPaint.setTextSize(vessel ? 14 : 12);
        mPaint.setTypeface(Typeface.DEFAULT_BOLD);
        canvas.drawText(text, x, vessel ? 27 : -13, mPaint);
    }
}
