/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.wm.shell.lightningworkspace;

import static android.view.Display.DEFAULT_DISPLAY;

import android.content.Context;
import android.graphics.Rect;
import android.hardware.input.InputManagerGlobal;
import android.os.Looper;
import android.view.InputEvent;
import android.view.InputEventReceiver;
import android.view.InputMonitor;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.WindowManager;

import java.util.function.Consumer;

final class WorkspaceGesture {

    private static final int CORNER_DP = 56;
    private static final int TRIGGER_DP = 72;

    private final Context mContext;
    private final Runnable mOnSwipe;
    private final Consumer<Boolean> mOnReady;
    private boolean mReady;
    private InputMonitor mMonitor;
    private InputEventReceiver mReceiver;
    private float mDownX;
    private float mDownY;
    private int mInward;
    private boolean mCaptured;

    WorkspaceGesture(Context context, Runnable onSwipe, Consumer<Boolean> onReady) {
        mContext = context;
        mOnSwipe = onSwipe;
        mOnReady = onReady;
    }

    void setEnabled(boolean enabled) {
        if (enabled == (mMonitor != null)) {
            return;
        }
        if (!enabled) {
            setReady(false);
            mReceiver.dispose();
            mMonitor.dispose();
            mReceiver = null;
            mMonitor = null;
            return;
        }
        mMonitor = InputManagerGlobal.getInstance()
                .monitorGestureInput("lightning-workspace", DEFAULT_DISPLAY);
        mReceiver = new InputEventReceiver(mMonitor.getInputChannel(), Looper.myLooper()) {
            @Override
            public void onInputEvent(InputEvent event) {
                if (event instanceof MotionEvent) {
                    onMotion((MotionEvent) event);
                }
                finishInputEvent(event, true);
            }
        };
    }

    private void setReady(boolean ready) {
        if (ready != mReady) {
            mReady = ready;
            mOnReady.accept(ready);
        }
    }

    private void onMotion(MotionEvent event) {
        final float density = mContext.getResources().getDisplayMetrics().density;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                final Rect screen = mContext.getSystemService(WindowManager.class)
                        .getMaximumWindowMetrics().getBounds();
                mCaptured = false;
                mDownX = event.getRawX();
                mDownY = event.getRawY();
                mInward = 0;
                if (mDownY > screen.height() - CORNER_DP * density) {
                    if (mDownX < CORNER_DP * density) {
                        mInward = 1;
                    } else if (mDownX > screen.width() - CORNER_DP * density) {
                        mInward = -1;
                    }
                }
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
            case MotionEvent.ACTION_CANCEL:
                mInward = 0;
                setReady(false);
                break;
            case MotionEvent.ACTION_MOVE: {
                if (mCaptured && mInward != 0) {
                    setReady(Math.hypot(event.getRawX() - mDownX, event.getRawY() - mDownY)
                            > TRIGGER_DP * density);
                }
                if (mInward == 0 || mCaptured) {
                    break;
                }
                final float in = (event.getRawX() - mDownX) * mInward;
                final float up = mDownY - event.getRawY();
                final int slop = ViewConfiguration.get(mContext).getScaledTouchSlop();
                if (Math.hypot(in, up) < slop) {
                    break;
                }
                if (in > up * 0.5f && up > in * 0.5f) {
                    mCaptured = true;
                    mMonitor.pilferPointers();
                } else {
                    mInward = 0;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
                setReady(false);
                if (mCaptured && Math.hypot(event.getRawX() - mDownX, event.getRawY() - mDownY)
                        > TRIGGER_DP * density) {
                    mOnSwipe.run();
                }
                mInward = 0;
                break;
            default:
                break;
        }
    }
}
