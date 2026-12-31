/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.packageinstaller.v2.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PathMeasure;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.animation.LinearInterpolator;
import android.widget.ProgressBar;

import com.android.packageinstaller.R;

public class CookieProgressBar extends ProgressBar {

    public CookieProgressBar(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        final float width = 6 * context.getResources().getDisplayMetrics().density;
        final int track = context.getColor(R.color.secondaryContainerColor);
        final int color = context.getColor(R.color.primaryColor);
        setIndeterminateDrawable(new Ring(track, color, width, true));
        setProgressDrawable(new Ring(track, color, width, false));
    }

    public CookieProgressBar(Context context, AttributeSet attrs) {
        this(context, attrs, android.R.attr.progressBarStyleHorizontal);
    }

    private static final class Ring extends Drawable implements Animatable {

        private static final int LOBES = 9;
        private static final float DEPTH = 0.064f;

        private final Paint mTrack = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path mPath = new Path();
        private final Path mSegment = new Path();
        private final PathMeasure mMeasure = new PathMeasure();
        private final ValueAnimator mAnimator;

        Ring(int track, int fill, float width, boolean indeterminate) {
            mTrack.setStyle(Paint.Style.STROKE);
            mTrack.setStrokeWidth(width);
            mTrack.setColor(track);
            mFill.setStyle(Paint.Style.STROKE);
            mFill.setStrokeWidth(width);
            mFill.setStrokeCap(Paint.Cap.ROUND);
            mFill.setColor(fill);
            if (indeterminate) {
                mAnimator = ValueAnimator.ofFloat(0f, 1f);
                mAnimator.setDuration(1800);
                mAnimator.setRepeatCount(ValueAnimator.INFINITE);
                mAnimator.setInterpolator(new LinearInterpolator());
                mAnimator.addUpdateListener(animator -> invalidateSelf());
            } else {
                mAnimator = null;
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            final float radius = Math.min(bounds.width(), bounds.height()) / 2f
                    - mFill.getStrokeWidth();
            mPath.rewind();
            for (int a = 0; a <= 360; a += 3) {
                final double wave = Math.cos(Math.toRadians(a * LOBES));
                final double r = radius * (1 - DEPTH + DEPTH * wave);
                final double t = Math.toRadians(a - 90);
                final float x = bounds.exactCenterX() + (float) (r * Math.cos(t));
                final float y = bounds.exactCenterY() + (float) (r * Math.sin(t));
                if (a == 0) {
                    mPath.moveTo(x, y);
                } else {
                    mPath.lineTo(x, y);
                }
            }
            mPath.close();
            mMeasure.setPath(mPath, false);
        }

        @Override
        public void draw(Canvas canvas) {
            canvas.drawPath(mPath, mTrack);
            final float length = mMeasure.getLength();
            final float start = mAnimator == null
                    ? 0 : (float) mAnimator.getAnimatedValue() * length;
            final float sweep = mAnimator == null ? getLevel() / 10000f * length : length / 3;
            mSegment.rewind();
            mMeasure.getSegment(start, Math.min(start + sweep, length), mSegment, true);
            if (start + sweep > length) {
                mMeasure.getSegment(0, start + sweep - length, mSegment, true);
            }
            if (sweep > 0) {
                canvas.drawPath(mSegment, mFill);
            }
        }

        @Override
        protected boolean onLevelChange(int level) {
            invalidateSelf();
            return true;
        }

        @Override
        public void start() {
            if (mAnimator != null && !mAnimator.isStarted()) {
                mAnimator.start();
            }
        }

        @Override
        public void stop() {
            if (mAnimator != null) {
                mAnimator.cancel();
            }
        }

        @Override
        public boolean isRunning() {
            return mAnimator != null && mAnimator.isRunning();
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
