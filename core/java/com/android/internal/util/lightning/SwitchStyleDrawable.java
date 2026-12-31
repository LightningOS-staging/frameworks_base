/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.internal.util.lightning;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;
import android.view.animation.LinearInterpolator;

import com.android.internal.R;

/** @hide */
final class SwitchStyleDrawable extends ControlDrawable {

    static final int HEIGHT = 32;

    private static final int COOKIE = 1;
    private static final int CAPSULE = 2;
    private static final int HALO = 3;
    private static final int ROCKER = 4;
    private static final int BLOOM = 5;
    private static final int SPARK = 6;

    private static final int GLYPH_NONE = 0;
    private static final int GLYPH_CHECK = 1;
    private static final int GLYPH_POWER = 2;
    private static final int GLYPH_BOLT = 3;
    private static final int GLYPH_SPARKLE = 4;

    private final int mStyle;
    private final String mOnText;
    private final String mOffText;
    private final Path mPath = new Path();
    private final RectF mRect = new RectF();
    private ValueAnimator mAnimator;
    private float mProgress;
    private boolean mChecked;
    private boolean mStateSet;

    SwitchStyleDrawable(Context context, int style) {
        super(context);
        mStyle = style;
        mOnText = context.getString(R.string.capital_on);
        mOffText = context.getString(R.string.capital_off);
    }

    static int width(int style) {
        switch (style) {
            case CAPSULE:
            case SPARK:
                return 60;
            case ROCKER:
                return 62;
            default:
                return 56;
        }
    }

    @Override
    public int getIntrinsicWidth() {
        return Math.round(width(mStyle) * mDensity);
    }

    @Override
    public int getIntrinsicHeight() {
        return Math.round(HEIGHT * mDensity);
    }

    @Override
    protected boolean onStateChange(int[] state) {
        boolean checked = false;
        for (int value : state) {
            if (value == R.attr.state_checked) {
                checked = true;
            }
        }
        final boolean changed = updateState(state) || checked != mChecked;
        if (checked != mChecked || !mStateSet) {
            mChecked = checked;
            moveTo(checked ? 1f : 0f, mStateSet && isVisible() && getCallback() != null);
        }
        mStateSet = true;
        if (changed) {
            invalidateSelf();
        }
        return changed;
    }

    private void moveTo(float target, boolean animate) {
        if (mAnimator != null) {
            mAnimator.cancel();
            mAnimator = null;
        }
        if (!animate || !ValueAnimator.areAnimatorsEnabled()) {
            mProgress = target;
            return;
        }
        mAnimator = ValueAnimator.ofFloat(mProgress, target);
        mAnimator.setDuration(mStyle == SPARK ? 450 : 340);
        mAnimator.setInterpolator(new LinearInterpolator());
        mAnimator.addUpdateListener(animator -> {
            mProgress = (float) animator.getAnimatedValue();
            invalidateSelf();
        });
        mAnimator.start();
    }

    @Override
    public void jumpToCurrentState() {
        moveTo(mChecked ? 1f : 0f, false);
        invalidateSelf();
    }

    private static float overshoot(float t) {
        final float p = t - 1f;
        return p * p * (2.2f * p + 1.2f) + 1f;
    }

