/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningfloat;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.drawable.Drawable;
import android.view.AttachedSurfaceControl;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import com.android.wm.shell.R;

final class FloatOverlay extends View {

    static final int MODE_DRAG = 0;
    static final int MODE_MINI = 1;
    static final int MODE_PEEK = 2;

    private static final int ZONE_OUTSIDE = -1;
    private static final int ZONE_HANDLE = 4;
    private static final int ZONE_MINI = 5;

    interface Callback {
        void onMiniMove(float dx, float dy);
        void onMiniDrop(float x, float dy);
        void onExpand();
        void onDismiss();
        void onCollapse();
        void onWindowMove(Rect window);
        void onWindowCommit(Rect window);
    }

    private final Callback mCallback;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect mWindow = new Rect();
    private final Rect mStart = new Rect();
    private final Rect mPending = new Rect();
    private final RectF mTarget = new RectF();
    private final float mDensity;
    private final int mSlop;
    private final Runnable mLongPress = this::dismiss;
    private Drawable mIcon;
    private int mMode = MODE_DRAG;
    private int mZone = ZONE_OUTSIDE;
    private float mDownX;
    private float mDownY;
    private boolean mMoved;
    private boolean mDone;

    FloatOverlay(Context context, Callback callback) {
        super(context);
        mCallback = callback;
        mDensity = context.getResources().getDisplayMetrics().density;
        mSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setContentDescription(context.getString(R.string.lightning_float_window));
        setOnClickListener(v -> {
            if (mMode == MODE_MINI) {
                mCallback.onExpand();
            } else if (mMode == MODE_PEEK) {
                mCallback.onCollapse();
            }
        });
    }

    void showTarget(RectF target, Drawable icon) {
        mMode = MODE_DRAG;
        mTarget.set(target);
        mIcon = icon;
        update();
    }

    void showWindow(int mode, Rect window) {
        mMode = mode;
        mWindow.set(window);
        mPending.set(window);
        update();
    }

    private void update() {
        invalidate();
        updateRegion();
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        updateRegion();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldWidth, int oldHeight) {
        updateRegion();
    }

    private void updateRegion() {
        final AttachedSurfaceControl surface = getRootSurfaceControl();
        if (surface == null) {
            return;
        }
        final Region region = new Region();
        if (mMode == MODE_MINI) {
            region.set(mWindow);
        } else if (mMode == MODE_PEEK) {
            region.set(0, 0, getWidth(), getHeight());
            region.op(mWindow, Region.Op.DIFFERENCE);
            for (int zone = 0; zone <= ZONE_HANDLE; zone++) {
                region.op(zoneBounds(zone), Region.Op.UNION);
            }
        }
        surface.setTouchableRegion(region);
    }

    private Rect zoneBounds(int zone) {
        final int grip = dp(44);
        if (zone == ZONE_HANDLE) {
            final int left = mWindow.centerX() - dp(48);
            return new Rect(left, mWindow.top, left + dp(96), mWindow.top + grip);
        }
        final int left = (zone & 1) == 0 ? mWindow.left : mWindow.right - grip;
        final int top = (zone & 2) == 0 ? mWindow.top : mWindow.bottom - grip;
        return new Rect(left, top, left + grip, top + grip);
    }

    static Rect move(Rect start, int dx, int dy, int width, int height, int topLimit) {
        final int left = Math.max(0, Math.min(width - start.width(), start.left + dx));
        final int top = Math.max(topLimit, Math.min(height - start.height(), start.top + dy));
        return new Rect(left, top, left + start.width(), top + start.height());
    }