    private float eased(float progress) {
        return mChecked ? overshoot(progress) : 1f - overshoot(1f - progress);
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    @Override
    void drawControl(Canvas canvas, Rect bounds) {
        final float width = width(mStyle);
        final float unit = Math.min(bounds.width() / width, bounds.height() / (float) HEIGHT);
        final boolean rtl = getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        canvas.translate(bounds.exactCenterX() - width * unit / 2f,
                bounds.exactCenterY() - HEIGHT * unit / 2f);
        canvas.scale(unit, unit);
        if (rtl) {
            canvas.scale(-1f, 1f, width / 2f, 0f);
        }
        final float c = Math.max(0f, Math.min(1f, mProgress));
        final float t = eased(c);
        switch (mStyle) {
            case COOKIE:
                drawCookie(canvas, width, t, c);
                break;
            case CAPSULE:
                drawCapsule(canvas, width, t, c);
                break;
            case HALO:
                drawHalo(canvas, width, t, c);
                break;
            case ROCKER:
                drawRocker(canvas, width, t, c, rtl);
                break;
            case BLOOM:
                drawBloom(canvas, width, t, c);
                break;
            default:
                drawSpark(canvas, width, c);
                break;
        }
    }

    private void pill(Canvas canvas, float left, float top, float right, float bottom, int color) {
        final float radius = (bottom - top) / 2f;
        canvas.drawRoundRect(left, top, right, bottom, radius, radius, fill(color));
    }

    private void drawCookie(Canvas canvas, float width, float t, float c) {
        pill(canvas, 0, 0, width, HEIGHT, mix(mSurfaceHighest, mAccent, c));
        canvas.drawRoundRect(1, 1, width - 1, HEIGHT - 1, 15, 15,
                stroke(alpha(mOutline, 1f - c), 2));
        final float x = lerp(16, 40, t);
        final float radius = lerp(9, 14, t);
        mPath.rewind();
        for (int i = 0; i <= 96; i++) {
            final double angle = Math.PI * 2 * i / 96;
            final float r = radius * (float) (1 - 0.06 * c * (1 - Math.cos(angle * 12)));
            final float px = x + r * (float) Math.cos(angle);
            final float py = 16 + r * (float) Math.sin(angle);
            if (i == 0) {
                mPath.moveTo(px, py);
            } else {
                mPath.lineTo(px, py);
            }
        }
        canvas.drawPath(mPath, fill(mix(mOutline, mOnAccent, c)));
        glyph(canvas, GLYPH_CHECK, x, 16, alpha(mAccent, c), 360 * t);
    }

    private void drawCapsule(Canvas canvas, float width, float t, float c) {
        pill(canvas, 0, 0, width, HEIGHT, mSurfaceHighest);
        fill(alpha(mAccent, c));
        mPaint.setShader(new LinearGradient(0, 0, width, HEIGHT,
                mAccent, mTertiary, Shader.TileMode.CLAMP));
        mPaint.setAlpha(Math.round(255 * c));
        canvas.drawRoundRect(0, 0, width, HEIGHT, 16, 16, mPaint);
        final float thumbWidth = lerp(mPressed ? 34 : 24, 36, t);
        final float left = lerp(4, 20, t);
        fill(mix(mSurface, mOnAccent, c));
        mPaint.setShadowLayer(3, 0, 1.5f, 0x4d000000);
        canvas.drawRoundRect(left, 4, left + thumbWidth, 28, 12, 12, mPaint);
        glyph(canvas, GLYPH_POWER, left + thumbWidth / 2, 16, mix(mMuted, mAccent, c), 0);
    }

    private void drawHalo(Canvas canvas, float width, float t, float c) {
        pill(canvas, 2, 12, width - 2, 20,
                mix(mSurfaceHighest, mix(mSurface, mAccent, 0.55f), c));
        final float x = lerp(13, 40, t);
        final float radius = lerp(12, 14, t);
        final float border = lerp(3, 8, c);
        if (c > 0) {
            canvas.drawCircle(x, 16, radius + 1, stroke(alpha(mAccent, 0.25f * c), 2));
        }
        canvas.drawCircle(x, 16, radius, fill(mix(mSurface, mOnAccent, c)));
        canvas.drawCircle(x, 16, radius - border / 2, stroke(mix(mOutline, mAccent, c), border));
    }

    private void drawRocker(Canvas canvas, float width, float t, float c, boolean rtl) {
        pill(canvas, 0, 0, width, HEIGHT, mSurfaceHigh);
        canvas.drawRoundRect(0.75f, 0.75f, width - 0.75f, HEIGHT - 0.75f, 15.25f, 15.25f,
                stroke(mOutline, 1.5f));
        label(canvas, mOnText, 17.5f, rtl);
        label(canvas, mOffText, width - 17.5f, rtl);
        final float left = lerp(3, 27, t);
        pill(canvas, left, 3, left + 32, 29, mix(mOutline, mAccent, c));
        glyph(canvas, GLYPH_BOLT, left + 16, 16, mix(mSurface, mOnAccent, c), 0);
    }

    private void label(Canvas canvas, String text, float x, boolean rtl) {
        fill(mMuted);
        mPaint.setTextSize(9.5f);
        mPaint.setTextAlign(android.graphics.Paint.Align.CENTER);
        mPaint.setTypeface(Typeface.DEFAULT_BOLD);
        final float measured = mPaint.measureText(text);
        if (measured > 27) {
            mPaint.setTextSize(9.5f * 27 / measured);
        }
        final int save = canvas.save();
        if (rtl) {
            canvas.scale(-1f, 1f, x, 0f);
        }
        canvas.drawText(text, x, 19.5f, mPaint);
        canvas.restoreToCount(save);
    }

    private void drawBloom(Canvas canvas, float width, float t, float c) {
        pill(canvas, 0, 0, width, HEIGHT, mSurfaceHighest);
        if (c > 0) {
            final int save = canvas.save();
            mPath.rewind();
            mPath.addRoundRect(0, 0, width, HEIGHT, 16, 16, Path.Direction.CW);
            canvas.clipPath(mPath);
            fill(mAccent);
            mPaint.setShader(new LinearGradient(0, 0, width, HEIGHT,
                    mAccent, mSecondary, Shader.TileMode.CLAMP));
            canvas.drawCircle(lerp(16, 40, c), 16, 80 * c, mPaint);
            canvas.restoreToCount(save);
        }
        final float left = lerp(4, 28, t);
        final float radius = lerp(8, 12, c);
        final float rotation = lerp(-90, 0, t);
        final int save = canvas.save();
        canvas.rotate(rotation, left + 12, 16);
        canvas.drawRoundRect(left, 4, left + 24, 28, radius, radius,
                fill(mix(mSurface, mOnAccent, c)));
        canvas.restoreToCount(save);
        glyph(canvas, GLYPH_SPARKLE, left + 12, 16, mix(mMuted, mAccent, c), rotation);
    }

    private static float smooth(float t) {
        final float x = Math.max(0f, Math.min(1f, t));
        return x * x * (3 - 2 * x);
    }

    private void drawSpark(Canvas canvas, float width, float c) {
        pill(canvas, 0, 0, width, HEIGHT, mix(mSurfaceHigh, mContainer, c));
        final float head = mChecked
                ? smooth(c / 0.75f) : 1f - smooth((1f - c) / 0.75f);
        final float tail = mChecked
                ? smooth((c - 0.25f) / 0.75f) : 1f - smooth((0.75f - c) / 0.75f);
        final float headX = lerp(16, 44, head);
        final float tailX = lerp(16, 44, tail);
        final int color = mix(mOutline, mAccent, c);
        final float neck = 12 * (1 - Math.abs(headX - tailX) / 56f);
        canvas.drawRect(Math.min(headX, tailX), 16 - neck, Math.max(headX, tailX), 16 + neck,
                fill(color));
        canvas.drawCircle(tailX, 16, 12, mPaint);
        canvas.drawCircle(headX, 16, 12, mPaint);
        glyph(canvas, GLYPH_BOLT, headX, 16, mix(mSurface, mOnAccent, c), 0);
    }

    private void glyph(Canvas canvas, int glyph, float x, float y, int color, float rotation) {
        if (glyph == GLYPH_NONE) {
            return;
        }
        final int save = canvas.save();
        canvas.translate(x, y);
        canvas.rotate(rotation);
        mPath.rewind();
        switch (glyph) {
            case GLYPH_CHECK:
                mPath.moveTo(-4.5f, 0);
                mPath.lineTo(-1.5f, 3);
                mPath.lineTo(4.5f, -3);
                canvas.drawPath(mPath, stroke(color, 2.2f));
                break;
            case GLYPH_POWER:
                mRect.set(-5, -4.5f, 5, 5.5f);
                mPath.addArc(mRect, -55, 290);
                mPath.moveTo(0, -6);
                mPath.lineTo(0, 0);
                canvas.drawPath(mPath, stroke(color, 2));
                break;
            case GLYPH_BOLT:
                mPath.moveTo(1.5f, -7);
                mPath.lineTo(-4.5f, 1);
                mPath.lineTo(-0.5f, 1);
                mPath.lineTo(-1.5f, 7);
                mPath.lineTo(4.5f, -1);
                mPath.lineTo(0.5f, -1);
                mPath.close();
                canvas.drawPath(mPath, fill(color));
                break;
            default:
                mPath.moveTo(0, -7);
                mPath.quadTo(1, -1, 7, 0);
                mPath.quadTo(1, 1, 0, 7);
                mPath.quadTo(-1, 1, -7, 0);
                mPath.quadTo(-1, -1, 0, -7);
                mPath.close();
                canvas.drawPath(mPath, fill(color));
                break;
        }
        canvas.restoreToCount(save);
    }
}