    static Rect resize(Rect start, int corner, int dx, int dy, int minWidth, int minHeight,
            int width, int height, int topLimit) {
        final Rect out = new Rect(start);
        if ((corner & 1) == 0) {
            out.left = Math.max(0, Math.min(start.right - minWidth, start.left + dx));
        } else {
            out.right = Math.max(start.left + minWidth, Math.min(width, start.right + dx));
        }
        if ((corner & 2) == 0) {
            out.top = Math.max(topLimit, Math.min(start.bottom - minHeight, start.top + dy));
        } else {
            out.bottom = Math.max(start.top + minHeight, Math.min(height, start.bottom + dy));
        }
        return out;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mMode == MODE_DRAG) {
            if (mTarget.isEmpty()) {
                return;
            }
            mPaint.setStyle(Paint.Style.FILL);
            mPaint.setColor(0x8cffffff);
            canvas.drawRoundRect(mTarget, dp(32), dp(32), mPaint);
            if (mIcon != null) {
                final int half = dp(16);
                final int x = Math.round(mTarget.centerX());
                final int y = Math.round(mTarget.centerY());
                mIcon.setBounds(x - half, y - half, x + half, y + half);
                mIcon.draw(canvas);
            }
            return;
        }
        if (mMode != MODE_PEEK) {
            return;
        }
        mPaint.setStyle(Paint.Style.FILL);
        mPaint.setColor(0xffffffff);
        mPaint.setShadowLayer(dp(2), 0, 0, 0x80000000);
        for (int i = -1; i <= 1; i++) {
            canvas.drawCircle(mWindow.centerX() + i * dp(13), mWindow.top + dp(14),
                    dp(3.5f), mPaint);
        }
        mPaint.setStyle(Paint.Style.STROKE);
        mPaint.setStrokeWidth(dp(4));
        mPaint.setStrokeCap(Paint.Cap.ROUND);
        final float inset = dp(9);
        final float length = dp(16);
        for (int corner = 0; corner < 4; corner++) {
            final float sx = (corner & 1) == 0 ? 1 : -1;
            final float sy = (corner & 2) == 0 ? 1 : -1;
            final float x = (sx > 0 ? mWindow.left : mWindow.right) + sx * inset;
            final float y = (sy > 0 ? mWindow.top : mWindow.bottom) + sy * inset;
            canvas.drawLine(x, y, x + sx * length, y, mPaint);
            canvas.drawLine(x, y, x, y + sy * length, mPaint);
        }
        mPaint.clearShadowLayer();
        if (!mPending.equals(mWindow)) {
            mPaint.setStrokeWidth(dp(2));
            canvas.drawRoundRect(new RectF(mPending), dp(28), dp(28), mPaint);
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        final float dx = event.getRawX() - mDownX;
        final float dy = event.getRawY() - mDownY;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = event.getRawX();
                mDownY = event.getRawY();
                mMoved = false;
                mDone = false;
                mStart.set(mWindow);
                mZone = zoneAt(Math.round(mDownX), Math.round(mDownY));
                if (mZone == ZONE_MINI) {
                    postDelayed(mLongPress, ViewConfiguration.getLongPressTimeout());
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (mDone || (!mMoved && Math.hypot(dx, dy) <= mSlop)) {
                    break;
                }
                mMoved = true;
                removeCallbacks(mLongPress);
                drag(Math.round(dx), Math.round(dy));
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(mLongPress);
                if (mDone) {
                    break;
                }
                final boolean cancelled = event.getActionMasked() == MotionEvent.ACTION_CANCEL;
                if (!mMoved) {
                    if (!cancelled && (mZone == ZONE_MINI || mZone == ZONE_OUTSIDE)) {
                        performClick();
                    }
                } else if (mZone == ZONE_MINI) {
                    mCallback.onMiniDrop(event.getRawX(), dy);
                } else if (mZone != ZONE_OUTSIDE) {
                    mCallback.onWindowCommit(new Rect(mPending));
                }
                break;
            default:
                break;
        }
        return true;
    }

    private int zoneAt(int x, int y) {
        if (mMode == MODE_MINI) {
            return ZONE_MINI;
        }
        for (int zone = ZONE_HANDLE; zone >= 0; zone--) {
            if (zoneBounds(zone).contains(x, y)) {
                return zone;
            }
        }
        return ZONE_OUTSIDE;
    }

    private void drag(int dx, int dy) {
        if (mZone == ZONE_MINI) {
            mCallback.onMiniMove(dx, dy);
        } else if (mZone == ZONE_HANDLE) {
            mWindow.set(move(mStart, dx, dy, getWidth(), getHeight(), dp(30)));
            mPending.set(mWindow);
            invalidate();
            mCallback.onWindowMove(mWindow);
        } else if (mZone != ZONE_OUTSIDE) {
            mPending.set(resize(mStart, mZone, dx, dy, dp(180), dp(240), getWidth(),
                    getHeight(), dp(30)));
            invalidate();
        }
    }

    private void dismiss() {
        mDone = true;
        mCallback.onDismiss();
    }

    private int dp(float value) {
        return Math.round(value * mDensity);
    }
}
